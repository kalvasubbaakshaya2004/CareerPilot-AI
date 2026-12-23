package com.careerpilot.user;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProfileService {

    private final UserProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public ProfileService(
            UserProfileRepository profileRepository,
            UserRepository userRepository,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper) {
        this.profileRepository = profileRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ProfileDtos.ProfileResponse getOrCreateProfileForUser(User user) {
        UserProfile profile = profileRepository.findByUserId(user.getId())
                .orElseGet(() -> createBlankProfile(user));
        return ProfileDtos.ProfileResponse.from(user, profile, objectMapper);
    }

    @Transactional
    public ProfileDtos.ProfileResponse getCurrentProfile() {
        User user = currentUserService.requireCurrentUser();
        return getOrCreateProfileForUser(user);
    }

    @Transactional
    public ProfileDtos.ProfileResponse updateCurrentProfile(ProfileDtos.ProfileUpdateRequest request) {
        User user = currentUserService.requireCurrentUser();
        UserProfile profile = profileRepository.findByUserId(user.getId())
                .orElseGet(() -> createBlankProfile(user));

        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.onboardingCompleted() != null) {
            user.setOnboardingCompleted(request.onboardingCompleted());
        }
        userRepository.save(user);

        if (request.headline() != null) profile.setHeadline(trimOrNull(request.headline()));
        if (request.phone() != null) profile.setPhone(trimOrNull(request.phone()));
        if (request.location() != null) profile.setLocation(trimOrNull(request.location()));
        if (request.bio() != null) profile.setBio(trimOrNull(request.bio()));
        if (request.educationLevel() != null) profile.setEducationLevel(trimOrNull(request.educationLevel()));
        if (request.institution() != null) profile.setInstitution(trimOrNull(request.institution()));
        if (request.graduationYear() != null) profile.setGraduationYear(request.graduationYear());
        if (request.skills() != null) {
            List<String> normalized = normalizeList(request.skills());
            profile.setSkillsJson(JsonUtils.toJson(objectMapper, normalized));
        }
        if (request.experienceLevel() != null) profile.setExperienceLevel(trimOrNull(request.experienceLevel()));
        if (request.experienceSummary() != null) profile.setExperienceSummary(trimOrNull(request.experienceSummary()));
        if (request.targetRoles() != null) {
            List<String> normalized = normalizeList(request.targetRoles());
            profile.setTargetRolesJson(JsonUtils.toJson(objectMapper, normalized));
        }
        if (request.careerGoals() != null) profile.setCareerGoals(trimOrNull(request.careerGoals()));
        if (request.learningPreferences() != null) profile.setLearningPreferences(trimOrNull(request.learningPreferences()));
        if (request.weeklyStudyHours() != null) profile.setWeeklyStudyHours(request.weeklyStudyHours());

        UserProfile saved = profileRepository.save(profile);
        return ProfileDtos.ProfileResponse.from(user, saved, objectMapper);
    }

    private UserProfile createBlankProfile(User user) {
        UserProfile profile = new UserProfile();
        profile.setUser(user);
        profile.setSkillsJson("[]");
        profile.setTargetRolesJson("[]");
        return profileRepository.save(profile);
    }

    private static List<String> normalizeList(List<String> values) {
        return values.stream()
                .filter(v -> v != null && !v.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
