import { ArrowRight, Building2, ClipboardList, GraduationCap, HeartHandshake } from 'lucide-react'
import { LinkAction } from '../shared/ui/LinkAction'
import { CampusTransportIllustration } from './CampusTransportIllustration'

const concepts = [
  { title: 'Student', icon: GraduationCap, description: 'A clear view of your assigned bus, planned pickup and campus notices.' },
  { title: 'Parent', icon: HeartHandshake, description: 'A concept for understanding a student’s college transport arrangements.' },
  { title: 'Staff', icon: ClipboardList, description: 'A focused workspace for routes, schedules and day-to-day transport records.' },
  { title: 'College admin', icon: Building2, description: 'A concept for oversight of transport within one college.' },
]

export function PublicHomePage() {
  return (
    <>
      <section aria-labelledby="home-title" className="public-hero public-width">
        <div className="public-hero-copy">
          <p className="public-kicker">College transport</p>
          <h1 id="home-title">Your campus ride,<br className="public-title-break" /> in view.</h1>
          <p className="public-lede">Find your college bus assignment, check planned pickup schedules, and catch up on campus notices.</p>
          <div className="public-entry">
            <LinkAction to="/login">Student sign in <ArrowRight size={16} aria-hidden="true" /></LinkAction>
            <LinkAction to="/staff/login" variant="secondary">Staff sign in <ArrowRight size={16} aria-hidden="true" /></LinkAction>
          </div>
        </div>

        <figure className="public-route-stage">
          <CampusTransportIllustration />
          <figcaption><span className="public-route-key" aria-hidden="true"><i /><i /><i /></span> Campus route illustration</figcaption>
        </figure>
      </section>

      <section id="portal-concepts" aria-labelledby="concept-title" className="public-concepts">
        <div className="public-width">
          <p className="public-kicker">Design concepts</p>
          <h2 id="concept-title">A clearer ride for every role.</h2>
          <p className="public-concept-intro">Four views we’re exploring for the campus transport experience.</p>
          <ul className="public-concept-grid">
            {concepts.map(({ title, icon: Icon, description }) => (
              <li key={title}>
                <span className="public-concept-icon"><Icon size={21} strokeWidth={1.7} aria-hidden="true" /></span>
                <h3>{title}</h3>
                <p>{description}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>
    </>
  )
}
