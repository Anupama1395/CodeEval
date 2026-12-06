package com.codeeval.analyzer.suite;

import com.codeeval.analyzer.analyzers.BuildConvention;
import com.codeeval.analyzer.analyzers.RepositoryAnalyzer;
import com.codeeval.analyzer.analyzers.TestConvention;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.util.List;

public class PythonSuite extends AnalyzerSuite {

    public PythonSuite(Clock clock) {
        super(clock);
    }

    @Override
    public String name() {
        return "Python";
    }

    @Override
    protected List<RepositoryAnalyzer> createAnalyzers() {
        return standardAnalyzers(TestConvention.PYTHON, BuildConvention.PYTHON);
    }

    @Override
    protected List<String> suiteNotes(RepositorySnapshot repository, FileIndex files) {
        if (files.hasRoot("requirements.txt") && !files.hasRoot("pyproject.toml")) {
            return List.of("Consider a pyproject.toml (PEP 621) to declare the package and its tools");
        }
        return List.of();
    }
}
