import { isAxiosError } from 'axios'

/**
 * `responseType: 'blob'` isteklerinde hata gövdesi de Blob gelir; backend'in JSON hata mesajı okunamaz ve kullanıcı
 * genel "beklenmeyen hata" mesajını görürdü. Gövde JSON'a çevrilip hataya geri yazılır.
 */
export async function readBlobError(error: unknown): Promise<never> {
  const data: unknown = isAxiosError(error) ? error.response?.data : undefined
  if (isAxiosError(error) && error.response && data instanceof Blob) {
    try {
      error.response.data = JSON.parse(await data.text())
    } catch {
      // JSON değilse (ör. vekil sunucunun HTML sayfası) genel mesaj gösterilir
    }
  }
  throw error
}
