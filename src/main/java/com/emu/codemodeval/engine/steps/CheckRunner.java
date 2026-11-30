package com.emu.codemodeval.engine.steps;

import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.engine.steps.applycodemod.Sandbox;
import com.emu.codemodeval.engine.steps.applycodemod.model.ExecResult;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Runs a recipe's checks in a sandbox, without an agent, so results rest on exit codes rather than on what a model
 * said. ponytail: each check runs once; run twice to catch flaky checks when they show up.
 */
@Component
@RequiredArgsConstructor
public class CheckRunner {

    private static final Duration TIMEOUT = Duration.ofMinutes(20);
    private static final int MAX_OUTPUT_CHARS = 2000;

    private final Sandbox sandbox;

    /** The first check that fails, with its exit code and the tail of its output; empty if all pass. */
    public Optional<String> firstFailure(String sandboxName, List<String> checks) {
        for (String check : checks) {
            ExecResult result = sandbox.exec(sandboxName,
                List.of("sh", "-c", "cd " + SandboxSession.REPO_DIR + " && " + check), TIMEOUT);
            if (result.exitCode() != 0)
                return Optional.of("`" + check + "` failed with exit " + result.exitCode() + "\n" + tail(result.output()));
        }
        return Optional.empty();
    }

    private String tail(String output) {
        return output.length() <= MAX_OUTPUT_CHARS ? output : "[...]" + output.substring(output.length() - MAX_OUTPUT_CHARS);
    }
}
