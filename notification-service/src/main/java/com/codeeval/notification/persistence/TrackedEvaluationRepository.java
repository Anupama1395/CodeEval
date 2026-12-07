package com.codeeval.notification.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TrackedEvaluationRepository extends JpaRepository<TrackedEvaluation, String> {
}
