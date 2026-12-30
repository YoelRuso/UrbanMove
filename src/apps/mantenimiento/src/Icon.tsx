const paths = {
  maintenance: 'M14 4a6 6 0 0 0-7 7l-4 4a3.5 3.5 0 0 0 5 5l5-5a6 6 0 0 0 7-7l-4 4-5-4 4-5Z',
  incidents: 'M10.3 4a2 2 0 0 1 3.4 0l8 14a2 2 0 0 1-1.7 3H4a2 2 0 0 1-1.7-3ZM12 9v4m0 4h.01',
  relocation: 'M3 7h17l-4-4m5 14H4l4 4',
  acquisitions: 'M3 7l9-5 9 5v10l-9 5-9-5ZM3 7l9 5 9-5m-9 5v10M7 5l9 5',
  exit: 'M10 3H4v18h6m-1-9h12l-5-5m5 5-5 5',
  refresh: 'M20 6v5h-5m5-1a8 8 0 1 0-1 7',
  plus: 'M12 4v16M4 12h16',
  next: 'M9 6l6 6-6 6',
  previous: 'M15 6l-6 6 6 6',
  copy: 'M8 8h13v13H8ZM4 16H3V3h13v1',
  arrow: 'M3 12h17l-6-6m6 6-6 6',
  eye: 'M2 12Q12-4 22 12 12 28 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  hidden: 'M3 3l18 18M6 7l-4 5q6 10 14 6M10 5q7-2 12 7l-2 3',
  mail: 'M2 5h20v14H2ZM2 5l10 8L22 5',
  lock: 'M5 10h14v11H5ZM8 10V7a4 4 0 0 1 8 0v3M12 14v3',
  check: 'M5 12l5 5 9-10',
  RECHARGE: 'M14 2 4 14h7l-1 8 10-13h-7Z',
  REPAIR: 'M14 4a6 6 0 0 0-7 7l-4 4a3.5 3.5 0 0 0 5 5l5-5a6 6 0 0 0 7-7l-4 4-5-4 4-5Z',
  INSPECTION: 'M8 5H4v16h16V5h-4M8 3h8v4H8ZM8 14l3 3 5-6',
}

export function Icon({ name }: { name: keyof typeof paths }) {
  return <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none"
    stroke="currentColor" strokeWidth="1.85" strokeLinecap="round" strokeLinejoin="round">
    <path d={paths[name]} />
  </svg>
}

export function Brand() {
  return <div className="brand"><img src="/favicon.svg" width="36" height="36" alt="" />UrbanMove</div>
}
