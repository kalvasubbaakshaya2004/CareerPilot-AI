package com.careerpilot.jobfinder;

import com.careerpilot.user.User;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "job_finder_user_actions")
public class JobUserAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private JobListing listing;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_status", nullable = false, length = 30)
    private UserActionStatus actionStatus = UserActionStatus.NONE;

    @Column(name = "tracker_job_id")
    private Long trackerJobId;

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

    public JobListing getListing() {
        return listing;
    }

    public void setListing(JobListing listing) {
        this.listing = listing;
    }

    public UserActionStatus getActionStatus() {
        return actionStatus;
    }

    public void setActionStatus(UserActionStatus actionStatus) {
        this.actionStatus = actionStatus;
    }

    public Long getTrackerJobId() {
        return trackerJobId;
    }

    public void setTrackerJobId(Long trackerJobId) {
        this.trackerJobId = trackerJobId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
