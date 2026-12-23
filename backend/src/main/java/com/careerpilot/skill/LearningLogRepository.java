package com.careerpilot.skill;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LearningLogRepository extends JpaRepository<LearningLog, Long> {
    List<LearningLog> findBySkillIdOrderByLoggedDateDescCreatedAtDesc(Long skillId);
}

