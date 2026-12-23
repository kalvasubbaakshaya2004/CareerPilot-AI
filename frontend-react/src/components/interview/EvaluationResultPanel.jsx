import { AlertTriangle, CheckCircle2, Sparkles, XCircle } from 'lucide-react';
import { Badge } from '../ui/Card';

const RUBRIC_CRITERIA = [
  { key: 'correctness', label: 'Correctness' },
  { key: 'completeness', label: 'Completeness' },
  { key: 'clarity', label: 'Clarity' },
  { key: 'relevance', label: 'Relevance' },
];

function rubricBarClass(score) {
  if (score >= 7) return 'cp-iv__rubric-fill cp-iv__rubric-fill--high';
  if (score >= 5) return 'cp-iv__rubric-fill cp-iv__rubric-fill--mid';
  return 'cp-iv__rubric-fill cp-iv__rubric-fill--low';
}

function formatProviderAttribution(provider, model) {
  if (!provider && !model) return null;
  if (provider && model) return `${provider} · ${model}`;
  return provider || model;
}

export function EvaluationResultPanel({ question, codeEvalDisclaimer }) {
  if (!question || question.aiScore == null) {
    return null;
  }

  const isDeterministicMcq = question.evaluationMethod === 'DETERMINISTIC_MCQ' || question.questionType === 'MCQ';
  const isCodeLike = ['CODING', 'SQL', 'DEBUGGING'].includes((question.questionType || '').toUpperCase());
  const evalAttr = formatProviderAttribution(question.evaluationProvider, question.evaluationModel);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
      <div className="cp-mod__subpanel">
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: '0.5rem',
            marginBottom: '0.45rem',
          }}
        >
          <strong style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            {isDeterministicMcq ? (
              question.correct ? (
                <CheckCircle2 size={16} color="var(--status-success-text)" aria-hidden="true" />
              ) : (
                <XCircle size={16} color="var(--cp-terracotta)" aria-hidden="true" />
              )
            ) : (
              <Sparkles size={16} color="var(--cp-terracotta)" aria-hidden="true" />
            )}
            {isDeterministicMcq ? 'Deterministic MCQ Result' : 'AI Evaluation Feedback'}
          </strong>
          <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap', alignItems: 'center' }}>
            {question.hintsUsedCount > 0 && (
              <Badge tone="peach">
                Hint-assisted ({question.hintsUsedCount})
              </Badge>
            )}
            {evalAttr && <Badge tone="lavender">{evalAttr}</Badge>}
            <Badge tone={question.aiScore >= 7 ? 'sage' : 'terracotta'}>
              {isDeterministicMcq
                ? question.correct
                  ? 'Correct (10 / 10)'
                  : 'Incorrect (0 / 10)'
                : `Overall: ${question.aiScore} / 10`}
            </Badge>
          </div>
        </div>

        {(question.reEvaluated || (question.evaluationCount || 0) > 1) && (
          <div className="cp-iv__reeval-note" style={{ marginBottom: '0.6rem' }}>
            <AlertTriangle size={14} color="var(--cp-terracotta)" aria-hidden="true" />
            <span>
              Evaluation #{question.evaluationCount}: re-evaluation replaced the previous stored answer and feedback (not kept as a separate attempt).
            </span>
          </div>
        )}

        <p style={{ fontSize: '0.9rem' }}>{question.aiFeedback}</p>

        {!isDeterministicMcq && (
          <>
            {question.rubricScores ? (
              <div className="cp-iv__rubric-grid" aria-label="Evaluation rubric scores">
                {RUBRIC_CRITERIA.map(({ key, label }) => {
                  const score = question.rubricScores[key];
                  return (
                    <div key={key} className="cp-iv__rubric-item">
                      <div className="cp-iv__rubric-head">
                        <span>{label}</span>
                        <span>{score} / 10</span>
                      </div>
                      <div
                        className="cp-iv__rubric-track"
                        role="progressbar"
                        aria-label={`${label} score`}
                        aria-valuenow={score}
                        aria-valuemin={0}
                        aria-valuemax={10}
                      >
                        <div
                          className={rubricBarClass(score)}
                          style={{ width: `${Math.max(0, Math.min(100, score * 10))}%` }}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            ) : (
              <p className="cp-iv__scope-note">
                Legacy evaluation recorded before rubric sub-scores were introduced — only overall score and text feedback are available for this answer.
              </p>
            )}
            <p className="cp-iv__scope-note">
              Written response evaluation only — voice, tone, and body language are not assessed.
              {isCodeLike && codeEvalDisclaimer ? ` ${codeEvalDisclaimer}` : ''}
            </p>
          </>
        )}
      </div>

      {!isDeterministicMcq && (
        <>
          <div className="cp-mod__form-grid">
            <div className="cp-mod__subpanel">
              <strong style={{ fontSize: '0.86rem' }}>Strengths</strong>
              {(question.strengths || []).length > 0 ? (
                <ul className="cp-iv__feedback-list">
                  {question.strengths.map((item, idx) => (
                    <li key={idx}>{item}</li>
                  ))}
                </ul>
              ) : (
                <p className="cp-iv__empty-mini">None highlighted.</p>
              )}
            </div>
            <div className="cp-mod__subpanel">
              <strong style={{ fontSize: '0.86rem' }}>Improvements</strong>
              {(question.improvements || []).length > 0 ? (
                <ul className="cp-iv__feedback-list">
                  {question.improvements.map((item, idx) => (
                    <li key={idx}>{item}</li>
                  ))}
                </ul>
              ) : (
                <p className="cp-iv__empty-mini">None noted.</p>
              )}
            </div>
          </div>

          {(question.rubricScores ||
            (question.missingConcepts || []).length > 0 ||
            (question.mistakes || []).length > 0) && (
            <div className="cp-mod__form-grid">
              <div className="cp-mod__subpanel">
                <strong style={{ fontSize: '0.86rem' }}>Missing Concepts</strong>
                {(question.missingConcepts || []).length > 0 ? (
                  <ul className="cp-iv__feedback-list">
                    {question.missingConcepts.map((item, idx) => (
                      <li key={idx}>{item}</li>
                    ))}
                  </ul>
                ) : (
                  <p className="cp-iv__empty-mini">No major concept omissions flagged.</p>
                )}
              </div>
              <div className="cp-mod__subpanel">
                <strong style={{ fontSize: '0.86rem' }}>Mistakes / Misconceptions</strong>
                {(question.mistakes || []).length > 0 ? (
                  <ul className="cp-iv__feedback-list">
                    {question.mistakes.map((item, idx) => (
                      <li key={idx}>{item}</li>
                    ))}
                  </ul>
                ) : (
                  <p className="cp-iv__empty-mini">No factual mistakes flagged.</p>
                )}
              </div>
            </div>
          )}

          {(question.actionableFeedback || []).length > 0 && (
            <div className="cp-mod__subpanel">
              <strong style={{ fontSize: '0.86rem' }}>Actionable Next Steps</strong>
              <ul className="cp-iv__feedback-list">
                {question.actionableFeedback.map((item, idx) => (
                  <li key={idx}>{item}</li>
                ))}
              </ul>
            </div>
          )}

          {question.sampleAnswer && (
            <div className="cp-mod__subpanel">
              <strong style={{ fontSize: '0.86rem', display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
                <CheckCircle2 size={15} color="var(--status-success-text)" aria-hidden="true" />
                Improved Model Answer
              </strong>
              <p style={{ fontSize: '0.87rem', marginTop: '0.35rem', whiteSpace: 'pre-wrap' }}>
                {question.sampleAnswer}
              </p>
            </div>
          )}
        </>
      )}
    </div>
  );
}
