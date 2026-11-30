package com.emu.codemodeval.engine.steps.setuprepos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.emu.codemodeval.engine.steps.CheckRunner;
import com.emu.codemodeval.engine.steps.applycodemod.Sandbox;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import java.util.List;
import org.junit.jupiter.api.Test;

class BaselineCheckTest {

    Sandbox sandbox = mock(Sandbox.class);
    BaselineCheck baseline = new BaselineCheck(new CheckRunner(sandbox));
    List<String> build = List.of("sh", "-c", "cd /sandbox/repo && npm run build");
    List<String> test = List.of("sh", "-c", "cd /sandbox/repo && npm test");

    @Test
    void keepsTheRecipeWhenEveryCheckPasses() {
        when(sandbox.exec(eq("sb"), any(), any())).thenReturn(new ExecResult(0, "ok"));
        SetupRecipe recipe = recipe(List.of("npm run build", "npm test"), null);

        assertSame(recipe, baseline.confirm("sb", recipe));
        verify(sandbox).exec(eq("sb"), eq(build), any());
        verify(sandbox).exec(eq("sb"), eq(test), any());
    }

    @Test
    void failsOnTheFirstCheckThatFailsWhenReplayed() {
        when(sandbox.exec(eq("sb"), eq(build), any())).thenReturn(new ExecResult(2, "TS2554: Expected 1 arguments"));

        SetupRecipe confirmed = baseline.confirm("sb", recipe(List.of("npm run build", "npm test"), null));

        assertTrue(confirmed.failure().startsWith("baseline check `npm run build` failed with exit 2"), confirmed.failure());
        assertTrue(confirmed.failure().contains("TS2554"));
    }

    @Test
    void doesNotRunAnythingForAFailedOrEmptyRecipe() {
        SetupRecipe failed = recipe(List.of("npm test"), "npm ci: ERESOLVE");

        assertSame(failed, baseline.confirm("sb", failed));
        assertEquals("the recipe has no checks", baseline.confirm("sb", recipe(List.of(), null)).failure());
        verifyNoInteractions(sandbox);
    }

    private SetupRecipe recipe(List<String> checks, String failure) {
        return new SetupRecipe("node 20.11.0", List.of("npm ci --no-audit"), checks, failure);
    }
}
