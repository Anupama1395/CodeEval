package com.codeeval.submission;

import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/evaluations")
public class EvaluationController {

    private final EvaluationRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    public EvaluationController(EvaluationRepository repository, KafkaTemplate<String, String> kafka, JsonMapper json) {
        this.repository = repository;
        this.kafka = kafka;
        this.json = json;
    }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody Map<String, String> body) {
        String url = body.get("repositoryUrl");
        if (url == null || url.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "repositoryUrl is required"));
        }
        Matcher m = Pattern.compile("https?://github\\.com/([\\w.-]+)/([\\w.-]+)").matcher(url.trim());
        if (!m.find()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not a GitHub URL"));
        }
        Evaluation e = new Evaluation();
        e.id = UUID.randomUUID().toString();
        e.repoUrl = url;
        e.owner = m.group(1);
        e.repo = m.group(2).replace(".git", "");
        e.status = "QUEUED";
        e.createdAt = Instant.now();
        repository.save(e);

        Map<String, Object> event = new HashMap<>();
        event.put("evaluationId", e.id);
        event.put("owner", e.owner);
        event.put("repo", e.repo);
        kafka.send("evaluation-requested", json.writeValueAsString(event));
        return ResponseEntity.accepted().body(e);
    }

    @GetMapping
    public List<Evaluation> list() {
        return repository.findTop50ByOrderByCreatedAtDesc();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Evaluation> get(@PathVariable String id) {
        return repository.findById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }
}
