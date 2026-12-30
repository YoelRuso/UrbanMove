const PATHS = {
  vehicles: 'M9 17a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM23 17a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM5 17l4-9h7l3 9M12 17l4-9-1-3h-3M7 5h4',
  scooter: 'M8 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0ZM22 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0ZM8 18h6l3-5M19 18 16 4h-4',
  map: 'M9 4 3 6v14l6-2 6 2 6-2V4l-6 2ZM9 4v14m6-12v14',
  reservation: 'M3 5h18v5a2 2 0 0 0 0 4v5H3v-5a2 2 0 0 0 0-4ZM14 5v3m0 3v2m0 3v3',
  ride: 'M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16ZM12 9v4l3 2M9 2h6m-3 0v3',
  activity: 'M4 6h.01M9 6h11M4 12h.01M9 12h11M4 18h.01M9 18h11',
  exit: 'M10 3H4v18h6m-1-9h12l-5-5m5 5-5 5',
  arrow: 'M3 12h17l-6-6m6 6-6 6',
  pin: 'M12 22s7-6.5 7-12a7 7 0 0 0-14 0c0 5.5 7 12 7 12ZM14.5 10a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0',
  check: 'M5 12l5 5 9-10',
  alert: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM12 8v5m0 3h.01',
  mail: 'M2 5h20v14H2ZM2 5l10 8L22 5',
  lock: 'M5 10h14v11H5ZM8 10V7a4 4 0 0 1 8 0v3M12 14v3',
  eye: 'M2 12Q12-4 22 12 12 28 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  hidden: 'M3 3l18 18M6 7l-4 5q6 10 14 6M10 5q7-2 12 7l-2 3',
}

export type IconName = keyof typeof PATHS

export function Icon({ name }: { name: IconName }) {
  return (
    <svg
      aria-hidden="true"
      width="20"
      height="20"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.85"
      strokeLinecap="round"
      strokeLinejoin="round"
    >
      <path d={PATHS[name]} />
    </svg>
  )
}

export function Brand() {
  return (
    <div className="brand">
      <img src="/favicon.svg" width="36" height="36" alt="" />
      UrbanMove
    </div>
  )
}
