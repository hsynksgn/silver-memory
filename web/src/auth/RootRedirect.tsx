import { Navigate } from 'react-router'
import { useAuth } from './context'
import { homePathFor } from './paths'

/** Kök adres: oturum varsa rolün ana sayfasına, yoksa girişe. */
export function RootRedirect() {
  const { session } = useAuth()
  return <Navigate to={session ? homePathFor(session.user.role) : '/giris'} replace />
}
