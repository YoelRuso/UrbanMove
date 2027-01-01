// Tipos de src/contracts/api/*.openapi.yaml. Si cambia un contrato, se cambian aquí.

export type ResourceType = 'BIKE' | 'SCOOTER'

export type ReservationStatus = 'CREATED' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED' | 'USED'

export type RideStatus = 'IN_PROGRESS' | 'FINISHED'

export interface Page<T> {
  items: T[]
  page: number
  size: number
  total: number
}

export interface AvailableResource {
  resourceId: string
  type: ResourceType
  zoneId: string
}

export interface Reservation {
  id: string
  userId: string
  resourceId: string
  zoneId: string
  status: ReservationStatus
  createdAt: string
  expiresAt: string
  confirmedAt?: string | null
  cancelledAt?: string | null
}

export interface Ride {
  id: string
  userId: string
  resourceId: string
  reservationId?: string | null
  status: RideStatus
  originZoneId: string
  destinationZoneId?: string | null
  startedAt: string
  finishedAt?: string | null
  durationSeconds?: number | null
  preliminaryCost?: { amount: number; currency: string } | null
}
