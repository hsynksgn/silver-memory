import { useDropzone } from 'react-dropzone'

/** Backend sınırı: spring.servlet.multipart.max-file-size=5MB. */
export const MAX_PDF_BYTES = 5 * 1024 * 1024

/**
 * Tek PDF seçme alanı (sürükle-bırak veya tıkla). Başvuru, profil CV'si ve CV kontrolünde ortak.
 * Seçilen dosya üst bileşende tutulur; reddedilen dosya için Türkçe hata gösterilir.
 */
export function PdfDrop({
  label,
  file,
  onChange,
  error,
  disabled = false,
}: {
  label: string
  file: File | null
  onChange: (file: File | null) => void
  error?: string
  disabled?: boolean
}) {
  const { getRootProps, getInputProps, isDragActive, fileRejections } = useDropzone({
    accept: { 'application/pdf': ['.pdf'] },
    maxSize: MAX_PDF_BYTES,
    multiple: false,
    disabled,
    onDrop: (accepted) => {
      if (accepted[0]) onChange(accepted[0])
    },
  })
  const rejection = fileRejections[0]?.errors[0]?.code
  const rejectionText =
    rejection === 'file-too-large'
      ? 'Dosya 5 MB’tan büyük.'
      : rejection === 'file-invalid-type'
        ? 'Yalnızca PDF dosyası seçilebilir.'
        : rejection
          ? 'Tek bir PDF dosyası seç.'
          : undefined
  const shownError = error ?? rejectionText

  return (
    <div>
      <div
        {...getRootProps()}
        className={`cursor-pointer rounded-md border-2 border-dashed px-5 py-6 text-center transition-colors ${
          shownError
            ? 'border-danger/60'
            : isDragActive
              ? 'border-brand bg-ice'
              : 'border-brand/30 bg-ice/40 hover:border-brand hover:bg-ice'
        } ${disabled ? 'cursor-not-allowed opacity-60' : ''}`}
      >
        <input {...getInputProps()} aria-label={label} />
        {file ? (
          <p>
            <span className="font-semibold">{file.name}</span>
            <span className="ml-2 text-sm text-ink-soft">{(file.size / 1024 / 1024).toFixed(1)} MB</span>
            <span className="mt-1 block text-sm text-ink-soft">
              Değiştirmek için yeni bir PDF bırak ya da tıkla
            </span>
          </p>
        ) : (
          <p>
            <span className="font-semibold">CV’ni (PDF) buraya sürükle</span>
            <span className="mt-1 block text-sm text-ink-soft">ya da tıklayıp seç; en fazla 5 MB</span>
          </p>
        )}
      </div>
      {shownError && <p className="mt-1.5 text-sm text-danger">{shownError}</p>}
    </div>
  )
}
