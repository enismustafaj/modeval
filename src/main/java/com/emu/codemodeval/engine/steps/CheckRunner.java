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
        // lazy: checks after the first failure don't run
        return checks.stream().map(check -> failure(sandboxName, check)).flatMap(Optional::stream).findFirst();
    }

    private Optional<String> failure(String sandboxName, String check) {
        ExecResult result = sandbox.exec(sandboxName,
            List.of("sh", "-c", "cd " + SandboxSession.REPO_DIR + " && " + check), TIMEOUT);
        return result.exitCode() == 0 ? Optional.empty()
            : Optional.of("`" + check + "` failed with exit " + result.exitCode() + "\n" + tail(result.output()));
    }

    private String tail(String output) {
        return output.length() <= MAX_OUTPUT_CHARS ? output : "[...]" + output.substring(output.length() - MAX_OUTPUT_CHARS);
    }
}
