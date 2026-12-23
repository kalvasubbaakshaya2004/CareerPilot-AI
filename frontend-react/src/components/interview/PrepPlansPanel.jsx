import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  CalendarPlus,
  CheckCircle2,
  Circle,
  Plus,
  RefreshCw,
  Trash2,
} from 'lucide-react';
import { Button } from '../ui/Button';
import { Badge, Card, Skeleton } from '../ui/Card';
import { EmptyState } from '../ui/EmptyState';
import { Input } from '../ui/Input';
import { useToast } from '../../context/ToastContext';
import { apiClient } from '../../services/apiClient';

const TASK_CATEGORIES = [
  'TECHNICAL_CONCEPTS',
  'CODING_DSA',
  'SQL_PRACTICE',
  'MCQ_DRILL',
  'RESUME_PROJECT',
  'HR_PREP',
  'MOCK_INTERVIEW',
  'WEAK_TOPIC_REVISION',
  'FINAL_CHECKLIST',
];

function defaultInterviewDate() {
  const d = new Date();
  d.setDate(d.getDate() + 7);
  return d.toISOString().slice(0, 10);
}

export function PrepPlansPanel({ catalog, resumes, prefillJobContext }) {
  const toast = useToast();
  const [plans, setPlans] = useState([]);
  const [selectedPlanId, setSelectedPlanId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Generator Form
  const [resumeId, setResumeId] = useState('');
  const [targetRole, setTargetRole] = useState('');
  const [roleTrack, setRoleTrack] = useState('SOFTWARE_ENGINEERING');
  const [company, setCompany] = useState('');
  const [companyCategory, setCompanyCategory] = useState('GENERAL');
  const [interviewDate, setInterviewDate] = useState(defaultInterviewDate());
  const [dailyMinutes, setDailyMinutes] = useState(90);
  const [jobDescription, setJobDescription] = useState('');
  const [creating, setCreating] = useState(false);
  const [formError, setFormError] = useState('');

  // Actions
  const [regenerating, setRegenerating] = useState(false);
  const [syncing, setSyncing] = useState(false);
  const [togglingId, setTogglingId] = useState(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deleting, setDeleting] = useState(false);

  // Manual Task Addition
  const [newTaskTitle, setNewTaskTitle] = useState('');
  const [newTaskDate, setNewTaskDate] = useState(new Date().toISOString().slice(0, 10));
  const [newTaskMinutes, setNewTaskMinutes] = useState(30);
  const [newTaskCategory, setNewTaskCategory] = useState('WEAK_TOPIC_REVISION');
  const [addingTask, setAddingTask] = useState(false);

  useEffect(() => {
    if (!prefillJobContext) return;
    if (prefillJobContext.title) setTargetRole(prefillJobContext.title);
    if (prefillJobContext.company) setCompany(prefillJobContext.company);
    if (prefillJobContext.suggestedRoleTrack) setRoleTrack(prefillJobContext.suggestedRoleTrack);
    if (prefillJobContext.suggestedCompanyCategory) setCompanyCategory(prefillJobContext.suggestedCompanyCategory);
    if (prefillJobContext.resumeId) setResumeId(String(prefillJobContext.resumeId));
    if (prefillJobContext.description !== undefined) setJobDescription(prefillJobContext.description || '');
  }, [prefillJobContext]);

  const loadPlans = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await apiClient.listPrepPlans();
      const safe = Array.isArray(list) ? list : [];
      setPlans(safe);
      setSelectedPlanId((prev) => (prev && safe.some((p) => p.id === prev) ? prev : safe[0]?.id ?? null));
    } catch (err) {
      setError(err?.message || 'Unable to load preparation plans.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadPlans();
  }, [loadPlans]);

  const selectedPlan = plans.find((p) => p.id === selectedPlanId) || null;

  const replacePlan = (updated) => {
    setPlans((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
  };

  const handleCreatePlan = async (e) => {
    e.preventDefault();
    if (creating) return;
    setFormError('');
    if (!targetRole.trim()) {
      setFormError('Target role is required.');
      return;
    }
    setCreating(true);
    try {
      const reqId = `plan-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
      const created = await apiClient.createPrepPlan({
        resumeId: resumeId ? Number(resumeId) : null,
        jobApplicationId: prefillJobContext?.jobApplicationId || null,
        jobListingId: prefillJobContext?.jobListingId || null,
        targetRole: targetRole.trim(),
        roleTrack,
        company: company.trim() || null,
        companyCategory,
        interviewDate,
        dailyMinutes: Number(dailyMinutes),
        jobDescription: jobDescription.trim() || null,
        jdIsPartial: Boolean(prefillJobContext?.jdIsPartial && jobDescription.trim() === (prefillJobContext.description || '').trim()),
        sourceAttribution: prefillJobContext?.sourceAttribution || null,
        clientRequestId: reqId,
      });
      setPlans((prev) => [created, ...prev]);
      setSelectedPlanId(created.id);
      toast.success('Preparation plan ready', `Scheduled ${created.totalTasks} task(s) until ${created.interviewDate}.`);
    } catch (err) {
      const msg = err?.message || 'Could not generate preparation plan.';
      setFormError(msg);
      toast.error('Plan creation failed', msg);
    } finally {
      setCreating(false);
    }
  };

  const handleRegenerate = async () => {
    if (!selectedPlan || regenerating) return;
    setRegenerating(true);
    try {
      const updated = await apiClient.regeneratePrepPlan(selectedPlan.id);
      replacePlan(updated);
      toast.success('Unfinished tasks regenerated', 'All completed tasks were preserved.');
    } catch (err) {
      toast.error('Regeneration failed', err?.message || 'Could not regenerate unfinished tasks.');
    } finally {
      setRegenerating(false);
    }
  };

  const handleSyncToPlanner = async () => {
    if (!selectedPlan || syncing) return;
    setSyncing(true);
    try {
      const res = await apiClient.syncPrepPlanToPlanner(selectedPlan.id);
      const fresh = await apiClient.getPrepPlan(selectedPlan.id);
      replacePlan(fresh);
      toast.success('Career Roadmap synced', res.message);
    } catch (err) {
      toast.error('Sync failed', err?.message || 'Could not sync tasks to Career Roadmap.');
    } finally {
      setSyncing(false);
    }
  };

  const handleToggleTask = async (taskId) => {
    if (!selectedPlan || togglingId === taskId) return;
    setTogglingId(taskId);
    try {
      await apiClient.togglePrepPlanTask(selectedPlan.id, taskId);
      const fresh = await apiClient.getPrepPlan(selectedPlan.id);
      replacePlan(fresh);
    } catch (err) {
      toast.error('Update failed', err?.message || 'Could not toggle task.');
    } finally {
      setTogglingId(null);
    }
  };

  const handleAddTask = async (e) => {
    e.preventDefault();
    if (!selectedPlan || !newTaskTitle.trim() || addingTask) return;
    setAddingTask(true);
    try {
      await apiClient.addPrepPlanTask(selectedPlan.id, {
        scheduledDate: newTaskDate,
        title: newTaskTitle.trim(),
        taskCategory: newTaskCategory,
        estimatedMinutes: Number(newTaskMinutes),
        priority: 'MEDIUM',
      });
      setNewTaskTitle('');
      const fresh = await apiClient.getPrepPlan(selectedPlan.id);
      replacePlan(fresh);
      toast.success('Task added', 'Preparation task added to plan.');
    } catch (err) {
      toast.error('Add failed', err?.message || 'Could not add task.');
    } finally {
      setAddingTask(false);
    }
  };

  const handleDeleteTask = async (taskId) => {
    if (!selectedPlan) return;
    try {
      await apiClient.deletePrepPlanTask(selectedPlan.id, taskId);
      const fresh = await apiClient.getPrepPlan(selectedPlan.id);
      replacePlan(fresh);
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete task.');
    }
  };

  const handleDeletePlan = async (plan) => {
    setDeleting(true);
    try {
      await apiClient.deletePrepPlan(plan.id);
      setConfirmDeleteId(null);
      setPlans((prev) => {
        const next = prev.filter((p) => p.id !== plan.id);
        if (selectedPlanId === plan.id) setSelectedPlanId(next[0]?.id ?? null);
        return next;
      });
      toast.info('Plan deleted', `${plan.title} removed. Synced roadmap tasks remain safe.`);
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete preparation plan.');
    } finally {
      setDeleting(false);
    }
  };

  const groupedTasks = (selectedPlan?.tasks || []).reduce((acc, task) => {
    const key = `Day ${task.dayNumber} · ${task.scheduledDate}`;
    if (!acc[key]) acc[key] = [];
    acc[key].push(task);
    return acc;
  }, {});

  return (
    <div className="cp-mod__split">
      {/* Left: Create Plan + Saved Plans */}
      <div className="cp-mod__stack">
        <Card variant="elevated">
          <h2 style={{ fontSize: '1.08rem', marginBottom: '0.7rem' }}>Create Preparation Plan</h2>
          <form onSubmit={handleCreatePlan} style={{ display: 'flex', flexDirection: 'column', gap: '0.78rem' }}>
            <div className="cp-field">
              <label htmlFor="pp-resume" className="cp-field__label">Ground with Resume (optional)</label>
              <select id="pp-resume" className="cp-mod__select" value={resumeId} onChange={(e) => setResumeId(e.target.value)}>
                <option value="">No resume selected</option>
                {resumes.map((r) => (
                  <option key={r.id} value={r.id}>{r.title || r.fileName || `Resume #${r.id}`}</option>
                ))}
              </select>
            </div>
            <Input
              label="Target Role *"
              value={targetRole}
              onChange={(e) => setTargetRole(e.target.value)}
              error={formError}
              placeholder="e.g. Junior Java Backend Developer"
            />
            <div className="cp-mod__form-grid">
              <div className="cp-field">
                <label htmlFor="pp-track" className="cp-field__label">Role Track</label>
                <select id="pp-track" className="cp-mod__select" value={roleTrack} onChange={(e) => setRoleTrack(e.target.value)}>
                  {catalog.roleTracks.map((t) => (
                    <option key={t.code} value={t.code}>{t.label}</option>
                  ))}
                </select>
              </div>
              <Input label="Company (optional)" value={company} onChange={(e) => setCompany(e.target.value)} placeholder="e.g. Infosys, Zoho" />
            </div>
            <div className="cp-mod__form-grid">
              <div className="cp-field">
                <label htmlFor="pp-date" className="cp-field__label">Interview Date *</label>
                <input id="pp-date" type="date" className="cp-mod__select" value={interviewDate} onChange={(e) => setInterviewDate(e.target.value)} required />
              </div>
              <div className="cp-field">
                <label htmlFor="pp-mins" className="cp-field__label">Minutes / Day</label>
                <input id="pp-mins" type="number" min={20} max={480} className="cp-mod__select" value={dailyMinutes} onChange={(e) => setDailyMinutes(e.target.value)} />
              </div>
            </div>
            <div className="cp-field">
              <label htmlFor="pp-jd" className="cp-field__label">
                Job Description {prefillJobContext?.jdIsPartial ? '(partial snippet — paste full JD if available)' : '(optional)'}
              </label>
              <textarea id="pp-jd" className="cp-mod__textarea" style={{ minHeight: 72 }} value={jobDescription} onChange={(e) => setJobDescription(e.target.value)} placeholder="Paste JD or key requirements..." />
            </div>
            <p className="cp-iv__micro-note">
              Respects your interview date and daily minute budget. Automatically prioritizes weak topics from your real interview analytics.
            </p>
            <Button type="submit" variant="primary" loading={creating} disabled={creating}>
              <Plus size={15} />
              Generate Preparation Plan
            </Button>
          </form>
        </Card>

        <Card variant="elevated">
          <h3 style={{ fontSize: '1.02rem', marginBottom: '0.6rem' }}>Saved Plans ({plans.length})</h3>
          {loading ? (
            <Skeleton width="100%" height="90px" />
          ) : error ? (
            <div role="alert" style={{ fontSize: '0.85rem', color: 'var(--cp-terracotta)' }}>
              <AlertCircle size={14} style={{ verticalAlign: 'middle', marginRight: 4 }} />
              {error}
            </div>
          ) : plans.length === 0 ? (
            <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>No preparation plans created yet.</p>
          ) : (
            <div className="cp-mod__list">
              {plans.map((plan) => (
                <button
                  key={plan.id}
                  type="button"
                  className={`cp-mod__item-btn ${plan.id === selectedPlanId ? 'cp-mod__item-btn--active' : ''}`}
                  onClick={() => setSelectedPlanId(plan.id)}
                >
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontWeight: 700, fontSize: '0.88rem' }}>{plan.title}</div>
                    <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                      Due {plan.interviewDate} · {plan.dailyMinutes} min/day
                    </div>
                  </div>
                  <Badge tone={plan.completionPercent === 100 ? 'sage' : 'peach'}>
                    {plan.completedTasks}/{plan.totalTasks}
                  </Badge>
                </button>
              ))}
            </div>
          )}
        </Card>
      </div>

      {/* Right: Plan Schedule & Tasks */}
      <div className="cp-mod__stack">
        {selectedPlan ? (
          <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.75rem', alignItems: 'flex-start' }}>
              <div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.4rem' }}>
                  <Badge tone="lavender">{selectedPlan.roleTrack}</Badge>
                  <Badge tone="peach">{selectedPlan.dailyMinutes} min/day</Badge>
                  <Badge tone="sage">Synced: {selectedPlan.syncedTasksCount}/{selectedPlan.totalTasks}</Badge>
                  {selectedPlan.jdIsPartial && <Badge tone="terracotta">Partial JD Snippet</Badge>}
                </div>
                <h2 style={{ fontSize: '1.25rem', marginTop: '0.4rem' }}>{selectedPlan.title}</h2>
                <div className="cp-iv__meta-row">
                  <span>Interview: {selectedPlan.interviewDate}</span>
                  {selectedPlan.generationProvider && (
                    <span>· {selectedPlan.generationProvider}{selectedPlan.generationModel ? ` · ${selectedPlan.generationModel}` : ''}</span>
                  )}
                  {selectedPlan.sourceAttribution && <span>· Source: {selectedPlan.sourceAttribution}</span>}
                </div>
              </div>
              <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                <Button variant="primary" size="sm" loading={syncing} onClick={handleSyncToPlanner}>
                  <CalendarPlus size={14} />
                  Sync to Career Roadmap
                </Button>
                <Button variant="secondary" size="sm" loading={regenerating} onClick={handleRegenerate}>
                  <RefreshCw size={14} />
                  Regenerate Unfinished
                </Button>
                {confirmDeleteId === selectedPlan.id ? (
                  <>
                    <Button variant="ghost" size="sm" onClick={() => setConfirmDeleteId(null)}>Cancel</Button>
                    <Button variant="primary" size="sm" loading={deleting} onClick={() => handleDeletePlan(selectedPlan)}>Confirm Delete</Button>
                  </>
                ) : (
                  <Button variant="ghost" size="sm" onClick={() => setConfirmDeleteId(selectedPlan.id)} aria-label="Delete preparation plan">
                    <Trash2 size={14} />
                  </Button>
                )}
              </div>
            </div>

            <div className="cp-iv__progress-wrap">
              <div className="cp-iv__progress-top">
                <strong style={{ fontSize: '0.88rem' }}>
                  Progress: {selectedPlan.completedTasks}/{selectedPlan.totalTasks} tasks ({selectedPlan.completionPercent}%)
                </strong>
                <span className="cp-iv__kpi-sub">{selectedPlan.totalMinutesPlanned} total minutes planned</span>
              </div>
              <div className="cp-iv__progress-track" role="progressbar" aria-valuenow={selectedPlan.completionPercent} aria-valuemin={0} aria-valuemax={100}>
                <div
                  className={`cp-iv__progress-fill ${selectedPlan.completionPercent === 100 ? 'cp-iv__progress-fill--complete' : ''}`}
                  style={{ width: `${selectedPlan.completionPercent}%` }}
                />
              </div>
            </div>

            {selectedPlan.weakTopicsSnapshot?.length > 0 && (
              <div className="cp-iv__chip-row">
                <span style={{ fontSize: '0.78rem', fontWeight: 700 }}>Weak topics included:</span>
                {selectedPlan.weakTopicsSnapshot.map((wt) => (
                  <Badge key={wt} tone="terracotta">{wt}</Badge>
                ))}
              </div>
            )}

            {/* Day-by-Day Tasks */}
            {Object.entries(groupedTasks).map(([dayLabel, tasks]) => {
              const dayMins = tasks.reduce((s, t) => s + t.estimatedMinutes, 0);
              return (
                <div key={dayLabel} className="cp-mod__subpanel">
                  <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '0.5rem', flexWrap: 'wrap', gap: '0.4rem' }}>
                    <strong style={{ fontSize: '0.9rem' }}>{dayLabel}</strong>
                    <Badge tone={dayMins <= selectedPlan.dailyMinutes ? 'sage' : 'terracotta'}>
                      {dayMins} / {selectedPlan.dailyMinutes} min
                    </Badge>
                  </div>
                  <div className="cp-mod__list">
                    {tasks.map((t) => (
                      <div key={t.id} className="cp-mod__task-row">
                        <div style={{ display: 'flex', gap: '0.55rem', alignItems: 'flex-start', flex: 1, minWidth: 0 }}>
                          <button
                            type="button"
                            className="cp-icon-btn"
                            style={{ width: 36, height: 36, flexShrink: 0 }}
                            disabled={togglingId === t.id}
                            onClick={() => handleToggleTask(t.id)}
                            aria-label={t.completed ? `Mark ${t.title} incomplete` : `Mark ${t.title} complete`}
                          >
                            {t.completed ? <CheckCircle2 size={15} color="var(--status-success-text)" /> : <Circle size={15} />}
                          </button>
                          <div style={{ minWidth: 0 }}>
                            <div className={t.completed ? 'cp-mod__task-title--done' : ''} style={{ fontWeight: 700, fontSize: '0.88rem' }}>
                              {t.title}
                            </div>
                            {t.description && (
                              <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '0.18rem' }}>
                                {t.description}
                              </p>
                            )}
                            <div className="cp-iv__chip-row" style={{ marginTop: '0.3rem' }}>
                              <span className="cp-iv__mini-chip">{t.taskCategory}</span>
                              <span className="cp-iv__mini-chip">{t.estimatedMinutes} min</span>
                              <span className="cp-iv__mini-chip">{t.priority}</span>
                              {t.syncedToPlanner && <Badge tone="sage">Synced</Badge>}
                            </div>
                          </div>
                        </div>
                        <Button variant="ghost" size="sm" onClick={() => handleDeleteTask(t.id)} aria-label={`Delete task ${t.title}`}>
                          <Trash2 size={13} />
                        </Button>
                      </div>
                    ))}
                  </div>
                </div>
              );
            })}

            {/* Add Manual Task */}
            <form onSubmit={handleAddTask} className="cp-mod__subpanel" style={{ display: 'flex', flexDirection: 'column', gap: '0.6rem' }}>
              <strong style={{ fontSize: '0.88rem' }}>Add Custom Preparation Task</strong>
              <div className="cp-mod__form-grid">
                <Input label="Task Title" value={newTaskTitle} onChange={(e) => setNewTaskTitle(e.target.value)} placeholder="e.g. Revise SQL joins notes" />
                <div className="cp-field">
                  <label htmlFor="pp-new-cat" className="cp-field__label">Category</label>
                  <select id="pp-new-cat" className="cp-mod__select" value={newTaskCategory} onChange={(e) => setNewTaskCategory(e.target.value)}>
                    {TASK_CATEGORIES.map((c) => (
                      <option key={c} value={c}>{c}</option>
                    ))}
                  </select>
                </div>
              </div>
              <div className="cp-mod__form-grid">
                <input type="date" className="cp-mod__select" value={newTaskDate} onChange={(e) => setNewTaskDate(e.target.value)} aria-label="Task scheduled date" />
                <input type="number" min={10} max={480} className="cp-mod__select" value={newTaskMinutes} onChange={(e) => setNewTaskMinutes(e.target.value)} aria-label="Task estimated minutes" />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <Button type="submit" variant="secondary" size="sm" loading={addingTask} disabled={!newTaskTitle.trim()}>
                  <Plus size={14} />
                  Add Task
                </Button>
              </div>
            </form>

            {/* Final Checklist */}
            {selectedPlan.finalChecklist?.length > 0 && (
              <div className="cp-mod__subpanel">
                <strong style={{ fontSize: '0.88rem' }}>Final Interview Checklist</strong>
                <ul className="cp-iv__feedback-list">
                  {selectedPlan.finalChecklist.map((item, idx) => (
                    <li key={idx}>{item}</li>
                  ))}
                </ul>
              </div>
            )}
          </Card>
        ) : (
          <EmptyState
            icon={<CalendarPlus size={36} color="var(--cp-terracotta)" />}
            title="No preparation plan selected"
            description="Enter your target role, interview date, and daily minutes on the left to build a day-by-day preparation plan grounded in your resume and weak interview topics."
          />
        )}
      </div>
    </div>
  );
}
