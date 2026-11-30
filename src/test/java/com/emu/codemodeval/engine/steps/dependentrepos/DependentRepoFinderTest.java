package com.emu.codemodeval.engine.steps.dependentrepos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.codemod.model.Migration;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.engine.steps.dependentrepos.screen.RepoScreen;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class DependentRepoFinderTest {

    DependentsIndex index = mock(DependentsIndex.class);
    DependentsIndex second = mock(DependentsIndex.class);
    RepoScreen screen = mock(RepoScreen.class);
    DependentRepoFinder finder = new DependentRepoFinder(List.of(index, second), new VersionRangeMatcher(), screen);

    @Test
    void keepsActiveDirectUsersOfTargetedVersionsInIndexOrder() {
        when(screen.passesMetadata(any())).thenAnswer(call -> !call.<DependentRepo>getArgument(0).fullName().equals("a/stale"));
        when(index.dependents(Ecosystem.npm, "next")).thenReturn(List.of(
            repo("a/one", "^14.2.0", true, false, false),
            repo("a/two", "14.0.1", true, false, false),
            repo("a/two", "^13.0.0", true, false, false),     // same repo, second manifest
            repo("a/upgraded", "^15.0.0", true, false, false),
            repo("a/archived", "^14.0.0", true, true, false),
            repo("a/fork", "^14.0.0", true, false, true),
            repo("a/transitive", "^14.0.0", false, false, false),
            repo("a/stale", "^14.0.0", true, false, false),
            repo("a/no-version", null, true, false, false),
            repo("a/git-dep", "github:vercel/next.js", true, false, false),
            repo("a/three", "~13.5.0", true, false, false)));

        List<String> names = finder.find(new Migration(Ecosystem.npm, "next", "<15", null), 3).stream()
            .map(DependentRepo::fullName).toList();

        assertEquals(List.of("a/one", "a/two", "a/three"), names);
    }

    @Test
    void asksTheNextIndexOnlyWhileThereAreTooFewAndKeepsEachRepoOnce() {
        when(screen.passesMetadata(any())).thenReturn(true);
        Migration next14 = new Migration(Ecosystem.npm, "next", "<15", null);
        when(index.dependents(Ecosystem.npm, "next")).thenReturn(List.of(repo("a/one", "^14.0.0", true, false, false)));
        when(second.dependents(Ecosystem.npm, "next")).thenReturn(List.of(
            repo("a/one", "^14.0.0", true, false, false), repo("b/two", "14.1.0", true, false, false)));

        assertEquals(List.of("a/one"), finder.find(next14, 1).stream().map(DependentRepo::fullName).toList());
        verifyNoInteractions(second);
        assertEquals(List.of("a/one", "b/two"), finder.find(next14, 5).stream().map(DependentRepo::fullName).toList());
    }

    private DependentRepo repo(String name, String requirement, boolean direct, boolean archived, boolean fork) {
        return new DependentRepo(name, "https://github.com/" + name, "main", 1, requirement, direct, archived, fork,
            Instant.now(), 100);
    }
}
