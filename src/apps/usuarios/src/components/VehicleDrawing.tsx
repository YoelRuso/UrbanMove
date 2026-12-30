import type { ResourceType } from '../api/types'

function Wheel({ x, y, r, spokes }: { x: number; y: number; r: number; spokes: number }) {
  return (
    <g transform={`translate(${x} ${y})`}>
      <circle r={r} strokeWidth="4.5" fill="var(--paper)" />
      {Array.from({ length: spokes }, (_, i) => (
        <path
          key={i}
          d={`M0 0V${3 - r}`}
          strokeWidth="1"
          opacity=".45"
          transform={`rotate(${(i * 360) / spokes})`}
        />
      ))}
      <circle r="4" fill="currentColor" />
    </g>
  )
}

function Bike() {
  return (
    <>
      <Wheel x={58} y={104} r={36} spokes={14} />
      <Wheel x={184} y={104} r={36} spokes={14} />
      <path d="M58 104 98 58M58 104h58M94 44l22 60M160 46l24 58" strokeWidth="4" />
      <path d="M98 58q34 20 66 1M116 104l49-38" strokeWidth="7" />
      <path d="M80 41q14-5 30 1" strokeWidth="7" />
      <path d="M160 46l-4-16q-3-6-18-4" strokeWidth="4" />
      <path d="M170 34h30l-5 22h-20Z" fill="var(--paper)" strokeWidth="3" />
      <path d="M176 41h18m-17 7h16" strokeWidth="1.5" opacity=".6" />
      <circle cx="116" cy="104" r="9" fill="var(--paper)" strokeWidth="4" />
      <path d="M116 104l9 15m-6 1h13" strokeWidth="3.5" />
      <path d="M24 82a40 40 0 0 1 60-8" strokeWidth="3" />
    </>
  )
}

function Scooter() {
  return (
    <>
      <Wheel x={56} y={122} r={18} spokes={6} />
      <Wheel x={190} y={122} r={18} spokes={6} />
      <path d="M34 108a26 26 0 0 1 38-8" strokeWidth="4" />
      <path d="M56 122l22-8h72l20-22" strokeWidth="5" />
      <path d="M80 111h66" strokeWidth="11" />
      <path d="M190 122 164 24" strokeWidth="7" />
      <path d="M173 102a24 24 0 0 1 32 2" strokeWidth="4" />
      <path d="M144 22q18-8 34 0" strokeWidth="6" />
      <path d="M170 46h9" strokeWidth="8" />
      <path d="M92 111h42" stroke="var(--paper)" strokeWidth="2" strokeDasharray="3 5" />
    </>
  )
}

const LINES = {
  fill: 'none',
  stroke: 'currentColor',
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
} as const

export function VehicleDrawing({ type }: { type: ResourceType }) {
  return (
    <span className="drawing">
      <svg viewBox="0 0 240 146" aria-hidden="true" {...LINES}>
        {type === 'BIKE' ? <Bike /> : <Scooter />}
      </svg>
    </span>
  )
}

/** Los dos vehículos juntos, para la pantalla de entrada. */
export function FleetDrawing() {
  return (
    <aside className="drawing" aria-hidden="true">
      <svg viewBox="0 0 590 300" {...LINES}>
        <path
          d="M10 262h570M83 96v178M281 96v178M396 96v178M549 96v178M10 156h570"
          strokeWidth="1"
          strokeDasharray="5 6"
          opacity=".4"
        />
        <g transform="translate(-8 42) scale(1.57)">
          <Bike />
        </g>
        <g transform="translate(332 102) scale(1.143)">
          <Scooter />
        </g>
      </svg>
    </aside>
  )
}
