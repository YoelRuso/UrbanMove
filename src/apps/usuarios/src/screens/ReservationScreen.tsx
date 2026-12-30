import { useCallback } from 'react'
import type { User } from '../api/identity'
import type { Reservation } from '../api/types'
import { api } from '../api/urbanmove'
import { Empty } from '../components/Empty'
import { ErrorNotice } from '../components/ErrorNotice'
import { Icon } from '../components/Icon'
import { zoneName } from '../data/zones'
import { formatClock, formatTime, RESERVATION_LABEL, shortId } from '../format'
import { useAction } from '../hooks/useAction'
import { useNow } from '../hooks/useNow'
import { useQuery } from '../hooks/useQuery'

const STEPS = ['Reservar', 'Confirmar', 'Viajar']

async function activeReservations(user: User): Promise<Reservation[]> {
  const [created, confirmed] = await Promise.all([
    api.reservations(user, 'CREATED'),
    api.reservations(user, 'CONFIRMED'),
  ])
  return [...created.items, ...confirmed.items]
}

function Steps({ current }: { current: number }) {
  return (
    <ol className="steps">
      {STEPS.map((step, index) => (
        <li
          key={step}
          className={index < current ? 'done' : undefined}
          aria-current={index === current ? 'step' : undefined}
        >
          <span>{index < current ? <Icon name="check" /> : index + 1}</span>
          {step}
        </li>
      ))}
    </ol>
  )
}

function Countdown({ reservation, now }: { reservation: Reservation; now: number }) {
  const end = Date.parse(reservation.expiresAt)
  return (
    <div className="countdown">
      <strong role="timer">{formatClock(end - now)}</strong>
      <p>
        Confirma o inicia el viaje antes de las {formatTime(reservation.expiresAt)}. Si no, el vehículo
        vuelve a quedar libre.
      </p>
      <progress
        aria-label="Tiempo que queda"
        max={end - Date.parse(reservation.createdAt)}
        value={Math.max(0, end - now)}
      />
    </div>
  )
}

interface Props {
  user: User
  onRideStarted: () => void
  onBrowse: () => void
}

export function ReservationScreen({ user, onRideStarted, onBrowse }: Props) {
  const load = useCallback(() => activeReservations(user), [user])
  const reservations = useQuery(load)
  const action = useAction()
  const now = useNow()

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
    <section className="narrow">
      <div className="title">
        <h1>Mi reserva</h1>
      </div>
      <ErrorNotice message={action.error ?? reservations.error} />
      {!reservations.data && !reservations.error && <p className="loading">Cargando…</p>}
      {reservations.data?.length === 0 && (
        <Empty icon="reservation" message="No tienes ninguna reserva activa." onBrowse={onBrowse} />
      )}
      {reservations.data?.map((reservation) => {
        const created = reservation.status === 'CREATED'
        // Sin la Lambda de expiración en marcha, una reserva vencida puede seguir en CREATED.
        const expired = created && Date.parse(reservation.expiresAt) <= now
        return (
          <article key={reservation.id} className="card">
            <div className="heading">
              <div>
                <h2>Vehículo {shortId(reservation.resourceId)}</h2>
                <p className="place">
                  <Icon name="pin" />
                  {zoneName(reservation.zoneId)}
                </p>
              </div>
              <span className={`badge ${expired ? 'EXPIRED' : reservation.status}`}>
                {expired ? 'Caducada' : RESERVATION_LABEL[reservation.status]}
              </span>
            </div>
            {!expired && <Steps current={created ? 1 : 2} />}
            {created && !expired && <Countdown reservation={reservation} now={now} />}
            {expired && <p>Se ha acabado el tiempo para confirmarla.</p>}
            <div className="actions">
              {!expired && (
                <button className="primary" disabled={action.busy} onClick={() => start(reservation)}>
                  Iniciar viaje
                </button>
              )}
              {created && !expired && (
                <button
                  disabled={action.busy}
                  onClick={() =>
                    apply(`confirm:${reservation.id}`, () => api.confirm(user, reservation.id))
                  }
                >
                  Confirmar
                </button>
              )}
              <button
                className="danger"
                disabled={action.busy}
                onClick={() =>
                  apply(`cancel:${reservation.id}`, () => api.cancel(user, reservation.id))
                }
              >
                Cancelar
              </button>
            </div>
          </article>
        )
      })}
    </section>
  )
}
