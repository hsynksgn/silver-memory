import { fetchEventSource } from '@microsoft/fetch-event-source'
import type { SseEvent } from '../api/types'

/** Bağlantının ekranda gösterilen durumu. */
export type SseStatus = 'connecting' | 'open' | 'reconnecting' | 'closed'

export const SSE_EVENT_TYPES = [
  'APPLICATION_ANALYZED',
  'APPLICATION_FAILED',
  'BATCH_PROGRESS',
  'BATCH_COMPLETED',
] as const

/** Yeniden bağlanma bekleme süreleri (ms): art arda başarısızlıkta artar, en fazla 30 sn. */
export function backoffDelay(attempt: number): number {
  return Math.min(1_000 * 2 ** attempt, 30_000)
}

/** Bilet alınamadığında oturum geçersizse (401) yeniden denemek anlamsızdır; döngü durur. */
export class SseAuthError extends Error {}

/**
 * Bu süre boyunca sunucudan hiç bayt gelmezse bağlantı ölü sayılır. Backend 25 sn'de bir kalp atışı gönderir;
 * iki atış kaçırılınca bağlantı koparılır ve yeniden kurulur. Gerekli çünkü sunucu kapanınca, ağ değişince veya
 * bilgisayar uykudan uyanınca TCP bağlantısı çoğu zaman hata vermeden asılı kalır (Faz 5a incelemesinde
 * görüldü: backend durdurulduktan sonra istemci "Canlı" demeye devam ediyordu).
 */
export const DEFAULT_IDLE_TIMEOUT_MS = 60_000

/**
 * Açık kalma süresi bundan kısaysa bağlantı "kararlı" sayılmaz ve bekleme süresi sıfırlanmaz. Böylece sunucunun
 * bağlantıyı açar açmaz kapattığı durumlarda (ör. 6. sekme açılınca backend en eskisini kapatır; sekmeler birbirini
 * düşürür) saniyede bir yeniden bağlanma döngüsü oluşmaz, beklemeler büyür.
 */
export const STABLE_CONNECTION_MS = 10_000

export interface SseConnectionOptions {
  /** Her bağlantı denemesinde yeni bilet alır (biletler tek kullanımlıktır). */
  getTicket: () => Promise<string>
  onEvent: (event: SseEvent) => void
  /** Yalnızca bağlantı durdurulmamışken çağrılır; durdurulmuş bir döngünün geç gelen durumu yeni bağlantıyı ezmez. */
  onStatus: (status: SseStatus) => void
  /** Bilet alınırken oturumun düştüğü anlaşılırsa çağrılır. */
  onAuthError?: () => void
  idleTimeoutMs?: number
  /** Test için değiştirilebilir. */
  sleep?: (ms: number, signal: AbortSignal) => Promise<void>
  connect?: typeof fetchEventSource
  now?: () => number
}

export interface SseConnection {
  /** Bağlantıyı kalıcı olarak kapatır (bileşen kaldırılınca / çıkışta). */
  stop: () => void
  /** Döngü tamamen bittiğinde çözülür (testler için). */
  finished: Promise<void>
}

function defaultSleep(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    const timer = setTimeout(resolve, ms)
    signal.addEventListener('abort', () => {
      clearTimeout(timer)
      resolve()
    })
  })
}

/** Sunucu bağlantıyı kapattı veya ağ koptu: yeniden bağlanılacak. */
class RetryableClose extends Error {}

/**
 * Yanıt gövdesinden geçen her bayt parçasında `onActivity` çağıran fetch sarmalayıcısı.
 * Kütüphane yorum satırlarını (kalp atışı) uygulamaya iletmediği için canlılık gövde seviyesinde izlenir.
 */
export function withActivityTap(fetchFn: typeof fetch, onActivity: () => void): typeof fetch {
  return async (input, init) => {
    const response = await fetchFn(input, init)
    if (!response.body) return response
    const body = response.body.pipeThrough(
      new TransformStream<Uint8Array, Uint8Array>({
        transform(chunk, controller) {
          onActivity()
          controller.enqueue(chunk)
        },
      }),
    )
    return new Response(body, {
      status: response.status,
      statusText: response.statusText,
      headers: response.headers,
    })
  }
}

/**
 * SSE bağlantı döngüsü. Kütüphanenin kendi yeniden deneme özelliği kullanılmaz: o aynı URL'yi, yani
 * kullanılmış bileti tekrar gönderirdi ve sunucu 401 dönerdi. Bunun yerine her denemede yeni bilet alınır.
 */
export function startSseConnection(options: SseConnectionOptions): SseConnection {
  const controller = new AbortController()
  const sleep = options.sleep ?? defaultSleep
  const connect = options.connect ?? fetchEventSource
  const now = options.now ?? Date.now
  const idleTimeoutMs = options.idleTimeoutMs ?? DEFAULT_IDLE_TIMEOUT_MS
  const report = (status: SseStatus) => {
    if (!controller.signal.aborted) options.onStatus(status)
  }

  const run = async () => {
    let attempt = 0
    while (!controller.signal.aborted) {
      report(attempt === 0 ? 'connecting' : 'reconnecting')
      // Her deneme kendi denetleyicisiyle açılır: sessizlik zamanlayıcısı yalnızca bu denemeyi koparır
      const attemptController = new AbortController()
      const abortAttempt = () => attemptController.abort()
      controller.signal.addEventListener('abort', abortAttempt)
      let idleTimer: ReturnType<typeof setTimeout> | undefined
      const resetIdle = () => {
        clearTimeout(idleTimer)
        idleTimer = setTimeout(abortAttempt, idleTimeoutMs)
      }
      let openedAt: number | null = null
      try {
        const ticket = await options.getTicket()
        if (controller.signal.aborted) break
        await connect(`/api/sse/subscribe?ticket=${encodeURIComponent(ticket)}`, {
          signal: attemptController.signal,
          fetch: withActivityTap((...args) => fetch(...args), resetIdle),
          // Sekme arka plandayken de bağlı kal: analiz bitince kullanıcı geri döndüğünde liste güncel olsun
          openWhenHidden: true,
          onopen: async (response) => {
            const type = response.headers.get('content-type') ?? ''
            if (!response.ok || !type.includes('text/event-stream')) {
              throw new RetryableClose(`SSE açılamadı: ${response.status}`)
            }
            openedAt = now()
            resetIdle()
            report('open')
          },
          onmessage: (message) => {
            resetIdle()
            // Olay adı taşımayan mesajlar atlanır
            if (!(SSE_EVENT_TYPES as readonly string[]).includes(message.event) || !message.data) return
            try {
              options.onEvent({ type: message.event, payload: JSON.parse(message.data) } as SseEvent)
            } catch {
              // Bozuk bir olay bağlantıyı düşürmemeli; bir sonraki olayda veri REST'ten zaten tazelenir
            }
          },
          onclose: () => {
            throw new RetryableClose('Sunucu bağlantıyı kapattı')
          },
          onerror: (error) => {
            // Hata fırlatmak kütüphanenin kendi yeniden denemesini durdurur; döngü yeni biletle dener
            throw error
          },
        })
        // Hata olmadan dönüş = sessizlik zamanlayıcısı denemeyi kopardı; aşağıda yeniden bağlanılır
      } catch (error) {
        if (controller.signal.aborted) break
        if (error instanceof SseAuthError) {
          options.onAuthError?.()
          break
        }
      } finally {
        clearTimeout(idleTimer)
        controller.signal.removeEventListener('abort', abortAttempt)
      }
      if (controller.signal.aborted) break
      // Yalnızca bir süre açık kalan bağlantı bekleme süresini sıfırlar
      if (openedAt !== null && now() - openedAt >= STABLE_CONNECTION_MS) attempt = 0
      report('reconnecting')
      await sleep(backoffDelay(attempt), controller.signal)
      attempt++
    }
    report('closed')
  }

  return { stop: () => controller.abort(), finished: run() }
}
