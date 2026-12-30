import type { MaintenanceOrder, MaintenanceReason, MaintenanceType, OpenOrderRequest } from './api/types'
import { Board, type Access } from './Board'
import { Heading, Person, Summary } from './Details'
import { Options, Resource, Zone } from './Fields'
import { Icon } from './Icon'
import { assign, cancel, field, resourceId, type Open } from './forms'
import { date, orderStates, shortId } from './labels'
import { zoneName } from './zones'

const types: Record<MaintenanceType, string> = {
  RECHARGE: 'Recarga', REPAIR: 'Reparación', INSPECTION: 'Revisión',
}
const reasons: Record<MaintenanceReason, string> = {
  LOW_BATTERY: 'Batería baja', BREAKDOWN: 'Avería', EXCESSIVE_USE: 'Uso excesivo', MANUAL: 'Manual',
}

function TaskType({ initial }: { initial: MaintenanceType }) {
  return <label>Tipo de tarea<select name="type" defaultValue={initial}><Options labels={types} /></select></label>
}

function Steps({ order }: { order: MaintenanceOrder }) {
  const current = order.status === 'COMPLETED' ? 3 : order.tasks.length ? 2 : order.status === 'IN_PROGRESS' ? 1 : 0
  return <ol className="steps" aria-label="Progreso de la orden">
    {['Detectada', 'Retirada', 'En taller', 'En servicio'].map((step, index) =>
      <li key={step} className={index < current ? 'done' : ''}
        aria-current={index === current ? 'step' : undefined}>
        <span>{index < current ? <Icon name="check" /> : index + 1}</span>{step}
      </li>)}
  </ol>
}

export function MaintenanceActions({ order, open }: { order: MaintenanceOrder; open: Open }) {
  const active = order.tasks.find(task => !task.finishedAt)
  const ready = !active && order.tasks.length > 0
  if (order.status === 'CANCELLED' || order.status === 'COMPLETED') return null

  return <div className="actions">
    {order.status === 'OPEN' ? <button className="primary" onClick={() => open({
      title: 'Retirar recurso', submit: 'Retirar', path: 'withdraw', success: 'Recurso retirado del servicio.',
      fields: <>Confirma la retirada del recurso <code>{order.resourceId}</code>.</>,
    })}>Retirar</button> : <>
      {ready && <button className="primary" onClick={() => open({
        title: 'Devolver al servicio', submit: 'Devolver al servicio', path: 'return',
        success: 'El recurso ha vuelto al servicio.', fields: <Zone name="zoneId" label="Zona de devolución" />,
        body: data => ({ zoneId: field(data, 'zoneId') }),
      })}>Devolver al servicio</button>}
      {active ? <button className="primary" onClick={() => open({
        title: 'Terminar tarea de ' + types[active.type].toLowerCase(), submit: 'Terminar tarea',
        path: 'tasks/' + active.id + '/finish', success: 'Tarea terminada.',
        fields: <label>Notas (opcional)<textarea name="notes" maxLength={500} /></label>,
        body: data => ({ notes: String(data.get('notes')).trim() || undefined }),
      })}>Terminar tarea</button> : <button className={ready ? '' : 'primary'} onClick={() => open({
        title: 'Empezar tarea', submit: 'Empezar tarea', path: 'tasks', success: 'Tarea iniciada.',
        fields: <TaskType initial={order.type} />, body: data => ({ type: field(data, 'type') as MaintenanceType }),
      })}>Empezar tarea</button>}
    </>}
    <button onClick={() => open(assign)}>Asignármela</button>
    {order.status === 'OPEN' && <button className="plain danger" onClick={() => open(cancel)}>Cancelar orden</button>}
  </div>
}

function MaintenanceDetail({ order, open, userId }: { order: MaintenanceOrder; open: Open; userId: string }) {
  return <>
    <Heading title={types[order.type]} id={order.id} status={order.status} />
    <Steps order={order} />
    <dl>
      <dt>Recurso</dt><dd><code>{order.resourceId}</code></dd>
      <dt>Motivo</dt><dd>{reasons[order.reason]}</dd>
      {order.incidentId && <><dt>Incidencia</dt><dd><code>{order.incidentId}</code></dd></>}
      <dt>Responsable</dt><dd><Person id={order.assigneeId} userId={userId} /></dd>
      <dt>Apertura</dt><dd>{date(order.createdAt)}</dd>
      {order.withdrawnAt && <><dt>Retirada</dt><dd>{date(order.withdrawnAt)}</dd></>}
      {order.returnZoneId && <><dt>Zona de vuelta</dt><dd>{zoneName(order.returnZoneId)}</dd></>}
      {order.closedAt && <><dt>Cierre</dt><dd>{date(order.closedAt)}</dd></>}
    </dl>
    <MaintenanceActions order={order} open={open} />
    <h3>Tareas ({order.tasks.length})</h3>
    {!order.tasks.length && <p>Todavía no se ha iniciado ninguna tarea.</p>}
    {order.tasks.map(task => <section key={task.id} className="task">
      <strong>{types[task.type]}</strong> · <Person id={task.performedBy} userId={userId} />
      <small>{date(task.startedAt)} — {task.finishedAt ? date(task.finishedAt) : 'En curso'}</small>
      {task.notes && <p>{task.notes}</p>}
    </section>)}
  </>
}

export function Maintenance({ token, userId, resource = '' }: Access & { resource?: string }) {
  const create = (initial = '') => ({
    title: 'Nueva orden', submit: 'Abrir orden', success: 'Orden de mantenimiento abierta.',
    fields: <><Resource initial={initial} /><TaskType initial="REPAIR" /></>,
    body: (data: FormData): OpenOrderRequest => ({ resourceId: resourceId(data), type: field(data, 'type') as MaintenanceType }),
  })
  return <Board<MaintenanceOrder> service="maintenance" token={token}
    title="Órdenes de mantenimiento" statuses={orderStates}
    initialOperation={resource ? create(resource) : undefined}
    create={create()}
    row={order => <Summary title={types[order.type]} status={order.status}
      time={order.createdAt} icon={<Icon name={order.type} />}>
      <code>{shortId(order.resourceId)}</code>
    </Summary>}
    detail={(order, open) => <MaintenanceDetail order={order} userId={userId} open={open} />}
  />
}
