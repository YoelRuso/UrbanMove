import { useCallback, useState } from 'react'
import type { User } from '../api/identity'
import type { ResourceType } from '../api/types'
import { api } from '../api/urbanmove'
import { Empty } from '../components/Empty'
import { ErrorNotice } from '../components/ErrorNotice'
import { Icon } from '../components/Icon'
import { VehicleDrawing } from '../components/VehicleDrawing'
import { ZonesMap } from '../components/ZonesMap'
import { ZONES, zoneName } from '../data/zones'
import { RESOURCE_LABEL, shortId } from '../format'
import { useAction } from '../hooks/useAction'
import { useQuery } from '../hooks/useQuery'

const TYPES: { value: ResourceType | ''; label: string }[] = [
  { value: '', label: 'Todos' },
  { value: 'BIKE', label: 'Bicicletas' },
  { value: 'SCOOTER', label: 'Patinetes' },
]

export function ResourcesScreen({ user, onReserved }: { user: User; onReserved: () => void }) {
  const [zoneId, setZoneId] = useState('')
  const [type, setType] = useState<ResourceType | ''>('')
  const [mapOpen, setMapOpen] = useState(false)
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
      <div className="title">
        <h1>Vehículos disponibles</h1>
        {resources.data && <small>{resources.data.total} libres ahora</small>}
      </div>
      <div className="filters">
        <fieldset className="segmented">
          <legend>Tipo</legend>
          {TYPES.map(({ value, label }) => (
            <label key={value}>
              <input
                type="radio"
                name="type"
                checked={type === value}
                onChange={() => setType(value)}
              />
              {label}
            </label>
          ))}
        </fieldset>
        <label>
          Zona
          <select value={zoneId} onChange={(event) => setZoneId(event.target.value)}>
            <option value="">Todas las zonas</option>
            {ZONES.map((zone) => (
              <option key={zone.id} value={zone.id}>
                {zone.name}
              </option>
            ))}
          </select>
        </label>
        <button aria-expanded={mapOpen} onClick={() => setMapOpen(!mapOpen)}>
          <Icon name="map" />
          {mapOpen ? 'Ocultar mapa' : 'Ver mapa'}
        </button>
      </div>
      {mapOpen && <ZonesMap user={user} type={type} zoneId={zoneId} onSelect={setZoneId} />}
      <ErrorNotice message={action.error ?? resources.error} />
      {!resources.data && !resources.error && <p className="loading">Cargando…</p>}
      {resources.data?.items.length === 0 && (
        <Empty icon="vehicles" message="No hay vehículos libres con estos filtros." />
      )}
      <ul className="vehicles">
        {resources.data?.items.map((resource) => (
          <li key={resource.resourceId}>
            <VehicleDrawing type={resource.type} />
            <div>
              <h2 id={`vehicle-${resource.resourceId}`}>{RESOURCE_LABEL[resource.type]}</h2>
              <p className="place">
                <Icon name="pin" />
                {zoneName(resource.zoneId)}
              </p>
              <code>{shortId(resource.resourceId)}</code>
            </div>
            <button
              className="solid"
              disabled={action.busy}
              aria-describedby={`vehicle-${resource.resourceId}`}
              onClick={() => reserve(resource.resourceId)}
            >
              Reservar
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
