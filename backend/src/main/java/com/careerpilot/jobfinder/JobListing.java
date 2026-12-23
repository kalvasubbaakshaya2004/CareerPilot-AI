package com.careerpilot.jobfinder;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "job_finder_listings")
public class JobListing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dedup_key", nullable = false, unique = true, length = 255)
    private String dedupKey;

    @Column(name = "source_name", nullable = false, length = 60)
    private String sourceName;

    @Column(name = "source_attribution", nullable = false, length = 200)
    private String sourceAttribution;

    @Column(name = "source_job_id", length = 180)
    private String sourceJobId;

    @Column(nullable = false, length = 220)
    private String title;

    @Column(nullable = false, length = 180)
    private String company;

    @Column(length = 220)
    private String location;

    @Column(name = "remote_type", nullable = false, length = 40)
    private String remoteType = "UNKNOWN";

    @Column(name = "india_eligible", nullable = false)
    private boolean indiaEligible = false;

    @Column(name = "worldwide_remote", nullable = false)
    private boolean worldwideRemote = false;

    @Column(name = "location_restriction_note", length = 255)
    private String locationRestrictionNote;

    @Column(name = "experience_min_years", precision = 4, scale = 1)
    private BigDecimal experienceMinYears;

    @Column(name = "experience_max_years", precision = 4, scale = 1)
    private BigDecimal experienceMaxYears;

    @Column(name = "experience_level", nullable = false, length = 60)
    private String experienceLevel = "UNSPECIFIED";

    @Column(name = "role_category", nullable = false, length = 80)
    private String roleCategory = "OTHER";

    @Column(name = "education_requirement", length = 200)
    private String educationRequirement;

    @Column(name = "salary_range", length = 160)
    private String salaryRange;

    @Lob
    @Column(name = "required_skills_json", columnDefinition = "LONGTEXT")
    private String requiredSkillsJson;

    @Column(name = "description_snippet", columnDefinition = "TEXT")
    private String descriptionSnippet;

    @Column(name = "apply_url", nullable = false, length = 600)
    private String applyUrl;

    @Column(name = "source_url", length = 600)
    private String sourceUrl;

    /**
     * Source-provided posting timestamp only. Remains null if the source does not expose one.
     */
    @Column(name = "posted_at")
    private LocalDateTime postedAt;

    /**
     * Source-provided deadline timestamp only. Remains null if the source does not expose one.
     */
    @Column(name = "deadline_at")
    private LocalDateTime deadlineAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability_status", nullable = false, length = 40)
    private AvailabilityStatus availabilityStatus = AvailabilityStatus.UNVERIFIED;

    @Column(name = "source_reported_active")
    private Boolean sourceReportedActive;

    @Column(name = "fetched_at", nullable = false)
    private LocalDateTime fetchedAt;

    @Column(name = "last_verified_at", nullable = false)
    private LocalDateTime lastVerifiedAt;

    public Long getId() {
        return id;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public void setDedupKey(String dedupKey) {
        this.dedupKey = dedupKey;
    }

    public String getSourceName() {
        return sourceName;
    }

    public void setSourceName(String sourceName) {
        this.sourceName = sourceName;
    }

    public String getSourceAttribution() {
        return sourceAttribution;
    }

    public void setSourceAttribution(String sourceAttribution) {
        this.sourceAttribution = sourceAttribution;
    }

    public String getSourceJobId() {
        return sourceJobId;
    }

    public void setSourceJobId(String sourceJobId) {
        this.sourceJobId = sourceJobId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getCompany() {
        return company;
    }

    public void setCompany(String company) {
        this.company = company;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getRemoteType() {
        return remoteType;
    }

    public void setRemoteType(String remoteType) {
        this.remoteType = remoteType;
    }

    public boolean isIndiaEligible() {
        return indiaEligible;
    }

    public void setIndiaEligible(boolean indiaEligible) {
        this.indiaEligible = indiaEligible;
    }

    public boolean isWorldwideRemote() {
        return worldwideRemote;
    }

    public void setWorldwideRemote(boolean worldwideRemote) {
        this.worldwideRemote = worldwideRemote;
    }

    public String getLocationRestrictionNote() {
        return locationRestrictionNote;
    }

    public void setLocationRestrictionNote(String locationRestrictionNote) {
        this.locationRestrictionNote = locationRestrictionNote;
    }

    public BigDecimal getExperienceMinYears() {
        return experienceMinYears;
    }

    public void setExperienceMinYears(BigDecimal experienceMinYears) {
        this.experienceMinYears = experienceMinYears;
    }

    public BigDecimal getExperienceMaxYears() {
        return experienceMaxYears;
    }

    public void setExperienceMaxYears(BigDecimal experienceMaxYears) {
        this.experienceMaxYears = experienceMaxYears;
    }

    public String getExperienceLevel() {
        return experienceLevel;
    }

    public void setExperienceLevel(String experienceLevel) {
        this.experienceLevel = experienceLevel;
    }

    public String getRoleCategory() {
        return roleCategory;
    }

    public void setRoleCategory(String roleCategory) {
        this.roleCategory = roleCategory;
    }

    public String getEducationRequirement() {
        return educationRequirement;
    }

    public void setEducationRequirement(String educationRequirement) {
        this.educationRequirement = educationRequirement;
    }

    public String getSalaryRange() {
        return salaryRange;
    }

    public void setSalaryRange(String salaryRange) {
        this.salaryRange = salaryRange;
    }

    public String getRequiredSkillsJson() {
        return requiredSkillsJson;
    }

    public void setRequiredSkillsJson(String requiredSkillsJson) {
        this.requiredSkillsJson = requiredSkillsJson;
    }

    public String getDescriptionSnippet() {
        return descriptionSnippet;
    }

    public void setDescriptionSnippet(String descriptionSnippet) {
        this.descriptionSnippet = descriptionSnippet;
    }

    public String getApplyUrl() {
        return applyUrl;
    }

    public void setApplyUrl(String applyUrl) {
        this.applyUrl = applyUrl;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public LocalDateTime getPostedAt() {
        return postedAt;
    }

    public void setPostedAt(LocalDateTime postedAt) {
        this.postedAt = postedAt;
    }

    public LocalDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(LocalDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public AvailabilityStatus getAvailabilityStatus() {
        return availabilityStatus;
    }

    public void setAvailabilityStatus(AvailabilityStatus availabilityStatus) {
        this.availabilityStatus = availabilityStatus;
    }

    public Boolean getSourceReportedActive() {
        return sourceReportedActive;
    }

    public void setSourceReportedActive(Boolean sourceReportedActive) {
        this.sourceReportedActive = sourceReportedActive;
    }

    public LocalDateTime getFetchedAt() {
        return fetchedAt;
    }

    public void setFetchedAt(LocalDateTime fetchedAt) {
        this.fetchedAt = fetchedAt;
    }

    public LocalDateTime getLastVerifiedAt() {
        return lastVerifiedAt;
    }

    public void setLastVerifiedAt(LocalDateTime lastVerifiedAt) {
        this.lastVerifiedAt = lastVerifiedAt;
    }
}
