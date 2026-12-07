package com.codeeval.notification.rules;

import com.codeeval.notification.domain.Notification;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The basic rules that subscriptions are built from. */
public final class NotificationRules {

    private static final List<String> GRADES = List.of("A", "B", "C", "D", "F");
    /** {@code *}, {@code owner/*} or {@code owner/name}. */
    public static final Pattern REPOSITORY_FILTER = Pattern.compile("\\*|[A-Za-z0-9-]+/(\\*|[A-Za-z0-9._-]+)");

    private NotificationRules() {
    }

    /** A real evaluation outcome (completed or failed), not a test message. */
    public static NotificationRule outcome() {
        return n -> n.kind() != Notification.Kind.TEST;
    }

    public static NotificationRule failed() {
        return n -> n.kind() == Notification.Kind.FAILED;
    }

    /** A completed evaluation whose grade is {@code grade} or worse (A best, F worst). */
    public static NotificationRule gradeAtOrBelow(String grade) {
        int limit = GRADES.indexOf(grade.toUpperCase(Locale.ROOT));
        if (limit < 0) throw new IllegalArgumentException("Unknown grade " + grade);
        return n -> n.kind() == Notification.Kind.COMPLETED && n.grade() != null
                && GRADES.indexOf(n.grade().toUpperCase(Locale.ROOT)) >= limit;
    }

    /** Matches {@code *}, {@code owner/*} or an exact {@code owner/name}, ignoring case. */
    public static NotificationRule repository(String filter) {
        if (filter == null || !REPOSITORY_FILTER.matcher(filter).matches()) {
            throw new IllegalArgumentException("Repository filter must be *, owner/* or owner/name");
        }
        if (filter.equals("*")) return n -> true;
        String wanted = filter.toLowerCase(Locale.ROOT);
        if (wanted.endsWith("/*")) {
            String ownerPrefix = wanted.substring(0, wanted.length() - 1);
            return n -> n.repository() != null && n.repository().toLowerCase(Locale.ROOT).startsWith(ownerPrefix);
        }
        return n -> wanted.equalsIgnoreCase(n.repository());
    }
}
