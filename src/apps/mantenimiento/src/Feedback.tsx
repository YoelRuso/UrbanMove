import { ApiError } from './api/http'

export function Feedback({ error }: { error: unknown }) {
  if (!error) return null
  return <div role="alert" className="error">
    {error instanceof Error ? error.message : 'Ha ocurrido un error. Inténtalo de nuevo.'}
    {error instanceof ApiError && <small>Correlación <code>{error.correlationId}</code></small>}
  </div>
}
