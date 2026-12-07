package com.codeeval.notification.application;

import com.codeeval.notification.channel.ChannelFactory;
import com.codeeval.notification.channel.Delivery;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.domain.WebhookFormat;
import com.codeeval.notification.persistence.Subscription;
import com.codeeval.notification.persistence.SubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.codeeval.notification.support.Samples.CLOCK;
import static com.codeeval.notification.support.Samples.FACTORY;
import static com.codeeval.notification.support.Samples.subscription;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class SubscriptionServiceTest {

    private final SubscriptionRepository repository = mock(SubscriptionRepository.class);
    private final StringBuilder lastBody = new StringBuilder();
    private final SubscriptionService service = new SubscriptionService(repository, new ChannelFactory((url, body) -> {
        lastBody.setLength(0);
        lastBody.append(body);
        return "HTTP 200";
    }), FACTORY, CLOCK);

    @Test
    void appliesDefaultsForOptionalFields() {
        given(repository.save(any())).willAnswer(call -> call.getArgument(0));

        Subscription created = service.create(new SubscriptionRequest(null, null, " https://hooks.slack.com/services/T/B/X ",
                null, null));

        assertThat(created.getName()).isEqualTo("Webhook to hooks.slack.com");
        assertThat(created.getRepositoryFilter()).isEqualTo("*");
        assertThat(created.getTargetUrl()).isEqualTo("https://hooks.slack.com/services/T/B/X");
        assertThat(created.getFormat()).isEqualTo(WebhookFormat.JSON);
        assertThat(created.getNotifyOn()).isEqualTo(NotifyOn.ALL);
    }

    @Test
    void reportsEveryProblemAtOnce() {
        assertThatThrownBy(() -> service.create(new SubscriptionRequest("x".repeat(81), "not valid", "ftp://host/x",
                WebhookFormat.SLACK, NotifyOn.ALL)))
                .isInstanceOfSatisfying(InvalidSubscriptionException.class, e -> assertThat(e.errors()).containsExactly(
                        "targetUrl must start with http:// or https://",
                        "repositoryFilter must be *, owner/* or owner/name",
                        "name must be at most 80 characters"));
        assertThatThrownBy(() -> service.create(new SubscriptionRequest(null, "*", "", null, null)))
                .hasMessageContaining("targetUrl is required");
    }

    @Test
    void testSendsASampleToThatSubscriptionOnly() {
        given(repository.findById(7L)).willReturn(Optional.of(subscription("*", NotifyOn.FAILURES, "http://hooks/x")));

        Delivery delivery = service.test(7L);

        assertThat(delivery.status()).isEqualTo(Delivery.Status.SENT);
        assertThat(lastBody.toString()).contains("CodeEval test notification");
    }

    @Test
    void unknownSubscriptionsAreNotFound() {
        given(repository.existsById(9L)).willReturn(false);
        assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(SubscriptionNotFoundException.class);
    }
}
