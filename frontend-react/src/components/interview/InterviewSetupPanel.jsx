import { Info, Plus, ShieldCheck } from 'lucide-react';
import { Button } from '../ui/Button';
import { Badge, Card } from '../ui/Card';
import { Input } from '../ui/Input';
import { formatEducationSummary } from '../../utils/dashboardMetrics';

const DIFFICULTY_LABELS = {
  FRESHER: 'Fresher (0 yrs)',
  JUNIOR: 'Junior (0–2 yrs)',
  MID: 'Mid-Level',
  SENIOR: 'Senior',
};

const FOCUS_AREAS = [
  { value: 'MIXED', label: 'Mixed (Tech + Behavioral)' },
  { value: 'TECHNICAL', label: 'Core Technical Stack' },
  { value: 'DSA', label: 'DSA & Problem Solving' },
  { value: 'SYSTEM_DESIGN', label: 'System Design' },
  { value: 'BEHAVIORAL', label: 'Behavioral & STAR' },
];

export function InterviewSetupPanel({
  catalog,
  resumes,
  jobs,
  groundingPreview,
  previewLoading,
  previewError,
  formState,
  onFieldChange,
  onSelectMode,
  onSelectRoleTrack,
  onToggleTopic,
  onToggleFormat,
  onSelectLinkedJob,
  onSubmit,
  creating,
  formError,
}) {
  const {
    mode,
    resumeId,
    jobApplicationId,
    roleTrack,
    companyCategory,
    targetRole,
    company,
    difficulty,
    focusArea,
    questionCount,
    maxFollowUpsPerQuestion,
    selectedTopics,
    selectedFormats,
    jobDescription,
  } = formState;

  const activeTrack =
    catalog.roleTracks.find((t) => t.code === roleTrack) || catalog.roleTracks[catalog.roleTracks.length - 1];
  const activeArchetype =
    catalog.companyArchetypes.find((a) => a.code === companyCategory) || catalog.companyArchetypes[0];

  const countOptions = mode === 'BATCH' ? [3, 4, 5, 6, 8] : [2, 3, 4, 5, 6, 8];

  return (
    <Card variant="elevated">
      <h2 style={{ fontSize: '1.08rem', marginBottom: '0.65rem' }}>Configure Interview Session</h2>

      {/* Mode Selector */}
      <div className="cp-iv__mode-tabs" role="radiogroup" aria-label="Interview mode">
        {catalog.modes.map((m) => (
          <button
            key={m.code}
            type="button"
            role="radio"
            aria-checked={mode === m.code}
            className={`cp-iv__mode-btn ${mode === m.code ? 'cp-iv__mode-btn--active' : ''}`}
            onClick={() => onSelectMode(m.code)}
          >
            <span className="cp-iv__mode-title">{m.label}</span>
            <span className="cp-iv__mode-sub">{m.description}</span>
          </button>
        ))}
      </div>

      <form onSubmit={onSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '0.8rem', marginTop: '0.9rem' }}>
        <div className="cp-field">
          <label htmlFor="interview-resume-select" className="cp-field__label">
            Ground with Resume (optional)
          </label>
          <select
            id="interview-resume-select"
            className="cp-mod__select"
            value={resumeId}
            onChange={(e) => onFieldChange('resumeId', e.target.value)}
          >
            <option value="">No resume (role &amp; profile only)</option>
            {resumes.map((r) => (
              <option key={r.id} value={r.id}>
                {r.title || r.fileName || `Resume #${r.id}`}
              </option>
            ))}
          </select>
        </div>

        {/* Grounding Preview */}
        <div className="cp-iv__grounding-box" aria-live="polite">
          <div className="cp-iv__grounding-header">
            <span className="cp-iv__grounding-label">Grounding Context Preview</span>
            {groundingPreview?.piiRedacted && (
              <Badge tone="sage">
                <ShieldCheck size={12} style={{ marginRight: 4 }} aria-hidden="true" />
                PII Redacted
              </Badge>
            )}
          </div>
          {previewLoading ? (
            <span>Loading context preview...</span>
          ) : previewError ? (
            <span style={{ color: 'var(--cp-terracotta)' }}>{previewError}</span>
          ) : groundingPreview ? (
            <>
              {groundingPreview.sourcesUsed?.length > 0 ? (
                <div className="cp-iv__chip-row">
                  {groundingPreview.sourcesUsed.map((src) => (
                    <span key={src} className="cp-iv__mini-chip">
                      {src}
                    </span>
                  ))}
                </div>
              ) : (
                <span>No resume or profile data found yet — questions will use your target role and JD.</span>
              )}
              {formatEducationSummary(groundingPreview.educationIncluded) && (
                <div>
                  <strong>Education:</strong> {formatEducationSummary(groundingPreview.educationIncluded)}
                </div>
              )}
              {groundingPreview.skillsIncluded?.length > 0 && (
                <div>
                  <strong>Skills ({groundingPreview.skillsIncluded.length}):</strong>{' '}
                  {groundingPreview.skillsIncluded.slice(0, 8).join(', ')}
                  {groundingPreview.skillsIncluded.length > 8 ? '…' : ''}
                </div>
              )}
              {groundingPreview.projectsIncluded?.length > 0 && (
                <div>
                  <strong>Projects ({groundingPreview.projectsIncluded.length}):</strong>{' '}
                  {groundingPreview.projectsIncluded.slice(0, 2).join('; ')}
                  {groundingPreview.projectsIncluded.length > 2 ? '…' : ''}
                </div>
              )}
              {groundingPreview.internshipsIncluded?.length > 0 && (
                <div>
                  <strong>Internships ({groundingPreview.internshipsIncluded.length}):</strong>{' '}
                  {groundingPreview.internshipsIncluded.slice(0, 2).join('; ')}
                  {groundingPreview.internshipsIncluded.length > 2 ? '…' : ''}
                </div>
              )}
            </>
          ) : (
            <span>Select a resume to preview extracted skills, projects, and education.</span>
          )}
        </div>

        <div className="cp-iv__disclosure" role="note">
          <Info size={15} className="cp-iv__disclosure-icon" aria-hidden="true" />
          <span>
            {groundingPreview?.externalAiDisclosure ||
              'Minimized, PII-redacted excerpts from your selected resume, profile education/skills, job description, and typed answer are sent to your configured external AI provider (Groq, OpenRouter, or Gemini). Email, phone numbers, URLs, and full name are stripped before transfer.'}
          </span>
        </div>

        <div className="cp-field">
          <label htmlFor="interview-job-select" className="cp-field__label">
            Link Saved Job (optional)
          </label>
          <select
            id="interview-job-select"
            className="cp-mod__select"
            value={jobApplicationId}
            onChange={(e) => onSelectLinkedJob(e.target.value)}
          >
            <option value="">Custom Target Role</option>
            {jobs.map((j) => (
              <option key={j.id} value={j.id}>
                {j.roleTitle} — {j.company}
              </option>
            ))}
          </select>
        </div>

        <div className="cp-field">
          <label htmlFor="interview-role-track" className="cp-field__label">
            Role Track
          </label>
          <select
            id="interview-role-track"
            className="cp-mod__select"
            value={roleTrack}
            onChange={(e) => onSelectRoleTrack(e.target.value)}
          >
            {catalog.roleTracks.map((t) => (
              <option key={t.code} value={t.code}>
                {t.label}
              </option>
            ))}
          </select>
        </div>

        <Input
          label="Target Role *"
          value={targetRole}
          onChange={(e) => onFieldChange('targetRole', e.target.value, true)}
          error={formError}
          placeholder="e.g. Junior Java Backend Developer"
        />

        <div className="cp-mod__form-grid">
          <div className="cp-field">
            <label htmlFor="interview-company-cat" className="cp-field__label">
              Company Type
            </label>
            <select
              id="interview-company-cat"
              className="cp-mod__select"
              value={companyCategory}
              onChange={(e) => onFieldChange('companyCategory', e.target.value)}
            >
              {catalog.companyArchetypes.map((c) => (
                <option key={c.code} value={c.code}>
                  {c.label}
                </option>
              ))}
            </select>
          </div>
          <Input
            label="Target Company (optional)"
            value={company}
            onChange={(e) => onFieldChange('company', e.target.value)}
            placeholder="e.g. TCS, Razorpay, Bosch"
          />
        </div>

        <p className="cp-iv__micro-note">
          <strong>{activeArchetype?.label}:</strong> {activeArchetype?.focusDescription}{' '}
          {catalog.companyDisclaimer}
        </p>

        {/* Topic Chips */}
        {activeTrack?.topics?.length > 0 && (
          <div className="cp-field">
            <span className="cp-field__label">
              Topics (optional — defaults to track rotation)
            </span>
            <div className="cp-iv__select-chips" role="group" aria-label="Select topics">
              {activeTrack.topics.map((topic) => {
                const active = selectedTopics.includes(topic);
                return (
                  <button
                    key={topic}
                    type="button"
                    aria-pressed={active}
                    className={`cp-iv__chip-btn ${active ? 'cp-iv__chip-btn--active' : ''}`}
                    onClick={() => onToggleTopic(topic)}
                  >
                    {topic}
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {/* Question Formats */}
        <div className="cp-field">
          <span className="cp-field__label">
            Question Formats (MCQ graded deterministically, no AI call)
          </span>
          <div className="cp-iv__select-chips" role="group" aria-label="Select question formats">
            {catalog.questionFormats.map((fmt) => {
              const active = selectedFormats.includes(fmt.code);
              return (
                <button
                  key={fmt.code}
                  type="button"
                  aria-pressed={active}
                  title={fmt.description}
                  className={`cp-iv__chip-btn ${active ? 'cp-iv__chip-btn--active' : ''}`}
                  onClick={() => onToggleFormat(fmt.code)}
                >
                  {fmt.label}
                  {fmt.deterministicGrading ? ' ★' : ''}
                </button>
              );
            })}
          </div>
        </div>

        <div className="cp-mod__form-grid">
          <div className="cp-field">
            <label htmlFor="interview-difficulty" className="cp-field__label">
              {mode === 'ADAPTIVE' ? 'Starting Difficulty' : 'Difficulty'}
            </label>
            <select
              id="interview-difficulty"
              className="cp-mod__select"
              value={difficulty}
              onChange={(e) => onFieldChange('difficulty', e.target.value)}
            >
              {(catalog.difficultyLevels || ['FRESHER', 'JUNIOR', 'MID', 'SENIOR']).map((d) => (
                <option key={d} value={d}>
                  {DIFFICULTY_LABELS[d] || d}
                </option>
              ))}
            </select>
          </div>
          <div className="cp-field">
            <label htmlFor="interview-focus" className="cp-field__label">
              Focus Area
            </label>
            <select
              id="interview-focus"
              className="cp-mod__select"
              value={focusArea}
              onChange={(e) => onFieldChange('focusArea', e.target.value)}
            >
              {FOCUS_AREAS.map((f) => (
                <option key={f.value} value={f.value}>
                  {f.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="cp-mod__form-grid">
          <div className="cp-field">
            <label htmlFor="interview-count" className="cp-field__label">
              {mode === 'ADAPTIVE' ? 'Core Questions Target' : 'Questions in Session'}
            </label>
            <select
              id="interview-count"
              className="cp-mod__select"
              value={questionCount}
              onChange={(e) => onFieldChange('questionCount', Number(e.target.value))}
            >
              {countOptions.map((cnt) => (
                <option key={cnt} value={cnt}>
                  {cnt} questions
                </option>
              ))}
            </select>
          </div>

          {mode === 'ADAPTIVE' && (
            <div className="cp-field">
              <label htmlFor="interview-followups" className="cp-field__label">
                Max Follow-Ups / Q
              </label>
              <select
                id="interview-followups"
                className="cp-mod__select"
                value={maxFollowUpsPerQuestion}
                onChange={(e) => onFieldChange('maxFollowUpsPerQuestion', Number(e.target.value))}
              >
                <option value={0}>0 (No follow-ups)</option>
                <option value={1}>1 (Recommended)</option>
                <option value={2}>2 (Deep probe)</option>
              </select>
            </div>
          )}
        </div>

        <div className="cp-field">
          <label htmlFor="interview-jd" className="cp-field__label">
            Job Context / JD (optional)
          </label>
          <textarea
            id="interview-jd"
            className="cp-mod__textarea"
            style={{ minHeight: 68 }}
            value={jobDescription}
            onChange={(e) => onFieldChange('jobDescription', e.target.value)}
            placeholder="Paste key tech stack or role expectations..."
          />
        </div>

        <Button type="submit" variant="primary" loading={creating} disabled={creating}>
          <Plus size={16} />
          {mode === 'ADAPTIVE' ? 'Start Adaptive Interview' : 'Generate Interview Session'}
        </Button>
      </form>
    </Card>
  );
}
