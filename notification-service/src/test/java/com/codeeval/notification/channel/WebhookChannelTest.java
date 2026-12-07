package com.codeeval.notification.channel;

import com.codeeval.notification.channel.format.DiscordFormat;
import com.codeeval.notification.channel.format.JsonFormat;
import com.codeeval.notification.channel.format.SlackFormat;
import com.codeeval.notification.channel.sender.HttpMessageSender;
import com.codeeval.notification.domain.Notification;
import com.codeeval.notification.support.Samples;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** Bridge pattern: the same channel with different formats, against a real HTTP server. */
class WebhookChannelTest {

    private HttpServer server;
    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private final HttpMessageSender sender = new HttpMessageSender(Duration.ofSeconds(2));
    private final Notification notification = Samples.FACTORY.completed(Samples.completed("e1", "acme/app", "B", 78.4));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/ok", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.createContext("/broken", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private URI url(String path) {
        return URI.create("http://localhost:" + server.getAddress().getPort() + path);
    }

    @Test
    void slackDiscordAndJsonFormatsProduceTheirOwnPayloads() {
        new WebhookChannel(url("/ok"), new SlackFormat(), sender).deliver(notification);
        new WebhookChannel(url("/ok"), new DiscordFormat(), sender).deliver(notification);
        new WebhookChannel(url("/ok"), new JsonFormat(), sender).deliver(notification);

        JsonMapper json = JsonMapper.builder().build();
        JsonNode slack = json.readTree(bodies.get(0));
        JsonNode discord = json.readTree(bodies.get(1));
        JsonNode full = json.readTree(bodies.get(2));
        assertThat(slack.path("text").asString()).startsWith("*[COMPLETED] acme/app scored B (78.4/100)*")
                .contains("Weakest area: Testing (40/100). Tip: Add unit tests for core classes")
                .contains("<http://localhost:8090/api/evaluations/e1|Open in CodeEval>");
        assertThat(discord.path("content").asString()).startsWith("**[COMPLETED] acme/app scored B");
        assertThat(full.path("grade").asString()).isEqualTo("B");
        assertThat(full.path("repository").asString()).isEqualTo("acme/app");
    }

    @Test
    void aFailingWebhookIsReportedNotThrown() {
        List<Delivery> deliveries = new WebhookChannel(url("/broken"), new SlackFormat(), sender).deliver(notification);

        assertThat(deliveries).singleElement().satisfies(d -> {
            assertThat(d.status()).isEqualTo(Delivery.Status.FAILED);
            assertThat(d.detail()).contains("HTTP 500");
            assertThat(d.channel()).isEqualTo("webhook/slack");
        });
    }

    @Test
    void anUnreachableHostIsAFailedDelivery() {
        List<Delivery> deliveries = new WebhookChannel(URI.create("http://localhost:1/nothing"), new JsonFormat(), sender)
                .deliver(notification);

        assertThat(deliveries.get(0).status()).isEqualTo(Delivery.Status.FAILED);
        assertThat(deliveries.get(0).detail()).contains("Cannot reach webhook");
    }
}
