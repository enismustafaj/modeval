package com.emu.codemodeval.engine.steps.setuprepos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.agent.setup.SetupAgent;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.pipeline.RepoRun;
import com.emu.codemodeval.engine.steps.SandboxSessions;
import com.emu.codemodeval.engine.steps.applycodemod.Sandbox;
import com.emu.codemodeval.engine.steps.applycodemod.exception.SandboxException;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.repos.model.Repo;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SetupReposStepTest {

    Sandbox sandbox = mock(Sandbox.class);
    ActivityStream activity = mock(ActivityStream.class);
    SetupAgent agent = mock(SetupAgent.class);
    BaselineCheck baseline = mock(BaselineCheck.class);
    SetupReposStep step = new SetupReposStep(sandbox, new SandboxSessions(sandbox, activity), agent, baseline, activity);
    UUID jobId = UUID.randomUUID();
    PipelineContext ctx = new PipelineContext(jobId, null);
    Repo good = new Repo(null, "a/good", "https://github.com/a/good", Path.of("/tmp/clones/a__good"), null);
    Repo bad = new Repo(null, "a/bad", "https://github.com/a/bad", Path.of("/tmp/clones/a__bad"), null);
    SetupRecipe works = new SetupRecipe("node 20.11.0", List.of("npm ci --no-audit"), List.of("npm test"), null);
    SetupRecipe confirmed = new SetupRecipe("node 20.11.0", List.of("npm ci --no-audit"), List.of("npm test"), null);
    SetupRecipe broken = new SetupRecipe(null, List.of(), List.of(), "npm ci: ERESOLVE");

    @BeforeEach
    void uploadsWork() {
        ctx.setRepos(List.of(new RepoRun(good), new RepoRun(bad)));
        when(sandbox.exec(anyString(), eq(List.of("mv", "/sandbox/a__good", "/sandbox/repo")), any()))
            .thenReturn(new ExecResult(0, ""));
        when(sandbox.exec(anyString(), eq(List.of("mv", "/sandbox/a__bad", "/sandbox/repo")), any()))
            .thenReturn(new ExecResult(0, ""));
        when(agent.run(eq(good), any())).thenReturn(works);
        when(agent.run(eq(bad), any())).thenReturn(broken);
        when(baseline.confirm(anyString(), eq(works))).thenReturn(confirmed);
        when(baseline.confirm(anyString(), eq(broken))).thenReturn(broken);
    }

    @Test
    void preparesEachRepoInItsOwnSandboxWithTheConfirmedRecipe() {
        step.run(ctx);

        List<RepoRun> prepared = ctx.getRepos();
        assertEquals(List.of(good, bad), prepared.stream().map(RepoRun::repo).toList());
        assertSame(confirmed, prepared.get(0).recipe());
        assertSame(broken, prepared.get(1).recipe()); // kept, so the report can say setup_failed
        assertNotEquals(prepared.get(0).sandboxName(), prepared.get(1).sandboxName());
        verify(sandbox).create(prepared.get(0).sandboxName(), jobId);
        verify(sandbox).upload(prepared.get(0).sandboxName(), good.path(), "/sandbox");
    }

    @Test
    void aFailedUploadFailsTheStep() {
        when(sandbox.exec(anyString(), eq(List.of("mv", "/sandbox/a__good", "/sandbox/repo")), any()))
            .thenReturn(new ExecResult(1, "no such file"));

        assertThrows(SandboxException.class, () -> step.run(ctx));
    }
}
