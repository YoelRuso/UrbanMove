import { useCallback } from 'react'
import type { User } from '../api/identity'
import type { Reservation } from '../api/types'
import { api } from '../api/urbanmove'
import { ErrorNotice } from '../components/ErrorNotice'
import { zoneName } from '../data/zones'
import { formatDateTime, RESERVATION_LABEL, shortId } from '../format'
import { useAction } from '../hooks/useAction'
import { useQuery } from '../hooks/useQuery'

interface ActiveReservation extends Reservation {
  expired: boolean
}

async function activeReservations(user: User): Promise<ActiveReservation[]> {
  const [created, confirmed] = await Promise.all([
    api.reservations(user, 'CREATED'),
    api.reservations(user, 'CONFIRMED'),
  ])
  const now = Date.now()
  return [...created.items, ...confirmed.items].map((reservation) => ({
    ...reservation,
    // Sin la Lambda de expiración en marcha, una reserva vencida puede seguir en CREATED.
    expired: reservation.status === 'CREATED' && Date.parse(reservation.expiresAt) <= now,
  }))
}

export function ReservationScreen({ user, onRideStarted }: { user: User; onRideStarted: () => void }) {
  const load = useCallback(() => activeReservations(user), [user])
  const reservations = useQuery(load)
  const action = useAction()

  async function apply(name: string, change: (idempotencyKey: string) => Promise<unknown>) {
    const done = await action.run(name, change)
    reservations.reload()
    return done
  }

  async function start(reservation: Reservation) {
    const done = await apply(`start:${reservation.id}`, (key) =>
      api.startRide(user, reservation.resourceId, reservation.id, key),
    )
    if (done) onRideStarted()
  }

  return (
    <section>
      <h2>Mi reserva</h2>
      <ErrorNotice message={action.error ?? reservations.error} />
      {!reservations.data && !reservations.error && <p>Cargando…</p>}
      {reservations.data?.length === 0 && <p>No tienes ninguna reserva activa.</p>}
      <ul className="cards">
        {reservations.data?.map((reservation) => (
          <li key={reservation.id} className="card">
            <div>
              <strong>Vehículo {shortId(reservation.resourceId)}</strong>
              <span>{zoneName(reservation.zoneId)}</span>
              <span>{reservation.expired ? 'Caducada' : RESERVATION_LABEL[reservation.status]}</span>
              {reservation.status === 'CREATED' && (
                <span>Caduca: {formatDateTime(reservation.expiresAt)}</span>
              )}
            </div>
            <div className="actions">
              {reservation.status === 'CREATED' && !reservation.expired && (
                <button
                  disabled={action.busy}
                  onClick={() =>
                    apply(`confirm:${reservation.id}`, () => api.confirm(user, reservation.id))
                  }
                >
                  Confirmar
                </button>
              )}
              {!reservation.expired && (
                <button disabled={action.busy} onClick={() => start(reservation)}>
                  Iniciar viaje
                </button>
              )}
              <button
                className="secondary"
                disabled={action.busy}
                onClick={() =>
                  apply(`cancel:${reservation.id}`, () => api.cancel(user, reservation.id))
                }
              >
                Cancelar
              </button>
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
