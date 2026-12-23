package com.careerpilot.resume;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResumeComparisonRepository extends JpaRepository<ResumeComparison, Long> {
    List<ResumeComparison> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    long countByUserId(Long userId);
}

