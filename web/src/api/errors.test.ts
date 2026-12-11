import { AxiosError, AxiosHeaders } from 'axios'
import { describe, expect, it } from 'vitest'
import {
  getApiError,
  getErrorMessage,
  getFieldErrors,
  getFormError,
  NETWORK_ERROR_MESSAGE,
  SERVER_UNAVAILABLE_MESSAGE,
} from './errors'

function axiosError(status: number, data: unknown): AxiosError {
  const config = { headers: new AxiosHeaders() }
  return new AxiosError('hata', 'ERR_BAD_RESPONSE', config, null, {
    status,
    statusText: '',
    data,
    headers: {},
    config,
  })
}

describe('hata ayrıştırma', () => {
  it('backend ErrorResponse mesajını ve alan hatalarını döner (aynı alanda ilk hata)', () => {
    const error = axiosError(400, {
      code: 'VALIDATION_FAILED',
      message: 'İstekteki bazı alanlar geçersiz.',
      fieldErrors: [
        { field: 'email', message: 'Geçerli bir e-posta adresi girin' },
        { field: 'email', message: 'İkinci mesaj' },
        { field: 'password', message: 'Şifre boş olamaz' },
      ],
    })

    expect(getErrorMessage(error)).toBe('İstekteki bazı alanlar geçersiz.')
    expect(getFieldErrors(error)).toEqual({
      email: 'Geçerli bir e-posta adresi girin',
      password: 'Şifre boş olamaz',
    })
  })

  it('gövdesi standart olmayan 5xx (proxy backend\'e ulaşamadı) "sunucuya ulaşılamıyor" olarak gösterilir', () => {
    const error = axiosError(502, '<html>Bad Gateway</html>')

    expect(getApiError(error)).toBeNull()
    expect(getErrorMessage(error)).toBe(SERVER_UNAVAILABLE_MESSAGE)
    expect(getFieldErrors(error)).toEqual({})
  })

  it('gövdesi standart olmayan 4xx genel mesaja düşer', () => {
    expect(getErrorMessage(axiosError(404, ''))).toBe('Beklenmeyen bir hata oluştu. Lütfen tekrar deneyin.')
  })

  it('yanıt hiç gelmediyse ağ hatası mesajı gösterilir', () => {
    expect(getErrorMessage(new AxiosError('Network Error', 'ERR_NETWORK'))).toBe(NETWORK_ERROR_MESSAGE)
  })

  it('genel form mesajı: hata formdaki bir alana bağlıysa gösterilmez, değilse gösterilir', () => {
    const onField = axiosError(400, {
      code: 'VALIDATION_FAILED',
      message: 'Genel',
      fieldErrors: [{ field: 'email', message: 'x' }],
    })
    const offField = axiosError(400, {
      code: 'VALIDATION_FAILED',
      message: 'Genel',
      fieldErrors: [{ field: 'role', message: 'x' }],
    })

    expect(getFormError(onField, ['email', 'password'])).toBeNull()
    expect(getFormError(offField, ['email', 'password'])).toBe('Genel')
    expect(getFormError(null, ['email'])).toBeNull()
    const listItem = axiosError(400, {
      code: 'VALIDATION_FAILED',
      message: 'Genel',
      fieldErrors: [{ field: 'requiredSkills[1]', message: 'x' }],
    })
    expect(getFormError(listItem, ['requiredSkills'])).toBeNull()
  })
})
