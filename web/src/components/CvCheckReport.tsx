import type { ReactNode } from 'react'
import type {
  Ats,
  CvCheckReport,
  Improvement,
  ImprovementPriority,
  RequirementCheck,
  RequirementStatus,
  ScoreItem,
} from '../api/types'
import { TextList } from './analysis'
import { IMPORTANCE_LABEL, PRIORITY_LABEL, REQUIREMENT_STATUS_LABEL, SCORE_CATEGORY_LABEL } from './labels'
import { ScoreRing } from './viz'

/**
 * CV kontrolü ve ATS raporu: hem ilan sayfasında hem "CV kontrolü" sayfasında aynı görünüm. Sırası adayın okuma
 * sırasıdır: genel tablo (hüküm + iki puan) → ilanın şartları → ATS → yapılacaklar → mülakat soruları.
 * Durumlar her zaman metin + simgeyle verilir; renk yalnızca destektir. Sarı `marker` yalnızca CV'de bulunan anahtar
 * kelimeler içindir; bulunamayanlar kesik çizgili gök mavisi hap.
 */
export function CvCheckReportView({ report, actions }: { report: CvCheckReport; actions?: ReactNode }) {
  return (
    <div className="rise space-y-8">
      <Overview report={report} actions={actions} />
      <Requirements items={report.requirements} />
      <AtsSection ats={report.ats} />
      <Improvements items={report.improvements} />
      {report.interviewQuestions.length > 0 && (
        <div className="panel p-6 sm:p-8">
          <TextList
            title="Mülakatta sorulabilecekler"
            description="CV’ne ve ilana dair; cevaplarını önceden düşünmek işine yarar."
            items={report.interviewQuestions}
          />
        </div>
      )}
    </div>
  )
}

/** Puan halkası + ekran okuyucu etiketi (halkanın kendisi `aria-hidden`). */
function LabeledRing({ name, value }: { name: string; value: number }) {
  return (
    <div
      role="img"
      aria-label={`${name} puanı: 100 üzerinden ${value}`}
      className="flex flex-col items-center"
    >
      <ScoreRing value={value} size={124} />
      <span aria-hidden className="mt-2 text-sm font-semibold text-ink-soft">
        {name}
      </span>
    </div>
  )
}

function Overview({ report, actions }: { report: CvCheckReport; actions?: ReactNode }) {
  return (
    <section aria-labelledby="cv-genel" className="panel p-6 sm:p-8">
      <h2 id="cv-genel" className="text-sm font-semibold text-brand-deep">
        Genel tablo
      </h2>
      <div className="mt-4 grid gap-8 lg:grid-cols-[auto_minmax(0,1fr)] lg:items-center">
        <div className="flex flex-wrap justify-center gap-6 sm:justify-start">
          <LabeledRing name="Uyum" value={report.matchScore} />
          <LabeledRing name="ATS" value={report.ats.score} />
        </div>
        <div className="min-w-0">
          <p className="font-display text-xl font-semibold leading-snug text-ink sm:text-2xl">
            {report.verdict}
          </p>
          {report.summary && (
            <p className="mt-3 max-w-prose leading-relaxed text-ink-soft">{report.summary}</p>
          )}
        </div>
      </div>
      {report.scoreBreakdown.length > 0 && <Breakdown items={report.scoreBreakdown} />}
      {actions && (
        <div
          data-report-actions=""
          className="mt-8 flex flex-wrap items-center gap-3 border-t border-rule pt-6"
        >
          {actions}
        </div>
      )}
    </section>
  )
}

/** Uyum puanının dört kategorisi: ad ve puan metinle, ince çubuk görsel destek, altında kısa yorum. */
function Breakdown({ items }: { items: ScoreItem[] }) {
  return (
    <dl className="mt-8 grid gap-x-8 gap-y-5 sm:grid-cols-2">
      {items.map((item) => (
        <div key={item.category} className="min-w-0">
          <dt className="flex items-baseline justify-between gap-3 text-sm">
            <span className="font-semibold">{SCORE_CATEGORY_LABEL[item.category]}</span>
            <span className="font-semibold tabular-nums text-brand-deep">{item.score}</span>
          </dt>
          <dd>
            <span aria-hidden className="mt-1.5 block h-2 overflow-hidden rounded-full bg-ice">
              <span
                className="block h-full rounded-full bg-gradient-to-r from-brand to-sky"
                style={{ width: `${Math.min(100, Math.max(0, item.score))}%` }}
              />
            </span>
            {item.comment && <p className="mt-1.5 text-sm text-ink-soft">{item.comment}</p>}
          </dd>
        </div>
      ))}
    </dl>
  )
}

const STATUS_STYLE: Record<RequirementStatus, { icon: string; className: string }> = {
  MET: { icon: '✓', className: 'border-success/30 bg-success-soft text-success-deep' },
  PARTIAL: { icon: '◐', className: 'border-warning/30 bg-marker-soft text-warning' },
  MISSING: { icon: '✕', className: 'border-danger/30 bg-danger-soft text-danger' },
}

function StatusTag({ status }: { status: RequirementStatus }) {
  const style = STATUS_STYLE[status]
  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${style.className}`}
    >
      <span aria-hidden>{style.icon}</span>
      {REQUIREMENT_STATUS_LABEL[status]}
    </span>
  )
}

/**
 * Şart tablosu: geniş ekranda üç sütun (durum, şart, CV'deki karşılığı), dar ekranda her şart bir kart gibi alt alta
 * akar. Gerçek `<table>` yerine liste: telefonda yatay kaydırma olmasın.
 */
function Requirements({ items }: { items: RequirementCheck[] }) {
  if (items.length === 0) return null
  const count = (status: RequirementStatus) => items.filter((item) => item.status === status).length
  return (
    <section aria-labelledby="cv-sartlar" className="panel p-6 sm:p-8">
      <h2 id="cv-sartlar" className="text-xl font-bold">
        İlanın şartları
      </h2>
      <p className="mt-1 text-sm text-ink-soft">
        {items.length} şarttan {count('MET')} tanesi karşılanıyor, {count('PARTIAL')} tanesi kısmen,{' '}
        {count('MISSING')} tanesi eksik.
      </p>
      <div
        aria-hidden
        className="mt-6 hidden grid-cols-[8rem_minmax(0,1fr)_minmax(0,1fr)] gap-4 border-b border-rule pb-2 text-xs font-semibold text-ink-soft md:grid"
      >
        <span>Durum</span>
        <span>Şart</span>
        <span>CV’deki karşılığı</span>
      </div>
      <ul aria-labelledby="cv-sartlar" className="divide-y divide-rule md:mt-0 mt-4">
        {items.map((item, index) => (
          <li
            key={`${index}-${item.requirement}`}
            className="grid gap-2 py-4 md:grid-cols-[8rem_minmax(0,1fr)_minmax(0,1fr)] md:gap-4"
          >
            <div>
              <StatusTag status={item.status} />
            </div>
            <div className="min-w-0">
              <p className="font-semibold leading-snug break-words">{item.requirement}</p>
              <p className="mt-1 text-xs font-semibold text-brand-deep">
                {IMPORTANCE_LABEL[item.importance]}
              </p>
            </div>
            <div className="min-w-0 text-sm leading-relaxed break-words">
              {item.evidence && (
                <blockquote className="border-l-2 border-brand/40 pl-3 text-ink">
                  <span className="sr-only">CV’den alıntı: </span>“{item.evidence}”
                </blockquote>
              )}
              {item.note && (
                <p className={item.evidence ? 'mt-1.5 text-ink-soft' : 'text-ink-soft'}>{item.note}</p>
              )}
              {!item.evidence && !item.note && (
                <p className="text-ink-faint">{item.status === 'MISSING' ? 'CV’de karşılığı yok.' : '—'}</p>
              )}
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}

/** ATS bölümü: anahtar kelimeler (sunucuda birebir aranır), biçim kontrolleri, içerik sorunları ve formül. */
function AtsSection({ ats }: { ats: Ats }) {
  // Kalan (geçmeyen) kontroller önce: adayın düzeltmesi gerekenler üstte
  const checks = [...ats.checks].sort((a, b) => Number(a.passed) - Number(b.passed))
  return (
    <section aria-labelledby="cv-ats" className="panel p-6 sm:p-8">
      <h2 id="cv-ats" className="text-xl font-bold">
        ATS uygunluğu
      </h2>
      <p className="mt-1 max-w-prose text-sm text-ink-soft">
        İşe alım yazılımları (ATS) CV’ni önce metin olarak okur ve ilandaki anahtar kelimeleri arar.
      </p>

      <div className="mt-6 grid gap-8 lg:grid-cols-2">
        <div className="min-w-0">
          <h3 className="flex flex-wrap items-baseline justify-between gap-2 text-sm font-semibold text-ink-soft">
            <span>Anahtar kelimeler</span>
            <span className="text-brand-deep">Kapsam: %{ats.keywordCoverage}</span>
          </h3>
          {ats.keywords.length > 0 ? (
            <ul className="mt-3 flex flex-wrap gap-2">
              {ats.keywords.map((keyword, index) => {
                const importance = keyword.importance === 'REQUIRED' ? ' (zorunlu)' : ''
                return (
                  <li
                    key={`${index}-${keyword.term}`}
                    aria-label={`${keyword.term}${importance}: ${keyword.found ? 'CV’de var' : 'CV’de yok'}`}
                    className={
                      keyword.found
                        ? 'marker inline-flex items-center gap-1.5 rounded-full! px-3! py-0.5! text-sm font-semibold'
                        : 'inline-flex items-center gap-1.5 rounded-full border border-dashed border-sky px-3 py-0.5 text-sm font-medium text-brand-deep'
                    }
                  >
                    <span aria-hidden>{keyword.found ? '✓' : '✕'}</span>
                    <span>{keyword.term}</span>
                    {keyword.importance === 'REQUIRED' && (
                      <span aria-hidden className="text-xs opacity-80">
                        · zorunlu
                      </span>
                    )}
                  </li>
                )
              })}
            </ul>
          ) : (
            <p className="mt-3 text-sm text-ink-faint">İlanda anahtar kelime bulunamadı.</p>
          )}
          <p className="mt-3 text-xs text-ink-soft">
            Sarı: CV’nde birebir geçiyor. Kesik çizgili: CV’nde geçmiyor; gerçekten biliyorsan aynı ifadeyle
            ekle.
          </p>
        </div>

        <div className="min-w-0">
          <h3 className="text-sm font-semibold text-ink-soft">Biçim kontrolleri</h3>
          <ul className="mt-3 space-y-3">
            {checks.map((check) => (
              <li key={check.key} className="flex gap-3 text-sm">
                <span
                  aria-hidden
                  className={`mt-0.5 grid size-5 shrink-0 place-items-center rounded-full text-xs font-bold ${
                    check.passed ? 'bg-success-soft text-success-deep' : 'bg-danger-soft text-danger'
                  }`}
                >
                  {check.passed ? '✓' : '!'}
                </span>
                <div className="min-w-0">
                  <p className="font-semibold">
                    {check.label}
                    <span className={`ml-2 text-xs ${check.passed ? 'text-success-deep' : 'text-danger'}`}>
                      {check.passed ? 'Uygun' : 'Düzeltilmeli'}
                    </span>
                  </p>
                  <p className="mt-0.5 break-words text-ink-soft">{check.detail}</p>
                </div>
              </li>
            ))}
          </ul>
        </div>
      </div>

      {ats.contentIssues.length > 0 && (
        <div className="mt-8">
          <h3 className="text-sm font-semibold text-ink-soft">İçerik sorunları</h3>
          <ul className="mt-3 space-y-3 text-sm">
            {ats.contentIssues.map((item, index) => (
              <li key={`${index}-${item.issue}`} className="rounded-xl bg-ice/70 px-4 py-3">
                <p className="font-semibold break-words">{item.issue}</p>
                {item.suggestion && (
                  <p className="mt-1 break-words text-ink-soft">
                    <span className="font-semibold text-ink">Çözüm: </span>
                    {item.suggestion}
                  </p>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}

      <p className="mt-8 border-t border-rule pt-4 text-xs text-brand-deep">
        Nasıl hesaplandı: anahtar kelime kapsamı %60, biçim kontrolleri %40.
      </p>
    </section>
  )
}

const PRIORITY_ORDER: Record<ImprovementPriority, number> = { HIGH: 0, MEDIUM: 1, LOW: 2 }

const PRIORITY_STYLE: Record<ImprovementPriority, string> = {
  HIGH: 'bg-brand text-sheet',
  MEDIUM: 'bg-ice text-brand-deep',
  LOW: 'border border-rule bg-sheet text-ink-soft',
}

/** Yapılacaklar: öncelik sırasıyla. CV'den alıntı (`before`) varsa önce/sonra, yoksa yalnızca öneri. */
function Improvements({ items }: { items: Improvement[] }) {
  if (items.length === 0) return null
  const ordered = [...items].sort((a, b) => PRIORITY_ORDER[a.priority] - PRIORITY_ORDER[b.priority])
  return (
    <section aria-labelledby="cv-yapilacaklar" className="panel p-6 sm:p-8">
      <h2 id="cv-yapilacaklar" className="text-xl font-bold">
        Yapılacaklar
      </h2>
      <p className="mt-1 max-w-prose text-sm text-ink-soft">
        Önerilerdeki [%X] gibi yer tutucuları kendi gerçek rakamlarınla doldur; olmayan deneyimi ekleme.
      </p>
      <ol className="mt-6 space-y-5">
        {ordered.map((item, index) => (
          <li
            key={`${index}-${item.title}`}
            data-improvement=""
            className="rounded-2xl border border-rule p-5"
          >
            <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
              <span className="sr-only">Öncelik:</span>
              <span
                className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${PRIORITY_STYLE[item.priority]}`}
              >
                {PRIORITY_LABEL[item.priority]}
              </span>
              <h3 className="min-w-0 font-display text-lg font-semibold leading-snug break-words">
                {item.title}
              </h3>
            </div>
            {item.detail && <p className="mt-2 text-sm leading-relaxed text-ink-soft">{item.detail}</p>}
            <dl className="mt-4 grid gap-3 text-sm leading-relaxed">
              {item.before && (
                <div className="rounded-xl bg-paper px-4 py-3">
                  <dt className="text-xs font-semibold text-ink-soft">Önce:</dt>
                  <dd className="mt-1 break-words text-ink-soft">{item.before}</dd>
                </div>
              )}
              {/* Backend boş after kabul etmez; yine de boş kutu gösterilmesin */}
              {item.after.trim() && (
                <div className="rounded-xl bg-ice px-4 py-3">
                  <dt className="text-xs font-semibold text-brand-deep">
                    {item.before ? 'Sonra:' : 'Öneri:'}
                  </dt>
                  <dd className="mt-1 break-words text-ink">{item.after}</dd>
                </div>
              )}
            </dl>
          </li>
        ))}
      </ol>
    </section>
  )
}
