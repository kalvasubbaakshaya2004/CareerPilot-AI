import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ClipboardCopy,
  FileText,
  FileUp,
  GitCompareArrows,
  History,
  RefreshCw,
  Sparkles,
  Trash2,
  Upload,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { Input } from '../components/ui/Input';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import './ResumeStudioPage.css';

const ACCEPTED_EXTENSIONS = ['.pdf', '.docx', '.txt', '.md'];

function isSupportedResumeFile(file) {
  if (!file?.name) return false;
  const lower = file.name.toLowerCase();
  return ACCEPTED_EXTENSIONS.some((ext) => lower.endsWith(ext));
}

function scoreTone(score) {
  if (score >= 80) return 'sage';
  if (score >= 60) return 'peach';
  return 'terracotta';
}

function scoreRingStyle(score) {
  const pct = Math.max(0, Math.min(100, Number(score ?? 0)));
  const color = pct >= 80 ? '#5F8D68' : pct >= 60 ? '#E3A56C' : 'var(--cp-terracotta)';
  return { '--score-pct': pct, '--score-ring-color': color };
}

export function ResumeStudioPage() {
  const { profile } = useAuth();
  const toast = useToast();
  const fileInputRef = useRef(null);

  const [activeTab, setActiveTab] = useState('studio');
  const [resumes, setResumes] = useState([]);
  const [comparisons, setComparisons] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [selectedResumeId, setSelectedResumeId] = useState(null);
  const [selectedComparisonId, setSelectedComparisonId] = useState(null);

  // Upload & Paste States
  const [entryMode, setEntryMode] = useState('upload');
  const [dragActive, setDragActive] = useState(false);
  const [selectedFile, setSelectedFile] = useState(null);
  const [uploadTitle, setUploadTitle] = useState('');
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState('');

  const [pasteTitle, setPasteTitle] = useState('');
  const [pasteText, setPasteText] = useState('');
  const [pasteErrors, setPasteErrors] = useState({});
  const [savingText, setSavingText] = useState(false);

  // Delete & ATS Analysis States
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);
  const [analyzeTargetRole, setAnalyzeTargetRole] = useState(profile?.targetRoles?.[0] || '');
  const [analyzing, setAnalyzing] = useState(false);

  // JD Comparison Form States
  const [compareResumeId, setCompareResumeId] = useState('');
  const [compareJobId, setCompareJobId] = useState('');
  const [compareRole, setCompareRole] = useState(profile?.targetRoles?.[0] || '');
  const [compareCompany, setCompareCompany] = useState('');
  const [compareJd, setCompareJd] = useState('');
  const [compareError, setCompareError] = useState('');
  const [comparing, setComparing] = useState(false);
  const [latestComparison, setLatestComparison] = useState(null);

  const loadWorkspace = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [resumeList, comparisonList, jobList] = await Promise.all([
        apiClient.listResumes(),
        apiClient.listComparisons(),
        apiClient.listJobs().catch(() => []),
      ]);
      const safeResumes = Array.isArray(resumeList) ? resumeList : [];
      const safeComparisons = Array.isArray(comparisonList) ? comparisonList : [];
      const safeJobs = Array.isArray(jobList) ? jobList : [];

      setResumes(safeResumes);
      setComparisons(safeComparisons);
      setJobs(safeJobs);

      setSelectedResumeId((prev) =>
        prev && safeResumes.some((r) => r.id === prev) ? prev : safeResumes[0]?.id ?? null
      );
      setCompareResumeId((prev) =>
        prev && safeResumes.some((r) => String(r.id) === String(prev))
          ? prev
          : safeResumes[0]
          ? String(safeResumes[0].id)
          : ''
      );
      setSelectedComparisonId((prev) =>
        prev && safeComparisons.some((c) => c.id === prev)
          ? prev
          : safeComparisons[0]?.id ?? null
      );
    } catch (err) {
      setError(err?.message || 'Unable to load Resume Studio data right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadWorkspace();
  }, [loadWorkspace]);

  const selectedResume = useMemo(
    () => resumes.find((r) => r.id === selectedResumeId) || null,
    [resumes, selectedResumeId]
  );

  const selectedHistoryComparison = useMemo(
    () => comparisons.find((c) => c.id === selectedComparisonId) || null,
    [comparisons, selectedComparisonId]
  );

  const handleFilePicked = (file) => {
    setUploadError('');
    if (!file) return;
    if (!isSupportedResumeFile(file)) {
      setSelectedFile(null);
      setUploadError('Unsupported format. Please upload a .pdf, .docx, .txt, or .md file.');
      return;
    }
    setSelectedFile(file);
    if (!uploadTitle.trim()) {
      setUploadTitle(file.name.replace(/\.[^.]+$/, ''));
    }
  };

  const handleUploadSubmit = async (e) => {
    e.preventDefault();
    if (!selectedFile) {
      setUploadError('Choose a PDF, DOCX, TXT, or MD resume file first.');
      return;
    }
    setUploading(true);
    setUploadError('');
    try {
      const created = await apiClient.uploadResume(selectedFile, uploadTitle.trim());
      toast.success('Resume uploaded', `${created.title} is ready for preview and ATS evaluation.`);
      setSelectedFile(null);
      setUploadTitle('');
      if (fileInputRef.current) fileInputRef.current.value = '';
      await loadWorkspace();
      setSelectedResumeId(created.id);
      setCompareResumeId(String(created.id));
    } catch (err) {
      const msg = err?.message || 'Could not extract text from the uploaded resume.';
      setUploadError(msg);
      toast.error('Upload failed', msg);
    } finally {
      setUploading(false);
    }
  };

  const handleCreateTextResume = async (e) => {
    e.preventDefault();
    const errs = {};
    if (!pasteTitle.trim()) errs.title = 'Resume title is required.';
    if (pasteText.trim().length < 30) {
      errs.text = 'Resume text must be at least 30 characters.';
    }
    if (Object.keys(errs).length > 0) {
      setPasteErrors(errs);
      return;
    }

    setSavingText(true);
    setPasteErrors({});
    try {
      const created = await apiClient.createResumeText({
        title: pasteTitle.trim(),
        text: pasteText.trim(),
      });
      toast.success('Resume saved', `${created.title} added to your library.`);
      setPasteTitle('');
      setPasteText('');
      await loadWorkspace();
      setSelectedResumeId(created.id);
      setCompareResumeId(String(created.id));
    } catch (err) {
      if (err?.fieldErrors) setPasteErrors(err.fieldErrors);
      toast.error('Save failed', err?.message || 'Could not save resume text.');
    } finally {
      setSavingText(false);
    }
  };

  const handleAnalyzeResume = async () => {
    if (!selectedResume) return;
    setAnalyzing(true);
    try {
      const updated = await apiClient.analyzeResume(
        selectedResume.id,
        analyzeTargetRole.trim() || undefined
      );
      setResumes((prev) => prev.map((r) => (r.id === updated.id ? updated : r)));
      toast.success('ATS analysis complete', `Scored ${updated.atsScore ?? 0}/100.`);
    } catch (err) {
      toast.error('AI analysis failed', err?.message || 'AI providers could not analyze this resume.');
    } finally {
      setAnalyzing(false);
    }
  };

  const handleDeleteResume = async (resume) => {
    setDeletingId(resume.id);
    try {
      await apiClient.deleteResume(resume.id);
      setConfirmDeleteId(null);
      toast.info('Resume deleted', `${resume.title} removed.`);
      await loadWorkspace();
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete resume.');
    } finally {
      setDeletingId(null);
    }
  };

  const handleLinkedJobChange = (jobIdStr) => {
    setCompareJobId(jobIdStr);
    setCompareError('');
    if (!jobIdStr) return;
    const job = jobs.find((j) => String(j.id) === String(jobIdStr));
    if (!job) return;
    setCompareRole(job.roleTitle || '');
    setCompareCompany(job.company || '');
    if (job.jobDescription) {
      setCompareJd(job.jobDescription);
    }
  };

  const handleCompareSubmit = async (e) => {
    e.preventDefault();
    setCompareError('');

    if (!compareResumeId) {
      setCompareError('Select a resume from your library first.');
      return;
    }

    const linkedJob = jobs.find((j) => String(j.id) === String(compareJobId));
    const effectiveJd = compareJd.trim() || linkedJob?.jobDescription?.trim() || '';
    if (effectiveJd.length < 20) {
      setCompareError('Provide a job description of at least 20 characters (or pick a tracked job that has one).');
      return;
    }

    setComparing(true);
    try {
      const res = await apiClient.compareResumeWithJd({
        resumeId: Number(compareResumeId),
        jobApplicationId: compareJobId ? Number(compareJobId) : null,
        targetRole: compareRole.trim() || null,
        targetCompany: compareCompany.trim() || null,
        jobDescription: compareJd.trim() || null,
      });
      setLatestComparison(res);
      setComparisons((prev) => [res, ...prev.filter((item) => item.id !== res.id)]);
      setSelectedComparisonId(res.id);
      toast.success('JD comparison ready', `Match score: ${res.matchScore ?? 0}%`);
    } catch (err) {
      const msg = err?.message || 'Could not compare resume with job description.';
      setCompareError(msg);
      toast.error('Comparison failed', msg);
    } finally {
      setComparing(false);
    }
  };

  const handleCopyCoverLetter = async (text) => {
    if (!text) return;
    try {
      await navigator.clipboard?.writeText(text);
      toast.success('Copied', 'Cover letter points copied to clipboard.');
    } catch {
      toast.info('Copy unavailable', 'Select and copy the bullet points manually.');
    }
  };

  const renderComparisonDetails = (comp) => {
    if (!comp) return null;
    return (
      <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
        <div className="cp-resume__score-banner">
          <div
            className="cp-resume__score-circle"
            style={scoreRingStyle(comp.matchScore)}
            aria-label={`Match score ${comp.matchScore} percent`}
          >
            <div className="cp-resume__score-inner">
              <span style={{ fontFamily: 'var(--font-display)', fontWeight: 800, fontSize: '1.25rem', lineHeight: 1 }}>
                {comp.matchScore ?? 0}%
              </span>
              <span style={{ fontSize: '0.68rem', color: 'var(--text-muted)' }}>Match</span>
            </div>
          </div>
          <div style={{ minWidth: 0, flex: 1 }}>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.45rem', alignItems: 'center' }}>
              <Badge tone={scoreTone(comp.matchScore ?? 0)}>
                {comp.targetRole || 'Role Comparison'}
                {comp.targetCompany ? ` @ ${comp.targetCompany}` : ''}
              </Badge>
              <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                Resume: {comp.resumeTitle}
              </span>
            </div>
            <p style={{ fontSize: '0.88rem', marginTop: '0.45rem' }}>{comp.summary}</p>
          </div>
        </div>

        <div className="cp-resume__feedback-cols">
          <div className="cp-resume__list-card">
            <strong style={{ fontSize: '0.88rem' }}>Matched Skills</strong>
            <div className="cp-resume__chip-row" style={{ marginTop: '0.5rem' }}>
              {(comp.matchedSkills || []).length > 0 ? (
                comp.matchedSkills.map((skill) => (
                  <Badge key={skill} tone="sage">
                    {skill}
                  </Badge>
                ))
              ) : (
                <span style={{ fontSize: '0.83rem', color: 'var(--text-muted)' }}>None detected</span>
              )}
            </div>
          </div>

          <div className="cp-resume__list-card">
            <strong style={{ fontSize: '0.88rem' }}>Missing Skills</strong>
            <div className="cp-resume__chip-row" style={{ marginTop: '0.5rem' }}>
              {(comp.missingSkills || []).length > 0 ? (
                comp.missingSkills.map((skill) => (
                  <Badge key={skill} tone="terracotta">
                    {skill}
                  </Badge>
                ))
              ) : (
                <span style={{ fontSize: '0.83rem', color: 'var(--text-muted)' }}>No major gaps detected</span>
              )}
            </div>
          </div>
        </div>

        <div className="cp-resume__feedback-cols">
          <div className="cp-resume__list-card">
            <strong style={{ fontSize: '0.88rem' }}>Keyword Gaps</strong>
            <ul>
              {(comp.keywordGaps || []).map((gap, i) => (
                <li key={i}>{gap}</li>
              ))}
            </ul>
          </div>
          <div className="cp-resume__list-card">
            <strong style={{ fontSize: '0.88rem' }}>Tailoring Advice</strong>
            <ul>
              {(comp.tailoringAdvice || []).map((tip, i) => (
                <li key={i}>{tip}</li>
              ))}
            </ul>
          </div>
        </div>

        {comp.coverLetterPoints && (
          <div className="cp-resume__list-card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.4rem' }}>
              <strong style={{ fontSize: '0.88rem' }}>Cover Letter Talking Points</strong>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => handleCopyCoverLetter(comp.coverLetterPoints)}
              >
                <ClipboardCopy size={14} />
                Copy
              </Button>
            </div>
            <p style={{ whiteSpace: 'pre-wrap', fontSize: '0.87rem' }}>{comp.coverLetterPoints}</p>
          </div>
        )}
      </div>
    );
  };

  return (
    <PageTransition>
      <div className="cp-resume">
        {/* Header */}
        <Card variant="lavender">
          <div className="cp-resume__hero">
            <div>
              <Badge tone="lavender">ATS Evaluation &amp; JD Matching</Badge>
              <h1 style={{ fontSize: 'clamp(1.5rem, 2.3vw, 1.95rem)', marginTop: '0.45rem' }}>
                Resume Studio
              </h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '64ch' }}>
                Upload PDF, DOCX, or TXT resumes, inspect extracted text, run multi-provider AI ATS scoring, and tailor for specific job descriptions.
              </p>
            </div>
            <Button variant="secondary" size="sm" onClick={loadWorkspace} disabled={loading}>
              <RefreshCw size={15} />
              Refresh
            </Button>
          </div>
        </Card>

        {/* Sub-Navigation Tabs */}
        <div className="cp-resume__tabs" role="tablist" aria-label="Resume Studio sections">
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'studio'}
            className={`cp-resume__tab ${activeTab === 'studio' ? 'cp-resume__tab--active' : ''}`}
            onClick={() => setActiveTab('studio')}
          >
            <FileText size={15} />
            Library &amp; ATS ({resumes.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'compare'}
            className={`cp-resume__tab ${activeTab === 'compare' ? 'cp-resume__tab--active' : ''}`}
            onClick={() => setActiveTab('compare')}
          >
            <GitCompareArrows size={15} />
            Resume vs. JD
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'history'}
            className={`cp-resume__tab ${activeTab === 'history' ? 'cp-resume__tab--active' : ''}`}
            onClick={() => setActiveTab('history')}
          >
            <History size={15} />
            Comparison History ({comparisons.length})
          </button>
        </div>

        {loading ? (
          <div className="cp-resume__studio-grid" aria-label="Loading Resume Studio">
            <Card>
              <Skeleton width="60%" height="1.2rem" />
              <div style={{ marginTop: 12 }}>
                <Skeleton width="100%" height="160px" />
              </div>
            </Card>
            <Card>
              <Skeleton width="45%" height="1.4rem" />
              <div style={{ marginTop: 12 }}>
                <Skeleton width="100%" height="260px" />
              </div>
            </Card>
          </div>
        ) : error ? (
          <Card variant="elevated" role="alert">
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
              <AlertCircle size={20} color="var(--cp-terracotta)" aria-hidden="true" />
              <h2>Could not load Resume Studio</h2>
            </div>
            <p style={{ marginBottom: '0.9rem' }}>{error}</p>
            <Button variant="primary" onClick={loadWorkspace}>
              <RefreshCw size={15} />
              Retry
            </Button>
          </Card>
        ) : activeTab === 'studio' ? (
          <div className="cp-resume__studio-grid">
            {/* Left Column: Add Resume + Saved Resumes */}
            <div className="cp-resume__sidebar-stack">
              <Card variant="elevated">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.85rem' }}>
                  <h2 style={{ fontSize: '1.05rem' }}>Add Resume</h2>
                  <div style={{ display: 'inline-flex', flexWrap: 'wrap', gap: '0.35rem' }}>
                    <Button
                      variant={entryMode === 'upload' ? 'soft' : 'ghost'}
                      size="sm"
                      onClick={() => setEntryMode('upload')}
                    >
                      Upload File
                    </Button>
                    <Button
                      variant={entryMode === 'paste' ? 'soft' : 'ghost'}
                      size="sm"
                      onClick={() => setEntryMode('paste')}
                    >
                      Paste Text
                    </Button>
                  </div>
                </div>

                {entryMode === 'upload' ? (
                  <form onSubmit={handleUploadSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '0.8rem' }}>
                    <div
                      className={`cp-dropzone ${dragActive ? 'cp-dropzone--active' : ''}`}
                      onClick={() => fileInputRef.current?.click()}
                      onDragOver={(e) => {
                        e.preventDefault();
                        setDragActive(true);
                      }}
                      onDragLeave={() => setDragActive(false)}
                      onDrop={(e) => {
                        e.preventDefault();
                        setDragActive(false);
                        handleFilePicked(e.dataTransfer.files?.[0]);
                      }}
                    >
                      <Upload size={22} color="var(--cp-terracotta)" aria-hidden="true" />
                      <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>
                        {selectedFile ? selectedFile.name : 'Choose or drop PDF, DOCX, or TXT'}
                      </div>
                      <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                        Supported: .pdf, .docx, .txt, .md
                      </span>
                      <input
                        ref={fileInputRef}
                        type="file"
                        accept=".pdf,.docx,.txt,.md"
                        aria-label="Upload resume file"
                        className="sr-only"
                        onChange={(e) => handleFilePicked(e.target.files?.[0])}
                      />
                    </div>

                    <Input
                      label="Resume Title (optional)"
                      value={uploadTitle}
                      onChange={(e) => setUploadTitle(e.target.value)}
                      placeholder="e.g. Java Backend Resume 2026"
                    />

                    {uploadError && (
                      <div role="alert" style={{ fontSize: '0.83rem', color: 'var(--status-danger-text)' }}>
                        {uploadError}
                      </div>
                    )}

                    <Button type="submit" variant="primary" loading={uploading}>
                      <FileUp size={16} />
                      Upload &amp; Extract Resume
                    </Button>
                  </form>
                ) : (
                  <form onSubmit={handleCreateTextResume} style={{ display: 'flex', flexDirection: 'column', gap: '0.8rem' }}>
                    <Input
                      label="Resume Title *"
                      value={pasteTitle}
                      onChange={(e) => setPasteTitle(e.target.value)}
                      error={pasteErrors.title}
                      placeholder="e.g. Full-Stack Resume"
                    />
                    <div className="cp-field">
                      <label htmlFor="paste-resume-text" className="cp-field__label">
                        Resume Text * (min 30 characters)
                      </label>
                      <textarea
                        id="paste-resume-text"
                        className="cp-resume__textarea"
                        style={{ minHeight: 140 }}
                        value={pasteText}
                        onChange={(e) => setPasteText(e.target.value)}
                        placeholder="Paste your resume summary, experience, skills, and projects..."
                      />
                      {pasteErrors.text && (
                        <span className="cp-field__error">{pasteErrors.text}</span>
                      )}
                    </div>
                    <Button type="submit" variant="primary" loading={savingText}>
                      Save Text Resume
                    </Button>
                  </form>
                )}
              </Card>

              <Card variant="elevated">
                <h2 style={{ fontSize: '1.05rem', marginBottom: '0.75rem' }}>Your Resume Library</h2>
                {resumes.length === 0 ? (
                  <p style={{ fontSize: '0.86rem' }}>No resumes saved yet. Upload or paste one above.</p>
                ) : (
                  <div className="cp-resume__list">
                    {resumes.map((resume) => (
                      <button
                        key={resume.id}
                        type="button"
                        className={`cp-resume__item ${
                          resume.id === selectedResumeId ? 'cp-resume__item--active' : ''
                        }`}
                        onClick={() => {
                          setSelectedResumeId(resume.id);
                          setConfirmDeleteId(null);
                        }}
                      >
                        <div style={{ minWidth: 0 }}>
                          <div style={{ fontWeight: 700, fontSize: '0.9rem', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                            {resume.title}
                          </div>
                          <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                            {resume.fileName || 'Text entry'}
                          </div>
                        </div>
                        <Badge tone={resume.atsScore != null ? scoreTone(resume.atsScore) : 'peach'}>
                          {resume.atsScore != null ? `ATS ${resume.atsScore}` : 'Not analyzed'}
                        </Badge>
                      </button>
                    ))}
                  </div>
                )}
              </Card>
            </div>

            {/* Right Column: Selected Resume Workspace */}
            <div>
              {selectedResume ? (
                <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '1.15rem' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '0.75rem' }}>
                    <div>
                      <Badge tone="peach">{selectedResume.fileName || 'Resume Document'}</Badge>
                      <h2 style={{ fontSize: '1.3rem', marginTop: '0.45rem' }}>{selectedResume.title}</h2>
                      <p style={{ fontSize: '0.82rem', color: 'var(--text-muted)', marginTop: 2 }}>
                        {selectedResume.extractedText?.length || 0} extracted characters
                        {selectedResume.analyzedAt ? ` · Last analyzed ${new Date(selectedResume.analyzedAt).toLocaleString()}` : ''}
                      </p>
                    </div>

                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', alignItems: 'center' }}>
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => {
                          setCompareResumeId(String(selectedResume.id));
                          setActiveTab('compare');
                        }}
                      >
                        <GitCompareArrows size={14} />
                        Compare with JD
                      </Button>

                      {confirmDeleteId === selectedResume.id ? (
                        <>
                          <Button variant="ghost" size="sm" onClick={() => setConfirmDeleteId(null)}>
                            Cancel
                          </Button>
                          <Button
                            variant="primary"
                            size="sm"
                            loading={deletingId === selectedResume.id}
                            onClick={() => handleDeleteResume(selectedResume)}
                          >
                            Confirm Delete
                          </Button>
                        </>
                      ) : (
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => setConfirmDeleteId(selectedResume.id)}
                          aria-label={`Delete resume ${selectedResume.title}`}
                        >
                          <Trash2 size={14} />
                          Delete
                        </Button>
                      )}
                    </div>
                  </div>

                  {/* AI ATS Analysis Runner */}
                  <div
                    style={{
                      display: 'flex',
                      flexWrap: 'wrap',
                      gap: '0.75rem',
                      alignItems: 'flex-end',
                      padding: '0.95rem',
                      borderRadius: 'var(--radius-md)',
                      background: 'var(--bg-subtle)',
                    }}
                  >
                    <div style={{ flex: '1 1 200px', minWidth: 0 }}>
                      <Input
                        label="Target Role for ATS Evaluation (optional)"
                        value={analyzeTargetRole}
                        onChange={(e) => setAnalyzeTargetRole(e.target.value)}
                        placeholder="e.g. Junior Java Backend Developer"
                      />
                    </div>
                    <Button variant="primary" onClick={handleAnalyzeResume} loading={analyzing}>
                      <Sparkles size={16} />
                      {selectedResume.atsScore != null ? 'Re-run ATS Analysis' : 'Analyze with AI'}
                    </Button>
                  </div>

                  {/* ATS Output */}
                  {selectedResume.atsScore != null ? (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '0.95rem' }}>
                      <div className="cp-resume__score-banner">
                        <div
                          className="cp-resume__score-circle"
                          style={scoreRingStyle(selectedResume.atsScore)}
                          aria-label={`ATS score ${selectedResume.atsScore} out of 100`}
                        >
                          <div className="cp-resume__score-inner">
                            <span style={{ fontFamily: 'var(--font-display)', fontWeight: 800, fontSize: '1.3rem', lineHeight: 1 }}>
                              {selectedResume.atsScore}
                            </span>
                            <span style={{ fontSize: '0.66rem', color: 'var(--text-muted)' }}>ATS / 100</span>
                          </div>
                        </div>
                        <div style={{ minWidth: 0, flex: 1 }}>
                          <Badge tone={scoreTone(selectedResume.atsScore)}>AI ATS Assessment</Badge>
                          <p style={{ fontSize: '0.88rem', marginTop: '0.4rem' }}>{selectedResume.aiSummary}</p>
                        </div>
                      </div>

                      {selectedResume.extractedSkills?.length > 0 && (
                        <div>
                          <strong style={{ fontSize: '0.86rem' }}>Detected Skills</strong>
                          <div className="cp-resume__chip-row" style={{ marginTop: '0.45rem' }}>
                            {selectedResume.extractedSkills.map((skill) => (
                              <Badge key={skill} tone="lavender">
                                {skill}
                              </Badge>
                            ))}
                          </div>
                        </div>
                      )}

                      <div className="cp-resume__feedback-cols">
                        <div className="cp-resume__list-card">
                          <strong style={{ fontSize: '0.88rem' }}>Strengths</strong>
                          <ul>
                            {(selectedResume.strengths || []).map((item, idx) => (
                              <li key={idx}>{item}</li>
                            ))}
                          </ul>
                        </div>
                        <div className="cp-resume__list-card">
                          <strong style={{ fontSize: '0.88rem' }}>Weaknesses &amp; Gaps</strong>
                          <ul>
                            {(selectedResume.weaknesses || []).map((item, idx) => (
                              <li key={idx}>{item}</li>
                            ))}
                          </ul>
                        </div>
                      </div>

                      <div className="cp-resume__list-card">
                        <strong style={{ fontSize: '0.88rem' }}>Actionable Improvements</strong>
                        <ul>
                          {(selectedResume.suggestions || []).map((item, idx) => (
                            <li key={idx}>{item}</li>
                          ))}
                        </ul>
                      </div>
                    </div>
                  ) : (
                    <div className="cp-resume__list-card">
                      <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <CheckCircle2 size={17} color="var(--cp-terracotta)" aria-hidden="true" />
                        <strong>Ready for AI ATS Analysis</strong>
                      </div>
                      <p style={{ fontSize: '0.86rem', marginTop: '0.3rem' }}>
                        Click &ldquo;Analyze with AI&rdquo; above to get an ATS score, extracted skills, and tailored improvement points.
                      </p>
                    </div>
                  )}

                  {/* Extracted Resume Preview */}
                  <div>
                    <h3 style={{ fontSize: '0.96rem', marginBottom: '0.5rem' }}>Extracted Resume Preview</h3>
                    <div className="cp-resume__preview-box">{selectedResume.extractedText}</div>
                  </div>
                </Card>
              ) : (
                <EmptyState
                  title="No resume selected yet"
                  description="Upload a PDF, DOCX, or TXT file—or paste your resume text—to preview content and run AI ATS analysis."
                />
              )}
            </div>
          </div>
        ) : activeTab === 'compare' ? (
          <div className="cp-resume__compare-grid">
            <Card variant="elevated">
              <h2 style={{ fontSize: '1.12rem', marginBottom: '0.35rem' }}>Compare Resume with Job Description</h2>
              <p style={{ fontSize: '0.86rem', marginBottom: '1rem' }}>
                Select a resume and either link a saved application or paste a job description to see match score and tailoring advice.
              </p>

              {resumes.length === 0 ? (
                <EmptyState
                  title="Upload a resume first"
                  description="You need at least one saved resume in your library before comparing with a job description."
                  actionLabel="Go to Resume Library"
                  onAction={() => setActiveTab('studio')}
                />
              ) : (
                <form onSubmit={handleCompareSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '0.9rem' }}>
                  <div className="cp-field">
                    <label htmlFor="compare-resume-select" className="cp-field__label">
                      Select Resume *
                    </label>
                    <select
                      id="compare-resume-select"
                      className="cp-resume__select"
                      value={compareResumeId}
                      onChange={(e) => setCompareResumeId(e.target.value)}
                    >
                      {resumes.map((r) => (
                        <option key={r.id} value={r.id}>
                          {r.title}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="cp-field">
                    <label htmlFor="compare-job-select" className="cp-field__label">
                      Link Tracked Job Application (optional)
                    </label>
                    <select
                      id="compare-job-select"
                      className="cp-resume__select"
                      value={compareJobId}
                      onChange={(e) => handleLinkedJobChange(e.target.value)}
                    >
                      <option value="">Manual Job Description Entry</option>
                      {jobs.map((j) => (
                        <option key={j.id} value={j.id}>
                          {j.roleTitle} — {j.company}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="cp-resume__form-grid">
                    <Input
                      label="Target Role"
                      value={compareRole}
                      onChange={(e) => setCompareRole(e.target.value)}
                      placeholder="e.g. Backend Engineer"
                    />
                    <Input
                      label="Target Company"
                      value={compareCompany}
                      onChange={(e) => setCompareCompany(e.target.value)}
                      placeholder="e.g. Stripe"
                    />
                  </div>

                  <div className="cp-field">
                    <label htmlFor="compare-jd-textarea" className="cp-field__label">
                      Job Description * (min 20 characters)
                    </label>
                    <textarea
                      id="compare-jd-textarea"
                      className="cp-resume__textarea"
                      style={{ minHeight: 150 }}
                      value={compareJd}
                      onChange={(e) => setCompareJd(e.target.value)}
                      placeholder="Paste responsibilities, required stack, and qualifications..."
                    />
                  </div>

                  {compareError && (
                    <div role="alert" style={{ fontSize: '0.84rem', color: 'var(--status-danger-text)' }}>
                      {compareError}
                    </div>
                  )}

                  <Button type="submit" variant="primary" loading={comparing}>
                    <Sparkles size={16} />
                    Compare Resume &amp; JD
                  </Button>
                </form>
              )}
            </Card>

            <Card variant="elevated">
              <h2 style={{ fontSize: '1.12rem', marginBottom: '0.85rem' }}>Comparison Analysis</h2>
              {latestComparison ? (
                renderComparisonDetails(latestComparison)
              ) : (
                <EmptyState
                  title="Run a JD comparison"
                  description="Your match score, missing skills, keyword gaps, and cover letter talking points will appear here."
                />
              )}
            </Card>
          </div>
        ) : (
          /* Comparison History Tab */
          comparisons.length === 0 ? (
            <EmptyState
              title="No comparisons recorded yet"
              description="Compare a resume against a job description to build your tailoring history."
              actionLabel="Compare Resume & JD"
              onAction={() => setActiveTab('compare')}
            />
          ) : (
            <div className="cp-resume__history-grid">
              <Card variant="elevated">
                <h2 style={{ fontSize: '1.05rem', marginBottom: '0.75rem' }}>Past Comparisons</h2>
                <div className="cp-resume__list">
                  {comparisons.map((comp) => (
                    <button
                      key={comp.id}
                      type="button"
                      className={`cp-resume__item ${
                        comp.id === selectedComparisonId ? 'cp-resume__item--active' : ''
                      }`}
                      onClick={() => setSelectedComparisonId(comp.id)}
                    >
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>
                          {comp.targetRole || 'Role Comparison'}
                        </div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                          {comp.targetCompany ? `${comp.targetCompany} · ` : ''}
                          {comp.resumeTitle}
                        </div>
                      </div>
                      <Badge tone={scoreTone(comp.matchScore ?? 0)}>{comp.matchScore ?? 0}%</Badge>
                    </button>
                  ))}
                </div>
              </Card>

              <Card variant="elevated">
                <h2 style={{ fontSize: '1.12rem', marginBottom: '0.85rem' }}>Comparison Report</h2>
                {selectedHistoryComparison ? (
                  renderComparisonDetails(selectedHistoryComparison)
                ) : (
                  <p>Select a comparison from the left list.</p>
                )}
              </Card>
            </div>
          )
        )}
      </div>
    </PageTransition>
  );
}
