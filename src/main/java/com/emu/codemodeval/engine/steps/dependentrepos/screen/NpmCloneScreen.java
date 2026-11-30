package com.emu.codemodeval.engine.steps.dependentrepos.screen;

import com.emu.codemodeval.codemod.model.Ecosystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** An npm clone needs a lockfile (a reproducible install) and something to check. */
@Component
@RequiredArgsConstructor
class NpmCloneScreen implements CloneScreen {

    private static final List<String> LOCKFILES = List.of(
        "package-lock.json", "npm-shrinkwrap.json", "pnpm-lock.yaml", "yarn.lock", "bun.lock", "bun.lockb");
    private static final Set<String> CHECK_SCRIPTS = Set.of("build", "test", "typecheck", "type-check");

    private final JsonMapper json;

    @Override
    public Ecosystem ecosystem() {
        return Ecosystem.npm;
    }

    @Override
    public Optional<String> reject(Path clone) {
        if (LOCKFILES.stream().noneMatch(name -> Files.exists(clone.resolve(name))))
            return Optional.of("no lockfile at the root");
        if (!hasCheckScript(clone.resolve("package.json")) && !Files.exists(clone.resolve("tsconfig.json")))
            return Optional.of("nothing to check: no build/test/typecheck script and no tsconfig.json");
        return Optional.empty();
    }

    private boolean hasCheckScript(Path packageJson) {
        if (!Files.exists(packageJson))
            return false;
        try {
            JsonNode scripts = json.readTree(packageJson.toFile()).path("scripts");
            return CHECK_SCRIPTS.stream().anyMatch(scripts::has);
        } catch (JacksonException e) {
            return false; // a broken package.json won't install either
        }
    }
}
