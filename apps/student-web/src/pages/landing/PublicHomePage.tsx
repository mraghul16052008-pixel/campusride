import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigationType } from 'react-router-dom'
import { ArrowRight, BusFront, ChevronDown, Clock3, KeyRound, LifeBuoy, MapPin, Smartphone, TicketCheck } from 'lucide-react'
import { startLandingMotion } from './landingMotion'
import heroPoster from './shuttle-start.webp'
import nextRidePreview from './student-next-ride-preview.webp'
import { AccessMotionLink } from '../../features/auth/AccessMotionLink'
import { readAccessMotion } from '../../features/auth/accessRoles'
import { SignInChooser } from './SignInChooser'
import './landing.css'
import './liquidGlass.css'

function HeroMedia() {
  return (
    <div className="hero-visual relative isolate" data-hero-visual>
      <img id="ride" src={heroPoster} width={695} height={466} fetchPriority="high" alt="A campus shuttle traveling along an illustrative route" />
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
<AccessMotionLink className="text" to="/create-account">Create account</AccessMotionLink>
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
<p className="lead">Follow the route to see what to check before you leave.</p>
</div>
<div className="atlas-layout">
<div className="atlas-visual">
<div className="atlas-board" aria-hidden="true">
<div className="atlas-header">
<span>
<i /> ROUTE OVERVIEW</span>
<span>ILLUSTRATED JOURNEY</span>
</div>
<svg viewBox="0 0 680 380" aria-hidden="true" className="atlas-svg">
<defs>
<linearGradient id="atlas-land" x2="0" y2="1">
<stop stopColor="#f6f5ef" />
<stop offset="1" stopColor="#eeeee7" />
</linearGradient>
<linearGradient id="atlas-water" x1="0" x2="1" y1="0" y2="1">
<stop stopColor="#dceef4" />
<stop offset="1" stopColor="#cde6ee" />
</linearGradient>
<g id="atlas-streets" fill="none" strokeLinecap="round" strokeLinejoin="round">
<path d="M-34 250H201Q227 250 250 233L335 174Q358 158 381 158H456Q476 158 493 145L589 73Q615 53 640 53H710" />
<path d="M-20 83H169Q191 83 208 68L297-9M169 83Q190 83 201 96L255 158" />
<path d="M-20 165H123Q155 165 177 148L239 105Q253 95 272 95H400Q416 95 430 83L531-6" />
<path d="M117-19V78Q117 91 111 105L57 222Q52 233 52 249V409" />
<path d="M302-22V54Q302 78 313 94L362 164" />
<path d="M391 158L444 220Q455 233 473 233H705" />
<path d="M464 231V309Q464 341 491 353L567 395" />
<path d="M225 250V313Q225 334 208 345L152 394" />
<path d="M52 307H145Q165 307 174 319L201 351" />
<path d="M225 308H306Q326 308 343 292L420 221Q431 210 448 210H546Q558 210 565 199L635 53" />
<path d="M630 232L655 301Q661 321 683 329L713 338" />
</g>
<filter id="atlas-pill-shadow" x="-.2" y="-.5" width="1.4" height="2">
<feDropShadow dx="0" dy="1.5" stdDeviation="2.5" floodColor="#32425c" floodOpacity=".13" />
</filter>
</defs>
<path d="M0 0H680V380H0Z" fill="url(#atlas-land)" />
{/* Campus lawns and water sit below the complete street network. */}
<g fill="#e0e9d9" stroke="#d7e3d0">
<path d="M7 12h90v55H7zM176 97l-49 12-22 44h30l54-38zM67 270h91v21H67z" />
<path d="M94 323h53q15 0 23 14l17 24-18 19H70v-38q0-19 24-19z" fill="#d9e7d4" />
<path d="M265 208l58-40-22-32h-46l-33 32v34z" />
<path d="M358 301l62-56 23 10v47q0 12-13 18l-58 18z" fill="#e4ebd9" />
<path d="M480 253h137l22 47-42 16-45-9-43 7-29-16z" fill="#dce8d9" />
<path d="M559 109l39-32 21-7-50 100-25-13z" fill="#e3e9d7" />
<path d="M591 12h88v29h-86l-32 10zM408 51l20-45h69l-40 45z" />
</g>
<path d="M679 307q-25 11-53 20-35 11-66 5-42-9-72 8-32 19-56 18-20-1-44-8-33-7-63 30h355z" fill="#d9e9da" />
<path d="M681 326q-29 13-59 20-32 8-62 1-35-8-65 10-28 16-54 15-24-1-49-7-20-5-40 15h329z" fill="url(#atlas-water)" />
<path d="M418 367q-34-6-52 5m202-19q46 11 110-19" fill="none" stroke="#e5f4f6" strokeWidth="1.5" />
{/* Layered strokes give streets a quiet casing, not a 3D block grid. */}
<use href="#atlas-streets" stroke="#e1ded3" strokeWidth="11" />
<use href="#atlas-streets" stroke="#fffdf8" strokeWidth="8" />
<g fill="none" stroke="#f8fbf4" strokeWidth="1.9" strokeLinecap="round" opacity=".95">
<path d="M77 349q22-16 47 5t40-5M106 340v27M267 157l43 36M382 325l46-47M489 274q50-10 115-7M518 301q38-22 97-4M562 133l38-37M17 47l68-18" />
</g>
{/* Low-contrast footprints distinguish landmarks without competing with the route. */}
<g fill="#fdfcf7" stroke="#dfded5" strokeWidth="1.4" strokeLinejoin="round">
<path d="M17 102h35v20h-35zM58 99h28v24H58zM10 134h35v17H10zM48 178h20l-10 24H38zM76 183h23l-11 26H67zM90 219h25v14H90z" />
<path d="M132 23h31v21h-31zM170 22h28v20h-28zM139 52h22v15h-22zM239 45l19-14 15 20-19 14zM269 21l20-16 9 12-21 19zM332 22h47v18h-47zM333 47h28v22h-28zM371 48h28v20h-28z" />
<path d="M112 185h35v19h-35zM152 183h39v17h-39zM121 215h53v17h-53zM179 212h20v23h-20zM194 164l22-18 10 13-23 18zM144 263h26v16h-26zM178 266h27v22h-27z" />
<path d="M270 111h28v17h-28zM340 114h22v18h-22zM366 104h39v18h-39zM383 125h47v16h-47zM444 113l28-20 12 15-28 22z" />
<path d="M524 48l27-20 20 27-20 15-8-11-8 6zM533 81l-14 11-11-13 14-11zM584 65l19-14 10 12-20 14z" />
<path d="M250 269h45v21h-45zM303 261h24v19h-24zM265 321h51v22h-51zM337 312l22-13 11 15-22 16zM359 248l24-23 14 14-25 22zM306 230l23-17 12 15-23 17z" />
<path d="M491 171h33v18h-33zM518 194h25v12h-25zM581 181h41v23h-41zM634 175h29v18h-29zM602 136l13-25 19 9-13 25zM635 108h34v24h-34z" />
<path d="M491 216h31v10h-31zM579 214h25v13h-25zM614 211h39v16h-39zM651 252h22v29h-12z" />
<path d="M246 344h30v21h-30zM295 352h24v14h-24zM8 269h25v18H8zM16 316h22v25H16zM7 349h30v22H7z" />
</g>
<g fill="#a8c4a8" opacity=".67">
<circle cx="22" cy="31" r="4" /><circle cx="32" cy="28" r="3" /><circle cx="72" cy="42" r="4" />
<circle cx="94" cy="338" r="4" /><circle cx="144" cy="358" r="5" /><circle cx="155" cy="353" r="3" />
<circle cx="254" cy="178" r="4" /><circle cx="282" cy="165" r="4" /><circle cx="297" cy="172" r="3" />
<circle cx="413" cy="294" r="5" /><circle cx="424" cy="287" r="3" /><circle cx="431" cy="311" r="4" />
<circle cx="493" cy="286" r="4" /><circle cx="507" cy="289" r="3" /><circle cx="601" cy="281" r="5" />
<circle cx="609" cy="286" r="3" /><circle cx="562" cy="302" r="3" /><circle cx="545" cy="311" r="4" />
<circle cx="577" cy="131" r="3" /><circle cx="589" cy="109" r="4" /><circle cx="633" cy="20" r="4" />
</g>
<g fill="#637869" fontFamily="system-ui, sans-serif" fontSize="10" fontWeight="620" letterSpacing=".9" textAnchor="middle">
<text x="119" y="374">SPORTS FIELD</text>
<text x="542" y="290">CAMPUS GREEN</text>
</g>
<g fill="#8a999d" fontFamily="system-ui, sans-serif" fontSize="9" fontWeight="600" textAnchor="middle" letterSpacing=".65">
<text x="105" y="90">GARDEN ROAD</text>
<text x="486" y="241">COLLEGE AVENUE</text>
</g>
<path d="M113 249H201Q227 249 250 233L335 174Q358 158 381 158H456Q476 158 493 145L572 86" fill="none" stroke="#fff" strokeWidth="14" strokeLinecap="round" />
<path d="M113 249H201Q227 249 250 233L335 174Q358 158 381 158H456Q476 158 493 145L572 86" fill="none" stroke="#9cbcf4" strokeWidth="9" strokeLinecap="round" />
<path d="M113 249H201Q227 249 250 233L335 174Q358 158 381 158H456Q476 158 493 145L572 86" fill="none" stroke="#1765dd" strokeWidth="6" strokeLinecap="round" id="atlas-route" pathLength="1" strokeDasharray="1" />
<g fill="#fffffc" stroke="#dfe2db" filter="url(#atlas-pill-shadow)">
<rect x="70" y="268" width="87" height="24" rx="12" />
<rect x="277" y="191" width="116" height="24" rx="12" />
<rect x="536" y="99" width="100" height="24" rx="12" />
</g>
<g fill="#344359" fontFamily="system-ui, sans-serif" fontSize="12" fontWeight="650" textAnchor="middle">
<text x="113.5" y="284">West gate</text>
<text x="335" y="207">Student centre</text>
<text x="586" y="115">Main campus</text>
</g>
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
<g id="atlas-shuttle" aria-hidden="true">
<rect x="-16" y="-8" width="32" height="16" rx="6" fill="#2055d9" stroke="#fff" strokeWidth="2" />
<path d="M3 -4H10V4H3zM-9 -4H-1V4H-9z" fill="#d7e7ff" />
</g>
</svg>
<div className="atlas-status">
<strong id="atlas-label">Pickup stop</strong>
<span className="sample">Illustrated · Not live</span>
<ol className="trip-progress" aria-hidden="true"><li data-active>Pickup</li><li>On route</li><li>Campus</li></ol>
</div>
</div>
</div>
<ol className="atlas-steps grid list-none" aria-label="Before your trip">
<li className="atlas-step">
<div className="atlas-card">
<span className="atlas-num">01</span>
<p className="atlas-tag">The route</p>
<h3>Find your assigned route.</h3>
<p className="atlas-copy">See which campus bus serves your stop before planning when to leave.</p>
<small>Assigned bus · Route overview</small>
</div>
</li>
<li className="atlas-step">
<div className="atlas-card">
<span className="atlas-num">02</span>
<p className="atlas-tag">The pickup</p>
<h3>Know when to be at your stop.</h3>
<p className="atlas-copy">Check your assigned stop and its planned pickup time in one place.</p>
<small>Assigned stop · Planned time</small>
</div>
</li>
<li className="atlas-step">
<div className="atlas-card">
<span className="atlas-num">03</span>
<p className="atlas-tag">Before you leave</p>
<h3>Check for transport notices.</h3>
<p className="atlas-copy">Review updates from your college transport office so you know if your route or pickup plan has changed.</p>
<small>Route changes · Transport notices</small>
</div>
</li>
</ol>
</div>
<figure className="landing-product" data-chapter-enter>
<figcaption>
<p className="kicker">Inside CampusRide</p>
<h3>See your next ride at a glance.</h3>
<p>Before you leave, check the details that matter on your Student dashboard.</p>
<ul className="landing-ride-cues">
<li><Clock3 aria-hidden="true" /> When to be at your stop</li>
<li><MapPin aria-hidden="true" /> Where to wait</li>
<li><BusFront aria-hidden="true" /> Which bus to look for</li>
</ul>
</figcaption>
<div className="landing-product-shot" data-chapter-enter="detail">
<div className="landing-shot-caption">
<span><span className="landing-shot-icon"><BusFront aria-hidden="true" /></span> Student dashboard</span>
<span className="landing-example">Example data</span>
</div>
<img src={nextRidePreview} width={684} height={378} loading="lazy" decoding="async" alt="Example Student dashboard showing the next ride: West Loop, Bus 04, planned pickup at Library gate at 08:20." />
</div>
</figure>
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
<Link className="landing-inline-link" to="/support">Find transport help <ArrowRight size={15} aria-hidden="true" /></Link>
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
<p className="kicker">04 / Account access</p>
<h2 id="arrival-title">Get access to CampusRide.</h2>
<p>Your college transport office issues CampusRide invites.</p>
<div id="portals" className="landing-access-options">
<div className="landing-access-option" data-chapter-enter>
<span className="landing-action-icon"><KeyRound aria-hidden="true" /></span>
<div><h3>Already have an account?</h3><p>Pick your role to sign in.</p></div>
<button className="subbtn signin-entry" type="button" aria-haspopup="dialog" onClick={(event) => openSignIn(event.currentTarget)}>Sign in</button>
</div>
<div className="landing-access-option" data-chapter-enter="detail">
<span className="landing-action-icon"><TicketCheck aria-hidden="true" /></span>
<div><h3>Have a college invite?</h3><p>Set up your account with it.</p></div>
<AccessMotionLink className="subbtn" to="/create-account">Create account</AccessMotionLink>
</div>
</div>
<div className="landing-access-links">
<AccessMotionLink to="/login">Student sign in</AccessMotionLink>
<AccessMotionLink to="/staff/login">Admin sign in</AccessMotionLink>
</div>
<p className="landing-access-help"><LifeBuoy size={17} aria-hidden="true" /><span>No invite? Ask your college transport office. <Link to="/support">Get account help</Link></span></p>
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

const mobilePlatforms = [
  { name: 'Android', store: 'Google Play', browser: 'Chrome', steps: ['Open the Chrome menu.', 'Under “Install and create shortcut,” choose “Create shortcut.”', 'Tap Add.'], guide: 'https://support.google.com/chrome/answer/15085120?co=GENIE.Platform%3DAndroid&hl=en-li' },
  { name: 'iPhone', store: 'App Store', browser: 'Safari', steps: ['Open Share in Safari.', 'Choose “Add to Home Screen.”', 'Tap Add.'], guide: 'https://support.apple.com/guide/iphone/bookmark-a-website-iph42ab2f3a7/ios' },
]

function MobileChapter() {
  return (
    <section id="mobile" className="wrap landing-mobile" aria-labelledby="mobile-title">
      <div className="landing-mobile-copy" data-chapter-enter>
        <p className="kicker">Mobile app</p>
        <h2 id="mobile-title">CampusRide on your phone.</h2>
        <p>Open CampusRide in your browser today. The native Android and iPhone apps haven’t been released.</p>
        <a className="subbtn" href="#access">Use CampusRide in your browser <ArrowRight size={16} aria-hidden="true" /></a>
        <p className="landing-mobile-note">You can add a Home Screen shortcut without downloading a native app.</p>
      </div>
      <ul className="landing-platforms" aria-label="Mobile app availability" data-chapter-enter="detail">
        {mobilePlatforms.map(({ name, store, browser, steps, guide }) => (
          <li key={name}>
            <div className="landing-platform-head">
              <span className="landing-platform-icon"><Smartphone aria-hidden="true" /></span>
              <div><h3>{name}</h3><p>{store}</p></div>
              <span className="landing-platform-status">Not released</span>
            </div>
            <details className="landing-shortcut">
              <summary><span>Add a web shortcut on {name}</span><ChevronDown size={16} aria-hidden="true" /></summary>
              <div className="landing-shortcut-body">
                <p>First, open this site in {browser} on your phone.</p>
                <ol>{steps.map(step => <li key={step}>{step}</li>)}</ol>
                <a href={guide} className="landing-inline-link">{browser} shortcut guide <ArrowRight size={14} aria-hidden="true" /></a>
              </div>
            </details>
          </li>
        ))}
      </ul>
    </section>
  )
}

export function PublicHomePage() {
  const location = useLocation()
  const navigation = useNavigationType()
  const landingArrival = navigation !== 'POP' && readAccessMotion(location.state) === 'back'
  useLayoutEffect(() => {
    if (landingArrival && window.scrollY > 0) window.scrollTo({ top: 0, behavior: 'instant' })
  }, [landingArrival])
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
  useEffect(() => {
    if (!root.current || typeof IntersectionObserver !== 'function') return
    const observer = new IntersectionObserver((entries) => {
      for (const { target, isIntersecting } of entries) {
        if (isIntersecting) {
          target.setAttribute('data-chapter-entered', '')
          observer.unobserve(target)
        }
      }
    }, { threshold: 0.12, rootMargin: '0px 0px -8% 0px' })
    root.current.querySelectorAll('[data-chapter-enter]').forEach(element => observer.observe(element))
    return () => observer.disconnect()
  }, [])
  return (
    <div id="top" className="cr-landing min-h-screen" data-access-return={landingArrival || undefined} ref={root}>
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
<a href="#mobile">Mobile app</a>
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
<MobileChapter />
<footer className="wrap foot flex flex-wrap items-center">
<a href="#top">CampusRide</a>
<span className="landing-footer-tagline">Campus transport, from pickup to campus.</span>
<nav aria-label="Footer" className="landing-footer-links"><Link to="/support">Transport support</Link><Link to="/privacy">Privacy</Link><a href="#mobile">Mobile app</a></nav>
</footer>
</main>
      <SignInChooser dialogRef={dialog} onClose={restoreFocus} onNavigate={() => { opener.current = null; dialog.current?.close() }} />
    </div>
  )
}
