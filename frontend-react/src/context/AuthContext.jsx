import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { apiClient } from '../services/apiClient';
import { useToast } from './ToastContext';

const AuthContext = createContext(null);

export function AuthProvider({ children, skipInitialHydration = false }) {
  const toast = useToast();
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(!skipInitialHydration);
  const [sessionExpired, setSessionExpired] = useState(false);
  const [justOnboarded, setJustOnboarded] = useState(false);

  const hydrateSession = useCallback(async () => {
    setLoading(true);
    try {
      await apiClient.fetchCsrf().catch(() => null);
      const me = await apiClient.getMe();
      setUser(me);
      setSessionExpired(false);
      return me;
    } catch {
      setUser(null);
      return null;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!skipInitialHydration) {
      hydrateSession();
    }
  }, [hydrateSession, skipInitialHydration]);

  useEffect(() => {
    apiClient.setUnauthorizedHandler(() => {
      setUser((prev) => {
        if (prev) {
          setSessionExpired(true);
          toast.warning('Session expired', 'Please sign in again to continue.');
        }
        return null;
      });
    });
    return () => apiClient.setUnauthorizedHandler(null);
  }, [toast]);

  const register = useCallback(async (payload) => {
    const res = await apiClient.register(payload);
    setUser(res.user);
    setSessionExpired(false);
    return res.user;
  }, []);

  const login = useCallback(async (payload) => {
    const res = await apiClient.login(payload);
    setUser(res.user);
    setSessionExpired(false);
    return res.user;
  }, []);

  const logout = useCallback(async () => {
    try {
      await apiClient.logout();
    } catch {
      // Clear client session state even if network call fails.
    } finally {
      setUser(null);
      setSessionExpired(false);
      setJustOnboarded(false);
    }
  }, []);

  const updateProfile = useCallback(async (payload) => {
    const updatedProfile = await apiClient.updateProfile(payload);
    if (payload?.onboardingCompleted && updatedProfile?.onboardingCompleted) {
      setJustOnboarded(true);
    }
    setUser((prev) =>
      prev
        ? {
            ...prev,
            fullName: updatedProfile.fullName,
            onboardingCompleted: updatedProfile.onboardingCompleted,
            profile: updatedProfile,
          }
        : prev
    );
    return updatedProfile;
  }, []);

  const clearJustOnboarded = useCallback(() => {
    setJustOnboarded(false);
  }, []);

  const clearClientSession = useCallback(() => {
    setUser(null);
    setSessionExpired(false);
    setJustOnboarded(false);
  }, []);

  const value = useMemo(
    () => ({
      user,
      profile: user?.profile || null,
      isAuthenticated: Boolean(user),
      loading,
      sessionExpired,
      justOnboarded,
      register,
      login,
      logout,
      refreshUser: hydrateSession,
      updateProfile,
      clearJustOnboarded,
      clearClientSession,
    }),
    [
      user,
      loading,
      sessionExpired,
      justOnboarded,
      register,
      login,
      logout,
      hydrateSession,
      updateProfile,
      clearJustOnboarded,
      clearClientSession,
    ]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return ctx;
}
