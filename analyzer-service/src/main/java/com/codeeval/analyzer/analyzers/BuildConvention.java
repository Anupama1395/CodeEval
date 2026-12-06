package com.codeeval.analyzer.analyzers;

import java.util.List;

/** Build/dependency manifests, usual source folders and lint/format configs of an ecosystem. */
public record BuildConvention(String ecosystem, List<String> manifests, List<String> sourceRoots,
                              List<String> lintConfigPrefixes) {

    public static final BuildConvention JVM = new BuildConvention("JVM",
            List.of("pom.xml", "build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts", "build.sbt"),
            List.of("src/main/", "app/src/main/"),
            List.of(".editorconfig", "checkstyle", "config/", "pmd", "spotbugs", ".spotless", "detekt"));

    public static final BuildConvention PYTHON = new BuildConvention("Python",
            List.of("pyproject.toml", "setup.py", "setup.cfg", "requirements.txt", "pipfile", "environment.yml", "poetry.lock"),
            List.of("src/"),
            List.of(".flake8", "ruff.toml", ".ruff.toml", ".pylintrc", "mypy.ini", ".pre-commit-config", ".editorconfig", ".isort.cfg"));

    public static final BuildConvention JAVASCRIPT = new BuildConvention("JavaScript/TypeScript",
            List.of("package.json"),
            List.of("src/", "lib/", "app/", "pages/", "packages/"),
            List.of(".eslintrc", "eslint.config", ".prettierrc", "prettier.config", "tsconfig.json", "biome.json", ".editorconfig"));

    public static final BuildConvention GENERIC = new BuildConvention("Generic",
            List.of("makefile", "cmakelists.txt", "cargo.toml", "go.mod", "gemfile", "composer.json", "package.json",
                    "pom.xml", "build.gradle", "build.gradle.kts", "pyproject.toml", "setup.py", "requirements.txt",
                    "mix.exs", "pubspec.yaml", "package.swift", "meson.build"),
            List.of("src/", "lib/", "cmd/", "pkg/", "app/", "include/"),
            List.of(".editorconfig", ".pre-commit-config", ".clang-format", "rustfmt.toml", ".golangci", ".rubocop"));
}
