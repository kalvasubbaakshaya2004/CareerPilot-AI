import { lazy, Suspense } from 'react';
import { MotionConfig } from 'framer-motion';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ThemeProvider } from './context/ThemeContext';
import { ToastProvider } from './context/ToastContext';
import { AuthProvider } from './context/AuthContext';
import { ToastViewport } from './components/ui/ToastViewport';
import { Card, Skeleton } from './components/ui/Card';
import { GuestOnlyRoute, OnboardingRoute, ProtectedRoute } from './components/auth/RouteGuards';
import { AppShell } from './components/layout/AppShell';
import { APP_NAV_ITEMS } from './components/layout/navigationConfig';

const LandingPage = lazy(() => import('./pages/LandingPage').then((m) => ({ default: m.LandingPage })));
const AuthPage = lazy(() => import('./pages/AuthPage').then((m) => ({ default: m.AuthPage })));
const OnboardingPage = lazy(() => import('./pages/OnboardingPage').then((m) => ({ default: m.OnboardingPage })));
const DashboardPage = lazy(() => import('./pages/DashboardPage').then((m) => ({ default: m.DashboardPage })));
const ApplicationsPage = lazy(() => import('./pages/ApplicationsPage').then((m) => ({ default: m.ApplicationsPage })));
const ResumeStudioPage = lazy(() => import('./pages/ResumeStudioPage').then((m) => ({ default: m.ResumeStudioPage })));
const MockInterviewPage = lazy(() => import('./pages/MockInterviewPage').then((m) => ({ default: m.MockInterviewPage })));
const SkillsPage = lazy(() => import('./pages/SkillsPage').then((m) => ({ default: m.SkillsPage })));
const RoadmapPage = lazy(() => import('./pages/RoadmapPage').then((m) => ({ default: m.RoadmapPage })));
const AssistantPage = lazy(() => import('./pages/AssistantPage').then((m) => ({ default: m.AssistantPage })));
const JobFinderPage = lazy(() => import('./pages/JobFinderPage').then((m) => ({ default: m.JobFinderPage })));
const SettingsPage = lazy(() => import('./pages/SettingsPage').then((m) => ({ default: m.SettingsPage })));
const ModuleShellPage = lazy(() => import('./pages/ModuleShellPage').then((m) => ({ default: m.ModuleShellPage })));

function RouteLoadingFallback() {
  return (
    <div
      className="container"
      style={{ padding: '1.5rem 1rem', display: 'flex', flexDirection: 'column', gap: '1rem' }}
      aria-busy="true"
      aria-label="Loading page"
    >
      <Card>
        <Skeleton width="38%" height="1.25rem" />
        <div style={{ marginTop: 12 }}>
          <Skeleton width="72%" height="1.8rem" />
        </div>
        <div style={{ marginTop: 10 }}>
          <Skeleton width="54%" height="0.95rem" />
        </div>
      </Card>
      <Card>
        <Skeleton width="100%" height="180px" />
      </Card>
    </div>
  );
}

export function AppRoutes() {
  return (
    <Suspense fallback={<RouteLoadingFallback />}>
      <Routes>
        <Route path="/" element={<LandingPage />} />

        <Route element={<GuestOnlyRoute />}>
          <Route path="/login" element={<AuthPage mode="login" />} />
          <Route path="/register" element={<AuthPage mode="register" />} />
        </Route>

        <Route path="/forgot-password" element={<AuthPage mode="forgot" />} />
        <Route path="/reset-password" element={<AuthPage mode="reset" />} />

        <Route element={<OnboardingRoute />}>
          <Route path="/onboarding" element={<OnboardingPage />} />
        </Route>

        <Route element={<ProtectedRoute requireOnboarding />}>
          <Route path="/app" element={<AppShell />}>
            <Route index element={<Navigate to="/app/dashboard" replace />} />
            {APP_NAV_ITEMS.map((item) => (
              <Route
                key={item.key}
                path={item.path.replace('/app/', '')}
                element={
                  item.key === 'dashboard' ? (
                    <DashboardPage />
                  ) : item.key === 'job-finder' ? (
                    <JobFinderPage />
                  ) : item.key === 'applications' ? (
                    <ApplicationsPage />
                  ) : item.key === 'resume-studio' ? (
                    <ResumeStudioPage />
                  ) : item.key === 'mock-interview' ? (
                    <MockInterviewPage />
                  ) : item.key === 'skills' ? (
                    <SkillsPage />
                  ) : item.key === 'roadmap' ? (
                    <RoadmapPage />
                  ) : item.key === 'assistant' ? (
                    <AssistantPage />
                  ) : item.key === 'settings' ? (
                    <SettingsPage />
                  ) : (
                    <ModuleShellPage moduleKey={item.key} />
                  )
                }
              />
            ))}
          </Route>
        </Route>

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}

export default function App() {
  return (
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <BrowserRouter>
              <AppRoutes />
              <ToastViewport />
            </BrowserRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}
