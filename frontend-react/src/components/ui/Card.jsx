import './ui.css';

export function Card({
  children,
  variant = 'elevated',
  interactive = false,
  className = '',
  as: Component = 'div',
  ...props
}) {
  const variantClass = variant !== 'elevated' ? `cp-card--${variant}` : '';
  const interactiveClass = interactive ? 'cp-card--interactive' : '';
  return (
    <Component
      className={`cp-card ${variantClass} ${interactiveClass} ${className}`.trim()}
      {...props}
    >
      {children}
    </Component>
  );
}

export function Badge({ children, tone = 'terracotta', className = '', ...props }) {
  return (
    <span className={`cp-badge cp-badge--${tone} ${className}`.trim()} {...props}>
      {children}
    </span>
  );
}

export function Skeleton({ width = '100%', height = '1rem', radius = '10px', className = '' }) {
  return (
    <div
      className={`cp-skeleton ${className}`.trim()}
      style={{ width, height, borderRadius: radius }}
      aria-hidden="true"
    />
  );
}
