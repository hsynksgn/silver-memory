import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it, vi } from 'vitest'
import { testAuthResponse } from '../test/renderApp'
import { api, onUnauthorized } from './client'
import { saveSession } from './session'

/** Gerçek ağ yerine verilen durum koduyla yanıt veren adaptör; gönderilen header'ları yakalar. */
function respondWith(status: number, seen: { authorization?: unknown } = {}) {
  return async (config: InternalAxiosRequestConfig) => {
    seen.authorization = config.headers.Authorization
    const response = { status, statusText: '', data: {}, headers: {}, config }
    if (status >= 400) throw new AxiosError('hata', 'ERR_BAD_REQUEST', config, null, response)
    return response
  }
}

describe('API istemcisi', () => {
  it('oturum varsa Bearer token ekler, yoksa eklemez', async () => {
    const withoutSession: { authorization?: unknown } = {}
    await api.get('/x', { adapter: respondWith(200, withoutSession) })
    expect(withoutSession.authorization).toBeUndefined()

    saveSession(testAuthResponse())
    const withSession: { authorization?: unknown } = {}
    await api.get('/x', { adapter: respondWith(200, withSession) })
    expect(withSession.authorization).toBe('Bearer test-token')
  })

  it('kimlik uçları dışındaki 401 oturumu düşürür; giriş ucundaki 401 (hatalı şifre) düşürmez', async () => {
    const listener = vi.fn()
    const unsubscribe = onUnauthorized(listener)

    await expect(api.post('/auth/login', {}, { adapter: respondWith(401) })).rejects.toThrow()
    expect(listener).not.toHaveBeenCalled()

    // Token gönderilmemiş olsa da (süresi yerel saate göre dolmuş oturum) korumalı uçtaki 401 oturumu kapatır
    await expect(api.get('/applications/my', { adapter: respondWith(401) })).rejects.toThrow()
    expect(listener).toHaveBeenCalledTimes(1)

    saveSession(testAuthResponse())
    await expect(api.get('/users/me', { adapter: respondWith(401) })).rejects.toThrow()
    expect(listener).toHaveBeenCalledTimes(2)

    // 403 oturumu düşürmez (yetki yok ama oturum geçerli)
    await expect(api.get('/x', { adapter: respondWith(403) })).rejects.toThrow()
    expect(listener).toHaveBeenCalledTimes(2)
    unsubscribe()
  })
})
