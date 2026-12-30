import { useState } from 'react'
import { Brand, Icon, type IconName } from './components/Icon'
import { useSession } from './hooks/useSession'
import { ActivityScreen } from './screens/ActivityScreen'
import { ReservationScreen } from './screens/ReservationScreen'
import { ResourcesScreen } from './screens/ResourcesScreen'
import { RideScreen } from './screens/RideScreen'
import { SignInScreen } from './screens/SignInScreen'

type Tab = 'resources' | 'reservation' | 'ride' | 'activity'

const TABS: { id: Tab; label: string; icon: IconName }[] = [
  { id: 'resources', label: 'Vehículos', icon: 'vehicles' },
  { id: 'reservation', label: 'Mi reserva', icon: 'reservation' },
  { id: 'ride', label: 'Mi viaje', icon: 'ride' },
  { id: 'activity', label: 'Mi actividad', icon: 'activity' },
]

export function App() {
  const { user, expiredEmail, enter, leave } = useSession()
  const [tab, setTab] = useState<Tab>('resources')

  function open(next: Tab) {
    setTab(next)
    // Cada pantalla empieza por arriba, aunque se venga de una lista larga.
    document.documentElement.scrollTop = 0
  }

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
    <>
      <header className="top">
        <Brand />
        <nav aria-label="Secciones">
          {TABS.map(({ id, label, icon }) => (
            <button key={id} aria-current={tab === id ? 'page' : undefined} onClick={() => open(id)}>
              <Icon name={icon} />
              {label}
            </button>
          ))}
        </nav>
        <div className="account">
          <small>{user.email}</small>
          <button className="plain" aria-label="Cerrar sesión" title="Cerrar sesión" onClick={leave}>
            <Icon name="exit" />
          </button>
        </div>
      </header>
      <main>
        {tab === 'resources' && (
          <ResourcesScreen user={user} onReserved={() => open('reservation')} />
        )}
        {tab === 'reservation' && (
          <ReservationScreen
            user={user}
            onRideStarted={() => open('ride')}
            onBrowse={() => open('resources')}
          />
        )}
        {tab === 'ride' && <RideScreen user={user} onBrowse={() => open('resources')} />}
        {tab === 'activity' && <ActivityScreen user={user} />}
      </main>
    </>
  )
}
