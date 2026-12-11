import type { ReactNode } from 'react'
import { Logo } from '../components/Logo'
import { ScoreRing } from '../components/viz'

/**
 * Giriş ve kayıt ekranlarının ortak düzeni: solda ürünün ne yaptığını gösteren canlı bir örnek, sağda form.
 * Sol panel ürünün kendisini anlatır: yapay zekâ CV'yi ilana göre okur, eşleşen yetkinlikleri işaretler, puanı
 * halkada gösterir; aday ardından mülakat pratiği yapar. Dar ekranlarda gizlenir; form tek başına kalır.
 */
export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="grid min-h-dvh bg-sheet lg:grid-cols-[minmax(0,1.1fr)_minmax(0,1fr)]">
      <aside className="hero-band relative hidden overflow-hidden px-12 py-12 text-white lg:flex lg:flex-col xl:px-16">
        <Logo />

        <div className="my-auto max-w-xl py-10">
          <p className="font-display text-5xl font-bold leading-[1.08] tracking-tight xl:text-6xl">
            CV’ni ilana göre okuyan, seni mülakata hazırlayan asistan.
          </p>
          <p className="mt-5 max-w-md text-lg font-medium text-white/90">
            Eşleşen yetkinliklerin işaretlenir, eksiklerin için 4 haftalık plan çıkar, aynı ilan için canlı
            teknik mülakat pratiği yaparsın.
          </p>
          <ProductSample />
        </div>

        <p className="text-sm text-white/80">
          Spring Boot, React ve Flutter ile geliştirilmiş bir staj projesi.
        </p>
      </aside>

      <main className="flex items-start justify-center px-5 py-10 sm:px-10 lg:items-center lg:py-14">
        <div className="w-full max-w-md">
          <Logo className="mb-10 text-brand-deep lg:hidden" />
          {children}
        </div>
      </main>
    </div>
  )
}

/** Ürünün bir CV'yi nasıl okuduğunu gösteren örnek kart ve yanında mülakat ilerlemesi. */
function ProductSample() {
  return (
    <figure
      aria-label="Örnek: Backend Geliştirici ilanı için okunmuş bir CV, eşleşme puanı 86"
      className="relative mt-12"
    >
      <div
        aria-hidden
        className="rise grid grid-cols-[1fr_auto] items-center gap-x-6 rounded-3xl bg-white p-6 text-ink shadow-[0_30px_60px_-25px_rgba(10,60,150,0.55)]"
      >
        <div className="min-w-0 space-y-3 text-[0.95rem] leading-relaxed">
          <p className="font-semibold">Deniz Y., Backend Geliştirici</p>
          <p>
            5 yıldır <span className="marker">Java</span> ve <span className="marker">Spring Boot</span> ile
            ödeme sistemleri geliştiriyorum.
          </p>
          <p>
            <span className="marker">PostgreSQL</span> sorgularıyla rapor süresini %40 kısalttım.
          </p>
          <p className="text-sm text-ink-soft">
            Eksik:{' '}
            <span className="rounded-full border border-dashed border-sky px-2.5 py-0.5 font-medium text-brand-deep">
              Kubernetes
            </span>
          </p>
        </div>
        <ScoreRing value={86} size={112} label="eşleşme" />
      </div>
      <div
        aria-hidden
        className="rise absolute -bottom-10 -right-4 w-56 rounded-2xl bg-white p-4 text-sm text-ink shadow-[0_20px_40px_-20px_rgba(10,60,150,0.55)] [animation-delay:250ms] xl:-right-10"
      >
        <p className="font-semibold">Mülakat simülasyonu</p>
        <p className="text-ink-soft">Soru 4 / 5, zor</p>
        <div className="mt-3 flex h-12 items-end gap-1.5">
          {[48, 62, 74, 88].map((h, i) => (
            <span
              key={i}
              className="w-5 rounded-t-[4px] bg-gradient-to-t from-brand to-sky"
              style={{ height: `${h}%` }}
            />
          ))}
          <span className="h-[30%] w-5 rounded-t-[4px] bg-ice" />
        </div>
      </div>
    </figure>
  )
}
