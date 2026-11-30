package com.emu.codemodeval.engine.steps;

import com.emu.codemodeval.activity.ActivityStream;
import com.emu.codemodeval.activity.model.ActivityKind;
import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.engine.steps.applycodemod.Sandbox;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Opens agent sessions on a sandbox that stream every command, and every failing one, to the job's activity log. */
@Component
@RequiredArgsConstructor
public class SandboxSessions {

    private final Sandbox sandbox;
    private final ActivityStream activity;

    public SandboxSession open(UUID jobId, String repo, String sandboxName, int maxCalls) {
        return new SandboxSession(sandbox, sandboxName, maxCalls, (command, exit) -> {
            if (exit == null)
                activity.publish(jobId, ActivityKind.command, repo + ": $ " + command);
            else if (exit != 0)
                activity.publish(jobId, ActivityKind.error, repo + ": exit " + exit + " from " + command);
        });
    }
}
