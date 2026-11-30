package com.emu.codemodeval.engine.steps.setuprepos;

import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.engine.steps.applycodemod.Sandbox;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Runs a recipe's checks in the sandbox the setup agent prepared, so the baseline rests on what ran, not on what
 * the agent said. ponytail: each check runs once; run twice to catch flaky checks when they show up.
 */
@Component
@RequiredArgsConstructor
public class BaselineCheck {

    private static final Duration TIMEOUT = Duration.ofMinutes(20);
    private static final int MAX_OUTPUT_CHARS = 2000;

    private final Sandbox sandbox;

    /** The recipe as given if every check passes; otherwise the same recipe with the failure filled in. */
    public SetupRecipe confirm(String sandboxName, SetupRecipe recipe) {
        if (recipe.failure() != null)
            return recipe;
        if (recipe.checks().isEmpty())
            return failed(recipe, "the recipe has no checks");
        for (String check : recipe.checks()) {
            ExecResult result = sandbox.exec(sandboxName,
                List.of("sh", "-c", "cd " + SandboxSession.REPO_DIR + " && " + check), TIMEOUT);
            if (result.exitCode() != 0)
                return failed(recipe, "check failed when replayed (exit " + result.exitCode() + "): " + check
                    + "\n" + tail(result.output()));
        }
        return recipe;
    }

    private SetupRecipe failed(SetupRecipe recipe, String failure) {
        return new SetupRecipe(recipe.runtime(), recipe.setup(), recipe.checks(), failure);
    }

    private String tail(String output) {
        return output.length() <= MAX_OUTPUT_CHARS ? output : "[...]" + output.substring(output.length() - MAX_OUTPUT_CHARS);
    }
}
