import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  BarChart3,
  Calendar,
  ExternalLink,
  Kanban,
  List,
  MapPin,
  Mic,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  Trash2,
  X,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { Input } from '../components/ui/Input';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import './ApplicationsPage.css';

const ApplicationsAnalyticsCharts = lazy(() =>
  import('../components/charts/ApplicationsAnalyticsCharts').then((m) => ({
    default: m.ApplicationsAnalyticsCharts,
  }))
);

export const JOB_STATUSES = [
  { value: 'WISHLIST', label: 'Saved / Wishlist', color: '#E3A56C', tone: 'peach' },
  { value: 'APPLIED', label: 'Applied', color: '#D86D4E', tone: 'terracotta' },
  { value: 'SCREENING', label: 'Assessment / Screening', color: '#9D7BB8', tone: 'lavender' },
  { value: 'INTERVIEW', label: 'Interview', color: '#5F8D68', tone: 'sage' },
  { value: 'OFFER', label: 'Offer / Selected', color: '#3F7D47', tone: 'sage' },
  { value: 'REJECTED', label: 'Rejected', color: '#9C7F74', tone: 'peach' },
  { value: 'WITHDRAWN', label: 'Withdrawn', color: '#B6A195', tone: 'lavender' },
];

const WORK_MODES = [
  { value: 'REMOTE', label: 'Remote', color: '#5F8D68' },
  { value: 'HYBRID', label: 'Hybrid', color: '#D86D4E' },
  { value: 'ONSITE', label: 'On-site', color: '#9D7BB8' },
];

const PRIORITIES = [
  { value: 'HIGH', label: 'High', tone: 'terracotta' },
  { value: 'MEDIUM', label: 'Medium', tone: 'lavender' },
  { value: 'LOW', label: 'Low', tone: 'sage' },
];

const EMPTY_FORM = {
  company: '',
  roleTitle: '',
  jobUrl: '',
  location: '',
  workMode: 'REMOTE',
  salaryRange: '',
  status: 'APPLIED',
  priority: 'MEDIUM',
  appliedDate: '',
  deadlineDate: '',
  jobDescription: '',
  notes: '',
};

function getStatusMeta(status) {
  return JOB_STATUSES.find((s) => s.value === status) || JOB_STATUSES[0];
}

function getPriorityMeta(priority) {
  return PRIORITIES.find((p) => p.value === priority) || PRIORITIES[1];
}

function validateJobForm(form) {
  const errors = {};
  if (!form.company.trim()) {
    errors.company = 'Company name is required.';
  } else if (form.company.trim().length > 150) {
    errors.company = 'Company name must be at most 150 characters.';
  }
  if (!form.roleTitle.trim()) {
    errors.roleTitle = 'Role title is required.';
  } else if (form.roleTitle.trim().length > 180) {
    errors.roleTitle = 'Role title must be at most 180 characters.';
  }
  if (form.jobUrl.trim()) {
    try {
      const parsed = new URL(form.jobUrl.trim());
      if (!['http:', 'https:'].includes(parsed.protocol)) {
        errors.jobUrl = 'URL must start with http:// or https://.';
      }
    } catch {
      errors.jobUrl = 'Please enter a valid URL (e.g. https://company.com/jobs/123).';
    }
  }
  return errors;
}

export function ApplicationsPage() {
  const navigate = useNavigate();
  const toast = useToast();

  const [jobs, setJobs] = useState([]);
  const [stats, setStats] = useState({ total: 0, byStatus: {}, activeApplications: 0, interviews: 0, offers: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [searchInput, setSearchInput] = useState('');
  const [activeSearch, setActiveSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [priorityFilter, setPriorityFilter] = useState('ALL');
  const [workModeFilter, setWorkModeFilter] = useState('ALL');
  const [viewMode, setViewMode] = useState('kanban');
  const [mobileStage, setMobileStage] = useState('ALL');

  const [modalOpen, setModalOpen] = useState(false);
  const [editingJob, setEditingJob] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [formErrors, setFormErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);
  const [updatingStatusId, setUpdatingStatusId] = useState(null);
  const [draggedJobId, setDraggedJobId] = useState(null);
  const [dragOverStatus, setDragOverStatus] = useState(null);

  const loadApplications = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [jobsRes, statsRes] = await Promise.all([
        apiClient.listJobs({ status: statusFilter, search: activeSearch }),
        apiClient.getJobStats(),
      ]);
      setJobs(Array.isArray(jobsRes) ? jobsRes : []);
      if (statsRes) {
        setStats(statsRes);
      }
    } catch (err) {
      setError(err?.message || 'Unable to load job applications right now.');
    } finally {
      setLoading(false);
    }
  }, [statusFilter, activeSearch]);

  useEffect(() => {
    loadApplications();
  }, [loadApplications]);

  const filteredJobs = useMemo(() => {
    return jobs.filter((job) => {
      if (priorityFilter !== 'ALL' && job.priority !== priorityFilter) return false;
      if (workModeFilter !== 'ALL' && job.workMode !== workModeFilter) return false;
      return true;
    });
  }, [jobs, priorityFilter, workModeFilter]);

  const visibleColumns = useMemo(() => {
    if (statusFilter !== 'ALL') {
      return JOB_STATUSES.filter((col) => col.value === statusFilter);
    }
    return JOB_STATUSES;
  }, [statusFilter]);

  const interviewRate = useMemo(() => {
    if (!stats.total) return null;
    const progressed = Number(stats.interviews || 0) + Number(stats.offers || 0);
    return Math.round((progressed / stats.total) * 100);
  }, [stats]);

  const statusChartData = useMemo(() => {
    const counts = stats.byStatus || {};
    return JOB_STATUSES.map((s) => ({
      name: s.label,
      count: Number(counts[s.value] || 0),
      color: s.color,
    }));
  }, [stats]);

  const workModeChartData = useMemo(() => {
    const map = new Map(WORK_MODES.map((m) => [m.value, 0]));
    for (const job of jobs) {
      const mode = job.workMode || 'REMOTE';
      map.set(mode, (map.get(mode) || 0) + 1);
    }
    return WORK_MODES.map((m) => ({
      name: m.label,
      count: map.get(m.value) || 0,
      color: m.color,
    })).filter((item) => item.count > 0);
  }, [jobs]);

  const openCreateModal = (defaultStatus = 'APPLIED') => {
    setEditingJob(null);
    setForm({ ...EMPTY_FORM, status: defaultStatus });
    setFormErrors({});
    setModalOpen(true);
  };

  const openEditModal = (job) => {
    setEditingJob(job);
    setForm({
      company: job.company || '',
      roleTitle: job.roleTitle || '',
      jobUrl: job.jobUrl || '',
      location: job.location || '',
      workMode: job.workMode || 'REMOTE',
      salaryRange: job.salaryRange || '',
      status: job.status || 'APPLIED',
      priority: job.priority || 'MEDIUM',
      appliedDate: job.appliedDate || '',
      deadlineDate: job.deadlineDate || '',
      jobDescription: job.jobDescription || '',
      notes: job.notes || '',
    });
    setFormErrors({});
    setModalOpen(true);
  };

  const handleSearchSubmit = (e) => {
    e.preventDefault();
    setActiveSearch(searchInput.trim());
  };

  const handleClearFilters = () => {
    setSearchInput('');
    setActiveSearch('');
    setStatusFilter('ALL');
    setPriorityFilter('ALL');
    setWorkModeFilter('ALL');
  };

  const handleSaveJob = async (e) => {
    e.preventDefault();
    const clientErrors = validateJobForm(form);
    if (Object.keys(clientErrors).length > 0) {
      setFormErrors(clientErrors);
      return;
    }

    setSaving(true);
    setFormErrors({});
    const payload = {
      company: form.company.trim(),
      roleTitle: form.roleTitle.trim(),
      jobUrl: form.jobUrl.trim() || null,
      location: form.location.trim() || null,
      workMode: form.workMode,
      salaryRange: form.salaryRange.trim() || null,
      status: form.status,
      priority: form.priority,
      appliedDate: form.appliedDate || null,
      deadlineDate: form.deadlineDate || null,
      jobDescription: form.jobDescription.trim() || null,
      notes: form.notes.trim() || null,
    };

    try {
      if (editingJob) {
        await apiClient.updateJob(editingJob.id, payload);
        toast.success('Application updated', `${payload.roleTitle} at ${payload.company}`);
      } else {
        await apiClient.createJob(payload);
        toast.success('Application added', `${payload.roleTitle} at ${payload.company}`);
      }
      setModalOpen(false);
      await loadApplications();
    } catch (err) {
      if (err?.fieldErrors && Object.keys(err.fieldErrors).length > 0) {
        setFormErrors(err.fieldErrors);
      }
      toast.error('Could not save application', err?.message || 'Please check the form and try again.');
    } finally {
      setSaving(false);
    }
  };

  const handleStatusChange = async (jobId, newStatus) => {
    const existing = jobs.find((j) => j.id === jobId);
    if (!existing || existing.status === newStatus) return;

    setUpdatingStatusId(jobId);
    try {
      await apiClient.updateJobStatus(jobId, newStatus);
      toast.success('Status updated', `${existing.company} moved to ${getStatusMeta(newStatus).label}.`);
      await loadApplications();
    } catch (err) {
      toast.error('Status update failed', err?.message || 'Could not update application status.');
    } finally {
      setUpdatingStatusId(null);
    }
  };

  const handleDeleteJob = async (job) => {
    setDeletingId(job.id);
    try {
      await apiClient.deleteJob(job.id);
      setConfirmDeleteId(null);
      toast.info('Application removed', `${job.roleTitle} at ${job.company}`);
      await loadApplications();
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete application.');
    } finally {
      setDeletingId(null);
    }
  };

  const hasFiltersActive =
    Boolean(activeSearch) ||
    statusFilter !== 'ALL' ||
    priorityFilter !== 'ALL' ||
    workModeFilter !== 'ALL';

  return (
    <PageTransition>
      <div className="cp-apps">
        {/* Header */}
        <Card variant="peach">
          <div className="cp-apps__hero">
            <div>
              <Badge tone="terracotta">Application Tracker</Badge>
              <h1 className="cp-apps__hero-title">Your Job Application Pipeline</h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '62ch' }}>
                Organize roles across saved, applied, assessment, interview, and offer stages with real deadline and conversion tracking.
              </p>
            </div>
            <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
              <Button variant="secondary" size="sm" onClick={loadApplications} disabled={loading}>
                <RefreshCw size={15} />
                Refresh
              </Button>
              <Button variant="primary" onClick={() => openCreateModal('APPLIED')}>
                <Plus size={17} />
                Add Application
              </Button>
            </div>
          </div>
        </Card>

        {/* Stats Strip */}
        <section className="cp-apps__kpis" aria-label="Application statistics">
          <Card className="cp-apps__kpi">
            <span className="cp-apps__kpi-label">Total Tracked</span>
            <span className="cp-apps__kpi-val">{stats.total}</span>
          </Card>
          <Card className="cp-apps__kpi">
            <span className="cp-apps__kpi-label">Active Pipeline</span>
            <span className="cp-apps__kpi-val">{stats.activeApplications}</span>
          </Card>
          <Card className="cp-apps__kpi">
            <span className="cp-apps__kpi-label">Interviews</span>
            <span className="cp-apps__kpi-val">{stats.interviews}</span>
          </Card>
          <Card className="cp-apps__kpi">
            <span className="cp-apps__kpi-label">Offers</span>
            <span className="cp-apps__kpi-val">{stats.offers}</span>
          </Card>
          <Card className="cp-apps__kpi">
            <span className="cp-apps__kpi-label">Interview Rate</span>
            <span className="cp-apps__kpi-val">
              {interviewRate !== null ? `${interviewRate}%` : '—'}
            </span>
          </Card>
        </section>

        {/* Toolbar */}
        <Card variant="elevated" style={{ padding: '1rem 1.2rem' }}>
          <div className="cp-apps__toolbar">
            <form className="cp-apps__filters" onSubmit={handleSearchSubmit}>
              <div className="cp-apps__search-wrap">
                <Search size={16} color="var(--text-muted)" aria-hidden="true" />
                <label htmlFor="job-search-input" className="sr-only">
                  Search company or role
                </label>
                <input
                  id="job-search-input"
                  type="search"
                  className="cp-apps__search-input"
                  placeholder="Search company or role..."
                  value={searchInput}
                  onChange={(e) => {
                    setSearchInput(e.target.value);
                    if (!e.target.value.trim() && activeSearch) {
                      setActiveSearch('');
                    }
                  }}
                />
              </div>
              <Button type="submit" variant="secondary" size="sm">
                Search
              </Button>

              <label htmlFor="job-status-filter" className="sr-only">
                Filter by status
              </label>
              <select
                id="job-status-filter"
                className="cp-apps__select"
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
              >
                <option value="ALL">All Statuses</option>
                {JOB_STATUSES.map((s) => (
                  <option key={s.value} value={s.value}>
                    {s.label}
                  </option>
                ))}
              </select>

              <label htmlFor="job-priority-filter" className="sr-only">
                Filter by priority
              </label>
              <select
                id="job-priority-filter"
                className="cp-apps__select"
                value={priorityFilter}
                onChange={(e) => setPriorityFilter(e.target.value)}
              >
                <option value="ALL">All Priorities</option>
                {PRIORITIES.map((p) => (
                  <option key={p.value} value={p.value}>
                    {p.label} Priority
                  </option>
                ))}
              </select>

              <label htmlFor="job-workmode-filter" className="sr-only">
                Filter by work mode
              </label>
              <select
                id="job-workmode-filter"
                className="cp-apps__select"
                value={workModeFilter}
                onChange={(e) => setWorkModeFilter(e.target.value)}
              >
                <option value="ALL">All Work Modes</option>
                {WORK_MODES.map((m) => (
                  <option key={m.value} value={m.value}>
                    {m.label}
                  </option>
                ))}
              </select>

              {hasFiltersActive && (
                <Button type="button" variant="ghost" size="sm" onClick={handleClearFilters}>
                  Clear
                </Button>
              )}
            </form>

            <div className="cp-apps__view-tabs" role="tablist" aria-label="Application view mode">
              <button
                type="button"
                role="tab"
                aria-selected={viewMode === 'kanban'}
                className={`cp-apps__view-btn ${viewMode === 'kanban' ? 'cp-apps__view-btn--active' : ''}`}
                onClick={() => setViewMode('kanban')}
              >
                <Kanban size={15} />
                Kanban
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={viewMode === 'list'}
                className={`cp-apps__view-btn ${viewMode === 'list' ? 'cp-apps__view-btn--active' : ''}`}
                onClick={() => setViewMode('list')}
              >
                <List size={15} />
                Table
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={viewMode === 'analytics'}
                className={`cp-apps__view-btn ${viewMode === 'analytics' ? 'cp-apps__view-btn--active' : ''}`}
                onClick={() => setViewMode('analytics')}
              >
                <BarChart3 size={15} />
                Analytics
              </button>
            </div>
          </div>
        </Card>

        {/* Main Body */}
        {loading ? (
          <div className="cp-kanban" aria-label="Loading job applications">
            {[1, 2, 3].map((idx) => (
              <Card key={idx}>
                <Skeleton width="60%" height="1.2rem" />
                <div style={{ marginTop: 12 }}>
                  <Skeleton width="100%" height="96px" />
                </div>
              </Card>
            ))}
          </div>
        ) : error ? (
          <Card variant="elevated" role="alert">
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
              <AlertCircle size={20} color="var(--cp-terracotta)" aria-hidden="true" />
              <h2>Could not load applications</h2>
            </div>
            <p style={{ marginBottom: '0.9rem' }}>{error}</p>
            <Button variant="primary" onClick={loadApplications}>
              <RefreshCw size={15} />
              Retry
            </Button>
          </Card>
        ) : filteredJobs.length === 0 ? (
          hasFiltersActive ? (
            <EmptyState
              title="No applications match your filters"
              description="Try clearing your search query or adjusting status, priority, or work-mode filters."
              actionLabel="Clear Filters"
              onAction={handleClearFilters}
            />
          ) : (
            <EmptyState
              title="No job applications tracked yet"
              description="Add your first target role to organize deadlines, interview stages, job descriptions, and notes."
              actionLabel="Add Your First Application"
              onAction={() => openCreateModal('APPLIED')}
            />
          )
        ) : viewMode === 'kanban' ? (
          <>
            {statusFilter === 'ALL' && (
              <div className="cp-kanban__mobile-tabs" role="tablist" aria-label="Filter Kanban stage on mobile">
                <button
                  type="button"
                  role="tab"
                  aria-selected={mobileStage === 'ALL'}
                  className={`cp-kanban__stage-pill ${mobileStage === 'ALL' ? 'cp-kanban__stage-pill--active' : ''}`}
                  onClick={() => setMobileStage('ALL')}
                >
                  All ({filteredJobs.length})
                </button>
                {JOB_STATUSES.map((col) => {
                  const cnt = filteredJobs.filter((j) => j.status === col.value).length;
                  return (
                    <button
                      key={col.value}
                      type="button"
                      role="tab"
                      aria-selected={mobileStage === col.value}
                      className={`cp-kanban__stage-pill ${mobileStage === col.value ? 'cp-kanban__stage-pill--active' : ''}`}
                      onClick={() => setMobileStage(col.value)}
                    >
                      {col.label.split(' / ')[0]} ({cnt})
                    </button>
                  );
                })}
              </div>
            )}
          <section className="cp-kanban" aria-label="Application Kanban board">
            {visibleColumns.map((col) => {
              const colJobs = filteredJobs.filter((job) => job.status === col.value);
              const hiddenOnMobile =
                statusFilter === 'ALL' && mobileStage !== 'ALL' && mobileStage !== col.value;
              return (
                <div
                  key={col.value}
                  className={`cp-kanban__col ${dragOverStatus === col.value ? 'cp-kanban__col--drag-over' : ''} ${hiddenOnMobile ? 'cp-kanban__col--hidden-mobile' : ''}`.trim()}
                  data-testid={`kanban-col-${col.value}`}
                  onDragOver={(e) => {
                    e.preventDefault();
                    setDragOverStatus(col.value);
                  }}
                  onDragLeave={() => setDragOverStatus(null)}
                  onDrop={(e) => {
                    e.preventDefault();
                    setDragOverStatus(null);
                    if (draggedJobId) {
                      handleStatusChange(draggedJobId, col.value);
                      setDraggedJobId(null);
                    }
                  }}
                >
                  <div className="cp-kanban__col-head">
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
                      <span
                        className="cp-dash__legend-dot"
                        style={{ background: col.color, width: 10, height: 10, borderRadius: '50%' }}
                      />
                      <strong style={{ fontSize: '0.9rem' }}>{col.label}</strong>
                    </div>
                    <Badge tone={col.tone}>{colJobs.length}</Badge>
                  </div>

                  <div className="cp-kanban__cards">
                    {colJobs.length === 0 ? (
                      <p style={{ fontSize: '0.82rem', color: 'var(--text-muted)', padding: '0.4rem 0' }}>
                        No roles in {col.label}.
                      </p>
                    ) : (
                      colJobs.map((job) => {
                        const priorityMeta = getPriorityMeta(job.priority);
                        return (
                          <article
                            key={job.id}
                            className="cp-job-card"
                            draggable
                            onDragStart={() => setDraggedJobId(job.id)}
                            onDragEnd={() => {
                              setDraggedJobId(null);
                              setDragOverStatus(null);
                            }}
                          >
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '0.5rem' }}>
                              <div style={{ minWidth: 0, flex: '1 1 auto' }}>
                                <div className="cp-job-card__title">{job.roleTitle}</div>
                                <div className="cp-job-card__company">{job.company}</div>
                              </div>
                              <Badge
                                tone={priorityMeta.tone}
                                style={{ flexShrink: 0, whiteSpace: 'nowrap' }}
                              >
                                {priorityMeta.label}
                              </Badge>
                            </div>

                            <div className="cp-job-card__meta">
                              <span>
                                <MapPin size={12} aria-hidden="true" style={{ verticalAlign: 'middle', marginRight: 3 }} />
                                {job.workMode || 'REMOTE'}
                                {job.location ? ` · ${job.location}` : ''}
                              </span>
                              {job.salaryRange && <span>{job.salaryRange}</span>}
                              {job.deadlineDate && (
                                <span>
                                  <Calendar size={12} aria-hidden="true" style={{ verticalAlign: 'middle', marginRight: 3 }} />
                                  Due {job.deadlineDate}
                                </span>
                              )}
                            </div>

                            {job.notes && (
                              <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
                                {job.notes.length > 90 ? `${job.notes.slice(0, 90)}...` : job.notes}
                              </p>
                            )}

                            <div className="cp-job-card__actions">
                              <select
                                aria-label={`Change status for ${job.company} ${job.roleTitle}`}
                                className="cp-job-card__status-select"
                                value={job.status}
                                disabled={updatingStatusId === job.id}
                                onChange={(e) => handleStatusChange(job.id, e.target.value)}
                              >
                                {JOB_STATUSES.map((s) => (
                                  <option key={s.value} value={s.value}>
                                    {s.label}
                                  </option>
                                ))}
                              </select>

                              <div style={{ display: 'inline-flex', alignItems: 'center', gap: '0.25rem' }}>
                                {job.jobUrl && (
                                  <a
                                    href={job.jobUrl}
                                    target="_blank"
                                    rel="noopener noreferrer"
                                    className="cp-icon-btn"
                                    style={{ width: 36, height: 36 }}
                                    aria-label={`Open job posting for ${job.company}`}
                                    title="Open external job URL"
                                  >
                                    <ExternalLink size={14} />
                                  </a>
                                )}
                                <button
                                  type="button"
                                  className="cp-icon-btn"
                                  style={{ width: 36, height: 36 }}
                                  onClick={() => navigate(`/app/mock-interview?jobApplicationId=${encodeURIComponent(job.id)}`)}
                                  aria-label={`Prepare for ${job.company} ${job.roleTitle}`}
                                  title="Prepare in Interview Coach"
                                >
                                  <Mic size={14} />
                                </button>
                                <button
                                  type="button"
                                  className="cp-icon-btn"
                                  style={{ width: 36, height: 36 }}
                                  onClick={() => openEditModal(job)}
                                  aria-label={`Edit ${job.company} ${job.roleTitle}`}
                                  title="Edit application"
                                >
                                  <Pencil size={14} />
                                </button>
                                <button
                                  type="button"
                                  className="cp-icon-btn"
                                  style={{ width: 36, height: 36 }}
                                  onClick={() => setConfirmDeleteId(job.id)}
                                  aria-label={`Delete ${job.company} ${job.roleTitle}`}
                                  title="Delete application"
                                >
                                  <Trash2 size={14} />
                                </button>
                              </div>
                            </div>

                            {confirmDeleteId === job.id && (
                              <div
                                style={{
                                  display: 'flex',
                                  justifyContent: 'space-between',
                                  alignItems: 'center',
                                  gap: '0.5rem',
                                  paddingTop: '0.4rem',
                                  fontSize: '0.8rem',
                                }}
                              >
                                <span>Delete this entry?</span>
                                <div style={{ display: 'flex', gap: '0.35rem' }}>
                                  <Button
                                    variant="ghost"
                                    size="sm"
                                    onClick={() => setConfirmDeleteId(null)}
                                  >
                                    Cancel
                                  </Button>
                                  <Button
                                    variant="primary"
                                    size="sm"
                                    loading={deletingId === job.id}
                                    onClick={() => handleDeleteJob(job)}
                                  >
                                    Confirm
                                  </Button>
                                </div>
                              </div>
                            )}
                          </article>
                        );
                      })
                    )}
                  </div>
                </div>
              );
            })}
          </section>
          </>
        ) : viewMode === 'list' ? (
          <Card variant="elevated">
            <div className="cp-table-wrap">
              <table className="cp-table">
                <thead>
                  <tr>
                    <th>Role &amp; Company</th>
                    <th>Status</th>
                    <th>Work Mode</th>
                    <th>Priority</th>
                    <th>Applied / Deadline</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredJobs.map((job) => {
                    const priorityMeta = getPriorityMeta(job.priority);
                    return (
                      <tr key={job.id}>
                        <td>
                          <div style={{ fontWeight: 700 }}>{job.roleTitle}</div>
                          <div style={{ fontSize: '0.84rem', color: 'var(--cp-terracotta)' }}>
                            {job.company}
                            {job.salaryRange ? ` · ${job.salaryRange}` : ''}
                          </div>
                        </td>
                        <td>
                          <select
                            aria-label={`Table status for ${job.company} ${job.roleTitle}`}
                            className="cp-job-card__status-select"
                            value={job.status}
                            disabled={updatingStatusId === job.id}
                            onChange={(e) => handleStatusChange(job.id, e.target.value)}
                          >
                            {JOB_STATUSES.map((s) => (
                              <option key={s.value} value={s.value}>
                                {s.label}
                              </option>
                            ))}
                          </select>
                        </td>
                        <td>
                          {job.workMode || 'REMOTE'}
                          {job.location ? ` · ${job.location}` : ''}
                        </td>
                        <td>
                          <Badge tone={priorityMeta.tone}>{priorityMeta.label}</Badge>
                        </td>
                        <td style={{ fontSize: '0.84rem', color: 'var(--text-secondary)' }}>
                          <div>Applied: {job.appliedDate || '—'}</div>
                          <div>Due: {job.deadlineDate || '—'}</div>
                        </td>
                        <td>
                          <div style={{ display: 'inline-flex', gap: '0.35rem', alignItems: 'center' }}>
                            {job.jobUrl && (
                              <a
                                href={job.jobUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="cp-icon-btn"
                                style={{ width: 32, height: 32 }}
                                aria-label={`Open external link for ${job.company}`}
                              >
                                <ExternalLink size={14} />
                              </a>
                            )}
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => navigate(`/app/mock-interview?jobApplicationId=${encodeURIComponent(job.id)}`)}
                              aria-label={`Prepare for ${job.company} ${job.roleTitle}`}
                            >
                              <Mic size={13} />
                              Prepare
                            </Button>
                            <Button variant="secondary" size="sm" onClick={() => openEditModal(job)}>
                              Edit
                            </Button>
                            {confirmDeleteId === job.id ? (
                              <Button
                                variant="primary"
                                size="sm"
                                loading={deletingId === job.id}
                                onClick={() => handleDeleteJob(job)}
                              >
                                Confirm
                              </Button>
                            ) : (
                              <Button
                                variant="ghost"
                                size="sm"
                                onClick={() => setConfirmDeleteId(job.id)}
                              >
                                Delete
                              </Button>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>
        ) : (
          <Suspense
            fallback={
              <section className="cp-apps__analytics-grid" aria-label="Loading application analytics">
                <Card><Skeleton width="100%" height="260px" /></Card>
                <Card><Skeleton width="100%" height="260px" /></Card>
              </section>
            }
          >
            <ApplicationsAnalyticsCharts
              statusChartData={statusChartData}
              workModeChartData={workModeChartData}
            />
          </Suspense>
        )}

        {/* Create / Edit Modal */}
        {modalOpen && (
          <div
            className="cp-modal-backdrop"
            role="dialog"
            aria-modal="true"
            aria-labelledby="job-modal-title"
          >
            <div className="cp-modal">
              <div className="cp-modal__head">
                <div>
                  <Badge tone="peach">{editingJob ? 'Edit Application' : 'New Application'}</Badge>
                  <h2 id="job-modal-title" style={{ marginTop: '0.4rem' }}>
                    {editingJob ? `Update ${editingJob.company}` : 'Track Job Application'}
                  </h2>
                </div>
                <button
                  type="button"
                  className="cp-icon-btn"
                  onClick={() => setModalOpen(false)}
                  aria-label="Close application modal"
                >
                  <X size={18} />
                </button>
              </div>

              <form onSubmit={handleSaveJob} style={{ display: 'flex', flexDirection: 'column', gap: '0.9rem' }}>
                <div className="cp-modal__grid">
                  <Input
                    label="Company Name *"
                    value={form.company}
                    onChange={(e) => setForm((f) => ({ ...f, company: e.target.value }))}
                    error={formErrors.company}
                    placeholder="e.g. Stripe"
                  />
                  <Input
                    label="Role Title *"
                    value={form.roleTitle}
                    onChange={(e) => setForm((f) => ({ ...f, roleTitle: e.target.value }))}
                    error={formErrors.roleTitle}
                    placeholder="e.g. Backend Engineer"
                  />
                  <Input
                    label="Location"
                    value={form.location}
                    onChange={(e) => setForm((f) => ({ ...f, location: e.target.value }))}
                    placeholder="e.g. Bengaluru / Remote"
                  />
                  <Input
                    label="Salary / Compensation"
                    value={form.salaryRange}
                    onChange={(e) => setForm((f) => ({ ...f, salaryRange: e.target.value }))}
                    placeholder="e.g. 18-24 LPA or $140k"
                  />
                  <div className="cp-field">
                    <label htmlFor="job-form-status" className="cp-field__label">
                      Application Status
                    </label>
                    <select
                      id="job-form-status"
                      className="cp-apps__select"
                      value={form.status}
                      onChange={(e) => setForm((f) => ({ ...f, status: e.target.value }))}
                    >
                      {JOB_STATUSES.map((s) => (
                        <option key={s.value} value={s.value}>
                          {s.label}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="cp-field">
                    <label htmlFor="job-form-workmode" className="cp-field__label">
                      Work Mode
                    </label>
                    <select
                      id="job-form-workmode"
                      className="cp-apps__select"
                      value={form.workMode}
                      onChange={(e) => setForm((f) => ({ ...f, workMode: e.target.value }))}
                    >
                      {WORK_MODES.map((m) => (
                        <option key={m.value} value={m.value}>
                          {m.label}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="cp-field">
                    <label htmlFor="job-form-priority" className="cp-field__label">
                      Priority
                    </label>
                    <select
                      id="job-form-priority"
                      className="cp-apps__select"
                      value={form.priority}
                      onChange={(e) => setForm((f) => ({ ...f, priority: e.target.value }))}
                    >
                      {PRIORITIES.map((p) => (
                        <option key={p.value} value={p.value}>
                          {p.label}
                        </option>
                      ))}
                    </select>
                  </div>
                  <Input
                    label="Job Posting URL"
                    value={form.jobUrl}
                    onChange={(e) => setForm((f) => ({ ...f, jobUrl: e.target.value }))}
                    error={formErrors.jobUrl}
                    placeholder="https://..."
                  />
                  <Input
                    label="Applied Date"
                    type="date"
                    value={form.appliedDate}
                    onChange={(e) => setForm((f) => ({ ...f, appliedDate: e.target.value }))}
                  />
                  <Input
                    label="Deadline Date"
                    type="date"
                    value={form.deadlineDate}
                    onChange={(e) => setForm((f) => ({ ...f, deadlineDate: e.target.value }))}
                  />
                </div>

                <div className="cp-field">
                  <label htmlFor="job-form-jd" className="cp-field__label">
                    Job Description (also reusable in Resume Studio JD Comparison)
                  </label>
                  <textarea
                    id="job-form-jd"
                    className="cp-textarea"
                    value={form.jobDescription}
                    onChange={(e) => setForm((f) => ({ ...f, jobDescription: e.target.value }))}
                    placeholder="Paste role responsibilities and required skills..."
                  />
                </div>

                <div className="cp-field">
                  <label htmlFor="job-form-notes" className="cp-field__label">
                    Notes / Referral / Interview Details
                  </label>
                  <textarea
                    id="job-form-notes"
                    className="cp-textarea"
                    style={{ minHeight: 74 }}
                    value={form.notes}
                    onChange={(e) => setForm((f) => ({ ...f, notes: e.target.value }))}
                    placeholder="Recruiter contact, prep notes, interview round details..."
                  />
                </div>

                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.65rem' }}>
                  <Button type="button" variant="secondary" onClick={() => setModalOpen(false)}>
                    Cancel
                  </Button>
                  <Button type="submit" variant="primary" loading={saving}>
                    {editingJob ? 'Save Changes' : 'Create Application'}
                  </Button>
                </div>
              </form>
            </div>
          </div>
        )}
      </div>
    </PageTransition>
  );
}
