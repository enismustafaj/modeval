package com.emu.codemodeval.engine.steps.dependentrepos;

import com.emu.codemodeval.codemod.model.Migration;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.engine.steps.dependentrepos.screen.RepoScreen;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Picks the candidate repos for a migration from the dependents index, before anything is cloned. */
@Component
@RequiredArgsConstructor
public class DependentRepoFinder {

    private final DependentsIndex index;
    private final VersionRangeMatcher versions;
    private final RepoScreen screen;

    /** In index order: active, direct users of a targeted version. A repo shows up once per manifest (monorepos). */
    public List<DependentRepo> find(Migration migration) {
        Set<String> seen = new HashSet<>();
        return index.dependents(migration.ecosystem(), migration.packageName()).stream()
            .filter(repo -> repo.direct() && !repo.archived() && !repo.fork())
            .filter(screen::passesMetadata)
            .filter(repo -> versions.matches(repo.requirement(), migration.from()))
            .filter(repo -> seen.add(repo.fullName()))
            .toList();
    }
}
