package com.emu.codemodeval.ecosystems;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.DependentsIndex;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Reads dependents from repos.ecosyste.ms (free, no API key, 5000 requests/hour anonymous). */
@Component
@Order(1) // cheap and needs no token: ask it first
public class EcosystemsDependentsIndex implements DependentsIndex {

    private static final int PER_PAGE = 100;
    // ponytail: a fixed page cap, not "until enough survive the selector"; old packages bury the targeted version
    // (e.g. ~1 in 100 spring-boot dependents is on 3.x), so read up to 1000 rows
    private static final int MAX_PAGES = 10;

    private final RestClient http = RestClient.create("https://repos.ecosyste.ms/api/v1");

    @Override
    public List<DependentRepo> dependents(Ecosystem ecosystem, String packageName) {
        List<DependentRepo> repos = new ArrayList<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            List<Dependency> rows = http.get()
                .uri("/usage/{ecosystem}/{package}/dependencies?per_page={perPage}&page={page}",
                    ecosystem.name(), packageName, PER_PAGE, page)
                .retrieve()
                .body(new ParameterizedTypeReference<List<Dependency>>() {});
            if (rows == null)
                break;
            rows.stream().filter(d -> d.repository() != null).map(Dependency::toDependentRepo).forEach(repos::add);
            if (rows.size() < PER_PAGE)
                break; // last page
        }
        return repos;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Dependency(String requirements, Boolean direct, Repository repository) {
        // the index leaves fields out for some repos (seen: size on maven dependents): unknown counts as 0 / false
        DependentRepo toDependentRepo() {
            return new DependentRepo(repository.fullName(), repository.htmlUrl(), repository.defaultBranch(),
                repository.stars() == null ? 0 : repository.stars(), requirements, Boolean.TRUE.equals(direct),
                Boolean.TRUE.equals(repository.archived()), Boolean.TRUE.equals(repository.fork()),
                repository.pushedAt(), repository.size() == null ? 0 : repository.size());
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Repository(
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
