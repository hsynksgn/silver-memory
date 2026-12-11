import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { queryKeys } from '../../api/queryKeys'
import { fetchTalentPool } from '../../api/recruiter'
import { EmptyState, ErrorState, Loading } from '../../components/states'
import { Button } from '../../components/ui'
import { useJob } from '../../recruiter/jobContext'

const PAGE_STEP = 10
const MAX_LIMIT = 50 // backend: matching-candidates limit en fazla 50

/**
 * Yetenek havuzu: ilan metnine anlamca en yakın CV'ye sahip adaylar (pgvector kosinüs benzerliği).
 * Yalnızca havuza katılmayı kabul eden adaylar listelenir; her aday bir kez görünür (backend).
 */
export function TalentPoolTab() {
  const job = useJob()
  const [limit, setLimit] = useState(PAGE_STEP)
  const pool = useQuery({
    queryKey: queryKeys.talentPool(job.id, limit),
    queryFn: () => fetchTalentPool(job.id, limit),
    placeholderData: keepPreviousData,
  })

  return (
    <div className="max-w-3xl">
      <p className="max-w-prose text-ink-soft">
        Bu ilana başvurmamış olsalar da CV’si ilana en çok benzeyen adaylar. Yalnızca yetenek havuzuna
        katılmayı kabul eden adaylar listelenir.
      </p>
      <div className="mt-6">
        {pool.isPending ? (
          <Loading label="Havuz taranıyor" />
        ) : pool.isError ? (
          <ErrorState error={pool.error} onRetry={() => pool.refetch()} />
        ) : pool.data.length === 0 ? (
          <EmptyState title="Havuzda eşleşen aday yok">
            Havuza katılmayı kabul eden aday olmayabilir ya da ilanın içeriği henüz işleniyor olabilir. Biraz
            sonra tekrar bak.
          </EmptyState>
        ) : (
          <>
            <ol className="divide-y divide-rule border-y border-rule">
              {pool.data.map((candidate, index) => {
                const percent = Math.round(candidate.similarity * 100)
                return (
                  <li key={candidate.candidateId} className="flex items-center gap-5 py-3.5">
                    <span className="w-6 text-right text-sm tabular-nums text-ink-faint">{index + 1}</span>
                    <div className="min-w-0 flex-1">
                      <p className="font-semibold">{candidate.fullName}</p>
                      {candidate.title && <p className="text-sm text-ink-soft">{candidate.title}</p>}
                    </div>
                    <p className="text-right">
                      <span className="font-display text-xl font-bold tabular-nums">%{percent}</span>
                      <span className="block text-xs text-ink-soft">benzerlik</span>
                    </p>
                  </li>
                )
              })}
            </ol>
            {pool.data.length === limit && limit < MAX_LIMIT && (
              <Button
                variant="secondary"
                className="mt-6"
                busy={pool.isFetching}
                onClick={() => setLimit(Math.min(limit + PAGE_STEP, MAX_LIMIT))}
              >
                Daha fazla göster
              </Button>
            )}
          </>
        )}
      </div>
    </div>
  )
}
