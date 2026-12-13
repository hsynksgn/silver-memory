import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { queryKeys } from '../../api/queryKeys'
import { fetchMyJobs } from '../../api/recruiter'
import type { RecruiterJob } from '../../api/types'
import { formatDate } from '../../components/format'
import { PageBody, PageHero } from '../../components/PageHero'
import { EmptyState, ErrorState, Loading, Pagination } from '../../components/states'
import { StatTile } from '../../components/viz'
import { readPage } from '../../components/searchParams'

/**
 * İK ana sayfası: "İlanlarım". Her satır bir ilan; başvuru sayısı ve yayın durumu bir bakışta görülür.
 * Kart ızgarası yerine liste: İK ilanları başlık ve sayıya göre tarar, görsel kutular buna engel olur.
 */
export function MyJobsPage() {
  // Sayfa adres satırında: bir ilana girip geri dönünce aynı sayfaya dönülür
  const [params, setParams] = useSearchParams()
  const page = readPage(params.get('sayfa'))
  const setPage = (next: number) => setParams(next ? { sayfa: String(next) } : {})
  const jobs = useQuery({
    queryKey: queryKeys.myJobs(page),
    queryFn: () => fetchMyJobs(page),
    placeholderData: keepPreviousData,
  })

  const items = jobs.data?.content ?? []
  const mostApplications = Math.max(1, ...items.map((item) => item.applicationCount))

  return (
    <>
      <PageHero
        title="İlanlarım"
        subtitle="İlanlarını yönet, başvuruları puana göre sırala, adayları karşılaştır ve elindeki CV’leri toplu puanlat."
        aside={
          <Link
            to="/ik/ilanlar/yeni"
            className="inline-flex items-center gap-2 rounded-xl bg-white px-5 py-3 font-semibold text-brand-deep shadow-lg hover:bg-ice"
          >
            <span aria-hidden className="text-xl leading-none">
              +
            </span>
            Yeni ilan
          </Link>
        }
      >
        {jobs.data && jobs.data.totalElements > 0 && (
          <dl className="flex flex-wrap gap-3">
            <StatTile onDark label="İlan" value={jobs.data.totalElements} />
            {jobs.data.totalPages <= 1 && (
              <>
                <StatTile onDark label="Yayında" value={items.filter((item) => item.job.active).length} />
                <StatTile
                  onDark
                  label="Toplam başvuru"
                  value={items.reduce((sum, item) => sum + item.applicationCount, 0)}
                />
              </>
            )}
          </dl>
        )}
      </PageHero>
      <PageBody>
        {jobs.isPending ? (
          <Loading label="İlanlar yükleniyor" />
        ) : jobs.isError ? (
          <ErrorState error={jobs.error} onRetry={() => jobs.refetch()} />
        ) : jobs.data.content.length === 0 ? (
          <EmptyState title="Henüz ilanın yok">
            İlan oluşturduğunda adaylar başvurabilir, sen de elindeki CV’leri toplu yükleyip puanlatabilirsin.{' '}
            <Link
              to="/ik/ilanlar/yeni"
              className="font-semibold text-brand-deep underline underline-offset-4"
            >
              İlk ilanını oluştur
            </Link>
          </EmptyState>
        ) : (
          <>
            <ul className="grid gap-4 md:grid-cols-2">
              {jobs.data.content.map((item) => (
                <JobRow key={item.job.id} item={item} most={mostApplications} />
              ))}
            </ul>
            <Pagination page={page} totalPages={jobs.data.totalPages} onChange={setPage} />
          </>
        )}
      </PageBody>
    </>
  )
}

function JobRow({ item: { job, applicationCount }, most }: { item: RecruiterJob; most: number }) {
  const extraSkills = job.requiredSkills.length - 4
  return (
    <li className="panel group relative flex min-w-0 flex-col gap-4 p-6 transition-shadow hover:shadow-[0_20px_45px_-25px_rgba(26,115,232,0.55)]">
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0">
          <Link
            to={`/ik/ilanlar/${job.id}`}
            className="font-display text-lg font-semibold after:absolute after:inset-0 group-hover:text-brand"
          >
            {job.title}
          </Link>
          <p className="text-sm text-ink-soft">
            {job.companyName}, {formatDate(job.createdAt)} tarihinde açıldı
          </p>
        </div>
        {job.active ? (
          <span className="inline-flex shrink-0 items-center gap-1.5 rounded-full bg-success-soft px-2.5 py-1 text-xs font-semibold text-success-deep">
            <span aria-hidden className="size-1.5 rounded-full bg-success" />
            Yayında
          </span>
        ) : (
          <span className="shrink-0 rounded-full bg-paper px-2.5 py-1 text-xs font-semibold text-ink-soft">
            Kapalı
          </span>
        )}
      </div>
      <p className="truncate text-sm text-ink-soft">
        {job.requiredSkills.slice(0, 4).join(', ')}
        {extraSkills > 0 && ` ve ${extraSkills} yetkinlik daha`}
      </p>
      <div className="mt-auto">
        <p className="text-sm">
          <span className="font-display text-2xl font-bold">{applicationCount}</span>{' '}
          <span className="text-ink-soft">başvuru</span>
        </p>
        {/* Diğer ilanlara göre başvuru yoğunluğu */}
        <span aria-hidden className="mt-2 block h-2 overflow-hidden rounded-full bg-ice">
          <span
            className="block h-full rounded-full bg-gradient-to-r from-brand to-sky"
            style={{ width: `${(applicationCount / most) * 100}%` }}
          />
        </span>
      </div>
    </li>
  )
}
