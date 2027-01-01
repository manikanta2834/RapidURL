import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Check, Loader2 } from 'lucide-react';

export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'danger' | 'danger-outline';
export type ButtonState = 'idle' | 'loading' | 'success';

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  state?: ButtonState;
  fullWidth?: boolean;
  children: ReactNode;
}

const VARIANT_CLASS: Record<ButtonVariant, string> = {
  primary: 'btn-primary',
  secondary: 'btn-secondary',
  ghost: 'btn-ghost',
  danger: 'btn-danger',
  'danger-outline': 'btn-danger-outline',
};

export function Button({
  variant = 'primary',
  state = 'idle',
  fullWidth = false,
  disabled,
  className = '',
  children,
  type = 'button',
  ...rest
}: ButtonProps) {
  const isBusy = state === 'loading';
  const isSuccess = state === 'success';
  const isDisabled = Boolean(disabled || isBusy);

  return (
    <button
      type={type}
      disabled={isDisabled}
      aria-busy={isBusy || undefined}
      className={`${VARIANT_CLASS[variant]} ${isSuccess ? 'btn-success-state' : ''} ${fullWidth ? 'btn-full' : ''} ${className}`.trim()}
      {...rest}
    >
      {isBusy && <Loader2 size={16} className="spin" aria-hidden="true" />}
      {isSuccess && <Check size={16} aria-hidden="true" />}
      <span>{children}</span>
    </button>
  );
}
