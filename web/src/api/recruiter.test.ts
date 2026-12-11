import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { api } from './client'
import { getErrorMessage } from './errors'
import { downloadCv } from './recruiter'

const originalAdapter = api.defaults.adapter

/** `responseType: 'blob'` isteğinde tarayıcının yaptığı gibi yanıt gövdesini Blob olarak döndüren adaptör. */
function respondWithBlob(status: number, body: string, headers: Record<string, string> = {}) {
  api.defaults.adapter = async (config: InternalAxiosRequestConfig) => {
    const response = { status, statusText: '', data: new Blob([body]), headers, config }
    if (status >= 400) throw new AxiosError('hata', 'ERR_BAD_REQUEST', config, null, response)
    return response
  }
}

afterEach(() => {
  api.defaults.adapter = originalAdapter
})

describe('CV indirme', () => {
  it('dosya adını Content-Disposition başlığından okur (UTF-8 adlar dahil)', async () => {
    respondWithBlob(200, '%PDF', { 'content-disposition': "attachment; filename*=UTF-8''%C3%B6zge-cv.pdf" })
    expect((await downloadCv(5)).fileName).toBe('özge-cv.pdf')

    respondWithBlob(200, '%PDF')
    expect((await downloadCv(5)).fileName).toBe('cv-5.pdf')
  })

  it('hata gövdesi Blob gelse de backend mesajı gösterilir', async () => {
    respondWithBlob(
      404,
      JSON.stringify({ status: 404, code: 'RESOURCE_NOT_FOUND', message: 'CV dosyası bulunamadı.' }),
    )

    const error = await downloadCv(5).catch((e: unknown) => e)
    expect(getErrorMessage(error)).toBe('CV dosyası bulunamadı.')
  })

  it('JSON olmayan hata gövdesinde genel mesaja düşer', async () => {
    respondWithBlob(502, '<html>Bad Gateway</html>')

    const error = await downloadCv(5).catch((e: unknown) => e)
    expect(error).toBeInstanceOf(AxiosError)
    expect(getErrorMessage(error)).not.toContain('html')
  })
})
