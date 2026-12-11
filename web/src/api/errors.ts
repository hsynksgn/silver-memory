import { isAxiosError } from 'axios'
import type { ApiErrorBody } from './types'

/** Ağ hatası veya beklenmeyen biçimde gelen yanıtlar için gösterilecek mesaj. */
export const NETWORK_ERROR_MESSAGE =
  'Sunucuya ulaşılamadı. İnternet bağlantınızı kontrol edip tekrar deneyin.'
/** Proxy (Vite/Nginx) backend'e ulaşamadığında: gövdesi standart biçimde olmayan 5xx. */
export const SERVER_UNAVAILABLE_MESSAGE = 'Sunucuya şu an ulaşılamıyor. Biraz sonra tekrar deneyin.'
const UNKNOWN_ERROR_MESSAGE = 'Beklenmeyen bir hata oluştu. Lütfen tekrar deneyin.'

/**
 * Hatanın gövdesi backend'in standart ErrorResponse biçimindeyse onu döner.
 * Proxy'den gelen HTML hata sayfaları gibi başka gövdeler için null döner.
 */
export function getApiError(error: unknown): ApiErrorBody | null {
  if (!isAxiosError(error)) return null
  const data = error.response?.data as Partial<ApiErrorBody> | undefined
  if (data && typeof data === 'object' && typeof data.code === 'string' && typeof data.message === 'string') {
    return { fieldErrors: [], ...data } as ApiErrorBody
  }
  return null
}

/** Kullanıcıya gösterilecek Türkçe hata mesajı: backend mesajı varsa o, yoksa duruma göre genel mesaj. */
export function getErrorMessage(error: unknown): string {
  const apiError = getApiError(error)
  if (apiError) return apiError.message
  if (isAxiosError(error) && !error.response) return NETWORK_ERROR_MESSAGE
  // Backend'in kendi 500'leri her zaman standart gövdeyle gelir; gövdesiz 5xx'i proxy üretmiştir (backend kapalı)
  if (isAxiosError(error) && (error.response?.status ?? 0) >= 500) return SERVER_UNAVAILABLE_MESSAGE
  return UNKNOWN_ERROR_MESSAGE
}

/**
 * Validation hatalarını alan adına göre eşler; formlar alanın altında gösterir.
 * Aynı alan için birden çok hata varsa ilki alınır (kullanıcıya tek, net bir yönlendirme).
 */
export function getFieldErrors(error: unknown): Record<string, string> {
  const result: Record<string, string> = {}
  for (const fieldError of getApiError(error)?.fieldErrors ?? []) {
    result[fieldError.field] ??= fieldError.message
  }
  return result
}

/**
 * Formun üstünde gösterilecek genel hata mesajı. Hata formdaki bir alana bağlıysa (o alanın altında gösterilir)
 * null döner; formda karşılığı olmayan alan hataları ve alansız hatalar (şifre hatalı, 409, 429) için mesaj döner.
 * Böylece kullanıcı hiçbir durumda mesajsız kalmaz.
 */
export function getFormError(error: unknown, formFields: readonly string[]): string | null {
  if (!error) return null
  // Liste elemanı hatası ("requiredSkills[1]") listenin alanında gösterilir
  const shownOnField = Object.keys(getFieldErrors(error)).some((field) =>
    formFields.includes(field.replace(/\[\d+]$/, '')),
  )
  return shownOnField ? null : getErrorMessage(error)
}
