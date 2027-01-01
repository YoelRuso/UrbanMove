import { useCallback, useState } from 'react'
import type { User } from '../api/identity'
import type { ResourceType } from '../api/types'
import { api } from '../api/urbanmove'
import { ErrorNotice } from '../components/ErrorNotice'
import { ZONES, zoneName } from '../data/zones'
import { RESOURCE_LABEL, shortId } from '../format'
import { useAction } from '../hooks/useAction'
import { useQuery } from '../hooks/useQuery'

export function ResourcesScreen({ user, onReserved }: { user: User; onReserved: () => void }) {
  const [zoneId, setZoneId] = useState('')
  const [type, setType] = useState<ResourceType | ''>('')
  const load = useCallback(
    () => api.availability(user, { zoneId, type: type || undefined }),
    [user, zoneId, type],
  )
  const resources = useQuery(load)
  const action = useAction()

  async function reserve(resourceId: string) {
    const done = await action.run(`reserve:${resourceId}`, (key) =>
      api.reserve(user, resourceId, key),
    )
    if (done) onReserved()
    else resources.reload()
  }

  return (
    <section>
      <h2>Vehículos disponibles</h2>
      <div className="filters">
        <label>
          Zona
          <select value={zoneId} onChange={(event) => setZoneId(event.target.value)}>
            <option value="">Todas</option>
            {ZONES.map((zone) => (
              <option key={zone.id} value={zone.id}>
                {zone.name}
              </option>
            ))}
          </select>
        </label>
        <label>
          Tipo
          <select value={type} onChange={(event) => setType(event.target.value as ResourceType | '')}>
            <option value="">Todos</option>
            <option value="BIKE">{RESOURCE_LABEL.BIKE}</option>
            <option value="SCOOTER">{RESOURCE_LABEL.SCOOTER}</option>
          </select>
        </label>
      </div>
      <ErrorNotice message={action.error ?? resources.error} />
      {!resources.data && !resources.error && <p>Cargando…</p>}
      {resources.data?.items.length === 0 && <p>No hay vehículos libres con estos filtros.</p>}
      <ul className="cards">
        {resources.data?.items.map((resource) => (
          <li key={resource.resourceId} className="card">
            <div>
              <strong>
                {RESOURCE_LABEL[resource.type]} {shortId(resource.resourceId)}
              </strong>
              <span>{zoneName(resource.zoneId)}</span>
            </div>
            <button disabled={action.busy} onClick={() => reserve(resource.resourceId)}>
              Reservar
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
