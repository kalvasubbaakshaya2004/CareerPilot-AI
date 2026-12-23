import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { AppRoutes } from '../App';
import { apiClient } from '../services/apiClient';

function renderWorkspace(initialRoute = '/app/dashboard') {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <MemoryRouter initialEntries={[initialRoute]}>
              <AppRoutes />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('AppShell navigation & workspace controls', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(apiClient, 'fetchCsrf').mockResolvedValue({ headerName: 'X-XSRF-TOKEN' });
    vi.spyOn(apiClient, 'getMe').mockResolvedValue({
      id: 1,
      fullName: 'Ananya Sharma',
      email: 'ananya@example.com',
      onboardingCompleted: true,
      profile: { headline: 'Java Backend Engineer', skills: ['Java'], targetRoles: ['Backend Engineer'] },
    });
    vi.spyOn(apiClient, 'getDashboard').mockResolvedValue({
      jobStats: { total: 2, byStatus: { APPLIED: 2 }, activeApplications: 2, interviews: 0, offers: 0 },
      resumeCount: 1,
      averageAtsScore: 82,
      comparisonCount: 1,
      interviewSessionCount: 1,
      skillCount: 1,
      totalLearningHours: 4.5,
      todayTaskCount: 2,
      todayCompletedCount: 1,
      upcomingDeadlines: [
        { id: 10, company: 'Acme Cloud', roleTitle: 'Backend Engineer', deadlineDate: '2026-12-18' },
      ],
      aiStatus: {
        provider: 'groq',
        model: 'openai/gpt-oss-120b',
        configured: true,
        primaryProvider: 'groq',
        fallbackProviders: ['openrouter', 'gemini'],
      },
    });
    vi.spyOn(apiClient, 'listPlannerRange').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listSkills').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listComparisons').mockResolvedValue([]);
  });

  it('renders all 9 sidebar navigation items, user profile, and collapses cleanly', async () => {
    const user = userEvent.setup();
    renderWorkspace();

    const sidebar = await screen.findByRole('complementary', { name: /primary sidebar navigation/i });
    const expectedLinks = [
      'Dashboard',
      'AI Job Finder',
      'Resume Studio',
      'Mock Interview',
      'Applications',
      'Skill Development',
      'Career Roadmap',
      'AI Assistant',
      'Settings',
    ];

    for (const label of expectedLinks) {
      expect(within(sidebar).getByRole('link', { name: label })).toBeInTheDocument();
    }
    expect(within(sidebar).getByText('Ananya Sharma')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /collapse sidebar/i }));
    expect(sidebar.className).toContain('cp-sidebar--collapsed');
    expect(screen.getByRole('button', { name: /expand sidebar/i })).toBeInTheDocument();
  });

  it('supports quick-jump search and live notification center interactions', async () => {
    const user = userEvent.setup();
    renderWorkspace();

    const searchInput = await screen.findByLabelText(/search modules/i);
    await user.type(searchInput, 'Resume');
    const listbox = screen.getByRole('listbox', { name: /module quick jump/i });
    const jumpOption = within(listbox).getByRole('button', { name: /resume studio/i });
    await user.click(jumpOption);

    expect(await screen.findByRole('heading', { name: 'Resume Studio' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /notification center/i }));
    expect(await screen.findByText(/upcoming deadline: acme cloud/i)).toBeInTheDocument();
    expect(screen.getByText(/1 goal remaining today/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /mark all read/i }));
  });
});
