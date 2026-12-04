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
    expect(screen.getByRole('heading', { level: 1, name: 'Your campus ride, in view.' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Student' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Staff' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Parent' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'College admin' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /parent|super admin/i })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Student sign in' })).toHaveAttribute('href', '/login')
    expect(screen.getByRole('link', { name: 'Staff sign in' })).toHaveAttribute('href', '/staff/login')
    expect(screen.queryByText('Component showcase')).not.toBeInTheDocument()
    expect(screen.queryByText(/foundation preview/i)).not.toBeInTheDocument()
    expect(fetch).not.toHaveBeenCalled()
  } finally {
    fetch.mockRestore()
  }
})

it.each([
  ['Student sign in', '/login', 'Student sign in'],
  ['Staff sign in', '/staff/login', 'Staff sign in'],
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
