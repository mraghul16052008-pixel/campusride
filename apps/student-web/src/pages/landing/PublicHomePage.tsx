import { useEffect, useId, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { startLandingMotion } from './landingMotion'
import heroPoster from './shuttle-start.svg'
import { SignInChooser } from './SignInChooser'
import './landing.css'
import './liquidGlass.css'

function HeroMedia() {
  return (
    <div className="hero-visual relative isolate" data-hero-visual>
      <img id="ride" src={heroPoster} width={695} height={458} fetchPriority="high" alt="A campus shuttle traveling along an illustrative route" />
      <div className="hero-3d absolute inset-0" data-hero-3d aria-hidden="true" />
    </div>
  )
}

function FaqItem({ question, answer, defaultOpen = false }: { question: string; answer: string; defaultOpen?: boolean }) {
  const id = useId()
  const [open, setOpen] = useState(defaultOpen)
  return (
    <div className={open ? 'faqitem open' : 'faqitem'}>
      <button type="button" aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)}>
        {question}<span aria-hidden="true"><svg viewBox="0 0 16 16"><path d="m4 6.5 4 4 4-4" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" /></svg></span>
      </button>
      <div id={id} className="answer" inert={!open}><div><p>{answer}</p></div></div>
    </div>
  )
}

type OpenSignIn = (button: HTMLButtonElement) => void

function HeroChapter({ openSignIn }: { openSignIn: OpenSignIn }) {
  return (
<section className="scene" aria-labelledby="hero-title">
<div className="scene-main wrap">
<div className="herotext">
<p className="kicker">Campus transport</p>
<h1 id="hero-title">Know your<br />{' '}campus ride.</h1>
<p className="lead">Find your bus, check your planned pickup, and see changes before you leave.</p>
<div className="actions flex flex-wrap items-center">
<button className="btn" type="button" aria-haspopup="dialog" onClick={(event) => openSignIn(event.currentTarget)}>Sign in <svg aria-hidden="true" width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
<path d="M6 18 18 6M9 6h9v9" />
</svg>
</button>
<Link className="text" to="/create-account">Create account</Link>
<a className="text" href="#journey">How it works ↓</a>
</div>
</div>
<div className="buspanel">
<HeroMedia />
<div className="scene-label">
<span>THE CAMPUS RIDE</span>
<span>ILLUSTRATIVE ROUTE</span>
</div>
<div className="scene-line" aria-hidden="true" />
<div className="phase" aria-hidden="true">
<i />
<span id="phase">01 · Pickup stop</span>
</div>
</div>
</div>
<a className="scene-link" href="#roles">Explore the roles ↓</a>
</section>
  )
}

function RolesChapter() {
  return (
<section id="roles" className="chapter roles" aria-labelledby="roles-title">
<div className="role-track">
<div className="wrap roles-layout">
<div className="role-intro">
<p className="kicker">01 / Explore the roles</p>
<h2 id="roles-title">One ride.<br />{' '}Four views.</h2>
<p className="lead">See what CampusRide puts first for you.</p>
<ol className="role-index" aria-label="Role previews">
<li>
<span>Student</span>
</li>
<li>
<span>Parent</span>
</li>
<li>
<span>Driver</span>
</li>
<li>
<span>Admin</span>
</li>
</ol>
<p className="role-scroll-hint" aria-hidden="true">
<span>↓</span> Scroll to explore all four roles</p>
</div>
<div className="role-space">
<div className="stack">
<div className="plane p1" aria-hidden="true" />
<div className="plane p2" aria-hidden="true" />
<div className="role-cards">
<article className="role-card" aria-labelledby="role-0">
<div className="cardhead">
<span id="role-0">Student</span>
<span>01 / 04</span>
</div>
<h3>Find your next pickup.</h3>
<p>Check your assigned route, planned pickup stop, and transport notices.</p>
<div className="cardtail" aria-hidden="true" />
</article>
<article className="role-card" aria-labelledby="role-1">
<div className="cardhead">
<span id="role-1">Parent</span>
<span>02 / 04</span>
</div>
<h3>See the linked rider’s plan.</h3>
<p>Keep track of a linked student’s planned pickup and route notices.</p>
<div className="cardtail" aria-hidden="true" />
</article>
<article className="role-card" aria-labelledby="role-2">
<div className="cardhead">
<span id="role-2">Driver</span>
<span>03 / 04</span>
</div>
<h3>Start with your assigned trip.</h3>
<p>Review the route, stops, and rider roster for your assigned trips.</p>
<div className="cardtail" aria-hidden="true" />
</article>
<article className="role-card" aria-labelledby="role-3">
<div className="cardhead">
<span id="role-3">Admin</span>
<span>04 / 04</span>
</div>
<h3>See the day’s trips.</h3>
<p>Review routes, planned trips, exceptions, and assignments.</p>
<div className="cardtail" aria-hidden="true" />
</article>
</div>
</div>
</div>
</div>
</div>
</section>
  )
}

function JourneyChapter() {
  return (
<section id="journey" className="journey-atlas wrap" aria-labelledby="journey-title">
<div className="atlas-title">
<p className="kicker">02 / How it works</p>
<h2 id="journey-title">From pickup<br />{' '}to campus.</h2>
<p className="lead">Follow an example trip, from finding your stop to getting to campus.</p>
</div>
<div className="trip-story">
<div className="atlas-layout trip-card">
<header className="trip-card-head">
<span className="trip-card-icon" aria-hidden="true">
<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round"><circle cx="6" cy="18" r="2"/><circle cx="18" cy="6" r="2"/><path d="M8 18h7a3 3 0 0 0 0-6H9a3 3 0 0 1 0-6h7"/></svg>
</span>
<div><h3>Campus shuttle</h3><p>Pickup to campus</p></div>
<span className="trip-card-badge">Illustrated route <span aria-hidden="true">·</span> Not live</span>
</header>
<div className="atlas-visual">
<div className="atlas-board" aria-hidden="true">
<svg viewBox="0 0 680 380" aria-hidden="true" className="atlas-svg">
<defs>
<pattern id="atlas-grid" width="37" height="25" patternUnits="userSpaceOnUse" patternTransform="skewX(-33)">
<path d="M0 0H37M0 0V25" fill="none" stroke="#cbdcf4" />
</pattern>
<linearGradient id="atlas-ground" x2="0" y2="1">
<stop stopColor="#eaf3ff" />
<stop offset="1" stopColor="#dce9ff" />
</linearGradient>
</defs>
<path d="M28 241 433 29 652 142 241 363Z" fill="url(#atlas-ground)" stroke="#c6d9f6" />
<path d="M28 241 433 29 652 142 241 363Z" fill="url(#atlas-grid)" opacity=".83" />
<g>
<path d="M86 176l82 -37 55 18.5 -82 37z" fill="#f9fcff" />
<path d="M86 176l55 18.5 0 22 -55 -18.5z" fill="#b9cce9" />
<path d="M141 194.5l82 -37 0 22 -82 37z" fill="#d6e3f5" />
</g>
<g>
<path d="M151 142l87 -39 43 19.5 -87 39z" fill="#fff" />
<path d="M151 142l43 19.5 0 31 -43 -19.5z" fill="#b9cce9" />
<path d="M194 161.5l87 -39 0 31 -87 39z" fill="#d6e3f5" />
</g>
<g>
<path d="M248 117l78 -35 51 17.5 -78 35z" fill="#f9fcff" />
<path d="M248 117l51 17.5 0 37 -51 -17.5z" fill="#b9cce9" />
<path d="M299 134.5l78 -35 0 37 -78 35z" fill="#d6e3f5" />
</g>
<g>
<path d="M283 88l46 -21 31 10.5 -46 21z" fill="#fff" />
<path d="M283 88l31 10.5 0 23 -31 -10.5z" fill="#b9cce9" />
<path d="M314 98.5l46 -21 0 23 -46 21z" fill="#d6e3f5" />
</g>
<g>
<path d="M437 78l55 -25 44 12.5 -55 25z" fill="#fff" />
<path d="M437 78l44 12.5 0 38 -44 -12.5z" fill="#b9cce9" />
<path d="M481 90.5l55 -25 0 38 -55 25z" fill="#d6e3f5" />
</g>
<g>
<path d="M504 56l54 -24 54 12.0 -54 24z" fill="#fafdff" />
<path d="M504 56l54 12.0 0 36 -54 -12.0z" fill="#b9cce9" />
<path d="M558 68.0l54 -24 0 36 -54 24z" fill="#d6e3f5" />
</g>
<g>
<path d="M318 268l113 -50 60 25.0 -113 50z" fill="#f9fcff" />
<path d="M318 268l60 25.0 0 23 -60 -25.0z" fill="#b9cce9" />
<path d="M378 293.0l113 -50 0 23 -113 50z" fill="#d6e3f5" />
</g>
<g>
<path d="M445 272l75 -34 55 17.0 -75 34z" fill="#fff" />
<path d="M445 272l55 17.0 0 38 -55 -17.0z" fill="#b9cce9" />
<path d="M500 289.0l75 -34 0 38 -75 34z" fill="#d6e3f5" />
</g>
<g>
<path d="M513 222l76 -34 58 17.0 -76 34z" fill="#fafcff" />
<path d="M513 222l58 17.0 0 30 -58 -17.0z" fill="#b9cce9" />
<path d="M571 239.0l76 -34 0 30 -76 34z" fill="#d6e3f5" />
</g>
<g>
<path d="M557 183l59 -27 49 13.5 -59 27z" fill="#f7fbff" />
<path d="M557 183l49 13.5 0 24 -49 -13.5z" fill="#b9cce9" />
<path d="M606 196.5l59 -27 0 24 -59 27z" fill="#d6e3f5" />
</g>
<g>
<path d="M126 323l75 -35 63 17.5 -75 35z" fill="#fafdff" />
<path d="M126 323l63 17.5 0 21 -63 -17.5z" fill="#b9cce9" />
<path d="M189 340.5l75 -35 0 21 -75 35z" fill="#d6e3f5" />
</g>
<path d="M113 249H201Q227 249 250 233L335 174Q358 158 381 158H456Q476 158 493 145L572 86" fill="none" stroke="#b5cef8" strokeWidth="20" strokeLinecap="round" />
<path d="M113 249H201Q227 249 250 233L335 174Q358 158 381 158H456Q476 158 493 145L572 86" id="atlas-route" pathLength="1" fill="none" stroke="#245ce4" strokeWidth="7" strokeLinecap="round" strokeDasharray="1" />
<g className="atlas-pin" data-pin="0" transform="translate(113 249)">
<circle r="17" className="pin-halo" />
<circle r="11" className="pin-core" />
<text y="4" textAnchor="middle">1</text>
</g>
<g className="atlas-pin" data-pin="1" transform="translate(335 174)">
<circle r="17" className="pin-halo" />
<circle r="11" className="pin-core" />
<text y="4" textAnchor="middle">2</text>
</g>
<g className="atlas-pin" data-pin="2" transform="translate(572 86)">
<circle r="17" className="pin-halo" />
<circle r="11" className="pin-core" />
<text y="4" textAnchor="middle">3</text>
</g>
<g id="atlas-shuttle" aria-hidden="true" opacity="0">
<rect x="-16" y="-8" width="32" height="16" rx="6" fill="#2055d9" stroke="#fff" strokeWidth="2" />
<path d="M3 -4H10V4H3zM-9 -4H-1V4H-9z" fill="#d7e7ff" />
</g>
</svg>
<div className="atlas-status">
<span className="trip-map-dot" aria-hidden="true" />
<strong id="atlas-label">Pickup to campus</strong>
</div>
</div>
</div>
<ol className="atlas-steps" aria-label="Three steps from pickup to campus">
<li className="atlas-step">
<span className="atlas-num" aria-hidden="true">1</span>
<div className="atlas-card">
<p className="atlas-tag">Pickup</p>
<h4>Know where to wait.</h4>
<p className="atlas-copy">Find your assigned stop and planned pickup time.</p>
</div>
</li>
<li className="atlas-step">
<span className="atlas-num" aria-hidden="true">2</span>
<div className="atlas-card">
<p className="atlas-tag">On the route</p>
<h4>Follow your bus route.</h4>
<p className="atlas-copy">See the stops on your route and check transport notices.</p>
</div>
</li>
<li className="atlas-step">
<span className="atlas-num" aria-hidden="true">3</span>
<div className="atlas-card">
<p className="atlas-tag">Campus</p>
<h4>Know where to get off.</h4>
<p className="atlas-copy">Check your drop-off stop before the trip.</p>
</div>
</li>
</ol>
</div>
</div>
</section>
  )
}

function SupportChapter() {
  return (
<section id="help" className="help chapter" aria-labelledby="help-title">
<div className="wrap helpgrid">
<div className="support-intro">
<p className="kicker">03 / Transport support</p>
<h2 id="help-title">Good to know<br />{' '}before you go.</h2>
<p className="lead">Find quick answers about accounts, pickup times, and route changes.</p>
<div className="support-note">
<span aria-hidden="true">
<svg viewBox="0 0 24 24" width="25" height="25">
<path d="M4 12a8 8 0 0 1 16 0v4a3 3 0 0 1-3 3h-4M4 12v4a2 2 0 0 0 2 2h1v-6H4Zm16 0h-3v6h1a2 2 0 0 0 2-2v-4Z" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" />
</svg>
</span>
<div>
<strong>Need help with your account or route?</strong>
<p>Start with your college transport office.</p>
</div>
</div>
</div>
<div className="faq">
<FaqItem question="Who can sign in?" answer="Use the CampusRide account issued by your college. Contact the transport office if you need access." defaultOpen />
<FaqItem question="Where do I find my pickup time?" answer="Look for the planned time alongside your assigned stop after signing in." />
<FaqItem question="What if my route changes?" answer="Check the latest transport notices before heading to your stop." />
<FaqItem question="Can I track the bus live?" answer="Live GPS tracking isn’t available in this release. The map on this page is an illustration. After signing in, you can see your assigned route and planned pickup time." />
<FaqItem question="Who can help with an assignment?" answer="Contact your college transport office for route and account support." />
</div>
</div>
</section>
  )
}

function ArrivalChapter({ openSignIn }: { openSignIn: OpenSignIn }) {
  return (
<section className="wrap end arrival" id="access" aria-labelledby="arrival-title">
<div className="arrival-text relative z-10">
<p className="kicker">04 / Ready to ride</p>
<h2 id="arrival-title">See your next ride.</h2>
<p>Use your college account to check your route and planned pickup.</p>
<div id="portals" className="actions flex flex-wrap items-center">
<button className="subbtn signin-entry" type="button" aria-haspopup="dialog" onClick={(event) => openSignIn(event.currentTarget)}>Sign in <span aria-hidden="true">↗</span></button>
<Link className="subbtn" to="/login">Student sign in <span aria-hidden="true">↗</span>
</Link>
<Link className="subbtn staff-entry" to="/staff/login">Admin sign in <span aria-hidden="true">↗</span>
</Link>
</div>
</div>
<div className="arrival-art" aria-hidden="true">
<div className="arrival-pass">
<div className="pass-top">
<span>CampusRide</span>
<span>JOURNEY PASS</span>
</div>
<svg viewBox="0 0 350 102">
<path d="M28 72H99C148 72 142 30 197 30H318" fill="none" stroke="#ffffff3d" strokeWidth="9" strokeLinecap="round" />
<path className="arrival-ink" d="M28 72H99C148 72 142 30 197 30H318" pathLength="1" fill="none" stroke="#f0f6ff" strokeWidth="3" strokeLinecap="round" strokeDasharray="1" />
<circle cx="28" cy="72" r="8" fill="#bed4ff" stroke="white" strokeWidth="2" />
<circle className="arrival-pin" cx="318" cy="30" r="11" fill="#fff" />
<path d="m315 30 2 2 5-5" stroke="#2050c5" strokeWidth="1.5" fill="none" strokeLinecap="round" />
</svg>
<div className="pass-bottom">
<span>PICKUP</span>
<span>CAMPUS</span>
</div>
</div>
</div>
</section>
  )
}

export function PublicHomePage() {
  const root = useRef<HTMLDivElement>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const opener = useRef<HTMLButtonElement | null>(null)
  function openSignIn(button: HTMLButtonElement) {
    if (dialog.current && !dialog.current.open) {
      opener.current = button
      dialog.current.showModal()
    }
  }
  function restoreFocus() {
    opener.current?.focus({ preventScroll: true })
    opener.current = null
  }
  useEffect(() => root.current ? startLandingMotion(root.current) : undefined, [])
  return (
    <div id="top" className="cr-landing min-h-screen" ref={root}>
      <a className="skip" href="#main-content">Skip to main content</a>
<header className="navshell">
<nav className="wrap flex items-center" aria-label="Main">
<a className="mark" href="#top">
<svg viewBox="0 0 36 36" aria-hidden="true">
<rect width="36" height="36" rx="10" fill="#235be2" />
<path d="m9 23 6-8 5 4 7-7" fill="none" stroke="white" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
<circle cx="9" cy="23" r="2" fill="white" />
<circle cx="27" cy="12" r="2" fill="white" />
</svg>CampusRide</a>
<div className="navright ml-auto flex items-center">
<a href="#roles">Roles</a>
<a href="#journey">How it works</a>
<button className="btn" type="button" aria-haspopup="dialog" onClick={(event) => openSignIn(event.currentTarget)}>Sign in</button>
</div>
</nav>
<div className="meter" aria-hidden="true" />
</header>
<main id="main-content" tabIndex={-1}>
<HeroChapter openSignIn={openSignIn} />
<div className="handoff" data-route="roles" aria-hidden="true">
<svg viewBox="0 0 1000 160" preserveAspectRatio="none">
<path className="under" d="M 835 0 C 835 59 730 76 535 76 S 157 100 157 160" />
<path className="track" d="M 835 0 C 835 59 730 76 535 76 S 157 100 157 160" pathLength="1" strokeDasharray="1" strokeDashoffset="0" />
<circle className="pulse" cx="835" cy="1" r="5" />
</svg>
<span className="handoff-label">Next · Roles</span>
</div>
<RolesChapter />
<div className="handoff" data-route="trip" aria-hidden="true">
<svg viewBox="0 0 1000 160" preserveAspectRatio="none">
<path className="under" d="M 151 0 C 151 66 345 76 536 76 S 828 100 828 160" />
<path className="track" d="M 151 0 C 151 66 345 76 536 76 S 828 100 828 160" pathLength="1" strokeDasharray="1" strokeDashoffset="0" />
<circle className="pulse" cx="151" cy="1" r="5" />
</svg>
<span className="handoff-label">Next · The trip</span>
</div>
<JourneyChapter />
<div className="handoff" data-route="help" aria-hidden="true">
<svg viewBox="0 0 1000 160" preserveAspectRatio="none">
<path className="under" d="M 835 0 C 835 59 730 76 535 76 S 157 100 157 160" />
<path className="track" d="M 835 0 C 835 59 730 76 535 76 S 157 100 157 160" pathLength="1" strokeDasharray="1" strokeDashoffset="0" />
<circle className="pulse" cx="835" cy="1" r="5" />
</svg>
<span className="handoff-label">Next · Support</span>
</div>
<SupportChapter />
<div className="handoff" data-route="finish" aria-hidden="true">
<svg viewBox="0 0 1000 160" preserveAspectRatio="none">
<path className="under" d="M 151 0 C 151 66 345 76 536 76 S 828 100 828 160" />
<path className="track" d="M 151 0 C 151 66 345 76 536 76 S 828 100 828 160" pathLength="1" strokeDasharray="1" strokeDashoffset="0" />
<circle className="pulse" cx="151" cy="1" r="5" />
</svg>
<span className="handoff-label">Next · Sign in</span>
</div>
<ArrivalChapter openSignIn={openSignIn} />
<footer className="wrap foot flex flex-wrap items-center">
<a href="#top">CampusRide</a>
<span>Campus transport</span>
<a href="#help">Transport support</a>
</footer>
</main>
      <SignInChooser dialogRef={dialog} onClose={restoreFocus} onNavigate={() => { opener.current = null; dialog.current?.close() }} />
    </div>
  )
}
