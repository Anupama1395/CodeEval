package com.codeeval.notification.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** One delivery attempt, stored with its notification. */
@Embeddable
public class DeliveryRecord {

    @Column(length = 40)
    private String channel;
    @Column(length = 500)
    private String target;
    @Column(length = 10)
    private String status;
    @Column(length = 500)
    private String detail;

    protected DeliveryRecord() {
    }

    public DeliveryRecord(String channel, String target, String status, String detail) {
        this.channel = channel;
        this.target = target;
        this.status = status;
        this.detail = detail == null || detail.length() <= 500 ? detail : detail.substring(0, 497) + "...";
    }

    public String getChannel() { return channel; }
    public String getTarget() { return target; }
    public String getStatus() { return status; }
    public String getDetail() { return detail; }
}
