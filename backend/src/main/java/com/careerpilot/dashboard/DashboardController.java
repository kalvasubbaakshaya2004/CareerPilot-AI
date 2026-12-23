package com.careerpilot.dashboard;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.interview.InterviewSessionRepository;
import com.careerpilot.job.JobApplicationRepository;
import com.careerpilot.job.JobApplicationService;
import com.careerpilot.job.JobDtos;
import com.careerpilot.planner.PlannerTaskRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeComparisonRepository;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.skill.Skill;
import com.careerpilot.skill.SkillRepository;
import com.careerpilot.user.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final JobApplicationService jobService;
    private final JobApplicationRepository jobRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeComparisonRepository comparisonRepository;
    private final InterviewSessionRepository interviewRepository;
    private final SkillRepository skillRepository;
    private final PlannerTaskRepository plannerRepository;
    private final AiCareerService aiService;
    private final CurrentUserService currentUserService;

    public DashboardController(
            JobApplicationService jobService,
            JobApplicationRepository jobRepository,
            ResumeRepository resumeRepository,
            ResumeComparisonRepository comparisonRepository,
            InterviewSessionRepository interviewRepository,
            SkillRepository skillRepository,
            PlannerTaskRepository plannerRepository,
            AiCareerService aiService,
            CurrentUserService currentUserService) {
        this.jobService = jobService;
        this.jobRepository = jobRepository;
        this.resumeRepository = resumeRepository;
        this.comparisonRepository = comparisonRepository;
        this.interviewRepository = interviewRepository;
        this.skillRepository = skillRepository;
        this.plannerRepository = plannerRepository;
        this.aiService = aiService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public DashboardResponse getOverview() {
        Long userId = currentUserService.requireCurrentUserId();
        JobDtos.JobStatsResponse jobStats = jobService.getStats();
        List<Resume> resumes = resumeRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
        double avgAts = resumes.stream()
                .filter(r -> r.getAtsScore() != null)
                .mapToInt(Resume::getAtsScore)
                .average()
                .orElse(0.0);

        List<Skill> skills = skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
        double totalHours = skills.stream()
                .map(Skill::getHoursLogged)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .doubleValue();

        LocalDate today = LocalDate.now();
        long todayTasks = plannerRepository.countByUserIdAndTaskDate(userId, today);
        long todayCompleted = plannerRepository.countByUserIdAndTaskDateAndCompletedTrue(userId, today);

        List<JobDtos.JobResponse> upcomingDeadlines = jobRepository
                .findByUserIdAndDeadlineDateBetweenOrderByDeadlineDateAsc(userId, today, today.plusDays(14))
                .stream()
                .map(JobDtos.JobResponse::from)
                .toList();

        return new DashboardResponse(
                jobStats,
                resumes.size(),
                Math.round(avgAts * 10.0) / 10.0,
                comparisonRepository.countByUserId(userId),
                interviewRepository.countByUserId(userId),
                skills.size(),
                Math.round(totalHours * 10.0) / 10.0,
                todayTasks,
                todayCompleted,
                upcomingDeadlines,
                aiService.status()
        );
    }

    public record DashboardResponse(
            JobDtos.JobStatsResponse jobStats,
            long resumeCount,
            double averageAtsScore,
            long comparisonCount,
            long interviewSessionCount,
            long skillCount,
            double totalLearningHours,
            long todayTaskCount,
            long todayCompletedCount,
            List<JobDtos.JobResponse> upcomingDeadlines,
            AiCareerService.AiStatus aiStatus
    ) {}
}

