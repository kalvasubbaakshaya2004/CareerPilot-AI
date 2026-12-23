package com.careerpilot.jobfinder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JobFinderProfileRepository extends JpaRepository<JobFinderProfile, Long> {

    Optional<JobFinderProfile> findByUserIdAndResumeId(Long userId, Long resumeId);
}
