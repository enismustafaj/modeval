package com.emu.codemodeval.engine.pipeline;

import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.reports.model.Report;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/** State handed from step to step during one job run. */
@Getter
@Setter
@RequiredArgsConstructor
public class PipelineContext {
    private final UUID jobId;
    private final Codemod codemod; // loaded once when the job starts
    private List<RepoRun> repos = List.of();
    private Report report;
}
