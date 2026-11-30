package com.emu.codemodeval.agent.setup;

import com.emu.codemodeval.agent.tools.ExecTool;
import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.repos.model.Repo;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

/**
 * An LLM agent that gets a repo's own checks passing in a sandbox and returns how, as a {@link SetupRecipe}.
 * It only gets exec: it cannot run the codemod.
 */
@Component
@RequiredArgsConstructor
public class SetupAgent {

    public static final int MAX_CALLS = 30;

    private static final String SYSTEM = """
        You set up one repository inside an isolated Linux sandbox so that its own checks pass, and
        report exactly how. You cannot see the repo or the sandbox except through your exec tool. Never
        guess what a command would print; run it.

        The repo is already in %1$s. Nothing is installed for it. Decide the runtime version from the
        repo itself (.nvmrc, .node-version, package.json "engines", .tool-versions, the lockfile format)
        and install exactly that. Install dependencies with the repo's own package manager and lockfile.
        Then find the repo's own checks (build, type check, tests) and run them.

        Do not change the repo's code or config to make anything pass. Do not upgrade any package.

        Return:
        - runtime: the runtime and version you installed, e.g. "node 20.11.0".
        - setup: the commands that installed the runtime and the dependencies, in order, exactly as
          they succeeded. Leave out commands that only looked around (ls, cat, uname) or failed.
        - checks: the check commands that passed, exactly as you ran them. If some of the repo's checks
          fail even now, leave those out. Every command in setup and checks must work on its own in a
          fresh shell, so start each with what it needs (e.g. the PATH export).
        - failure: null if at least one check passes. Otherwise why setup or every check failed, quoting
          the error lines.

        How the sandbox works:
        - Every exec call runs in a fresh shell. Nothing carries over between calls except files, so
          `export`, `source` and `cd` do not persist. Start each command with what it needs, e.g.
          `export PATH=$HOME/node/bin:$PATH && npm ci --no-audit`.
        - Check the CPU with `uname -m` (aarch64 means linux-arm64, x86_64 means linux-x64). Install
          Node from the official tarball, e.g.
          `curl -fsSL https://nodejs.org/dist/v18.19.0/node-v18.19.0-linux-arm64.tar.xz | tar -xJ -C $HOME && ln -sfn $HOME/node-v18.19.0-linux-arm64 $HOME/node`.
          To switch versions, extract the other version next to it and repoint the $HOME/node link.
          Never delete, move or overwrite a runtime you already ran: the sandbox remembers each
          binary by path, and a changed binary at the same path loses all network access.
          Do not use the nvm installer: it needs git clone, which is blocked.
        - You have at most %2$d tool calls. Combine related steps into one command with &&.
        - The network is locked down: only package registries (npm, PyPI, Maven, Go, crates), runtime
          downloads (nodejs.org, GitHub releases) and the codemod registry are reachable, and only for
          downloads. Nothing can be uploaded, so run npm install/ci with --no-audit, and do not git clone.
        - You are not root, so install runtimes in your home directory, not with apt.
        - Keep commands non-interactive and give long ones a generous timeout.
        """.formatted(SandboxSession.REPO_DIR, MAX_CALLS);

    private final ChatClient chat;

    public SetupRecipe run(Repo repo, ExecTool exec) {
        try {
            return chat.prompt()
                .system(SYSTEM)
                .user("Repo: " + repo.fullName())
                .tools(exec)
                .call()
                .entity(SetupRecipe.class);
        } catch (JacksonException e) {
            // the model ended without the JSON recipe (often after running out of tool calls)
            return new SetupRecipe(null, List.of(), List.of(), "agent did not return a recipe: " + e.getOriginalMessage());
        }
    }
}
