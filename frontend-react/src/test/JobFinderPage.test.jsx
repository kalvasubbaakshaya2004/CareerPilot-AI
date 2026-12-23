import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { MotionConfig } from 'framer-motion';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import { ToastViewport } from '../components/ui/ToastViewport';
import { JobFinderPage } from '../pages/JobFinderPage';
import { ApiError, apiClient } from '../services/apiClient';

function renderJobFinder() {
  return render(
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider skipInitialHydration>
            <MemoryRouter initialEntries={['/app/job-finder']}>
              <JobFinderPage />
              <ToastViewport />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}

const SAMPLE_LISTINGS = [
  {
    listingId: 101,
    sourceName: 'GREENHOUSE',
    sourceAttribution: 'Greenhouse Public Job Boards',
    title: 'Junior Java Backend Engineer',
    company: 'Acme Cloud',
    location: 'Bengaluru, India',
    remoteType: 'HYBRID',
    indiaEligible: true,
    worldwideRemote: false,
    experienceLevel: 'FRESHER',
    experienceMinYears: 0,
    experienceMaxYears: 1,
    experienceEligibilityLabel: 'Verified fresher eligible',
    verifiedFresherEligible: true,
    roleCategory: 'SOFTWARE',
    salaryRange: '12 LPA',
    descriptionSnippet: 'Fresher Java & Spring Boot role.',
    applyUrl: 'https://boards.greenhouse.io/acme/101',
    daysSincePosted: 0,
    postedLabel: 'Posted today',
    availabilityStatus: 'OPEN',
    availabilityLabel: 'Applications open',
    matchScore: 92,
    eligible: true,
    eligibilityLabel: 'India eligible',
    matchedSkills: ['Java', 'Spring Boot'],
    missingSkills: ['Docker'],
    matchReasons: ['Matches your Java skills', 'Fresher / junior friendly'],
    missingRequirements: ['Missing skills: Docker'],
    breakdown: [
      { criterion: 'Skill Overlap', score: 32, maxScore: 40, detail: '2 of 3 skills match' },
      { criterion: 'Location Eligibility', score: 15, maxScore: 15, detail: 'Eligible in India' },
    ],
    userAction: 'NONE',
    trackerJobId: null,
  },
  {
    listingId: 102,
    sourceName: 'REMOTIVE',
    sourceAttribution: 'Remotive (remotive.com)',
    title: 'Graduate Software Developer',
    company: 'GlobalRemote',
    location: 'Worldwide',
    remoteType: 'REMOTE',
    indiaEligible: false,
    worldwideRemote: true,
    experienceLevel: 'UNSPECIFIED',
    experienceMinYears: null,
    experienceMaxYears: null,
    experienceEligibilityLabel: 'Experience unspecified',
    verifiedFresherEligible: false,
    roleCategory: 'SOFTWARE',
    salaryRange: null,
    descriptionSnippet: 'Remote developer position.',
    applyUrl: 'https://remotive.com/jobs/102',
    daysSincePosted: null,
    postedLabel: 'Posting date unavailable',
    availabilityStatus: 'UNVERIFIED',
    availabilityLabel: 'Availability unverified',
    matchScore: 76,
    eligible: true,
    eligibilityLabel: 'Remote worldwide eligible',
    matchedSkills: ['Java'],
    missingSkills: [],
    matchReasons: ['Remote worldwide eligible'],
    missingRequirements: ['Application deadline/status not provided by source'],
    breakdown: [],
    userAction: 'NONE',
    trackerJobId: null,
  },
  {
    listingId: 103,
    sourceName: 'GREENHOUSE',
    sourceAttribution: 'Greenhouse Public Job Boards',
    title: 'Embedded C Trainee',
    company: 'PastTech',
    location: 'Hyderabad, India',
    remoteType: 'ONSITE',
    indiaEligible: true,
    worldwideRemote: false,
    experienceLevel: 'FRESHER',
    roleCategory: 'ECE_CORE',
    salaryRange: null,
    descriptionSnippet: 'Closed recruitment cycle.',
    applyUrl: 'https://boards.greenhouse.io/past/103',
    daysSincePosted: 25,
    postedLabel: 'Posted 25 days ago',
    availabilityStatus: 'CLOSED',
    availabilityLabel: 'Closed / expired',
    matchScore: 65,
    eligible: false,
    eligibilityLabel: 'Closed / expired',
    matchedSkills: ['Embedded C'],
    missingSkills: [],
    matchReasons: [],
    missingRequirements: [],
    breakdown: [],
    userAction: 'NONE',
    trackerJobId: null,
  },
];

describe('JobFinderPage Freshness, Availability, Profile Editing & Tracker Integration', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('shows empty guidance when user has no resumes uploaded yet', async () => {
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([]);
    renderJobFinder();
    expect(await screen.findByText(/upload a resume in resume studio first/i)).toBeInTheDocument();
  });

  it('displays freshness labels, availability badges, filters, profile edit, and Save to Application Tracker', async () => {
    const user = userEvent.setup();
    let trackedId = null;

    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([{ id: 7, title: 'Fresher Resume' }]);
    const searchSpy = vi.spyOn(apiClient, 'searchJobFinder').mockImplementation(async (req) => {
      const visible = SAMPLE_LISTINGS.filter((item) => {
        if (req.view === 'EXPIRED') return item.availabilityStatus === 'CLOSED';
        if (item.availabilityStatus === 'CLOSED') return false;
        if (req.freshnessFilter === 'TODAY' && item.daysSincePosted !== 0) return false;
        if (req.stillAcceptingOnly && !['OPEN', 'CLOSING_SOON'].includes(item.availabilityStatus)) {
          return false;
        }
        if (req.verifiedFresherOnly && !item.verifiedFresherEligible) {
          return false;
        }
        if (req.roleQuery && !item.title.toLowerCase().includes(req.roleQuery.toLowerCase())) {
          return false;
        }
        if (req.companyQuery && !item.company.toLowerCase().includes(req.companyQuery.toLowerCase())) {
          return false;
        }
        if (req.locationScope === 'INDIA' && !item.indiaEligible) {
          return false;
        }
        return true;
      }).map((item) =>
        item.listingId === 101 && trackedId ? { ...item, trackerJobId: trackedId, userAction: 'SAVED' } : item
      );

      return {
        profile: {
          id: 1,
          resumeId: 7,
          resumeTitle: 'Fresher Resume',
          educationSummary: 'B.Tech ECE 2026',
          skills: ['Java', 'Spring Boot', 'Embedded C'],
          internships: ['Backend Intern'],
          projects: ['CareerPilot'],
          experienceYears: 0.5,
          experienceLevel: 'FRESHER',
          inferredRoles: ['Junior Java Developer'],
          roleCategories: ['SOFTWARE', 'ECE_CORE'],
          preferIndia: true,
          preferRemoteWorldwide: true,
          prioritizeFresher: true,
        },
        listings: visible,
        sourceStatuses: [
          {
            sourceName: 'GREENHOUSE',
            attribution: 'Greenhouse',
            enabled: true,
            succeeded: true,
            message: 'OK',
            fetchedCount: 2,
            indiaEligibleCount: 1,
            fresherEntryCount: 1,
            duplicateCount: 0,
            latencyMs: 1200,
            failureDiagnostic: null,
          },
          { sourceName: 'ADZUNA_INDIA', attribution: 'Adzuna India', enabled: false, succeeded: true, message: 'Skipped', fetchedCount: 0 },
        ],
        counts: { recommended: 2, saved: trackedId ? 1 : 0, dismissed: 0, expired: 1 },
        diagnostics: {
          totalCachedListings: 4,
          eligibleBeforeViewCount: 2,
          returnedCount: visible.length,
          indiaEligibleTotal: 2,
          fresherEntryTotal: 1,
          duplicateCollapsedDuringRefresh: 1,
        },
        lastRefreshedAt: '2026-12-14T18:00:00',
      };
    });

    const trackSpy = vi.spyOn(apiClient, 'trackJobFinderListing').mockImplementation(async () => {
      trackedId = 505;
      return { listingId: 101, trackerJobId: 505, message: 'Saved to Application Tracker as Wishlist.' };
    });

    const updateProfileSpy = vi.spyOn(apiClient, 'updateJobFinderProfile').mockResolvedValue({
      id: 1,
      resumeId: 7,
      resumeTitle: 'Fresher Resume',
      educationSummary: 'B.Tech ECE 2026',
      skills: ['Java', 'Spring Boot', 'Embedded C', 'Docker'],
      internships: ['Backend Intern'],
      projects: ['CareerPilot'],
      experienceYears: 0.5,
      experienceLevel: 'FRESHER',
      inferredRoles: ['Junior Java Developer'],
      roleCategories: ['SOFTWARE', 'ECE_CORE'],
      preferIndia: true,
      preferRemoteWorldwide: true,
      prioritizeFresher: true,
    });

    renderJobFinder();

    expect(await screen.findByText('Junior Java Backend Engineer')).toBeInTheDocument();
    expect(screen.getAllByText('Posted today').length).toBeGreaterThanOrEqual(2);
    expect(screen.getByText('Applications open')).toBeInTheDocument();
    expect(screen.getByText('Posting date unavailable')).toBeInTheDocument();
    expect(screen.getByText('Availability unverified')).toBeInTheDocument();
    expect(screen.getByText('Verified fresher eligible')).toBeInTheDocument();
    expect(screen.getByText('Experience unspecified')).toBeInTheDocument();
    expect(screen.getByTestId('search-diagnostics-summary')).toHaveTextContent('Cached pool: 4 jobs (2 India, 1 fresher)');
    expect(screen.getByText(/GREENHOUSE · 2 fetched, 1 India, 1 fresher, 1\.2s/i)).toBeInTheDocument();

    // Strict role + company + experience combined filter + empty state
    await user.type(screen.getByLabelText(/filter by exact role title/i), 'Java Backend');
    await user.type(screen.getByLabelText(/filter by employer company name/i), 'Acme');
    await user.click(screen.getByRole('button', { name: /apply filters/i }));
    expect(searchSpy).toHaveBeenLastCalledWith(
      expect.objectContaining({
        roleQuery: 'Java Backend',
        companyQuery: 'Acme',
      }),
      expect.objectContaining({ signal: expect.any(AbortSignal) })
    );
    await waitFor(() => {
      expect(screen.queryByText('Graduate Software Developer')).not.toBeInTheDocument();
    });

    // Clear combined mismatch -> impossible company yields strict empty state
    await user.clear(screen.getByLabelText(/filter by employer company name/i));
    await user.type(screen.getByLabelText(/filter by employer company name/i), 'NonExistentCo');
    await user.click(screen.getByRole('button', { name: /apply filters/i }));
    expect(await screen.findByText(/no matching jobs found for your active filters/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /reset all filters/i }));
    expect(await screen.findByText('Graduate Software Developer')).toBeInTheDocument();

    // Edit profile & preferences
    await user.click(screen.getByRole('button', { name: /edit profile & preferences/i }));
    await user.click(screen.getByRole('button', { name: /save & re-match/i }));
    expect(updateProfileSpy).toHaveBeenCalledTimes(1);

    // Score breakdown expansion
    await user.click(screen.getAllByRole('button', { name: /view score breakdown/i })[0]);
    expect(screen.getByText(/2 of 3 skills match/i)).toBeInTheDocument();

    // Filter: Still accepting applications -> hides GlobalRemote (Availability unverified)
    await user.click(screen.getByLabelText(/still accepting applications/i));
    await waitFor(() => {
      expect(screen.queryByText('Graduate Software Developer')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Junior Java Backend Engineer')).toBeInTheDocument();

    // Filter: Posted today
    await user.selectOptions(screen.getByLabelText(/posting freshness filter/i), 'TODAY');
    expect(searchSpy).toHaveBeenLastCalledWith(
      expect.objectContaining({ freshnessFilter: 'TODAY' }),
      expect.objectContaining({ signal: expect.any(AbortSignal) })
    );

    // Save to Application Tracker (Wishlist)
    await user.click(screen.getByRole('button', { name: /save to application tracker/i }));
    expect(trackSpy).toHaveBeenCalledWith(101);
    expect(await screen.findByRole('link', { name: /saved in wishlist tracker/i })).toBeInTheDocument();

    // Expired / Closed tab
    await user.click(screen.getByRole('tab', { name: /expired \/ closed/i }));
    expect(await screen.findByText('Embedded C Trainee')).toBeInTheDocument();
    expect(screen.getByText('Closed / expired')).toBeInTheDocument();
    expect(screen.getByText('Posted 25 days ago')).toBeInTheDocument();
  });

  it('recovers from search error via Retry button', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([{ id: 7, title: 'Fresher Resume' }]);
    vi.spyOn(apiClient, 'searchJobFinder')
      .mockRejectedValueOnce(new ApiError('Job boards temporarily unavailable', 503))
      .mockResolvedValueOnce({
        profile: { resumeId: 7, skills: [], inferredRoles: [], roleCategories: [], experienceLevel: 'FRESHER' },
        listings: [],
        sourceStatuses: [],
        counts: { recommended: 0, saved: 0, dismissed: 0, expired: 0 },
      });

    renderJobFinder();

    expect(await screen.findByRole('alert')).toHaveTextContent('Job boards temporarily unavailable');
    await user.click(screen.getByRole('button', { name: /retry/i }));
    expect(await screen.findByText(/no matching jobs found/i)).toBeInTheDocument();
  });

  it('keeps cached listings visible and clears spinner when live refresh fails or times out', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([{ id: 7, title: 'Fresher Resume' }]);
    const cachedResponse = {
      profile: { resumeId: 7, skills: ['Java'], inferredRoles: ['Java Developer'], roleCategories: ['SOFTWARE'], experienceLevel: 'FRESHER' },
      listings: [SAMPLE_LISTINGS[0]],
      sourceStatuses: [
        { sourceName: 'GREENHOUSE', attribution: 'Greenhouse', enabled: true, succeeded: true, message: 'Using cached listings', fetchedCount: 0 },
      ],
      counts: { recommended: 1, saved: 0, dismissed: 0, expired: 0 },
    };

    const searchSpy = vi.spyOn(apiClient, 'searchJobFinder')
      .mockResolvedValueOnce(cachedResponse)
      .mockRejectedValueOnce(new ApiError('Request timed out. The server took too long to respond.', 408));

    renderJobFinder();
    expect(await screen.findByText('Junior Java Backend Engineer')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /refresh live listings/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/Request timed out/i);
    expect(screen.getByRole('alert')).toHaveTextContent(/Showing cached listings/i);
    expect(screen.getByText('Junior Java Backend Engineer')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /refresh live listings/i })).toBeEnabled();
    expect(searchSpy).toHaveBeenCalledTimes(2);
  });

  it('suppresses duplicate concurrent live refresh requests and cancels stale filter responses', async () => {
    const user = userEvent.setup();
    vi.spyOn(apiClient, 'listResumes').mockResolvedValue([{ id: 7, title: 'Fresher Resume' }]);

    let capturedRefreshResolve;
    let capturedRefreshSignal;
    let firstFilterSignal;
    let resolveFirstFilter;

    const searchSpy = vi.spyOn(apiClient, 'searchJobFinder').mockImplementation(async (payload, opts = {}) => {
      if (payload.refresh) {
        capturedRefreshSignal = opts.signal;
        return new Promise((resolve) => {
          capturedRefreshResolve = resolve;
        });
      }
      if (payload.freshnessFilter === 'TODAY') {
        firstFilterSignal = opts.signal;
        return new Promise((resolve) => {
          resolveFirstFilter = resolve;
        });
      }
      if (payload.freshnessFilter === 'LAST_7_DAYS') {
        return {
          profile: { resumeId: 7, skills: ['Java'], inferredRoles: [], roleCategories: [], experienceLevel: 'FRESHER' },
          listings: [SAMPLE_LISTINGS[1]],
          sourceStatuses: [],
          counts: { recommended: 1, saved: 0, dismissed: 0, expired: 0 },
        };
      }
      return {
        profile: { resumeId: 7, skills: ['Java'], inferredRoles: [], roleCategories: [], experienceLevel: 'FRESHER' },
        listings: [SAMPLE_LISTINGS[0]],
        sourceStatuses: [],
        counts: { recommended: 1, saved: 0, dismissed: 0, expired: 0 },
      };
    });

    renderJobFinder();
    expect(await screen.findByText('Junior Java Backend Engineer')).toBeInTheDocument();

    // Trigger refresh twice rapidly -> only 1 refresh request should fire
    const refreshBtn = screen.getByRole('button', { name: /refresh live listings/i });
    await user.click(refreshBtn);
    await user.click(refreshBtn);
    expect(screen.getByTestId('live-refresh-banner')).toBeInTheDocument();
    expect(searchSpy.mock.calls.filter(([p]) => p.refresh)).toHaveLength(1);
    expect(capturedRefreshSignal).toBeDefined();

    capturedRefreshResolve({
      profile: { resumeId: 7, skills: ['Java'], inferredRoles: [], roleCategories: [], experienceLevel: 'FRESHER' },
      listings: [SAMPLE_LISTINGS[0]],
      sourceStatuses: [
        { sourceName: 'GREENHOUSE', attribution: 'Greenhouse', enabled: true, succeeded: true, fetchStatus: 'PARTIAL', timedOutSubSources: 2, message: 'Partial fetch', fetchedCount: 10 },
        { sourceName: 'SLOW', attribution: 'Slow Source', enabled: true, succeeded: false, fetchStatus: 'TIMED_OUT', timedOutSubSources: 1, message: 'Timed out', fetchedCount: 0 },
      ],
      counts: { recommended: 1, saved: 0, dismissed: 0, expired: 0 },
    });
    expect(await screen.findByText(/GREENHOUSE \(Partial\)/i)).toBeInTheDocument();
    expect(screen.getByText(/SLOW \(Timed Out\)/i)).toBeInTheDocument();
    expect(screen.getByTestId('partial-source-warning')).toHaveTextContent('GREENHOUSE');
    expect(screen.getByTestId('partial-source-warning')).toHaveTextContent('SLOW');
    expect(screen.getByTestId('partial-source-warning')).toHaveTextContent(/cached listings from incomplete boards were preserved/i);
    expect(screen.queryByTestId('live-refresh-banner')).not.toBeInTheDocument();

    // Filter change cancels previous in-flight filter response so stale data never wins
    await user.selectOptions(screen.getByLabelText(/posting freshness filter/i), 'TODAY');
    await waitFor(() => expect(firstFilterSignal).toBeDefined());
    await user.selectOptions(screen.getByLabelText(/posting freshness filter/i), 'LAST_7_DAYS');
    expect(firstFilterSignal.aborted).toBe(true);
    expect(await screen.findByText('Graduate Software Developer')).toBeInTheDocument();

    resolveFirstFilter({
      profile: { resumeId: 7, skills: [], inferredRoles: [], roleCategories: [], experienceLevel: 'FRESHER' },
      listings: [SAMPLE_LISTINGS[0]],
      sourceStatuses: [],
      counts: { recommended: 1, saved: 0, dismissed: 0, expired: 0 },
    });
    await waitFor(() => {
      expect(screen.getByText('Graduate Software Developer')).toBeInTheDocument();
      expect(screen.queryByText('Junior Java Backend Engineer')).not.toBeInTheDocument();
    });
  });
});
