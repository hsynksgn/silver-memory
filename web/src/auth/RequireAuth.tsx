import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import type { UserRole } from '../api/types'
import { useAuth } from './context'
import { homePathFor } from './paths'

/**
 * Korumalı sayfa: oturum yoksa girişe yönlendirir ve dönülecek adresi saklar.
 * Rol uymuyorsa kendi ana sayfasına gönderir (ör. aday İK sayfasını açmaya çalıştı); asıl yetki kontrolü
 * backend'dedir, bu yalnızca kullanıcıyı anlamsız bir sayfada bırakmamak içindir.
 */
export function RequireAuth({ role, children }: { role?: UserRole; children: ReactNode }) {
  const { session } = useAuth()
  const location = useLocation()

  if (!session) {
    return <Navigate to="/giris" replace state={{ from: location.pathname + location.search }} />
  }
  if (role && session.user.role !== role) {
    return <Navigate to={homePathFor(session.user.role)} replace />
  }
  return <>{children}</>
}
