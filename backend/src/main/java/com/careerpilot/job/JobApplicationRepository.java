package com.careerpilot.job;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    @Query("""
            SELECT j FROM JobApplication j
            WHERE j.user.id = :userId
              AND (:status IS NULL OR j.status = :status)
              AND (:search IS NULL OR LOWER(j.company) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(j.roleTitle) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY j.updatedAt DESC
            """)
    List<JobApplication> searchJobsByUser(
            @Param("userId") Long userId,
            @Param("status") JobStatus status,
            @Param("search") String search);

    Optional<JobApplication> findByIdAndUserId(Long id, Long userId);

    List<JobApplication> findByUserIdOrderByUpdatedAtDesc(Long userId);

    List<JobApplication> findByUserIdAndDeadlineDateBetweenOrderByDeadlineDateAsc(
            Long userId, LocalDate start, LocalDate end);

    long countByUserIdAndStatus(Long userId, JobStatus status);

    long countByUserId(Long userId);
}

