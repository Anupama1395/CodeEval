package com.codeeval.notification.persistence;

import com.codeeval.notification.channel.Delivery;
import com.codeeval.notification.domain.Notification;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** History of sent notifications and the outcome of every delivery (owned only by this service). */
@Entity
@Table(name = "notifications")
public class NotificationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String evaluationId;
    private String repository;
    @Column(length = 12)
    private String kind;
    @Column(length = 300)
    private String title;
    @Column(length = 1000)
    private String message;
    private String grade;
    private Double score;
    private Instant occurredAt;
    private Instant sentAt;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "notification_deliveries", joinColumns = @JoinColumn(name = "notification_id"))
    @OrderColumn(name = "position")
    private List<DeliveryRecord> deliveries = new ArrayList<>();

    protected NotificationRecord() {
    }

    public static NotificationRecord of(Notification n, List<Delivery> deliveries, Instant sentAt) {
        NotificationRecord r = new NotificationRecord();
        r.evaluationId = n.evaluationId();
        r.repository = n.repository();
        r.kind = n.kind().name();
        r.title = n.title();
        r.message = n.message() == null || n.message().length() <= 1000 ? n.message() : n.message().substring(0, 997) + "...";
        r.grade = n.grade();
        r.score = n.score();
        r.occurredAt = n.occurredAt();
        r.sentAt = sentAt;
        deliveries.forEach(d -> r.deliveries.add(new DeliveryRecord(d.channel(), d.target(), d.status().name(), d.detail())));
        return r;
    }

    public Long getId() { return id; }
    public String getEvaluationId() { return evaluationId; }
    public String getRepository() { return repository; }
    public String getKind() { return kind; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getGrade() { return grade; }
    public Double getScore() { return score; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getSentAt() { return sentAt; }
    public List<DeliveryRecord> getDeliveries() { return deliveries; }
}
