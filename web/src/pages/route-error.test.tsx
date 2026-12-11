import { render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { routes } from '../routes'
import { RouteErrorPage } from './RouteErrorPage'

/** Hata ekranını, verilen davranışla (indirilemeyen parça ya da çöken sayfa) tek rotada dener. */
function renderFailingRoute(child: Parameters<typeof createMemoryRouter>[0][number]) {
  const router = createMemoryRouter([{ errorElement: <RouteErrorPage />, children: [child] }], {
    initialEntries: ['/'],
  })
  render(<RouterProvider router={router} />)
}

describe('hata ekranı', () => {
  it('kök rota hataları Türkçe hata ekranıyla yakalar', () => {
    expect(routes[0].errorElement).toBeDefined()
    expect(routes).toHaveLength(1)
  })

  it('yeni sürümden sonra indirilemeyen sayfa parçası için yenilemeyi önerir', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    renderFailingRoute({
      path: '/',
      lazy: () => Promise.reject(new TypeError('Failed to fetch dynamically imported module: /assets/x.js')),
    })
    expect(
      await screen.findByRole('heading', { name: 'Uygulamanın yeni sürümü yayınlandı' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sayfayı yenile' })).toBeInTheDocument()
  })

  it('çizim sırasında çöken sayfada genel hata metnini gösterir', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    function Broken(): never {
      throw new Error('beklenmeyen')
    }
    renderFailingRoute({ path: '/', Component: Broken })
    expect(
      await screen.findByRole('heading', { name: 'Bu sayfa açılırken bir sorun oluştu' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ana sayfaya dön' })).toBeInTheDocument()
  })
})
