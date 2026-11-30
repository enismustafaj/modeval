package com.emu.codemodeval.codesearch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class NpmManifestReaderTest {

    NpmManifestReader reader = new NpmManifestReader(JsonMapper.builder().build());

    @Test
    void searchesPackageJsonsForTheQuotedName() {
        assertEquals(List.of("\"@ai-sdk/react\" filename:package.json"), reader.queries("@ai-sdk/react"));
    }

    @Test
    void readsTheVersionFromAnyDependencySection() {
        assertEquals(Optional.of("^6.0.1"), reader.requirement("{\"dependencies\": {\"ai\": \"^6.0.1\"}}", "ai"));
        assertEquals(Optional.of("~5.2.0"), reader.requirement("{\"devDependencies\": {\"ai\": \"~5.2.0\"}}", "ai"));
    }

    @Test
    void nothingWhenThePackageIsOnlyMentionedOrTheFileIsBroken() {
        assertEquals(Optional.empty(), reader.requirement("{\"name\": \"ai\", \"keywords\": [\"ai\"]}", "ai"));
        assertEquals(Optional.empty(), reader.requirement("{ broken", "ai"));
    }
}
