package com.careerpilot.interview;

import com.careerpilot.job.JobApplication;
import com.careerpilot.resume.Resume;
import com.careerpilot.user.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "interview_sessions")
public class InterviewSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_application_id")
    private JobApplication jobApplication;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id")
    private Resume resume;

    @Column(name = "target_role", nullable = false, length = 180)
    private String targetRole;

    @Column(length = 150)
    private String company;

    @Column(nullable = false, length = 30)
    private String difficulty = "MID";

    @Column(name = "focus_area", nullable = false, length = 40)
    private String focusArea = "MIXED";

    @Column(nullable = false, length = 30)
    private String mode = "BATCH";

    @Column(name = "role_track", nullable = false, length = 60)
    private String roleTrack = "CUSTOM";

    @Column(name = "company_category", nullable = false, length = 40)
    private String companyCategory = "GENERAL";

    @Lob
    @Column(name = "selected_topics_json", columnDefinition = "LONGTEXT")
    private String selectedTopicsJson;

    @Lob
    @Column(name = "selected_formats_json", columnDefinition = "LONGTEXT")
    private String selectedFormatsJson;

    @Column(name = "target_question_count", nullable = false)
    private Integer targetQuestionCount = 5;

    @Column(name = "current_difficulty", nullable = false, length = 20)
    private String currentDifficulty = "MID";

    @Lob
    @Column(name = "difficulty_history_json", columnDefinition = "LONGTEXT")
    private String difficultyHistoryJson;

    @Column(name = "max_follow_ups_per_question", nullable = false)
    private Integer maxFollowUpsPerQuestion = 1;

    @Column(name = "max_total_follow_ups", nullable = false)
    private Integer maxTotalFollowUps = 3;

    @Column(name = "session_status", nullable = false, length = 25)
    private String sessionStatus = "NOT_STARTED";

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Lob
    @Column(name = "completion_report_json", columnDefinition = "LONGTEXT")
    private String completionReportJson;

    @Column(name = "generation_in_progress_since")
    private LocalDateTime generationInProgressSince;

    @Column(name = "generation_lock_token", length = 64)
    private String generationLockToken;

    @Lob
    @Column(name = "job_description", columnDefinition = "LONGTEXT")
    private String jobDescription;

    @Lob
    @Column(name = "grounding_summary_json", columnDefinition = "LONGTEXT")
    private String groundingSummaryJson;

    @Column(name = "generation_provider", length = 40)
    private String generationProvider;

    @Column(name = "generation_model", length = 120)
    private String generationModel;

    @Column(name = "prompt_version", length = 40)
    private String promptVersion;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("questionOrder ASC")
    private List<InterviewQuestion> questions = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public JobApplication getJobApplication() { return jobApplication; }
    public void setJobApplication(JobApplication jobApplication) { this.jobApplication = jobApplication; }

    public Resume getResume() { return resume; }
    public void setResume(Resume resume) { this.resume = resume; }

    public String getTargetRole() { return targetRole; }
    public void setTargetRole(String targetRole) { this.targetRole = targetRole; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }

    public String getFocusArea() { return focusArea; }
    public void setFocusArea(String focusArea) { this.focusArea = focusArea; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public String getRoleTrack() { return roleTrack; }
    public void setRoleTrack(String roleTrack) { this.roleTrack = roleTrack; }

    public String getCompanyCategory() { return companyCategory; }
    public void setCompanyCategory(String companyCategory) { this.companyCategory = companyCategory; }

    public String getSelectedTopicsJson() { return selectedTopicsJson; }
    public void setSelectedTopicsJson(String selectedTopicsJson) { this.selectedTopicsJson = selectedTopicsJson; }

    public String getSelectedFormatsJson() { return selectedFormatsJson; }
    public void setSelectedFormatsJson(String selectedFormatsJson) { this.selectedFormatsJson = selectedFormatsJson; }

    public Integer getTargetQuestionCount() { return targetQuestionCount; }
    public void setTargetQuestionCount(Integer targetQuestionCount) { this.targetQuestionCount = targetQuestionCount; }

    public String getCurrentDifficulty() { return currentDifficulty; }
    public void setCurrentDifficulty(String currentDifficulty) { this.currentDifficulty = currentDifficulty; }

    public String getDifficultyHistoryJson() { return difficultyHistoryJson; }
    public void setDifficultyHistoryJson(String difficultyHistoryJson) { this.difficultyHistoryJson = difficultyHistoryJson; }

    public Integer getMaxFollowUpsPerQuestion() { return maxFollowUpsPerQuestion; }
    public void setMaxFollowUpsPerQuestion(Integer maxFollowUpsPerQuestion) { this.maxFollowUpsPerQuestion = maxFollowUpsPerQuestion; }

    public Integer getMaxTotalFollowUps() { return maxTotalFollowUps; }
    public void setMaxTotalFollowUps(Integer maxTotalFollowUps) { this.maxTotalFollowUps = maxTotalFollowUps; }

    public String getSessionStatus() { return sessionStatus; }
    public void setSessionStatus(String sessionStatus) { this.sessionStatus = sessionStatus; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public String getCompletionReportJson() { return completionReportJson; }
    public void setCompletionReportJson(String completionReportJson) { this.completionReportJson = completionReportJson; }

    public LocalDateTime getGenerationInProgressSince() { return generationInProgressSince; }
    public void setGenerationInProgressSince(LocalDateTime generationInProgressSince) { this.generationInProgressSince = generationInProgressSince; }

    public String getGenerationLockToken() { return generationLockToken; }
    public void setGenerationLockToken(String generationLockToken) { this.generationLockToken = generationLockToken; }

    public String getJobDescription() { return jobDescription; }
    public void setJobDescription(String jobDescription) { this.jobDescription = jobDescription; }

    public String getGroundingSummaryJson() { return groundingSummaryJson; }
    public void setGroundingSummaryJson(String groundingSummaryJson) { this.groundingSummaryJson = groundingSummaryJson; }

    public String getGenerationProvider() { return generationProvider; }
    public void setGenerationProvider(String generationProvider) { this.generationProvider = generationProvider; }

    public String getGenerationModel() { return generationModel; }
    public void setGenerationModel(String generationModel) { this.generationModel = generationModel; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public List<InterviewQuestion> getQuestions() { return questions; }
    public void setQuestions(List<InterviewQuestion> questions) { this.questions = questions; }

    public LocalDateTime getCreatedAt() { return createdAt; }
}
