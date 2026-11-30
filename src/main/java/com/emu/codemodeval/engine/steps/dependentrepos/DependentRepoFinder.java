package com.emu.codemodeval.engine.steps.dependentrepos;

import com.emu.codemodeval.codemod.model.Migration;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.engine.steps.dependentrepos.screen.RepoScreen;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Picks the candidate repos for a migration from the dependents indexes, before anything is cloned. Indexes are asked
 * in their {@code @Order}, cheapest first, until there are enough candidates.
 */
@Component
@RequiredArgsConstructor
public class DependentRepoFinder {

    private final List<DependentsIndex> indexes;
    private final VersionRangeMatcher versions;
    private final RepoScreen screen;

    /**
     * Active, direct users of a targeted version, in index order, each repo once (a repo shows up once per manifest in
     * a monorepo). Stops asking further indexes once it has {@code enough}.
     */
    public List<DependentRepo> find(Migration migration, int enough) {
        Set<String> seen = new HashSet<>();
        List<DependentRepo> found = new ArrayList<>();
        for (DependentsIndex index : indexes) {
            index.dependents(migration.ecosystem(), migration.packageName()).stream()
                .filter(repo -> repo.direct() && !repo.archived() && !repo.fork())
                .filter(screen::passesMetadata)
                .filter(repo -> versions.matches(repo.requirement(), migration.from()))
                .filter(repo -> seen.add(repo.fullName()))
                .forEach(found::add);
            if (found.size() >= enough)
                break;
        }
        return found;
    }
}
