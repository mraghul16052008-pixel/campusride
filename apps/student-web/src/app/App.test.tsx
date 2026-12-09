import { cleanup, render, screen } from '@testing-library/react'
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

it('lists the four roles and links only the available sign-in routes', async () => {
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
  expect(dialog.querySelectorAll('a')).toHaveLength(2)
  expect(screen.getByText('Parent', { selector: 'dialog strong' })).toBeInTheDocument()
  expect(screen.getByText('Driver', { selector: 'dialog strong' })).toBeInTheDocument()
  expect(screen.getAllByText('Sign-in not available in this preview')).toHaveLength(2)
  const staff = dialog.querySelector('a[href="/staff/login"]')
  expect(staff).toHaveAccessibleName('Admin')
  await user.click(staff!)
  expect(router.state.location.pathname).toBe('/staff/login')
})
