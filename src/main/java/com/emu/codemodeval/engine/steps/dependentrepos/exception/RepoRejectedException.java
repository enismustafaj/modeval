package com.emu.codemodeval.engine.steps.dependentrepos.exception;

/** A cloned repo failed the screen, e.g. it has no lockfile. The message is the reason. */
public class RepoRejectedException extends RuntimeException {

    public RepoRejectedException(String reason) {
        super(reason);
    }
}
