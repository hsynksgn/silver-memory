import { useMutation, useQueryClient } from '@tanstack/react-query'
import { queryKeys } from '../api/queryKeys'
import { reanalyzeApplication, updateApplicationStatus } from '../api/recruiter'
import type { Application } from '../api/types'

export type Decision = 'SHORTLISTED' | 'REJECTED'

/** Bir başvurudaki değişikliğin etkilediği tüm görünümleri yeniler. */
function invalidateApplication(queryClient: ReturnType<typeof useQueryClient>, updated: Application) {
  void queryClient.invalidateQueries({ queryKey: queryKeys.application(updated.id) })
  void queryClient.invalidateQueries({ queryKey: queryKeys.jobApplications(updated.jobId) })
  void queryClient.invalidateQueries({ queryKey: queryKeys.jobStats(updated.jobId) })
}

/**
 * Mülakata çağırma / reddetme. Karar SHORTLISTED ↔ REJECTED arasında düzeltilebilir (backend durum makinesi).
 * Hangi başvurunun işlendiği `variables` ile okunur; listede yalnızca o satırın düğmesi meşgul görünür.
 */
export function useDecision() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, decision }: { id: number; decision: Decision }) =>
      updateApplicationStatus(id, decision),
    onSuccess: (updated) => invalidateApplication(queryClient, updated),
  })
}

/** Başarısız analizi yeniden başlatır; sonuç SSE ile gelir. */
export function useReanalyze() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => reanalyzeApplication(id),
    onSuccess: (updated) => invalidateApplication(queryClient, updated),
  })
}

/** Durumdan hangi karar düğmelerinin gösterileceği (backend durum makinesinin İK satırları). */
export function availableDecisions(status: Application['status']): Decision[] {
  switch (status) {
    case 'ANALYZED':
      return ['SHORTLISTED', 'REJECTED']
    case 'SHORTLISTED':
      return ['REJECTED']
    case 'REJECTED':
      return ['SHORTLISTED']
    default:
      return []
  }
}

export const DECISION_LABEL: Record<Decision, string> = {
  SHORTLISTED: 'Mülakata çağır',
  REJECTED: 'Reddet',
}
