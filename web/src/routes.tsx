import type { ComponentType } from 'react'
import { Navigate, Outlet, type RouteObject } from 'react-router'
import { RequireAuth } from './auth/RequireAuth'
import { RootRedirect } from './auth/RootRedirect'
import { AppLayout } from './layout/AppLayout'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { RegisterPage } from './pages/RegisterPage'
import { RouteErrorPage } from './pages/RouteErrorPage'

/**
 * Sayfa modülünü ilk ziyarette yükler (Vite her sayfayı ayrı parçaya böler). Böylece giriş ekranı yalnızca
 * kendi kodunu indirir; İK aday sayfalarını, aday da İK sayfalarını hiç indirmez.
 */
function page<K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K): RouteObject['lazy'] {
  return async () => ({ Component: (await load())[name] })
}

/**
 * Uygulama rotaları. Adresler Türkçedir (kullanıcının gördüğü dil). Testler aynı listeyi bellek içi
 * router ile kullanır, böylece gerçek yönlendirme kuralları test edilir.
 */
export const routes: RouteObject[] = [
  {
    // Yolsuz kök: tüm sayfalardaki yükleme/çizim hataları burada Türkçe hata ekranıyla yakalanır
    errorElement: <RouteErrorPage />,
    children: [
      { path: '/', element: <RootRedirect /> },
      { path: '/giris', element: <LoginPage /> },
      { path: '/kayit', element: <RegisterPage /> },
      {
        element: (
          <RequireAuth>
            <AppLayout />
          </RequireAuth>
        ),
        children: [
          {
            // Aday paneli: tüm alt sayfalar yalnızca CANDIDATE rolüne açık
            path: '/aday',
            element: (
              <RequireAuth role="CANDIDATE">
                <Outlet />
              </RequireAuth>
            ),
            children: [
              {
                index: true,
                lazy: page(() => import('./pages/candidate/RecommendationsPage'), 'RecommendationsPage'),
              },
              {
                path: 'ilanlar',
                lazy: page(() => import('./pages/candidate/JobSearchPage'), 'JobSearchPage'),
              },
              {
                path: 'ilanlar/:jobId',
                lazy: page(() => import('./pages/candidate/JobDetailPage'), 'JobDetailPage'),
              },
              {
                path: 'basvurular',
                lazy: page(() => import('./pages/candidate/MyApplicationsPage'), 'MyApplicationsPage'),
              },
              {
                path: 'basvurular/:applicationId',
                lazy: page(() => import('./pages/candidate/MyApplicationPage'), 'MyApplicationPage'),
              },
              {
                path: 'cv-kontrolu',
                lazy: page(() => import('./pages/candidate/CvCheckPage'), 'CvCheckPage'),
              },
              { path: 'hizli-analiz', element: <Navigate to="/aday/cv-kontrolu" replace /> },
              { path: 'ayarlar', lazy: page(() => import('./pages/candidate/SettingsPage'), 'SettingsPage') },
            ],
          },
          {
            // İK paneli: tüm alt sayfalar yalnızca RECRUITER rolüne açık
            path: '/ik',
            element: (
              <RequireAuth role="RECRUITER">
                <Outlet />
              </RequireAuth>
            ),
            children: [
              { index: true, lazy: page(() => import('./pages/recruiter/MyJobsPage'), 'MyJobsPage') },
              {
                path: 'ilanlar/yeni',
                lazy: page(() => import('./pages/recruiter/JobFormPage'), 'JobFormPage'),
              },
              {
                path: 'ilanlar/:jobId/duzenle',
                lazy: page(() => import('./pages/recruiter/JobFormPage'), 'JobFormPage'),
              },
              {
                path: 'ilanlar/:jobId',
                lazy: page(() => import('./pages/recruiter/JobLayout'), 'JobLayout'),
                children: [
                  {
                    index: true,
                    lazy: page(() => import('./pages/recruiter/ApplicationsTab'), 'ApplicationsTab'),
                  },
                  {
                    path: 'karsilastir',
                    lazy: page(() => import('./pages/recruiter/CompareTab'), 'CompareTab'),
                  },
                  { path: 'yukle', lazy: page(() => import('./pages/recruiter/UploadTab'), 'UploadTab') },
                  {
                    path: 'havuz',
                    lazy: page(() => import('./pages/recruiter/TalentPoolTab'), 'TalentPoolTab'),
                  },
                  {
                    path: 'ilan',
                    lazy: page(() => import('./pages/recruiter/JobDescriptionTab'), 'JobDescriptionTab'),
                  },
                ],
              },
              {
                path: 'basvurular/:applicationId',
                lazy: page(() => import('./pages/recruiter/ApplicationDetailPage'), 'ApplicationDetailPage'),
              },
            ],
          },
        ],
      },
      {
        // Tam ekran mülakat simülatörü: menü çubuğu olmadan, uygulama düzeninin dışında
        path: '/aday/mulakat/:sessionId',
        element: (
          <RequireAuth role="CANDIDATE">
            <Outlet />
          </RequireAuth>
        ),
        children: [
          { index: true, lazy: page(() => import('./pages/candidate/InterviewPage'), 'InterviewPage') },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
