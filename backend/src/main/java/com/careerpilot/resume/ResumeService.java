package com.careerpilot.resume;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.common.JsonUtils;
import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationService;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ResumeService {

    private final ResumeRepository resumeRepository;
    private final ResumeComparisonRepository comparisonRepository;
    private final ResumeTextExtractor extractor;
    private final JobApplicationService jobApplicationService;
    private final AiCareerService aiCareerService;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public ResumeService(
            ResumeRepository resumeRepository,
            ResumeComparisonRepository comparisonRepository,
            ResumeTextExtractor extractor,
            JobApplicationService jobApplicationService,
            AiCareerService aiCareerService,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper) {
        this.resumeRepository = resumeRepository;
        this.comparisonRepository = comparisonRepository;
        this.extractor = extractor;
        this.jobApplicationService = jobApplicationService;
        this.aiCareerService = aiCareerService;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ResumeDtos.ResumeResponse> listResumes() {
        Long userId = currentUserService.requireCurrentUserId();
        return resumeRepository.findAllByUserIdOrderByUpdatedAtDesc(userId)
                .stream()
                .map(r -> ResumeDtos.ResumeResponse.from(r, objectMapper))
                .toList();
    }

    @Transactional(readOnly = true)
    public ResumeDtos.ResumeResponse getResume(Long id) {
        return ResumeDtos.ResumeResponse.from(findResume(id), objectMapper);
    }

    @Transactional
    public ResumeDtos.ResumeResponse uploadResume(MultipartFile file, String title) {
        User user = currentUserService.requireCurrentUser();
        String extractedText = extractor.extractText(file);
        String resolvedTitle = (title == null || title.isBlank())
                ? (file.getOriginalFilename() != null ? file.getOriginalFilename() : "Uploaded Resume")
                : title.trim();

        Resume resume = new Resume();
        resume.setUser(user);
        resume.setTitle(resolvedTitle);
        resume.setFileName(file.getOriginalFilename());
        resume.setContentType(file.getContentType());
        resume.setExtractedText(extractedText);
        return ResumeDtos.ResumeResponse.from(resumeRepository.save(resume), objectMapper);
    }

    @Transactional
    public ResumeDtos.ResumeResponse createFromText(ResumeDtos.ResumeTextRequest request) {
        User user = currentUserService.requireCurrentUser();
        Resume resume = new Resume();
        resume.setUser(user);
        resume.setTitle(request.title().trim());
        resume.setFileName("pasted-resume.txt");
        resume.setContentType("text/plain");
        resume.setExtractedText(request.text().trim());
        return ResumeDtos.ResumeResponse.from(resumeRepository.save(resume), objectMapper);
    }

    @Transactional
    public ResumeDtos.ResumeResponse analyzeResume(Long id, String targetRole) {
        Resume resume = findResume(id);
        AiCareerService.ResumeAnalysisResult result = aiCareerService.analyzeResume(resume.getExtractedText(), targetRole);
        resume.setAtsScore(result.atsScore());
        resume.setAiSummary(result.summary());
        resume.setStrengthsJson(JsonUtils.toJson(objectMapper, result.strengths()));
        resume.setWeaknessesJson(JsonUtils.toJson(objectMapper, result.weaknesses()));
        resume.setSuggestionsJson(JsonUtils.toJson(objectMapper, result.suggestions()));
        resume.setExtractedSkillsJson(JsonUtils.toJson(objectMapper, result.extractedSkills()));
        resume.setAnalyzedAt(LocalDateTime.now());
        return ResumeDtos.ResumeResponse.from(resumeRepository.save(resume), objectMapper);
    }

    @Transactional
    public void deleteResume(Long id) {
        Resume resume = findResume(id);
        resumeRepository.delete(resume);
    }

    @Transactional
    public ResumeDtos.ComparisonResponse compareWithJd(ResumeDtos.CompareRequest request) {
        Resume resume = findResume(request.resumeId());
        JobApplication job = null;
        String jd = request.jobDescription();
        String role = request.targetRole();
        String company = request.targetCompany();

        if (request.jobApplicationId() != null) {
            job = jobApplicationService.findEntity(request.jobApplicationId());
            if (jd == null || jd.isBlank()) {
                jd = job.getJobDescription();
            }
            if (role == null || role.isBlank()) {
                role = job.getRoleTitle();
            }
            if (company == null || company.isBlank()) {
                company = job.getCompany();
            }
        }

        if (jd == null || jd.trim().length() < 20) {
            throw new IllegalArgumentException("A job description of at least 20 characters is required (either pasted or saved on the selected job application).");
        }

        AiCareerService.ResumeComparisonResult result = aiCareerService.compareResumeWithJd(
                resume.getExtractedText(), jd.trim(), role, company);

        ResumeComparison comparison = new ResumeComparison();
        comparison.setUser(resume.getUser() != null ? resume.getUser() : currentUserService.requireCurrentUser());
        comparison.setResume(resume);
        comparison.setJobApplication(job);
        comparison.setTargetRole(role);
        comparison.setTargetCompany(company);
        comparison.setJobDescription(jd.trim());
        comparison.setMatchScore(result.matchScore());
        comparison.setSummary(result.summary());
        comparison.setMatchedSkillsJson(JsonUtils.toJson(objectMapper, result.matchedSkills()));
        comparison.setMissingSkillsJson(JsonUtils.toJson(objectMapper, result.missingSkills()));
        comparison.setKeywordGapsJson(JsonUtils.toJson(objectMapper, result.keywordGaps()));
        comparison.setTailoringAdviceJson(JsonUtils.toJson(objectMapper, result.tailoringAdvice()));
        comparison.setCoverLetterPoints(result.coverLetterPoints());

        return ResumeDtos.ComparisonResponse.from(comparisonRepository.save(comparison), objectMapper);
    }

    @Transactional(readOnly = true)
    public List<ResumeDtos.ComparisonResponse> listComparisons() {
        Long userId = currentUserService.requireCurrentUserId();
        return comparisonRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(c -> ResumeDtos.ComparisonResponse.from(c, objectMapper))
                .toList();
    }

    private Resume findResume(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return resumeRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found with id: " + id));
    }
}

