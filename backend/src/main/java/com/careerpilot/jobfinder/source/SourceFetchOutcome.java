package com.careerpilot.jobfinder.source;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public record SourceFetchOutcome(
        String sourceName,
        String attribution,
        boolean enabled,
        boolean succeeded,
        String message,
        List<NormalizedListingDraft> listings,
        long latencyMs,
        int failedSubSources,
        String failureDiagnostic,
        FetchStatus fetchStatus,
        int timedOutSubSources,
        Set<String> completeSubSources,
        boolean subSourceScoped
) {
    public enum FetchStatus {
        COMPLETE,
        PARTIAL,
        FAILED,
        TIMED_OUT,
        SKIPPED
    }

    public SourceFetchOutcome(
            String sourceName,
            String attribution,
            boolean enabled,
            boolean succeeded,
            String message,
            List<NormalizedListingDraft> listings) {
        this(sourceName, attribution, enabled, succeeded, message, listings, 0L, 0, null);
    }

    public SourceFetchOutcome(
            String sourceName,
            String attribution,
            boolean enabled,
            boolean succeeded,
            String message,
            List<NormalizedListingDraft> listings,
            long latencyMs,
            int failedSubSources,
            String failureDiagnostic) {
        this(
                sourceName,
                attribution,
                enabled,
                succeeded,
                message,
                listings,
                latencyMs,
                failedSubSources,
                failureDiagnostic,
                inferStatus(enabled, succeeded, failedSubSources, message, failureDiagnostic),
                0,
                Set.of(),
                false
        );
    }

    private static FetchStatus inferStatus(
            boolean enabled,
            boolean succeeded,
            int failedSubSources,
            String message,
            String diagnostic) {
        if (!enabled) {
            return FetchStatus.SKIPPED;
        }
        if (!succeeded) {
            String combined = ((message == null ? "" : message) + " " + (diagnostic == null ? "" : diagnostic))
                    .toLowerCase(Locale.ROOT);
            if (combined.contains("timed out") || combined.contains("timeout") || combined.contains("deadline")) {
                return FetchStatus.TIMED_OUT;
            }
            return FetchStatus.FAILED;
        }
        return failedSubSources > 0 ? FetchStatus.PARTIAL : FetchStatus.COMPLETE;
    }
}
