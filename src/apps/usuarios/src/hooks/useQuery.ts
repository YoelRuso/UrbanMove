import { useCallback, useEffect, useState } from 'react'
import { errorMessage } from '../api/messages'

interface State<T> {
  data?: T
  error?: string
  from?: () => Promise<T>
}

/**
 * Carga datos y los refresca cada pocos segundos: los estados cambian por eventos y tardan un par de
 * segundos en verse (consistencia eventual). `load` debe ser estable (useCallback).
 */
export function useQuery<T>(load: () => Promise<T>, refreshMs = 3000) {
  const [state, setState] = useState<State<T>>({})
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let cancelled = false
    let timer: ReturnType<typeof setTimeout>

    async function run() {
      try {
        const data = await load()
        if (!cancelled) setState({ data, from: load })
      } catch (error) {
        // Se conservan los últimos datos buenos de la misma consulta.
        if (!cancelled) {
          setState((previous) => ({
            data: previous.from === load ? previous.data : undefined,
            error: errorMessage(error),
            from: load,
          }))
        }
      }
      if (!cancelled) timer = setTimeout(run, refreshMs)
    }

    run()
    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [load, refreshMs, version])

  // Al cambiar de usuario o de filtros no se enseñan los datos de la consulta anterior.
  const current = state.from === load
  return {
    data: current ? state.data : undefined,
    error: current ? state.error : undefined,
    reload: useCallback(() => setVersion((value) => value + 1), []),
  }
}
