import { useId, useState, type InputHTMLAttributes, type KeyboardEvent } from 'react';
import { AlertTriangle, Eye, EyeOff } from 'lucide-react';

interface InputProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'size'> {
  label: string;
  error?: string | null;
  hint?: string;
  isPassword?: boolean;
}

export function Input({
  label,
  error,
  hint,
  isPassword = false,
  id,
  type = 'text',
  className = '',
  onKeyUp,
  onKeyDown,
  onBlur,
  ...rest
}: InputProps) {
  const generatedId = useId();
  const inputId = id ?? generatedId;
  const errorId = `${inputId}-error`;
  const [showPassword, setShowPassword] = useState(false);
  const [capsLockOn, setCapsLockOn] = useState(false);

  const resolvedType = isPassword ? (showPassword ? 'text' : 'password') : type;

  function checkCapsLock(e: KeyboardEvent<HTMLInputElement>) {
    if (isPassword && typeof e.getModifierState === 'function') {
      setCapsLockOn(e.getModifierState('CapsLock'));
    }
  }

  return (
    <div className="field">
      <label htmlFor={inputId} className="field-label">
        {label}
      </label>
      <div className="field-control">
        <input
          id={inputId}
          type={resolvedType}
          aria-invalid={Boolean(error) || undefined}
          aria-describedby={error ? errorId : undefined}
          className={`input ${isPassword ? 'input-with-toggle' : ''} ${error ? 'input-error' : ''} ${className}`.trim()}
          onKeyUp={(e) => {
            checkCapsLock(e);
            onKeyUp?.(e);
          }}
          onKeyDown={(e) => {
            checkCapsLock(e);
            onKeyDown?.(e);
          }}
          onBlur={(e) => {
            setCapsLockOn(false);
            onBlur?.(e);
          }}
          {...rest}
        />
        {isPassword && (
          <button
            type="button"
            className="input-toggle-btn"
            onClick={() => setShowPassword((prev) => !prev)}
            aria-label={showPassword ? 'Hide password' : 'Show password'}
            aria-pressed={showPassword}
          >
            {showPassword ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
          </button>
        )}
      </div>
      {capsLockOn && !error && (
        <p className="field-warning" role="status">
          <AlertTriangle size={13} aria-hidden="true" />
          <span>Caps Lock is on</span>
        </p>
      )}
      {error ? (
        <p id={errorId} className="field-error" role="alert">
          {error}
        </p>
      ) : (
        hint && <p className="field-hint">{hint}</p>
      )}
    </div>
  );
}
