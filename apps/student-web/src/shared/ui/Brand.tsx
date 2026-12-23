import { BusFront } from 'lucide-react'
import { Link } from 'react-router-dom'

export function Brand({ to = '/', onNavigate, compact = false, prominent = false }: { to?: string; onNavigate?: () => void; compact?: boolean; prominent?: boolean }) {
  return (
    <Link to={to} onClick={onNavigate} className={`inline-flex min-h-11 min-w-0 items-center gap-2.5 rounded-button font-bold tracking-tight text-ink ${prominent ? "text-lg" : ""}`}>
      <span className={`grid shrink-0 place-items-center rounded-[10px] bg-brand text-brand-foreground ${prominent ? "size-10" : "size-9"}`}>
        <BusFront size={21} strokeWidth={2} aria-hidden="true" />
      </span>
      <span className={compact ? 'md:sr-only lg:not-sr-only' : undefined}>CampusRide</span>
    </Link>
  )
}
