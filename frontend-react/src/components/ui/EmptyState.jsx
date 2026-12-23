import { EmptyStateIllustration } from '../illustrations/EmptyStateIllustration';
import { Button } from './Button';
import './ui.css';

export function EmptyState({ title, description, actionLabel, onAction, icon }) {
  return (
    <div className="cp-empty">
      {icon || <EmptyStateIllustration />}
      <h3 className="cp-empty__title">{title}</h3>
      {description && <p className="cp-empty__desc">{description}</p>}
      {actionLabel && onAction && (
        <Button variant="primary" onClick={onAction}>
          {actionLabel}
        </Button>
      )}
    </div>
  );
}
