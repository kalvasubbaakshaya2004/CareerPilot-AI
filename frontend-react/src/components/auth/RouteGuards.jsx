import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { Card, Skeleton } from '../ui/Card';

function FullPageLoader() {
  return (
    <div
      className="container"
      style={{
        minHeight: '70vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
      }}
      aria-busy="true"
      aria-label="Checking session"
    >
      <Card style={{ width: '100%', maxWidth: 420 }}>
        <Skeleton width="45%" height="16px" />
        <div style={{ marginTop: 14 }}>
          <Skeleton width="85%" height="24px" />
        </div>
        <div style={{ marginTop: 12 }}>
          <Skeleton width="65%" height="16px" />
        </div>
      </Card>
    </div>
  );
}

export function ProtectedRoute({ requireOnboarding = true }) {
  const { isAuthenticated, user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return <FullPageLoader />;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (requireOnboarding && !user?.onboardingCompleted) {
    return <Navigate to="/onboarding" replace />;
  }

  return <Outlet />;
}

export function OnboardingRoute() {
  const { isAuthenticated, user, loading, justOnboarded } = useAuth();

  if (loading) {
    return <FullPageLoader />;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  if (user?.onboardingCompleted && !justOnboarded) {
    return <Navigate to="/app/dashboard" replace />;
  }

  return <Outlet />;
}

export function GuestOnlyRoute() {
  const { isAuthenticated, user, loading } = useAuth();

  if (loading) {
    return <FullPageLoader />;
  }

  if (isAuthenticated) {
    return (
      <Navigate
        to={user?.onboardingCompleted ? '/app/dashboard' : '/onboarding'}
        replace
      />
    );
  }

  return <Outlet />;
}
