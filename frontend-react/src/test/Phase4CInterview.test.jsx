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

function renderInterview(initialEntry = '/app/mock-interview') {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter initialEntries={[initialEntry]}>
              <MockInterviewPage />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('Phase 4C Analytics, Preparation Plans & Job Handoff', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(apiClient, 'getInterviewCatalog').mockResolvedValue(null);
    vi.spyOn(apiClient, 'listInterviewSessions').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([{ id: 7, title: 'Java CV' }]);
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

  it('loads Analytics tab with real metrics, evidence labels, and one-click Revision Task / Track Skill', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getInterviewAnalytics').mockResolvedValue({
      totalSessions: 2,
      completedSessions: 1,
      inProgressSessions: 1,
      endedEarlySessions: 0,
      notStartedSessions: 0,
      totalQuestionsGenerated: 4,
      totalEvaluatedQuestions: 3,
      aiRubricEvaluatedCount: 2,
      reEvaluatedQuestionsCount: 1,
      legacyEvaluatedQuestionsCount: 0,
      overallAverageScore: 6.3,
      aiRubricAverageScore: 4.5,
      rubricSampleCount: 2,
      rubricAverages: { correctness: 4.5, completeness: 4.5, clarity: 5.0, relevance: 4.5 },
      mcqTotal: 1,
      mcqAnswered: 1,
      mcqCorrect: 1,
      mcqAccuracyPercent: 100,
      unassistedCount: 2,
      unassistedAverageScore: 7.5,
      hintAssistedCount: 1,
      hintAssistedAverageScore: 4.0,
      totalHintsUsed: 2,
      sessionTrends: [{ sessionId: 1, date: '2026-12-19', averageScore: 6.3 }],
      dailyTrends: [],
      topicPerformance: [
        { topic: 'SQL Joins', totalQuestions: 2, evaluatedCount: 2, averageScore: 4.5, classification: 'WEAK', hintsUsed: 2 },
        { topic: 'Java Streams', totalQuestions: 1, evaluatedCount: 1, averageScore: 10, classification: 'INSUFFICIENT_DATA', hintsUsed: 0 },
      ],
      roleTrackPerformance: [{ roleTrack: 'JAVA_BACKEND', sessionCount: 2, evaluatedQuestions: 3, averageScore: 6.3 }],
      formatPerformance: [{ questionType: 'SQL', totalQuestions: 2, evaluatedCount: 2, averageScore: 4.5, mcqAccuracyPercent: null, hintsUsed: 2 }],
      difficultyProgression: [],
      strongTopics: [],
      weakTopics: ['SQL Joins'],
      insufficientDataTopics: ['Java Streams'],
      frequentMissingConcepts: [{ text: 'NULL handling', count: 2 }],
      recurringMistakes: [],
      revisionRecommendations: [],
      filterOptions: { roleTracks: ['JAVA_BACKEND'], difficulties: ['JUNIOR'], companies: ['Acme'], modes: ['ADAPTIVE'] },
      disclosures: ['Normalized 0-10 scale.'],
    });
    const revSpy = vi.spyOn(apiClient, 'addWeakTopicRevisionTask').mockResolvedValue({
      plannerTaskId: 99,
      created: true,
      message: 'Scheduled SQL Joins revision.',
    });
    const skillSpy = vi.spyOn(apiClient, 'trackWeakInterviewSkill').mockResolvedValue({
      skillId: 12,
      name: 'SQL Joins',
      created: true,
      message: 'Added SQL Joins.',
    });

    renderInterview();
    await user.click(await screen.findByRole('tab', { name: /overview & analytics/i }));

    expect(await screen.findByText('Weak', {}, { timeout: 10000 })).toBeInTheDocument();
    expect(screen.getByText('Insufficient Data')).toBeInTheDocument();
    expect(screen.getByText(/NULL handling/i)).toBeInTheDocument();
    expect(screen.getByText(/100%/i)).toBeInTheDocument();

    await user.click(screen.getAllByRole('button', { name: /add revision task/i })[0]);
    await waitFor(() => expect(revSpy).toHaveBeenCalledTimes(1));
    await user.click(screen.getAllByRole('button', { name: /track skill/i })[0]);
    await waitFor(() => expect(skillSpy).toHaveBeenCalledWith({ skillName: 'SQL Joins' }));
  });

  it('hydrates Job Finder handoff with partial snippet warning, skill diff, and switches to Preparation Plans sync', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getInterviewJobContext').mockResolvedValue({
      sourceType: 'JOB_FINDER',
      jobListingId: 55,
      resumeId: 7,
      resumeTitle: 'Java CV',
      title: 'Junior Java Engineer',
      company: 'AcmeTech',
      suggestedRoleTrack: 'JAVA_BACKEND',
      suggestedCompanyCategory: 'PRODUCT',
      description: 'Short snippet mentioning Java.',
      jdIsPartial: true,
      jdNotice: 'Partial source snippet from Greenhouse — paste the full JD below.',
      sourceAttribution: 'Greenhouse',
      applyUrl: 'https://example.com/job/55',
      matchedSkills: ['Java'],
      missingSkills: ['Docker'],
    });
    const planObj = {
      id: 301,
      title: 'Junior Java Engineer — AcmeTech Prep Plan',
      targetRole: 'Junior Java Engineer',
      roleTrack: 'JAVA_BACKEND',
      company: 'AcmeTech',
      interviewDate: '2026-12-26',
      dailyMinutes: 60,
      jdIsPartial: true,
      sourceAttribution: 'Greenhouse',
      weakTopicsSnapshot: ['SQL Joins'],
      finalChecklist: ['Review projects'],
      totalTasks: 1,
      completedTasks: 0,
      completionPercent: 0,
      syncedTasksCount: 0,
      totalMinutesPlanned: 30,
      tasks: [
        {
          id: 901,
          planId: 301,
          dayNumber: 1,
          scheduledDate: '2026-12-19',
          title: 'Revise Docker basics',
          description: 'Container images and ports',
          taskCategory: 'TECHNICAL_CONCEPTS',
          estimatedMinutes: 30,
          priority: 'HIGH',
          completed: false,
          syncedToPlanner: false,
        },
      ],
    };
    vi.spyOn(apiClient, 'listPrepPlans').mockResolvedValue([]);
    vi.spyOn(apiClient, 'createPrepPlan').mockResolvedValue(planObj);
    const syncSpy = vi.spyOn(apiClient, 'syncPrepPlanToPlanner').mockResolvedValue({
      planId: 301,
      createdCount: 1,
      alreadySyncedCount: 0,
      syncedTaskIds: [901],
      message: 'Added 1 task(s) to Career Roadmap.',
    });
    vi.spyOn(apiClient, 'getPrepPlan').mockResolvedValue({
      ...planObj,
      syncedTasksCount: 1,
      tasks: [{ ...planObj.tasks[0], syncedToPlanner: true, plannerTaskId: 777 }],
    });

    renderInterview('/app/mock-interview?jobListingId=55&resumeId=7');

    expect(await screen.findByText(/partial snippet/i)).toBeInTheDocument();
    expect(screen.getByText('Docker')).toBeInTheDocument();
    expect(screen.getByText(/prepared from greenhouse/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /build preparation plan/i }));
    await user.click(await screen.findByRole('button', { name: /generate preparation plan/i }, { timeout: 10000 }));
    expect(await screen.findByText('Revise Docker basics')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /sync to career roadmap/i }));
    await waitFor(() => expect(syncSpy).toHaveBeenCalledWith(301));
    expect(await screen.findByText('Synced')).toBeInTheDocument();
  });
});
