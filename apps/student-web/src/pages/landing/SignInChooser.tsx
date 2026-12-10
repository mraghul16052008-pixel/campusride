import { useId, type KeyboardEvent, type MouseEvent, type RefObject } from 'react'
import { ArrowUpRight, BusFront, GraduationCap, ShieldCheck, UsersRound, X } from 'lucide-react'
import { AccessMotionLink } from '../../features/auth/AccessMotionLink'

type Props = {
  dialogRef: RefObject<HTMLDialogElement | null>
  onClose: () => void
  onNavigate: () => void
}

export function SignInChooser({ dialogRef, onClose, onNavigate }: Props) {
  const id = useId()

  function wrapTab(event: KeyboardEvent<HTMLDialogElement>) {
    if (event.key !== 'Tab') return
    const options = event.currentTarget.querySelectorAll<HTMLElement>('button:not([disabled]), a[href]')
    const first = options[0], last = options[options.length - 1]
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault()
      last?.focus()
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault()
      first?.focus()
    }
  }

  function choose(event: MouseEvent<HTMLAnchorElement>) {
    if (event.button === 0 && !event.metaKey && !event.ctrlKey && !event.shiftKey && !event.altKey) {
      onNavigate()
    }
  }

  return (
    <dialog ref={dialogRef} className="signin-sheet" aria-labelledby={id} aria-describedby={id + '-hint'} onClose={onClose} onKeyDown={wrapTab}
      onClick={(event) => { if (event.target === event.currentTarget) event.currentTarget.close() }}>
      <div className="signin-card">
        <span className="signin-handle" aria-hidden="true" />
        <button type="button" className="signin-close" aria-label="Close sign-in chooser" onClick={() => dialogRef.current?.close()}><X size={20} aria-hidden="true" /></button>
        <p className="signin-brand">CAMPUSRIDE</p>
        <h2 id={id}>Sign in</h2>
        <p id={id + '-hint'}>Choose your CampusRide role.</p>
        <div className="signin-options">
          <AccessMotionLink to="/login" className="signin-option" aria-labelledby={id + '-student'} aria-describedby={id + '-student-info'} onClick={choose}>
            <span className="signin-icon"><GraduationCap size={23} aria-hidden="true" /></span>
            <span><strong id={id + '-student'}>Student</strong><small id={id + '-student-info'}>Your route and pickup time</small></span>
            <ArrowUpRight size={18} aria-hidden="true" />
          </AccessMotionLink>
          <AccessMotionLink to="/parent/login" className="signin-option" aria-labelledby={id + '-parent'} aria-describedby={id + '-parent-info'} onClick={choose}>
            <span className="signin-icon"><UsersRound size={22} aria-hidden="true" /></span>
            <span><strong id={id + '-parent'}>Parent</strong><small id={id + '-parent-info'}>Your family’s campus transport portal</small></span>
            <ArrowUpRight size={18} aria-hidden="true" />
          </AccessMotionLink>
          <AccessMotionLink to="/driver/login" className="signin-option" aria-labelledby={id + '-driver'} aria-describedby={id + '-driver-info'} onClick={choose}>
            <span className="signin-icon"><BusFront size={22} aria-hidden="true" /></span>
            <span><strong id={id + '-driver'}>Driver</strong><small id={id + '-driver-info'}>Your college driver portal</small></span>
            <ArrowUpRight size={18} aria-hidden="true" />
          </AccessMotionLink>
          <AccessMotionLink to="/staff/login" className="signin-option" aria-labelledby={id + '-admin'} aria-describedby={id + '-admin-info'} onClick={choose}>
            <span className="signin-icon"><ShieldCheck size={22} aria-hidden="true" /></span>
            <span><strong id={id + '-admin'}>Admin</strong><small id={id + '-admin-info'}>Your college transport workspace</small></span>
            <ArrowUpRight size={18} aria-hidden="true" />
          </AccessMotionLink>
        </div>
        <p className="signin-help">Have a college invite? <AccessMotionLink className="signin-create" to="/create-account" onClick={choose}>Create account</AccessMotionLink></p>
      </div>
    </dialog>
  )
}
