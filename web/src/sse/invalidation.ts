import type { QueryClient } from '@tanstack/react-query'
import { queryKeys } from '../api/queryKeys'
import type { SseEvent } from '../api/types'

/**
 * SSE olayına göre ilgili sorguları yeniler. SSE yalnızca "bir şey değişti" bildirimidir; doğru veri her zaman
 * REST'ten okunur (backend: ApplicationEventPayload açıklaması). Bu yüzden önbelleğe olay verisi yazılmaz,
 * ilgili sorgular geçersiz kılınır ve ekranda açıksa yeniden çekilir.
 */
export function invalidateForEvent(queryClient: QueryClient, event: SseEvent): void {
  switch (event.type) {
    case 'APPLICATION_ANALYZED':
    case 'APPLICATION_FAILED': {
      const { applicationId, jobId } = event.payload
      // Başvuru listeleri (aday "Başvurularım", İK ilan başvuruları) ve ilan istatistikleri değişir
      void queryClient.invalidateQueries({ queryKey: queryKeys.applications })
      void queryClient.invalidateQueries({ queryKey: queryKeys.application(applicationId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.jobApplications(jobId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.jobStats(jobId) })
      break
    }
    case 'BATCH_PROGRESS':
    case 'BATCH_COMPLETED': {
      const { batchId, jobId } = event.payload
      void queryClient.invalidateQueries({ queryKey: queryKeys.batch(batchId) })
      // Ara ilerlemede her dosyada tüm listeyi yenilemek gereksiz yük olur; liste yalnızca sonda yenilenir
      if (event.type === 'BATCH_COMPLETED') {
        void queryClient.invalidateQueries({ queryKey: queryKeys.jobApplications(jobId) })
        void queryClient.invalidateQueries({ queryKey: queryKeys.jobStats(jobId) })
        // "İlanlarım" listesindeki başvuru sayıları değişti
        void queryClient.invalidateQueries({ queryKey: queryKeys.myJobsAll })
      }
      break
    }
  }
}
