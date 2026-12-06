package com.codeeval.analyzer.suite;

import com.codeeval.analyzer.analyzers.ActivityAnalyzer;
import com.codeeval.analyzer.analyzers.BuildConvention;
import com.codeeval.analyzer.analyzers.CiAnalyzer;
import com.codeeval.analyzer.analyzers.CommunityAnalyzer;
import com.codeeval.analyzer.analyzers.DocumentationAnalyzer;
import com.codeeval.analyzer.analyzers.RepositoryAnalyzer;
import com.codeeval.analyzer.analyzers.StructureAnalyzer;
import com.codeeval.analyzer.analyzers.TestConvention;
import com.codeeval.analyzer.analyzers.TestingAnalyzer;
import com.codeeval.analyzer.model.EvaluationReport;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.util.List;

/**
 * A set of analyzers for one language ecosystem.
 * <ul>
 *   <li><b>Factory Method:</b> each subclass decides which analyzers to create in
 *       {@link #createAnalyzers()} (for example, Python test rules instead of JVM ones).</li>
 *   <li><b>Template Method:</b> {@link #analyze} is final and always runs the same steps:
 *       index files → run every analyzer → add notes → build the report.</li>
 * </ul>
 */
public abstract class AnalyzerSuite {

    protected final Clock clock;

    protected AnalyzerSuite(Clock clock) {
        this.clock = clock;
    }

    public abstract String name();

    /** Factory method. */
    protected abstract List<RepositoryAnalyzer> createAnalyzers();

    /** Hook: extra, ecosystem-specific observations. Default: none. */
    protected List<String> suiteNotes(RepositorySnapshot repository, FileIndex files) {
        return List.of();
    }

    /** Template method. */
    public final EvaluationReport analyze(String evaluationId, RepositorySnapshot repository) {
        FileIndex files = FileIndex.of(repository.paths());
        EvaluationReport.Builder report = EvaluationReport.builder()
                .evaluationId(evaluationId)
                .repository(repository.fullName())
                .suite(name())
                .language(repository.primaryLanguage());
        for (RepositoryAnalyzer analyzer : createAnalyzers()) {
            report.category(analyzer.analyze(repository, files));
        }
        if (repository.treeTruncated()) {
            report.note("Large repository: only the first " + files.size() + " paths were analyzed");
        }
        suiteNotes(repository, files).forEach(report::note);
        return report.build();
    }

    /** The six standard categories, configured with this ecosystem's conventions. */
    protected List<RepositoryAnalyzer> standardAnalyzers(TestConvention tests, BuildConvention build) {
        return List.of(
                new DocumentationAnalyzer(),
                new TestingAnalyzer(tests),
                new StructureAnalyzer(build),
                new CiAnalyzer(),
                new ActivityAnalyzer(clock),
                new CommunityAnalyzer());
    }
}
