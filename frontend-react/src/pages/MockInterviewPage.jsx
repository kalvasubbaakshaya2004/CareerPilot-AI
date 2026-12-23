import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  ArrowRight,
  Award,
  BarChart3,
  CalendarPlus,
  ChevronDown,
  ChevronUp,
  CornerDownRight,
  Flag,
  HelpCircle,
  History,
  Layers,
  Lightbulb,
  Mic,
  Play,
  RefreshCw,
  Send,
  Sparkles,
  Trash2,
  TrendingUp,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { EvaluationResultPanel } from '../components/interview/EvaluationResultPanel';
import { InterviewSetupPanel } from '../components/interview/InterviewSetupPanel';
import { JobHandoffBanner } from '../components/interview/JobHandoffBanner';
import { QuestionArtifactView } from '../components/interview/QuestionArtifactView';
import { SessionReportPanel } from '../components/interview/SessionReportPanel';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import { formatEducationSummary } from '../utils/dashboardMetrics';
import './ModulePages.css';
import './MockInterviewPage.css';

const InterviewAnalyticsPanel = lazy(() =>
  import('../components/interview/InterviewAnalyticsPanel').then((m) => ({
    default: m.InterviewAnalyticsPanel,
  }))
);
const PrepPlansPanel = lazy(() =>
  import('../components/interview/PrepPlansPanel').then((m) => ({
    default: m.PrepPlansPanel,
  }))
);

const FALLBACK_CATALOG = {
  modes: [
    {
      code: 'ADAPTIVE',
      label: 'Adaptive Mock Interview',
      description: 'One question at a time with contextual follow-ups, progressive hints, and dynamic difficulty adjustment.',
    },
    {
      code: 'TOPIC_PRACTICE',
      label: 'Topic & Format Practice',
      description: 'Focused drills on selected topics and formats (MCQs, Coding, SQL, Debugging, Scenario, HR, ECE/Embedded).',
    },
    {
      code: 'BATCH',
      label: 'Batch Interview',
      description: 'Classic multi-question session generated upfront.',
    },
  ],
  difficultyLevels: ['FRESHER', 'JUNIOR', 'MID', 'SENIOR'],
  roleTracks: [
    {
      code: 'CUSTOM',
      label: 'Custom Role',
      defaultRoleTitle: '',
      topics: ['Core Fundamentals', 'Practical Projects', 'Problem Solving', 'Debugging'],
      recommendedFormats: ['CONCEPTUAL', 'MCQ', 'CODING', 'SCENARIO'],
    },
  ],
  companyArchetypes: [
    { code: 'GENERAL', label: 'General / Unspecified', focusDescription: 'Balanced industry fundamentals.' },
    { code: 'IT_SERVICES', label: 'IT Services', focusDescription: 'Core fundamentals, SQL/OOP, and communication.' },
    { code: 'PRODUCT', label: 'Product Companies', focusDescription: 'DSA, design trade-offs, and scalability.' },
    { code: 'CONSULTING', label: 'Consulting', focusDescription: 'Structured analytical thinking and SQL/data fluency.' },
    { code: 'STARTUP', label: 'Startups', focusDescription: 'End-to-end ownership and pragmatic debugging.' },
    { code: 'CORE_ELECTRONICS', label: 'Core Electronics', focusDescription: 'Circuits, Embedded C, MCUs, and protocols.' },
  ],
  questionFormats: [
    { code: 'CONCEPTUAL', label: 'Technical Conceptual', description: 'Explain concepts and trade-offs.', deterministicGrading: false },
    { code: 'MCQ', label: 'Multiple Choice (MCQ)', description: 'Deterministic grading without AI calls.', deterministicGrading: true },
    { code: 'CODING', label: 'DSA & Coding', description: 'Logic and complexity (no execution).', deterministicGrading: false },
    { code: 'SQL', label: 'SQL Queries', description: 'Schema-based SQL logic (no execution).', deterministicGrading: false },
    { code: 'DEBUGGING', label: 'Debugging Exercise', description: 'Spot root cause and fix buggy snippets.', deterministicGrading: false },
    { code: 'SCENARIO', label: 'Scenario-Based', description: 'Real-world judgment and trade-offs.', deterministicGrading: false },
    { code: 'HR_BEHAVIORAL', label: 'HR & Behavioral', description: 'STAR collaboration and ownership.', deterministicGrading: false },
    { code: 'ECE_EMBEDDED', label: 'ECE & Embedded', description: 'Electronics, C, MCU, and protocols.', deterministicGrading: false },
  ],
  companyDisclaimer:
    'Company-oriented practice only — not verified past interview questions or guaranteed employer hiring processes.',
  codeEvaluationDisclaimer:
    'Logic-based assessment only — submitted code and SQL queries are NOT executed, compiled, or tested against a runtime/database engine.',
  writtenEvaluationDisclaimer:
    'Written response evaluation only — voice, tone, and body language are not assessed.',
};

function computeSessionMetrics(session) {
  if (!session) return null;
  const qs = session.questions || [];
  const total = session.totalQuestions ?? qs.length;
  const evaluated = qs.filter((q) => q.aiScore != null);
  const answered = session.answeredCount ?? evaluated.length;
  const completionPercent =
    session.completionPercent ?? (total === 0 ? 0 : Math.round((answered * 100) / total));
  const status =
    session.completionStatus ||
    (answered === 0 ? 'NOT_STARTED' : total > 0 && answered === total ? 'COMPLETED' : 'IN_PROGRESS');
  const complete = status === 'COMPLETED';
  const avgScore =
    session.averageScore !== undefined
      ? session.averageScore
      : evaluated.length > 0
      ? Math.round((evaluated.reduce((sum, q) => sum + q.aiScore, 0) / evaluated.length) * 10) / 10
      : null;

  return {
    total,
    answered,
    targetCount: session.targetQuestionCount ?? total,
    completionPercent,
    complete,
    status,
    avgScore,
    averageRubric: session.averageRubric || null,
  };
}

function statusBadgeProps(status) {
  if (status === 'COMPLETED') return { tone: 'sage', label: 'Completed' };
  if (status === 'ENDED_EARLY') return { tone: 'terracotta', label: 'Ended Early' };
  if (status === 'IN_PROGRESS') return { tone: 'peach', label: 'In Progress' };
  return { tone: 'lavender', label: 'Not Started' };
}

function modeLabel(mode) {
  if (mode === 'ADAPTIVE') return 'Adaptive';
  if (mode === 'TOPIC_PRACTICE') return 'Topic Practice';
  return 'Batch';
}

function formatProviderAttribution(provider, model) {
  if (!provider && !model) return null;
  if (provider && model) return `${provider} · ${model}`;
  return provider || model;
}

export function MockInterviewPage() {
  const { profile } = useAuth();
  const toast = useToast();
  const [searchParams, setSearchParams] = useSearchParams();

  const [activeTab, setActiveTab] = useState('start');
  const [jobContext, setJobContext] = useState(null);
  const [jobContextError, setJobContextError] = useState('');
  const [historySearch, setHistorySearch] = useState('');
  const [historyStatusFilter, setHistoryStatusFilter] = useState('ALL');

  const [catalog, setCatalog] = useState(FALLBACK_CATALOG);
  const [sessions, setSessions] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [resumes, setResumes] = useState([]);
  const [selectedSessionId, setSelectedSessionId] = useState(null);
  const [activeQuestionIdx, setActiveQuestionIdx] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Setup Session Form
  const [formState, setFormState] = useState({
    mode: 'BATCH',
    resumeId: '',
    jobApplicationId: '',
    roleTrack: 'CUSTOM',
    companyCategory: 'GENERAL',
    targetRole: profile?.targetRoles?.[0] || '',
    company: '',
    difficulty: 'JUNIOR',
    focusArea: 'MIXED',
    questionCount: 5,
    maxFollowUpsPerQuestion: 1,
    selectedTopics: [],
    selectedFormats: [],
    jobDescription: '',
  });
  const [formError, setFormError] = useState('');
  const [creating, setCreating] = useState(false);

  const targetRoleEditedRef = useRef(false);
  const linkedJobSnapshotRef = useRef(null);
  const creatingRef = useRef(false);
  const inFlightEvalRef = useRef(new Set());
  const inFlightNextRef = useRef(false);

  // Grounding preview
  const [groundingPreview, setGroundingPreview] = useState(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [previewError, setPreviewError] = useState('');
  const [showSessionGrounding, setShowSessionGrounding] = useState(false);

  // Interactive Question Arena
  const [answerDrafts, setAnswerDrafts] = useState({});
  const [mcqDrafts, setMcqDrafts] = useState({});
  const [answerError, setAnswerError] = useState('');
  const [evaluatingId, setEvaluatingId] = useState(null);
  const [hintLoadingId, setHintLoadingId] = useState(null);
  const [showGuidance, setShowGuidance] = useState(false);
  const [generatingNext, setGeneratingNext] = useState(false);
  const [completing, setCompleting] = useState(false);
  const [confirmEndEarly, setConfirmEndEarly] = useState(false);
  const [activeReport, setActiveReport] = useState(null);
  const [showReport, setShowReport] = useState(false);
  const [reportLoading, setReportLoading] = useState(false);
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  // Sync async profile targetRole safely without overriding manual edits or linked job
  useEffect(() => {
    const profileRole = profile?.targetRoles?.[0];
    if (profileRole && !targetRoleEditedRef.current && !formState.jobApplicationId) {
      setFormState((prev) => (prev.targetRole.trim() ? prev : { ...prev, targetRole: profileRole }));
    }
  }, [profile, formState.jobApplicationId]);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [sessionList, jobList, resumeList, loadedCatalog] = await Promise.all([
        apiClient.listInterviewSessions(),
        apiClient.listJobs().catch(() => []),
        apiClient.listResumes().catch(() => []),
        apiClient.getInterviewCatalog().catch(() => null),
      ]);
      if (loadedCatalog && Array.isArray(loadedCatalog.roleTracks)) {
        setCatalog(loadedCatalog);
      }
      const safeSessions = Array.isArray(sessionList) ? sessionList : [];
      setSessions(safeSessions);
      setJobs(Array.isArray(jobList) ? jobList : []);
      setResumes(Array.isArray(resumeList) ? resumeList : []);
      setSelectedSessionId((prev) => {
        if (prev && safeSessions.some((s) => s.id === prev)) return prev;
        return safeSessions[0]?.id ?? null;
      });
    } catch (err) {
      setError(err?.message || 'Unable to load mock interview sessions right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Hydrate cross-module handoff from Job Finder (?jobListingId=...) or Application Tracker (?jobApplicationId=...)
  const queryListingId = searchParams.get('jobListingId');
  const queryAppId = searchParams.get('jobApplicationId');
  const queryResumeId = searchParams.get('resumeId');

  useEffect(() => {
    if (!queryListingId && !queryAppId) return;
    let active = true;
    setJobContextError('');
    apiClient
      .getInterviewJobContext({
        jobListingId: queryListingId,
        jobApplicationId: queryAppId,
        resumeId: queryResumeId,
      })
      .then((ctx) => {
        if (!active || !ctx) return;
        setJobContext(ctx);
        targetRoleEditedRef.current = true;
        setFormState((prev) => ({
          ...prev,
          resumeId: ctx.resumeId ? String(ctx.resumeId) : prev.resumeId,
          jobApplicationId: ctx.jobApplicationId ? String(ctx.jobApplicationId) : '',
          targetRole: ctx.title || prev.targetRole,
          roleTrack: ctx.suggestedRoleTrack || prev.roleTrack,
          company: ctx.company || prev.company,
          companyCategory: ctx.suggestedCompanyCategory || prev.companyCategory,
          jobDescription: ctx.description || '',
        }));
        setActiveTab('start');
      })
      .catch((err) => {
        if (active) {
          setJobContextError(err?.message || 'Unable to load job context.');
        }
      });
    return () => {
      active = false;
    };
  }, [queryListingId, queryAppId, queryResumeId]);

  const handleJobHandoffAction = (action) => {
    if (action === 'PREP_PLAN') {
      setActiveTab('prep-plans');
      return;
    }
    setFormState((prev) => ({ ...prev, mode: action }));
    setActiveTab(action === 'TOPIC_PRACTICE' ? 'topic-practice' : 'start');
  };

  const handleDismissJobHandoff = () => {
    setJobContext(null);
    setJobContextError('');
    if (searchParams.has('jobListingId') || searchParams.has('jobApplicationId') || searchParams.has('resumeId')) {
      setSearchParams({}, { replace: true });
    }
  };

  const handleSelectWorkspaceTab = (tab) => {
    setActiveTab(tab);
    if (tab === 'topic-practice') {
      setFormState((prev) => ({ ...prev, mode: 'TOPIC_PRACTICE' }));
    }
  };

  // Grounding preview whenever selected resume changes
  useEffect(() => {
    if (loading) return;
    let active = true;
    setPreviewLoading(true);
    setPreviewError('');
    apiClient
      .getInterviewGroundingPreview(formState.resumeId ? Number(formState.resumeId) : null)
      .then((data) => {
        if (active) setGroundingPreview(data || null);
      })
      .catch((err) => {
        if (active) {
          setGroundingPreview(null);
          setPreviewError(err?.message || 'Could not load grounding preview.');
        }
      })
      .finally(() => {
        if (active) setPreviewLoading(false);
      });
    return () => {
      active = false;
    };
  }, [formState.resumeId, loading]);

  const selectedSession = useMemo(
    () => sessions.find((s) => s.id === selectedSessionId) || null,
    [sessions, selectedSessionId]
  );

  // Sync report view when switching sessions
  useEffect(() => {
    if (!selectedSession) {
      setActiveReport(null);
      setShowReport(false);
      return;
    }
    if (selectedSession.report) {
      setActiveReport(selectedSession.report);
      if (['COMPLETED', 'ENDED_EARLY'].includes(selectedSession.completionStatus)) {
        setShowReport(true);
      }
    } else {
      setActiveReport(null);
      setShowReport(false);
    }
  }, [selectedSession?.id, selectedSession?.completionStatus, selectedSession?.report]);

  const questions = selectedSession?.questions || [];
  const currentQuestion = questions[activeQuestionIdx] || questions[0] || null;
  const sessionMetrics = useMemo(() => computeSessionMetrics(selectedSession), [selectedSession]);

  const lastTransition = useMemo(() => {
    const history = selectedSession?.difficultyHistory || [];
    return history.length > 0 ? history[history.length - 1] : null;
  }, [selectedSession]);

  const hasUnanswered = questions.some((q) => q.aiScore == null);
  const coreCount = questions.filter((q) => !q.followUp).length;
  const targetCount = selectedSession?.targetQuestionCount ?? questions.length;
  const canGenerateNextCore =
    selectedSession?.mode === 'ADAPTIVE' &&
    !['COMPLETED', 'ENDED_EARLY'].includes(sessionMetrics?.status) &&
    !hasUnanswered &&
    coreCount < targetCount;
  const canAskFollowUp =
    selectedSession?.mode === 'ADAPTIVE' &&
    !['COMPLETED', 'ENDED_EARLY'].includes(sessionMetrics?.status) &&
    !hasUnanswered &&
    Boolean(selectedSession?.followUpAllowed);

  const handleFieldChange = (field, value, markRoleEdited = false) => {
    if (markRoleEdited) targetRoleEditedRef.current = true;
    setFormState((prev) => ({ ...prev, [field]: value }));
  };

  const handleSelectMode = (mode) => {
    setFormState((prev) => ({
      ...prev,
      mode,
      questionCount: mode === 'BATCH' && (prev.questionCount < 3 || prev.questionCount > 8) ? 5 : prev.questionCount,
    }));
  };

  const handleSelectRoleTrack = (trackCode) => {
    const track = catalog.roleTracks.find((t) => t.code === trackCode);
    setFormState((prev) => ({
      ...prev,
      roleTrack: trackCode,
      selectedTopics: [],
      selectedFormats: track?.recommendedFormats?.slice(0, 3) || [],
      targetRole:
        !targetRoleEditedRef.current && !prev.jobApplicationId && track?.defaultRoleTitle
          ? track.defaultRoleTitle
          : prev.targetRole,
    }));
  };

  const handleToggleTopic = (topic) => {
    setFormState((prev) => {
      const exists = prev.selectedTopics.includes(topic);
      return {
        ...prev,
        selectedTopics: exists
          ? prev.selectedTopics.filter((t) => t !== topic)
          : prev.selectedTopics.length < 8
          ? [...prev.selectedTopics, topic]
          : prev.selectedTopics,
      };
    });
  };

  const handleToggleFormat = (fmtCode) => {
    setFormState((prev) => {
      const exists = prev.selectedFormats.includes(fmtCode);
      return {
        ...prev,
        selectedFormats: exists
          ? prev.selectedFormats.filter((f) => f !== fmtCode)
          : [...prev.selectedFormats, fmtCode],
      };
    });
  };

  const handleSelectLinkedJob = (jobIdStr) => {
    const prevSnapshot = linkedJobSnapshotRef.current;
    if (!jobIdStr) {
      setFormState((prev) => {
        const nextJd = prevSnapshot
          ? prev.jobDescription === prevSnapshot.jobDescription
            ? ''
            : prev.jobDescription
          : '';
        const nextCompany =
          prevSnapshot && prev.company === prevSnapshot.company ? '' : prev.company;
        const nextRole =
          prevSnapshot && prev.targetRole === prevSnapshot.targetRole
            ? profile?.targetRoles?.[0] || ''
            : prev.targetRole;
        if (prevSnapshot && prev.targetRole === prevSnapshot.targetRole) {
          targetRoleEditedRef.current = false;
        }
        return {
          ...prev,
          jobApplicationId: '',
          jobDescription: nextJd,
          company: nextCompany,
          targetRole: nextRole,
        };
      });
      linkedJobSnapshotRef.current = null;
      return;
    }

    const job = jobs.find((j) => String(j.id) === String(jobIdStr));
    if (!job) {
      setFormState((prev) => ({ ...prev, jobApplicationId: jobIdStr }));
      return;
    }
    const nextRole = job.roleTitle || '';
    const nextCompany = job.company || '';
    const nextJd = job.jobDescription || '';
    targetRoleEditedRef.current = true;
    linkedJobSnapshotRef.current = {
      targetRole: nextRole,
      company: nextCompany,
      jobDescription: nextJd,
    };
    setFormState((prev) => ({
      ...prev,
      jobApplicationId: jobIdStr,
      targetRole: nextRole,
      company: nextCompany,
      jobDescription: nextJd,
    }));
  };

  const replaceSessionInList = (updated) => {
    setSessions((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
  };

  const refreshSelectedSession = async (sessionId) => {
    try {
      const fresh = await apiClient.getInterviewSession(sessionId);
      replaceSessionInList(fresh);
      return fresh;
    } catch {
      return null;
    }
  };

  const handleCreateSession = async (e) => {
    e.preventDefault();
    if (creatingRef.current) return;
    setFormError('');
    if (!formState.targetRole.trim()) {
      setFormError('Target role is required to generate interview questions.');
      return;
    }

    creatingRef.current = true;
    setCreating(true);
    try {
      const payload = {
        jobApplicationId: formState.jobApplicationId ? Number(formState.jobApplicationId) : null,
        resumeId: formState.resumeId ? Number(formState.resumeId) : null,
        targetRole: formState.targetRole.trim(),
        company: formState.company.trim() || null,
        difficulty: formState.difficulty,
        focusArea: formState.focusArea,
        jobDescription: formState.jobDescription.trim() || null,
        questionCount: Number(formState.questionCount),
        mode: formState.mode,
        roleTrack: formState.roleTrack,
        companyCategory: formState.companyCategory,
        topics: formState.selectedTopics.length > 0 ? formState.selectedTopics : null,
        questionTypes: formState.selectedFormats.length > 0 ? formState.selectedFormats : null,
        maxFollowUpsPerQuestion:
          formState.mode === 'ADAPTIVE' ? Number(formState.maxFollowUpsPerQuestion) : null,
      };
      const created = await apiClient.createInterviewSession(payload);
      setSessions((prev) => [created, ...prev]);
      setSelectedSessionId(created.id);
      setActiveQuestionIdx(0);
      setShowGuidance(false);
      setShowSessionGrounding(false);
      setShowReport(false);
      setActiveReport(created.report || null);
      setAnswerError('');
      toast.success(
        formState.mode === 'ADAPTIVE' ? 'Adaptive interview started' : 'Mock interview ready',
        `Generated ${created.questions?.length || 0} question(s)${
          created.generationProvider ? ` via ${created.generationProvider}` : ''
        }.`
      );
    } catch (err) {
      const msg = err?.message || 'Could not start mock interview session.';
      setFormError(msg);
      toast.error('Generation failed', msg);
    } finally {
      creatingRef.current = false;
      setCreating(false);
    }
  };

  const handleRevealHint = async (question) => {
    if (!question || hintLoadingId === question.id) return;
    setHintLoadingId(question.id);
    try {
      const hintResp = await apiClient.revealInterviewHint(question.id);
      setSessions((prev) =>
        prev.map((sess) =>
          sess.id !== selectedSession?.id
            ? sess
            : {
                ...sess,
                totalHintsUsed: sess.questions.reduce(
                  (sum, q) => sum + (q.id === question.id ? hintResp.hintsUsedCount : q.hintsUsedCount || 0),
                  0
                ),
                questions: sess.questions.map((q) =>
                  q.id !== question.id
                    ? q
                    : {
                        ...q,
                        hintsUsedCount: hintResp.hintsUsedCount,
                        totalHints: hintResp.totalHints,
                        revealedHints: hintResp.revealedHints,
                      }
                ),
              }
        )
      );
    } catch (err) {
      toast.error('Hint unavailable', err?.message || 'Could not reveal hint.');
    } finally {
      setHintLoadingId(null);
    }
  };

  const handleEvaluateAnswer = async (e) => {
    e.preventDefault();
    if (!currentQuestion || !selectedSession) return;
    const qId = currentQuestion.id;
    if (inFlightEvalRef.current.has(qId) || currentQuestion.evaluationInProgress) {
      setAnswerError('An evaluation is already in progress for this question. Please wait.');
      return;
    }

    const isMcq = (currentQuestion.questionType || '').toUpperCase() === 'MCQ';
    let payload;
    let draftText = '';
    if (isMcq) {
      const chosen = mcqDrafts[qId] ?? currentQuestion.selectedOptionId ?? '';
      if (!chosen) {
        setAnswerError('Please select one of the options before submitting.');
        return;
      }
      payload = { selectedOptionId: chosen };
    } else {
      draftText = (answerDrafts[qId] ?? currentQuestion.userAnswer ?? '').trim();
      if (draftText.length < 10) {
        setAnswerError('Please write at least 10 characters so the AI interviewer can evaluate your answer.');
        return;
      }
      payload = draftText;
    }

    setAnswerError('');
    inFlightEvalRef.current.add(qId);
    setEvaluatingId(qId);
    try {
      const evaluated = await apiClient.evaluateInterviewAnswer(qId, payload);
      // Update immediately and refresh session metrics/difficulty trajectory/completion status from backend
      setSessions((prev) =>
        prev.map((sess) => {
          if (sess.id !== selectedSession.id) return sess;
          const updatedQuestions = sess.questions.map((q) => (q.id === evaluated.id ? evaluated : q));
          const evals = updatedQuestions.filter((q) => q.aiScore != null);
          const total = updatedQuestions.length;
          const answered = evals.length;
          const avgScore =
            evals.length > 0
              ? Math.round((evals.reduce((sum, q) => sum + q.aiScore, 0) / evals.length) * 10) / 10
              : null;
          return {
            ...sess,
            questions: updatedQuestions,
            totalQuestions: total,
            answeredCount: answered,
            completionPercent: total === 0 ? 0 : Math.round((answered * 100) / total),
            complete: total > 0 && answered === total && sess.mode !== 'ADAPTIVE',
            completionStatus:
              answered === 0
                ? 'NOT_STARTED'
                : sess.mode !== 'ADAPTIVE' && answered === total
                ? 'COMPLETED'
                : 'IN_PROGRESS',
            averageScore: avgScore,
          };
        })
      );
      if (!isMcq) {
        setAnswerDrafts((prev) => ({ ...prev, [qId]: evaluated.userAnswer ?? draftText }));
      } else {
        setMcqDrafts((prev) => ({ ...prev, [qId]: evaluated.selectedOptionId }));
      }
      if (selectedSession.mode === 'ADAPTIVE' || selectedSession.promptVersion === 'interview-4b-v1') {
        const refreshed = await refreshSelectedSession(selectedSession.id);
        if (refreshed?.report) setActiveReport(refreshed.report);
      }
      toast.success(
        isMcq ? 'MCQ graded' : 'Answer evaluated',
        isMcq
          ? evaluated.correct
            ? 'Correct! (Deterministic grading)'
            : 'Incorrect — review explanation.'
          : `Scored ${evaluated.aiScore}/10${
              evaluated.evaluationProvider ? ` via ${evaluated.evaluationProvider}` : ''
            }.`
      );
    } catch (err) {
      // Preserve typed draft verbatim on failure so users never lose work.
      const msg = err?.message || 'Could not evaluate answer right now. Your answer draft has been preserved.';
      setAnswerError(msg);
      toast.error('Evaluation failed', msg);
    } finally {
      inFlightEvalRef.current.delete(qId);
      setEvaluatingId(null);
    }
  };

  const handleGenerateNext = async (requestFollowUp) => {
    if (!selectedSession || inFlightNextRef.current) return;
    inFlightNextRef.current = true;
    setGeneratingNext(true);
    setAnswerError('');
    try {
      const updated = await apiClient.generateNextInterviewQuestion(selectedSession.id, {
        requestFollowUp,
      });
      replaceSessionInList(updated);
      const nextIdx = Math.max(0, (updated.questions?.length || 1) - 1);
      setActiveQuestionIdx(nextIdx);
      setShowGuidance(false);
      toast.success(
        requestFollowUp ? 'Follow-up ready' : 'Next question ready',
        `Loaded Q${updated.questions[nextIdx]?.questionOrder || nextIdx + 1} (${
          updated.currentDifficulty || updated.difficulty
        }).`
      );
    } catch (err) {
      const msg = err?.message || 'Could not generate the next question.';
      setAnswerError(msg);
      toast.error('Generation failed', msg);
    } finally {
      inFlightNextRef.current = false;
      setGeneratingNext(false);
    }
  };

  const handleCompleteSession = async (endEarly = false) => {
    if (!selectedSession || completing) return;
    setCompleting(true);
    try {
      const updated = await apiClient.completeInterviewSession(selectedSession.id, endEarly);
      replaceSessionInList(updated);
      setActiveReport(updated.report || null);
      setShowReport(true);
      setConfirmEndEarly(false);
      toast.info(
        endEarly ? 'Session ended early' : 'Session completed',
        'Performance report generated from saved evaluations.'
      );
    } catch (err) {
      toast.error('Cannot complete session', err?.message || 'Answer remaining questions or end early.');
    } finally {
      setCompleting(false);
    }
  };

  const handleToggleReport = async () => {
    if (showReport) {
      setShowReport(false);
      return;
    }
    if (!selectedSession) return;
    setReportLoading(true);
    try {
      const report = await apiClient.getInterviewSessionReport(selectedSession.id);
      setActiveReport(report);
      setShowReport(true);
    } catch (err) {
      toast.error('Report unavailable', err?.message || 'Could not load session report.');
    } finally {
      setReportLoading(false);
    }
  };

  const handleDeleteSession = async (session) => {
    setDeletingId(session.id);
    try {
      await apiClient.deleteInterviewSession(session.id);
      setConfirmDeleteId(null);
      setSessions((prev) => {
        const next = prev.filter((s) => s.id !== session.id);
        if (selectedSessionId === session.id) {
          setSelectedSessionId(next[0]?.id ?? null);
          setActiveQuestionIdx(0);
        }
        return next;
      });
      toast.info('Session deleted', `${session.targetRole} interview session removed.`);
    } catch (err) {
      toast.error('Delete failed', err?.message || 'Could not delete interview session.');
    } finally {
      setDeletingId(null);
    }
  };

  const sessionGenAttr = selectedSession
    ? formatProviderAttribution(selectedSession.generationProvider, selectedSession.generationModel)
    : null;
  const qGenAttr = currentQuestion
    ? formatProviderAttribution(currentQuestion.generationProvider, currentQuestion.generationModel)
    : null;
  const isMcq = (currentQuestion?.questionType || '').toUpperCase() === 'MCQ';
  const isCodeEditor = ['CODING', 'SQL', 'DEBUGGING'].includes(
    (currentQuestion?.questionType || '').toUpperCase()
  );

  const filteredHistorySessions = useMemo(() => {
    const q = historySearch.trim().toLowerCase();
    return sessions.filter((sess) => {
      const m = computeSessionMetrics(sess);
      if (historyStatusFilter !== 'ALL' && m?.status !== historyStatusFilter) return false;
      if (q) {
        const hay = `${sess.targetRole || ''} ${sess.company || ''} ${sess.roleTrack || ''} ${sess.mode || ''}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [sessions, historySearch, historyStatusFilter]);

  const workspaceTabs = [
    { key: 'analytics', label: 'Overview & Analytics', icon: BarChart3 },
    { key: 'start', label: 'Start Interview', icon: Sparkles },
    { key: 'topic-practice', label: 'Topic Practice', icon: Layers },
    { key: 'active', label: 'Active Interview', icon: Play },
    { key: 'prep-plans', label: 'Preparation Plans', icon: CalendarPlus },
    { key: 'history', label: `Interview History (${sessions.length})`, icon: History },
  ];

  const showSetupLeft = activeTab === 'start' || activeTab === 'topic-practice';
  const showArena = activeTab === 'start' || activeTab === 'topic-practice' || activeTab === 'active';

  return (
    <PageTransition>
      <div className="cp-mod">
        <Card variant="peach">
          <div className="cp-mod__hero">
            <div>
              <Badge tone="terracotta">AI Interview Coach</Badge>
              <h1 className="cp-mod__title">Mock Interview</h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '68ch' }}>
                Resume-grounded adaptive mock interviews, role tracks (SWE, Java, Python, Data/SQL, QA, ECE, Embedded, Firmware, DevOps, HR), multi-format drills, analytics, and day-by-day preparation plans synced with Career Roadmap.
              </p>
            </div>
            <Button variant="secondary" size="sm" onClick={loadData} disabled={loading}>
              <RefreshCw size={15} />
              Refresh
            </Button>
          </div>
        </Card>

        {/* Cohesive 6-View Workspace Navigation */}
        <nav className="cp-iv__ws-tabs" role="tablist" aria-label="Interview Coach sections">
          {workspaceTabs.map(({ key, label, icon: Icon }) => (
            <button
              key={key}
              type="button"
              role="tab"
              aria-selected={activeTab === key}
              className={`cp-iv__ws-tab ${activeTab === key ? 'cp-iv__ws-tab--active' : ''}`}
              onClick={() => handleSelectWorkspaceTab(key)}
            >
              <Icon size={14} aria-hidden="true" />
              {label}
            </button>
          ))}
        </nav>

        {jobContextError && (
          <Card variant="elevated" role="alert">
            <span style={{ color: 'var(--cp-terracotta)', fontSize: '0.88rem' }}>{jobContextError}</span>
          </Card>
        )}

        {jobContext && (
          <JobHandoffBanner
            context={jobContext}
            onChooseAction={handleJobHandoffAction}
            onDismiss={handleDismissJobHandoff}
          />
        )}

        {activeTab === 'analytics' ? (
          <Suspense fallback={<Card><Skeleton width="100%" height="260px" /></Card>}>
            <InterviewAnalyticsPanel onStartTopicPractice={() => handleSelectWorkspaceTab('topic-practice')} />
          </Suspense>
        ) : activeTab === 'prep-plans' ? (
          <Suspense fallback={<Card><Skeleton width="100%" height="260px" /></Card>}>
            <PrepPlansPanel catalog={catalog} resumes={resumes} prefillJobContext={jobContext} />
          </Suspense>
        ) : activeTab === 'history' ? (
          <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '0.9rem' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.65rem', alignItems: 'center' }}>
              <h2 style={{ fontSize: '1.1rem' }}>Interview History ({filteredHistorySessions.length})</h2>
              <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
                <input
                  type="search"
                  className="cp-mod__select"
                  placeholder="Search role or company..."
                  value={historySearch}
                  onChange={(e) => setHistorySearch(e.target.value)}
                  aria-label="Search interview history"
                />
                <select
                  className="cp-mod__select"
                  value={historyStatusFilter}
                  onChange={(e) => setHistoryStatusFilter(e.target.value)}
                  aria-label="Filter interview history status"
                >
                  <option value="ALL">All Statuses</option>
                  <option value="NOT_STARTED">Not Started</option>
                  <option value="IN_PROGRESS">In Progress</option>
                  <option value="COMPLETED">Completed</option>
                  <option value="ENDED_EARLY">Ended Early</option>
                </select>
              </div>
            </div>
            {filteredHistorySessions.length === 0 ? (
              <EmptyState
                icon={<History size={34} color="var(--cp-terracotta)" />}
                title="No matching sessions"
                description="Start a new interview or adjust your history search and status filter."
              />
            ) : (
              <div className="cp-mod__list">
                {filteredHistorySessions.map((sess) => {
                  const metrics = computeSessionMetrics(sess);
                  const badge = statusBadgeProps(metrics?.status || 'NOT_STARTED');
                  return (
                    <div key={sess.id} className="cp-iv__topic-row" style={{ padding: '0.7rem 0.85rem', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-subtle)', background: 'var(--bg-subtle)' }}>
                      <div>
                        <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap', alignItems: 'center' }}>
                          <strong>{sess.targetRole}</strong>
                          <Badge tone={badge.tone}>{badge.label}</Badge>
                          <Badge tone="lavender">{modeLabel(sess.mode)}</Badge>
                        </div>
                        <div className="cp-iv__kpi-sub">
                          {sess.company ? `${sess.company} · ` : ''}
                          {sess.roleTrack} · Level {sess.currentDifficulty || sess.difficulty} · {metrics?.answered ?? 0}/{sess.mode === 'ADAPTIVE' ? metrics?.targetCount : metrics?.total ?? 0} evaluated
                          {metrics?.avgScore != null ? ` · Avg ${metrics.avgScore}/10` : ''}
                        </div>
                      </div>
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => {
                          setSelectedSessionId(sess.id);
                          const qs = sess.questions || [];
                          const firstUnanswered = qs.findIndex((q) => q.aiScore == null);
                          setActiveQuestionIdx(firstUnanswered >= 0 ? firstUnanswered : 0);
                          setActiveTab('active');
                        }}
                      >
                        <Play size={13} />
                        {metrics?.status === 'COMPLETED' || metrics?.status === 'ENDED_EARLY' ? 'Review' : 'Resume'}
                      </Button>
                    </div>
                  );
                })}
              </div>
            )}
          </Card>
        ) : loading ? (
          <div className="cp-mod__split" aria-label="Loading Mock Interview">
            <Card>
              <Skeleton width="60%" height="1.2rem" />
              <div style={{ marginTop: 12 }}>
                <Skeleton width="100%" height="260px" />
              </div>
            </Card>
            <Card>
              <Skeleton width="50%" height="1.4rem" />
              <div style={{ marginTop: 12 }}>
                <Skeleton width="100%" height="320px" />
              </div>
            </Card>
          </div>
        ) : error ? (
          <Card variant="elevated" role="alert">
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.6rem' }}>
              <AlertCircle size={20} color="var(--cp-terracotta)" aria-hidden="true" />
              <h2>Could not load Mock Interview</h2>
            </div>
            <p style={{ marginBottom: '0.9rem' }}>{error}</p>
            <Button variant="primary" onClick={loadData}>
              <RefreshCw size={15} />
              Retry
            </Button>
          </Card>
        ) : (
          <div className={showSetupLeft ? 'cp-mod__split' : 'cp-mod__stack'}>
            {/* Left Sidebar: Modular Setup + History */}
            {showSetupLeft && (
            <div className="cp-mod__stack">
              <InterviewSetupPanel
                catalog={catalog}
                resumes={resumes}
                jobs={jobs}
                groundingPreview={groundingPreview}
                previewLoading={previewLoading}
                previewError={previewError}
                formState={formState}
                onFieldChange={handleFieldChange}
                onSelectMode={handleSelectMode}
                onSelectRoleTrack={handleSelectRoleTrack}
                onToggleTopic={handleToggleTopic}
                onToggleFormat={handleToggleFormat}
                onSelectLinkedJob={handleSelectLinkedJob}
                onSubmit={handleCreateSession}
                creating={creating}
                formError={formError}
              />

              <Card variant="elevated">
                <h2 style={{ fontSize: '1.05rem', marginBottom: '0.75rem' }}>
                  Interview History ({sessions.length})
                </h2>
                {sessions.length === 0 ? (
                  <p style={{ fontSize: '0.86rem' }}>No sessions recorded yet. Start your first interview above.</p>
                ) : (
                  <div className="cp-mod__list">
                    {sessions.map((sess) => {
                      const metrics = computeSessionMetrics(sess);
                      const badge = statusBadgeProps(metrics?.status || 'NOT_STARTED');
                      return (
                        <button
                          key={sess.id}
                          type="button"
                          className={`cp-mod__item-btn ${
                            sess.id === selectedSessionId ? 'cp-mod__item-btn--active' : ''
                          }`}
                          onClick={() => {
                            setSelectedSessionId(sess.id);
                            const qs = sess.questions || [];
                            const firstUnanswered = qs.findIndex((q) => q.aiScore == null);
                            setActiveQuestionIdx(firstUnanswered >= 0 ? firstUnanswered : 0);
                            setAnswerError('');
                            setShowGuidance(false);
                            setShowSessionGrounding(false);
                            setConfirmEndEarly(false);
                          }}
                        >
                          <div style={{ minWidth: 0 }}>
                            <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>{sess.targetRole}</div>
                            <div style={{ fontSize: '0.76rem', color: 'var(--text-muted)' }}>
                              {modeLabel(sess.mode)} · {sess.company ? `${sess.company} · ` : ''}
                              {sess.currentDifficulty || sess.difficulty}
                            </div>
                          </div>
                          <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-end', gap: '0.2rem' }}>
                            <Badge tone={badge.tone}>{badge.label}</Badge>
                            <span style={{ fontSize: '0.71rem', color: 'var(--text-muted)' }}>
                              {metrics?.answered ?? 0}/{sess.mode === 'ADAPTIVE' ? metrics?.targetCount : metrics?.total ?? 0}
                            </span>
                          </div>
                        </button>
                      );
                    })}
                  </div>
                )}
              </Card>
            </div>
            )}

            {/* Right Main Arena */}
            {showArena && (
            <div className="cp-mod__stack">
              {selectedSession ? (
                <>
                  <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '1.05rem' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '0.75rem' }}>
                      <div>
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.4rem' }}>
                          <Badge tone="terracotta">{modeLabel(selectedSession.mode)}</Badge>
                          <Badge tone="lavender">
                            {selectedSession.mode === 'ADAPTIVE'
                              ? `Level: ${selectedSession.currentDifficulty || selectedSession.difficulty}`
                              : selectedSession.difficulty}
                          </Badge>
                          {selectedSession.company && <Badge tone="sage">{selectedSession.company}</Badge>}
                          {selectedSession.companyCategory && selectedSession.companyCategory !== 'GENERAL' && (
                            <Badge tone="peach">{selectedSession.companyCategory.replace('_', ' ')}</Badge>
                          )}
                          {selectedSession.resumeTitle && (
                            <Badge tone="sage">Resume: {selectedSession.resumeTitle}</Badge>
                          )}
                        </div>
                        <h2 style={{ fontSize: '1.3rem', marginTop: '0.45rem' }}>{selectedSession.targetRole}</h2>
                        <div className="cp-iv__meta-row" style={{ marginTop: '0.35rem' }}>
                          {sessionGenAttr && <span>Generated by {sessionGenAttr}</span>}
                          {selectedSession.promptVersion && <span>· Prompt {selectedSession.promptVersion}</span>}
                          <span>· Company-oriented practice only (not verified past employer questions)</span>
                        </div>
                      </div>

                      <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                        <Button variant="secondary" size="sm" onClick={handleToggleReport} loading={reportLoading}>
                          <BarChart3 size={14} />
                          {showReport ? 'Hide Report' : 'View Report'}
                        </Button>
                        {confirmDeleteId === selectedSession.id ? (
                          <>
                            <Button variant="ghost" size="sm" onClick={() => setConfirmDeleteId(null)}>
                              Cancel
                            </Button>
                            <Button
                              variant="primary"
                              size="sm"
                              loading={deletingId === selectedSession.id}
                              onClick={() => handleDeleteSession(selectedSession)}
                            >
                              Confirm Delete
                            </Button>
                          </>
                        ) : (
                          <Button
                            variant="ghost"
                            size="sm"
                            onClick={() => setConfirmDeleteId(selectedSession.id)}
                            aria-label={`Delete interview session ${selectedSession.targetRole}`}
                          >
                            <Trash2 size={14} />
                            Delete Session
                          </Button>
                        )}
                      </div>
                    </div>

                    {/* Session Progress Bar */}
                    {sessionMetrics && (
                      <div className="cp-mod__subpanel cp-iv__progress-wrap">
                        <div className="cp-iv__progress-top">
                          <div style={{ display: 'flex', alignItems: 'center', gap: '0.55rem', flexWrap: 'wrap' }}>
                            <Award size={18} color="var(--cp-terracotta)" aria-hidden="true" />
                            <span style={{ fontSize: '0.9rem', fontWeight: 700 }}>
                              Session Progress: {sessionMetrics.answered} of{' '}
                              {selectedSession.mode === 'ADAPTIVE' ? sessionMetrics.targetCount : sessionMetrics.total}{' '}
                              evaluated ({sessionMetrics.completionPercent}%)
                            </span>
                            <Badge tone={statusBadgeProps(sessionMetrics.status).tone}>
                              {statusBadgeProps(sessionMetrics.status).label}
                            </Badge>
                          </div>
                          <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap' }}>
                            {(selectedSession.totalHintsUsed || 0) > 0 && (
                              <Badge tone="peach">Hints used: {selectedSession.totalHintsUsed}</Badge>
                            )}
                            <Badge tone={sessionMetrics.avgScore != null && sessionMetrics.avgScore >= 7 ? 'sage' : 'terracotta'}>
                              {sessionMetrics.avgScore !== null
                                ? `Avg Score: ${sessionMetrics.avgScore} / 10`
                                : 'Not evaluated yet'}
                            </Badge>
                          </div>
                        </div>
                        <div
                          className="cp-iv__progress-track"
                          role="progressbar"
                          aria-valuenow={sessionMetrics.completionPercent}
                          aria-valuemin={0}
                          aria-valuemax={100}
                          aria-label="Interview session completion percentage"
                        >
                          <div
                            className={`cp-iv__progress-fill ${
                              sessionMetrics.complete ? 'cp-iv__progress-fill--complete' : ''
                            }`}
                            style={{ width: `${sessionMetrics.completionPercent}%` }}
                          />
                        </div>
                        {sessionMetrics.averageRubric && (
                          <div className="cp-iv__chip-row">
                            <span className="cp-iv__mini-chip">Avg Correctness: {sessionMetrics.averageRubric.correctness}/10</span>
                            <span className="cp-iv__mini-chip">Avg Completeness: {sessionMetrics.averageRubric.completeness}/10</span>
                            <span className="cp-iv__mini-chip">Avg Clarity: {sessionMetrics.averageRubric.clarity}/10</span>
                            <span className="cp-iv__mini-chip">Avg Relevance: {sessionMetrics.averageRubric.relevance}/10</span>
                          </div>
                        )}
                      </div>
                    )}

                    {/* Adaptive Difficulty Shift Banner */}
                    {selectedSession.mode === 'ADAPTIVE' && lastTransition && (
                      <div className="cp-iv__shift-banner" role="status">
                        <TrendingUp size={15} color="var(--cp-terracotta)" aria-hidden="true" />
                        <span>
                          <strong>Adaptive level ({lastTransition.fromDifficulty} → {lastTransition.toDifficulty}):</strong>{' '}
                          {lastTransition.reason}
                        </span>
                      </div>
                    )}

                    {/* Session Grounding Disclosure */}
                    {selectedSession.groundingSummary && (
                      <div>
                        <button
                          type="button"
                          className="cp-iv__details-toggle"
                          onClick={() => setShowSessionGrounding((prev) => !prev)}
                          aria-expanded={showSessionGrounding}
                        >
                          {showSessionGrounding ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
                          {showSessionGrounding ? 'Hide Grounding & Privacy Details' : 'Show Grounding & Privacy Details'}
                        </button>
                        {showSessionGrounding && (
                          <div className="cp-iv__grounding-box" style={{ marginTop: '0.5rem' }}>
                            {selectedSession.groundingSummary.sourcesUsed?.length > 0 && (
                              <div className="cp-iv__chip-row">
                                {selectedSession.groundingSummary.sourcesUsed.map((src) => (
                                  <span key={src} className="cp-iv__mini-chip">
                                    {src}
                                  </span>
                                ))}
                              </div>
                            )}
                            {formatEducationSummary(selectedSession.groundingSummary.educationIncluded) && (
                              <div>
                                <strong>Education:</strong> {formatEducationSummary(selectedSession.groundingSummary.educationIncluded)}
                              </div>
                            )}
                            {selectedSession.groundingSummary.skillsIncluded?.length > 0 && (
                              <div>
                                <strong>Skills used:</strong> {selectedSession.groundingSummary.skillsIncluded.join(', ')}
                              </div>
                            )}
                            {selectedSession.groundingSummary.projectsIncluded?.length > 0 && (
                              <div>
                                <strong>Projects used:</strong>
                                <ul className="cp-iv__grounding-list">
                                  {selectedSession.groundingSummary.projectsIncluded.map((p, idx) => (
                                    <li key={idx}>{p}</li>
                                  ))}
                                </ul>
                              </div>
                            )}
                            <p className="cp-iv__scope-note">{selectedSession.groundingSummary.externalAiDisclosure}</p>
                          </div>
                        )}
                      </div>
                    )}

                    {/* Question Pills */}
                    {questions.length > 0 && (
                      <div className="cp-mod__question-nav" role="tablist" aria-label="Interview questions">
                        {questions.map((q, idx) => (
                          <button
                            key={q.id}
                            type="button"
                            role="tab"
                            aria-selected={idx === activeQuestionIdx}
                            className={`cp-mod__q-pill ${
                              idx === activeQuestionIdx
                                ? 'cp-mod__q-pill--active'
                                : q.aiScore != null
                                ? 'cp-mod__q-pill--done'
                                : ''
                            }`}
                            onClick={() => {
                              setActiveQuestionIdx(idx);
                              setAnswerError('');
                              setShowGuidance(false);
                            }}
                          >
                            {q.followUp ? '↳ ' : ''}Q{q.questionOrder || idx + 1}
                            {q.aiScore != null ? ` (${q.aiScore}/10)` : ''}
                          </button>
                        ))}
                      </div>
                    )}

                    {/* Active Question Card */}
                    {currentQuestion && (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.95rem' }}>
                        <div className="cp-mod__subpanel">
                          <div
                            style={{
                              display: 'flex',
                              justifyContent: 'space-between',
                              alignItems: 'center',
                              gap: '0.5rem',
                              marginBottom: '0.5rem',
                              flexWrap: 'wrap',
                            }}
                          >
                            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.4rem', alignItems: 'center' }}>
                              <Badge tone="lavender">{currentQuestion.questionType || currentQuestion.category || 'CONCEPTUAL'}</Badge>
                              {currentQuestion.topic && <Badge tone="sage">{currentQuestion.topic}</Badge>}
                              {currentQuestion.difficulty && <Badge tone="peach">{currentQuestion.difficulty}</Badge>}
                              {currentQuestion.followUp && (
                                <Badge tone="terracotta">
                                  <CornerDownRight size={11} style={{ marginRight: 3 }} aria-hidden="true" />
                                  Follow-Up
                                </Badge>
                              )}
                            </div>
                            <div style={{ display: 'flex', gap: '0.35rem', flexWrap: 'wrap' }}>
                              {currentQuestion.totalHints > 0 && (
                                <Button
                                  variant="ghost"
                                  size="sm"
                                  loading={hintLoadingId === currentQuestion.id}
                                  disabled={
                                    hintLoadingId === currentQuestion.id ||
                                    currentQuestion.hintsUsedCount >= currentQuestion.totalHints
                                  }
                                  onClick={() => handleRevealHint(currentQuestion)}
                                >
                                  <Lightbulb size={14} />
                                  {currentQuestion.hintsUsedCount >= currentQuestion.totalHints
                                    ? `All Hints Used (${currentQuestion.hintsUsedCount}/${currentQuestion.totalHints})`
                                    : `Reveal Hint (${currentQuestion.hintsUsedCount || 0}/${currentQuestion.totalHints})`}
                                </Button>
                              )}
                              {currentQuestion.guidance && (
                                <Button
                                  variant="ghost"
                                  size="sm"
                                  onClick={() => setShowGuidance((prev) => !prev)}
                                >
                                  <HelpCircle size={14} />
                                  {showGuidance ? 'Hide Hint' : 'Show Hint'}
                                </Button>
                              )}
                            </div>
                          </div>

                          {currentQuestion.followUp && currentQuestion.followUpReason && (
                            <p className="cp-iv__micro-note" style={{ marginBottom: '0.45rem' }}>
                              <strong>Why this follow-up:</strong> {currentQuestion.followUpReason}
                            </p>
                          )}

                          <h3 style={{ fontSize: '1.08rem', lineHeight: 1.45 }}>{currentQuestion.questionText}</h3>

                          {qGenAttr && selectedSession.mode === 'ADAPTIVE' && (
                            <div className="cp-iv__meta-row" style={{ marginTop: '0.3rem' }}>
                              <span>Question via {qGenAttr}</span>
                            </div>
                          )}

                          {showGuidance && currentQuestion.guidance && (
                            <p style={{ fontSize: '0.85rem', marginTop: '0.55rem', color: 'var(--text-secondary)' }}>
                              <strong>Interviewer focus:</strong> {currentQuestion.guidance}
                            </p>
                          )}

                          {currentQuestion.revealedHints?.length > 0 && (
                            <div className="cp-iv__hints-box" aria-label="Progressive hints">
                              <strong style={{ fontSize: '0.78rem', color: 'var(--text-primary)' }}>
                                Unlocked Hints ({currentQuestion.hintsUsedCount}/{currentQuestion.totalHints})
                              </strong>
                              {currentQuestion.revealedHints.map((hint, idx) => (
                                <div key={idx}>
                                  <strong>Hint {idx + 1}:</strong> {hint}
                                </div>
                              ))}
                            </div>
                          )}

                          <QuestionArtifactView
                            question={currentQuestion}
                            selectedOptionId={mcqDrafts[currentQuestion.id]}
                            onSelectOption={(optId) =>
                              setMcqDrafts((prev) => ({ ...prev, [currentQuestion.id]: optId }))
                            }
                            disabled={evaluatingId === currentQuestion.id}
                            codeEvalDisclaimer={catalog.codeEvaluationDisclaimer}
                          />
                        </div>

                        <form onSubmit={handleEvaluateAnswer} style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                          {!isMcq && (
                            <div className="cp-field">
                              <label htmlFor="interview-answer-box" className="cp-field__label">
                                {currentQuestion.questionType === 'SQL'
                                  ? 'Your SQL Query & Reasoning (min 10 characters)'
                                  : currentQuestion.questionType === 'CODING'
                                  ? 'Your Solution Approach / Code & Complexity (min 10 characters)'
                                  : currentQuestion.questionType === 'DEBUGGING'
                                  ? 'Root Cause & Fixed Code (min 10 characters)'
                                  : 'Your Answer (min 10 characters)'}
                              </label>
                              <textarea
                                id="interview-answer-box"
                                className={`cp-mod__textarea ${isCodeEditor ? 'cp-iv__editor--mono' : ''}`}
                                style={{ minHeight: isCodeEditor ? 175 : 135 }}
                                value={answerDrafts[currentQuestion.id] ?? currentQuestion.userAnswer ?? ''}
                                onChange={(e) =>
                                  setAnswerDrafts((prev) => ({
                                    ...prev,
                                    [currentQuestion.id]: e.target.value,
                                  }))
                                }
                                placeholder={
                                  currentQuestion.questionType === 'SQL'
                                    ? 'SELECT ... FROM ... WHERE ...;\n-- Brief note on edge cases or indexing'
                                    : currentQuestion.questionType === 'CODING'
                                    ? '// Write your logic/pseudocode or code + Time/Space complexity'
                                    : currentQuestion.questionType === 'DEBUGGING'
                                    ? '// Explain the bug, fix it, and note any edge cases'
                                    : 'Structure your technical or STAR response clearly...'
                                }
                              />
                            </div>
                          )}

                          {answerError && (
                            <span role="alert" className="cp-field__error">
                              {answerError}
                            </span>
                          )}

                          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                            <span style={{ fontSize: '0.76rem', color: 'var(--text-muted)' }}>
                              {isMcq
                                ? 'Submitting grades deterministically on the backend (no AI call).'
                                : currentQuestion.aiScore != null
                                ? 'Re-evaluating replaces the previous stored answer and score.'
                                : 'Written answer text is sent to your configured AI provider for rubric scoring.'}
                            </span>
                            <Button
                              type="submit"
                              variant="primary"
                              loading={evaluatingId === currentQuestion.id}
                              disabled={
                                evaluatingId === currentQuestion.id || Boolean(currentQuestion.evaluationInProgress)
                              }
                            >
                              <Send size={15} />
                              {isMcq
                                ? currentQuestion.aiScore != null
                                  ? 'Re-submit Option'
                                  : 'Submit Answer'
                                : currentQuestion.aiScore != null
                                ? 'Re-evaluate Answer'
                                : 'Evaluate Answer'}
                            </Button>
                          </div>
                        </form>

                        <EvaluationResultPanel
                          question={currentQuestion}
                          codeEvalDisclaimer={catalog.codeEvaluationDisclaimer}
                        />
                      </div>
                    )}

                    {/* Adaptive Controls & Session End Actions */}
                    {!['COMPLETED', 'ENDED_EARLY'].includes(sessionMetrics?.status) && (
                      <div className="cp-iv__adaptive-bar">
                        <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
                          {selectedSession.mode === 'ADAPTIVE' && (
                            <>
                              <Button
                                variant="secondary"
                                size="sm"
                                loading={generatingNext}
                                disabled={generatingNext || !canAskFollowUp}
                                title={selectedSession.followUpStatusMessage || ''}
                                onClick={() => handleGenerateNext(true)}
                              >
                                <CornerDownRight size={14} />
                                Ask Follow-Up
                              </Button>
                              <Button
                                variant="primary"
                                size="sm"
                                loading={generatingNext}
                                disabled={generatingNext || !canGenerateNextCore}
                                onClick={() => handleGenerateNext(false)}
                              >
                                <ArrowRight size={14} />
                                Next Question
                              </Button>
                            </>
                          )}
                          {selectedSession.mode === 'ADAPTIVE' && selectedSession.followUpStatusMessage && !canAskFollowUp && !hasUnanswered && (
                            <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                              {selectedSession.followUpStatusMessage}
                            </span>
                          )}
                        </div>

                        <div style={{ display: 'flex', gap: '0.45rem', flexWrap: 'wrap' }}>
                          {confirmEndEarly ? (
                            <>
                              <Button variant="ghost" size="sm" onClick={() => setConfirmEndEarly(false)}>
                                Cancel
                              </Button>
                              <Button
                                variant="secondary"
                                size="sm"
                                loading={completing}
                                onClick={() => handleCompleteSession(true)}
                              >
                                Confirm End Early
                              </Button>
                            </>
                          ) : (
                            <Button
                              variant="ghost"
                              size="sm"
                              disabled={completing}
                              onClick={() => setConfirmEndEarly(true)}
                            >
                              <Flag size={14} />
                              End Session Early
                            </Button>
                          )}
                        </div>
                      </div>
                    )}
                  </Card>

                  {showReport && activeReport && <SessionReportPanel report={activeReport} />}
                </>
              ) : (
                <EmptyState
                  icon={<Mic size={36} color="var(--cp-terracotta)" />}
                  title="No mock interview selected"
                  description="Choose Adaptive Mock Interview, Topic & Format Practice, or Batch Interview on the left to start practicing."
                />
              )}
            </div>
            )}
          </div>
        )}
      </div>
    </PageTransition>
  );
}
