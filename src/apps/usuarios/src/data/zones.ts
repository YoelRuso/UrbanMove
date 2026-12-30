// Lista fija mientras no exista el servicio de Zonas. La zona cuyo id empieza por 11111111 es la que
// src/services/viajes/dev/zonas_falsa.py trata como «sin aparcamiento».

interface Zone {
  id: string
  name: string
  /** Latitud y longitud aproximadas, solo para el mapa. */
  position?: [number, number]
}

export const ZONES: Zone[] = [
  { id: '11112222-3333-4444-5555-666677778888', name: 'Centro', position: [28.106, -15.416] },
  {
    id: '22223333-4444-4555-8666-777788889999',
    name: 'Campus de Tafira',
    position: [28.0725, -15.4525],
  },
  { id: '33334444-5555-4666-8777-888899990000', name: 'Puerto', position: [28.142, -15.429] },
  { id: '11111111-2222-4333-8444-555566667777', name: 'Zona peatonal (sin aparcamiento)' },
]

/** Las zonas que salen en el mapa: donde no se puede aparcar no hay vehículos libres. */
export const MAP_ZONES = ZONES.flatMap(({ position, ...zone }) =>
  position ? [{ ...zone, position }] : [],
)

export function zoneName(zoneId: string): string {
  return ZONES.find((zone) => zone.id === zoneId)?.name ?? `Zona ${zoneId.slice(0, 8)}`
}
