import type { ApplicationStatus } from '../api/types'
import { STATUS_LABEL, SUSPICIOUS_HINT } from './labels'
import { ScoreRing } from './viz'

const STATUS_STYLE: Record<ApplicationStatus, string> = {
  PROCESSING: 'border-sky/40 bg-ice text-brand-deep',
  ANALYZED: 'border-brand/30 bg-sheet text-brand-deep',
  FAILED: 'border-danger/30 bg-danger-soft text-danger',
  SHORTLISTED: 'border-success/30 bg-success-soft text-success-deep',
  REJECTED: 'border-rule bg-paper text-ink-soft',
  WITHDRAWN: 'border-rule bg-paper text-ink-faint',
}

/** Başvuru durumu rozeti. Analiz süren başvuruda nokta yanıp söner (hareket azaltma tercihine uyulur). */
export function StatusBadge({ status }: { status: ApplicationStatus }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${STATUS_STYLE[status]}`}
    >
      {status === 'PROCESSING' && (
        <span aria-hidden className="size-1.5 rounded-full bg-current motion-safe:animate-pulse" />
      )}
      {STATUS_LABEL[status]}
    </span>
  )
}

/**
 * Eşleşme puanı: küçük puan halkası (listeler) veya büyük halka. Puan yoksa (analiz bitmedi) tire gösterilir.
 * Halka yalnızca görsel destektir; değer metin olarak okunur.
 */
export function Score({ value, size = 'md' }: { value: number | null; size?: 'md' | 'lg' }) {
  if (value === null) return <span className="inline-block w-12 text-center text-ink-faint">—</span>
  return (
    <ScoreRing value={value} size={size === 'lg' ? 120 : 48} label={size === 'lg' ? 'puan' : undefined} />
  )
}

/** Şüpheli puan uyarısı (spesifikasyon: puan yüksek ama yetkinlik kesişimi düşük). */
export function SuspiciousFlag({ compact = false }: { compact?: boolean }) {
  return (
    <span
      title={SUSPICIOUS_HINT}
      className="inline-flex items-center gap-1 rounded-full border border-danger/30 bg-danger-soft px-2 py-0.5 text-xs font-semibold text-danger"
    >
      <span aria-hidden>!</span>
      {compact ? 'Şüpheli' : 'Şüpheli puan'}
      <span className="sr-only">: {SUSPICIOUS_HINT}</span>
    </span>
  )
}
