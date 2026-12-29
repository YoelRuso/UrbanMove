import { useState, type FormEvent } from 'react'
import { register, signIn } from '../api/auth'
import type { User } from '../api/identity'
import { ErrorNotice } from '../components/ErrorNotice'
import { useAction } from '../hooks/useAction'

interface Props {
  /** Correo de la sesión que acaba de caducar, si la hay. */
  expiredEmail?: string
  onSignedIn: (user: User) => void
}

export function SignInScreen({ expiredEmail, onSignedIn }: Props) {
  const [creating, setCreating] = useState(false)
  const [email, setEmail] = useState(expiredEmail ?? '')
  const [password, setPassword] = useState('')
  const action = useAction()

  async function submit(event: FormEvent) {
    event.preventDefault()
    const credentials = { email: email.trim(), password }
    if (creating) {
      const created = await action.run('register', () => register(credentials))
      if (!created) return
      // La cuenta ya existe: si falla la entrada, el siguiente intento es iniciar sesión.
      setCreating(false)
    }
    await action.run('sign-in', async () => onSignedIn(await signIn(credentials)))
  }

  return (
    <main>
      <h1>UrbanMove</h1>
      <h2>{creating ? 'Crear cuenta' : 'Iniciar sesión'}</h2>
      {expiredEmail && !action.error && (
        <p role="status">
          Tu sesión ha caducado. Entra de nuevo para continuar: tus reservas y tu viaje no se pierden.
        </p>
      )}
      <ErrorNotice message={action.error} />
      <form onSubmit={submit}>
        <label>
          Correo electrónico
          <input
            type="email"
            autoComplete="username"
            required
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
        </label>
        <label>
          Contraseña
          <input
            type="password"
            autoComplete={creating ? 'new-password' : 'current-password'}
            required
            minLength={8}
            aria-describedby={creating ? 'password-hint' : undefined}
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
        </label>
        {creating && <small id="password-hint">Mínimo 8 caracteres.</small>}
        <div className="actions">
          <button type="submit" disabled={action.busy}>
            {creating ? 'Crear cuenta' : 'Entrar'}
          </button>
          <button
            type="button"
            className="secondary"
            disabled={action.busy}
            onClick={() => setCreating(!creating)}
          >
            {creating ? 'Ya tengo cuenta' : 'Crear una cuenta'}
          </button>
        </div>
      </form>
    </main>
  )
}
