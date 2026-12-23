package com.careerpilot.interview;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "interview_questions")
public class InterviewQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private InterviewSession session;

    @Column(name = "question_order", nullable = false)
    private Integer questionOrder;

    @Column(length = 60)
    private String category;

    @Column(name = "question_type", nullable = false, length = 30)
    private String questionType = "CONCEPTUAL";

    @Column(length = 120)
    private String topic;

    @Column(length = 20)
    private String difficulty;

    @Column(name = "is_follow_up", nullable = false)
    private Boolean followUp = false;

    @Column(name = "parent_question_id")
    private Long parentQuestionId;

    @Column(name = "follow_up_reason", length = 255)
    private String followUpReason;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(columnDefinition = "TEXT")
    private String guidance;

    @Lob
    @Column(name = "structured_payload_json", columnDefinition = "LONGTEXT")
    private String structuredPayloadJson;

    @Column(name = "selected_option_id", length = 20)
    private String selectedOptionId;

    @Column(name = "is_correct")
    private Boolean correct;

    @Lob
    @Column(name = "progressive_hints_json", columnDefinition = "LONGTEXT")
    private String progressiveHintsJson;

    @Column(name = "hints_used_count", nullable = false)
    private Integer hintsUsedCount = 0;

    @Column(name = "first_hint_used_at")
    private LocalDateTime firstHintUsedAt;

    @Column(name = "generation_provider", length = 40)
    private String generationProvider;

    @Column(name = "generation_model", length = 120)
    private String generationModel;

    @Column(name = "evaluation_method", length = 30)
    private String evaluationMethod;

    @Lob
    @Column(name = "user_answer", columnDefinition = "LONGTEXT")
    private String userAnswer;

    @Column(name = "ai_score")
    private Integer aiScore;

    @Lob
    @Column(name = "ai_feedback", columnDefinition = "LONGTEXT")
    private String aiFeedback;

    @Lob
    @Column(name = "strengths_json", columnDefinition = "LONGTEXT")
    private String strengthsJson;

    @Lob
    @Column(name = "improvements_json", columnDefinition = "LONGTEXT")
    private String improvementsJson;

    @Lob
    @Column(name = "sample_answer", columnDefinition = "LONGTEXT")
    private String sampleAnswer;

    @Lob
    @Column(name = "rubric_scores_json", columnDefinition = "LONGTEXT")
    private String rubricScoresJson;

    @Lob
    @Column(name = "missing_concepts_json", columnDefinition = "LONGTEXT")
    private String missingConceptsJson;

    @Lob
    @Column(name = "mistakes_json", columnDefinition = "LONGTEXT")
    private String mistakesJson;

    @Lob
    @Column(name = "actionable_feedback_json", columnDefinition = "LONGTEXT")
    private String actionableFeedbackJson;

    @Column(name = "evaluation_provider", length = 40)
    private String evaluationProvider;

    @Column(name = "evaluation_model", length = 120)
    private String evaluationModel;

    @Column(name = "evaluation_count", nullable = false)
    private Integer evaluationCount = 0;

    @Column(name = "evaluation_in_progress_since")
    private LocalDateTime evaluationInProgressSince;

    @Column(name = "evaluation_lock_token", length = 64)
    private String evaluationLockToken;

    @Column(name = "answered_at")
    private LocalDateTime answeredAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public InterviewSession getSession() { return session; }
    public void setSession(InterviewSession session) { this.session = session; }

    public Integer getQuestionOrder() { return questionOrder; }
    public void setQuestionOrder(Integer questionOrder) { this.questionOrder = questionOrder; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getQuestionType() { return questionType; }
    public void setQuestionType(String questionType) { this.questionType = questionType; }

    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }

    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }

    public Boolean getFollowUp() { return followUp; }
    public void setFollowUp(Boolean followUp) { this.followUp = followUp; }

    public Long getParentQuestionId() { return parentQuestionId; }
    public void setParentQuestionId(Long parentQuestionId) { this.parentQuestionId = parentQuestionId; }

    public String getFollowUpReason() { return followUpReason; }
    public void setFollowUpReason(String followUpReason) { this.followUpReason = followUpReason; }

    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    public String getGuidance() { return guidance; }
    public void setGuidance(String guidance) { this.guidance = guidance; }

    public String getStructuredPayloadJson() { return structuredPayloadJson; }
    public void setStructuredPayloadJson(String structuredPayloadJson) { this.structuredPayloadJson = structuredPayloadJson; }

    public String getSelectedOptionId() { return selectedOptionId; }
    public void setSelectedOptionId(String selectedOptionId) { this.selectedOptionId = selectedOptionId; }

    public Boolean getCorrect() { return correct; }
    public void setCorrect(Boolean correct) { this.correct = correct; }

    public String getProgressiveHintsJson() { return progressiveHintsJson; }
    public void setProgressiveHintsJson(String progressiveHintsJson) { this.progressiveHintsJson = progressiveHintsJson; }

    public Integer getHintsUsedCount() { return hintsUsedCount; }
    public void setHintsUsedCount(Integer hintsUsedCount) { this.hintsUsedCount = hintsUsedCount; }

    public LocalDateTime getFirstHintUsedAt() { return firstHintUsedAt; }
    public void setFirstHintUsedAt(LocalDateTime firstHintUsedAt) { this.firstHintUsedAt = firstHintUsedAt; }

    public String getGenerationProvider() { return generationProvider; }
    public void setGenerationProvider(String generationProvider) { this.generationProvider = generationProvider; }

    public String getGenerationModel() { return generationModel; }
    public void setGenerationModel(String generationModel) { this.generationModel = generationModel; }

    public String getEvaluationMethod() { return evaluationMethod; }
    public void setEvaluationMethod(String evaluationMethod) { this.evaluationMethod = evaluationMethod; }

    public String getUserAnswer() { return userAnswer; }
    public void setUserAnswer(String userAnswer) { this.userAnswer = userAnswer; }

    public Integer getAiScore() { return aiScore; }
    public void setAiScore(Integer aiScore) { this.aiScore = aiScore; }

    public String getAiFeedback() { return aiFeedback; }
    public void setAiFeedback(String aiFeedback) { this.aiFeedback = aiFeedback; }

    public String getStrengthsJson() { return strengthsJson; }
    public void setStrengthsJson(String strengthsJson) { this.strengthsJson = strengthsJson; }

    public String getImprovementsJson() { return improvementsJson; }
    public void setImprovementsJson(String improvementsJson) { this.improvementsJson = improvementsJson; }

    public String getSampleAnswer() { return sampleAnswer; }
    public void setSampleAnswer(String sampleAnswer) { this.sampleAnswer = sampleAnswer; }

    public String getRubricScoresJson() { return rubricScoresJson; }
    public void setRubricScoresJson(String rubricScoresJson) { this.rubricScoresJson = rubricScoresJson; }

    public String getMissingConceptsJson() { return missingConceptsJson; }
    public void setMissingConceptsJson(String missingConceptsJson) { this.missingConceptsJson = missingConceptsJson; }

    public String getMistakesJson() { return mistakesJson; }
    public void setMistakesJson(String mistakesJson) { this.mistakesJson = mistakesJson; }

    public String getActionableFeedbackJson() { return actionableFeedbackJson; }
    public void setActionableFeedbackJson(String actionableFeedbackJson) { this.actionableFeedbackJson = actionableFeedbackJson; }

    public String getEvaluationProvider() { return evaluationProvider; }
    public void setEvaluationProvider(String evaluationProvider) { this.evaluationProvider = evaluationProvider; }

    public String getEvaluationModel() { return evaluationModel; }
    public void setEvaluationModel(String evaluationModel) { this.evaluationModel = evaluationModel; }

    public Integer getEvaluationCount() { return evaluationCount; }
    public void setEvaluationCount(Integer evaluationCount) { this.evaluationCount = evaluationCount; }

    public LocalDateTime getEvaluationInProgressSince() { return evaluationInProgressSince; }
    public void setEvaluationInProgressSince(LocalDateTime evaluationInProgressSince) { this.evaluationInProgressSince = evaluationInProgressSince; }

    public String getEvaluationLockToken() { return evaluationLockToken; }
    public void setEvaluationLockToken(String evaluationLockToken) { this.evaluationLockToken = evaluationLockToken; }

    public LocalDateTime getAnsweredAt() { return answeredAt; }
    public void setAnsweredAt(LocalDateTime answeredAt) { this.answeredAt = answeredAt; }
}
