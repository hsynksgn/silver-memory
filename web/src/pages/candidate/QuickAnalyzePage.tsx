import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { quickAnalyze } from '../../api/candidate'
import { getErrorMessage, getFieldErrors } from '../../api/errors'
import type { QuickAnalysis } from '../../api/types'
import { Roadmap, SkillList, TextList } from '../../components/analysis'
import { PdfDrop } from '../../components/PdfDrop'
import { PageBody, PageHero } from '../../components/PageHero'
import { Score } from '../../components/status'
import { MatchBar, ScoreRing } from '../../components/viz'
import { Alert, Button, TextArea } from '../../components/ui'

/** Backend: quick-analyze jobText en fazla 10.000 karakter. */
const MAX_JOB_TEXT = 10_000

/**
 * Hızlı dış ilan analizi: başka bir sitedeki ilan metni + PDF CV → anlık uyum puanı, gelişim planı ve olası mülakat
 * soruları. Hiçbir yere kaydedilmez ve başvuru sayılmaz. Saatte 10 analiz sınırı vardır (backend 429 döner).
 */
export function QuickAnalyzePage() {
  const [jobText, setJobText] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [errors, setErrors] = useState<{ jobText?: string; file?: string }>({})
  const analysis = useMutation({ mutationFn: () => quickAnalyze(jobText.trim(), file!) })

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const next = {
      jobText: jobText.trim() ? undefined : 'İlan metnini yapıştır',
      file: file ? undefined : 'CV’ni seç',
    }
    setErrors(next)
    if (!next.jobText && !next.file) analysis.mutate()
  }
  const serverFieldErrors = getFieldErrors(analysis.error)

  return (
    <>
      <PageHero
        title="Hızlı analiz"
        subtitle="Başka bir sitede gördüğün ilanı CV’nle karşılaştır. Sonuç hiçbir yere kaydedilmez ve başvuru sayılmaz. Saatte en fazla 10 analiz yapabilirsin."
        aside={
          analysis.data ? (
            <ScoreRing value={analysis.data.matchScore} size={176} label="uyum puanı" onDark />
          ) : undefined
        }
      />
      <PageBody>
        <form
          noValidate
          onSubmit={submit}
          className="panel grid gap-8 p-6 shadow-[0_24px_50px_-30px_rgba(10,26,68,0.45)] sm:p-8 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]"
        >
          <TextArea
            label="İlan metni"
            hint={`${jobText.length.toLocaleString('tr-TR')} / ${MAX_JOB_TEXT.toLocaleString('tr-TR')} karakter`}
            rows={12}
            maxLength={MAX_JOB_TEXT}
            placeholder="İlanın tamamını buraya yapıştır: pozisyon, sorumluluklar, aranan yetkinlikler…"
            value={jobText}
            onChange={(event) => {
              setJobText(event.target.value)
              setErrors((current) => ({ ...current, jobText: undefined }))
            }}
            error={errors.jobText ?? serverFieldErrors.jobText}
          />
          <div className="space-y-5">
            <div>
              <p className="mb-1.5 text-sm font-semibold">CV’n</p>
              <PdfDrop
                label="Analiz için CV seç"
                file={file}
                onChange={(next) => {
                  setFile(next)
                  setErrors((current) => ({ ...current, file: undefined }))
                }}
                error={errors.file}
                disabled={analysis.isPending}
              />
            </div>
            {analysis.isError && <Alert tone="danger">{getErrorMessage(analysis.error)}</Alert>}
            <Button type="submit" className="w-full" busy={analysis.isPending}>
              {analysis.isPending ? 'Analiz ediliyor' : 'Karşılaştır'}
            </Button>
            {analysis.isPending && (
              <p role="status" className="text-sm text-ink-soft">
                Yapay zekâ CV’ni ilanla karşılaştırıyor; bu yarım dakikayı bulabilir.
              </p>
            )}
          </div>
        </form>

        {analysis.data && <AnalysisResult result={analysis.data} />}
      </PageBody>
    </>
  )
}

function AnalysisResult({ result }: { result: QuickAnalysis }) {
  return (
    <div className="rise space-y-8">
      <section
        aria-labelledby="sonuc"
        className="grid items-start gap-8 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]"
      >
        <div className="panel p-6 sm:p-8">
          <h2 id="sonuc" className="text-xl font-bold">
            Sonuç
          </h2>
          <div className="mt-4 flex flex-wrap items-center gap-x-8 gap-y-4">
            <Score value={result.matchScore} size="lg" />
            <p className="min-w-0 max-w-prose flex-1 leading-relaxed">{result.scoreRationale}</p>
          </div>
          <div className="mt-6">
            <MatchBar
              matched={result.matchedSkills?.length ?? 0}
              missing={result.missingSkills?.length ?? 0}
            />
          </div>
          <SkillList title="CV’nde bulunanlar" skills={result.matchedSkills} marked />
          <SkillList title="İlanın istediği ama CV’nde görünmeyenler" skills={result.missingSkills} />
          {result.summary && (
            <p className="mt-6 max-w-prose leading-relaxed text-ink-soft">{result.summary}</p>
          )}
        </div>
        <aside className="panel space-y-10 bg-gradient-to-b from-ice to-sheet p-6 sm:p-8">
          <TextList title="Güçlü yönlerin" items={result.strengths} />
          <TextList
            title="Mülakatta sorulabilecekler"
            description="CV’ndeki projelere dair; cevaplarını önceden düşünmek işine yarar."
            items={result.projectVerificationQuestions}
          />
        </aside>
      </section>
      <div className="panel p-6 sm:p-8">
        <Roadmap weeks={result.careerRoadmap} />
      </div>
    </div>
  )
}
