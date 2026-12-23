import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  BookOpen,
  Briefcase,
  CheckCircle2,
  Compass,
  FileSearch,
  Kanban,
  Menu,
  Mic,
  Sparkles,
  Target,
  X,
} from 'lucide-react';
import { HeroWorkspaceIllustration } from '../components/illustrations/HeroWorkspaceIllustration';
import { CareerGrowthIllustration } from '../components/illustrations/CareerGrowthIllustration';
import { Badge, Card } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { BrandMark, PageTransition } from '../components/ui/MotionPrimitives';
import { ThemeToggle } from '../components/ui/ThemeToggle';
import { useAuth } from '../context/AuthContext';
import './LandingPage.css';

const FEATURES = [
  {
    title: 'Resume Studio & ATS Review',
    variant: 'peach',
    wide: true,
    icon: FileSearch,
    badge: 'AI Resume Analysis',
    summary:
      'Upload PDF or DOCX resumes, get transparent ATS readiness evaluation, extract core skills, and compare against any job description.',
    bullets: [
      'PDF, DOCX & text extraction with instant preview',
      'Missing skill & keyword gap breakdown',
      'Actionable tailoring advice & cover letter talking points',
    ],
  },
  {
    title: 'AI Mock Interview Coach',
    variant: 'lavender',
    wide: true,
    icon: Mic,
    badge: 'Interactive Practice',
    summary:
      'Generate tailored technical, behavioral, or system-design questions by target role and difficulty, then receive structured coaching on your answers.',
    bullets: [
      'Role & difficulty targeted question sets',
      'Technical accuracy & communication feedback',
      'High-scoring sample answers for self-review',
    ],
  },
  {
    title: 'Application Tracker Kanban',
    variant: 'sage',
    wide: false,
    icon: Kanban,
    badge: 'Pipeline Clarity',
    summary:
      'Organize every role across Applied, Assessment, Interview, Selected, and Rejected stages with deadlines and job descriptions linked to your prep.',
    bullets: [
      'Search, status filters & interview dates',
      'Link JDs directly to resume matching',
    ],
  },
  {
    title: 'AI Job Finder',
    variant: 'elevated',
    wide: false,
    icon: Compass,
    badge: 'Skill-Matched Roles',
    summary:
      'Discover fresher-friendly and skill-aligned opportunities, check eligibility fit, and send promising roles straight into your tracker.',
    bullets: [
      'Skill-based role recommendations',
      'One-click save to application pipeline',
    ],
  },
  {
    title: 'Skill Development & Roadmaps',
    variant: 'peach',
    wide: false,
    icon: BookOpen,
    badge: 'Guided Learning',
    summary:
      'Track proficiency levels, log study hours, generate AI learning roadmaps with free resources, and hit daily preparation goals.',
    bullets: [
      'Beginner to Advanced level milestones',
      'Daily study planner & preparation streak',
    ],
  },
];

const HOW_IT_WORKS = [
  {
    step: '1',
    title: 'Set your career baseline',
    description:
      'Create your profile with target roles, current skills, and upload your resume so CareerPilot understands where you are starting from.',
  },
  {
    step: '2',
    title: 'Tailor, practice, and close gaps',
    description:
      'Compare your resume against saved job descriptions, rehearse mock interviews with AI coaching, and follow structured skill milestones.',
  },
  {
    step: '3',
    title: 'Execute daily with calm momentum',
    description:
      'Track applications on your Kanban board and follow AI-curated daily preparation blocks without feeling overwhelmed.',
  },
];

const SPOTLIGHT_TABS = [
  {
    key: 'resume',
    label: 'Resume Studio',
    tone: 'peach',
    heading: 'Transparent ATS scoring without guesswork',
    body: 'Instead of opaque scores, Resume Studio pairs your uploaded PDF with explicit strengths, skill gaps, and side-by-side job description alignment.',
    highlights: [
      'Supports PDFBox & DOCX extraction',
      'Side-by-side JD keyword gap analysis',
      'Backed by multi-provider Groq, OpenRouter & Gemini AI fallback',
    ],
    route: '/app/resume-studio',
  },
  {
    key: 'interview',
    label: 'Mock Interview',
    tone: 'lavender',
    heading: 'Practice real answers before the real call',
    body: 'Run role-specific mock sessions across Technical, Behavioral, and System Design tracks, and review targeted feedback alongside a model answer.',
    highlights: [
      'Custom target role, company & difficulty',
      'Per-question scoring, strengths & improvements',
      'Full session history stored in MySQL',
    ],
    route: '/app/mock-interview',
  },
  {
    key: 'command',
    label: 'Career Command Center',
    tone: 'sage',
    heading: 'One calm workspace for your entire search',
    body: 'Connect your applications, learning hours, interview dates, and daily study tasks into a single daily routine built around steady progress.',
    highlights: [
      'Personalized daily prep blocks & priorities',
      'Profile completion & readiness criteria',
      'Warm light & cocoa dark modes for long study sessions',
    ],
    route: '/app/dashboard',
  },
];

export function LandingPage() {
  const navigate = useNavigate();
  const { isAuthenticated, user } = useAuth();
  const [activeTab, setActiveTab] = useState(SPOTLIGHT_TABS[0].key);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const currentSpotlight = SPOTLIGHT_TABS.find((t) => t.key === activeTab) || SPOTLIGHT_TABS[0];

  const workspaceTarget = isAuthenticated
    ? user?.onboardingCompleted
      ? '/app/dashboard'
      : '/onboarding'
    : '/register';

  return (
    <PageTransition className="cp-landing">
      {/* Top Navbar */}
      <header className="cp-landing-nav">
        <div className="container cp-landing-nav__inner">
          <Link to="/" className="cp-landing-nav__brand">
            <BrandMark size={32} />
            <span>CareerPilot AI</span>
          </Link>

          <nav className="cp-landing-nav__links" aria-label="Landing page navigation">
            <a href="#features">Features</a>
            <a href="#how-it-works">How It Works</a>
            <a href="#spotlight">Workspace</a>
          </nav>

          <div className="cp-landing-nav__actions">
            <ThemeToggle />
            <div className="cp-landing-nav__desktop-ctas">
              {isAuthenticated ? (
                <Button variant="primary" size="sm" onClick={() => navigate(workspaceTarget)}>
                  Open Workspace
                </Button>
              ) : (
                <>
                  <Button variant="ghost" size="sm" onClick={() => navigate('/login')}>
                    Sign In
                  </Button>
                  <Button variant="primary" size="sm" onClick={() => navigate('/register')}>
                    Get Started
                  </Button>
                </>
              )}
            </div>
            <button
              type="button"
              className="cp-icon-btn cp-landing-nav__menu-btn"
              onClick={() => setMobileMenuOpen((prev) => !prev)}
              aria-label={mobileMenuOpen ? 'Close navigation menu' : 'Open navigation menu'}
              aria-expanded={mobileMenuOpen}
              aria-controls="landing-mobile-menu"
            >
              {mobileMenuOpen ? <X size={19} /> : <Menu size={19} />}
            </button>
          </div>
        </div>

        {mobileMenuOpen && (
          <nav
            id="landing-mobile-menu"
            className="cp-landing-mobile-menu"
            aria-label="Mobile landing navigation"
          >
            <a href="#features" onClick={() => setMobileMenuOpen(false)}>Features</a>
            <a href="#how-it-works" onClick={() => setMobileMenuOpen(false)}>How It Works</a>
            <a href="#spotlight" onClick={() => setMobileMenuOpen(false)}>Workspace</a>
            <div className="cp-landing-mobile-menu__actions">
              {isAuthenticated ? (
                <Button
                  variant="primary"
                  size="sm"
                  onClick={() => {
                    setMobileMenuOpen(false);
                    navigate(workspaceTarget);
                  }}
                >
                  Open Workspace
                </Button>
              ) : (
                <>
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => {
                      setMobileMenuOpen(false);
                      navigate('/login');
                    }}
                  >
                    Sign In
                  </Button>
                  <Button
                    variant="primary"
                    size="sm"
                    onClick={() => {
                      setMobileMenuOpen(false);
                      navigate('/register');
                    }}
                  >
                    Get Started
                  </Button>
                </>
              )}
            </div>
          </nav>
        )}
      </header>

      <main>
        {/* Hero Section */}
        <section className="cp-hero">
          <div className="container cp-hero__grid">
            <div>
              <span className="cp-kicker">
                <Sparkles size={15} aria-hidden="true" />
                Your AI Career Companion
              </span>

              <h1 className="cp-hero__title">
                Your next chapter{' '}
                <span className="cp-hero__title-accent">starts here.</span>
              </h1>

              <p className="cp-hero__subtitle">
                CareerPilot AI brings resume diagnostics, mock interview coaching,
                application tracking, and daily skill planning into one calm,
                thoughtfully crafted workspace.
              </p>

              <div className="cp-hero__ctas">
                <Button
                  variant="primary"
                  size="lg"
                  onClick={() => navigate(workspaceTarget)}
                >
                  Get Started <ArrowRight size={18} aria-hidden="true" />
                </Button>
                <Button
                  variant="secondary"
                  size="lg"
                  onClick={() => {
                    document.getElementById('features')?.scrollIntoView({ behavior: 'smooth' });
                  }}
                >
                  Explore Features
                </Button>
              </div>

              <div className="cp-hero__pillars" aria-label="Core capabilities">
                <Badge tone="peach">
                  <Target size={14} aria-hidden="true" /> ATS Resume Diagnostics
                </Badge>
                <Badge tone="lavender">
                  <Mic size={14} aria-hidden="true" /> AI Mock Interviews
                </Badge>
                <Badge tone="sage">
                  <Briefcase size={14} aria-hidden="true" /> Kanban Job Pipeline
                </Badge>
              </div>
            </div>

            <div className="cp-hero__art">
              <HeroWorkspaceIllustration />
            </div>
          </div>
        </section>

        {/* Product Feature Showcase */}
        <section id="features" className="cp-section cp-section--banded">
          <div className="container">
            <div className="cp-section__header">
              <span className="cp-kicker">Product Showcase</span>
              <h2 className="cp-section__title">
                Everything you need to move from preparing to hired
              </h2>
              <p className="cp-section__desc">
                Purpose-built tools that connect your resume, target job descriptions,
                interview practice, and daily learning plan in one place.
              </p>
            </div>

            <div className="cp-bento">
              {FEATURES.map((feat) => {
                const Icon = feat.icon;
                return (
                  <Card
                    key={feat.title}
                    variant={feat.variant}
                    interactive
                    className={`cp-bento__item ${feat.wide ? 'cp-bento__item--wide' : ''}`.trim()}
                  >
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 10 }}>
                        <span className="cp-feature-icon" aria-hidden="true">
                          <Icon size={21} />
                        </span>
                        <Badge tone="peach">{feat.badge}</Badge>
                      </div>
                      <h3 className="cp-feature-title" style={{ marginTop: '1rem' }}>
                        {feat.title}
                      </h3>
                      <p style={{ marginTop: '0.5rem', fontSize: '0.95rem' }}>{feat.summary}</p>
                    </div>
                    <ul className="cp-feature-list">
                      {feat.bullets.map((b) => (
                        <li key={b}>{b}</li>
                      ))}
                    </ul>
                  </Card>
                );
              })}
            </div>
          </div>
        </section>

        {/* How It Works */}
        <section id="how-it-works" className="cp-section">
          <div className="container">
            <div className="cp-section__header">
              <span className="cp-kicker">How It Works</span>
              <h2 className="cp-section__title">
                A structured rhythm for every week of your search
              </h2>
            </div>

            <div className="cp-how-grid">
              <div className="cp-steps">
                {HOW_IT_WORKS.map((item) => (
                  <Card key={item.step} variant="elevated" className="cp-step-card">
                    <span className="cp-step-num" aria-hidden="true">
                      {item.step}
                    </span>
                    <div>
                      <h3 style={{ fontSize: '1.12rem' }}>{item.title}</h3>
                      <p style={{ marginTop: '0.35rem', fontSize: '0.95rem' }}>
                        {item.description}
                      </p>
                    </div>
                  </Card>
                ))}
              </div>

              <div>
                <CareerGrowthIllustration />
              </div>
            </div>
          </div>
        </section>

        {/* Interactive Feature Spotlight (Replaces unverified testimonials) */}
        <section id="spotlight" className="cp-section cp-section--banded">
          <div className="container">
            <div className="cp-section__header">
              <span className="cp-kicker">Inside the Workspace</span>
              <h2 className="cp-section__title">
                Designed like a modern career journal, powered by AI
              </h2>
            </div>

            <div className="cp-spotlight-tabs" role="tablist" aria-label="Workspace spotlight">
              {SPOTLIGHT_TABS.map((tab) => (
                <Button
                  key={tab.key}
                  role="tab"
                  aria-selected={activeTab === tab.key}
                  variant={activeTab === tab.key ? 'primary' : 'secondary'}
                  size="sm"
                  onClick={() => setActiveTab(tab.key)}
                >
                  {tab.label}
                </Button>
              ))}
            </div>

            <Card variant={currentSpotlight.tone}>
              <div className="cp-spotlight-panel">
                <div>
                  <h3 style={{ fontSize: '1.5rem' }}>{currentSpotlight.heading}</h3>
                  <p style={{ marginTop: '0.7rem', fontSize: '1rem' }}>
                    {currentSpotlight.body}
                  </p>
                  <div style={{ marginTop: '1.35rem' }}>
                    <Button
                      variant="primary"
                      onClick={() => navigate(currentSpotlight.route)}
                    >
                      Preview {currentSpotlight.label} <ArrowRight size={16} aria-hidden="true" />
                    </Button>
                  </div>
                </div>

                <Card variant="elevated">
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.7rem' }}>
                    {currentSpotlight.highlights.map((h) => (
                      <div key={h} style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                        <CheckCircle2
                          size={18}
                          style={{ color: 'var(--cp-terracotta)', flexShrink: 0 }}
                          aria-hidden="true"
                        />
                        <span style={{ fontSize: '0.94rem', fontWeight: 500 }}>{h}</span>
                      </div>
                    ))}
                  </div>
                </Card>
              </div>
            </Card>
          </div>
        </section>
      </main>

      {/* Footer */}
      <footer className="cp-footer">
        <div className="container">
          <div className="cp-footer__grid">
            <div>
              <div className="cp-landing-nav__brand">
                <BrandMark size={30} />
                <span>CareerPilot AI</span>
              </div>
              <p style={{ marginTop: '0.75rem', fontSize: '0.92rem', maxWidth: 320 }}>
                An AI-powered personal career companion connecting resume optimization,
                interview prep, application tracking, and skill growth.
              </p>
            </div>

            <div>
              <h3 className="cp-footer__heading">Platform</h3>
              <ul className="cp-footer__list">
                <li><a href="#features">Features</a></li>
                <li><a href="#how-it-works">How It Works</a></li>
                <li><a href="#spotlight">Workspace Preview</a></li>
              </ul>
            </div>

            <div>
              <h3 className="cp-footer__heading">Workspace</h3>
              <ul className="cp-footer__list">
                <li><Link to="/app/dashboard">Dashboard</Link></li>
                <li><Link to="/app/resume-studio">Resume Studio</Link></li>
                <li><Link to="/app/mock-interview">Mock Interview</Link></li>
                <li><Link to="/app/applications">Application Tracker</Link></li>
              </ul>
            </div>

            <div>
              <h3 className="cp-footer__heading">Account</h3>
              <ul className="cp-footer__list">
                <li><Link to="/login">Sign In</Link></li>
                <li><Link to="/register">Create Account</Link></li>
                <li><Link to="/forgot-password">Reset Password</Link></li>
              </ul>
            </div>
          </div>

          <div className="cp-footer__bottom">
            <span>CareerPilot AI — Warm Editorial Workspace</span>
            <span>Spring Boot + MySQL + Multi-Provider AI Ready</span>
          </div>
        </div>
      </footer>
    </PageTransition>
  );
}
