import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { searchJobs } from '../../api/candidate'
import { queryKeys } from '../../api/queryKeys'
import type { JobSearchFilters } from '../../api/types'
import { formatDate } from '../../components/format'
import { PageBody, PageHero } from '../../components/PageHero'
import { EmptyState, ErrorState, Loading, Pagination } from '../../components/states'
import { Button, TextField } from '../../components/ui'
import { readPage } from '../../components/searchParams'

/** Adres satırı anahtarları (Türkçe) → backend filtre adları. */
const PARAMS = { title: 'baslik', company: 'sirket', skill: 'yetkinlik', maxExperience: 'deneyim' } as const

function readFilters(params: URLSearchParams): JobSearchFilters {
  const experience = Number(params.get(PARAMS.maxExperience))
  const text = (key: string) => params.get(key)?.trim() || undefined
  return {
    title: text(PARAMS.title),
    company: text(PARAMS.company),
    skill: text(PARAMS.skill),
    maxExperience:
      params.get(PARAMS.maxExperience) && Number.isInteger(experience) && experience >= 0
        ? experience
        : undefined,
    page: readPage(params.get('sayfa')),
  }
}

/**
 * Tüm açık ilanlar; başlık, şirket, yetkinlik ve deneyime göre aranır. Filtreler adres satırındadır (paylaşılabilir,
 * geri dönünce korunur) ve her tuşta değil "Ara" ile uygulanır: her harfte istek atılmaz.
 */
export function JobSearchPage() {
  const [params, setParams] = useSearchParams()
  const filters = readFilters(params)
  const jobs = useQuery({
    queryKey: queryKeys.publicJobs(filters),
    queryFn: () => searchJobs(filters),
    placeholderData: keepPreviousData,
  })
  const setPage = (page: number) =>
    setParams((current) => {
      const next = new URLSearchParams(current)
      if (page) next.set('sayfa', String(page))
      else next.delete('sayfa')
      return next
    })
  const filtered = Boolean(
    filters.title || filters.company || filters.skill || filters.maxExperience !== undefined,
  )

  return (
    <>
      <PageHero
        title="İlanlar"
        subtitle="Tüm açık ilanlar. Pozisyon, şirket, yetkinlik ve deneyimine göre daralt; uygun ilana tek CV ile başvur."
      />
      <PageBody>
        <div className="panel p-5 shadow-[0_24px_50px_-30px_rgba(10,26,68,0.45)] sm:p-6">
          {/* Adres satırı değişince (ör. tarayıcının geri tuşu) form yeniden kurulur; kutular listedeki filtreyle aynı kalır */}
          <SearchForm key={filterKey(filters)} filters={filters} onSearch={(next) => setParams(next)} />
        </div>

        {jobs.isPending ? (
          <Loading label="İlanlar yükleniyor" />
        ) : jobs.isError ? (
          <ErrorState error={jobs.error} onRetry={() => jobs.refetch()} />
        ) : jobs.data.content.length === 0 ? (
          <EmptyState title={filtered ? 'Aramana uyan ilan yok' : 'Şu an açık ilan yok'}>
            {filtered ? 'Daha az filtreyle tekrar dene.' : 'Yeni ilanlar açıldıkça burada görünür.'}
          </EmptyState>
        ) : (
          <div>
            <p className="text-sm font-semibold text-ink-soft">{jobs.data.totalElements} açık ilan</p>
            <ul className="mt-3 grid gap-4 md:grid-cols-2">
              {jobs.data.content.map((job) => (
                <li
                  key={job.id}
                  className="panel group relative flex flex-col p-6 transition-shadow hover:shadow-[0_20px_45px_-25px_rgba(26,115,232,0.55)]"
                >
                  <div className="flex items-start justify-between gap-4">
                    <Link
                      to={`/aday/ilanlar/${job.id}`}
                      className="font-display text-lg font-semibold after:absolute after:inset-0 group-hover:text-brand"
                    >
                      {job.title}
                    </Link>
                    <span className="shrink-0 rounded-full bg-ice px-2.5 py-1 text-xs font-semibold text-brand-deep">
                      {job.minExperienceYears}+ yıl
                    </span>
                  </div>
                  <p className="mt-1 text-sm text-ink-soft">
                    {job.companyName}, en az {job.minExperienceYears} yıl deneyim, {formatDate(job.createdAt)}
                  </p>
                  <p className="mt-4 text-sm text-ink-soft">{job.requiredSkills.join(', ')}</p>
                </li>
              ))}
            </ul>
            <Pagination page={filters.page} totalPages={jobs.data.totalPages} onChange={setPage} />
          </div>
        )}
      </PageBody>
    </>
  )
}

/** Sayfa numarası dışındaki filtreler; arama formu bu değer değişince yeniden kurulur. */
function filterKey(filters: JobSearchFilters): string {
  return JSON.stringify([filters.title, filters.company, filters.skill, filters.maxExperience])
}

/** Arama kutuları. Yazılanlar "Ara"ya basılana kadar yalnızca formda tutulur; her harfte istek atılmaz. */
function SearchForm({
  filters,
  onSearch,
}: {
  filters: JobSearchFilters
  onSearch: (next: URLSearchParams) => void
}) {
  const [draft, setDraft] = useState({
    title: filters.title ?? '',
    company: filters.company ?? '',
    skill: filters.skill ?? '',
    maxExperience: filters.maxExperience?.toString() ?? '',
  })

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const next = new URLSearchParams()
    for (const key of Object.keys(PARAMS) as (keyof typeof PARAMS)[]) {
      const value = draft[key].trim()
      if (value) next.set(PARAMS[key], value)
    }
    onSearch(next)
  }

  return (
    <form
      role="search"
      aria-label="İlan ara"
      onSubmit={submit}
      className="grid items-end gap-4 sm:grid-cols-2 lg:grid-cols-[2fr_1.5fr_1.5fr_1fr_auto]"
    >
      <TextField
        label="Pozisyon"
        value={draft.title}
        onChange={(e) => setDraft({ ...draft, title: e.target.value })}
      />
      <TextField
        label="Şirket"
        value={draft.company}
        onChange={(e) => setDraft({ ...draft, company: e.target.value })}
      />
      <TextField
        label="Yetkinlik"
        placeholder="Örn. React"
        value={draft.skill}
        onChange={(e) => setDraft({ ...draft, skill: e.target.value })}
      />
      <TextField
        label="Deneyimim (yıl)"
        type="number"
        inputMode="numeric"
        min={0}
        max={40}
        value={draft.maxExperience}
        onChange={(e) => setDraft({ ...draft, maxExperience: e.target.value })}
      />
      <Button type="submit">Ara</Button>
    </form>
  )
}
