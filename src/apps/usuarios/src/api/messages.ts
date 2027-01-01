import { ApiError } from './client'

const BY_CODE: Record<string, string> = {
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
