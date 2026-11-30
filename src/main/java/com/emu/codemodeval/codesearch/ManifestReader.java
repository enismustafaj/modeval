package com.emu.codemodeval.codesearch;

import com.emu.codemodeval.codemod.model.Ecosystem;
import java.util.List;
import java.util.Optional;

/**
 * How one ecosystem declares dependencies: what to search for, and how to read the declared version from a manifest.
 * Add one {@code @Component} per ecosystem; {@link CodeSearchDependentsIndex} picks it.
 */
interface ManifestReader {

    Ecosystem ecosystem();

    /** GitHub code search queries that find manifests mentioning the package. A coarse filter; {@link #requirement} decides. */
    List<String> queries(String packageName);

    /** The version the manifest declares for the package, e.g. "^14.2.0" or "3.2.0"; empty if it doesn't declare it. */
    Optional<String> requirement(String manifest, String packageName);
}
