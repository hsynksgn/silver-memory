import { QueryClient } from '@tanstack/react-query'
import { describe, expect, it, vi } from 'vitest'
import { queryKeys } from '../api/queryKeys'
import { invalidateForEvent } from './invalidation'

function invalidatedKeys(run: (client: QueryClient) => void): unknown[] {
  const client = new QueryClient()
  const spy = vi.spyOn(client, 'invalidateQueries')
  run(client)
  return spy.mock.calls.map(([filters]) => filters?.queryKey)
}

const batch = {
  batchId: 5,
  jobId: 3,
  completed: 1,
  failed: 0,
  duplicate: 0,
  total: 4,
  status: 'PROCESSING' as const,
}

describe('SSE olayına göre sorgu yenileme', () => {
  it('analiz sonucu başvuru listelerini, başvuru detayını ve ilan istatistiklerini yeniler', () => {
    const keys = invalidatedKeys((client) =>
      invalidateForEvent(client, {
        type: 'APPLICATION_FAILED',
        payload: {
          applicationId: 7,
          jobId: 3,
          jobTitle: 'Backend',
          status: 'FAILED',
          aiMatchScore: null,
          errorMessage: 'x',
        },
      }),
    )

    expect(keys).toEqual([
      queryKeys.applications,
      queryKeys.application(7),
      queryKeys.jobApplications(3),
      queryKeys.jobStats(3),
    ])
  })

  it('toplu yükleme ilerlemesi yalnızca yüklemeyi yeniler; ilan başvuruları en sonda yenilenir', () => {
    expect(
      invalidatedKeys((client) => invalidateForEvent(client, { type: 'BATCH_PROGRESS', payload: batch })),
    ).toEqual([queryKeys.batch(5)])
    expect(
      invalidatedKeys((client) =>
        invalidateForEvent(client, { type: 'BATCH_COMPLETED', payload: { ...batch, status: 'COMPLETED' } }),
      ),
    ).toEqual([queryKeys.batch(5), queryKeys.jobApplications(3), queryKeys.jobStats(3), queryKeys.myJobsAll])
  })
})
