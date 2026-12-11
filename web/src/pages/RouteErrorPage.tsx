import { isRouteErrorResponse, Link, useRouteError } from 'react-router'
import { NotFoundPage } from './NotFoundPage'

/**
 * Sayfa yüklenirken ya da çizilirken oluşan hataların ekranı (kök rotanın `errorElement`'i). Bu olmadan
 * React Router İngilizce "Unexpected Application Error!" gösterir.
 *
 * En sık neden: yeni sürüm yayınlandıktan sonra açık kalmış eski sekme, artık sunucuda olmayan sayfa
 * parçasını (lazy chunk) indirmeye çalışır. Sayfayı yenilemek yeni sürümü yükler ve sorunu çözer.
 */
export function RouteErrorPage() {
  const error = useRouteError()
  if (isRouteErrorResponse(error) && error.status === 404) return <NotFoundPage />

  const chunkMissing = isChunkLoadError(error)
  return (
    <main className="mx-auto max-w-xl px-5 py-24">
      <h1 className="text-3xl font-bold">
        {chunkMissing ? 'Uygulamanın yeni sürümü yayınlandı' : 'Bu sayfa açılırken bir sorun oluştu'}
      </h1>
      <p className="mt-3 text-ink-soft">
        {chunkMissing
          ? 'Sayfayı yenilediğinde yeni sürüm yüklenir; kaydettiğin bilgiler kaybolmaz.'
          : 'Sayfayı yenilemeyi dene. Sorun sürerse ana sayfadan devam edebilirsin.'}
      </p>
      <div className="mt-6 flex flex-wrap items-center gap-5">
        <button
          type="button"
          onClick={() => window.location.reload()}
          className="rounded-xl bg-brand px-5 py-2.5 font-semibold text-white hover:bg-brand-deep"
        >
          Sayfayı yenile
        </button>
        <Link to="/" reloadDocument className="font-semibold text-brand-deep underline underline-offset-4">
          Ana sayfaya dön
        </Link>
      </div>
    </main>
  )
}

/** Tarayıcıların "dinamik modül indirilemedi" hataları (Chrome, Firefox, Safari metinleri farklı). */
function isChunkLoadError(error: unknown): boolean {
  const message = error instanceof Error ? error.message : String(error ?? '')
  return /dynamically imported module|Importing a module script failed|error loading dynamically imported module/i.test(
    message,
  )
}
