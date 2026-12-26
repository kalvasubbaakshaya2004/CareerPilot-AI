const FALLBACK_BASE_URL = import.meta.env.PROD ? '' : 'http://localhost:8080';
const DEFAULT_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? FALLBACK_BASE_URL).replace(/\/+$/, '');
const DEFAULT_TIMEOUT_MS = Number(import.meta.env.VITE_API_TIMEOUT_MS || 50000);
const AI_TIMEOUT_MS = Number(import.meta.env.VITE_AI_TIMEOUT_MS || 150000);

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

export class ApiError extends Error {
  constructor(message, status = null, fieldErrors = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

export function readCookie(name) {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const prefix = `${name}=`;
  const parts = document.cookie.split(';');
  for (const part of parts) {
    const trimmed = part.trim();
    if (trimmed.startsWith(prefix)) {
      return decodeURIComponent(trimmed.slice(prefix.length));
    }
  }
  return null;
}

class CareerPilotApiClient {
  constructor({ baseUrl = DEFAULT_BASE_URL, timeoutMs = DEFAULT_TIMEOUT_MS, aiTimeoutMs = AI_TIMEOUT_MS } = {}) {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
    this.timeoutMs = timeoutMs;
    this.aiTimeoutMs = aiTimeoutMs;
    this.unauthorizedHandler = null;
  }

  setUnauthorizedHandler(fn) {
    this.unauthorizedHandler = typeof fn === 'function' ? fn : null;
  }

  async ensureCsrfToken() {
    let token = readCookie('XSRF-TOKEN');
    if (!token) {
      await this.request('/api/auth/csrf', { method: 'GET', skipAuthRedirect: true });
      token = readCookie('XSRF-TOKEN');
    }
    return token;
  }

  async request(
    path,
    { method = 'GET', body, headers = {}, timeoutMs = this.timeoutMs, isFormData = false, skipAuthRedirect = false, signal } = {}
  ) {
    const upperMethod = method.toUpperCase();
    const requestHeaders = { ...headers };

    if (MUTATING_METHODS.has(upperMethod)) {
      const xsrf = readCookie('XSRF-TOKEN') || (path !== '/api/auth/csrf' ? await this.ensureCsrfToken() : null);
      if (xsrf && !requestHeaders['X-XSRF-TOKEN']) {
        requestHeaders['X-XSRF-TOKEN'] = xsrf;
      }
    }

    if (!isFormData && body !== undefined && !requestHeaders['Content-Type']) {
      requestHeaders['Content-Type'] = 'application/json';
    }

    const controller = new AbortController();
    let timedOut = false;
    let abortedByCaller = false;
    const onCallerAbort = () => {
      abortedByCaller = true;
      controller.abort();
    };
    if (signal) {
      if (signal.aborted) {
        const cancelErr = new ApiError('Request cancelled.', null);
        cancelErr.name = 'AbortError';
        cancelErr.isCancelled = true;
        throw cancelErr;
      }
      signal.addEventListener('abort', onCallerAbort, { once: true });
    }
    const timer = window.setTimeout(() => {
      timedOut = true;
      controller.abort();
    }, timeoutMs);

    try {
      const response = await fetch(`${this.baseUrl}${path}`, {
        method: upperMethod,
        credentials: 'include',
        headers: requestHeaders,
        body: isFormData ? body : body !== undefined ? JSON.stringify(body) : undefined,
        signal: controller.signal,
      });

      if (response.status === 401 && !skipAuthRedirect && this.unauthorizedHandler) {
        this.unauthorizedHandler();
      }

      if (!response.ok) {
        let message = `Request failed with status ${response.status}`;
        let fieldErrors = {};
        try {
          const errJson = await response.json();
          message = errJson.message || errJson.error || message;
          fieldErrors = errJson.fieldErrors || {};
        } catch {
          const text = await response.text().catch(() => '');
          if (text) {
            message = text.slice(0, 300);
          }
        }
        throw new ApiError(message, response.status, fieldErrors);
      }

      if (response.status === 204) {
        return null;
      }
      const text = await response.text();
      return text ? JSON.parse(text) : null;
    } catch (error) {
      if (error instanceof ApiError) {
        throw error;
      }
      if (error?.name === 'AbortError') {
        if (abortedByCaller && !timedOut) {
          const cancelErr = new ApiError('Request cancelled.', null);
          cancelErr.name = 'AbortError';
          cancelErr.isCancelled = true;
          throw cancelErr;
        }
        throw new ApiError('Request timed out. The server took too long to respond.', 408);
      }
      const targetOrigin =
        this.baseUrl || (typeof window !== 'undefined' ? window.location.origin : 'same origin');
      throw new ApiError(
        `Cannot reach CareerPilot backend at ${targetOrigin}. Ensure Spring Boot is running.`,
        null
      );
    } finally {
      window.clearTimeout(timer);
      if (signal) {
        signal.removeEventListener('abort', onCallerAbort);
      }
    }
  }

  // --- Authentication & Profile ---
  fetchCsrf() {
    return this.request('/api/auth/csrf', { method: 'GET', skipAuthRedirect: true });
  }

  register(payload) {
    return this.request('/api/auth/register', { method: 'POST', body: payload, skipAuthRedirect: true });
  }

  login(payload) {
    return this.request('/api/auth/login', { method: 'POST', body: payload, skipAuthRedirect: true });
  }

  logout() {
    return this.request('/api/auth/logout', { method: 'POST', skipAuthRedirect: true });
  }

  getMe() {
    return this.request('/api/auth/me', { method: 'GET', skipAuthRedirect: true });
  }

  getRecoveryStatus() {
    return this.request('/api/auth/recovery-status', { method: 'GET', skipAuthRedirect: true });
  }

  forgotPassword(email) {
    return this.request('/api/auth/forgot-password', { method: 'POST', body: { email }, skipAuthRedirect: true });
  }

  resetPassword(payload) {
    return this.request('/api/auth/reset-password', { method: 'POST', body: payload, skipAuthRedirect: true });
  }

  getProfile() {
    return this.request('/api/profile');
  }

  updateProfile(payload) {
    return this.request('/api/profile', { method: 'PUT', body: payload });
  }

  // --- Core Modules ---
  health() {
    return this.request('/actuator/health', { timeoutMs: 5000, skipAuthRedirect: true });
  }

  getDashboard() {
    return this.request('/api/dashboard');
  }

  // --- Job Applications ---
  listJobs(params = {}) {
    const query = new URLSearchParams();
    if (params.status && params.status !== 'ALL') query.set('status', params.status);
    if (params.search && params.search.trim()) query.set('search', params.search.trim());
    const qs = query.toString();
    return this.request(`/api/jobs${qs ? `?${qs}` : ''}`);
  }

  getJobStats() {
    return this.request('/api/jobs/stats');
  }

  getJob(id) {
    return this.request(`/api/jobs/${id}`);
  }

  createJob(payload) {
    return this.request('/api/jobs', { method: 'POST', body: payload });
  }

  updateJob(id, payload) {
    return this.request(`/api/jobs/${id}`, { method: 'PUT', body: payload });
  }

  updateJobStatus(id, status) {
    return this.request(`/api/jobs/${id}/status`, { method: 'PATCH', body: { status } });
  }

  deleteJob(id) {
    return this.request(`/api/jobs/${id}`, { method: 'DELETE' });
  }

  // --- Resumes & JD Comparisons ---
  listResumes() {
    return this.request('/api/resumes');
  }

  getResume(id) {
    return this.request(`/api/resumes/${id}`);
  }

  uploadResume(fileOrFormData, title) {
    let formData;
    if (typeof FormData !== 'undefined' && fileOrFormData instanceof FormData) {
      formData = fileOrFormData;
    } else {
      formData = new FormData();
      formData.append('file', fileOrFormData);
      if (title && title.trim()) {
        formData.append('title', title.trim());
      }
    }
    return this.request('/api/resumes/upload', {
      method: 'POST',
      body: formData,
      isFormData: true,
    });
  }

  createResumeText(payload) {
    return this.request('/api/resumes', { method: 'POST', body: payload });
  }

  analyzeResume(id, targetRole) {
    return this.request(`/api/resumes/${id}/analyze`, {
      method: 'POST',
      body: targetRole ? { targetRole } : {},
      timeoutMs: this.aiTimeoutMs,
    });
  }

  deleteResume(id) {
    return this.request(`/api/resumes/${id}`, { method: 'DELETE' });
  }

  listComparisons() {
    return this.request('/api/comparisons');
  }

  compareResumeWithJd(payload) {
    return this.request('/api/comparisons', {
      method: 'POST',
      body: payload,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  // --- Mock Interviews ---
  getInterviewCatalog() {
    return this.request('/api/interviews/catalog');
  }

  listInterviewSessions() {
    return this.request('/api/interviews/sessions');
  }

  getInterviewSession(id) {
    return this.request(`/api/interviews/sessions/${id}`);
  }

  getInterviewSessionReport(id) {
    return this.request(`/api/interviews/sessions/${id}/report`);
  }

  getInterviewGroundingPreview(resumeId) {
    const query = resumeId ? `?resumeId=${encodeURIComponent(resumeId)}` : '';
    return this.request(`/api/interviews/grounding-preview${query}`);
  }

  createInterviewSession(payload) {
    return this.request('/api/interviews/sessions', {
      method: 'POST',
      body: payload,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  generateNextInterviewQuestion(sessionId, payload = {}) {
    return this.request(`/api/interviews/sessions/${sessionId}/next`, {
      method: 'POST',
      body: payload,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  revealInterviewHint(questionId) {
    return this.request(`/api/interviews/questions/${questionId}/hint`, {
      method: 'POST',
    });
  }

  completeInterviewSession(sessionId, endEarly = false) {
    return this.request(`/api/interviews/sessions/${sessionId}/complete`, {
      method: 'POST',
      body: { endEarly },
    });
  }

  evaluateInterviewAnswer(questionId, answerOrPayload) {
    const body =
      typeof answerOrPayload === 'object' && answerOrPayload !== null
        ? answerOrPayload
        : { answer: answerOrPayload };
    return this.request(`/api/interviews/questions/${questionId}/evaluate`, {
      method: 'POST',
      body,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  deleteInterviewSession(id) {
    return this.request(`/api/interviews/sessions/${id}`, { method: 'DELETE' });
  }

  // --- Phase 4C: Interview Analytics, Prep Plans & Cross-Module Integration ---
  getInterviewAnalytics(params = {}) {
    const query = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null && String(v).trim() !== '' && v !== 'ALL') {
        query.set(k, String(v).trim());
      }
    });
    const qs = query.toString();
    return this.request(`/api/interviews/analytics${qs ? `?${qs}` : ''}`);
  }

  addWeakTopicRevisionTask(payload) {
    return this.request('/api/interviews/analytics/revision-task', { method: 'POST', body: payload });
  }

  trackWeakInterviewSkill(payload) {
    return this.request('/api/interviews/analytics/track-skill', { method: 'POST', body: payload });
  }

  getInterviewJobContext({ jobListingId, jobApplicationId, resumeId } = {}) {
    const query = new URLSearchParams();
    if (jobListingId) query.set('jobListingId', String(jobListingId));
    if (jobApplicationId) query.set('jobApplicationId', String(jobApplicationId));
    if (resumeId) query.set('resumeId', String(resumeId));
    return this.request(`/api/interviews/job-context?${query.toString()}`);
  }

  listPrepPlans() {
    return this.request('/api/interviews/prep-plans');
  }

  getPrepPlan(id) {
    return this.request(`/api/interviews/prep-plans/${id}`);
  }

  createPrepPlan(payload) {
    return this.request('/api/interviews/prep-plans', {
      method: 'POST',
      body: payload,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  regeneratePrepPlan(id) {
    return this.request(`/api/interviews/prep-plans/${id}/regenerate`, {
      method: 'POST',
      timeoutMs: this.aiTimeoutMs,
    });
  }

  updatePrepPlan(id, payload) {
    return this.request(`/api/interviews/prep-plans/${id}`, { method: 'PUT', body: payload });
  }

  deletePrepPlan(id) {
    return this.request(`/api/interviews/prep-plans/${id}`, { method: 'DELETE' });
  }

  addPrepPlanTask(planId, payload) {
    return this.request(`/api/interviews/prep-plans/${planId}/tasks`, { method: 'POST', body: payload });
  }

  updatePrepPlanTask(planId, taskId, payload) {
    return this.request(`/api/interviews/prep-plans/${planId}/tasks/${taskId}`, { method: 'PUT', body: payload });
  }

  togglePrepPlanTask(planId, taskId) {
    return this.request(`/api/interviews/prep-plans/${planId}/tasks/${taskId}/toggle`, { method: 'PATCH' });
  }

  deletePrepPlanTask(planId, taskId) {
    return this.request(`/api/interviews/prep-plans/${planId}/tasks/${taskId}`, { method: 'DELETE' });
  }

  syncPrepPlanToPlanner(planId, taskIds) {
    return this.request(`/api/interviews/prep-plans/${planId}/sync-planner`, {
      method: 'POST',
      body: taskIds && taskIds.length > 0 ? { taskIds } : {},
    });
  }

  // --- Skills & Learning Logs ---
  listSkills(category) {
    const query = new URLSearchParams();
    if (category && category !== 'ALL') {
      query.set('category', category);
    }
    const qs = query.toString();
    return this.request(`/api/skills${qs ? `?${qs}` : ''}`);
  }

  createSkill(payload) {
    return this.request('/api/skills', { method: 'POST', body: payload });
  }

  updateSkill(id, payload) {
    return this.request(`/api/skills/${id}`, { method: 'PUT', body: payload });
  }

  deleteSkill(id) {
    return this.request(`/api/skills/${id}`, { method: 'DELETE' });
  }

  listSkillLogs(id) {
    return this.request(`/api/skills/${id}/logs`);
  }

  addSkillLog(id, payload) {
    return this.request(`/api/skills/${id}/logs`, { method: 'POST', body: payload });
  }

  generateSkillRoadmap(skillId) {
    return this.request(`/api/skills/${skillId}/roadmap`, {
      method: 'POST',
      timeoutMs: this.aiTimeoutMs,
    });
  }

  // --- Daily Planner ---
  listPlannerTasks(date) {
    const query = new URLSearchParams();
    if (date) query.set('date', date);
    const qs = query.toString();
    return this.request(`/api/planner/tasks${qs ? `?${qs}` : ''}`);
  }

  listPlannerRange(start, end) {
    const query = new URLSearchParams();
    if (start) query.set('start', start);
    if (end) query.set('end', end);
    const qs = query.toString();
    return this.request(`/api/planner/tasks/range${qs ? `?${qs}` : ''}`);
  }

  createPlannerTask(payload) {
    return this.request('/api/planner/tasks', { method: 'POST', body: payload });
  }

  updatePlannerTask(id, payload) {
    return this.request(`/api/planner/tasks/${id}`, { method: 'PUT', body: payload });
  }

  togglePlannerTask(id) {
    return this.request(`/api/planner/tasks/${id}/toggle`, { method: 'PATCH' });
  }

  deletePlannerTask(id) {
    return this.request(`/api/planner/tasks/${id}`, { method: 'DELETE' });
  }

  generateDailyPlan(payload) {
    return this.request('/api/planner/ai-plan', {
      method: 'POST',
      body: payload,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  // --- AI Career Assistant ---
  chatAssistant(payload) {
    return this.request('/api/assistant/chat', {
      method: 'POST',
      body: payload,
      timeoutMs: this.aiTimeoutMs,
    });
  }

  // --- Resume-Based AI Job Finder ---
  extractJobFinderProfile(resumeId, forceReextract = false) {
    return this.request('/api/job-finder/extract-profile', {
      method: 'POST',
      body: { resumeId, forceReextract },
      timeoutMs: this.aiTimeoutMs,
    });
  }

  getJobFinderProfile(resumeId) {
    return this.request(`/api/job-finder/profile?resumeId=${encodeURIComponent(resumeId)}`);
  }

  updateJobFinderProfile(payload) {
    return this.request('/api/job-finder/profile', {
      method: 'PUT',
      body: payload,
    });
  }

  searchJobFinder(payload, { signal, timeoutMs } = {}) {
    const defaultSearchTimeoutMs = payload?.refresh ? 70000 : 30000;
    return this.request('/api/job-finder/search', {
      method: 'POST',
      body: payload,
      timeoutMs: timeoutMs ?? defaultSearchTimeoutMs,
      signal,
    });
  }

  saveJobFinderListing(listingId) {
    return this.request(`/api/job-finder/listings/${listingId}/save`, { method: 'POST' });
  }

  dismissJobFinderListing(listingId) {
    return this.request(`/api/job-finder/listings/${listingId}/dismiss`, { method: 'POST' });
  }

  restoreJobFinderListing(listingId) {
    return this.request(`/api/job-finder/listings/${listingId}/restore`, { method: 'POST' });
  }

  trackJobFinderListing(listingId) {
    return this.request(`/api/job-finder/listings/${listingId}/track`, { method: 'POST' });
  }
}

export const apiClient = new CareerPilotApiClient();
export { CareerPilotApiClient };
