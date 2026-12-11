import type { AuthResponse, User } from './types'

/**
 * Oturumun tarayıcıda saklanması.
 * <p>
 * localStorage seçildi: sayfa yenilenince ve yeni sekmede oturum sürer. Süresi geçmiş oturum okunurken atılır,
 * böylece eski token ile istek gönderilip gereksiz 401 alınmaz.
 */
const STORAGE_KEY = 'ai-hire.session'

export interface Session {
  token: string
  expiresAt: string
  user: User
}

/** Saklanan oturumu döner; yoksa, bozuksa veya süresi geçmişse null (ve bozuk/eski kayıt silinir). */
export function readSession(now: number = Date.now()): Session | null {
  const raw = localStorage.getItem(STORAGE_KEY)
  if (!raw) return null
  try {
    const session = JSON.parse(raw) as Session
    if (!session.token || !session.user || !(Date.parse(session.expiresAt) > now)) {
      clearSession()
      return null
    }
    return session
  } catch {
    clearSession()
    return null
  }
}

export function saveSession(response: AuthResponse): Session {
  const session: Session = { token: response.token, expiresAt: response.expiresAt, user: response.user }
  localStorage.setItem(STORAGE_KEY, JSON.stringify(session))
  return session
}

/** Profil bilgisi değiştiğinde (ör. rıza güncellemesi) token'a dokunmadan kullanıcıyı günceller. */
export function updateSessionUser(user: User): void {
  const session = readSession()
  if (session) localStorage.setItem(STORAGE_KEY, JSON.stringify({ ...session, user }))
}

export function clearSession(): void {
  localStorage.removeItem(STORAGE_KEY)
}

export const SESSION_STORAGE_KEY = STORAGE_KEY
