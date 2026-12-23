package com.careerpilot.interview;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {
    Optional<InterviewQuestion> findByIdAndSessionUserId(Long id, Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE InterviewQuestion q
               SET q.evaluationInProgressSince = :now,
                   q.evaluationLockToken = :token
             WHERE q.id = :id
               AND (q.evaluationInProgressSince IS NULL OR q.evaluationInProgressSince < :staleBefore)
            """)
    int claimEvaluationLock(
            @Param("id") Long id,
            @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("token") String token
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE InterviewQuestion q
               SET q.evaluationInProgressSince = NULL,
                   q.evaluationLockToken = NULL
             WHERE q.id = :id
               AND q.evaluationLockToken = :token
            """)
    int releaseEvaluationLock(@Param("id") Long id, @Param("token") String token);
}
