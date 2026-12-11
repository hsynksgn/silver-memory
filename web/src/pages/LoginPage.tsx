import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { login } from '../api/auth'
import { getFieldErrors, getFormError } from '../api/errors'
import type { LoginRequest } from '../api/types'
import { useAuth } from '../auth/context'
import { homePathFor } from '../auth/paths'
import { hasErrors, validateLogin, type FieldErrors } from '../auth/validation'
import { Alert, Button, TextField } from '../components/ui'
import { AuthLayout } from './AuthLayout'

const LOGIN_FIELDS = ['email', 'password'] as const

/** Giriş ekranı. Başarılı girişte, girişe yönlendirilmeden önce açılmak istenen sayfaya döner. */
export function LoginPage() {
  const { session, logoutReason, signIn } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})

  const mutation = useMutation({
    mutationFn: (values: LoginRequest) => login(values),
    onSuccess: (response) => {
      signIn(response)
      navigate(from ?? homePathFor(response.user.role), { replace: true })
    },
    onError: (error) => setFieldErrors(getFieldErrors(error)),
  })

  // Oturum zaten açıksa giriş formu gösterilmez
  if (session && !mutation.isSuccess) return <Navigate to={homePathFor(session.user.role)} replace />

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    const values = { email: email.trim(), password }
    const errors = validateLogin(values)
    setFieldErrors(errors)
    if (!hasErrors(errors)) mutation.mutate(values)
  }

  // Alan hatası alanın altında gösterilir; üstte yalnızca alanla ilgisiz hatalar (şifre hatalı, 429)
  const serverError = getFormError(mutation.error, LOGIN_FIELDS)

  return (
    <AuthLayout>
      <h1 className="text-4xl font-bold">Giriş yap</h1>
      <p className="mt-2 text-ink-soft">
        Hesabın yok mu?{' '}
        <Link to="/kayit" className="font-semibold text-brand-deep underline underline-offset-4">
          Kayıt ol
        </Link>
      </p>

      <div className="mt-8 space-y-5">
        {logoutReason === 'expired' && !mutation.isError && (
          <Alert>Oturumunun süresi doldu. Devam etmek için tekrar giriş yap.</Alert>
        )}
        {logoutReason === 'deleted' && !mutation.isError && (
          <Alert>Hesabın ve tüm kişisel verilerin silindi.</Alert>
        )}
        {serverError && <Alert tone="danger">{serverError}</Alert>}

        <form noValidate onSubmit={handleSubmit} className="space-y-5">
          <TextField
            label="E-posta"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            error={fieldErrors.email}
          />
          <TextField
            label="Şifre"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            error={fieldErrors.password}
          />
          <Button type="submit" busy={mutation.isPending} className="w-full">
            Giriş yap
          </Button>
        </form>
      </div>
    </AuthLayout>
  )
}
