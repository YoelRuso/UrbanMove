import { useEffect, useState, type FormEvent } from 'react'
import { request, type ApiError } from './api/http'
import type { Account, Credentials, LoginResponse } from './api/types'
import { Brand, Icon } from './Icon'
import { Feedback } from './Feedback'
import { Operations } from './Operations'
import { FleetDrawing } from './FleetDrawing'

const storageKey = 'urbanmove.operations'
const expired = 'La sesión ha caducado. Vuelve a iniciar sesión.'

interface Session {
  token: string
  expiresAt: number
}

function restore(): Session | null {
  try {
    const saved: Session = JSON.parse(sessionStorage.getItem(storageKey) ?? 'null')
    if (saved?.token && Number.isFinite(saved.expiresAt)) return saved
  } catch {
    sessionStorage.removeItem(storageKey)
  }
  return null
}

export default function App() {
  const [session, setSession] = useState(restore)
  const [account, setAccount] = useState<Account>()
  const [error, setError] = useState<unknown>()
  const [busy, setBusy] = useState(false)
  const [visible, setVisible] = useState(false)

  function logout(reason?: unknown) {
    sessionStorage.removeItem(storageKey)
    setAccount(undefined)
    setSession(null)
    setVisible(false)
    setError(reason)
  }

  useEffect(() => {
    if (!session) return
    const { token, expiresAt } = session
    if (expiresAt <= Date.now()) {
      const timer = window.setTimeout(() => logout(new Error(expired)), 0)
      return () => clearTimeout(timer)
    }
    let active = true
    function unauthorized(event: Event) {
      const { detail } = event as CustomEvent<{ token: string; error: ApiError }>
      if (token === detail.token) logout(detail.error)
    }
    function checkExpiry() {
      if (Date.now() >= expiresAt) logout(new Error(expired))
    }
    const timer = window.setTimeout(checkExpiry, expiresAt - Date.now())
    window.addEventListener('unauthorized', unauthorized)
    document.addEventListener('visibilitychange', checkExpiry)
    request<Account>('identity', 'auth/me', { token }).then(user => {
      if (!active) return
      if (!user.roles.some(role => role === 'ADMIN' || role === 'MAINTENANCE')) {
        logout(new Error('Acceso restringido. Necesitas una cuenta de mantenimiento o administración.'))
        return
      }
      sessionStorage.setItem(storageKey, JSON.stringify(session))
      setAccount(user)
    }).catch(reason => {
      if (active) logout(reason)
    })
    return () => {
      active = false
      clearTimeout(timer)
      window.removeEventListener('unauthorized', unauthorized)
      document.removeEventListener('visibilitychange', checkExpiry)
    }
  }, [session])

  async function login(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const body: Credentials = { email: String(data.get('email')).trim(), password: String(data.get('password')) }
    setBusy(true)
    setError(null)
    try {
      const result = await request<LoginResponse>('identity', 'auth/login', { method: 'POST', body })
      setSession({ token: result.accessToken, expiresAt: Date.now() + result.expiresIn * 1000 })
    } catch (reason) {
      setError(reason)
    } finally {
      setBusy(false)
    }
  }

  if (account && session) return <Operations account={account} token={session.token} logout={() => logout()} />

  return <main className="access">
    <section className="sign-in">
      <Brand />
      <form onSubmit={login}>
        <div className="eyebrow">Mantenimiento y operaciones</div>
        <h1>Iniciar sesión</h1>
        <fieldset disabled={busy || !!session}>
          <label>Correo electrónico
            <span className="input-icon"><Icon name="mail" />
              <input name="email" type="email" autoComplete="username" required placeholder="nombre@empresa.es" />
            </span>
          </label>
          <label htmlFor="password">Contraseña</label>
          <div className="input-icon password">
            <Icon name="lock" />
            <input id="password" name="password" type={visible ? 'text' : 'password'}
              required minLength={8} autoComplete="current-password" placeholder="Mínimo 8 caracteres" />
            <button type="button" className="plain" aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
              onClick={() => setVisible(!visible)}><Icon name={visible ? 'hidden' : 'eye'} /></button>
          </div>
          <Feedback error={error} />
          <button className="primary" type="submit">
            {session ? 'Comprobando permisos…' : busy ? 'Iniciando sesión…' : 'Entrar'} <Icon name="arrow" />
          </button>
        </fieldset>
      </form>
      <small><Icon name="lock" /> Acceso exclusivo para personal autorizado</small>
    </section>
    <FleetDrawing />
  </main>
}
