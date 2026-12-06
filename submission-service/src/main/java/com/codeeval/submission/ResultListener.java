package com.codeeval.submission;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Component
public class ResultListener {

    private final EvaluationRepository repository;
    private final JsonMapper json;

    public ResultListener(EvaluationRepository repository, JsonMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @KafkaListener(topics = "repository-fetched", groupId = "submission-service")
    public void onFetched(String message) {
        try {
            Map<?, ?> event = json.readValue(message, Map.class);
            Evaluation e = repository.findById((String) event.get("evaluationId")).orElseThrow();
            e.status = "ANALYZING";
            repository.save(e);
        } catch (Exception ex) {
            System.out.println("could not update: " + ex.getMessage());
        }
    }

    @KafkaListener(topics = "evaluation-completed", groupId = "submission-service")
    public void onCompleted(String message) {
        try {
            Map<?, ?> event = json.readValue(message, Map.class);
            Evaluation e = repository.findById((String) event.get("evaluationId")).orElseThrow();
            e.status = "COMPLETED";
            e.score = ((Number) event.get("score")).doubleValue();
            e.grade = (String) event.get("grade");
            e.resultJson = message;
            repository.save(e);
        } catch (Exception ex) {
            System.out.println("could not update: " + ex.getMessage());
        }
    }

    @KafkaListener(topics = "evaluation-failed", groupId = "submission-service")
    public void onFailed(String message) {
        try {
            Map<?, ?> event = json.readValue(message, Map.class);
            Evaluation e = repository.findById((String) event.get("evaluationId")).orElseThrow();
            e.status = "FAILED";
            e.error = (String) event.get("reason");
            repository.save(e);
        } catch (Exception ex) {
            System.out.println("could not update: " + ex.getMessage());
        }
    }
}
