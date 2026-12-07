package com.codeeval.notification.web;

import com.codeeval.notification.application.SubscriptionRequest;
import com.codeeval.notification.application.SubscriptionService;
import com.codeeval.notification.channel.Delivery;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.domain.WebhookFormat;
import com.codeeval.notification.persistence.NotificationRecord;
import com.codeeval.notification.persistence.NotificationRecordRepository;
import com.codeeval.notification.persistence.Subscription;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** REST API of the notification service: subscriptions and the notification history. */
@RestController
@RequestMapping("/api")
public class NotificationController {

    public record SubscriptionView(Long id, String name, String repositoryFilter, String targetUrl, WebhookFormat format,
                                   NotifyOn notifyOn, String createdAt) {
        static SubscriptionView of(Subscription s) {
            return new SubscriptionView(s.getId(), s.getName(), s.getRepositoryFilter(), s.getTargetUrl(), s.getFormat(),
                    s.getNotifyOn(), s.getCreatedAt() == null ? null : s.getCreatedAt().toString());
        }
    }

    public record DeliveryView(String channel, String target, String status, String detail) {
    }

    public record NotificationView(Long id, String evaluationId, String repository, String kind, String title,
                                   String message, String grade, Double score, String sentAt,
                                   List<DeliveryView> deliveries) {
        static NotificationView of(NotificationRecord r) {
            return new NotificationView(r.getId(), r.getEvaluationId(), r.getRepository(), r.getKind(), r.getTitle(),
                    r.getMessage(), r.getGrade(), r.getScore(), r.getSentAt() == null ? null : r.getSentAt().toString(),
                    r.getDeliveries().stream()
                            .map(d -> new DeliveryView(d.getChannel(), d.getTarget(), d.getStatus(), d.getDetail()))
                            .toList());
        }
    }

    private final SubscriptionService subscriptions;
    private final NotificationRecordRepository history;

    public NotificationController(SubscriptionService subscriptions, NotificationRecordRepository history) {
        this.subscriptions = subscriptions;
        this.history = history;
    }

    @GetMapping("/notifications")
    public List<NotificationView> notifications(@RequestParam(required = false) String evaluationId) {
        List<NotificationRecord> records = evaluationId == null
                ? history.findTop30ByOrderByIdDesc()
                : history.findByEvaluationId(evaluationId);
        return records.stream().map(NotificationView::of).toList();
    }

    @GetMapping("/subscriptions")
    public List<SubscriptionView> subscriptions() {
        return subscriptions.list().stream().map(SubscriptionView::of).toList();
    }

    @PostMapping("/subscriptions")
    public ResponseEntity<SubscriptionView> subscribe(@RequestBody SubscriptionRequest request) {
        Subscription created = subscriptions.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.getId()).toUri()).body(SubscriptionView.of(created));
    }

    @DeleteMapping("/subscriptions/{id}")
    public ResponseEntity<Void> unsubscribe(@PathVariable Long id) {
        subscriptions.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/subscriptions/{id}/test")
    public Delivery test(@PathVariable Long id) {
        return subscriptions.test(id);
    }

    /** The choices for the form: formats and "notify on" options. */
    @GetMapping("/subscriptions/options")
    public Map<String, Object> options() {
        return Map.of("formats", Arrays.stream(WebhookFormat.values()).map(Enum::name).toList(),
                "notifyOn", Arrays.stream(NotifyOn.values()).map(Enum::name).toList());
    }
}
