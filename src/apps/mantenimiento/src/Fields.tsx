import { zones } from './zones'

export function Options({ labels }: { labels: Record<string, string> }) {
  return Object.entries(labels).map(([key, value]) => <option key={key} value={key}>{value}</option>)
}

export function Zone({ name, label }: { name: string; label: string }) {
  return <label>{label}
    <select name={name} defaultValue="" required>
      <option value="" disabled>Elige una zona</option>
      <Options labels={zones} />
    </select>
  </label>
}

export function Resource({ initial = '' }: { initial?: string }) {
  return <label>Identificador del recurso
    <input className="mono" name="resourceId" required defaultValue={initial} placeholder="UUID del recurso" />
  </label>
}

export function FleetFields({ max }: { max: number }) {
  return <>
    <label>Tipo de recurso
      <select name="resourceType"><option value="BIKE">Bicicleta</option><option value="SCOOTER">Patinete</option></select>
    </label>
    <label>Cantidad (1–{max})
      <input name="quantity" type="number" inputMode="numeric" min={1} max={max} defaultValue={1} required />
    </label>
  </>
}
