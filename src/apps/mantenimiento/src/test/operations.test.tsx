import { expect, it, vi } from 'vitest'
import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import App from '../App'
import { Operations } from '../Operations'
import { Maintenance, MaintenanceActions } from '../Maintenance'
import type { MaintenanceOrder, MaintenanceTask } from '../api/types'
import { movedResources } from '../forms'

const id = 'a1112222-3333-4444-8555-666677778888'
const order: MaintenanceOrder = {
  id, status: 'OPEN', resourceId: id, assigneeId: null, type: 'REPAIR', reason: 'MANUAL', incidentId: null,
  createdAt: '2026-10-10T12:00:00Z', withdrawnAt: null, closedAt: null, tasks: [], returnZoneId: null,
}
const task: MaintenanceTask = {
  id, type: 'REPAIR', startedAt: order.createdAt, finishedAt: null, notes: null, performedBy: id,
}

async function signIn(role: string) {
  const mock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ accessToken: 'token', tokenType: 'Bearer', expiresIn: 900 }))
    .mockResolvedValueOnce(Response.json({ roles: [role], userId: id, email: 'user@example.org' }))
  vi.stubGlobal('fetch', mock)
  const user = userEvent.setup()
  render(<App />)
  await user.type(screen.getByLabelText('Correo electrónico'), 'user@example.org')
  await user.type(screen.getByLabelText('Contraseña'), 'password')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))
  return mock
}

it('checks the account after login and refuses USER access', async () => {
  const mock = await signIn('USER')
  expect(await screen.findByRole('alert')).toHaveTextContent('Acceso restringido')
  expect(mock.mock.calls.map(([url]) => String(url).split('/').pop())).toEqual(['login', 'me'])
  expect(new Headers(mock.mock.calls[1][1]?.headers).get('Authorization')).toBe('Bearer token')
  expect(sessionStorage.length).toBe(0)
})

it('returns to login with a correlation ID on an authenticated 401', async () => {
  const mock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ userId: id, email: 'user@example.org', roles: ['ADMIN'] }))
    .mockResolvedValueOnce(Response.json({ status: 401, code: 'UNAUTHORIZED', correlationId: id }, { status: 401 }))
  vi.stubGlobal('fetch', mock)
  sessionStorage.setItem('urbanmove.operations', JSON.stringify({ token: 'stored', expiresAt: Date.now() + 60000 }))
  render(<App />)
  const alert = await screen.findByRole('alert')
  expect(alert).toHaveTextContent('sesión ha caducado')
  expect(alert).toHaveTextContent(id)
  expect(sessionStorage.length).toBe(0)
  expect(screen.getByRole('button', { name: 'Entrar' })).toBeEnabled()
})

it('offers only valid maintenance transitions', () => {
  const view = (value: MaintenanceOrder) => <MaintenanceActions order={value} open={vi.fn()} />
  const { rerender } = render(view(order))
  const actions = () => screen.queryAllByRole('button').map(button => button.textContent)
  expect(actions()).toEqual(['Retirar', 'Asignármela', 'Cancelar orden'])
  const withdrawn: MaintenanceOrder = { ...order, status: 'IN_PROGRESS' }
  rerender(view(withdrawn))
  expect(actions()).toEqual(['Empezar tarea', 'Asignármela'])
  const done = { ...task, finishedAt: task.startedAt }
  rerender(view({ ...withdrawn, tasks: [done, task] }))
  expect(actions()).toEqual(['Terminar tarea', 'Asignármela'])
  rerender(view({ ...withdrawn, tasks: [done] }))
  expect(actions()).toEqual(['Devolver al servicio', 'Empezar tarea', 'Asignármela'])
  for (const status of ['CANCELLED', 'COMPLETED'] as const) {
    rerender(view({ ...order, status }))
    expect(actions()).toEqual([])
  }
})

it('reuses the creation key across retries and refreshes, rotating it after edits and success', async () => {
  const keys: (string | null)[] = []
  const mock = vi.fn<typeof fetch>(async (url, init) => {
    if (String(url).endsWith('/' + id)) return Response.json(order)
    if (init?.method !== 'POST') return Response.json({ items: [], total: 0, page: 0, size: 20 })
    keys.push(new Headers(init.headers).get('Idempotency-Key'))
    if (keys.length <= 2) throw new TypeError('network')
    return Response.json(order, { status: 201 })
  })
  vi.stubGlobal('fetch', mock)
  const user = userEvent.setup()
  render(<Maintenance token="token" userId={id} />)
  const open = async () => {
    await user.click(screen.getByText('Nueva orden'))
    await user.type(screen.getByLabelText('Identificador del recurso'), id)
  }
  const submit = () => user.click(within(screen.getByRole('dialog')).getByText('Abrir orden'))
  await open()
  await submit()
  expect(await screen.findByRole('alert')).toHaveTextContent('Mantenimiento')
  fireEvent(document, new Event('visibilitychange'))
  await user.type(screen.getByLabelText('Identificador del recurso'), ' ')
  await submit()
  await user.selectOptions(screen.getByLabelText('Tipo de tarea'), 'INSPECTION')
  await submit()
  await screen.findByText('Orden de mantenimiento abierta.')
  await open()
  await user.selectOptions(screen.getByLabelText('Tipo de tarea'), 'INSPECTION')
  await submit()
  expect(keys).toHaveLength(4)
  expect(keys[0]).toBeTruthy()
  expect(keys[1]).toBe(keys[0])
  expect(keys[2]).not.toBe(keys[1])
  expect(keys[3]).not.toBe(keys[2])
})

it('refreshes the selected order on conflict and shows its new actions', async () => {
  const mock = vi.fn<typeof fetch>(async (url, init) => {
    if (init?.method === 'POST') return Response.json({
      status: 409, code: 'INVALID_STATE', correlationId: id,
    }, { status: 409 })
    if (String(url).endsWith('/' + id)) return Response.json({ ...order, status: 'IN_PROGRESS' })
    return Response.json({ items: [order], total: 1, page: 0, size: 20 })
  })
  vi.stubGlobal('fetch', mock)
  const user = userEvent.setup()
  render(<Maintenance token="token" userId={id} />)
  await user.click(await screen.findByRole('button', { name: 'Retirar' }))
  await user.click(within(screen.getByRole('dialog')).getByText('Retirar'))
  expect(await screen.findByRole('alert')).toHaveTextContent(id)
  expect(await screen.findByText('Empezar tarea')).toBeVisible()
  expect(screen.queryByText('Retirar')).toBeNull()
})

it('validates moved resources, counting distinct UUIDs regardless of case', () => {
  const other = crypto.randomUUID()
  expect(() => movedResources('  ', 1)).toThrow('entre 1')
  expect(() => movedResources(id + '\n' + other, 1)).toThrow('entre 1')
  expect(() => movedResources(id + '\n' + id.toUpperCase(), 2)).toThrow('repetidos')
  expect(() => movedResources('abc', 1)).toThrow('UUID')
  expect(movedResources(' ' + id + '\r\n' + other + '\n', 2)).toEqual([id, other])
})

it('keeps incidents available during a maintenance outage and carries the resource into a new order', async () => {
  const account = { userId: id, email: 'user@example.org', roles: ['MAINTENANCE' as const] }
  const incident = {
    id: crypto.randomUUID(), resourceId: id, type: 'BREAKDOWN', description: 'Freno averiado',
    status: 'REPORTED', reportedBy: id, reportedAt: order.createdAt, resolvedBy: null,
    resolvedAt: null, resolution: null,
  }
  vi.stubGlobal('fetch', vi.fn<typeof fetch>(async url => {
    if (String(url).includes('/incidents?')) {
      return Response.json({ items: [incident], total: 1, page: 0, size: 20 })
    }
    throw new TypeError('network')
  }))
  const user = userEvent.setup()
  render(<Operations token="token" account={account} logout={vi.fn()} />)
  expect(await screen.findByRole('alert')).toHaveTextContent('contactar con Mantenimiento')
  await user.click(screen.getByRole('link', { name: 'Incidencias' }))
  await user.click(await screen.findByRole('button', { name: 'Abrir orden' }))
  expect(await screen.findByLabelText('Identificador del recurso')).toHaveValue(id)
  expect(location.hash).toBe('#mantenimiento')
})
