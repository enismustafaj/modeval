package com.emu.codemodeval.engine.steps.dependentrepos.screen;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Cheap checks that drop repos unlikely to give a verdict, before a sandbox is spent on them: stale or huge repos
 * (from the index), and clones the ecosystem's {@link CloneScreen} rejects.
 */
@Component
public class RepoScreen {

    // ponytail: fixed thresholds; make them config when a codemod needs different ones
    private static final Duration MAX_IDLE = Duration.ofDays(365);
    private static final long MAX_SIZE_KB = 500_000;

    private final Map<Ecosystem, CloneScreen> cloneScreens;

    /** Two screens for one ecosystem fail startup (toMap throws IllegalStateException on a duplicate key). */
    RepoScreen(List<CloneScreen> cloneScreens) {
        this.cloneScreens = cloneScreens.stream().collect(Collectors.toMap(CloneScreen::ecosystem, Function.identity()));
    }

    /** False for repos not pushed to in a year or bigger than the cap. Unknown values pass. */
    public boolean passesMetadata(DependentRepo repo) {
        boolean active = repo.pushedAt() == null || repo.pushedAt().isAfter(Instant.now().minus(MAX_IDLE));
        return active && repo.sizeKb() <= MAX_SIZE_KB;
    }

    /** Why a cloned repo is rejected, or empty if it passes. Ecosystems without a screen pass. */
    public Optional<String> rejectClone(Ecosystem ecosystem, Path clone) {
        CloneScreen screen = cloneScreens.get(ecosystem);
        return screen == null ? Optional.empty() : screen.reject(clone);
    }
}
