import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { checkCv } from '../../api/candidate'
import { getErrorMessage, getFieldErrors } from '../../api/errors'
import { CvCheckReportView } from '../../components/CvCheckReport'
import { PdfDrop } from '../../components/PdfDrop'
import { PageBody, PageHero } from '../../components/PageHero'
import { Alert, Button, TextArea } from '../../components/ui'

/** Backend: cv-check jobText en fazla 10.000 karakter. */
const MAX_JOB_TEXT = 10_000

/**
 * CV kontrolü: başka bir sitedeki ilan metni + PDF CV → uyum ve ATS raporu. Hiçbir yere kaydedilmez ve başvuru
 * sayılmaz, bu yüzden raporda başvur düğmesi yoktur. Saatte 10 kontrol sınırı vardır (backend 429 döner).
 */
export function CvCheckPage() {
  const [jobText, setJobText] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [errors, setErrors] = useState<{ jobText?: string; file?: string }>({})
  const check = useMutation({ mutationFn: () => checkCv({ jobText: jobText.trim() }, file!) })

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const next = {
      jobText: jobText.trim() ? undefined : 'İlan metnini yapıştır',
      file: file ? undefined : 'CV’ni seç',
    }
    setErrors(next)
    if (!next.jobText && !next.file) check.mutate()
  }
  const serverFieldErrors = getFieldErrors(check.error)

  return (
    <>
      <PageHero
        title="CV kontrolü"
        subtitle="Başka bir sitede gördüğün ilanı CV’nle karşılaştır; uyum puanını, ATS uyumunu ve CV’ni nasıl iyileştireceğini gör. Sonuç hiçbir yere kaydedilmez ve başvuru sayılmaz. Saatte en fazla 10 kontrol yapabilirsin."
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
              // Rapor kontrol edilen ilan metnine aittir; metin değişince eskisi gösterilmez
              check.reset()
            }}
            disabled={check.isPending}
            error={errors.jobText ?? serverFieldErrors.jobText}
          />
          <div className="space-y-5">
            <div>
              <p className="mb-1.5 text-sm font-semibold">CV’n</p>
              <PdfDrop
                label="Kontrol için CV seç"
                file={file}
                onChange={(next) => {
                  setFile(next)
                  setErrors((current) => ({ ...current, file: undefined }))
                  check.reset()
                }}
                error={errors.file}
                disabled={check.isPending}
              />
            </div>
            {check.isError && <Alert tone="danger">{getErrorMessage(check.error)}</Alert>}
            <Button type="submit" className="w-full" busy={check.isPending}>
              {check.isPending ? 'CV kontrol ediliyor…' : 'CV’mi kontrol et'}
            </Button>
            {check.isPending && (
              <p role="status" className="text-sm text-ink-soft">
                Yapay zekâ CV’ni ilanla karşılaştırıyor; bu bir dakikayı bulabilir.
              </p>
            )}
          </div>
        </form>

        {check.data && (
          <div className="rise mt-8">
            <CvCheckReportView report={check.data} />
          </div>
        )}
      </PageBody>
    </>
  )
}
