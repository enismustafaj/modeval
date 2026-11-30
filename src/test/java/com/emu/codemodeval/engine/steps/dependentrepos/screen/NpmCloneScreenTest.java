package com.emu.codemodeval.engine.steps.dependentrepos.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class NpmCloneScreenTest {

    NpmCloneScreen screen = new NpmCloneScreen(JsonMapper.builder().build());

    @TempDir
    Path clone;

    @Test
    void needsALockfileAndSomethingToCheck() throws IOException {
        assertEquals(Optional.of("no lockfile at the root"), screen.reject(clone));

        Files.writeString(clone.resolve("pnpm-lock.yaml"), "");
        Files.writeString(clone.resolve("package.json"), "{\"scripts\": {\"dev\": \"next dev\"}}");
        assertTrue(screen.reject(clone).orElseThrow().startsWith("nothing to check"));

        Files.writeString(clone.resolve("package.json"), "{\"scripts\": {\"build\": \"next build\"}}");
        assertEquals(Optional.empty(), screen.reject(clone));
    }

    @Test
    void aTsconfigCountsAsSomethingToCheck() throws IOException {
        Files.writeString(clone.resolve("yarn.lock"), "");
        Files.writeString(clone.resolve("package.json"), "not json");
        Files.writeString(clone.resolve("tsconfig.json"), "{}");

        assertEquals(Optional.empty(), screen.reject(clone));
    }
}
