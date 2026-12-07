package com.codeeval.notification.messaging;

import com.codeeval.events.EventMapper;
import com.codeeval.events.EvaluationRequested;
import com.codeeval.events.consumer.ProcessedEventStore;
import com.codeeval.notification.application.NotificationDispatcher;
import com.codeeval.notification.channel.ChannelFactory;
import com.codeeval.notification.channel.sender.MessageSender;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.persistence.NotificationRecord;
import com.codeeval.notification.persistence.NotificationRecordRepository;
import com.codeeval.notification.persistence.SubscriptionRepository;
import com.codeeval.notification.persistence.TrackedEvaluation;
import com.codeeval.notification.persistence.TrackedEvaluationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.codeeval.notification.support.Samples.FACTORY;
import static com.codeeval.notification.support.Samples.CLOCK;
import static com.codeeval.notification.support.Samples.NOW;
import static com.codeeval.notification.support.Samples.completed;
import static com.codeeval.notification.support.Samples.failed;
import static com.codeeval.notification.support.Samples.memoryStore;
import static com.codeeval.notification.support.Samples.subscription;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** The Kafka consumers: who gets notified, idempotency, and failure messages that name the repository. */
class ConsumersTest {

    private final SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
    private final NotificationRecordRepository history = mock(NotificationRecordRepository.class);
    private final TrackedEvaluationRepository tracked = mock(TrackedEvaluationRepository.class);
    private final List<URI> sentTo = new ArrayList<>();
    private final MessageSender sender = (url, body) -> {
        sentTo.add(url);
        return "HTTP 200";
    };
    private final ProcessedEventStore processed = memoryStore();
    private final NotificationDispatcher dispatcher = new NotificationDispatcher(subscriptions, history,
            new ChannelFactory(sender), CLOCK);

    @BeforeEach
    void setUp() {
        given(history.save(any())).willAnswer(call -> call.getArgument(0));
        given(subscriptions.findAllByOrderByIdAsc()).willReturn(List.of(
                subscription("*", NotifyOn.ALL, "http://hooks/all"),
                subscription("acme/*", NotifyOn.LOW_GRADES, "http://hooks/acme-low"),
                subscription("other/app", NotifyOn.ALL, "http://hooks/other")));
    }

    @Test
    void aCompletedEvaluationReachesOnlyTheMatchingSubscriptionsOnce() {
        EvaluationCompletedConsumer consumer = new EvaluationCompletedConsumer(processed, FACTORY, dispatcher);
        String payload = EventMapper.INSTANCE.write(completed("e1", "acme/app", "F", 31.0));

        consumer.onMessage(payload);
        consumer.onMessage(payload); // Kafka redelivers the same event

        assertThat(sentTo).extracting(URI::toString).containsExactly("http://hooks/all", "http://hooks/acme-low");
        ArgumentCaptor<NotificationRecord> saved = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(history, times(1)).save(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("acme/app scored F (31.0/100)");
        assertThat(saved.getValue().getDeliveries()).extracting(d -> d.getChannel())
                .containsExactly("log", "webhook/json", "webhook/json");
    }

    @Test
    void aGoodGradeDoesNotTriggerALowGradeSubscription() {
        new EvaluationCompletedConsumer(processed, FACTORY, dispatcher)
                .onMessage(EventMapper.INSTANCE.write(completed("e2", "acme/app", "A", 91.0)));

        assertThat(sentTo).extracting(URI::toString).containsExactly("http://hooks/all");
    }

    @Test
    void aFailureNamesTheRepositoryRememberedFromTheRequest() {
        new EvaluationRequestedConsumer(processed, tracked)
                .onMessage(EventMapper.INSTANCE.write(EvaluationRequested.of("e3", "acme", "missing", NOW)));
        ArgumentCaptor<TrackedEvaluation> remembered = ArgumentCaptor.forClass(TrackedEvaluation.class);
        verify(tracked).save(remembered.capture());
        given(tracked.findById("e3")).willReturn(Optional.of(remembered.getValue()));

        new EvaluationFailedConsumer(processed, tracked, FACTORY, dispatcher)
                .onMessage(EventMapper.INSTANCE.write(failed("e3")));

        ArgumentCaptor<NotificationRecord> saved = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(history).save(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("Evaluation of acme/missing failed");
        assertThat(saved.getValue().getMessage()).isEqualTo("Stage FETCH: Repository acme/missing was not found");
        assertThat(sentTo).extracting(URI::toString).containsExactly("http://hooks/all", "http://hooks/acme-low");
    }

    @Test
    void aFailureForAnUnknownEvaluationStillNotifiesWithItsId() {
        new EvaluationFailedConsumer(processed, tracked, FACTORY, dispatcher)
                .onMessage(EventMapper.INSTANCE.write(failed("e9")));

        ArgumentCaptor<NotificationRecord> saved = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(history).save(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("Evaluation e9 failed");
    }
}
