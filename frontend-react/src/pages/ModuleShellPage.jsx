import { useNavigate } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import { APP_NAV_ITEMS } from '../components/layout/navigationConfig';
import { Badge, Card, Skeleton } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { Button } from '../components/ui/Button';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useToast } from '../context/ToastContext';

export function ModuleShellPage({ moduleKey }) {
  const navigate = useNavigate();
  const toast = useToast();
  const moduleMeta =
    APP_NAV_ITEMS.find((item) => item.key === moduleKey) || APP_NAV_ITEMS[0];

  return (
    <PageTransition>
      <div style={{ display: 'flex', flexDirection: 'column', gap: '1.35rem' }}>
        <Card variant={moduleMeta.accent}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '1rem' }}>
            <div>
              <Badge tone="peach">{moduleMeta.phase} Foundation</Badge>
              <h1 style={{ fontSize: '1.85rem', marginTop: '0.65rem' }}>{moduleMeta.label}</h1>
              <p style={{ marginTop: '0.45rem', maxWidth: 640 }}>{moduleMeta.description}</p>
            </div>
            <Button
              variant="secondary"
              onClick={() =>
                toast.info(
                  `${moduleMeta.label} shell active`,
                  `Live backend integration is planned for ${moduleMeta.phase}.`
                )
              }
            >
              Check Module Status
            </Button>
          </div>
        </Card>

        <EmptyState
          title={`${moduleMeta.label} workspace shell is ready`}
          description={`Phase 1 established the responsive navigation, warm editorial design system, and centralized API client. Live API wiring for ${moduleMeta.label} arrives in ${moduleMeta.phase}.`}
          actionLabel="Back to Landing Page"
          onAction={() => navigate('/')}
        />

        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
            gap: '1rem',
          }}
        >
          <Card variant="elevated">
            <Skeleton width="42%" height="14px" />
            <div style={{ marginTop: '0.75rem' }}>
              <Skeleton width="88%" height="22px" />
            </div>
            <div style={{ marginTop: '0.65rem' }}>
              <Skeleton width="65%" height="14px" />
            </div>
          </Card>

          <Card variant="elevated">
            <div style={{ fontWeight: 700, marginBottom: '0.35rem' }}>Explore Other Modules</div>
            <p style={{ fontSize: '0.88rem', marginBottom: '0.85rem' }}>
              Jump to another workspace route via the sidebar or search bar.
            </p>
            <Button
              variant="soft"
              size="sm"
              onClick={() => navigate('/app/resume-studio')}
            >
              Open Resume Studio <ArrowRight size={15} aria-hidden="true" />
            </Button>
          </Card>
        </div>
      </div>
    </PageTransition>
  );
}
