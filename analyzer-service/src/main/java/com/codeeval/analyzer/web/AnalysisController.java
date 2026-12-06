package com.codeeval.analyzer.web;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.persistence.AnalysisRecordRepository;
import com.codeeval.analyzer.suite.AnalyzerSuites;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EventMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Read-only REST API of the analyzer: its scoring rubric and its stored reports. */
@RestController
@RequestMapping("/api")
public class AnalysisController {

    public record AnalysisSummary(String evaluationId, String repository, String suite, double overallScore,
                                  String grade, String analyzedAt) {
    }

    private final AnalysisRecordRepository records;
    private final AnalyzerSuites suites;

    public AnalysisController(AnalysisRecordRepository records, AnalyzerSuites suites) {
        this.records = records;
        this.suites = suites;
    }

    @GetMapping("/rubric")
    public Map<String, Object> rubric() {
        List<Map<String, Object>> categories = Arrays.stream(Category.values())
                .map(c -> Map.<String, Object>of("category", c.label(), "weight", c.weight()))
                .toList();
        return Map.of("categories", categories, "suites", suites.names(),
                "grades", Map.of("A", 85, "B", 70, "C", 55, "D", 40, "F", 0));
    }

    @GetMapping("/analyses")
    public List<AnalysisSummary> recent() {
        return records.findTop20ByOrderByAnalyzedAtDesc().stream()
                .map(r -> new AnalysisSummary(r.getEvaluationId(), r.getRepository(), r.getSuite(), r.getOverallScore(),
                        r.getGrade(), r.getAnalyzedAt().toString()))
                .toList();
    }

    @GetMapping("/analyses/{evaluationId}")
    public ResponseEntity<EvaluationCompleted> analysis(@PathVariable String evaluationId) {
        return records.findById(evaluationId)
                .map(r -> ResponseEntity.ok(EventMapper.INSTANCE.read(r.getReportJson(), EvaluationCompleted.class)))
                .orElse(ResponseEntity.notFound().build());
    }
}
