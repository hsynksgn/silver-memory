import { useMutation, useQueryClient } from '@tanstack/react-query'
import { uploadProfileCv } from '../api/candidate'
import { queryKeys } from '../api/queryKeys'
import { useAuth } from '../auth/context'

/**
 * Profil CV'si yükleme. Yanıttaki güncel kullanıcı oturuma yazılır (hasProfileCv) ve öneriler yeniden hesaplanır.
 */
export function useProfileCvUpload() {
  const { updateUser } = useAuth()
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (file: File) => uploadProfileCv(file),
    onSuccess: (user) => {
      updateUser(user)
      void queryClient.invalidateQueries({ queryKey: queryKeys.recommendedJobs })
    },
  })
}
