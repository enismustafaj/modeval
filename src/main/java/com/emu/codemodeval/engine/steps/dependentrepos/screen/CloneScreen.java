package com.emu.codemodeval.engine.steps.dependentrepos.screen;

import com.emu.codemodeval.codemod.model.Ecosystem;
import java.nio.file.Path;
import java.util.Optional;

/** Screens a cloned repo of one ecosystem. Add one {@code @Component} per ecosystem; {@link RepoScreen} picks it. */
interface CloneScreen {

    Ecosystem ecosystem();

    /** Why the clone is rejected, or empty if it passes. */
    Optional<String> reject(Path clone);
}
