import type { LoginRequest, RegisterRequest } from '../api/types'

/**
 * İstemci tarafı form kontrolleri. Backend'deki Bean Validation kurallarıyla aynıdır (RegisterRequest,
 * LoginRequest); amaç kullanıcıya gönderim beklemeden yön göstermek. Asıl kontrol yine backend'dedir ve
 * oradan gelen alan hataları da aynı alanlarda gösterilir.
 */

export type FieldErrors = Partial<Record<string, string>>

// Backend ile aynı basit e-posta kontrolü: tam RFC doğrulaması yerine bariz hataları yakalar
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
// En az bir harf (Türkçe harfler dahil) ve bir rakam
const PASSWORD_PATTERN = /^(?=.*\p{L})(?=.*\d).+$/u

export const PASSWORD_HINT = 'En az 8 karakter; en az bir harf ve bir rakam.'

export function validateLogin(values: LoginRequest): FieldErrors {
  const errors: FieldErrors = {}
  if (!values.email.trim()) errors.email = 'E-posta boş olamaz'
  else if (!EMAIL_PATTERN.test(values.email.trim())) errors.email = 'Geçerli bir e-posta adresi girin'
  if (!values.password) errors.password = 'Şifre boş olamaz'
  return errors
}

export function validateRegister(values: RegisterRequest): FieldErrors {
  const errors: FieldErrors = {}
  const fullName = values.fullName.trim()
  if (!fullName) errors.fullName = 'Ad soyad boş olamaz'
  else if (fullName.length > 100) errors.fullName = 'Ad soyad en fazla 100 karakter olabilir'

  const email = values.email.trim()
  if (!email) errors.email = 'E-posta boş olamaz'
  else if (!EMAIL_PATTERN.test(email)) errors.email = 'Geçerli bir e-posta adresi girin'
  else if (email.length > 150) errors.email = 'E-posta en fazla 150 karakter olabilir'

  if (!values.password) errors.password = 'Şifre boş olamaz'
  else if (values.password.length < 8 || values.password.length > 72)
    errors.password = 'Şifre 8-72 karakter arasında olmalıdır'
  else if (!PASSWORD_PATTERN.test(values.password))
    errors.password = 'Şifre en az bir harf ve bir rakam içermelidir'

  if ((values.title ?? '').trim().length > 100) errors.title = 'Unvan en fazla 100 karakter olabilir'
  if (!values.kvkkConsent) errors.kvkkConsent = 'Kayıt olmak için aydınlatma metnini onaylamalısınız'
  return errors
}

export function hasErrors(errors: FieldErrors): boolean {
  return Object.values(errors).some(Boolean)
}
