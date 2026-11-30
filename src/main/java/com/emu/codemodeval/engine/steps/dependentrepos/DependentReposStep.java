package com.emu.codemodeval.engine.steps.dependentrepos;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.activity.model.ActivityKind;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.engine.pipeline.PipelineContext;
import com.emu.codemodeval.engine.pipeline.RepoRun;
import com.emu.codemodeval.engine.pipeline.Step;
import com.emu.codemodeval.engine.steps.dependentrepos.exception.RepoRejectedException;
import com.emu.codemodeval.engine.steps.dependentrepos.model.DependentRepo;
import com.emu.codemodeval.repos.exception.RepoCloneException;
import com.emu.codemodeval.repos.model.Repo;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Finds the public repos a codemod gets validated against, screens them and clones them. */
@Component
public class DependentReposStep implements Step {

    private final DependentRepoFinder finder;
    private final RepoFetcher fetcher;
    private final ActivityStream activity;
    private final int repoReach;

    /** {@code repoReach}: how many dependent repos a codemod is validated against. */
    public DependentReposStep(DependentRepoFinder finder, RepoFetcher fetcher, ActivityStream activity,
                              @Value("${codemod-eval.repo-reach}") int repoReach) {
        if (repoReach < 1)
            throw new IllegalArgumentException("codemod-eval.repo-reach must be at least 1, was " + repoReach);
        this.finder = finder;
        this.fetcher = fetcher;
        this.activity = activity;
        this.repoReach = repoReach;
    }

    @Override
    public void run(PipelineContext ctx) {
        activity.publish(ctx.getJobId(), "finding dependent repos");
        List<Repo> repos = cloneDependents(ctx.getJobId(), ctx.getCodemod());
        ctx.setRepos(repos.stream().map(RepoRun::new).toList());
        activity.publish(ctx.getJobId(), "cloned " + repos.size() + " repos: " + repos.stream().map(Repo::fullName).toList());
    }

    private List<Repo> cloneDependents(UUID jobId, Codemod codemod) {
        UUID codemodId = codemod.id();
        List<DependentRepo> selected = finder.find(codemod.migration(), repoReach * 3); // room for clones the screen rejects
        Path dir = createTempDir(codemodId);
        // clones stay on disk for the later steps; CleanupReposStep deletes them when the job ends
        List<Repo> cloned = new ArrayList<>();
        for (DependentRepo repo : selected) {
            if (cloned.size() == repoReach)
                break;
            try {
                cloned.add(fetcher.fetch(codemodId, codemod.migration().ecosystem(), repo, dir));
            } catch (RepoCloneException | RepoRejectedException e) {
                // deleted or private since the index saw it, or not worth a sandbox. Take the next one.
                activity.publish(jobId, ActivityKind.warn, "skipped " + repo.fullName() + ": " + e.getMessage());
            }
        }
        return cloned;
    }

    private Path createTempDir(UUID codemodId) {
        try {
            return Files.createTempDirectory("codemod-eval-" + codemodId + "-"); // CleanupReposStep relies on this prefix
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
