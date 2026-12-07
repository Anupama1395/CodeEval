package com.codeeval.notification.channel.sender;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Posts JSON with the JDK HTTP client. 5xx, 429 and network errors are retryable; other 4xx are not. */
public final class HttpMessageSender implements MessageSender {

    private final HttpClient http;
    private final Duration timeout;

    public HttpMessageSender(Duration timeout) {
        this.http = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NEVER).build();
        this.timeout = timeout;
    }

    @Override
    public String send(URI target, String jsonBody) {
        HttpRequest request = HttpRequest.newBuilder(target)
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("User-Agent", "codeeval-notification-service")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        try {
            HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
            int code = response.statusCode();
            if (code >= 200 && code < 300) return "HTTP " + code;
            throw new DeliveryException("Webhook answered HTTP " + code, code >= 500 || code == 429);
        } catch (IOException e) {
            throw new DeliveryException("Cannot reach webhook: " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " " + e.getMessage()), true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeliveryException("Interrupted while sending", false);
        }
    }
}
