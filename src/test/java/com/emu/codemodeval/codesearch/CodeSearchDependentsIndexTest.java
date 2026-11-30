package com.emu.codemodeval.codesearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CodeSearchDependentsIndexTest {

    String pkg = "org.springframework.boot:spring-boot-starter-parent";
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer github = MockRestServiceServer.bindTo(builder).build();

    @Test
    void findsReposWhoseManifestDeclaresThePackage() {
        CodeSearchDependentsIndex index = new CodeSearchDependentsIndex(List.of(new MavenManifestReader()), builder, "tok");
        github.expect(requestTo("https://api.github.com/search/code?q=spring-boot-starter-parent%20filename%3Apom.xml&per_page=100"))
            .andExpect(header("Authorization", "Bearer tok"))
            .andRespond(json("""
                {"items": [
                  {"path": "pom.xml", "url": "https://api.github.com/repositories/1/contents/pom.xml?ref=a",
                   "repository": {"full_name": "a/app", "url": "https://api.github.com/repos/a/app"}},
                  {"path": "docs/pom.xml", "url": "https://api.github.com/repositories/2/contents/docs/pom.xml?ref=b",
                   "repository": {"full_name": "b/mentions", "url": "https://api.github.com/repos/b/mentions"}}]}"""));
        github.expect(requestTo("https://api.github.com/repositories/1/contents/pom.xml?ref=a"))
            .andRespond(withSuccess("""
                <project><parent><groupId>org.springframework.boot</groupId>
                  <artifactId>spring-boot-starter-parent</artifactId><version>3.2.0</version></parent></project>""",
                MediaType.TEXT_PLAIN));
        github.expect(requestTo("https://api.github.com/repos/a/app"))
            .andRespond(json("""
                {"full_name": "a/app", "html_url": "https://github.com/a/app", "default_branch": "main",
                 "stargazers_count": 7, "archived": false, "fork": false, "pushed_at": "2026-11-01T00:00:00Z", "size": 900}"""));
        github.expect(requestTo("https://api.github.com/repositories/2/contents/docs/pom.xml?ref=b"))
            .andRespond(withSuccess("<project><!-- spring-boot-starter-parent --></project>", MediaType.TEXT_PLAIN));

        List<DependentRepo> repos = index.dependents(Ecosystem.maven, pkg);

        assertEquals(List.of(new DependentRepo("a/app", "https://github.com/a/app", "main", 7, "3.2.0", true, false, false,
            Instant.parse("2026-11-01T00:00:00Z"), 900)), repos);
        github.verify();
    }

    @Test
    void keepsWhatItFoundWhenGithubRefuses() {
        CodeSearchDependentsIndex index = new CodeSearchDependentsIndex(List.of(new MavenManifestReader()), builder, "tok");
        github.expect(requestTo("https://api.github.com/search/code?q=spring-boot-starter-parent%20filename%3Apom.xml&per_page=100"))
            .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertEquals(List.of(), index.dependents(Ecosystem.maven, pkg));
    }

    @Test
    void findsNothingWithoutATokenOrAReader() {
        CodeSearchDependentsIndex index = new CodeSearchDependentsIndex(List.of(new MavenManifestReader()), builder, "");

        assertEquals(List.of(), index.dependents(Ecosystem.maven, pkg));
        assertEquals(List.of(), index.dependents(Ecosystem.pypi, "requests"));
        github.verify(); // no requests at all
    }

    private org.springframework.test.web.client.ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
