package com.emu.codemodeval.agent.codemod;

import com.emu.codemodeval.agent.tools.ExecTool;
import com.emu.codemodeval.agent.tools.RunCodemodTool;
import com.emu.codemodeval.agent.tools.SandboxSession;
import com.emu.codemodeval.codemod.model.Codemod;
import com.emu.codemodeval.codemod.model.Migration;
import com.emu.codemodeval.engine.steps.setuprepos.model.SetupRecipe;
import com.emu.codemodeval.engine.steps.applycodemod.model.RunReport;
import com.emu.codemodeval.reports.model.Verdict;
import com.emu.codemodeval.repos.model.Repo;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

/**
 * An LLM agent that runs the codemod in a repo the setup agent already prepared, reruns the recipe's checks and
 * reports what happened.
 */
@Component
@RequiredArgsConstructor
public class CodemodAgent {

    public static final int MAX_CALLS = 15;

    private static final String SYSTEM = """
        You validate a codemod against one repository inside an isolated Linux sandbox. You cannot see
        the repo or the sandbox except through your tools: exec and runCodemod. Every statement in your
        report must come from output a tool returned. Never guess or assume what a command would print;
        run it. A report without tool calls is rejected.

        The repo is in %1$s and is already set up: the task lists the setup that was run and the checks
        that passed on it just now. Do not reinstall the runtime or repeat the setup.

        1. Call runCodemod once. If it errors or does not finish: verdict codemod_failed.
        2. If the task names a version to upgrade to, check whether the codemod already upgraded the
           package in package.json. If not, upgrade it with the repo's own package manager and
           reinstall. That is part of the migration, not an edit to the code.
        3. Run exactly the checks from the task, each as given. All pass: verdict passed. Any fails:
           verdict broke_repo.

        If the sandbox itself fails (e.g. the network drops) so you cannot tell, use verdict inconclusive.
        Do not edit the repo's code yourself; only the codemod may change it. In the summary, quote
        the error lines that decided the verdict.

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

    public RunReport run(Codemod codemod, Repo repo, SetupRecipe recipe, ExecTool exec, RunCodemodTool runCodemod) {
        try {
            return chat.prompt()
                .system(SYSTEM)
                .user(task(codemod, repo, recipe))
                .tools(exec, runCodemod)
                .call()
                .entity(RunReport.class);
        } catch (JacksonException e) {
            // the model ended without the JSON report (often after running out of tool calls)
            return new RunReport(repo.fullName(), Verdict.inconclusive, null, null,
                "agent did not return a report: " + e.getOriginalMessage());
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
            + "\nSetup that was run:\n" + lines(recipe.setup())
            + "\nChecks that passed before the codemod:\n" + lines(recipe.checks());
    }

    private String lines(List<String> commands) {
        return commands.stream().map(command -> "- " + command).collect(Collectors.joining("\n"));
    }
}
