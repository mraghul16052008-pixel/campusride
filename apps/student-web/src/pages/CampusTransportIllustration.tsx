import { useId } from 'react'

export function CampusTransportIllustration() {
  const id = useId()
  const paint = (name: string) => `url(#${id}-${name})`

  return (
    <svg viewBox="0 0 640 450" fill="none" aria-hidden="true" className="public-shuttle-art">
      <defs>
        <linearGradient id={`${id}-stage`} x1="103" y1="107" x2="537" y2="389" gradientUnits="userSpaceOnUse">
          <stop stopColor="#fcfeff" /><stop offset="1" stopColor="#e4edf9" />
        </linearGradient>
        <linearGradient id={`${id}-edge`} x1="135" y1="214" x2="543" y2="359" gradientUnits="userSpaceOnUse">
          <stop stopColor="#cbdcf1" /><stop offset=".55" stopColor="#a9c0df" /><stop offset="1" stopColor="#d9e6f6" />
        </linearGradient>
        <linearGradient id={`${id}-roof`} x1="30" y1="2" x2="191" y2="74" gradientUnits="userSpaceOnUse">
          <stop stopColor="#fff" /><stop offset="1" stopColor="#dceafa" />
        </linearGradient>
        <linearGradient id={`${id}-side`} x1="55" y1="0" x2="125" y2="94" gradientUnits="userSpaceOnUse">
          <stop stopColor="#f9fcff" /><stop offset="1" stopColor="#c5d9f3" />
        </linearGradient>
        <linearGradient id={`${id}-blue`} x1="0" y1="32" x2="180" y2="92" gradientUnits="userSpaceOnUse">
          <stop stopColor="#2369dc" /><stop offset="1" stopColor="#123a94" />
        </linearGradient>
        <linearGradient id={`${id}-glass`} x1="0" y1="12" x2="48" y2="58" gradientUnits="userSpaceOnUse">
          <stop stopColor="#4275a9" /><stop offset="1" stopColor="#142f55" />
        </linearGradient>
        <radialGradient id={`${id}-shadow`}>
          <stop stopColor="#355680" stopOpacity=".3" /><stop offset="1" stopColor="#355680" stopOpacity="0" />
        </radialGradient>
      </defs>

      <ellipse cx="324" cy="345" rx="278" ry="80" fill={paint('shadow')} />
      <path d="M76 219Q65 225 76 233L279 364Q290 371 301 365L590 207Q603 199 592 191L379 68Q368 62 357 68Z" fill={paint('edge')} transform="translate(0 21)" />
      <path d="M71 225v20q0 5 6 9l202 131q11 7 22 1l289-158q8-4 8-12v-18" fill={paint('edge')} />
      <path d="M76 219Q65 225 76 233L279 364Q290 371 301 365L590 207Q603 199 592 191L379 68Q368 62 357 68Z" fill={paint('stage')} stroke="#fff" strokeWidth="2" />

      {/* The three stops sit on the same illustrative route plane. */}
      <path d="M145 211 350 101q16-9 33 1l145 85q16 10 0 20L308 327q-18 10-34-1l-44-28" stroke="#c9dcf5" strokeWidth="30" strokeLinecap="round" />
      <path d="M145 211 350 101q16-9 33 1l145 85q16 10 0 20L308 327q-18 10-34-1l-44-28" stroke="#f7fbff" strokeWidth="23" strokeLinecap="round" />
      <path d="M145 211 350 101q16-9 33 1l145 85q16 10 0 20L308 327q-18 10-34-1l-44-28" stroke="#83a9df" strokeWidth="2" strokeDasharray="6 7" strokeLinecap="round" />

      <g stroke="#a8c3e5" strokeLinejoin="round">
        <path d="m450 160 44-24 32 18-44 25z" fill="#cddff4" />
        <path d="M459 156v-25l24 14v26z" fill="#c2d6ef" /><path d="m483 145 32-17v24l-32 19z" fill="#e4effd" />
        <path d="m457 131 33-18 27 15-34 19z" fill="#fbfdff" />
        <path d="M489 150v11m7-15v11m7-15v11" stroke="#6c95cd" strokeWidth="2" />
      </g>
      <g fill="#d8e9fa" stroke="#b0caea">
        <path d="M112 245v-17l9-17 11 17v17l-10 6z" /><path d="M122 250v-22l10-1" />
        <path d="M402 294v-21l12-20 12 20v21l-12 6z" /><path d="M414 300v-24l12-3" />
      </g>

      <path d="m182 235 153-83 116 65-152 83z" fill="#738eb3" opacity=".18" />
      <ellipse cx="311" cy="232" rx="144" ry="42" transform="rotate(26 311 232)" fill={paint('shadow')} />
      {/* Three projected faces form the shuttle body. */}
      <g transform="matrix(.87 .48 0 1 183 120)">
        <path d="M15 2H190L201 14V82Q201 93 190 93H12Q0 93 0 81V20Q0 7 15 2Z" fill={paint('side')} stroke="#a9c3e5" />
        <path d="M0 52h201v30q0 11-11 11H12Q0 93 0 81Z" fill={paint('blue')} />
        <path d="M0 61h201" stroke="#6ea7f3" strokeOpacity=".75" strokeWidth="2" />
        <path d="M17 15h31v32H14V19q0-4 3-4Zm38 0h34v32H55Zm41 0h34v32H96Zm41 0h34v32h-34Zm41 0h15v32h-15Z" fill={paint('glass')} />
        <path d="M21 19h20m20 0h21m20 0h21m20 0h21" stroke="#a7ccf3" strokeOpacity=".75" strokeWidth="2" strokeLinecap="round" />
        <path d="M141 16v69m29-69v69m-29 0h29" stroke="#183f7e" strokeOpacity=".65" />
        <path d="M81 74h31" stroke="#cfe5ff" strokeWidth="2" strokeLinecap="round" />
        <g fill="#142947" stroke="#0d1f42" strokeWidth="2">
          <circle cx="42" cy="91" r="15" /><circle cx="172" cy="91" r="15" />
        </g>
        <g fill="#b4cbe8"><circle cx="42" cy="91" r="7" /><circle cx="172" cy="91" r="7" /></g>
      </g>
      <g transform="matrix(.87 -.48 .87 .48 357.9 216.5)">
        <path d="M0 0v-186q0-15 12-15h49q13 0 13 14v175L66 0Z" fill={paint('roof')} stroke="#edf6ff" />
        <path d="M18-139h38v51H18z" fill="#b3cae8" /><path d="M21-141h34v49H21z" fill="#eff7ff" stroke="#c6daf1" />
      </g>
      <g transform="matrix(.87 -.48 0 1 357.9 216.5)">
        <path d="M0 0q-4 0-4 7v76q0 10 13 10h52q13 0 13-11V6q0-6-8-6Z" fill={paint('side')} stroke="#b4cbe8" />
        <path d="M-4 52h78v30q0 11-13 11H9Q-4 93-4 83Z" fill="#1e55b7" />
        <path d="M2 16q0-4 4-4h56q5 0 5 5v32H2Z" fill={paint('glass')} />
        <path d="M9 17h47M24 45l17-27" stroke="#a7ccf3" strokeOpacity=".6" strokeWidth="2" />
        <path d="M5 66h12m42 0h9" stroke="#f1f9ff" strokeWidth="5" strokeLinecap="round" />
        <path d="M28 77h19" stroke="#a9c7ee" strokeWidth="3" strokeLinecap="round" />
      </g>

      <g fill="#467fd0" stroke="#fff" strokeWidth="2.5">
        <ellipse cx="145" cy="211" rx="10" ry="7" />
        <ellipse cx="368" cy="102" rx="10" ry="7" />
        <ellipse cx="230" cy="298" rx="10" ry="7" />
      </g>
      <g stroke="#adc7e9" strokeLinecap="round">
        <path d="M81 125h28m-14-14v28M554 115h18m-9-9v18" />
        <path d="M482 346h25m-12-12v24" />
      </g>
    </svg>
  )
}
