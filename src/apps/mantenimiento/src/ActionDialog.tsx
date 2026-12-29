import { useEffect, useRef, useState, type FormEvent } from 'react'
import type { Operation } from './forms'
import { Feedback } from './Feedback'
import { ApiError } from './api/http'

interface Props {
  operation: Operation
  close: () => void
  save: (body?: object, key?: string) => Promise<void>
  conflict: (error: ApiError) => void
}

export function ActionDialog({ operation, close, save, conflict }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>()
  const [key, setKey] = useState(() => operation.path ? undefined : crypto.randomUUID())

  useEffect(() => {
    const element = dialog.current!
    element.showModal()
    return () => element.close()
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    try {
      const body = operation.body?.(new FormData(event.currentTarget))
      setBusy(true)
      setError(null)
      await save(body, key)
    } catch (reason) {
      if (reason instanceof ApiError && reason.status === 409) conflict(reason)
      setError(reason)
    } finally {
      setBusy(false)
    }
  }

  return <dialog ref={dialog} aria-labelledby="dialog-title" onCancel={event => {
    event.preventDefault()
    if (!busy) close()
  }}>
    <form onSubmit={submit} onChange={() => {
      if (key) setKey(crypto.randomUUID())
      setError(null)
    }}>
      <h2 id="dialog-title">{operation.title}</h2>
      <fieldset disabled={busy}>
        {operation.fields}
        <Feedback error={error} />
        <div className="actions">
          <button type="button" onClick={close}>Volver</button>
          <button type="submit" className={operation.path === 'cancel' ? 'danger' : 'primary'}>
            {busy ? 'Guardando…' : operation.submit}
          </button>
        </div>
      </fieldset>
    </form>
  </dialog>
}
