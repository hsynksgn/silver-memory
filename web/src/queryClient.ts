import { QueryClient } from '@tanstack/react-query'
import { isAxiosError } from 'axios'

/**
 * Sorgu önbelleği ayarları.
 * 4xx hatalar (yetki, bulunamadı, doğrulama) tekrar denemeyle düzelmez; yalnızca ağ/5xx hataları bir kez daha denenir.
 */
export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        refetchOnWindowFocus: false,
        retry: (failureCount, error) => {
          const status = isAxiosError(error) ? error.response?.status : undefined
          if (status !== undefined && status >= 400 && status < 500) return false
          return failureCount < 1
        },
      },
      mutations: { retry: false },
    },
  })
}
