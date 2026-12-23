package com.careerpilot.jobfinder;

import com.careerpilot.common.TooManyRequestsException;
import com.careerpilot.security.RateLimitProperties;
import com.careerpilot.security.RateLimitService;
import com.careerpilot.user.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/job-finder")
public class JobFinderController {

    private final JobFinderService service;
    private final RateLimitService rateLimitService;
    private final RateLimitProperties rateLimitProperties;
    private final CurrentUserService currentUserService;

    public JobFinderController(
            JobFinderService service,
            RateLimitService rateLimitService,
            RateLimitProperties rateLimitProperties,
            CurrentUserService currentUserService) {
        this.service = service;
        this.rateLimitService = rateLimitService;
        this.rateLimitProperties = rateLimitProperties;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/extract-profile")
    public JobFinderDtos.ProfileResponse extractProfile(@Valid @RequestBody JobFinderDtos.ExtractProfileRequest request) {
        return service.extractOrGetProfile(request.resumeId(), request.forceReextract());
    }

    @GetMapping("/profile")
    public JobFinderDtos.ProfileResponse getProfile(@RequestParam Long resumeId) {
        return service.getProfile(resumeId);
    }

    @PutMapping("/profile")
    public JobFinderDtos.ProfileResponse updateProfile(@Valid @RequestBody JobFinderDtos.ProfileUpdateRequest request) {
        return service.updateProfile(request);
    }

    @PostMapping("/search")
    public JobFinderDtos.SearchResponse search(@Valid @RequestBody JobFinderDtos.SearchRequest request) {
        if (Boolean.TRUE.equals(request.refresh())) {
            Long userId = currentUserService.requireCurrentUserId();
            RateLimitService.RateLimitDecision decision = rateLimitService.tryAcquire(
                    "jobfinder_refresh:u:" + userId,
                    rateLimitProperties.getJobFinderRefreshPerMinute(),
                    Duration.ofMinutes(1)
            );
            if (!decision.allowed()) {
                throw new TooManyRequestsException(
                        "Live job refresh rate limit reached. Please wait " + decision.retryAfterSeconds() + " seconds and try again.",
                        decision.retryAfterSeconds()
                );
            }
        }
        return service.search(request);
    }

    @PostMapping("/listings/{listingId}/save")
    public Map<String, String> saveListing(@PathVariable Long listingId) {
        service.setListingAction(listingId, UserActionStatus.SAVED);
        return Map.of("status", "SAVED");
    }

    @PostMapping("/listings/{listingId}/dismiss")
    public Map<String, String> dismissListing(@PathVariable Long listingId) {
        service.setListingAction(listingId, UserActionStatus.DISMISSED);
        return Map.of("status", "DISMISSED");
    }

    @PostMapping("/listings/{listingId}/restore")
    public Map<String, String> restoreListing(@PathVariable Long listingId) {
        service.setListingAction(listingId, UserActionStatus.NONE);
        return Map.of("status", "NONE");
    }

    @PostMapping("/listings/{listingId}/track")
    public JobFinderDtos.TrackResponse trackListing(@PathVariable Long listingId) {
        return service.saveToApplicationTracker(listingId);
    }
}
