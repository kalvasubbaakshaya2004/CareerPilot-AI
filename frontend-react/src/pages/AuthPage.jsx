import { useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Info, Lock, Mail, ShieldCheck, User } from 'lucide-react';
import { CareerGrowthIllustration } from '../components/illustrations/CareerGrowthIllustration';
import { Button } from '../components/ui/Button';
import { Badge, Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { BrandMark, PageTransition } from '../components/ui/MotionPrimitives';
import { ThemeToggle } from '../components/ui/ThemeToggle';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import './AuthPage.css';

const COPY = {
  login: {
    kicker: 'Welcome Back',
    title: 'Sign in to CareerPilot AI',
    subtitle: 'Pick up your applications, mock interviews, and daily career prep.',
    submitLabel: 'Sign In',
  },
  register: {
    kicker: 'Start Free',
    title: 'Create your CareerPilot account',
    subtitle: 'Create a private workspace with personalized career onboarding.',
    submitLabel: 'Create Account',
  },
  forgot: {
    kicker: 'Account Recovery',
    title: 'Reset your password',
    subtitle: 'Enter your account email and we will send a single-use reset link if an account exists.',
    submitLabel: 'Send Reset Link',
  },
  reset: {
    kicker: 'Set New Password',
    title: 'Choose a new password',
    subtitle: 'Reset links expire quickly and can only be used once. All existing sessions will be signed out.',
    submitLabel: 'Update Password',
  },
};

export function evaluatePasswordStrength(password) {
  if (!password) {
    return { score: 0, label: 'Enter a password', color: 'var(--border-strong)' };
  }
  let score = 0;
  if (password.length >= 8) score += 1;
  if (/[A-Z]/.test(password) && /[a-z]/.test(password)) score += 1;
  if (/\d/.test(password)) score += 1;
  if (/[^A-Za-z0-9]/.test(password) || password.length >= 12) score += 1;

  const levels = [
    { label: 'Too short', color: '#c24032' },
    { label: 'Weak', color: '#d86d4e' },
    { label: 'Fair', color: '#c9802b' },
    { label: 'Good', color: '#5d8a55' },
    { label: 'Strong', color: '#2f6d39' },
  ];
  return { score, ...levels[score] };
}

export function AuthPage({ mode = 'login' }) {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams, setSearchParams] = useSearchParams();
  const toast = useToast();
  const { login, register, clearClientSession } = useAuth();
  const meta = COPY[mode] || COPY.login;

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(false);
  const [resetToken, setResetToken] = useState('');
  const [recoveryStatus, setRecoveryStatus] = useState(null);
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [serverSuccess, setServerSuccess] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    setErrors({});
    setServerError('');
    setServerSuccess('');
    setPassword('');
    setConfirmPassword('');
  }, [mode]);

  useEffect(() => {
    if (mode !== 'forgot') return undefined;
    let active = true;
    apiClient
      .getRecoveryStatus()
      .then((res) => {
        if (active) setRecoveryStatus(res);
      })
      .catch(() => {
        if (active) setRecoveryStatus(null);
      });
    return () => {
      active = false;
    };
  }, [mode]);

  useEffect(() => {
    if (mode !== 'reset') return;
    const tokenParam = searchParams.get('token');
    if (tokenParam) {
      setResetToken(tokenParam.trim());
      // Remove the sensitive raw reset token from the browser URL bar & history entry.
      const next = new URLSearchParams(searchParams);
      next.delete('token');
      setSearchParams(next, { replace: true });
    }
  }, [mode, searchParams, setSearchParams]);

  const strength = useMemo(() => evaluatePasswordStrength(password), [password]);

  const validate = () => {
    const nextErrors = {};
    if (mode === 'register' && fullName.trim().length < 2) {
      nextErrors.fullName = 'Full name must be at least 2 characters.';
    }
    if (mode !== 'reset') {
      if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
        nextErrors.email = 'Please enter a valid email address.';
      }
    }
    if (mode !== 'forgot') {
      if (password.length < 8) {
        nextErrors.password = 'Password must be at least 8 characters.';
      }
      if ((mode === 'register' || mode === 'reset') && password !== confirmPassword) {
        nextErrors.confirmPassword = 'Passwords do not match.';
      }
    }
    if (mode === 'reset' && !resetToken) {
      nextErrors.token = 'Reset token is missing. Please open the link from your email again.';
    }
    setErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setServerError('');
    setServerSuccess('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      if (mode === 'forgot') {
        const res = await apiClient.forgotPassword(email.trim());
        const msg =
          res?.message ||
          'If an account exists for that email address, a password reset link has been sent.';
        setServerSuccess(msg);
        toast.info('Recovery request received', msg);
      } else if (mode === 'reset') {
        const res = await apiClient.resetPassword({
          token: resetToken,
          newPassword: password,
          confirmPassword,
        });
        const msg = res?.message || 'Password reset successfully. Please sign in with your new password.';
        setPassword('');
        setConfirmPassword('');
        setResetToken('');
        clearClientSession();
        setServerSuccess(msg);
        toast.success('Password updated', 'All prior sessions were signed out. Please sign in.');
      } else if (mode === 'register') {
        const createdUser = await register({
          fullName: fullName.trim(),
          email: email.trim(),
          password,
          confirmPassword,
        });
        toast.success('Account created!', `Welcome to CareerPilot AI, ${createdUser.fullName}.`);
        navigate('/onboarding', { replace: true });
      } else {
        const signedInUser = await login({
          email: email.trim(),
          password,
          rememberMe,
        });
        toast.success('Welcome back!', `Signed in as ${signedInUser.fullName}.`);
        const fromPath = location.state?.from?.pathname;
        const target = signedInUser.onboardingCompleted
          ? fromPath || '/app/dashboard'
          : '/onboarding';
        navigate(target, { replace: true });
      }
    } catch (err) {
      if (err?.fieldErrors && Object.keys(err.fieldErrors).length > 0) {
        setErrors((prev) => ({
          ...prev,
          ...err.fieldErrors,
          ...(err.fieldErrors.newPassword ? { password: err.fieldErrors.newPassword } : {}),
        }));
      }
      const msg = err?.message || 'Request failed. Please check your details and try again.';
      setServerError(msg);
      toast.error(mode === 'forgot' || mode === 'reset' ? 'Password recovery error' : 'Authentication failed', msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <PageTransition className="cp-auth-shell">
      <header className="cp-landing-nav">
        <div className="container cp-landing-nav__inner">
          <Link to="/" className="cp-landing-nav__brand">
            <BrandMark size={32} />
            <span>CareerPilot AI</span>
          </Link>
          <div className="cp-landing-nav__actions">
            <ThemeToggle />
            <Button variant="ghost" size="sm" onClick={() => navigate('/')}>
              <ArrowLeft size={16} aria-hidden="true" /> Home
            </Button>
          </div>
        </div>
      </header>

      <main className="container cp-auth-main">
        <div className="cp-auth-aside">
          <Badge tone="peach">
            <ShieldCheck size={14} aria-hidden="true" /> Private Multi-User Workspace
          </Badge>
          <h2 style={{ fontSize: '2.1rem' }}>
            Your career journal, resumes, and interviews — safely yours.
          </h2>
          <p style={{ maxWidth: 460 }}>
            Every account gets an isolated workspace secured by BCrypt password hashing,
            HttpOnly JWT session cookies, CSRF protection, and single-use recovery tokens.
          </p>
          <div style={{ maxWidth: 420, marginTop: '0.5rem' }}>
            <CareerGrowthIllustration />
          </div>
        </div>

        <Card variant="elevated" className="cp-auth-card">
          <Badge tone="peach">{meta.kicker}</Badge>
          <h1 style={{ fontSize: '1.7rem', marginTop: '0.75rem' }}>{meta.title}</h1>
          <p style={{ marginTop: '0.45rem', fontSize: '0.95rem' }}>{meta.subtitle}</p>

          {mode === 'forgot' && recoveryStatus && !recoveryStatus.emailDeliveryConfigured && (
            <div className="cp-auth-info">
              <div style={{ display: 'flex', gap: '0.55rem', alignItems: 'flex-start' }}>
                <Info size={18} style={{ flexShrink: 0, marginTop: 2 }} aria-hidden="true" />
                <div>
                  <strong>SMTP Email Delivery Not Enabled</strong>
                  <p style={{ marginTop: '0.3rem', fontSize: '0.85rem' }}>
                    This server currently has <code>MAIL_ENABLED=false</code> or missing SMTP
                    credentials. Submitting still returns a generic confirmation to prevent account
                    enumeration, and emails will be sent once SMTP is configured.
                  </p>
                </div>
              </div>
            </div>
          )}

          {mode === 'forgot' && recoveryStatus?.emailDeliveryConfigured && (
            <div className="cp-auth-info">
              <div style={{ display: 'flex', gap: '0.55rem', alignItems: 'flex-start' }}>
                <Info size={18} style={{ flexShrink: 0, marginTop: 2 }} aria-hidden="true" />
                <p style={{ fontSize: '0.85rem' }}>
                  Reset links expire in <strong>{recoveryStatus.tokenExpirationMinutes || 15} minutes</strong>{' '}
                  and can only be used once.
                </p>
              </div>
            </div>
          )}

          {mode === 'reset' && !resetToken && !serverSuccess && (
            <div className="cp-auth-alert" role="alert">
              No valid reset token was found in this link. Please{' '}
              <Link to="/forgot-password" style={{ textDecoration: 'underline' }}>
                request a new password reset link
              </Link>
              .
            </div>
          )}

          {serverError && (
            <div className="cp-auth-alert" role="alert">
              {serverError}
            </div>
          )}

          {serverSuccess && (
            <div className="cp-auth-success" role="status">
              <div style={{ display: 'flex', gap: '0.55rem', alignItems: 'flex-start' }}>
                <CheckCircle2 size={18} style={{ flexShrink: 0, marginTop: 2 }} aria-hidden="true" />
                <div>
                  <p>{serverSuccess}</p>
                  {mode === 'reset' && (
                    <div style={{ marginTop: '0.7rem' }}>
                      <Button variant="primary" size="sm" onClick={() => navigate('/login', { replace: true })}>
                        Go to Sign In
                      </Button>
                    </div>
                  )}
                </div>
              </div>
            </div>
          )}

          {!(mode === 'reset' && serverSuccess) && (
            <form
              onSubmit={handleSubmit}
              noValidate
              style={{ display: 'flex', flexDirection: 'column', gap: '1rem', marginTop: '1.4rem' }}
            >
              {mode === 'register' && (
                <Input
                  label="Full Name"
                  placeholder="e.g. Ananya Sharma"
                  icon={User}
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  error={errors.fullName}
                  autoComplete="name"
                />
              )}

              {mode !== 'reset' && (
                <Input
                  label="Email Address"
                  type="email"
                  placeholder="you@example.com"
                  icon={Mail}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  error={errors.email}
                  autoComplete="email"
                />
              )}

              {mode !== 'forgot' && (
                <>
                  <Input
                    label={mode === 'reset' ? 'New Password' : 'Password'}
                    type="password"
                    placeholder="Minimum 8 characters"
                    icon={Lock}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    error={errors.password}
                    autoComplete={mode === 'register' || mode === 'reset' ? 'new-password' : 'current-password'}
                  />

                  {(mode === 'register' || mode === 'reset') && (
                    <div className="cp-strength" aria-live="polite">
                      <div className="cp-strength__track">
                        <div
                          className="cp-strength__fill"
                          style={{
                            width: `${(strength.score / 4) * 100}%`,
                            backgroundColor: strength.color,
                          }}
                        />
                      </div>
                      <div className="cp-strength__meta">
                        <span>Password strength: <strong>{strength.label}</strong></span>
                        <span>8+ chars, mixed case, number & symbol</span>
                      </div>
                    </div>
                  )}

                  {(mode === 'register' || mode === 'reset') && (
                    <Input
                      label={mode === 'reset' ? 'Confirm New Password' : 'Confirm Password'}
                      type="password"
                      placeholder="Re-enter your password"
                      icon={Lock}
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      error={errors.confirmPassword}
                      autoComplete="new-password"
                    />
                  )}

                  {mode === 'login' && (
                    <label className="cp-checkbox-row">
                      <input
                        type="checkbox"
                        checked={rememberMe}
                        onChange={(e) => setRememberMe(e.target.checked)}
                      />
                      <span>Keep me signed in for 7 days</span>
                    </label>
                  )}
                </>
              )}

              <Button
                type="submit"
                variant="primary"
                size="lg"
                loading={submitting}
                disabled={mode === 'reset' && !resetToken}
              >
                {meta.submitLabel}
              </Button>
            </form>
          )}

          <div
            style={{
              marginTop: '1.35rem',
              display: 'flex',
              justifyContent: 'space-between',
              flexWrap: 'wrap',
              gap: '0.75rem',
              fontSize: '0.88rem',
              color: 'var(--text-secondary)',
            }}
          >
            {mode !== 'login' && <Link to="/login">Already have an account? Sign in</Link>}
            {mode === 'login' && <Link to="/register">Create a free account</Link>}
            {mode === 'login' && <Link to="/forgot-password">Forgot password?</Link>}
            {mode === 'reset' && <Link to="/forgot-password">Request a new reset link</Link>}
          </div>
        </Card>
      </main>
    </PageTransition>
  );
}
