import { AlertTriangle, CalendarPlus, ExternalLink, Layers, Sparkles, X } from 'lucide-react';
import { Button } from '../ui/Button';
import { Badge, Card } from '../ui/Card';

export function JobHandoffBanner({ context, onChooseAction, onDismiss }) {
  if (!context) return null;

  return (
    <Card variant="lavender" className="cp-iv__handoff">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '0.75rem', flexWrap: 'wrap' }}>
        <div style={{ minWidth: 0, flex: 1 }}>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.4rem', alignItems: 'center' }}>
            <Badge tone="terracotta">Prepared from {context.sourceAttribution || context.sourceType}</Badge>
            <Badge tone={context.jdIsPartial ? 'peach' : 'sage'}>
              {context.jdIsPartial ? 'Partial Snippet' : 'Full JD'}
            </Badge>
            {context.resumeTitle && <Badge tone="sage">Resume: {context.resumeTitle}</Badge>}
          </div>
          <h2 style={{ fontSize: '1.15rem', marginTop: '0.4rem' }}>
            {context.title} — {context.company}
          </h2>
          {context.jdNotice && (
            <p className="cp-iv__micro-note" style={{ marginTop: '0.3rem', display: 'flex', alignItems: 'flex-start', gap: '0.35rem' }}>
              {context.jdIsPartial && <AlertTriangle size={13} color="var(--cp-terracotta)" style={{ marginTop: 2, flexShrink: 0 }} aria-hidden="true" />}
              <span>{context.jdNotice}</span>
            </p>
          )}
        </div>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.4rem', alignItems: 'center' }}>
          {context.applyUrl && (
            <a
              href={context.applyUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="cp-btn cp-btn--ghost cp-btn--sm"
            >
              Original Posting
              <ExternalLink size={13} />
            </a>
          )}
          <Button variant="ghost" size="sm" onClick={onDismiss} aria-label="Dismiss job context">
            <X size={15} />
          </Button>
        </div>
      </div>

      {(context.matchedSkills?.length > 0 || context.missingSkills?.length > 0) && (
        <div className="cp-mod__form-grid" style={{ marginTop: '0.65rem' }}>
          <div>
            <strong style={{ fontSize: '0.78rem' }}>Matched Skills ({context.matchedSkills.length})</strong>
            <div className="cp-iv__chip-row" style={{ marginTop: '0.25rem' }}>
              {context.matchedSkills.length > 0
                ? context.matchedSkills.map((s) => <Badge key={s} tone="sage">{s}</Badge>)
                : <span className="cp-iv__kpi-sub">None detected</span>}
            </div>
          </div>
          <div>
            <strong style={{ fontSize: '0.78rem' }}>Missing Skills ({context.missingSkills.length})</strong>
            <div className="cp-iv__chip-row" style={{ marginTop: '0.25rem' }}>
              {context.missingSkills.length > 0
                ? context.missingSkills.map((s) => <Badge key={s} tone="terracotta">{s}</Badge>)
                : <span className="cp-iv__kpi-sub">None flagged</span>}
            </div>
          </div>
        </div>
      )}

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', marginTop: '0.75rem' }}>
        <Button variant="primary" size="sm" onClick={() => onChooseAction('ADAPTIVE')}>
          <Sparkles size={14} />
          Start Adaptive Interview
        </Button>
        <Button variant="secondary" size="sm" onClick={() => onChooseAction('TOPIC_PRACTICE')}>
          <Layers size={14} />
          Start Topic Practice
        </Button>
        <Button variant="secondary" size="sm" onClick={() => onChooseAction('PREP_PLAN')}>
          <CalendarPlus size={14} />
          Build Preparation Plan
        </Button>
      </div>
    </Card>
  );
}
