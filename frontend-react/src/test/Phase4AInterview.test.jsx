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
import { ApiError, apiClient } from '../services/apiClient';

function renderInterview() {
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

describe('Phase 4A Mock Interview Studio', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(apiClient, 'getInterviewCatalog').mockResolvedValue(null);
  });

  it('loads resumes, updates grounding preview, clears stale JD when unlinking job, and shows disclosure', async () => {
    const user = userEvent.setup();

    vi.spyOn(apiClient, 'listInterviewSessions').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([
      { id: 12, title: 'Java Backend Resume', fileName: 'java.pdf' },
    ]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([
      { id: 55, roleTitle: 'SDE Intern', company: 'Zoho', jobDescription: 'Java, SQL, REST APIs' },
    ]);
    const previewSpy = vi.spyOn(apiClient, 'getInterviewGroundingPreview').mockImplementation(async (rid) => {
      if (rid === 12) {
        return {
          resumeId: 12,
          resumeTitle: 'Java Backend Resume',
          sourcesUsed: ['Resume (Structured Profile)', 'Tracked Skills'],
          educationIncluded: 'B.E. CS, 2026',
          experienceIncluded: 'FRESHER (~0 yrs)',
          skillsIncluded: ['Java', 'Spring Boot', 'MySQL'],
          projectsIncluded: ['Order API with Spring Boot'],
          internshipsIncluded: ['Backend Intern at Acme'],
          trackedSkillsIncluded: ['System Design (2/4, LEARNING)'],
          piiRedacted: true,
          externalAiDisclosure:
            'Minimized, PII-redacted excerpts from your selected resume, profile, JD, and answer are sent to your configured external AI provider.',
        };
      }
      return {
        resumeId: null,
        resumeTitle: null,
        sourcesUsed: ['User Profile (No Contact PII)'],
        educationIncluded: 'B.E. CS, 2026',
        skillsIncluded: ['Java'],
        projectsIncluded: [],
        internshipsIncluded: [],
        trackedSkillsIncluded: [],
        piiRedacted: true,
        externalAiDisclosure:
          'Minimized, PII-redacted excerpts from your selected resume, profile, JD, and answer are sent to your configured external AI provider.',
      };
    });

    renderInterview();

    expect(await screen.findByText(/pii redacted/i)).toBeInTheDocument();
    expect(screen.getByText(/external ai provider/i)).toBeInTheDocument();

    // Select resume -> preview fetches resumeId=12 and shows projects/internships
    await user.selectOptions(screen.getByLabelText(/ground with resume/i), '12');
    await waitFor(() => expect(previewSpy).toHaveBeenCalledWith(12));
    expect(await screen.findByText(/order api with spring boot/i)).toBeInTheDocument();
    expect(screen.getByText(/backend intern at acme/i)).toBeInTheDocument();

    // Link a job -> populates JD/company/role, then unlink -> clears stale JD and company
    await user.selectOptions(screen.getByLabelText(/link saved job/i), '55');
    expect(screen.getByLabelText(/job context \/ jd/i)).toHaveValue('Java, SQL, REST APIs');
    expect(screen.getByLabelText(/target company/i)).toHaveValue('Zoho');

    await user.selectOptions(screen.getByLabelText(/link saved job/i), '');
    expect(screen.getByLabelText(/job context \/ jd/i)).toHaveValue('');
    expect(screen.getByLabelText(/target company/i)).toHaveValue('');
  });

  it('shows accurate IN_PROGRESS completion (never completed at 1/2), rubric bars, attribution, and preserves draft on failure', async () => {
    const user = userEvent.setup();

    const session = {
      id: 41,
      resumeId: 12,
      resumeTitle: 'Java Backend Resume',
      targetRole: 'Java Backend Engineer',
      company: 'FinTech Corp',
      difficulty: 'FRESHER',
      focusArea: 'MIXED',
      generationProvider: 'groq',
      generationModel: 'openai/gpt-oss-120b',
      promptVersion: 'interview-4a-v1',
      totalQuestions: 2,
      answeredCount: 0,
      completionPercent: 0,
      complete: false,
      completionStatus: 'NOT_STARTED',
      averageScore: null,
      averageRubric: null,
      groundingSummary: {
        resumeId: 12,
        resumeTitle: 'Java Backend Resume',
        sourcesUsed: ['Resume (Structured Profile)'],
        educationIncluded: 'B.E. CS, 2026',
        skillsIncluded: ['Java', 'Spring Boot'],
        projectsIncluded: ['Billing Service'],
        internshipsIncluded: [],
        trackedSkillsIncluded: [],
        piiRedacted: true,
        externalAiDisclosure: 'Minimized excerpts sent externally with PII stripped.',
      },
      questions: [
        {
          id: 501,
          questionOrder: 1,
          category: 'TECHNICAL',
          questionText: 'How does Spring Boot auto-configuration work?',
          guidance: 'Mention conditional annotations and spring.factories / AutoConfiguration.imports.',
          userAnswer: null,
          aiScore: null,
          strengths: [],
          improvements: [],
          missingConcepts: [],
          mistakes: [],
          actionableFeedback: [],
          evaluationCount: 0,
          reEvaluated: false,
          evaluationInProgress: false,
        },
        {
          id: 502,
          questionOrder: 2,
          category: 'BEHAVIORAL',
          questionText: 'Tell me about a bug you resolved in your Billing Service project.',
          guidance: 'Use STAR structure.',
          userAnswer: null,
          aiScore: null,
          strengths: [],
          improvements: [],
          missingConcepts: [],
          mistakes: [],
          actionableFeedback: [],
          evaluationCount: 0,
          reEvaluated: false,
          evaluationInProgress: false,
        },
      ],
    };

    vi.spyOn(apiClient, 'listInterviewSessions').mockResolvedValue([session]);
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

    const evalSpy = vi
      .spyOn(apiClient, 'evaluateInterviewAnswer')
      .mockResolvedValueOnce({
        ...session.questions[0],
        userAnswer: 'Auto-configuration uses @Conditional annotations and imports files.',
        aiScore: 8,
        aiFeedback: 'Clear written explanation of Spring Boot auto-configuration.',
        rubricScores: { correctness: 8, completeness: 7, clarity: 9, relevance: 8 },
        strengths: ['Mentioned @Conditional annotations'],
        improvements: ['Add starter dependency note'],
        missingConcepts: ['AutoConfiguration.imports location in Boot 3'],
        mistakes: [],
        actionableFeedback: ['Inspect META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports'],
        sampleAnswer: 'Spring Boot 3 loads auto-configuration classes from AutoConfiguration.imports...',
        evaluationProvider: 'openrouter',
        evaluationModel: 'meta-llama/llama-3.3-70b-instruct:free',
        evaluationCount: 1,
        reEvaluated: false,
      })
      .mockRejectedValueOnce(new ApiError('AI provider temporarily unavailable (HTTP 503).', 503));

    renderInterview();

    expect(await screen.findByText(/generated by groq · openai\/gpt-oss-120b/i)).toBeInTheDocument();
    expect(screen.getAllByText('Not Started').length).toBeGreaterThan(0);

    // Open grounding disclosure panel
    await user.click(screen.getByRole('button', { name: /show grounding & privacy details/i }));
    expect(screen.getByText(/billing service/i)).toBeInTheDocument();

    // Evaluate Q1 -> 1 of 2 (50%) = In Progress (NOT Completed!)
    const box = screen.getByLabelText(/your answer/i);
    await user.type(box, 'Auto-configuration uses @Conditional annotations and imports files.');
    await user.click(screen.getByRole('button', { name: /evaluate answer/i }));

    expect(await screen.findByText(/openrouter · meta-llama\/llama-3\.3-70b-instruct:free/i)).toBeInTheDocument();
    expect(screen.getByText(/1 of 2 evaluated \(50%\)/i)).toBeInTheDocument();
    expect(screen.getAllByText('In Progress').length).toBeGreaterThan(0);
    expect(screen.queryByText('Completed')).not.toBeInTheDocument();

    // Rubric bars & structured sections rendered
    expect(screen.getByLabelText(/correctness score/i)).toHaveAttribute('aria-valuenow', '8');
    expect(screen.getByLabelText(/completeness score/i)).toHaveAttribute('aria-valuenow', '7');
    expect(screen.getByLabelText(/clarity score/i)).toHaveAttribute('aria-valuenow', '9');
    expect(screen.getByLabelText(/relevance score/i)).toHaveAttribute('aria-valuenow', '8');
    expect(screen.getByText(/autoconfiguration\.imports location in boot 3/i)).toBeInTheDocument();
    expect(screen.getByText(/no factual mistakes flagged/i)).toBeInTheDocument();
    expect(screen.getByText(/voice, tone, and body language are not assessed/i)).toBeInTheDocument();

    // Fail second re-evaluation -> typed draft MUST remain intact!
    await user.clear(box);
    const preservedDraft = 'Updated draft answer that must survive a 503 outage without being cleared.';
    await user.type(box, preservedDraft);
    await user.click(screen.getByRole('button', { name: /re-evaluate answer/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/503/i);
    expect(box).toHaveValue(preservedDraft);
    expect(evalSpy).toHaveBeenCalledTimes(2);
  });

  it('shows honest legacy evaluation notice without fabricated rubric bars and marks re-evaluation transparently', async () => {
    vi.spyOn(apiClient, 'listInterviewSessions').mockResolvedValue([
      {
        id: 42,
        targetRole: 'Data Analyst',
        difficulty: 'JUNIOR',
        focusArea: 'TECHNICAL',
        totalQuestions: 1,
        answeredCount: 1,
        completionPercent: 100,
        complete: true,
        completionStatus: 'COMPLETED',
        averageScore: 7,
        questions: [
          {
            id: 601,
            questionOrder: 1,
            category: 'TECHNICAL',
            questionText: 'Explain SQL window functions.',
            userAnswer: 'ROW_NUMBER, RANK, and DENSE_RANK compute over partitions without collapsing rows.',
            aiScore: 7,
            aiFeedback: 'Solid baseline answer.',
            strengths: ['Distinguished partition behavior'],
            improvements: ['Add example query'],
            rubricScores: null,
            missingConcepts: [],
            mistakes: [],
            actionableFeedback: [],
            evaluationCount: 2,
            reEvaluated: true,
          },
        ],
      },
    ]);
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

    renderInterview();

    expect(await screen.findByText(/legacy evaluation recorded before rubric sub-scores/i)).toBeInTheDocument();
    expect(screen.queryByLabelText(/correctness score/i)).not.toBeInTheDocument();
    expect(screen.getByText(/evaluation #2: re-evaluation replaced the previous stored answer/i)).toBeInTheDocument();
    expect(screen.getAllByText('Completed').length).toBeGreaterThan(0);
  });
});
