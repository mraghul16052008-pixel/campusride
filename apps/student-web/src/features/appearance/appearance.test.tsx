import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import indexHtml from '../../../index.html?raw'
import { routeDefinitions } from '../../app/router'
import { setAppearance, startAppearance } from './appearance'

const root = document.documentElement
const key = 'campusride.appearance'
const bootstrapCode = indexHtml.match(/<script>([\s\S]+?)<\/script>/)?.[1]

function bootstrap(storage: Pick<Storage, 'getItem'> = window.localStorage) {
  if (!bootstrapCode) throw new Error('The pre-render appearance script is missing')
  root.dataset.appearance = 'system'
  new Function('document', 'localStorage', 'window', bootstrapCode)(document, storage, window)
}

function deviceAppearance(initiallyDark: boolean) {
  const media = Object.assign(new EventTarget(), { matches: initiallyDark })
  vi.stubGlobal('matchMedia', vi.fn(() => media))
  return (dark: boolean) => {
    media.matches = dark
    media.dispatchEvent(Object.assign(new Event('change'), { matches: dark }))
  }
}

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
  delete root.dataset.appearance
  delete root.dataset.theme
})

it('defaults to System and applies the device theme before rendering', () => {
  const changeDevice = deviceAppearance(true)
  bootstrap()
  expect(root.dataset.appearance).toBe('system')
  expect(root.dataset.theme).toBe('dark')
  const stop = startAppearance()
  try {
    changeDevice(false)
    expect(root.dataset.theme).toBe('light')
    changeDevice(true)
    expect(root.dataset.theme).toBe('dark')
  } finally {
    stop()
  }
})

it.each(['light', 'dark'] as const)('keeps explicit %s across reloads and device changes', preference => {
  const changeDevice = deviceAppearance(preference === 'light')
  const stop = startAppearance()
  try {
    setAppearance(preference)
    expect(localStorage.getItem(key)).toBe(preference)
    expect(root.dataset.theme).toBe(preference)
    bootstrap()
    expect(root.dataset.appearance).toBe(preference)
    expect(root.dataset.theme).toBe(preference)
    changeDevice(false)
    changeDevice(true)
    expect(root.dataset.theme).toBe(preference)
    expect(root.dataset.appearance).toBe(preference)
  } finally {
    stop()
  }
})

it('persists System and returns to the current device theme', () => {
  deviceAppearance(true)
  setAppearance('light')
  setAppearance('system')
  expect(localStorage.getItem(key)).toBe('system')
  bootstrap()
  expect(root.dataset.appearance).toBe('system')
  expect(root.dataset.theme).toBe('dark')
})

it('ignores an invalid stored preference', () => {
  deviceAppearance(false)
  localStorage.setItem(key, 'other')
  bootstrap()
  expect(root.dataset.appearance).toBe('system')
  expect(root.dataset.theme).toBe('light')
})

it('handles storage errors before render and when choosing a preference', () => {
  deviceAppearance(true)
  bootstrap({ getItem() { throw new DOMException('Storage unavailable', 'SecurityError') } })
  expect(root.dataset.appearance).toBe('system')
  expect(root.dataset.theme).toBe('dark')
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new DOMException('Storage unavailable', 'SecurityError') })
  expect(() => setAppearance('light')).not.toThrow()
  expect(root.dataset.appearance).toBe('light')
  expect(root.dataset.theme).toBe('light')
})

it('supports keyboard selection and preserves the route and existing form state', async () => {
  deviceAppearance(false)
  bootstrap()
  const user = userEvent.setup()
  const router = createMemoryRouter(routeDefinitions, { initialEntries: ['/forgot-password'] })
  const auth = { student: null, loading: false, error: false, hadSession: false, refresh: vi.fn(), login: vi.fn(), logout: vi.fn() }
  render(<AuthContext.Provider value={auth}><RouterProvider router={router} /></AuthContext.Provider>)
  const email = screen.getByRole('textbox', { name: 'Email address' })
  await user.type(email, 'fictional@example.test')
  const trigger = screen.getByRole('button', { name: /Appearance/ })
  trigger.focus()
  await user.keyboard('{Enter}')
  const dialog = within(screen.getByRole('dialog', { name: 'Appearance' }))
  const group = dialog.getByRole('group', { name: 'Appearance preference' })
  const light = within(group).getByRole('radio', { name: 'Light' })
  const dark = within(group).getByRole('radio', { name: 'Dark' })
  const system = within(group).getByRole('radio', { name: 'System' })
  expect(system).toBeChecked()
  expect(light).not.toBeChecked()
  await user.tab()
  expect(system).toHaveFocus()
  await user.keyboard('{ArrowUp}')
  expect(dark).toBeChecked()
  expect(root.dataset.theme).toBe('dark')
  await user.keyboard('{Escape}')
  expect(trigger).toHaveFocus()
  expect(screen.getByRole('button', { name: 'Appearance, Dark selected' })).toBe(trigger)
  expect(screen.getByRole('textbox', { name: 'Email address' })).toBe(email)
  expect(email).toHaveValue('fictional@example.test')
  expect(router.state.location.pathname).toBe('/forgot-password')
  await user.click(screen.getByRole('link', { name: 'CampusRide' }))
  expect(router.state.location.pathname).toBe('/')
  expect(screen.queryByRole('button', { name: /Appearance/ })).not.toBeInTheDocument()
  expect(root.dataset.theme).toBe('dark')
  await user.click(screen.getByRole('link', { name: 'Student sign in' }))
  expect(router.state.location.pathname).toBe('/login')
  expect(screen.queryByRole('button', { name: /Appearance/ })).not.toBeInTheDocument()
  expect(root.dataset.theme).toBe('dark')
  await user.click(screen.getByRole('link', { name: 'Forgot password?' }))
  expect(screen.getByRole('button', { name: 'Appearance, Dark selected' })).toBeInTheDocument()
})
