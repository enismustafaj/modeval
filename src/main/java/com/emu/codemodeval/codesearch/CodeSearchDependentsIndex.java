package com.emu.codemodeval.codesearch;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.DependentsIndex;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Finds repos whose manifests declare the package, through GitHub code search, and reads the declared version from
 * each manifest with the ecosystem's {@link ManifestReader}. Runs after the ecosyste.ms index, to top it up.
 * Needs a GitHub token (code search refuses anonymous calls); without one it finds nothing.
 */
@Slf4j
@Component
@Order(2)
public class CodeSearchDependentsIndex implements DependentsIndex {

    private static final String API = "https://api.github.com/";
    // ponytail: one page of hits per query, 2 requests per hit; page further if a top-up needs more
    private static final int PER_PAGE = 100;

    private final Map<Ecosystem, ManifestReader> readers;
    private final RestClient http;
    private final String token;

    CodeSearchDependentsIndex(List<ManifestReader> readers, RestClient.Builder http,
                              @Value("${codemod-eval.github-token:}") String token) {
        // two readers for one ecosystem fail startup (toMap throws IllegalStateException on a duplicate key)
        this.readers = readers.stream().collect(Collectors.toMap(ManifestReader::ecosystem, Function.identity()));
        this.http = http.baseUrl(API)
            .defaultHeader("Accept", "application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
            .defaultHeader("Authorization", "Bearer " + token)
            .build();
        this.token = token;
    }

    @Override
    public List<DependentRepo> dependents(Ecosystem ecosystem, String packageName) {
        ManifestReader reader = readers.get(ecosystem);
        if (reader == null || token.isBlank())
            return List.of();
        List<DependentRepo> repos = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            for (String query : reader.queries(packageName))
                for (Hit hit : search(query))
                    if (!seen.contains(hit.repository().fullName()))
                        dependent(hit, reader, packageName).ifPresent(repo -> {
                            seen.add(repo.fullName());
                            repos.add(repo);
                        });
        } catch (RestClientException e) {
            // a top-up, not the main source: keep what was found (e.g. on the 10-searches-a-minute limit)
            log.warn("code search for {} {} stopped after {} repos: {}", ecosystem, packageName, repos.size(), e.getMessage());
        }
        return repos;
    }

    private List<Hit> search(String query) {
        SearchResult result = http.get().uri("search/code?q={q}&per_page={perPage}", query, PER_PAGE)
            .retrieve().body(SearchResult.class);
        return result == null || result.items() == null ? List.of() : result.items();
    }

    /** The repo, if this manifest really declares the package. */
    private Optional<DependentRepo> dependent(Hit hit, ManifestReader reader, String packageName) {
        Optional<String> requirement = reader.requirement(get(hit.url(), "application/vnd.github.raw+json", String.class),
            packageName);
        if (requirement.isEmpty())
            return Optional.empty();
        RepoDetails repo = get(hit.repository().url(), "application/vnd.github+json", RepoDetails.class);
        return Optional.of(new DependentRepo(repo.fullName(), repo.htmlUrl(), repo.defaultBranch(),
            repo.stars() == null ? 0 : repo.stars(), requirement.get(), true, Boolean.TRUE.equals(repo.archived()),
            Boolean.TRUE.equals(repo.fork()), repo.pushedAt(), repo.size() == null ? 0 : repo.size()));
    }

    /** GETs a url from a search result. Only GitHub's api, so the token never goes anywhere else. */
    private <T> T get(String url, String accept, Class<T> type) {
        if (url == null || !url.startsWith(API))
            throw new RestClientException("not a GitHub api url: " + url);
        return http.get().uri(URI.create(url)).header("Accept", accept).retrieve().body(type);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SearchResult(List<Hit> items) {}

    /** {@code url} is the contents api url of the manifest at the indexed commit. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Hit(String path, String url, HitRepo repository) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HitRepo(@JsonProperty("full_name") String fullName, String url) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RepoDetails(
        @JsonProperty("full_name") String fullName,
        @JsonProperty("html_url") String htmlUrl,
        @JsonProperty("default_branch") String defaultBranch,
        @JsonProperty("stargazers_count") Integer stars,
        Boolean archived,
        Boolean fork,
        @JsonProperty("pushed_at") Instant pushedAt,
        Long size // KB
    ) {}
}
