import { useMutation, useQueryClient } from '@tanstack/react-query'
import { retryAnalysis, withdrawApplication } from '../api/candidate'
import { queryKeys } from '../api/queryKeys'

/** Başvuruyu geri çekme; adayın tüm başvuru görünümleri yenilenir. */
export function useWithdraw() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => withdrawApplication(id),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: queryKeys.applications }),
  })
}

/** Başarısız analizi yeniden başlatma; sonuç SSE ile gelir. */
export function useRetryAnalysis() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => retryAnalysis(id),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: queryKeys.applications }),
  })
}
