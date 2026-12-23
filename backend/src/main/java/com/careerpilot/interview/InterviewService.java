package com.careerpilot.interview;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.common.ConflictException;
import com.careerpilot.common.JsonUtils;
import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationService;
import com.careerpilot.jobfinder.JobFinderProfile;
import com.careerpilot.jobfinder.JobFinderProfileRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.skill.Skill;
import com.careerpilot.skill.SkillRepository;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import com.careerpilot.user.UserProfile;
import com.careerpilot.user.UserProfileRepository;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);

    public static final String PROMPT_VERSION_4B = "interview-4b-v1";
    private static final int DEFAULT_QUESTION_COUNT = 5;
    private static final int LOCK_LEASE_MINUTES = 3;

    private final InterviewSessionRepository sessionRepository;
    private final InterviewQuestionRepository questionRepository;
    private final JobApplicationService jobApplicationService;
    private final ResumeRepository resumeRepository;
    private final JobFinderProfileRepository jobFinderProfileRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserRepository userRepository;
    private final SkillRepository skillRepository;
    private final AiCareerService aiCareerService;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public InterviewService(
            InterviewSessionRepository sessionRepository,
            InterviewQuestionRepository questionRepository,
            JobApplicationService jobApplicationService,
            ResumeRepository resumeRepository,
            JobFinderProfileRepository jobFinderProfileRepository,
            UserProfileRepository userProfileRepository,
            UserRepository userRepository,
            SkillRepository skillRepository,
            AiCareerService aiCareerService,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.sessionRepository = sessionRepository;
        this.questionRepository = questionRepository;
        this.jobApplicationService = jobApplicationService;
        this.resumeRepository = resumeRepository;
        this.jobFinderProfileRepository = jobFinderProfileRepository;
        this.userProfileRepository = userProfileRepository;
        this.userRepository = userRepository;
        this.skillRepository = skillRepository;
        this.aiCareerService = aiCareerService;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    public InterviewCatalog.CatalogResponse getCatalog() {
        return InterviewCatalog.getCatalog();
    }

    public List<InterviewDtos.SessionResponse> listSessions() {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> sessionRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(s -> InterviewDtos.SessionResponse.from(s, objectMapper))
                .toList());
    }

    public InterviewDtos.SessionResponse getSession(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> {
            InterviewSession session = sessionRepository.findByIdAndUserId(id, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview session not found with id: " + id));
            return InterviewDtos.SessionResponse.from(session, objectMapper);
        });
    }

    public InterviewDtos.SessionReportResponse getSessionReport(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> {
            InterviewSession session = sessionRepository.findByIdAndUserId(id, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview session not found with id: " + id));
            return InterviewReportBuilder.build(session, session.getQuestions(), objectMapper);
        });
    }

    public InterviewDtos.GroundingSummary previewGrounding(Long resumeId) {
        Long userId = currentUserService.requireCurrentUserId();
        return readTx.execute(status -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            Resume resume = null;
            JobFinderProfile finderProfile = null;
            if (resumeId != null) {
                resume = resumeRepository.findByIdAndUserId(resumeId, userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Resume not found with id: " + resumeId));
                finderProfile = jobFinderProfileRepository.findByUserIdAndResumeId(userId, resume.getId()).orElse(null);
            }
            UserProfile userProfile = userProfileRepository.findByUserId(userId).orElse(null);
            List<Skill> trackedSkills = skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
            return InterviewContextBuilder.build(
                    objectMapper, user, resume, finderProfile, userProfile, trackedSkills, null
            ).summary();
        });
    }

    /**
     * Runs DB validation/context prep in TX1, invokes external AI OUTSIDE any DB transaction,
     * and persists the session + initial question(s) in TX2.
     */
    public InterviewDtos.SessionResponse createSession(InterviewDtos.CreateSessionRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        String targetRole = request.targetRole().trim();
        String difficulty = normalizeDifficulty(request.difficulty());
        String focusArea = normalizeFocusArea(request.focusArea());
        String mode = normalizeMode(request.mode());
        String roleTrack = normalizeRoleTrack(request.roleTrack());
        String companyCategory = normalizeCompanyCategory(request.companyCategory());
        int questionCount = normalizeQuestionCount(request.questionCount(), mode);
        int maxFollowUpsPerQ = request.maxFollowUpsPerQuestion() != null ? request.maxFollowUpsPerQuestion() : 1;
        int maxTotalFollowUps = request.maxTotalFollowUps() != null ? request.maxTotalFollowUps() : ("ADAPTIVE".equals(mode) ? 3 : 0);

        List<String> selectedTopics = sanitizeTopicList(request.topics());
        List<String> selectedFormats = normalizeFormatList(request.questionTypes(), roleTrack, focusArea, mode);

        boolean useLegacyPhase4A = "BATCH".equals(mode)
                && "CUSTOM".equals(roleTrack)
                && "GENERAL".equals(companyCategory)
                && selectedTopics.isEmpty()
                && (request.questionTypes() == null || request.questionTypes().isEmpty());

        // TX1: Validate ownership and build minimized PII-redacted grounding context.
        CreateSessionPrep prep = readTx.execute(status -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            JobApplication job = null;
            String jd = request.jobDescription();
            String company = request.company();
            if (request.jobApplicationId() != null) {
                job = jobApplicationService.findEntity(request.jobApplicationId());
                if (jd == null || jd.isBlank()) jd = job.getJobDescription();
                if (company == null || company.isBlank()) company = job.getCompany();
            }

            Resume resume = null;
            JobFinderProfile finderProfile = null;
            if (request.resumeId() != null) {
                resume = resumeRepository.findByIdAndUserId(request.resumeId(), userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Resume not found with id: " + request.resumeId()));
                finderProfile = jobFinderProfileRepository.findByUserIdAndResumeId(userId, resume.getId()).orElse(null);
            }

            UserProfile userProfile = userProfileRepository.findByUserId(userId).orElse(null);
            List<Skill> trackedSkills = skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
            InterviewContextBuilder.GroundedContext ctx = InterviewContextBuilder.build(
                    objectMapper, user, resume, finderProfile, userProfile, trackedSkills, jd
            );

            String cleanCompany = (company != null && !company.isBlank()) ? company.trim() : null;
            String cleanJd = (jd != null && !jd.isBlank()) ? jd.trim() : null;
            return new CreateSessionPrep(
                    job != null ? job.getId() : null,
                    resume != null ? resume.getId() : null,
                    cleanCompany,
                    cleanJd,
                    ctx
            );
        });

        InterviewCatalog.CompanyArchetypeOption archetype = InterviewCatalog.companyArchetype(companyCategory);
        AiCareerService.MultiFormatGenerationInput genInput = new AiCareerService.MultiFormatGenerationInput(
                roleTrack,
                InterviewContextBuilder.sanitizeShortField(targetRole, 180),
                InterviewContextBuilder.sanitizeShortField(prep.company(), 150),
                companyCategory,
                archetype.focusDescription(),
                difficulty,
                focusArea,
                prep.context().promptContext(),
                prep.context().sanitizedJobDescription()
        );

        // External AI calls strictly OUTSIDE any DB transaction.
        String provider;
        String model;
        String promptVersion;
        List<InterviewQuestion> builtQuestions = new ArrayList<>();

        if (useLegacyPhase4A) {
            AiCareerService.GroundedQuestionsResult aiResult = aiCareerService.generateGroundedInterviewQuestions(
                    genInput.targetRole(),
                    genInput.company(),
                    difficulty,
                    focusArea,
                    questionCount,
                    prep.context().promptContext(),
                    prep.context().sanitizedJobDescription(),
                    InterviewContextBuilder.PROMPT_VERSION
            );
            provider = aiResult.provider();
            model = aiResult.model();
            promptVersion = aiResult.promptVersion();
            int order = 1;
            for (AiCareerService.GeneratedQuestion gq : aiResult.questions()) {
                InterviewQuestion q = new InterviewQuestion();
                q.setQuestionOrder(order++);
                q.setCategory(gq.category());
                q.setQuestionType(defaultTypeForLegacyCategory(gq.category()));
                q.setDifficulty(difficulty);
                q.setFollowUp(false);
                q.setQuestionText(gq.question());
                q.setGuidance(gq.guidance());
                q.setProgressiveHintsJson("[]");
                q.setHintsUsedCount(0);
                q.setGenerationProvider(provider);
                q.setGenerationModel(model);
                q.setEvaluationCount(0);
                builtQuestions.add(q);
            }
        } else if ("ADAPTIVE".equals(mode)) {
            String firstFormat = selectedFormats.get(0);
            String firstTopic = resolveNextTopic(selectedTopics, roleTrack, 0);
            AiCareerService.SingleMultiFormatResult aiResult = aiCareerService.generateSingleMultiFormatQuestion(
                    genInput, firstFormat, firstTopic,
                    false, null, null, null, List.of(), List.of(), List.of(),
                    PROMPT_VERSION_4B
            );
            provider = aiResult.provider();
            model = aiResult.model();
            promptVersion = aiResult.promptVersion();
            builtQuestions.add(toQuestionEntity(aiResult.question(), 1, difficulty, false, null, null, provider, model));
        } else {
            AiCareerService.BatchMultiFormatResult aiResult = aiCareerService.generateMultiFormatQuestions(
                    genInput, selectedFormats, selectedTopics, questionCount, PROMPT_VERSION_4B
            );
            provider = aiResult.provider();
            model = aiResult.model();
            promptVersion = aiResult.promptVersion();
            int order = 1;
            for (AiCareerService.MultiFormatQuestion mq : aiResult.questions()) {
                builtQuestions.add(toQuestionEntity(mq, order++, difficulty, false, null, null, provider, model));
            }
        }

        // TX2: Persist session and generated question(s).
        final String finalProvider = provider;
        final String finalModel = model;
        final String finalPromptVersion = promptVersion;
        return writeTx.execute(status -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            JobApplication job = prep.jobApplicationId() != null
                    ? jobApplicationService.findEntity(prep.jobApplicationId())
                    : null;
            Resume resume = prep.resumeId() != null
                    ? resumeRepository.findByIdAndUserId(prep.resumeId(), userId)
                            .orElseThrow(() -> new ResourceNotFoundException("Selected resume was removed while generating questions."))
                    : null;

            InterviewSession session = new InterviewSession();
            session.setUser(user);
            session.setJobApplication(job);
            session.setResume(resume);
            session.setTargetRole(targetRole);
            session.setCompany(prep.company());
            session.setCompanyCategory(companyCategory);
            session.setRoleTrack(roleTrack);
            session.setMode(mode);
            session.setSelectedTopicsJson(JsonUtils.toJson(objectMapper, selectedTopics));
            session.setSelectedFormatsJson(JsonUtils.toJson(objectMapper, selectedFormats));
            session.setTargetQuestionCount(questionCount);
            session.setDifficulty(difficulty);
            session.setCurrentDifficulty(difficulty);
            session.setDifficultyHistoryJson("[]");
            session.setMaxFollowUpsPerQuestion(maxFollowUpsPerQ);
            session.setMaxTotalFollowUps(maxTotalFollowUps);
            session.setSessionStatus("NOT_STARTED");
            session.setFocusArea(focusArea);
            session.setJobDescription(prep.rawJd());
            session.setGroundingSummaryJson(JsonUtils.toJson(objectMapper, prep.context().summary()));
            session.setGenerationProvider(finalProvider);
            session.setGenerationModel(finalModel);
            session.setPromptVersion(finalPromptVersion);

            for (InterviewQuestion q : builtQuestions) {
                q.setSession(session);
                session.getQuestions().add(q);
            }

            return InterviewDtos.SessionResponse.from(sessionRepository.save(session), objectMapper);
        });
    }

    /**
     * Generates the next single question in an ADAPTIVE interview session with an atomic lease lock,
     * anti-repetition checks, bounded follow-up gating, and external AI calls strictly outside DB transactions.
     */
    public InterviewDtos.SessionResponse generateNextQuestion(Long sessionId, InterviewDtos.NextQuestionRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        String lockToken = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusMinutes(LOCK_LEASE_MINUTES);
        boolean explicitFollowUp = request != null && Boolean.TRUE.equals(request.requestFollowUp());
        Boolean requestedFollowUpFlag = request != null ? request.requestFollowUp() : null;
        String preferredFormat = (request != null && request.preferredFormat() != null && !request.preferredFormat().isBlank())
                ? request.preferredFormat().trim().toUpperCase(Locale.ROOT)
                : null;
        String preferredTopic = (request != null && request.preferredTopic() != null && !request.preferredTopic().isBlank())
                ? request.preferredTopic().trim()
                : null;

        if (preferredFormat != null && !InterviewCatalog.VALID_FORMATS.contains(preferredFormat)) {
            throw new IllegalArgumentException("Invalid question format '" + preferredFormat + "'.");
        }

        // TX1: Ownership check, state validation, atomic lease lock, and prompt context assembly.
        NextQuestionPrep prep = writeTx.execute(status -> {
            InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview session not found with id: " + sessionId));

            if (!"ADAPTIVE".equalsIgnoreCase(session.getMode())) {
                throw new IllegalArgumentException("Next-question generation is only available for Adaptive sessions.");
            }
            if ("COMPLETED".equalsIgnoreCase(session.getSessionStatus()) || "ENDED_EARLY".equalsIgnoreCase(session.getSessionStatus())) {
                throw new ConflictException("This interview session has already ended (" + session.getSessionStatus() + ").");
            }

            List<InterviewQuestion> questions = session.getQuestions();

            boolean hasUnanswered = questions.stream().anyMatch(q -> q.getAiScore() == null);
            if (hasUnanswered) {
                throw new ConflictException("Please answer and evaluate the current question before generating the next one.");
            }

            InterviewQuestion lastQ = questions.isEmpty() ? null : questions.get(questions.size() - 1);
            List<String> lastMissing = lastQ != null ? JsonUtils.fromJsonList(objectMapper, lastQ.getMissingConceptsJson()) : List.of();
            List<String> lastMistakes = lastQ != null ? JsonUtils.fromJsonList(objectMapper, lastQ.getMistakesJson()) : List.of();

            InterviewAdaptivePolicy.FollowUpEligibility fuElig = InterviewAdaptivePolicy.evaluateFollowUpEligibility(
                    session, questions, lastQ, lastMissing, lastMistakes
            );

            boolean isFollowUp;
            String followUpReason = null;
            Long parentQuestionId = null;
            if (explicitFollowUp) {
                if (!fuElig.allowed()) {
                    throw new ConflictException(fuElig.reason());
                }
                isFollowUp = true;
                followUpReason = fuElig.reason();
                parentQuestionId = lastQ.getId();
            } else if (requestedFollowUpFlag == null && fuElig.allowed() && fuElig.autoRecommended()) {
                isFollowUp = true;
                followUpReason = fuElig.reason();
                parentQuestionId = lastQ.getId();
            } else {
                isFollowUp = false;
            }

            int coreCount = InterviewAdaptivePolicy.coreQuestionsCount(questions);
            int targetCount = session.getTargetQuestionCount() != null ? session.getTargetQuestionCount() : DEFAULT_QUESTION_COUNT;
            if (!isFollowUp && coreCount >= targetCount) {
                throw new ConflictException("Target question count (" + targetCount + ") reached. Complete the session to view your report.");
            }

            List<String> selectedFormats = JsonUtils.fromJsonList(objectMapper, session.getSelectedFormatsJson());
            if (selectedFormats.isEmpty()) {
                selectedFormats = InterviewCatalog.roleTrack(session.getRoleTrack()).recommendedFormats();
            }
            List<String> selectedTopics = JsonUtils.fromJsonList(objectMapper, session.getSelectedTopicsJson());

            String nextFormat;
            String nextTopic;
            if (isFollowUp) {
                nextFormat = preferredFormat != null
                        ? preferredFormat
                        : ("MCQ".equalsIgnoreCase(lastQ.getQuestionType()) ? "CONCEPTUAL" : lastQ.getQuestionType());
                nextTopic = preferredTopic != null
                        ? preferredTopic
                        : (lastQ.getTopic() != null && !lastQ.getTopic().isBlank() ? lastQ.getTopic() : resolveNextTopic(selectedTopics, session.getRoleTrack(), coreCount));
            } else {
                nextFormat = preferredFormat != null ? preferredFormat : selectedFormats.get(coreCount % selectedFormats.size());
                nextTopic = preferredTopic != null ? preferredTopic : resolveNextTopic(selectedTopics, session.getRoleTrack(), coreCount);
            }

            InterviewDtos.GroundingSummary summary = InterviewDtos.GroundingSummary.fromJson(objectMapper, session.getGroundingSummaryJson());
            String candidateContext = InterviewContextBuilder.compactGroundingContextFromSummary(summary);
            String fullName = session.getUser() != null ? session.getUser().getFullName() : null;
            String email = session.getUser() != null ? session.getUser().getEmail() : null;
            String jdContext = session.getJobDescription() != null
                    ? InterviewContextBuilder.sanitizeForPrompt(
                            InterviewContextBuilder.redactPii(session.getJobDescription(), fullName, email), 3000)
                    : "";

            InterviewCatalog.CompanyArchetypeOption archetype = InterviewCatalog.companyArchetype(session.getCompanyCategory());
            AiCareerService.MultiFormatGenerationInput genInput = new AiCareerService.MultiFormatGenerationInput(
                    session.getRoleTrack(),
                    InterviewContextBuilder.sanitizeShortField(session.getTargetRole(), 180),
                    InterviewContextBuilder.sanitizeShortField(session.getCompany(), 150),
                    session.getCompanyCategory(),
                    archetype.focusDescription(),
                    session.getCurrentDifficulty() != null ? session.getCurrentDifficulty() : session.getDifficulty(),
                    session.getFocusArea(),
                    candidateContext,
                    jdContext
            );

            List<String> previousTexts = questions.stream().map(InterviewQuestion::getQuestionText).toList();
            int nextOrder = questions.isEmpty() ? 1 : (questions.get(questions.size() - 1).getQuestionOrder() + 1);

            // Claim generation lease ONLY after all eligibility/state validations succeed.
            int claimed = sessionRepository.claimGenerationLock(sessionId, userId, now, staleBefore, lockToken);
            if (claimed == 0) {
                throw new ConflictException("The next question is already being generated. Please wait a moment.");
            }

            return new NextQuestionPrep(
                    genInput,
                    nextFormat,
                    nextTopic,
                    nextOrder,
                    isFollowUp,
                    parentQuestionId,
                    followUpReason,
                    lastQ != null ? lastQ.getQuestionText() : null,
                    lastQ != null ? lastQ.getUserAnswer() : null,
                    lastMissing,
                    lastMistakes,
                    previousTexts
            );
        });

        try {
            // External AI call strictly OUTSIDE any DB transaction.
            AiCareerService.SingleMultiFormatResult aiResult = aiCareerService.generateSingleMultiFormatQuestion(
                    prep.genInput(),
                    prep.questionType(),
                    prep.topic(),
                    prep.isFollowUp(),
                    prep.followUpReason(),
                    prep.parentQuestionText(),
                    prep.parentAnswerText(),
                    prep.parentMissingConcepts(),
                    prep.parentMistakes(),
                    prep.previousQuestionTexts(),
                    PROMPT_VERSION_4B
            );

            // TX2: Persist generated question and release generation lock atomically.
            return writeTx.execute(status -> {
                InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Interview session was deleted while generating."));
                if (!lockToken.equals(session.getGenerationLockToken())) {
                    throw new ConflictException("Next-question generation was superseded. Please refresh.");
                }

                InterviewQuestion nextQ = toQuestionEntity(
                        aiResult.question(),
                        prep.nextOrder(),
                        prep.genInput().difficulty(),
                        prep.isFollowUp(),
                        prep.parentQuestionId(),
                        prep.followUpReason(),
                        aiResult.provider(),
                        aiResult.model()
                );
                nextQ.setSession(session);
                session.getQuestions().add(nextQ);
                session.setSessionStatus("IN_PROGRESS");
                session.setGenerationInProgressSince(null);
                session.setGenerationLockToken(null);

                return InterviewDtos.SessionResponse.from(sessionRepository.saveAndFlush(session), objectMapper);
            });
        } catch (RuntimeException ex) {
            releaseGenerationLockSafely(sessionId, lockToken);
            throw ex;
        }
    }

    /**
     * Reveals the next progressive hint for a question and persists exact hint usage count.
     */
    public InterviewDtos.HintResponse revealHint(Long questionId) {
        Long userId = currentUserService.requireCurrentUserId();
        return writeTx.execute(status -> {
            InterviewQuestion q = questionRepository.findByIdAndSessionUserId(questionId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview question not found with id: " + questionId));
            List<String> allHints = JsonUtils.fromJsonList(objectMapper, q.getProgressiveHintsJson());
            int total = allHints.size();
            int currentUsed = Math.max(0, Math.min(q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0, total));
            if (currentUsed < total) {
                currentUsed++;
                q.setHintsUsedCount(currentUsed);
                if (q.getFirstHintUsedAt() == null) {
                    q.setFirstHintUsedAt(LocalDateTime.now());
                }
                questionRepository.save(q);
            }
            List<String> revealed = currentUsed > 0 ? new ArrayList<>(allHints.subList(0, currentUsed)) : List.of();
            return new InterviewDtos.HintResponse(q.getId(), currentUsed, total, revealed, currentUsed >= total);
        });
    }

    /**
     * Evaluates an answer:
     * - MCQ: deterministic backend grading (zero external AI calls).
     * - Open / Coding / SQL / Debugging / Scenario / HR / ECE: atomic lock claim (TX1),
     *   external AI evaluation OUTSIDE DB transaction, atomic write + difficulty adjustment (TX2).
     */
    public InterviewDtos.QuestionResponse evaluateAnswer(Long questionId, InterviewDtos.EvaluateAnswerRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        String lockToken = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusMinutes(LOCK_LEASE_MINUTES);

        // TX1: Validate ownership, claim atomic evaluation lock, and assemble full context.
        EvalPrep prep = writeTx.execute(status -> {
            InterviewQuestion existing = questionRepository.findByIdAndSessionUserId(questionId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview question not found with id: " + questionId));

            boolean isMcq = "MCQ".equalsIgnoreCase(existing.getQuestionType());
            if (!isMcq) {
                String ans = request.answer() != null ? request.answer().trim() : "";
                if (ans.length() < 10) {
                    throw new IllegalArgumentException("Answer must be at least 10 characters.");
                }
            }

            int claimed = questionRepository.claimEvaluationLock(existing.getId(), now, staleBefore, lockToken);
            if (claimed == 0) {
                throw new ConflictException("An evaluation is already in progress for this question. Please wait for it to finish.");
            }

            InterviewQuestion locked = questionRepository.findByIdAndSessionUserId(questionId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview question not found with id: " + questionId));
            InterviewSession session = locked.getSession();

            InterviewDtos.GroundingSummary summary = InterviewDtos.GroundingSummary.fromJson(
                    objectMapper, session.getGroundingSummaryJson()
            );
            String candidateContext = InterviewContextBuilder.compactGroundingContextFromSummary(summary);
            String fullName = session.getUser() != null ? session.getUser().getFullName() : null;
            String email = session.getUser() != null ? session.getUser().getEmail() : null;
            String jdContext = session.getJobDescription() != null
                    ? InterviewContextBuilder.sanitizeForPrompt(
                            InterviewContextBuilder.redactPii(session.getJobDescription(), fullName, email), 2500)
                    : "";

            return new EvalPrep(
                    session.getId(),
                    session.getMode(),
                    session.getTargetRole(),
                    session.getRoleTrack(),
                    session.getCompany(),
                    session.getCompanyCategory(),
                    locked.getDifficulty() != null ? locked.getDifficulty() : session.getDifficulty(),
                    session.getFocusArea(),
                    locked.getQuestionType() != null ? locked.getQuestionType() : "CONCEPTUAL",
                    locked.getTopic(),
                    locked.getCategory(),
                    locked.getQuestionText(),
                    locked.getGuidance(),
                    locked.getStructuredPayloadJson(),
                    locked.getHintsUsedCount() != null ? locked.getHintsUsedCount() : 0,
                    locked.getQuestionOrder(),
                    candidateContext,
                    jdContext
            );
        });

        try {
            if ("MCQ".equalsIgnoreCase(prep.questionType())) {
                return gradeMcqDeterministically(userId, questionId, lockToken, request, prep);
            }

            String trimmedAnswer = request.answer().trim();
            boolean useLegacyPhase4A = "BATCH".equalsIgnoreCase(prep.mode())
                    && "CUSTOM".equalsIgnoreCase(prep.roleTrack())
                    && "GENERAL".equalsIgnoreCase(prep.companyCategory())
                    && "CONCEPTUAL".equalsIgnoreCase(prep.questionType())
                    && prep.hintsUsed() == 0;

            // External AI call strictly OUTSIDE any DB transaction.
            AiCareerService.RubricEvaluationResult aiResult = useLegacyPhase4A
                    ? aiCareerService.evaluateInterviewAnswerWithRubric(
                            InterviewContextBuilder.sanitizeShortField(prep.targetRole(), 180),
                            InterviewContextBuilder.sanitizeShortField(prep.company(), 150),
                            prep.difficulty(),
                            prep.focusArea(),
                            prep.category(),
                            prep.questionText(),
                            prep.guidance(),
                            prep.candidateContext(),
                            prep.jobDescription(),
                            InterviewContextBuilder.sanitizeAnswer(trimmedAnswer),
                            InterviewContextBuilder.PROMPT_VERSION
                    )
                    : aiCareerService.evaluateMultiFormatAnswerWithRubric(
                            InterviewContextBuilder.sanitizeShortField(prep.targetRole(), 180),
                            prep.roleTrack(),
                            InterviewContextBuilder.sanitizeShortField(prep.company(), 150),
                            prep.companyCategory(),
                            prep.difficulty(),
                            prep.focusArea(),
                            prep.questionType(),
                            prep.topic(),
                            prep.category(),
                            prep.questionText(),
                            prep.guidance(),
                            prep.structuredPayloadJson(),
                            prep.candidateContext(),
                            prep.jobDescription(),
                            InterviewContextBuilder.sanitizeAnswer(trimmedAnswer),
                            prep.hintsUsed(),
                            PROMPT_VERSION_4B
                    );

            AiCareerService.RubricAnswerEvaluation eval = aiResult.evaluation();
            InterviewDtos.RubricScores rubric = new InterviewDtos.RubricScores(
                    eval.correctness(), eval.completeness(), eval.clarity(), eval.relevance()
            );

            // TX2: Persist rubric evaluation, adjust difficulty (adaptive), refresh status, release lock.
            return writeTx.execute(status -> {
                InterviewQuestion question = questionRepository.findByIdAndSessionUserId(questionId, userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Interview question was deleted while evaluating."));
                if (!lockToken.equals(question.getEvaluationLockToken())) {
                    throw new ConflictException("This evaluation was superseded by a newer request. Please refresh and try again.");
                }

                int previousCount = question.getEvaluationCount() != null
                        ? question.getEvaluationCount()
                        : (question.getAiScore() != null ? 1 : 0);

                question.setUserAnswer(trimmedAnswer);
                question.setSelectedOptionId(null);
                question.setCorrect(null);
                question.setAiScore(eval.overallScore());
                question.setAiFeedback(eval.feedback());
                question.setStrengthsJson(JsonUtils.toJson(objectMapper, eval.strengths()));
                question.setImprovementsJson(JsonUtils.toJson(objectMapper, eval.improvements()));
                question.setSampleAnswer(eval.sampleAnswer());
                question.setRubricScoresJson(JsonUtils.toJson(objectMapper, rubric));
                question.setMissingConceptsJson(JsonUtils.toJson(objectMapper, eval.missingConcepts()));
                question.setMistakesJson(JsonUtils.toJson(objectMapper, eval.mistakes()));
                question.setActionableFeedbackJson(JsonUtils.toJson(objectMapper, eval.actionableFeedback()));
                question.setEvaluationProvider(aiResult.provider());
                question.setEvaluationModel(aiResult.model());
                question.setEvaluationMethod("AI_RUBRIC");
                question.setEvaluationCount(previousCount + 1);
                question.setAnsweredAt(LocalDateTime.now());
                question.setEvaluationInProgressSince(null);
                question.setEvaluationLockToken(null);

                InterviewQuestion saved = questionRepository.save(question);
                updateSessionAfterEvaluation(saved.getSession(), saved, false, null);
                return InterviewDtos.QuestionResponse.from(saved, objectMapper);
            });
        } catch (RuntimeException ex) {
            releaseEvaluationLockSafely(questionId, lockToken);
            throw ex;
        }
    }

    private InterviewDtos.QuestionResponse gradeMcqDeterministically(
            Long userId,
            Long questionId,
            String lockToken,
            InterviewDtos.EvaluateAnswerRequest request,
            EvalPrep prep) {

        String rawOption = request.selectedOptionId() != null && !request.selectedOptionId().isBlank()
                ? request.selectedOptionId().trim()
                : (request.answer() != null ? request.answer().trim() : "");
        String selectedId = rawOption.toUpperCase(Locale.ROOT);
        if (selectedId.isEmpty()) {
            throw new IllegalArgumentException("Please select an MCQ option before submitting.");
        }

        JsonNode payload;
        try {
            payload = objectMapper.readTree(prep.structuredPayloadJson());
        } catch (Exception ex) {
            throw new IllegalStateException("Stored MCQ payload could not be parsed.", ex);
        }

        JsonNode options = payload.path("options");
        String selectedText = null;
        for (JsonNode opt : options) {
            if (selectedId.equalsIgnoreCase(opt.path("id").asText(""))) {
                selectedId = opt.path("id").asText("").trim().toUpperCase(Locale.ROOT);
                selectedText = opt.path("text").asText("");
                break;
            }
        }
        if (selectedText == null) {
            throw new IllegalArgumentException("Selected option '" + selectedId + "' does not match any available choice.");
        }

        String correctOptionId = payload.path("correctOptionId").asText("").trim().toUpperCase(Locale.ROOT);
        String explanation = payload.path("explanation").asText("Answer graded deterministically.");
        boolean isCorrect = selectedId.equalsIgnoreCase(correctOptionId);
        int score = isCorrect ? 10 : 0;
        String formattedAnswer = selectedId + ": " + selectedText;
        String finalSelectedId = selectedId;

        return writeTx.execute(status -> {
            InterviewQuestion question = questionRepository.findByIdAndSessionUserId(questionId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview question was deleted while grading."));
            if (!lockToken.equals(question.getEvaluationLockToken())) {
                throw new ConflictException("This submission was superseded by a newer request.");
            }

            int previousCount = question.getEvaluationCount() != null
                    ? question.getEvaluationCount()
                    : (question.getAiScore() != null ? 1 : 0);

            question.setSelectedOptionId(finalSelectedId);
            question.setCorrect(isCorrect);
            question.setUserAnswer(formattedAnswer);
            question.setAiScore(score);
            question.setAiFeedback((isCorrect ? "Correct (" + finalSelectedId + "). " : "Incorrect (selected " + finalSelectedId + ", correct answer is " + correctOptionId + "). ") + explanation);
            question.setStrengthsJson(JsonUtils.toJson(objectMapper,
                    isCorrect ? List.of("Selected the correct option deterministically.") : List.of()));
            question.setImprovementsJson(JsonUtils.toJson(objectMapper,
                    isCorrect ? List.of() : List.of("Review why option " + correctOptionId + " is accurate.")));
            question.setMissingConceptsJson("[]");
            question.setMistakesJson(JsonUtils.toJson(objectMapper,
                    isCorrect ? List.of() : List.of("Selected distractor option " + finalSelectedId + " instead of " + correctOptionId + ".")));
            question.setActionableFeedbackJson(JsonUtils.toJson(objectMapper,
                    isCorrect
                            ? List.of("Move to the next question or increase difficulty.")
                            : List.of("Re-read the explanation and drill " + (prep.topic() != null ? prep.topic() : "this topic") + ".")));
            question.setRubricScoresJson(null);
            question.setSampleAnswer(correctOptionId + " — " + explanation);
            question.setEvaluationMethod("DETERMINISTIC_MCQ");
            question.setEvaluationProvider("system");
            question.setEvaluationModel("deterministic-mcq-v1");
            question.setEvaluationCount(previousCount + 1);
            question.setAnsweredAt(LocalDateTime.now());
            question.setEvaluationInProgressSince(null);
            question.setEvaluationLockToken(null);

            InterviewQuestion saved = questionRepository.save(question);
            updateSessionAfterEvaluation(saved.getSession(), saved, true, isCorrect);
            return InterviewDtos.QuestionResponse.from(saved, objectMapper);
        });
    }

    private void updateSessionAfterEvaluation(
            InterviewSession session,
            InterviewQuestion evaluatedQ,
            boolean isMcq,
            Boolean isCorrect) {

        List<InterviewQuestion> all = session.getQuestions();
        // Record adaptive difficulty shift when the latest question is evaluated
        if ("ADAPTIVE".equalsIgnoreCase(session.getMode())
                && !all.isEmpty()
                && evaluatedQ.getId().equals(all.get(all.size() - 1).getId())) {
            String baseDifficulty = evaluatedQ.getDifficulty() != null ? evaluatedQ.getDifficulty() : session.getCurrentDifficulty();
            int hintsUsed = evaluatedQ.getHintsUsedCount() != null ? evaluatedQ.getHintsUsedCount() : 0;
            InterviewAdaptivePolicy.DifficultyDecision decision = InterviewAdaptivePolicy.adjustDifficulty(
                    baseDifficulty, evaluatedQ.getAiScore(), hintsUsed, isMcq, isCorrect, evaluatedQ.getQuestionOrder()
            );
            session.setCurrentDifficulty(decision.toDifficulty());

            List<InterviewDtos.DifficultyTransition> history = new ArrayList<>(
                    InterviewReportBuilder.readDifficultyHistory(objectMapper, session.getDifficultyHistoryJson())
            );
            history.removeIf(h -> h.afterQuestionOrder() == evaluatedQ.getQuestionOrder());
            history.add(new InterviewDtos.DifficultyTransition(
                    decision.afterQuestionOrder(),
                    decision.fromDifficulty(),
                    decision.toDifficulty(),
                    decision.score(),
                    decision.hintsUsed(),
                    decision.reason()
            ));
            session.setDifficultyHistoryJson(JsonUtils.toJson(objectMapper, history));
        }

        String nextStatus = InterviewAdaptivePolicy.deriveSessionStatus(session, all);
        session.setSessionStatus(nextStatus);
        if ("COMPLETED".equals(nextStatus)) {
            if (session.getCompletedAt() == null) {
                session.setCompletedAt(LocalDateTime.now());
            }
            InterviewDtos.SessionReportResponse report = InterviewReportBuilder.build(session, all, objectMapper);
            session.setCompletionReportJson(JsonUtils.toJson(objectMapper, report));
        } else if (!"ENDED_EARLY".equals(nextStatus)) {
            session.setCompletedAt(null);
            session.setCompletionReportJson(null);
        }
        sessionRepository.save(session);
    }

    /**
     * Finalizes a session explicitly: COMPLETED only when requirements are actually met;
     * ENDED_EARLY when finished before completion.
     */
    public InterviewDtos.SessionResponse completeSession(Long sessionId, InterviewDtos.CompleteSessionRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        boolean endEarly = request != null && Boolean.TRUE.equals(request.endEarly());

        return writeTx.execute(status -> {
            InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview session not found with id: " + sessionId));
            List<InterviewQuestion> questions = session.getQuestions();
            String derived = InterviewAdaptivePolicy.deriveSessionStatus(session, questions);

            if ("COMPLETED".equals(derived)) {
                session.setSessionStatus("COMPLETED");
            } else if (endEarly) {
                session.setSessionStatus("ENDED_EARLY");
            } else {
                int unanswered = (int) questions.stream().filter(q -> q.getAiScore() == null).count();
                int target = session.getTargetQuestionCount() != null ? session.getTargetQuestionCount() : questions.size();
                int coreAnswered = (int) questions.stream()
                        .filter(q -> q.getAiScore() != null && !Boolean.TRUE.equals(q.getFollowUp()))
                        .count();
                throw new IllegalArgumentException(
                        "Cannot mark session as COMPLETED yet (" + coreAnswered + "/" + target
                                + " core questions answered, " + unanswered + " unanswered). Choose End Session Early to finish now.");
            }

            if (session.getCompletedAt() == null) {
                session.setCompletedAt(LocalDateTime.now());
            }
            InterviewDtos.SessionReportResponse report = InterviewReportBuilder.build(session, questions, objectMapper);
            session.setCompletionReportJson(JsonUtils.toJson(objectMapper, report));
            return InterviewDtos.SessionResponse.from(sessionRepository.save(session), objectMapper);
        });
    }

    public void deleteSession(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        writeTx.executeWithoutResult(status -> {
            InterviewSession session = sessionRepository.findByIdAndUserId(id, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview session not found with id: " + id));
            sessionRepository.delete(session);
        });
    }

    private InterviewQuestion toQuestionEntity(
            AiCareerService.MultiFormatQuestion mq,
            int order,
            String difficulty,
            boolean isFollowUp,
            Long parentQuestionId,
            String followUpReason,
            String provider,
            String model) {
        InterviewQuestion q = new InterviewQuestion();
        q.setQuestionOrder(order);
        q.setCategory(mq.category());
        q.setQuestionType(mq.questionType());
        q.setTopic(mq.topic());
        q.setDifficulty(difficulty);
        q.setFollowUp(isFollowUp);
        q.setParentQuestionId(parentQuestionId);
        q.setFollowUpReason(followUpReason != null && followUpReason.length() > 255
                ? followUpReason.substring(0, 255)
                : followUpReason);
        q.setQuestionText(mq.question());
        q.setGuidance(mq.guidance());
        q.setStructuredPayloadJson(mq.structuredPayloadJson());
        q.setProgressiveHintsJson(JsonUtils.toJson(objectMapper, mq.progressiveHints()));
        q.setHintsUsedCount(0);
        q.setGenerationProvider(provider);
        q.setGenerationModel(model);
        q.setEvaluationCount(0);
        return q;
    }

    private void releaseEvaluationLockSafely(Long questionId, String lockToken) {
        try {
            writeTx.executeWithoutResult(status -> questionRepository.releaseEvaluationLock(questionId, lockToken));
        } catch (Exception cleanupEx) {
            log.warn("Failed to release evaluation lock for question {}: {}", questionId, cleanupEx.getMessage());
        }
    }

    private void releaseGenerationLockSafely(Long sessionId, String lockToken) {
        try {
            writeTx.executeWithoutResult(status -> sessionRepository.releaseGenerationLock(sessionId, lockToken));
        } catch (Exception cleanupEx) {
            log.warn("Failed to release generation lock for session {}: {}", sessionId, cleanupEx.getMessage());
        }
    }

    private static String normalizeMode(String raw) {
        if (raw == null || raw.isBlank()) {
            return "BATCH";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_MODES.contains(upper)) {
            throw new IllegalArgumentException("Invalid mode '" + raw + "'. Allowed: ADAPTIVE, TOPIC_PRACTICE, BATCH.");
        }
        return upper;
    }

    private static String normalizeRoleTrack(String raw) {
        if (raw == null || raw.isBlank()) {
            return "CUSTOM";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_ROLE_TRACKS.contains(upper)) {
            throw new IllegalArgumentException("Invalid role track '" + raw + "'.");
        }
        return upper;
    }

    private static String normalizeCompanyCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return "GENERAL";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_COMPANY_ARCHETYPES.contains(upper)) {
            throw new IllegalArgumentException("Invalid company category '" + raw + "'.");
        }
        return upper;
    }

    private static String normalizeDifficulty(String raw) {
        if (raw == null || raw.isBlank()) {
            return "MID";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_DIFFICULTIES.contains(upper)) {
            throw new IllegalArgumentException("Invalid difficulty '" + raw + "'. Allowed: FRESHER, JUNIOR, MID, SENIOR.");
        }
        return upper;
    }

    private static String normalizeFocusArea(String raw) {
        if (raw == null || raw.isBlank()) {
            return "MIXED";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!InterviewCatalog.VALID_FOCUS_AREAS.contains(upper)) {
            throw new IllegalArgumentException("Invalid focus area '" + raw + "'. Allowed: MIXED, TECHNICAL, DSA, SYSTEM_DESIGN, BEHAVIORAL.");
        }
        return upper;
    }

    private static int normalizeQuestionCount(Integer raw, String mode) {
        if (raw == null) {
            return DEFAULT_QUESTION_COUNT;
        }
        if ("BATCH".equals(mode) && (raw < 3 || raw > 8)) {
            throw new IllegalArgumentException("Batch session question count must be between 3 and 8.");
        }
        if (raw < 1 || raw > 10) {
            throw new IllegalArgumentException("Question count must be between 1 and 10.");
        }
        return raw;
    }

    private static List<String> sanitizeTopicList(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Set<String> clean = new LinkedHashSet<>();
        for (String item : raw) {
            if (item != null && !item.isBlank()) {
                clean.add(InterviewContextBuilder.sanitizeShortField(item, 100));
            }
            if (clean.size() >= 8) break;
        }
        return new ArrayList<>(clean);
    }

    private static List<String> normalizeFormatList(
            List<String> raw,
            String roleTrack,
            String focusArea,
            String mode) {
        if (raw != null && !raw.isEmpty()) {
            Set<String> valid = new LinkedHashSet<>();
            for (String f : raw) {
                if (f == null || f.isBlank()) continue;
                String upper = f.trim().toUpperCase(Locale.ROOT);
                if (!InterviewCatalog.VALID_FORMATS.contains(upper)) {
                    throw new IllegalArgumentException("Invalid question format '" + f + "'.");
                }
                valid.add(upper);
            }
            if (!valid.isEmpty()) {
                return new ArrayList<>(valid);
            }
        }
        if ("BEHAVIORAL".equals(focusArea)) {
            return List.of("HR_BEHAVIORAL", "SCENARIO");
        }
        if ("DSA".equals(focusArea)) {
            return List.of("CODING", "DEBUGGING", "CONCEPTUAL");
        }
        if ("SYSTEM_DESIGN".equals(focusArea)) {
            return List.of("SCENARIO", "CONCEPTUAL");
        }
        List<String> recommended = InterviewCatalog.roleTrack(roleTrack).recommendedFormats();
        return recommended.isEmpty() ? List.of("CONCEPTUAL") : recommended;
    }

    private static String resolveNextTopic(List<String> selectedTopics, String roleTrack, int index) {
        if (selectedTopics != null && !selectedTopics.isEmpty()) {
            return selectedTopics.get(index % selectedTopics.size());
        }
        List<String> defaults = InterviewCatalog.roleTrack(roleTrack).topics();
        if (defaults.isEmpty()) {
            return "Core Fundamentals";
        }
        return defaults.get(index % defaults.size());
    }

    private static String defaultTypeForLegacyCategory(String category) {
        if ("BEHAVIORAL".equalsIgnoreCase(category)) return "HR_BEHAVIORAL";
        if ("PROBLEM_SOLVING".equalsIgnoreCase(category)) return "CODING";
        return "CONCEPTUAL";
    }

    private record CreateSessionPrep(
            Long jobApplicationId,
            Long resumeId,
            String company,
            String rawJd,
            InterviewContextBuilder.GroundedContext context
    ) {}

    private record NextQuestionPrep(
            AiCareerService.MultiFormatGenerationInput genInput,
            String questionType,
            String topic,
            int nextOrder,
            boolean isFollowUp,
            Long parentQuestionId,
            String followUpReason,
            String parentQuestionText,
            String parentAnswerText,
            List<String> parentMissingConcepts,
            List<String> parentMistakes,
            List<String> previousQuestionTexts
    ) {}

    private record EvalPrep(
            Long sessionId,
            String mode,
            String targetRole,
            String roleTrack,
            String company,
            String companyCategory,
            String difficulty,
            String focusArea,
            String questionType,
            String topic,
            String category,
            String questionText,
            String guidance,
            String structuredPayloadJson,
            int hintsUsed,
            int questionOrder,
            String candidateContext,
            String jobDescription
    ) {}
}
