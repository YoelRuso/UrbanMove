import type { Incident, IncidentType, ReportRequest } from './api/types'
import { Board, type Access } from './Board'
import { Heading, Person, Summary } from './Details'
import { Options, Resource } from './Fields'
import { field, resourceId } from './forms'
import { date, incidentStates, shortId } from './labels'

const types: Record<IncidentType, string> = {
  BREAKDOWN: 'Avería', VANDALISM: 'Vandalismo', BLOCKED: 'Bloqueo', MISSING: 'Desaparición', OTHER: 'Otra',
}

export function Incidents({ token, userId, openOrder }: Access & { openOrder: (id: string) => void }) {
  return <Board<Incident> title="Incidencias" service="incidents" token={token} statuses={incidentStates}
    create={{
      title: 'Reportar incidencia', submit: 'Reportar', success: 'Incidencia reportada.',
      fields: <>
        <Resource />
        <label>Tipo de incidencia<select name="type"><Options labels={types} /></select></label>
        <label>Descripción<textarea name="description" maxLength={500} required /></label>
      </>,
      body: (data): ReportRequest => ({
        resourceId: resourceId(data), type: field(data, 'type') as IncidentType, description: field(data, 'description'),
      }),
    }}
    row={item => <Summary title={types[item.type]} time={item.reportedAt} status={item.status}>
      <code>{shortId(item.resourceId)}</code>
    </Summary>}
    detail={(item, open) => <>
      <Heading title={types[item.type]} id={item.id} status={item.status} />
      <dl>
        <dt>Recurso</dt><dd><code>{item.resourceId}</code></dd>
        <dt>Reportada por</dt><dd><Person id={item.reportedBy} userId={userId} /></dd>
        <dt>Fecha</dt><dd>{date(item.reportedAt)}</dd>
        <dt>Descripción</dt><dd>{item.description}</dd>
        {item.resolvedAt && <>
          <dt>Resuelta por</dt><dd><Person id={item.resolvedBy} userId={userId} /></dd>
          <dt>Resolución</dt><dd>{date(item.resolvedAt)}</dd>
          <dt>Explicación</dt><dd>{item.resolution}</dd>
        </>}
      </dl>
      <div className="actions">
        {item.status === 'REPORTED' && <button className="primary" onClick={() => open({
          title: 'Resolver incidencia', submit: 'Resolver', path: 'resolve', success: 'Incidencia resuelta.',
          fields: <label>Explicación<textarea name="resolution" maxLength={500} required /></label>,
          body: data => ({ resolution: field(data, 'resolution') }),
        })}>Resolver</button>}
        <button onClick={() => openOrder(item.resourceId)}>Abrir orden</button>
      </div>
    </>}
  />
}
