export interface Credentials {
  email: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  tokenType: 'Bearer'
  expiresIn: number
}

export interface Account {
  userId: string
  email: string
  roles: ('USER' | 'ADMIN' | 'MAINTENANCE' | 'SYSTEM')[]
}

export interface Problem {
  status: number
  code: string
  correlationId?: string
  type?: string
  title?: string
  detail?: string
  instance?: string
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  total: number
}

export type MaintenanceType = 'RECHARGE' | 'REPAIR' | 'INSPECTION'
export type MaintenanceStatus = 'OPEN' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
export type MaintenanceReason = 'LOW_BATTERY' | 'BREAKDOWN' | 'EXCESSIVE_USE' | 'MANUAL'
export type StartTaskRequest = { type: MaintenanceType }
export type OpenOrderRequest = StartTaskRequest & { resourceId: string }
export type AssignRequest = { assigneeId?: string }
export type FinishTaskRequest = { notes?: string }
export type ReturnRequest = { zoneId: string }

export interface MaintenanceTask extends StartTaskRequest {
  id: string
  startedAt: string
  finishedAt: string | null
  performedBy: string
  notes: string | null
}

interface Order {
  id: string
  assigneeId: string | null
  createdAt: string
  closedAt: string | null
}

export interface MaintenanceOrder extends Order, OpenOrderRequest {
  reason: MaintenanceReason
  incidentId: string | null
  status: MaintenanceStatus
  returnZoneId: string | null
  withdrawnAt: string | null
  tasks: MaintenanceTask[]
}

export type ResourceType = 'BIKE' | 'SCOOTER'
export type RelocationStatus = MaintenanceStatus | 'ASSIGNED'
export interface CreateOrderRequest {
  fromZoneId: string
  toZoneId: string
  resourceType: ResourceType
  quantity: number
}
export type CompleteRequest = { resourceIds: string[] }

export interface RelocationOrder extends Order, CreateOrderRequest {
  status: RelocationStatus
  origin: 'DEMAND' | 'MANUAL'
  movedResourceIds: string[]
  startedAt: string | null
}

export type IncidentType = 'BREAKDOWN' | 'VANDALISM' | 'BLOCKED' | 'MISSING' | 'OTHER'
export type IncidentStatus = 'REPORTED' | 'RESOLVED'
export interface ReportRequest {
  resourceId: string
  type: IncidentType
  description: string
}
export type ResolveRequest = { resolution: string }

export interface Incident extends ReportRequest {
  id: string
  status: IncidentStatus
  reportedBy: string
  reportedAt: string
  resolvedBy: string | null
  resolvedAt: string | null
  resolution: string | null
}

export interface AcquisitionRequest {
  resourceType: ResourceType
  model: string
  quantity: number
  initialZoneId: string
  purchasedAt?: string
}

export interface Acquisition extends AcquisitionRequest {
  id: string
  purchasedAt: string
  registeredBy: string
  registeredAt: string
  resourceIds: string[]
}
