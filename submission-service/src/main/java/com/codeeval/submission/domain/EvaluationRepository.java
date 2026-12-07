package com.codeeval.submission.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EvaluationRepository extends JpaRepository<Evaluation, String> {

    List<Evaluation> findTop50ByOrderByCreatedAtDesc();

    List<Evaluation> findTop50ByStatusOrderByCreatedAtDesc(EvaluationStatus status);

    List<Evaluation> findTop100ByStatusOrderByOverallScoreDescCompletedAtDesc(EvaluationStatus status);

    List<Evaluation> findTop500ByStatusOrderByCompletedAtDesc(EvaluationStatus status);

    Optional<Evaluation> findFirstByOwnerIgnoreCaseAndRepositoryIgnoreCaseAndStatusIn(
            String owner, String repository, Collection<EvaluationStatus> statuses);

    @Query("select e.status, count(e) from Evaluation e group by e.status")
    List<Object[]> countByStatus();

    @Query("select avg(e.overallScore) from Evaluation e where e.status = com.codeeval.submission.domain.EvaluationStatus.COMPLETED")
    Double averageScore();
}
