import type { EventSourceMessage, FetchEventSourceInit } from '@microsoft/fetch-event-source'
import { describe, expect, it, vi } from 'vitest'
import type { SseEvent } from '../api/types'
import {
  backoffDelay,
  SseAuthError,
  STABLE_CONNECTION_MS,
  startSseConnection,
  withActivityTap,
  type SseStatus,
} from './connection'

type Step = (init: FetchEventSourceInit) => Promise<void>

const okResponse = () => new Response(null, { status: 200, headers: { 'content-type': 'text/event-stream' } })

/** Bağlanır, verilen mesajları iletir, sonra sunucu kapatmış gibi davranır. */
const openThenClose =
  (...messages: Partial<EventSourceMessage>[]): Step =>
  async (init) => {
    await init.onopen!(okResponse())
    messages.forEach((message) => init.onmessage!({ id: '', event: '', data: '', ...message }))
    init.onclose!()
  }

/** Sunucu 401 döner (ör. bilet süresi geçti). */
const rejectTicket: Step = async (init) => {
  await init.onopen!(new Response('{}', { status: 401, headers: { 'content-type': 'application/json' } }))
}

/** Sahte saat: "kararlı bağlantı" kuralını gerçek bekleme olmadan test etmek için. */
const clock = { t: 0 }

/** Bağlanır, sunucu kapatmadan önce bağlantı STABLE_CONNECTION_MS kadar açık kalmış gibi saat ilerletilir. */
const openStableThenClose: Step = async (init) => {
  await init.onopen!(okResponse())
  clock.t += STABLE_CONNECTION_MS
  init.onclose!()
}

/** Bağlanır ve sonra hiç veri gelmez; gerçek kütüphane gibi yalnızca sinyal iptal edilince döner. */
const openThenSilence: Step = async (init) => {
  await init.onopen!(okResponse())
  await new Promise<void>((resolve) => init.signal!.addEventListener('abort', () => resolve()))
}

/**
 * Bağlantı döngüsünü sahte ağ ile çalıştırır. Adımlar bitince döngü durdurulur.
 * Bekleme süreleri gerçekten beklenmez, yalnızca kaydedilir.
 */
async function run(
  steps: Step[],
  options: { getTicket?: () => Promise<string>; idleTimeoutMs?: number } = {},
) {
  const tickets: string[] = []
  const urls: string[] = []
  const delays: number[] = []
  const statuses: SseStatus[] = []
  const events: SseEvent[] = []
  const onAuthError = vi.fn()
  let index = 0
  clock.t = 0
  const connection = startSseConnection({
    getTicket:
      options.getTicket ??
      (async () => {
        const ticket = `bilet-${tickets.length + 1}`
        tickets.push(ticket)
        return ticket
      }),
    onEvent: (event) => events.push(event),
    onStatus: (status) => statuses.push(status),
    onAuthError,
    idleTimeoutMs: options.idleTimeoutMs,
    now: () => clock.t,
    sleep: async (ms) => {
      delays.push(ms)
    },
    connect: async (url, init) => {
      urls.push(String(url))
      const step = steps[index++]
      if (!step) {
        connection.stop()
        throw new Error('adımlar bitti')
      }
      await step(init)
    },
  })
  await connection.finished
  return { tickets, urls, delays, statuses, events, onAuthError }
}

describe('SSE bağlantı döngüsü', () => {
  it('her denemede yeni bilet alır (biletler tek kullanımlık), kullanılmış bileti tekrar göndermez', async () => {
    const { urls } = await run([openThenClose(), rejectTicket, openThenClose()])

    expect(urls.slice(0, 3)).toEqual([
      '/api/sse/subscribe?ticket=bilet-1',
      '/api/sse/subscribe?ticket=bilet-2',
      '/api/sse/subscribe?ticket=bilet-3',
    ])
  })

  it('art arda başarısızlıkta bekleme süresi artar, bir süre açık kalan bağlantı süreyi sıfırlar', async () => {
    const { delays } = await run([
      rejectTicket,
      rejectTicket,
      rejectTicket,
      openStableThenClose,
      rejectTicket,
    ])

    // 3 başarısızlık: 1, 2, 4 sn; bağlantı 10 sn açık kalıp kapanınca sayaç sıfırlanır: 1 sn; sonra başarısız: 2 sn
    expect(delays.slice(0, 5)).toEqual([1000, 2000, 4000, 1000, 2000])
    expect(backoffDelay(10)).toBe(30_000)
  })

  it('sunucu bağlantıyı açar açmaz kapatıyorsa (ör. 6. sekme) bekleme sıfırlanmaz, saniyede bir döngü oluşmaz', async () => {
    const { delays } = await run([openThenClose(), openThenClose(), openThenClose(), openThenClose()])

    expect(delays.slice(0, 4)).toEqual([1000, 2000, 4000, 8000])
  })

  it('bağlantı açıkken veri gelmezse (sunucu sessizce öldü) koparılır ve yeni biletle yeniden bağlanılır', async () => {
    const { urls, statuses } = await run([openThenSilence, openThenSilence], { idleTimeoutMs: 20 })

    expect(urls.slice(0, 3)).toEqual([
      '/api/sse/subscribe?ticket=bilet-1',
      '/api/sse/subscribe?ticket=bilet-2',
      '/api/sse/subscribe?ticket=bilet-3',
    ])
    expect(statuses.slice(0, 4)).toEqual(['connecting', 'open', 'reconnecting', 'reconnecting'])
  })

  it('yalnızca bilinen olayları iletir; heartbeat, bilinmeyen ve bozuk olaylar bağlantıyı düşürmez', async () => {
    const payload = {
      applicationId: 7,
      jobId: 3,
      jobTitle: 'Backend',
      status: 'ANALYZED',
      aiMatchScore: 86,
      errorMessage: null,
    }
    const { events } = await run([
      openThenClose(
        { event: '', data: '' }, // yorum satırı (heartbeat)
        { event: 'BILINMEYEN', data: '{}' },
        { event: 'APPLICATION_ANALYZED', data: '{bozuk' },
        { event: 'APPLICATION_ANALYZED', data: JSON.stringify(payload) },
      ),
    ])

    expect(events).toEqual([{ type: 'APPLICATION_ANALYZED', payload }])
  })

  it('durumları sırayla bildirir; durdurulduktan sonra geç gelen durum bildirilmez', async () => {
    const { statuses } = await run([openThenClose()])

    // Adımlar bitince döngü durdurulur: "closed" bildirilmez (hook kapanışı kendisi gösterir; yeni bağlantıyı ezmez)
    expect(statuses).toEqual(['connecting', 'open', 'reconnecting', 'reconnecting'])
  })

  it('bilet alınırken oturum düştüyse (401) yeniden denemez ve çıkışı tetikler', async () => {
    const { urls, onAuthError, statuses } = await run([], {
      getTicket: async () => {
        throw new SseAuthError()
      },
    })

    expect(urls).toEqual([])
    expect(onAuthError).toHaveBeenCalledTimes(1)
    expect(statuses).toEqual(['connecting', 'closed'])
  })

  it('bilet ağ hatasıyla alınamazsa bekleyip tekrar dener', async () => {
    let calls = 0
    const { urls, delays } = await run([openThenClose()], {
      getTicket: async () => {
        calls++
        if (calls === 1) throw new Error('ağ hatası')
        return 'bilet'
      },
    })

    expect(delays[0]).toBe(1000)
    expect(urls[0]).toBe('/api/sse/subscribe?ticket=bilet')
  })
})

describe('withActivityTap', () => {
  it('yanıt gövdesinden geçen her parçada etkinlik bildirir ve veriyi değiştirmez', async () => {
    const encoder = new TextEncoder()
    const stream = new ReadableStream<Uint8Array>({
      start(controller) {
        controller.enqueue(encoder.encode(':heartbeat\n\n'))
        controller.enqueue(encoder.encode('event: X\ndata: 1\n\n'))
        controller.close()
      },
    })
    const onActivity = vi.fn()
    const tapped = withActivityTap(
      async () => new Response(stream, { status: 200, headers: { 'content-type': 'text/event-stream' } }),
      onActivity,
    )

    const response = await tapped('/x')

    expect(await response.text()).toBe(':heartbeat\n\nevent: X\ndata: 1\n\n')
    expect(onActivity).toHaveBeenCalledTimes(2)
    expect(response.headers.get('content-type')).toBe('text/event-stream')
  })
})
