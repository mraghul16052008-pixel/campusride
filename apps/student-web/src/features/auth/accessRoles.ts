export const accessRoles = {
  student: { title: 'Student', login: '/login', activate: '/activate' },
  parent: { title: 'Parent', login: '/parent/login', activate: '/parent/activate' },
  driver: { title: 'Driver', login: '/driver/login', activate: '/driver/activate' },
  admin: { title: 'Admin', login: '/staff/login', activate: '/staff/activate' },
} as const

export type AccessRole = keyof typeof accessRoles
export type PortalRole = 'parent' | 'driver'
export function readAccessRole(value: string | null): AccessRole {
  return value === 'parent' || value === 'driver' || value === 'admin' ? value : 'student'
}
export const createAccountHref = (role: AccessRole) => '/create-account?role=' + role

export const accessOrder = ['student', 'parent', 'driver', 'admin'] as const

export type AccessDirection = 'forward' | 'back' | 'role'
export function readAccessMotion(state: unknown): AccessDirection | undefined {
  const value = (state as { accessMotion?: unknown } | null)?.accessMotion
  return value === 'forward' || value === 'back' || value === 'role' ? value : undefined
}
