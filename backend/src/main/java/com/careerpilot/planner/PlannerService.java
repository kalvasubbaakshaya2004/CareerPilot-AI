package com.careerpilot.planner;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationRepository;
import com.careerpilot.job.JobStatus;
import com.careerpilot.job.Priority;
import com.careerpilot.skill.Skill;
import com.careerpilot.skill.SkillRepository;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class PlannerService {

    private final PlannerTaskRepository taskRepository;
    private final JobApplicationRepository jobRepository;
    private final SkillRepository skillRepository;
    private final AiCareerService aiCareerService;
    private final CurrentUserService currentUserService;

    public PlannerService(
            PlannerTaskRepository taskRepository,
            JobApplicationRepository jobRepository,
            SkillRepository skillRepository,
            AiCareerService aiCareerService,
            CurrentUserService currentUserService) {
        this.taskRepository = taskRepository;
        this.jobRepository = jobRepository;
        this.skillRepository = skillRepository;
        this.aiCareerService = aiCareerService;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public List<PlannerDtos.TaskResponse> listTasks(LocalDate date) {
        Long userId = currentUserService.requireCurrentUserId();
        LocalDate target = date != null ? date : LocalDate.now();
        return taskRepository.findByUserIdAndTaskDateOrderByCompletedAscPriorityDescCreatedAtAsc(userId, target)
                .stream()
                .map(PlannerDtos.TaskResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PlannerDtos.TaskResponse> listRange(LocalDate start, LocalDate end) {
        Long userId = currentUserService.requireCurrentUserId();
        LocalDate s = start != null ? start : LocalDate.now().minusDays(3);
        LocalDate e = end != null ? end : LocalDate.now().plusDays(7);
        return taskRepository.findByUserIdAndTaskDateBetweenOrderByTaskDateAscPriorityDesc(userId, s, e)
                .stream()
                .map(PlannerDtos.TaskResponse::from)
                .toList();
    }

    @Transactional
    public PlannerDtos.TaskResponse createTask(PlannerDtos.TaskRequest request) {
        User user = currentUserService.requireCurrentUser();
        PlannerTask task = new PlannerTask();
        task.setUser(user);
        applyRequest(task, request);
        return PlannerDtos.TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public PlannerDtos.TaskResponse updateTask(Long id, PlannerDtos.TaskRequest request) {
        PlannerTask task = findTask(id);
        applyRequest(task, request);
        return PlannerDtos.TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public PlannerDtos.TaskResponse toggleTask(Long id) {
        PlannerTask task = findTask(id);
        boolean next = !task.isCompleted();
        task.setCompleted(next);
        task.setCompletedAt(next ? LocalDateTime.now() : null);
        return PlannerDtos.TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public void deleteTask(Long id) {
        PlannerTask task = findTask(id);
        taskRepository.delete(task);
    }

    @Transactional
    public List<PlannerDtos.TaskResponse> generateAiPlan(PlannerDtos.AiPlanRequest request) {
        User user = currentUserService.requireCurrentUser();
        LocalDate date = (request != null && request.taskDate() != null) ? request.taskDate() : LocalDate.now();
        int hours = (request != null && request.availableHours() != null) ? request.availableHours() : 3;
        String goal = (request != null) ? request.focusGoal() : null;

        String context = buildCandidateContext(user.getId());
        List<AiCareerService.GeneratedPlanTask> generated = aiCareerService.generateDailyPlan(context, hours, goal);

        List<PlannerTask> saved = new ArrayList<>();
        for (AiCareerService.GeneratedPlanTask gt : generated) {
            PlannerTask task = new PlannerTask();
            task.setUser(user);
            task.setTitle(gt.title());
            task.setDescription(gt.description());
            task.setTaskDate(date);
            task.setCategory(parseCategory(gt.category()));
            task.setPriority(parsePriority(gt.priority()));
            task.setEstimatedMinutes(gt.estimatedMinutes());
            task.setAiGenerated(true);
            saved.add(taskRepository.save(task));
        }
        return saved.stream().map(PlannerDtos.TaskResponse::from).toList();
    }

    private String buildCandidateContext(Long userId) {
        List<JobApplication> activeJobs = jobRepository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .filter(j -> j.getStatus() == JobStatus.INTERVIEW || j.getStatus() == JobStatus.SCREENING || j.getStatus() == JobStatus.APPLIED)
                .limit(5)
                .toList();
        List<Skill> learningSkills = skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId).stream()
                .filter(s -> s.getCurrentLevel() < s.getTargetLevel())
                .limit(5)
                .toList();

        String jobsSummary = activeJobs.isEmpty()
                ? "No active interviews/applications recorded yet."
                : activeJobs.stream()
                        .map(j -> j.getRoleTitle() + " at " + j.getCompany() + " (" + j.getStatus() + ")")
                        .collect(Collectors.joining("; "));

        String skillsSummary = learningSkills.isEmpty()
                ? "No target skills recorded yet."
                : learningSkills.stream()
                        .map(s -> s.getName() + " (" + s.getCurrentLevel() + "/" + s.getTargetLevel() + ")")
                        .collect(Collectors.joining("; "));

        return "Active Applications: " + jobsSummary + "\nSkills in Progress: " + skillsSummary;
    }

    private PlannerTask findTask(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return taskRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Planner task not found with id: " + id));
    }

    private void applyRequest(PlannerTask task, PlannerDtos.TaskRequest request) {
        task.setTitle(request.title().trim());
        task.setDescription(request.description() != null && !request.description().isBlank() ? request.description().trim() : null);
        task.setTaskDate(request.taskDate());
        task.setCategory(request.category() != null ? request.category() : PlannerCategory.INTERVIEW_PREP);
        task.setPriority(request.priority() != null ? request.priority() : Priority.MEDIUM);
        task.setEstimatedMinutes(request.estimatedMinutes() != null ? request.estimatedMinutes() : 30);
    }

    private static PlannerCategory parseCategory(String raw) {
        if (raw == null) return PlannerCategory.INTERVIEW_PREP;
        try {
            return PlannerCategory.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return PlannerCategory.INTERVIEW_PREP;
        }
    }

    private static Priority parsePriority(String raw) {
        if (raw == null) return Priority.MEDIUM;
        try {
            return Priority.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Priority.MEDIUM;
        }
    }
}

