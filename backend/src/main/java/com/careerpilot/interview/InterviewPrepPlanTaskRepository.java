package com.careerpilot.interview;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InterviewPrepPlanTaskRepository extends JpaRepository<InterviewPrepPlanTask, Long> {
    Optional<InterviewPrepPlanTask> findByIdAndPlanIdAndUserId(Long id, Long planId, Long userId);
}
