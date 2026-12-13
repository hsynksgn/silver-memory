import {
  useId,
  type ComponentProps,
  type InputHTMLAttributes,
  type ReactNode,
  type TextareaHTMLAttributes,
} from 'react'
import { buttonClass, type ButtonVariant } from './styles'

/**
 * Ortak form ve geri bildirim bileşenleri. Hepsi erişilebilirlik bağlarını (label, aria-invalid,
 * aria-describedby) kendisi kurar; sayfalar yalnızca içerik verir.
 */

export function Button({
  variant = 'primary',
  busy = false,
  className = '',
  children,
  disabled,
  ...props
}: ComponentProps<'button'> & { variant?: ButtonVariant; busy?: boolean }) {
  return (
    <button
      {...props}
      disabled={disabled || busy}
      aria-busy={busy || undefined}
      className={buttonClass(variant, className)}
    >
      {busy && (
        <span
          aria-hidden
          className="size-4 animate-spin rounded-full border-2 border-current border-r-transparent motion-reduce:animate-none"
        />
      )}
      {children}
    </button>
  )
}

interface TextFieldProps extends InputHTMLAttributes<HTMLInputElement> {
  label: string
  /** Alanın altında sürekli görünen yardım metni (ör. şifre kuralları). */
  hint?: string
  error?: string
}

export function TextField({ label, hint, error, className = '', ...props }: TextFieldProps) {
  const id = useId()
  const hintId = hint ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold text-ink">
        {label}
      </label>
      <input
        id={id}
        {...props}
        aria-invalid={error ? true : undefined}
        aria-describedby={[errorId, hintId].filter(Boolean).join(' ') || undefined}
        className={fieldClass(error)}
      />
      {error && (
        <p id={errorId} className="mt-1.5 text-sm text-danger">
          {error}
        </p>
      )}
      {hint && (
        <p id={hintId} className="mt-1.5 text-sm text-ink-soft">
          {hint}
        </p>
      )}
    </div>
  )
}

const fieldClass = (error?: string) =>
  `block w-full rounded-xl border bg-sheet px-3.5 py-2.5 text-ink placeholder:text-ink-faint focus:border-brand focus:outline-none focus-visible:outline-none focus:ring-4 focus:ring-brand/15 ${
    error ? 'border-danger' : 'border-rule'
  }`

interface TextAreaProps extends TextareaHTMLAttributes<HTMLTextAreaElement> {
  label: string
  hint?: string
  error?: string
}

/** Çok satırlı metin alanı (ilan açıklaması gibi). TextField ile aynı erişilebilirlik bağlarını kurar. */
export function TextArea({ label, hint, error, className = '', ...props }: TextAreaProps) {
  const id = useId()
  const hintId = hint ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold text-ink">
        {label}
      </label>
      <textarea
        id={id}
        {...props}
        aria-invalid={error ? true : undefined}
        aria-describedby={[errorId, hintId].filter(Boolean).join(' ') || undefined}
        className={`${fieldClass(error)} min-h-40 leading-relaxed`}
      />
      {error && (
        <p id={errorId} className="mt-1.5 text-sm text-danger">
          {error}
        </p>
      )}
      {hint && (
        <p id={hintId} className="mt-1.5 text-sm text-ink-soft">
          {hint}
        </p>
      )}
    </div>
  )
}

interface CheckboxProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'type'> {
  children: ReactNode
  error?: string
}

export function Checkbox({ children, error, className = '', ...props }: CheckboxProps) {
  const id = useId()
  const errorId = error ? `${id}-error` : undefined
  return (
    <div className={className}>
      <div className="flex items-start gap-3">
        <input
          id={id}
          type="checkbox"
          {...props}
          aria-invalid={error ? true : undefined}
          aria-describedby={errorId}
          className="mt-1 size-4 shrink-0 accent-brand"
        />
        <label htmlFor={id} className="text-sm leading-relaxed text-ink">
          {children}
        </label>
      </div>
      {error && (
        <p id={errorId} className="mt-1.5 pl-7 text-sm text-danger">
          {error}
        </p>
      )}
    </div>
  )
}

type AlertTone = 'danger' | 'info' | 'success'

const alertStyles: Record<AlertTone, string> = {
  danger: 'border-danger/30 bg-danger-soft text-danger',
  info: 'border-brand/20 bg-ice text-brand-deep',
  success: 'border-success/30 bg-success-soft text-success-deep',
}

/** Sayfa düzeyinde mesaj. Hata mesajları ekran okuyucuya hemen okunur (role="alert"). */
export function Alert({ tone = 'info', children }: { tone?: AlertTone; children: ReactNode }) {
  return (
    <div
      role={tone === 'danger' ? 'alert' : 'status'}
      className={`rounded-xl border px-4 py-3 text-sm ${alertStyles[tone]}`}
    >
      {children}
    </div>
  )
}
