import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { describe, expect, it } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { LandingPage } from '../pages/LandingPage';

function renderLanding() {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter>
              <LandingPage />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('LandingPage', () => {
  it('renders the hero headline, CTAs, illustration, feature showcase, and footer', () => {
    renderLanding();

    expect(
      screen.getByRole('heading', { name: /your next chapter starts here\./i })
    ).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /get started/i }).length).toBeGreaterThanOrEqual(1);
    expect(screen.getByRole('button', { name: /explore features/i })).toBeInTheDocument();

    expect(
      screen.getByRole('img', { name: /illustration of a professional planning their career/i })
    ).toBeInTheDocument();
    expect(screen.getByText(/resume studio & ats review/i)).toBeInTheDocument();
    expect(screen.getByText(/ai mock interview coach/i)).toBeInTheDocument();
    expect(screen.getByText(/a structured rhythm for every week/i)).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
  });

  it('switches interactive workspace spotlight tabs', async () => {
    const user = userEvent.setup();
    renderLanding();

    const interviewTab = screen.getByRole('tab', { name: /mock interview/i });
    await user.click(interviewTab);

    expect(interviewTab).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByText(/practice real answers before the real call/i)).toBeInTheDocument();
  });
});
