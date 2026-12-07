package com.codeeval.notification.rules;

import com.codeeval.notification.domain.Notification.Kind;
import com.codeeval.notification.domain.NotifyOn;
import org.junit.jupiter.api.Test;

import static com.codeeval.notification.support.Samples.notification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Specification pattern: small rules combined with and / or / negate. */
class NotificationRulesTest {

    @Test
    void repositoryFilterSupportsWildcardOwnerAndExactName() {
        assertThat(NotificationRules.repository("*").isSatisfiedBy(notification("acme/app", Kind.COMPLETED, "A"))).isTrue();
        assertThat(NotificationRules.repository("acme/*").isSatisfiedBy(notification("Acme/app", Kind.COMPLETED, "A"))).isTrue();
        assertThat(NotificationRules.repository("acme/*").isSatisfiedBy(notification("acmeinc/app", Kind.COMPLETED, "A"))).isFalse();
        assertThat(NotificationRules.repository("acme/app").isSatisfiedBy(notification("ACME/APP", Kind.COMPLETED, "A"))).isTrue();
        assertThat(NotificationRules.repository("acme/app").isSatisfiedBy(notification("acme/other", Kind.COMPLETED, "A"))).isFalse();
        assertThatThrownBy(() -> NotificationRules.repository("not a filter")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void gradeAtOrBelowOnlyMatchesCompletedEvaluationsWithThatGradeOrWorse() {
        NotificationRule lowGrades = NotificationRules.gradeAtOrBelow("D");
        assertThat(lowGrades.isSatisfiedBy(notification("a/b", Kind.COMPLETED, "D"))).isTrue();
        assertThat(lowGrades.isSatisfiedBy(notification("a/b", Kind.COMPLETED, "F"))).isTrue();
        assertThat(lowGrades.isSatisfiedBy(notification("a/b", Kind.COMPLETED, "C"))).isFalse();
        assertThat(lowGrades.isSatisfiedBy(notification("a/b", Kind.FAILED, null))).isFalse();
    }

    @Test
    void notifyOnChoicesAreCombinedRules() {
        var a = notification("a/b", Kind.COMPLETED, "A");
        var f = notification("a/b", Kind.COMPLETED, "F");
        var failed = notification("a/b", Kind.FAILED, null);
        var test = notification("a/b", Kind.TEST, "A");

        assertThat(NotifyOn.ALL.rule().isSatisfiedBy(a)).isTrue();
        assertThat(NotifyOn.ALL.rule().isSatisfiedBy(test)).as("test messages are never broadcast").isFalse();
        assertThat(NotifyOn.FAILURES.rule().isSatisfiedBy(failed)).isTrue();
        assertThat(NotifyOn.FAILURES.rule().isSatisfiedBy(f)).isFalse();
        assertThat(NotifyOn.LOW_GRADES.rule().isSatisfiedBy(f)).isTrue();
        assertThat(NotifyOn.LOW_GRADES.rule().isSatisfiedBy(failed)).isTrue();
        assertThat(NotifyOn.LOW_GRADES.rule().isSatisfiedBy(a)).isFalse();
    }

    @Test
    void rulesComposeWithAndOrNegate() {
        NotificationRule acmeFailures = NotificationRules.repository("acme/*").and(NotificationRules.failed());
        assertThat(acmeFailures.isSatisfiedBy(notification("acme/app", Kind.FAILED, null))).isTrue();
        assertThat(acmeFailures.isSatisfiedBy(notification("other/app", Kind.FAILED, null))).isFalse();
        assertThat(acmeFailures.negate().isSatisfiedBy(notification("other/app", Kind.FAILED, null))).isTrue();
        assertThat(NotificationRules.failed().or(NotificationRules.gradeAtOrBelow("B"))
                .isSatisfiedBy(notification("a/b", Kind.COMPLETED, "B"))).isTrue();
    }
}
