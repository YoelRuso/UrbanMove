import type { ReactNode } from 'react'
import type { AcquisitionRequest, AssignRequest, CompleteRequest, CreateOrderRequest,
  FinishTaskRequest, OpenOrderRequest, ReportRequest, ResolveRequest, ReturnRequest, StartTaskRequest,
} from './api/types'

export type CreateBody = OpenOrderRequest | ReportRequest | CreateOrderRequest | AcquisitionRequest
type ActionBody = AssignRequest | StartTaskRequest | FinishTaskRequest | ReturnRequest | ResolveRequest | CompleteRequest

export interface Operation {
  title: string
  submit: string
  success: string
  fields?: ReactNode
  path?: string
  body?: (data: FormData) => CreateBody | ActionBody
}

export type Open = (operation: Operation) => void

export const assign: Operation = {
  title: 'Asignarme la orden', submit: 'Asignármela', success: 'Orden asignada a tu cuenta.',
  path: 'assign', body: () => ({}),
  fields: 'Pasarás a ser responsable de esta orden.',
}

export const cancel: Operation = {
  title: 'Cancelar orden', submit: 'Cancelar orden', success: 'Orden cancelada.',
  path: 'cancel', fields: 'La orden se cerrará y no podrás volver a abrirla.',
}

export function field(data: FormData, name: string) {
  const value = String(data.get(name) ?? '').trim()
  if (!value) throw new Error('Completa los campos obligatorios sin dejar solo espacios.')
  return value
}

export const uuid = /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i

export function resourceId(data: FormData) {
  const id = field(data, 'resourceId')
  if (!uuid.test(id)) throw new Error('Introduce un UUID válido para el recurso.')
  return id
}

export function movedResources(input: string, quantity: number) {
  const ids = input.split('\n').map(line => line.trim().toLowerCase()).filter(Boolean)
  if (!ids.length || ids.length > quantity) throw new Error('Indica entre 1 y ' + quantity + ' recursos.')
  if (!ids.every(id => uuid.test(id))) throw new Error('Escribe un UUID válido por línea.')
  if (new Set(ids).size !== ids.length) throw new Error('Hay identificadores repetidos. Elimina los duplicados.')
  return ids
}
