import type { ReservationStatus, ResourceType } from './api/types'

export const RESOURCE_LABEL: Record<ResourceType, string> = {
  BIKE: 'Bicicleta',
  SCOOTER: 'Patinete',
}

export const RESERVATION_LABEL: Record<ReservationStatus, string> = {
  CREATED: 'Pendiente de confirmar',
  CONFIRMED: 'Confirmada',
  CANCELLED: 'Cancelada',
  EXPIRED: 'Caducada',
  USED: 'Usada',
}

/** Los identificadores son UUID: para el usuario bastan los primeros caracteres. */
export const shortId = (id: string) => id.slice(0, 8)

export const formatDateTime = (iso: string) =>
  new Date(iso).toLocaleString('es-ES', { dateStyle: 'short', timeStyle: 'short' })

export function formatCost(cost: { amount: number; currency: string }): string {
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency: cost.currency }).format(
    cost.amount,
  )
}

export function formatDuration(seconds: number): string {
  const minutes = Math.floor(seconds / 60)
  return minutes > 0 ? `${minutes} min ${seconds % 60} s` : `${seconds} s`
}
