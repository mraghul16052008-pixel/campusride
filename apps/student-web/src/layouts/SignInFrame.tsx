import { ArrowRight } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { CampusTransportIllustration } from '../pages/CampusTransportIllustration'

export function SignInFrame({
  portal, children, description = 'Use your college-approved CampusRide email and password.',
}: { portal: 'student' | 'staff'; children: ReactNode; description?: string }) {
  const student = portal === 'student'
  return (
    <div className="public-width public-auth">
      <div className="public-auth-story">
        <p className="public-kicker">Campus transport</p>
        <p className="public-auth-headline">{student ? 'Know your campus ride.' : 'Keep campus transport moving.'}</p>
        <p>{student ? 'Your bus assignment, planned pickups and college notices in one place.' : 'Access the transport workspace for your college.'}</p>
        <CampusTransportIllustration />
      </div>

      <section className="public-auth-card" aria-labelledby="sign-in-title">
        <p className="public-kicker">{student ? 'Student portal' : 'Staff portal'}</p>
        <h1 id="sign-in-title">{student ? 'Student sign in' : 'Staff sign in'}</h1>
        <p className="public-auth-intro">{description}</p>
        {children}
        <div className="public-auth-switch">
          <Link to={student ? '/staff/login' : '/login'}>
            {student ? 'Staff sign in' : 'Student sign in'} <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </div>
      </section>
    </div>
  )
}
