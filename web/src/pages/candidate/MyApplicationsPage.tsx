import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { fetchMyApplications } from '../../api/candidate'
import { queryKeys } from '../../api/queryKeys'
import { formatDate } from '../../components/format'
import { readPage } from '../../components/searchParams'
import { PageBody, PageHero, Panel } from '../../components/PageHero'
import { EmptyState, ErrorState, Loading, Pagination } from '../../components/states'
import { StatTile } from '../../components/viz'
import { Score, StatusBadge } from '../../components/status'

/**
 * Başvurularım: her başvurunun durumu ve uyum puanı. Analiz sonucu SSE ile gelince liste kendiliğinden yenilenir
 * (sse/invalidation.ts). Geri çekme ve ayrıntılar başvuru sayfasındadır: geri alınamaz işlem listede tek tıkla
 * yapılmasın.
 */
export function MyApplicationsPage() {
  const [params, setParams] = useSearchParams()
  const page = readPage(params.get('sayfa'))
  const applications = useQuery({
    queryKey: queryKeys.myApplications(page),
    queryFn: () => fetchMyApplications(page),
    placeholderData: keepPreviousData,
    // SSE koparsa diye analiz sürerken yoklanır
    refetchInterval: (query) =>
      query.state.data?.content.some((application) => application.status === 'PROCESSING') ? 10_000 : false,
  })

  const items = applications.data?.content ?? []
  // Özet sayılar yalnızca tüm başvurular tek sayfadaysa gösterilir; aksi hâlde sayfa sayısıyla yanıltıcı olur
  const complete = applications.data !== undefined && applications.data.totalPages <= 1 && items.length > 0
  const scores = items.map((a) => a.aiMatchScore).filter((v): v is number => v !== null)

  return (
    <>
      <PageHero
        title="Başvurularım"
        subtitle="Her başvurunun durumu ve uyum puanı. Ayrıntı, gelişim planı ve mülakat simülasyonu başvuru sayfasında."
      >
        {complete && (
          <dl className="grid max-w-2xl grid-cols-2 gap-3 sm:grid-cols-4">
            <StatTile onDark label="Başvuru" value={items.length} />
            <StatTile
              onDark
              label="Ortalama puan"
              value={scores.length ? Math.round(scores.reduce((a, b) => a + b, 0) / scores.length) : '—'}
            />
            <StatTile
              onDark
              label="Mülakata çağrıldı"
              value={items.filter((a) => a.status === 'SHORTLISTED').length}
            />
            <StatTile
              onDark
              label="Analiz sürüyor"
              value={items.filter((a) => a.status === 'PROCESSING').length}
            />
          </dl>
        )}
      </PageHero>
      <PageBody>
        {applications.isPending ? (
          <Panel>
            <Loading label="Başvurular yükleniyor" />
          </Panel>
        ) : applications.isError ? (
          <ErrorState error={applications.error} onRetry={() => applications.refetch()} />
        ) : applications.data.content.length === 0 ? (
          <EmptyState title="Henüz başvurun yok">
            <Link to="/aday" className="font-semibold text-brand-deep underline underline-offset-4">
              Sana özel ilanlara
            </Link>{' '}
            ya da{' '}
            <Link to="/aday/ilanlar" className="font-semibold text-brand-deep underline underline-offset-4">
              tüm ilanlara
            </Link>{' '}
            göz at.
          </EmptyState>
        ) : (
          <>
            <ul className="space-y-3">
              {applications.data.content.map((application) => (
                <li
                  key={application.id}
                  className="panel group relative flex flex-wrap items-center gap-x-8 gap-y-3 px-6 py-5 transition-shadow hover:shadow-[0_20px_45px_-25px_rgba(26,115,232,0.55)]"
                >
                  {/* Dar ekranda başlık tam satır, durum ve puan altında */}
                  <div className="w-full min-w-0 sm:w-auto sm:flex-1">
                    <Link
                      to={`/aday/basvurular/${application.id}`}
                      className="font-display text-lg font-semibold after:absolute after:inset-0 group-hover:text-brand"
                    >
                      {application.jobTitle}
                    </Link>
                    <p className="text-sm text-ink-soft">
                      {application.companyName}, {formatDate(application.appliedAt)}
                    </p>
                  </div>
                  <StatusBadge status={application.status} />
                  <Score value={application.aiMatchScore} />
                </li>
              ))}
            </ul>
            <Pagination
              page={page}
              totalPages={applications.data.totalPages}
              onChange={(next) => setParams(next ? { sayfa: String(next) } : {})}
            />
          </>
        )}
      </PageBody>
    </>
  )
}
