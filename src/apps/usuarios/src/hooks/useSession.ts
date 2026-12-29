import { useEffect, useState } from 'react'
import { TOKEN_REJECTED } from '../api/client'
import { savedUser, signOut, type User } from '../api/identity'

/**
 * Usuario que ha entrado. La sesión termina al caducar el token o cuando un servicio lo rechaza (401);
 * en ese caso `expiredEmail` dice de quién era, para pedirle solo la contraseña.
 */
export function useSession() {
  const [user, setUser] = useState(savedUser)
  const [expiredEmail, setExpiredEmail] = useState<string>()

  useEffect(() => {
    if (!user) return
    function expire() {
      signOut()
      setUser(undefined)
      setExpiredEmail(user?.email)
    }
    function rejected(event: Event) {
      // Una respuesta tardía a un token anterior no debe cerrar la sesión nueva.
      if ((event as CustomEvent<string>).detail === user?.token) expire()
    }
    const timer = setTimeout(expire, user.expiresAt - Date.now())
    window.addEventListener(TOKEN_REJECTED, rejected)
    return () => {
      clearTimeout(timer)
      window.removeEventListener(TOKEN_REJECTED, rejected)
    }
  }, [user])

  return {
    user,
    expiredEmail,
    enter(next: User) {
      setUser(next)
      setExpiredEmail(undefined)
    },
    leave() {
      signOut()
      setUser(undefined)
      setExpiredEmail(undefined)
    },
  }
}
