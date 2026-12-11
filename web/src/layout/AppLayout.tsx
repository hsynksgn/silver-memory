import { useQuery } from '@tanstack/react-query'
import { NavLink, Outlet } from 'react-router'
import { fetchMe } from '../api/auth'
import { queryKeys } from '../api/queryKeys'
import { readSession } from '../api/session'
import type { User } from '../api/types'
import { useAuth } from '../auth/context'
import { Logo } from '../components/Logo'
import type { SseStatus } from '../sse/connection'
import { useSse } from '../sse/useSse'

interface NavItem {
  to: string
  label: string
  /** Yalnızca tam eşleşmede etkin (ana sayfa bağlantısı alt sayfalarda seçili görünmesin). */
  end?: boolean
}

/** Rol menüleri. */
const NAV_ITEMS: Record<'CANDIDATE' | 'RECRUITER', NavItem[]> = {
  CANDIDATE: [
    { to: '/aday', label: 'Sana özel', end: true },
    { to: '/aday/ilanlar', label: 'İlanlar' },
    { to: '/aday/basvurular', label: 'Başvurularım' },
    { to: '/aday/hizli-analiz', label: 'Hızlı analiz' },
    { to: '/aday/ayarlar', label: 'Ayarlar' },
  ],
  RECRUITER: [{ to: '/ik', label: 'İlanlarım' }],
}

/**
 * Oturum açık sayfaların düzeni: üst çubuk (menü, canlı bağlantı durumu, çıkış) ve sayfa içeriği.
 * Canlı bildirim bağlantısı burada, uygulama genelinde tek kez açılır.
 */
export function AppLayout() {
  const { session, signOut } = useAuth()
  const status = useSse()
  useFreshUser()
  if (!session) return null // RequireAuth zaten yönlendirir; tip daraltma için

  return (
    <div className="min-h-dvh">
      <a
        href="#icerik"
        className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-10 focus:rounded-md focus:bg-sheet focus:px-4 focus:py-2"
      >
        İçeriğe geç
      </a>
      {/* Üst çubuk sayfa bandıyla aynı koyu mavide: ikisi tek bir başlık alanı gibi okunur */}
      <header className="bg-ink text-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-8 gap-y-3 px-5 py-3.5 sm:px-8">
          <Logo />
          <nav aria-label="Ana menü" className="flex flex-wrap gap-1">
            {NAV_ITEMS[session.user.role].map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `rounded-full px-3.5 py-1.5 text-sm font-semibold transition-colors ${isActive ? 'bg-white text-brand-deep' : 'text-white/75 hover:bg-white/10 hover:text-white'}`
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-5 text-sm">
            <LiveIndicator status={status} />
            <span className="hidden items-center gap-2 text-white/85 sm:inline-flex">
              <span
                aria-hidden
                className="grid size-7 place-items-center rounded-full bg-gradient-to-br from-sky to-brand text-xs font-bold text-white"
              >
                {initials(session.user.fullName)}
              </span>
              {session.user.fullName}
            </span>
            <button
              type="button"
              onClick={() => signOut('manual')}
              className="font-semibold text-white underline-offset-4 hover:underline"
            >
              Çıkış yap
            </button>
          </div>
        </div>
      </header>
      <main id="icerik" className="mx-auto max-w-6xl px-5 py-10 sm:px-8">
        <Outlet />
      </main>
    </div>
  )
}

/**
 * Oturumdaki kullanıcı bilgisi girişte kaydedilir; başka bir istemcide (mobil uygulama, başka tarayıcı) profil CV'si
 * yüklenir veya rıza değişirse bu kopya eskir ve ekran yanlış şey gösterir ("önce CV'ni yükle"). Uygulama açılınca
 * güncel profil bir kez okunur ve farklıysa oturuma yazılır.
 */
function useFreshUser() {
  const { session, updateUser } = useAuth()
  useQuery({
    queryKey: queryKeys.me,
    // Karşılaştırma okuma anında, oturumun depodaki güncel kopyasıyla yapılır: yalnızca yeni okunan profil uygulanır,
    // sonradan yapılan yerel bir değişikliği (ör. rıza güncellendi) eski bir okuma geri almaz
    queryFn: async () => {
      const fresh = await fetchMe()
      const current = readSession()?.user
      if (current && fresh.id === current.id && !sameUser(fresh, current)) updateUser(fresh)
      return fresh
    },
    enabled: session !== null,
    staleTime: 60_000,
    // Arka planda tazeleme: başarısız olursa eldeki kopya yeter, tekrar denemelerle ekran bekletilmez
    retry: false,
  })
}

/** Ad soyadın baş harfleri (avatar yerine). */
function initials(fullName: string): string {
  return fullName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]!.toLocaleUpperCase('tr'))
    .join('')
}

function sameUser(a: User, b: User): boolean {
  return (Object.keys(a) as (keyof User)[]).every((key) => a[key] === b[key])
}

/** Ekran okuyucuya okunan metin. Bağlanıyor/yeniden bağlanıyor tek metindir: her yeniden deneme duyurulmaz. */
const STATUS_TEXT: Record<SseStatus, string> = {
  open: 'Canlı bildirimler açık',
  connecting: 'Canlı bildirimlere bağlanılıyor',
  reconnecting: 'Canlı bildirimlere bağlanılıyor',
  closed: 'Canlı bildirimler kapalı',
}

const SHORT_TEXT: Record<SseStatus, string> = {
  open: 'Canlı',
  connecting: 'Bağlanıyor',
  reconnecting: 'Bağlanıyor',
  closed: 'Kapalı',
}

/** Analiz sonuçlarının anında gelip gelmeyeceğini gösterir; koptuğunda kullanıcı sayfayı yenilemesi gerektiğini anlar. */
function LiveIndicator({ status }: { status: SseStatus }) {
  const color = status === 'open' ? 'bg-emerald-400' : status === 'closed' ? 'bg-white/40' : 'bg-sky'
  return (
    <span className="flex items-center gap-2 text-white/75" title={STATUS_TEXT[status]}>
      <span aria-hidden className="relative flex size-2">
        {status === 'open' && (
          <span className={`absolute inset-0 rounded-full ${color} opacity-60 motion-safe:animate-ping`} />
        )}
        <span className={`relative size-2 rounded-full ${color}`} />
      </span>
      {/* Görünen kısa metin ekran okuyucudan gizlenir; tam metin aşağıda yalnızca bir kez okunur */}
      <span aria-hidden className="hidden sm:inline">
        {SHORT_TEXT[status]}
      </span>
      <span role="status" className="sr-only">
        {STATUS_TEXT[status]}
      </span>
    </span>
  )
}
