import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { ZONES } from '../data/zones'

const ANA = 'aaaaaaaa-0000-4000-8000-000000000001'
const EMAIL = 'ana@example.com'
const PASSWORD = 'una-de-prueba'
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

const token = (accessToken = 'token-1', expiresIn = 900) => () =>
  json({ accessToken, tokenType: 'Bearer', expiresIn })

/**
 * Sustituye a fetch. Las claves son «MÉTODO ruta» sin parámetros; el resto devuelve una página vacía.
 * Iniciar sesión funciona, salvo que se diga otra cosa.
 */
function fakeServices(routes: Record<string, (url: string) => Response>) {
  const all: typeof routes = { 'POST /api/v1/auth/login': token(), ...routes }
  const fetchMock = vi.fn(async (url: string, init: RequestInit) => {
    const handler = all[`${init.method} ${url.split('?')[0]}`]
    return handler ? handler(url) : json(page([]))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const calls = (fetchMock: ReturnType<typeof fakeServices>, path: string) =>
  fetchMock.mock.calls.filter(([url]) => url.startsWith(path))

/** Los POST a los servicios, sin contar los de Identidad. */
const posts = (fetchMock: ReturnType<typeof fakeServices>) =>
  fetchMock.mock.calls.filter(
    ([url, init]) => init.method === 'POST' && !url.startsWith('/api/v1/auth/'),
  )

const header = (init: RequestInit, name: string) => (init.headers as Record<string, string>)[name]

/** Solo la consulta de reservas en CREATED devuelve la reserva dada. */
const createdOnly = (item: unknown) => (url: string) =>
  json(page(url.includes('status=CREATED') ? [item] : []))

async function enterAsAna() {
  const user = userEvent.setup()
  render(<App />)
  await user.type(screen.getByLabelText('Correo electrónico'), EMAIL)
  await user.type(screen.getByLabelText('Contraseña'), PASSWORD)
  await user.click(screen.getByRole('button', { name: 'Entrar' }))
  await screen.findByRole('button', { name: 'Cerrar sesión' })
  return user
}

const available = () =>
  json(page([{ resourceId: RESOURCE, type: 'SCOOTER', zoneId: ZONES[0].id }]))

describe('user app', () => {
  it('reserves a resource with the token and moves to the reservation', async () => {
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
    expect(header(init, 'Authorization')).toBe('Bearer token-1')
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

  it('asks only for the chosen type of vehicle', async () => {
    const fetchMock = fakeServices({ 'GET /api/v1/availability': available })
    const user = await enterAsAna()

    await user.click(await screen.findByRole('radio', { name: 'Patinetes' }))

    expect(await screen.findByRole('heading', { name: 'Patinete' })).toBeDefined()
    expect(calls(fetchMock, '/api/v1/availability').at(-1)![0]).toContain('type=SCOOTER')
  })

  it('shows the free vehicles of each zone on the map and filters by the chosen one', async () => {
    const fetchMock = fakeServices({
      'GET /api/v1/availability': (url) => {
        const query = new URLSearchParams(url.split('?')[1])
        const bikesInPort = query.get('zoneId') === ZONES[2].id && query.get('type') === 'BIKE'
        return json({ ...page([]), total: bikesInPort ? 120 : 0 })
      },
    })
    const user = await enterAsAna()
    expect(screen.queryByRole('region', { name: 'Mapa de zonas' })).toBeNull()

    await user.click(screen.getByRole('button', { name: 'Ver mapa' }))
    const port = await screen.findByRole('button', { name: /Puerto\s*120\s*bicicletas\s*0\s*patinetes/ })
    await user.click(port)

    expect(port.getAttribute('aria-pressed')).toBe('true')
    expect((screen.getByLabelText('Zona') as HTMLSelectElement).value).toBe(ZONES[2].id)
    await vi.waitFor(() =>
      expect(calls(fetchMock, '/api/v1/availability').at(-1)![0]).toBe(
        `/api/v1/availability?size=100&zoneId=${ZONES[2].id}`,
      ),
    )
  })

  it('shows the time left to confirm and the time since the ride started', async () => {
    const minutesAgo = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString()
    fakeServices({
      'GET /api/v1/reservations': createdOnly({ ...reservation, expiresAt: minutesAgo(-10) }),
      'GET /api/v1/rides': () => json(page([{ ...ride, startedAt: minutesAgo(65.5) }])),
    })
    const user = await enterAsAna()

    await user.click(screen.getByRole('button', { name: 'Mi reserva' }))
    expect((await screen.findByRole('timer')).textContent).toMatch(/^(10:00|9:5\d)$/)
    await user.click(screen.getByRole('button', { name: 'Mi viaje' }))
    expect((await screen.findByRole('timer')).textContent).toMatch(/^1:05:\d\d$/)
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

describe('session', () => {
  it('signs in without sending any previous identity', async () => {
    const fetchMock = fakeServices({})
    await enterAsAna()

    const [, init] = calls(fetchMock, '/api/v1/auth/login')[0]
    expect(init.body).toBe(JSON.stringify({ email: EMAIL, password: PASSWORD }))
    expect(header(init, 'Authorization')).toBeUndefined()
    expect(screen.getByText(EMAIL)).toBeDefined()
  })

  it('creates an account and signs in with it', async () => {
    const fetchMock = fakeServices({ 'POST /api/v1/auth/register': () => json({ userId: ANA }, 201) })
    const user = userEvent.setup()
    render(<App />)

    await user.click(screen.getByRole('button', { name: 'Crear una cuenta' }))
    await user.type(screen.getByLabelText('Correo electrónico'), EMAIL)
    await user.type(screen.getByLabelText('Contraseña'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Crear cuenta' }))

    expect(await screen.findByRole('heading', { name: 'Vehículos disponibles' })).toBeDefined()
    expect(calls(fetchMock, '/api/v1/auth/').map(([url]) => url)).toEqual([
      '/api/v1/auth/register',
      '/api/v1/auth/login',
    ])
  })

  it.each([
    ['Entrar', 'login', 'INVALID_CREDENTIALS', 401, 'no son correctos'],
    ['Crear cuenta', 'register', 'EMAIL_ALREADY_REGISTERED', 409, 'Ya hay una cuenta'],
  ])('explains why «%s» fails', async (button, path, code, status, text) => {
    fakeServices({ [`POST /api/v1/auth/${path}`]: () => json({ code }, status) })
    const user = userEvent.setup()
    render(<App />)
    if (path === 'register') await user.click(screen.getByRole('button', { name: 'Crear una cuenta' }))
    await user.type(screen.getByLabelText('Correo electrónico'), EMAIL)
    await user.type(screen.getByLabelText('Contraseña'), PASSWORD)
    await user.click(screen.getByRole('button', { name: button }))

    expect((await screen.findByRole('alert')).textContent).toContain(text)
    expect(screen.queryByRole('button', { name: 'Cerrar sesión' })).toBeNull()
  })

  it('returns to the ride after the token is rejected in the middle of it', async () => {
    let valid = true
    const logins = [token('token-1'), token('token-2')]
    const fetchMock = fakeServices({
      'POST /api/v1/auth/login': () => logins.shift()!(),
      'GET /api/v1/rides': () => (valid ? json(page([ride])) : json({ code: 'UNAUTHENTICATED' }, 401)),
      [`POST /api/v1/rides/${ride.id}/finish`]: () => {
        if (!valid) return json({ code: 'UNAUTHENTICATED' }, 401)
        return json({ ...ride, status: 'FINISHED', destinationZoneId: ZONES[0].id })
      },
    })
    const user = await enterAsAna()
    await user.click(screen.getByRole('button', { name: 'Mi viaje' }))
    const finish = await screen.findByRole('button', { name: 'Finalizar viaje' })
    valid = false
    await user.click(finish)

    expect((await screen.findByRole('status')).textContent).toContain('Tu sesión ha caducado')
    expect(sessionStorage).toHaveLength(0)
    valid = true
    // El correo ya está puesto: solo hace falta la contraseña.
    await user.type(screen.getByLabelText('Contraseña'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Entrar' }))
    await user.click(await screen.findByRole('button', { name: 'Finalizar viaje' }))

    expect((await screen.findByRole('status')).textContent).toContain('Viaje terminado')
    expect(header(posts(fetchMock).at(-1)![1], 'Authorization')).toBe('Bearer token-2')
  })

  it('asks to sign in again when the token expires, without waiting for a request', async () => {
    fakeServices({ 'POST /api/v1/auth/login': token('token-1', 0.2) })
    await enterAsAna()

    expect((await screen.findByRole('status')).textContent).toContain('Tu sesión ha caducado')
  })

  it('survives a reload and ends when signing out', async () => {
    fakeServices({})
    const user = await enterAsAna()
    cleanup()
    render(<App />)

    await user.click(screen.getByRole('button', { name: 'Cerrar sesión' }))
    expect(screen.getByRole('heading', { name: 'Iniciar sesión' })).toBeDefined()
    expect(screen.queryByRole('status')).toBeNull()
    cleanup()
    render(<App />)
    expect(screen.getByRole('heading', { name: 'Iniciar sesión' })).toBeDefined()
  })
})
