import { describe, expect, it } from 'vitest'
import type { RegisterRequest } from '../api/types'
import { hasErrors, validateLogin, validateRegister } from './validation'

const valid: RegisterRequest = {
  fullName: 'Ayşe Yılmaz',
  email: 'ayse@example.com',
  password: 'Şifre1234',
  role: 'CANDIDATE',
  kvkkConsent: true,
  talentPoolConsent: false,
}

describe('form kontrolleri (backend kurallarıyla aynı)', () => {
  it('geçerli kayıt hata vermez; Türkçe harfli şifre kabul edilir', () => {
    expect(hasErrors(validateRegister(valid))).toBe(false)
    expect(validateRegister({ ...valid, password: 'ğüşiöç12' })).toEqual({})
  })

  it.each([
    ['kısa şifre', { password: 'abc123' }, 'password', 'Şifre 8-72 karakter arasında olmalıdır'],
    [
      'rakamsız şifre',
      { password: 'sadeceharf' },
      'password',
      'Şifre en az bir harf ve bir rakam içermelidir',
    ],
    ['harfsiz şifre', { password: '12345678' }, 'password', 'Şifre en az bir harf ve bir rakam içermelidir'],
    [
      '73 karakter şifre',
      { password: 'a1'.padEnd(73, 'x') },
      'password',
      'Şifre 8-72 karakter arasında olmalıdır',
    ],
    ['geçersiz e-posta', { email: 'ayse@' }, 'email', 'Geçerli bir e-posta adresi girin'],
    ['boş ad', { fullName: '   ' }, 'fullName', 'Ad soyad boş olamaz'],
    [
      'KVKK onayı yok',
      { kvkkConsent: false },
      'kvkkConsent',
      'Kayıt olmak için aydınlatma metnini onaylamalısınız',
    ],
  ])('%s reddedilir', (_name, change, field, message) => {
    expect(validateRegister({ ...valid, ...change })[field]).toBe(message)
  })

  it('girişte biçim kuralı yoktur, yalnızca boşluk ve e-posta kontrolü', () => {
    expect(validateLogin({ email: 'ayse@example.com', password: 'x' })).toEqual({})
    expect(validateLogin({ email: '', password: '' })).toEqual({
      email: 'E-posta boş olamaz',
      password: 'Şifre boş olamaz',
    })
  })
})
