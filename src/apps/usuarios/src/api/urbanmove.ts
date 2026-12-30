import { request } from './client'
import type { User } from './identity'
import type {
  AvailableResource,
  Page,
  Reservation,
  ReservationStatus,
  ResourceType,
  Ride,
  RideStatus,
} from './types'

const PAGE_SIZE = 100

function query(params: Record<string, string | undefined>, size = PAGE_SIZE): string {
  const search = new URLSearchParams({ size: String(size) })
  for (const [name, value] of Object.entries(params)) {
    if (value) search.set(name, value)
  }
  return `?${search}`
}

export const api = {
  availability: (
    user: User,
    { size, ...filter }: { zoneId?: string; type?: ResourceType; size?: number },
  ) => request<Page<AvailableResource>>(user, `/api/v1/availability${query(filter, size)}`),

  reservations: (user: User, status?: ReservationStatus) =>
    request<Page<Reservation>>(user, `/api/v1/reservations${query({ status })}`),

  reserve: (user: User, resourceId: string, idempotencyKey: string) =>
    request<Reservation>(user, '/api/v1/reservations', {
      method: 'POST',
      body: { resourceId },
      idempotencyKey,
    }),

  confirm: (user: User, reservationId: string) =>
    request<Reservation>(user, `/api/v1/reservations/${reservationId}/confirm`, { method: 'POST' }),

  cancel: (user: User, reservationId: string) =>
    request<Reservation>(user, `/api/v1/reservations/${reservationId}/cancel`, { method: 'POST' }),

  rides: (user: User, status?: RideStatus) =>
    request<Page<Ride>>(user, `/api/v1/rides${query({ status })}`),

  startRide: (user: User, resourceId: string, reservationId: string, idempotencyKey: string) =>
    request<Ride>(user, '/api/v1/rides', {
      method: 'POST',
      body: { resourceId, reservationId },
      idempotencyKey,
    }),

  finishRide: (user: User, rideId: string, destinationZoneId: string) =>
    request<Ride>(user, `/api/v1/rides/${rideId}/finish`, {
      method: 'POST',
      body: { destinationZoneId },
    }),
}
