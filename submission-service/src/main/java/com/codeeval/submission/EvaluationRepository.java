package com.codeeval.submission;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EvaluationRepository extends JpaRepository<Evaluation, String> {
    List<Evaluation> findTop50ByOrderByCreatedAtDesc();
}
