import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { queryKeys } from '../../api/queryKeys'
import { fetchComparison } from '../../api/recruiter'
import type { CandidateComparison } from '../../api/types'
import { EmptyState, ErrorState, Loading } from '../../components/states'
import { Score, StatusBadge, SuspiciousFlag } from '../../components/status'
import { Button } from '../../components/ui'
import { useJob } from '../../recruiter/jobContext'
import { extraMatchedSkills, matchedCount, skillCell, type SkillCell } from '../../recruiter/skillMatrix'

/** Varsayılan olarak en yüksek puanlı bu kadar aday yan yana gösterilir; tablo okunaklı kalsın. */
const DEFAULT_COLUMNS = 5

/**
 * Aday Karşılaştırma Matrisi (spesifikasyon Bölüm 9): satırlar ilanın aradığı yetkinlikler, sütunlar adaylar.
 * Eşleşen yetkinlik fosforlu kalemle işaretlenir; İK bir CV'de nasıl işaretleme yapıyorsa öyle.
 * Değerlendirilmeyi bekleyen ve mülakata çağrılan adaylar listelenir, puana göre sıralıdır.
 */
export function CompareTab() {
  const job = useJob()
  const [showAll, setShowAll] = useState(false)
  const comparison = useQuery({
    queryKey: queryKeys.jobComparison(job.id),
    queryFn: () => fetchComparison(job.id),
  })

  if (comparison.isPending) return <Loading label="Adaylar yükleniyor" />
  if (comparison.isError) return <ErrorState error={comparison.error} onRetry={() => comparison.refetch()} />
  if (comparison.data.length === 0) {
    return (
      <EmptyState title="Karşılaştırılacak aday yok">
        Analizi tamamlanmış ve reddedilmemiş başvurular burada yan yana görünür.
      </EmptyState>
    )
  }

  const candidates = showAll ? comparison.data : comparison.data.slice(0, DEFAULT_COLUMNS)
  const hidden = comparison.data.length - candidates.length

  return (
    <div>
      <p className="max-w-prose text-ink-soft">
        <span className="marker">İşaretli</span> yetkinlikler adayın CV’sinde bulundu, “eksik” olanlar
        bulunamadı. Tire, yapay zekânın o yetkinlik hakkında bir şey söylemediği anlamına gelir.
      </p>
      <div className="relative mt-6 overflow-x-auto">
        <table className="border-collapse text-left text-sm">
          <caption className="sr-only">{job.title} ilanı için aday karşılaştırması</caption>
          <thead>
            <tr>
              <td className="sticky left-0 z-10 min-w-44 bg-paper" />
              {candidates.map((candidate) => (
                <th
                  key={candidate.applicationId}
                  scope="col"
                  className="min-w-48 px-4 pb-4 align-bottom font-normal"
                >
                  <Link
                    to={`/ik/basvurular/${candidate.applicationId}`}
                    className="font-display text-base font-semibold underline-offset-4 hover:underline"
                  >
                    {candidate.candidateFullName ?? 'Adı okunamadı'}
                  </Link>
                  <div className="mt-1">
                    <StatusBadge status={candidate.status} />
                  </div>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            <MatrixRow label="Puan">
              {candidates.map((candidate) => (
                <td key={candidate.applicationId} className="px-4 py-3">
                  <div className="flex items-center gap-3">
                    <Score value={candidate.aiMatchScore} />
                    {candidate.suspiciousScore && <SuspiciousFlag compact />}
                  </div>
                </td>
              ))}
            </MatrixRow>
            <MatrixRow label="Eşleşen yetkinlik">
              {candidates.map((candidate) => (
                <td key={candidate.applicationId} className="px-4 py-3 tabular-nums">
                  {matchedCount(candidate, job.requiredSkills)} / {job.requiredSkills.length}
                </td>
              ))}
            </MatrixRow>
            {job.requiredSkills.map((skill) => (
              <MatrixRow key={skill} label={skill} subtle>
                {candidates.map((candidate) => (
                  <td key={candidate.applicationId} className="px-4 py-2.5">
                    <Cell value={skillCell(candidate, skill)} skill={skill} />
                  </td>
                ))}
              </MatrixRow>
            ))}
            <MatrixRow label="Diğer eşleşenler">
              {candidates.map((candidate) => (
                <td key={candidate.applicationId} className="px-4 py-3 text-ink-soft">
                  {extraMatchedSkills(candidate, job.requiredSkills).join(', ') || '—'}
                </td>
              ))}
            </MatrixRow>
            <MatrixRow label="Güçlü yönler">
              <TextCells candidates={candidates} pick={(c) => (c.strengths ?? []).join('. ')} />
            </MatrixRow>
            <MatrixRow label="Puan gerekçesi">
              <TextCells candidates={candidates} pick={(c) => c.aiScoreRationale ?? ''} />
            </MatrixRow>
          </tbody>
        </table>
      </div>
      {hidden > 0 && (
        <Button variant="secondary" className="mt-6" onClick={() => setShowAll(true)}>
          {hidden} adayı daha göster
        </Button>
      )}
    </div>
  )
}

function MatrixRow({
  label,
  subtle = false,
  children,
}: {
  label: string
  subtle?: boolean
  children: React.ReactNode
}) {
  return (
    <tr className="border-t border-rule">
      <th
        scope="row"
        className={`sticky left-0 z-10 bg-paper py-3 pr-4 align-top ${subtle ? 'font-normal' : 'font-semibold'}`}
      >
        {label}
      </th>
      {children}
    </tr>
  )
}

function Cell({ value, skill }: { value: SkillCell; skill: string }) {
  if (value === 'matched') return <span className="marker font-semibold">{skill}</span>
  if (value === 'missing') return <span className="text-danger">eksik</span>
  return (
    <span className="text-ink-faint">
      <span aria-hidden>—</span>
      <span className="sr-only">belirtilmedi</span>
    </span>
  )
}

function TextCells({
  candidates,
  pick,
}: {
  candidates: CandidateComparison[]
  pick: (candidate: CandidateComparison) => string
}) {
  return (
    <>
      {candidates.map((candidate) => (
        <td
          key={candidate.applicationId}
          className="max-w-64 px-4 py-3 align-top leading-relaxed text-ink-soft"
        >
          {pick(candidate) || '—'}
        </td>
      ))}
    </>
  )
}
