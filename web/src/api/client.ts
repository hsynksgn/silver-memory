import axios from 'axios'
import { readSession } from './session'

/**
 * Tüm REST çağrılarının kullandığı Axios örneği.
 * <p>
 * Taban adres göreli `/api`: geliştirmede Vite, üretimde Nginx bunu backend'e yönlendirir (tek origin, CORS yok).
 */
export const api = axios.create({ baseURL: '/api', timeout: 30_000 })

/**
 * Yapay zekâ çağrısı bekleyen istekler (CV kontrolü, mülakat, profil CV'si, yetenek havuzu) için zaman aşımı.
 * Zincir: backend toplam süre sınırı `gemini.sync-deadline` (120 sn) < bu değer (150 sn) < Nginx (180 sn);
 * böylece Gemini yavaşladığında kullanıcı genel zaman aşımı yerine backend'in Türkçe hata mesajını görür.
 */
export const AI_TIMEOUT_MS = 150_000

/** Oturum düşürüldüğünde (401) AuthProvider'ı haberdar etmek için dinleyiciler. */
type UnauthorizedListener = () => void
const unauthorizedListeners = new Set<UnauthorizedListener>()

export function onUnauthorized(listener: UnauthorizedListener): () => void {
  unauthorizedListeners.add(listener)
  return () => unauthorizedListeners.delete(listener)
}

// Her isteğe geçerli token eklenir. Token her seferinde depodan okunur: başka sekmede çıkış yapılmışsa
// eski token gönderilmez.
api.interceptors.request.use((config) => {
  const session = readSession()
  if (session) config.headers.Authorization = `Bearer ${session.token}`
  return config
})

// Kimlik uçları dışındaki her 401 oturumun geçersiz olduğunu gösterir (süresi doldu, hesap silindi): oturum kapatılır.
// Token'ın gönderilip gönderilmediğine bakılmaz: süresi yerel saate göre dolmuş oturumda (ör. uyku sonrası)
// token hiç eklenmez, ama ekrandaki oturum yine kapatılmalıdır.
// Giriş/kayıt uçlarındaki 401 "şifre hatalı" anlamına gelir, oturumla ilgisi yoktur; formda gösterilir.
api.interceptors.response.use(undefined, (error) => {
  const url: string = error?.config?.url ?? ''
  if (error?.response?.status === 401 && !url.startsWith('/auth/')) {
    unauthorizedListeners.forEach((listener) => listener())
  }
  return Promise.reject(error)
})
