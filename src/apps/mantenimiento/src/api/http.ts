import type { Problem } from './types'

const env = import.meta.env
const services = {
  identity: [env.VITE_IDENTIDAD_URL || 'http://localhost:8086', 'Identidad'],
  maintenance: [env.VITE_MANTENIMIENTO_URL || 'http://localhost:8088', 'Mantenimiento'],
  relocation: [env.VITE_RECOLOCACION_URL || 'http://localhost:8089', 'Recolocación'],
  incidents: [env.VITE_INCIDENCIAS_URL || 'http://localhost:8090', 'Incidencias'],
  acquisitions: [env.VITE_ADQUISICIONES_URL || 'http://localhost:8087', 'Adquisiciones'],
} as const

export type Service = keyof typeof services

const messages: Record<string, string> = {
  INVALID_CREDENTIALS: 'El correo o la contraseña no son correctos.',
  WEAK_PASSWORD: 'La contraseña debe tener al menos 8 caracteres y como máximo 72 bytes.',
  INVALID_STATE: 'El estado ha cambiado. Revisa los datos antes de continuar.',
  TASK_IN_PROGRESS: 'Hay una tarea en curso. Termínala antes de continuar.',
  NO_FINISHED_TASK: 'Termina al menos una tarea antes de devolver el recurso.',
  TASK_NOT_FOUND: 'No se encuentra la tarea. Actualiza la orden.',
  SAME_ZONE: 'Elige zonas de origen y destino distintas.',
  RESOURCE_BUSY: 'El recurso está reservado o en uso. Retíralo cuando quede libre.',
  RESOURCE_NOT_FOUND: 'Disponibilidad no conoce este recurso. Comprueba su identificador.',
  AVAILABILITY_UNREACHABLE: 'No se ha podido comprobar si el recurso está libre. Inténtalo de nuevo.',
  IDEMPOTENCY_KEY_CONFLICT: 'La petición ya se envió con otros datos. Actualiza la lista antes de repetirla.',
  INVALID_MOVED_RESOURCES: 'Revisa la cantidad y los identificadores de los recursos movidos.',
  INVALID_ACQUISITION: 'Revisa los datos de la compra. La fecha no puede ser futura.',
  IDENTITY_UNREACHABLE: 'Identidad no está disponible. Inténtalo de nuevo.',
  400: 'Revisa los datos e inténtalo de nuevo.',
  401: 'La sesión ha caducado o ya no es válida. Vuelve a iniciar sesión.',
  403: 'No tienes permiso para esta operación.',
  404: 'No se encuentra el registro. Actualiza la lista.',
  409: 'Otra persona ha cambiado los datos. Revísalos antes de continuar.',
  503: 'Servicio no disponible. Inténtalo de nuevo.',
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly correlationId: string

  constructor(problem: Problem & { correlationId: string }, service: Service) {
    const { status, code, correlationId } = problem
    const known = Object.hasOwn(messages, code) ? messages[code] : messages[status]
    let message = known ?? 'No se ha podido completar la operación. Inténtalo de nuevo.'
    if (code === 'ACTIVE_ORDER_EXISTS') {
      message = service === 'relocation'
        ? 'Ya hay una orden activa para ese destino y tipo de recurso.'
        : 'Este recurso ya tiene una orden de mantenimiento activa.'
    }
    if (!status) message = 'No se ha podido contactar con ' + services[service][1] + '. Inténtalo de nuevo'
    super(message)
    this.status = status
    this.code = code
    this.correlationId = correlationId
  }
}

interface Options {
  token?: string
  method?: 'GET' | 'POST'
  body?: object
  key?: string
}

export async function request<T>(service: Service, path: string, options: Options = {}): Promise<T> {
  const { token, method = 'GET', body, key } = options
  const correlationId = crypto.randomUUID()
  const headers = new Headers({ 'X-Correlation-Id': correlationId })
  if (token) headers.set('Authorization', 'Bearer ' + token)
  if (key) headers.set('Idempotency-Key', key)
  if (body) headers.set('Content-Type', 'application/json')
  const signal = AbortSignal.timeout(10_000)
  const base = services[service][0].replace(/\/+$/, '')
  try {
    const response = await fetch(base + '/api/v1/' + path, {
      method, headers, signal, body: JSON.stringify(body),
    })
    if (response.ok) return await response.json() as T

    const problem: Partial<Problem> = await response.json().catch(() => null) ?? {}
    const error = new ApiError({
      status: problem.status ?? response.status,
      code: problem.code ?? (path === 'auth/login' && response.status === 401 ? 'INVALID_CREDENTIALS' : 'UNKNOWN'),
      correlationId: problem.correlationId || response.headers.get('X-Correlation-Id') || correlationId,
    }, service)
    if (token && response.status === 401) {
      window.dispatchEvent(new CustomEvent('unauthorized', { detail: { token, error } }))
    }
    throw error
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ApiError({ status: 0, code: signal.aborted ? 'TIMEOUT' : 'NETWORK', correlationId }, service)
  }
}
