package com.codeeval.notification.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, Long> {

    List<NotificationRecord> findTop30ByOrderByIdDesc();

    List<NotificationRecord> findByEvaluationId(String evaluationId);
}
