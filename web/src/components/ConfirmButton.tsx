import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Button } from './ui'

/**
 * Geri alınamayan işlem için iki adımlı onay: önce düğme, sonra ne olacağını anlatan metin ve "Evet" / "Vazgeç".
 * Tarayıcının confirm() penceresi yerine sayfa içinde; metin okunabilir ve stil uyumlu kalır.
 */
export function ConfirmButton({
  label,
  confirmLabel,
  children,
  busy,
  onConfirm,
}: {
  label: string
  confirmLabel: string
  children: ReactNode
  busy: boolean
  onConfirm: () => void
}) {
  const [asking, setAsking] = useState(false)
  // Düğme onay kutusuyla yer değiştirdiğinde klavye odağı kaybolmasın: açılınca "Evet"e, vazgeçilince düğmeye döner
  const triggerRef = useRef<HTMLButtonElement>(null)
  const confirmRef = useRef<HTMLButtonElement>(null)
  const opened = useRef(false)
  useEffect(() => {
    if (asking) confirmRef.current?.focus()
    else if (opened.current) triggerRef.current?.focus()
    opened.current = opened.current || asking
  }, [asking])

  if (!asking) {
    return (
      <Button ref={triggerRef} variant="secondary" onClick={() => setAsking(true)}>
        {label}
      </Button>
    )
  }
  return (
    <div role="group" aria-label={label} className="max-w-md rounded-md border border-danger/40 bg-sheet p-4">
      <div className="text-sm leading-relaxed">{children}</div>
      <div className="mt-3 flex flex-wrap gap-2">
        <Button ref={confirmRef} variant="danger" busy={busy} onClick={onConfirm}>
          {confirmLabel}
        </Button>
        <Button variant="secondary" disabled={busy} onClick={() => setAsking(false)}>
          Vazgeç
        </Button>
      </div>
    </div>
  )
}
