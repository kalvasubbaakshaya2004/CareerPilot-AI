package com.careerpilot.resume;

import com.careerpilot.job.JobApplication;
import com.careerpilot.user.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "resume_comparisons")
public class ResumeComparison {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resume_id", nullable = false)
    private Resume resume;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_application_id")
    private JobApplication jobApplication;

    @Column(name = "target_role", length = 180)
    private String targetRole;

    @Column(name = "target_company", length = 150)
    private String targetCompany;

    @Lob
    @Column(name = "job_description", nullable = false, columnDefinition = "LONGTEXT")
    private String jobDescription;

    @Column(name = "match_score", nullable = false)
    private Integer matchScore;

    @Lob
    @Column(name = "matched_skills_json", columnDefinition = "LONGTEXT")
    private String matchedSkillsJson;

    @Lob
    @Column(name = "missing_skills_json", columnDefinition = "LONGTEXT")
    private String missingSkillsJson;

    @Lob
    @Column(name = "keyword_gaps_json", columnDefinition = "LONGTEXT")
    private String keywordGapsJson;

    @Lob
    @Column(name = "tailoring_advice_json", columnDefinition = "LONGTEXT")
    private String tailoringAdviceJson;

    @Lob
    @Column(name = "cover_letter_points", columnDefinition = "LONGTEXT")
    private String coverLetterPoints;

    @Column(columnDefinition = "TEXT")
    private String summary;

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

    public Resume getResume() { return resume; }
    public void setResume(Resume resume) { this.resume = resume; }

    public JobApplication getJobApplication() { return jobApplication; }
    public void setJobApplication(JobApplication jobApplication) { this.jobApplication = jobApplication; }

    public String getTargetRole() { return targetRole; }
    public void setTargetRole(String targetRole) { this.targetRole = targetRole; }

    public String getTargetCompany() { return targetCompany; }
    public void setTargetCompany(String targetCompany) { this.targetCompany = targetCompany; }

    public String getJobDescription() { return jobDescription; }
    public void setJobDescription(String jobDescription) { this.jobDescription = jobDescription; }

    public Integer getMatchScore() { return matchScore; }
    public void setMatchScore(Integer matchScore) { this.matchScore = matchScore; }

    public String getMatchedSkillsJson() { return matchedSkillsJson; }
    public void setMatchedSkillsJson(String matchedSkillsJson) { this.matchedSkillsJson = matchedSkillsJson; }

    public String getMissingSkillsJson() { return missingSkillsJson; }
    public void setMissingSkillsJson(String missingSkillsJson) { this.missingSkillsJson = missingSkillsJson; }

    public String getKeywordGapsJson() { return keywordGapsJson; }
    public void setKeywordGapsJson(String keywordGapsJson) { this.keywordGapsJson = keywordGapsJson; }

    public String getTailoringAdviceJson() { return tailoringAdviceJson; }
    public void setTailoringAdviceJson(String tailoringAdviceJson) { this.tailoringAdviceJson = tailoringAdviceJson; }

    public String getCoverLetterPoints() { return coverLetterPoints; }
    public void setCoverLetterPoints(String coverLetterPoints) { this.coverLetterPoints = coverLetterPoints; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public LocalDateTime getCreatedAt() { return createdAt; }
}

