import { ArrowRight, Award, Lightbulb, Target, TrendingUp } from 'lucide-react';
import { Badge, Card } from '../ui/Card';

function statusBadge(status) {
  if (status === 'COMPLETED') return { tone: 'sage', label: 'Completed' };
  if (status === 'ENDED_EARLY') return { tone: 'terracotta', label: 'Ended Early' };
  if (status === 'IN_PROGRESS') return { tone: 'peach', label: 'In Progress' };
  return { tone: 'lavender', label: 'Not Started' };
}

export function SessionReportPanel({ report }) {
  if (!report) return null;
  const badge = statusBadge(report.sessionStatus);

  return (
    <Card variant="elevated" className="cp-iv__report" aria-label="Session completion report">
      <div className="cp-iv__progress-top">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
          <Award size={19} color="var(--cp-terracotta)" aria-hidden="true" />
          <h3 style={{ fontSize: '1.08rem' }}>Session Performance Report</h3>
          <Badge tone={badge.tone}>{badge.label}</Badge>
        </div>
        <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
          {report.questionsEvaluated} evaluated · {report.unansweredCount} unanswered · Target {report.targetQuestionCount}
        </span>
      </div>

      {/* KPI Strip: Overall vs Unassisted vs Hint-Assisted vs MCQ */}
      <div className="cp-iv__report-kpis">
        <div className="cp-iv__report-kpi">
          <span className="cp-iv__report-kpi-lbl">Overall Average</span>
          <span className="cp-iv__report-kpi-val">
            {report.overallAverageScore != null ? `${report.overallAverageScore} / 10` : '—'}
          </span>
        </div>
        <div className="cp-iv__report-kpi">
          <span className="cp-iv__report-kpi-lbl">Unassisted ({report.unassistedCount})</span>
          <span className="cp-iv__report-kpi-val">
            {report.unassistedAverageScore != null ? `${report.unassistedAverageScore} / 10` : '—'}
          </span>
        </div>
        <div className="cp-iv__report-kpi">
          <span className="cp-iv__report-kpi-lbl">
            <Lightbulb size={12} style={{ marginRight: 3, verticalAlign: 'middle' }} aria-hidden="true" />
            Hint-Assisted ({report.hintAssistedCount})
          </span>
          <span className="cp-iv__report-kpi-val">
            {report.hintAssistedAverageScore != null ? `${report.hintAssistedAverageScore} / 10` : '—'}
          </span>
        </div>
        <div className="cp-iv__report-kpi">
          <span className="cp-iv__report-kpi-lbl">MCQ Accuracy ({report.mcqAnswered})</span>
          <span className="cp-iv__report-kpi-val">
            {report.mcqAccuracyPercent != null
              ? `${report.mcqAccuracyPercent}% (${report.mcqCorrect}/${report.mcqAnswered})`
              : '—'}
          </span>
        </div>
      </div>

      {/* Difficulty Trajectory */}
      {report.difficultyTrajectory?.length > 0 && (
        <div className="cp-mod__subpanel">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', marginBottom: '0.4rem' }}>
            <TrendingUp size={15} color="var(--cp-terracotta)" aria-hidden="true" />
            <strong style={{ fontSize: '0.86rem' }}>
              Difficulty Progression: {report.startingDifficulty} <ArrowRight size={12} style={{ verticalAlign: 'middle' }} /> {report.endingDifficulty}
            </strong>
          </div>
          <ul className="cp-iv__feedback-list">
            {report.difficultyTrajectory.map((t, idx) => (
              <li key={idx}>
                <strong>Q{t.afterQuestionOrder}:</strong> {t.fromDifficulty} → {t.toDifficulty} — {t.reason}
              </li>
            ))}
          </ul>
        </div>
      )}

      {/* Breakdowns */}
      <div className="cp-mod__form-grid">
        {report.topicBreakdown?.length > 0 && (
          <div className="cp-mod__subpanel">
            <strong style={{ fontSize: '0.86rem' }}>Topic Breakdown</strong>
            <div className="cp-iv__breakdown-table">
              {report.topicBreakdown.map((item) => (
                <div key={item.label} className="cp-iv__breakdown-row">
                  <span>{item.label}</span>
                  <span>
                    {item.answeredQuestions}/{item.totalQuestions}
                    {item.averageScore != null ? ` · ${item.averageScore}/10` : ''}
                    {item.hintsUsed > 0 ? ` · ${item.hintsUsed}h` : ''}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}
        {report.formatBreakdown?.length > 0 && (
          <div className="cp-mod__subpanel">
            <strong style={{ fontSize: '0.86rem' }}>Format Breakdown</strong>
            <div className="cp-iv__breakdown-table">
              {report.formatBreakdown.map((item) => (
                <div key={item.label} className="cp-iv__breakdown-row">
                  <span>{item.label}</span>
                  <span>
                    {item.answeredQuestions}/{item.totalQuestions}
                    {item.averageScore != null ? ` · ${item.averageScore}/10` : ''}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* Strengths / Weak Topics / Missing */}
      <div className="cp-mod__form-grid">
        <div className="cp-mod__subpanel">
          <strong style={{ fontSize: '0.86rem' }}>Strong Topics</strong>
          {report.strongTopics?.length > 0 ? (
            <div className="cp-iv__chip-row" style={{ marginTop: '0.35rem' }}>
              {report.strongTopics.map((t) => (
                <Badge key={t} tone="sage">{t}</Badge>
              ))}
            </div>
          ) : (
            <p className="cp-iv__empty-mini">None yet (avg ≥ 7.5/10).</p>
          )}
        </div>
        <div className="cp-mod__subpanel">
          <strong style={{ fontSize: '0.86rem' }}>Weak Topics to Revise</strong>
          {report.weakTopics?.length > 0 ? (
            <div className="cp-iv__chip-row" style={{ marginTop: '0.35rem' }}>
              {report.weakTopics.map((t) => (
                <Badge key={t} tone="terracotta">{t}</Badge>
              ))}
            </div>
          ) : (
            <p className="cp-iv__empty-mini">No weak topics flagged (avg ≤ 5.5/10).</p>
          )}
        </div>
      </div>

      {report.recommendedNextSteps?.length > 0 && (
        <div className="cp-mod__subpanel">
          <strong style={{ fontSize: '0.86rem', display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
            <Target size={15} color="var(--cp-terracotta)" aria-hidden="true" />
            Recommended Next Steps
          </strong>
          <ul className="cp-iv__feedback-list">
            {report.recommendedNextSteps.map((step, idx) => (
              <li key={idx}>{step}</li>
            ))}
          </ul>
        </div>
      )}

      {report.reEvaluatedCount > 0 && (
        <p className="cp-iv__scope-note">
          {report.reEvaluatedCount} question(s) in this session were re-evaluated (overwriting earlier answers rather than keeping separate attempts).
        </p>
      )}
      {report.disclosures?.length > 0 && (
        <p className="cp-iv__scope-note">{report.disclosures.join(' ')}</p>
      )}
    </Card>
  );
}
