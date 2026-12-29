package com.careerpilot.jobfinder;

import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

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

    /**
     * Keyset-paginated read-only batch fetch to avoid loading the entire catalog
     * (and Hibernate dirty-check snapshots) into heap on 512 MB instances.
     */
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    @Query("SELECT l FROM JobListing l WHERE l.id > :lastId ORDER BY l.id ASC")
    List<JobListing> findBatchAfterId(@Param("lastId") Long lastId, Pageable pageable);
}
