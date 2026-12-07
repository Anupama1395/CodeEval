package com.codeeval.acceptance;

import com.codeeval.analyzer.AnalyzerApplication;
import com.codeeval.events.EvaluationCompleted;
import com.codeeval.events.EventMapper;
import com.codeeval.events.Topics;
import com.codeeval.fetcher.RepoFetcherApplication;
import com.codeeval.notification.NotificationServiceApplication;
import com.codeeval.submission.SubmissionServiceApplication;
import com.sun.net.httpserver.HttpServer;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Acceptance tests (Given / When / Then) for the whole distributed system: the four real
 * Spring Boot services, real Kafka messaging (embedded broker) and a stub GitHub API.
 */
@EmbeddedKafka(partitions = 1, topics = {
        Topics.EVALUATION_REQUESTED, Topics.REPOSITORY_FETCHED, Topics.EVALUATION_COMPLETED, Topics.EVALUATION_FAILED,
        "codeeval.evaluation.requested.DLT", "codeeval.repository.fetched.DLT",
        "codeeval.evaluation.completed.DLT", "codeeval.evaluation.failed.DLT"})
class CodeEvalAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static EmbeddedKafkaBroker kafka;
    private static StubGitHub github;
    private static ConfigurableApplicationContext submission;
    private static ConfigurableApplicationContext fetcher;
    private static ConfigurableApplicationContext analyzer;
    private static ConfigurableApplicationContext notifier;

    @BeforeAll
    static void startSystem(EmbeddedKafkaBroker broker) throws Exception {
        kafka = broker;
        github = new StubGitHub();
        String[] common = {
                "--server.port=0",
                "--spring.main.banner-mode=off",
                "--spring.kafka.bootstrap-servers=" + broker.getBrokersAsString(),
                "--codeeval.kafka.partitions=1",
                "--codeeval.kafka.retry-interval=100ms"};
        analyzer = start(AnalyzerApplication.class, AnalyzerApplication.CONFIG_NAME, common, "analyzer");
        fetcher = start(RepoFetcherApplication.class, RepoFetcherApplication.CONFIG_NAME, common, "fetcher",
                "--codeeval.github.base-url=" + github.baseUrl(), "--codeeval.github.retry-backoff=10ms");
        submission = start(SubmissionServiceApplication.class, SubmissionServiceApplication.CONFIG_NAME, common, "submission");
        notifier = start(NotificationServiceApplication.class, NotificationServiceApplication.CONFIG_NAME, common, "notification",
                "--codeeval.notification.retry-backoff=10ms");
    }

    @AfterAll
    static void stopSystem() {
        for (ConfigurableApplicationContext ctx : new ConfigurableApplicationContext[]{notifier, submission, fetcher, analyzer}) {
            if (ctx != null) ctx.close();
        }
        if (github != null) github.stop();
    }

    private static ConfigurableApplicationContext start(Class<?> app, String configName, String[] common, String db,
                                                        String... extra) {
        String[] args = new String[common.length + extra.length + 1];
        System.arraycopy(common, 0, args, 0, common.length);
        System.arraycopy(extra, 0, args, common.length, extra.length);
        args[args.length - 1] = "--spring.datasource.url=jdbc:h2:mem:" + db + "-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        return new SpringApplicationBuilder(app).properties("spring.config.name=" + configName).run(args);
    }

    // ---------------------------------------------------------------- helpers

    private static String url(ConfigurableApplicationContext service, String path) {
        return "http://localhost:" + service.getEnvironment().getProperty("local.server.port") + path;
    }

    private static HttpResponse<String> post(String repositoryUrl) throws Exception {
        String body = JSON.writeValueAsString(Map.of("repositoryUrl", repositoryUrl));
        return HTTP.send(HttpRequest.newBuilder(URI.create(url(submission, "/api/evaluations")))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode getJson(String url) throws Exception {
        HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s", url).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    /** Polls the public API until the evaluation reaches COMPLETED or FAILED. */
    private static JsonNode awaitFinished(String id) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (System.nanoTime() < deadline) {
            JsonNode evaluation = getJson(url(submission, "/api/evaluations/" + id));
            String status = evaluation.path("status").asString();
            if (status.equals("COMPLETED") || status.equals("FAILED")) return evaluation;
            Thread.sleep(200);
        }
        throw new AssertionError("Evaluation " + id + " did not finish in 60 s");
    }

    private static HttpResponse<String> postJson(String url, String json) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Waits until a webhook body containing {@code text} has arrived. */
    private static String awaitBody(List<String> bodies, String text) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            for (String body : bodies) if (body.contains(text)) return body;
            Thread.sleep(100);
        }
        throw new AssertionError("No webhook call containing " + text + " in " + bodies);
    }

    private static String submitAndGetId(String repositoryUrl) throws Exception {
        HttpResponse<String> response = post(repositoryUrl);
        assertThat(response.statusCode()).isIn(200, 202);
        return JSON.readTree(response.body()).path("id").asString();
    }

    // ---------------------------------------------------------------- scenarios

    @Test
    @DisplayName("A well-maintained Java repository flows through all three services and gets an A")
    void wellMaintainedJavaRepository() throws Exception {
        // Given a public Java repository with docs, tests, CI and recent activity
        String repository = "https://github.com/acme/good-java";

        // When a user submits it through the REST API
        HttpResponse<String> response = post(repository);

        // Then the request is accepted at once (asynchronous processing) with a Location header
        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).contains("/api/evaluations/"));
        String id = JSON.readTree(response.body()).path("id").asString();

        // And it is eventually COMPLETED with an A, scored by the JVM rule suite in six categories
        JsonNode result = awaitFinished(id);
        assertThat(result.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(result.path("grade").asString()).isEqualTo("A");
        assertThat(result.path("suite").asString()).isEqualTo("JVM (Java/Kotlin)");
        assertThat(result.path("stars").asInt()).isEqualTo(420);
        assertThat(result.path("categories").size()).isEqualTo(6);

        // And the analyzer keeps its own copy of the report (each service owns its data)
        JsonNode stored = getJson(url(analyzer, "/api/analyses/" + id));
        assertThat(stored.path("overallScore").asDouble()).isEqualTo(result.path("overallScore").asDouble());
    }

    @Test
    @DisplayName("A bare Python script gets a low grade, Python rules and concrete recommendations")
    void barePythonRepository() throws Exception {
        // Given a Python repository with no README, tests, CI or recent commits
        // When it is evaluated
        JsonNode result = awaitFinished(submitAndGetId("acme/bare-python"));

        // Then it completes with a failing grade and advice, judged by the Python suite
        assertThat(result.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(result.path("grade").asString()).isIn("D", "F");
        assertThat(result.path("suite").asString()).isEqualTo("Python");
        assertThat(result.path("categories").get(0).path("recommendations").toString()).contains("Add a README");
        assertThat(result.path("notes").toString()).contains("pyproject.toml");
    }

    @Test
    @DisplayName("A repository that does not exist fails in the fetch stage with a clear reason")
    void missingRepository() throws Exception {
        // Given a repository that GitHub does not know
        // When it is submitted
        JsonNode result = awaitFinished(submitAndGetId("https://github.com/acme/does-not-exist"));

        // Then the fetcher reports the failure and the submission service shows it
        assertThat(result.path("status").asString()).isEqualTo("FAILED");
        assertThat(result.path("failedStage").asString()).isEqualTo("FETCH");
        assertThat(result.path("failureReason").asString()).contains("not found");
    }

    @Test
    @DisplayName("An invalid URL is rejected with 400 and is never sent to Kafka")
    void invalidUrl() throws Exception {
        long before = getJson(url(submission, "/api/evaluations")).size();

        // When a non-GitHub URL is submitted
        HttpResponse<String> response = post("https://gitlab.com/acme/app");

        // Then the API answers with a problem detail and nothing is stored
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(response.body()).path("errors").toString()).contains("github.com");
        assertThat(getJson(url(submission, "/api/evaluations")).size()).isEqualTo(before);
    }

    @Test
    @DisplayName("Evaluating the same repository again is answered from the fetcher's cache (Proxy)")
    void secondEvaluationUsesTheCache() throws Exception {
        // Given the repository has been evaluated once
        awaitFinished(submitAndGetId("acme/good-java"));
        int gitHubCallsBefore = github.requestsFor("acme/good-java");

        // When it is evaluated again
        JsonNode again = awaitFinished(submitAndGetId("acme/good-java"));

        // Then GitHub is not called again and the result says it came from the cache
        assertThat(again.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(again.path("fromCache").asBoolean()).isTrue();
        assertThat(github.requestsFor("acme/good-java")).isEqualTo(gitHubCallsBefore);
        assertThat(getJson(url(fetcher, "/api/github/cache")).path("hits").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("A redelivered event is ignored and an unreadable message goes to the dead-letter topic")
    void duplicatesAndPoisonMessages() throws Exception {
        // Given a completed evaluation
        String id = submitAndGetId("acme/bare-python");
        JsonNode original = awaitFinished(id);

        Map<String, Object> producerProps = KafkaTestUtils.producerProps(kafka);
        producerProps.put("key.serializer", StringSerializer.class);
        producerProps.put("value.serializer", StringSerializer.class);
        KafkaTemplate<String, String> template = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(producerProps));

        // When Kafka delivers the same EvaluationCompleted event again (same event id, altered grade)
        EvaluationCompleted stored = EventMapper.INSTANCE.read(
                getJson(url(analyzer, "/api/analyses/" + id)).toString(), EvaluationCompleted.class);
        EvaluationCompleted tampered = new EvaluationCompleted(stored.eventId(), id, stored.fullName(), stored.suite(),
                stored.primaryLanguage(), 99.0, "A", stored.categories(), stored.notes(), stored.occurredAt());
        template.send(Topics.EVALUATION_COMPLETED, id, EventMapper.INSTANCE.write(tampered)).get();

        // And a message that is not valid JSON is published
        template.send(new ProducerRecord<>(Topics.EVALUATION_COMPLETED, "poison", "{this is not json")).get();

        // Then the unreadable message ends up on the dead-letter topic, once for each service that
        // consumes the topic (submission-service and notification-service), and blocks neither
        Map<String, Object> consumerProps = KafkaTestUtils.consumerProps(kafka, "dlt-check", false);
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (Consumer<String, String> dlt = new DefaultKafkaConsumerFactory<>(consumerProps, new StringDeserializer(),
                new StringDeserializer()).createConsumer()) {
            kafka.consumeFromAnEmbeddedTopic(dlt, Topics.deadLetter(Topics.EVALUATION_COMPLETED));
            List<String> dead = new ArrayList<>();
            long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (dead.size() < 2 && System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> record : dlt.poll(Duration.ofMillis(500))) dead.add(record.value());
            }
            assertThat(dead).containsExactly("{this is not json", "{this is not json");
        }

        // And the duplicate did not change the stored result
        JsonNode after = getJson(url(submission, "/api/evaluations/" + id));
        assertThat(after.path("grade").asString()).isEqualTo(original.path("grade").asString());
        assertThat(after.path("overallScore").asDouble()).isEqualTo(original.path("overallScore").asDouble());
        template.destroy();
    }

    @Test
    @DisplayName("The REST API exposes a leaderboard and statistics")
    void leaderboardAndStats() throws Exception {
        awaitFinished(submitAndGetId("acme/good-java"));

        JsonNode board = getJson(url(submission, "/api/evaluations/leaderboard"));
        JsonNode stats = getJson(url(submission, "/api/evaluations/stats"));
        JsonNode rubric = getJson(url(analyzer, "/api/rubric"));

        assertThat(board.get(0).path("repository").asString()).isEqualTo("acme/good-java");
        assertThat(stats.path("byStatus").path("COMPLETED").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(rubric.path("categories").size()).isEqualTo(6);
    }

    @Test
    @DisplayName("A fourth service notifies webhook subscribers of the outcomes that match their rules")
    void subscribersAreNotifiedThroughTheNotificationService() throws Exception {
        // Given a webhook receiver (standing in for Slack) with two subscriptions:
        // every outcome as JSON, and only failures or low grades for acme/* in Slack format
        List<String> allOutcomes = new CopyOnWriteArrayList<>();
        List<String> slackAlerts = new CopyOnWriteArrayList<>();
        HttpServer hooks = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        hooks.createContext("/all", ex -> {
            allOutcomes.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.sendResponseHeaders(200, -1);
            ex.close();
        });
        hooks.createContext("/slack", ex -> {
            slackAlerts.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.sendResponseHeaders(200, -1);
            ex.close();
        });
        hooks.start();
        try {
            String base = "http://localhost:" + hooks.getAddress().getPort();
            assertThat(postJson(url(notifier, "/api/subscriptions"),
                    "{\"targetUrl\":\"" + base + "/all\",\"format\":\"JSON\"}").statusCode()).isEqualTo(201);
            assertThat(postJson(url(notifier, "/api/subscriptions"), "{\"targetUrl\":\"" + base
                    + "/slack\",\"format\":\"SLACK\",\"repositoryFilter\":\"acme/*\",\"notifyOn\":\"LOW_GRADES\"}")
                    .statusCode()).isEqualTo(201);

            // When a good repository and a missing repository are evaluated
            String good = submitAndGetId("acme/good-java");
            String missing = submitAndGetId("acme/no-such-repo");
            awaitFinished(good);
            awaitFinished(missing);

            // Then the JSON subscriber hears about both outcomes
            JsonNode goodNote = JSON.readTree(awaitBody(allOutcomes, good));
            assertThat(goodNote.path("kind").asString()).isEqualTo("COMPLETED");
            assertThat(goodNote.path("grade").asString()).isEqualTo("A");
            JsonNode failedNote = JSON.readTree(awaitBody(allOutcomes, missing));
            assertThat(failedNote.path("kind").asString()).isEqualTo("FAILED");
            assertThat(failedNote.path("title").asString()).isEqualTo("Evaluation of acme/no-such-repo failed");

            // And the Slack subscriber gets the failure in Slack's format, but not the A grade
            String alert = awaitBody(slackAlerts, missing);
            assertThat(JSON.readTree(alert).path("text").asString()).startsWith("*[FAILED] Evaluation of acme/no-such-repo failed*");
            assertThat(slackAlerts).noneMatch(body -> body.contains(good));

            // And the notification history records every delivery
            JsonNode history = getJson(url(notifier, "/api/notifications?evaluationId=" + missing));
            assertThat(history.get(0).path("deliveries").toString()).contains("webhook/slack", "SENT");
        } finally {
            hooks.stop(0);
        }
    }
}
