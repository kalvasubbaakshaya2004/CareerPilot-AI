import { forwardRef } from 'react';
import './ui.css';

export const Button = forwardRef(function Button(
  {
    children,
    variant = 'primary',
    size = 'md',
    loading = false,
    disabled = false,
    className = '',
    type = 'button',
    ...props
  },
  ref
) {
  return (
    <button
      ref={ref}
      type={type}
      disabled={disabled || loading}
      className={`cp-btn cp-btn--${variant} cp-btn--${size} ${className}`.trim()}
      {...props}
    >
      {loading && <span className="cp-btn__spinner" aria-hidden="true" />}
      <span>{children}</span>
    </button>
  );
});
