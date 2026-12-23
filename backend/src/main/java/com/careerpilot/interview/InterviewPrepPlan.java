package com.careerpilot.interview;

import com.careerpilot.job.JobApplication;
import com.careerpilot.jobfinder.JobListing;
import com.careerpilot.resume.Resume;
import com.careerpilot.user.User;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "interview_prep_plans",
        uniqueConstraints = @UniqueConstraint(name = "uk_ipp_user_req", columnNames = {"user_id", "client_request_id"})
)
public class InterviewPrepPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id")
    private Resume resume;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_application_id")
    private JobApplication jobApplication;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_listing_id")
    private JobListing jobListing;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "target_role", nullable = false, length = 180)
    private String targetRole;

    @Column(name = "role_track", nullable = false, length = 60)
    private String roleTrack = "CUSTOM";

    @Column(length = 150)
    private String company;

    @Column(name = "company_category", nullable = false, length = 40)
    private String companyCategory = "GENERAL";

    @Column(name = "interview_date", nullable = false)
    private LocalDate interviewDate;

    @Column(name = "daily_minutes", nullable = false)
    private Integer dailyMinutes;

    @Lob
    @Column(name = "selected_topics_json", columnDefinition = "LONGTEXT")
    private String selectedTopicsJson;

    @Lob
    @Column(name = "job_description", columnDefinition = "LONGTEXT")
    private String jobDescription;

    @Column(name = "jd_is_partial", nullable = false)
    private boolean jdIsPartial = false;

    @Column(name = "source_attribution", length = 200)
    private String sourceAttribution;

    @Lob
    @Column(name = "weak_topics_snapshot_json", columnDefinition = "LONGTEXT")
    private String weakTopicsSnapshotJson;

    @Lob
    @Column(name = "final_checklist_json", columnDefinition = "LONGTEXT")
    private String finalChecklistJson;

    @Lob
    @Column(name = "grounding_summary_json", columnDefinition = "LONGTEXT")
    private String groundingSummaryJson;

    @Column(nullable = false, length = 25)
    private String status = "ACTIVE";

    @Column(name = "generation_provider", length = 40)
    private String generationProvider;

    @Column(name = "generation_model", length = 120)
    private String generationModel;

    @Column(name = "prompt_version", length = 40)
    private String promptVersion;

    @Column(name = "client_request_id", length = 64)
    private String clientRequestId;

    @Column(name = "generation_in_progress_since")
    private LocalDateTime generationInProgressSince;

    @Column(name = "generation_lock_token", length = 64)
    private String generationLockToken;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dayNumber ASC, taskOrder ASC")
    private List<InterviewPrepPlanTask> tasks = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Resume getResume() { return resume; }
    public void setResume(Resume resume) { this.resume = resume; }

    public JobApplication getJobApplication() { return jobApplication; }
    public void setJobApplication(JobApplication jobApplication) { this.jobApplication = jobApplication; }

    public JobListing getJobListing() { return jobListing; }
    public void setJobListing(JobListing jobListing) { this.jobListing = jobListing; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getTargetRole() { return targetRole; }
    public void setTargetRole(String targetRole) { this.targetRole = targetRole; }

    public String getRoleTrack() { return roleTrack; }
    public void setRoleTrack(String roleTrack) { this.roleTrack = roleTrack; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getCompanyCategory() { return companyCategory; }
    public void setCompanyCategory(String companyCategory) { this.companyCategory = companyCategory; }

    public LocalDate getInterviewDate() { return interviewDate; }
    public void setInterviewDate(LocalDate interviewDate) { this.interviewDate = interviewDate; }

    public Integer getDailyMinutes() { return dailyMinutes; }
    public void setDailyMinutes(Integer dailyMinutes) { this.dailyMinutes = dailyMinutes; }

    public String getSelectedTopicsJson() { return selectedTopicsJson; }
    public void setSelectedTopicsJson(String selectedTopicsJson) { this.selectedTopicsJson = selectedTopicsJson; }

    public String getJobDescription() { return jobDescription; }
    public void setJobDescription(String jobDescription) { this.jobDescription = jobDescription; }

    public boolean isJdIsPartial() { return jdIsPartial; }
    public void setJdIsPartial(boolean jdIsPartial) { this.jdIsPartial = jdIsPartial; }

    public String getSourceAttribution() { return sourceAttribution; }
    public void setSourceAttribution(String sourceAttribution) { this.sourceAttribution = sourceAttribution; }

    public String getWeakTopicsSnapshotJson() { return weakTopicsSnapshotJson; }
    public void setWeakTopicsSnapshotJson(String weakTopicsSnapshotJson) { this.weakTopicsSnapshotJson = weakTopicsSnapshotJson; }

    public String getFinalChecklistJson() { return finalChecklistJson; }
    public void setFinalChecklistJson(String finalChecklistJson) { this.finalChecklistJson = finalChecklistJson; }

    public String getGroundingSummaryJson() { return groundingSummaryJson; }
    public void setGroundingSummaryJson(String groundingSummaryJson) { this.groundingSummaryJson = groundingSummaryJson; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getGenerationProvider() { return generationProvider; }
    public void setGenerationProvider(String generationProvider) { this.generationProvider = generationProvider; }

    public String getGenerationModel() { return generationModel; }
    public void setGenerationModel(String generationModel) { this.generationModel = generationModel; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public String getClientRequestId() { return clientRequestId; }
    public void setClientRequestId(String clientRequestId) { this.clientRequestId = clientRequestId; }

    public LocalDateTime getGenerationInProgressSince() { return generationInProgressSince; }
    public void setGenerationInProgressSince(LocalDateTime generationInProgressSince) { this.generationInProgressSince = generationInProgressSince; }

    public String getGenerationLockToken() { return generationLockToken; }
    public void setGenerationLockToken(String generationLockToken) { this.generationLockToken = generationLockToken; }

    public List<InterviewPrepPlanTask> getTasks() { return tasks; }
    public void setTasks(List<InterviewPrepPlanTask> tasks) { this.tasks = tasks; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
