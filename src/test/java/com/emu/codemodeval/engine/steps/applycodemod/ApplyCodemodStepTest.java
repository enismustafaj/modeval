package com.emu.codemodeval.engine.steps.applycodemod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.agent.codemod.CodemodAgent;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.codemod.model.CodemodSource;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.pipeline.RepoRun;
import com.emu.codemodeval.engine.steps.SandboxSessions;
import com.emu.codemodeval.engine.steps.applycodemod.model.RunReport;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.reports.model.Verdict;
import com.emu.codemodeval.repos.model.Repo;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApplyCodemodStepTest {

    Sandbox sandbox = mock(Sandbox.class);
    CodemodAgent agent = mock(CodemodAgent.class);
    ActivityStream activity = mock(ActivityStream.class);
    ApplyCodemodStep step = new ApplyCodemodStep(new SandboxSessions(sandbox, activity), agent, new RunReportVerifier(),
        activity);

    @Test
    void reportsAFailedSetupWithoutRunningTheAgent() {
        PipelineContext ctx = new PipelineContext(UUID.randomUUID(),
            Codemod.builder().source(CodemodSource.npm).build());
        Repo repo = new Repo(null, "a/bad", "https://github.com/a/bad", Path.of("/tmp/a__bad"), null);
        ctx.setRepos(List.of(new RepoRun(repo).setUp("ce-1", new SetupRecipe("node 18.19.0", List.of("npm ci"),
            List.of("npm run build", "npm test"), "check failed when replayed (exit 2): npm run build"))));

        step.run(ctx);

        assertEquals(List.of(new RunReport("a/bad", Verdict.setup_failed, "node 18.19.0", "npm run build && npm test",
            "check failed when replayed (exit 2): npm run build")),
            ctx.getRepos().stream().map(RepoRun::report).toList());
        verifyNoInteractions(agent, sandbox);
    }
}
