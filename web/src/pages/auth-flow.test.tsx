import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosHeaders } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as authApi from '../api/auth'
import * as recruiterApi from '../api/recruiter'
import { api } from '../api/client'
import { readSession, saveSession, SESSION_STORAGE_KEY } from '../api/session'
import { renderApp, testAuthResponse, testUser } from '../test/renderApp'

vi.mock('../api/auth')
vi.mock('../api/recruiter')

/** Backend'in standart hata yanıtını taşıyan Axios hatası. */
function apiError(
  status: number,
  code: string,
  message: string,
  fieldErrors: { field: string; message: string }[] = [],
) {
  const config = { headers: new AxiosHeaders() }
  return new AxiosError(message, 'ERR_BAD_REQUEST', config, null, {
    status,
    statusText: '',
    headers: {},
    config,
    data: { status, code, message, fieldErrors, path: '/api/auth', timestamp: '', error: '' },
  })
}

beforeEach(() => {
  // Oturum açık düzen SSE bileti ister; testlerde bağlantı hiç kurulmasın diye istek askıda kalır
  vi.mocked(authApi.fetchSseTicket).mockReturnValue(new Promise(() => {}))
  // İK ana sayfası "İlanlarım": boş liste
  vi.mocked(recruiterApi.fetchMyJobs).mockResolvedValue({
    content: [],
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
    last: true,
  })
})

describe('yönlendirme', () => {
  it('oturum yoksa korumalı sayfa girişe gönderir; girişten sonra açılmak istenen sayfaya dönülür', async () => {
    const user = userEvent.setup()
    vi.mocked(authApi.login).mockResolvedValue(testAuthResponse())
    const { router } = renderApp('/aday')

    expect(await screen.findByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('E-posta'), ' ayse@example.com ')
    await user.type(screen.getByLabelText('Şifre'), 'Sifre1234')
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(await screen.findByRole('heading', { name: 'Sana özel ilanlar' })).toBeInTheDocument()
    expect(screen.getByText('Ayşe Yılmaz')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/aday')
    expect(authApi.login).toHaveBeenCalledWith({ email: 'ayse@example.com', password: 'Sifre1234' })
    expect(readSession()?.token).toBe('test-token')
  })

  it('aday İK sayfasını açarsa kendi ana sayfasına yönlendirilir', async () => {
    const { router } = renderApp('/ik', { user: testUser() })

    await screen.findByRole('heading', { name: 'Sana özel ilanlar' })
    expect(router.state.location.pathname).toBe('/aday')
  })

  it('İK uzmanı kök adreste kendi paneline gider', async () => {
    const { router } = renderApp('/', { user: testUser({ role: 'RECRUITER', fullName: 'Mert Kaya' }) })

    await screen.findByRole('heading', { name: 'İlanlarım' })
    expect(router.state.location.pathname).toBe('/ik')
  })
})

describe('giriş', () => {
  it('hatalı şifrede backend mesajı gösterilir ve oturum açılmaz', async () => {
    const user = userEvent.setup()
    vi.mocked(authApi.login).mockRejectedValue(
      apiError(401, 'INVALID_CREDENTIALS', 'E-posta veya şifre hatalı.'),
    )
    renderApp('/giris')

    await user.type(screen.getByLabelText('E-posta'), 'ayse@example.com')
    await user.type(screen.getByLabelText('Şifre'), 'yanlis')
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('E-posta veya şifre hatalı.')
    expect(readSession()).toBeNull()
  })

  it('boş form gönderilmez, alan hataları gösterilir', async () => {
    const user = userEvent.setup()
    renderApp('/giris')

    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(screen.getByLabelText('E-posta')).toHaveAccessibleDescription('E-posta boş olamaz')
    expect(screen.getByLabelText('Şifre')).toHaveAttribute('aria-invalid', 'true')
    expect(authApi.login).not.toHaveBeenCalled()
  })
})

describe('kayıt', () => {
  it('KVKK onayı olmadan gönderilmez; yetenek havuzu kutusu yalnızca adaylara gösterilir', async () => {
    const user = userEvent.setup()
    renderApp('/kayit')

    expect(screen.getByLabelText(/Yetenek havuzuna katılmak/)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Ad soyad'), 'Ayşe Yılmaz')
    await user.type(screen.getByLabelText('E-posta'), 'ayse@example.com')
    await user.type(screen.getByLabelText('Şifre'), 'Sifre1234')
    await user.click(screen.getByRole('button', { name: 'Hesap oluştur' }))

    expect(screen.getByText('Kayıt olmak için aydınlatma metnini onaylamalısınız')).toBeInTheDocument()
    expect(authApi.register).not.toHaveBeenCalled()

    await user.click(screen.getByRole('radio', { name: /İşe alım yapıyorum/ }))
    expect(screen.queryByLabelText(/Yetenek havuzuna katılmak/)).not.toBeInTheDocument()
  })

  it('İK kaydında yetenek havuzu rızası gönderilmez (önce aday iken işaretlenmiş olsa da) ve İK paneline gidilir', async () => {
    const user = userEvent.setup()
    vi.mocked(authApi.register).mockResolvedValue(
      testAuthResponse(testUser({ role: 'RECRUITER', fullName: 'Mert Kaya' })),
    )
    const { router } = renderApp('/kayit')

    await user.click(screen.getByLabelText(/Yetenek havuzuna katılmak/))
    await user.click(screen.getByRole('radio', { name: /İşe alım yapıyorum/ }))
    await user.type(screen.getByLabelText('Ad soyad'), '  Mert Kaya ')
    await user.type(screen.getByLabelText('E-posta'), 'mert@example.com')
    await user.type(screen.getByLabelText('Şifre'), 'Sifre1234')
    await user.click(screen.getByLabelText(/Aydınlatma metnini okudum/))
    await user.click(screen.getByRole('button', { name: 'Hesap oluştur' }))

    await screen.findByRole('heading', { name: 'İlanlarım' })
    expect(router.state.location.pathname).toBe('/ik')
    expect(authApi.register).toHaveBeenCalledWith({
      fullName: 'Mert Kaya',
      email: 'mert@example.com',
      password: 'Sifre1234',
      role: 'RECRUITER',
      title: undefined,
      kvkkConsent: true,
      talentPoolConsent: false,
    })
  })

  it('backend alan hatası ilgili alanın altında gösterilir, üstte genel mesaj tekrarlanmaz', async () => {
    const user = userEvent.setup()
    vi.mocked(authApi.register).mockRejectedValue(
      apiError(400, 'VALIDATION_FAILED', 'İstekteki bazı alanlar geçersiz.', [
        { field: 'email', message: 'E-posta en fazla 150 karakter olabilir' },
      ]),
    )
    renderApp('/kayit')

    await user.type(screen.getByLabelText('Ad soyad'), 'Ayşe Yılmaz')
    await user.type(screen.getByLabelText('E-posta'), 'ayse@example.com')
    await user.type(screen.getByLabelText('Şifre'), 'Sifre1234')
    await user.click(screen.getByLabelText(/Aydınlatma metnini okudum/))
    await user.click(screen.getByRole('button', { name: 'Hesap oluştur' }))

    await waitFor(() =>
      expect(screen.getByLabelText('E-posta')).toHaveAccessibleDescription(
        'E-posta en fazla 150 karakter olabilir',
      ),
    )
    // Alan hatası varken üstte genel mesaj tekrarlanmaz
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('oturum süresi', () => {
  it('JWT süresi dolunca otomatik çıkış yapılır ve girişte açıklama gösterilir', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      const { router } = renderApp('/aday', { user: testUser(), expiresInMs: 5_000 })
      await screen.findByRole('heading', { name: 'Sana özel ilanlar' })

      await act(async () => {
        await vi.advanceTimersByTimeAsync(5_001)
      })

      expect(await screen.findByText(/Oturumunun süresi doldu/)).toBeInTheDocument()
      expect(router.state.location.pathname).toBe('/giris')
      expect(readSession()).toBeNull()
    } finally {
      vi.useRealTimers()
    }
  })

  it('çıkış yap düğmesi oturumu kapatır; süre doldu mesajı gösterilmez', async () => {
    const user = userEvent.setup()
    renderApp('/aday', { user: testUser() })

    await user.click(await screen.findByRole('button', { name: 'Çıkış yap' }))

    expect(await screen.findByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument()
    expect(screen.queryByText(/Oturumunun süresi doldu/)).not.toBeInTheDocument()
    expect(readSession()).toBeNull()
  })
})

describe('inceleme düzeltmeleri', () => {
  it('kayıtlı e-posta (409, alan hatası yok) formun üstünde gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(authApi.register).mockRejectedValue(
      apiError(409, 'DUPLICATE_RESOURCE', 'Bu e-posta adresiyle kayıtlı bir hesap zaten var.'),
    )
    renderApp('/kayit')

    await user.type(screen.getByLabelText('Ad soyad'), 'Ayşe Yılmaz')
    await user.type(screen.getByLabelText('E-posta'), 'ayse@example.com')
    await user.type(screen.getByLabelText('Şifre'), 'Sifre1234')
    await user.click(screen.getByLabelText(/Aydınlatma metnini okudum/))
    await user.click(screen.getByRole('button', { name: 'Hesap oluştur' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Bu e-posta adresiyle kayıtlı bir hesap zaten var.',
    )
  })

  it('formda karşılığı olmayan alan hatası kullanıcıyı mesajsız bırakmaz', async () => {
    const user = userEvent.setup()
    vi.mocked(authApi.login).mockRejectedValue(
      apiError(400, 'VALIDATION_FAILED', 'İstekteki bazı alanlar geçersiz.', [
        { field: 'deviceId', message: 'x' },
      ]),
    )
    renderApp('/giris')

    await user.type(screen.getByLabelText('E-posta'), 'ayse@example.com')
    await user.type(screen.getByLabelText('Şifre'), 'Sifre1234')
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('İstekteki bazı alanlar geçersiz.')
  })

  it('uyku sonrası: süre yerel saate göre dolmuş, zamanlayıcı çalışmamışken gelen 401 oturumu kapatır', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    try {
      const { router } = renderApp('/aday', { user: testUser(), expiresInMs: 60_000 })
      await screen.findByRole('heading', { name: 'Sana özel ilanlar' })
      vi.setSystemTime(Date.now() + 120_000)

      await api
        .get('/applications/my', {
          adapter: async (config) => {
            throw new AxiosError('x', 'ERR', config, null, {
              status: 401,
              statusText: '',
              data: {},
              headers: {},
              config,
            })
          },
        })
        .catch(() => {})

      expect(await screen.findByText(/Oturumunun süresi doldu/)).toBeInTheDocument()
      expect(router.state.location.pathname).toBe('/giris')
    } finally {
      vi.useRealTimers()
    }
  })

  it('başka sekmede farklı kullanıcı giriş yapınca önceki kullanıcının önbelleği silinir; aynı kullanıcıda korunur', async () => {
    const { queryClient } = renderApp('/aday', { user: testUser() })
    await screen.findByRole('heading', { name: 'Sana özel ilanlar' })
    queryClient.setQueryData(['applications'], ['Ayşe’nin başvurusu'])

    // Aynı kullanıcı (ör. diğer sekmede rıza güncellendi): önbellek kalır
    saveSession(testAuthResponse(testUser({ talentPoolConsent: true })))
    await act(async () => {
      window.dispatchEvent(new StorageEvent('storage', { key: SESSION_STORAGE_KEY }))
    })
    expect(queryClient.getQueryData(['applications'])).toEqual(['Ayşe’nin başvurusu'])

    saveSession(testAuthResponse(testUser({ id: 2, fullName: 'Can Demir' })))
    await act(async () => {
      window.dispatchEvent(new StorageEvent('storage', { key: SESSION_STORAGE_KEY }))
    })
    await screen.findByText('Can Demir')
    expect(queryClient.getQueryData(['applications'])).toBeUndefined()
  })
})
