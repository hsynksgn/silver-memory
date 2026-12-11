import type { RoadmapWeek } from '../api/types'

/**
 * Yapay zekâ analizinin ortak parçaları: hem İK başvuru detayında hem aday ekranlarında (başvuru sonucu, hızlı
 * analiz) aynı görünüm kullanılır. Sarı fosforlu vurgu (`marker`) yalnızca CV'de bulunan (eşleşen) yetkinlikler içindir.
 */

export function SkillList({
  title,
  skills,
  marked = false,
}: {
  title: string
  skills: string[] | null
  marked?: boolean
}) {
  if (!skills || skills.length === 0) return null
  return (
    <div className="mt-4">
      <h3 className="text-sm font-semibold text-ink-soft">{title}</h3>
      <ul className="mt-2 flex flex-wrap gap-2">
        {skills.map((skill) => (
          <li
            key={skill}
            className={
              marked
                ? 'marker rounded-full! px-3! py-0.5! text-sm font-semibold'
                : 'rounded-full border border-dashed border-sky px-3 py-0.5 text-sm font-medium text-brand-deep'
            }
          >
            {skill}
          </li>
        ))}
      </ul>
    </div>
  )
}

export function TextList({
  title,
  description,
  items,
}: {
  title: string
  description?: string
  items: string[] | null
}) {
  if (!items || items.length === 0) return null
  return (
    <section>
      <h2 className="text-lg font-bold">{title}</h2>
      {description && <p className="mt-1 text-sm text-ink-soft">{description}</p>}
      <ul className="mt-3 space-y-2.5 text-sm leading-relaxed">
        {items.map((item) => (
          <li key={item} className="flex gap-3">
            <span
              aria-hidden
              className="mt-1.5 size-2 shrink-0 rounded-full bg-gradient-to-br from-sky to-brand"
            />
            <span>{item}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}

/**
 * 4 haftalık kariyer yol haritası: haftalar gerçek bir sıra olduğu için numaralı zaman çizelgesi. Geniş ekranda
 * haftalar yan yana, aralarında bir ilerleme çizgisi; dar ekranda alt alta. Her hafta: odak konu, iş, beklenen çıktı.
 */
export function Roadmap({ weeks }: { weeks: RoadmapWeek[] | null }) {
  if (!weeks || weeks.length === 0) return null
  const ordered = [...weeks].sort((a, b) => a.weekNumber - b.weekNumber)
  return (
    <section aria-labelledby="yol-haritasi">
      <h2 id="yol-haritasi" className="text-xl font-bold">
        4 haftalık gelişim planı
      </h2>
      <p className="mt-1 max-w-prose text-ink-soft">Bu ilan için eksik görünen konulara göre hazırlandı.</p>
      <ol className="relative mt-8 grid gap-6 lg:grid-cols-4 lg:gap-5">
        {/* Haftaları birleştiren çizgi: geniş ekranda yatay, dar ekranda dikey */}
        <span
          aria-hidden
          className="absolute left-5 top-5 bottom-5 w-0.5 bg-gradient-to-b from-brand to-sky lg:left-5 lg:right-5 lg:bottom-auto lg:h-0.5 lg:w-auto lg:bg-gradient-to-r"
        />
        {ordered.map((week) => (
          <li key={week.weekNumber} className="relative pl-16 lg:pl-0 lg:pt-16">
            <span
              aria-hidden
              className="absolute left-0 top-0 grid size-10 place-items-center rounded-full bg-brand font-display text-lg font-bold text-white ring-4 ring-sheet"
            >
              {week.weekNumber}
            </span>
            <div className="h-full rounded-2xl bg-ice/70 p-5">
              <p aria-hidden className="text-xs font-semibold text-brand-deep">
                {week.weekNumber}. hafta
              </p>
              <h3 className="mt-1 font-display text-lg font-semibold leading-6">
                <span className="sr-only">{week.weekNumber}. hafta:</span> {week.focusTopic}
              </h3>
              <p className="mt-2 text-sm leading-relaxed">{week.actionableTask}</p>
              <p className="mt-3 border-t border-brand/15 pt-3 text-sm text-ink-soft">
                <span className="font-semibold text-ink">Hafta sonunda: </span>
                {week.expectedOutcome}
              </p>
            </div>
          </li>
        ))}
      </ol>
    </section>
  )
}
