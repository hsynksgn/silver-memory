import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useDropzone } from 'react-dropzone'
import { Link, useSearchParams } from 'react-router'
import { getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import { fetchBatch, uploadBatch } from '../../api/recruiter'
import type { Batch, BatchItem, BatchItemStatus } from '../../api/types'
import { EmptyState, ErrorState, Loading } from '../../components/states'
import { Score } from '../../components/status'
import { Alert, Button, Checkbox } from '../../components/ui'
import { useJob } from '../../recruiter/jobContext'

/** Backend sınırları: app.batch.max-files=15, spring.servlet.multipart.max-file-size=5MB. */
export const MAX_FILES = 15
export const MAX_FILE_BYTES = 5 * 1024 * 1024

/** Eklenmeyen dosya ve nedeni (dropzone'un reddettikleri + toplam sınırı aşanlar). */
interface Rejection {
  file: File
  errors: readonly { code: string; message: string }[]
}

const REJECTION_TEXT: Record<string, string> = {
  'file-invalid-type': 'PDF değil',
  'file-too-large': '5 MB’tan büyük',
  'too-many-files': 'En fazla 15 dosya seçilebilir',
}

/**
 * Toplu CV yükleme (spesifikasyon Bölüm 9): sürükle-bırak, rıza beyanı zorunlu, sonra canlı ilerleme.
 * Yükleme numarası adres satırında tutulur (?yukleme=ID): sayfa yenilense de ilerleme kaybolmaz.
 */
export function UploadTab() {
  const job = useJob()
  const [params, setParams] = useSearchParams()
  const batchId = params.get('yukleme') ? Number(params.get('yukleme')) : null

  return (
    <div className="grid gap-10 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
      <UploadForm
        jobId={job.id}
        active={job.active}
        onUploaded={(batch) => setParams({ yukleme: String(batch.batchId) }, { replace: true })}
      />
      <section aria-labelledby="ilerleme-baslik">
        <h2 id="ilerleme-baslik" className="text-xl font-bold">
          Yükleme durumu
        </h2>
        <div className="mt-4">
          {batchId ? (
            <BatchProgress batchId={batchId} />
          ) : (
            <EmptyState title="Henüz yükleme yapılmadı">
              Yüklediğin her CV ayrı ayrı analiz edilir. Burada kaç tanesinin bittiğini canlı olarak görürsün.
            </EmptyState>
          )}
        </div>
      </section>
    </div>
  )
}

function UploadForm({
  jobId,
  active,
  onUploaded,
}: {
  jobId: number
  active: boolean
  onUploaded: (batch: Batch) => void
}) {
  const queryClient = useQueryClient()
  const [files, setFiles] = useState<File[]>([])
  const [rejections, setRejections] = useState<Rejection[]>([])
  const [consent, setConsent] = useState(false)
  const [consentError, setConsentError] = useState<string>()

  const upload = useMutation({
    mutationFn: () => uploadBatch(jobId, files, consent),
    onSuccess: (batch) => {
      queryClient.setQueryData(queryKeys.batch(batch.batchId), batch)
      void queryClient.invalidateQueries({ queryKey: queryKeys.jobApplications(jobId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.jobStats(jobId) })
      setFiles([])
      setRejections([])
      setConsent(false)
      onUploaded(batch)
    },
  })

  const { getRootProps, getInputProps, isDragActive } = useDropzone({
    accept: { 'application/pdf': ['.pdf'] },
    maxSize: MAX_FILE_BYTES,
    disabled: !active || upload.isPending,
    onDrop: (accepted, rejected) => {
      // Aynı ad ve boyuttaki dosya iki kez eklenmez; toplam sınır aşılırsa fazlası reddedilir
      const merged = [...files]
      const overflow: Rejection[] = []
      for (const file of accepted) {
        if (merged.some((f) => f.name === file.name && f.size === file.size)) continue
        if (merged.length >= MAX_FILES) {
          overflow.push({ file, errors: [{ code: 'too-many-files', message: '' }] })
          continue
        }
        merged.push(file)
      }
      setFiles(merged)
      setRejections([...rejected, ...overflow])
    },
  })

  const submit = () => {
    if (!consent) {
      setConsentError('Yüklemek için rıza beyanını onaylamalısın')
      return
    }
    upload.mutate()
  }

  if (!active) {
    return (
      <EmptyState title="İlan kapalı">
        Kapalı bir ilana CV yüklenemez. Yüklemek için önce ilanı yeniden yayınla.
      </EmptyState>
    )
  }

  return (
    <section aria-labelledby="yukle-baslik">
      <h2 id="yukle-baslik" className="text-xl font-bold">
        CV yükle
      </h2>
      <p className="mt-1 text-ink-soft">Tek seferde en fazla 15 PDF, her biri en fazla 5 MB.</p>

      <div
        {...getRootProps()}
        className={`mt-4 cursor-pointer rounded-md border-2 border-dashed px-6 py-10 text-center transition-colors ${
          isDragActive ? 'border-brand bg-ice' : 'border-brand/30 bg-ice/40 hover:border-brand hover:bg-ice'
        }`}
      >
        <input {...getInputProps()} aria-label="PDF dosyalarını seç" />
        <p className="font-semibold">
          {isDragActive ? 'Bırak, listeye eklensin' : 'PDF dosyalarını buraya sürükle'}
        </p>
        <p className="mt-1 text-sm text-ink-soft">ya da tıklayıp bilgisayarından seç</p>
      </div>

      {rejections.length > 0 && (
        <div className="mt-4">
          <Alert tone="danger">
            <p className="font-semibold">Bu dosyalar eklenmedi:</p>
            <ul className="mt-1 list-disc pl-5">
              {rejections.map(({ file, errors }) => (
                <li key={`${file.name}-${file.size}`}>
                  {file.name}: {errors.map((e) => REJECTION_TEXT[e.code] ?? e.message).join(', ')}
                </li>
              ))}
            </ul>
          </Alert>
        </div>
      )}

      {files.length > 0 && (
        <ul aria-label="Yüklenecek dosyalar" className="mt-4 divide-y divide-rule border-y border-rule">
          {files.map((file) => (
            <li
              key={`${file.name}-${file.size}`}
              className="flex items-center justify-between gap-4 py-2 text-sm"
            >
              <span className="truncate">{file.name}</span>
              <span className="flex shrink-0 items-center gap-3 text-ink-soft">
                {(file.size / 1024 / 1024).toFixed(1)} MB
                <button
                  type="button"
                  onClick={() => setFiles(files.filter((f) => f !== file))}
                  className="font-semibold text-brand-deep underline-offset-4 hover:underline"
                  aria-label={`${file.name} dosyasını listeden çıkar`}
                >
                  Çıkar
                </button>
              </span>
            </li>
          ))}
        </ul>
      )}

      <div className="mt-6 space-y-5">
        <Checkbox
          checked={consent}
          onChange={(event) => {
            setConsent(event.target.checked)
            setConsentError(undefined)
          }}
          error={consentError}
        >
          Bu CV’lerin sahiplerinden, kişisel verilerinin yapay zekâ ile değerlendirilmesi için açık rıza
          alındığını beyan ederim.
        </Checkbox>
        {upload.isError && <Alert tone="danger">{getErrorMessage(upload.error)}</Alert>}
        <Button onClick={submit} busy={upload.isPending} disabled={files.length === 0}>
          {files.length > 0 ? `${files.length} CV’yi yükle ve puanlat` : 'CV’leri yükle ve puanlat'}
        </Button>
      </div>
    </section>
  )
}

const ITEM_TEXT: Record<BatchItemStatus, string> = {
  PENDING: 'Sırada',
  PROCESSED: 'Tamamlandı',
  FAILED: 'Başarısız',
  DUPLICATE: 'Daha önce yüklenmiş',
}

/**
 * Canlı ilerleme: SSE'den BATCH_PROGRESS gelince sorgu yenilenir (sse/invalidation.ts). Bildirim bağlantısı
 * koparsa diye işlem sürerken 10 sn'de bir de yoklanır.
 */
function BatchProgress({ batchId }: { batchId: number }) {
  const batch = useQuery({
    queryKey: queryKeys.batch(batchId),
    queryFn: () => fetchBatch(batchId),
    refetchInterval: (query) => (query.state.data?.status === 'PROCESSING' ? 10_000 : false),
  })

  if (batch.isPending) return <Loading label="Yükleme durumu alınıyor" />
  if (batch.isError) return <ErrorState error={batch.error} onRetry={() => batch.refetch()} />

  const { totalFiles, completedCount, failedCount, duplicateCount, status, items } = batch.data
  const done = completedCount + failedCount + duplicateCount
  const finished = status !== 'PROCESSING'

  return (
    <div>
      <div
        role="progressbar"
        aria-label="Yükleme ilerlemesi"
        aria-valuemin={0}
        aria-valuemax={totalFiles}
        aria-valuenow={done}
        aria-valuetext={`${totalFiles} dosyanın ${done} tanesi işlendi`}
        className="flex h-3 overflow-hidden rounded-full bg-rule"
      >
        <Segment count={completedCount} total={totalFiles} className="bg-brand" />
        <Segment count={duplicateCount} total={totalFiles} className="bg-ink-faint" />
        <Segment count={failedCount} total={totalFiles} className="bg-danger" />
      </div>
      <p className="mt-3 font-semibold" aria-live="polite">
        {finished ? 'Tamamlandı: ' : 'İşleniyor: '}
        {done} / {totalFiles} dosya
      </p>
      <dl className="mt-1 flex flex-wrap gap-x-6 text-sm text-ink-soft">
        <Count label="analiz edildi" value={completedCount} />
        <Count label="tekrar eden" value={duplicateCount} />
        <Count label="başarısız" value={failedCount} />
      </dl>

      <ul className="mt-6 divide-y divide-rule border-y border-rule">
        {items.map((item) => (
          <ItemRow key={item.itemId} item={item} />
        ))}
      </ul>
    </div>
  )
}

function Segment({ count, total, className }: { count: number; total: number; className: string }) {
  if (count === 0 || total === 0) return null
  return (
    <span
      className={`h-full transition-[width] duration-500 ${className}`}
      style={{ width: `${(count / total) * 100}%` }}
    />
  )
}

function Count({ label, value }: { label: string; value: number }) {
  return (
    <div className="flex gap-1">
      <dd className="font-semibold tabular-nums text-ink">{value}</dd>
      <dt>{label}</dt>
    </div>
  )
}

function ItemRow({ item }: { item: BatchItem }) {
  return (
    <li className="flex items-start justify-between gap-4 py-2.5 text-sm">
      <div className="min-w-0">
        {item.applicationId ? (
          <Link
            to={`/ik/basvurular/${item.applicationId}`}
            className="font-semibold underline-offset-4 hover:underline"
          >
            {item.candidateFullName ?? item.fileName}
          </Link>
        ) : (
          <span className="font-semibold">{item.fileName}</span>
        )}
        {item.candidateFullName && <p className="truncate text-ink-soft">{item.fileName}</p>}
        {item.errorMessage && <p className="text-danger">{item.errorMessage}</p>}
      </div>
      <div className="flex shrink-0 items-center gap-3">
        {item.status === 'PROCESSING' || item.itemStatus === 'PENDING' ? (
          <span className="text-ink-soft">Analiz ediliyor</span>
        ) : item.aiMatchScore !== null ? (
          <Score value={item.aiMatchScore} />
        ) : (
          <span className={item.itemStatus === 'FAILED' ? 'text-danger' : 'text-ink-soft'}>
            {ITEM_TEXT[item.itemStatus]}
          </span>
        )}
      </div>
    </li>
  )
}
