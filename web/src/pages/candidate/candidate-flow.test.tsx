import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosHeaders } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import * as authApi from '../../api/auth'
import * as api from '../../api/candidate'
import type { CvCheckReport, InterviewSession, InterviewTurn } from '../../api/types'
import { answerDraft } from '../../candidate/interview'
import { page, testApplication, testDetail, testInterview, testJob } from '../../test/fixtures'
import { readSession } from '../../api/session'
import { renderApp, testUser } from '../../test/renderApp'

vi.mock('../../api/auth')
vi.mock('../../api/candidate', async (importOriginal) => {
  const original = await importOriginal<typeof import('../../api/candidate')>()
  return Object.fromEntries(
    Object.entries(original).map(([key, value]) => [key, typeof value === 'function' ? vi.fn() : value]),
  )
})

const candidate = testUser({ id: 5, email: 'ayse@example.com' })
const REPORT_VERDICT = 'Backend şartlarının çoğunu karşılıyorsun; Docker deneyimini görünür kıl.'

function testReport(): CvCheckReport {
  return {
    verdict: REPORT_VERDICT,
    summary: 'Java güçlü.',
    matchScore: 72,
    scoreBreakdown: [{ category: 'TECHNICAL_SKILLS', score: 80, comment: 'Java güçlü.' }],
    requirements: [],
    improvements: [],
    interviewQuestions: [],
    ats: { score: 81, keywordCoverage: 75, keywords: [], checks: [], contentIssues: [] },
  }
}
const pdf = (name = 'cv.pdf') => new File(['%PDF'], name, { type: 'application/pdf' })

function apiError(status: number, code: string, message: string) {
  const config = { headers: new AxiosHeaders() }
  return new AxiosError(message, 'ERR', config, null, {
    status,
    statusText: '',
    headers: {},
    config,
    data: { status, code, message, fieldErrors: [], path: '', timestamp: '', error: '' },
  })
}

function turn(turnNumber: number, overrides: Partial<InterviewTurn> = {}): InterviewTurn {
  return {
    turnNumber,
    difficulty: 'MEDIUM',
    referencedCvProject: 'Ödeme sistemi',
    questionText: `${turnNumber}. soru metni`,
    candidateAnswer: null,
    aiScore: null,
    feedback: null,
    askedAt: new Date(Date.now() - 90_000).toISOString(),
    answeredAt: null,
    timeSpentSeconds: null,
    ...overrides,
  }
}

function liveSession(overrides: Partial<InterviewSession> = {}): InterviewSession {
  return testInterview({
    id: 3,
    status: 'IN_PROGRESS',
    overallScore: null,
    summaryFeedback: null,
    sharedWithRecruiter: false,
    completedAt: null,
    expiresAt: new Date(Date.now() + 40 * 60_000).toISOString(),
    currentTurn: 1,
    turns: [turn(1)],
    ...overrides,
  })
}

beforeEach(() => {
  vi.mocked(authApi.fetchSseTicket).mockReturnValue(new Promise(() => {}))
  // Güncel profil okuması varsayılan olarak oturumdaki kullanıcıyı döndürür (başka istemcide değişiklik yok)
  vi.mocked(authApi.fetchMe).mockImplementation(async () => readSession()!.user)
  vi.mocked(api.fetchMyApplication).mockResolvedValue(testDetail())
  vi.mocked(api.fetchInterviewsForApplication).mockResolvedValue([])
})

afterEach(() => sessionStorage.clear())

describe('sana özel ilanlar', () => {
  it('profil CV’si yoksa önce CV yükletir; yükleyince öneriler gelir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.uploadProfileCv).mockResolvedValue({ ...candidate, hasProfileCv: true })
    vi.mocked(api.fetchRecommendedJobs).mockResolvedValue([{ job: testJob(), similarity: 0.812 }])
    renderApp('/aday', { user: candidate })

    expect(await screen.findByText('Önce profil CV’ini yükle.')).toBeInTheDocument()
    expect(api.fetchRecommendedJobs).not.toHaveBeenCalled()
    await user.upload(screen.getByLabelText('Profil CV’si seç'), pdf())
    await user.click(screen.getByRole('button', { name: 'CV’yi yükle ve ilanları bul' }))

    expect(await screen.findByText('%81')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Backend Geliştirici' })).toHaveAttribute(
      'href',
      '/aday/ilanlar/10',
    )
    expect(vi.mocked(api.uploadProfileCv).mock.calls[0][0].name).toBe('cv.pdf')
  })
})

describe('güncel profil', () => {
  it('başka istemcide yüklenen profil CV’si uygulama açılınca fark edilir', async () => {
    vi.mocked(authApi.fetchMe).mockResolvedValue({ ...candidate, hasProfileCv: true })
    vi.mocked(api.fetchRecommendedJobs).mockResolvedValue([{ job: testJob(), similarity: 0.7 }])
    renderApp('/aday', { user: candidate })

    expect(await screen.findByText('%70')).toBeInTheDocument()
    expect(screen.queryByText('Önce profil CV’ini yükle.')).not.toBeInTheDocument()
  })

  it('güncel profil okunurken "önce CV yükle" bir an bile gösterilmez', async () => {
    let resolveMe: (user: typeof candidate) => void = () => {}
    vi.mocked(authApi.fetchMe).mockReturnValue(new Promise((resolve) => (resolveMe = resolve)))
    vi.mocked(api.fetchRecommendedJobs).mockResolvedValue([{ job: testJob(), similarity: 0.7 }])
    renderApp('/aday', { user: candidate })

    expect(await screen.findByText('Profilin kontrol ediliyor…')).toBeInTheDocument()
    expect(screen.queryByText('Önce profil CV’ini yükle.')).not.toBeInTheDocument()
    act(() => resolveMe({ ...candidate, hasProfileCv: true }))
    expect(await screen.findByText('%70')).toBeInTheDocument()
  })
})

describe('ilan arama', () => {
  it('filtreler "Ara" ile adres satırına yazılır; geçersiz deneyim gönderilmez', async () => {
    const user = userEvent.setup()
    vi.mocked(api.searchJobs).mockResolvedValue(page([testJob()]))
    const { router } = renderApp('/aday/ilanlar?deneyim=abc', { user: candidate })

    await screen.findByRole('link', { name: 'Backend Geliştirici' })
    expect(vi.mocked(api.searchJobs).mock.calls[0][0]).toEqual({
      title: undefined,
      company: undefined,
      skill: undefined,
      maxExperience: undefined,
      page: 0,
    })

    await user.type(screen.getByLabelText('Yetkinlik'), ' Java ')
    await user.type(screen.getByLabelText('Deneyimim (yıl)'), '3')
    await user.click(screen.getByRole('button', { name: 'Ara' }))

    await waitFor(() =>
      expect(api.searchJobs).toHaveBeenLastCalledWith(
        expect.objectContaining({ skill: 'Java', maxExperience: 3 }),
      ),
    )
    expect(router.state.location.search).toBe('?yetkinlik=Java&deneyim=3')
  })

  it('tarayıcının geri tuşunda kutular da önceki aramaya döner', async () => {
    const user = userEvent.setup()
    vi.mocked(api.searchJobs).mockResolvedValue(page([testJob()]))
    const { router } = renderApp('/aday/ilanlar', { user: candidate })

    await screen.findByRole('link', { name: 'Backend Geliştirici' })
    await user.type(screen.getByLabelText('Yetkinlik'), 'React')
    await user.click(screen.getByRole('button', { name: 'Ara' }))
    await waitFor(() => expect(router.state.location.search).toBe('?yetkinlik=React'))

    await act(() => router.navigate(-1))
    // Liste filtresiz önbellekten gelir; kutu da boşalır
    await waitFor(() => expect(screen.getByLabelText('Yetkinlik')).toHaveValue(''))
  })
})

describe('ilana başvuru', () => {
  beforeEach(() => {
    vi.mocked(api.fetchPublicJob).mockResolvedValue(testJob())
    vi.mocked(api.findMyApplicationForJob).mockResolvedValue(null)
  })

  it('CV seçmeden başvurulmaz; başvurunca başvuru sayfasına gidilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.applyToJob).mockResolvedValue(testApplication({ id: 44, status: 'PROCESSING' }))
    const { router } = renderApp('/aday/ilanlar/10', { user: candidate })

    await user.click(await screen.findByRole('button', { name: 'Başvur' }))
    expect(screen.getByText('Başvurmak için CV’ni seç')).toBeInTheDocument()

    await user.upload(screen.getByLabelText('Başvuru için CV seç'), pdf('ayse.pdf'))
    await user.click(screen.getByRole('button', { name: 'Başvur' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/aday/basvurular/44'))
    expect(vi.mocked(api.applyToJob).mock.calls[0][0]).toBe(10)
  })

  it('daha önce başvurduysa form yerine başvuruya bağlantı; kapanmış ilan anlaşılır biçimde söylenir', async () => {
    vi.mocked(api.findMyApplicationForJob).mockResolvedValueOnce(
      testApplication({ id: 44, status: 'WITHDRAWN' }),
    )
    const { unmount } = renderApp('/aday/ilanlar/10', { user: candidate })
    expect(await screen.findByRole('link', { name: 'Başvurunu gör' })).toHaveAttribute(
      'href',
      '/aday/basvurular/44',
    )
    expect(screen.queryByRole('button', { name: 'Başvur' })).not.toBeInTheDocument()
    unmount()

    // Backend kapalı ilanı adaya 404 ile döndürür
    vi.mocked(api.fetchPublicJob).mockRejectedValue(
      apiError(404, 'RESOURCE_NOT_FOUND', 'İlan bulunamadı: 10'),
    )
    renderApp('/aday/ilanlar/10', { user: candidate })
    expect(await screen.findByText('Bu ilan kapandı ya da kaldırıldı')).toBeInTheDocument()
    expect(within(screen.getByRole('main')).getByRole('link', { name: 'Başvurularım' })).toHaveAttribute(
      'href',
      '/aday/basvurular',
    )
    expect(screen.queryByText('İlan bulunamadı: 10')).not.toBeInTheDocument()
  })

  it('ilanSayfasindaCvKontroluRaporuGosterirVeAyniDosyaylaBasvurur', async () => {
    const user = userEvent.setup()
    vi.mocked(api.checkCv).mockResolvedValue(testReport())
    vi.mocked(api.applyToJob).mockResolvedValue(testApplication({ id: 45, status: 'PROCESSING' }))
    const { router } = renderApp('/aday/ilanlar/10', { user: candidate })

    expect(await screen.findByRole('button', { name: 'Önce CV’mi kontrol et' })).toBeDisabled()
    const file = pdf('ayse.pdf')
    await user.upload(screen.getByLabelText('Başvuru için CV seç'), file)
    await user.click(screen.getByRole('button', { name: 'Önce CV’mi kontrol et' }))

    expect(await screen.findByText(REPORT_VERDICT)).toBeInTheDocument()
    expect(api.checkCv).toHaveBeenCalledWith({ jobId: 10 }, file)
    await user.click(screen.getByRole('button', { name: 'Bu CV ile başvur' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/aday/basvurular/45'))
    expect(vi.mocked(api.applyToJob).mock.calls[0][0]).toBe(10)
    expect(vi.mocked(api.applyToJob).mock.calls[0][1]).toBe(file)
  })

  it('raporlaBasvuruReddedilirseMesajDugmeninYanindaGorunur', async () => {
    const user = userEvent.setup()
    vi.mocked(api.checkCv).mockResolvedValue(testReport())
    vi.mocked(api.applyToJob).mockRejectedValue(apiError(409, 'CONFLICT', 'Bu ilana zaten başvurdunuz.'))
    renderApp('/aday/ilanlar/10', { user: candidate })

    await user.upload(await screen.findByLabelText('Başvuru için CV seç'), pdf())
    await user.click(screen.getByRole('button', { name: 'Önce CV’mi kontrol et' }))
    const applyButton = await screen.findByRole('button', { name: 'Bu CV ile başvur' })
    await user.click(applyButton)

    // Hata, raporun eylem alanında (düğmenin hemen yanında) görünür; yalnızca yan paneldeki forma düşmez
    const actions = applyButton.closest('[data-report-actions]') as HTMLElement
    expect(actions).not.toBeNull()
    expect(await within(actions).findByRole('alert')).toHaveTextContent('Bu ilana zaten başvurdunuz.')
  })

  it('dosyaDegisinceEskiRaporKaybolur', async () => {
    const user = userEvent.setup()
    vi.mocked(api.checkCv).mockResolvedValue(testReport())
    renderApp('/aday/ilanlar/10', { user: candidate })

    await user.upload(await screen.findByLabelText('Başvuru için CV seç'), pdf('bir.pdf'))
    await user.click(screen.getByRole('button', { name: 'Önce CV’mi kontrol et' }))
    expect(await screen.findByText(REPORT_VERDICT)).toBeInTheDocument()

    await user.upload(screen.getByLabelText('Başvuru için CV seç'), pdf('iki.pdf'))
    expect(screen.queryByText(REPORT_VERDICT)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Bu CV ile başvur' })).not.toBeInTheDocument()
  })

  it('CV kontrol hatasında backend mesajı gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.checkCv).mockRejectedValue(apiError(422, 'UNPROCESSABLE', 'Bu ilan başvuruya kapalı.'))
    renderApp('/aday/ilanlar/10', { user: candidate })

    await user.upload(await screen.findByLabelText('Başvuru için CV seç'), pdf())
    await user.click(screen.getByRole('button', { name: 'Önce CV’mi kontrol et' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Bu ilan başvuruya kapalı.')
  })

  it('backend hatası (ör. taranmış PDF) mesajıyla gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.applyToJob).mockRejectedValue(apiError(422, 'UNPROCESSABLE', 'PDF’ten metin çıkarılamadı.'))
    renderApp('/aday/ilanlar/10', { user: candidate })

    await user.upload(await screen.findByLabelText('Başvuru için CV seç'), pdf())
    await user.click(screen.getByRole('button', { name: 'Başvur' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('PDF’ten metin çıkarılamadı.')
  })
})

describe('başvurularım', () => {
  it('durum ve puanla listelenir', async () => {
    vi.mocked(api.fetchMyApplications).mockResolvedValue(
      page([
        testApplication({ id: 1 }),
        testApplication({ id: 2, status: 'PROCESSING', aiMatchScore: null }),
      ]),
    )
    renderApp('/aday/basvurular', { user: candidate })

    const rows = await screen.findAllByRole('listitem')
    expect(within(rows[0]).getByRole('link', { name: 'Backend Geliştirici' })).toHaveAttribute(
      'href',
      '/aday/basvurular/1',
    )
    expect(rows[1]).toHaveTextContent('Analiz ediliyor')
  })
})

describe('başvuru sonucu', () => {
  it('puan, eşleşen yetkinlik ve 4 haftalık plan sırayla gösterilir', async () => {
    vi.mocked(api.fetchMyApplication).mockResolvedValue(
      testDetail({
        careerRoadmap: [
          {
            weekNumber: 2,
            focusTopic: 'Docker',
            actionableTask: 'İmaj yaz',
            expectedOutcome: 'Çalışan imaj',
          },
          { weekNumber: 1, focusTopic: 'Kubernetes', actionableTask: 'Kurulum', expectedOutcome: 'Küme' },
        ],
      }),
    )
    renderApp('/aday/basvurular/100', { user: candidate })

    expect(await screen.findByRole('heading', { name: 'Backend Geliştirici' })).toBeInTheDocument()
    expect(screen.getByText('Spring Boot')).toHaveClass('marker')
    const weeks = within(screen.getByRole('region', { name: '4 haftalık gelişim planı' })).getAllByRole(
      'heading',
      {
        level: 3,
      },
    )
    expect(weeks.map((w) => w.textContent)).toEqual(['1. hafta: Kubernetes', '2. hafta: Docker'])
    // Proje doğrulama soruları İK içindir; aday başvuru sayfasında görmez
    expect(
      screen.queryByText('Ödeme projesinde hangi kilitleme yöntemini kullandınız?'),
    ).not.toBeInTheDocument()
  })

  it('geri çekme iki adımlı onay ister', async () => {
    const user = userEvent.setup()
    vi.mocked(api.withdrawApplication).mockResolvedValue(testApplication({ status: 'WITHDRAWN' }))
    renderApp('/aday/basvurular/100', { user: candidate })

    await user.click(await screen.findByRole('button', { name: 'Başvuruyu geri çek' }))
    expect(api.withdrawApplication).not.toHaveBeenCalled()
    expect(screen.getByText(/tekrar başvuramazsın/)).toBeInTheDocument()
    // Klavye odağı kaybolmaz: onay açılınca "Evet"e, vazgeçince düğmeye döner
    expect(screen.getByRole('button', { name: 'Evet, geri çek' })).toHaveFocus()
    await user.click(screen.getByRole('button', { name: 'Vazgeç' }))
    expect(screen.getByRole('button', { name: 'Başvuruyu geri çek' })).toHaveFocus()
    await user.click(screen.getByRole('button', { name: 'Başvuruyu geri çek' }))
    await user.click(screen.getByRole('button', { name: 'Evet, geri çek' }))

    await waitFor(() => expect(api.withdrawApplication).toHaveBeenCalledWith(100))
  })

  it('başarısız analizi kalan hak kadar tekrar dener; mülakata çağrılmış başvuru geri çekilemez', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchMyApplication).mockResolvedValueOnce(
      testDetail({
        status: 'FAILED',
        aiMatchScore: null,
        errorMessage: 'PDF okunamadı.',
        analysisAttempts: 2,
      }),
    )
    vi.mocked(api.retryAnalysis).mockResolvedValue(testApplication({ status: 'PROCESSING' }))
    const { unmount } = renderApp('/aday/basvurular/100', { user: candidate })

    await user.click(await screen.findByRole('button', { name: 'Tekrar dene (1 hak kaldı)' }))
    await waitFor(() => expect(api.retryAnalysis).toHaveBeenCalledWith(100))
    unmount()

    vi.mocked(api.fetchMyApplication).mockResolvedValue(testDetail({ status: 'SHORTLISTED' }))
    renderApp('/aday/basvurular/100', { user: candidate })
    await screen.findByRole('heading', { name: 'Backend Geliştirici' })
    expect(screen.queryByRole('button', { name: 'Başvuruyu geri çek' })).not.toBeInTheDocument()
  })

  it('geri çekilmiş başvuruda paylaşılan rapor açılabilir; yeni mülakat başlatılamaz', async () => {
    vi.mocked(api.fetchMyApplication).mockResolvedValue(testDetail({ status: 'WITHDRAWN' }))
    vi.mocked(api.fetchInterviewsForApplication).mockResolvedValue([
      testInterview({ id: 7, status: 'COMPLETED', sharedWithRecruiter: true, overallScore: 70 }),
      testInterview({ id: 8, status: 'EXPIRED' }),
    ])
    renderApp('/aday/basvurular/100', { user: candidate })

    expect(await screen.findByRole('heading', { name: 'Mülakat raporların' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Raporu aç' })).toHaveAttribute('href', '/aday/mulakat/7')
    expect(screen.getAllByRole('link', { name: /Raporu aç|Devam et/ })).toHaveLength(1)
    expect(screen.queryByRole('button', { name: 'Mülakat simülasyonunu başlat' })).not.toBeInTheDocument()
  })

  it('başlatma reddedilirse (oturum başka sekmede açıldı) liste yenilenir ve yarım oturuma dönülür', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchInterviewsForApplication)
      .mockResolvedValueOnce([])
      .mockResolvedValue([testInterview({ id: 9, status: 'IN_PROGRESS' })])
    vi.mocked(api.startInterview).mockRejectedValue(
      apiError(409, 'DUPLICATE_RESOURCE', 'Bu başvuru için devam eden bir mülakat oturumu zaten var.'),
    )
    renderApp('/aday/basvurular/100', { user: candidate })

    await user.click(await screen.findByRole('button', { name: 'Mülakat simülasyonunu başlat' }))
    expect(await screen.findByText(/devam eden bir mülakat oturumu/)).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Yarım kalan mülakata dön' })).toHaveAttribute(
      'href',
      '/aday/mulakat/9',
    )
  })

  it('mülakat başlatınca simülatöre gidilir; yarım oturum varsa ona dönülür', async () => {
    const user = userEvent.setup()
    vi.mocked(api.startInterview).mockResolvedValue(liveSession())
    vi.mocked(api.fetchInterview).mockResolvedValue(liveSession())
    const { router, unmount } = renderApp('/aday/basvurular/100', { user: candidate })

    await user.click(await screen.findByRole('button', { name: 'Mülakat simülasyonunu başlat' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/aday/mulakat/3'))
    expect(await screen.findByText('1. soru metni')).toBeInTheDocument()
    unmount()

    vi.mocked(api.fetchInterviewsForApplication).mockResolvedValue([liveSession({ id: 9 })])
    renderApp('/aday/basvurular/100', { user: candidate })
    expect(await screen.findByRole('link', { name: 'Yarım kalan mülakata dön' })).toHaveAttribute(
      'href',
      '/aday/mulakat/9',
    )
    expect(screen.queryByRole('button', { name: 'Mülakat simülasyonunu başlat' })).not.toBeInTheDocument()
  })
})

describe('mülakat simülatörü', () => {
  it('boş cevap gönderilmez; cevap geri bildirimle değerlendirilir ve sıradaki soru gelir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchInterview).mockResolvedValue(liveSession())
    vi.mocked(api.submitAnswer).mockResolvedValue({
      evaluatedTurn: turn(1, {
        candidateAnswer: 'İdempotency anahtarı',
        aiScore: 88,
        feedback: {
          correctPoints: ['İdempotency'],
          missedConcepts: ['Kilitleme'],
          idealApproach: 'Benzersiz anahtar',
        },
      }),
      nextTurn: turn(2, { difficulty: 'HARD' }),
      sessionStatus: 'IN_PROGRESS',
      nextDifficulty: 'HARD',
      overallScore: null,
    })
    renderApp('/aday/mulakat/3', { user: candidate })

    expect(await screen.findByText('Soru 1 / 5')).toBeInTheDocument()
    expect(screen.getByText('Orta')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cevabı gönder' }))
    expect(screen.getByText('Cevap boş olamaz')).toBeInTheDocument()
    expect(api.submitAnswer).not.toHaveBeenCalled()

    await user.type(screen.getByLabelText('Cevabın'), '  İdempotency anahtarı  ')
    await user.click(screen.getByRole('button', { name: 'Cevabı gönder' }))

    expect(await screen.findByText('2. soru metni')).toBeInTheDocument()
    const [sessionId, body] = vi.mocked(api.submitAnswer).mock.calls[0]
    expect(sessionId).toBe(3)
    expect(body.turnNumber).toBe(1)
    expect(body.answer).toBe('İdempotency anahtarı')
    expect(body.timeSpentSeconds).toBeGreaterThanOrEqual(90)
    expect(screen.getByRole('heading', { name: '1. cevabın değerlendirildi' })).toBeInTheDocument()
    expect(screen.getByText('İyi gidiyorsun: sıradaki soru bir kademe zor.')).toBeInTheDocument()
    expect(screen.getByText('Kilitleme')).toBeInTheDocument()
    expect(screen.getByText('Zor')).toBeInTheDocument()
    expect(screen.getByLabelText('Cevabın')).toHaveValue('')
    await waitFor(() =>
      expect(screen.getByRole('heading', { name: '1. cevabın değerlendirildi' })).toHaveFocus(),
    )
  })

  it('yazılan cevap sayfa yenilense de kaybolmaz', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchInterview).mockResolvedValue(liveSession())
    const { unmount } = renderApp('/aday/mulakat/3', { user: candidate })

    await user.type(await screen.findByLabelText('Cevabın'), 'yarım kalan cevap')
    unmount()
    renderApp('/aday/mulakat/3', { user: candidate })
    expect(await screen.findByLabelText('Cevabın')).toHaveValue('yarım kalan cevap')
    expect(answerDraft.read(3, 1)).toBe('yarım kalan cevap')
  })

  it('409 (tur başka sekmede cevaplandı) mesajla gösterilir ve oturum yeniden okunur', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchInterview).mockResolvedValue(liveSession())
    vi.mocked(api.submitAnswer).mockRejectedValue(
      apiError(409, 'DUPLICATE_RESOURCE', 'Bu tur zaten cevaplandı veya sırası gelmedi. Beklenen tur: 2.'),
    )
    renderApp('/aday/mulakat/3', { user: candidate })

    await user.type(await screen.findByLabelText('Cevabın'), 'cevap')
    await user.click(screen.getByRole('button', { name: 'Cevabı gönder' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Beklenen tur: 2.')
    await waitFor(() => expect(api.fetchInterview).toHaveBeenCalledTimes(2))
  })

  it('son cevaptan sonra rapor gösterilir ve İK ile paylaşılabilir', async () => {
    const user = userEvent.setup()
    const answeredTurns = [1, 2, 3, 4].map((n) => turn(n, { candidateAnswer: 'c', aiScore: 70 }))
    vi.mocked(api.fetchInterview).mockResolvedValueOnce(
      liveSession({ currentTurn: 5, turns: [...answeredTurns, turn(5)] }),
    )
    const completed = testInterview({ id: 3, sharedWithRecruiter: false, overallScore: 72 })
    vi.mocked(api.fetchInterview).mockResolvedValue(completed)
    vi.mocked(api.submitAnswer).mockResolvedValue({
      evaluatedTurn: turn(5, { candidateAnswer: 'c', aiScore: 80 }),
      nextTurn: null,
      sessionStatus: 'COMPLETED',
      nextDifficulty: null,
      overallScore: 72,
    })
    vi.mocked(api.shareInterview).mockResolvedValue({ ...completed, sharedWithRecruiter: true })
    renderApp('/aday/mulakat/3', { user: candidate })

    expect(await screen.findByText('Soru 5 / 5')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Cevabın'), 'son cevap')
    await user.click(screen.getByRole('button', { name: 'Cevabı gönder ve bitir' }))

    expect(await screen.findByRole('heading', { name: 'Mülakat raporu' })).toBeInTheDocument()
    expect(await screen.findByText('Eşzamanlılık konusunda güçlü.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'İK ile paylaş' }))
    await waitFor(() => expect(api.shareInterview).toHaveBeenCalledWith(3, true))
    expect(await screen.findByRole('button', { name: 'Paylaşımı kaldır' })).toBeInTheDocument()
  })

  it('süresi dolan oturumda cevap alanı gösterilmez', async () => {
    vi.mocked(api.fetchInterview).mockResolvedValue(
      liveSession({ expiresAt: new Date(Date.now() - 60_000).toISOString() }),
    )
    renderApp('/aday/mulakat/3', { user: candidate })

    expect(await screen.findByRole('heading', { name: 'Oturumun süresi doldu' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Cevabın')).not.toBeInTheDocument()
  })
})

describe('CV kontrolü sayfası', () => {
  it('cvKontroluSayfasiIlanMetniyleRaporAlir: metin ve CV zorunlu; rapor ve saatlik sınır mesajı gösterilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.checkCv)
      .mockResolvedValueOnce(testReport())
      .mockRejectedValueOnce(apiError(429, 'RATE_LIMITED', 'Çok fazla istek. 1 saat sonra tekrar deneyin.'))
    renderApp('/aday/cv-kontrolu', { user: candidate })

    await user.click(await screen.findByRole('button', { name: 'CV’mi kontrol et' }))
    expect(screen.getByText('İlan metnini yapıştır')).toBeInTheDocument()
    expect(screen.getByText('CV’ni seç')).toBeInTheDocument()

    await user.type(screen.getByLabelText('İlan metni'), 'React geliştirici aranıyor')
    await user.upload(screen.getByLabelText('Kontrol için CV seç'), pdf())
    await user.click(screen.getByRole('button', { name: 'CV’mi kontrol et' }))

    expect(await screen.findByText(REPORT_VERDICT)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Bu CV ile başvur' })).not.toBeInTheDocument()
    expect(vi.mocked(api.checkCv).mock.calls[0][0]).toEqual({ jobText: 'React geliştirici aranıyor' })

    await user.click(screen.getByRole('button', { name: 'CV’mi kontrol et' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('1 saat sonra tekrar deneyin')
  })

  it('ilanMetniDegisinceEskiRaporKaybolurVeKontrolSirasindaMetinKilitlenir', async () => {
    const user = userEvent.setup()
    let resolveSecond: (report: CvCheckReport) => void = () => {}
    vi.mocked(api.checkCv)
      .mockResolvedValueOnce(testReport())
      .mockReturnValueOnce(new Promise<CvCheckReport>((resolve) => (resolveSecond = resolve)))
    renderApp('/aday/cv-kontrolu', { user: candidate })

    await user.type(await screen.findByLabelText('İlan metni'), 'React geliştirici aranıyor')
    await user.upload(screen.getByLabelText('Kontrol için CV seç'), pdf())
    await user.click(screen.getByRole('button', { name: 'CV’mi kontrol et' }))
    expect(await screen.findByText(REPORT_VERDICT)).toBeInTheDocument()

    // Rapor eski ilan metnine aittir; metin değişince kaybolur
    await user.type(screen.getByLabelText('İlan metni'), ' (kıdemli)')
    expect(screen.queryByText(REPORT_VERDICT)).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'CV’mi kontrol et' }))
    expect(
      await screen.findByText('Yapay zekâ CV’ni ilanla karşılaştırıyor; bu bir dakikayı bulabilir.'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('İlan metni')).toBeDisabled()
    await act(async () => resolveSecond(testReport()))
    expect(await screen.findByText(REPORT_VERDICT)).toBeInTheDocument()
    expect(screen.getByLabelText('İlan metni')).toBeEnabled()
  })

  it('eskiHizliAnalizAdresiCvKontrolunaYonlenir', async () => {
    const { router } = renderApp('/aday/hizli-analiz', { user: candidate })
    expect(await screen.findByRole('button', { name: 'CV’mi kontrol et' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/aday/cv-kontrolu')
  })
})

describe('ayarlar ve verilerim', () => {
  it('havuz rızası anında kaydedilir; veriler JSON olarak iner', async () => {
    const user = userEvent.setup()
    vi.mocked(api.updateTalentPoolConsent).mockResolvedValue({ ...candidate, talentPoolConsent: true })
    vi.mocked(api.exportMyData).mockResolvedValue(new Blob(['{}']))
    const createObjectURL = vi.fn(() => 'blob:veri')
    Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() })
    renderApp('/aday/ayarlar', { user: candidate })

    const consent = await screen.findByLabelText(/İK uzmanlarının aramalarında görünebilir/)
    expect(consent).not.toBeChecked()
    await user.click(consent)
    await waitFor(() => expect(api.updateTalentPoolConsent).toHaveBeenCalledWith(true))
    await waitFor(() => expect(consent).toBeChecked())

    await user.click(screen.getByRole('button', { name: 'JSON olarak indir' }))
    await waitFor(() => expect(createObjectURL).toHaveBeenCalled())
  })

  it('hesap silme e-posta yazılmadan yapılamaz; silinince girişe dönülür ve bilgi verilir', async () => {
    const user = userEvent.setup()
    vi.mocked(api.deleteMyAccount).mockResolvedValue()
    const { router } = renderApp('/aday/ayarlar', { user: candidate })

    const button = await screen.findByRole('button', { name: 'Hesabımı kalıcı olarak sil' })
    expect(button).toBeDisabled()
    await user.type(screen.getByLabelText(/e-posta adresini yaz/), 'yanlis@example.com')
    expect(button).toBeDisabled()
    await user.clear(screen.getByLabelText(/e-posta adresini yaz/))
    await user.type(screen.getByLabelText(/e-posta adresini yaz/), 'AYSE@example.com')
    await user.click(button)

    expect(await screen.findByText('Hesabın ve tüm kişisel verilerin silindi.')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/giris')
    expect(api.deleteMyAccount).toHaveBeenCalledTimes(1)
  })
})

describe('yetki', () => {
  it('İK aday sayfalarını ve simülatörü açamaz', async () => {
    const recruiter = testUser({ id: 1, role: 'RECRUITER' })
    vi.mocked(authApi.fetchSseTicket).mockReturnValue(new Promise(() => {}))
    const { router } = renderApp('/aday/mulakat/3', { user: recruiter })

    await waitFor(() => expect(router.state.location.pathname).not.toBe('/aday/mulakat/3'))
    expect(api.fetchInterview).not.toHaveBeenCalled()
    await act(async () => {})
  })
})
