import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { ZONES } from '../data/zones'

const ANA = 'aaaaaaaa-0000-4000-8000-000000000001'
const RESOURCE = 'f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f'

const page = (items: unknown[]) => ({ items, page: 0, size: 100, total: items.length })

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status })

const reservation = {
  id: '99999999-0000-4000-8000-000000000001',
  userId: ANA,
  resourceId: RESOURCE,
  zoneId: ZONES[0].id,
  status: 'CREATED',
  createdAt: new Date().toISOString(),
  expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
}

const ride = {
  id: '88888888-0000-4000-8000-000000000001',
  userId: ANA,
  resourceId: RESOURCE,
  status: 'IN_PROGRESS',
  originZoneId: ZONES[0].id,
  startedAt: new Date().toISOString(),
}

/** Sustituye a fetch. Las claves son «MÉTODO ruta» sin parámetros; el resto devuelve una página vacía. */
function fakeServices(routes: Record<string, (url: string) => Response>) {
  const fetchMock = vi.fn(async (url: string, init: RequestInit) => {
    const handler = routes[`${init.method} ${url.split('?')[0]}`]
    return handler ? handler(url) : json(page([]))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const posts = (fetchMock: ReturnType<typeof fakeServices>) =>
  fetchMock.mock.calls.filter(([, init]) => init.method === 'POST')

const header = (init: RequestInit, name: string) => (init.headers as Record<string, string>)[name]

/** Solo la consulta de reservas en CREATED devuelve la reserva dada. */
const createdOnly = (item: unknown) => (url: string) =>
  json(page(url.includes('status=CREATED') ? [item] : []))

async function enterAsAna() {
  const user = userEvent.setup()
  render(<App />)
  await user.click(screen.getByRole('button', { name: 'Entrar como Ana' }))
  return user
}

const available = () =>
  json(page([{ resourceId: RESOURCE, type: 'SCOOTER', zoneId: ZONES[0].id }]))

describe('user app', () => {
  it('reserves a resource with the identity headers and moves to the reservation', async () => {
    const fetchMock = fakeServices({
      'GET /api/v1/availability': available,
      'POST /api/v1/reservations': () => json(reservation, 201),
    })
    const user = await enterAsAna()

    await user.click(await screen.findByRole('button', { name: 'Reservar' }))

    expect(await screen.findByRole('heading', { name: 'Mi reserva' })).toBeDefined()
    const [url, init] = posts(fetchMock)[0]
    expect(url).toBe('/api/v1/reservations')
    expect(init.body).toBe(JSON.stringify({ resourceId: RESOURCE }))
    expect(header(init, 'X-User-Id')).toBe(ANA)
    expect(header(init, 'X-Roles')).toBe('USER')
    expect(header(init, 'Idempotency-Key')).toBeTruthy()
  })

  it('reuses the idempotency key when it cannot know if the reservation was created', async () => {
    const fetchMock = fakeServices({
      'GET /api/v1/availability': available,
      'POST /api/v1/reservations': () => json({ code: 'AVAILABILITY_UNREACHABLE' }, 503),
    })
    const user = await enterAsAna()

    const button = await screen.findByRole('button', { name: 'Reservar' })
    await user.click(button)
    expect((await screen.findByRole('alert')).textContent).toContain('disponibilidad')
    await user.click(button)

    const keys = posts(fetchMock).map(([, init]) => header(init, 'Idempotency-Key'))
    expect(keys).toHaveLength(2)
    expect(keys[1]).toBe(keys[0])
  })

  it('uses a new idempotency key after a rejected reservation', async () => {
    const fetchMock = fakeServices({
      'GET /api/v1/availability': available,
      'POST /api/v1/reservations': () => json({ code: 'RESOURCE_UNAVAILABLE' }, 409),
    })
    const user = await enterAsAna()

    const button = await screen.findByRole('button', { name: 'Reservar' })
    await user.click(button)
    await screen.findByRole('alert')
    await user.click(button)

    const keys = posts(fetchMock).map(([, init]) => header(init, 'Idempotency-Key'))
    expect(keys).toHaveLength(2)
    expect(keys[1]).not.toBe(keys[0])
  })

  it('starts a ride from the active reservation', async () => {
    const fetchMock = fakeServices({
      'GET /api/v1/reservations': createdOnly(reservation),
      'POST /api/v1/rides': () => json(ride, 201),
    })
    const user = await enterAsAna()
    await user.click(screen.getByRole('button', { name: 'Mi reserva' }))

    await user.click(await screen.findByRole('button', { name: 'Iniciar viaje' }))

    expect(await screen.findByRole('heading', { name: 'Mi viaje' })).toBeDefined()
    expect(posts(fetchMock)[0][1].body).toBe(
      JSON.stringify({ resourceId: RESOURCE, reservationId: reservation.id }),
    )
  })

  it('only offers to cancel an expired reservation', async () => {
    const expired = { ...reservation, expiresAt: new Date(Date.now() - 1000).toISOString() }
    fakeServices({ 'GET /api/v1/reservations': createdOnly(expired) })
    const user = await enterAsAna()
    await user.click(screen.getByRole('button', { name: 'Mi reserva' }))

    expect(await screen.findByText('Caducada')).toBeDefined()
    expect(screen.queryByRole('button', { name: 'Iniciar viaje' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Confirmar' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDefined()
  })

  it('finishes a ride and shows duration and cost', async () => {
    const fetchMock = fakeServices({
      'GET /api/v1/rides': () => json(page([ride])),
      [`POST /api/v1/rides/${ride.id}/finish`]: () =>
        json({
          ...ride,
          status: 'FINISHED',
          destinationZoneId: ZONES[1].id,
          durationSeconds: 125,
          preliminaryCost: { amount: 0.6, currency: 'EUR' },
        }),
    })
    const user = await enterAsAna()
    await user.click(screen.getByRole('button', { name: 'Mi viaje' }))
    await user.selectOptions(await screen.findByLabelText('Zona de destino'), ZONES[1].id)

    await user.click(screen.getByRole('button', { name: 'Finalizar viaje' }))

    const summary = await screen.findByRole('status')
    expect(summary.textContent).toContain('2 min 5 s')
    expect(summary.textContent).toContain('0,60')
    expect(posts(fetchMock)[0][1].body).toBe(JSON.stringify({ destinationZoneId: ZONES[1].id }))
  })
})
