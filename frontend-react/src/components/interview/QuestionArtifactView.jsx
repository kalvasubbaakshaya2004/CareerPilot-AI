import { AlertTriangle, CheckCircle2, Code2, Cpu, Database, XCircle } from 'lucide-react';
import { Badge } from '../ui/Card';

export function QuestionArtifactView({
  question,
  selectedOptionId,
  onSelectOption,
  disabled,
  codeEvalDisclaimer,
}) {
  const type = (question.questionType || 'CONCEPTUAL').toUpperCase();
  const payload = question.structuredPayload || null;
  const isGraded = question.aiScore != null;

  if (type === 'MCQ' && payload?.options?.length > 0) {
    return (
      <div className="cp-iv__artifact" role="radiogroup" aria-label="Multiple choice options">
        {payload.options.map((opt) => {
          const optId = String(opt.id || '').toUpperCase();
          const chosen = (selectedOptionId || question.selectedOptionId || '').toUpperCase() === optId;
          const correctId = isGraded ? String(payload.correctOptionId || '').toUpperCase() : null;
          const isCorrectChoice = isGraded && correctId === optId;
          const isWrongSelected = isGraded && chosen && correctId && correctId !== optId;

          let cls = 'cp-iv__mcq-opt';
          if (isCorrectChoice) cls += ' cp-iv__mcq-opt--correct';
          else if (isWrongSelected) cls += ' cp-iv__mcq-opt--wrong';
          else if (chosen) cls += ' cp-iv__mcq-opt--selected';

          return (
            <button
              key={optId}
              type="button"
              role="radio"
              aria-checked={chosen}
              disabled={disabled}
              className={cls}
              onClick={() => onSelectOption(optId)}
            >
              <span className="cp-iv__mcq-key">{optId}</span>
              <span className="cp-iv__mcq-text">{opt.text}</span>
              {isCorrectChoice && <CheckCircle2 size={16} className="cp-iv__mcq-icon-ok" aria-label="Correct option" />}
              {isWrongSelected && <XCircle size={16} className="cp-iv__mcq-icon-bad" aria-label="Incorrect selection" />}
            </button>
          );
        })}
        <p className="cp-iv__scope-note">
          Graded deterministically on the backend (no AI call). Correct answer and explanation are revealed only after submission.
        </p>
      </div>
    );
  }

  if (type === 'CODING' && payload) {
    return (
      <div className="cp-iv__artifact">
        <div className="cp-iv__artifact-head">
          <span className="cp-iv__artifact-title">
            <Code2 size={15} aria-hidden="true" />
            Coding Specification
          </span>
          {payload.language && <Badge tone="lavender">{payload.language}</Badge>}
        </div>
        {Array.isArray(payload.constraints) && payload.constraints.length > 0 && (
          <div>
            <strong style={{ fontSize: '0.8rem' }}>Constraints:</strong>
            <ul className="cp-iv__grounding-list">
              {payload.constraints.map((c, idx) => (
                <li key={idx}>{c}</li>
              ))}
            </ul>
          </div>
        )}
        {Array.isArray(payload.examples) && payload.examples.length > 0 && (
          <div className="cp-iv__examples">
            {payload.examples.map((ex, idx) => (
              <pre key={idx} className="cp-iv__codeblock">
                {`Example ${idx + 1}\nInput:  ${ex.input ?? ''}\nOutput: ${ex.output ?? ''}${
                  ex.explanation ? `\nNote:   ${ex.explanation}` : ''
                }`}
              </pre>
            ))}
          </div>
        )}
        <p className="cp-iv__scope-note">{codeEvalDisclaimer}</p>
      </div>
    );
  }

  if (type === 'SQL' && payload) {
    return (
      <div className="cp-iv__artifact">
        <div className="cp-iv__artifact-head">
          <span className="cp-iv__artifact-title">
            <Database size={15} aria-hidden="true" />
            Database Schema
          </span>
          {payload.dialect && <Badge tone="sage">{payload.dialect}</Badge>}
        </div>
        {payload.schemaSql && <pre className="cp-iv__codeblock">{payload.schemaSql}</pre>}
        {payload.sampleData && (
          <div>
            <strong style={{ fontSize: '0.8rem' }}>Sample Data:</strong>
            <pre className="cp-iv__codeblock" style={{ marginTop: '0.3rem' }}>
              {payload.sampleData}
            </pre>
          </div>
        )}
        {payload.expectedOutputNote && (
          <div style={{ fontSize: '0.82rem', color: 'var(--text-secondary)' }}>
            <strong>Expected Output:</strong> {payload.expectedOutputNote}
          </div>
        )}
        <p className="cp-iv__scope-note">{codeEvalDisclaimer}</p>
      </div>
    );
  }

  if (type === 'DEBUGGING' && payload) {
    return (
      <div className="cp-iv__artifact">
        <div className="cp-iv__artifact-head">
          <span className="cp-iv__artifact-title">
            <AlertTriangle size={15} aria-hidden="true" />
            Snippet to Debug
          </span>
          {payload.language && <Badge tone="peach">{payload.language}</Badge>}
        </div>
        {payload.buggyCode && <pre className="cp-iv__codeblock">{payload.buggyCode}</pre>}
        {payload.observedIssue && (
          <div className="cp-iv__reeval-note">
            <strong>Observed issue:</strong> {payload.observedIssue}
          </div>
        )}
        <p className="cp-iv__scope-note">{codeEvalDisclaimer}</p>
      </div>
    );
  }

  if (type === 'ECE_EMBEDDED' && payload) {
    return (
      <div className="cp-iv__artifact">
        <div className="cp-iv__artifact-head">
          <span className="cp-iv__artifact-title">
            <Cpu size={15} aria-hidden="true" />
            ECE / Embedded Context
          </span>
          {payload.domain && <Badge tone="lavender">{payload.domain}</Badge>}
        </div>
        {payload.diagramNote && (
          <p style={{ fontSize: '0.84rem', color: 'var(--text-secondary)' }}>{payload.diagramNote}</p>
        )}
      </div>
    );
  }

  if (type === 'SCENARIO' && payload?.contextSummary) {
    return (
      <div className="cp-iv__artifact">
        <strong style={{ fontSize: '0.8rem' }}>Scenario Context:</strong>
        <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>{payload.contextSummary}</p>
      </div>
    );
  }

  if (type === 'HR_BEHAVIORAL') {
    return (
      <p className="cp-iv__scope-note" style={{ marginTop: 0 }}>
        Tip: Structure your answer with <strong>STAR</strong> — Situation, Task, Action, and measurable Result.
      </p>
    );
  }

  return null;
}
