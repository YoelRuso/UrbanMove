import { request } from './client'
import { saveUser, type User } from './identity'

// Llamadas públicas a Identidad (src/contracts/api/identidad.openapi.yaml).

export interface Credentials {
  email: string
  password: string
}

export const register = (credentials: Credentials) =>
  request<{ userId: string }>(undefined, '/api/v1/auth/register', {
    method: 'POST',
    body: credentials,
  })

export async function signIn(credentials: Credentials): Promise<User> {
  const { accessToken, expiresIn } = await request<{ accessToken: string; expiresIn: number }>(
    undefined,
    '/api/v1/auth/login',
    { method: 'POST', body: credentials },
  )
  const user = {
    email: credentials.email,
    token: accessToken,
    expiresAt: Date.now() + expiresIn * 1000,
  }
  saveUser(user)
  return user
}
