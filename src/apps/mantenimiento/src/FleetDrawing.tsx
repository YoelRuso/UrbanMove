function Wheel({ x }: { x: number }) {
  return <g transform={'translate(' + x + ' 322)'}>
    <circle r="111" strokeWidth="15" />
    <circle r="111" stroke="#64717a" strokeWidth="2" strokeDasharray="2 6" />
    <circle r="99" strokeWidth="3" />
    {Array.from({ length: 16 }, (_, i) =>
      <path key={i} d="M-10 0 0-98 10 0" strokeWidth="1.25" opacity=".58" transform={'rotate(' + i * 22.5 + ')'} />)}
    <circle r="25" strokeWidth="2" fill="#e8edf0" />
    <circle r="20" strokeDasharray="2 5" strokeWidth="4" />
    <circle r="12" fill="currentColor" />
    <circle r="4" stroke="#fff" />
  </g>
}

export function FleetDrawing() {
  return <aside className="drawing" aria-hidden="true">
    <svg viewBox="0 0 740 530" fill="none" stroke="currentColor" strokeLinecap="round" strokeLinejoin="round">
      <g strokeWidth="1.2" stroke="#8a99a3">
        <path strokeDasharray="6 6" d="M18 322H722M155 66V482M582 66V482M20 204H725M20 440H725M275 52 405 479M474 30 635 466" />
        <path d="M155 468H582m-418-9-18 18m445-18-18 18M31 440H705M24 28h20m-10-10v20M696 28h20m-10-10v20M24 502h20m-10-10v20M696 502h20m-10-10v20" />
      </g>
      <Wheel x={155} /><Wheel x={582} />
      <g strokeWidth="4">
        <path strokeWidth="9" d="M29 311a127 127 0 0 1 246-32M457 332a126 126 0 0 1 219-95" />
        <path d="M155 322 42 264M582 322 466 269M108 322l-45-84m74 18 42-82M55 175h207l17 15" />
        <path strokeWidth="10" d="M47 174h204M194 176l-39 146m132-167 21 68M519 150l-31-85 29-19" />
        <path strokeWidth="13" d="M488 65h-52M155 322l149-111 39 107Z" />
        <path strokeWidth="4" stroke="#a8b4bc" d="M155 322l149-111 39 107Z" />
        <path d="M462 65c24 53 89-11 84 78-2 42-37 58-19 91" />
        <path fill="currentColor" d="M242 135q-8 22 17 26l76-10q10-2 2-10l-80-10q-12-1-15 4Z" />
        <path d="M255 154l-6-10 69 3" stroke="#64717a" strokeWidth="3" />
        <path fill="#f7fafb" d="m291 182 27-9 36 109 155-133 19 39-150 145q-34 25-53-16Z" />
        <path d="m338 241 55-47h54l-95 83Z" fill="currentColor" />
        <path d="M302 188l40 120m36-2 134-126" strokeWidth="7" />
        <path fill="currentColor" d="M483 103l28-8 31 89-27 10Z" />
        <path d="M534 190l31 90 17 42" strokeWidth="14" />
        <path d="M531 193l31 90" stroke="#98a5ac" strokeWidth="4" />
        <path fill="#e2e8eb" d="M153 309l195-15a34 34 0 1 1 0 68L153 335a13 13 0 0 1 0-26Z" />
        <circle cx="349" cy="328" r="26" fill="currentColor" />
        <path d="M349 328l32 40" stroke="#87949d" strokeWidth="9" />
        <path d="M364 369h35m-104-85h35" strokeWidth="10" />
        <path d="M540 172h93l22-77H523Z" fill="#e4eaed" />
        <path d="M541 113h92m-85 16h79m-75 16h70" strokeWidth="7" strokeDasharray="5 9" />
        <path d="M517 94h144M604 182h18" strokeWidth="9" />
        <path d="m421 236 11-11m-4 14 11-11m-5 14 11-11" strokeWidth="5" />
      </g>
    </svg>
  </aside>
}
