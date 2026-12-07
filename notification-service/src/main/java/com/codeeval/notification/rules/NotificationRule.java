package com.codeeval.notification.rules;

import com.codeeval.notification.domain.Notification;

/**
 * Design pattern: Specification.
 *
 * A business rule that says whether a notification should reach a subscriber. Small rules are
 * combined with {@link #and}, {@link #or} and {@link #negate} into the rule of a subscription
 * ("this repository AND (failed OR graded D or worse)"), so new kinds of filter never change the
 * dispatcher or the existing rules.
 */
@FunctionalInterface
public interface NotificationRule {

    boolean isSatisfiedBy(Notification notification);

    default NotificationRule and(NotificationRule other) {
        return n -> isSatisfiedBy(n) && other.isSatisfiedBy(n);
    }

    default NotificationRule or(NotificationRule other) {
        return n -> isSatisfiedBy(n) || other.isSatisfiedBy(n);
    }

    default NotificationRule negate() {
        return n -> !isSatisfiedBy(n);
    }
}
