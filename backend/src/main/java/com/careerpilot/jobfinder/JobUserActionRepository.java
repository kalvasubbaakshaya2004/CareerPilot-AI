package com.careerpilot.jobfinder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JobUserActionRepository extends JpaRepository<JobUserAction, Long> {

    List<JobUserAction> findAllByUserId(Long userId);

    Optional<JobUserAction> findByUserIdAndListingId(Long userId, Long listingId);
}
