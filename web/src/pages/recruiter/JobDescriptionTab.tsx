import { formatDate } from '../../components/format'
import { useJob } from '../../recruiter/jobContext'

/** İlanın yayımlanan metni ve aranan yetkinlikler. */
export function JobDescriptionTab() {
  const job = useJob()
  return (
    <div className="grid gap-10 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
      <div>
        <h2 className="sr-only">İlan metni</h2>
        <p className="max-w-prose whitespace-pre-line leading-relaxed">{job.description}</p>
      </div>
      <aside className="space-y-6 text-sm">
        <div>
          <h2 className="font-semibold">Aranan yetkinlikler</h2>
          <ul className="mt-2 flex flex-wrap gap-2">
            {job.requiredSkills.map((skill) => (
              <li key={skill} className="rounded-full bg-ice px-3 py-1 font-semibold text-brand-deep">
                {skill}
              </li>
            ))}
          </ul>
        </div>
        <dl className="space-y-1 text-ink-soft">
          <div>
            <dt className="inline">Açıldı: </dt>
            <dd className="inline">{formatDate(job.createdAt)}</dd>
          </div>
          <div>
            <dt className="inline">Son güncelleme: </dt>
            <dd className="inline">{formatDate(job.updatedAt)}</dd>
          </div>
        </dl>
      </aside>
    </div>
  )
}
