package com.careerpilot.interview;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InterviewPrepPlanRepository extends JpaRepository<InterviewPrepPlan, Long> {
    List<InterviewPrepPlan> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<InterviewPrepPlan> findByIdAndUserId(Long id, Long userId);
    Optional<InterviewPrepPlan> findByUserIdAndClientRequestId(Long userId, String clientRequestId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE InterviewPrepPlan p
               SET p.generationInProgressSince = :now,
                   p.generationLockToken = :token
             WHERE p.id = :id
               AND p.user.id = :userId
               AND (p.generationInProgressSince IS NULL OR p.generationInProgressSince < :staleBefore)
            """)
    int claimGenerationLock(
            @Param("id") Long id,
            @Param("userId") Long userId,
            @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("token") String token
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE InterviewPrepPlan p
               SET p.generationInProgressSince = NULL,
                   p.generationLockToken = NULL
             WHERE p.id = :id
               AND p.generationLockToken = :token
            """)
    int releaseGenerationLock(@Param("id") Long id, @Param("token") String token);
}
