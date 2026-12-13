import { useState } from 'react'
import { TEST_USERS, type User } from './api/identity'
import { ActivityScreen } from './screens/ActivityScreen'
import { ReservationScreen } from './screens/ReservationScreen'
import { ResourcesScreen } from './screens/ResourcesScreen'
import { RideScreen } from './screens/RideScreen'

const TABS = {
  resources: 'Vehículos',
  reservation: 'Mi reserva',
  ride: 'Mi viaje',
  activity: 'Mi actividad',
}

type Tab = keyof typeof TABS

export function App() {
  const [user, setUser] = useState<User>()
  const [tab, setTab] = useState<Tab>('resources')

  if (!user) {
    return (
      <main>
        <h1>UrbanMove</h1>
        <p>Elige un usuario de prueba. El inicio de sesión llegará con el servicio de Identidad.</p>
        <div className="actions">
          {TEST_USERS.map((candidate) => (
            <button key={candidate.id} onClick={() => setUser(candidate)}>
              Entrar como {candidate.name}
            </button>
          ))}
        </div>
      </main>
    )
  }

  function leave() {
    setUser(undefined)
    setTab('resources')
  }

  return (
    <main>
      <header>
        <h1>UrbanMove</h1>
        <span>{user.name}</span>
        <button className="secondary" onClick={leave}>
          Cambiar de usuario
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
