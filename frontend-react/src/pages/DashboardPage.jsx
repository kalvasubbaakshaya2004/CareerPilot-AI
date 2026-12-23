import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  ArrowRight,
  BookOpen,
  Briefcase,
  CalendarClock,
  CheckCircle2,
  Circle,
  FileText,
  Flame,
  MessageSquareCode,
  RefreshCw,
  Sparkles,
  Target,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import {
  addDaysIso,
  buildActionableRecommendations,
  buildApplicationPipelineSeries,
  buildSkillProgressSummary,
  buildWeeklyPlannerSeries,
  calculateCareerReadiness,
  calculatePrepStreak,
  calculateProfileCompletion,
  formatLocalIsoDate,
} from '../utils/dashboardMetrics';
import './DashboardPage.css';

const WeeklyPlannerChart = lazy(() =>
  import('../components/charts/DashboardCharts').then((m) => ({ default: m.WeeklyPlannerChart }))
);
const PipelineDonutChart = lazy(() =>
  import('../components/charts/DashboardCharts').then((m) => ({ default: m.PipelineDonutChart }))
);

function DashboardSkeleton() {
  return (
    <div className="cp-dash" aria-label="Loading dashboard">
      <Card variant="peach">
        <Skeleton width="38%" height="1.2rem" />
        <div style={{ marginTop: 12 }}>
          <Skeleton width="62%" height="2.1rem" />
        </div>
        <div style={{ marginTop: 10 }}>
          <Skeleton width="48%" height="1rem" />
        </div>
      </Card>
      <div className="cp-dash__kpis">
        {[1, 2, 3, 4].map((key) => (
          <Card key={key} className="cp-dash__kpi-card">
            <Skeleton width="42px" height="38px" radius="12px" />
            <Skeleton width="55%" height="2rem" />
            <Skeleton width="80%" height="0.9rem" />
          </Card>
        ))}
      </div>
      <div className="cp-dash__grid-2">
        <Card>
          <Skeleton width="50%" height="1.3rem" />
          <div style={{ marginTop: 16 }}>
            <Skeleton width="100%" height="220px" />
          </div>
        </Card>
        <Card>
          <Skeleton width="50%" height="1.3rem" />
          <div style={{ marginTop: 16 }}>
            <Skeleton width="100%" height="220px" />
          </div>
        </Card>
      </div>
    </div>
  );
}

export function DashboardPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const { user, profile } = useAuth();

  const [dashboard, setDashboard] = useState(null);
  const [plannerTasks, setPlannerTasks] = useState([]);
  const [skills, setSkills] = useState([]);
  const [interviewJobs, setInterviewJobs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');
  const [togglingTaskId, setTogglingTaskId] = useState(null);
  const [showCriteriaDetails, setShowCriteriaDetails] = useState(true);

  const todayIso = useMemo(() => formatLocalIsoDate(), []);

  const loadDashboard = useCallback(
    async ({ silent = false } = {}) => {
      if (silent) {
        setRefreshing(true);
      } else {
        setLoading(true);
      }
      setError('');

      try {
        const rangeStart = addDaysIso(todayIso, -13);
        const overviewPromise = apiClient.getDashboard();
        const plannerPromise = apiClient.listPlannerRange(rangeStart, todayIso).catch(() => []);
        const skillsPromise = apiClient.listSkills().catch(() => []);
        const interviewJobsPromise = apiClient
          .listJobs({ status: 'INTERVIEW' })
          .catch(() => []);

        const [overviewRes, plannerRes, skillsRes, interviewJobsRes] = await Promise.all([
          overviewPromise,
          plannerPromise,
          skillsPromise,
          interviewJobsPromise,
        ]);

        setDashboard(overviewRes);
        setPlannerTasks(Array.isArray(plannerRes) ? plannerRes : []);
        setSkills(Array.isArray(skillsRes) ? skillsRes : []);
        setInterviewJobs(Array.isArray(interviewJobsRes) ? interviewJobsRes : []);
      } catch (err) {
        setError(err?.message || 'Unable to load your dashboard metrics right now.');
      } finally {
        setLoading(false);
        setRefreshing(false);
      }
    },
    [todayIso]
  );

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handleToggleTodayTask = async (task) => {
    setTogglingTaskId(task.id);
    try {
      const updated = await apiClient.togglePlannerTask(task.id);
      setPlannerTasks((prev) => prev.map((item) => (item.id === updated.id ? updated : item)));
      setDashboard((prev) => {
        if (!prev) return prev;
        const delta = updated.completed ? 1 : -1;
        return {
          ...prev,
          todayCompletedCount: Math.max(0, Number(prev.todayCompletedCount || 0) + delta),
        };
      });
      await loadDashboard({ silent: true });
      toast.success(
        updated.completed ? 'Goal completed' : 'Goal reopened',
        updated.title
      );
    } catch (err) {
      toast.error('Could not update task', err?.message || 'Please try again.');
    } finally {
      setTogglingTaskId(null);
    }
  };

  const firstName = useMemo(() => {
    const raw = user?.fullName || profile?.fullName || 'there';
    return raw.trim().split(/\s+/)[0];
  }, [user, profile]);

  const profileCompletion = useMemo(
    () => calculateProfileCompletion(user, profile),
    [user, profile]
  );

  const readiness = useMemo(
    () => calculateCareerReadiness({ dashboard, profileCompletion, skills }),
    [dashboard, profileCompletion, skills]
  );

  const weeklySeries = useMemo(
    () => buildWeeklyPlannerSeries(plannerTasks, todayIso, 7),
    [plannerTasks, todayIso]
  );

  const hasWeeklyTasks = useMemo(
    () => weeklySeries.some((day) => day.total > 0),
    [weeklySeries]
  );

  const prepStreak = useMemo(
    () => calculatePrepStreak(plannerTasks, todayIso),
    [plannerTasks, todayIso]
  );

  const todayTasks = useMemo(
    () => plannerTasks.filter((task) => task.taskDate === todayIso),
    [plannerTasks, todayIso]
  );

  const pipelineSeries = useMemo(
    () => buildApplicationPipelineSeries(dashboard?.jobStats),
    [dashboard]
  );

  const skillSummary = useMemo(() => buildSkillProgressSummary(skills), [skills]);

  const recommendations = useMemo(
    () => buildActionableRecommendations({ dashboard, profileCompletion, skills }),
    [dashboard, profileCompletion, skills]
  );

  const upcomingSchedule = useMemo(() => {
    const deadlines = Array.isArray(dashboard?.upcomingDeadlines)
      ? dashboard.upcomingDeadlines.map((j) => ({ ...j, kind: 'Deadline' }))
      : [];
    const seenIds = new Set(deadlines.map((j) => j.id));
    const interviews = interviewJobs
      .filter((j) => !seenIds.has(j.id))
      .map((j) => ({ ...j, kind: 'Interview Stage' }));
    return [...deadlines, ...interviews].slice(0, 5);
  }, [dashboard, interviewJobs]);

  if (loading) {
    return (
      <PageTransition>
        <DashboardSkeleton />
      </PageTransition>
    );
  }

  if (error) {
    return (
      <PageTransition>
        <Card variant="elevated" className="cp-dash__error-card" role="alert">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.65rem' }}>
            <AlertCircle size={22} color="var(--cp-terracotta)" aria-hidden="true" />
            <h2>Could not load your Career Command Center</h2>
          </div>
          <p>{error}</p>
          <Button variant="primary" onClick={() => loadDashboard()}>
            <RefreshCw size={16} />
            Retry
          </Button>
        </Card>
      </PageTransition>
    );
  }

  const jobStats = dashboard?.jobStats || { total: 0, activeApplications: 0, interviews: 0, offers: 0 };

  return (
    <PageTransition>
      <div className="cp-dash">
        {/* Welcome & Profile Completion Banner */}
        <Card variant="peach">
          <div className="cp-dash__hero">
            <div>
              <div className="cp-dash__hero-badges">
                <Badge tone="terracotta">Career Command Center</Badge>
                <Badge tone={prepStreak > 0 ? 'sage' : 'peach'}>
                  <Flame size={13} aria-hidden="true" />
                  {prepStreak > 0
                    ? `${prepStreak}-day prep streak`
                    : 'No active prep streak yet'}
                </Badge>
                {profile?.targetRoles?.length > 0 && (
                  <Badge tone="lavender">Target: {profile.targetRoles[0]}</Badge>
                )}
              </div>

              <h1 className="cp-dash__hero-title">Welcome back, {firstName}.</h1>
              <p className="cp-dash__hero-sub">
                {profile?.headline
                  ? `${profile.headline} — track your applications, ATS readiness, skills, and daily preparation in one place.`
                  : 'Track your job pipeline, ATS resume score, mock interviews, and daily goals from your personal workspace.'}
              </p>

              <div className="cp-dash__hero-actions">
                <Button variant="primary" size="sm" onClick={() => navigate('/app/applications')}>
                  Add Application
                  <ArrowRight size={15} />
                </Button>
                <Button variant="secondary" size="sm" onClick={() => navigate('/app/resume-studio')}>
                  Resume Studio
                </Button>
                <Button variant="ghost" size="sm" onClick={() => loadDashboard({ silent: true })} loading={refreshing}>
                  <RefreshCw size={14} />
                  Refresh
                </Button>
              </div>
            </div>

            <div className="cp-dash__profile-box">
              <div className="cp-dash__profile-head">
                <span style={{ fontWeight: 700, fontSize: '0.92rem' }}>Profile Completion</span>
                <strong style={{ color: 'var(--cp-terracotta)' }}>{profileCompletion.percent}%</strong>
              </div>
              <div
                className="cp-dash__progress-track"
                role="progressbar"
                aria-valuenow={profileCompletion.percent}
                aria-valuemin={0}
                aria-valuemax={100}
                aria-label="Profile completion percentage"
              >
                <div
                  className="cp-dash__progress-fill"
                  style={{ width: `${profileCompletion.percent}%` }}
                />
              </div>
              <p style={{ fontSize: '0.82rem' }}>
                {profileCompletion.completedCount} of {profileCompletion.totalCount} profile sections filled.
                {profileCompletion.missingFields.length > 0
                  ? ` Next: ${profileCompletion.missingFields[0].label}.`
                  : ' All core profile sections complete.'}
              </p>
              <Link
                to="/app/settings"
                style={{ fontSize: '0.83rem', fontWeight: 700, color: 'var(--cp-terracotta)' }}
              >
                {profileCompletion.percent < 100 ? 'Complete your profile ->' : 'Review profile settings ->'}
              </Link>
            </div>
          </div>
        </Card>

        {/* Live KPI Summary Cards */}
        <section className="cp-dash__kpis" aria-label="Workspace key metrics">
          <Card interactive className="cp-dash__kpi-card" onClick={() => navigate('/app/applications')}>
            <div className="cp-dash__kpi-top">
              <span style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--text-secondary)' }}>
                Active Applications
              </span>
              <span className="cp-dash__kpi-icon">
                <Briefcase size={18} aria-hidden="true" />
              </span>
            </div>
            <div className="cp-dash__kpi-value">{jobStats.activeApplications}</div>
            <div className="cp-dash__kpi-meta">
              {jobStats.total} total tracked · {jobStats.interviews} interviews · {jobStats.offers} offers
            </div>
          </Card>

          <Card interactive className="cp-dash__kpi-card" onClick={() => navigate('/app/resume-studio')}>
            <div className="cp-dash__kpi-top">
              <span style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--text-secondary)' }}>
                Average ATS Score
              </span>
              <span className="cp-dash__kpi-icon">
                <FileText size={18} aria-hidden="true" />
              </span>
            </div>
            <div className="cp-dash__kpi-value">
              {dashboard?.resumeCount > 0 && dashboard?.averageAtsScore > 0
                ? `${dashboard.averageAtsScore}%`
                : '—'}
            </div>
            <div className="cp-dash__kpi-meta">
              {dashboard?.resumeCount || 0} resume{dashboard?.resumeCount === 1 ? '' : 's'} ·{' '}
              {dashboard?.comparisonCount || 0} JD comparisons
            </div>
          </Card>

          <Card interactive className="cp-dash__kpi-card" onClick={() => navigate('/app/mock-interview')}>
            <div className="cp-dash__kpi-top">
              <span style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--text-secondary)' }}>
                Mock Interviews
              </span>
              <span className="cp-dash__kpi-icon">
                <MessageSquareCode size={18} aria-hidden="true" />
              </span>
            </div>
            <div className="cp-dash__kpi-value">{dashboard?.interviewSessionCount || 0}</div>
            <div className="cp-dash__kpi-meta">AI-evaluated practice sessions</div>
          </Card>

          <Card interactive className="cp-dash__kpi-card" onClick={() => navigate('/app/skills')}>
            <div className="cp-dash__kpi-top">
              <span style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--text-secondary)' }}>
                Skill Learning
              </span>
              <span className="cp-dash__kpi-icon">
                <BookOpen size={18} aria-hidden="true" />
              </span>
            </div>
            <div className="cp-dash__kpi-value">{dashboard?.totalLearningHours || 0}h</div>
            <div className="cp-dash__kpi-meta">
              Across {dashboard?.skillCount || 0} tracked skill{dashboard?.skillCount === 1 ? '' : 's'}
            </div>
          </Card>
        </section>

        {/* Career Readiness & Weekly Prep Analytics */}
        <section className="cp-dash__grid-2">
          <Card variant="elevated">
            <div className="cp-dash__section-head">
              <div>
                <h2 className="cp-dash__section-title">Career Readiness Score</h2>
                <p className="cp-dash__section-sub">
                  Calculated transparently from your profile, ATS scores, skills, interviews, and tasks.
                </p>
              </div>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => setShowCriteriaDetails((prev) => !prev)}
              >
                {showCriteriaDetails ? 'Hide formula' : 'Show formula'}
              </Button>
            </div>

            <div className="cp-dash__readiness-top">
              <div className="cp-dash__score-ring" aria-label={`Career readiness score ${readiness.score} out of 100`}>
                <span className="cp-dash__score-num">{readiness.score}</span>
                <span className="cp-dash__score-den">/ 100</span>
              </div>
              <div>
                <Badge tone={readiness.score >= 55 ? 'sage' : 'terracotta'}>{readiness.band}</Badge>
                <p style={{ fontSize: '0.86rem', marginTop: '0.45rem' }}>
                  Every point reflects verified activity in your account — zero estimated or placeholder metrics.
                </p>
              </div>
            </div>

            {showCriteriaDetails && (
              <div className="cp-dash__criteria-list">
                {readiness.criteria.map((item) => {
                  const pct = Math.round((item.score / item.maxScore) * 100);
                  return (
                    <div key={item.key} className="cp-dash__criteria-item">
                      <div className="cp-dash__criteria-row">
                        <Link to={item.actionPath} style={{ fontWeight: 600 }}>
                          {item.label}
                        </Link>
                        <span style={{ fontWeight: 700, fontSize: '0.84rem' }}>
                          {item.score} / {item.maxScore}
                        </span>
                      </div>
                      <div className="cp-dash__mini-track">
                        <div className="cp-dash__mini-fill" style={{ width: `${pct}%` }} />
                      </div>
                      <span className="cp-dash__criteria-detail">{item.detail}</span>
                    </div>
                  );
                })}
              </div>
            )}
          </Card>

          <Card variant="elevated">
            <div className="cp-dash__section-head">
              <div>
                <h2 className="cp-dash__section-title">Weekly Preparation Analytics</h2>
                <p className="cp-dash__section-sub">
                  Completed vs. pending daily planner tasks over the past 7 days.
                </p>
              </div>
              <Link to="/app/roadmap" style={{ fontSize: '0.84rem', fontWeight: 700, color: 'var(--cp-terracotta)' }}>
                Open Planner
              </Link>
            </div>

            {hasWeeklyTasks ? (
              <Suspense fallback={<Skeleton width="100%" height="240px" />}>
                <WeeklyPlannerChart data={weeklySeries} />
              </Suspense>
            ) : (
              <EmptyState
                title="No weekly prep tasks logged yet"
                description="Schedule preparation tasks or let the AI planner build today's study block to see your weekly chart."
                actionLabel="Plan Today"
                onAction={() => navigate('/app/roadmap')}
              />
            )}
          </Card>
        </section>

        {/* Application Pipeline & Today's Goals */}
        <section className="cp-dash__grid-2">
          <Card variant="elevated">
            <div className="cp-dash__section-head">
              <div>
                <h2 className="cp-dash__section-title">Job Application Pipeline</h2>
                <p className="cp-dash__section-sub">
                  Real distribution across your tracked job statuses.
                </p>
              </div>
              <Link to="/app/applications" style={{ fontSize: '0.84rem', fontWeight: 700, color: 'var(--cp-terracotta)' }}>
                View Board
              </Link>
            </div>

            {pipelineSeries.length > 0 ? (
              <div className="cp-dash__pipeline-layout" data-testid="pipeline-chart">
                <Suspense fallback={<Skeleton width="100%" height="220px" />}>
                  <PipelineDonutChart data={pipelineSeries} />
                </Suspense>
                <div className="cp-dash__legend-list">
                  {pipelineSeries.map((entry) => (
                    <div key={entry.status} className="cp-dash__legend-row">
                      <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.5rem' }}>
                        <span className="cp-dash__legend-dot" style={{ background: entry.color }} />
                        {entry.name}
                      </span>
                      <strong>{entry.count}</strong>
                    </div>
                  ))}
                </div>
              </div>
            ) : (
              <EmptyState
                title="No applications tracked yet"
                description="Add roles you are eyeing or applying to in order to track interviews and deadlines."
                actionLabel="Track First Job"
                onAction={() => navigate('/app/applications')}
              />
            )}
          </Card>

          <Card variant="elevated">
            <div className="cp-dash__section-head">
              <div>
                <h2 className="cp-dash__section-title">Today&apos;s Preparation Goals</h2>
                <p className="cp-dash__section-sub">
                  {dashboard?.todayCompletedCount || 0} of {dashboard?.todayTaskCount || 0} completed ({todayIso})
                </p>
              </div>
              <Link to="/app/roadmap" style={{ fontSize: '0.84rem', fontWeight: 700, color: 'var(--cp-terracotta)' }}>
                Manage Tasks
              </Link>
            </div>

            {todayTasks.length > 0 ? (
              <div className="cp-dash__list">
                {todayTasks.slice(0, 5).map((task) => (
                  <button
                    key={task.id}
                    type="button"
                    className="cp-dash__task-btn"
                    onClick={() => handleToggleTodayTask(task)}
                    disabled={togglingTaskId === task.id}
                  >
                    {task.completed ? (
                      <CheckCircle2 size={18} color="#3F7D47" aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
                    ) : (
                      <Circle size={18} color="var(--cp-terracotta)" aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
                    )}
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div
                        className={task.completed ? 'cp-dash__task-title--done' : ''}
                        style={{ fontWeight: 600, fontSize: '0.92rem' }}
                      >
                        {task.title}
                      </div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', marginTop: 2 }}>
                        {task.category} · {task.estimatedMinutes} min · {task.priority}
                      </div>
                    </div>
                  </button>
                ))}
              </div>
            ) : (
              <EmptyState
                title="Nothing scheduled for today"
                description="Create focused study blocks or generate a personalized AI plan for today."
                actionLabel="Open Daily Planner"
                onAction={() => navigate('/app/roadmap')}
              />
            )}
          </Card>
        </section>

        {/* Deadlines/Interviews & Skills/Next Steps */}
        <section className="cp-dash__grid-2">
          <Card variant="elevated">
            <div className="cp-dash__section-head">
              <div>
                <h2 className="cp-dash__section-title">Upcoming Deadlines &amp; Interviews</h2>
                <p className="cp-dash__section-sub">
                  Roles with deadlines in the next 14 days or active interview stages.
                </p>
              </div>
              <CalendarClock size={18} color="var(--cp-terracotta)" aria-hidden="true" />
            </div>

            {upcomingSchedule.length > 0 ? (
              <div className="cp-dash__list">
                {upcomingSchedule.map((job) => (
                  <div key={job.id} className="cp-dash__deadline-item">
                    <div style={{ minWidth: 0 }}>
                      <div style={{ fontWeight: 700, fontSize: '0.93rem' }}>
                        {job.roleTitle} — {job.company}
                      </div>
                      <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                        {job.deadlineDate ? `Deadline: ${job.deadlineDate}` : `Status: ${job.status}`}
                        {job.location ? ` · ${job.location}` : ''}
                      </div>
                    </div>
                    <Badge tone={job.kind === 'Interview Stage' ? 'sage' : 'terracotta'}>
                      {job.kind}
                    </Badge>
                  </div>
                ))}
              </div>
            ) : (
              <EmptyState
                title="No upcoming deadlines or active interviews"
                description="Add application deadlines in your tracker to get timely reminders here."
                actionLabel="Review Applications"
                onAction={() => navigate('/app/applications')}
              />
            )}
          </Card>

          <Card variant="elevated">
            <div className="cp-dash__section-head">
              <div>
                <h2 className="cp-dash__section-title">Skill Progress &amp; Next Actions</h2>
                <p className="cp-dash__section-sub">
                  {dashboard?.aiStatus?.configured
                    ? `AI Engine ready: ${dashboard.aiStatus.primaryProvider} (${dashboard.aiStatus.model})`
                    : 'Guided actions based on your current workspace state.'}
                </p>
              </div>
              <Sparkles size={18} color="var(--cp-terracotta)" aria-hidden="true" />
            </div>

            {skillSummary.length > 0 && (
              <div className="cp-dash__criteria-list" style={{ marginBottom: '1rem' }}>
                {skillSummary.map((skill) => (
                  <div key={skill.id} className="cp-dash__criteria-item">
                    <div className="cp-dash__criteria-row">
                      <span style={{ fontWeight: 600 }}>{skill.name}</span>
                      <span style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
                        Lvl {skill.currentLevel}/{skill.targetLevel} · {skill.hoursLogged}h
                      </span>
                    </div>
                    <div className="cp-dash__mini-track">
                      <div
                        className="cp-dash__mini-fill"
                        style={{ width: `${skill.percent}%`, background: '#5F8D68' }}
                      />
                    </div>
                  </div>
                ))}
              </div>
            )}

            {recommendations.length > 0 ? (
              <div className="cp-dash__list">
                {recommendations.map((rec) => (
                  <div key={rec.id} className="cp-dash__rec-card">
                    <div style={{ minWidth: 0, flex: '1 1 180px' }}>
                      <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>{rec.title}</div>
                      <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: 2 }}>
                        {rec.description}
                      </div>
                    </div>
                    <Button variant="secondary" size="sm" onClick={() => navigate(rec.path)}>
                      {rec.ctaLabel}
                    </Button>
                  </div>
                ))}
              </div>
            ) : (
              <div className="cp-dash__rec-card">
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                  <Target size={18} color="#3F7D47" aria-hidden="true" />
                  <div>
                    <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>Workspace Momentum Strong</div>
                    <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
                      Profile, resume, skills, interviews, and applications are all active.
                    </div>
                  </div>
                </div>
              </div>
            )}
          </Card>
        </section>
      </div>
    </PageTransition>
  );
}
