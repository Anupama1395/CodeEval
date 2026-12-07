package com.codeeval.submission.web;

import com.codeeval.submission.application.EvaluationFacade;
import com.codeeval.submission.application.EvaluationView;
import com.codeeval.submission.application.InsightsCalculator;
import com.codeeval.submission.application.PipelineActivity;
import com.codeeval.submission.domain.EvaluationStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * CodeEval's custom REST API.
 * <pre>
 * POST /api/evaluations              {"repositoryUrl": "..."} → 202 Accepted (new) or 200 OK (already running)
 * GET  /api/evaluations[?status=X]   recent evaluations
 * GET  /api/evaluations/{id}         one evaluation with its full report
 * GET  /api/evaluations/leaderboard  best score per repository
 * GET  /api/evaluations/stats        counts per status and average score
 * GET  /api/evaluations/insights     grades, category averages, languages, score trend, common advice
 * GET  /api/evaluations/activity[?limit=50&amp;afterId=N]   the live Kafka pipeline feed, newest first
 * GET  /api/evaluations/{id}/trace   one evaluation's Kafka messages, oldest first
 * </pre>
 */
@RestController
@RequestMapping("/api/evaluations")
public class EvaluationController {

    private final EvaluationFacade facade;

    public EvaluationController(EvaluationFacade facade) {
        this.facade = facade;
    }

    @PostMapping
    public ResponseEntity<EvaluationView> submit(@RequestBody SubmitRequest request) {
        EvaluationFacade.SubmitResult result = facade.submit(request.repositoryUrl());
        if (!result.created()) {
            return ResponseEntity.ok(result.evaluation());
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(result.evaluation().id()).toUri();
        return ResponseEntity.accepted().location(location).body(result.evaluation());
    }

    @GetMapping
    public List<EvaluationView> recent(@RequestParam(required = false) EvaluationStatus status) {
        return facade.recent(status);
    }

    @GetMapping("/{id}")
    public EvaluationView get(@PathVariable String id) {
        return facade.get(id);
    }

    @GetMapping("/leaderboard")
    public List<EvaluationView> leaderboard(@RequestParam(defaultValue = "10") int size) {
        return facade.leaderboard(Math.clamp(size, 1, 50));
    }

    @GetMapping("/activity")
    public PipelineActivity.Summary activity(@RequestParam(defaultValue = "50") int limit,
                                             @RequestParam(required = false) Long afterId) {
        return facade.activity(limit, afterId);
    }

    @GetMapping("/{id}/trace")
    public List<PipelineActivity.Entry> trace(@PathVariable String id) {
        return facade.trace(id);
    }

    @GetMapping("/insights")
    public InsightsCalculator.Insights insights() {
        return facade.insights();
    }

    @GetMapping("/stats")
    public EvaluationFacade.Stats stats() {
        return facade.stats();
    }
}
