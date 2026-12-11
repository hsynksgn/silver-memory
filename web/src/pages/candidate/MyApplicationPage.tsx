import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { fetchInterviewsForApplication, fetchMyApplication, startInterview } from '../../api/candidate'
import { getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import type { ApplicationDetail, InterviewSession } from '../../api/types'
import {
  canWithdraw,
  interviewStartState,
  isActiveSession,
  MAX_ANALYSIS_ATTEMPTS,
} from '../../candidate/rules'
import { useRetryAnalysis, useWithdraw } from '../../candidate/useWithdraw'
import { Roadmap, SkillList, TextList } from '../../components/analysis'
import { ConfirmButton } from '../../components/ConfirmButton'
import { formatDate, formatDateTime } from '../../components/format'
import { PageBody, PageHero, Panel } from '../../components/PageHero'
import { ErrorState, Loading } from '../../components/states'
import { MatchBar, ScoreRing } from '../../components/viz'
import { Score, StatusBadge } from '../../components/status'
import { buttonClass } from '../../components/styles'
import { Alert, Button } from '../../components/ui'

/**
 * Adayın başvuru sonucu: uyum puanı ve gerekçesi, CV'de bulunan/bulunmayan yetkinlikler, 4 haftalık gelişim planı
 * ve mülakat simülasyonu. Analiz sürerken sonuç SSE ile gelir; bağlantı koparsa diye 10 sn'de bir de yoklanır.
 */
export function MyApplicationPage() {
  const id = Number(useParams().applicationId)
  const application = useQuery({
    queryKey: queryKeys.application(id),
    queryFn: () => fetchMyApplication(id),
    refetchInterval: (query) => (query.state.data?.status === 'PROCESSING' ? 10_000 : false),
  })

  if (application.isPending) return <Loading label="Başvuru yükleniyor" />
  if (application.isError)
    return <ErrorState error={application.error} onRetry={() => application.refetch()} />
  return <Result application={application.data} />
}

function Result({ application: app }: { application: ApplicationDetail }) {
  const withdraw = useWithdraw()
  const retry = useRetryAnalysis()
  const attemptsLeft = MAX_ANALYSIS_ATTEMPTS - app.analysisAttempts
  const analyzed = app.aiMatchScore !== null && app.status !== 'WITHDRAWN'
  const actionError = withdraw.error ?? retry.error

  return (
    <article>
      <PageHero
        title={app.jobTitle}
        back={{ to: '/aday/basvurular', label: 'Başvurularım' }}
        subtitle={
          <>
            {app.companyName}, {formatDate(app.appliedAt)} tarihinde başvurdun.{' '}
            <Link
              to={`/aday/ilanlar/${app.jobId}`}
              className="font-semibold text-white underline underline-offset-4"
            >
              İlanı gör
            </Link>
          </>
        }
        aside={
          analyzed ? <ScoreRing value={app.aiMatchScore} size={176} label="uyum puanı" onDark /> : undefined
        }
      >
        <div className="flex flex-wrap items-center gap-4">
          <StatusBadge status={app.status} />
          {canWithdraw(app.status) && (
            <ConfirmButton
              label="Başvuruyu geri çek"
              confirmLabel="Evet, geri çek"
              busy={withdraw.isPending}
              onConfirm={() => withdraw.mutate(app.id)}
            >
              Geri çekilen başvuru yeniden açılamaz ve bu ilana tekrar başvuramazsın.
            </ConfirmButton>
          )}
        </div>
      </PageHero>

      <PageBody>
        {actionError && <Alert tone="danger">{getErrorMessage(actionError)}</Alert>}

        {app.status === 'PROCESSING' && (
          <Panel>
            <div className="flex items-center gap-5">
              <span
                aria-hidden
                className="size-10 shrink-0 animate-spin rounded-full border-4 border-ice border-r-brand motion-reduce:animate-none"
              />
              <p>CV’in ilanla karşılaştırılıyor. Sonuç birkaç dakika içinde bu sayfada görünür.</p>
            </div>
          </Panel>
        )}
        {app.status === 'FAILED' && (
          <Panel>
            <div className="space-y-3">
              <Alert tone="danger">{app.errorMessage ?? 'CV’in analiz edilemedi.'}</Alert>
              {attemptsLeft > 0 && (
                <Button busy={retry.isPending} onClick={() => retry.mutate(app.id)}>
                  Tekrar dene ({attemptsLeft} hak kaldı)
                </Button>
              )}
            </div>
          </Panel>
        )}
        {app.status === 'WITHDRAWN' && (
          <>
            <Panel>
              <p className="text-ink-soft">Bu başvuruyu geri çektin; yeni mülakat başlatılamaz.</p>
            </Panel>
            {/* İK, daha önce paylaşılmış raporu görmeye devam eder; aday paylaşımı buradan geri alabilmeli */}
            <InterviewSection application={app} withdrawn />
          </>
        )}

        {analyzed && (
          <>
            <div className="grid items-start gap-8 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
              <section aria-labelledby="uyum" className="panel p-6 sm:p-8">
                <h2 id="uyum" className="text-xl font-bold">
                  Uyum puanı
                </h2>
                <p className="mt-3 max-w-prose leading-relaxed">{app.aiScoreRationale}</p>
                <div className="mt-6">
                  <MatchBar
                    matched={app.aiMatchedSkills?.length ?? 0}
                    missing={app.aiMissingSkills?.length ?? 0}
                  />
                </div>
                <SkillList title="CV’nde bulunanlar" skills={app.aiMatchedSkills} marked />
                <SkillList title="İlanın istediği ama CV’nde görünmeyenler" skills={app.aiMissingSkills} />
                {app.aiSummary && (
                  <p className="mt-6 max-w-prose leading-relaxed text-ink-soft">{app.aiSummary}</p>
                )}
              </section>
              {/* Proje doğrulama soruları İK içindir (Senaryo 1.3); aday önceden görürse işlevini yitirir */}
              {app.aiStrengths && app.aiStrengths.length > 0 && (
                <div className="panel bg-gradient-to-b from-ice to-sheet p-6 sm:p-8">
                  <TextList title="Güçlü yönlerin" items={app.aiStrengths} />
                </div>
              )}
            </div>

            <div className="panel p-6 sm:p-8">
              <Roadmap weeks={app.careerRoadmap} />
            </div>
            <InterviewSection application={app} />
          </>
        )}
      </PageBody>
    </article>
  )
}

const SESSION_TEXT: Record<InterviewSession['status'], string> = {
  IN_PROGRESS: 'Devam ediyor',
  COMPLETED: 'Tamamlandı',
  EXPIRED: 'Süresi doldu',
}

/**
 * Mülakat simülasyonu: başlatma, devam etme ve geçmiş oturumlar. Geri çekilmiş başvuruda yalnızca tamamlanmış
 * oturumların raporları gösterilir (paylaşımı kaldırabilmek için); öyle bir oturum yoksa bölüm görünmez.
 */
function InterviewSection({
  application,
  withdrawn = false,
}: {
  application: ApplicationDetail
  withdrawn?: boolean
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const sessions = useQuery({
    queryKey: queryKeys.applicationInterviews(application.id),
    queryFn: () => fetchInterviewsForApplication(application.id),
  })
  const start = useMutation({
    mutationFn: () => startInterview(application.id),
    onSuccess: (session) => {
      queryClient.setQueryData(queryKeys.interview(session.id), session)
      void queryClient.invalidateQueries({ queryKey: queryKeys.applicationInterviews(application.id) })
      navigate(`/aday/mulakat/${session.id}`)
    },
    // Ör. 409: oturum başka sekmede başlatıldı. Liste yenilenir; "Başlat" yerine "Yarım kalan mülakata dön" çıkar
    onError: () =>
      void queryClient.invalidateQueries({ queryKey: queryKeys.applicationInterviews(application.id) }),
  })
  const visible = withdrawn
    ? sessions.data?.filter((session) => session.status === 'COMPLETED')
    : sessions.data

  if (withdrawn && (!visible || visible.length === 0)) return null

  return (
    <section aria-labelledby="mulakat" className="panel p-6 sm:p-8">
      <h2 id="mulakat" className="text-xl font-bold">
        {withdrawn ? 'Mülakat raporların' : 'Mülakat simülasyonu'}
      </h2>
      <p className="mt-1 max-w-prose text-ink-soft">
        {withdrawn
          ? 'Paylaştığın raporlar İK’ya görünmeye devam eder. Paylaşımı kaldırmak için raporu aç.'
          : 'CV’ndeki projelere ve bu ilana göre beş teknik soru. Her cevabını puanlayıp ne eksik kaldığını söyler; iyi cevap verdikçe sorular zorlaşır. Bir oturum 60 dakika açık kalır. İstersen raporu İK ile paylaşabilirsin.'}
      </p>
      <div className="mt-5">
        {sessions.isPending ? (
          <Loading label="Mülakatlar yükleniyor" />
        ) : sessions.isError ? (
          <ErrorState error={sessions.error} onRetry={() => sessions.refetch()} />
        ) : (
          <>
            {!withdrawn && (
              <StartControl
                application={application}
                sessions={sessions.data}
                busy={start.isPending}
                onStart={() => start.mutate()}
              />
            )}
            {start.isError && (
              <div className="mt-4">
                <Alert tone="danger">{getErrorMessage(start.error)}</Alert>
              </div>
            )}
            {visible && visible.length > 0 && (
              <ul className="mt-6 divide-y divide-rule border-y border-rule">
                {visible.map((session) => (
                  <li key={session.id} className="flex flex-wrap items-center gap-x-8 gap-y-2 py-3">
                    <div className="min-w-0 flex-1">
                      <p className="font-semibold">{formatDateTime(session.startedAt)}</p>
                      <p className="text-sm text-ink-soft">
                        {isActiveSession(session) || session.status !== 'IN_PROGRESS'
                          ? SESSION_TEXT[session.status]
                          : SESSION_TEXT.EXPIRED}
                        {session.status === 'COMPLETED' &&
                          (session.sharedWithRecruiter ? ', İK ile paylaşıldı' : ', paylaşılmadı')}
                      </p>
                    </div>
                    <Score value={session.overallScore} />
                    {(session.status === 'COMPLETED' || isActiveSession(session)) && (
                      <Link
                        to={`/aday/mulakat/${session.id}`}
                        className="font-semibold underline underline-offset-4"
                      >
                        {session.status === 'COMPLETED' ? 'Raporu aç' : 'Devam et'}
                      </Link>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
      </div>
    </section>
  )
}

function StartControl({
  application,
  sessions,
  busy,
  onStart,
}: {
  application: ApplicationDetail
  sessions: InterviewSession[]
  busy: boolean
  onStart: () => void
}) {
  const state = interviewStartState(application.status, sessions)
  if (state.canStart) {
    return (
      <div className="flex flex-wrap items-center gap-4">
        <Button busy={busy} onClick={onStart}>
          {busy ? 'İlk soru hazırlanıyor' : 'Mülakat simülasyonunu başlat'}
        </Button>
        <span className="text-sm text-ink-soft">{state.remaining} oturum hakkın var</span>
      </div>
    )
  }
  if (state.reason === 'in-progress') {
    return (
      <Link to={`/aday/mulakat/${state.activeSessionId}`} className={buttonClass('primary')}>
        Yarım kalan mülakata dön
      </Link>
    )
  }
  if (state.reason === 'limit') {
    return <p className="text-sm text-ink-soft">Bu başvuru için mülakat hakkını doldurdun.</p>
  }
  return null
}
