import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { PageBody, PageHero } from '../../components/PageHero'
import { getFieldErrors, getFormError } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import { createJob, fetchJob, updateJob } from '../../api/recruiter'
import type { Job, JobInput } from '../../api/types'
import { hasErrors, type FieldErrors } from '../../auth/validation'
import { ErrorState, Loading } from '../../components/states'
import { Alert, Button, TextArea, TextField } from '../../components/ui'
import { JOB_LIMITS, validateJob } from '../../recruiter/jobValidation'
import { SkillsInput } from '../../recruiter/SkillsInput'

const JOB_FIELDS = ['title', 'companyName', 'description', 'requiredSkills', 'minExperienceYears'] as const

/** Backend'in "requiredSkills[2]" gibi liste elemanı hatalarını listenin alanına bağlar. */
function serverFieldErrors(error: unknown): FieldErrors {
  const result: FieldErrors = {}
  for (const [field, message] of Object.entries(getFieldErrors(error))) {
    result[field.replace(/\[\d+]$/, '')] ??= message
  }
  return result
}

/** Yeni ilan: /ik/ilanlar/yeni. Düzenleme: /ik/ilanlar/:jobId/duzenle (mevcut ilan önce yüklenir). */
export function JobFormPage() {
  const { jobId } = useParams()
  const id = jobId ? Number(jobId) : null
  const job = useQuery({
    queryKey: queryKeys.job(id ?? 0),
    queryFn: () => fetchJob(id!),
    enabled: id !== null,
  })

  if (id === null) return <JobForm />
  if (job.isPending) return <Loading label="İlan yükleniyor" />
  if (job.isError) return <ErrorState error={job.error} onRetry={() => job.refetch()} />
  return <JobForm job={job.data} />
}

function JobForm({ job }: { job?: Job }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [values, setValues] = useState<JobInput>({
    title: job?.title ?? '',
    companyName: job?.companyName ?? '',
    description: job?.description ?? '',
    requiredSkills: job?.requiredSkills ?? [],
    minExperienceYears: job?.minExperienceYears ?? 0,
  })
  // Sayı alanı boş bırakılabilsin diye metin olarak tutulur
  const [years, setYears] = useState(String(job?.minExperienceYears ?? 0))
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})

  const mutation = useMutation({
    mutationFn: (input: JobInput) => (job ? updateJob(job.id, input) : createJob(input)),
    onSuccess: (saved) => {
      queryClient.setQueryData(queryKeys.job(saved.id), saved)
      void queryClient.invalidateQueries({ queryKey: queryKeys.myJobsAll })
      navigate(`/ik/ilanlar/${saved.id}`, { replace: Boolean(job) })
    },
    onError: (error) => setFieldErrors(serverFieldErrors(error)),
  })

  const set = <K extends keyof JobInput>(key: K, value: JobInput[K]) =>
    setValues((current) => ({ ...current, [key]: value }))

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    const input: JobInput = {
      title: values.title.trim(),
      companyName: values.companyName.trim(),
      description: values.description.trim(),
      requiredSkills: values.requiredSkills,
      minExperienceYears: years.trim() === '' ? Number.NaN : Number(years),
    }
    const errors = validateJob(input)
    setFieldErrors(errors)
    if (!hasErrors(errors)) mutation.mutate(input)
  }

  const formError = getFormError(mutation.error, JOB_FIELDS)
  const cancelTo = job ? `/ik/ilanlar/${job.id}` : '/ik'

  return (
    <>
      <PageHero
        title={job ? 'İlanı düzenle' : 'Yeni ilan'}
        back={{ to: cancelTo, label: job ? 'İlana dön' : 'İlanlarıma dön' }}
        subtitle={
          job
            ? 'Yetkinlikleri değiştirirsen yeni başvurular güncel listeye göre puanlanır; mevcut puanlar değişmez.'
            : 'Aranan yetkinlikleri net yaz: CV’ler bu listeye göre okunur ve puanlanır.'
        }
      />
      <PageBody>
        <form
          noValidate
          onSubmit={handleSubmit}
          className="panel max-w-3xl space-y-6 p-6 shadow-[0_24px_50px_-30px_rgba(10,26,68,0.45)] sm:p-8"
        >
          {formError && <Alert tone="danger">{formError}</Alert>}
          <div className="grid gap-6 sm:grid-cols-2">
            <TextField
              label="Pozisyon"
              placeholder="Örn. Backend Geliştirici"
              maxLength={JOB_LIMITS.title}
              value={values.title}
              onChange={(event) => set('title', event.target.value)}
              error={fieldErrors.title}
            />
            <TextField
              label="Şirket"
              maxLength={JOB_LIMITS.companyName}
              value={values.companyName}
              onChange={(event) => set('companyName', event.target.value)}
              error={fieldErrors.companyName}
            />
          </div>
          <SkillsInput
            value={values.requiredSkills}
            onChange={(skills) => set('requiredSkills', skills)}
            error={fieldErrors.requiredSkills}
          />
          <TextField
            label="En az deneyim (yıl)"
            type="number"
            inputMode="numeric"
            min={0}
            max={JOB_LIMITS.maxExperience}
            className="max-w-48"
            value={years}
            onChange={(event) => setYears(event.target.value)}
            error={fieldErrors.minExperienceYears}
          />
          <TextArea
            label="İlan metni"
            hint="Sorumluluklar, ekip ve beklentiler. Yapay zekâ adayları bu metne ve yetkinlik listesine göre değerlendirir."
            maxLength={JOB_LIMITS.description}
            rows={10}
            value={values.description}
            onChange={(event) => set('description', event.target.value)}
            error={fieldErrors.description}
          />
          <div className="flex flex-wrap gap-3">
            <Button type="submit" busy={mutation.isPending}>
              {job ? 'Değişiklikleri kaydet' : 'İlanı yayınla'}
            </Button>
            <Link
              to={cancelTo}
              className="inline-flex items-center px-4 font-semibold text-ink-soft hover:text-ink"
            >
              Vazgeç
            </Link>
          </div>
        </form>
      </PageBody>
    </>
  )
}
