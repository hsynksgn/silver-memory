import type { InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { checkCv, uploadProfileCv } from './candidate'
import { AI_TIMEOUT_MS, api } from './client'

const originalAdapter = api.defaults.adapter

/** İsteği yakalayıp boş bir rapor döndüren adaptör. */
function captureRequests() {
  const requests: InternalAxiosRequestConfig[] = []
  api.defaults.adapter = async (config: InternalAxiosRequestConfig) => {
    requests.push(config)
    return { status: 200, statusText: '', data: { matchScore: 1 }, headers: {}, config }
  }
  return requests
}

afterEach(() => {
  api.defaults.adapter = originalAdapter
})

describe('CV kontrolü', () => {
  const file = new File(['%PDF'], 'cv.pdf', { type: 'application/pdf' })

  it('ilan numarasıyla jobId, metinle jobText gönderir; uzun yapay zekâ zaman aşımı kullanır', async () => {
    const requests = captureRequests()

    await checkCv({ jobId: 7 }, file)
    await checkCv({ jobText: 'Java geliştirici' }, file)

    const [byId, byText] = requests.map((config) => config.data as FormData)
    expect(requests[0].url).toBe('/applications/cv-check')
    expect(requests[0].timeout).toBe(AI_TIMEOUT_MS)
    expect(byId.get('jobId')).toBe('7')
    expect(byId.has('jobText')).toBe(false)
    expect(byText.get('jobText')).toBe('Java geliştirici')
    expect(byText.has('jobId')).toBe(false)
    expect(byText.get('file')).toBeInstanceOf(File)
  })
})

describe('Profil CV’si', () => {
  it('vektör üretimini bekler; backend’in yapay zekâ süre sınırından uzun zaman aşımı kullanır', async () => {
    const requests = captureRequests()

    await uploadProfileCv(new File(['%PDF'], 'cv.pdf', { type: 'application/pdf' }))

    expect(requests[0].url).toBe('/users/me/cv')
    expect(requests[0].timeout).toBe(AI_TIMEOUT_MS)
  })
})
