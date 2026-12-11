import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, NavLink, Outlet, useParams } from 'react-router'
import { getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import { fetchJob, fetchJobStats, setJobActive } from '../../api/recruiter'
import type { ApplicationStatus, Job, JobStats } from '../../api/types'
import { formatDate } from '../../components/format'
import { PageBody, PageHero, Panel } from '../../components/PageHero'
import { ErrorState, Loading } from '../../components/states'
import { BarList, ColumnChart, ScoreRing, StatTile } from '../../components/viz'
import { buttonClass } from '../../components/styles'
import { Alert, Button } from '../../components/ui'

const TABS = [
  { to: '', label: 'Başvurular', end: true },
  { to: 'karsilastir', label: 'Karşılaştır' },
  { to: 'yukle', label: 'CV yükle' },
  { to: 'havuz', label: 'Yetenek havuzu' },
  { to: 'ilan', label: 'İlan metni' },
]

/**
 * Bir ilanın çalışma alanı: üstte ilan özeti, istatistikler ve eylemler; altta sekmeler
 * (başvurular, karşılaştırma, toplu yükleme, yetenek havuzu, ilan metni).
 */
export function JobLayout() {
  const jobId = Number(useParams().jobId)
  const job = useQuery({ queryKey: queryKeys.job(jobId), queryFn: () => fetchJob(jobId) })

  if (job.isPending) return <Loading label="İlan yükleniyor" />
  if (job.isError) return <ErrorState error={job.error} onRetry={() => job.refetch()} />

  return (
    <div>
      <JobHeader job={job.data} />
      <nav
        aria-label="İlan bölümleri"
        className="relative mt-8 flex gap-1 overflow-x-auto rounded-2xl bg-sheet p-1.5 ring-1 ring-rule"
      >
        {TABS.map((tab) => (
          <NavLink
            key={tab.label}
            to={tab.to}
            end={tab.end}
            className={({ isActive }) =>
              `whitespace-nowrap rounded-xl px-4 py-2 text-sm font-semibold transition-colors ${
                isActive ? 'bg-brand text-white shadow' : 'text-ink-soft hover:bg-ice hover:text-brand-deep'
              }`
            }
          >
            {tab.label}
          </NavLink>
        ))}
      </nav>
      {/* Sekme içeriği beyaz panelde: tablolar ve formlar zeminden ayrışır */}
      <div className="panel mt-4 p-5 sm:p-8">
        <Outlet context={job.data} />
      </div>
    </div>
  )
}

function JobHeader({ job }: { job: Job }) {
  const queryClient = useQueryClient()
  const stats = useQuery({
    queryKey: queryKeys.jobStats(job.id),
    queryFn: () => fetchJobStats(job.id),
    // Adayın kendi başvurusunun analiz sonucu İK'ya SSE ile gelmez (backend yalnızca adaya bildirir);
    // analiz süren başvuru varken sayılar yoklanır
    refetchInterval: (query) => ((query.state.data?.countsByStatus.PROCESSING ?? 0) > 0 ? 10_000 : false),
  })
  const toggle = useMutation({
    mutationFn: () => setJobActive(job.id, !job.active),
    onSuccess: (saved) => {
      queryClient.setQueryData(queryKeys.job(saved.id), saved)
      void queryClient.invalidateQueries({ queryKey: queryKeys.myJobsAll })
    },
  })

  const counts = stats.data?.countsByStatus ?? {}
  const waiting = counts.ANALYZED ?? 0
  const processing = counts.PROCESSING ?? 0

  const total = stats.data?.totalApplications ?? 0

  return (
    <header>
      <PageHero
        title={job.title}
        back={{ to: '/ik', label: 'İlanlarım' }}
        subtitle={
          <>
            {job.companyName}, en az {job.minExperienceYears} yıl deneyim.{' '}
            {job.active ? (
              <span className="font-semibold text-emerald-300">Yayında</span>
            ) : (
              <span>{formatDate(job.closedAt)} tarihinde kapatıldı.</span>
            )}
          </>
        }
        aside={
          total > 0 && stats.data ? (
            <ScoreRing
              value={stats.data.averageScore === null ? null : Math.round(stats.data.averageScore)}
              size={168}
              label="ortalama puan"
              onDark
            />
          ) : undefined
        }
      >
        <div className="flex flex-wrap items-center gap-3">
          {total > 0 && (
            <dl className="flex flex-wrap gap-3">
              <StatTile onDark label="başvuru" value={total} />
              <StatTile onDark label="karar bekliyor" value={waiting} />
              <StatTile onDark label="mülakata çağrıldı" value={counts.SHORTLISTED ?? 0} />
            </dl>
          )}
          <div className="flex gap-2">
            <Link to={`/ik/ilanlar/${job.id}/duzenle`} className={buttonClass('secondary')}>
              Düzenle
            </Link>
            <Button variant="secondary" busy={toggle.isPending} onClick={() => toggle.mutate()}>
              {job.active ? 'İlanı kapat' : 'Yeniden yayınla'}
            </Button>
          </div>
        </div>
      </PageHero>

      <PageBody>
        {toggle.isError && <Alert tone="danger">{getErrorMessage(toggle.error)}</Alert>}
        {!job.active && (
          <Alert>
            Kapalı ilana yeni başvuru alınmaz ve CV yüklenemez. Mevcut başvuruları değerlendirmeye devam
            edebilirsin.
          </Alert>
        )}
        {stats.data && total > 0 && <Overview stats={stats.data} processing={processing} />}
      </PageBody>
    </header>
  )
}

const DISTRIBUTION_BUCKETS = ['0-24', '25-49', '50-74', '75-100']

/** İlanın özeti: puan dağılımı (sütun) ve durumlara göre başvuru sayısı (yatay çubuk). */
function Overview({ stats, processing }: { stats: JobStats; processing: number }) {
  const statuses: { key: ApplicationStatus; label: string }[] = [
    { key: 'ANALYZED', label: 'karar bekliyor' },
    { key: 'SHORTLISTED', label: 'mülakata çağrıldı' },
    { key: 'REJECTED', label: 'reddedildi' },
    { key: 'PROCESSING', label: 'analiz ediliyor' },
    { key: 'FAILED', label: 'analiz başarısız' },
    { key: 'WITHDRAWN', label: 'geri çekildi' },
  ]
  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <Panel title="Puan dağılımı" description="Analizi biten başvuruların uyum puanına göre dağılımı.">
        <ColumnChart
          caption="Puan aralığına göre başvuru sayısı"
          data={DISTRIBUTION_BUCKETS.map((bucket) => ({
            label: bucket,
            value: stats.scoreDistribution[bucket] ?? 0,
            hint: `${bucket} puan: ${stats.scoreDistribution[bucket] ?? 0} başvuru`,
          }))}
        />
      </Panel>
      <Panel
        title="Durumlara göre"
        description={
          processing > 0
            ? `${processing} başvurunun analizi sürüyor; sayılar kendiliğinden güncellenir.`
            : 'Her durumdaki başvuru sayısı.'
        }
      >
        <BarList
          caption="Durumlara göre başvuru sayısı"
          data={statuses
            .filter((status) => (stats.countsByStatus[status.key] ?? 0) > 0)
            .map((status) => ({ label: status.label, value: stats.countsByStatus[status.key] ?? 0 }))}
        />
      </Panel>
    </div>
  )
}
