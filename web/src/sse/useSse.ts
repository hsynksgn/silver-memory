import { useQueryClient } from '@tanstack/react-query'
import { isAxiosError } from 'axios'
import { useEffect, useRef, useState } from 'react'
import { fetchSseTicket } from '../api/auth'
import type { SseEvent } from '../api/types'
import { useAuth } from '../auth/context'
import { SseAuthError, startSseConnection, type SseStatus } from './connection'
import { invalidateForEvent } from './invalidation'

/**
 * Oturum açıkken canlı bildirim akışına bağlanır (spesifikasyon Bölüm 6.7 ve 9):
 * önce JWT ile bilet alır, sonra `fetch-event-source` ile abone olur; koparsa yeni biletle yeniden bağlanır.
 * Gelen her olayda ilgili TanStack Query sorguları yenilenir; `onEvent` ekrana özel tepki (bildirim vb.) içindir.
 *
 * Uygulamada tek bir yerde (oturum açık düzen bileşeninde) kullanılır; birden çok sekme ayrı bağlantı açar,
 * backend kullanıcı başına bağlantı sayısını sınırlar.
 */
export function useSse(onEvent?: (event: SseEvent) => void): SseStatus {
  const { session, signOut } = useAuth()
  const queryClient = useQueryClient()
  const [status, setStatus] = useState<SseStatus>('closed')
  // Son geri çağrı ref'te tutulur: her render'da yeni fonksiyon gelse de bağlantı yeniden kurulmaz
  const onEventRef = useRef(onEvent)
  useEffect(() => {
    onEventRef.current = onEvent
  })

  const token = session?.token
  useEffect(() => {
    if (!token) return
    const connection = startSseConnection({
      getTicket: async () => {
        try {
          return (await fetchSseTicket()).ticket
        } catch (error) {
          if (isAxiosError(error) && error.response?.status === 401) throw new SseAuthError()
          throw error
        }
      },
      onEvent: (event) => {
        invalidateForEvent(queryClient, event)
        onEventRef.current?.(event)
      },
      onStatus: setStatus,
      // Axios'un 401 dinleyicisi zaten çıkış yapar; bu, onun çalışmadığı durumlar için güvencedir
      onAuthError: () => signOut('expired'),
    })
    return () => {
      connection.stop()
      setStatus('closed')
    }
  }, [token, queryClient, signOut])

  return status
}
