import { useState, type FormEvent } from 'react'
import { register, signIn } from '../api/auth'
import type { User } from '../api/identity'
import { ErrorNotice } from '../components/ErrorNotice'
import { Brand, Icon } from '../components/Icon'
import { FleetDrawing } from '../components/VehicleDrawing'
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
  const [visible, setVisible] = useState(false)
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
    <main className="access">
      <div className="sign-in">
        <Brand />
        <form onSubmit={submit}>
          <h1>{creating ? 'Crear cuenta' : 'Iniciar sesión'}</h1>
          <p>Reserva una bici o un patinete y muévete por la ciudad.</p>
          {expiredEmail && !action.error && (
            <p className="notice" role="status">
              Tu sesión ha caducado. Entra de nuevo para continuar: tus reservas y tu viaje no se
              pierden.
            </p>
          )}
          <ErrorNotice message={action.error} />
          <label>
            Correo electrónico
            <span className="input-icon">
              <Icon name="mail" />
              <input
                type="email"
                name="email"
                autoComplete="username"
                spellCheck={false}
                required
                value={email}
                onChange={(event) => setEmail(event.target.value)}
              />
            </span>
          </label>
          <div className="field">
            <label htmlFor="password">Contraseña</label>
            <span className="input-icon">
              <Icon name="lock" />
              <input
                id="password"
                name="password"
                type={visible ? 'text' : 'password'}
                autoComplete={creating ? 'new-password' : 'current-password'}
                required
                minLength={8}
                aria-describedby={creating ? 'password-hint' : undefined}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
              />
              <button
                type="button"
                className="plain"
                aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
                onClick={() => setVisible(!visible)}
              >
                <Icon name={visible ? 'hidden' : 'eye'} />
              </button>
            </span>
            {creating && <small id="password-hint">Mínimo 8 caracteres.</small>}
          </div>
          <button type="submit" className="primary" disabled={action.busy}>
            {creating ? 'Crear cuenta' : 'Entrar'}
            <Icon name="arrow" />
          </button>
          <button
            type="button"
            className="plain"
            disabled={action.busy}
            onClick={() => setCreating(!creating)}
          >
            {creating ? 'Ya tengo cuenta' : 'Crear una cuenta'}
          </button>
        </form>
      </div>
      <FleetDrawing />
    </main>
  )
}
