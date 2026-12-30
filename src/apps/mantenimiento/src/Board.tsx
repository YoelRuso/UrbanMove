import { useEffect, useRef, useState, type ReactNode } from 'react'
import { request, type Service, type ApiError } from './api/http'
import type { Page } from './api/types'
import type { Open, Operation } from './forms'
import { Icon } from './Icon'
import { Options } from './Fields'
import { ActionDialog } from './ActionDialog'
import { Feedback } from './Feedback'

const paths = {
  maintenance: 'maintenance-orders',
  incidents: 'incidents',
  relocation: 'relocation-orders',
  acquisitions: 'acquisitions',
}

export interface Access {
  token: string
  userId: string
}

interface Props<T> {
  token: string
  service: Exclude<Service, 'identity'>
  title: string
  statuses?: Record<string, string>
  create: Operation
  initialOperation?: Operation
  row: (item: T) => ReactNode
  detail: (item: T, open: Open) => ReactNode
}

export function Board<T extends { id: string }>({
  token, service, title, statuses, create, initialOperation, row, detail,
}: Props<T>) {
  const path = paths[service]
  const [operation, setOperation] = useState(initialOperation)
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const [data, setData] = useState<Page<T>>()
  const [selected, setSelected] = useState<T>()
  const [showDetail, setShowDetail] = useState(false)
  const [failure, setFailure] = useState<unknown>()
  const [notice, setNotice] = useState('')
  const [conflict, setConflict] = useState<ApiError>()
  const [revision, setRevision] = useState(0)
  const [updating, setUpdating] = useState(false)
  const [updated, setUpdated] = useState<Date>()
  const selection = useRef('')
  const generation = useRef(0)
  const list = useRef<HTMLElement>(null)
  const detailPanel = useRef<HTMLElement>(null)

  function refresh() {
    setRevision(value => value + 1)
  }

  useEffect(() => {
    const poll = () => {
      if (document.visibilityState === 'visible') refresh()
    }
    const timer = window.setInterval(poll, 15_000)
    document.addEventListener('visibilitychange', poll)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', poll)
    }
  }, [])

  useEffect(() => {
    const current = ++generation.current
    let active = true
    const params = new URLSearchParams({ page: String(page), size: '20' })
    if (status) params.set('status', status)

    async function load() {
      setUpdating(true)
      try {
        const result = await request<Page<T>>(service, path + '?' + params, { token })
        if (!active || current !== generation.current) return
        if (!result.items.length && page > 0) {
          setPage(page - 1)
          return
        }
        setData(result)
        const id = selection.current
        let record = id ? result.items.find(item => item.id === id) : result.items[0]
        // Una orden puede salir del filtro o de la página mientras se consulta.
        if (id && (!record || conflict)) {
          record = await request<T>(service, path + '/' + id, { token })
        }
        if (!active || current !== generation.current || selection.current !== id) return
        if (record && conflict) {
          setData({ ...result, items: result.items.map(item => item.id === id ? record : item) })
        }
        selection.current = record?.id ?? ''
        setSelected(record)
        setUpdated(new Date())
        setFailure(null)
      } catch (reason) {
        if (active && current === generation.current) setFailure(reason)
      } finally {
        if (active && current === generation.current) setUpdating(false)
      }
    }
    void load()
    return () => { active = false }
  }, [page, status, revision, token, service, path, conflict])

  function reset(nextPage: number, nextStatus = status) {
    setPage(nextPage)
    setStatus(nextStatus)
    setData(undefined)
    setSelected(undefined)
    selection.current = ''
    setShowDetail(false)
    setFailure(null)
    setConflict(undefined)
    setNotice('')
    list.current?.scrollTo?.(0, 0)
  }

  function choose(item: T) {
    selection.current = item.id
    setSelected(item)
    setShowDetail(true)
    setConflict(undefined)
    setNotice('')
    requestAnimationFrame(() => detailPanel.current?.focus())
  }

  async function save(body?: object, key?: string) {
    if (!operation) return
    const target = operation.path ? path + '/' + selection.current + '/' + operation.path : path
    const record = await request<T>(service, target, { token, method: 'POST', body, key })
    generation.current++
    if (!operation.path && (status || page)) reset(0, '')
    else setData(previous => previous && {
      ...previous, items: previous.items.map(item => item.id === record.id ? record : item),
    })
    setOperation(undefined)
    choose(record)
    setNotice(operation.success)
    refresh()
  }

  function handleConflict(error: ApiError) {
    if (operation?.path) {
      setOperation(undefined)
      setConflict(error)
      setNotice('')
    }
    refresh()
  }

  const pages = Math.ceil((data?.total ?? 0) / (data?.size || 20))
  return <main className={showDetail ? 'chosen' : ''}>
    <div className="toolbar">
      <h1>{title}</h1>
      <div className="tools">
        {updated && !failure && <small>Actualizado a las {updated.toLocaleTimeString('es-ES')}</small>}
        <button onClick={refresh} disabled={updating} aria-label="Actualizar" title="Actualizar">
          <Icon name="refresh" /><span>Actualizar</span>
        </button>
        <button className="primary" onClick={() => setOperation(create)}><Icon name="plus" />{create.title}</button>
      </div>
    </div>
    <Feedback error={failure} />
    <div className="workspace">
      <section className="queue" aria-label="Listado">
        <header>
          {statuses ? <label>Estado
            <select value={status} onChange={event => reset(0, event.target.value)}>
              <option value="">Todos</option>
              <Options labels={statuses} />
            </select>
          </label> : <strong>Historial de compras</strong>}
          {data && <small>{data.total} en total</small>}
        </header>
        <nav className="rows" ref={list} aria-label="Resultados">
          {data?.items.map(item => <button key={item.id} aria-current={selected?.id === item.id}
            onClick={() => choose(item)}>{row(item)}<Icon name="next" /></button>)}
          {!data && !failure && <p role="status">Cargando la lista…</p>}
          {!data && !!failure && <p>Usa Actualizar para volver a consultar la lista.</p>}
          {data?.items.length === 0 && <p>{status
            ? 'Sin resultados. Prueba con otro estado.'
            : 'Aún no hay registros. Puedes crear el primero con «' + create.title + '».'}</p>}
        </nav>
        {pages > 1 && <footer>
          <button aria-label="Página anterior" disabled={!page} onClick={() => reset(page - 1)}><Icon name="previous" /></button>
          Página {page + 1} de {pages}
          <button aria-label="Página siguiente" disabled={page + 1 >= pages} onClick={() => reset(page + 1)}><Icon name="next" /></button>
        </footer>}
      </section>
      <article ref={detailPanel} tabIndex={-1} aria-label="Detalle">
        <button className="back" onClick={() => {
          setShowDetail(false)
          requestAnimationFrame(() => list.current?.querySelector<HTMLButtonElement>('[aria-current=true]')?.focus())
        }}><Icon name="previous" />Volver a la lista</button>
        <div aria-live="polite">{notice && <p className="notice"><Icon name="check" />{notice}</p>}</div>
        <Feedback error={conflict} />
        {selected ? <div key={selected.id}>{detail(selected, setOperation)}</div>
          : <p className="empty">Al seleccionar un registro verás aquí sus detalles.</p>}
      </article>
    </div>
    {operation && <ActionDialog operation={operation} save={save} close={() => setOperation(undefined)}
      conflict={handleConflict} />}
  </main>
}
