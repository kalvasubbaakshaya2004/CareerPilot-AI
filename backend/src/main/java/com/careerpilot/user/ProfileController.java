package com.careerpilot.user;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ProfileDtos.ProfileResponse getProfile() {
        return profileService.getCurrentProfile();
    }

    @PutMapping
    public ProfileDtos.ProfileResponse updateProfile(@Valid @RequestBody ProfileDtos.ProfileUpdateRequest request) {
        return profileService.updateCurrentProfile(request);
    }
}
