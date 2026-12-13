import { useMutation, useQuery, useQueryClient, type UseQueryResult } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { applyToJob, checkCv, fetchPublicJob, findMyApplicationForJob } from '../../api/candidate'
import { getApiError, getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import type { Application, CvCheckReport, Job } from '../../api/types'
import { CvCheckReportView } from '../../components/CvCheckReport'
import { formatDate } from '../../components/format'
import { PdfDrop } from '../../components/PdfDrop'
import { PageBody, PageHero, Panel } from '../../components/PageHero'
import { EmptyState, ErrorState, Loading } from '../../components/states'
import { StatTile } from '../../components/viz'
import { StatusBadge } from '../../components/status'
import { Alert, Button } from '../../components/ui'
import type { UseMutationResult } from '@tanstack/react-query'

/** İlan detayı ve başvuru. Aynı ilana bir kez başvurulabilir; başvurduysa form yerine başvuruya bağlantı gösterilir. */
export function JobDetailPage() {
  const jobId = Number(useParams().jobId)
  const job = useQuery({ queryKey: queryKeys.publicJob(jobId), queryFn: () => fetchPublicJob(jobId) })

  if (job.isPending) return <Loading label="İlan yükleniyor" />
  // Backend kapalı ilanı sahibi dışındakilere 404 döndürür; aday için "kapandı" demek "bulunamadı"dan daha açık
  if (job.isError && getApiError(job.error)?.code === 'RESOURCE_NOT_FOUND') return <ClosedJob />
  if (job.isError) return <ErrorState error={job.error} onRetry={() => job.refetch()} />
  return <JobDetail job={job.data} />
}

function ClosedJob() {
  return (
    <>
      <PageHero title="İlan" back={{ to: '/aday/ilanlar', label: 'İlanlar' }} />
      <PageBody>
        <EmptyState title="Bu ilan kapandı ya da kaldırıldı">
          Yeni başvuru alınmıyor. Daha önce başvurduysan sonucun{' '}
          <Link to="/aday/basvurular" className="font-semibold text-brand-deep underline underline-offset-4">
            Başvurularım
          </Link>
          ’da duruyor; açık ilanlar için{' '}
          <Link to="/aday/ilanlar" className="font-semibold text-brand-deep underline underline-offset-4">
            ilanlara
          </Link>{' '}
          göz at.
        </EmptyState>
      </PageBody>
    </>
  )
}

function JobDetail({ job }: { job: Job }) {
  const existing = useQuery({
    queryKey: [...queryKeys.myApplicationsAll, 'for-job', job.id],
    queryFn: () => findMyApplicationForJob(job.id),
  })
  const flow = useApplyFlow(job.id)
  // Rapor yalnızca başvuru formu görünürken (daha önce başvurulmamışken) anlamlıdır
  const report = !existing.data && flow.check.data
  return (
    <article>
      <PageHero
        title={job.title}
        back={{ to: '/aday/ilanlar', label: 'İlanlar' }}
        subtitle={`${job.companyName}, ${formatDate(job.createdAt)} tarihinde açıldı`}
      >
        <dl className="flex flex-wrap gap-3">
          <StatTile onDark label="Deneyim" value={`${job.minExperienceYears}+ yıl`} />
          <StatTile onDark label="Aranan yetkinlik" value={job.requiredSkills.length} />
        </dl>
      </PageHero>
      <PageBody>
        <div className="grid items-start gap-8 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
          <Panel title="İlan" id="ilan">
            <h3 className="text-sm font-semibold text-ink-soft">Aranan yetkinlikler</h3>
            <ul className="mt-3 flex flex-wrap gap-2">
              {job.requiredSkills.map((skill) => (
                <li
                  key={skill}
                  className="rounded-full bg-ice px-3 py-1 text-sm font-semibold text-brand-deep"
                >
                  {skill}
                </li>
              ))}
            </ul>
            <p className="mt-8 max-w-prose whitespace-pre-line leading-relaxed">{job.description}</p>
          </Panel>
          <aside className="lg:sticky lg:top-6">
            <ApplyPanel existing={existing} flow={flow} />
          </aside>
        </div>
        {report && (
          <div className="rise mt-8">
            <CvCheckReportView
              report={report}
              actions={
                <>
                  <Button
                    busy={flow.apply.isPending}
                    onClick={() => flow.file && flow.apply.mutate(flow.file)}
                  >
                    Bu CV ile başvur
                  </Button>
                  {/* Kapalı ilan (422), mükerrer başvuru (409) ya da sınır (429) düğmenin yanında söylenir */}
                  {flow.apply.isError && (
                    <div className="w-full">
                      <Alert tone="danger">{getErrorMessage(flow.apply.error)}</Alert>
                    </div>
                  )}
                </>
              }
            />
          </div>
        )}
      </PageBody>
    </article>
  )
}

function ApplyPanel({ existing, flow }: { existing: UseQueryResult<Application | null>; flow: ApplyFlow }) {
  return (
    <section
      aria-labelledby="basvur"
      className="panel border-brand/30 p-6 shadow-[0_24px_50px_-30px_rgba(26,115,232,0.7)] sm:p-8"
    >
      <h2 id="basvur" className="text-2xl font-bold">
        Başvur
      </h2>
      {existing.isPending ? (
        <Loading label="Başvuru durumu kontrol ediliyor" />
      ) : existing.isError ? (
        <ErrorState error={existing.error} onRetry={() => existing.refetch()} />
      ) : existing.data ? (
        <AlreadyApplied application={existing.data} />
      ) : (
        <ApplyForm flow={flow} />
      )}
    </section>
  )
}

function AlreadyApplied({ application }: { application: Application }) {
  return (
    <div className="mt-3 space-y-3">
      <p className="text-ink-soft">Bu ilana {formatDate(application.appliedAt)} tarihinde başvurdun.</p>
      <StatusBadge status={application.status} />
      <p>
        <Link
          to={`/aday/basvurular/${application.id}`}
          className="font-semibold underline underline-offset-4"
        >
          Başvurunu gör
        </Link>
      </p>
    </div>
  )
}

/** Başvuru formunun ve CV kontrolünün ortak durumu; rapor formun dışında (tam genişlikte) gösterilebilsin diye yukarıda tutulur. */
interface ApplyFlow {
  file: File | null
  setFile: (file: File | null) => void
  fileError: string | undefined
  setFileError: (message: string | undefined) => void
  apply: UseMutationResult<Application, Error, File>
  check: UseMutationResult<CvCheckReport, Error, File>
}

/** Başvuru mutasyonu, CV kontrolü mutasyonu ve seçilen dosya. Dosya değişince eski rapor ve hatalar silinir. */
function useApplyFlow(jobId: number): ApplyFlow {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [file, setFileState] = useState<File | null>(null)
  const [fileError, setFileError] = useState<string>()
  const apply = useMutation({
    mutationFn: (cv: File) => applyToJob(jobId, cv),
    onSuccess: (application) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.myApplicationsAll })
      navigate(`/aday/basvurular/${application.id}`)
    },
  })
  const check = useMutation({ mutationFn: (cv: File) => checkCv({ jobId }, cv) })
  const setFile = (next: File | null) => {
    setFileState(next)
    setFileError(undefined)
    apply.reset()
    // Rapor yalnızca kontrol edilen dosyaya aittir; başka dosyayla başvurulmasın
    check.reset()
  }
  return { file, setFile, fileError, setFileError, apply, check }
}

function ApplyForm({ flow }: { flow: ApplyFlow }) {
  const { file, setFile, fileError, setFileError, apply, check } = flow
  const busy = apply.isPending || check.isPending

  return (
    <div className="mt-3 space-y-4">
      <p className="text-sm text-ink-soft">
        CV’ni yapay zekâ ilanla karşılaştırır; uyum puanını, eksiklerini ve sana özel 4 haftalık bir gelişim
        planını birkaç dakika içinde görürsün.
      </p>
      <PdfDrop label="Başvuru için CV seç" file={file} onChange={setFile} error={fileError} disabled={busy} />
      {apply.isError && <Alert tone="danger">{getErrorMessage(apply.error)}</Alert>}
      {check.isError && <Alert tone="danger">{getErrorMessage(check.error)}</Alert>}
      <Button
        className="w-full"
        busy={apply.isPending}
        disabled={check.isPending}
        onClick={() => (file ? apply.mutate(file) : setFileError('Başvurmak için CV’ni seç'))}
      >
        Başvur
      </Button>
      <Button
        variant="secondary"
        className="w-full"
        busy={check.isPending}
        disabled={!file || apply.isPending}
        onClick={() => file && check.mutate(file)}
      >
        {check.isPending ? 'CV kontrol ediliyor…' : 'Önce CV’mi kontrol et'}
      </Button>
    </div>
  )
}
