package com.careerpilot.skill;

import com.careerpilot.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "skills",
        uniqueConstraints = @UniqueConstraint(name = "uk_skill_user_name", columnNames = {"user_id", "name"})
)
public class Skill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private SkillCategory category = SkillCategory.OTHER;

    @Column(name = "current_level", nullable = false)
    private Integer currentLevel = 1;

    @Column(name = "target_level", nullable = false)
    private Integer targetLevel = 5;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SkillStatus status = SkillStatus.LEARNING;

    @Column(name = "hours_logged", nullable = false, precision = 7, scale = 2)
    private BigDecimal hoursLogged = BigDecimal.ZERO;

    @Column(name = "target_hours", nullable = false, precision = 7, scale = 2)
    private BigDecimal targetHours = BigDecimal.valueOf(20);

    @Column(columnDefinition = "TEXT")
    private String resources;

    @Lob
    @Column(name = "ai_roadmap", columnDefinition = "LONGTEXT")
    private String aiRoadmap;

    @Column(name = "last_practiced_at")
    private LocalDate lastPracticedAt;

    @OneToMany(mappedBy = "skill", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("loggedDate DESC, createdAt DESC")
    private List<LearningLog> logs = new ArrayList<>();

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

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public SkillCategory getCategory() { return category; }
    public void setCategory(SkillCategory category) { this.category = category; }

    public Integer getCurrentLevel() { return currentLevel; }
    public void setCurrentLevel(Integer currentLevel) { this.currentLevel = currentLevel; }

    public Integer getTargetLevel() { return targetLevel; }
    public void setTargetLevel(Integer targetLevel) { this.targetLevel = targetLevel; }

    public SkillStatus getStatus() { return status; }
    public void setStatus(SkillStatus status) { this.status = status; }

    public BigDecimal getHoursLogged() { return hoursLogged; }
    public void setHoursLogged(BigDecimal hoursLogged) { this.hoursLogged = hoursLogged; }

    public BigDecimal getTargetHours() { return targetHours; }
    public void setTargetHours(BigDecimal targetHours) { this.targetHours = targetHours; }

    public String getResources() { return resources; }
    public void setResources(String resources) { this.resources = resources; }

    public String getAiRoadmap() { return aiRoadmap; }
    public void setAiRoadmap(String aiRoadmap) { this.aiRoadmap = aiRoadmap; }

    public LocalDate getLastPracticedAt() { return lastPracticedAt; }
    public void setLastPracticedAt(LocalDate lastPracticedAt) { this.lastPracticedAt = lastPracticedAt; }

    public List<LearningLog> getLogs() { return logs; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}

