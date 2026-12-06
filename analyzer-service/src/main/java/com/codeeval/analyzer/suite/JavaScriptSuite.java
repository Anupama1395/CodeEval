package com.codeeval.analyzer.suite;

import com.codeeval.analyzer.analyzers.BuildConvention;
import com.codeeval.analyzer.analyzers.RepositoryAnalyzer;
import com.codeeval.analyzer.analyzers.TestConvention;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.util.List;

public class JavaScriptSuite extends AnalyzerSuite {

    public JavaScriptSuite(Clock clock) {
        super(clock);
    }

    @Override
    public String name() {
        return "JavaScript/TypeScript";
    }

    @Override
    protected List<RepositoryAnalyzer> createAnalyzers() {
        return standardAnalyzers(TestConvention.JAVASCRIPT, BuildConvention.JAVASCRIPT);
    }

    @Override
    protected List<String> suiteNotes(RepositorySnapshot repository, FileIndex files) {
        if (files.hasRoot("package.json") && !files.hasRoot("package-lock.json", "yarn.lock", "pnpm-lock.yaml", "bun.lockb")) {
            return List.of("No lockfile: installs are not reproducible");
        }
        return List.of();
    }
}
