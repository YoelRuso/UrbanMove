import { expect, it, vi } from 'vitest'
import { request } from '../api/http'

it('sends a fresh correlation ID, the token, JSON and the creation key', async () => {
  const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () => Response.json({}))
  vi.stubGlobal('fetch', fetchMock)
  await request('maintenance', 'maintenance-orders', { method: 'POST', token: 'token', key: 'key', body: {} })
  await request('maintenance', 'maintenance-orders')
  const [first, second] = fetchMock.mock.calls.map(([, options]) => new Headers(options?.headers))
  expect(first.get('Authorization')).toBe('Bearer token')
  expect(first.get('Content-Type')).toBe('application/json')
  expect(first.get('Idempotency-Key')).toBe('key')
  expect(first.get('X-Correlation-Id')).toHaveLength(36)
  expect(first.get('X-Correlation-Id')).not.toBe(second.get('X-Correlation-Id'))
  expect(second.has('Idempotency-Key')).toBe(false)
})

it('preserves problem details and translates the error', async () => {
  const problem = { status: 409, code: 'TASK_IN_PROGRESS', correlationId: crypto.randomUUID() }
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json(problem, {
    status: 409, headers: { 'Content-Type': 'application/problem+json' },
  })))
  await expect(request('maintenance', 'maintenance-orders')).rejects.toMatchObject({
    ...problem, message: expect.stringContaining('tarea en curso'),
  })
})

it('aborts after ten seconds and identifies the unreachable service', async () => {
  vi.useFakeTimers()
  vi.spyOn(AbortSignal, 'timeout').mockImplementation(ms => {
    const controller = new AbortController()
    setTimeout(() => controller.abort(), ms)
    return controller.signal
  })
  vi.stubGlobal('fetch', vi.fn<typeof fetch>((_, init) => new Promise((_, reject) => {
    init?.signal?.addEventListener('abort', () => reject(new Error('timeout')))
  })))
  const result = expect(request('incidents', 'incidents')).rejects.toMatchObject({
    code: 'TIMEOUT', message: 'No se ha podido contactar con Incidencias. Inténtalo de nuevo',
    correlationId: expect.any(String),
  })
  await vi.advanceTimersByTimeAsync(10_000)
  await result
}, 2000)
