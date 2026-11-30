package com.emu.codemodeval.engine.steps.applycodemod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.agent.codemod.CodemodAgent;
import com.emu.codemodeval.agent.tools.RunCodemodTool;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.codemod.model.CodemodSource;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.pipeline.RepoRun;
import com.emu.codemodeval.engine.steps.CheckRunner;
import com.emu.codemodeval.engine.steps.SandboxSessions;
import com.emu.codemodeval.engine.steps.applycodemod.model.CodemodNotes;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import com.emu.codemodeval.engine.steps.applycodemod.model.RunReport;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.reports.model.Verdict;
import com.emu.codemodeval.repos.model.Repo;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApplyCodemodStepTest {

    Sandbox sandbox = mock(Sandbox.class);
    CodemodAgent agent = mock(CodemodAgent.class);
    ActivityStream activity = mock(ActivityStream.class);
    ApplyCodemodStep step = new ApplyCodemodStep(new SandboxSessions(sandbox, activity), agent, new CheckRunner(sandbox),
        activity);
    PipelineContext ctx = new PipelineContext(UUID.randomUUID(),
        Codemod.builder().name("c").version("1").source(CodemodSource.npm).build());
    Repo repo = new Repo(null, "a/r", "https://github.com/a/r", Path.of("/tmp/a__r"), null);
    List<String> buildCheck = List.of("sh", "-c", "cd /sandbox/repo && npm run build");

    @BeforeEach
    void setUpRepoAndAgentRunsTheCodemod() {
        ctx.setRepos(List.of(new RepoRun(repo).setUp("ce-1",
            new SetupRecipe("node 20.11.0", List.of("npm ci"), List.of("npm run build"), null))));
        when(agent.run(any(), any(), any(), any(), any())).thenAnswer(call -> {
            call.<RunCodemodTool>getArgument(4).runCodemod();
            return new CodemodNotes(null, "renamed 3 imports");
        });
        codemodExits(0, "done");
        buildExits(0, "built");
    }

    @Test
    void passesWhenTheCodemodWorksAndTheChecksStillPass() {
        assertEquals(new RunReport("a/r", Verdict.passed, "node 20.11.0", "npm run build", "renamed 3 imports"), report());
    }

    @Test
    void breaksTheRepoWhenAReplayedCheckFails() {
        buildExits(2, "TS2554: Expected 1 arguments");

        RunReport report = report();

        assertEquals(Verdict.broke_repo, report.verdict());
        assertTrue(report.summary().contains("`npm run build` failed with exit 2"), report.summary());
        assertTrue(report.summary().contains("TS2554"), report.summary());
    }

    @Test
    void theCodemodFailsOnItsOwnExitCode() {
        codemodExits(1, "Error: cannot parse src/app.ts");

        assertEquals(Verdict.codemod_failed, report().verdict());
    }

    @Test
    void inconclusiveWhenTheAgentNeverRanTheCodemodWhateverItSays() {
        doReturn(new CodemodNotes(null, "all good, passed")).when(agent).run(any(), any(), any(), any(), any());

        assertEquals(Verdict.inconclusive, report().verdict());
    }

    @Test
    void inconclusiveWhenTheUpgradeFailed() {
        doAnswer(call -> {
            call.<RunCodemodTool>getArgument(4).runCodemod();
            return new CodemodNotes("npm error ERESOLVE", "codemod ran");
        }).when(agent).run(any(), any(), any(), any(), any());

        RunReport report = report();

        assertEquals(Verdict.inconclusive, report.verdict());
        assertTrue(report.summary().contains("ERESOLVE"), report.summary());
    }

    @Test
    void reportsAFailedSetupWithoutRunningAnything() {
        ctx.setRepos(List.of(new RepoRun(repo).setUp("ce-1", new SetupRecipe("node 18.19.0", List.of("npm ci"),
            List.of("npm run build", "npm test"), "baseline check `npm run build` failed with exit 2"))));
        step.run(ctx);

        assertEquals(new RunReport("a/r", Verdict.setup_failed, "node 18.19.0", "npm run build && npm test",
            "baseline check `npm run build` failed with exit 2"), ctx.getRepos().getFirst().report());
    }

    private RunReport report() {
        step.run(ctx);
        return ctx.getRepos().getFirst().report();
    }

    private ExecResult buildResult;

    private void codemodExits(int exit, String output) {
        when(sandbox.exec(eq("ce-1"), anyList(), any())).thenAnswer(call -> {
            List<String> command = call.getArgument(1);
            return command.equals(buildCheck) ? buildResult : new ExecResult(exit, output);
        });
    }

    private void buildExits(int exit, String output) {
        buildResult = new ExecResult(exit, output);
    }
}
