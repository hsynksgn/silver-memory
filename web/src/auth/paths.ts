import type { UserRole } from '../api/types'

/** Rolün ana sayfası: girişten sonra ve yetkisiz bir role ait sayfa açılınca buraya gidilir. */
export function homePathFor(role: UserRole): string {
  return role === 'RECRUITER' ? '/ik' : '/aday'
}
