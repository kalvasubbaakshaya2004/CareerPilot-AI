package com.careerpilot.interview;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InterviewSessionRepository extends JpaRepository<InterviewSession, Long> {
    List<InterviewSession> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<InterviewSession> findByIdAndUserId(Long id, Long userId);
    long countByUserId(Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE InterviewSession s
               SET s.generationInProgressSince = :now,
                   s.generationLockToken = :token
             WHERE s.id = :id
               AND s.user.id = :userId
               AND (s.generationInProgressSince IS NULL OR s.generationInProgressSince < :staleBefore)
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
            UPDATE InterviewSession s
               SET s.generationInProgressSince = NULL,
                   s.generationLockToken = NULL
             WHERE s.id = :id
               AND s.generationLockToken = :token
            """)
    int releaseGenerationLock(@Param("id") Long id, @Param("token") String token);
}
