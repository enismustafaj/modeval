package com.emu.codemodeval.engine.pipeline;

import com.emu.codemodeval.engine.steps.applycodemod.model.RunReport;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.repos.model.Repo;
import org.jspecify.annotations.Nullable;

/** One repo as it moves through the pipeline. Each step fills in more; a field is null until its step ran. */
public record RepoRun(
    Repo repo,                        // cloned
    @Nullable String sandboxName,     // set up: the sandbox it lives in
    @Nullable SetupRecipe recipe,     // set up: how, or why that failed
    @Nullable RunReport report        // codemod run: the verdict
) {

    public RepoRun(Repo repo) {
        this(repo, null, null, null);
    }

    public RepoRun setUp(String sandboxName, SetupRecipe recipe) {
        return new RepoRun(repo, sandboxName, recipe, report);
    }

    public RepoRun reported(RunReport report) {
        return new RepoRun(repo, sandboxName, recipe, report);
    }
}
