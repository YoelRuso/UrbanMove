// Zonas provisionales hasta que esté disponible el catálogo.
export const zones: Record<string, string> = {
  '11112222-3333-4444-5555-666677778888': 'Centro',
  '22223333-4444-4555-8666-777788889999': 'Universidad',
}

export function zoneName(id: string) {
  return zones[id.toLowerCase()] ?? id.slice(0, 8) + '…'
}
