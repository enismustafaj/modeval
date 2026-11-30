package com.emu.codemodeval.engine.steps.dependentrepos.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RepoScreenTest {

    CloneScreen npm = new CloneScreen() {
        public Ecosystem ecosystem() { return Ecosystem.npm; }
        public Optional<String> reject(Path clone) { return Optional.of("npm says no"); }
    };
    RepoScreen screen = new RepoScreen(List.of(npm));
    Path clone = Path.of("/tmp/clone");

    @Test
    void dropsStaleAndHugeReposButKeepsUnknowns() {
        assertTrue(screen.passesMetadata(repo(Instant.now().minus(30, ChronoUnit.DAYS), 1_000)));
        assertTrue(screen.passesMetadata(repo(null, 0)));
        assertFalse(screen.passesMetadata(repo(Instant.now().minus(400, ChronoUnit.DAYS), 1_000)));
        assertFalse(screen.passesMetadata(repo(Instant.now(), 600_000)));
    }

    @Test
    void usesTheEcosystemsCloneScreenAndPassesEcosystemsWithoutOne() {
        assertEquals(Optional.of("npm says no"), screen.rejectClone(Ecosystem.npm, clone));
        assertEquals(Optional.empty(), screen.rejectClone(Ecosystem.pypi, clone));
    }

    @Test
    void refusesTwoScreensForOneEcosystem() {
        assertThrows(IllegalStateException.class, () -> new RepoScreen(List.of(npm, npm)));
    }

    private DependentRepo repo(Instant pushedAt, long sizeKb) {
        return new DependentRepo("a/b", "https://github.com/a/b", "main", 1, "^1", true, false, false, pushedAt, sizeKb);
    }
}
