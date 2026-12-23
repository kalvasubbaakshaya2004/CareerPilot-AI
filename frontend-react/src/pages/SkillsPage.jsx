import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  BookOpen,
  Clock,
  Pencil,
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
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import { formatLocalIsoDate } from '../utils/dashboardMetrics';
import './ModulePages.css';

const SkillsLevelChart = lazy(() =>
  import('../components/charts/SkillsLevelChart').then((m) => ({ default: m.SkillsLevelChart }))
);

export const SKILL_CATEGORIES = [
  { value: 'LANGUAGE', label: 'Language' },
  { value: 'FRAMEWORK', label: 'Framework' },
  { value: 'DATABASE', label: 'Database' },
  { value: 'CLOUD_DEVOPS', label: 'Cloud & DevOps' },
  { value: 'SYSTEM_DESIGN', label: 'System Design' },
  { value: 'SOFT_SKILL', label: 'Soft Skill' },
  { value: 'OTHER', label: 'Other' },
];

export const SKILL_STATUSES = [
  { value: 'NOT_STARTED', label: 'Not Started', tone: 'peach' },
  { value: 'LEARNING', label: 'Learning', tone: 'terracotta' },
  { value: 'PRACTICING', label: 'Practicing', tone: 'lavender' },
  { value: 'PROFICIENT', label: 'Proficient', tone: 'sage' },
];

function getTierLabel(level) {
  const num = Number(level || 1);
  if (num >= 5) return 'Advanced';
  if (num >= 3) return 'Intermediate';
  return 'Beginner';
}

const EMPTY_SKILL_FORM = {
  name: '',
  category: 'FRAMEWORK',
  currentLevel: '2',
  targetLevel: '4',
  status: 'LEARNING',
  targetHours: '20',
  resources: '',
};

export function SkillsPage() {
  const toast = useToast();

  const [skills, setSkills] = useState([]);
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [selectedSkillId, setSelectedSkillId] = useState(null);
  const [logs, setLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [logsLoading, setLogsLoading] = useState(false);
  const [error, setError] = useState('');

  // Create / Edit Skill state
  const [showSkillForm, setShowSkillForm] = useState(false);
  const [editingSkillId, setEditingSkillId] = useState(null);
  const [skillForm, setSkillForm] = useState(EMPTY_SKILL_FORM);
  const [skillFormError, setSkillFormError] = useState('');
  const [savingSkill, setSavingSkill] = useState(false);

  // Study Log form
  const [hoursSpent, setHoursSpent] = useState('1.5');
  const [logTopic, setLogTopic] = useState('');
  const [logDate, setLogDate] = useState(() => formatLocalIsoDate());
  const [logNotes, setLogNotes] = useState('');
  const [logError, setLogError] = useState('');
  const [savingLog, setSavingLog] = useState(false);

  // Roadmap & Delete state
  const [generatingRoadmap, setGeneratingRoadmap] = useState(false);
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const loadSkills = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await apiClient.listSkills(categoryFilter);
      const list = Array.isArray(data) ? data : [];
      setSkills(list);
      setSelectedSkillId((prev) =>
        prev && list.some((s) => s.id === prev) ? prev : list[0]?.id ?? null
      );
    } catch (err) {
      setError(err?.message || 'Unable to load your skills right now.');
    } finally {
      setLoading(false);
    }
  }, [categoryFilter]);

  useEffect(() => {
    loadSkills();
  }, [loadSkills]);

  useEffect(() => {
    if (!selectedSkillId) {
      setLogs([]);
      return;
    }
    let active = true;
    setLogsLoading(true);
    apiClient
      .listSkillLogs(selectedSkillId)
      .then((res) => {
        if (active) setLogs(Array.isArray(res) ? res : []);
      })
      .catch(() => {
        if (active) setLogs([]);
      })
      .finally(() => {
        if (active) setLogsLoading(false);
      });
    return () => {
      active = false;
    };
  }, [selectedSkillId]);

  const selectedSkill = useMemo(
    () => skills.find((s) => s.id === selectedSkillId) || null,
    [skills, selectedSkillId]
  );

  const skillStats = useMemo(() => {
    const total = skills.length;
    const proficient = skills.filter((s) => s.status === 'PROFICIENT').length;
    const totalHours = skills.reduce((sum, s) => sum + Number(s.hoursLogged || 0), 0);
    const targetHours = skills.reduce((sum, s) => sum + Number(s.targetHours || 0), 0);
    return {
      total,
      proficient,
      totalHours: Math.round(totalHours * 10) / 10,
      targetHours: Math.round(targetHours * 10) / 10,
    };
  }, [skills]);

  const chartData = useMemo(
    () =>
      skills.slice(0, 8).map((s) => ({
        name: s.name,
        current: Number(s.currentLevel || 1),
        target: Number(s.targetLevel || 5),
      })),
    [skills]
  );

  const openCreateSkill = () => {
    setEditingSkillId(null);
    setSkillForm(EMPTY_SKILL_FORM);
    setSkillFormError('');
    setShowSkillForm(true);
  };

  const openEditSkill = (skill) => {
    setEditingSkillId(skill.id);
    setSkillForm({
      name: skill.name || '',
      category: skill.category || 'OTHER',
      currentLevel: String(skill.currentLevel || 1),
      targetLevel: String(skill.targetLevel || 5),
      status: skill.status || 'LEARNING',
      targetHours: String(skill.targetHours || 20),
      resources: skill.resources || '',
    });
    setSkillFormError('');
    setShowSkillForm(true);
  };

  const handleSaveSkill = async (e) => {
    e.preventDefault();
    setSkillFormError('');
    if (!skillForm.name.trim()) {
      setSkillFormError('Skill name is required.');
      return;
    }
    const current = Number(skillForm.currentLevel);
    const target = Number(skillForm.targetLevel);
    const targetHoursNum = Number(skillForm.targetHours);
    if (Number.isNaN(targetHoursNum) || targetHoursNum < 0.5) {
      setSkillFormError('Target hours must be at least 0.5.');
      return;
    }

    setSavingSkill(true);
    const payload = {
      name: skillForm.name.trim(),
      category: skillForm.category,
      currentLevel: current,
      targetLevel: Math.max(current, target),
      status: skillForm.status,
      targetHours: targetHoursNum,
      resources: skillForm.resources.trim() || null,
    };

    try {
      let saved;
      if (editingSkillId) {
        saved = await apiClient.updateSkill(editingSkillId, payload);
        toast.success('Skill updated', saved.name);
      } else {
        saved = await apiClient.createSkill(payload);
        toast.success('Skill added', saved.name);
      }
      setShowSkillForm(false);
      await loadSkills();
      setSelectedSkillId(saved.id);
    } catch (err) {
      const msg = err?.message || 'Could not save skill.';
      setSkillFormError(msg);
      toast.error('Save failed', msg);
    } finally {
      setSavingSkill(false);
    }
  };

  const handleAddLog = async (e) => {
    e.preventDefault();
    if (!selectedSkill) return;
    setLogError('');
    const hrs = Number(hoursSpent);
    if (Number.isNaN(hrs) || hrs < 0.1 || hrs > 24) {
      setLogError('Hours spent must be between 0.1 and 24.');
      return;
    }
    if (!logTopic.trim()) {
      setLogError('Study topic is required.');
      return;
    }

    setSavingLog(true);
    try {
      await apiClient.addSkillLog(selectedSkill.id, {
        hoursSpent: hrs,
        topic: logTopic.trim(),
        loggedDate: logDate || null,
        notes: logNotes.trim() || null,
      });
      setLogTopic('');
      setLogNotes('');
      toast.success('Study hours logged', `+${hrs}h recorded for ${selectedSkill.name}.`);
      const [updatedLogs] = await Promise.all([
        apiClient.listSkillLogs(selectedSkill.id),
        loadSkills(),
      ]);
      setLogs(Array.isArray(updatedLogs) ? updatedLogs : []);
    } catch (err) {
      const msg = err?.message || 'Could not log study session.';
      setLogError(msg);
      toast.error('Log failed', msg);
    } finally {
      setSavingLog(false);
    }
  };

  const handleGenerateRoadmap = async () => {
    if (!selectedSkill) return;
    setGeneratingRoadmap(true);
    try {
      const updated = await apiClient.generateSkillRoadmap(selectedSkill.id);
      setSkills((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
      toast.success('AI Roadmap generated', `Learning milestones updated for ${updated.name}.`);
    } catch (err) {
      toast.error('Roadmap failed', err?.message || 'Could not generate roadmap right now.');
    } finally {
      setGeneratingRoadmap(false);
    }
  };

  const handleDeleteSkill = async (skill) => {
    setDeletingId(skill.id);
    try {
      await apiClient.deleteSkill(skill.id);
      setConfirmDeleteId(null);
      toast.info('Skill removed', `${skill.name} deleted.`);
      await loadSkills();
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete skill.');
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <PageTransition>
      <div className="cp-mod">
        <Card variant="sage">
          <div className="cp-mod__hero">
            <div>
              <Badge tone="sage">Skill Development</Badge>
              <h1 className="cp-mod__title">Skill Tracker &amp; Learning Logs</h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '62ch' }}>
                Track Beginner, Intermediate, and Advanced proficiency targets, log daily study sessions, and generate AI skill roadmaps.
              </p>
            </div>
            <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
              <Button variant="secondary" size="sm" onClick={loadSkills} disabled={loading}>
                <RefreshCw size={15} />
                Refresh
              </Button>
              <Button variant="primary" onClick={openCreateSkill}>
                <Plus size={16} />
                Add Skill
              </Button>
            </div>
          </div>
        </Card>

        <section className="cp-mod__kpis" aria-label="Skill statistics">
          <Card className="cp-mod__kpi">
            <span className="cp-mod__kpi-label">Tracked Skills</span>
            <span className="cp-mod__kpi-val">{skillStats.total}</span>
          </Card>
          <Card className="cp-mod__kpi">
            <span className="cp-mod__kpi-label">Proficient</span>
            <span className="cp-mod__kpi-val">{skillStats.proficient}</span>
          </Card>
          <Card className="cp-mod__kpi">
            <span className="cp-mod__kpi-label">Hours Logged</span>
            <span className="cp-mod__kpi-val">{skillStats.totalHours}h</span>
          </Card>
          <Card className="cp-mod__kpi">
            <span className="cp-mod__kpi-label">Target Hours</span>
            <span className="cp-mod__kpi-val">{skillStats.targetHours}h</span>
          </Card>
        </section>

        {showSkillForm && (
          <Card variant="elevated">
            <h2 style={{ fontSize: '1.1rem', marginBottom: '0.8rem' }}>
              {editingSkillId ? 'Edit Skill' : 'Add Target Skill'}
            </h2>
            <form onSubmit={handleSaveSkill} style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
              <div className="cp-mod__form-grid">
                <Input
                  label="Skill Name *"
                  value={skillForm.name}
                  onChange={(e) => setSkillForm((f) => ({ ...f, name: e.target.value }))}
                  error={skillFormError}
                  placeholder="e.g. Spring Boot"
                />
                <div className="cp-field">
                  <label htmlFor="skill-category-input" className="cp-field__label">
                    Category
                  </label>
                  <select
                    id="skill-category-input"
                    className="cp-mod__select"
                    value={skillForm.category}
                    onChange={(e) => setSkillForm((f) => ({ ...f, category: e.target.value }))}
                  >
                    {SKILL_CATEGORIES.map((c) => (
                      <option key={c.value} value={c.value}>
                        {c.label}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="cp-field">
                  <label htmlFor="skill-current-level" className="cp-field__label">
                    Current Level (1-5)
                  </label>
                  <select
                    id="skill-current-level"
                    className="cp-mod__select"
                    value={skillForm.currentLevel}
                    onChange={(e) => setSkillForm((f) => ({ ...f, currentLevel: e.target.value }))}
                  >
                    <option value="1">1 — Beginner (Foundations)</option>
                    <option value="2">2 — Beginner (Hands-on)</option>
                    <option value="3">3 — Intermediate</option>
                    <option value="4">4 — Intermediate / Strong</option>
                    <option value="5">5 — Advanced</option>
                  </select>
                </div>
                <div className="cp-field">
                  <label htmlFor="skill-target-level" className="cp-field__label">
                    Target Level (1-5)
                  </label>
                  <select
                    id="skill-target-level"
                    className="cp-mod__select"
                    value={skillForm.targetLevel}
                    onChange={(e) => setSkillForm((f) => ({ ...f, targetLevel: e.target.value }))}
                  >
                    {[1, 2, 3, 4, 5].map((lvl) => (
                      <option key={lvl} value={String(lvl)}>
                        Level {lvl} ({getTierLabel(lvl)})
                      </option>
                    ))}
                  </select>
                </div>
                <div className="cp-field">
                  <label htmlFor="skill-status-input" className="cp-field__label">
                    Status
                  </label>
                  <select
                    id="skill-status-input"
                    className="cp-mod__select"
                    value={skillForm.status}
                    onChange={(e) => setSkillForm((f) => ({ ...f, status: e.target.value }))}
                  >
                    {SKILL_STATUSES.map((st) => (
                      <option key={st.value} value={st.value}>
                        {st.label}
                      </option>
                    ))}
                  </select>
                </div>
                <Input
                  label="Target Study Hours"
                  type="number"
                  step="0.5"
                  min="0.5"
                  value={skillForm.targetHours}
                  onChange={(e) => setSkillForm((f) => ({ ...f, targetHours: e.target.value }))}
                />
              </div>
              <Input
                label="Study Resources / Notes (optional)"
                value={skillForm.resources}
                onChange={(e) => setSkillForm((f) => ({ ...f, resources: e.target.value }))}
                placeholder="Official docs, playlist, or practice repo links..."
              />
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.6rem' }}>
                <Button type="button" variant="secondary" onClick={() => setShowSkillForm(false)}>
                  Cancel
                </Button>
                <Button type="submit" variant="primary" loading={savingSkill}>
                  {editingSkillId ? 'Save Changes' : 'Create Skill'}
                </Button>
              </div>
            </form>
          </Card>
        )}

        {loading ? (
          <Card>
            <Skeleton width="45%" height="1.3rem" />
            <div style={{ marginTop: 12 }}>
              <Skeleton width="100%" height="220px" />
            </div>
          </Card>
        ) : error ? (
          <Card variant="elevated" role="alert">
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
              <AlertCircle size={20} color="var(--cp-terracotta)" aria-hidden="true" />
              <h2>Could not load skills</h2>
            </div>
            <p style={{ marginBottom: '0.9rem' }}>{error}</p>
            <Button variant="primary" onClick={loadSkills}>
              <RefreshCw size={15} />
              Retry
            </Button>
          </Card>
        ) : skills.length === 0 ? (
          <EmptyState
            icon={<BookOpen size={36} color="var(--cp-terracotta)" />}
            title="No skills tracked yet"
            description="Add technical or soft skills to monitor level progression, log study hours, and generate AI learning milestones."
            actionLabel="Add Your First Skill"
            onAction={openCreateSkill}
          />
        ) : (
          <>
            <div className="cp-mod__split">
              {/* Left: Filter + Skill List */}
              <Card variant="elevated">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.8rem' }}>
                  <h2 style={{ fontSize: '1.05rem' }}>Skill Matrix</h2>
                  <select
                    aria-label="Filter skills by category"
                    className="cp-mod__select"
                    style={{ width: 'auto', minWidth: 160, flex: '0 1 auto' }}
                    value={categoryFilter}
                    onChange={(e) => setCategoryFilter(e.target.value)}
                  >
                    <option value="ALL">All Categories</option>
                    {SKILL_CATEGORIES.map((c) => (
                      <option key={c.value} value={c.value}>
                        {c.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="cp-mod__list">
                  {skills.map((skill) => {
                    const statusMeta =
                      SKILL_STATUSES.find((s) => s.value === skill.status) || SKILL_STATUSES[1];
                    return (
                      <button
                        key={skill.id}
                        type="button"
                        className={`cp-mod__item-btn ${
                          skill.id === selectedSkillId ? 'cp-mod__item-btn--active' : ''
                        }`}
                        onClick={() => {
                          setSelectedSkillId(skill.id);
                          setConfirmDeleteId(null);
                        }}
                      >
                        <div style={{ minWidth: 0 }}>
                          <div style={{ fontWeight: 700, fontSize: '0.92rem' }}>{skill.name}</div>
                          <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                            {getTierLabel(skill.currentLevel)} ({skill.currentLevel}/{skill.targetLevel}) ·{' '}
                            {skill.hoursLogged || 0}h / {skill.targetHours || 0}h
                          </div>
                        </div>
                        <Badge tone={statusMeta.tone}>{statusMeta.label}</Badge>
                      </button>
                    );
                  })}
                </div>
              </Card>

              {/* Right: Selected Skill Workspace */}
              {selectedSkill && (
                <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '1.1rem' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '0.75rem' }}>
                    <div>
                      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.45rem' }}>
                        <Badge tone="lavender">{selectedSkill.category}</Badge>
                        <Badge tone="sage">{getTierLabel(selectedSkill.currentLevel)}</Badge>
                      </div>
                      <h2 style={{ fontSize: '1.3rem', marginTop: '0.45rem' }}>{selectedSkill.name}</h2>
                      <p style={{ fontSize: '0.84rem', marginTop: 2 }}>
                        Level {selectedSkill.currentLevel} of {selectedSkill.targetLevel} ·{' '}
                        {selectedSkill.hoursLogged || 0}h logged of {selectedSkill.targetHours || 0}h goal
                      </p>
                    </div>

                    <div style={{ display: 'flex', gap: '0.45rem', alignItems: 'center' }}>
                      <Button variant="secondary" size="sm" onClick={() => openEditSkill(selectedSkill)}>
                        <Pencil size={14} />
                        Edit
                      </Button>
                      {confirmDeleteId === selectedSkill.id ? (
                        <>
                          <Button variant="ghost" size="sm" onClick={() => setConfirmDeleteId(null)}>
                            Cancel
                          </Button>
                          <Button
                            variant="primary"
                            size="sm"
                            loading={deletingId === selectedSkill.id}
                            onClick={() => handleDeleteSkill(selectedSkill)}
                          >
                            Confirm
                          </Button>
                        </>
                      ) : (
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => setConfirmDeleteId(selectedSkill.id)}
                          aria-label={`Delete skill ${selectedSkill.name}`}
                        >
                          <Trash2 size={14} />
                          Delete
                        </Button>
                      )}
                    </div>
                  </div>

                  {/* AI Roadmap Section */}
                  <div className="cp-mod__subpanel">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.6rem', marginBottom: '0.55rem' }}>
                      <strong style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
                        <Sparkles size={16} color="var(--cp-terracotta)" aria-hidden="true" />
                        AI Learning Roadmap &amp; Milestones
                      </strong>
                      <Button
                        variant="primary"
                        size="sm"
                        onClick={handleGenerateRoadmap}
                        loading={generatingRoadmap}
                      >
                        <Sparkles size={14} />
                        {selectedSkill.aiRoadmap ? 'Regenerate Roadmap' : 'Generate AI Roadmap'}
                      </Button>
                    </div>
                    {selectedSkill.aiRoadmap ? (
                      <div style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', fontSize: '0.88rem', lineHeight: 1.6, color: 'var(--text-secondary)' }}>
                        {selectedSkill.aiRoadmap}
                      </div>
                    ) : (
                      <p style={{ fontSize: '0.86rem' }}>
                        Generate an AI milestone plan with free resources and a proof-of-mastery mini-project.
                      </p>
                    )}
                  </div>

                  {/* Log Progress Form */}
                  <div className="cp-mod__subpanel">
                    <strong style={{ fontSize: '0.92rem', display: 'inline-flex', alignItems: 'center', gap: '0.4rem', marginBottom: '0.65rem' }}>
                      <Clock size={15} color="var(--cp-terracotta)" aria-hidden="true" />
                      Log Practice / Study Session
                    </strong>
                    <form onSubmit={handleAddLog} style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                      <div className="cp-mod__form-grid">
                        <Input
                          label="Topic Practiced *"
                          value={logTopic}
                          onChange={(e) => setLogTopic(e.target.value)}
                          placeholder="e.g. Spring Security JWT filters"
                        />
                        <Input
                          label="Hours Spent *"
                          type="number"
                          step="0.1"
                          min="0.1"
                          max="24"
                          value={hoursSpent}
                          onChange={(e) => setHoursSpent(e.target.value)}
                        />
                        <Input
                          label="Date"
                          type="date"
                          value={logDate}
                          onChange={(e) => setLogDate(e.target.value)}
                        />
                        <Input
                          label="Notes (optional)"
                          value={logNotes}
                          onChange={(e) => setLogNotes(e.target.value)}
                          placeholder="Key takeaways or exercises completed"
                        />
                      </div>
                      {logError && (
                        <span role="alert" className="cp-field__error">
                          {logError}
                        </span>
                      )}
                      <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                        <Button type="submit" variant="secondary" size="sm" loading={savingLog}>
                          Log Study Session
                        </Button>
                      </div>
                    </form>
                  </div>

                  {/* Learning Logs History */}
                  <div>
                    <h3 style={{ fontSize: '0.95rem', marginBottom: '0.5rem' }}>Recent Study Logs</h3>
                    {logsLoading ? (
                      <Skeleton width="100%" height="64px" />
                    ) : logs.length === 0 ? (
                      <p style={{ fontSize: '0.85rem' }}>No study logs recorded for this skill yet.</p>
                    ) : (
                      <div className="cp-mod__list">
                        {logs.map((log) => (
                          <div key={log.id} className="cp-mod__task-row">
                            <div>
                              <div style={{ fontWeight: 700, fontSize: '0.89rem' }}>{log.topic}</div>
                              {log.notes && (
                                <div style={{ fontSize: '0.82rem', color: 'var(--text-secondary)', marginTop: 2 }}>
                                  {log.notes}
                                </div>
                              )}
                            </div>
                            <Badge tone="sage">
                              {log.hoursSpent}h · {log.loggedDate}
                            </Badge>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                </Card>
              )}
            </div>

            {/* Skill Proficiency Analytics Chart */}
            <Card variant="elevated">
              <h2 style={{ fontSize: '1.08rem', marginBottom: '0.3rem' }}>Current vs. Target Proficiency Levels</h2>
              <p style={{ fontSize: '0.85rem', marginBottom: '1rem' }}>
                Visual comparison across your tracked skills (scale 1–5).
              </p>
              <Suspense fallback={<Skeleton width="100%" height="240px" />}>
                <SkillsLevelChart data={chartData} />
              </Suspense>
            </Card>
          </>
        )}
      </div>
    </PageTransition>
  );
}
