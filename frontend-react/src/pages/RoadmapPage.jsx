import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  CheckCircle2,
  Circle,
  Flame,
  Map,
  Plus,
  RefreshCw,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { Input } from '../components/ui/Input';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import {
  addDaysIso,
  buildWeeklyPlannerSeries,
  calculatePrepStreak,
  formatLocalIsoDate,
} from '../utils/dashboardMetrics';
import './ModulePages.css';

const RoadmapWeeklyChart = lazy(() =>
  import('../components/charts/RoadmapWeeklyChart').then((m) => ({ default: m.RoadmapWeeklyChart }))
);

export const PLANNER_CATEGORIES = [
  { value: 'APPLYING', label: 'Applying' },
  { value: 'CODING_PRACTICE', label: 'Coding Practice' },
  { value: 'SYSTEM_DESIGN', label: 'System Design' },
  { value: 'RESUME_TAILORING', label: 'Resume Tailoring' },
  { value: 'INTERVIEW_PREP', label: 'Interview Prep' },
  { value: 'NETWORKING', label: 'Networking' },
  { value: 'SKILL_BUILDING', label: 'Skill Building' },
];

export function RoadmapPage() {
  const { profile } = useAuth();
  const toast = useToast();

  const todayIso = useMemo(() => formatLocalIsoDate(), []);
  const [selectedDate, setSelectedDate] = useState(todayIso);
  const [dayTasks, setDayTasks] = useState([]);
  const [rangeTasks, setRangeTasks] = useState([]);
  const [skills, setSkills] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Manual Task Form
  const [taskTitle, setTaskTitle] = useState('');
  const [taskCategory, setTaskCategory] = useState('INTERVIEW_PREP');
  const [taskPriority, setTaskPriority] = useState('MEDIUM');
  const [estimatedMinutes, setEstimatedMinutes] = useState('45');
  const [taskDescription, setTaskDescription] = useState('');
  const [taskError, setTaskError] = useState('');
  const [creatingTask, setCreatingTask] = useState(false);

  // AI Plan Form
  const [availableHours, setAvailableHours] = useState('3');
  const [focusGoal, setFocusGoal] = useState(profile?.targetRoles?.[0] || '');
  const [generatingPlan, setGeneratingPlan] = useState(false);

  const [togglingId, setTogglingId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const loadRoadmapData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const rangeStart = addDaysIso(todayIso, -13);
      const [tasksForDay, rangeRes, skillsRes] = await Promise.all([
        apiClient.listPlannerTasks(selectedDate),
        apiClient.listPlannerRange(rangeStart, todayIso).catch(() => []),
        apiClient.listSkills().catch(() => []),
      ]);
      setDayTasks(Array.isArray(tasksForDay) ? tasksForDay : []);
      setRangeTasks(Array.isArray(rangeRes) ? rangeRes : []);
      setSkills(Array.isArray(skillsRes) ? skillsRes : []);
    } catch (err) {
      setError(err?.message || 'Unable to load your Career Roadmap right now.');
    } finally {
      setLoading(false);
    }
  }, [selectedDate, todayIso]);

  useEffect(() => {
    loadRoadmapData();
  }, [loadRoadmapData]);

  const weeklySeries = useMemo(
    () => buildWeeklyPlannerSeries(rangeTasks, todayIso, 7),
    [rangeTasks, todayIso]
  );

  const prepStreak = useMemo(
    () => calculatePrepStreak(rangeTasks, todayIso),
    [rangeTasks, todayIso]
  );

  const skillGaps = useMemo(
    () => skills.filter((s) => Number(s.currentLevel || 0) < Number(s.targetLevel || 5)),
    [skills]
  );

  const completedCount = dayTasks.filter((t) => t.completed).length;

  const handleCreateTask = async (e) => {
    e.preventDefault();
    setTaskError('');
    if (!taskTitle.trim()) {
      setTaskError('Task title is required.');
      return;
    }
    const mins = Number(estimatedMinutes);
    if (Number.isNaN(mins) || mins < 5 || mins > 480) {
      setTaskError('Estimated minutes must be between 5 and 480.');
      return;
    }

    setCreatingTask(true);
    try {
      await apiClient.createPlannerTask({
        title: taskTitle.trim(),
        description: taskDescription.trim() || null,
        taskDate: selectedDate,
        category: taskCategory,
        priority: taskPriority,
        estimatedMinutes: mins,
      });
      setTaskTitle('');
      setTaskDescription('');
      toast.success('Task scheduled', `Added for ${selectedDate}.`);
      await loadRoadmapData();
    } catch (err) {
      const msg = err?.message || 'Could not create task.';
      setTaskError(msg);
      toast.error('Create failed', msg);
    } finally {
      setCreatingTask(false);
    }
  };

  const handleGenerateAiPlan = async (e) => {
    e.preventDefault();
    const hours = Number(availableHours);
    if (Number.isNaN(hours) || hours < 1 || hours > 12) {
      toast.error('Invalid hours', 'Available study hours must be between 1 and 12.');
      return;
    }

    setGeneratingPlan(true);
    try {
      const created = await apiClient.generateDailyPlan({
        taskDate: selectedDate,
        availableHours: hours,
        focusGoal: focusGoal.trim() || null,
      });
      toast.success(
        'AI Daily Plan Ready',
        `Added ${Array.isArray(created) ? created.length : 0} personalized tasks for ${selectedDate}.`
      );
      await loadRoadmapData();
    } catch (err) {
      toast.error('AI Plan failed', err?.message || 'Could not generate daily plan.');
    } finally {
      setGeneratingPlan(false);
    }
  };

  const handleToggleTask = async (task) => {
    setTogglingId(task.id);
    try {
      await apiClient.togglePlannerTask(task.id);
      await loadRoadmapData();
      toast.success(task.completed ? 'Task reopened' : 'Task completed', task.title);
    } catch (err) {
      toast.error('Toggle failed', err?.message || 'Could not update task.');
    } finally {
      setTogglingId(null);
    }
  };

  const handleDeleteTask = async (task) => {
    setDeletingId(task.id);
    try {
      await apiClient.deletePlannerTask(task.id);
      toast.info('Task deleted', task.title);
      await loadRoadmapData();
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete task.');
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <PageTransition>
      <div className="cp-mod">
        <Card variant="peach">
          <div className="cp-mod__hero">
            <div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', alignItems: 'center' }}>
                <Badge tone="terracotta">Career Roadmap</Badge>
                <Badge tone={prepStreak > 0 ? 'sage' : 'peach'}>
                  <Flame size={13} aria-hidden="true" />
                  {prepStreak > 0 ? `${prepStreak}-day streak` : 'Start your streak today'}
                </Badge>
              </div>
              <h1 className="cp-mod__title">Career Roadmap &amp; Daily Planner</h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '64ch' }}>
                Connect your target roles and skill gaps with daily preparation blocks and AI-generated study plans.
              </p>
            </div>
            <Button variant="secondary" size="sm" onClick={loadRoadmapData} disabled={loading}>
              <RefreshCw size={15} />
              Refresh
            </Button>
          </div>
        </Card>

        {loading ? (
          <Card>
            <Skeleton width="50%" height="1.3rem" />
            <div style={{ marginTop: 12 }}>
              <Skeleton width="100%" height="230px" />
            </div>
          </Card>
        ) : error ? (
          <Card variant="elevated" role="alert">
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
              <AlertCircle size={20} color="var(--cp-terracotta)" aria-hidden="true" />
              <h2>Could not load Career Roadmap</h2>
            </div>
            <p style={{ marginBottom: '0.9rem' }}>{error}</p>
            <Button variant="primary" onClick={loadRoadmapData}>
              <RefreshCw size={15} />
              Retry
            </Button>
          </Card>
        ) : (
          <>
            {/* Top Grid: Daily Planner Board + AI Plan & Add Task */}
            <div className="cp-mod__split">
              <div className="cp-mod__stack">
                <Card variant="elevated">
                  <h2 style={{ fontSize: '1.08rem', marginBottom: '0.35rem' }}>Generate AI Daily Plan</h2>
                  <p style={{ fontSize: '0.84rem', marginBottom: '0.85rem' }}>
                    Uses your active job applications and skill gaps for <strong>{selectedDate}</strong>.
                  </p>
                  <form onSubmit={handleGenerateAiPlan} style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                    <Input
                      label="Available Hours (1-12)"
                      type="number"
                      min="1"
                      max="12"
                      value={availableHours}
                      onChange={(e) => setAvailableHours(e.target.value)}
                    />
                    <Input
                      label="Focus Goal (optional)"
                      value={focusGoal}
                      onChange={(e) => setFocusGoal(e.target.value)}
                      placeholder="e.g. Prepare Spring Boot & DSA rounds"
                    />
                    <Button type="submit" variant="primary" loading={generatingPlan}>
                      <Sparkles size={15} />
                      Generate AI Plan
                    </Button>
                  </form>
                </Card>

                <Card variant="elevated">
                  <h2 style={{ fontSize: '1.05rem', marginBottom: '0.75rem' }}>Add Manual Task</h2>
                  <form onSubmit={handleCreateTask} style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                    <Input
                      label="Task Title *"
                      value={taskTitle}
                      onChange={(e) => setTaskTitle(e.target.value)}
                      error={taskError}
                      placeholder="e.g. Solve 3 graph problems"
                    />
                    <div className="cp-mod__form-grid">
                      <div className="cp-field">
                        <label htmlFor="roadmap-task-cat" className="cp-field__label">
                          Category
                        </label>
                        <select
                          id="roadmap-task-cat"
                          className="cp-mod__select"
                          value={taskCategory}
                          onChange={(e) => setTaskCategory(e.target.value)}
                        >
                          {PLANNER_CATEGORIES.map((c) => (
                            <option key={c.value} value={c.value}>
                              {c.label}
                            </option>
                          ))}
                        </select>
                      </div>
                      <div className="cp-field">
                        <label htmlFor="roadmap-task-prio" className="cp-field__label">
                          Priority
                        </label>
                        <select
                          id="roadmap-task-prio"
                          className="cp-mod__select"
                          value={taskPriority}
                          onChange={(e) => setTaskPriority(e.target.value)}
                        >
                          <option value="HIGH">High</option>
                          <option value="MEDIUM">Medium</option>
                          <option value="LOW">Low</option>
                        </select>
                      </div>
                    </div>
                    <Input
                      label="Estimated Minutes (5-480)"
                      type="number"
                      min="5"
                      max="480"
                      value={estimatedMinutes}
                      onChange={(e) => setEstimatedMinutes(e.target.value)}
                    />
                    <div className="cp-field">
                      <label htmlFor="roadmap-task-desc" className="cp-field__label">
                        Description (optional)
                      </label>
                      <textarea
                        id="roadmap-task-desc"
                        className="cp-mod__textarea"
                        style={{ minHeight: 70 }}
                        value={taskDescription}
                        onChange={(e) => setTaskDescription(e.target.value)}
                        placeholder="Steps or links for this task..."
                      />
                    </div>
                    <Button type="submit" variant="secondary" loading={creatingTask}>
                      <Plus size={15} />
                      Add Task
                    </Button>
                  </form>
                </Card>
              </div>

              {/* Right Column: Selected Date Tasks */}
              <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
                  <div>
                    <h2 style={{ fontSize: '1.15rem' }}>Preparation Tasks ({completedCount}/{dayTasks.length})</h2>
                    <p style={{ fontSize: '0.84rem' }}>Toggle tasks as you finish your daily blocks.</p>
                  </div>
                  <div className="cp-field" style={{ minWidth: 0, width: '100%', maxWidth: 200 }}>
                    <label htmlFor="roadmap-date-picker" className="sr-only">
                      Select planner date
                    </label>
                    <input
                      id="roadmap-date-picker"
                      type="date"
                      className="cp-mod__select"
                      value={selectedDate}
                      onChange={(e) => setSelectedDate(e.target.value || todayIso)}
                    />
                  </div>
                </div>

                {dayTasks.length === 0 ? (
                  <EmptyState
                    icon={<Map size={34} color="var(--cp-terracotta)" />}
                    title={`No tasks planned for ${selectedDate}`}
                    description="Add a focused study block or click Generate AI Plan to build your schedule."
                  />
                ) : (
                  <div className="cp-mod__list">
                    {dayTasks.map((task) => (
                      <div key={task.id} className="cp-mod__task-row">
                        <button
                          type="button"
                          onClick={() => handleToggleTask(task)}
                          disabled={togglingId === task.id}
                          style={{
                            border: 'none',
                            background: 'transparent',
                            padding: 0,
                            display: 'flex',
                            alignItems: 'flex-start',
                            gap: '0.65rem',
                            textAlign: 'left',
                            cursor: 'pointer',
                            flex: 1,
                            color: 'inherit',
                          }}
                        >
                          {task.completed ? (
                            <CheckCircle2 size={19} color="#3F7D47" aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
                          ) : (
                            <Circle size={19} color="var(--cp-terracotta)" aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
                          )}
                          <div>
                            <div
                              className={task.completed ? 'cp-mod__task-title--done' : ''}
                              style={{ fontWeight: 700, fontSize: '0.93rem' }}
                            >
                              {task.title}
                            </div>
                            {task.description && (
                              <div style={{ fontSize: '0.83rem', color: 'var(--text-secondary)', marginTop: 2 }}>
                                {task.description}
                              </div>
                            )}
                            <div className="cp-mod__chips" style={{ marginTop: '0.45rem' }}>
                              <Badge tone="lavender">{task.category}</Badge>
                              <Badge tone={task.priority === 'HIGH' ? 'terracotta' : 'peach'}>
                                {task.priority}
                              </Badge>
                              <Badge tone="sage">{task.estimatedMinutes} min</Badge>
                              {task.aiGenerated && <Badge tone="lavender">AI Plan</Badge>}
                            </div>
                          </div>
                        </button>

                        <button
                          type="button"
                          className="cp-icon-btn"
                          style={{ width: 38, height: 38, flexShrink: 0 }}
                          onClick={() => handleDeleteTask(task)}
                          disabled={deletingId === task.id}
                          aria-label={`Delete task ${task.title}`}
                          title="Delete task"
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </Card>
            </div>

            {/* Bottom Grid: Weekly Consistency + Skill Gaps & Career Goals */}
            <div className="cp-mod__grid-2">
              <Card variant="elevated">
                <h2 style={{ fontSize: '1.08rem', marginBottom: '0.3rem' }}>7-Day Preparation Consistency</h2>
                <p style={{ fontSize: '0.84rem', marginBottom: '0.9rem' }}>
                  Completed vs. pending daily planner items.
                </p>
                <Suspense fallback={<Skeleton width="100%" height="220px" />}>
                  <RoadmapWeeklyChart data={weeklySeries} />
                </Suspense>
              </Card>

              <Card variant="elevated">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.75rem' }}>
                  <h2 style={{ fontSize: '1.08rem' }}>Target Roles &amp; Priority Skill Gaps</h2>
                  <Link to="/app/skills" style={{ fontSize: '0.84rem', fontWeight: 700, color: 'var(--cp-terracotta)' }}>
                    Open Skills -&gt;
                  </Link>
                </div>

                {profile?.targetRoles?.length > 0 && (
                  <div style={{ marginBottom: '0.85rem' }}>
                    <div style={{ fontSize: '0.82rem', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '0.35rem' }}>
                      Target Roles
                    </div>
                    <div className="cp-mod__chips">
                      {profile.targetRoles.map((role) => (
                        <Badge key={role} tone="peach">
                          {role}
                        </Badge>
                      ))}
                    </div>
                  </div>
                )}

                {profile?.careerGoals && (
                  <div className="cp-mod__subpanel" style={{ marginBottom: '0.85rem', fontSize: '0.86rem' }}>
                    <strong>Career Goal:</strong> {profile.careerGoals}
                  </div>
                )}

                {skillGaps.length > 0 ? (
                  <div className="cp-mod__list">
                    {skillGaps.slice(0, 4).map((skill) => (
                      <div key={skill.id} className="cp-mod__task-row">
                        <div>
                          <div style={{ fontWeight: 700, fontSize: '0.89rem' }}>{skill.name}</div>
                          <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                            {skill.aiRoadmap ? 'AI roadmap saved' : 'No roadmap generated yet'}
                          </div>
                        </div>
                        <Badge tone="lavender">
                          Lvl {skill.currentLevel} -&gt; {skill.targetLevel}
                        </Badge>
                      </div>
                    ))}
                  </div>
                ) : (
                  <p style={{ fontSize: '0.86rem' }}>
                    All tracked skills meet targets, or add new target skills in Skill Development.
                  </p>
                )}
              </Card>
            </div>
          </>
        )}
      </div>
    </PageTransition>
  );
}
