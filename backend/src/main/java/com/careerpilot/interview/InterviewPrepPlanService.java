package com.careerpilot.interview;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.common.ConflictException;
import com.careerpilot.common.JsonUtils;
import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationService;
import com.careerpilot.job.Priority;
import com.careerpilot.jobfinder.JobFinderProfile;
import com.careerpilot.jobfinder.JobFinderProfileRepository;
import com.careerpilot.jobfinder.JobListing;
import com.careerpilot.jobfinder.JobListingRepository;
import com.careerpilot.planner.PlannerCategory;
import com.careerpilot.planner.PlannerTask;
import com.careerpilot.planner.PlannerTaskRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.skill.Skill;
import com.careerpilot.skill.SkillCategory;
import com.careerpilot.skill.SkillRepository;
import com.careerpilot.skill.SkillStatus;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import com.careerpilot.user.UserProfile;
import com.careerpilot.user.UserProfileRepository;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class InterviewPrepPlanService {

    private static final Logger log = LoggerFactory.getLogger(InterviewPrepPlanService.class);

    public static final String PROMPT_VERSION_4C = "interview-prep-4c-v1";
    private static final int MAX_GENERATED_DAYS = 14;
    private static final int MAX_INTERVIEW_HORIZON_DAYS = 90;
    private static final int LOCK_LEASE_MINUTES = 3;

    private static final Set<String> ALLOWED_TASK_CATEGORIES = Set.of(
            "TECHNICAL_CONCEPTS", "CODING_DSA", "SQL_PRACTICE", "MCQ_DRILL",
            "RESUME_PROJECT", "HR_PREP", "MOCK_INTERVIEW", "WEAK_TOPIC_REVISION", "FINAL_CHECKLIST"
    );
    private static final Set<String> ALLOWED_PLAN_STATUSES = Set.of("ACTIVE", "COMPLETED", "ARCHIVED");
    private static final Set<String> ALLOWED_PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH");

    private final InterviewPrepPlanRepository planRepository;
    private final InterviewPrepPlanTaskRepository taskRepository;
    private final PlannerTaskRepository plannerTaskRepository;
    private final ResumeRepository resumeRepository;
    private final JobFinderProfileRepository jobFinderProfileRepository;
    private final JobListingRepository jobListingRepository;
    private final JobApplicationService jobApplicationService;
    private final UserProfileRepository userProfileRepository;
    private final UserRepository userRepository;
    private final SkillRepository skillRepository;
    private final InterviewAnalyticsService analyticsService;
    private final AiCareerService aiCareerService;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public InterviewPrepPlanService(
            InterviewPrepPlanRepository planRepository,
            InterviewPrepPlanTaskRepository taskRepository,
            PlannerTaskRepository plannerTaskRepository,
            ResumeRepository resumeRepository,
            JobFinderProfileRepository jobFinderProfileRepository,
            JobListingRepository jobListingRepository,
            JobApplicationService jobApplicationService,
            UserProfileRepository userProfileRepository,
            UserRepository userRepository,
            SkillRepository skillRepository,
            InterviewAnalyticsService analyticsService,
            AiCareerService aiCareerService,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.planRepository = planRepository;
        this.taskRepository = taskRepository;
        this.plannerTaskRepository = plannerTaskRepository;
        this.resumeRepository = resumeRepository;
        this.jobFinderProfileRepository = jobFinderProfileRepository;
        this.jobListingRepository = jobListingRepository;
        this.jobApplicationService = jobApplicationService;
        this.userProfileRepository = userProfileRepository;
        this.userRepository = userRepository;
        this.skillRepository = skillRepository;
        this.analyticsService = analyticsService;
        this.aiCareerService = aiCareerService;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    public List<InterviewPrepPlanDtos.PlanResponse> listPlans() {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> planRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(p -> InterviewPrepPlanDtos.PlanResponse.from(p, objectMapper))
                .toList());
    }

    public InterviewPrepPlanDtos.PlanResponse getPlan(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> {
            InterviewPrepPlan plan = planRepository.findByIdAndUserId(id, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation plan not found with id: " + id));
            return InterviewPrepPlanDtos.PlanResponse.from(plan, objectMapper);
        });
    }

    /**
     * Generates a personalized preparation plan respecting interview date and daily minute limits.
     * Supports idempotent creation via clientRequestId. External AI runs strictly OUTSIDE DB transactions.
     */
    public InterviewPrepPlanDtos.PlanResponse createPlan(InterviewPrepPlanDtos.CreatePlanRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        LocalDate today = LocalDate.now(clock);
        LocalDate interviewDate = request.interviewDate();
        if (interviewDate.isBefore(today)) {
            throw new IllegalArgumentException("Interview date cannot be in the past.");
        }
        long daysSpan = ChronoUnit.DAYS.between(today, interviewDate) + 1;
        if (daysSpan > MAX_INTERVIEW_HORIZON_DAYS) {
            throw new IllegalArgumentException("Interview date must be within " + MAX_INTERVIEW_HORIZON_DAYS + " days.");
        }

        String roleTrack = normalizeRoleTrack(request.roleTrack());
        String companyCategory = normalizeCompanyCategory(request.companyCategory());
        String clientReqId = (request.clientRequestId() != null && !request.clientRequestId().isBlank())
                ? request.clientRequestId().trim()
                : null;
        if (clientReqId != null) {
            Optional<InterviewPrepPlanDtos.PlanResponse> existing = readTx.execute(status ->
                    planRepository.findByUserIdAndClientRequestId(userId, clientReqId)
                            .map(p -> InterviewPrepPlanDtos.PlanResponse.from(p, objectMapper)));
            if (existing != null && existing.isPresent()) {
                return existing.get();
            }
        }

        List<AiCareerService.PrepDayBudget> budgets = buildScheduleBudgets(today, interviewDate, request.dailyMinutes());
        Map<Integer, LocalDate> dateByDay = new LinkedHashMap<>();
        for (AiCareerService.PrepDayBudget b : budgets) {
            dateByDay.put(b.dayNumber(), b.scheduledDate());
        }

        // TX1: Ownership validation, grounding context, and real weak topics from analytics.
        CreatePlanPrep prep = readTx.execute(status -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            JobApplication jobApp = null;
            JobListing jobListing = null;
            String jd = request.jobDescription();
            String company = request.company();
            boolean jdIsPartial = Boolean.TRUE.equals(request.jdIsPartial());
            String sourceAttr = request.sourceAttribution();

            if (request.jobApplicationId() != null) {
                jobApp = jobApplicationService.findEntity(request.jobApplicationId());
                if (jd == null || jd.isBlank()) {
                    jd = jobApp.getJobDescription();
                    jdIsPartial = jd == null || jd.trim().length() < 200;
                }
                if (company == null || company.isBlank()) {
                    company = jobApp.getCompany();
                }
                if (sourceAttr == null || sourceAttr.isBlank()) {
                    sourceAttr = "Application Tracker";
                }
            }
            if (request.jobListingId() != null) {
                jobListing = jobListingRepository.findById(request.jobListingId())
                        .orElseThrow(() -> new ResourceNotFoundException("Job listing not found with id: " + request.jobListingId()));
                if (jd == null || jd.isBlank()) {
                    jd = jobListing.getDescriptionSnippet();
                    jdIsPartial = true;
                }
                if (company == null || company.isBlank()) {
                    company = jobListing.getCompany();
                }
                if (sourceAttr == null || sourceAttr.isBlank()) {
                    sourceAttr = jobListing.getSourceAttribution();
                }
            }

            Resume resume = null;
            JobFinderProfile finderProfile = null;
            if (request.resumeId() != null) {
                resume = resumeRepository.findByIdAndUserId(request.resumeId(), userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Resume not found with id: " + request.resumeId()));
                finderProfile = jobFinderProfileRepository.findByUserIdAndResumeId(userId, resume.getId()).orElse(null);
            }

            UserProfile userProfile = userProfileRepository.findByUserId(userId).orElse(null);
            List<Skill> skills = skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
            InterviewContextBuilder.GroundedContext ctx = InterviewContextBuilder.build(
                    objectMapper, user, resume, finderProfile, userProfile, skills, jd
            );

            InterviewAnalyticsDtos.AnalyticsResponse analytics =
                    analyticsService.getAnalytics(null, null, null, null, null, null);
            List<String> weakTopics = analytics.weakTopics();
            List<String> missingConcepts = analytics.frequentMissingConcepts().stream()
                    .limit(6)
                    .map(InterviewAnalyticsDtos.FrequencyItem::text)
                    .toList();

            List<String> selectedTopics = sanitizeTopics(request.selectedTopics());
            String cleanCompany = (company != null && !company.isBlank()) ? company.trim() : null;
            String cleanJd = (jd != null && !jd.isBlank()) ? jd.trim() : null;

            return new CreatePlanPrep(
                    jobApp != null ? jobApp.getId() : null,
                    jobListing != null ? jobListing.getId() : null,
                    resume != null ? resume.getId() : null,
                    cleanCompany,
                    cleanJd,
                    jdIsPartial,
                    sourceAttr,
                    selectedTopics,
                    weakTopics,
                    missingConcepts,
                    ctx
            );
        });

        AiCareerService.PrepPlanGenerationInput genInput = new AiCareerService.PrepPlanGenerationInput(
                InterviewContextBuilder.sanitizeShortField(request.targetRole(), 180),
                roleTrack,
                InterviewContextBuilder.sanitizeShortField(prep.company(), 150),
                companyCategory,
                interviewDate,
                request.dailyMinutes(),
                prep.jdIsPartial(),
                prep.selectedTopics(),
                prep.weakTopics(),
                prep.missingConcepts(),
                prep.context().promptContext(),
                prep.context().sanitizedJobDescription()
        );

        // External AI call strictly OUTSIDE DB transactions.
        AiCareerService.PrepPlanGenerationResult aiResult =
                aiCareerService.generateInterviewPrepPlan(genInput, budgets, List.of(), PROMPT_VERSION_4C);

        // TX2: Persist plan + tasks cleanly.
        return writeTx.execute(status -> {
            if (clientReqId != null) {
                Optional<InterviewPrepPlan> dup = planRepository.findByUserIdAndClientRequestId(userId, clientReqId);
                if (dup.isPresent()) {
                    return InterviewPrepPlanDtos.PlanResponse.from(dup.get(), objectMapper);
                }
            }
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            Resume resume = prep.resumeId() != null
                    ? resumeRepository.findByIdAndUserId(prep.resumeId(), userId).orElse(null)
                    : null;
            JobApplication jobApp = prep.jobApplicationId() != null
                    ? jobApplicationService.findEntity(prep.jobApplicationId())
                    : null;
            JobListing jobListing = prep.jobListingId() != null
                    ? jobListingRepository.findById(prep.jobListingId()).orElse(null)
                    : null;

            String title = (request.title() != null && !request.title().isBlank())
                    ? request.title().trim()
                    : (prep.company() != null
                            ? request.targetRole().trim() + " — " + prep.company() + " Prep Plan"
                            : request.targetRole().trim() + " Prep Plan");

            InterviewPrepPlan plan = new InterviewPrepPlan();
            plan.setUser(user);
            plan.setResume(resume);
            plan.setJobApplication(jobApp);
            plan.setJobListing(jobListing);
            plan.setTitle(truncate(title, 200));
            plan.setTargetRole(request.targetRole().trim());
            plan.setRoleTrack(roleTrack);
            plan.setCompany(prep.company());
            plan.setCompanyCategory(companyCategory);
            plan.setInterviewDate(interviewDate);
            plan.setDailyMinutes(request.dailyMinutes());
            plan.setSelectedTopicsJson(JsonUtils.toJson(objectMapper, prep.selectedTopics()));
            plan.setJobDescription(prep.rawJd());
            plan.setJdIsPartial(prep.jdIsPartial());
            plan.setSourceAttribution(prep.sourceAttribution());
            plan.setWeakTopicsSnapshotJson(JsonUtils.toJson(objectMapper, prep.weakTopics()));
            plan.setFinalChecklistJson(JsonUtils.toJson(objectMapper, aiResult.plan().finalChecklist()));
            plan.setGroundingSummaryJson(JsonUtils.toJson(objectMapper, prep.context().summary()));
            plan.setStatus("ACTIVE");
            plan.setGenerationProvider(aiResult.provider());
            plan.setGenerationModel(aiResult.model());
            plan.setPromptVersion(aiResult.promptVersion());
            plan.setClientRequestId(clientReqId);

            int order = 1;
            for (AiCareerService.GeneratedPrepTask gt : aiResult.plan().tasks()) {
                InterviewPrepPlanTask t = new InterviewPrepPlanTask();
                t.setPlan(plan);
                t.setUser(user);
                t.setDayNumber(gt.dayNumber());
                t.setScheduledDate(dateByDay.getOrDefault(gt.dayNumber(), today));
                t.setTitle(gt.title());
                t.setDescription(gt.description());
                t.setTaskCategory(gt.taskCategory());
                t.setEstimatedMinutes(gt.estimatedMinutes());
                t.setPriority(gt.priority());
                t.setTopic(gt.topic());
                t.setCompleted(false);
                t.setTaskOrder(order++);
                plan.getTasks().add(t);
            }

            return InterviewPrepPlanDtos.PlanResponse.from(planRepository.save(plan), objectMapper);
        });
    }

    /**
     * Regenerates ONLY unfinished tasks while strictly preserving completed tasks and their daily minutes.
     */
    public InterviewPrepPlanDtos.PlanResponse regenerateUnfinished(Long planId) {
        Long userId = currentUserService.requireCurrentUserId();
        LocalDate today = LocalDate.now(clock);
        String lockToken = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusMinutes(LOCK_LEASE_MINUTES);

        RegenPrep prep = writeTx.execute(status -> {
            InterviewPrepPlan plan = planRepository.findByIdAndUserId(planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation plan not found with id: " + planId));

            LocalDate effectiveEnd = plan.getInterviewDate().isBefore(today) ? today : plan.getInterviewDate();
            List<AiCareerService.PrepDayBudget> fullBudgets = buildScheduleBudgets(today, effectiveEnd, plan.getDailyMinutes());

            Map<LocalDate, Integer> completedMinutesByDate = new LinkedHashMap<>();
            List<String> completedTitles = new ArrayList<>();
            for (InterviewPrepPlanTask t : plan.getTasks()) {
                if (t.isCompleted()) {
                    completedMinutesByDate.merge(t.getScheduledDate(), t.getEstimatedMinutes(), Integer::sum);
                    completedTitles.add(t.getTitle());
                }
            }

            List<AiCareerService.PrepDayBudget> remainingBudgets = new ArrayList<>();
            for (AiCareerService.PrepDayBudget b : fullBudgets) {
                int used = completedMinutesByDate.getOrDefault(b.scheduledDate(), 0);
                int remaining = b.remainingMinutes() - used;
                if (remaining >= 15) {
                    remainingBudgets.add(new AiCareerService.PrepDayBudget(b.dayNumber(), b.scheduledDate(), remaining));
                }
            }
            if (remainingBudgets.isEmpty()) {
                throw new ConflictException("No remaining daily time budget is available to regenerate unfinished tasks.");
            }

            // Claim lock ONLY after all checks succeed.
            int claimed = planRepository.claimGenerationLock(planId, userId, now, staleBefore, lockToken);
            if (claimed == 0) {
                throw new ConflictException("This preparation plan is already regenerating. Please wait a moment.");
            }

            InterviewDtos.GroundingSummary summary = InterviewDtos.GroundingSummary.fromJson(
                    objectMapper, plan.getGroundingSummaryJson()
            );
            String candidateCtx = InterviewContextBuilder.compactGroundingContextFromSummary(summary);
            InterviewAnalyticsDtos.AnalyticsResponse analytics =
                    analyticsService.getAnalytics(null, null, null, null, null, null);
            List<String> weakTopics = analytics.weakTopics();
            List<String> missingConcepts = analytics.frequentMissingConcepts().stream()
                    .limit(6)
                    .map(InterviewAnalyticsDtos.FrequencyItem::text)
                    .toList();

            AiCareerService.PrepPlanGenerationInput genInput = new AiCareerService.PrepPlanGenerationInput(
                    InterviewContextBuilder.sanitizeShortField(plan.getTargetRole(), 180),
                    plan.getRoleTrack(),
                    InterviewContextBuilder.sanitizeShortField(plan.getCompany(), 150),
                    plan.getCompanyCategory(),
                    effectiveEnd,
                    plan.getDailyMinutes(),
                    plan.isJdIsPartial(),
                    JsonUtils.fromJsonList(objectMapper, plan.getSelectedTopicsJson()),
                    weakTopics,
                    missingConcepts,
                    candidateCtx,
                    InterviewContextBuilder.sanitizeForPrompt(
                            InterviewContextBuilder.redactPii(plan.getJobDescription(), null, null), 2800)
            );
            return new RegenPrep(genInput, remainingBudgets, completedTitles, weakTopics);
        });

        try {
            // External AI call outside DB transactions.
            AiCareerService.PrepPlanGenerationResult aiResult =
                    aiCareerService.generateInterviewPrepPlan(prep.genInput(), prep.remainingBudgets(), prep.completedTitles(), PROMPT_VERSION_4C);

            Map<Integer, LocalDate> dateByDay = new LinkedHashMap<>();
            for (AiCareerService.PrepDayBudget b : prep.remainingBudgets()) {
                dateByDay.put(b.dayNumber(), b.scheduledDate());
            }

            return writeTx.execute(status -> {
                InterviewPrepPlan plan = planRepository.findByIdAndUserId(planId, userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Preparation plan was deleted while regenerating."));
                if (!lockToken.equals(plan.getGenerationLockToken())) {
                    throw new ConflictException("Plan regeneration was superseded. Please refresh.");
                }

                // Remove ONLY unfinished tasks; keep every completed task untouched!
                plan.getTasks().removeIf(t -> !t.isCompleted());
                int maxOrder = plan.getTasks().stream().mapToInt(InterviewPrepPlanTask::getTaskOrder).max().orElse(0);
                User user = plan.getUser();
                for (AiCareerService.GeneratedPrepTask gt : aiResult.plan().tasks()) {
                    InterviewPrepPlanTask t = new InterviewPrepPlanTask();
                    t.setPlan(plan);
                    t.setUser(user);
                    t.setDayNumber(gt.dayNumber());
                    t.setScheduledDate(dateByDay.getOrDefault(gt.dayNumber(), LocalDate.now(clock)));
                    t.setTitle(gt.title());
                    t.setDescription(gt.description());
                    t.setTaskCategory(gt.taskCategory());
                    t.setEstimatedMinutes(gt.estimatedMinutes());
                    t.setPriority(gt.priority());
                    t.setTopic(gt.topic());
                    t.setCompleted(false);
                    t.setTaskOrder(++maxOrder);
                    plan.getTasks().add(t);
                }

                plan.setWeakTopicsSnapshotJson(JsonUtils.toJson(objectMapper, prep.weakTopics()));
                plan.setFinalChecklistJson(JsonUtils.toJson(objectMapper, aiResult.plan().finalChecklist()));
                plan.setGenerationProvider(aiResult.provider());
                plan.setGenerationModel(aiResult.model());
                plan.setPromptVersion(aiResult.promptVersion());
                plan.setGenerationInProgressSince(null);
                plan.setGenerationLockToken(null);

                return InterviewPrepPlanDtos.PlanResponse.from(planRepository.saveAndFlush(plan), objectMapper);
            });
        } catch (RuntimeException ex) {
            releaseLockSafely(planId, lockToken);
            throw ex;
        }
    }

    public InterviewPrepPlanDtos.PlanResponse updatePlan(Long planId, InterviewPrepPlanDtos.UpdatePlanRequest req) {
        Long userId = currentUserService.requireCurrentUserId();
        return writeTx.execute(status -> {
            InterviewPrepPlan plan = planRepository.findByIdAndUserId(planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation plan not found with id: " + planId));
            if (req.title() != null && !req.title().isBlank()) {
                plan.setTitle(req.title().trim());
            }
            if (req.interviewDate() != null) {
                plan.setInterviewDate(req.interviewDate());
            }
            if (req.dailyMinutes() != null) {
                plan.setDailyMinutes(req.dailyMinutes());
            }
            if (req.status() != null && !req.status().isBlank()) {
                String st = req.status().trim().toUpperCase(Locale.ROOT);
                if (!ALLOWED_PLAN_STATUSES.contains(st)) {
                    throw new IllegalArgumentException("Invalid status '" + req.status() + "'. Allowed: ACTIVE, COMPLETED, ARCHIVED.");
                }
                plan.setStatus(st);
            }
            if (req.finalChecklist() != null) {
                plan.setFinalChecklistJson(JsonUtils.toJson(objectMapper, sanitizeTopics(req.finalChecklist())));
            }
            return InterviewPrepPlanDtos.PlanResponse.from(planRepository.save(plan), objectMapper);
        });
    }

    public void deletePlan(Long planId) {
        Long userId = currentUserService.requireCurrentUserId();
        writeTx.executeWithoutResult(status -> {
            InterviewPrepPlan plan = planRepository.findByIdAndUserId(planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation plan not found with id: " + planId));
            planRepository.delete(plan);
        });
    }

    public InterviewPrepPlanDtos.PlanTaskResponse addTask(Long planId, InterviewPrepPlanDtos.CreateTaskRequest req) {
        Long userId = currentUserService.requireCurrentUserId();
        String category = normalizeTaskCategory(req.taskCategory());
        String priority = normalizePriority(req.priority());
        return writeTx.execute(status -> {
            InterviewPrepPlan plan = planRepository.findByIdAndUserId(planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation plan not found with id: " + planId));
            int dayNum = Math.max(1, (int) ChronoUnit.DAYS.between(LocalDate.now(clock), req.scheduledDate()) + 1);
            int maxOrder = plan.getTasks().stream().mapToInt(InterviewPrepPlanTask::getTaskOrder).max().orElse(0);

            InterviewPrepPlanTask task = new InterviewPrepPlanTask();
            task.setPlan(plan);
            task.setUser(plan.getUser());
            task.setDayNumber(dayNum);
            task.setScheduledDate(req.scheduledDate());
            task.setTitle(req.title().trim());
            task.setDescription(req.description() != null ? req.description().trim() : null);
            task.setTaskCategory(category);
            task.setEstimatedMinutes(req.estimatedMinutes());
            task.setPriority(priority);
            task.setTopic(req.topic() != null && !req.topic().isBlank() ? req.topic().trim() : null);
            task.setCompleted(false);
            task.setTaskOrder(maxOrder + 1);
            return InterviewPrepPlanDtos.PlanTaskResponse.from(taskRepository.save(task));
        });
    }

    public InterviewPrepPlanDtos.PlanTaskResponse updateTask(
            Long planId, Long taskId, InterviewPrepPlanDtos.UpdateTaskRequest req) {
        Long userId = currentUserService.requireCurrentUserId();
        return writeTx.execute(status -> {
            InterviewPrepPlanTask task = taskRepository.findByIdAndPlanIdAndUserId(taskId, planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation task not found with id: " + taskId));
            if (req.scheduledDate() != null) task.setScheduledDate(req.scheduledDate());
            if (req.title() != null && !req.title().isBlank()) task.setTitle(req.title().trim());
            if (req.description() != null) task.setDescription(req.description().trim());
            if (req.taskCategory() != null && !req.taskCategory().isBlank()) {
                task.setTaskCategory(normalizeTaskCategory(req.taskCategory()));
            }
            if (req.estimatedMinutes() != null) task.setEstimatedMinutes(req.estimatedMinutes());
            if (req.priority() != null && !req.priority().isBlank()) {
                task.setPriority(normalizePriority(req.priority()));
            }
            if (req.topic() != null) task.setTopic(req.topic().trim());
            if (req.completed() != null) {
                task.setCompleted(req.completed());
                task.setCompletedAt(req.completed() ? LocalDateTime.now() : null);
            }
            return InterviewPrepPlanDtos.PlanTaskResponse.from(taskRepository.save(task));
        });
    }

    public InterviewPrepPlanDtos.PlanTaskResponse toggleTask(Long planId, Long taskId) {
        Long userId = currentUserService.requireCurrentUserId();
        return writeTx.execute(status -> {
            InterviewPrepPlanTask task = taskRepository.findByIdAndPlanIdAndUserId(taskId, planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation task not found with id: " + taskId));
            boolean next = !task.isCompleted();
            task.setCompleted(next);
            task.setCompletedAt(next ? LocalDateTime.now() : null);
            return InterviewPrepPlanDtos.PlanTaskResponse.from(taskRepository.save(task));
        });
    }

    public void deleteTask(Long planId, Long taskId) {
        Long userId = currentUserService.requireCurrentUserId();
        writeTx.executeWithoutResult(status -> {
            InterviewPrepPlanTask task = taskRepository.findByIdAndPlanIdAndUserId(taskId, planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation task not found with id: " + taskId));
            taskRepository.delete(task);
        });
    }

    /**
     * Strictly idempotent sync to Career Roadmap / Daily Planner using (user_id, source_ref_key) uniqueness.
     * Re-running never duplicates tasks.
     */
    public InterviewPrepPlanDtos.SyncPlannerResponse syncToPlanner(
            Long planId, InterviewPrepPlanDtos.SyncPlannerRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        Set<Long> requestedIds = (request != null && request.taskIds() != null && !request.taskIds().isEmpty())
                ? new LinkedHashSet<>(request.taskIds())
                : null;

        return writeTx.execute(status -> {
            InterviewPrepPlan plan = planRepository.findByIdAndUserId(planId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Preparation plan not found with id: " + planId));
            User user = plan.getUser();

            int created = 0;
            int alreadySynced = 0;
            List<Long> syncedTaskIds = new ArrayList<>();

            for (InterviewPrepPlanTask task : plan.getTasks()) {
                if (requestedIds != null && !requestedIds.contains(task.getId())) {
                    continue;
                }
                if (requestedIds == null && task.isCompleted() && task.getPlannerTask() == null) {
                    continue;
                }
                String refKey = "prep-task:" + task.getId();
                if (task.getPlannerTask() != null) {
                    alreadySynced++;
                    syncedTaskIds.add(task.getId());
                    continue;
                }
                Optional<PlannerTask> existing = plannerTaskRepository.findByUserIdAndSourceRefKey(userId, refKey);
                if (existing.isPresent()) {
                    task.setPlannerTask(existing.get());
                    if (task.getSyncedAt() == null) task.setSyncedAt(LocalDateTime.now());
                    taskRepository.save(task);
                    alreadySynced++;
                    syncedTaskIds.add(task.getId());
                    continue;
                }

                PlannerTask pt = new PlannerTask();
                pt.setUser(user);
                pt.setTitle(truncate(task.getTitle(), 195));
                pt.setDescription(buildPlannerDescription(plan, task));
                pt.setTaskDate(task.getScheduledDate());
                pt.setCategory(mapToPlannerCategory(task.getTaskCategory()));
                pt.setPriority(parsePriority(task.getPriority()));
                pt.setEstimatedMinutes(task.getEstimatedMinutes());
                pt.setCompleted(task.isCompleted());
                pt.setCompletedAt(task.getCompletedAt());
                pt.setAiGenerated(true);
                pt.setSourceRefKey(refKey);
                pt = plannerTaskRepository.save(pt);

                task.setPlannerTask(pt);
                task.setSyncedAt(LocalDateTime.now());
                taskRepository.save(task);
                created++;
                syncedTaskIds.add(task.getId());
            }

            String message = created > 0
                    ? "Added " + created + " task(s) to Career Roadmap (" + alreadySynced + " already synced)."
                    : "All selected tasks are already synced to Career Roadmap (" + alreadySynced + " total).";
            return new InterviewPrepPlanDtos.SyncPlannerResponse(planId, created, alreadySynced, syncedTaskIds, message);
        });
    }

    /**
     * Explicit user action: add a one-click revision task from a weak interview topic idempotently.
     */
    public InterviewPrepPlanDtos.RevisionTaskResponse addWeakTopicRevisionTask(
            InterviewPrepPlanDtos.RevisionTaskRequest req) {
        Long userId = currentUserService.requireCurrentUserId();
        LocalDate targetDate = req.targetDate() != null ? req.targetDate() : LocalDate.now(clock);
        int minutes = req.estimatedMinutes() != null ? req.estimatedMinutes() : 30;
        String cleanTopic = req.topic().trim();
        String slug = cleanTopic.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        if (slug.length() > 60) slug = slug.substring(0, 60);
        String refKey = "weak-topic:" + targetDate + ":" + slug;

        return writeTx.execute(status -> {
            Optional<PlannerTask> existing = plannerTaskRepository.findByUserIdAndSourceRefKey(userId, refKey);
            if (existing.isPresent()) {
                PlannerTask pt = existing.get();
                return new InterviewPrepPlanDtos.RevisionTaskResponse(
                        pt.getId(), false, pt.getTitle(), pt.getTaskDate(),
                        "Revision task for '" + cleanTopic + "' is already scheduled on " + targetDate + "."
                );
            }
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            PlannerTask pt = new PlannerTask();
            pt.setUser(user);
            pt.setTitle(truncate("Revise weak interview topic: " + cleanTopic, 195));
            pt.setDescription(req.detail() != null && !req.detail().isBlank()
                    ? req.detail().trim()
                    : "Focused revision session triggered from Interview Analytics for topic '" + cleanTopic + "'.");
            pt.setTaskDate(targetDate);
            pt.setCategory(PlannerCategory.INTERVIEW_PREP);
            pt.setPriority(Priority.HIGH);
            pt.setEstimatedMinutes(minutes);
            pt.setAiGenerated(false);
            pt.setSourceRefKey(refKey);
            pt = plannerTaskRepository.save(pt);
            return new InterviewPrepPlanDtos.RevisionTaskResponse(
                    pt.getId(), true, pt.getTitle(), pt.getTaskDate(),
                    "Added revision task for '" + cleanTopic + "' to Career Roadmap (" + targetDate + ")."
            );
        });
    }

    /**
     * Explicit user action: track a weak topic/skill inside Skill Development idempotently.
     */
    public InterviewPrepPlanDtos.TrackSkillResponse trackWeakSkill(InterviewPrepPlanDtos.TrackSkillRequest req) {
        Long userId = currentUserService.requireCurrentUserId();
        String skillName = req.skillName().trim();
        SkillCategory cat = parseSkillCategory(req.category());

        return writeTx.execute(status -> {
            Optional<Skill> existing = skillRepository.findByUserIdAndNameIgnoreCase(userId, skillName);
            if (existing.isPresent()) {
                Skill s = existing.get();
                return new InterviewPrepPlanDtos.TrackSkillResponse(
                        s.getId(), s.getName(), false, "'" + s.getName() + "' is already tracked in Skill Development."
                );
            }
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            Skill skill = new Skill();
            skill.setUser(user);
            skill.setName(truncate(skillName, 120));
            skill.setCategory(cat);
            skill.setCurrentLevel(1);
            skill.setTargetLevel(4);
            skill.setStatus(SkillStatus.LEARNING);
            skill.setHoursLogged(BigDecimal.ZERO);
            skill.setTargetHours(BigDecimal.valueOf(15));
            skill = skillRepository.save(skill);
            return new InterviewPrepPlanDtos.TrackSkillResponse(
                    skill.getId(), skill.getName(), true,
                    "Added '" + skill.getName() + "' to Skill Development."
            );
        });
    }

    /**
     * Fetches verified job context from Job Finder or Application Tracker for Interview Coach handoff.
     * Clearly flags partial snippets vs full JDs and preserves source attribution.
     */
    public InterviewPrepPlanDtos.JobContextResponse getJobContext(
            Long jobListingId, Long jobApplicationId, Long resumeId) {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> {
            if (jobListingId == null && jobApplicationId == null) {
                throw new IllegalArgumentException("Provide either jobListingId or jobApplicationId.");
            }

            Resume resume = null;
            JobFinderProfile finderProfile = null;
            if (resumeId != null) {
                resume = resumeRepository.findByIdAndUserId(resumeId, userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Resume not found with id: " + resumeId));
                finderProfile = jobFinderProfileRepository.findByUserIdAndResumeId(userId, resume.getId()).orElse(null);
            }

            Set<String> candidateSkillsLower = new LinkedHashSet<>();
            if (resume != null) {
                for (String s : JsonUtils.fromJsonList(objectMapper, resume.getExtractedSkillsJson())) {
                    if (s != null && !s.isBlank()) candidateSkillsLower.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }
            if (finderProfile != null) {
                for (String s : JsonUtils.fromJsonList(objectMapper, finderProfile.getSkillsJson())) {
                    if (s != null && !s.isBlank()) candidateSkillsLower.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }

            if (jobListingId != null) {
                JobListing listing = jobListingRepository.findById(jobListingId)
                        .orElseThrow(() -> new ResourceNotFoundException("Job listing not found with id: " + jobListingId));
                List<String> reqSkills = com.careerpilot.jobfinder.source.JobNormalizerSupport.filterKnownSkills(
                        JsonUtils.fromJsonList(objectMapper, listing.getRequiredSkillsJson()));
                List<String> matched = new ArrayList<>();
                List<String> missing = new ArrayList<>();
                if (!candidateSkillsLower.isEmpty() && !reqSkills.isEmpty()) {
                    for (String rs : reqSkills) {
                        if (candidateSkillsLower.contains(rs.trim().toLowerCase(Locale.ROOT))) {
                            matched.add(rs);
                        } else {
                            missing.add(rs);
                        }
                    }
                }
                String desc = listing.getDescriptionSnippet() != null ? listing.getDescriptionSnippet().trim() : "";
                return new InterviewPrepPlanDtos.JobContextResponse(
                        "JOB_FINDER",
                        listing.getId(),
                        null,
                        resume != null ? resume.getId() : null,
                        resume != null ? resume.getTitle() : null,
                        listing.getTitle(),
                        listing.getCompany(),
                        listing.getRoleCategory(),
                        mapRoleCategoryToTrack(listing.getRoleCategory(), listing.getTitle()),
                        "GENERAL",
                        desc,
                        true,
                        "Partial source snippet from " + listing.getSourceAttribution()
                                + " — paste the full job description below for deeper tailoring. Missing requirements are never invented.",
                        listing.getSourceName(),
                        listing.getSourceAttribution(),
                        listing.getApplyUrl(),
                        matched,
                        missing
                );
            }

            JobApplication app = jobApplicationService.findEntity(jobApplicationId);
            String desc = app.getJobDescription() != null ? app.getJobDescription().trim() : "";
            boolean isPartial = desc.length() < 200;
            return new InterviewPrepPlanDtos.JobContextResponse(
                    "APPLICATION_TRACKER",
                    null,
                    app.getId(),
                    resume != null ? resume.getId() : null,
                    resume != null ? resume.getTitle() : null,
                    app.getRoleTitle(),
                    app.getCompany(),
                    null,
                    mapRoleCategoryToTrack(null, app.getRoleTitle()),
                    "GENERAL",
                    desc,
                    isPartial,
                    isPartial
                            ? "Short or missing job description in Application Tracker — paste the full JD for stronger tailoring."
                            : "Full job description loaded from your Application Tracker.",
                    "APPLICATION_TRACKER",
                    "Application Tracker",
                    app.getJobUrl(),
                    List.of(),
                    List.of()
            );
        });
    }

    public static List<AiCareerService.PrepDayBudget> buildScheduleBudgets(
            LocalDate startDate, LocalDate interviewDate, int dailyMinutes) {
        long totalDays = Math.max(1, ChronoUnit.DAYS.between(startDate, interviewDate) + 1);
        int count = (int) Math.min(totalDays, MAX_GENERATED_DAYS);
        List<AiCareerService.PrepDayBudget> budgets = new ArrayList<>();
        if (count == 1) {
            budgets.add(new AiCareerService.PrepDayBudget(1, startDate, dailyMinutes));
            return budgets;
        }
        for (int i = 0; i < count; i++) {
            long offset = Math.round(((double) i * (totalDays - 1)) / (count - 1));
            LocalDate date = startDate.plusDays(offset);
            budgets.add(new AiCareerService.PrepDayBudget(i + 1, date, dailyMinutes));
        }
        return budgets;
    }

    private void releaseLockSafely(Long planId, String lockToken) {
        try {
            writeTx.executeWithoutResult(status -> planRepository.releaseGenerationLock(planId, lockToken));
        } catch (Exception ex) {
            log.warn("Failed to release prep-plan regeneration lock for plan {}: {}", planId, ex.getMessage());
        }
    }

    private static String mapRoleCategoryToTrack(String category, String title) {
        String t = title != null ? title.toLowerCase(Locale.ROOT) : "";
        if (t.contains("firmware")) return "FIRMWARE";
        if (t.contains("embedded")) return "EMBEDDED_SYSTEMS";
        if (t.contains("java")) return "JAVA_BACKEND";
        if (t.contains("python")) return "PYTHON";
        if (t.contains("full stack") || t.contains("fullstack")) return "FULL_STACK";
        if (t.contains("sql") || t.contains("database")) return "SQL_DATABASES";
        if (t.contains("data analyst") || t.contains("analytics")) return "DATA_ANALYTICS";
        if (t.contains("qa") || t.contains("test") || t.contains("sdet")) return "QA_TESTING";
        if (t.contains("devops") || t.contains("cloud") || t.contains("sre")) return "DEVOPS_CLOUD";
        if (category == null) return "SOFTWARE_ENGINEERING";
        return switch (category.toUpperCase(Locale.ROOT)) {
            case "ECE_CORE" -> "ECE_CORE";
            case "ANALYTICS" -> "DATA_ANALYTICS";
            case "TESTING_QA" -> "QA_TESTING";
            case "DEVOPS_CLOUD" -> "DEVOPS_CLOUD";
            default -> "SOFTWARE_ENGINEERING";
        };
    }

    private static String buildPlannerDescription(InterviewPrepPlan plan, InterviewPrepPlanTask task) {
        StringBuilder sb = new StringBuilder();
        if (task.getDescription() != null && !task.getDescription().isBlank()) {
            sb.append(task.getDescription().trim()).append("\n\n");
        }
        sb.append("[Interview Prep Plan: ").append(plan.getTitle()).append("]");
        return sb.toString();
    }

    private static PlannerCategory mapToPlannerCategory(String taskCategory) {
        return switch (taskCategory) {
            case "CODING_DSA", "SQL_PRACTICE" -> PlannerCategory.CODING_PRACTICE;
            case "RESUME_PROJECT" -> PlannerCategory.RESUME_TAILORING;
            case "TECHNICAL_CONCEPTS" -> PlannerCategory.SKILL_BUILDING;
            default -> PlannerCategory.INTERVIEW_PREP;
        };
    }

    private static Priority parsePriority(String raw) {
        try {
            return Priority.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return Priority.MEDIUM;
        }
    }

    private static SkillCategory parseSkillCategory(String raw) {
        if (raw == null || raw.isBlank()) return SkillCategory.OTHER;
        try {
            return SkillCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return SkillCategory.OTHER;
        }
    }

    private static String normalizeRoleTrack(String raw) {
        if (raw == null || raw.isBlank()) return "CUSTOM";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_ROLE_TRACKS.contains(up)) {
            throw new IllegalArgumentException("Invalid role track '" + raw + "'.");
        }
        return up;
    }

    private static String normalizeCompanyCategory(String raw) {
        if (raw == null || raw.isBlank()) return "GENERAL";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_COMPANY_ARCHETYPES.contains(up)) {
            throw new IllegalArgumentException("Invalid company category '" + raw + "'.");
        }
        return up;
    }

    private static String normalizeTaskCategory(String raw) {
        String up = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_TASK_CATEGORIES.contains(up)) {
            throw new IllegalArgumentException("Invalid task category '" + raw + "'.");
        }
        return up;
    }

    private static String normalizePriority(String raw) {
        if (raw == null || raw.isBlank()) return "MEDIUM";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PRIORITIES.contains(up)) {
            throw new IllegalArgumentException("Invalid priority '" + raw + "'. Allowed: LOW, MEDIUM, HIGH.");
        }
        return up;
    }

    private static List<String> sanitizeTopics(List<String> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        Set<String> out = new LinkedHashSet<>();
        for (String s : raw) {
            if (s != null && !s.isBlank()) out.add(InterviewContextBuilder.sanitizeShortField(s, 120));
            if (out.size() >= 10) break;
        }
        return new ArrayList<>(out);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1).trim();
    }

    private record CreatePlanPrep(
            Long jobApplicationId,
            Long jobListingId,
            Long resumeId,
            String company,
            String rawJd,
            boolean jdIsPartial,
            String sourceAttribution,
            List<String> selectedTopics,
            List<String> weakTopics,
            List<String> missingConcepts,
            InterviewContextBuilder.GroundedContext context
    ) {}

    private record RegenPrep(
            AiCareerService.PrepPlanGenerationInput genInput,
            List<AiCareerService.PrepDayBudget> remainingBudgets,
            List<String> completedTitles,
            List<String> weakTopics
    ) {}
}
