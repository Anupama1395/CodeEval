package com.codeeval.acceptance;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A fake GitHub REST API with three repositories, so acceptance tests are fast, repeatable and
 * do not use the real rate limit. It counts requests so tests can prove the cache works.
 * <ul>
 *   <li>acme/good-java: well documented, tested, CI, active, licensed</li>
 *   <li>acme/bare-python: one script, no README, no tests, old</li>
 *   <li>anything else: 404 Not Found</li>
 * </ul>
 */
final class StubGitHub {

    private final HttpServer server;
    private final Map<String, AtomicInteger> requests = new ConcurrentHashMap<>();

    StubGitHub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    int requestsFor(String repo) {
        return requests.getOrDefault(repo, new AtomicInteger()).get();
    }

    void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String[] parts = path.split("/");           // "", "repos", owner, repo, ...
        if (parts.length < 4 || !parts[1].equals("repos")) {
            send(exchange, 404, "{}");
            return;
        }
        String repo = parts[2] + "/" + parts[3];
        requests.computeIfAbsent(repo, k -> new AtomicInteger()).incrementAndGet();
        String rest = path.substring(("/repos/" + repo).length());
        String body = switch (repo) {
            case "acme/good-java" -> goodJava(rest);
            case "acme/bare-python" -> barePython(rest);
            default -> null;
        };
        if (body == null) {
            send(exchange, 404, "{\"message\":\"Not Found\"}");
        } else {
            send(exchange, 200, body);
        }
    }

    private static String goodJava(String rest) {
        Instant now = Instant.now();
        return switch (rest) {
            case "" -> """
                    {"name":"good-java","full_name":"acme/good-java","owner":{"login":"acme"},
                     "description":"A well maintained Spring Boot service","html_url":"https://github.com/acme/good-java",
                     "default_branch":"main","language":"Java","stargazers_count":420,"forks_count":31,"open_issues_count":4,
                     "license":{"spdx_id":"Apache-2.0"},"topics":["spring-boot","java"],"archived":false,
                     "created_at":"2023-01-01T00:00:00Z","pushed_at":"%s"}""".formatted(now.minus(Duration.ofDays(1)));
            case "/git/trees/main" -> tree("README.md", "LICENSE", "CONTRIBUTING.md", "CODE_OF_CONDUCT.md", ".gitignore",
                    ".editorconfig", "build.gradle", "gradlew", "settings.gradle", "Dockerfile", "codecov.yml", "docs",
                    "src", "src/main/java/acme/App.java", "src/main/java/acme/Service.java",
                    "src/test/java/acme/AppTest.java", "src/test/java/acme/ServiceTest.java",
                    ".github/workflows/ci.yml", ".github/workflows/release.yml", ".github/dependabot.yml",
                    ".github/ISSUE_TEMPLATE/bug.md");
            case "/readme" -> "# good-java\n\n" + "A production-ready example service with clear docs. ".repeat(40)
                    + "\n## Getting started\n```bash\n./gradlew bootRun\n```\n## Usage\nCall the API.\n";
            case "/languages" -> "{\"Java\":52000,\"Dockerfile\":300}";
            case "/commits" -> commits(now, 12, 4);
            default -> null;
        };
    }

    private static String barePython(String rest) {
        return switch (rest) {
            case "" -> """
                    {"name":"bare-python","full_name":"acme/bare-python","owner":{"login":"acme"},"description":null,
                     "default_branch":"master","language":"Python","stargazers_count":0,"forks_count":0,"open_issues_count":0,
                     "license":null,"topics":[],"archived":false,
                     "created_at":"2019-01-01T00:00:00Z","pushed_at":"2020-01-01T00:00:00Z"}""";
            case "/git/trees/master" -> tree("script.py", "requirements.txt");
            case "/languages" -> "{\"Python\":800}";
            case "/commits" -> commits(Instant.parse("2020-01-01T00:00:00Z"), 1, 1);
            default -> null;                          // no README → 404
        };
    }

    private static String tree(String... paths) {
        StringBuilder json = new StringBuilder("{\"truncated\":false,\"tree\":[");
        for (int i = 0; i < paths.length; i++) {
            boolean dir = !paths[i].contains(".") && !paths[i].equals("gradlew") && !paths[i].equals("Dockerfile")
                    && !paths[i].equals("LICENSE");
            json.append(i == 0 ? "" : ",").append("{\"path\":\"").append(paths[i]).append("\",\"type\":\"")
                    .append(dir ? "tree" : "blob").append("\"}");
        }
        return json.append("]}").toString();
    }

    private static String commits(Instant latest, int count, int authors) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            json.append(i == 0 ? "" : ",").append("""
                    {"sha":"%040d","author":{"login":"dev%d"},"commit":{"message":"Change %d","author":{"name":"Dev","date":"%s"}}}"""
                    .formatted(i, i % authors, i, latest.minus(Duration.ofDays(i))));
        }
        return json.append("]").toString();
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", status == 200 && !body.startsWith("{") && !body.startsWith("[")
                ? "text/plain" : "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
