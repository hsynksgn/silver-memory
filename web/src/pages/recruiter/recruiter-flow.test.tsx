import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosHeaders } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as authApi from '../../api/auth'
import { queryKeys } from '../../api/queryKeys'
import * as api from '../../api/recruiter'
import {
  page,
  testApplication,
  testBatch,
  testComparison,
  testDetail,
  testInterview,
  testJob,
} from '../../test/fixtures'
import { renderApp, testUser } from '../../test/renderApp'

vi.mock('../../api/auth')
vi.mock('../../api/recruiter', async (importOriginal) => {
  // PAGE_SIZE gibi sabitler gerçek kalır, istek fonksiyonları sahtedir
  const original = await importOriginal<typeof import('../../api/recruiter')>()
  const mocked = Object.fromEntries(
    Object.entries(original).map(([key, value]) => [key, typeof value === 'function' ? vi.fn() : value]),
  )
  return mocked
})

const recruiter = testUser({ id: 1, role: 'RECRUITER', fullName: 'Mert Kaya' })

function apiError(
  status: number,
  code: string,
  message: string,
  fieldErrors: { field: string; message: string }[] = [],
) {
  const config = { headers: new AxiosHeaders() }
  return new AxiosError(message, 'ERR', config, null, {
    status,
    statusText: '',
    headers: {},
    config,
    data: { status, code, message, fieldErrors, path: '', timestamp: '', error: '' },
  })
}

beforeEach(() => {
  vi.mocked(authApi.fetchSseTicket).mockReturnValue(new Promise(() => {}))
  vi.mocked(api.fetchJob).mockResolvedValue(testJob())
  vi.mocked(api.fetchJobStats).mockResolvedValue({
    jobId: 10,
    totalApplications: 3,
    countsByStatus: { ANALYZED: 2, SHORTLISTED: 1 },
    averageScore: 71.6,
    scoreDistribution: {},
  })
  vi.mocked(api.fetchJobApplications).mockResolvedValue(page([testApplication()]))
  vi.mocked(api.fetchApplicationInterviews).mockResolvedValue([])
})

describe('İlanlarım', () => {
  it('ilanları başvuru sayısı ve yayın durumuyla listeler', async () => {
    vi.mocked(api.fetchMyJobs).mockResolvedValue(
      page([
        { job: testJob(), applicationCount: 12 },
        { job: testJob({ id: 11, title: 'Veri Analisti', active: false }), applicationCount: 0 },
      ]),
    )
    renderApp('/ik', { user: recruiter })

    const rows = await screen.findAllByRole('listitem')
    expect(within(rows[0]).getByRole('link', { name: 'Backend Geliştirici' })).toHaveAttribute(
      'href',
      '/ik/ilanlar/10',
    )
    expect(rows[0]).toHaveTextContent('12 başvuru')
    expect(rows[0]).toHaveTextContent('Yayında')
    expect(rows[0]).toHaveTextContent('Java, Spring Boot, PostgreSQL, Kubernetes')
    expect(rows[1]).toHaveTextContent('Kapalı')
  })

  it('sayfa numarası adres satırında tutulur', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchMyJobs).mockResolvedValue({
      ...page([{ job: testJob(), applicationCount: 1 }]),
      page: 1,
      totalElements: 41,
      totalPages: 3,
      last: false,
    })
    const { router } = renderApp('/ik?sayfa=1', { user: recruiter })

    await screen.findByRole('link', { name: 'Backend Geliştirici' })
    expect(api.fetchMyJobs).toHaveBeenCalledWith(1)
    await user.click(screen.getByRole('button', { name: 'Sonraki' }))
    expect(router.state.location.search).toBe('?sayfa=2')
    await user.click(screen.getByRole('button', { name: 'Önceki' }))
    await user.click(screen.getByRole('button', { name: 'Önceki' }))
    expect(router.state.location.search).toBe('')
  })

  it('ilan yoksa ilk ilanı oluşturmaya yönlendirir', async () => {
    vi.mocked(api.fetchMyJobs).mockResolvedValue(page([]))
    renderApp('/ik', { user: recruiter })

    expect(await screen.findByText('Henüz ilanın yok')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'İlk ilanını oluştur' })).toHaveAttribute(
      'href',
      '/ik/ilanlar/yeni',
    )
  })
})

describe('ilan formu', () => {
  it('yetkinlik eklemeden gönderilmez; eklenince temizlenmiş veriyle oluşturulur ve ilan sayfasına gidilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.createJob).mockResolvedValue(testJob())
    const { router } = renderApp('/ik/ilanlar/yeni', { user: recruiter })

    // Sayfa modülü ilk ziyarette yüklenir
    await user.type(await screen.findByLabelText('Pozisyon'), '  Backend Geliştirici ')
    await user.type(screen.getByLabelText('Şirket'), 'Örnek Yazılım')
    await user.clear(screen.getByLabelText('En az deneyim (yıl)'))
    await user.type(screen.getByLabelText('En az deneyim (yıl)'), '3')
    await user.type(screen.getByLabelText('İlan metni'), 'Ödeme sistemleri ekibi')
    await user.click(screen.getByRole('button', { name: 'İlanı yayınla' }))

    expect(screen.getByText('En az bir yetkinlik girilmelidir')).toBeInTheDocument()
    expect(api.createJob).not.toHaveBeenCalled()

    await user.type(
      screen.getByLabelText('Aranan yetkinlikler'),
      'Java{Enter}spring boot, java,PostgreSQL{Enter}',
    )
    await user.click(screen.getByRole('button', { name: 'spring boot yetkinliğini kaldır' }))
    await user.click(screen.getByRole('button', { name: 'İlanı yayınla' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/ik/ilanlar/10'))
    expect(vi.mocked(api.createJob).mock.calls[0][0]).toEqual({
      title: 'Backend Geliştirici',
      companyName: 'Örnek Yazılım',
      description: 'Ödeme sistemleri ekibi',
      requiredSkills: ['Java', 'PostgreSQL'],
      minExperienceYears: 3,
    })
  })

  it('düzenlemede mevcut değerler dolu gelir; backend liste elemanı hatası yetkinlik alanında gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.updateJob).mockRejectedValue(
      apiError(400, 'VALIDATION_FAILED', 'İstekteki bazı alanlar geçersiz.', [
        { field: 'requiredSkills[1]', message: 'Yetkinlik boş olamaz' },
      ]),
    )
    renderApp('/ik/ilanlar/10/duzenle', { user: recruiter })

    expect(await screen.findByLabelText('Pozisyon')).toHaveValue('Backend Geliştirici')
    expect(screen.getByRole('list', { name: 'Eklenen yetkinlikler' })).toHaveTextContent('Kubernetes')
    await user.click(screen.getByRole('button', { name: 'Değişiklikleri kaydet' }))

    expect(await screen.findByText('Yetkinlik boş olamaz')).toBeInTheDocument()
    expect(vi.mocked(api.updateJob).mock.calls[0][0]).toBe(10)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('ilan sayfası', () => {
  it('istatistikleri gösterir; ilanı kapatınca durum güncellenir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.setJobActive).mockResolvedValue(
      testJob({ active: false, closedAt: '2026-12-05T10:00:00Z' }),
    )
    renderApp('/ik/ilanlar/10', { user: recruiter })

    expect(await screen.findByText('ortalama puan')).toBeInTheDocument()
    expect(screen.getByText('72')).toBeInTheDocument() // 71.6 yuvarlanır
    await user.click(screen.getByRole('button', { name: 'İlanı kapat' }))

    expect(await screen.findByRole('button', { name: 'Yeniden yayınla' })).toBeInTheDocument()
    expect(api.setJobActive).toHaveBeenCalledWith(10, false)
    expect(screen.getByText(/Kapalı ilana yeni başvuru alınmaz/)).toBeInTheDocument()
  })

  it('başkasının ilanı (404) açık bir mesajla gösterilir', async () => {
    vi.mocked(api.fetchJob).mockRejectedValue(apiError(404, 'RESOURCE_NOT_FOUND', 'İlan bulunamadı.'))
    renderApp('/ik/ilanlar/99', { user: recruiter })

    expect(await screen.findByRole('alert')).toHaveTextContent('İlan bulunamadı.')
  })
})

describe('başvurular sekmesi', () => {
  it('varsayılan olarak puana göre sıralar; filtre adres satırına yazılır ve ilk sayfadan istenir', async () => {
    const user = userEvent.setup()
    const { router } = renderApp('/ik/ilanlar/10', { user: recruiter })

    await screen.findByRole('link', { name: 'Deniz Yıldız' })
    expect(vi.mocked(api.fetchJobApplications).mock.calls[0]).toEqual([
      10,
      expect.objectContaining({ sort: 'aiMatchScore,desc', page: 0 }),
    ])

    await user.selectOptions(screen.getByLabelText('Durum'), 'SHORTLISTED')
    await user.selectOptions(screen.getByLabelText('Puan'), '75')

    await waitFor(() =>
      expect(vi.mocked(api.fetchJobApplications)).toHaveBeenLastCalledWith(
        10,
        expect.objectContaining({ status: 'SHORTLISTED', minScore: 75, page: 0 }),
      ),
    )
    expect(router.state.location.search).toBe('?durum=SHORTLISTED&puan=75')
  })

  it('tek tıkla mülakata çağırır; hata olursa mesaj gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.updateApplicationStatus)
      .mockResolvedValueOnce(testApplication({ status: 'SHORTLISTED' }))
      .mockRejectedValueOnce(apiError(409, 'INVALID_STATE_TRANSITION', 'Bu başvurunun durumu değişmiş.'))
    renderApp('/ik/ilanlar/10', { user: recruiter })

    await user.click(await screen.findByRole('button', { name: 'Deniz Yıldız: Mülakata çağır' }))
    await waitFor(() => expect(api.updateApplicationStatus).toHaveBeenCalledWith(100, 'SHORTLISTED'))
    // Liste yenilenir (önbellek geçersiz kılındı)
    await waitFor(() => expect(api.fetchJobApplications).toHaveBeenCalledTimes(2))

    await user.click(screen.getByRole('button', { name: 'Deniz Yıldız: Reddet' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Bu başvurunun durumu değişmiş.')
  })

  it('adres satırındaki geçersiz filtreler backend’e gönderilmez, varsayılana döner', async () => {
    renderApp('/ik/ilanlar/10?durum=XYZ&puan=abc&kaynak=foo&sira=foo&sayfa=-3', { user: recruiter })

    await screen.findByRole('link', { name: 'Deniz Yıldız' })
    expect(vi.mocked(api.fetchJobApplications).mock.calls[0][1]).toEqual({
      status: undefined,
      source: undefined,
      minScore: undefined,
      sort: 'aiMatchScore,desc',
      page: 0,
    })
    expect(screen.getByLabelText('Durum')).toHaveValue('')
    expect(screen.getByLabelText('Sıralama')).toHaveValue('aiMatchScore,desc')
  })

  it('analiz süren başvuru varken liste ve istatistikler yoklanır, bitince durur', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      vi.mocked(api.fetchJobStats).mockResolvedValue({
        jobId: 10,
        totalApplications: 1,
        countsByStatus: { PROCESSING: 1 },
        averageScore: null,
        scoreDistribution: {},
      })
      vi.mocked(api.fetchJobApplications).mockResolvedValue(
        page([testApplication({ status: 'PROCESSING', aiMatchScore: null, source: 'SELF_APPLIED' })]),
      )
      renderApp('/ik/ilanlar/10', { user: recruiter })
      expect(await screen.findByText('Analiz ediliyor')).toBeInTheDocument()

      // Analiz biter (aday kendi başvurduğu için İK'ya SSE gelmez); bir sonraki yoklamada liste güncellenir
      vi.mocked(api.fetchJobApplications).mockResolvedValue(page([testApplication()]))
      vi.mocked(api.fetchJobStats).mockResolvedValue({
        jobId: 10,
        totalApplications: 1,
        countsByStatus: { ANALYZED: 1 },
        averageScore: 70,
        scoreDistribution: {},
      })
      await vi.advanceTimersByTimeAsync(10_000)
      expect(await screen.findByText('86')).toBeInTheDocument()
      expect(screen.getByText('ortalama puan')).toBeInTheDocument()

      const listCalls = vi.mocked(api.fetchJobApplications).mock.calls.length
      const statCalls = vi.mocked(api.fetchJobStats).mock.calls.length
      await vi.advanceTimersByTimeAsync(30_000)
      expect(vi.mocked(api.fetchJobApplications).mock.calls.length).toBe(listCalls)
      expect(vi.mocked(api.fetchJobStats).mock.calls.length).toBe(statCalls)
    } finally {
      vi.useRealTimers()
    }
  })

  it('sayfa boşalırsa (karar sonrası satır filtreden çıktı) son dolu sayfaya dönülür', async () => {
    vi.mocked(api.fetchJobApplications).mockImplementation(async (_jobId, filters) =>
      filters.page === 0
        ? { ...page([testApplication()]), totalElements: 20, totalPages: 1 }
        : { ...page([]), page: filters.page, totalElements: 20, totalPages: 1 },
    )
    const { router } = renderApp('/ik/ilanlar/10?durum=ANALYZED&sayfa=1', { user: recruiter })

    expect(await screen.findByRole('link', { name: 'Deniz Yıldız' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('?durum=ANALYZED')
    expect(screen.queryByText('Bu filtrelere uyan başvuru yok')).not.toBeInTheDocument()
  })

  it('şüpheli puanı işaretler; başvuru yoksa CV yüklemeye yönlendirir', async () => {
    vi.mocked(api.fetchJobApplications).mockResolvedValueOnce(
      page([testApplication({ suspiciousScore: true })]),
    )
    const { unmount } = renderApp('/ik/ilanlar/10', { user: recruiter })
    expect(await screen.findByText('Şüpheli')).toBeInTheDocument()
    unmount()

    vi.mocked(api.fetchJobApplications).mockResolvedValue(page([]))
    renderApp('/ik/ilanlar/10', { user: recruiter })
    expect(await screen.findByRole('link', { name: 'toplu yükleyerek' })).toHaveAttribute(
      'href',
      '/ik/ilanlar/10/yukle',
    )
  })
})

describe('toplu CV yükleme', () => {
  const pdf = (name: string, size = 1000) =>
    new File([new Uint8Array(size)], name, { type: 'application/pdf' })

  it('PDF olmayanı reddeder, rıza olmadan yüklemez; yükleyince canlı ilerleme gösterir', async () => {
    const user = userEvent.setup({ applyAccept: false })
    vi.mocked(api.uploadBatch).mockResolvedValue(testBatch())
    vi.mocked(api.fetchBatch).mockResolvedValue(testBatch())
    const { router, queryClient } = renderApp('/ik/ilanlar/10/yukle', { user: recruiter })

    const input = await screen.findByLabelText('PDF dosyalarını seç')
    await user.upload(input, [
      pdf('deniz.pdf'),
      pdf('ali.pdf'),
      new File(['x'], 'notlar.txt', { type: 'text/plain' }),
    ])

    expect(await screen.findByText(/notlar.txt: PDF değil/)).toBeInTheDocument()
    const list = screen.getByRole('list', { name: 'Yüklenecek dosyalar' })
    expect(within(list).getAllByRole('listitem')).toHaveLength(2)

    await user.click(screen.getByRole('button', { name: '2 CV’yi yükle ve puanlat' }))
    expect(screen.getByText('Yüklemek için rıza beyanını onaylamalısın')).toBeInTheDocument()
    expect(api.uploadBatch).not.toHaveBeenCalled()

    await user.click(screen.getByLabelText(/açık rıza alındığını beyan ederim/))
    await user.click(screen.getByRole('button', { name: '2 CV’yi yükle ve puanlat' }))

    await waitFor(() => expect(router.state.location.search).toBe('?yukleme=7'))
    const [jobId, files, consent] = vi.mocked(api.uploadBatch).mock.calls[0]
    expect([jobId, files.map((f) => f.name), consent]).toEqual([10, ['deniz.pdf', 'ali.pdf'], true])
    // İlerleme sorgusu yükleme yanıtından sonra gelir; yük altında bir an gecikebilir
    expect(await screen.findByRole('progressbar')).toHaveAttribute('aria-valuenow', '0')
    expect(screen.getByText('İşleniyor: 0 / 2 dosya')).toBeInTheDocument()

    // SSE'den BATCH_PROGRESS gelince sorgu geçersiz kılınır ve ilerleme yeniden çekilir
    vi.mocked(api.fetchBatch).mockResolvedValue(
      testBatch({
        completedCount: 1,
        duplicateCount: 1,
        status: 'COMPLETED',
        items: [
          {
            ...testBatch().items[0],
            itemStatus: 'PROCESSED',
            applicationId: 100,
            candidateFullName: 'Deniz Yıldız',
            status: 'ANALYZED',
            aiMatchScore: 86,
          },
          { ...testBatch().items[1], itemStatus: 'DUPLICATE' },
        ],
      }),
    )
    await act(async () => {
      await queryClient.invalidateQueries({ queryKey: queryKeys.batch(7) })
    })

    expect(await screen.findByText('Tamamlandı: 2 / 2 dosya')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '2')
    expect(screen.getByRole('link', { name: 'Deniz Yıldız' })).toHaveAttribute('href', '/ik/basvurular/100')
    expect(screen.getByText('Daha önce yüklenmiş')).toBeInTheDocument()
  })

  it('16. dosya eklenmez; aynı dosya iki kez eklenmez', async () => {
    const user = userEvent.setup()
    renderApp('/ik/ilanlar/10/yukle', { user: recruiter })
    const input = await screen.findByLabelText('PDF dosyalarını seç')

    await user.upload(
      input,
      Array.from({ length: 15 }, (_, i) => pdf(`cv-${i}.pdf`)),
    )
    await user.upload(input, [pdf('cv-0.pdf'), pdf('fazla.pdf')])

    expect(
      within(screen.getByRole('list', { name: 'Yüklenecek dosyalar' })).getAllByRole('listitem'),
    ).toHaveLength(15)
    expect(screen.getByText(/fazla.pdf: En fazla 15 dosya seçilebilir/)).toBeInTheDocument()
  })

  it('kapalı ilanda yükleme alanı gösterilmez', async () => {
    vi.mocked(api.fetchJob).mockResolvedValue(testJob({ active: false, closedAt: '2026-12-05T10:00:00Z' }))
    renderApp('/ik/ilanlar/10/yukle', { user: recruiter })

    expect(await screen.findByText('İlan kapalı')).toBeInTheDocument()
    expect(screen.queryByLabelText('PDF dosyalarını seç')).not.toBeInTheDocument()
  })
})

describe('karşılaştırma matrisi', () => {
  it('eşleşen yetkinliği işaretler, eksikleri ve şüpheli puanı gösterir; ilk 5 aday gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchComparison).mockResolvedValue([
      testComparison({ suspiciousScore: true }),
      ...Array.from({ length: 6 }, (_, i) =>
        testComparison({ applicationId: 200 + i, candidateFullName: `Aday ${i + 1}`, aiMatchScore: 50 - i }),
      ),
    ])
    renderApp('/ik/ilanlar/10/karsilastir', { user: recruiter })

    const table = await screen.findByRole('table', { name: /aday karşılaştırması/ })
    const javaRow = within(table).getByRole('row', { name: /^Java/ })
    expect(within(javaRow).getAllByText('Java')[1]).toHaveClass('marker')
    expect(
      within(within(table).getByRole('row', { name: /^Kubernetes/ })).getAllByText('eksik'),
    ).toHaveLength(5)
    expect(within(table).getByRole('row', { name: /^Eşleşen yetkinlik/ })).toHaveTextContent('2 / 4')
    expect(within(table).getByText('Şüpheli')).toBeInTheDocument()
    expect(within(table).getAllByRole('columnheader')).toHaveLength(5)

    await user.click(screen.getByRole('button', { name: '2 adayı daha göster' }))
    expect(within(table).getAllByRole('columnheader')).toHaveLength(7)
  })
})

describe('başvuru detayı', () => {
  it('analizi, kararı, CV indirmeyi ve paylaşılan mülakatı gösterir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchApplication).mockResolvedValue(testDetail())
    vi.mocked(api.fetchApplicationInterviews).mockResolvedValue([testInterview()])
    vi.mocked(api.downloadCv).mockResolvedValue({ blob: new Blob(['%PDF']), fileName: 'cv-100.pdf' })
    vi.mocked(api.updateApplicationStatus).mockResolvedValue(testApplication({ status: 'SHORTLISTED' }))
    const createObjectURL = vi.fn(() => 'blob:cv')
    Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() })
    renderApp('/ik/basvurular/100', { user: recruiter })

    expect(await screen.findByRole('heading', { name: 'Deniz Yıldız' })).toBeInTheDocument()
    expect(screen.getByText('86')).toBeInTheDocument()
    expect(screen.getByText('Spring Boot')).toHaveClass('marker')
    expect(screen.getByText('Kubernetes')).toHaveClass('border-dashed')
    expect(screen.getByText('Kubernetes')).not.toHaveClass('marker')
    expect(screen.getByText('Ödeme projesinde hangi kilitleme yöntemini kullandınız?')).toBeInTheDocument()
    expect(await screen.findByText('Eşzamanlılık konusunda güçlü.')).toBeInTheDocument()
    expect(screen.getByText('İdempotency anahtarı kullanırım.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'CV’yi indir' }))
    await waitFor(() => expect(createObjectURL).toHaveBeenCalled())

    await user.click(screen.getByRole('button', { name: 'Mülakata çağır' }))
    await waitFor(() => expect(api.updateApplicationStatus).toHaveBeenCalledWith(100, 'SHORTLISTED'))
  })

  it('başarısız analizde kalan hak kadar yeniden analiz sunar; hak bitince sunmaz', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchApplication).mockResolvedValue(
      testDetail({
        status: 'FAILED',
        aiMatchScore: null,
        errorMessage: 'PDF okunamadı.',
        analysisAttempts: 1,
      }),
    )
    vi.mocked(api.reanalyzeApplication).mockResolvedValue(testApplication({ status: 'PROCESSING' }))
    const { unmount } = renderApp('/ik/basvurular/100', { user: recruiter })

    expect(await screen.findByText('PDF okunamadı.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mülakata çağır' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Yeniden analiz et (2 hak kaldı)' }))
    await waitFor(() => expect(api.reanalyzeApplication).toHaveBeenCalledWith(100))
    unmount()

    vi.mocked(api.fetchApplication).mockResolvedValue(
      testDetail({
        status: 'FAILED',
        aiMatchScore: null,
        errorMessage: 'PDF okunamadı.',
        analysisAttempts: 3,
      }),
    )
    renderApp('/ik/basvurular/100', { user: recruiter })
    expect(await screen.findByText(/Yeniden analiz hakkı doldu/)).toBeInTheDocument()
  })

  it('aday mülakat paylaşmadıysa açıklama gösterir', async () => {
    vi.mocked(api.fetchApplication).mockResolvedValue(testDetail())
    renderApp('/ik/basvurular/100', { user: recruiter })

    expect(await screen.findByText(/Aday henüz bir mülakat raporu paylaşmadı/)).toBeInTheDocument()
  })
})

describe('yetenek havuzu', () => {
  it('benzerliği yüzde olarak sıralı gösterir; sayfa doluysa daha fazlasını ister', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchTalentPool).mockImplementation(async (_jobId, limit) =>
      Array.from({ length: limit }, (_, i) => ({
        candidateId: i + 1,
        applicationId: null,
        fullName: `Aday ${i + 1}`,
        title: 'Geliştirici',
        similarity: 0.834 - i * 0.01,
      })),
    )
    renderApp('/ik/ilanlar/10/havuz', { user: recruiter })

    expect(await screen.findByText('%83')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Daha fazla göster' }))
    await waitFor(() => expect(api.fetchTalentPool).toHaveBeenLastCalledWith(10, 20))
  })
})

describe('yetki', () => {
  it('aday İK sayfalarını açamaz', async () => {
    const { router } = renderApp('/ik/ilanlar/10', { user: testUser() })

    await screen.findByRole('heading', { name: 'Sana özel ilanlar' })
    expect(router.state.location.pathname).toBe('/aday')
    expect(api.fetchJob).not.toHaveBeenCalled()
  })
})
