package com.emu.codemodeval.agent.codemod;

import com.emu.codemodeval.agent.tools.ExecTool;
import com.emu.codemodeval.agent.tools.RunCodemodTool;
import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.codemod.model.Migration;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.engine.steps.applycodemod.model.CodemodNotes;
import com.emu.codemodeval.repos.model.Repo;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

/**
 * An LLM agent that runs the codemod in a repo the setup agent already prepared, and upgrades the package if the
 * codemod didn't. It never runs the checks or decides the verdict; code does both.
 */
@Component
@RequiredArgsConstructor
public class CodemodAgent {

    public static final int MAX_CALLS = 15;

    private static final String SYSTEM = """
        You run a codemod on one repository inside an isolated Linux sandbox, as one step of validating
        it. You cannot see the repo or the sandbox except through your tools: exec and runCodemod. Never
        guess or assume what a command would print; run it.

        The repo is in %1$s and is already set up: the task lists the setup that was run. Do not
        reinstall the runtime or repeat the setup, and do not run the repo's checks: they are run for
        you afterwards.

        1. Call runCodemod. It runs once. If it fails, stop.
        2. If the task names a version to upgrade to, check whether the codemod already upgraded the
           package in package.json. If not, upgrade it with the repo's own package manager and
           reinstall, with the same runtime as the setup. That is part of the migration, not an edit
           to the code.

        Do not edit the repo's code yourself; only the codemod may change it.

        Return:
        - upgradeProblem: null if no upgrade was needed or it worked. Otherwise why the upgrade failed,
          quoting the error lines.
        - summary: what the codemod and the upgrade did, from the tool output.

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

    public CodemodNotes run(Codemod codemod, Repo repo, SetupRecipe recipe, ExecTool exec, RunCodemodTool runCodemod) {
        try {
            return chat.prompt()
                .system(SYSTEM)
                .user(task(codemod, repo, recipe))
                .tools(exec, runCodemod)
                .call()
                .entity(CodemodNotes.class);
        } catch (JacksonException e) {
            // the model ended without the JSON notes (often after running out of tool calls); the verdict doesn't need them
            return new CodemodNotes(null, "agent did not return notes: " + e.getOriginalMessage());
        }
    }

    private String task(Codemod codemod, Repo repo, SetupRecipe recipe) {
        Migration migration = codemod.migration();
        String upgrade = migration.to() == null ? ""
            : "\nUpgrade to: " + migration.packageName() + "@" + migration.to();
        return "Repo: " + repo.fullName()
            + "\nCodemod: " + codemod.name() + "@" + codemod.version() + (codemod.args() == null ? "" : " " + codemod.args())
            + " (migrates " + migration.packageName() + " " + migration.from() + ")" + upgrade
            + "\nRuntime: " + recipe.runtime()
            + "\nSetup that was run:\n" + lines(recipe.setup());
    }

    private String lines(List<String> commands) {
        return commands.stream().map(command -> "- " + command).collect(Collectors.joining("\n"));
    }
}
