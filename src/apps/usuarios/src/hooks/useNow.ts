import { useEffect, useState } from 'react'

/** La hora actual, actualizada cada segundo, para la cuenta atrás y el cronómetro. */
export function useNow() {
  const [now, setNow] = useState(Date.now)

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  return now
}
