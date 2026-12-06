package com.codeeval.analyzer.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnalysisRecordRepository extends JpaRepository<AnalysisRecord, String> {
    List<AnalysisRecord> findTop20ByOrderByAnalyzedAtDesc();
}
