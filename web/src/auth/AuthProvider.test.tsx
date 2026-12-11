import { QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { readSession, saveSession } from '../api/session'
import { createQueryClient } from '../queryClient'
import { testAuthResponse, testUser } from '../test/renderApp'
import { AuthProvider } from './AuthProvider'
import { useAuth, type AuthContextValue } from './context'

describe('AuthProvider.updateUser', () => {
  it('profil değişikliği hem depoya hem ekrana yansır, token değişmez', async () => {
    saveSession(testAuthResponse())
    let auth: AuthContextValue | null = null
    function Probe() {
      auth = useAuth()
      return <p>{auth.session?.user.hasProfileCv ? 'CV yüklü' : 'CV yok'}</p>
    }
    render(
      <QueryClientProvider client={createQueryClient()}>
        <AuthProvider>
          <Probe />
        </AuthProvider>
      </QueryClientProvider>,
    )
    expect(screen.getByText('CV yok')).toBeInTheDocument()

    await act(async () => auth!.updateUser(testUser({ hasProfileCv: true })))

    expect(screen.getByText('CV yüklü')).toBeInTheDocument()
    expect(readSession()?.user.hasProfileCv).toBe(true)
    expect(readSession()?.token).toBe('test-token')
  })
})
