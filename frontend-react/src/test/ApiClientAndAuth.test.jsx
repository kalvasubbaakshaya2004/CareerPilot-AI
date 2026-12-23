import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { AuthPage } from '../pages/AuthPage';
import { ApiError, CareerPilotApiClient } from '../services/apiClient';

describe('CareerPilotApiClient & AuthPage', () => {
  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
  });

  it('validates login inputs and supports password visibility toggle', async () => {
    const user = userEvent.setup();
    render(
      <MotionConfig reducedMotion="user">
        <ThemeProvider>
          <ToastProvider>
            <AuthProvider skipInitialHydration>
              <MemoryRouter>
                <AuthPage mode="login" />
                <ToastViewport />
              </MemoryRouter>
            </AuthProvider>
          </ToastProvider>
        </ThemeProvider>
      </MotionConfig>
    );

    await user.click(screen.getByRole('button', { name: /^sign in$/i }));
    expect(screen.getByText(/please enter a valid email address/i)).toBeInTheDocument();
    expect(screen.getByText(/password must be at least 8 characters/i)).toBeInTheDocument();

    const passwordInput = screen.getByLabelText(/^password$/i);
    expect(passwordInput).toHaveAttribute('type', 'password');
    await user.click(screen.getByRole('button', { name: /show password/i }));
    expect(passwordInput).toHaveAttribute('type', 'text');
  });

  it('sends credentials include, X-XSRF-TOKEN header, and triggers unauthorizedHandler on 401', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-secret-value; path=/';
    const onUnauthorized = vi.fn();
    const client = new CareerPilotApiClient({ baseUrl: 'http://localhost:8080' });
    client.setUnauthorizedHandler(onUnauthorized);

    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 401,
      json: async () => ({ message: 'Session expired' }),
    });

    await expect(
      client.request('/api/jobs', { method: 'POST', body: { company: 'Acme' } })
    ).rejects.toThrow(ApiError);

    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenCalledWith(
      'http://localhost:8080/api/jobs',
      expect.objectContaining({
        credentials: 'include',
        headers: expect.objectContaining({
          'X-XSRF-TOKEN': 'csrf-secret-value',
        }),
      })
    );

    fetchMock.mockRestore();
  });
});
