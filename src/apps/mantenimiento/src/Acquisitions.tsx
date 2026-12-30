import type { Acquisition, AcquisitionRequest, ResourceType } from './api/types'
import { Board, type Access } from './Board'
import { Heading, Identifiers, Person, Summary } from './Details'
import { FleetFields, Zone } from './Fields'
import { field } from './forms'
import { count, date } from './labels'
import { zoneName } from './zones'

export function Acquisitions({ token, userId }: Access) {
  return <Board<Acquisition> title="Compras" service="acquisitions" token={token}
    create={{
      title: 'Registrar compra', submit: 'Registrar compra', success: 'Compra registrada.',
      fields: <>
        <FleetFields max={100} />
        <label>Modelo<input name="model" maxLength={100} required /></label>
        <Zone name="initialZoneId" label="Zona inicial" />
        <label>Fecha y hora de compra (opcional)
          <input type="datetime-local" name="purchasedAt" />
          <small>Si la dejas en blanco se usará la hora actual.</small>
        </label>
      </>,
      body: (data): AcquisitionRequest => {
        const input = data.get('purchasedAt')
        const purchased = input ? new Date(String(input)) : null
        if (purchased && purchased.getTime() > Date.now()) throw new Error('La fecha de compra no puede ser futura.')
        return {
          model: field(data, 'model'), resourceType: field(data, 'resourceType') as ResourceType,
          quantity: Number(field(data, 'quantity')), initialZoneId: field(data, 'initialZoneId'),
          purchasedAt: purchased?.toISOString(),
        }
      },
    }}
    row={item => <Summary title={item.model} time={item.purchasedAt}>
      {count(item.resourceType, item.quantity)}
    </Summary>}
    detail={item => <>
      <Heading title={item.model} id={item.id} />
      <dl>
        <dt>Compra</dt><dd>{count(item.resourceType, item.quantity)}</dd>
        <dt>Zona inicial</dt><dd>{zoneName(item.initialZoneId)}</dd>
        <dt>Fecha de compra</dt><dd>{date(item.purchasedAt)}</dd>
        <dt>Registrada por</dt><dd><Person id={item.registeredBy} userId={userId} /></dd>
        <dt>Registro</dt><dd>{date(item.registeredAt)}</dd>
      </dl>
      <h3>Recursos creados ({item.resourceIds.length})</h3>
      <Identifiers ids={item.resourceIds} />
    </>}
  />
}
