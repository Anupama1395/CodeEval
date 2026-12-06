package com.codeeval.analyzer.suite;

import com.codeeval.analyzer.analyzers.BuildConvention;
import com.codeeval.analyzer.analyzers.RepositoryAnalyzer;
import com.codeeval.analyzer.analyzers.TestConvention;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.util.List;

/** Used for languages without dedicated rules (Go, Rust, C++, ...). */
public class GenericSuite extends AnalyzerSuite {

    public GenericSuite(Clock clock) {
        super(clock);
    }

    @Override
    public String name() {
        return "Generic";
    }

    @Override
    protected List<RepositoryAnalyzer> createAnalyzers() {
        return standardAnalyzers(TestConvention.GENERIC, BuildConvention.GENERIC);
    }

    @Override
    protected List<String> suiteNotes(RepositorySnapshot repository, FileIndex files) {
        String language = repository.primaryLanguage() == null ? "unknown" : repository.primaryLanguage();
        return List.of("No dedicated rules for " + language + "; generic rules were used");
    }
}
