import { useIsFetching, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { fetchRecommendedJobs } from '../../api/candidate'
import { queryKeys } from '../../api/queryKeys'
import { useAuth } from '../../auth/context'
import { ProfileCvForm } from '../../candidate/ProfileCvForm'
import { formatDate } from '../../components/format'
import { PageBody, PageHero, Panel } from '../../components/PageHero'
import { EmptyState, ErrorState, Loading } from '../../components/states'
import { buttonClass } from '../../components/styles'
import type { RecommendedJob } from '../../api/types'

/**
 * Aday ana sayfası: "Sana özel ilanlar". Öneriler profil CV'sinin vektörüne en yakın 5 aktif ilandır
 * (kosinüs benzerliği). Profil CV'si yoksa önce onu yükletir; başka bir şey göstermenin anlamı yoktur.
 */
export function RecommendationsPage() {
  const { session } = useAuth()
  const user = session!.user
  // Profil CV'si başka istemciden yüklenmiş olabilir; güncel profil okunurken "önce CV yükle" bir an görünmesin
  const refreshingProfile = useIsFetching({ queryKey: queryKeys.me }) > 0
  const firstName = user.fullName.split(/\s+/)[0]

  return (
    <>
      <PageHero
        title="Sana özel ilanlar"
        subtitle={
          user.hasProfileCv
            ? `Merhaba ${firstName}. Profil CV’ine anlamca en yakın açık ilanlar burada; en uygun olan en üstte.`
            : `Merhaba ${firstName}. Profil CV’ini yükle, açık ilanlar arasından sana en uygun beşini bulalım.`
        }
      />
      <PageBody>
        {!user.hasProfileCv && refreshingProfile ? (
          <Panel>
            <Loading label="Profilin kontrol ediliyor" />
          </Panel>
        ) : user.hasProfileCv ? (
          <>
            <Recommendations />
            <Shortcuts />
          </>
        ) : (
          <Panel>
            <div className="grid gap-10 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
              <div className="max-w-prose space-y-4 text-ink-soft">
                <p className="font-display text-2xl font-bold text-ink">Önce profil CV’ini yükle.</p>
                <p>
                  CV’ni okuyup açık ilanlar arasından sana en uygun beşini bulacağız. CV’n yalnızca öneri için
                  kullanılır; bir ilana başvururken o ilan için ayrıca CV seçersin.
                </p>
                <ol className="space-y-3 pt-2">
                  {[
                    'CV’ni yükle',
                    'Benzerliğe göre sıralı ilanları gör',
                    'Başvur, sonucu ve gelişim planını al',
                  ].map((step, index) => (
                    <li key={step} className="flex items-center gap-3 text-ink">
                      <span className="grid size-8 shrink-0 place-items-center rounded-full bg-ice font-display font-bold text-brand">
                        {index + 1}
                      </span>
                      {step}
                    </li>
                  ))}
                </ol>
                <p>
                  Beklemek istemezsen{' '}
                  <Link
                    to="/aday/ilanlar"
                    className="font-semibold text-brand-deep underline underline-offset-4"
                  >
                    tüm ilanlara
                  </Link>{' '}
                  göz atabilirsin.
                </p>
              </div>
              <ProfileCvForm submitLabel="CV’yi yükle ve ilanları bul" />
            </div>
          </Panel>
        )}
      </PageBody>
    </>
  )
}

function Recommendations() {
  const recommended = useQuery({ queryKey: queryKeys.recommendedJobs, queryFn: fetchRecommendedJobs })

  if (recommended.isPending)
    return (
      <Panel>
        <Loading label="Öneriler hazırlanıyor" />
      </Panel>
    )
  if (recommended.isError)
    return <ErrorState error={recommended.error} onRetry={() => recommended.refetch()} />
  if (recommended.data.length === 0) {
    return (
      <EmptyState title="Şu an açık ilan yok">
        Yeni ilanlar açıldıkça burada görünür. Bu arada{' '}
        <Link to="/aday/cv-kontrolu" className="font-semibold text-brand-deep underline underline-offset-4">
          başka bir sitedeki ilanı
        </Link>{' '}
        CV’nle karşılaştırıp ATS uyumunu kontrol edebilirsin.
      </EmptyState>
    )
  }

  const [best, ...rest] = recommended.data
  return (
    <ol className="grid gap-5 md:grid-cols-2">
      <li className="md:col-span-2">
        <RecommendationCard item={best!} featured />
      </li>
      {rest.map((item) => (
        <li key={item.job.id}>
          <RecommendationCard item={item} />
        </li>
      ))}
    </ol>
  )
}

/**
 * Öneri kartı: benzerlik yüzdesi ve çubuğu, ilan özeti, aranan yetkinlikler. En uygun ilan geniş kartla öne çıkar.
 * Benzerlik CV ile ilan metninin anlam yakınlığıdır (0–100); uyum puanı değildir, o başvurunca hesaplanır.
 */
function RecommendationCard({
  item: { job, similarity },
  featured = false,
}: {
  item: RecommendedJob
  featured?: boolean
}) {
  const percent = Math.round(similarity * 100)
  return (
    <article
      className={`panel group relative flex h-full flex-col gap-5 p-6 transition-shadow hover:shadow-[0_20px_45px_-25px_rgba(26,115,232,0.55)] ${
        featured ? 'sm:flex-row sm:items-center sm:p-8' : ''
      }`}
    >
      <div className={featured ? 'sm:w-44 sm:shrink-0' : ''}>
        <p className="flex items-baseline gap-2">
          <span className={`font-display font-bold text-brand ${featured ? 'text-5xl' : 'text-3xl'}`}>
            %{percent}
          </span>
          <span className="text-sm text-ink-soft">benzerlik</span>
        </p>
        <span aria-hidden className="mt-2 block h-2 overflow-hidden rounded-full bg-ice">
          <span
            className="block h-full rounded-full bg-gradient-to-r from-brand to-sky"
            style={{ width: `${percent}%` }}
          />
        </span>
        {featured && <p className="mt-2 text-xs font-semibold text-brand-deep">Sana en yakın ilan</p>}
      </div>
      <div className="min-w-0 flex-1">
        <h2 className={`font-bold ${featured ? 'text-2xl' : 'text-lg'}`}>
          <Link
            to={`/aday/ilanlar/${job.id}`}
            className="after:absolute after:inset-0 group-hover:text-brand"
          >
            {job.title}
          </Link>
        </h2>
        <p className="mt-1 text-sm text-ink-soft">
          {job.companyName}, en az {job.minExperienceYears} yıl deneyim, {formatDate(job.createdAt)}
        </p>
        <ul className="mt-4 flex flex-wrap gap-2">
          {job.requiredSkills.map((skill) => (
            <li key={skill} className="rounded-full bg-ice px-3 py-1 text-xs font-semibold text-brand-deep">
              {skill}
            </li>
          ))}
        </ul>
      </div>
    </article>
  )
}

/** Sayfanın altında diğer araçlara kısayollar: öneri dışı ilan arama ve dış ilan analizi. */
function Shortcuts() {
  return (
    <div className="grid gap-5 md:grid-cols-2">
      <div className="panel flex flex-col gap-4 bg-gradient-to-br from-ice to-sheet p-6">
        <p className="font-display text-xl font-bold">Başka bir sitedeki ilan mı?</p>
        <p className="text-sm text-ink-soft">
          İlan metnini yapıştır, CV’nle karşılaştıralım: uyum puanı, ATS uyumu ve CV’ni iyileştirme önerileri.
          Sonuç kaydedilmez.
        </p>
        <Link to="/aday/cv-kontrolu" className={buttonClass('primary', 'self-start')}>
          CV kontrolü yap
        </Link>
      </div>
      <div className="panel flex flex-col gap-4 p-6">
        <p className="font-display text-xl font-bold">Tüm açık ilanlar</p>
        <p className="text-sm text-ink-soft">Pozisyon, şirket, yetkinlik ve deneyimine göre ara.</p>
        <Link to="/aday/ilanlar" className={buttonClass('secondary', 'self-start')}>
          İlanlara göz at
        </Link>
      </div>
    </div>
  )
}
