package com.careerpilot.skill;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SkillRepository extends JpaRepository<Skill, Long> {
    List<Skill> findAllByUserIdOrderByUpdatedAtDesc(Long userId);
    List<Skill> findByUserIdAndCategoryOrderByUpdatedAtDesc(Long userId, SkillCategory category);
    Optional<Skill> findByUserIdAndNameIgnoreCase(Long userId, String name);
    Optional<Skill> findByIdAndUserId(Long id, Long userId);
}

