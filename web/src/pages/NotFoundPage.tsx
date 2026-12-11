import { Link } from 'react-router'

/** Bilinmeyen adres. */
export function NotFoundPage() {
  return (
    <main className="mx-auto max-w-xl px-5 py-24">
      <h1 className="text-3xl font-bold">Bu sayfa bulunamadı</h1>
      <p className="mt-3 text-ink-soft">Adres yanlış yazılmış ya da sayfa kaldırılmış olabilir.</p>
      <Link to="/" className="mt-6 inline-block font-semibold underline underline-offset-4">
        Ana sayfaya dön
      </Link>
    </main>
  )
}
