import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { ResumeStudioPage } from '../pages/ResumeStudioPage';
import { ApiError, apiClient } from '../services/apiClient';

function renderResumeStudio() {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter initialEntries={['/app/resume-studio']}>
              <ResumeStudioPage />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('ResumeStudioPage Upload, Preview, ATS Evaluation & JD Comparison', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('supports resume upload, ATS analysis, JD comparison, history, and deletion', async () => {
    const user = userEvent.setup();
    const resumesDb = [
      {
        id: 10,
        title: 'Java Backend CV',
        fileName: 'java_cv.pdf',
        contentType: 'application/pdf',
        extractedText: 'Jane Doe - Java 19 Spring Boot MySQL REST API developer with 3 years experience.',
        atsScore: null,
        aiSummary: null,
        strengths: [],
        weaknesses: [],
        suggestions: [],
        extractedSkills: [],
      },
    ];
    const comparisonsDb = [];

    vi.spyOn(apiClient, 'listResumes').mockImplementation(async () => [...resumesDb]);
    vi.spyOn(apiClient, 'listComparisons').mockImplementation(async () => [...comparisonsDb]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([
      {
        id: 77,
        company: 'CloudScale',
        roleTitle: 'Senior Java Engineer',
        jobDescription: 'Looking for Java, Spring Boot, MySQL, and Kubernetes expertise in production.',
      },
    ]);

    const uploadSpy = vi.spyOn(apiClient, 'uploadResume').mockImplementation(async (file, title) => {
      const created = {
        id: 11,
        title: title || file.name,
        fileName: file.name,
        contentType: file.type || 'text/plain',
        extractedText: 'Uploaded TXT resume content with Java, React, and SQL skills.',
        atsScore: null,
        strengths: [],
        weaknesses: [],
        suggestions: [],
        extractedSkills: [],
      };
      resumesDb.unshift(created);
      return created;
    });

    const analyzeSpy = vi.spyOn(apiClient, 'analyzeResume').mockImplementation(async (id) => {
      const target = resumesDb.find((r) => r.id === id);
      Object.assign(target, {
        atsScore: 88,
        aiSummary: 'Strong Java & Spring Boot backend alignment.',
        strengths: ['Clear Spring Boot REST experience'],
        weaknesses: ['Add quantified latency metrics'],
        suggestions: ['Include p95 latency reduction percentages'],
        extractedSkills: ['Java 19', 'Spring Boot', 'MySQL'],
        analyzedAt: '2026-12-14T16:00:00',
      });
      return { ...target };
    });

    const compareSpy = vi.spyOn(apiClient, 'compareResumeWithJd').mockImplementation(async (payload) => {
      const comp = {
        id: 99,
        resumeId: payload.resumeId,
        resumeTitle: 'Uploaded CV',
        jobApplicationId: payload.jobApplicationId,
        targetRole: payload.targetRole || 'Senior Java Engineer',
        targetCompany: payload.targetCompany || 'CloudScale',
        matchScore: 84,
        summary: 'Strong backend alignment; add Kubernetes deployment notes.',
        matchedSkills: ['Java', 'Spring Boot', 'MySQL'],
        missingSkills: ['Kubernetes'],
        keywordGaps: ['Helm charts'],
        tailoringAdvice: ['Mention container orchestration projects'],
        coverLetterPoints: '- Built production Spring Boot APIs with MySQL',
      };
      comparisonsDb.unshift(comp);
      return comp;
    });

    const deleteSpy = vi.spyOn(apiClient, 'deleteResume').mockImplementation(async (id) => {
      const idx = resumesDb.findIndex((r) => r.id === id);
      if (idx >= 0) resumesDb.splice(idx, 1);
      return null;
    });

    renderResumeStudio();

    expect(await screen.findByText(/jane doe - java 19 spring boot/i)).toBeInTheDocument();

    // Upload TXT resume
    const fileInput = screen.getByLabelText(/upload resume file/i);
    const txtFile = new File(['Meera Nair Java Spring Boot MySQL developer'], 'meera_cv.txt', {
      type: 'text/plain',
    });
    await user.upload(fileInput, txtFile);
    await user.click(screen.getByRole('button', { name: /upload & extract resume/i }));

    expect(uploadSpy).toHaveBeenCalledWith(txtFile, 'meera_cv');
    expect(await screen.findByText(/uploaded txt resume content/i)).toBeInTheDocument();

    // Run AI ATS Analysis
    await user.click(screen.getByRole('button', { name: /analyze with ai/i }));
    expect(analyzeSpy).toHaveBeenCalledWith(11, undefined);
    expect(await screen.findByText(/strong java & spring boot backend alignment/i)).toBeInTheDocument();
    expect(screen.getByText('ATS 88')).toBeInTheDocument();

    // Switch to Resume vs. JD tab and link a tracked job
    await user.click(screen.getByRole('tab', { name: /resume vs\. jd/i }));
    await user.selectOptions(screen.getByLabelText(/link tracked job application/i), '77');
    await user.click(screen.getByRole('button', { name: /compare resume & jd/i }));

    expect(compareSpy).toHaveBeenCalledWith(
      expect.objectContaining({
        resumeId: 11,
        jobApplicationId: 77,
        targetRole: 'Senior Java Engineer',
        targetCompany: 'CloudScale',
      })
    );
    expect(await screen.findByText('84%')).toBeInTheDocument();
    expect(screen.getByText('Kubernetes')).toBeInTheDocument();

    // Check Comparison History tab
    await user.click(screen.getByRole('tab', { name: /comparison history/i }));
    expect(await screen.findByText(/past comparisons/i)).toBeInTheDocument();
    expect(screen.getAllByText(/cloudscale/i).length).toBeGreaterThanOrEqual(1);
    expect(screen.getByRole('heading', { name: /comparison report/i })).toBeInTheDocument();

    // Return to Library & delete uploaded resume
    await user.click(screen.getByRole('tab', { name: /library & ats/i }));
    await user.click(screen.getByRole('button', { name: /delete resume meera_cv/i }));
    await user.click(screen.getByRole('button', { name: /confirm delete/i }));
    expect(deleteSpy).toHaveBeenCalledWith(11);
    await waitFor(() => {
      expect(screen.queryByText(/uploaded txt resume content/i)).not.toBeInTheDocument();
    });
  });

  it('validates pasted resume length and recovers cleanly from API error', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'listResumes')
      .mockRejectedValueOnce(new ApiError('Server error loading resumes', 500))
      .mockResolvedValue([]);
    vi.spyOn(apiClient, 'listComparisons').mockResolvedValue([]);
    vi.spyOn(apiClient, 'listJobs').mockResolvedValue([]);

    renderResumeStudio();

    expect(await screen.findByRole('alert')).toHaveTextContent('Server error loading resumes');
    await user.click(screen.getByRole('button', { name: /retry/i }));

    expect(await screen.findByText(/no resume selected yet/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /paste text/i }));
    await user.type(screen.getByLabelText(/resume title/i), 'Short Resume');
    await user.type(screen.getByLabelText(/resume text/i), 'Too short');
    await user.click(screen.getByRole('button', { name: /save text resume/i }));
    expect(screen.getByText(/must be at least 30 characters/i)).toBeInTheDocument();
  });
});
