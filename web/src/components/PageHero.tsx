import type { ReactNode } from 'react'
import { Link } from 'react-router'

/**
 * Sayfa başı bandı: azurdan gök mavisine giden, alt köşeleri kavisli tam genişlik şerit. Başlık, kısa açıklama ve
 * sağda sayfanın anahtar görseli (puan halkası, sayılar) burada durur; içerik bandın altına biner (`PageBody`).
 * Her sayfada aynı yapı: kullanıcı nerede olduğunu ve en önemli bilgiyi ilk bakışta görür.
 */
export function PageHero({
  title,
  back,
  subtitle,
  aside,
  children,
}: {
  title: ReactNode
  /** Üst sayfaya dönüş bağlantısı. */
  back?: { to: string; label: string }
  subtitle?: ReactNode
  /** Sağdaki anahtar görsel (ör. puan halkası). */
  aside?: ReactNode
  /** Başlığın altında bant içinde kalan ek içerik (ör. sayı kutucukları, rozetler). */
  children?: ReactNode
}) {
  return (
    <div className="hero-band hero-curve relative left-1/2 -mt-10 w-screen -translate-x-1/2 text-white">
      <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-x-10 gap-y-6 px-5 pb-24 pt-10 sm:px-8">
        <div className="min-w-0 max-w-3xl flex-1 basis-80">
          {back && (
            <Link
              to={back.to}
              className="inline-flex items-center gap-1.5 rounded-full bg-white/15 px-3 py-1 text-sm font-semibold text-white underline-offset-4 hover:bg-white/25"
            >
              <span aria-hidden>‹</span> {back.label}
            </Link>
          )}
          <h1 className={`text-4xl font-bold sm:text-5xl ${back ? 'mt-3' : ''}`}>{title}</h1>
          {subtitle && <div className="mt-3 max-w-2xl text-lg font-medium text-white/90">{subtitle}</div>}
          {children && <div className="mt-6">{children}</div>}
        </div>
        {aside && <div className="shrink-0">{aside}</div>}
      </div>
    </div>
  )
}

/** Bandın üzerine binen içerik alanı. */
export function PageBody({ children }: { children: ReactNode }) {
  return <div className="relative -mt-14 space-y-8">{children}</div>
}

/** Beyaz içerik paneli; isteğe bağlı başlık ve açıklamayla. Başlık verilirse bölüm o başlıkla adlandırılır. */
export function Panel({
  title,
  description,
  action,
  children,
  className = '',
  id,
}: {
  title?: ReactNode
  description?: ReactNode
  action?: ReactNode
  children: ReactNode
  className?: string
  id?: string
}) {
  const headingId = id ? `${id}-baslik` : undefined
  return (
    <section aria-labelledby={headingId} className={`panel p-6 sm:p-8 ${className}`}>
      {(title || action) && (
        <div className="mb-5 flex flex-wrap items-start justify-between gap-x-6 gap-y-3">
          <div className="min-w-0">
            {title && (
              <h2 id={headingId} className="text-xl font-bold">
                {title}
              </h2>
            )}
            {description && <p className="mt-1 max-w-prose text-sm text-ink-soft">{description}</p>}
          </div>
          {action}
        </div>
      )}
      {children}
    </section>
  )
}
