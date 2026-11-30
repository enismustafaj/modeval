package com.emu.codemodeval.ecosystems;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class EcosystemsDependentsIndexTest {

    @Test
    void readsARepoWithMissingFieldsAsUnknown() {
        String json = """
            {"requirements": "3.2.0", "direct": true, "repository": {
              "full_name": "a/b", "html_url": "https://github.com/a/b", "default_branch": "main",
              "stargazers_count": null, "archived": null, "fork": false, "pushed_at": null, "size": null}}
            """;

        DependentRepo repo = JsonMapper.builder().build()
            .readValue(json, EcosystemsDependentsIndex.Dependency.class).toDependentRepo();

        assertEquals(new DependentRepo("a/b", "https://github.com/a/b", "main", 0, "3.2.0", true, false, false, null, 0),
            repo);
    }
}
