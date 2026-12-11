import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { register } from '../api/auth'
import { getFieldErrors, getFormError } from '../api/errors'
import type { RegisterRequest, UserRole } from '../api/types'
import { useAuth } from '../auth/context'
import { homePathFor } from '../auth/paths'
import { hasErrors, PASSWORD_HINT, validateRegister, type FieldErrors } from '../auth/validation'
import { Alert, Button, Checkbox, TextField } from '../components/ui'
import { AuthLayout } from './AuthLayout'

const ROLE_OPTIONS: { value: UserRole; label: string; description: string }[] = [
  { value: 'CANDIDATE', label: 'İş arıyorum', description: 'İlanlara başvur, mülakat pratiği yap' },
  { value: 'RECRUITER', label: 'İşe alım yapıyorum', description: 'İlan aç, adayları karşılaştır' },
]

/** Formda alanı olan istek alanları; backend bunlardan birine hata dönerse hata o alanın altında gösterilir. */
const REGISTER_FIELDS = ['fullName', 'email', 'password', 'title', 'kvkkConsent'] as const

/**
 * Kayıt ekranı. KVKK aydınlatma metni onayı zorunludur (backend de reddeder); yetenek havuzu rızası
 * isteğe bağlıdır ve yalnızca adaylara sorulur.
 */
export function RegisterPage() {
  const { session, signIn } = useAuth()
  const navigate = useNavigate()

  const [values, setValues] = useState<RegisterRequest>({
    fullName: '',
    email: '',
    password: '',
    role: 'CANDIDATE',
    title: '',
    kvkkConsent: false,
    talentPoolConsent: false,
  })
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})

  const mutation = useMutation({
    mutationFn: (request: RegisterRequest) => register(request),
    onSuccess: (response) => {
      signIn(response)
      navigate(homePathFor(response.user.role), { replace: true })
    },
    onError: (error) => setFieldErrors(getFieldErrors(error)),
  })

  if (session && !mutation.isSuccess) return <Navigate to={homePathFor(session.user.role)} replace />

  const set = <K extends keyof RegisterRequest>(key: K, value: RegisterRequest[K]) =>
    setValues((current) => ({ ...current, [key]: value }))

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    const request: RegisterRequest = {
      ...values,
      fullName: values.fullName.trim(),
      email: values.email.trim(),
      title: values.title?.trim() || undefined,
      // Yetenek havuzu yalnızca adaylar için anlamlı; rol değiştirildiyse eski seçim gönderilmez
      talentPoolConsent: values.role === 'CANDIDATE' && values.talentPoolConsent,
    }
    const errors = validateRegister(request)
    setFieldErrors(errors)
    if (!hasErrors(errors)) mutation.mutate(request)
  }

  const serverError = getFormError(mutation.error, REGISTER_FIELDS)

  return (
    <AuthLayout>
      <h1 className="text-4xl font-bold">Hesap oluştur</h1>
      <p className="mt-2 text-ink-soft">
        Zaten hesabın var mı?{' '}
        <Link to="/giris" className="font-semibold text-brand-deep underline underline-offset-4">
          Giriş yap
        </Link>
      </p>

      <form noValidate onSubmit={handleSubmit} className="mt-8 space-y-5">
        {serverError && <Alert tone="danger">{serverError}</Alert>}

        <fieldset>
          <legend className="mb-2 text-sm font-semibold">Platformu ne için kullanacaksın?</legend>
          <div className="grid gap-2 sm:grid-cols-2">
            {ROLE_OPTIONS.map((option) => (
              <label
                key={option.value}
                className="flex cursor-pointer flex-col rounded-xl border border-rule bg-sheet px-4 py-3 has-checked:border-brand has-checked:bg-ice has-checked:ring-1 has-checked:ring-brand has-focus-visible:outline-3 has-focus-visible:outline-sky"
              >
                <input
                  type="radio"
                  name="role"
                  value={option.value}
                  checked={values.role === option.value}
                  onChange={() => set('role', option.value)}
                  className="sr-only"
                />
                <span className="font-semibold">{option.label}</span>
                <span className="text-sm text-ink-soft">{option.description}</span>
              </label>
            ))}
          </div>
        </fieldset>

        <TextField
          label="Ad soyad"
          autoComplete="name"
          value={values.fullName}
          onChange={(event) => set('fullName', event.target.value)}
          error={fieldErrors.fullName}
        />
        <TextField
          label="E-posta"
          type="email"
          autoComplete="email"
          value={values.email}
          onChange={(event) => set('email', event.target.value)}
          error={fieldErrors.email}
        />
        <TextField
          label="Şifre"
          type="password"
          autoComplete="new-password"
          value={values.password}
          onChange={(event) => set('password', event.target.value)}
          hint={PASSWORD_HINT}
          error={fieldErrors.password}
        />
        <TextField
          label="Unvan (isteğe bağlı)"
          placeholder={
            values.role === 'CANDIDATE' ? 'Örn. Backend Geliştirici' : 'Örn. İnsan Kaynakları Uzmanı'
          }
          value={values.title}
          onChange={(event) => set('title', event.target.value)}
          error={fieldErrors.title}
        />

        <div className="space-y-4 border-t border-rule pt-5">
          <KvkkNotice />
          <Checkbox
            checked={values.kvkkConsent}
            onChange={(event) => set('kvkkConsent', event.target.checked)}
            error={fieldErrors.kvkkConsent}
          >
            Aydınlatma metnini okudum; CV'min yapay zekâ ile analiz edilmesine açık rıza veriyorum.
          </Checkbox>
          {values.role === 'CANDIDATE' && (
            <Checkbox
              checked={values.talentPoolConsent}
              onChange={(event) => set('talentPoolConsent', event.target.checked)}
            >
              Yetenek havuzuna katılmak istiyorum: başvurmadığım ilanlar için de işe alım uzmanları profilimi
              bulabilir. (İsteğe bağlı, Ayarlar'dan geri alabilirsin.)
            </Checkbox>
          )}
        </div>

        <Button type="submit" busy={mutation.isPending} className="w-full">
          Hesap oluştur
        </Button>
      </form>
    </AuthLayout>
  )
}

/** KVKK aydınlatma metni: varsayılan kapalı, isteyen açıp okur. */
function KvkkNotice() {
  return (
    <details className="group rounded-md bg-sheet px-4 py-3 text-sm">
      <summary className="cursor-pointer font-semibold marker:text-ink-faint">KVKK aydınlatma metni</summary>
      <div className="mt-3 space-y-2 text-ink-soft">
        <p>
          Kayıt bilgilerin (ad, e-posta, unvan) hesabını yönetmek için; yüklediğin CV'ler başvurduğun ilanla
          eşleştirme yapmak için işlenir.
        </p>
        <p>
          CV metni yapay zekâ servisine (Google Gemini) gönderilmeden önce e-posta, telefon, adres ve T.C.
          kimlik numarası gibi kişisel bilgiler maskelenir. Mülakat cevapların, değerlendirme için aynı
          servise gönderilir.
        </p>
        <p>
          Verilerini dilediğin zaman Ayarlar &gt; Verilerim bölümünden indirebilir, hesabını ve tüm verilerini
          silebilirsin.
        </p>
      </div>
    </details>
  )
}
