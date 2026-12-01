package com.emu.codemodeval.engine.steps.dependentrepos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.codemod.model.Migration;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.steps.dependentrepos.exception.RepoRejectedException;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.repos.exception.RepoCloneException;
import com.emu.codemodeval.repos.model.Repo;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DependentReposStepTest {

    DependentRepoFinder finder = mock(DependentRepoFinder.class);
    RepoFetcher fetcher = mock(RepoFetcher.class);
    DependentReposStep step = new DependentReposStep(finder, fetcher, mock(ActivityStream.class), 3);
    UUID codemodId = UUID.randomUUID();
    Migration migration = new Migration(Ecosystem.npm, "next", "<15", null);
    PipelineContext ctx = new PipelineContext(UUID.randomUUID(),
        Codemod.builder().id(codemodId).migration(migration).build());
    List<DependentRepo> candidates = IntStream.rangeClosed(1, 8).mapToObj(i -> new DependentRepo("a/r" + i,
        "https://github.com/a/r" + i, "main", 1, "^14.0.0", true, false, false, null, 0)).toList();

    @BeforeEach
    void everyCandidateFetches() {
        when(finder.find(migration, 9)).thenReturn(candidates);
        when(fetcher.fetch(eq(codemodId), eq(Ecosystem.npm), any(), any())).thenAnswer(call -> {
            DependentRepo repo = call.getArgument(2);
            return new Repo(codemodId, repo.fullName(), repo.url(), Path.of("/tmp", repo.fullName()), null);
        });
    }

    @Test
    void skipsUnclonableAndRejectedReposAndStopsAtTheRepoReach() {
        when(fetcher.fetch(eq(codemodId), eq(Ecosystem.npm), eq(candidates.get(1)), any()))
            .thenThrow(new RepoCloneException("https://github.com/a/r2", "repository not found"));
        when(fetcher.fetch(eq(codemodId), eq(Ecosystem.npm), eq(candidates.get(2)), any()))
            .thenThrow(new RepoRejectedException("no lockfile"));

        step.run(ctx);

        assertEquals(List.of("a/r1", "a/r4", "a/r5"), ctx.getRepos().stream().map(run -> run.repo().fullName()).toList());
        verify(fetcher, never()).fetch(any(), any(), eq(candidates.get(5)), any()); // stops cloning at the reach
    }
}
