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
import { ApiError, apiClient } from '../services/apiClient';

function renderApp(initialRoute = '/login') {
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

describe('Phase 2 Authentication, Protected Routes, Logout & Onboarding', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(apiClient, 'fetchCsrf').mockResolvedValue({ headerName: 'X-XSRF-TOKEN' });
    vi.spyOn(apiClient, 'getDashboard').mockResolvedValue({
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
  });

  it('redirects unauthenticated users from protected dashboard to login', async () => {
    vi.spyOn(apiClient, 'getMe').mockRejectedValue(new ApiError('Unauthorized', 401));
    renderApp('/app/dashboard');

    expect(
      await screen.findByRole('heading', { name: /sign in to careerpilot ai/i })
    ).toBeInTheDocument();
  });

  it('validates registration fields, strength indicator, and navigates to onboarding on success', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getMe').mockRejectedValue(new ApiError('Unauthorized', 401));
    const regSpy = vi.spyOn(apiClient, 'register').mockResolvedValue({
      message: 'Account created successfully.',
      user: {
        id: 7,
        fullName: 'Riya Patel',
        email: 'riya@example.com',
        onboardingCompleted: false,
        profile: { skills: [], targetRoles: [] },
      },
    });

    renderApp('/register');

    await screen.findByRole('heading', { name: /create your careerpilot account/i });
    await user.type(screen.getByLabelText(/full name/i), 'Riya Patel');
    await user.type(screen.getByLabelText(/email address/i), 'riya@example.com');
    await user.type(screen.getByLabelText(/^password$/i), 'StrongPass123!');
    expect(screen.getByText(/password strength:/i)).toBeInTheDocument();
    await user.type(screen.getByLabelText(/confirm password/i), 'Mismatch123!');

    await user.click(screen.getByRole('button', { name: /create account/i }));
    expect(screen.getByText(/passwords do not match/i)).toBeInTheDocument();
    expect(regSpy).not.toHaveBeenCalled();

    const confirmInput = screen.getByLabelText(/confirm password/i);
    await user.clear(confirmInput);
    await user.type(confirmInput, 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: /create account/i }));

    expect(regSpy).toHaveBeenCalledTimes(1);
    expect(
      await screen.findByRole('heading', { name: /hello, riya patel/i })
    ).toBeInTheDocument();
  });

  it('shows server error on rejected login and redirects on valid login + logout', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getMe').mockRejectedValue(new ApiError('Unauthorized', 401));
    const loginSpy = vi
      .spyOn(apiClient, 'login')
      .mockRejectedValueOnce(new ApiError('Invalid email or password.', 401))
      .mockResolvedValueOnce({
        message: 'Signed in successfully.',
        user: {
          id: 9,
          fullName: 'Kabir Rao',
          email: 'kabir@example.com',
          onboardingCompleted: true,
          profile: { headline: 'Backend Engineer', skills: ['Java'], targetRoles: ['Backend'] },
        },
      });
    const logoutSpy = vi.spyOn(apiClient, 'logout').mockResolvedValue({ message: 'Signed out' });

    renderApp('/login');
    await screen.findByRole('heading', { name: /sign in to careerpilot ai/i });

    await user.type(screen.getByLabelText(/email address/i), 'kabir@example.com');
    await user.type(screen.getByLabelText(/^password$/i), 'WrongPass123');
    await user.click(screen.getByRole('button', { name: /^sign in$/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.');

    const pwd = screen.getByLabelText(/^password$/i);
    await user.clear(pwd);
    await user.type(pwd, 'CorrectPass123!');
    await user.click(screen.getByRole('button', { name: /^sign in$/i }));

    expect(loginSpy).toHaveBeenCalledTimes(2);
    const sidebar = await screen.findByRole('complementary', { name: /primary sidebar navigation/i });
    expect(within(sidebar).getByText('Kabir Rao')).toBeInTheDocument();

    await user.click(within(sidebar).getByRole('button', { name: /sign out/i }));
    expect(logoutSpy).toHaveBeenCalledTimes(1);
    expect(
      await screen.findByRole('heading', { name: /sign in to careerpilot ai/i })
    ).toBeInTheDocument();
  });

  it('guides authenticated user through 6-step onboarding and saves profile completion', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getMe').mockResolvedValue({
      id: 10,
      fullName: 'Meera Nair',
      email: 'meera@example.com',
      onboardingCompleted: false,
      profile: { skills: [], targetRoles: [] },
    });
    const updateSpy = vi.spyOn(apiClient, 'updateProfile').mockResolvedValue({
      userId: 10,
      fullName: 'Meera Nair',
      email: 'meera@example.com',
      onboardingCompleted: true,
      headline: 'Java Backend Engineer',
      educationLevel: 'B.Tech CS',
      skills: ['Java'],
      targetRoles: ['Backend Engineer'],
    });

    renderApp('/onboarding');
    await screen.findByRole('heading', { name: /hello, meera nair/i });

    // Step 1 -> Step 2
    await user.click(screen.getByRole('button', { name: /continue/i }));
    expect(screen.getByRole('heading', { name: /personal & educational information/i })).toBeInTheDocument();

    // Validation on Step 2
    await user.click(screen.getByRole('button', { name: /continue/i }));
    expect(screen.getByText(/add a short career headline/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/career headline/i), 'Java Backend Engineer');
    await user.type(screen.getByLabelText(/highest education/i), 'B.Tech CS');
    await user.click(screen.getByRole('button', { name: /continue/i }));

    // Step 3 (Optional Skills) -> skip
    expect(screen.getByRole('heading', { name: /technical skills/i })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /skip for now/i }));

    // Step 4 (Optional Experience) -> skip
    expect(screen.getByRole('heading', { name: /experience & internships/i })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /skip for now/i }));

    // Step 5 (Target Roles) -> select role -> continue
    expect(screen.getByRole('heading', { name: /target job roles/i })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Backend Engineer' }));
    await user.click(screen.getByRole('button', { name: /continue/i }));

    // Step 6 -> Finish Setup
    expect(screen.getByRole('heading', { name: /career goals & learning preferences/i })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /finish setup/i }));

    expect(updateSpy).toHaveBeenCalledWith(
      expect.objectContaining({
        headline: 'Java Backend Engineer',
        educationLevel: 'B.Tech CS',
        targetRoles: ['Backend Engineer'],
        onboardingCompleted: true,
      })
    );
    expect(
      await screen.findByRole('heading', { name: /you’re all set, meera nair/i })
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /open career command center/i }));
    expect(await screen.findByRole('heading', { name: /welcome back, meera/i })).toBeInTheDocument();
  });

  it('submits forgot password request with generic anti-enumeration confirmation', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getMe').mockRejectedValue(new ApiError('Unauthorized', 401));
    vi.spyOn(apiClient, 'getRecoveryStatus').mockResolvedValue({
      emailDeliveryConfigured: false,
      tokenExpirationMinutes: 15,
    });
    const forgotSpy = vi.spyOn(apiClient, 'forgotPassword').mockResolvedValue({
      message: 'If an account exists for that email address, a password reset link has been sent.',
    });

    renderApp('/forgot-password');
    expect(await screen.findByRole('heading', { name: /reset your password/i })).toBeInTheDocument();
    expect(await screen.findByText(/SMTP Email Delivery Not Enabled/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/email address/i), 'anyone@example.com');
    await user.click(screen.getByRole('button', { name: /send reset link/i }));

    expect(forgotSpy).toHaveBeenCalledWith('anyone@example.com');
    const main = screen.getByRole('main');
    expect(await within(main).findByRole('status')).toHaveTextContent(/if an account exists/i);
  });

  it('validates and completes password reset from token link and strips token', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'getMe').mockRejectedValue(new ApiError('Unauthorized', 401));
    const resetSpy = vi.spyOn(apiClient, 'resetPassword').mockResolvedValue({
      message: 'Password reset successfully. Please sign in with your new password.',
    });

    renderApp('/reset-password?token=secure-token-abc123');
    expect(await screen.findByRole('heading', { name: /choose a new password/i })).toBeInTheDocument();

    await user.type(screen.getByLabelText(/^new password$/i), 'NewStrongPass1!');
    await user.type(screen.getByLabelText(/confirm new password/i), 'WrongConfirm1!');
    await user.click(screen.getByRole('button', { name: /update password/i }));
    expect(screen.getByText(/passwords do not match/i)).toBeInTheDocument();
    expect(resetSpy).not.toHaveBeenCalled();

    const confirmField = screen.getByLabelText(/confirm new password/i);
    await user.clear(confirmField);
    await user.type(confirmField, 'NewStrongPass1!');
    await user.click(screen.getByRole('button', { name: /update password/i }));

    expect(resetSpy).toHaveBeenCalledWith({
      token: 'secure-token-abc123',
      newPassword: 'NewStrongPass1!',
      confirmPassword: 'NewStrongPass1!',
    });
    const main = screen.getByRole('main');
    expect(await within(main).findByRole('status')).toHaveTextContent(/password reset successfully/i);
    expect(screen.getByRole('button', { name: /go to sign in/i })).toBeInTheDocument();
  });
});
