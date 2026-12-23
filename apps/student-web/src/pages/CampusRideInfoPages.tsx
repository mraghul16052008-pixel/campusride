import type { ReactNode } from 'react'
import { ArrowLeft, BusFront, ChevronRight, CircleHelp, KeyRound, LockKeyhole, MapPin, ShieldCheck, Ticket, UsersRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Card } from '../shared/ui/Card'
import './CampusRideInfoPages.css'

function InfoPage({ title, description, eyebrow, icon, children, next }: {
  title: string
  description: string
  eyebrow: string
  icon: ReactNode
  children: ReactNode
  next: ReactNode
}) {
  return (
    <div className="cr-info-page">
      <Link to="/" className="cr-info-back inline-flex min-h-11 items-center gap-2 rounded-button text-sm font-semibold text-brand">
        <ArrowLeft size={16} aria-hidden="true" />
        Back to CampusRide
      </Link>
      <header className="cr-info-header mb-6 mt-3 rounded-[28px] border border-line px-5 py-6 sm:px-7 sm:py-8">
        <div className="cr-info-icon grid size-11 place-items-center rounded-[14px] text-brand">{icon}</div>
        <p className="mt-5 text-[11px] font-semibold uppercase tracking-[0.17em] text-muted">{eyebrow}</p>
        <h1 className="mt-1 text-4xl font-semibold leading-[1.1] tracking-[-0.055em] sm:text-5xl">{title}</h1>
        <p className="mt-3 max-w-prose text-sm leading-6 text-muted sm:text-base sm:leading-7">{description}</p>
      </header>
      <div className="cr-info-stack grid gap-3">{children}</div>
      <div className="mt-4 border-t border-line px-1 pt-2 text-sm">{next}</div>
    </div>
  )
}

function InfoCard({ title, icon, children }: { title: string; icon: ReactNode; children: ReactNode }) {
  return (
    <Card className="cr-info-card rounded-[22px] px-4 py-5 sm:px-6">
      <div className="grid grid-cols-[auto_minmax(0,1fr)] items-start gap-3">
        <div className="cr-info-icon grid size-9 place-items-center rounded-xl text-brand">{icon}</div>
        <div>
          <h2 className="pt-1 text-[1.06rem] font-semibold tracking-tight">{title}</h2>
          <div className="mt-1 space-y-2 text-sm leading-6 text-muted">{children}</div>
        </div>
      </div>
    </Card>
  )
}

function InfoLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link to={to} className="cr-info-link flex min-h-11 items-center justify-between gap-3 rounded-xl py-2 font-semibold text-brand">
      <span>{children}</span>
      <ChevronRight size={16} className="shrink-0" aria-hidden="true" />
    </Link>
  )
}

export function CampusRideSupportPage() {
  return (
    <InfoPage
      title="Transport support"
      eyebrow="CampusRide Help"
      description="Find help with your account, college invite, or campus ride."
      icon={<CircleHelp size={22} aria-hidden="true" />}
      next={<InfoLink to="/privacy">Read the preview privacy notice</InfoLink>}
    >
      <InfoCard title="Set up your account" icon={<Ticket size={18} aria-hidden="true" />}>
        <p>Student and Admin accounts use college-issued invites. If your invite is missing or expired, ask your transport office for a new one.</p>
        <InfoLink to="/create-account">Create account with an invite</InfoLink>
      </InfoCard>
      <InfoCard title="Reset your password" icon={<KeyRound size={18} aria-hidden="true" />}>
        <p>Choose the recovery page for your account.</p>
        <ul className="divide-y divide-line">
          <li><InfoLink to="/forgot-password">Recover a Student account</InfoLink></li>
          <li><InfoLink to="/staff/forgot-password">Recover an Admin account</InfoLink></li>
        </ul>
      </InfoCard>
      <InfoCard title="Get help with your ride" icon={<BusFront size={18} aria-hidden="true" />}>
        <p>For pickup times, bus assignments, or route changes, look up your transport office in your college portal or student handbook. Have your route or stop name handy.</p>
      </InfoCard>
      <aside className="cr-info-preview rounded-2xl border border-line px-4 py-3 text-sm leading-6 text-muted" aria-label="Preview limits">
        <strong className="block font-semibold text-ink">Using the design preview?</strong>
        Parent and Driver setup isn’t available here. Use fictional details only, and never share your password or invite code when asking for help.
      </aside>
    </InfoPage>
  )
}

export function CampusRidePrivacyPage() {
  return (
    <InfoPage
      title="Preview privacy notice"
      eyebrow="CampusRide Privacy"
      description="What this design preview shows, what to keep out of it, and how live tracking would work."
      icon={<ShieldCheck size={22} aria-hidden="true" />}
      next={<InfoLink to="/support">Find transport support</InfoLink>}
    >
      <InfoCard title="The map is an illustration" icon={<MapPin size={18} aria-hidden="true" />}>
        <p>The shuttle animation doesn’t show a real bus or a passenger’s location. Any example account or ride information shown here is fictional.</p>
      </InfoCard>
      <InfoCard title="Keep real information out" icon={<LockKeyhole size={18} aria-hidden="true" />}>
        <p>Don’t enter real names, college credentials, invite codes, or student records in this design preview.</p>
      </InfoCard>
      <InfoCard title="What’s planned for live tracking" icon={<UsersRound size={18} aria-hidden="true" />}>
        <p>If a college enables vehicle GPS, it would show the assigned bus’s location, not track a student’s phone. The planned access is:</p>
        <ul className="ml-4 list-disc space-y-1 marker:text-brand">
          <li><strong className="font-semibold text-ink">Students and linked Parents:</strong> the relevant ride.</li>
          <li><strong className="font-semibold text-ink">Drivers:</strong> their assigned trips.</li>
          <li><strong className="font-semibold text-ink">Admins:</strong> their college’s transport information.</li>
        </ul>
      </InfoCard>
      <aside className="cr-info-preview rounded-2xl border border-line px-4 py-3 text-sm leading-6 text-muted" aria-label="Notice scope">
        This notice covers the design preview. It isn’t a privacy policy for a live college rollout.
      </aside>
    </InfoPage>
  )
}
