package com.emu.codemodeval.engine.steps.setuprepos;

import com.emu.codemodeval.engine.steps.CheckRunner;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Runs a recipe's checks again, so the baseline rests on what ran, not on what the setup agent said. */
@Component
@RequiredArgsConstructor
public class BaselineCheck {

    private final CheckRunner checks;

    /** The recipe as given if every check passes; otherwise the same recipe with the failure filled in. */
    public SetupRecipe confirm(String sandboxName, SetupRecipe recipe) {
        if (recipe.failure() != null)
            return recipe;
        if (recipe.checks().isEmpty())
            return failed(recipe, "the recipe has no checks");
        return checks.firstFailure(sandboxName, recipe.checks())
            .map(failure -> failed(recipe, "baseline check " + failure))
            .orElse(recipe);
    }

    private SetupRecipe failed(SetupRecipe recipe, String failure) {
        return new SetupRecipe(recipe.runtime(), recipe.setup(), recipe.checks(), failure);
    }
}
