import { useCallback } from 'react'
import type { User } from '../api/identity'
import { api } from '../api/urbanmove'
import { ErrorNotice } from '../components/ErrorNotice'
import { Icon } from '../components/Icon'
import { zoneName } from '../data/zones'
import { formatCost, formatDateTime, formatDuration, RESERVATION_LABEL, shortId } from '../format'
import { useQuery } from '../hooks/useQuery'

const newestFirst = (a: string, b: string) => Date.parse(b) - Date.parse(a)

// PENDIENTE: el historial personal (§3.1) lo debe dar el servicio Historial. Hasta que exista, se
// listan las reservas y los viajes de sus servicios.
export function ActivityScreen({ user }: { user: User }) {
  const load = useCallback(async () => {
    const [reservations, rides] = await Promise.all([api.reservations(user), api.rides(user)])
    return {
      reservations: [...reservations.items].sort((a, b) => newestFirst(a.createdAt, b.createdAt)),
      rides: [...rides.items].sort((a, b) => newestFirst(a.startedAt, b.startedAt)),
    }
  }, [user])
  const activity = useQuery(load, 5000)

  return (
    <section>
      <div className="title">
        <h1>Mi actividad</h1>
      </div>
      <ErrorNotice message={activity.error} />
      {!activity.data && !activity.error && <p className="loading">Cargando…</p>}
      {activity.data && (
        <div className="columns">
          <section className="card">
            <h2>Viajes</h2>
            {activity.data.rides.length === 0 && <p>Todavía no has hecho ningún viaje.</p>}
            <ul className="rows">
              {activity.data.rides.map((ride) => (
                <li key={ride.id}>
                  <span className="symbol">
                    <Icon name="ride" />
                  </span>
                  <div>
                    <strong>
                      {zoneName(ride.originZoneId)} →{' '}
                      {ride.destinationZoneId ? zoneName(ride.destinationZoneId) : 'en curso'}
                    </strong>
                    <small>
                      {formatDateTime(ride.startedAt)}
                      {ride.durationSeconds != null && ` · ${formatDuration(ride.durationSeconds)}`} ·{' '}
                      <code>{shortId(ride.resourceId)}</code>
                    </small>
                  </div>
                  {ride.preliminaryCost && <b>{formatCost(ride.preliminaryCost)}</b>}
                </li>
              ))}
            </ul>
          </section>
          <section className="card">
            <h2>Reservas</h2>
            {activity.data.reservations.length === 0 && <p>Todavía no has hecho ninguna reserva.</p>}
            <ul className="rows">
              {activity.data.reservations.map((reservation) => (
                <li key={reservation.id}>
                  <span className="symbol">
                    <Icon name="reservation" />
                  </span>
                  <div>
                    <strong>{zoneName(reservation.zoneId)}</strong>
                    <small>
                      {formatDateTime(reservation.createdAt)} ·{' '}
                      <code>{shortId(reservation.resourceId)}</code>
                    </small>
                  </div>
                  <span className={`badge ${reservation.status}`}>
                    {RESERVATION_LABEL[reservation.status]}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        </div>
      )}
    </section>
  )
}
