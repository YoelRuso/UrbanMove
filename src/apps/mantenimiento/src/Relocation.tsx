import type { CreateOrderRequest, RelocationOrder, ResourceType } from './api/types'
import { Board, type Access } from './Board'
import { Heading, Identifiers, Person, Summary } from './Details'
import { FleetFields, Zone } from './Fields'
import { assign, cancel, field, movedResources, type Open } from './forms'
import { count, date, relocationStates } from './labels'
import { zoneName } from './zones'

function route(item: RelocationOrder) {
  return zoneName(item.fromZoneId) + ' → ' + zoneName(item.toZoneId)
}

function RelocationActions({ item, open }: { item: RelocationOrder; open: Open }) {
  if (item.status === 'COMPLETED' || item.status === 'CANCELLED') return null
  if (item.status === 'IN_PROGRESS') return <button className="primary" onClick={() => open({
    title: 'Completar traslado', submit: 'Completar', path: 'complete', success: 'Traslado completado.',
    fields: <label>Recursos movidos (1–{item.quantity})
      <textarea className="mono" name="resourceIds" rows={6} placeholder="Un UUID por línea" required />
      <small>Escribe un UUID por línea, sin repetir.</small>
    </label>,
    body: data => ({ resourceIds: movedResources(String(data.get('resourceIds')), item.quantity) }),
  })}>Completar traslado</button>
  return <div className="actions">
    {item.status === 'ASSIGNED' && <button className="primary" onClick={() => open({
      title: 'Empezar traslado', submit: 'Empezar', path: 'start', success: 'Traslado en curso.',
      fields: route(item) + ' · ' + count(item.resourceType, item.quantity),
    })}>Empezar traslado</button>}
    <button className={item.status === 'OPEN' ? 'primary' : ''} onClick={() => open(assign)}>Asignármela</button>
    <button className="plain danger" onClick={() => open(cancel)}>Cancelar orden</button>
  </div>
}

export function Relocation({ token, userId }: Access) {
  return <Board<RelocationOrder> title="Recolocación" service="relocation" token={token} statuses={relocationStates}
    create={{
      title: 'Nueva recolocación', submit: 'Crear orden', success: 'Orden de recolocación creada.',
      fields: <>
        <Zone name="fromZoneId" label="Zona de origen" />
        <Zone name="toZoneId" label="Zona de destino" />
        <FleetFields max={50} />
      </>,
      body: (data): CreateOrderRequest => {
        const fromZoneId = field(data, 'fromZoneId')
        const toZoneId = field(data, 'toZoneId')
        if (fromZoneId === toZoneId) throw new Error('Elige zonas de origen y destino distintas.')
        return { fromZoneId, toZoneId, resourceType: field(data, 'resourceType') as ResourceType,
          quantity: Number(field(data, 'quantity')) }
      },
    }}
    row={item => <Summary title={route(item)} time={item.createdAt} status={item.status}>
      {count(item.resourceType, item.quantity)}
    </Summary>}
    detail={(item, open) => <>
      <Heading title={route(item)} id={item.id} status={item.status} />
      <dl>
        <dt>Previsión</dt><dd>{count(item.resourceType, item.quantity)}</dd>
        <dt>Origen de la orden</dt><dd>{item.origin === 'DEMAND' ? 'Demanda' : 'Manual'}</dd>
        <dt>Responsable</dt><dd><Person id={item.assigneeId} userId={userId} /></dd>
        <dt>Creación</dt><dd>{date(item.createdAt)}</dd>
        {item.startedAt && <><dt>Inicio</dt><dd>{date(item.startedAt)}</dd></>}
        {item.closedAt && <><dt>Cierre</dt><dd>{date(item.closedAt)}</dd></>}
      </dl>
      <RelocationActions item={item} open={open} />
      {!!item.movedResourceIds.length && <>
        <h3>Recursos movidos ({item.movedResourceIds.length})</h3>
        <Identifiers ids={item.movedResourceIds} />
      </>}
    </>}
  />
}
