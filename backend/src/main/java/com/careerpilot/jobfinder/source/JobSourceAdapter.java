package com.careerpilot.jobfinder.source;

import java.util.List;

public interface JobSourceAdapter {

    String sourceName();

    String attribution();

    boolean isEnabled();

    SourceFetchOutcome fetchListings(List<String> roleQueries);

    /**
     * Rechecks whether a previously fetched listing is still active when the source API permits it.
     * Returns Boolean.TRUE (still active), Boolean.FALSE (confirmed closed/removed), or null (cannot verify).
     */
    default Boolean recheckListingAvailability(String sourceJobId) {
        return null;
    }
}
