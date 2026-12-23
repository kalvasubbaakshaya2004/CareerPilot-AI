package com.careerpilot.skill;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class SkillService {

    private final SkillRepository skillRepository;
    private final LearningLogRepository logRepository;
    private final AiCareerService aiCareerService;
    private final CurrentUserService currentUserService;

    public SkillService(
            SkillRepository skillRepository,
            LearningLogRepository logRepository,
            AiCareerService aiCareerService,
            CurrentUserService currentUserService) {
        this.skillRepository = skillRepository;
        this.logRepository = logRepository;
        this.aiCareerService = aiCareerService;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public List<SkillDtos.SkillResponse> listSkills(SkillCategory category) {
        Long userId = currentUserService.requireCurrentUserId();
        List<Skill> skills = (category != null)
                ? skillRepository.findByUserIdAndCategoryOrderByUpdatedAtDesc(userId, category)
                : skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
        return skills.stream().map(SkillDtos.SkillResponse::from).toList();
    }

    @Transactional
    public SkillDtos.SkillResponse createSkill(SkillDtos.SkillRequest request) {
        User user = currentUserService.requireCurrentUser();
        String name = request.name().trim();
        if (skillRepository.findByUserIdAndNameIgnoreCase(user.getId(), name).isPresent()) {
            throw new IllegalArgumentException("Skill '" + name + "' already exists.");
        }
        Skill skill = new Skill();
        skill.setUser(user);
        applyRequest(skill, request);
        return SkillDtos.SkillResponse.from(skillRepository.save(skill));
    }

    @Transactional
    public SkillDtos.SkillResponse updateSkill(Long id, SkillDtos.SkillRequest request) {
        Skill skill = findSkill(id);
        Long userId = currentUserService.requireCurrentUserId();
        String newName = request.name().trim();
        skillRepository.findByUserIdAndNameIgnoreCase(userId, newName)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Another skill named '" + newName + "' already exists.");
                });
        applyRequest(skill, request);
        return SkillDtos.SkillResponse.from(skillRepository.save(skill));
    }

    @Transactional
    public void deleteSkill(Long id) {
        Skill skill = findSkill(id);
        skillRepository.delete(skill);
    }

    @Transactional
    public SkillDtos.LearningLogResponse addLog(Long skillId, SkillDtos.LogProgressRequest request) {
        Skill skill = findSkill(skillId);
        LocalDate date = request.loggedDate() != null ? request.loggedDate() : LocalDate.now();

        LearningLog log = new LearningLog();
        log.setSkill(skill);
        log.setHoursSpent(request.hoursSpent());
        log.setTopic(request.topic().trim());
        log.setNotes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null);
        log.setLoggedDate(date);
        LearningLog saved = logRepository.save(log);

        skill.setHoursLogged(skill.getHoursLogged().add(request.hoursSpent()));
        skill.setLastPracticedAt(date);
        if (skill.getStatus() == SkillStatus.NOT_STARTED) {
            skill.setStatus(SkillStatus.LEARNING);
        }
        skillRepository.save(skill);

        return SkillDtos.LearningLogResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<SkillDtos.LearningLogResponse> listLogs(Long skillId) {
        findSkill(skillId);
        return logRepository.findBySkillIdOrderByLoggedDateDescCreatedAtDesc(skillId)
                .stream()
                .map(SkillDtos.LearningLogResponse::from)
                .toList();
    }

    @Transactional
    public SkillDtos.SkillResponse generateRoadmap(Long id) {
        Skill skill = findSkill(id);
        String roadmap = aiCareerService.generateSkillRoadmap(
                skill.getName(),
                skill.getCategory().name(),
                skill.getCurrentLevel(),
                skill.getTargetLevel()
        );
        skill.setAiRoadmap(roadmap);
        return SkillDtos.SkillResponse.from(skillRepository.save(skill));
    }

    private Skill findSkill(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return skillRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Skill not found with id: " + id));
    }

    private void applyRequest(Skill skill, SkillDtos.SkillRequest request) {
        int current = request.currentLevel() != null ? request.currentLevel() : 1;
        int target = request.targetLevel() != null ? request.targetLevel() : 5;
        if (target < current) {
            target = current;
        }
        skill.setName(request.name().trim());
        skill.setCategory(request.category() != null ? request.category() : SkillCategory.OTHER);
        skill.setCurrentLevel(current);
        skill.setTargetLevel(target);
        skill.setStatus(request.status() != null ? request.status() : SkillStatus.LEARNING);
        skill.setTargetHours(request.targetHours() != null ? request.targetHours() : BigDecimal.valueOf(20));
        skill.setResources(request.resources() != null && !request.resources().isBlank() ? request.resources().trim() : null);
    }
}

