import { useState, type ReactNode } from 'react'
import type { IncidentStatus, RelocationStatus } from './api/types'
import { date, incidentStates, relocationStates, shortId } from './labels'
import { Icon } from './Icon'

const states = { ...incidentStates, ...relocationStates }
type Status = IncidentStatus | RelocationStatus

export function Badge({ status }: { status: Status }) {
  return <span className={'badge ' + status}>{states[status]}</span>
}

interface SummaryProps {
  title: string
  time: string
  status?: Status
  icon?: ReactNode
  children: ReactNode
}

export function Summary({ title, time, status, icon, children }: SummaryProps) {
  return <>
    {icon && <span className="symbol">{icon}</span>}
    <span className="summary">
      <span><strong>{title}</strong>{status && <Badge status={status} />}</span>
      <small>{children} · {date(time)}</small>
    </span>
  </>
}

export function Heading({ title, id, status }: { title: string; id: string; status?: Status }) {
  return <header className="heading">
    <div><h2>{title}</h2><code>{id}</code></div>
    {status && <Badge status={status} />}
  </header>
}

export function Person({ id, userId }: { id: string | null; userId: string }) {
  if (!id) return 'Sin asignar'
  return id === userId ? 'Tú' : <code title={id}>{shortId(id)}</code>
}

export function Identifiers({ ids }: { ids: string[] }) {
  const [message, setMessage] = useState('')
  async function copy() {
    try {
      await navigator.clipboard.writeText(ids.join('\n'))
      setMessage('Identificadores copiados.')
    } catch {
      setMessage('No se pudo acceder al portapapeles. Selecciona y copia los identificadores manualmente.')
    }
  }
  return <>
    <button onClick={copy}><Icon name="copy" />Copiar identificadores</button>
    <p aria-live="polite">{message}</p>
    <div className="ids">{ids.map(id => <code key={id}>{id}</code>)}</div>
  </>
}
