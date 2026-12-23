import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MotionConfig } from 'framer-motion';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { MockInterviewPage } from '../pages/MockInterviewPage';
import { apiClient } from '../services/apiClient';

const SAMPLE_CATALOG = {
  modes: [
    { code: 'ADAPTIVE', label: 'Adaptive Mock Interview', description: 'One question at a time with follow-ups.' },
    { code: 'TOPIC_PRACTICE', label: 'Topic & Format Practice', description: 'Focused topic & format drills.' },
    { code: 'BATCH', label: 'Batch Interview', description: 'Upfront batch session.' },
  ],
  difficultyLevels: ['FRESHER', 'JUNIOR', 'MID', 'SENIOR'],
  roleTracks: [
    {
      code: 'EMBEDDED_SYSTEMS',
      label: 'Embedded Systems',
      defaultRoleTitle: 'Embedded Systems Engineer',
      topics: ['Embedded C & Pointers', 'UART / SPI / I2C / CAN'],
      recommendedFormats: ['ECE_EMBEDDED', 'MCQ', 'DEBUGGING'],
    },
    {
      code: 'SQL_DATABASES',
      label: 'SQL and Databases',
      defaultRoleTitle: 'SQL Engineer',
      topics: ['Window Functions & CTEs'],
      recommendedFormats: ['SQL', 'MCQ'],
    },
  ],
  companyArchetypes: [
    { code: 'GENERAL', label: 'General / Unspecified', focusDescription: 'Balanced fundamentals.' },
    { code: 'CORE_ELECTRONICS', label: 'Core Electronics', focusDescription: 'Circuits, Embedded C, protocols.' },
  ],
  questionFormats: [
    { code: 'CONCEPTUAL', label: 'Technical Conceptual', description: 'Conceptual', deterministicGrading: false },
    { code: 'MCQ', label: 'Multiple Choice (MCQ)', description: 'Deterministic MCQ', deterministicGrading: true },
    { code: 'CODING', label: 'DSA & Coding', description: 'Coding', deterministicGrading: false },
    { code: 'SQL', label: 'SQL Queries', description: 'SQL', deterministicGrading: false },
    { code: 'DEBUGGING', label: 'Debugging Exercise', description: 'Debugging', deterministicGrading: false },
    { code: 'SCENARIO', label: 'Scenario-Based', description: 'Scenario', deterministicGrading: false },
    { code: 'HR_BEHAVIORAL', label: 'HR & Behavioral', description: 'HR', deterministicGrading: false },
    { code: 'ECE_EMBEDDED', label: 'ECE & Embedded', description: 'ECE', deterministicGrading: false },
  ],
  companyDisclaimer: 'Company-oriented practice only — not verified past interview questions.',
  codeEvaluationDisclaimer: 'Logic-based assessment only — code and SQL are NOT executed.',
  writtenEvaluationDisclaimer: 'Written response evaluation only.',
};

function renderPage() {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter>
              <MockInterviewPage />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('Phase 4B Adaptive & Multi-Format Interview Coach', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(apiClient, 'getInterviewCatalog').mockResolvedValue(SAMPLE_CATALOG);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([]);
    vi.spyOn(apiClient, 'getInterviewGroundingPreview').mockResolvedValue({
      sourcesUsed: [],
      skillsIncluded: [],
      projectsIncluded: [],
      internshipsIncluded: [],
      trackedSkillsIncluded: [],
      piiRedacted: true,
      externalAiDisclosure: 'Disclosed.',
    });
  });

  it('supports deterministic MCQ submission without leaking answer key, plus Ended Early report distinction', async () => {
    const user = userEvent.setup();

    const session = {
      id: 71,
      targetRole: 'Embedded Systems Engineer',
      roleTrack: 'EMBEDDED_SYSTEMS',
      companyCategory: 'CORE_ELECTRONICS',
      mode: 'TOPIC_PRACTICE',
      difficulty: 'FRESHER',
      currentDifficulty: 'FRESHER',
      targetQuestionCount: 2,
      totalQuestions: 2,
      answeredCount: 0,
      completionPercent: 0,
      complete: false,
      completionStatus: 'NOT_STARTED',
      totalHintsUsed: 0,
      questions: [
        {
          id: 801,
          questionOrder: 1,
          questionType: 'MCQ',
          topic: 'Embedded C & Pointers',
          difficulty: 'FRESHER',
          followUp: false,
          questionText: 'Which keyword disables compiler caching of a memory-mapped register?',
          structuredPayload: {
            options: [
              { id: 'A', text: 'static' },
              { id: 'B', text: 'volatile' },
              { id: 'C', text: 'const' },
              { id: 'D', text: 'extern' },
            ],
          },
          hintsUsedCount: 0,
          totalHints: 2,
          revealedHints: [],
          aiScore: null,
          evaluationCount: 0,
        },
        {
          id: 802,
          questionOrder: 2,
          questionType: 'SQL',
          topic: 'Window Functions & CTEs',
          difficulty: 'FRESHER',
          followUp: false,
          questionText: 'Write a query selecting top 2 salaries per department.',
          structuredPayload: {
            dialect: 'MySQL',
            schemaSql: 'CREATE TABLE emp (id INT, dept INT, salary INT);',
          },
          hintsUsedCount: 0,
          totalHints: 1,
          revealedHints: [],
          aiScore: null,
          evaluationCount: 0,
        },
      ],
    };

    vi.spyOn(apiClient, 'listInterviewSessions').mockResolvedValue([session]);
    const hintSpy = vi.spyOn(apiClient, 'revealInterviewHint').mockResolvedValue({
      questionId: 801,
      hintsUsedCount: 1,
      totalHints: 2,
      revealedHints: ['Think about compiler optimization barriers.'],
      hintLimitReached: false,
    });
    const evalSpy = vi.spyOn(apiClient, 'evaluateInterviewAnswer').mockResolvedValue({
      ...session.questions[0],
      selectedOptionId: 'B',
      correct: true,
      aiScore: 10,
      evaluationMethod: 'DETERMINISTIC_MCQ',
      evaluationProvider: 'system',
      evaluationModel: 'deterministic-mcq-v1',
      aiFeedback: 'Correct (B). volatile forces re-reads from memory.',
      structuredPayload: {
        options: session.questions[0].structuredPayload.options,
        correctOptionId: 'B',
        explanation: 'volatile forces re-reads from memory.',
      },
      hintsUsedCount: 1,
      totalHints: 2,
      revealedHints: ['Think about compiler optimization barriers.'],
      evaluationCount: 1,
    });
    vi.spyOn(apiClient, 'getInterviewSession').mockResolvedValue({
      ...session,
      answeredCount: 1,
      totalHintsUsed: 1,
      completionPercent: 50,
      completionStatus: 'IN_PROGRESS',
    });
    vi.spyOn(apiClient, 'completeInterviewSession').mockResolvedValue({
      ...session,
      answeredCount: 1,
      totalHintsUsed: 1,
      completionPercent: 50,
      completionStatus: 'ENDED_EARLY',
      complete: false,
      report: {
        sessionId: 71,
        mode: 'TOPIC_PRACTICE',
        sessionStatus: 'ENDED_EARLY',
        roleTrack: 'EMBEDDED_SYSTEMS',
        companyCategory: 'CORE_ELECTRONICS',
        targetQuestionCount: 2,
        questionsGenerated: 2,
        questionsEvaluated: 1,
        unansweredCount: 1,
        completionPercent: 50,
        overallAverageScore: 10,
        unassistedCount: 0,
        unassistedAverageScore: null,
        hintAssistedCount: 1,
        hintAssistedAverageScore: 10,
        totalHintsUsed: 1,
        questionsWithHintsCount: 1,
        mcqTotal: 1,
        mcqAnswered: 1,
        mcqCorrect: 1,
        mcqAccuracyPercent: 100,
        followUpCount: 0,
        startingDifficulty: 'FRESHER',
        endingDifficulty: 'FRESHER',
        difficultyTrajectory: [],
        topicBreakdown: [{ label: 'Embedded C & Pointers', totalQuestions: 1, answeredQuestions: 1, averageScore: 10, hintsUsed: 1 }],
        formatBreakdown: [{ label: 'MCQ', totalQuestions: 1, answeredQuestions: 1, averageScore: 10, hintsUsed: 1 }],
        strongTopics: ['Embedded C & Pointers'],
        weakTopics: [],
        topMissingConcepts: [],
        topMistakes: [],
        recommendedNextSteps: ['Session is unfinished (ENDED_EARLY) — resume remaining questions.'],
        reEvaluatedCount: 0,
        disclosures: ['MCQs graded deterministically.'],
      },
    });

    renderPage();

    // Reveal progressive hint
    await user.click(await screen.findByRole('button', { name: /reveal hint \(0\/2\)/i }));
    expect(hintSpy).toHaveBeenCalledWith(801);
    expect(await screen.findByText(/compiler optimization barriers/i)).toBeInTheDocument();

    // Select MCQ option B and submit deterministically
    await user.click(screen.getByRole('radio', { name: /volatile/i }));
    await user.click(screen.getByRole('button', { name: /submit answer/i }));
    await waitFor(() => expect(evalSpy).toHaveBeenCalledWith(801, { selectedOptionId: 'B' }));
    expect(await screen.findByText(/deterministic mcq result/i)).toBeInTheDocument();
    expect(screen.getByText(/correct \(10 \/ 10\)/i)).toBeInTheDocument();
    expect(screen.getByText(/hint-assisted \(1\)/i)).toBeInTheDocument();

    // Inspect SQL question uses monospace editor + no-execution disclaimer
    await user.click(screen.getByRole('tab', { name: /q2/i }));
    expect(await screen.findByText(/CREATE TABLE emp/i)).toBeInTheDocument();
    expect(screen.getByText(/code and SQL are NOT executed/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/your sql query/i)).toHaveClass('cp-iv__editor--mono');

    // End unfinished session early -> report clearly shows Ended Early + Hint-Assisted avg
    await user.click(screen.getByRole('button', { name: /end session early/i }));
    await user.click(screen.getByRole('button', { name: /confirm end early/i }));
    expect(await screen.findByText(/session performance report/i)).toBeInTheDocument();
    expect(screen.getAllByText('Ended Early').length).toBeGreaterThan(0);
    expect(screen.getByText(/100% \(1\/1\)/i)).toBeInTheDocument();
  });

  it('starts Adaptive interview with role track, company archetype, follow-up, and difficulty shift banner', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'listInterviewSessions').mockResolvedValue([]);

    const created = {
      id: 90,
      targetRole: 'Embedded Systems Engineer',
      roleTrack: 'EMBEDDED_SYSTEMS',
      companyCategory: 'CORE_ELECTRONICS',
      mode: 'ADAPTIVE',
      difficulty: 'JUNIOR',
      currentDifficulty: 'JUNIOR',
      difficultyHistory: [],
      targetQuestionCount: 3,
      totalQuestions: 1,
      answeredCount: 0,
      completionPercent: 0,
      completionStatus: 'NOT_STARTED',
      followUpAllowed: false,
      questions: [
        {
          id: 901,
          questionOrder: 1,
          questionType: 'ECE_EMBEDDED',
          topic: 'UART / SPI / I2C / CAN',
          difficulty: 'JUNIOR',
          followUp: false,
          questionText: 'Compare SPI and I2C wiring and throughput.',
          structuredPayload: { domain: 'Protocols' },
          hintsUsedCount: 0,
          totalHints: 2,
          revealedHints: [],
          aiScore: null,
        },
      ],
    };

    const createSpy = vi.spyOn(apiClient, 'createInterviewSession').mockResolvedValue(created);
    const nextSpy = vi.spyOn(apiClient, 'generateNextInterviewQuestion').mockResolvedValue({
      ...created,
      answeredCount: 1,
      currentDifficulty: 'MID',
      difficultyHistory: [
        {
          afterQuestionOrder: 1,
          fromDifficulty: 'JUNIOR',
          toDifficulty: 'MID',
          score: 9,
          hintsUsed: 0,
          reason: 'Strong score — stepped up to MID.',
        },
      ],
      followUpAllowed: false,
      followUpStatusMessage: 'Session follow-up cap reached.',
      questions: [
        { ...created.questions[0], aiScore: 9, userAnswer: 'SPI uses 4 wires full duplex; I2C uses 2 open-drain wires.' },
        {
          id: 902,
          questionOrder: 2,
          questionType: 'ECE_EMBEDDED',
          topic: 'UART / SPI / I2C / CAN',
          difficulty: 'MID',
          followUp: true,
          parentQuestionId: 901,
          followUpReason: 'Probe clock stretching trade-offs.',
          questionText: 'How does I2C clock stretching affect bus throughput?',
          hintsUsedCount: 0,
          totalHints: 1,
          revealedHints: [],
          aiScore: null,
        },
      ],
    });
    vi.spyOn(apiClient, 'evaluateInterviewAnswer').mockResolvedValue({
      ...created.questions[0],
      aiScore: 9,
      userAnswer: 'SPI uses 4 wires full duplex; I2C uses 2 open-drain wires.',
      aiFeedback: 'Clear comparison.',
      evaluationMethod: 'AI_RUBRIC',
      rubricScores: { correctness: 9, completeness: 9, clarity: 9, relevance: 9 },
      strengths: ['Full-duplex distinction'],
      improvements: [],
      missingConcepts: [],
      mistakes: [],
      actionableFeedback: ['Explore clock stretching'],
      sampleAnswer: 'SPI offers full-duplex push-pull signaling...',
    });
    vi.spyOn(apiClient, 'getInterviewSession').mockResolvedValue({
      ...created,
      answeredCount: 1,
      currentDifficulty: 'MID',
      completionStatus: 'IN_PROGRESS',
      followUpAllowed: true,
      difficultyHistory: [
        {
          afterQuestionOrder: 1,
          fromDifficulty: 'JUNIOR',
          toDifficulty: 'MID',
          score: 9,
          hintsUsed: 0,
          reason: 'Strong score — stepped up to MID.',
        },
      ],
      questions: [
        {
          ...created.questions[0],
          aiScore: 9,
          userAnswer: 'SPI uses 4 wires full duplex; I2C uses 2 open-drain wires.',
        },
      ],
    });

    renderPage();

    await user.click(await screen.findByRole('radio', { name: /adaptive mock interview/i }));
    await user.selectOptions(screen.getByLabelText(/role track/i), 'EMBEDDED_SYSTEMS');
    await user.selectOptions(screen.getByLabelText(/company type/i), 'CORE_ELECTRONICS');
    await user.click(screen.getByRole('button', { name: /start adaptive interview/i }));

    await waitFor(() => expect(createSpy).toHaveBeenCalledTimes(1));
    expect(createSpy.mock.calls[0][0].mode).toBe('ADAPTIVE');
    expect(createSpy.mock.calls[0][0].roleTrack).toBe('EMBEDDED_SYSTEMS');
    expect(createSpy.mock.calls[0][0].companyCategory).toBe('CORE_ELECTRONICS');

    await user.type(screen.getByLabelText(/your answer/i), 'SPI uses 4 wires full duplex; I2C uses 2 open-drain wires.');
    await user.click(screen.getByRole('button', { name: /evaluate answer/i }));
    expect(await screen.findByText(/adaptive level \(JUNIOR → MID\)/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /ask follow-up/i }));
    await waitFor(() => expect(nextSpy).toHaveBeenCalledWith(90, { requestFollowUp: true }));
    expect(await screen.findByRole('heading', { name: /clock stretching/i })).toBeInTheDocument();
  });
});
