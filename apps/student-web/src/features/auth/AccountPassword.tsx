import { useState, type ComponentProps } from 'react'
import { Eye, EyeOff } from 'lucide-react'
import { Input } from '../../shared/ui/Input'

export function AccountPassword(props: Omit<ComponentProps<typeof Input>, 'type' | 'trailing'>) {
  const [visible, setVisible] = useState(false)
  const Icon = visible ? EyeOff : Eye
  return <Input {...props} type={visible ? 'text' : 'password'} trailing={
    <button type="button" disabled={props.disabled} className="cr-auth-password-toggle"
      aria-label={(visible ? 'Hide ' : 'Show ') + props.label.toLowerCase()}
      onClick={() => setVisible(value => !value)}>
      <Icon size={18} aria-hidden="true" />
    </button>
  } />
}
