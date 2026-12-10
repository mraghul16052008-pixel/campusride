import { BusFront, GraduationCap, MapPin, ShieldCheck, Ticket, UsersRound } from 'lucide-react'
import { useEffect, useId, useRef, type CSSProperties, type ReactNode } from 'react'
import { Link, useLocation, useNavigationType } from 'react-router-dom'

import { accessRoles, accessOrder, accountNavigation, type AccessRole } from '../features/auth/accessRoles'

type Portal = 'student' | 'staff' | 'parent' | 'driver'
type FrameProps = {
  portal?: Portal
  children: ReactNode
  title?: string
  description?: string
}

export function SignInFrame({
  portal,
  children,
  title,
  description = 'Use the email and password approved by your college.',
}: FrameProps) {
  const location = useLocation()
  const navigation = useNavigationType()
  const heading = useRef<HTMLHeadingElement>(null)
  const headingId = useId()
  const gradientId = useId()
  const signingIn = !title
  const current: AccessRole = portal === 'staff' ? 'admin' : portal ?? 'student'
  const previous = (location.state as { accountFrom?: unknown } | null)?.accountFrom
  const previousIndex = navigation === 'POP' ? -1 : accessOrder.findIndex(role => role === previous)
  const currentIndex = accessOrder.indexOf(current)
  const direction = previousIndex < 0 || previousIndex === currentIndex ? 0 : Math.sign(currentIndex - previousIndex)
  const staff = current === 'admin'
  const role = accessRoles[current].title
  const icons = { student: GraduationCap, parent: UsersRound, driver: BusFront, admin: ShieldCheck }
  const Icon = signingIn ? icons[current] : Ticket
  const label = signingIn ? role + ' portal' : staff ? 'Admin account access' : 'CampusRide account access'

  useEffect(() => {
    if (navigation !== 'POP') heading.current?.focus({ preventScroll: true })
  }, [location.pathname, navigation])

  return (
    <div className="cr-auth-grid" data-motion-direction={direction || undefined}>
      <aside className="cr-auth-art" aria-label="About CampusRide">
        <div className="cr-auth-art-copy">
          <span className="cr-auth-pill"><BusFront size={16} aria-hidden="true" /> Campus transport</span>
          <p className="cr-auth-headline">Know your<br />campus ride.</p>
          <p>Routes, pickups and college transport updates in one place.</p>
        </div>
        <div className="cr-auth-map" aria-hidden="true">
          <svg viewBox="0 0 460 270" fill="none" preserveAspectRatio="xMidYMid slice">
            <defs><linearGradient id={gradientId}><stop stopColor="#a5cbfb"/><stop offset="1" stopColor="#0065ce"/></linearGradient></defs>
            <path fill="#e9f0ef" d="M0 26 136 15 126 87 9 117zM318 40l142-5v99l-120-10zM0 199l123-13 41 84H0zM247 221l110-77 103 19v107H245z"/>
            <g stroke="#fefeff" strokeWidth="14">
              <path d="M-25 144 116 105q21-5 42-2l113 19q22 5 50-1l160-28"/>
              <path d="M130-10 119 85q-2 21 10 43l70 152M290 280l15-142q3-22 13-35l75-111"/>
              <path d="M-10 217l149-18m162-19 171 22"/>
            </g>
            <g fill="#d3e0ea"><rect x="25" y="52" width="42" height="22" rx="6"/><rect x="80" y="45" width="24" height="19" rx="5"/><rect x="190" y="58" width="63" height="25" rx="6"/><rect x="343" y="62" width="28" height="18" rx="5"/><rect x="362" y="226" width="66" height="19" rx="5"/></g>
            <path d="M55 194c51-2 80-9 121-32s60-53 104-52c39 0 73 7 122-53" stroke="#ffffff" strokeWidth="12" strokeLinecap="round"/>
            <path className="cr-auth-route" pathLength="1" d="M55 194c51-2 80-9 121-32s60-53 104-52c39 0 73 7 122-53" stroke={'url(#' + gradientId + ')'} strokeWidth="5" strokeLinecap="round"/>
            <circle cx="55" cy="194" r="8" fill="#fff" stroke="#5395de" strokeWidth="2.5"/>
            <circle cx="402" cy="57" r="8" fill="#fff" stroke="#0065ce" strokeWidth="3"/>
          </svg>
          <span className="cr-auth-map-bus"><BusFront size={23} strokeWidth={1.75} /></span>
          <span className="cr-auth-map-tag"><MapPin size={15} /> Campus</span>
        </div>
        <p className="cr-auth-art-caption">Illustrated route · Not live</p>
      </aside>

      <section className="cr-auth-card" key={location.pathname} aria-labelledby={headingId}>
        <span className="cr-auth-icon"><Icon size={25} strokeWidth={1.75} aria-hidden="true" /></span>
        <p className="cr-auth-kicker">{label}</p>
        <h1 id={headingId} ref={heading} tabIndex={-1}>{title ?? role + ' sign in'}</h1>
        {description && <p className="cr-auth-intro">{description}</p>}
        {signingIn && (
          <nav className="cr-auth-switch" aria-label="Sign in as another role">
            <span className="cr-auth-switch-label">Switch role</span>
            <div className="cr-auth-segments cr-auth-role-links" style={{
              '--account-segment': currentIndex,
              '--account-from': previousIndex >= 0 ? previousIndex : currentIndex,
            } as CSSProperties}>
              <span className="cr-auth-slider" aria-hidden="true" />
              {accessOrder.map(key => key === current
                ? <span className="cr-auth-role-chip" aria-current="page" key={key}>{accessRoles[key].title}</span>
                : <Link className="cr-auth-role-chip" key={key} to={accessRoles[key].login} state={accountNavigation(current)} aria-label={accessRoles[key].title + ' sign in'}>
                  {accessRoles[key].title}
                </Link>)}
            </div>
          </nav>
        )}
        <div className="cr-auth-content">{children}</div>
      </section>
    </div>
  )
}
