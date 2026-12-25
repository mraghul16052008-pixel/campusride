import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../features/auth/authContext'
import { routeDefinitions } from './router'

function renderRoute(path: string) {
  const router = createMemoryRouter(routeDefinitions, { initialEntries: [path] })
  const auth = { student: null, loading: false, error: false, hadSession: false, refresh: vi.fn(), login: vi.fn(), logout: vi.fn() }
  render(<AuthContext.Provider value={auth}><RouterProvider router={router} /></AuthContext.Provider>)
  return router
}

afterEach(cleanup)

it('shows both portals at the root without the old showcase or a health request', () => {
  const fetch = vi.spyOn(window, 'fetch')
  try {
    renderRoute('/')
    expect(screen.getByRole('heading', { level: 1, name: 'Know your campus ride.' })).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'Student' })).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'Driver' })).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'Parent' })).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'Admin' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /parent|super admin/i })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Student sign in' })).toHaveAttribute('href', '/login')
    expect(screen.getByRole('link', { name: 'Admin sign in' })).toHaveAttribute('href', '/staff/login')
    expect(screen.queryByText('Component showcase')).not.toBeInTheDocument()
    expect(screen.queryByText(/foundation preview/i)).not.toBeInTheDocument()
    expect(fetch).not.toHaveBeenCalled()
  } finally {
    fetch.mockRestore()
  }
})

it.each([
  ['Student sign in', '/login', 'Student sign in'],
  ['Admin sign in', '/staff/login', 'Admin sign in'],
])('opens the existing sign-in page from %s', async (link, path, heading) => {
  const router = renderRoute('/')
  await userEvent.setup().click(screen.getByRole('link', { name: link }))
  expect(router.state.location.pathname).toBe(path)
  expect(screen.getByRole('heading', { level: 1, name: heading })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Forgot password?' })).toHaveAttribute('href', path === '/login' ? '/forgot-password' : '/staff/forgot-password')
})

it('shows the fallback and takes the visitor home', async () => {
  const router = renderRoute('/unknown-page')
  expect(screen.getByRole('heading', { level: 1, name: 'Page not found' })).toBeInTheDocument()
  await userEvent.setup().click(screen.getByRole('link', { name: 'Back to CampusRide home' }))
  expect(router.state.location.pathname).toBe('/')
  expect(screen.getByRole('link', { name: 'Student sign in' })).toBeInTheDocument()
})

it('lists the four roles and links all four sign-in routes', async () => {
  // jsdom lacks the native modal API; focus behavior is exercised in a browser.
  const router = renderRoute('/')
  const dialog = document.querySelector('dialog')!
  Object.defineProperties(dialog, {
    showModal: { value: () => dialog.setAttribute('open', '') },
    close: { value: () => dialog.removeAttribute('open') },
  })
  const user = userEvent.setup()
  const trigger = screen.getAllByRole('button', { name: 'Sign in' })[0]
  expect(trigger).toHaveAttribute('aria-haspopup', 'dialog')
  await user.click(trigger)
  expect(screen.getByRole('dialog', { name: 'Sign in' })).toBe(dialog)
  expect(dialog.querySelectorAll('.signin-option')).toHaveLength(4)
  expect(dialog.querySelectorAll('a.signin-option')).toHaveLength(4)
  expect(dialog.querySelector('.signin-create')).toHaveAttribute('href', '/create-account')
  expect(screen.getByText('Parent', { selector: 'dialog strong' })).toBeInTheDocument()
  expect(screen.getByText('Driver', { selector: 'dialog strong' })).toBeInTheDocument()
  expect(dialog.querySelector('a[href="/parent/login"]')).toHaveAccessibleName(/^Parent /)
  expect(dialog.querySelector('a[href="/driver/login"]')).toHaveAccessibleName(/^Driver /)
  const staff = dialog.querySelector('a[href="/staff/login"]')
  expect(staff).toHaveAccessibleName(/^Admin /)
  await user.click(staff!)
  expect(router.state.location.pathname).toBe('/staff/login')
})

it.each([
  ['Student', '/activate', '/api/v1/auth/activate', '/login'],
  ['Admin', '/staff/activate', '/api/v1/staff/auth/activate', '/staff/login'],
])('creates a %s account only with the existing activation endpoint', async (role, activation, endpoint, login) => {
  const request = vi.spyOn(window, 'fetch').mockImplementation(async (url) => {
    if (url === '/api/v1/auth/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fictional-csrf' })
    if (url === endpoint) return Response.json({ message: 'Password set' })
    return new Response(null, { status: 404 })
  })
  try {
    const user = userEvent.setup()
    renderRoute('/')
    await user.click(screen.getAllByRole('link', { name: 'Create account' })[0])
    expect(screen.getByRole('heading', { name: 'Create account' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Account type/ }))
    await user.click(screen.getByRole('button', { name: new RegExp('^' + role + ' ') }))
    await user.type(screen.getByLabelText('College invite'), 'invalid')
    await user.type(screen.getByLabelText('New password'), 'fictional passphrase')
    await user.type(screen.getByLabelText('Confirm password'), 'fictional passphrase')
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a valid college invite')
    expect(request).not.toHaveBeenCalled()
    const token = 'x'.repeat(43)
    await user.clear(screen.getByLabelText('College invite'))
    await user.type(screen.getByLabelText('College invite'), (role === 'Student' ? 'http://localhost:5173' : 'https://campusride.test') + activation + '?token=' + token)
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText('Account ready')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to sign in' })).toHaveAttribute('href', login)
    expect(request).toHaveBeenCalledWith(endpoint, expect.objectContaining({
      method: 'POST', body: JSON.stringify({ token, password: 'fictional passphrase' }),
    }))
  } finally { request.mockRestore() }
})

it('shows the exact account choices, a product example, and honest Android and iPhone availability', () => {
  renderRoute('/')
  const access = screen.getByRole('region', { name: 'Get access to CampusRide.' })
  expect(access.querySelector('a[href="/create-account"]')).toHaveTextContent('Create account')
  expect(access.querySelector('a[href="/support"]')).toHaveTextContent('Get account help')
  expect(screen.getByRole('img', { name: /Student dashboard showing the next ride/i })).toBeInTheDocument()
  const mobile = screen.getByRole('region', { name: 'CampusRide on your phone.' })
  expect(mobile.querySelectorAll('.landing-platform-status')).toHaveLength(2)
  expect(mobile.querySelector('a[href="#access"]')).toHaveTextContent('Use CampusRide in your browser')
  expect(mobile.querySelector('a[href*="play.google.com"],a[href*="apps.apple.com"]')).toBeNull()
})
it.each([['Transport support','/support'],['Privacy','/privacy']])('opens the actual %s page from the footer',async (link,path)=>{
  const router=renderRoute('/')
  await userEvent.setup().click(screen.getByRole('link',{name:link}))
  expect(router.state.location.pathname).toBe(path)
  expect(screen.getByRole('heading',{level:1})).toBeInTheDocument()
})

it('offers platform-specific browser shortcut instructions without a native download', async () => {
  const user = userEvent.setup()
  renderRoute('/')
  const android = screen.getByText('Add a web shortcut on Android')
  const iphone = screen.getByText('Add a web shortcut on iPhone')
  expect(android.closest('details')).not.toHaveAttribute('open')
  await user.click(android)
  expect(android.closest('details')).toHaveAttribute('open')
  expect(screen.getByRole('link', { name: 'Chrome shortcut guide' })).toHaveAttribute('href', expect.stringMatching(/^https:\/\/support.google.com\//))
  expect(iphone.closest('details')).not.toHaveAttribute('open')
})

it('keeps account access in the new shell and focuses the next screen heading', async () => {
  const router = renderRoute('/login')
  const user = userEvent.setup()
  const navbar = screen.getByRole('banner')
  await user.click(screen.getByRole('link', { name: 'Forgot password?' }))
  expect(router.state.location.pathname).toBe('/forgot-password')
  expect(screen.getByRole('heading', { name: 'Reset your password' })).toHaveFocus()
  expect(screen.getByRole('banner')).toBe(navbar)
  await user.click(screen.getByRole('link', { name: 'Back to sign in' }))
  expect(screen.getByRole('heading', { name: 'Student sign in' })).toHaveFocus()
})

it('starts an Admin invitation with the correct account type and no additional sign-in roles', async () => {
  const router = renderRoute('/staff/login')
  const user = userEvent.setup()
  await user.click(screen.getByRole('link', { name: 'Create account' }))
  expect(router.state.location.pathname).toBe('/create-account')
  expect(screen.getByRole('button', { name: 'Account type Admin' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Back to sign in' })).toHaveAttribute('href', '/staff/login')
  expect(screen.getByRole('heading', { name: 'Create account' })).toHaveFocus()
})

it.each(['Parent', 'Driver'])('opens %s sign in and preselects the correct invite type', async role => {
  const user = userEvent.setup()
  const router = renderRoute('/login')
  await user.click(screen.getByRole('button', { name: 'Switch role Student' }))
  await user.click(screen.getByRole('link', { name: new RegExp('^' + role + ' ') }))
  expect(screen.getByRole('heading', { name: role + ' sign in' })).toHaveFocus()
  expect(screen.getByLabelText('Email address')).toBeInTheDocument()
  expect(screen.getByLabelText('Password')).toBeDisabled()
  expect(screen.getByText('Sign-in unavailable')).toBeInTheDocument()
  await user.click(screen.getByRole('link', { name: 'Create account' }))
  expect(router.state.location.pathname).toBe('/create-account')
  expect(screen.getByRole('button', { name: 'Account type ' + role })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Back to sign in' })).toHaveAttribute('href', '/' + role.toLowerCase() + '/login')
  expect(screen.getByRole('button', { name: 'Create account' })).toBeDisabled()
  expect(screen.getByText('Account activation unavailable')).toBeInTheDocument()
})

it('selects invite roles in the sheet and keeps password visibility in the same input', async () => {
  renderRoute('/create-account')
  const user = userEvent.setup()
  await user.click(screen.getByRole('button', { name: 'Account type Student' }))
  await user.click(screen.getByRole('button', { name: /^Parent / }))
  expect(screen.getByRole('button', { name: 'Account type Parent' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Back to sign in' })).toHaveAttribute('href', '/parent/login')
  await user.click(screen.getByRole('button', { name: 'Account type Parent' }))
  await user.click(screen.getByRole('button', { name: /^Student / }))
  const password = screen.getByLabelText('New password', { exact: true })
  await user.type(password, 'fictional passphrase')
  await user.click(screen.getByRole('button', { name: 'Show new password' }))
  expect(password).toHaveAttribute('type', 'text')
  expect(password).toHaveValue('fictional passphrase')
  await user.click(screen.getByRole('button', { name: 'Hide new password' }))
  expect(password).toHaveAttribute('type', 'password')
})

it('returns from Create account to the landing page and restores role-picker focus on Escape', async () => {
  const router = renderRoute('/create-account')
  const user = userEvent.setup()
  const trigger = screen.getByRole('button', { name: 'Account type Student' })
  trigger.focus()
  await user.keyboard('{Enter}')
  expect(screen.getByRole('dialog', { name: 'Choose your role' })).toBeInTheDocument()
  await user.keyboard('{Escape}')
  await waitFor(() => expect(trigger).toHaveFocus())
  await user.click(screen.getByRole('link', { name: 'Back to landing' }))
  expect(router.state.location.pathname).toBe('/')
  expect(router.state.location.state).toEqual({ accessMotion: 'back' })
  expect(screen.getByRole('heading', { name: 'Know your campus ride.' })).toBeInTheDocument()
})
