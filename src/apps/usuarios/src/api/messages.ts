import { ApiError } from './client'

const BY_CODE: Record<string, string> = {
  INVALID_CREDENTIALS: 'El correo o la contraseña no son correctos.',
  EMAIL_ALREADY_REGISTERED: 'Ya hay una cuenta con ese correo. Inicia sesión.',
  INVALID_EMAIL: 'El correo no es válido.',
  WEAK_PASSWORD: 'La contraseña debe tener al menos 8 caracteres y no ser demasiado larga (72 como máximo).',
  UNAUTHENTICATED: 'Tu sesión ha caducado.',
  FORBIDDEN: 'Tu cuenta no tiene permiso para hacer esto.',
  IDENTITY_UNREACHABLE: 'No podemos comprobar tu sesión. Inténtalo de nuevo.',
  RESOURCE_UNAVAILABLE: 'Ese vehículo ya no está disponible.',
  AVAILABILITY_UNREACHABLE: 'No podemos comprobar la disponibilidad. Inténtalo de nuevo.',
  INVALID_STATE: 'La operación ya no es posible: el estado ha cambiado o la reserva ha caducado.',
  RESERVATION_NOT_ACTIVE: 'La reserva ya no está activa.',
  ZONE_NOT_ALLOWED: 'No se puede aparcar en esa zona.',
  ZONES_UNREACHABLE: 'No podemos comprobar la zona. Inténtalo de nuevo.',
}

export function errorMessage(error: unknown): string {
  if (!(error instanceof ApiError)) return 'Ha ocurrido un error inesperado.'
  if (error.code && BY_CODE[error.code]) return BY_CODE[error.code]
  if (error.status === 0 || error.status >= 500) {
    return 'El servicio no responde. Inténtalo de nuevo.'
  }
  return `No se ha podido completar la operación (${error.code ?? error.status}).`
}
