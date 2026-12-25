import type { ComponentPropsWithRef } from 'react'

type Props = ComponentPropsWithRef<'button'> & { variant?: 'primary' | 'secondary' | 'text' }

export function Button({ variant = 'primary', type = 'button', className = '', ...props }: Props) {
  return <button type={type} className={`action action-${variant} ${className}`} {...props} />
}
