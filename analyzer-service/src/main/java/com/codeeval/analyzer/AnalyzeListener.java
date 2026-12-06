package com.codeeval.analyzer;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Component
public class AnalyzeListener {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    public AnalyzeListener(KafkaTemplate<String, String> kafka, JsonMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    @KafkaListener(topics = "repository-fetched", groupId = "analyzer")
    public void onFetched(String message) {
        try {
            Map<?, ?> repo = json.readValue(message, Map.class);
            List<?> paths = (List<?>) repo.get("paths");
            String readme = (String) repo.get("readme");
            String lang = (String) repo.get("language");

            // documentation
            int doc = 0;
            if (readme != null && !readme.isEmpty()) doc += 40;
            if (readme != null && readme.length() > 1500) doc += 20;
            if (readme != null && readme.toLowerCase().contains("install")) doc += 20;
            if (readme != null && readme.toLowerCase().contains("usage")) doc += 20;

            // tests
            int tests = 0;
            int testFiles = 0;
            for (Object p : paths) {
                String s = ((String) p).toLowerCase();
                if ("Java".equals(lang) && s.contains("src/test/")) testFiles++;
                else if ("Python".equals(lang) && (s.contains("test_") || s.startsWith("tests/"))) testFiles++;
                else if ("JavaScript".equals(lang) && (s.contains(".test.") || s.contains(".spec."))) testFiles++;
                else if (s.contains("test")) testFiles++;
            }
            if (testFiles > 0) tests += 50;
            if (testFiles > 10) tests += 50;

            // structure
            int structure = 0;
            if (paths.contains(".gitignore")) structure += 30;
            if (paths.contains("pom.xml") || paths.contains("build.gradle") || paths.contains("package.json")
                    || paths.contains("requirements.txt") || paths.contains("pyproject.toml")) structure += 40;
            if (paths.stream().anyMatch(p -> ((String) p).startsWith("src/"))) structure += 30;

            // ci
            int ci = 0;
            if (paths.stream().anyMatch(p -> ((String) p).startsWith(".github/workflows/"))) ci = 100;

            // activity
            int activity = 0;
            String pushed = (String) repo.get("pushedAt");
            if (pushed != null) {
                long days = Duration.between(Instant.parse(pushed), Instant.now()).toDays();
                if (days < 30) activity = 100;
                else if (days < 365) activity = 50;
                else activity = 10;
            }

            // community
            int community = 0;
            if (repo.get("license") != null) community += 50;
            if (paths.contains("CONTRIBUTING.md")) community += 50;

            double score = doc * 0.2 + tests * 0.25 + structure * 0.15 + ci * 0.15 + activity * 0.15 + community * 0.1;
            String grade = score >= 85 ? "A" : score >= 70 ? "B" : score >= 55 ? "C" : score >= 40 ? "D" : "F";

            Map<String, Object> result = new HashMap<>();
            result.put("evaluationId", repo.get("evaluationId"));
            result.put("score", Math.round(score * 10) / 10.0);
            result.put("grade", grade);
            result.put("documentation", doc);
            result.put("testing", tests);
            result.put("structure", structure);
            result.put("ci", ci);
            result.put("activity", activity);
            result.put("community", community);
            kafka.send("evaluation-completed", json.writeValueAsString(result));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
