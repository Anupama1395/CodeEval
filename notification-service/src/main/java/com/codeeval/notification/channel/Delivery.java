package com.codeeval.notification.channel;

/** What happened when one channel tried to deliver one notification. */
public record Delivery(String channel, String target, Status status, String detail) {

    public enum Status { SENT, FAILED }

    public static Delivery sent(String channel, String target, String detail) {
        return new Delivery(channel, target, Status.SENT, detail);
    }

    public static Delivery failed(String channel, String target, String detail) {
        return new Delivery(channel, target, Status.FAILED, detail);
    }
}
