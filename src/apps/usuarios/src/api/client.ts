import { identityHeaders, type User } from './identity'

/** Error de una llamada. `status` 0 significa que no hubo respuesta. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string | undefined

  constructor(status: number, code?: string) {
    super(`HTTP ${status} ${code ?? ''}`.trim())
    this.status = status
    this.code = code
  }
}

export interface RequestOptions {
  method?: 'GET' | 'POST'
  body?: unknown
  idempotencyKey?: string
}

export async function request<T>(user: User, path: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = {
    ...identityHeaders(user),
    'X-Correlation-Id': crypto.randomUUID(),
  }
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (options.idempotencyKey) headers['Idempotency-Key'] = options.idempotencyKey

  let response: Response
  try {
    response = await fetch(path, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    })
  } catch {
    throw new ApiError(0)
  }
  if (!response.ok) {
    // Los errores de los servicios son application/problem+json; los del proxy no traen cuerpo.
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.code)
  }
  return (await response.json()) as T
}
