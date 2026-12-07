package com.codeeval.notification.persistence;

import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.domain.WebhookFormat;
import com.codeeval.notification.rules.NotificationRule;
import com.codeeval.notification.rules.NotificationRules;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Someone who wants to hear about evaluations: which ones, where, and in which format. */
@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(nullable = false, length = 140)
    private String repositoryFilter;
    @Column(nullable = false, length = 500)
    private String targetUrl;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WebhookFormat format;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotifyOn notifyOn;
    private Instant createdAt;

    protected Subscription() {
    }

    public Subscription(String name, String repositoryFilter, String targetUrl, WebhookFormat format, NotifyOn notifyOn,
                        Instant createdAt) {
        this.name = name;
        this.repositoryFilter = repositoryFilter;
        this.targetUrl = targetUrl;
        this.format = format;
        this.notifyOn = notifyOn;
        this.createdAt = createdAt;
    }

    /** The subscription's Specification: this repository filter AND its "notify on" choice. */
    public NotificationRule rule() {
        return NotificationRules.repository(repositoryFilter).and(notifyOn.rule());
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getRepositoryFilter() { return repositoryFilter; }
    public String getTargetUrl() { return targetUrl; }
    public WebhookFormat getFormat() { return format; }
    public NotifyOn getNotifyOn() { return notifyOn; }
    public Instant getCreatedAt() { return createdAt; }
}
