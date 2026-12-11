import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { Link, useSearchParams } from 'react-router'
import { getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import { fetchJobApplications, type ApplicationFilters } from '../../api/recruiter'
import type { Application, ApplicationSource, ApplicationStatus } from '../../api/types'
import { formatDate } from '../../components/format'
import { SOURCE_LABEL, STATUS_LABEL } from '../../components/labels'
import { EmptyState, ErrorState, Loading, Pagination } from '../../components/states'
import { Score, StatusBadge, SuspiciousFlag } from '../../components/status'
import { Alert, Button } from '../../components/ui'
import { useJob } from '../../recruiter/jobContext'
import { pickAllowed, readPage } from '../../components/searchParams'
import { availableDecisions, DECISION_LABEL, useDecision } from '../../recruiter/useDecision'

const SORT_OPTIONS: { value: ApplicationFilters['sort']; label: string }[] = [
  { value: 'aiMatchScore,desc', label: 'Puana göre' },
  { value: 'appliedAt,desc', label: 'En yeni' },
  { value: 'candidateFullName,asc', label: 'Ada göre' },
]

const MIN_SCORE_OPTIONS = [
  { value: '', label: 'Tüm puanlar' },
  { value: '50', label: '50 ve üstü' },
  { value: '75', label: '75 ve üstü' },
] as const

const STATUSES = Object.keys(STATUS_LABEL) as ApplicationStatus[]
const SOURCES = Object.keys(SOURCE_LABEL) as ApplicationSource[]
const SORTS = SORT_OPTIONS.map((option) => option.value)
const MIN_SCORES = ['50', '75'] as const

/** Polling aralığı: analiz süren başvuru varken (bkz. aşağıdaki not). */
const PROCESSING_POLL_MS = 10_000

/**
 * İlanın başvuruları. Filtreler adres satırında tutulur: sayfa yenilenince veya bağlantı paylaşılınca kaybolmaz.
 * Varsayılan sıralama puana göredir; İK önce en uyumlu adaylara bakar.
 */
export function ApplicationsTab() {
  const job = useJob()
  const [params, setParams] = useSearchParams()
  // Adres satırındaki değerler doğrulanır; geçersiz olan varsayılana döner
  const minScore = pickAllowed(params.get('puan'), MIN_SCORES)
  const filters: ApplicationFilters = {
    status: pickAllowed(params.get('durum'), STATUSES),
    source: pickAllowed(params.get('kaynak'), SOURCES),
    minScore: minScore ? Number(minScore) : undefined,
    sort: pickAllowed(params.get('sira'), SORTS) ?? 'aiMatchScore,desc',
    page: readPage(params.get('sayfa')),
  }
  const applications = useQuery({
    queryKey: queryKeys.jobApplicationList(job.id, filters),
    queryFn: () => fetchJobApplications(job.id, filters),
    placeholderData: keepPreviousData,
    // Adayın kendi başvurusunun analiz sonucu İK'ya SSE ile gelmez (backend yalnızca adaya bildirir);
    // analiz süren başvuru varken liste yoklanır
    refetchInterval: (query) =>
      query.state.data?.content.some((application) => application.status === 'PROCESSING')
        ? PROCESSING_POLL_MS
        : false,
  })
  const decision = useDecision()

  /** Filtre değişince ilk sayfaya dönülür. */
  const setParam = (key: string, value: string) => {
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value) next.set(key, value)
        else next.delete(key)
        if (key !== 'sayfa') next.delete('sayfa')
        return next
      },
      { replace: true },
    )
  }
  const filtered = Boolean(filters.status || filters.source || filters.minScore)

  // Son sayfadaki satırlar boşalırsa (ör. filtreli listede karar verilip satır filtreden çıktı) son dolu sayfaya dönülür
  const data = applications.data
  const pageOverflow = data !== undefined && data.content.length === 0 && filters.page > 0
  const lastPage = data ? Math.max(data.totalPages - 1, 0) : 0
  useEffect(() => {
    if (pageOverflow) {
      setParams(
        (current) => {
          const next = new URLSearchParams(current)
          if (lastPage > 0) next.set('sayfa', String(lastPage))
          else next.delete('sayfa')
          return next
        },
        { replace: true },
      )
    }
  }, [pageOverflow, lastPage, setParams])

  return (
    <div>
      <div className="flex flex-wrap items-end gap-4">
        <Select label="Durum" value={filters.status ?? ''} onChange={(value) => setParam('durum', value)}>
          <option value="">Tüm durumlar</option>
          {STATUSES.map((status) => (
            <option key={status} value={status}>
              {STATUS_LABEL[status]}
            </option>
          ))}
        </Select>
        <Select label="Puan" value={minScore ?? ''} onChange={(value) => setParam('puan', value)}>
          {MIN_SCORE_OPTIONS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </Select>
        <Select label="Kaynak" value={filters.source ?? ''} onChange={(value) => setParam('kaynak', value)}>
          <option value="">Tüm kaynaklar</option>
          {SOURCES.map((source) => (
            <option key={source} value={source}>
              {SOURCE_LABEL[source]}
            </option>
          ))}
        </Select>
        <Select label="Sıralama" value={filters.sort} onChange={(value) => setParam('sira', value)}>
          {SORT_OPTIONS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </Select>
      </div>

      {decision.isError && (
        <div className="mt-6">
          <Alert tone="danger">{getErrorMessage(decision.error)}</Alert>
        </div>
      )}

      <div className="mt-6">
        {applications.isPending || pageOverflow ? (
          <Loading label="Başvurular yükleniyor" />
        ) : applications.isError ? (
          <ErrorState error={applications.error} onRetry={() => applications.refetch()} />
        ) : applications.data.content.length === 0 ? (
          filtered ? (
            <EmptyState title="Bu filtrelere uyan başvuru yok">Filtreleri gevşetmeyi dene.</EmptyState>
          ) : (
            <EmptyState title="Henüz başvuru yok">
              Adaylar ilana başvurdukça burada görünür. Elindeki CV’leri{' '}
              <Link to="yukle" className="font-semibold text-brand-deep underline underline-offset-4">
                toplu yükleyerek
              </Link>{' '}
              hemen puanlatabilirsin.
            </EmptyState>
          )
        ) : (
          <>
            <div className="relative overflow-x-auto">
              <table className="w-full min-w-[44rem] border-collapse text-left">
                <caption className="sr-only">{job.title} ilanının başvuruları</caption>
                <thead>
                  <tr className="border-b border-ink/20 text-sm text-ink-soft">
                    <th scope="col" className="py-2 pr-4 font-semibold">
                      Aday
                    </th>
                    <th scope="col" className="py-2 pr-4 font-semibold">
                      Puan
                    </th>
                    <th scope="col" className="py-2 pr-4 font-semibold">
                      Durum
                    </th>
                    <th scope="col" className="py-2 pr-4 font-semibold">
                      Başvuru
                    </th>
                    <th scope="col" className="py-2 font-semibold">
                      <span className="sr-only">Karar</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {applications.data.content.map((application) => (
                    <ApplicationRow
                      key={application.id}
                      application={application}
                      busy={decision.isPending && decision.variables?.id === application.id}
                      onDecide={(value) => decision.mutate({ id: application.id, decision: value })}
                    />
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={filters.page}
              totalPages={applications.data.totalPages}
              onChange={(page) => setParam('sayfa', page ? String(page) : '')}
            />
          </>
        )}
      </div>
    </div>
  )
}

function ApplicationRow({
  application,
  busy,
  onDecide,
}: {
  application: Application
  busy: boolean
  onDecide: (decision: 'SHORTLISTED' | 'REJECTED') => void
}) {
  const name = application.candidateFullName ?? 'Adı okunamadı'
  return (
    <tr className="border-b border-rule align-middle">
      <td className="py-3.5 pr-4">
        <Link
          to={`/ik/basvurular/${application.id}`}
          className="font-semibold underline-offset-4 hover:underline"
        >
          {name}
        </Link>
        <p className="text-sm text-ink-soft">{SOURCE_LABEL[application.source]}</p>
      </td>
      <td className="py-3.5 pr-4">
        <div className="flex items-center gap-3">
          <Score value={application.aiMatchScore} />
          {application.suspiciousScore && <SuspiciousFlag compact />}
        </div>
      </td>
      <td className="py-3.5 pr-4">
        <StatusBadge status={application.status} />
      </td>
      <td className="py-3.5 pr-4 text-sm text-ink-soft">{formatDate(application.appliedAt)}</td>
      <td className="py-3.5">
        <div className="flex justify-end gap-2">
          {availableDecisions(application.status).map((value) => (
            <Button
              key={value}
              variant={value === 'SHORTLISTED' ? 'primary' : 'secondary'}
              className="px-3 py-1.5 text-sm"
              disabled={busy}
              onClick={() => onDecide(value)}
              aria-label={`${name}: ${DECISION_LABEL[value]}`}
            >
              {DECISION_LABEL[value]}
            </Button>
          ))}
        </div>
      </td>
    </tr>
  )
}

function Select({
  label,
  value,
  onChange,
  children,
}: {
  label: string
  value: string
  onChange: (value: string) => void
  children: React.ReactNode
}) {
  return (
    <label className="flex flex-col gap-1 text-sm font-semibold">
      {label}
      <select
        value={value}
        onChange={(event) => onChange(event.target.value)}
        className="rounded-xl border border-rule bg-sheet px-3 py-2 font-normal focus:border-brand focus:outline-none focus:ring-4 focus:ring-brand/15 focus-visible:outline-none"
      >
        {children}
      </select>
    </label>
  )
}
