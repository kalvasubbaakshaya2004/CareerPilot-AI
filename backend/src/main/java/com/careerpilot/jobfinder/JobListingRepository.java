package com.careerpilot.jobfinder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JobListingRepository extends JpaRepository<JobListing, Long> {

    Optional<JobListing> findByDedupKey(String dedupKey);

    List<JobListing> findAllByDedupKeyIn(Collection<String> dedupKeys);

    List<JobListing> findAllBySourceNameAndSourceJobIdIn(String sourceName, Collection<String> sourceJobIds);

    List<JobListing> findAllByApplyUrlIn(Collection<String> applyUrls);

    List<JobListing> findBySourceName(String sourceName);

    Optional<JobListing> findTopByOrderByFetchedAtDesc();
}
