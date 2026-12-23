import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { DashboardPage } from '../pages/DashboardPage';
import { ApiError, CareerPilotApiClient, apiClient } from '../services/apiClient';
import {
  buildApplicationPipelineSeries,
  buildWeeklyPlannerSeries,
  calculateCareerReadiness,
  calculatePrepStreak,
  calculateProfileCompletion,
  formatLocalIsoDate,
} from '../utils/dashboardMetrics';

function renderDashboard() {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <MemoryRouter initialEntries={['/app/dashboard']}>
              <DashboardPage />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('Phase 3A apiClient module endpoints, metrics & Live Dashboard', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    document.cookie = 'XSRF-TOKEN=csrf-test-token; path=/';
  });

  it('calls new job, resume multipart upload, skill, and planner apiClient endpoints securely', async () => {
    const client = new CareerPilotApiClient({ baseUrl: 'http://localhost:8080' });
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => JSON.stringify({ id: 42 }),
    });

    await client.updateJobStatus(42, 'INTERVIEW');
    expect(fetchMock).toHaveBeenLastCalledWith(
      'http://localhost:8080/api/jobs/42/status',
      expect.objectContaining({
        method: 'PATCH',
        credentials: 'include',
        headers: expect.objectContaining({
          'Content-Type': 'application/json',
          'X-XSRF-TOKEN': 'csrf-test-token',
        }),
      })
    );

    const file = new File(['resume bytes'], 'resume.pdf', { type: 'application/pdf' });
    await client.uploadResume(file, 'Backend Resume');
    const [, uploadOptions] = fetchMock.mock.calls.at(-1);
    expect(uploadOptions.method).toBe('POST');
    expect(uploadOptions.credentials).toBe('include');
    expect(uploadOptions.headers['X-XSRF-TOKEN']).toBe('csrf-test-token');
    expect(uploadOptions.headers['Content-Type']).toBeUndefined();
    expect(uploadOptions.body).toBeInstanceOf(FormData);

    await client.listPlannerRange('2026-12-01', '2026-12-11');
    expect(fetchMock).toHaveBeenLastCalledWith(
      'http://localhost:8080/api/planner/tasks/range?start=2026-12-01&end=2026-12-11',
      expect.objectContaining({ method: 'GET', credentials: 'include' })
    );

    await client.listSkills('CLOUD_DEVOPS');
    expect(fetchMock).toHaveBeenLastCalledWith(
      'http://localhost:8080/api/skills?category=CLOUD_DEVOPS',
      expect.objectContaining({ method: 'GET', credentials: 'include' })
    );
  });

  it('calculates transparent profile completion, career readiness, streak, and chart series', () => {
    const profileCompletion = calculateProfileCompletion(
      { fullName: 'Aarav Mehta' },
      {
        fullName: 'Aarav Mehta',
        headline: 'Java Developer',
        location: 'Bengaluru',
        educationLevel: 'B.Tech',
        skills: ['Java', 'Spring Boot'],
        experienceLevel: 'Fresher',
        targetRoles: ['Backend Engineer'],
        careerGoals: '',
      }
    );
    expect(profileCompletion.completedCount).toBe(7);
    expect(profileCompletion.totalCount).toBe(8);
    expect(profileCompletion.percent).toBe(88);

    const readiness = calculateCareerReadiness({
      dashboard: {
        resumeCount: 1,
        averageAtsScore: 80,
        interviewSessionCount: 2,
        skillCount: 1,
        todayTaskCount: 2,
        todayCompletedCount: 1,
        jobStats: { activeApplications: 2, interviews: 1, offers: 0 },
      },
      profileCompletion,
      skills: [{ id: 1, name: 'Java', currentLevel: 4, targetLevel: 4, status: 'PROFICIENT' }],
    });
    expect(readiness.score).toBe(80);
    expect(readiness.band).toBe('Interview Ready');

    const today = '2026-12-11';
    const tasks = [
      { id: 1, taskDate: '2026-12-11', completed: true, estimatedMinutes: 45 },
      { id: 2, taskDate: '2026-12-11', completed: false, estimatedMinutes: 30 },
      { id: 3, taskDate: '2026-12-10', completed: true, estimatedMinutes: 60 },
    ];
    expect(calculatePrepStreak(tasks, today)).toBe(2);

    const series = buildWeeklyPlannerSeries(tasks, today, 7);
    expect(series).toHaveLength(7);
    expect(series.at(-1)).toMatchObject({ date: today, label: 'Today', completed: 1, pending: 1 });

    const pipeline = buildApplicationPipelineSeries({
      byStatus: { WISHLIST: 2, APPLIED: 3, INTERVIEW: 1, OFFER: 0 },
    });
    expect(pipeline.map((p) => p.status)).toEqual(['WISHLIST', 'APPLIED', 'INTERVIEW']);
  });

  it('renders live authenticated dashboard metrics, charts, and toggles today tasks', async () => {
    const user = userEvent.setup();
    const today = formatLocalIsoDate();

    vi.spyOn(apiClient, 'fetchCsrf').mockResolvedValue({ headerName: 'X-XSRF-TOKEN' });
    vi.spyOn(apiClient, 'getMe').mockResolvedValue({
      id: 1,
      fullName: 'Meera Nair',
      email: 'meera@example.com',
      onboardingCompleted: true,
      profile: {
        fullName: 'Meera Nair',
        headline: 'Full-Stack Developer',
        location: 'Pune',
        educationLevel: 'B.E.',
        skills: ['React', 'Java'],
        experienceLevel: 'Fresher',
        targetRoles: ['Software Engineer'],
        careerGoals: 'Join a product engineering team',
      },
    });
    let taskCompleted = false;
    const dashSpy = vi.spyOn(apiClient, 'getDashboard').mockImplementation(async () => ({
      jobStats: {
        total: 4,
        byStatus: { WISHLIST: 1, APPLIED: 2, INTERVIEW: 1 },
        activeApplications: 3,
        interviews: 1,
        offers: 0,
      },
      resumeCount: 2,
      averageAtsScore: 84.5,
      comparisonCount: 3,
      interviewSessionCount: 2,
      skillCount: 2,
      totalLearningHours: 14.5,
      todayTaskCount: 1,
      todayCompletedCount: taskCompleted ? 1 : 0,
      upcomingDeadlines: [
        { id: 9, company: 'Nimbus Tech', roleTitle: 'SDE-1', deadlineDate: today, location: 'Remote' },
      ],
      aiStatus: {
        provider: 'groq',
        model: 'openai/gpt-oss-120b',
        configured: true,
        primaryProvider: 'groq',
        fallbackProviders: ['openrouter', 'gemini'],
      },
    }));
    vi.spyOn(apiClient, 'listPlannerRange').mockImplementation(async () => [
      {
        id: 55,
        title: 'Revise Spring Security CSRF notes',
        taskDate: today,
        category: 'SYSTEM_DESIGN',
        priority: 'HIGH',
        estimatedMinutes: 45,
        completed: taskCompleted,
      },
    ]);
    vi.spyOn(apiClient, 'listSkills').mockResolvedValue([
      {
        id: 3,
        name: 'Spring Boot',
        category: 'FRAMEWORK',
        currentLevel: 3,
        targetLevel: 5,
        hoursLogged: 10,
        targetHours: 25,
        status: 'PRACTICING',
      },
    ]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);
    const toggleSpy = vi.spyOn(apiClient, 'togglePlannerTask').mockImplementation(async () => {
      taskCompleted = !taskCompleted;
      return {
        id: 55,
        title: 'Revise Spring Security CSRF notes',
        taskDate: today,
        category: 'SYSTEM_DESIGN',
        priority: 'HIGH',
        estimatedMinutes: 45,
        completed: taskCompleted,
      };
    });

    renderDashboard();

    expect(await screen.findByRole('heading', { name: /welcome back, meera/i })).toBeInTheDocument();
    expect(screen.getByText('100%')).toBeInTheDocument();
    expect(screen.getByText('84.5%')).toBeInTheDocument();
    expect(screen.getByText('14.5h')).toBeInTheDocument();
    expect(screen.getByText(/no active prep streak yet/i)).toBeInTheDocument();
    expect(await screen.findByTestId('weekly-planner-chart', {}, { timeout: 10000 })).toBeInTheDocument();
    expect(await screen.findByTestId('pipeline-chart', {}, { timeout: 10000 })).toBeInTheDocument();
    expect(screen.getByText(/SDE-1 — Nimbus Tech/i)).toBeInTheDocument();

    const taskBtn = screen.getByRole('button', { name: /revise spring security csrf notes/i });
    await user.click(taskBtn);
    expect(toggleSpy).toHaveBeenCalledWith(55);
    await waitFor(() => {
      expect(dashSpy).toHaveBeenCalledTimes(2);
      expect(screen.getByText(/1 of 1 completed/i)).toBeInTheDocument();
      expect(screen.getByText(/1-day prep streak/i)).toBeInTheDocument();
    });
  });

  it('shows error state with Retry and authentic empty states for brand-new accounts', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'fetchCsrf').mockResolvedValue({ headerName: 'X-XSRF-TOKEN' });
    vi.spyOn(apiClient, 'getMe').mockResolvedValue({
      id: 2,
      fullName: 'New User',
      email: 'new@example.com',
      onboardingCompleted: true,
      profile: { fullName: 'New User', skills: [], targetRoles: [] },
    });
    const dashSpy = vi
      .spyOn(apiClient, 'getDashboard')
      .mockRejectedValueOnce(new ApiError('Backend unavailable', 503))
      .mockResolvedValueOnce({
        jobStats: { total: 0, byStatus: {}, activeApplications: 0, interviews: 0, offers: 0 },
        resumeCount: 0,
        averageAtsScore: 0,
        comparisonCount: 0,
        interviewSessionCount: 0,
        skillCount: 0,
        totalLearningHours: 0,
        todayTaskCount: 0,
        todayCompletedCount: 0,
        upcomingDeadlines: [],
        aiStatus: { configured: true, primaryProvider: 'groq', model: 'openai/gpt-oss-120b' },
      });
    vi.spyOn(apiClient, 'listPlannerRange').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listSkills').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);

    renderDashboard();

    expect(await screen.findByRole('alert')).toHaveTextContent('Backend unavailable');
    await user.click(screen.getByRole('button', { name: /retry/i }));

    expect(dashSpy).toHaveBeenCalledTimes(2);
    expect(await screen.findByRole('heading', { name: /welcome back, new/i })).toBeInTheDocument();
    expect(screen.getByText(/no weekly prep tasks logged yet/i)).toBeInTheDocument();
    expect(screen.getByText(/no applications tracked yet/i)).toBeInTheDocument();
    expect(screen.getByText(/nothing scheduled for today/i)).toBeInTheDocument();
  });
});
