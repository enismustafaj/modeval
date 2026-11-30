package com.emu.codemodeval.engine.steps.setuprepos;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.activity.model.ActivityKind;
import com.emu.codemodeval.agent.setup.SetupAgent;
import com.emu.codemodeval.agent.tools.ExecTool;
import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.pipeline.RepoRun;
import com.emu.codemodeval.engine.pipeline.Step;
import com.emu.codemodeval.engine.steps.SandboxSessions;
import com.emu.codemodeval.engine.steps.applycodemod.Sandbox;
import com.emu.codemodeval.engine.steps.applycodemod.exception.SandboxException;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.repos.model.Repo;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Gives each cloned repo its own sandbox, lets the setup agent get its checks passing, and confirms them by running
 * them again. Sandboxes are left running for the codemod; {@code CleanupSandboxesStep} deletes them.
 */
@Component
@RequiredArgsConstructor
public class SetupReposStep implements Step {

    private final Sandbox sandbox;
    private final SandboxSessions sessions;
    private final SetupAgent agent;
    private final BaselineCheck baseline;
    private final ActivityStream activity;

    // ponytail: repos are set up one after another
    @Override
    public void run(PipelineContext ctx) {
        List<RepoRun> setUp = new ArrayList<>();
        for (RepoRun run : ctx.getRepos())
            setUp.add(setUp(ctx.getJobId(), run));
        ctx.setRepos(setUp);
    }

    private RepoRun setUp(UUID jobId, RepoRun run) {
        Repo repo = run.repo();
        // OpenShell caps names at 19 characters: "ce-" + 16 random hex
        String name = "ce-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        activity.publish(jobId, repo.fullName() + ": starting sandbox " + name);
        sandbox.create(name, jobId);
        upload(name, repo);
        activity.publish(jobId, repo.fullName() + ": agent is setting up the repo");
        SandboxSession session = sessions.open(jobId, repo.fullName(), name, SetupAgent.MAX_CALLS);
        SetupRecipe recipe = baseline.confirm(name, agent.run(repo, new ExecTool(session)));
        if (recipe.failure() == null)
            activity.publish(jobId, ActivityKind.ok, repo.fullName() + ": set up with " + recipe.runtime()
                + ", checks " + recipe.checks());
        else
            activity.publish(jobId, ActivityKind.warn, repo.fullName() + ": setup failed - " + recipe.failure());
        return run.setUp(name, recipe); // a failed recipe stays, so the report can say setup_failed
    }

    /** Upload puts the folder inside the destination, so upload to /sandbox and rename it to the repo dir. */
    private void upload(String name, Repo repo) {
        sandbox.upload(name, repo.path(), "/sandbox");
        String uploaded = "/sandbox/" + repo.path().getFileName();
        ExecResult moved = sandbox.exec(name, List.of("mv", uploaded, SandboxSession.REPO_DIR), Duration.ofMinutes(1));
        if (moved.exitCode() != 0)
            throw new SandboxException("could not move " + uploaded + " to " + SandboxSession.REPO_DIR + ": " + moved.output());
    }
}
