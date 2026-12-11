/** Düğme görünümleri. Bağlantılar (react-router Link) da düğme gibi görünebilsin diye ayrı dosyadadır. */
/** `danger`: geri alınamayan işlemin onay düğmesi (geri çekme, hesap silme). */
export type ButtonVariant = 'primary' | 'secondary' | 'quiet' | 'danger'

const buttonStyles: Record<ButtonVariant, string> = {
  primary:
    'bg-brand text-sheet shadow-[0_8px_20px_-8px_rgba(26,115,232,0.7)] hover:bg-brand-deep disabled:bg-brand/45 disabled:shadow-none',
  secondary:
    'border border-brand/25 bg-sheet text-brand-deep hover:border-brand hover:bg-ice disabled:text-ink-faint',
  quiet: 'text-brand underline-offset-4 hover:text-brand-deep hover:underline',
  danger: 'bg-danger text-sheet hover:bg-danger/90 disabled:bg-danger/50',
}

export function buttonClass(variant: ButtonVariant = 'primary', className = ''): string {
  return `inline-flex items-center justify-center gap-2 rounded-xl px-4 py-2.5 font-semibold transition-colors disabled:cursor-not-allowed ${buttonStyles[variant]} ${className}`
}
