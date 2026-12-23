const PROFILE_COMPLETION_CHECKS = [
  {
    key: 'fullName',
    label: 'Full name',
    isComplete: (user, profile) => Boolean((profile?.fullName || user?.fullName || '').trim()),
  },
  {
    key: 'headline',
    label: 'Professional headline',
    isComplete: (_user, profile) => Boolean((profile?.headline || '').trim()),
  },
  {
    key: 'location',
    label: 'Location',
    isComplete: (_user, profile) => Boolean((profile?.location || '').trim()),
  },
  {
    key: 'education',
    label: 'Education details',
    isComplete: (_user, profile) =>
      Boolean((profile?.educationLevel || '').trim() || (profile?.institution || '').trim()),
  },
  {
    key: 'skills',
    label: 'Technical skills',
    isComplete: (_user, profile) => Array.isArray(profile?.skills) && profile.skills.length > 0,
  },
  {
    key: 'experience',
    label: 'Experience level',
    isComplete: (_user, profile) =>
      Boolean((profile?.experienceLevel || '').trim() || (profile?.experienceSummary || '').trim()),
  },
  {
    key: 'targetRoles',
    label: 'Target roles',
    isComplete: (_user, profile) => Array.isArray(profile?.targetRoles) && profile.targetRoles.length > 0,
  },
  {
    key: 'careerGoals',
    label: 'Career goals',
    isComplete: (_user, profile) => Boolean((profile?.careerGoals || '').trim()),
  },
];

const JOB_STATUS_META = [
  { key: 'WISHLIST', label: 'Wishlist', color: '#E3A56C' },
  { key: 'APPLIED', label: 'Applied', color: '#D86D4E' },
  { key: 'SCREENING', label: 'Screening', color: '#9D7BB8' },
  { key: 'INTERVIEW', label: 'Interview', color: '#5F8D68' },
  { key: 'OFFER', label: 'Offer', color: '#3F7D47' },
  { key: 'REJECTED', label: 'Rejected', color: '#9C7F74' },
  { key: 'WITHDRAWN', label: 'Withdrawn', color: '#B6A195' },
];

export function formatLocalIsoDate(dateObj = new Date()) {
  const year = dateObj.getFullYear();
  const month = String(dateObj.getMonth() + 1).padStart(2, '0');
  const day = String(dateObj.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function formatEducationSummary(raw) {
  if (!raw || typeof raw !== 'string') return '';
  return raw
    .replace(/\s+/g, ' ')
    .split(',')
    .map((part) =>
      part
        .trim()
        .replace(/^[;:|/\-\s]+/, '')
        .replace(/[;:|/\-\s]+$/, '')
        .replace(/\(\s*\)/g, '')
        .trim()
    )
    .filter(Boolean)
    .join(', ');
}

export function addDaysIso(isoDate, deltaDays) {
  const [y, m, d] = isoDate.split('-').map(Number);
  const dt = new Date(y, m - 1, d);
  dt.setDate(dt.getDate() + deltaDays);
  return formatLocalIsoDate(dt);
}

/**
 * Computes transparent profile completion from real user and UserProfile fields.
 */
export function calculateProfileCompletion(user, profile) {
  const missingFields = [];
  let completedCount = 0;

  for (const check of PROFILE_COMPLETION_CHECKS) {
    if (check.isComplete(user, profile)) {
      completedCount += 1;
    } else {
      missingFields.push({ key: check.key, label: check.label });
    }
  }

  const totalCount = PROFILE_COMPLETION_CHECKS.length;
  const percent = Math.round((completedCount / totalCount) * 100);

  return {
    percent,
    completedCount,
    totalCount,
    missingFields,
  };
}

/**
 * Computes a transparent 0-100 Career Readiness Score strictly from live user metrics.
 */
export function calculateCareerReadiness({ dashboard, profileCompletion, skills = [] }) {
  const safeDash = dashboard || {};
  const profPercent = profileCompletion?.percent ?? 0;

  // 1. Profile foundation (max 20)
  const profilePoints = Math.round((profPercent / 100) * 20);
  const profileDetail = `${profileCompletion?.completedCount ?? 0} of ${
    profileCompletion?.totalCount ?? PROFILE_COMPLETION_CHECKS.length
  } profile sections filled`;

  // 2. Resume ATS quality (max 25)
  const resumeCount = Number(safeDash.resumeCount || 0);
  const avgAts = Number(safeDash.averageAtsScore || 0);
  let resumePoints = 0;
  let resumeDetail = 'Upload a resume to evaluate ATS readiness';
  if (resumeCount > 0 && avgAts > 0) {
    resumePoints = Math.round((Math.min(100, Math.max(0, avgAts)) / 100) * 25);
    resumeDetail = `Avg ATS score ${avgAts}/100 across ${resumeCount} resume${resumeCount > 1 ? 's' : ''}`;
  } else if (resumeCount > 0) {
    resumePoints = 5;
    resumeDetail = `${resumeCount} resume uploaded; run AI ATS analysis for full score`;
  }

  // 3. Skill mastery (max 20)
  const skillCount = Number(safeDash.skillCount || skills.length || 0);
  let skillPoints = 0;
  let skillDetail = 'Add target skills to track mastery progress';
  if (skills.length > 0) {
    const ratioSum = skills.reduce((sum, s) => {
      const target = Math.max(1, Number(s.targetLevel || 4));
      const current = Math.max(0, Number(s.currentLevel || 1));
      return sum + Math.min(1, current / target);
    }, 0);
    const avgRatio = ratioSum / skills.length;
    skillPoints = Math.round(avgRatio * 20);
    const proficientCount = skills.filter(
      (s) => s.status === 'PROFICIENT' || Number(s.currentLevel || 0) >= Number(s.targetLevel || 5)
    ).length;
    skillDetail = `${proficientCount}/${skills.length} tracked skills at target level`;
  } else if (skillCount > 0) {
    skillPoints = Math.min(10, skillCount * 2);
    skillDetail = `${skillCount} skills tracked`;
  }

  // 4. Mock interview practice (max 15)
  const sessionCount = Number(safeDash.interviewSessionCount || 0);
  const interviewPoints = Math.min(15, sessionCount * 5);
  const interviewDetail =
    sessionCount > 0
      ? `${sessionCount} mock interview session${sessionCount > 1 ? 's' : ''} completed`
      : 'Complete a mock interview session (+5 pts each, up to 15)';

  // 5. Execution & consistency (max 20)
  const activeApps = Number(safeDash.jobStats?.activeApplications || 0);
  const interviews = Number(safeDash.jobStats?.interviews || 0);
  const offers = Number(safeDash.jobStats?.offers || 0);
  const todayTotal = Number(safeDash.todayTaskCount || 0);
  const todayDone = Number(safeDash.todayCompletedCount || 0);

  const pipelinePoints = Math.min(10, activeApps * 2 + interviews * 3 + offers * 4);
  const plannerPoints = todayTotal > 0 ? Math.round((todayDone / todayTotal) * 10) : 0;
  const executionPoints = pipelinePoints + plannerPoints;
  const executionDetail = `${activeApps} active application${activeApps === 1 ? '' : 's'}, ${todayDone}/${todayTotal} today's goals done`;

  const score = Math.min(100, profilePoints + resumePoints + skillPoints + interviewPoints + executionPoints);

  let band = 'Getting Started';
  if (score >= 80) band = 'Interview Ready';
  else if (score >= 55) band = 'Strong Momentum';
  else if (score >= 30) band = 'Building Foundation';

  return {
    score,
    band,
    criteria: [
      {
        key: 'profile',
        label: 'Profile Foundation',
        score: profilePoints,
        maxScore: 20,
        detail: profileDetail,
        actionPath: '/app/settings',
      },
      {
        key: 'resume',
        label: 'Resume ATS Quality',
        score: resumePoints,
        maxScore: 25,
        detail: resumeDetail,
        actionPath: '/app/resume-studio',
      },
      {
        key: 'skills',
        label: 'Skill Mastery',
        score: skillPoints,
        maxScore: 20,
        detail: skillDetail,
        actionPath: '/app/skills',
      },
      {
        key: 'interview',
        label: 'Interview Practice',
        score: interviewPoints,
        maxScore: 15,
        detail: interviewDetail,
        actionPath: '/app/mock-interview',
      },
      {
        key: 'execution',
        label: 'Execution & Pipeline',
        score: executionPoints,
        maxScore: 20,
        detail: executionDetail,
        actionPath: '/app/roadmap',
      },
    ],
  };
}

/**
 * Aggregates real planner tasks into daily buckets for the trailing N days.
 */
export function buildWeeklyPlannerSeries(tasks = [], todayIso = formatLocalIsoDate(), days = 7) {
  const byDate = new Map();
  for (let offset = -(days - 1); offset <= 0; offset += 1) {
    const iso = addDaysIso(todayIso, offset);
    const [y, m, d] = iso.split('-').map(Number);
    const shortLabel = new Date(y, m - 1, d).toLocaleDateString('en-US', { weekday: 'short' });
    byDate.set(iso, {
      date: iso,
      label: offset === 0 ? 'Today' : shortLabel,
      completed: 0,
      pending: 0,
      total: 0,
      minutesPlanned: 0,
    });
  }

  for (const task of tasks) {
    if (!task?.taskDate || !byDate.has(task.taskDate)) continue;
    const bucket = byDate.get(task.taskDate);
    bucket.total += 1;
    bucket.minutesPlanned += Number(task.estimatedMinutes || 0);
    if (task.completed) {
      bucket.completed += 1;
    } else {
      bucket.pending += 1;
    }
  }

  return Array.from(byDate.values());
}

/**
 * Computes consecutive days ending today (or yesterday if today has no completed tasks yet)
 * with at least one completed planner task.
 */
export function calculatePrepStreak(tasks = [], todayIso = formatLocalIsoDate()) {
  const completedDates = new Set(
    tasks.filter((t) => t?.completed && t?.taskDate).map((t) => t.taskDate)
  );
  if (completedDates.size === 0) return 0;

  let cursor = completedDates.has(todayIso) ? todayIso : addDaysIso(todayIso, -1);
  if (!completedDates.has(cursor)) return 0;

  let streak = 0;
  while (completedDates.has(cursor)) {
    streak += 1;
    cursor = addDaysIso(cursor, -1);
  }
  return streak;
}

/**
 * Maps JobStatsResponse.byStatus into Recharts-ready series using real counts only.
 */
export function buildApplicationPipelineSeries(jobStats) {
  const byStatus = jobStats?.byStatus || {};
  return JOB_STATUS_META.map((item) => ({
    status: item.key,
    name: item.label,
    count: Number(byStatus[item.key] || 0),
    color: item.color,
  })).filter((item) => item.count > 0);
}

/**
 * Maps SkillResponse list into level/category progress bars.
 */
export function buildSkillProgressSummary(skills = []) {
  return skills.slice(0, 6).map((skill) => {
    const current = Number(skill.currentLevel || 1);
    const target = Math.max(1, Number(skill.targetLevel || 5));
    const percent = Math.min(100, Math.round((current / target) * 100));
    return {
      id: skill.id,
      name: skill.name,
      category: skill.category,
      status: skill.status,
      currentLevel: current,
      targetLevel: target,
      hoursLogged: Number(skill.hoursLogged || 0),
      targetHours: Number(skill.targetHours || 0),
      percent,
    };
  });
}

/**
 * Derives concrete next actions from real user gaps (never fabricated AI telemetry).
 */
export function buildActionableRecommendations({ dashboard, profileCompletion, skills = [] }) {
  const actions = [];
  const dash = dashboard || {};

  if (profileCompletion && profileCompletion.missingFields.length > 0) {
    actions.push({
      id: 'complete-profile',
      title: `Finish ${profileCompletion.missingFields.length} profile detail${
        profileCompletion.missingFields.length > 1 ? 's' : ''
      }`,
      description: `Missing: ${profileCompletion.missingFields
        .slice(0, 3)
        .map((f) => f.label)
        .join(', ')}.`,
      ctaLabel: 'Update Profile',
      path: '/app/settings',
      tone: 'peach',
    });
  }

  if (Number(dash.resumeCount || 0) === 0) {
    actions.push({
      id: 'upload-resume',
      title: 'Upload your primary resume',
      description: 'Get an ATS score breakdown and tailored keyword feedback.',
      ctaLabel: 'Open Resume Studio',
      path: '/app/resume-studio',
      tone: 'terracotta',
    });
  } else if (Number(dash.averageAtsScore || 0) === 0) {
    actions.push({
      id: 'analyze-resume',
      title: 'Run ATS evaluation on your resume',
      description: 'You have a resume saved; run AI analysis to unlock your ATS readiness score.',
      ctaLabel: 'Analyze Resume',
      path: '/app/resume-studio',
      tone: 'terracotta',
    });
  }

  if (Number(dash.skillCount || skills.length || 0) === 0) {
    actions.push({
      id: 'add-skills',
      title: 'Set up your skill tracker',
      description: 'Track study hours and generate a personalized roadmap for priority skills.',
      ctaLabel: 'Track Skills',
      path: '/app/skills',
      tone: 'sage',
    });
  }

  if (Number(dash.interviewSessionCount || 0) === 0) {
    actions.push({
      id: 'first-interview',
      title: 'Practice a mock interview',
      description: 'Generate role-specific questions and receive detailed answer scoring.',
      ctaLabel: 'Start Practice',
      path: '/app/mock-interview',
      tone: 'lavender',
    });
  }

  if (Number(dash.todayTaskCount || 0) === 0) {
    actions.push({
      id: 'plan-today',
      title: "Plan today's preparation goals",
      description: 'Add study or application milestones for today or generate an AI daily plan.',
      ctaLabel: 'Open Roadmap',
      path: '/app/roadmap',
      tone: 'sage',
    });
  }

  if (Number(dash.jobStats?.total || 0) === 0) {
    actions.push({
      id: 'track-job',
      title: 'Track your first job opportunity',
      description: 'Keep deadlines, statuses, and role descriptions organized in one board.',
      ctaLabel: 'Track Applications',
      path: '/app/applications',
      tone: 'peach',
    });
  }

  return actions.slice(0, 4);
}

/**
 * Generates live workspace notifications strictly from authenticated API responses.
 */
export function buildWorkspaceNotifications({ dashboard, profileCompletion }) {
  const items = [];
  const dash = dashboard || {};
  const deadlines = Array.isArray(dash.upcomingDeadlines) ? dash.upcomingDeadlines : [];

  for (const job of deadlines.slice(0, 3)) {
    items.push({
      id: `deadline-${job.id}`,
      title: `Upcoming deadline: ${job.company}`,
      detail: `${job.roleTitle} deadline on ${job.deadlineDate}.`,
      path: '/app/applications',
      unread: true,
    });
  }

  const todayTotal = Number(dash.todayTaskCount || 0);
  const todayDone = Number(dash.todayCompletedCount || 0);
  const remaining = Math.max(0, todayTotal - todayDone);
  if (remaining > 0) {
    items.push({
      id: 'today-tasks',
      title: `${remaining} goal${remaining > 1 ? 's' : ''} remaining today`,
      detail: `${todayDone} of ${todayTotal} daily preparation tasks completed.`,
      path: '/app/roadmap',
      unread: true,
    });
  }

  if (profileCompletion && profileCompletion.percent < 100) {
    items.push({
      id: 'profile-incomplete',
      title: `Profile ${profileCompletion.percent}% complete`,
      detail: `Add ${profileCompletion.missingFields[0]?.label || 'remaining details'} to sharpen AI personalization.`,
      path: '/app/settings',
      unread: false,
    });
  }

  if (dash.aiStatus) {
    items.push({
      id: 'ai-engine-status',
      title: dash.aiStatus.configured ? 'AI Engine Ready' : 'AI Provider Not Configured',
      detail: dash.aiStatus.configured
        ? `Primary: ${dash.aiStatus.primaryProvider} (${dash.aiStatus.model})`
        : 'Configure an API key in backend .env to enable AI features.',
      path: '/app/resume-studio',
      unread: !dash.aiStatus.configured,
    });
  }

  return items;
}
