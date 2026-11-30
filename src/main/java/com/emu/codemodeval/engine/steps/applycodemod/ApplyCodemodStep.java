package com.emu.codemodeval.engine.steps.applycodemod;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.activity.model.ActivityKind;
import com.emu.codemodeval.agent.codemod.CodemodAgent;
import com.emu.codemodeval.agent.tools.ExecTool;
import com.emu.codemodeval.agent.tools.RunCodemodTool;
import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.codemod.model.CodemodSource;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.pipeline.RepoRun;
import com.emu.codemodeval.engine.pipeline.Step;
import com.emu.codemodeval.engine.steps.SandboxSessions;
import com.emu.codemodeval.engine.steps.applycodemod.model.RunReport;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.reports.model.Verdict;
import com.emu.codemodeval.repos.model.Repo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Runs the codemod in each prepared repo's sandbox and collects the agent's reports. Repos whose setup failed are
 * reported as {@link Verdict#setup_failed} without running anything.
 */
@Component
@RequiredArgsConstructor
public class ApplyCodemodStep implements Step {

    private final SandboxSessions sessions;
    private final CodemodAgent agent;
    private final RunReportVerifier verifier;
    private final ActivityStream activity;

    // ponytail: repos run one after another
    @Override
    public void run(PipelineContext ctx) {
        Codemod codemod = ctx.getCodemod();
        if (codemod.source() == CodemodSource.git)
            throw new UnsupportedOperationException("git codemods can't be run yet");
        List<RepoRun> reported = new ArrayList<>();
        for (RepoRun run : ctx.getRepos())
            reported.add(run.reported(run.recipe().failure() == null ? runIn(ctx.getJobId(), codemod, run) : setupFailed(run)));
        ctx.setRepos(reported);
    }

    private RunReport setupFailed(RepoRun run) {
        SetupRecipe recipe = run.recipe();
        return new RunReport(run.repo().fullName(), Verdict.setup_failed, recipe.runtime(),
            String.join(" && ", recipe.checks()), recipe.failure());
    }

    private ActivityKind kindOf(Verdict verdict) {
        return switch (verdict) {
            case passed -> ActivityKind.ok;
            case broke_repo, codemod_failed -> ActivityKind.error;
            case setup_failed, inconclusive -> ActivityKind.warn;
        };
    }

    private RunReport runIn(UUID jobId, Codemod codemod, RepoRun run) {
        Repo repo = run.repo();
        activity.publish(jobId, repo.fullName() + ": agent is running the codemod");
        SandboxSession session = sessions.open(jobId, repo.fullName(), run.sandboxName(), CodemodAgent.MAX_CALLS);
        RunCodemodTool runCodemod = new RunCodemodTool(session, codemod);
        SetupRecipe recipe = run.recipe();
        RunReport report = agent.run(codemod, repo, recipe, new ExecTool(session), runCodemod);
        // setup and checks come from the confirmed recipe, not from what the model wrote back
        RunReport verified = verifier.verify(new RunReport(repo.fullName(), report.verdict(), recipe.runtime(),
            String.join(" && ", recipe.checks()), report.summary()), session.calls(), runCodemod.codemodRan());
        activity.publish(jobId, kindOf(verified.verdict()), repo.fullName() + ": " + verified.verdict() + " - " + verified.summary());
        return verified;
    }
}
