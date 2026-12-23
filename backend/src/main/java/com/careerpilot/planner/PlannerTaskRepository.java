package com.careerpilot.planner;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PlannerTaskRepository extends JpaRepository<PlannerTask, Long> {
    List<PlannerTask> findByUserIdAndTaskDateOrderByCompletedAscPriorityDescCreatedAtAsc(Long userId, LocalDate taskDate);
    List<PlannerTask> findByUserIdAndTaskDateBetweenOrderByTaskDateAscPriorityDesc(Long userId, LocalDate start, LocalDate end);
    Optional<PlannerTask> findByIdAndUserId(Long id, Long userId);
    Optional<PlannerTask> findByUserIdAndSourceRefKey(Long userId, String sourceRefKey);
    long countByUserIdAndTaskDate(Long userId, LocalDate taskDate);
    long countByUserIdAndTaskDateAndCompletedTrue(Long userId, LocalDate taskDate);
}

