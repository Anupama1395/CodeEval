package com.codeeval.notification.domain;

import com.codeeval.notification.rules.NotificationRule;
import com.codeeval.notification.rules.NotificationRules;

/** Which outcomes a subscriber wants to hear about. Each value is a ready-made rule. */
public enum NotifyOn {
    /** Every completed or failed evaluation. */
    ALL(NotificationRules.outcome()),
    /** Only evaluations that could not finish. */
    FAILURES(NotificationRules.failed()),
    /** Failures and completed evaluations graded D or F. */
    LOW_GRADES(NotificationRules.failed().or(NotificationRules.gradeAtOrBelow("D")));

    private final NotificationRule rule;

    NotifyOn(NotificationRule rule) {
        this.rule = rule;
    }

    public NotificationRule rule() {
        return rule;
    }
}
