import { useRef, useState } from 'react'
import { ApiError } from '../api/client'
import { errorMessage } from '../api/messages'

/**
 * Ejecuta una acción del usuario (un POST) sin permitir dos a la vez.
 *
 * Cada acción recibe una Idempotency-Key asociada a `name`. Si no se sabe si el servidor la aplicó
 * (sin respuesta o error 5xx), el siguiente intento reutiliza la clave y el servicio devuelve la
 * respuesta original en lugar de repetir la operación.
 */
export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()
  const running = useRef(false)
  const keys = useRef(new Map<string, string>())

  async function run(name: string, action: (idempotencyKey: string) => Promise<unknown>) {
    if (running.current) return false
    running.current = true
    setBusy(true)
    setError(undefined)
    const key = keys.current.get(name) ?? crypto.randomUUID()
    keys.current.set(name, key)
    try {
      await action(key)
      keys.current.delete(name)
      return true
    } catch (failure) {
      const uncertain = failure instanceof ApiError && (failure.status === 0 || failure.status >= 500)
      if (!uncertain) keys.current.delete(name)
      setError(errorMessage(failure))
      return false
    } finally {
      running.current = false
      setBusy(false)
    }
  }

  return { run, busy, error }
}
