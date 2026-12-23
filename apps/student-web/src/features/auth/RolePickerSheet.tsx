import * as Dialog from '@radix-ui/react-dialog'
import { ArrowRight, BusFront, Check, ChevronDown, GraduationCap, ShieldCheck, UsersRound, X } from 'lucide-react'
import { useId, useState } from 'react'
import { AccessMotionLink } from './AccessMotionLink'
import { accessOrder, accessRoles, type AccessRole } from './accessRoles'

const icons = { student: GraduationCap, parent: UsersRound, driver: BusFront, admin: ShieldCheck }
const roleHints = { student: 'Routes and college transport', parent: 'Family transport access', driver: 'College driver access', admin: 'Transport administration' }

export function RolePickerSheet({ role, disabled = false, onChange }: {
  role: AccessRole
  disabled?: boolean
  onChange?: (role: AccessRole) => void
}) {
  const [open, setOpen] = useState(false)
  const [navigating, setNavigating] = useState(false)
  const triggerId = useId()
  const CurrentIcon = icons[role]
  const label = onChange ? 'Account type' : 'Switch role'
  return <Dialog.Root open={open} onOpenChange={value => { setNavigating(false); setOpen(value) }}>
    <Dialog.Trigger asChild>
      <button className="cr-role-trigger" type="button" disabled={disabled} aria-labelledby={triggerId + '-label ' + triggerId + '-role'}>
        <span className="cr-role-symbol"><CurrentIcon size={19} aria-hidden="true" /></span>
        <span className="cr-role-trigger-copy"><small id={triggerId + '-label'}>{label}</small>{' '}<strong id={triggerId + '-role'}>{accessRoles[role].title}</strong></span>
        <ChevronDown size={17} aria-hidden="true" />
      </button>
    </Dialog.Trigger>
    <Dialog.Portal>
      <Dialog.Overlay className="cr-role-scrim" />
      <Dialog.Content className="cr-role-sheet" onCloseAutoFocus={event => { if (navigating) event.preventDefault() }}>
        <span className="cr-role-grip" aria-hidden="true" />
        <div className="cr-role-sheet-heading">
          <div><Dialog.Title>Choose your role</Dialog.Title>
            <Dialog.Description>{onChange ? 'Pick the role shown on your college invite.' : 'Open the sign-in page for your CampusRide role.'}</Dialog.Description></div>
          <Dialog.Close className="cr-role-close" aria-label="Close role picker"><X size={19} aria-hidden="true" /></Dialog.Close>
        </div>
        <div className="cr-role-list">
          {accessOrder.map(key => {
            const Icon = icons[key]
            const current = key === role
            const parts = <><span className="cr-role-symbol" data-for={key}><Icon size={20} aria-hidden="true" /></span>
              <span className="cr-role-row-copy"><strong>{accessRoles[key].title}</strong><small>{roleHints[key]}</small></span>
              {current ? <Check className="cr-role-check" size={20} aria-hidden="true" /> :
                !onChange ? <ArrowRight size={17} aria-hidden="true" /> : null}</>
            return onChange || current ?
              <button className="cr-role-row" key={key} type="button" aria-label={accessRoles[key].title}
                aria-current={current || undefined} onClick={() => { if (!current) onChange?.(key); setOpen(false) }}>{parts}</button> :
              <AccessMotionLink className="cr-role-row" key={key} to={accessRoles[key].login} direction="role"
                aria-label={accessRoles[key].title + ' sign in'}
                onClick={event => { if (event.button === 0 && !event.metaKey && !event.ctrlKey && !event.shiftKey && !event.altKey) {
                  setNavigating(true); setOpen(false)
                } }}>{parts}</AccessMotionLink>
          })}
        </div>
      </Dialog.Content>
    </Dialog.Portal>
  </Dialog.Root>
}
