package com.codeeval.analyzer.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/** The analyzer's own history of reports (owned only by this service). */
@Entity
@Table(name = "analysis_records")
public class AnalysisRecord {

    @Id
    private String evaluationId;
    private String repository;
    private String suite;
    private String language;
    private double overallScore;
    private String grade;
    @Lob
    @Column(columnDefinition = "CLOB")
    private String reportJson;
    private Instant analyzedAt;

    protected AnalysisRecord() {
    }

    public AnalysisRecord(String evaluationId, String repository, String suite, String language, double overallScore,
                          String grade, String reportJson, Instant analyzedAt) {
        this.evaluationId = evaluationId;
        this.repository = repository;
        this.suite = suite;
        this.language = language;
        this.overallScore = overallScore;
        this.grade = grade;
        this.reportJson = reportJson;
        this.analyzedAt = analyzedAt;
    }

    public String getEvaluationId() { return evaluationId; }
    public String getRepository() { return repository; }
    public String getSuite() { return suite; }
    public String getLanguage() { return language; }
    public double getOverallScore() { return overallScore; }
    public String getGrade() { return grade; }
    public String getReportJson() { return reportJson; }
    public Instant getAnalyzedAt() { return analyzedAt; }
}
