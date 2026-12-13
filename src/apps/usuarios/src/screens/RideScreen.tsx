import { useCallback, useState } from 'react'
import type { User } from '../api/identity'
import type { Ride } from '../api/types'
import { api } from '../api/urbanmove'
import { ErrorNotice } from '../components/ErrorNotice'
import { ZONES, zoneName } from '../data/zones'
import { formatCost, formatDateTime, formatDuration, shortId } from '../format'
import { useAction } from '../hooks/useAction'
import { useQuery } from '../hooks/useQuery'

export function RideScreen({ user }: { user: User }) {
  const load = useCallback(async () => (await api.rides(user, 'IN_PROGRESS')).items, [user])
  const rides = useQuery(load)
  const action = useAction()
  const [destination, setDestination] = useState(ZONES[0].id)
  const [finished, setFinished] = useState<Ride>()

  async function finish(rideId: string) {
    await action.run(`finish:${rideId}`, async () => {
      setFinished(await api.finishRide(user, rideId, destination))
    })
    rides.reload()
  }

  return (
    <section>
      <h2>Mi viaje</h2>
      <ErrorNotice message={action.error ?? rides.error} />
      {finished && (
        <div className="card summary" role="status">
          <div>
            <strong>Viaje terminado</strong>
            <span>Destino: {zoneName(finished.destinationZoneId ?? '')}</span>
            {finished.durationSeconds != null && (
              <span>Duración: {formatDuration(finished.durationSeconds)}</span>
            )}
            {finished.preliminaryCost && (
              <span>Coste preliminar: {formatCost(finished.preliminaryCost)}</span>
            )}
          </div>
        </div>
      )}
      {!rides.data && !rides.error && <p>Cargando…</p>}
      {rides.data?.length === 0 && <p>No tienes ningún viaje en curso.</p>}
      <ul className="cards">
        {rides.data?.map((ride) => (
          <li key={ride.id} className="card">
            <div>
              <strong>Vehículo {shortId(ride.resourceId)}</strong>
              <span>Origen: {zoneName(ride.originZoneId)}</span>
              <span>Inicio: {formatDateTime(ride.startedAt)}</span>
            </div>
            <div className="actions">
              <label>
                Zona de destino
                <select value={destination} onChange={(event) => setDestination(event.target.value)}>
                  {ZONES.map((zone) => (
                    <option key={zone.id} value={zone.id}>
                      {zone.name}
                    </option>
                  ))}
                </select>
              </label>
              <button disabled={action.busy} onClick={() => finish(ride.id)}>
                Finalizar viaje
              </button>
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
