package com.careerpilot.jobfinder;

import com.careerpilot.jobfinder.source.JobNormalizerSupport;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Component
public class JobFreshnessEvaluator {

    private static final int CLOSING_SOON_DAYS = 5;
    private final Clock clock;

    public JobFreshnessEvaluator(Clock clock) {
        this.clock = clock;
    }

    public Long daysSincePosted(LocalDateTime postedAt) {
        if (postedAt == null) {
            return null;
        }
        LocalDate today = LocalDate.now(clock);
        long days = ChronoUnit.DAYS.between(postedAt.toLocalDate(), today);
        return Math.max(0L, days);
    }

    public String formatPostedLabel(LocalDateTime postedAt) {
        Long days = daysSincePosted(postedAt);
        if (days == null) {
            return "Posting date unavailable";
        }
        if (days == 0) {
            return "Posted today";
        }
        if (days == 1) {
            return "Posted yesterday";
        }
        return "Posted " + days + " days ago";
    }

    public AvailabilityStatus evaluateAvailability(
            LocalDateTime deadlineAt,
            Boolean sourceReportedActive,
            String title,
            String description) {
        if (Boolean.FALSE.equals(sourceReportedActive)
                || JobNormalizerSupport.containsClosedSignals(title, description)) {
            return AvailabilityStatus.CLOSED;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (deadlineAt != null) {
            if (deadlineAt.isBefore(now)) {
                return AvailabilityStatus.CLOSED;
            }
            long daysUntilDeadline = ChronoUnit.DAYS.between(now.toLocalDate(), deadlineAt.toLocalDate());
            if (daysUntilDeadline <= CLOSING_SOON_DAYS) {
                return AvailabilityStatus.CLOSING_SOON;
            }
            return AvailabilityStatus.OPEN;
        }

        if (Boolean.TRUE.equals(sourceReportedActive)) {
            return AvailabilityStatus.OPEN;
        }

        return AvailabilityStatus.UNVERIFIED;
    }

    public String availabilityLabel(AvailabilityStatus status) {
        if (status == null) {
            return "Availability unverified";
        }
        return switch (status) {
            case OPEN -> "Applications open";
            case CLOSING_SOON -> "Closing soon";
            case CLOSED -> "Closed / expired";
            case UNVERIFIED -> "Availability unverified";
        };
    }

    public boolean matchesFreshnessFilter(LocalDateTime postedAt, String freshnessFilter) {
        if (freshnessFilter == null || freshnessFilter.isBlank() || "ALL".equalsIgnoreCase(freshnessFilter)) {
            return true;
        }
        Long days = daysSincePosted(postedAt);
        if (days == null) {
            return false;
        }
        return switch (freshnessFilter.trim().toUpperCase()) {
            case "TODAY" -> days == 0;
            case "LAST_3_DAYS" -> days <= 3;
            case "LAST_7_DAYS" -> days <= 7;
            case "LAST_30_DAYS" -> days <= 30;
            default -> true;
        };
    }

    public boolean matchesStillAccepting(AvailabilityStatus status, boolean stillAcceptingOnly) {
        if (!stillAcceptingOnly) {
            return true;
        }
        return status == AvailabilityStatus.OPEN || status == AvailabilityStatus.CLOSING_SOON;
    }

    public int freshnessPriorityTier(LocalDateTime postedAt) {
        Long days = daysSincePosted(postedAt);
        if (days == null) return 0;
        if (days == 0) return 5;
        if (days == 1) return 4;
        if (days <= 3) return 3;
        if (days <= 7) return 2;
        if (days <= 30) return 1;
        return 1;
    }
}
