package com.codeeval.analyzer.suite;

import com.codeeval.analyzer.analyzers.BuildConvention;
import com.codeeval.analyzer.analyzers.RepositoryAnalyzer;
import com.codeeval.analyzer.analyzers.TestConvention;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.RepositorySnapshot;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

public class JvmSuite extends AnalyzerSuite {

    public JvmSuite(Clock clock) {
        super(clock);
    }

    @Override
    public String name() {
        return "JVM (Java/Kotlin)";
    }

    @Override
    protected List<RepositoryAnalyzer> createAnalyzers() {
        return standardAnalyzers(TestConvention.JVM, BuildConvention.JVM);
    }

    @Override
    protected List<String> suiteNotes(RepositorySnapshot repository, FileIndex files) {
        List<String> notes = new ArrayList<>();
        if ((files.hasRoot("build.gradle", "build.gradle.kts") && !files.hasRoot("gradlew"))
                || (files.hasRoot("pom.xml") && !files.hasRoot("mvnw"))) {
            notes.add("No Gradle/Maven wrapper: builds depend on a locally installed tool version");
        }
        return notes;
    }
}
