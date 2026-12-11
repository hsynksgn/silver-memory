import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { deleteMyAccount, exportMyData, updateTalentPoolConsent } from '../../api/candidate'
import { getErrorMessage } from '../../api/errors'
import { useAuth } from '../../auth/context'
import { PageBody, PageHero } from '../../components/PageHero'
import { StatTile } from '../../components/viz'
import { ProfileCvForm } from '../../candidate/ProfileCvForm'
import { saveBlob } from '../../components/format'
import { Alert, Button, Checkbox, TextField } from '../../components/ui'

/**
 * Ayarlar / Verilerim (KVKK): profil CV'si, yetenek havuzu rızası, verileri dışa aktarma ve hesabı silme.
 */
export function SettingsPage() {
  const { session } = useAuth()
  const user = session!.user

  return (
    <>
      <PageHero title="Ayarlar ve verilerim" subtitle={`${user.fullName}, ${user.email}`}>
        <dl className="flex flex-wrap gap-3">
          <StatTile onDark label="Profil CV’si" value={user.hasProfileCv ? 'Yüklü' : 'Yok'} />
          <StatTile onDark label="Yetenek havuzu" value={user.talentPoolConsent ? 'Açık' : 'Kapalı'} />
        </dl>
      </PageHero>
      <PageBody>
        <div className="grid gap-6 lg:grid-cols-2">
          <Block title="Profil CV’si">
            <p className="text-ink-soft">
              {user.hasProfileCv
                ? 'Profil CV’in yüklü; sana özel ilanlar buna göre seçiliyor. Yeni bir CV yüklersen öneriler yenilenir.'
                : 'Henüz profil CV’in yok. Yüklersen sana en uygun açık ilanları önerebiliriz.'}
            </p>
            <div className="mt-4 max-w-md">
              <ProfileCvForm submitLabel={user.hasProfileCv ? 'CV’yi değiştir' : 'CV’yi yükle'} />
            </div>
          </Block>

          <Block title="Yetenek havuzu">
            <PoolConsent />
          </Block>

          <Block title="Verilerimi indir">
            <DataExport />
          </Block>

          <Block title="Hesabımı sil" danger>
            <DeleteAccount email={user.email} />
          </Block>
        </div>
      </PageBody>
    </>
  )
}

function Block({
  title,
  danger = false,
  children,
}: {
  title: string
  danger?: boolean
  children: React.ReactNode
}) {
  return (
    <section className={`panel p-6 sm:p-8 ${danger ? 'border-danger/30' : ''}`}>
      <h2 className={`text-xl font-bold ${danger ? 'text-danger' : ''}`}>{title}</h2>
      <div className="mt-3">{children}</div>
    </section>
  )
}

function PoolConsent() {
  const { session, updateUser } = useAuth()
  const consent = useMutation({
    mutationFn: (value: boolean) => updateTalentPoolConsent(value),
    onSuccess: (user) => updateUser(user),
  })
  const checked = consent.isPending ? consent.variables : session!.user.talentPoolConsent

  return (
    <div className="space-y-3">
      <Checkbox
        checked={checked}
        disabled={consent.isPending}
        onChange={(event) => consent.mutate(event.target.checked)}
      >
        Profilim, başvurmadığım ilanlar için de İK uzmanlarının aramalarında görünebilir.
      </Checkbox>
      <p className="max-w-prose text-sm text-ink-soft">
        İsteğe bağlıdır. Kapatırsan aramalardan hemen çıkarsın; başvurularını etkilemez.
      </p>
      {consent.isError && <Alert tone="danger">{getErrorMessage(consent.error)}</Alert>}
    </div>
  )
}

function DataExport() {
  const exportData = useMutation({
    mutationFn: exportMyData,
    onSuccess: (blob) => saveBlob(blob, `ai-hire-verilerim-${new Date().toISOString().slice(0, 10)}.json`),
  })
  return (
    <div className="space-y-3">
      <p className="max-w-prose text-ink-soft">
        Hesap bilgilerin, başvuruların, analiz sonuçların ve mülakat oturumların tek bir JSON dosyası olarak
        iner.
      </p>
      {exportData.isError && <Alert tone="danger">{getErrorMessage(exportData.error)}</Alert>}
      <Button variant="secondary" busy={exportData.isPending} onClick={() => exportData.mutate()}>
        JSON olarak indir
      </Button>
    </div>
  )
}

/** Hesap silme geri alınamaz: e-posta adresini yazarak onaylatılır (yanlışlıkla tıklamaya karşı). */
function DeleteAccount({ email }: { email: string }) {
  const { signOut } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [typed, setTyped] = useState('')
  const remove = useMutation({
    mutationFn: deleteMyAccount,
    onSuccess: () => {
      queryClient.clear()
      signOut('deleted')
      navigate('/giris', { replace: true })
    },
  })
  const confirmed = typed.trim().toLocaleLowerCase('tr') === email.toLocaleLowerCase('tr')

  return (
    <div className="space-y-4">
      <p className="max-w-prose text-ink-soft">
        Hesabın, CV’lerin, başvuruların ve mülakat oturumların kalıcı olarak silinir. Bu işlem geri alınamaz.
      </p>
      <div className="max-w-md">
        <TextField
          label={`Onaylamak için e-posta adresini yaz: ${email}`}
          type="email"
          autoComplete="off"
          value={typed}
          onChange={(event) => setTyped(event.target.value)}
        />
      </div>
      {remove.isError && <Alert tone="danger">{getErrorMessage(remove.error)}</Alert>}
      <Button variant="danger" disabled={!confirmed} busy={remove.isPending} onClick={() => remove.mutate()}>
        Hesabımı kalıcı olarak sil
      </Button>
    </div>
  )
}
