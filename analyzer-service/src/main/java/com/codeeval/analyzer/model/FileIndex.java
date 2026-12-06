package com.codeeval.analyzer.model;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Fast, case-insensitive questions about a repository's file list ("is there a LICENSE at the
 * root?", "how many test files?"). Directories end with "/".
 */
public final class FileIndex {

    private final List<String> paths;
    private final Set<String> rootEntries;

    private FileIndex(List<String> paths) {
        this.paths = paths.stream().map(p -> p.toLowerCase(Locale.ROOT)).toList();
        this.rootEntries = this.paths.stream()
                .filter(p -> !p.substring(0, p.endsWith("/") ? p.length() - 1 : p.length()).contains("/"))
                .map(p -> p.endsWith("/") ? p.substring(0, p.length() - 1) : p)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static FileIndex of(List<String> paths) {
        return new FileIndex(paths);
    }

    /** A file or folder with one of these names exists at the repository root. */
    public boolean hasRoot(String... names) {
        for (String name : names) {
            if (rootEntries.contains(name.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    /** A root entry starts with the prefix, e.g. "license" matches LICENSE, LICENSE.md, license.txt. */
    public boolean hasRootStartingWith(String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return rootEntries.stream().anyMatch(e -> e.startsWith(p));
    }

    /** A file whose name (last path segment) starts with the prefix exists anywhere. */
    public boolean hasFileNamedStartingWith(String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return paths.stream().anyMatch(path -> fileName(path).startsWith(p));
    }

    public boolean anyStartsWith(String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return paths.stream().anyMatch(path -> path.startsWith(p));
    }

    public boolean any(Predicate<String> condition) {
        return paths.stream().anyMatch(condition);
    }

    public long count(Predicate<String> condition) {
        return paths.stream().filter(condition).count();
    }

    public int rootEntryCount() {
        return rootEntries.size();
    }

    public int size() {
        return paths.size();
    }

    public static String fileName(String path) {
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        return p.substring(p.lastIndexOf('/') + 1);
    }
}
