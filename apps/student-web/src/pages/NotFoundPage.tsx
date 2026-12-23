import { ArrowLeft, MapPinOff } from 'lucide-react'
import { LinkAction } from '../shared/ui/LinkAction'

export function NotFoundPage() {
  return (
    <section aria-labelledby="not-found-title" className="py-3 sm:py-6">
      <span className="mb-5 grid size-12 place-items-center rounded-button bg-selected text-brand">
        <MapPinOff size={25} aria-hidden="true" />
      </span>
      <h1 id="not-found-title" className="text-3xl font-bold tracking-tight sm:text-4xl">Page not found</h1>
      <p className="mt-3 text-base leading-7 text-secondary">The address may have changed. Return to the CampusRide homepage to find your portal.</p>
      <LinkAction to="/" className="mt-6"><ArrowLeft size={18} aria-hidden="true" /> Back to CampusRide home</LinkAction>
    </section>
  )
}
