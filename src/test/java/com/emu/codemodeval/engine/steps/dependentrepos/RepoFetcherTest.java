package com.emu.codemodeval.engine.steps.dependentrepos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.exception.RepoRejectedException;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.engine.steps.dependentrepos.screen.RepoScreen;
import com.emu.codemodeval.repos.git.RepoCloner;
import com.emu.codemodeval.repos.model.Repo;
import com.emu.codemodeval.repos.usecase.SaveRepoUseCase;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class RepoFetcherTest {

    RepoCloner cloner = mock(RepoCloner.class);
    RepoScreen screen = mock(RepoScreen.class);
    SaveRepoUseCase saveRepo = mock(SaveRepoUseCase.class);
    RepoFetcher fetcher = new RepoFetcher(cloner, screen, saveRepo);
    UUID codemodId = UUID.randomUUID();
    DependentRepo repo = new DependentRepo("a/b", "https://github.com/a/b", "main", 1, "^1", true, false, false, null, 0);
    Path dir = Path.of("/tmp/jobs");
    Path clone = dir.resolve("a__b");

    @Test
    void savesACloneThatPassesTheScreen() {
        Repo saved = new Repo(codemodId, "a/b", repo.url(), clone, null);
        when(cloner.cloneInto(repo.url(), dir)).thenReturn(clone);
        when(screen.rejectClone(Ecosystem.npm, clone)).thenReturn(Optional.empty());
        when(saveRepo.save(codemodId, "a/b", repo.url(), clone)).thenReturn(saved);

        assertSame(saved, fetcher.fetch(codemodId, Ecosystem.npm, repo, dir));
    }

    @Test
    void rejectsAndDoesNotSaveACloneThatFailsTheScreen() {
        when(cloner.cloneInto(repo.url(), dir)).thenReturn(clone);
        when(screen.rejectClone(Ecosystem.npm, clone)).thenReturn(Optional.of("no lockfile at the root"));

        RepoRejectedException e = assertThrows(RepoRejectedException.class,
            () -> fetcher.fetch(codemodId, Ecosystem.npm, repo, dir));

        assertEquals("no lockfile at the root", e.getMessage());
        verify(saveRepo, Mockito.never()).save(any(), any(), any(), any());
    }
}
