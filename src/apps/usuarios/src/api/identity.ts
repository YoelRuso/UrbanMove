// Único sitio que sabe cómo se identifica el usuario ante los servicios: con un JWT de Identidad que
// caduca a los 15 minutos (ADR 0004). No se puede renovar sin volver a escribir la contraseña.

export interface User {
  email: string
  token: string
  /** Milisegundos desde 1970, según el reloj de este dispositivo. */
  expiresAt: number
}

// sessionStorage: la sesión aguanta una recarga y desaparece al cerrar la pestaña.
const STORAGE_KEY = 'urbanmove.user'

export function identityHeaders(user: User): Record<string, string> {
  return { Authorization: `Bearer ${user.token}` }
}

export function saveUser(user: User) {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(user))
}

export function savedUser(): User | undefined {
  try {
    const user: User | null = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null')
    if (user?.token && user.expiresAt > Date.now()) return user
  } catch {
    // Un valor que no se entiende equivale a no tener sesión.
  }
  signOut()
  return undefined
}

export function signOut() {
  sessionStorage.removeItem(STORAGE_KEY)
}
