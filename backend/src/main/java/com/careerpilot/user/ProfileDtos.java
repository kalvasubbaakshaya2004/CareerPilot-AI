package com.careerpilot.user;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record ProfileUpdateRequest(
            @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters.")
            String fullName,

            @Size(max = 180)
            String headline,

            @Size(max = 40)
            String phone,

            @Size(max = 150)
            String location,

            @Size(max = 2000)
            String bio,

            @Size(max = 120)
            String educationLevel,

            @Size(max = 180)
            String institution,

            @Min(1950)
            @Max(2040)
            Integer graduationYear,

            List<@Size(max = 80) String> skills,

            @Size(max = 60)
            String experienceLevel,

            @Size(max = 3000)
            String experienceSummary,

            List<@Size(max = 120) String> targetRoles,

            @Size(max = 2000)
            String careerGoals,

            @Size(max = 1000)
            String learningPreferences,

            @Min(1)
            @Max(80)
            Integer weeklyStudyHours,

            Boolean onboardingCompleted
    ) {}

    public record ProfileResponse(
            Long userId,
            String fullName,
            String email,
            boolean onboardingCompleted,
            String headline,
            String phone,
            String location,
            String bio,
            String educationLevel,
            String institution,
            Integer graduationYear,
            List<String> skills,
            String experienceLevel,
            String experienceSummary,
            List<String> targetRoles,
            String careerGoals,
            String learningPreferences,
            Integer weeklyStudyHours,
            LocalDateTime updatedAt
    ) {
        public static ProfileResponse from(User user, UserProfile profile, ObjectMapper mapper) {
            return new ProfileResponse(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    user.isOnboardingCompleted(),
                    profile.getHeadline(),
                    profile.getPhone(),
                    profile.getLocation(),
                    profile.getBio(),
                    profile.getEducationLevel(),
                    profile.getInstitution(),
                    profile.getGraduationYear(),
                    JsonUtils.fromJsonList(mapper, profile.getSkillsJson()),
                    profile.getExperienceLevel(),
                    profile.getExperienceSummary(),
                    JsonUtils.fromJsonList(mapper, profile.getTargetRolesJson()),
                    profile.getCareerGoals(),
                    profile.getLearningPreferences(),
                    profile.getWeeklyStudyHours(),
                    profile.getUpdatedAt()
            );
        }
    }
}
