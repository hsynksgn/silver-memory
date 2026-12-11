import { useMutation, useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import { downloadCv, fetchApplication, fetchApplicationInterviews } from '../../api/recruiter'
import type { ApplicationDetail } from '../../api/types'
import { formatDate, saveBlob } from '../../components/format'
import { SOURCE_LABEL, SUSPICIOUS_HINT } from '../../components/labels'
import { ErrorState, Loading } from '../../components/states'
import { StatusBadge, SuspiciousFlag } from '../../components/status'
import { PageBody, PageHero, Panel } from '../../components/PageHero'
import { MatchBar, ScoreRing } from '../../components/viz'
import { Alert, Button } from '../../components/ui'
import { SkillList, TextList } from '../../components/analysis'
import { InterviewReport } from '../../components/InterviewReport'
import { availableDecisions, DECISION_LABEL, useDecision, useReanalyze } from '../../recruiter/useDecision'

/** Backend: ApplicationStatusTransitions.MAX_ANALYSIS_ATTEMPTS */
const MAX_ANALYSIS_ATTEMPTS = 3

/**
 * Başvuru detayı (İK): puan ve gerekçesi, eşleşen/eksik yetkinlikler, güçlü yönler, proje doğrulama soruları,
 * karar düğmeleri, CV indirme, yeniden analiz ve adayın paylaştığı mülakat raporları.
 */
export function ApplicationDetailPage() {
  const id = Number(useParams().applicationId)
  const application = useQuery({
    queryKey: queryKeys.application(id),
    queryFn: () => fetchApplication(id),
    // Analiz sürerken sonuç SSE ile gelir; bağlantı koparsa diye 10 sn'de bir de yoklanır
    refetchInterval: (query) => (query.state.data?.status === 'PROCESSING' ? 10_000 : false),
  })

  if (application.isPending) return <Loading label="Başvuru yükleniyor" />
  if (application.isError)
    return <ErrorState error={application.error} onRetry={() => application.refetch()} />
  return <Detail application={application.data} />
}

function Detail({ application: app }: { application: ApplicationDetail }) {
  const decision = useDecision()
  const reanalyze = useReanalyze()
  const cv = useMutation({
    mutationFn: () => downloadCv(app.id),
    onSuccess: ({ blob, fileName }) => saveBlob(blob, fileName),
  })
  const actionError = decision.error ?? reanalyze.error ?? cv.error
  const name = app.candidateFullName ?? 'Adı okunamadı'
  const attemptsLeft = MAX_ANALYSIS_ATTEMPTS - app.analysisAttempts
  const analyzed = app.aiMatchScore !== null

  return (
    <article>
      <PageHero
        title={name}
        back={{ to: `/ik/ilanlar/${app.jobId}`, label: app.jobTitle }}
        subtitle={
          <>
            {SOURCE_LABEL[app.source]}, {formatDate(app.appliedAt)}
            {app.candidateEmail && (
              <>
                {', '}
                <a href={`mailto:${app.candidateEmail}`} className="text-white underline underline-offset-4">
                  {app.candidateEmail}
                </a>
              </>
            )}
          </>
        }
        aside={
          analyzed ? (
            <ScoreRing value={app.aiMatchScore} size={168} label="eşleşme puanı" onDark />
          ) : undefined
        }
      >
        <div className="flex flex-wrap items-center gap-3">
          <StatusBadge status={app.status} />
          {app.suspiciousScore && <SuspiciousFlag />}
          {availableDecisions(app.status).map((value) => (
            <Button
              key={value}
              variant={value === 'SHORTLISTED' ? 'primary' : 'secondary'}
              busy={decision.isPending && decision.variables?.decision === value}
              disabled={decision.isPending}
              onClick={() => decision.mutate({ id: app.id, decision: value })}
            >
              {DECISION_LABEL[value]}
            </Button>
          ))}
          <Button variant="secondary" busy={cv.isPending} onClick={() => cv.mutate()}>
            CV’yi indir
          </Button>
        </div>
      </PageHero>

      <PageBody>
        {actionError && <Alert tone="danger">{getErrorMessage(actionError)}</Alert>}

        {app.status === 'PROCESSING' && (
          <Panel>
            <p>CV analiz ediliyor. Sonuç gelince bu sayfa kendiliğinden güncellenir.</p>
          </Panel>
        )}
        {app.status === 'FAILED' && (
          <Panel>
            <div className="space-y-3">
              <Alert tone="danger">{app.errorMessage ?? 'Analiz tamamlanamadı.'}</Alert>
              {attemptsLeft > 0 ? (
                <Button busy={reanalyze.isPending} onClick={() => reanalyze.mutate(app.id)}>
                  Yeniden analiz et ({attemptsLeft} hak kaldı)
                </Button>
              ) : (
                <p className="text-sm text-ink-soft">
                  Yeniden analiz hakkı doldu. CV’yi indirip elle değerlendirebilirsin.
                </p>
              )}
            </div>
          </Panel>
        )}

        {analyzed && (
          <div className="grid items-start gap-8 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
            <div className="space-y-8">
              <section aria-labelledby="puan" className="panel p-6 sm:p-8">
                <h2 id="puan" className="text-xl font-bold">
                  Eşleşme puanı
                </h2>
                {app.suspiciousScore && <p className="mt-3 text-sm text-danger">{SUSPICIOUS_HINT}</p>}
                <p className="mt-3 max-w-prose leading-relaxed">{app.aiScoreRationale}</p>
                <div className="mt-6">
                  <MatchBar
                    matched={app.aiMatchedSkills?.length ?? 0}
                    missing={app.aiMissingSkills?.length ?? 0}
                  />
                </div>
              </section>

              <section aria-labelledby="yetkinlikler" className="panel p-6 sm:p-8">
                <h2 id="yetkinlikler" className="text-xl font-bold">
                  Yetkinlikler
                </h2>
                <SkillList title="CV’de bulunanlar" skills={app.aiMatchedSkills} marked />
                <SkillList title="Bulunamayanlar" skills={app.aiMissingSkills} />
                {app.aiSummary && (
                  <>
                    <h3 className="mt-6 text-sm font-semibold text-ink-soft">Özet</h3>
                    <p className="mt-1 max-w-prose leading-relaxed text-ink-soft">{app.aiSummary}</p>
                  </>
                )}
              </section>

              <InterviewSection applicationId={app.id} />
            </div>

            <aside className="panel space-y-10 bg-gradient-to-b from-ice to-sheet p-6 sm:p-8">
              <TextList title="Güçlü yönler" items={app.aiStrengths} />
              <TextList
                title="Mülakatta sorulabilecekler"
                description="CV’deki projelerin gerçekten adaya ait olduğunu anlamak için."
                items={app.projectVerificationQuestions}
              />
            </aside>
          </div>
        )}
      </PageBody>
    </article>
  )
}

/** Paylaşılan mülakat raporları; aday paylaşmadıysa İK hiçbir oturumu görmez (backend süzer). */
function InterviewSection({ applicationId }: { applicationId: number }) {
  const interviews = useQuery({
    queryKey: queryKeys.applicationInterviews(applicationId),
    queryFn: () => fetchApplicationInterviews(applicationId),
  })
  return (
    <section aria-labelledby="mulakat" className="panel p-6 sm:p-8">
      <h2 id="mulakat" className="text-xl font-bold">
        Mülakat raporu
      </h2>
      <div className="mt-3">
        {interviews.isPending ? (
          <Loading label="Mülakatlar yükleniyor" />
        ) : interviews.isError ? (
          <ErrorState error={interviews.error} onRetry={() => interviews.refetch()} />
        ) : interviews.data.length === 0 ? (
          <p className="max-w-prose text-ink-soft">
            Aday henüz bir mülakat raporu paylaşmadı. Aday, platformdaki teknik mülakat pratiğini tamamlayıp
            sonucu paylaşırsa burada görünür.
          </p>
        ) : (
          <div className="space-y-6">
            {interviews.data.map((session) => (
              <InterviewReport key={session.id} session={session} />
            ))}
          </div>
        )}
      </div>
    </section>
  )
}
