import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  BarChart3,
  CalendarPlus,
  Lightbulb,
  PlusCircle,
  RefreshCw,
  Target,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Button } from '../ui/Button';
import { Badge, Card, Skeleton } from '../ui/Card';
import { EmptyState } from '../ui/EmptyState';
import { useToast } from '../../context/ToastContext';
import { apiClient } from '../../services/apiClient';

function classBadgeTone(classification) {
  if (classification === 'STRONG') return 'sage';
  if (classification === 'WEAK') return 'terracotta';
  if (classification === 'MIXED') return 'peach';
  return 'lavender';
}

function classLabel(classification) {
  if (classification === 'STRONG') return 'Strong';
  if (classification === 'WEAK') return 'Weak';
  if (classification === 'MIXED') return 'Mixed';
  if (classification === 'INSUFFICIENT_DATA') return 'Insufficient Data';
  return 'Unanswered';
}

export function InterviewAnalyticsPanel({ onStartTopicPractice }) {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyTopic, setBusyTopic] = useState('');

  const [filters, setFilters] = useState({
    from: '',
    to: '',
    roleTrack: 'ALL',
    difficulty: 'ALL',
    company: '',
    mode: 'ALL',
  });

  const loadAnalytics = useCallback(async (activeFilters) => {
    setLoading(true);
    setError('');
    try {
      const resp = await apiClient.getInterviewAnalytics(activeFilters);
      setData(resp);
    } catch (err) {
      setError(err?.message || 'Unable to load interview analytics right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAnalytics(filters);
  }, [filters, loadAnalytics]);

  const handleAddRevisionTask = async (topic, detail) => {
    setBusyTopic(`rev:${topic}`);
    try {
      const resp = await apiClient.addWeakTopicRevisionTask({ topic, detail, estimatedMinutes: 30 });
      toast.success(resp.created ? 'Added to Career Roadmap' : 'Already scheduled', resp.message);
    } catch (err) {
      toast.error('Action failed', err?.message || 'Could not schedule revision task.');
    } finally {
      setBusyTopic('');
    }
  };

  const handleTrackSkill = async (topic) => {
    setBusyTopic(`skill:${topic}`);
    try {
      const resp = await apiClient.trackWeakInterviewSkill({ skillName: topic });
      toast.success(resp.created ? 'Skill tracked' : 'Already tracked', resp.message);
    } catch (err) {
      toast.error('Action failed', err?.message || 'Could not add skill.');
    } finally {
      setBusyTopic('');
    }
  };

  const rubricChartData = data?.rubricAverages
    ? [
        { name: 'Correctness', score: data.rubricAverages.correctness },
        { name: 'Completeness', score: data.rubricAverages.completeness },
        { name: 'Clarity', score: data.rubricAverages.clarity },
        { name: 'Relevance', score: data.rubricAverages.relevance },
      ]
    : [];

  const filterOpts = data?.filterOptions || { roleTracks: [], difficulties: [], companies: [], modes: [] };

  return (
    <div className="cp-mod__stack" aria-label="Interview analytics dashboard">
      {/* Filters */}
      <Card variant="elevated">
        <div className="cp-iv__analytics-filters">
          <div className="cp-field">
            <label htmlFor="an-from" className="cp-field__label">From</label>
            <input
              id="an-from"
              type="date"
              className="cp-mod__select"
              value={filters.from}
              onChange={(e) => setFilters((p) => ({ ...p, from: e.target.value }))}
            />
          </div>
          <div className="cp-field">
            <label htmlFor="an-to" className="cp-field__label">To</label>
            <input
              id="an-to"
              type="date"
              className="cp-mod__select"
              value={filters.to}
              onChange={(e) => setFilters((p) => ({ ...p, to: e.target.value }))}
            />
          </div>
          <div className="cp-field">
            <label htmlFor="an-role" className="cp-field__label">Role Track</label>
            <select
              id="an-role"
              className="cp-mod__select"
              value={filters.roleTrack}
              onChange={(e) => setFilters((p) => ({ ...p, roleTrack: e.target.value }))}
            >
              <option value="ALL">All Tracks</option>
              {filterOpts.roleTracks.map((rt) => (
                <option key={rt} value={rt}>{rt}</option>
              ))}
            </select>
          </div>
          <div className="cp-field">
            <label htmlFor="an-diff" className="cp-field__label">Difficulty</label>
            <select
              id="an-diff"
              className="cp-mod__select"
              value={filters.difficulty}
              onChange={(e) => setFilters((p) => ({ ...p, difficulty: e.target.value }))}
            >
              <option value="ALL">All Levels</option>
              {filterOpts.difficulties.map((d) => (
                <option key={d} value={d}>{d}</option>
              ))}
            </select>
          </div>
          <div className="cp-field">
            <label htmlFor="an-mode" className="cp-field__label">Mode</label>
            <select
              id="an-mode"
              className="cp-mod__select"
              value={filters.mode}
              onChange={(e) => setFilters((p) => ({ ...p, mode: e.target.value }))}
            >
              <option value="ALL">All Modes</option>
              {filterOpts.modes.map((m) => (
                <option key={m} value={m}>{m}</option>
              ))}
            </select>
          </div>
          <div className="cp-field">
            <label htmlFor="an-company" className="cp-field__label">Company</label>
            <input
              id="an-company"
              type="search"
              className="cp-mod__select"
              placeholder="Filter company..."
              value={filters.company}
              onChange={(e) => setFilters((p) => ({ ...p, company: e.target.value }))}
            />
          </div>
          <div style={{ display: 'flex', alignItems: 'flex-end', gap: '0.4rem' }}>
            <Button
              variant="ghost"
              size="sm"
              onClick={() =>
                setFilters({ from: '', to: '', roleTrack: 'ALL', difficulty: 'ALL', company: '', mode: 'ALL' })
              }
            >
              Clear
            </Button>
            <Button variant="secondary" size="sm" onClick={() => loadAnalytics(filters)} disabled={loading}>
              <RefreshCw size={14} />
              Refresh
            </Button>
          </div>
        </div>
      </Card>

      {loading ? (
        <Card>
          <Skeleton width="45%" height="1.2rem" />
          <div style={{ marginTop: 12 }}>
            <Skeleton width="100%" height="220px" />
          </div>
        </Card>
      ) : error ? (
        <Card variant="elevated" role="alert">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <AlertCircle size={18} color="var(--cp-terracotta)" aria-hidden="true" />
            <strong>Could not load analytics</strong>
          </div>
          <p style={{ margin: '0.4rem 0 0.7rem' }}>{error}</p>
          <Button variant="primary" size="sm" onClick={() => loadAnalytics(filters)}>Retry</Button>
        </Card>
      ) : !data || data.totalSessions === 0 ? (
        <EmptyState
          icon={<BarChart3 size={36} color="var(--cp-terracotta)" />}
          title="No interview analytics yet"
          description="Complete or evaluate at least one interview question to see real score trends, rubric averages, MCQ accuracy, weak topics, and revision recommendations."
          action={
            onStartTopicPractice ? (
              <Button variant="primary" onClick={onStartTopicPractice}>Start Practice Session</Button>
            ) : null
          }
        />
      ) : (
        <>
          {/* Session Status & Score KPI Strip */}
          <div className="cp-mod__kpis">
            <Card variant="elevated" className="cp-mod__kpi">
              <span className="cp-mod__kpi-label">Sessions</span>
              <span className="cp-mod__kpi-val">{data.totalSessions}</span>
              <span className="cp-iv__kpi-sub">
                {data.completedSessions} done · {data.inProgressSessions} active · {data.endedEarlySessions} ended early
              </span>
            </Card>
            <Card variant="elevated" className="cp-mod__kpi">
              <span className="cp-mod__kpi-label">Evaluated Questions</span>
              <span className="cp-mod__kpi-val">{data.totalEvaluatedQuestions}</span>
              <span className="cp-iv__kpi-sub">
                {data.reEvaluatedQuestionsCount} re-evaluated · {data.legacyEvaluatedQuestionsCount} legacy
              </span>
            </Card>
            <Card variant="elevated" className="cp-mod__kpi">
              <span className="cp-mod__kpi-label">Overall Avg (0–10)</span>
              <span className="cp-mod__kpi-val">
                {data.overallAverageScore != null ? `${data.overallAverageScore} / 10` : '—'}
              </span>
              <span className="cp-iv__kpi-sub">
                AI rubric: {data.aiRubricAverageScore != null ? `${data.aiRubricAverageScore}/10` : '—'}
              </span>
            </Card>
            <Card variant="elevated" className="cp-mod__kpi">
              <span className="cp-mod__kpi-label">MCQ Accuracy</span>
              <span className="cp-mod__kpi-val">
                {data.mcqAccuracyPercent != null ? `${data.mcqAccuracyPercent}%` : '—'}
              </span>
              <span className="cp-iv__kpi-sub">
                {data.mcqAnswered > 0 ? `${data.mcqCorrect}/${data.mcqAnswered} correct` : 'No MCQs answered'}
              </span>
            </Card>
          </div>

          {/* Hint-Assisted vs Unassisted Comparison */}
          <Card variant="elevated">
            <div className="cp-mod__grid-2">
              <div className="cp-mod__subpanel">
                <strong style={{ fontSize: '0.86rem' }}>Unassisted Performance</strong>
                <div className="cp-iv__report-kpi-val" style={{ marginTop: '0.3rem' }}>
                  {data.unassistedAverageScore != null ? `${data.unassistedAverageScore} / 10` : '—'}
                </div>
                <span className="cp-iv__kpi-sub">{data.unassistedCount} evaluated question(s) without hints</span>
              </div>
              <div className="cp-mod__subpanel">
                <strong style={{ fontSize: '0.86rem', display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                  <Lightbulb size={14} color="var(--cp-terracotta)" aria-hidden="true" />
                  Hint-Assisted Performance
                </strong>
                <div className="cp-iv__report-kpi-val" style={{ marginTop: '0.3rem' }}>
                  {data.hintAssistedAverageScore != null ? `${data.hintAssistedAverageScore} / 10` : '—'}
                </div>
                <span className="cp-iv__kpi-sub">
                  {data.hintAssistedCount} evaluated question(s) · {data.totalHintsUsed} total hint(s) used
                </span>
              </div>
            </div>
          </Card>

          {/* Charts: Score Trend & Rubric Averages */}
          <div className="cp-mod__grid-2">
            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.6rem' }}>Session &amp; Date Score Trend</h3>
              {data.sessionTrends?.filter((s) => s.averageScore != null).length > 0 ? (
                <div style={{ width: '100%', minWidth: 0, height: 225 }}>
                  <ResponsiveContainer width="100%" height={220} minWidth={0} initialDimension={{ width: 480, height: 220 }}>
                    <LineChart data={data.sessionTrends.filter((s) => s.averageScore != null)}>
                      <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" />
                      <XAxis dataKey="date" tick={{ fontSize: 11, fill: 'var(--text-muted)' }} />
                      <YAxis domain={[0, 10]} tick={{ fontSize: 11, fill: 'var(--text-muted)' }} />
                      <Tooltip
                        contentStyle={{
                          backgroundColor: 'var(--bg-elevated)',
                          border: '1px solid var(--border-strong)',
                          borderRadius: '10px',
                          color: 'var(--text-primary)',
                          fontSize: '0.82rem',
                        }}
                      />
                      <Line
                        type="monotone"
                        dataKey="averageScore"
                        name="Avg Score (0-10)"
                        stroke="#D86D4E"
                        strokeWidth={2.5}
                        dot={{ r: 4 }}
                      />
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              ) : (
                <p className="cp-iv__empty-mini">Evaluate at least one question to chart score trends.</p>
              )}
            </Card>

            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.6rem' }}>
                Rubric Dimension Averages ({data.rubricSampleCount} rubric-scored)
              </h3>
              {rubricChartData.length > 0 ? (
                <div style={{ width: '100%', minWidth: 0, height: 225 }}>
                  <ResponsiveContainer width="100%" height={220} minWidth={0} initialDimension={{ width: 480, height: 220 }}>
                    <BarChart data={rubricChartData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" />
                      <XAxis dataKey="name" tick={{ fontSize: 11, fill: 'var(--text-muted)' }} />
                      <YAxis domain={[0, 10]} tick={{ fontSize: 11, fill: 'var(--text-muted)' }} />
                      <Tooltip
                        contentStyle={{
                          backgroundColor: 'var(--bg-elevated)',
                          border: '1px solid var(--border-strong)',
                          borderRadius: '10px',
                          color: 'var(--text-primary)',
                          fontSize: '0.82rem',
                        }}
                      />
                      <Bar dataKey="score" name="Average (1-10)" fill="#D86D4E" radius={[6, 6, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              ) : (
                <p className="cp-iv__empty-mini">
                  No rubric sub-scores yet (MCQs and legacy evaluations are excluded rather than treated as 0).
                </p>
              )}
            </Card>
          </div>

          {/* Format & Role Track Performance */}
          <div className="cp-mod__grid-2">
            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.5rem' }}>Question Format Performance</h3>
              <div className="cp-iv__breakdown-table">
                {data.formatPerformance.map((fp) => (
                  <div key={fp.questionType} className="cp-iv__breakdown-row">
                    <span><strong>{fp.questionType}</strong></span>
                    <span>
                      {fp.evaluatedCount}/{fp.totalQuestions} evaluated
                      {fp.averageScore != null ? ` · ${fp.averageScore}/10` : ''}
                      {fp.mcqAccuracyPercent != null ? ` (${fp.mcqAccuracyPercent}% acc)` : ''}
                    </span>
                  </div>
                ))}
              </div>
            </Card>

            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.5rem' }}>Role Track Performance</h3>
              <div className="cp-iv__breakdown-table">
                {data.roleTrackPerformance.map((rp) => (
                  <div key={rp.roleTrack} className="cp-iv__breakdown-row">
                    <span><strong>{rp.roleTrack}</strong></span>
                    <span>
                      {rp.sessionCount} session(s) · {rp.evaluatedQuestions} evals
                      {rp.averageScore != null ? ` · ${rp.averageScore}/10` : ''}
                    </span>
                  </div>
                ))}
              </div>
            </Card>
          </div>

          {/* Topic Performance + One-Click Revision & Track Skill */}
          <Card variant="elevated">
            <h3 style={{ fontSize: '1rem', marginBottom: '0.35rem' }}>Topic-Wise Performance</h3>
            <p className="cp-iv__scope-note" style={{ marginTop: 0, marginBottom: '0.65rem' }}>
              Strong (≥7.5/10) and Weak (≤5.5/10) classifications require at least 2 evaluated questions.
            </p>
            <div className="cp-iv__breakdown-table">
              {data.topicPerformance.map((tp) => (
                <div key={tp.topic} className="cp-iv__topic-row">
                  <div style={{ minWidth: 0 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', flexWrap: 'wrap' }}>
                      <strong style={{ fontSize: '0.88rem' }}>{tp.topic}</strong>
                      <Badge tone={classBadgeTone(tp.classification)}>{classLabel(tp.classification)}</Badge>
                    </div>
                    <span className="cp-iv__kpi-sub">
                      {tp.evaluatedCount}/{tp.totalQuestions} evaluated
                      {tp.averageScore != null ? ` · Avg ${tp.averageScore}/10` : ''}
                      {tp.hintsUsed > 0 ? ` · ${tp.hintsUsed} hint(s)` : ''}
                    </span>
                  </div>
                  {(tp.classification === 'WEAK' || tp.classification === 'MIXED' || tp.classification === 'INSUFFICIENT_DATA') && (
                    <div style={{ display: 'flex', gap: '0.35rem', flexWrap: 'wrap' }}>
                      <Button
                        variant="secondary"
                        size="sm"
                        loading={busyTopic === `rev:${tp.topic}`}
                        onClick={() => handleAddRevisionTask(tp.topic)}
                      >
                        <CalendarPlus size={13} />
                        Add Revision Task
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        loading={busyTopic === `skill:${tp.topic}`}
                        onClick={() => handleTrackSkill(tp.topic)}
                      >
                        <PlusCircle size={13} />
                        Track Skill
                      </Button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          </Card>

          {/* Missing Concepts, Mistakes & Recommendations */}
          <div className="cp-mod__grid-2">
            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.45rem' }}>Frequently Missing Concepts</h3>
              {data.frequentMissingConcepts?.length > 0 ? (
                <ul className="cp-iv__feedback-list">
                  {data.frequentMissingConcepts.map((item) => (
                    <li key={item.text}>
                      {item.text} <Badge tone="peach">{item.count}x</Badge>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="cp-iv__empty-mini">No missing concepts flagged yet.</p>
              )}
            </Card>

            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.45rem' }}>Recurring Mistakes</h3>
              {data.recurringMistakes?.length > 0 ? (
                <ul className="cp-iv__feedback-list">
                  {data.recurringMistakes.map((item) => (
                    <li key={item.text}>
                      {item.text} <Badge tone="terracotta">{item.count}x</Badge>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="cp-iv__empty-mini">No recurring mistakes recorded.</p>
              )}
            </Card>
          </div>

          {data.difficultyProgression?.length > 0 && (
            <Card variant="elevated">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.45rem' }}>Difficulty Progression Across Sessions</h3>
              <div className="cp-iv__breakdown-table">
                {data.difficultyProgression.map((dp) => (
                  <div key={dp.sessionId} className="cp-iv__breakdown-row">
                    <span>
                      <strong>{dp.targetRole}</strong> ({dp.date})
                    </span>
                    <span>
                      {dp.startingDifficulty} → {dp.endingDifficulty} ({dp.transitionCount} adjustment(s))
                    </span>
                  </div>
                ))}
              </div>
            </Card>
          )}

          {data.revisionRecommendations?.length > 0 && (
            <Card variant="sage">
              <h3 style={{ fontSize: '1rem', marginBottom: '0.5rem', display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
                <Target size={16} color="var(--cp-terracotta)" aria-hidden="true" />
                Personalized Revision Recommendations
              </h3>
              <div className="cp-mod__list">
                {data.revisionRecommendations.map((rec, idx) => (
                  <div key={idx} className="cp-iv__topic-row" style={{ background: 'var(--bg-elevated)', padding: '0.65rem 0.8rem', borderRadius: 'var(--radius-sm)' }}>
                    <div>
                      <div style={{ display: 'flex', gap: '0.45rem', alignItems: 'center', flexWrap: 'wrap' }}>
                        <strong style={{ fontSize: '0.88rem' }}>{rec.title}</strong>
                        <Badge tone={rec.priority === 'HIGH' ? 'terracotta' : rec.priority === 'MEDIUM' ? 'peach' : 'lavender'}>
                          {rec.priority}
                        </Badge>
                      </div>
                      <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '0.2rem' }}>
                        {rec.reason} {rec.suggestedAction}
                      </p>
                    </div>
                    <Button
                      variant="secondary"
                      size="sm"
                      loading={busyTopic === `rev:${rec.topic}`}
                      onClick={() => handleAddRevisionTask(rec.topic, `${rec.reason} ${rec.suggestedAction}`)}
                    >
                      <CalendarPlus size={13} />
                      Schedule
                    </Button>
                  </div>
                ))}
              </div>
            </Card>
          )}

          <p className="cp-iv__scope-note">{(data.disclosures || []).join(' ')}</p>
        </>
      )}
    </div>
  );
}
