import type { Map as LeafletMap } from 'leaflet'
import { useCallback, useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import type { User } from '../api/identity'
import type { ResourceType } from '../api/types'
import { api } from '../api/urbanmove'
import { MAP_ZONES } from '../data/zones'
import { useQuery } from '../hooks/useQuery'
import { ErrorNotice } from './ErrorNotice'
import { Icon } from './Icon'

const NAMES: Record<ResourceType, [string, string]> = {
  BIKE: ['bicicleta', 'bicicletas'],
  SCOOTER: ['patinete', 'patinetes'],
}

const REFRESH_MS = 10_000

interface Props {
  user: User
  type: ResourceType | ''
  zoneId: string
  onSelect: (zoneId: string) => void
}

/**
 * Vehículos libres de cada zona sobre OpenStreetMap. La posición es la de la zona: ningún servicio
 * conoce el punto exacto de cada vehículo. Leaflet se descarga al abrir el mapa.
 */
export function ZonesMap({ user, type, zoneId, onSelect }: Props) {
  const container = useRef<HTMLDivElement>(null)
  const [markers, setMarkers] = useState<Record<string, HTMLElement>>({})
  const [failed, setFailed] = useState(false)

  // Se pide el total de cada zona y tipo: la lista de vehículos llega como mucho hasta 100.
  const load = useCallback(async () => {
    const types: ResourceType[] = type ? [type] : ['BIKE', 'SCOOTER']
    const zones = await Promise.all(
      MAP_ZONES.map(async (zone) => {
        const totals = await Promise.all(
          types.map(async (each) => {
            const { total } = await api.availability(user, { zoneId: zone.id, type: each, size: 1 })
            return { type: each, total }
          }),
        )
        return [zone.id, totals] as const
      }),
    )
    return new Map(zones)
  }, [user, type])
  const totals = useQuery(load, REFRESH_MS)

  useEffect(() => {
    let map: LeafletMap | undefined
    let closed = false

    async function open() {
      const [L] = await Promise.all([import('leaflet'), import('leaflet/dist/leaflet.css')])
      if (closed || !container.current) return
      // Sin zoom con la rueda, para poder bajar por la página con el ratón encima del mapa.
      map = L.map(container.current, { scrollWheelZoom: false, zoomControl: false })
      map.attributionControl.setPrefix('<a href="https://leafletjs.com">Leaflet</a>')
      L.control.zoom({ zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(map)
      map.fitBounds(L.latLngBounds(MAP_ZONES.map((zone) => zone.position)), {
        paddingTopLeft: [70, 66],
        paddingBottomRight: [70, 24],
        maxZoom: 15,
      })
      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution:
          '© <a href="https://www.openstreetmap.org/copyright">Colaboradores de OpenStreetMap</a>',
      })
        .on('tileerror', () => setFailed(true))
        .on('tileload', () => setFailed(false))
        .addTo(map)

      const elements: Record<string, HTMLElement> = {}
      for (const zone of MAP_ZONES) {
        const element = document.createElement('div')
        L.DomEvent.disableClickPropagation(element)
        const icon = L.divIcon({ html: element, className: 'zone-marker', iconSize: [0, 0] })
        L.marker(zone.position, { icon, interactive: false, keyboard: false }).addTo(map)
        elements[zone.id] = element
      }
      setMarkers(elements)
    }

    open().catch(() => !closed && setFailed(true))
    return () => {
      closed = true
      map?.remove()
    }
  }, [])

  return (
    <div className="map">
      <div ref={container} className="map-canvas" role="region" aria-label="Mapa de zonas" />
      {MAP_ZONES.map((zone) => {
        const element = markers[zone.id]
        if (!element) return null
        const zoneTotals = totals.data?.get(zone.id)
        const empty = zoneTotals?.every(({ total }) => total === 0)
        return createPortal(
          <button
            className={empty ? 'empty-zone' : undefined}
            aria-pressed={zoneId === zone.id}
            onClick={() => onSelect(zoneId === zone.id ? '' : zone.id)}
          >
            <b>{zone.name}</b>
            <span>
              {zoneTotals?.map(({ type: each, total }) => (
                <span key={each}>
                  <Icon name={each === 'BIKE' ? 'vehicles' : 'scooter'} />
                  {total}
                  <span className="hidden"> {NAMES[each][total === 1 ? 0 : 1]} </span>
                </span>
              )) ?? '…'}
            </span>
          </button>,
          element,
          zone.id,
        )
      })}
      {failed && (
        <p className="notice" role="status">
          No se ha podido cargar el mapa. Puedes elegir la zona en el desplegable.
        </p>
      )}
      <ErrorNotice message={totals.error} />
      <small>Las posiciones son aproximadas: cada punto es una zona, no un vehículo.</small>
    </div>
  )
}
