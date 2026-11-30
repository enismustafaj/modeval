package com.emu.codemodeval.codesearch;

import com.emu.codemodeval.codemod.model.Ecosystem;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads a package's version from a package.json. */
@Component
@RequiredArgsConstructor
class NpmManifestReader implements ManifestReader {

    private static final List<String> SECTIONS =
        List.of("dependencies", "devDependencies", "peerDependencies", "optionalDependencies");

    private final JsonMapper json;

    @Override
    public Ecosystem ecosystem() {
        return Ecosystem.npm;
    }

    @Override
    public List<String> queries(String packageName) {
        return List.of("\"" + packageName + "\" filename:package.json");
    }

    @Override
    public Optional<String> requirement(String manifest, String packageName) {
        try {
            JsonNode root = json.readTree(manifest);
            return SECTIONS.stream()
                .map(section -> root.path(section).path(packageName))
                .filter(JsonNode::isString)
                .map(JsonNode::asString)
                .findFirst();
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }
}
