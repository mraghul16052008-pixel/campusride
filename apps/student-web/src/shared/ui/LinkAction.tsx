import { Link } from 'react-router-dom'
import type { LinkProps } from 'react-router-dom'

export function LinkAction({ variant = 'primary', className = '', ...props }: LinkProps & { variant?: 'primary' | 'secondary' }) {
  return <Link className={`action action-${variant} ${className}`} {...props} />
}
