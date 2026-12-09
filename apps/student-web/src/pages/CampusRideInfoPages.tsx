import type { ReactNode } from 'react'
import { ArrowLeft, ChevronRight } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Card } from '../shared/ui/Card'

function InfoPage({ title, description, children }: {
  title: string
  description: string
  children: ReactNode
}) {
  return (
    <div>
      <Link to="/" className="inline-flex min-h-11 items-center gap-2 rounded-button text-sm font-semibold text-brand hover:underline">
        <ArrowLeft size={16} aria-hidden="true" />
        Back to CampusRide
      </Link>
      <header className="mb-8 mt-5">
        <p className="text-xs font-semibold uppercase tracking-widest text-muted">CampusRide</p>
        <h1 className="mt-2 text-4xl font-semibold tracking-tight sm:text-5xl">{title}</h1>
        <p className="mt-4 max-w-prose leading-7 text-muted">{description}</p>
      </header>
      <div className="space-y-4">{children}</div>
    </div>
  )
}

function InfoCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Card className="px-5 py-5 sm:px-7">
      <h2 className="text-lg font-semibold tracking-tight">{title}</h2>
      <div className="mt-2 space-y-2 text-sm leading-6 text-muted">{children}</div>
    </Card>
  )
}

function InfoLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link to={to} className="flex min-h-11 items-center justify-between gap-3 rounded-button font-semibold text-brand hover:underline">
      <span>{children}</span>
      <ChevronRight size={16} className="shrink-0" aria-hidden="true" />
    </Link>
  )
}

export function CampusRideSupportPage() {
  return (
    <InfoPage title="Transport support" description="Find the right next step for your route, account, or college invite.">
      <InfoCard title="Contact your college transport office">
        <p>For pickup times, bus assignments, or a missing invite, use the contact details in your college portal or student handbook. For an issue with your route, have your route or stop name handy.</p>
        <p>Use fictional details only in this design preview. Never share your password or invite code when asking for help.</p>
      </InfoCard>
      <InfoCard title="Have a college invite?">
        <p>Student and Admin accounts use college-issued invites. If your invite is missing or expired, ask the transport office for a new one. Parent and Driver account setup is not available in this preview.</p>
        <InfoLink to="/create-account">Create account with an invite</InfoLink>
      </InfoCard>
      <InfoCard title="Forgot your password?">
        <p>Choose the recovery page for your account. If you cannot recover access, contact your college transport office.</p>
        <ul className="divide-y divide-line">
          <li><InfoLink to="/forgot-password">Recover a Student account</InfoLink></li>
          <li><InfoLink to="/staff/forgot-password">Recover an Admin account</InfoLink></li>
        </ul>
      </InfoCard>
      <InfoLink to="/privacy">Read the preview privacy notice</InfoLink>
    </InfoPage>
  )
}

export function CampusRidePrivacyPage() {
  return (
    <InfoPage title="Preview privacy notice" description="This notice describes the design preview, not the privacy policy for a live college rollout.">
      <InfoCard title="This map is not live">
        <p>The public route is an illustration. Its shuttle animation does not show a real bus or a passenger’s location. Any example account or ride information shown here is fictional.</p>
      </InfoCard>
      <InfoCard title="Use test information only">
        <p>Do not enter real names, college credentials, invite codes, or student records in this design preview.</p>
      </InfoCard>
      <InfoCard title="How live tracking is intended to work">
        <p>If enabled for a college, vehicle GPS would show where an assigned bus is, not track a student’s phone. The goal is for Students and linked Parents to see the relevant ride, Drivers to see their assigned trips, and Admins to see transport information for their college.</p>
        <p>These are planned access rules. The landing-page map is not connected to live tracking.</p>
      </InfoCard>
      <InfoLink to="/support">Find transport support</InfoLink>
    </InfoPage>
  )
}
