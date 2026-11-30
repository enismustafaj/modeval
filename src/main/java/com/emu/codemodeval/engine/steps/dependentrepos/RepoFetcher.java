package com.emu.codemodeval.engine.steps.dependentrepos;

import com.emu.codemodeval.codemod.model.Ecosystem;
import com.emu.codemodeval.engine.steps.dependentrepos.exception.RepoRejectedException;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.engine.steps.dependentrepos.screen.RepoScreen;
import com.emu.codemodeval.repos.exception.RepoCloneException;
import com.emu.codemodeval.repos.git.RepoCloner;
import com.emu.codemodeval.repos.model.Repo;
import com.emu.codemodeval.repos.usecase.SaveRepoUseCase;
import java.nio.file.Path;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Clones a candidate repo, screens the clone, and records it only if it passes. */
@Component
@RequiredArgsConstructor
public class RepoFetcher {

    private final RepoCloner cloner;
    private final RepoScreen screen;
    private final SaveRepoUseCase saveRepo;

    /**
     * Clones into a new dir under {@code dir}. A rejected clone stays on disk until CleanupReposStep deletes {@code dir}.
     *
     * @throws RepoCloneException if the repo can't be cloned
     * @throws RepoRejectedException if the clone fails the screen
     */
    public Repo fetch(UUID codemodId, Ecosystem ecosystem, DependentRepo repo, Path dir) {
        Path clone = cloner.cloneInto(repo.url(), dir);
        screen.rejectClone(ecosystem, clone).ifPresent(reason -> {
            throw new RepoRejectedException(reason);
        });
        return saveRepo.save(codemodId, repo.fullName(), repo.url(), clone);
    }
}
