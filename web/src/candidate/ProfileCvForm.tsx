import { useState } from 'react'
import { getErrorMessage } from '../api/errors'
import { PdfDrop } from '../components/PdfDrop'
import { Alert, Button } from '../components/ui'
import { useProfileCvUpload } from './useProfileCv'

/** Profil CV'si yükleme/değiştirme formu (ana sayfa ve ayarlar). */
export function ProfileCvForm({ submitLabel, onUploaded }: { submitLabel: string; onUploaded?: () => void }) {
  const [file, setFile] = useState<File | null>(null)
  const upload = useProfileCvUpload()

  return (
    <div className="space-y-4">
      <PdfDrop
        label="Profil CV’si seç"
        file={file}
        onChange={(next) => {
          setFile(next)
          upload.reset()
        }}
        disabled={upload.isPending}
      />
      {upload.isError && <Alert tone="danger">{getErrorMessage(upload.error)}</Alert>}
      {upload.isSuccess && !file && <Alert>Profil CV’in kaydedildi.</Alert>}
      <Button
        disabled={!file}
        busy={upload.isPending}
        onClick={() =>
          file &&
          upload.mutate(file, {
            onSuccess: () => {
              setFile(null)
              onUploaded?.()
            },
          })
        }
      >
        {submitLabel}
      </Button>
    </div>
  )
}
