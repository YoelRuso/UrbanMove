import type { MaintenanceStatus, ResourceType } from './api/types'

export const orderStates: Record<MaintenanceStatus, string> = {
  OPEN: 'Abierta', IN_PROGRESS: 'En curso', COMPLETED: 'Completada', CANCELLED: 'Cancelada',
}

export const incidentStates = { REPORTED: 'Reportada', RESOLVED: 'Resuelta' }
export const relocationStates = {
  OPEN: 'Abierta', ASSIGNED: 'Asignada', IN_PROGRESS: 'En curso', COMPLETED: 'Completada', CANCELLED: 'Cancelada',
}

export function count(type: ResourceType, quantity: number) {
  const name = type === 'BIKE' ? 'bicicleta' : 'patinete'
  return quantity + ' ' + name + (quantity === 1 ? '' : 's')
}

export function shortId(id: string) {
  return id.slice(0, 8) + '…'
}

const format = new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium', timeStyle: 'short' })
export function date(value: string) {
  return format.format(new Date(value))
}
