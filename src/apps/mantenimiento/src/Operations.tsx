import { useEffect, useState } from 'react'
import type { Account } from './api/types'
import { Brand, Icon } from './Icon'
import { Maintenance } from './Maintenance'
import { Relocation } from './Relocation'
import { Incidents } from './Incidents'
import { Acquisitions } from './Acquisitions'

const sections = [
  { id: 'maintenance', hash: '#mantenimiento', title: 'Mantenimiento' },
  { id: 'incidents', hash: '#incidencias', title: 'Incidencias' },
  { id: 'relocation', hash: '#recolocacion', title: 'Recolocación' },
  { id: 'acquisitions', hash: '#compras', title: 'Compras' },
] as const

function currentSection() {
  return sections.find(section => section.hash === location.hash) ?? sections[0]
}

interface Props {
  account: Account
  token: string
  logout: () => void
}

export function Operations({ account, token, logout }: Props) {
  const [section, setSection] = useState(currentSection)
  const [resource, setResource] = useState('')
  useEffect(() => {
    function navigate() {
      const next = currentSection()
      if (next.id !== 'maintenance') setResource('')
      setSection(next)
    }
    window.addEventListener('hashchange', navigate)
    return () => window.removeEventListener('hashchange', navigate)
  }, [])

  const access = { token, userId: account.userId }
  return <>
    <header className="top">
      <Brand />
      <nav aria-label="Secciones">
        {sections.map(item => <a key={item.id} href={item.hash}
          aria-current={section.id === item.id ? 'page' : undefined}>
          <Icon name={item.id} />{item.title}
        </a>)}
      </nav>
      <div className="account">
        <small>{account.email}</small>
        <button className="plain" aria-label="Cerrar sesión" title="Cerrar sesión" onClick={logout}>
          <Icon name="exit" />
        </button>
      </div>
    </header>
    {section.id === 'maintenance' && <Maintenance {...access} resource={resource} />}
    {section.id === 'incidents' && <Incidents {...access} openOrder={id => {
      setResource(id)
      location.hash = '#mantenimiento'
    }} />}
    {section.id === 'relocation' && <Relocation {...access} />}
    {section.id === 'acquisitions' && <Acquisitions {...access} />}
  </>
}
