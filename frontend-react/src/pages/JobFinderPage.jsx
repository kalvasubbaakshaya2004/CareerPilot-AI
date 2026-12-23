import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  Bookmark,
  BookmarkCheck,
  CalendarClock,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Compass,
  ExternalLink,
  EyeOff,
  MapPin,
  Mic,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  SlidersHorizontal,
  Sparkles,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { Input } from '../components/ui/Input';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import { formatEducationSummary } from '../utils/dashboardMetrics';
import './JobFinderPage.css';

const ROLE_CATEGORIES = [
  { value: 'ALL', label: 'All Tracks' },
  { value: 'SOFTWARE', label: 'Software Engineering' },
  { value: 'ECE_CORE', label: 'ECE Core / Embedded' },
  { value: 'ANALYTICS', label: 'Data & Analytics' },
  { value: 'TESTING_QA', label: 'Testing & QA' },
  { value: 'DEVOPS_CLOUD', label: 'Cloud & DevOps' },
  { value: 'OTHER', label: 'Other Suitable' },
];

const FRESHNESS_OPTIONS = [
  { value: 'ALL', label: 'All Posting Dates' },
  { value: 'TODAY', label: 'Posted today' },
  { value: 'LAST_3_DAYS', label: 'Last 3 days' },
  { value: 'LAST_7_DAYS', label: 'Last 7 days' },
  { value: 'LAST_30_DAYS', label: 'Last 30 days' },
];

function availabilityTone(status) {
  if (status === 'OPEN') return 'sage';
  if (status === 'CLOSING_SOON') return 'peach';
  if (status === 'CLOSED') return 'terracotta';
  return 'lavender';
}

function postedTone(daysSincePosted) {
  if (daysSincePosted === 0) return 'sage';
  if (daysSincePosted === 1 || (daysSincePosted != null && daysSincePosted <= 3)) return 'peach';
  return 'lavender';
}

export function JobFinderPage() {
  const navigate = useNavigate();
  const toast = useToast();

  const [resumes, setResumes] = useState([]);
  const [selectedResumeId, setSelectedResumeId] = useState('');
  const [profile, setProfile] = useState(null);
  const [listings, setListings] = useState([]);
  const [sourceStatuses, setSourceStatuses] = useState([]);
  const [counts, setCounts] = useState({ recommended: 0, saved: 0, dismissed: 0, expired: 0 });
  const [diagnostics, setDiagnostics] = useState(null);
  const [lastRefreshedAt, setLastRefreshedAt] = useState(null);

  const [loadingInit, setLoadingInit] = useState(true);
  const [searching, setSearching] = useState(false);
  const [refreshingLive, setRefreshingLive] = useState(false);
  const [extracting, setExtracting] = useState(false);
  const [error, setError] = useState('');
  const [refreshWarning, setRefreshWarning] = useState('');
  const [lastFailedWasRefresh, setLastFailedWasRefresh] = useState(false);

  const abortControllerRef = useRef(null);
  const requestSeqRef = useRef(0);
  const refreshingRef = useRef(false);
  const listingsCountRef = useRef(0);
  const toastRef = useRef(toast);
  toastRef.current = toast;

  // Filters & Views
  const [view, setView] = useState('RECOMMENDED');
  const [searchInput, setSearchInput] = useState('');
  const [activeSearch, setActiveSearch] = useState('');
  const [roleInput, setRoleInput] = useState('');
  const [activeRoleQuery, setActiveRoleQuery] = useState('');
  const [companyInput, setCompanyInput] = useState('');
  const [activeCompanyQuery, setActiveCompanyQuery] = useState('');
  const [locationScope, setLocationScope] = useState('ALL');
  const [experienceFilter, setExperienceFilter] = useState('JUNIOR');
  const [maxExperienceYears, setMaxExperienceYears] = useState('');
  const [verifiedFresherOnly, setVerifiedFresherOnly] = useState(false);
  const [roleCategory, setRoleCategory] = useState('ALL');
  const [freshnessFilter, setFreshnessFilter] = useState('ALL');
  const [stillAcceptingOnly, setStillAcceptingOnly] = useState(false);
  const [includeRestricted, setIncludeRestricted] = useState(false);
  const [sortBy, setSortBy] = useState('RECOMMENDED');
  const [visibleCount, setVisibleCount] = useState(24);
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth > 768 : true
  );

  // Profile Review & Edit
  const [editingProfile, setEditingProfile] = useState(false);
  const [savingProfile, setSavingProfile] = useState(false);
  const [editEducation, setEditEducation] = useState('');
  const [editSkillsText, setEditSkillsText] = useState('');
  const [editRolesText, setEditRolesText] = useState('');
  const [editExpYears, setEditExpYears] = useState('0');
  const [editExpLevel, setEditExpLevel] = useState('FRESHER');
  const [editInternshipsText, setEditInternshipsText] = useState('');
  const [editProjectsText, setEditProjectsText] = useState('');
  const [editPreferIndia, setEditPreferIndia] = useState(true);
  const [editPreferRemote, setEditPreferRemote] = useState(true);
  const [editPrioritizeFresher, setEditPrioritizeFresher] = useState(true);

  const [expandedBreakdownIds, setExpandedBreakdownIds] = useState(() => new Set());
  const [busyListingId, setBusyListingId] = useState(null);

  const syncProfileForm = useCallback((p) => {
    if (!p) return;
    setEditEducation(formatEducationSummary(p.educationSummary || ''));
    setEditSkillsText((p.skills || []).join(', '));
    setEditRolesText((p.inferredRoles || []).join(', '));
    setEditExpYears(String(p.experienceYears ?? 0));
    setEditExpLevel(p.experienceLevel || 'FRESHER');
    setEditInternshipsText((p.internships || []).join('\n'));
    setEditProjectsText((p.projects || []).join('\n'));
    setEditPreferIndia(Boolean(p.preferIndia));
    setEditPreferRemote(Boolean(p.preferRemoteWorldwide));
    setEditPrioritizeFresher(Boolean(p.prioritizeFresher));
  }, []);

  const runSearch = useCallback(
    async (resumeIdNum, { refresh = false } = {}) => {
      if (!resumeIdNum) return;
      if (refresh && refreshingRef.current) {
        return;
      }

      if (abortControllerRef.current) {
        abortControllerRef.current.abort();
      }
      const controller = new AbortController();
      abortControllerRef.current = controller;
      const seq = ++requestSeqRef.current;

      if (refresh) {
        refreshingRef.current = true;
        setRefreshingLive(true);
        setRefreshWarning('');
      } else {
        setSearching(true);
        setError('');
      }

      try {
        const res = await apiClient.searchJobFinder(
          {
            resumeId: Number(resumeIdNum),
            refresh,
            locationScope,
            experienceFilter,
            maxExperienceYears: maxExperienceYears !== '' ? Number(maxExperienceYears) : null,
            verifiedFresherOnly,
            roleQuery: activeRoleQuery || null,
            companyQuery: activeCompanyQuery || null,
            roleCategory,
            freshnessFilter,
            stillAcceptingOnly,
            includeRestricted,
            view,
            search: activeSearch,
            sortBy,
          },
          { signal: controller.signal }
        );
        if (seq !== requestSeqRef.current) {
          return;
        }
        const safeListings = Array.isArray(res.listings) ? res.listings : [];
        listingsCountRef.current = safeListings.length;
        setProfile(res.profile);
        syncProfileForm(res.profile);
        setListings(safeListings);
        setVisibleCount(24);
        setSourceStatuses(Array.isArray(res.sourceStatuses) ? res.sourceStatuses : []);
        setCounts(res.counts || { recommended: 0, saved: 0, dismissed: 0, expired: 0 });
        setDiagnostics(res.diagnostics || null);
        setLastRefreshedAt(res.lastRefreshedAt || null);
        setError('');
        setRefreshWarning('');
        setLastFailedWasRefresh(false);
      } catch (err) {
        if (err?.isCancelled || err?.name === 'AbortError' || seq !== requestSeqRef.current) {
          return;
        }
        const msg = err?.message || 'Unable to load job recommendations right now.';
        setLastFailedWasRefresh(refresh);
        if (refresh && listingsCountRef.current > 0) {
          setRefreshWarning(msg);
          toastRef.current.error('Live refresh failed', `${msg} Showing your cached listings.`);
        } else {
          setError(msg);
        }
      } finally {
        if (refresh) {
          refreshingRef.current = false;
          setRefreshingLive(false);
        }
        if (seq === requestSeqRef.current) {
          setSearching(false);
        }
      }
    },
    [
      locationScope,
      experienceFilter,
      maxExperienceYears,
      verifiedFresherOnly,
      activeRoleQuery,
      activeCompanyQuery,
      roleCategory,
      freshnessFilter,
      stillAcceptingOnly,
      includeRestricted,
      view,
      activeSearch,
      sortBy,
      syncProfileForm,
    ]
  );

  const loadInitialResumes = useCallback(async () => {
    setLoadingInit(true);
    setError('');
    try {
      const list = await apiClient.listResumes();
      const safe = Array.isArray(list) ? list : [];
      setResumes(safe);
      if (safe.length > 0) {
        setSelectedResumeId((prev) =>
          prev && safe.some((r) => String(r.id) === String(prev)) ? prev : String(safe[0].id)
        );
      }
    } catch (err) {
      setError(err?.message || 'Could not load your resumes from Resume Studio.');
    } finally {
      setLoadingInit(false);
    }
  }, []);

  useEffect(() => {
    loadInitialResumes();
  }, [loadInitialResumes]);

  useEffect(() => {
    if (selectedResumeId) {
      runSearch(selectedResumeId, { refresh: false });
    }
  }, [selectedResumeId, runSearch]);

  useEffect(() => {
    return () => {
      if (abortControllerRef.current) {
        abortControllerRef.current.abort();
      }
    };
  }, []);

  const handleExtractProfile = async () => {
    if (!selectedResumeId) return;
    setExtracting(true);
    try {
      const extracted = await apiClient.extractJobFinderProfile(Number(selectedResumeId), true);
      setProfile(extracted);
      syncProfileForm(extracted);
      toast.success('Profile extracted', 'Review or edit the extracted skills and roles below.');
      await runSearch(selectedResumeId, { refresh: false });
    } catch (err) {
      toast.error('Extraction failed', err?.message || 'Could not extract profile from resume.');
    } finally {
      setExtracting(false);
    }
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    if (!selectedResumeId) return;
    setSavingProfile(true);
    try {
      const updated = await apiClient.updateJobFinderProfile({
        resumeId: Number(selectedResumeId),
        educationSummary: editEducation.trim(),
        skills: editSkillsText
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
        inferredRoles: editRolesText
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
        internships: editInternshipsText
          .split('\n')
          .map((s) => s.trim())
          .filter(Boolean),
        projects: editProjectsText
          .split('\n')
          .map((s) => s.trim())
          .filter(Boolean),
        experienceYears: Number(editExpYears || 0),
        experienceLevel: editExpLevel,
        preferIndia: editPreferIndia,
        preferRemoteWorldwide: editPreferRemote,
        prioritizeFresher: editPrioritizeFresher,
      });
      setProfile(updated);
      syncProfileForm(updated);
      setEditingProfile(false);
      toast.success('Preferences saved', 'Recommendations updated to match your reviewed profile.');
      await runSearch(selectedResumeId, { refresh: false });
    } catch (err) {
      toast.error('Save failed', err?.message || 'Could not update Job Finder profile.');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSaveBookmark = async (item) => {
    setBusyListingId(item.listingId);
    try {
      if (item.userAction === 'SAVED') {
        await apiClient.restoreJobFinderListing(item.listingId);
        toast.info('Removed from Saved', item.title);
      } else {
        await apiClient.saveJobFinderListing(item.listingId);
        toast.success('Saved for later', item.title);
      }
      await runSearch(selectedResumeId, { refresh: false });
    } catch (err) {
      toast.error('Action failed', err?.message || 'Could not update listing status.');
    } finally {
      setBusyListingId(null);
    }
  };

  const handleDismissToggle = async (item) => {
    setBusyListingId(item.listingId);
    try {
      if (item.userAction === 'DISMISSED') {
        await apiClient.restoreJobFinderListing(item.listingId);
        toast.info('Restored recommendation', item.title);
      } else {
        await apiClient.dismissJobFinderListing(item.listingId);
        toast.info('Dismissed recommendation', item.title);
      }
      await runSearch(selectedResumeId, { refresh: false });
    } catch (err) {
      toast.error('Action failed', err?.message || 'Could not update recommendation.');
    } finally {
      setBusyListingId(null);
    }
  };

  const handleTrackToWishlist = async (item) => {
    setBusyListingId(item.listingId);
    try {
      const res = await apiClient.trackJobFinderListing(item.listingId);
      toast.success('Saved to Application Tracker', res.message || `${item.title} added as Wishlist.`);
      await runSearch(selectedResumeId, { refresh: false });
    } catch (err) {
      toast.error('Could not track job', err?.message || 'Failed to add job to Application Tracker.');
    } finally {
      setBusyListingId(null);
    }
  };

  const toggleBreakdown = (listingId) => {
    setExpandedBreakdownIds((prev) => {
      const next = new Set(prev);
      if (next.has(listingId)) next.delete(listingId);
      else next.add(listingId);
      return next;
    });
  };

  const handleResetFilters = () => {
    setSearchInput('');
    setActiveSearch('');
    setRoleInput('');
    setActiveRoleQuery('');
    setCompanyInput('');
    setActiveCompanyQuery('');
    setLocationScope('ALL');
    setExperienceFilter('ALL');
    setMaxExperienceYears('');
    setVerifiedFresherOnly(false);
    setRoleCategory('ALL');
    setFreshnessFilter('ALL');
    setStillAcceptingOnly(false);
    setIncludeRestricted(false);
    setSortBy('RECOMMENDED');
  };

  const hasStrictFilters =
    Boolean(activeSearch) ||
    Boolean(activeRoleQuery) ||
    Boolean(activeCompanyQuery) ||
    locationScope !== 'ALL' ||
    experienceFilter !== 'ALL' ||
    maxExperienceYears !== '' ||
    verifiedFresherOnly ||
    roleCategory !== 'ALL' ||
    freshnessFilter !== 'ALL' ||
    stillAcceptingOnly;

  if (loadingInit) {
    return (
      <PageTransition>
        <div className="cp-jf" aria-label="Loading AI Job Finder">
          <Card variant="lavender">
            <Skeleton width="45%" height="1.4rem" />
            <div style={{ marginTop: 12 }}>
              <Skeleton width="70%" height="1rem" />
            </div>
          </Card>
          <Card>
            <Skeleton width="100%" height="200px" />
          </Card>
        </div>
      </PageTransition>
    );
  }

  return (
    <PageTransition>
      <div className="cp-jf">
        {/* Header */}
        <Card variant="lavender">
          <div className="cp-jf__hero">
            <div>
              <Badge tone="lavender">Resume-Based AI Job Finder</Badge>
              <h1 style={{ fontSize: 'clamp(1.5rem, 2.3vw, 1.95rem)', marginTop: '0.45rem' }}>
                AI Job Finder
              </h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '64ch' }}>
                Discover India &amp; remote worldwide openings matched transparently against your resume, with real source posting dates and application availability.
              </p>
            </div>

            {resumes.length > 0 && (
              <div className="cp-jf__controls-top">
                <label htmlFor="jf-resume-select" className="sr-only">
                  Select Resume
                </label>
                <select
                  id="jf-resume-select"
                  className="cp-jf__select"
                  value={selectedResumeId}
                  onChange={(e) => setSelectedResumeId(e.target.value)}
                >
                  {resumes.map((r) => (
                    <option key={r.id} value={r.id}>
                      Resume: {r.title}
                    </option>
                  ))}
                </select>
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={handleExtractProfile}
                  loading={extracting}
                >
                  <Sparkles size={14} />
                  Re-extract Profile
                </Button>
                <Button
                  variant="primary"
                  size="sm"
                  onClick={() => runSearch(selectedResumeId, { refresh: true })}
                  loading={refreshingLive}
                  disabled={refreshingLive}
                >
                  <RefreshCw size={14} />
                  {refreshingLive ? 'Refreshing Live...' : 'Refresh Live Listings'}
                </Button>
              </div>
            )}
          </div>

          {refreshingLive && (
            <div
              role="status"
              data-testid="live-refresh-banner"
              style={{
                marginTop: '0.75rem',
                padding: '0.6rem 0.85rem',
                borderRadius: '0.65rem',
                background: 'var(--cp-peach, rgba(216,109,78,0.12))',
                fontSize: '0.84rem',
                color: 'var(--text-primary)',
                display: 'flex',
                alignItems: 'center',
                gap: '0.5rem',
              }}
            >
              <RefreshCw size={14} aria-hidden="true" />
              Refreshing live job boards (bounded up to 50s) — cached listings remain visible while updating.
            </div>
          )}

          {!refreshingLive && refreshWarning && (
            <div
              role="alert"
              style={{
                marginTop: '0.75rem',
                padding: '0.65rem 0.85rem',
                borderRadius: '0.65rem',
                border: '1px solid var(--cp-terracotta)',
                fontSize: '0.84rem',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '0.5rem',
              }}
            >
              <span>
                <AlertCircle size={14} color="var(--cp-terracotta)" aria-hidden="true" style={{ verticalAlign: 'middle', marginRight: 6 }} />
                {refreshWarning} Showing cached listings.
              </span>
              <Button variant="secondary" size="sm" onClick={() => runSearch(selectedResumeId, { refresh: true })}>
                Retry Refresh
              </Button>
            </div>
          )}

          {sourceStatuses.length > 0 && (
            <div className="cp-jf__sources-strip" style={{ marginTop: '0.9rem' }}>
              <span style={{ fontSize: '0.78rem', fontWeight: 700, color: 'var(--text-secondary)' }}>
                Sources:
              </span>
              {sourceStatuses.map((src) => {
                const details = [];
                if (src.enabled && src.succeeded && src.fetchedCount > 0) {
                  details.push(`${src.fetchedCount} fetched`);
                  if ((src.indiaEligibleCount ?? 0) > 0) details.push(`${src.indiaEligibleCount} India`);
                  if ((src.fresherEntryCount ?? 0) > 0) details.push(`${src.fresherEntryCount} fresher`);
                }
                if ((src.latencyMs ?? 0) > 0) {
                  details.push(`${(src.latencyMs / 1000).toFixed(1)}s`);
                }
                const titleText = [src.attribution, src.message, src.failureDiagnostic]
                  .filter(Boolean)
                  .join(' — ');
                const isPartial = src.enabled && src.fetchStatus === 'PARTIAL';
                const isTimedOut = src.enabled && src.fetchStatus === 'TIMED_OUT';
                const badgeTone = !src.enabled
                  ? 'peach'
                  : isPartial
                  ? 'peach'
                  : !src.succeeded || isTimedOut
                  ? 'terracotta'
                  : 'sage';
                const statusSuffix = !src.enabled
                  ? ' (Skipped)'
                  : isPartial
                  ? ' (Partial)'
                  : isTimedOut
                  ? ' (Timed Out)'
                  : !src.succeeded
                  ? ' (Unavailable)'
                  : '';
                return (
                  <Badge
                    key={src.sourceName}
                    tone={badgeTone}
                    title={titleText}
                  >
                    {src.sourceName}
                    {statusSuffix}
                    {details.length > 0 ? ` · ${details.join(', ')}` : ''}
                  </Badge>
                );
              })}
              {lastRefreshedAt && (
                <span style={{ fontSize: '0.77rem', color: 'var(--text-muted)' }}>
                  · Last fetched {new Date(lastRefreshedAt).toLocaleString()}
                </span>
              )}
              {sourceStatuses.some((src) => src.enabled && (!src.succeeded || src.fetchStatus === 'PARTIAL' || src.fetchStatus === 'TIMED_OUT')) && (
                <div
                  role="alert"
                  data-testid="partial-source-warning"
                  style={{
                    width: '100%',
                    marginTop: '0.35rem',
                    fontSize: '0.79rem',
                    color: 'var(--cp-terracotta)',
                    display: 'flex',
                    alignItems: 'center',
                    gap: '0.4rem',
                    flexWrap: 'wrap',
                  }}
                >
                  <AlertCircle size={13} aria-hidden="true" />
                  <span>
                    Some job sources or company boards were partial, timed out, or unavailable ({sourceStatuses.filter((s) => s.enabled && (!s.succeeded || s.fetchStatus === 'PARTIAL' || s.fetchStatus === 'TIMED_OUT')).map((s) => s.sourceName).join(', ')}). Cached listings from incomplete boards were preserved.
                  </span>
                  <Button
                    variant="ghost"
                    size="sm"
                    disabled={refreshingLive}
                    onClick={() => runSearch(selectedResumeId, { refresh: true })}
                  >
                    Retry
                  </Button>
                </div>
              )}
              {diagnostics && (
                <span
                  data-testid="search-diagnostics-summary"
                  style={{ fontSize: '0.76rem', color: 'var(--text-muted)', width: '100%', display: 'block', marginTop: '0.2rem' }}
                >
                  Cached pool: {diagnostics.totalCachedListings} jobs ({diagnostics.indiaEligibleTotal} India, {diagnostics.fresherEntryTotal} fresher) · {diagnostics.eligibleBeforeViewCount} passed strict filters
                  {diagnostics.duplicateCollapsedDuringRefresh > 0 ? ` · ${diagnostics.duplicateCollapsedDuringRefresh} duplicates collapsed` : ''}
                </span>
              )}
            </div>
          )}
        </Card>

        {resumes.length === 0 ? (
          <EmptyState
            icon={<Compass size={38} color="var(--cp-terracotta)" />}
            title="Upload a resume in Resume Studio first"
            description="Job Finder extracts your education, skills, internships, projects, and inferred roles from your selected resume to match you with real opportunities."
            actionLabel="Open Resume Studio"
            onAction={() => navigate('/app/resume-studio')}
          />
        ) : (
          <>
            {/* Extracted & Editable Resume Profile */}
            {profile && (
              <Card variant="elevated">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem', marginBottom: '0.75rem' }}>
                  <div>
                    <h2 style={{ fontSize: '1.08rem' }}>Extracted Career Profile</h2>
                    <p style={{ fontSize: '0.83rem' }}>
                      Review or customize your extracted skills, roles, and India / Remote Worldwide preferences before ranking.
                    </p>
                  </div>
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => setEditingProfile((prev) => !prev)}
                  >
                    <Pencil size={14} />
                    {editingProfile ? 'Cancel Edit' : 'Edit Profile & Preferences'}
                  </Button>
                </div>

                {editingProfile ? (
                  <form onSubmit={handleSaveProfile} style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
                    <div className="cp-jf__profile-grid">
                      <Input
                        label="Skills (comma-separated)"
                        value={editSkillsText}
                        onChange={(e) => setEditSkillsText(e.target.value)}
                      />
                      <Input
                        label="Inferred Target Roles (comma-separated)"
                        value={editRolesText}
                        onChange={(e) => setEditRolesText(e.target.value)}
                      />
                      <Input
                        label="Education Summary"
                        value={editEducation}
                        onChange={(e) => setEditEducation(e.target.value)}
                      />
                      <div className="cp-jf__exp-pair">
                        <Input
                          label="Experience (Years)"
                          type="number"
                          step="0.5"
                          min="0"
                          max="40"
                          value={editExpYears}
                          onChange={(e) => setEditExpYears(e.target.value)}
                        />
                        <div className="cp-field">
                          <label htmlFor="jf-exp-level" className="cp-field__label">
                            Level
                          </label>
                          <select
                            id="jf-exp-level"
                            className="cp-jf__select"
                            value={editExpLevel}
                            onChange={(e) => setEditExpLevel(e.target.value)}
                          >
                            <option value="FRESHER">Fresher / Graduate</option>
                            <option value="JUNIOR">Junior (0-2 yrs)</option>
                            <option value="MID">Mid-Level</option>
                            <option value="SENIOR">Senior</option>
                          </select>
                        </div>
                      </div>
                      <div className="cp-field">
                        <label htmlFor="jf-internships" className="cp-field__label">
                          Internships (one per line)
                        </label>
                        <textarea
                          id="jf-internships"
                          className="cp-jf__textarea"
                          value={editInternshipsText}
                          onChange={(e) => setEditInternshipsText(e.target.value)}
                        />
                      </div>
                      <div className="cp-field">
                        <label htmlFor="jf-projects" className="cp-field__label">
                          Projects (one per line)
                        </label>
                        <textarea
                          id="jf-projects"
                          className="cp-jf__textarea"
                          value={editProjectsText}
                          onChange={(e) => setEditProjectsText(e.target.value)}
                        />
                      </div>
                    </div>

                    <div className="cp-jf__prefs-row">
                      <label className="cp-jf__checkbox">
                        <input
                          type="checkbox"
                          checked={editPreferIndia}
                          onChange={(e) => setEditPreferIndia(e.target.checked)}
                        />
                        Include India Opportunities
                      </label>
                      <label className="cp-jf__checkbox">
                        <input
                          type="checkbox"
                          checked={editPreferRemote}
                          onChange={(e) => setEditPreferRemote(e.target.checked)}
                        />
                        Include Remote Worldwide
                      </label>
                      <label className="cp-jf__checkbox">
                        <input
                          type="checkbox"
                          checked={editPrioritizeFresher}
                          onChange={(e) => setEditPrioritizeFresher(e.target.checked)}
                        />
                        Prioritize Fresher / Trainee / Junior Roles
                      </label>
                    </div>

                    <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                      <Button type="submit" variant="primary" loading={savingProfile}>
                        Save &amp; Re-match
                      </Button>
                    </div>
                  </form>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.65rem' }}>
                    <div className="cp-jf__badges">
                      <Badge tone="peach">
                        {profile.experienceLevel} ({profile.experienceYears ?? 0} yrs)
                      </Badge>
                      {profile.preferIndia && <Badge tone="sage">India Enabled</Badge>}
                      {profile.preferRemoteWorldwide && <Badge tone="sage">Remote Worldwide Enabled</Badge>}
                      {(profile.roleCategories || []).map((cat) => (
                        <Badge key={cat} tone="lavender">
                          {cat}
                        </Badge>
                      ))}
                    </div>
                    {formatEducationSummary(profile.educationSummary) && (
                      <p style={{ fontSize: '0.86rem' }}>
                        <strong>Education:</strong> {formatEducationSummary(profile.educationSummary)}
                      </p>
                    )}
                    <div className="cp-jf__badges">
                      {(profile.skills || []).map((skill) => (
                        <Badge key={skill} tone="terracotta">
                          {skill}
                        </Badge>
                      ))}
                    </div>
                  </div>
                )}
              </Card>
            )}

            {/* Filter & Search Toolbar */}
            <Card variant="elevated" className="cp-jf__filters-card">
              <div className="cp-jf__filters-toggle-bar">
                <Button
                  variant="secondary"
                  size="sm"
                  aria-expanded={mobileFiltersOpen}
                  aria-controls="jf-filters-body"
                  onClick={() => setMobileFiltersOpen((prev) => !prev)}
                >
                  <SlidersHorizontal size={14} />
                  {mobileFiltersOpen ? 'Hide Filters' : 'Filters'}
                  {hasStrictFilters ? ' (Active)' : ''}
                </Button>
                {hasStrictFilters && (
                  <Button variant="ghost" size="sm" onClick={handleResetFilters}>
                    Reset
                  </Button>
                )}
              </div>

              <div
                id="jf-filters-body"
                className={`cp-jf__filters-body ${mobileFiltersOpen ? '' : 'cp-jf__filters-body--collapsed'}`.trim()}
              >
              <form
                className="cp-jf__filter-row"
                onSubmit={(e) => {
                  e.preventDefault();
                  setActiveSearch(searchInput.trim());
                  setActiveRoleQuery(roleInput.trim());
                  setActiveCompanyQuery(companyInput.trim());
                }}
              >
                <div className="cp-jf__search-wrap">
                  <Search size={16} color="var(--text-muted)" aria-hidden="true" />
                  <label htmlFor="jf-role-input" className="sr-only">
                    Filter by exact role title
                  </label>
                  <input
                    id="jf-role-input"
                    type="search"
                    className="cp-jf__search-input"
                    placeholder="Role title (e.g. Java Developer, Data Analyst)..."
                    value={roleInput}
                    onChange={(e) => {
                      setRoleInput(e.target.value);
                      if (!e.target.value.trim() && activeRoleQuery) {
                        setActiveRoleQuery('');
                      }
                    }}
                  />
                </div>

                <div className="cp-jf__search-wrap">
                  <Search size={16} color="var(--text-muted)" aria-hidden="true" />
                  <label htmlFor="jf-company-input" className="sr-only">
                    Filter by employer company name
                  </label>
                  <input
                    id="jf-company-input"
                    type="search"
                    className="cp-jf__search-input"
                    placeholder="Employer company (e.g. Stripe, Acme)..."
                    value={companyInput}
                    onChange={(e) => {
                      setCompanyInput(e.target.value);
                      if (!e.target.value.trim() && activeCompanyQuery) {
                        setActiveCompanyQuery('');
                      }
                    }}
                  />
                </div>

                <div className="cp-jf__search-wrap">
                  <Search size={16} color="var(--text-muted)" aria-hidden="true" />
                  <label htmlFor="jf-search-input" className="sr-only">
                    General keyword search
                  </label>
                  <input
                    id="jf-search-input"
                    type="search"
                    className="cp-jf__search-input"
                    placeholder="Keywords or skills..."
                    value={searchInput}
                    onChange={(e) => {
                      setSearchInput(e.target.value);
                      if (!e.target.value.trim() && activeSearch) {
                        setActiveSearch('');
                      }
                    }}
                  />
                </div>

                <Button type="submit" variant="primary" size="sm">
                  Apply Filters
                </Button>
              </form>

              <div className="cp-jf__filter-row">
                <label htmlFor="jf-exp-filter" className="sr-only">
                  Experience filter
                </label>
                <select
                  id="jf-exp-filter"
                  className="cp-jf__select"
                  value={experienceFilter}
                  onChange={(e) => setExperienceFilter(e.target.value)}
                >
                  <option value="FRESHER">Fresher (0-1 yr &amp; Eligible Unspecified)</option>
                  <option value="JUNIOR">Junior (0-3 yrs Early Career)</option>
                  <option value="EXPERIENCED">Experienced (2+ yrs)</option>
                  <option value="ALL">All Experience Levels</option>
                </select>

                <label htmlFor="jf-max-exp" className="sr-only">
                  Maximum experience years
                </label>
                <select
                  id="jf-max-exp"
                  className="cp-jf__select"
                  value={maxExperienceYears}
                  onChange={(e) => setMaxExperienceYears(e.target.value)}
                >
                  <option value="">Max Exp: Default for Level</option>
                  <option value="0">Max 0 Years (Fresher Only)</option>
                  <option value="1">Max 1 Year</option>
                  <option value="2">Max 2 Years</option>
                  <option value="3">Max 3 Years</option>
                  <option value="5">Max 5 Years</option>
                </select>

                <label htmlFor="jf-location-filter" className="sr-only">
                  Location filter
                </label>
                <select
                  id="jf-location-filter"
                  className="cp-jf__select"
                  value={locationScope}
                  onChange={(e) => setLocationScope(e.target.value)}
                >
                  <option value="ALL">India + Remote Worldwide</option>
                  <option value="INDIA">India Only</option>
                  <option value="REMOTE_WORLDWIDE">Remote Worldwide Only</option>
                </select>

                <label htmlFor="jf-freshness-filter" className="sr-only">
                  Posting freshness filter
                </label>
                <select
                  id="jf-freshness-filter"
                  className="cp-jf__select"
                  value={freshnessFilter}
                  onChange={(e) => setFreshnessFilter(e.target.value)}
                >
                  {FRESHNESS_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>

                <label htmlFor="jf-role-cat" className="sr-only">
                  Role category filter
                </label>
                <select
                  id="jf-role-cat"
                  className="cp-jf__select"
                  value={roleCategory}
                  onChange={(e) => setRoleCategory(e.target.value)}
                >
                  {ROLE_CATEGORIES.map((c) => (
                    <option key={c.value} value={c.value}>
                      {c.label}
                    </option>
                  ))}
                </select>

                <label htmlFor="jf-sort-select" className="sr-only">
                  Sort recommendations
                </label>
                <select
                  id="jf-sort-select"
                  className="cp-jf__select"
                  value={sortBy}
                  onChange={(e) => setSortBy(e.target.value)}
                >
                  <option value="RECOMMENDED">Sort: Recent Open + Match</option>
                  <option value="NEWEST">Sort: Newest Posted</option>
                  <option value="MATCH_SCORE">Sort: Highest Match Score</option>
                </select>
              </div>

              <div className="cp-jf__prefs-row" style={{ justifyContent: 'space-between' }}>
                <div className="cp-jf__prefs-row">
                  <label className="cp-jf__checkbox">
                    <input
                      type="checkbox"
                      checked={verifiedFresherOnly}
                      onChange={(e) => setVerifiedFresherOnly(e.target.checked)}
                    />
                    Verified fresher / explicit experience only (exclude unspecified)
                  </label>
                  <label className="cp-jf__checkbox">
                    <input
                      type="checkbox"
                      checked={stillAcceptingOnly}
                      onChange={(e) => setStillAcceptingOnly(e.target.checked)}
                    />
                    Still accepting applications
                  </label>
                  <label className="cp-jf__checkbox">
                    <input
                      type="checkbox"
                      checked={includeRestricted}
                      onChange={(e) => setIncludeRestricted(e.target.checked)}
                    />
                    Show location-restricted roles
                  </label>
                </div>

                <Button variant="ghost" size="sm" onClick={handleResetFilters}>
                  Reset Filters
                </Button>
              </div>
              </div>
            </Card>

            {/* View Tabs */}
            <div className="cp-jf__view-tabs" role="tablist" aria-label="Job Finder views">
              <button
                type="button"
                role="tab"
                aria-selected={view === 'RECOMMENDED'}
                className={`cp-jf__view-tab ${view === 'RECOMMENDED' ? 'cp-jf__view-tab--active' : ''}`}
                onClick={() => setView('RECOMMENDED')}
              >
                Recommended ({counts.recommended})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={view === 'SAVED'}
                className={`cp-jf__view-tab ${view === 'SAVED' ? 'cp-jf__view-tab--active' : ''}`}
                onClick={() => setView('SAVED')}
              >
                Saved ({counts.saved})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={view === 'DISMISSED'}
                className={`cp-jf__view-tab ${view === 'DISMISSED' ? 'cp-jf__view-tab--active' : ''}`}
                onClick={() => setView('DISMISSED')}
              >
                Dismissed ({counts.dismissed})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={view === 'EXPIRED'}
                className={`cp-jf__view-tab ${view === 'EXPIRED' ? 'cp-jf__view-tab--active' : ''}`}
                onClick={() => setView('EXPIRED')}
              >
                Expired / Closed ({counts.expired})
              </button>
            </div>

            {/* Listings Output */}
            {error ? (
              <Card variant="elevated" role="alert">
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
                  <AlertCircle size={20} color="var(--cp-terracotta)" aria-hidden="true" />
                  <h2>Could not load job recommendations</h2>
                </div>
                <p style={{ marginBottom: '0.9rem' }}>{error}</p>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.55rem' }}>
                  <Button
                    variant="primary"
                    onClick={() => runSearch(selectedResumeId, { refresh: lastFailedWasRefresh })}
                  >
                    <RefreshCw size={15} />
                    Retry
                  </Button>
                  {lastFailedWasRefresh && (
                    <Button
                      variant="secondary"
                      onClick={() => runSearch(selectedResumeId, { refresh: false })}
                    >
                      Show Cached Listings
                    </Button>
                  )}
                </div>
              </Card>
            ) : (searching || refreshingLive) && listings.length === 0 ? (
              <div className="cp-jf__cards" aria-label="Searching job boards">
                {[1, 2].map((k) => (
                  <Card key={k}>
                    <Skeleton width="55%" height="1.3rem" />
                    <div style={{ marginTop: 12 }}>
                      <Skeleton width="100%" height="110px" />
                    </div>
                  </Card>
                ))}
              </div>
            ) : listings.length === 0 ? (
              <EmptyState
                title={
                  hasStrictFilters
                    ? 'No matching jobs found for your active filters'
                    : 'No job listings match your current view'
                }
                description={
                  hasStrictFilters
                    ? 'Strict filtering excludes unrelated roles, non-matching employers, and listings exceeding your experience cap. Adjust or reset filters to broaden results.'
                    : view === 'RECOMMENDED'
                    ? 'Click Refresh Live Listings to fetch permitted public job boards.'
                    : `No items currently in ${view.toLowerCase()}.`
                }
                actionLabel={
                  hasStrictFilters
                    ? 'Reset All Filters'
                    : view === 'RECOMMENDED'
                    ? 'Refresh Live Listings'
                    : 'Back to Recommended'
                }
                onAction={() =>
                  hasStrictFilters
                    ? handleResetFilters()
                    : view === 'RECOMMENDED'
                    ? runSearch(selectedResumeId, { refresh: true })
                    : setView('RECOMMENDED')
                }
              />
            ) : (
              <div className="cp-jf__cards">
                {listings.slice(0, visibleCount).map((item) => {
                  const isExpanded = expandedBreakdownIds.has(item.listingId);
                  return (
                    <Card key={item.listingId} variant="elevated" className="cp-jf__job-card">
                      <div className="cp-jf__job-head">
                        <div style={{ flex: '1 1 220px', minWidth: 0 }}>
                          <div className="cp-jf__badges" style={{ marginBottom: '0.45rem' }}>
                            <Badge tone={postedTone(item.daysSincePosted)}>
                              <CalendarClock size={12} aria-hidden="true" />
                              {item.postedLabel}
                            </Badge>
                            <Badge tone={availabilityTone(item.availabilityStatus)}>
                              {item.availabilityLabel}
                            </Badge>
                            {item.eligibilityLabel && item.eligibilityLabel !== item.availabilityLabel && (
                              <Badge tone={item.eligible ? 'sage' : 'terracotta'}>
                                {item.eligibilityLabel}
                              </Badge>
                            )}
                            <Badge tone={item.verifiedFresherEligible ? 'sage' : 'peach'}>
                              {item.experienceEligibilityLabel ||
                                (item.experienceLevel === 'FRESHER'
                                  ? 'Verified fresher eligible'
                                  : item.experienceLevel === 'UNSPECIFIED'
                                  ? 'Experience unspecified'
                                  : item.experienceLevel)}
                            </Badge>
                            <Badge tone="lavender">{item.sourceAttribution}</Badge>
                          </div>

                          <h2 style={{ fontSize: '1.18rem' }}>{item.title}</h2>
                          <div style={{ fontWeight: 700, color: 'var(--cp-terracotta)', fontSize: '0.94rem', marginTop: 2 }}>
                            {item.company}
                          </div>

                          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.65rem', fontSize: '0.82rem', color: 'var(--text-secondary)', marginTop: '0.4rem' }}>
                            <span>
                              <MapPin size={13} aria-hidden="true" style={{ verticalAlign: 'middle', marginRight: 3 }} />
                              {item.location || 'Location not specified'} ({item.remoteType})
                            </span>
                            <span>
                              Experience: {item.experienceLevel}
                              {item.experienceMinYears != null
                                ? ` (${item.experienceMinYears}${
                                    item.experienceMaxYears != null ? `-${item.experienceMaxYears}` : '+'
                                  } yrs)`
                                : ''}
                            </span>
                            <span>Track: {item.roleCategory}</span>
                            <span>Salary: {item.salaryRange || 'Not specified'}</span>
                            {item.deadlineAt && (
                              <span>Deadline: {new Date(item.deadlineAt).toLocaleDateString()}</span>
                            )}
                          </div>
                        </div>

                        <div className="cp-jf__score-pill" aria-label={`Match score ${item.matchScore} percent`}>
                          <span className="cp-jf__score-num">{item.matchScore}%</span>
                          <span style={{ fontSize: '0.72rem', fontWeight: 600, color: 'var(--text-muted)' }}>
                            Match Score
                          </span>
                        </div>
                      </div>

                      {item.descriptionSnippet && (
                        <p style={{ fontSize: '0.88rem' }}>{item.descriptionSnippet}</p>
                      )}

                      <div className="cp-jf__two-cols">
                        <div className="cp-jf__subbox">
                          <strong style={{ fontSize: '0.84rem' }}>Matched Skills &amp; Reasons</strong>
                          <div className="cp-jf__badges" style={{ marginTop: '0.45rem' }}>
                            {(item.matchedSkills || []).length > 0 ? (
                              item.matchedSkills.map((sk) => (
                                <Badge key={sk} tone="sage">
                                  {sk}
                                </Badge>
                              ))
                            ) : (
                              <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                                No matched structured skills
                              </span>
                            )}
                          </div>
                          {item.matchReasons?.length > 0 && (
                            <ul style={{ margin: '0.45rem 0 0', paddingLeft: '1.1rem', fontSize: '0.82rem', color: 'var(--text-secondary)' }}>
                              {item.matchReasons.map((reason, idx) => (
                                <li key={idx}>{reason}</li>
                              ))}
                            </ul>
                          )}
                        </div>

                        <div className="cp-jf__subbox">
                          <strong style={{ fontSize: '0.84rem' }}>Missing Skills &amp; Gaps</strong>
                          <div className="cp-jf__badges" style={{ marginTop: '0.45rem' }}>
                            {(item.missingSkills || []).slice(0, 6).map((sk) => (
                              <Badge key={sk} tone="peach">
                                {sk}
                              </Badge>
                            ))}
                          </div>
                          {item.missingRequirements?.length > 0 && (
                            <ul style={{ margin: '0.45rem 0 0', paddingLeft: '1.1rem', fontSize: '0.82rem', color: 'var(--text-secondary)' }}>
                              {item.missingRequirements.map((req, idx) => (
                                <li key={idx}>{req}</li>
                              ))}
                            </ul>
                          )}
                        </div>
                      </div>

                      <div>
                        <button
                          type="button"
                          className="cp-btn cp-btn--ghost cp-btn--sm"
                          onClick={() => toggleBreakdown(item.listingId)}
                        >
                          {isExpanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
                          {isExpanded ? 'Hide Score Breakdown' : 'View Score Breakdown'}
                        </button>
                        {isExpanded && (
                          <div className="cp-jf__subbox" style={{ marginTop: '0.5rem' }}>
                            {(item.breakdown || []).map((row) => (
                              <div key={row.criterion} className="cp-jf__breakdown-row">
                                <span>
                                  <strong>{row.criterion}:</strong> {row.detail}
                                </span>
                                <strong>
                                  {row.score} / {row.maxScore}
                                </strong>
                              </div>
                            ))}
                            <p style={{ fontSize: '0.76rem', color: 'var(--text-muted)', marginTop: '0.45rem' }}>
                              Scores reflect transparent resume-to-listing overlap only; eligibility and interview selection are determined by the employer.
                            </p>
                          </div>
                        )}
                      </div>

                      <div className="cp-jf__actions-bar">
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem' }}>
                          {item.trackerJobId ? (
                            <Link to="/app/applications" className="cp-btn cp-btn--soft cp-btn--sm">
                              <CheckCircle2 size={14} />
                              Saved in Wishlist Tracker
                            </Link>
                          ) : (
                            <Button
                              variant="primary"
                              size="sm"
                              disabled={busyListingId === item.listingId}
                              onClick={() => handleTrackToWishlist(item)}
                            >
                              <Plus size={14} />
                              Save to Application Tracker
                            </Button>
                          )}

                          <a
                            href={item.applyUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="cp-btn cp-btn--secondary cp-btn--sm"
                          >
                            Apply on Original Site
                            <ExternalLink size={14} />
                          </a>

                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() =>
                              navigate(
                                `/app/mock-interview?jobListingId=${encodeURIComponent(item.listingId)}${
                                  selectedResumeId ? `&resumeId=${encodeURIComponent(selectedResumeId)}` : ''
                                }`
                              )
                            }
                          >
                            <Mic size={14} />
                            Prepare for this Job
                          </Button>
                        </div>

                        <div style={{ display: 'flex', gap: '0.45rem' }}>
                          <Button
                            variant="ghost"
                            size="sm"
                            disabled={busyListingId === item.listingId}
                            onClick={() => handleSaveBookmark(item)}
                          >
                            {item.userAction === 'SAVED' ? (
                              <>
                                <BookmarkCheck size={14} />
                                Saved
                              </>
                            ) : (
                              <>
                                <Bookmark size={14} />
                                Save
                              </>
                            )}
                          </Button>

                          <Button
                            variant="ghost"
                            size="sm"
                            disabled={busyListingId === item.listingId}
                            onClick={() => handleDismissToggle(item)}
                          >
                            {item.userAction === 'DISMISSED' ? (
                              <>
                                <RotateCcw size={14} />
                                Restore
                              </>
                            ) : (
                              <>
                                <EyeOff size={14} />
                                Dismiss
                              </>
                            )}
                          </Button>
                        </div>
                      </div>
                    </Card>
                  );
                })}
                {listings.length > visibleCount && (
                  <Card
                    variant="elevated"
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      flexWrap: 'wrap',
                      gap: '0.75rem',
                    }}
                  >
                    <span style={{ fontSize: '0.88rem', color: 'var(--text-secondary)', fontWeight: 600 }}>
                      Showing {Math.min(visibleCount, listings.length)} of {listings.length} matched listings
                    </span>
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem' }}>
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => setVisibleCount((prev) => prev + 24)}
                      >
                        Show {Math.min(24, listings.length - visibleCount)} more
                      </Button>
                    </div>
                  </Card>
                )}
              </div>
            )}
          </>
        )}
      </div>
    </PageTransition>
  );
}
