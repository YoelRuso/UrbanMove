// Lista fija mientras no exista el servicio de Zonas. La zona cuyo id empieza por 11111111 es la que
// src/services/viajes/dev/zonas_falsa.py trata como «sin aparcamiento».

export const ZONES = [
  { id: '11112222-3333-4444-5555-666677778888', name: 'Centro' },
  { id: '22223333-4444-4555-8666-777788889999', name: 'Campus de Tafira' },
  { id: '33334444-5555-4666-8777-888899990000', name: 'Puerto' },
  { id: '11111111-2222-4333-8444-555566667777', name: 'Zona peatonal (sin aparcamiento)' },
]

export function zoneName(zoneId: string): string {
  return ZONES.find((zone) => zone.id === zoneId)?.name ?? `Zona ${zoneId.slice(0, 8)}`
}
