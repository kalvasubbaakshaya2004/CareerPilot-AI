package com.careerpilot.resume;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ResumeDtos {

    private ResumeDtos() {
    }

    public record ResumeTextRequest(
            @NotBlank(message = "Resume title is required")
            @Size(max = 180, message = "Title must be at most 180 characters")
            String title,

            @NotBlank(message = "Resume text is required")
            @Size(min = 30, message = "Resume text must be at least 30 characters")
            String text
    ) {}

    public record AnalyzeResumeRequest(
            @Size(max = 180)
            String targetRole
    ) {}

    public record CompareRequest(
            @NotNull(message = "Resume ID is required")
            Long resumeId,
            Long jobApplicationId,
            @Size(max = 180)
            String targetRole,
            @Size(max = 150)
            String targetCompany,
            String jobDescription
    ) {}

    public record ResumeResponse(
            Long id,
            String title,
            String fileName,
            String contentType,
            String extractedText,
            Integer atsScore,
            String aiSummary,
            List<String> strengths,
            List<String> weaknesses,
            List<String> suggestions,
            List<String> extractedSkills,
            LocalDateTime analyzedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static ResumeResponse from(Resume r, ObjectMapper mapper) {
            return new ResumeResponse(
                    r.getId(),
                    r.getTitle(),
                    r.getFileName(),
                    r.getContentType(),
                    r.getExtractedText(),
                    r.getAtsScore(),
                    r.getAiSummary(),
                    JsonUtils.fromJsonList(mapper, r.getStrengthsJson()),
                    JsonUtils.fromJsonList(mapper, r.getWeaknessesJson()),
                    JsonUtils.fromJsonList(mapper, r.getSuggestionsJson()),
                    JsonUtils.fromJsonList(mapper, r.getExtractedSkillsJson()),
                    r.getAnalyzedAt(),
                    r.getCreatedAt(),
                    r.getUpdatedAt()
            );
        }
    }

    public record ComparisonResponse(
            Long id,
            Long resumeId,
            String resumeTitle,
            Long jobApplicationId,
            String targetRole,
            String targetCompany,
            String jobDescription,
            Integer matchScore,
            String summary,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> keywordGaps,
            List<String> tailoringAdvice,
            String coverLetterPoints,
            LocalDateTime createdAt
    ) {
        public static ComparisonResponse from(ResumeComparison c, ObjectMapper mapper) {
            return new ComparisonResponse(
                    c.getId(),
                    c.getResume().getId(),
                    c.getResume().getTitle(),
                    c.getJobApplication() != null ? c.getJobApplication().getId() : null,
                    c.getTargetRole(),
                    c.getTargetCompany(),
                    c.getJobDescription(),
                    c.getMatchScore(),
                    c.getSummary(),
                    JsonUtils.fromJsonList(mapper, c.getMatchedSkillsJson()),
                    JsonUtils.fromJsonList(mapper, c.getMissingSkillsJson()),
                    JsonUtils.fromJsonList(mapper, c.getKeywordGapsJson()),
                    JsonUtils.fromJsonList(mapper, c.getTailoringAdviceJson()),
                    c.getCoverLetterPoints(),
                    c.getCreatedAt()
            );
        }
    }
}

