package com.codeeval.submission.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PipelineEventRepository extends JpaRepository<PipelineEvent, Long> {

    List<PipelineEvent> findByOrderByIdDesc(Limit limit);

    List<PipelineEvent> findByIdGreaterThanOrderByIdDesc(Long afterId, Limit limit);

    List<PipelineEvent> findByEvaluationIdOrderByIdAsc(String evaluationId);

    @Query("select e.type, count(e) from PipelineEvent e group by e.type")
    List<Object[]> countByType();
}
