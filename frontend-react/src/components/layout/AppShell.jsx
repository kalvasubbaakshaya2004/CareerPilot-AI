import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Bell,
  ChevronLeft,
  ChevronRight,
  LogOut,
  Menu,
  Search,
  X,
} from 'lucide-react';
import { APP_NAV_ITEMS } from './navigationConfig';
import { BrandMark } from '../ui/MotionPrimitives';
import { ThemeToggle } from '../ui/ThemeToggle';
import { Badge } from '../ui/Card';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { apiClient } from '../../services/apiClient';
import {
  buildWorkspaceNotifications,
  calculateProfileCompletion,
} from '../../utils/dashboardMetrics';
import './layout.css';

function getInitials(name) {
  if (!name || !name.trim()) return 'CP';
  const parts = name.trim().split(/\s+/);
  return parts
    .slice(0, 2)
    .map((p) => p[0].toUpperCase())
    .join('');
}

export function AppShell() {
  const navigate = useNavigate();
  const location = useLocation();
  const { user, profile, logout } = useAuth();
  const toast = useToast();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [notifOpen, setNotifOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [notifLoading, setNotifLoading] = useState(false);
  const [readIds, setReadIds] = useState(() => new Set());
  const mobileMenuBtnRef = useRef(null);
  const drawerPanelRef = useRef(null);
  const drawerCloseBtnRef = useRef(null);
  const notifWrapRef = useRef(null);
  const wasMobileOpenRef = useRef(false);

  const profileCompletion = useMemo(
    () => calculateProfileCompletion(user, profile),
    [user, profile]
  );
  const profileCompletionPercent = profileCompletion.percent;
  const firstMissingFieldLabel = profileCompletion.missingFields[0]?.label || '';

  // Close mobile drawer and notification popover automatically on route navigation
  useEffect(() => {
    setMobileOpen(false);
    setNotifOpen(false);
  }, [location.pathname]);

  // Manage focus, focus trapping, and body scroll lock when mobile drawer opens/closes
  useEffect(() => {
    if (mobileOpen) {
      wasMobileOpenRef.current = true;
      const previousOverflow = document.body.style.overflow;
      document.body.style.overflow = 'hidden';
      const focusTimer = window.setTimeout(() => {
        drawerCloseBtnRef.current?.focus();
      }, 20);
      const handleDrawerKeyDown = (e) => {
        if (e.key !== 'Tab' || !drawerPanelRef.current) return;
        const focusable = drawerPanelRef.current.querySelectorAll(
          'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
        );
        if (focusable.length === 0) return;
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first.focus();
        }
      };
      window.addEventListener('keydown', handleDrawerKeyDown);
      return () => {
        window.clearTimeout(focusTimer);
        window.removeEventListener('keydown', handleDrawerKeyDown);
        document.body.style.overflow = previousOverflow;
      };
    } else if (wasMobileOpenRef.current) {
      wasMobileOpenRef.current = false;
      mobileMenuBtnRef.current?.focus();
    }
    return undefined;
  }, [mobileOpen]);

  // Close notification popover on outside click/touch
  useEffect(() => {
    if (!notifOpen) return undefined;
    const onPointerDown = (e) => {
      if (notifWrapRef.current && !notifWrapRef.current.contains(e.target)) {
        setNotifOpen(false);
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('touchstart', onPointerDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('touchstart', onPointerDown);
    };
  }, [notifOpen]);

  useEffect(() => {
    let active = true;
    const snapshotCompletion = {
      percent: profileCompletionPercent,
      missingFields: firstMissingFieldLabel ? [{ label: firstMissingFieldLabel }] : [],
    };
    const loadNotifications = async () => {
      setNotifLoading(true);
      try {
        const dashboard = await apiClient.getDashboard();
        if (!active) return;
        const liveItems = buildWorkspaceNotifications({
          dashboard,
          profileCompletion: snapshotCompletion,
        });
        setNotifications(liveItems);
      } catch {
        if (!active) return;
        setNotifications(
          buildWorkspaceNotifications({
            dashboard: null,
            profileCompletion: snapshotCompletion,
          })
        );
      } finally {
        if (active) setNotifLoading(false);
      }
    };
    loadNotifications();
    return () => {
      active = false;
    };
  }, [profileCompletionPercent, firstMissingFieldLabel]);

  const effectiveNotifications = useMemo(
    () =>
      notifications.map((item) => ({
        ...item,
        unread: item.unread && !readIds.has(item.id),
      })),
    [notifications, readIds]
  );

  const unreadCount = effectiveNotifications.filter((n) => n.unread).length;

  const searchMatches = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return [];
    return APP_NAV_ITEMS.filter(
      (item) =>
        item.label.toLowerCase().includes(q) ||
        item.description.toLowerCase().includes(q)
    );
  }, [searchQuery]);

  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        setMobileOpen(false);
        setNotifOpen(false);
        setSearchQuery('');
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  const markAllRead = () => {
    setReadIds(new Set(notifications.map((n) => n.id)));
  };

  const handleLogout = async () => {
    await logout();
    toast.info('Signed out', 'You have been signed out of CareerPilot AI.');
    navigate('/login', { replace: true });
  };

  const initials = getInitials(user?.fullName);
  const displayName = user?.fullName || 'CareerPilot Member';
  const displaySubtitle = profile?.headline || user?.email || 'Personal Workspace';

  const renderNavLinks = (onNavigate, { inDrawer = false } = {}) => (
    <nav className="cp-sidebar__nav" aria-label={inDrawer ? 'Mobile workspace modules' : 'Workspace modules'}>
      {APP_NAV_ITEMS.map((item) => {
        const Icon = item.icon;
        return (
          <NavLink
            key={item.key}
            to={item.path}
            onClick={onNavigate}
            className={({ isActive }) =>
              `cp-nav-item ${isActive ? 'cp-nav-item--active' : ''}`.trim()
            }
            title={!inDrawer && collapsed ? item.label : undefined}
          >
            <Icon size={19} aria-hidden="true" style={{ flexShrink: 0 }} />
            <span className="cp-nav-item__label">{item.label}</span>
          </NavLink>
        );
      })}
    </nav>
  );

  return (
    <div className="cp-shell">
      {/* Desktop Sidebar */}
      <aside
        className={`cp-sidebar ${collapsed ? 'cp-sidebar--collapsed' : ''}`.trim()}
        aria-label="Primary sidebar navigation"
      >
        <div className="cp-sidebar__header">
          <Link to="/" className="cp-sidebar__brand">
            <BrandMark size={32} />
            <span className="cp-sidebar__brand-text">CareerPilot AI</span>
          </Link>
          <button
            type="button"
            className="cp-icon-btn"
            onClick={() => setCollapsed((prev) => !prev)}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? <ChevronRight size={17} /> : <ChevronLeft size={17} />}
          </button>
        </div>

        {renderNavLinks(undefined)}

        <div className="cp-sidebar__profile">
          <span className="cp-avatar" aria-hidden="true">{initials}</span>
          <div className="cp-sidebar__profile-meta" style={{ flex: 1, minWidth: 0 }}>
            <div className="cp-sidebar__profile-name" style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {displayName}
            </div>
            <div className="cp-sidebar__profile-role" style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {displaySubtitle}
            </div>
          </div>
          <button
            type="button"
            className="cp-icon-btn"
            onClick={handleLogout}
            aria-label="Sign out"
            title="Sign out"
            style={{ width: 38, height: 38, flexShrink: 0 }}
          >
            <LogOut size={15} />
          </button>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div
          id="mobile-nav-drawer"
          className="cp-drawer-backdrop"
          role="dialog"
          aria-modal="true"
          aria-label="Mobile navigation drawer"
          onClick={() => setMobileOpen(false)}
        >
          <div
            ref={drawerPanelRef}
            className="cp-drawer-panel"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="cp-sidebar__header">
              <Link to="/" className="cp-sidebar__brand" onClick={() => setMobileOpen(false)}>
                <BrandMark size={32} />
                <span>CareerPilot AI</span>
              </Link>
              <button
                ref={drawerCloseBtnRef}
                type="button"
                className="cp-icon-btn"
                onClick={() => setMobileOpen(false)}
                aria-label="Close navigation menu"
              >
                <X size={18} />
              </button>
            </div>
            {renderNavLinks(() => setMobileOpen(false), { inDrawer: true })}
            <div className="cp-sidebar__profile">
              <span className="cp-avatar" aria-hidden="true">{initials}</span>
              <div style={{ flex: 1, minWidth: 0 }}>
                <div className="cp-sidebar__profile-name" style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>
                  {displayName}
                </div>
                <div className="cp-sidebar__profile-role" style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>
                  {displaySubtitle}
                </div>
              </div>
              <button
                type="button"
                className="cp-icon-btn"
                onClick={() => {
                  setMobileOpen(false);
                  handleLogout();
                }}
                aria-label="Sign out"
                title="Sign out"
                style={{ width: 38, height: 38, flexShrink: 0 }}
              >
                <LogOut size={15} />
              </button>
            </div>
          </div>
        </div>
      )}

      <div className="cp-shell__main">
        <header className="cp-topbar">
          <div className="cp-topbar__left">
            <button
              ref={mobileMenuBtnRef}
              type="button"
              className="cp-icon-btn cp-mobile-menu-btn"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
              aria-expanded={mobileOpen}
              aria-controls="mobile-nav-drawer"
            >
              <Menu size={19} />
            </button>

            <div className="cp-search-box">
              <div className="cp-search-box__input-wrap">
                <Search size={16} aria-hidden="true" style={{ flexShrink: 0 }} />
                <label htmlFor="workspace-search" className="sr-only">
                  Search modules
                </label>
                <input
                  id="workspace-search"
                  type="search"
                  className="cp-search-box__input"
                  placeholder="Jump to module..."
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                />
              </div>

              {searchMatches.length > 0 && (
                <div className="cp-search-results" role="listbox" aria-label="Module quick jump">
                  {searchMatches.map((item) => (
                    <button
                      key={item.key}
                      type="button"
                      className="cp-search-result-btn"
                      onClick={() => {
                        navigate(item.path);
                        setSearchQuery('');
                      }}
                    >
                      <span>{item.label}</span>
                      <Badge tone="peach">{item.phase}</Badge>
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>

          <div className="cp-topbar__actions" ref={notifWrapRef}>
            <button
              type="button"
              className="cp-icon-btn cp-notif-btn"
              onClick={() => setNotifOpen((prev) => !prev)}
              aria-label="Notification center"
              aria-expanded={notifOpen}
            >
              <Bell size={18} />
              {unreadCount > 0 && <span className="cp-notif-dot" aria-hidden="true" />}
            </button>

            <ThemeToggle />

            {notifOpen && (
              <div className="cp-popover" role="region" aria-label="Notification center">
                <div className="cp-popover__header">
                  <strong>Notifications</strong>
                  <button
                    type="button"
                    className="cp-btn cp-btn--ghost cp-btn--sm"
                    onClick={markAllRead}
                    disabled={effectiveNotifications.length === 0}
                  >
                    Mark all read
                  </button>
                </div>
                {notifLoading ? (
                  <div className="cp-notif-item">Loading updates...</div>
                ) : effectiveNotifications.length === 0 ? (
                  <div className="cp-notif-item">No new workspace alerts right now.</div>
                ) : (
                  effectiveNotifications.map((n) => (
                    <button
                      key={n.id}
                      type="button"
                      className={`cp-notif-item ${n.unread ? 'cp-notif-item--unread' : ''}`.trim()}
                      style={{ width: '100%', textAlign: 'left', border: 'none', cursor: 'pointer' }}
                      onClick={() => {
                        setReadIds((prev) => new Set([...prev, n.id]));
                        if (n.path) {
                          setNotifOpen(false);
                          navigate(n.path);
                        }
                      }}
                    >
                      <div style={{ fontWeight: 700 }}>{n.title}</div>
                      <div style={{ color: 'var(--text-secondary)', marginTop: 2 }}>{n.detail}</div>
                    </button>
                  ))
                )}
              </div>
            )}
          </div>
        </header>

        <main className="cp-shell__content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
