import { useState } from 'react'
import { useSession } from './hooks/useSession'
import { ActivityScreen } from './screens/ActivityScreen'
import { ReservationScreen } from './screens/ReservationScreen'
import { ResourcesScreen } from './screens/ResourcesScreen'
import { RideScreen } from './screens/RideScreen'
import { SignInScreen } from './screens/SignInScreen'

const TABS = {
  resources: 'Vehículos',
  reservation: 'Mi reserva',
  ride: 'Mi viaje',
  activity: 'Mi actividad',
}

type Tab = keyof typeof TABS

export function App() {
  const { user, expiredEmail, enter, leave } = useSession()
  const [tab, setTab] = useState<Tab>('resources')

  if (!user) {
    return (
      <SignInScreen
        expiredEmail={expiredEmail}
        onSignedIn={(next) => {
          // Quien vuelve tras caducar su sesión sigue donde estaba.
          if (next.email !== expiredEmail) setTab('resources')
          enter(next)
        }}
      />
    )
  }

  return (
    <main>
      <header>
        <h1>UrbanMove</h1>
        <span>{user.email}</span>
        <button className="secondary" onClick={leave}>
          Cerrar sesión
        </button>
      </header>
      <nav>
        {(Object.keys(TABS) as Tab[]).map((key) => (
          <button key={key} aria-current={tab === key ? 'page' : undefined} onClick={() => setTab(key)}>
            {TABS[key]}
          </button>
        ))}
      </nav>
      {tab === 'resources' && (
        <ResourcesScreen user={user} onReserved={() => setTab('reservation')} />
      )}
      {tab === 'reservation' && (
        <ReservationScreen user={user} onRideStarted={() => setTab('ride')} />
      )}
      {tab === 'ride' && <RideScreen user={user} />}
      {tab === 'activity' && <ActivityScreen user={user} />}
    </main>
  )
}
