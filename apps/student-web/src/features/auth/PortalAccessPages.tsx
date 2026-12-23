import { Link } from 'react-router-dom'
import { AccessMotionLink } from './AccessMotionLink'
import { AccountPassword } from './AccountPassword'
import { SignInFrame } from '../../layouts/SignInFrame'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Input } from '../../shared/ui/Input'
import { accessRoles, createAccountHref, type PortalRole } from './accessRoles'

export function PortalLoginPage({ role }: { role: PortalRole }) {
  return <SignInFrame portal={role}>
    <div className="public-sign-in-form">
      <Alert title="Sign-in unavailable">Contact your college transport office for help accessing {role} services.</Alert>
      <Input label="Email address" type="email" autoComplete="username" disabled />
      <AccountPassword label="Password" autoComplete="current-password" disabled />
      <Button disabled>Sign in</Button>
      <div className="flex flex-wrap justify-between gap-x-4">
        <Link className="public-recovery" to="/support">Get account help</Link>
        <AccessMotionLink className="public-recovery" to={createAccountHref(role)}>Create account</AccessMotionLink>
      </div>
    </div>
  </SignInFrame>
}

export function PortalAccountPage({ role }: { role: PortalRole }) {
  return <SignInFrame portal={role} title={accessRoles[role].title + ' account'}>
    <Alert title="Account access unavailable">Contact your college transport office for help.</Alert>
    <Link className="public-recovery mt-3" to={accessRoles[role].login}>Back to sign in</Link>
  </SignInFrame>
}
