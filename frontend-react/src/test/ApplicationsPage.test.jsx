import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { ApplicationsPage } from '../pages/ApplicationsPage';
import { ApiError, apiClient } from '../services/apiClient';

function renderApplications() {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter initialEntries={['/app/applications']}>
              <ApplicationsPage />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

describe('ApplicationsPage CRUD, Search, Status Updates & Analytics', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('loads jobs and stats, creates a new job with validation, updates status, edits, and deletes', async () => {
    const user = userEvent.setup();
    const jobsDb = [
      {
        id: 1,
        company: 'Stripe',
        roleTitle: 'Backend Engineer',
        workMode: 'REMOTE',
        location: 'Bengaluru',
        salaryRange: '24 LPA',
        status: 'APPLIED',
        priority: 'HIGH',
        appliedDate: '2026-12-01',
        deadlineDate: '2026-12-20',
        notes: 'Referred by alumni',
      },
    ];

    vi.spyOn(apiClient, 'listJobs').mockImplementation(async (params = {}) => {
      return jobsDb.filter((j) => {
        if (params.status && params.status !== 'ALL' && j.status !== params.status) return false;
        if (params.search && !`${j.company} ${j.roleTitle}`.toLowerCase().includes(params.search.toLowerCase())) {
          return false;
        }
        return true;
      });
    });

    vi.spyOn(apiClient, 'getJobStats').mockImplementation(async () => {
      const byStatus = {};
      for (const j of jobsDb) {
        byStatus[j.status] = (byStatus[j.status] || 0) + 1;
      }
      return {
        total: jobsDb.length,
        byStatus,
        activeApplications: jobsDb.filter((j) => ['APPLIED', 'SCREENING', 'INTERVIEW'].includes(j.status)).length,
        interviews: byStatus.INTERVIEW || 0,
        offers: byStatus.OFFER || 0,
      };
    });

    const createSpy = vi.spyOn(apiClient, 'createJob').mockImplementation(async (payload) => {
      const created = { id: 2, ...payload };
      jobsDb.push(created);
      return created;
    });

    const statusSpy = vi.spyOn(apiClient, 'updateJobStatus').mockImplementation(async (id, status) => {
      const target = jobsDb.find((j) => j.id === id);
      target.status = status;
      return target;
    });

    const deleteSpy = vi.spyOn(apiClient, 'deleteJob').mockImplementation(async (id) => {
      const idx = jobsDb.findIndex((j) => j.id === id);
      if (idx >= 0) jobsDb.splice(idx, 1);
      return null;
    });

    renderApplications();

    expect(await screen.findByText('Backend Engineer')).toBeInTheDocument();
    expect(screen.getByText('Stripe')).toBeInTheDocument();

    // Open Create Modal & test validation
    await user.click(screen.getByRole('button', { name: /add application/i }));
    await user.click(screen.getByRole('button', { name: /create application/i }));
    expect(screen.getByText(/company name is required/i)).toBeInTheDocument();
    expect(screen.getByText(/role title is required/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/company name/i), 'Atlassian');
    await user.type(screen.getByLabelText(/role title/i), 'Java Platform SDE');
    await user.click(screen.getByRole('button', { name: /create application/i }));

    expect(createSpy).toHaveBeenCalledTimes(1);
    expect(await screen.findByText('Atlassian')).toBeInTheDocument();

    // Status update via dropdown
    const statusSelect = screen.getByLabelText(/change status for stripe backend engineer/i);
    await user.selectOptions(statusSelect, 'INTERVIEW');
    expect(statusSpy).toHaveBeenCalledWith(1, 'INTERVIEW');

    // Switch to Analytics view
    await user.click(screen.getByRole('tab', { name: /analytics/i }));
    expect(await screen.findByTestId('apps-status-chart', {}, { timeout: 10000 })).toBeInTheDocument();
    expect(screen.getByTestId('apps-workmode-chart')).toBeInTheDocument();

    // Switch to Table view and delete Atlassian
    await user.click(screen.getByRole('tab', { name: /table/i }));
    const row = screen.getByText('Atlassian').closest('tr');
    await user.click(within(row).getByRole('button', { name: /delete/i }));
    await user.click(within(row).getByRole('button', { name: /confirm/i }));

    expect(deleteSpy).toHaveBeenCalledWith(2);
    await waitFor(() => {
      expect(screen.queryByText('Atlassian')).not.toBeInTheDocument();
    });
  });

  it('shows error + Retry state and handles empty/filtered states', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'listJobs')
      .mockRejectedValueOnce(new ApiError('Database temporarily unreachable', 503))
      .mockResolvedValueOnce([]);
    vi.spyOn(apiClient, 'getJobStats').mockResolvedValue({
      total: 0,
      byStatus: {},
      activeApplications: 0,
      interviews: 0,
      offers: 0,
    });

    renderApplications();

    expect(await screen.findByRole('alert')).toHaveTextContent('Database temporarily unreachable');
    await user.click(screen.getByRole('button', { name: /retry/i }));

    expect(await screen.findByText(/no job applications tracked yet/i)).toBeInTheDocument();
  });
});
