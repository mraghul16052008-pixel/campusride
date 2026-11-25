import { ArrowRight, ClipboardList, GraduationCap } from 'lucide-react'
import { LinkAction } from '../shared/ui/LinkAction'
import { CampusTransportIllustration } from './CampusTransportIllustration'

const portals = [
  {
    title: 'Student Portal',
    icon: GraduationCap,
    description: 'Bus assignments, routes, planned schedules, Digital Bus Pass and student services.',
    action: 'Student Login',
    to: '/login',
    variant: 'primary',
  },
  {
    title: 'Staff Portal',
    icon: ClipboardList,
    description: 'Manage fleet, routes, assignments, schedules, personnel and staff-recorded trips.',
    action: 'Staff Login',
    to: '/staff/login',
    variant: 'secondary',
  },
] as const

export function PublicHomePage() {
  return (
    <section aria-labelledby="home-title" className="mx-auto my-auto grid w-full max-w-7xl items-center gap-8 px-4 py-8 sm:gap-10 sm:px-8 sm:py-12 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.03fr)] lg:px-12 xl:gap-16 xl:py-16">
      <div className="lg:pb-8">
        <h1 id="home-title" className="max-w-xl text-[clamp(2rem,5.3vw,4rem)] font-bold leading-[1.04] tracking-[-0.055em]">
          College transport,<br /> in one place
        </h1>
        <p className="mt-4 max-w-md text-base leading-6 text-secondary sm:text-lg sm:leading-7">
          Find your college-assigned bus or manage your campus transport operations.
        </p>

        <div className="mt-6 divide-y divide-line border-y border-line sm:mt-8">
          {portals.map(({ title, icon: Icon, description, action, to, variant }) => (
            <section
              key={to}
              aria-labelledby={`portal-${variant}`}
              className="grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-x-2.5 gap-y-1 py-3.5 sm:gap-x-3.5 sm:py-4"
            >
              <span className="grid size-9 self-center place-items-center rounded-button bg-selected text-brand sm:size-11" aria-hidden="true">
                <Icon className="size-5 sm:size-[22px]" strokeWidth={1.8} />
              </span>
              <h2 id={`portal-${variant}`} className="text-base font-semibold leading-tight tracking-tight sm:text-xl">{title}</h2>
              <LinkAction to={to} variant={variant} className="gap-1.5 px-2.5 sm:gap-2 sm:px-4">
                {action}<ArrowRight className="size-3.5 shrink-0 sm:size-4" aria-hidden="true" />
              </LinkAction>
              <p className="col-span-2 col-start-2 max-w-sm text-sm leading-5 text-secondary">{description}</p>
            </section>
          ))}
        </div>
      </div>

      <div className="mx-auto w-full max-w-xl overflow-hidden rounded-[20px] border border-line bg-surface lg:grid lg:aspect-square lg:max-w-none lg:place-items-center">
        <CampusTransportIllustration />
      </div>
    </section>
  )
}
