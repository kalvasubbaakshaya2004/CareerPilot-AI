import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { MockInterviewPage } from '../pages/MockInterviewPage';
import { SkillsPage } from '../pages/SkillsPage';
import { RoadmapPage } from '../pages/RoadmapPage';
import { AssistantPage } from '../pages/AssistantPage';
import { ApiError, apiClient } from '../services/apiClient';
import { formatLocalIsoDate } from '../utils/dashboardMetrics';

function renderWithProviders(ui) {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter>
              {ui}
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('Phase 3C Modules & Grounded AI Assistant', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('MockInterviewPage creates session, validates answer, evaluates feedback, and deletes session', async () => {
    const user = userEvent.setup();
    const sessionsDb = [];

    vi.spyOn(apiClient, 'listInterviewSessions').mockImplementation(async () => [...sessionsDb]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([]);
    vi.spyOn(apiClient, 'getInterviewCatalog').mockResolvedValue(null);
    vi.spyOn(apiClient, 'getInterviewGroundingPreview').mockResolvedValue({
      resumeId: null,
      resumeTitle: null,
      sourcesUsed: [],
      educationIncluded: null,
      experienceIncluded: null,
      skillsIncluded: [],
      projectsIncluded: [],
      internshipsIncluded: [],
      trackedSkillsIncluded: [],
      piiRedacted: true,
      externalAiDisclosure: 'Minimized, PII-redacted excerpts are sent to the configured AI provider.',
    });
    const createSpy = vi.spyOn(apiClient, 'createInterviewSession').mockImplementation(async (payload) => {
      const created = {
        id: 21,
        targetRole: payload.targetRole,
        company: payload.company,
        difficulty: payload.difficulty,
        focusArea: payload.focusArea,
        questions: [
          {
            id: 301,
            questionOrder: 1,
            category: 'TECHNICAL',
            questionText: 'Explain dependency injection in Spring Boot.',
            guidance: 'Cover constructor injection and IoC container.',
            userAnswer: null,
            aiScore: null,
            strengths: [],
            improvements: [],
          },
        ],
      };
      sessionsDb.unshift(created);
      return created;
    });
    const evalSpy = vi.spyOn(apiClient, 'evaluateInterviewAnswer').mockResolvedValue({
      id: 301,
      questionOrder: 1,
      category: 'TECHNICAL',
      questionText: 'Explain dependency injection in Spring Boot.',
      guidance: 'Cover constructor injection and IoC container.',
      userAnswer: 'Constructor injection keeps dependencies explicit and testable.',
      aiScore: 9,
      aiFeedback: 'Clear and practical answer.',
      strengths: ['Highlighted testability'],
      improvements: ['Mention circular dependency detection'],
      sampleAnswer: 'Spring resolves beans via constructor injection at startup.',
    });
    const deleteSpy = vi.spyOn(apiClient, 'deleteInterviewSession').mockResolvedValue(null);

    renderWithProviders(<MockInterviewPage />);

    expect(await screen.findByText(/no mock interview selected/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/target role/i), 'Java Backend Developer');
    await user.click(screen.getByRole('button', { name: /generate interview session/i }));

    expect(createSpy).toHaveBeenCalledTimes(1);
    expect(await screen.findByText(/explain dependency injection in spring boot/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /show hint/i }));
    expect(screen.getByText(/cover constructor injection/i)).toBeInTheDocument();

    // Validation check (< 10 chars)
    await user.type(screen.getByLabelText(/your answer/i), 'Short');
    await user.click(screen.getByRole('button', { name: /evaluate answer/i }));
    expect(screen.getByRole('alert')).toHaveTextContent(/at least 10 characters/i);

    await user.clear(screen.getByLabelText(/your answer/i));
    await user.type(
      screen.getByLabelText(/your answer/i),
      'Constructor injection keeps dependencies explicit and testable.'
    );
    await user.click(screen.getByRole('button', { name: /evaluate answer/i }));

    expect(evalSpy).toHaveBeenCalledWith(301, 'Constructor injection keeps dependencies explicit and testable.');
    expect(await screen.findByText(/clear and practical answer/i)).toBeInTheDocument();
    expect(screen.getByText(/avg score: 9 \/ 10/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /delete interview session java backend developer/i }));
    await user.click(screen.getByRole('button', { name: /confirm delete/i }));
    expect(deleteSpy).toHaveBeenCalledWith(21);
  });

  it('SkillsPage adds skills, logs hours, generates AI roadmap, and recovers from errors', async () => {
    const user = userEvent.setup();
    const skillsDb = [];
    const logsDb = [];

    vi.spyOn(apiClient, 'listSkills')
      .mockRejectedValueOnce(new ApiError('Skills service error', 500))
      .mockImplementation(async () => [...skillsDb]);
    vi.spyOn(apiClient, 'listSkillLogs').mockImplementation(async () => [...logsDb]);
    vi.spyOn(apiClient, 'createSkill').mockImplementation(async (payload) => {
      const created = { id: 5, ...payload, hoursLogged: 0, aiRoadmap: null };
      skillsDb.push(created);
      return created;
    });
    const logSpy = vi.spyOn(apiClient, 'addSkillLog').mockImplementation(async (id, payload) => {
      const log = { id: 90, skillId: id, ...payload, loggedDate: payload.loggedDate || formatLocalIsoDate() };
      logsDb.unshift(log);
      skillsDb[0].hoursLogged = Number(skillsDb[0].hoursLogged || 0) + payload.hoursSpent;
      return log;
    });
    const roadmapSpy = vi.spyOn(apiClient, 'generateSkillRoadmap').mockImplementation(async (id) => {
      skillsDb[0].aiRoadmap = 'Milestones:\n- Build REST APIs\nPractice Project: Task Tracker';
      return { ...skillsDb[0] };
    });

    renderWithProviders(<SkillsPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Skills service error');
    await user.click(screen.getByRole('button', { name: /retry/i }));
    expect(await screen.findByText(/no skills tracked yet/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /add your first skill/i }));
    await user.type(screen.getByLabelText(/skill name/i), 'Spring Boot');
    await user.click(screen.getByRole('button', { name: /create skill/i }));

    expect(await screen.findByTestId('skills-level-chart', {}, { timeout: 10000 })).toBeInTheDocument();

    await user.type(screen.getByLabelText(/topic practiced/i), 'JPA Entity Mapping');
    await user.click(screen.getByRole('button', { name: /log study session/i }));
    expect(logSpy).toHaveBeenCalled();
    expect(await screen.findByText('JPA Entity Mapping')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /generate ai roadmap/i }));
    expect(roadmapSpy).toHaveBeenCalledWith(5);
    expect(await screen.findByText(/practice project: task tracker/i)).toBeInTheDocument();
  });

  it('RoadmapPage manages tasks, AI daily plan, toggle completion, and weekly chart', async () => {
    const user = userEvent.setup();
    const today = formatLocalIsoDate();
    const tasksDb = [];

    vi.spyOn(apiClient, 'listPlannerTasks').mockImplementation(async () => [...tasksDb]);
    vi.spyOn(apiClient, 'listPlannerRange').mockImplementation(async () => [...tasksDb]);
    vi.spyOn(apiClient, 'listSkills').mockResolvedValue([
      { id: 1, name: 'DSA', currentLevel: 2, targetLevel: 5, aiRoadmap: null },
    ]);
    const createSpy = vi.spyOn(apiClient, 'createPlannerTask').mockImplementation(async (payload) => {
      const t = { id: 44, ...payload, completed: false, aiGenerated: false };
      tasksDb.push(t);
      return t;
    });
    const toggleSpy = vi.spyOn(apiClient, 'togglePlannerTask').mockImplementation(async (id) => {
      const target = tasksDb.find((t) => t.id === id);
      target.completed = !target.completed;
      return { ...target };
    });
    const aiPlanSpy = vi.spyOn(apiClient, 'generateDailyPlan').mockImplementation(async () => {
      const t = {
        id: 45,
        title: 'AI Suggested Binary Search Drill',
        taskDate: today,
        category: 'CODING_PRACTICE',
        priority: 'HIGH',
        estimatedMinutes: 60,
        completed: false,
        aiGenerated: true,
      };
      tasksDb.push(t);
      return [t];
    });

    renderWithProviders(<RoadmapPage />);

    expect(await screen.findByText(/no tasks planned/i)).toBeInTheDocument();
    expect(await screen.findByTestId('roadmap-weekly-chart', {}, { timeout: 10000 })).toBeInTheDocument();

    await user.type(screen.getByLabelText(/task title/i), 'Revise SQL Joins');
    await user.click(screen.getByRole('button', { name: /add task/i }));
    expect(createSpy).toHaveBeenCalledTimes(1);
    expect(await screen.findByText('Revise SQL Joins')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^revise sql joins/i }));
    expect(toggleSpy).toHaveBeenCalledWith(44);
    await waitFor(() => {
      expect(screen.getByText(/1-day streak/i)).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /generate ai plan/i }));
    expect(aiPlanSpy).toHaveBeenCalledTimes(1);
    expect(await screen.findByText('AI Suggested Binary Search Drill')).toBeInTheDocument();
  });

  it('AssistantPage sends user prompt and renders grounded reply with context badges', async () => {
    const user = userEvent.setup();
    const chatSpy = vi.spyOn(apiClient, 'chatAssistant').mockResolvedValue({
      reply: 'Prioritize Spring Boot integration tests and target junior backend roles.',
      suggestedActions: ['Add 2 backend applications', 'Complete 1 mock interview'],
      provider: 'groq',
      model: 'openai/gpt-oss-120b',
      contextUsed: ['Profile', 'Skills (2)'],
    });

    renderWithProviders(<AssistantPage />);

    await user.type(screen.getByLabelText(/ask careerpilot ai assistant/i), 'What should I study next?');
    await user.click(screen.getByRole('button', { name: /^send$/i }));

    expect(chatSpy).toHaveBeenCalledWith({
      message: 'What should I study next?',
      focusArea: 'GENERAL',
      history: [],
    });
    expect(
      await screen.findByText(/prioritize spring boot integration tests/i)
    ).toBeInTheDocument();
    expect(screen.getByText('Skills (2)')).toBeInTheDocument();
    expect(screen.getByText(/complete 1 mock interview/i)).toBeInTheDocument();
  });
});
