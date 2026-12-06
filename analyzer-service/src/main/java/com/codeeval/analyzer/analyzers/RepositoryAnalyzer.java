package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;

/** Strategy: one way of scoring one quality category. */
public interface RepositoryAnalyzer {

    CategoryResult analyze(RepositorySnapshot repository, FileIndex files);
}
