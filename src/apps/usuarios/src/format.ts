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

export const formatTime = (iso: string) =>
  new Date(iso).toLocaleTimeString('es-ES', { timeStyle: 'short' })

/** Milisegundos como cronómetro: 4:05 o 1:04:05. */
export function formatClock(milliseconds: number): string {
  const total = Math.max(0, Math.floor(milliseconds / 1000))
  const [hours, minutes, seconds] = [Math.floor(total / 3600), Math.floor(total / 60) % 60, total % 60]
  const pad = (value: number) => String(value).padStart(2, '0')
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(seconds)}` : `${minutes}:${pad(seconds)}`
}
