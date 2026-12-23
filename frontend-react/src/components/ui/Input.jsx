import { forwardRef, useId, useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';
import './ui.css';

export const Input = forwardRef(function Input(
  {
    label,
    error,
    helperText,
    type = 'text',
    id: providedId,
    className = '',
    icon: Icon,
    ...props
  },
  ref
) {
  const generatedId = useId();
  const id = providedId || generatedId;
  const [showPassword, setShowPassword] = useState(false);
  const isPassword = type === 'password';
  const resolvedType = isPassword && showPassword ? 'text' : type;

  return (
    <div className={`cp-field ${className}`.trim()}>
      {label && (
        <label className="cp-field__label" htmlFor={id}>
          {label}
        </label>
      )}
      <div className={`cp-field__control ${error ? 'cp-field__control--error' : ''}`}>
        {Icon && (
          <span className="cp-field__icon" aria-hidden="true">
            <Icon size={17} />
          </span>
        )}
        <input
          ref={ref}
          id={id}
          type={resolvedType}
          className="cp-field__input"
          aria-invalid={Boolean(error)}
          aria-describedby={error ? `${id}-error` : helperText ? `${id}-help` : undefined}
          {...props}
        />
        {isPassword && (
          <button
            type="button"
            className="cp-field__toggle"
            onClick={() => setShowPassword((prev) => !prev)}
            aria-label={showPassword ? 'Hide password' : 'Show password'}
          >
            {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
          </button>
        )}
      </div>
      {error && (
        <p id={`${id}-error`} className="cp-field__error" role="alert">
          {error}
        </p>
      )}
      {!error && helperText && (
        <p id={`${id}-help`} className="cp-field__help">
          {helperText}
        </p>
      )}
    </div>
  );
});
