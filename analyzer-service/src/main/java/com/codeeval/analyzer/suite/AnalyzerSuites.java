package com.codeeval.analyzer.suite;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Chooses the suite for a repository's primary language. Unknown languages get the generic suite. */
public class AnalyzerSuites {

    private final Map<String, AnalyzerSuite> byLanguage;
    private final AnalyzerSuite generic;

    public AnalyzerSuites(Clock clock) {
        AnalyzerSuite jvm = new JvmSuite(clock);
        AnalyzerSuite python = new PythonSuite(clock);
        AnalyzerSuite js = new JavaScriptSuite(clock);
        this.generic = new GenericSuite(clock);
        this.byLanguage = Map.of(
                "java", jvm, "kotlin", jvm, "groovy", jvm, "scala", jvm,
                "python", python, "jupyter notebook", python,
                "javascript", js, "typescript", js, "vue", js, "svelte", js);
    }

    public AnalyzerSuite forLanguage(String language) {
        if (language == null) return generic;
        return byLanguage.getOrDefault(language.toLowerCase(Locale.ROOT), generic);
    }

    public List<String> names() {
        return List.of("JVM (Java/Kotlin)", "Python", "JavaScript/TypeScript", "Generic");
    }
}
