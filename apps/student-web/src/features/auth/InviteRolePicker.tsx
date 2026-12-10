import { useId, type CSSProperties } from 'react'
import { accessOrder, accessRoles, type AccessRole } from './accessRoles'

export function InviteRolePicker({ role, disabled, onChange }: {
  role: AccessRole
  disabled: boolean
  onChange: (value: AccessRole) => void
}) {
  const id = useId()
  return (
    <fieldset className="cr-auth-invite-roles" disabled={disabled}>
      <legend>Account type</legend>
      <div className="cr-auth-segments" style={{ '--account-segment': accessOrder.indexOf(role) } as CSSProperties}>
        <span className="cr-auth-slider" aria-hidden="true" />
        {accessOrder.map(key => (
          <label className="cr-auth-segment-option" key={key}>
            <input className="sr-only" name={id} type="radio" value={key} checked={role === key}
              onChange={() => onChange(key)} />
            <span>{accessRoles[key].title}</span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}
