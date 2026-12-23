import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  LogOut,
  Plus,
  Save,
  Sparkles,
  X,
} from 'lucide-react';
import { CareerGrowthIllustration } from '../components/illustrations/CareerGrowthIllustration';
import { HeroWorkspaceIllustration } from '../components/illustrations/HeroWorkspaceIllustration';
import { Button } from '../components/ui/Button';
import { Badge, Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { BrandMark, PageTransition } from '../components/ui/MotionPrimitives';
import { ThemeToggle } from '../components/ui/ThemeToggle';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import './OnboardingPage.css';

const STEPS = [
  { number: 1, title: 'Welcome', optional: false },
  { number: 2, title: 'Personal & Education', optional: false },
  { number: 3, title: 'Technical Skills', optional: true },
  { number: 4, title: 'Experience', optional: true },
  { number: 5, title: 'Target Roles', optional: false },
  { number: 6, title: 'Goals & Learning', optional: true },
];

const SUGGESTED_SKILLS = [
  'Java',
  'Spring Boot',
  'Python',
  'React',
  'SQL / MySQL',
  'Docker',
  'System Design',
  'Data Structures',
];

const SUGGESTED_ROLES = [
  'Backend Engineer',
  'Java Developer',
  'Full-Stack Developer',
  'Software Engineer (Fresher)',
  'AI / ML Engineer',
  'Data Engineer',
];

export function OnboardingPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const { user, profile, updateProfile, clearJustOnboarded, logout } = useAuth();

  const [step, setStep] = useState(1);
  const [completed, setCompleted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errors, setErrors] = useState({});

  const [headline, setHeadline] = useState(profile?.headline || '');
  const [location, setLocation] = useState(profile?.location || '');
  const [phone, setPhone] = useState(profile?.phone || '');
  const [educationLevel, setEducationLevel] = useState(profile?.educationLevel || '');
  const [institution, setInstitution] = useState(profile?.institution || '');
  const [graduationYear, setGraduationYear] = useState(profile?.graduationYear ? String(profile.graduationYear) : '');
  const [bio, setBio] = useState(profile?.bio || '');

  const [skills, setSkills] = useState(profile?.skills || []);
  const [skillDraft, setSkillDraft] = useState('');

  const [experienceLevel, setExperienceLevel] = useState(profile?.experienceLevel || 'Fresher / Student');
  const [experienceSummary, setExperienceSummary] = useState(profile?.experienceSummary || '');

  const [targetRoles, setTargetRoles] = useState(profile?.targetRoles || []);
  const [roleDraft, setRoleDraft] = useState('');

  const [careerGoals, setCareerGoals] = useState(profile?.careerGoals || '');
  const [learningPreferences, setLearningPreferences] = useState(profile?.learningPreferences || '');
  const [weeklyStudyHours, setWeeklyStudyHours] = useState(
    profile?.weeklyStudyHours ? String(profile.weeklyStudyHours) : '10'
  );

  const buildPayload = (markComplete = false) => ({
    headline: headline.trim() || null,
    location: location.trim() || null,
    phone: phone.trim() || null,
    educationLevel: educationLevel.trim() || null,
    institution: institution.trim() || null,
    graduationYear: graduationYear ? Number(graduationYear) : null,
    bio: bio.trim() || null,
    skills,
    experienceLevel: experienceLevel || null,
    experienceSummary: experienceSummary.trim() || null,
    targetRoles,
    careerGoals: careerGoals.trim() || null,
    learningPreferences: learningPreferences.trim() || null,
    weeklyStudyHours: weeklyStudyHours ? Number(weeklyStudyHours) : null,
    onboardingCompleted: markComplete,
  });

  const validateCurrentStep = () => {
    const nextErrors = {};
    if (step === 2) {
      if (!headline.trim()) {
        nextErrors.headline = 'Add a short career headline (e.g., Java Backend Engineer or CS Graduate).';
      }
      if (!educationLevel.trim()) {
        nextErrors.educationLevel = 'Please specify your degree or education level.';
      }
      if (graduationYear && (Number(graduationYear) < 1950 || Number(graduationYear) > 2040)) {
        nextErrors.graduationYear = 'Enter a valid year between 1950 and 2040.';
      }
    }
    if (step === 5 && targetRoles.length === 0) {
      nextErrors.targetRoles = 'Select or add at least one target job role.';
    }
    setErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const handleSaveProgress = async () => {
    setSaving(true);
    try {
      await updateProfile(buildPayload(false));
      toast.success('Progress saved', 'Your profile draft has been saved to your account.');
    } catch (err) {
      toast.error('Could not save progress', err?.message || 'Please try again.');
    } finally {
      setSaving(false);
    }
  };

  const handleNext = async () => {
    if (!validateCurrentStep()) return;
    if (step < 6) {
      setStep((s) => s + 1);
      return;
    }
    setSaving(true);
    try {
      await updateProfile(buildPayload(true));
      setCompleted(true);
      toast.success('Onboarding complete!', 'Your CareerPilot workspace is personalized and ready.');
    } catch (err) {
      toast.error('Failed to finish onboarding', err?.message || 'Please review your fields.');
    } finally {
      setSaving(false);
    }
  };

  const handleSkip = () => {
    setErrors({});
    if (step < 6) {
      setStep((s) => s + 1);
    } else {
      handleNext();
    }
  };

  const addChip = (value, list, setter, clearDraft) => {
    const clean = value.trim();
    if (!clean) return;
    if (!list.some((item) => item.toLowerCase() === clean.toLowerCase())) {
      setter([...list, clean]);
    }
    clearDraft('');
  };

  const toggleSuggested = (item, list, setter) => {
    if (list.includes(item)) {
      setter(list.filter((x) => x !== item));
    } else {
      setter([...list, item]);
    }
  };

  if (completed) {
    return (
      <PageTransition className="cp-onboard-shell">
        <div className="cp-onboard-container">
          <Card variant="sage" style={{ padding: '2.25rem', textAlign: 'center' }}>
            <div style={{ maxWidth: 340, margin: '0 auto 1.25rem' }}>
              <CareerGrowthIllustration />
            </div>
            <Badge tone="sage">
              <CheckCircle2 size={14} aria-hidden="true" /> Setup Complete
            </Badge>
            <h1 style={{ fontSize: '2.1rem', marginTop: '0.85rem' }}>
              You’re all set, {user?.fullName || 'CareerPilot'}!
            </h1>
            <p style={{ maxWidth: 520, margin: '0.75rem auto 1.5rem' }}>
              Your profile ({headline || 'Career Explorer'}) with {skills.length} skills and{' '}
              {targetRoles.length} target roles is saved. You can update these anytime in Settings.
            </p>
            <Button
              size="lg"
              variant="primary"
              onClick={() => {
                clearJustOnboarded();
                navigate('/app/dashboard', { replace: true });
              }}
            >
              Open Career Command Center <ArrowRight size={18} aria-hidden="true" />
            </Button>
          </Card>
        </div>
      </PageTransition>
    );
  }

  const currentMeta = STEPS[step - 1];

  return (
    <PageTransition className="cp-onboard-shell">
      <div className="cp-onboard-container">
        <div className="cp-onboard-top">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.7rem' }}>
            <BrandMark size={32} />
            <strong>CareerPilot Onboarding</strong>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
            <ThemeToggle />
            <Button
              variant="ghost"
              size="sm"
              onClick={async () => {
                await logout();
                navigate('/login');
              }}
            >
              <LogOut size={15} aria-hidden="true" /> Sign Out
            </Button>
          </div>
        </div>

        {/* Progress Indicator */}
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '0.45rem', fontSize: '0.86rem' }}>
            <span>
              <strong>Step {step} of {STEPS.length}:</strong> {currentMeta.title}
            </span>
            <span>{Math.round((step / STEPS.length) * 100)}%</span>
          </div>
          <div className="cp-progress-track" role="progressbar" aria-label="Onboarding progress" aria-valuenow={step} aria-valuemin={1} aria-valuemax={6}>
            <div className="cp-progress-fill" style={{ width: `${(step / STEPS.length) * 100}%` }} />
          </div>
        </div>

        <div className="cp-step-pills" aria-label="Onboarding steps">
          {STEPS.map((s) => (
            <span
              key={s.number}
              aria-current={s.number === step ? 'step' : undefined}
              className={`cp-step-pill ${
                s.number === step
                  ? 'cp-step-pill--active'
                  : s.number < step
                    ? 'cp-step-pill--done'
                    : ''
              }`.trim()}
            >
              {s.number}. {s.title}
            </span>
          ))}
        </div>

        <Card variant="elevated" className="cp-onboard-card" style={{ padding: '2rem' }}>
          {step === 1 && (
            <div className="cp-onboard-grid" style={{ alignItems: 'center', gap: '2rem' }}>
              <div>
                <Badge tone="peach">
                  <Sparkles size={14} aria-hidden="true" /> Welcome to CareerPilot
                </Badge>
                <h1 style={{ fontSize: '1.95rem', marginTop: '0.75rem' }}>
                  Hello, {user?.fullName || 'there'}! Let’s personalize your career workspace.
                </h1>
                <p style={{ marginTop: '0.75rem' }}>
                  In a couple of minutes, we’ll capture your educational background, technical
                  skills, experience, and target roles so resume reviews, mock interviews, and
                  study plans fit your goals.
                </p>
              </div>
              <div>
                <HeroWorkspaceIllustration />
              </div>
            </div>
          )}

          {step === 2 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
              <div>
                <h2 style={{ fontSize: '1.5rem' }}>Personal & Educational Information</h2>
                <p style={{ marginTop: '0.25rem' }}>Tell us about your current background.</p>
              </div>

              <div className="cp-onboard-grid">
                <Input
                  label="Career Headline *"
                  placeholder="e.g. Aspiring Java Backend Engineer"
                  value={headline}
                  onChange={(e) => setHeadline(e.target.value)}
                  error={errors.headline}
                />
                <Input
                  label="Location"
                  placeholder="e.g. Bengaluru / Remote"
                  value={location}
                  onChange={(e) => setLocation(e.target.value)}
                />
                <Input
                  label="Highest Education / Degree *"
                  placeholder="e.g. B.Tech in Computer Science"
                  value={educationLevel}
                  onChange={(e) => setEducationLevel(e.target.value)}
                  error={errors.educationLevel}
                />
                <Input
                  label="University / College"
                  placeholder="e.g. VTU / NIT / Delhi University"
                  value={institution}
                  onChange={(e) => setInstitution(e.target.value)}
                />
                <Input
                  label="Graduation Year"
                  type="number"
                  placeholder="e.g. 2026"
                  value={graduationYear}
                  onChange={(e) => setGraduationYear(e.target.value)}
                  error={errors.graduationYear}
                />
                <Input
                  label="Phone (optional)"
                  placeholder="+91 ..."
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                />
              </div>

              <div className="cp-field">
                <label className="cp-field__label" htmlFor="onboard-bio">
                  Short Bio (optional)
                </label>
                <textarea
                  id="onboard-bio"
                  className="cp-textarea"
                  placeholder="A quick summary of your interests or projects..."
                  value={bio}
                  onChange={(e) => setBio(e.target.value)}
                />
              </div>
            </div>
          )}

          {step === 3 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1.1rem' }}>
              <div>
                <Badge tone="sage">Optional</Badge>
                <h2 style={{ fontSize: '1.5rem', marginTop: '0.5rem' }}>Technical Skills</h2>
                <p style={{ marginTop: '0.25rem' }}>
                  Pick the technologies you already work with or are actively learning.
                </p>
              </div>

              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.6rem', alignItems: 'flex-end' }}>
                <div style={{ flex: '1 1 200px', minWidth: 0 }}>
                  <Input
                    label="Add a skill"
                    placeholder="e.g. Spring Security, TypeScript, Kubernetes"
                    value={skillDraft}
                    onChange={(e) => setSkillDraft(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault();
                        addChip(skillDraft, skills, setSkills, setSkillDraft);
                      }
                    }}
                  />
                </div>
                <Button
                  variant="secondary"
                  onClick={() => addChip(skillDraft, skills, setSkills, setSkillDraft)}
                >
                  <Plus size={16} aria-hidden="true" /> Add
                </Button>
              </div>

              <div>
                <div style={{ fontSize: '0.85rem', fontWeight: 600, marginBottom: '0.45rem' }}>
                  Popular Suggestions
                </div>
                <div className="cp-chip-pool">
                  {SUGGESTED_SKILLS.map((sk) => (
                    <button
                      key={sk}
                      type="button"
                      className={`cp-chip-btn ${skills.includes(sk) ? 'cp-chip-btn--selected' : ''}`.trim()}
                      onClick={() => toggleSuggested(sk, skills, setSkills)}
                    >
                      {sk}
                    </button>
                  ))}
                </div>
              </div>

              {skills.length > 0 && (
                <div>
                  <div style={{ fontSize: '0.85rem', fontWeight: 600, marginBottom: '0.45rem' }}>
                    Selected Skills ({skills.length})
                  </div>
                  <div className="cp-chip-pool">
                    {skills.map((sk) => (
                      <button
                        key={sk}
                        type="button"
                        className="cp-chip-btn cp-chip-btn--selected"
                        onClick={() => setSkills(skills.filter((item) => item !== sk))}
                        aria-label={`Remove ${sk}`}
                      >
                        {sk} <X size={13} aria-hidden="true" />
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}

          {step === 4 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1.1rem' }}>
              <div>
                <Badge tone="lavender">Optional</Badge>
                <h2 style={{ fontSize: '1.5rem', marginTop: '0.5rem' }}>Experience & Internships</h2>
                <p style={{ marginTop: '0.25rem' }}>
                  Share your current experience stage so interview difficulty matches your level.
                </p>
              </div>

              <div className="cp-field">
                <label className="cp-field__label" htmlFor="exp-level">
                  Experience Level
                </label>
                <select
                  id="exp-level"
                  className="cp-select"
                  value={experienceLevel}
                  onChange={(e) => setExperienceLevel(e.target.value)}
                >
                  <option value="Fresher / Student">Fresher / Student</option>
                  <option value="Intern / 0-1 years">Intern / 0–1 years</option>
                  <option value="Junior / 1-3 years">Junior / 1–3 years</option>
                  <option value="Mid-Level / 3-5 years">Mid-Level / 3–5 years</option>
                  <option value="Senior / 5+ years">Senior / 5+ years</option>
                </select>
              </div>

              <div className="cp-field">
                <label className="cp-field__label" htmlFor="exp-summary">
                  Internships, Projects, or Work Highlights
                </label>
                <textarea
                  id="exp-summary"
                  className="cp-textarea"
                  placeholder="Briefly describe your internships, capstone projects, or past roles..."
                  value={experienceSummary}
                  onChange={(e) => setExperienceSummary(e.target.value)}
                />
              </div>
            </div>
          )}

          {step === 5 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1.1rem' }}>
              <div>
                <h2 style={{ fontSize: '1.5rem' }}>Target Job Roles *</h2>
                <p style={{ marginTop: '0.25rem' }}>
                  Select at least one target role so we can tailor resume checks and interviews.
                </p>
              </div>

              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.6rem', alignItems: 'flex-end' }}>
                <div style={{ flex: '1 1 200px', minWidth: 0 }}>
                  <Input
                    label="Add a target role"
                    placeholder="e.g. Cloud Platform Engineer"
                    value={roleDraft}
                    onChange={(e) => setRoleDraft(e.target.value)}
                    error={errors.targetRoles}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault();
                        addChip(roleDraft, targetRoles, setTargetRoles, setRoleDraft);
                      }
                    }}
                  />
                </div>
                <Button
                  variant="secondary"
                  onClick={() => addChip(roleDraft, targetRoles, setTargetRoles, setRoleDraft)}
                >
                  <Plus size={16} aria-hidden="true" /> Add
                </Button>
              </div>

              <div className="cp-chip-pool">
                {SUGGESTED_ROLES.map((role) => (
                  <button
                    key={role}
                    type="button"
                    className={`cp-chip-btn ${targetRoles.includes(role) ? 'cp-chip-btn--selected' : ''}`.trim()}
                    onClick={() => toggleSuggested(role, targetRoles, setTargetRoles)}
                  >
                    {role}
                  </button>
                ))}
              </div>

              {targetRoles.length > 0 && (
                <div className="cp-chip-pool">
                  {targetRoles.map((r) => (
                    <button
                      key={r}
                      type="button"
                      className="cp-chip-btn cp-chip-btn--selected"
                      onClick={() => setTargetRoles(targetRoles.filter((item) => item !== r))}
                      aria-label={`Remove ${r}`}
                    >
                      {r} <X size={13} aria-hidden="true" />
                    </button>
                  ))}
                </div>
              )}
            </div>
          )}

          {step === 6 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1.1rem' }}>
              <div>
                <Badge tone="peach">Optional</Badge>
                <h2 style={{ fontSize: '1.5rem', marginTop: '0.5rem' }}>
                  Career Goals & Learning Preferences
                </h2>
                <p style={{ marginTop: '0.25rem' }}>
                  Help us calibrate your weekly study commitment and roadmap focus.
                </p>
              </div>

              <div className="cp-field">
                <label className="cp-field__label" htmlFor="career-goals">
                  Primary Career Goal (next 3–6 months)
                </label>
                <textarea
                  id="career-goals"
                  className="cp-textarea"
                  placeholder="e.g. Secure a backend engineering offer and complete 2 system design projects."
                  value={careerGoals}
                  onChange={(e) => setCareerGoals(e.target.value)}
                />
              </div>

              <div className="cp-onboard-grid">
                <Input
                  label="Learning Preferences"
                  placeholder="e.g. Hands-on projects, official docs, mock interviews"
                  value={learningPreferences}
                  onChange={(e) => setLearningPreferences(e.target.value)}
                />
                <Input
                  label="Weekly Study Hours"
                  type="number"
                  min={1}
                  max={80}
                  value={weeklyStudyHours}
                  onChange={(e) => setWeeklyStudyHours(e.target.value)}
                />
              </div>
            </div>
          )}

          <div className="cp-onboard-actions">
            <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
              <Button
                variant="secondary"
                disabled={step === 1 || saving}
                onClick={() => {
                  setErrors({});
                  setStep((s) => Math.max(1, s - 1));
                }}
              >
                <ArrowLeft size={16} aria-hidden="true" /> Previous
              </Button>
              <Button variant="ghost" onClick={handleSaveProgress} loading={saving}>
                <Save size={16} aria-hidden="true" /> Save Progress
              </Button>
            </div>

            <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
              {currentMeta.optional && (
                <Button variant="ghost" onClick={handleSkip} disabled={saving}>
                  Skip for now
                </Button>
              )}
              <Button variant="primary" onClick={handleNext} loading={saving}>
                {step === 6 ? 'Finish Setup' : 'Continue'}{' '}
                <ArrowRight size={16} aria-hidden="true" />
              </Button>
            </div>
          </div>
        </Card>
      </div>
    </PageTransition>
  );
}
