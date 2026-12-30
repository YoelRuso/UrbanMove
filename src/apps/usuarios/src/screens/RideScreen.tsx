import { useCallback, useState } from 'react'
import type { User } from '../api/identity'
import type { Ride } from '../api/types'
import { api } from '../api/urbanmove'
import { Empty } from '../components/Empty'
import { ErrorNotice } from '../components/ErrorNotice'
import { Icon } from '../components/Icon'
import { ZONES, zoneName } from '../data/zones'
import { formatClock, formatCost, formatDuration, formatTime, shortId } from '../format'
import { useAction } from '../hooks/useAction'
import { useNow } from '../hooks/useNow'
import { useQuery } from '../hooks/useQuery'

function Receipt({ ride, onBrowse }: { ride: Ride; onBrowse: () => void }) {
  return (
    <div className="card receipt" role="status">
      <h2>
        <Icon name="check" />
        Viaje terminado
      </h2>
      <dl>
        <div>
          <dt>Recorrido</dt>
          <dd>
            {zoneName(ride.originZoneId)} → {zoneName(ride.destinationZoneId ?? '')}
          </dd>
        </div>
        {ride.durationSeconds != null && (
          <div>
            <dt>Duración</dt>
            <dd>{formatDuration(ride.durationSeconds)}</dd>
          </div>
        )}
        {ride.preliminaryCost && (
          <div className="cost">
            <dt>Coste preliminar</dt>
            <dd>{formatCost(ride.preliminaryCost)}</dd>
          </div>
        )}
      </dl>
      <button onClick={onBrowse}>Buscar otro vehículo</button>
    </div>
  )
}

export function RideScreen({ user, onBrowse }: { user: User; onBrowse: () => void }) {
  const load = useCallback(async () => (await api.rides(user, 'IN_PROGRESS')).items, [user])
  const rides = useQuery(load)
  const action = useAction()
  const now = useNow()
  const [destination, setDestination] = useState(ZONES[0].id)
  const [finished, setFinished] = useState<Ride>()

  async function finish(rideId: string) {
    await action.run(`finish:${rideId}`, async () => {
      setFinished(await api.finishRide(user, rideId, destination))
    })
    rides.reload()
  }

  return (
    <section className="narrow">
      <div className="title">
        <h1>Mi viaje</h1>
      </div>
      <ErrorNotice message={action.error ?? rides.error} />
      {finished && <Receipt ride={finished} onBrowse={onBrowse} />}
      {!rides.data && !rides.error && <p className="loading">Cargando…</p>}
      {rides.data?.length === 0 && !finished && (
        <Empty icon="ride" message="No tienes ningún viaje en curso." onBrowse={onBrowse} />
      )}
      {rides.data
        // La lista tarda un momento en saber que el viaje ha terminado.
        ?.filter((ride) => ride.id !== finished?.id)
        .map((ride) => (
          <article key={ride.id} className="card ride">
            <div className="clock">
              <h2>Vehículo {shortId(ride.resourceId)}</h2>
              <strong role="timer">{formatClock(now - Date.parse(ride.startedAt))}</strong>
              <p className="place">
                <Icon name="pin" />
                Desde {zoneName(ride.originZoneId)}, a las {formatTime(ride.startedAt)}
              </p>
            </div>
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
            <button className="primary" disabled={action.busy} onClick={() => finish(ride.id)}>
              Finalizar viaje
            </button>
          </article>
        ))}
    </section>
  )
}
