package com.emu.codemodeval.engine.steps.setuprepos.model;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * How to get one repo from a fresh clone to its checks passing, as commands that can be replayed in a new sandbox.
 * Each command runs in a fresh shell from the repo dir.
 */
public record SetupRecipe(
    @Nullable String runtime, // e.g. "node 20.11.0"; null when setup failed before a runtime was installed
    List<String> setup,      // installs the runtime and the dependencies, in order
    List<String> checks,     // the repo's own checks (build, type check, tests) that pass after setup
    @Nullable String failure // null when setup worked; otherwise why, with the error lines
) {}
