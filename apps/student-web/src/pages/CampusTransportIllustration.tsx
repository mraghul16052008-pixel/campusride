import { useId } from 'react'

export function CampusTransportIllustration() {
  const gridId = useId()

  return (
    <svg viewBox="0 0 600 520" fill="none" aria-hidden="true" className="block h-auto w-full">
      <defs>
        <pattern id={gridId} width="20" height="20" patternUnits="userSpaceOnUse">
          <circle cx="1" cy="1" r="1" className="fill-control opacity-35" />
        </pattern>
      </defs>

      <path d="M35 35h530v445H35z" fill={`url(#${gridId})`} />
      <path d="M38 387h524M76 405h430" className="stroke-line" strokeWidth="1.5" />
      <path
        d="M39 108h39a33 33 0 0 1 33 33v48m444 65v57c0 67-45 111-109 111H257l-47 33H91"
        className="stroke-brand"
        strokeWidth="2.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <g className="fill-surface stroke-brand" strokeWidth="2">
        <circle cx="39" cy="108" r="5" />
        <circle cx="111" cy="189" r="5" />
        <circle cx="555" cy="254" r="5" />
        <circle cx="446" cy="422" r="5" />
        <circle cx="91" cy="455" r="5" />
      </g>

      {/* Campus entrance and the buildings behind the bus. */}
      <g className="fill-panel stroke-control" strokeWidth="1.6" strokeLinejoin="round">
        <path d="M111 284V161h119v123zM365 284V161h123v123z" />
        <path d="M103 161l18-18h100l17 18zM357 161l18-18h104l17 18z" />
        <path d="M215 285V124l82-43 83 43v161z" />
        <path d="M207 126l90-49 91 49-6 11-85-44-84 44z" className="fill-elevated" />
        <path d="M262 284v-76a35 35 0 0 1 70 0v76z" className="fill-surface" />
        <path d="M273 284v-76a24 24 0 0 1 48 0v76z" className="fill-canvas" />
        <path d="M287 140a10 10 0 0 1 20 0v13h-20z" className="fill-surface" />
      </g>
      <g className="fill-surface stroke-control" strokeWidth="1.3">
        <path d="M130 177h23v28h-23zM177 177h23v28h-23zM130 223h23v28h-23zM177 223h23v28h-23z" />
        <path d="M399 177h23v28h-23zM446 177h23v28h-23zM399 223h23v28h-23zM446 223h23v28h-23z" />
        <path d="M141 177v28m47-28v28m222-28v28m47-28v28" />
      </g>
      <g className="fill-surface stroke-secondary" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <path d="M78 313c-18 0-22-16-17-27 2-5 5-7 6-13 2-13 18-20 25-9 5 6 4 11 10 17 11 14 1 32-15 32z" />
        <path d="M83 296v35m0-25 10-9" />
        <path d="M516 290c-14 0-22-14-17-26 3-8 9-10 9-20 0-9 6-17 15-16 9 0 14 7 15 15 1 10 6 14 8 22 3 14-6 25-20 25z" />
        <path d="M523 269v49m0-38 9-8" />
      </g>

      {/* Campus shuttle in side elevation. */}
      <path d="M103 382h405" className="stroke-control opacity-45" strokeWidth="1.5" strokeLinecap="round" />
      <path
        d="M103 348v-76c0-18 12-29 30-29h320c13 0 23 6 32 17l26 35c6 8 9 16 9 25v28c0 9-7 16-16 16H119c-9 0-16-7-16-16z"
        className="fill-panel stroke-secondary"
        strokeWidth="2.5"
      />
      <path d="M132 244h319c15 0 23 5 30 14H107c5-9 13-14 25-14z" className="fill-elevated stroke-secondary" strokeWidth="1.7" />
      <path d="M109 320h406v6H109z" className="fill-brand" />
      <g className="fill-surface stroke-control" strokeWidth="1.5" strokeLinejoin="round">
        <path d="M126 269h48v36h-48zM184 269h48v36h-48zM242 269h48v36h-48zM300 269h48v36h-48z" />
        <path d="M362 269h56v78h-56z" />
        <path d="M430 269h37c4 0 8 2 11 6l21 30h-69z" />
        <path d="M390 269v78m-28-30h56" />
      </g>
      <g className="stroke-secondary" strokeWidth="1.5" strokeLinecap="round">
        <path d="M133 298l18-22m41 22 18-22m41 22 18-22m40 22 18-22m112 21 14-18" className="opacity-45" />
        <path d="M382 329h2m13 0h2m72 8h20m-20 6h14m-352-5h24m-24 6h16" />
      </g>
      <rect x="505" y="330" width="15" height="10" rx="3" className="fill-selected stroke-brand" strokeWidth="1.5" />
      <path d="M108 350h46m60 0h232m60 0h10" className="stroke-control" strokeWidth="1.5" />
      <g className="fill-canvas stroke-secondary" strokeWidth="2">
        <circle cx="184" cy="358" r="24" />
        <circle cx="476" cy="358" r="24" />
      </g>
      <g className="fill-elevated stroke-control" strokeWidth="1.5">
        <circle cx="184" cy="358" r="12" />
        <circle cx="476" cy="358" r="12" />
      </g>
      <g className="fill-control">
        <circle cx="184" cy="358" r="3" />
        <circle cx="476" cy="358" r="3" />
      </g>
    </svg>
  )
}
