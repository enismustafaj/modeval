package com.emu.codemodeval.engine.steps.applycodemod.model;

import org.jspecify.annotations.Nullable;

/** What the codemod agent reports back. It never decides the verdict; it explains it. */
public record CodemodNotes(
    @Nullable String upgradeProblem, // null when no upgrade was needed or it worked; otherwise why it failed
    String summary                   // what the codemod and the upgrade did
) {}
