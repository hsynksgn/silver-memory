import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { onUnauthorized } from '../api/client'
import {
  clearSession,
  readSession,
  saveSession,
  SESSION_STORAGE_KEY,
  updateSessionUser,
  type Session,
} from '../api/session'
import type { AuthResponse, User } from '../api/types'
import { AuthContext, type AuthContextValue, type LogoutReason } from './context'

/** setTimeout'un kabul ettiği en büyük gecikme (~24,8 gün); daha uzun süreler taşar ve hemen tetiklenirdi. */
const MAX_TIMEOUT_MS = 2_147_483_647

/**
 * Oturum durumunu yönetir:
 * <ul>
 *   <li>JWT süresi dolduğu an otomatik çıkış (spesifikasyon Bölüm 9),</li>
 *   <li>herhangi bir istek 401 alınca çıkış (token iptal edildi / hesap silindi),</li>
 *   <li>başka sekmede giriş/çıkış yapılınca bu sekmenin eşitlenmesi.</li>
 * </ul>
 * Çıkışta ve kullanıcı değiştiğinde sorgu önbelleği temizlenir: bir sonraki kullanıcı öncekinin verisini görmez.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [session, setSession] = useState<Session | null>(() => readSession())
  const [logoutReason, setLogoutReason] = useState<LogoutReason>(null)
  // Açık oturumun kullanıcı kimliği. Ref, render beklemeden günceldir: aynı anda gelen birden çok 401'de çıkış
  // nedeni ilk çağrıda belirlenir; başka sekmeden gelen değişiklikte kullanıcının değişip değişmediği anlaşılır.
  const userIdRef = useRef<number | null>(session?.user.id ?? null)

  const signOut = useCallback(
    (reason: Exclude<LogoutReason, null> = 'manual') => {
      clearSession()
      if (userIdRef.current !== null) setLogoutReason(reason)
      userIdRef.current = null
      setSession(null)
      queryClient.clear()
    },
    [queryClient],
  )

  const signIn = useCallback(
    (response: AuthResponse) => {
      // Normalde çıkışta temizlenmiştir; yine de farklı kullanıcıya geçişte eski veri kalmasın
      if (userIdRef.current !== response.user.id) queryClient.clear()
      userIdRef.current = response.user.id
      setSession(saveSession(response))
      setLogoutReason(null)
    },
    [queryClient],
  )

  const updateUser = useCallback((user: User) => {
    updateSessionUser(user)
    setSession((current) => (current ? { ...current, user } : current))
  }, [])

  // Süre dolunca çıkış. Bilgisayar uykudayken zamanlayıcı gecikebilir; bu arada gönderilen istek 401 alır
  // (token artık eklenmez) ve aşağıdaki dinleyici aynı işi yapar.
  useEffect(() => {
    if (!session) return
    const remaining = Date.parse(session.expiresAt) - Date.now()
    const timer = setTimeout(() => signOut('expired'), Math.min(Math.max(remaining, 0), MAX_TIMEOUT_MS))
    return () => clearTimeout(timer)
  }, [session, signOut])

  useEffect(() => onUnauthorized(() => signOut('expired')), [signOut])

  // Başka sekmedeki değişiklik: localStorage'ın 'storage' olayı yalnızca DİĞER sekmelerde tetiklenir.
  useEffect(() => {
    const handler = (event: StorageEvent) => {
      if (event.key !== SESSION_STORAGE_KEY && event.key !== null) return
      const next = readSession()
      const nextUserId = next?.user.id ?? null
      // Çıkış yapıldıysa veya başka bir kullanıcı giriş yaptıysa önceki kullanıcının verisi atılır
      if (nextUserId === null || nextUserId !== userIdRef.current) queryClient.clear()
      userIdRef.current = nextUserId
      setSession(next)
    }
    window.addEventListener('storage', handler)
    return () => window.removeEventListener('storage', handler)
  }, [queryClient])

  const value = useMemo<AuthContextValue>(
    () => ({ session, logoutReason, signIn, signOut, updateUser }),
    [session, logoutReason, signIn, signOut, updateUser],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
