package com.careerpilot.jobfinder;

import com.careerpilot.resume.Resume;
import com.careerpilot.user.User;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "job_finder_profiles")
public class JobFinderProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resume_id", nullable = false)
    private Resume resume;

    @Column(name = "education_summary", columnDefinition = "TEXT")
    private String educationSummary;

    @Lob
    @Column(name = "skills_json", columnDefinition = "LONGTEXT")
    private String skillsJson;

    @Lob
    @Column(name = "internships_json", columnDefinition = "LONGTEXT")
    private String internshipsJson;

    @Lob
    @Column(name = "projects_json", columnDefinition = "LONGTEXT")
    private String projectsJson;

    @Column(name = "experience_years", nullable = false, precision = 4, scale = 1)
    private BigDecimal experienceYears = BigDecimal.ZERO;

    @Column(name = "experience_level", nullable = false, length = 60)
    private String experienceLevel = "FRESHER";

    @Lob
    @Column(name = "inferred_roles_json", columnDefinition = "LONGTEXT")
    private String inferredRolesJson;

    @Lob
    @Column(name = "role_categories_json", columnDefinition = "LONGTEXT")
    private String roleCategoriesJson;

    @Column(name = "prefer_india", nullable = false)
    private boolean preferIndia = true;

    @Column(name = "prefer_remote_worldwide", nullable = false)
    private boolean preferRemoteWorldwide = true;

    @Column(name = "prioritize_fresher", nullable = false)
    private boolean prioritizeFresher = true;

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

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Resume getResume() {
        return resume;
    }

    public void setResume(Resume resume) {
        this.resume = resume;
    }

    public String getEducationSummary() {
        return educationSummary;
    }

    public void setEducationSummary(String educationSummary) {
        this.educationSummary = educationSummary;
    }

    public String getSkillsJson() {
        return skillsJson;
    }

    public void setSkillsJson(String skillsJson) {
        this.skillsJson = skillsJson;
    }

    public String getInternshipsJson() {
        return internshipsJson;
    }

    public void setInternshipsJson(String internshipsJson) {
        this.internshipsJson = internshipsJson;
    }

    public String getProjectsJson() {
        return projectsJson;
    }

    public void setProjectsJson(String projectsJson) {
        this.projectsJson = projectsJson;
    }

    public BigDecimal getExperienceYears() {
        return experienceYears;
    }

    public void setExperienceYears(BigDecimal experienceYears) {
        this.experienceYears = experienceYears;
    }

    public String getExperienceLevel() {
        return experienceLevel;
    }

    public void setExperienceLevel(String experienceLevel) {
        this.experienceLevel = experienceLevel;
    }

    public String getInferredRolesJson() {
        return inferredRolesJson;
    }

    public void setInferredRolesJson(String inferredRolesJson) {
        this.inferredRolesJson = inferredRolesJson;
    }

    public String getRoleCategoriesJson() {
        return roleCategoriesJson;
    }

    public void setRoleCategoriesJson(String roleCategoriesJson) {
        this.roleCategoriesJson = roleCategoriesJson;
    }

    public boolean isPreferIndia() {
        return preferIndia;
    }

    public void setPreferIndia(boolean preferIndia) {
        this.preferIndia = preferIndia;
    }

    public boolean isPreferRemoteWorldwide() {
        return preferRemoteWorldwide;
    }

    public void setPreferRemoteWorldwide(boolean preferRemoteWorldwide) {
        this.preferRemoteWorldwide = preferRemoteWorldwide;
    }

    public boolean isPrioritizeFresher() {
        return prioritizeFresher;
    }

    public void setPrioritizeFresher(boolean prioritizeFresher) {
        this.prioritizeFresher = prioritizeFresher;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
