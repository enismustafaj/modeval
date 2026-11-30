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
import com.emu.codemodeval.engine.steps.CheckRunner;
import com.emu.codemodeval.engine.steps.SandboxSessions;
import com.emu.codemodeval.engine.steps.applycodemod.model.CodemodNotes;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import com.emu.codemodeval.engine.steps.applycodemod.model.RunReport;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.reports.model.Verdict;
import com.emu.codemodeval.repos.model.Repo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Runs the codemod in each set-up repo's sandbox, then decides each verdict from exit codes: the codemod's own, then
 * the recipe's checks run again by {@link CheckRunner}. The agent only runs the codemod and the upgrade; its notes
 * explain a verdict but never decide it. Repos whose setup failed are {@link Verdict#setup_failed} without running.
 */
@Component
@RequiredArgsConstructor
public class ApplyCodemodStep implements Step {

    private final SandboxSessions sessions;
    private final CodemodAgent agent;
    private final CheckRunner checks;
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
        return report(run, Verdict.setup_failed, run.recipe().failure());
    }

    private RunReport report(RepoRun run, Verdict verdict, String summary) {
        SetupRecipe recipe = run.recipe();
        return new RunReport(run.repo().fullName(), verdict, recipe.runtime(), String.join(" && ", recipe.checks()), summary);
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
        CodemodNotes notes = agent.run(codemod, repo, run.recipe(), new ExecTool(session), runCodemod);
        RunReport report = judge(run, runCodemod.result(), notes);
        activity.publish(jobId, kindOf(report.verdict()), repo.fullName() + ": " + report.verdict() + " - " + report.summary());
        return report;
    }

    /** The verdict, from what ran. The agent's notes only add context. */
    private RunReport judge(RepoRun run, @Nullable ExecResult codemod, CodemodNotes notes) {
        if (codemod == null)
            return report(run, Verdict.inconclusive, "the agent never ran the codemod. Its notes: " + notes.summary());
        if (codemod.exitCode() != 0)
            return report(run, Verdict.codemod_failed, "the codemod exited " + codemod.exitCode() + "\n" + codemod.output());
        if (notes.upgradeProblem() != null)
            return report(run, Verdict.inconclusive, "the upgrade after the codemod failed: " + notes.upgradeProblem());
        return checks.firstFailure(run.sandboxName(), run.recipe().checks())
            .map(failure -> report(run, Verdict.broke_repo, "after the codemod, " + failure))
            .orElseGet(() -> report(run, Verdict.passed, notes.summary()));
    }
}
