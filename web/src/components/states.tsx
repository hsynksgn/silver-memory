import type { ReactNode } from 'react'
import { getErrorMessage } from '../api/errors'
import { Button } from './ui'

/** Veri yüklenirken gösterilir. Ekran okuyucuya "yükleniyor" bildirilir. */
export function Loading({ label = 'Yükleniyor' }: { label?: string }) {
  return (
    <p role="status" className="flex items-center gap-3 py-10 text-ink-soft">
      <span
        aria-hidden
        className="size-5 animate-spin rounded-full border-[3px] border-brand/25 border-r-brand motion-reduce:animate-none"
      />
      {label}…
    </p>
  )
}

/** Sorgu hatası: backend mesajı + yeniden deneme. */
export function ErrorState({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <div role="alert" className="rounded-2xl border border-danger/30 bg-danger-soft px-5 py-4 text-danger">
      <p>{getErrorMessage(error)}</p>
      {onRetry && (
        <Button variant="secondary" className="mt-3" onClick={onRetry}>
          Tekrar dene
        </Button>
      )}
    </div>
  )
}

/** Boş liste: ne olduğunu ve ne yapılabileceğini söyler; küçük bir çizimle sayfa boş görünmez. */
export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-center gap-x-8 gap-y-4 rounded-2xl border border-dashed border-brand/30 bg-ice/60 px-6 py-8">
      <EmptyArt />
      <div className="min-w-0 flex-1 basis-64">
        <p className="font-display text-xl font-semibold">{title}</p>
        {children && <div className="mt-2 max-w-prose text-ink-soft">{children}</div>}
      </div>
    </div>
  )
}

/** Boş durum çizimi: birbirine bağlanmayı bekleyen noktalar (eşleşme ağı motifi). */
function EmptyArt() {
  return (
    <svg aria-hidden width="112" height="80" viewBox="0 0 112 80" fill="none">
      <path
        d="M16 60 L44 22 L74 48 L98 16"
        stroke="#9cc3ff"
        strokeWidth="2"
        strokeDasharray="4 6"
        strokeLinecap="round"
      />
      <circle cx="16" cy="60" r="8" fill="#1a73e8" />
      <circle cx="44" cy="22" r="6" fill="#4fb3ff" />
      <circle cx="74" cy="48" r="9" fill="#ffffff" stroke="#1a73e8" strokeWidth="2" />
      <circle cx="98" cy="16" r="5" fill="#e6f2ff" />
    </svg>
  )
}

/** Önceki / sonraki sayfa. `page` 0'dan başlar; tek sayfa varsa gösterilmez. */
export function Pagination({
  page,
  totalPages,
  onChange,
}: {
  page: number
  totalPages: number
  onChange: (page: number) => void
}) {
  if (totalPages <= 1) return null
  return (
    <nav aria-label="Sayfalar" className="mt-6 flex items-center gap-4 text-sm">
      <Button variant="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>
        Önceki
      </Button>
      <span className="text-ink-soft">
        Sayfa {page + 1} / {totalPages}
      </span>
      <Button variant="secondary" disabled={page >= totalPages - 1} onClick={() => onChange(page + 1)}>
        Sonraki
      </Button>
    </nav>
  )
}
