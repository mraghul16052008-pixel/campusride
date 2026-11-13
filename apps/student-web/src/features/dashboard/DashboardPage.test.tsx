import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { DashboardPage } from './DashboardPage'

const refresh = vi.fn(async () => {})
const alice = { name: 'Alice', email: 'alice@example.test', collegeId: 'a', studentNumber: '1', role: 'STUDENT' }
const bob = { ...alice, name: 'Bob', email: 'bob@example.test', collegeId: 'b' }
const auth = (student: AuthState['student']): AuthState => ({ student, refresh, loading: false, error: false, hadSession: true, login: vi.fn(), logout: vi.fn() })
const stop = (name: string, order: number) => ({ code: name, name, order })
const bus = (status = 'ACTIVE', name = 'Fictional bus') => ({ direction: 'INBOUND', bus: { code: 'B1', name, status, capacity: 40 }, route: { code: 'R1', name: 'Campus route', stops: [] }, boardingStop: stop('Board here', 1), alightingStop: stop('Alight here', 2), validFrom: '2026-01-01', validThrough: null })
const data = (inbound: unknown = bus(), outbound: unknown = bus('ACTIVE', 'Evening bus')) => ({ serviceDate: '2026-11-12', timezone: 'UTC', inbound, outbound })
const response = (body: unknown, status = 200) => ({ ok: status >= 200 && status < 300, status, json: async () => body })
const wrap = (student: AuthState['student']) => <AuthContext.Provider value={auth(student)}><MemoryRouter><DashboardPage/></MemoryRouter></AuthContext.Provider>
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.clearAllMocks() })

describe('student dashboard', () => {
 it('shows both assignments, the college service date and keyboard-accessible links', async () => {
  const fetcher = vi.fn(async (url: string) => url.endsWith('/assignments') ? response(data()) : response({ name: 'Alice', collegeName: 'Fictional College' }))
  vi.stubGlobal('fetch', fetcher); render(wrap(alice))
  expect(await screen.findByRole('heading', { name: 'Welcome, Alice' })).toBeInTheDocument()
  expect(await screen.findByText('Fictional bus')).toBeInTheDocument()
  expect(screen.getByText('Evening bus')).toBeInTheDocument()
  expect(screen.getByText('Morning · Inbound')).toBeInTheDocument()
  expect(screen.getByText('Evening · Outbound')).toBeInTheDocument()
  expect(screen.getByText(/2026-11-12 · UTC/)).toBeInTheDocument()
  expect(screen.getAllByText('Board here')).toHaveLength(2)
  expect(screen.getAllByText('Alight here')).toHaveLength(2)
  const link = screen.getByRole('link', { name: /My Bus: view your full route/ }); link.focus()
  expect(link).toHaveFocus(); expect(link).toHaveAttribute('href', '/my-bus')
  expect(screen.getByRole('link', { name: /Profile: view your official information/i })).toHaveAttribute('href', '/profile')
  expect(fetcher).toHaveBeenCalledTimes(2)
 })
 it('provides missing and unavailable states without hiding official assignments', async () => {
  vi.stubGlobal('fetch', vi.fn(async (url: string) => url.endsWith('/assignments') ? response(data(null, bus('MAINTENANCE'))) : response({ name: '', collegeName: 'Fictional College' })))
  render(wrap(alice))
  expect(await screen.findByRole('heading', { name: /^Welcome$/ })).toBeInTheDocument()
  expect(await screen.findByText('No morning assignment')).toBeInTheDocument()
  expect(screen.getByText('In maintenance')).toBeInTheDocument()
  expect(screen.getByText('Bus currently unavailable')).toBeInTheDocument()
  expect(screen.getByText('Fictional bus')).toBeInTheDocument()
 })
 it('shows an inactive bus and an unassigned evening', async () => {
  vi.stubGlobal('fetch', vi.fn(async (url: string) => url.endsWith('/assignments') ? response(data(bus('INACTIVE'), null)) : response({ name: 'Alice', collegeName: 'Fictional College' })))
  render(wrap(alice))
  expect(await screen.findByText('Inactive')).toBeInTheDocument()
  expect(screen.getByText('No evening assignment')).toBeInTheDocument()
 })
 it('retries profile and transport independently after backend failures', async () => {
  let profiles = 0, assignments = 0
  vi.stubGlobal('fetch', vi.fn(async (url: string) => {
   if (url.endsWith('/assignments')) return ++assignments === 1 ? response({}, 503) : response(data())
   return ++profiles === 1 ? response({}, 500) : response({ name: 'Alice', collegeName: 'Fictional College' })
  }))
  render(wrap(alice))
  expect(await screen.findByText('Transport information is not configured')).toBeInTheDocument()
  expect(await screen.findByText('Unable to load your profile')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Retry profile' }))
  await userEvent.click(screen.getByRole('button', { name: 'Retry assignments' }))
  expect(await screen.findByRole('heading', { name: 'Welcome, Alice' })).toBeInTheDocument()
  expect(await screen.findByText('Fictional bus')).toBeInTheDocument()
 })
 it('hides all student data and refreshes the session on a revoked request', async () => {
  vi.stubGlobal('fetch', vi.fn(async (url: string) => url.endsWith('/assignments') ? response({}, 401) : response({ name: 'Alice', collegeName: 'Fictional College' })))
  render(wrap(alice))
  await waitFor(() => expect(refresh).toHaveBeenCalled())
  expect(screen.getByRole('status')).toHaveTextContent('Checking your session')
  expect(screen.queryByText('Fictional College')).not.toBeInTheDocument()
 })
 it('clears old data on identity change and ignores late responses from the old session', async () => {
  let resolveOld: (value: ReturnType<typeof response>) => void = () => {}
  const oldAssignments = new Promise<ReturnType<typeof response>>(resolve => { resolveOld = resolve })
  let current = 'alice'
  vi.stubGlobal('fetch', vi.fn((url: string) => {
   if (current === 'alice') return url.endsWith('/assignments') ? oldAssignments : Promise.resolve(response({ name: 'Alice', collegeName: 'Alice College' }))
   return Promise.resolve(url.endsWith('/assignments') ? response(data(bus('ACTIVE', 'Bob bus'), null)) : response({ name: 'Bob', collegeName: 'Bob College' }))
  }))
  const view = render(wrap(alice))
  expect(await screen.findByText('Alice College')).toBeInTheDocument()
  current = 'bob'; view.rerender(wrap(bob))
  expect(screen.queryByText('Alice College')).not.toBeInTheDocument()
  expect(await screen.findByText('Bob bus')).toBeInTheDocument()
  await act(async () => resolveOld(response(data(bus('ACTIVE', 'Alice bus'), null))))
  expect(screen.queryByText('Alice bus')).not.toBeInTheDocument()
  expect(screen.getByText('Bob College')).toBeInTheDocument()
  view.rerender(wrap(null))
  expect(screen.queryByText('Bob College')).not.toBeInTheDocument()
  expect(screen.queryByText('Bob bus')).not.toBeInTheDocument()
 })
 it('shows a network error and allows keyboard retry', async () => {
  let calls = 0
  vi.stubGlobal('fetch', vi.fn(async (url: string) => url.endsWith('/assignments') && ++calls === 1 ? Promise.reject(new Error('offline')) : url.endsWith('/assignments') ? response(data()) : response({ name: 'Alice', collegeName: 'Fictional College' })))
  render(wrap(alice)); expect(await screen.findByText('Unable to load your assignments')).toBeInTheDocument()
  const button = screen.getByRole('button', { name: 'Retry assignments' }); button.focus(); await userEvent.keyboard('{Enter}')
  expect(await screen.findByText('Fictional bus')).toBeInTheDocument()
  expect(within(screen.getByRole('region', { name: 'Your official transport' })).getByText('Morning · Inbound')).toBeInTheDocument()
 })
})
