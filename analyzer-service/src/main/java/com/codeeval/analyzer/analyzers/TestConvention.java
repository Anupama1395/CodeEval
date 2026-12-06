package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.FileIndex;

import java.util.function.Predicate;

/** How a language ecosystem names test files and configures its test framework. */
public record TestConvention(String ecosystem, Predicate<String> isTestFile, Predicate<String> isSourceFile,
                             String setupDescription, Predicate<FileIndex> hasSetup) {

    private static boolean ext(String path, String... extensions) {
        for (String e : extensions) if (path.endsWith(e)) return true;
        return false;
    }

    public static final TestConvention JVM = new TestConvention("JVM",
            p -> ext(p, ".java", ".kt", ".groovy", ".scala") && (p.contains("src/test/") || p.contains("src/integrationtest/")),
            p -> ext(p, ".java", ".kt", ".groovy", ".scala") && !p.contains("src/test/"),
            "Maven/Gradle test layout (src/test)",
            f -> f.any(p -> p.contains("src/test/")));

    public static final TestConvention PYTHON = new TestConvention("Python",
            p -> p.endsWith(".py") && (FileIndex.fileName(p).startsWith("test_") || p.endsWith("_test.py")
                    || p.startsWith("tests/") || p.contains("/tests/")),
            p -> p.endsWith(".py") && !FileIndex.fileName(p).startsWith("test_") && !p.contains("tests/"),
            "pytest/tox configuration",
            f -> f.hasRoot("pytest.ini", "tox.ini", "noxfile.py") || f.any(p -> p.endsWith("conftest.py")));

    public static final TestConvention JAVASCRIPT = new TestConvention("JavaScript/TypeScript",
            p -> ext(p, ".js", ".jsx", ".ts", ".tsx", ".mjs", ".vue")
                    && (p.contains(".test.") || p.contains(".spec.") || p.contains("__tests__/") || p.startsWith("test/")),
            p -> ext(p, ".js", ".jsx", ".ts", ".tsx", ".mjs", ".vue") && !p.contains(".test.") && !p.contains(".spec.")
                    && !p.contains("node_modules/"),
            "Jest/Vitest/Mocha/Playwright configuration",
            f -> f.hasRootStartingWith("jest.config") || f.hasRootStartingWith("vitest.config")
                    || f.hasRootStartingWith("karma.conf") || f.hasRootStartingWith(".mocharc")
                    || f.hasRootStartingWith("playwright.config") || f.hasRootStartingWith("cypress"));

    public static final TestConvention GENERIC = new TestConvention("Generic",
            p -> !p.endsWith("/") && (p.contains("/test/") || p.contains("/tests/") || p.startsWith("test/")
                    || p.startsWith("tests/") || FileIndex.fileName(p).contains("test")),
            p -> !p.endsWith("/") && ext(p, ".c", ".cpp", ".h", ".go", ".rs", ".rb", ".php", ".cs", ".swift",
                    ".java", ".py", ".js", ".ts", ".kt", ".scala", ".ex", ".hs", ".dart", ".lua", ".r", ".jl"),
            "a test folder (test/ or tests/)",
            f -> f.hasRoot("test", "tests", "spec"));
}
