import { describe, expect, it } from 'vitest'
import { testAuthResponse, testUser } from '../test/renderApp'
import { readSession, saveSession, SESSION_STORAGE_KEY, updateSessionUser } from './session'

describe('oturum deposu', () => {
  it('kaydedilen oturumu okur ve kullanıcıyı token değişmeden günceller', () => {
    saveSession(testAuthResponse())
    updateSessionUser(testUser({ talentPoolConsent: true }))

    const session = readSession()
    expect(session?.token).toBe('test-token')
    expect(session?.user.talentPoolConsent).toBe(true)
  })

  it('süresi geçmiş oturum okunmaz ve depodan silinir', () => {
    saveSession(testAuthResponse(testUser(), -1000))

    expect(readSession()).toBeNull()
    expect(localStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
  })

  it('bozuk kayıt hata fırlatmaz, silinir', () => {
    localStorage.setItem(SESSION_STORAGE_KEY, '{bozuk')

    expect(readSession()).toBeNull()
    expect(localStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
  })
})
