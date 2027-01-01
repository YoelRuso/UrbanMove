import { useCallback } from 'react'
import type { User } from '../api/identity'
import { api } from '../api/urbanmove'
import { ErrorNotice } from '../components/ErrorNotice'
import { zoneName } from '../data/zones'
import { formatCost, formatDateTime, RESERVATION_LABEL, shortId } from '../format'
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
      <h2>Mi actividad</h2>
      <ErrorNotice message={activity.error} />
      {!activity.data && !activity.error && <p>Cargando…</p>}
      {activity.data && (
        <>
          <h3>Viajes</h3>
          {activity.data.rides.length === 0 && <p>Todavía no has hecho ningún viaje.</p>}
          <ul className="cards">
            {activity.data.rides.map((ride) => (
              <li key={ride.id} className="card">
                <div>
                  <strong>
                    {formatDateTime(ride.startedAt)} · vehículo {shortId(ride.resourceId)}
                  </strong>
                  <span>
                    {zoneName(ride.originZoneId)} →{' '}
                    {ride.destinationZoneId ? zoneName(ride.destinationZoneId) : 'en curso'}
                  </span>
                  {ride.preliminaryCost && <span>{formatCost(ride.preliminaryCost)}</span>}
                </div>
              </li>
            ))}
          </ul>
          <h3>Reservas</h3>
          {activity.data.reservations.length === 0 && <p>Todavía no has hecho ninguna reserva.</p>}
          <ul className="cards">
            {activity.data.reservations.map((reservation) => (
              <li key={reservation.id} className="card">
                <div>
                  <strong>
                    {formatDateTime(reservation.createdAt)} · vehículo{' '}
                    {shortId(reservation.resourceId)}
                  </strong>
                  <span>{RESERVATION_LABEL[reservation.status]}</span>
                </div>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  )
}
