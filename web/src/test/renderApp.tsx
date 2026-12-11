import { QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import type { AuthResponse, User } from '../api/types'
import { saveSession } from '../api/session'
import { AuthProvider } from '../auth/AuthProvider'
import { createQueryClient } from '../queryClient'
import { routes } from '../routes'

/** Testlerde kullanılan örnek kullanıcı. */
export function testUser(overrides: Partial<User> = {}): User {
  return {
    id: 1,
    fullName: 'Ayşe Yılmaz',
    email: 'ayse@example.com',
    role: 'CANDIDATE',
    title: null,
    hasProfileCv: false,
    talentPoolConsent: false,
    createdAt: '2026-12-01T10:00:00Z',
    ...overrides,
  }
}

export function testAuthResponse(user: User = testUser(), expiresInMs = 60 * 60 * 1000): AuthResponse {
  return {
    token: 'test-token',
    tokenType: 'Bearer',
    expiresAt: new Date(Date.now() + expiresInMs).toISOString(),
    user,
  }
}

/**
 * Uygulamayı gerçek rota listesi, oturum sağlayıcısı ve sorgu istemcisiyle verilen adreste açar.
 * `user` verilirse önce oturum depoya yazılır (sayfa yenilenmiş gibi).
 */
export function renderApp(path: string, options: { user?: User; expiresInMs?: number } = {}) {
  if (options.user) saveSession(testAuthResponse(options.user, options.expiresInMs))
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  const queryClient = createQueryClient()
  const result = render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </QueryClientProvider>,
  )
  return { ...result, router, queryClient }
}
