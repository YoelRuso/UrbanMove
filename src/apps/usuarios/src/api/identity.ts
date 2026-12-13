// Único sitio que sabe cómo se identifica el usuario. Mientras no exista Identidad, los servicios
// arrancan con urbanmove.auth.dev-headers=true y se fían de estas cabeceras. Con Identidad, aquí se
// enviará `Authorization: Bearer <JWT>` (ADR 0004) y el resto de la app no cambia.

export interface User {
  id: string
  name: string
}

export const TEST_USERS: User[] = [
  { id: 'aaaaaaaa-0000-4000-8000-000000000001', name: 'Ana' },
  { id: 'bbbbbbbb-0000-4000-8000-000000000002', name: 'Bruno' },
]

export function identityHeaders(user: User): Record<string, string> {
  return { 'X-User-Id': user.id, 'X-Roles': 'USER' }
}
