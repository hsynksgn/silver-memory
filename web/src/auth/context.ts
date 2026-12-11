import { createContext, useContext } from 'react'
import type { Session } from '../api/session'
import type { AuthResponse, User } from '../api/types'

/** Oturumun neden kapandığı; giriş ekranı kullanıcıya buna göre açıklama gösterir. */
/** `deleted`: kullanıcı hesabını sildi (giriş ekranında bilgi verilir). */
export type LogoutReason = 'expired' | 'manual' | 'deleted' | null

export interface AuthContextValue {
  session: Session | null
  /** Son oturum kapanışının nedeni (giriş yapılınca sıfırlanır). */
  logoutReason: LogoutReason
  /** Giriş/kayıt yanıtını saklayıp oturumu açar. */
  signIn: (response: AuthResponse) => void
  signOut: (reason?: Exclude<LogoutReason, null>) => void
  /** Profil bilgisi değişince (CV yükleme, rıza güncelleme) hem depoyu hem ekranı günceller. */
  updateUser: (user: User) => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

/** Oturum bilgisine erişim. AuthProvider dışında kullanılırsa geliştiriciyi uyarır. */
export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth yalnızca AuthProvider içinde kullanılabilir')
  return value
}
