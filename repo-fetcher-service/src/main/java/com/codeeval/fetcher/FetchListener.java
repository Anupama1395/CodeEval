package com.codeeval.fetcher;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;

@Component
public class FetchListener {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    public FetchListener(KafkaTemplate<String, String> kafka, JsonMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    @KafkaListener(topics = "evaluation-requested", groupId = "repo-fetcher")
    public void onRequested(String message) {
        Map<?, ?> request = json.readValue(message, Map.class);
        String id = (String) request.get("evaluationId");
        String owner = (String) request.get("owner");
        String repo = (String) request.get("repo");
        try {
            RestClient gh = RestClient.builder()
                    .baseUrl("https://api.github.com")
                    .defaultHeader("Accept", "application/vnd.github+json")
                    .build();
            Map<?, ?> info = gh.get().uri("/repos/" + owner + "/" + repo).retrieve().body(Map.class);
            Map<?, ?> languages = gh.get().uri("/repos/" + owner + "/" + repo + "/languages").retrieve().body(Map.class);
            Map<?, ?> tree = gh.get().uri("/repos/" + owner + "/" + repo + "/git/trees/" + info.get("default_branch") + "?recursive=1")
                    .retrieve().body(Map.class);
            List<String> paths = new ArrayList<>();
            for (Object o : (List<?>) tree.get("tree")) {
                paths.add((String) ((Map<?, ?>) o).get("path"));
            }
            String readme = "";
            try {
                readme = gh.get().uri("/repos/" + owner + "/" + repo + "/readme")
                        .header("Accept", "application/vnd.github.raw+json").retrieve().body(String.class);
            } catch (Exception ignored) {
            }
            List<?> commits = gh.get().uri("/repos/" + owner + "/" + repo + "/commits?per_page=30").retrieve().body(List.class);

            Map<String, Object> event = new HashMap<>();
            event.put("evaluationId", id);
            event.put("fullName", info.get("full_name"));
            event.put("language", info.get("language"));
            event.put("stars", info.get("stargazers_count"));
            event.put("license", info.get("license") == null ? null : ((Map<?, ?>) info.get("license")).get("spdx_id"));
            event.put("pushedAt", info.get("pushed_at"));
            event.put("languages", languages);
            event.put("paths", paths);
            event.put("readme", readme);
            event.put("commitCount", commits.size());
            kafka.send("repository-fetched", json.writeValueAsString(event));
        } catch (Exception e) {
            Map<String, Object> failed = new HashMap<>();
            failed.put("evaluationId", id);
            failed.put("reason", "Fetch failed");
            kafka.send("evaluation-failed", json.writeValueAsString(failed));
        }
    }
}
