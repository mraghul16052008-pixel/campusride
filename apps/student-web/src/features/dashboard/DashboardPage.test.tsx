import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { DashboardPage } from './DashboardPage'

const refresh = vi.fn(async () => {})
const alice = { name: 'Alice', email: 'alice@example.test', collegeId: 'a', studentNumber: '1', role: 'STUDENT' }
const bob = { ...alice, name: 'Bob', email: 'bob@example.test', collegeId: 'b' }
const auth = (student: AuthState['student']): AuthState => ({ student, refresh, loading: false, error: false, hadSession: true, login: vi.fn(), logout: vi.fn() })
const boardingStop = { code: 'board', name: 'Library gate', order: 2 }
const otherStop = { code: 'other', name: 'West gate', order: 1, plannedTime: '07:00:00' }
const bus = (status = 'ACTIVE', name = 'Fictional bus') => ({
  direction: 'INBOUND', bus: { code: 'B1', name, status, capacity: 40 },
  route: { code: 'R1', name: 'Campus route', stops: [] },
  boardingStop, alightingStop: otherStop, validFrom: '2026-01-01', validThrough: null,
})
const direction = (state: string, assignment: unknown = bus(), plannedTime: string | null = '08:20:00') => ({
  state, assignment, reason: null, stops: [otherStop, { ...boardingStop, plannedTime }],
})
const schedules = (inbound: unknown = direction('PLANNED'), outbound: unknown = direction('SPECIAL', bus('ACTIVE', 'Evening bus'), '17:35:30')) => ({
  serviceDate: '2026-11-12', timezone: 'Asia/Kolkata', inbound, outbound,
})
const response = (body: unknown, status = 200) => ({ ok: status >= 200 && status < 300, status, json: async () => body })
const wrap = (student: AuthState['student']) => <AuthContext.Provider value={auth(student)}><MemoryRouter><DashboardPage /></MemoryRouter></AuthContext.Provider>
const profile = { name: 'Alice', collegeName: 'Fictional College' }
const isSchedule = (url: string) => url.endsWith('/schedules')
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.clearAllMocks() })

it('shows the college service date, directions and only the assigned stop times', async () => {
  const fetcher = vi.fn(async (url: string) => response(isSchedule(url) ? schedules() : profile))
  vi.stubGlobal('fetch', fetcher)
  const { container } = render(wrap(alice))
  expect(await screen.findByRole('heading', { name: 'Welcome, Alice' })).toBeInTheDocument()
  const region = screen.getByRole('region', { name: 'Your planned rides' })
  const [inbound, outbound] = await within(region).findAllByRole('article')
  expect(within(inbound).getByRole('heading', { name: 'Inbound' })).toBeInTheDocument()
  expect(within(inbound).getByText('Planned schedule')).toBeInTheDocument()
  expect(within(inbound).getByText('08:20')).toHaveAttribute('datetime', '08:20:00')
  expect(within(outbound).getByRole('heading', { name: 'Outbound' })).toBeInTheDocument()
  expect(within(outbound).getByText('17:35:30')).toBeInTheDocument()
  expect(screen.getByText('2026-11-12', { selector: 'time' }).parentElement).toHaveTextContent('2026-11-12 · Asia/Kolkata')
  expect(screen.getAllByText('Library gate')).toHaveLength(2)
  expect(screen.queryByText('07:00')).not.toBeInTheDocument()
  expect(container.querySelector('canvas')).toBeNull()
  for (const [name, href] of [['My Bus', '/my-bus'], ['Digital Bus Pass', '/bus-pass'], ['Transport Schedule', '/schedule'], ['Campus notices', '/notifications'], ['Profile', '/profile']]) {
    const link = screen.getByRole('link', { name })
    link.focus()
    expect(link).toHaveFocus()
    expect(link).toHaveAttribute('href', href)
  }
  expect(fetcher).toHaveBeenCalledTimes(2)
})

it.each([
  ['NO_ASSIGNMENT', 'No assignment'],
  ['NO_SCHEDULE', 'No published schedule'],
  ['NO_SERVICE', 'No planned service'],
  ['CLOSED', 'College closure'],
  ['CANCELLED', 'Planned service cancelled'],
])('reports %s and suppresses pickup times outside a planned run', async (state, label) => {
  vi.stubGlobal('fetch', vi.fn(async (url: string) => response(isSchedule(url)
    ? schedules(direction(state, state === 'NO_ASSIGNMENT' ? null : bus('MAINTENANCE')), direction('PLANNED', bus(), null))
    : profile)))
  render(wrap(alice))
  expect(await screen.findByText(label)).toBeInTheDocument()
  expect(screen.queryByText('08:20')).not.toBeInTheDocument()
  expect(screen.getByText('Time not provided')).toBeInTheDocument()
  if (state !== 'NO_ASSIGNMENT') expect(screen.getByText('Bus currently unavailable')).toBeInTheDocument()
})

it('does not substitute another stop time when the assigned stop has no timetable entry', async () => {
  const inbound = { ...direction('PLANNED'), stops: [otherStop] }
  vi.stubGlobal('fetch', vi.fn(async (url: string) => response(isSchedule(url) ? schedules(inbound) : profile)))
  render(wrap(alice))
  expect(await screen.findByText('Time not provided')).toBeInTheDocument()
  expect(screen.queryByText('07:00')).not.toBeInTheDocument()
})

it('distinguishes initial loading from a refresh and replaces the old service result', async () => {
  let initial!: (value: ReturnType<typeof response>) => void
  let refreshed!: (value: ReturnType<typeof response>) => void
  const waiting = new Promise<ReturnType<typeof response>>(resolve => { initial = resolve })
  const reloading = new Promise<ReturnType<typeof response>>(resolve => { refreshed = resolve })
  let calls = 0
  vi.stubGlobal('fetch', vi.fn((url: string) => isSchedule(url) ? (++calls === 1 ? waiting : reloading) : Promise.resolve(response(profile))))
  render(wrap(alice))
  expect(screen.getByText('Loading your planned rides…')).toBeInTheDocument()
  await act(async () => initial(response(schedules())))
  const refreshButton = screen.getByRole('button', { name: 'Refresh rides' })
  refreshButton.focus()
  await userEvent.keyboard('{Enter}')
  expect(refreshButton).toHaveFocus()
  expect(screen.getByText('Refreshing your planned rides…')).toBeInTheDocument()
  expect(screen.queryByText('08:20')).not.toBeInTheDocument()
  await act(async () => refreshed(response({ ...schedules(), serviceDate: '2026-11-13' })))
  expect(screen.getByText('2026-11-13', { selector: 'time' }).parentElement).toHaveTextContent('2026-11-13 · Asia/Kolkata')
  expect(screen.queryByText('Refreshing your planned rides…')).not.toBeInTheDocument()
})

it('keeps profile and planned rides independent and retries each without reloading the other', async () => {
  let profiles = 0
  let plans = 0
  vi.stubGlobal('fetch', vi.fn(async (url: string) => {
    if (isSchedule(url)) return ++plans === 1 ? response({}, 503) : response(schedules())
    return ++profiles === 1 ? response({}, 500) : response(profile)
  }))
  render(wrap(alice))
  expect(await screen.findByText('Transport information is not configured')).toBeInTheDocument()
  expect(await screen.findByText('Unable to load your profile')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Retry rides' }))
  expect(await screen.findByText('Planned schedule')).toBeInTheDocument()
  expect(screen.getByText('Unable to load your profile')).toBeInTheDocument()
  expect(profiles).toBe(1)
  await userEvent.click(screen.getByRole('button', { name: 'Retry profile' }))
  expect(await screen.findByRole('heading', { name: 'Welcome, Alice' })).toBeInTheDocument()
  expect(plans).toBe(2)
})

it.each([401, 403])('quarantines profile, ride data and shortcuts when the schedule returns %s', async status => {
  let calls = 0
  vi.stubGlobal('fetch', vi.fn(async (url: string) => isSchedule(url) && ++calls > 1 ? response({}, status) : response(isSchedule(url) ? schedules() : profile)))
  render(wrap(alice))
  const refreshButton = await screen.findByRole('button', { name: 'Refresh rides' })
  await userEvent.click(refreshButton)
  await waitFor(() => expect(refresh).toHaveBeenCalledOnce())
  expect(screen.getByRole('status')).toHaveTextContent('Checking your session')
  expect(screen.queryByText('Fictional College')).not.toBeInTheDocument()
  expect(screen.queryByText('Campus route')).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'My Bus' })).not.toBeInTheDocument()
})

it('clears old data on identity change and ignores late responses from the previous session', async () => {
  let resolveOld!: (value: ReturnType<typeof response>) => void
  const oldSchedules = new Promise<ReturnType<typeof response>>(resolve => { resolveOld = resolve })
  let current = 'alice'
  const fetcher = vi.fn<(url: string, options: { signal: AbortSignal }) => Promise<ReturnType<typeof response>>>(url => {
    if (current === 'alice') return isSchedule(url) ? oldSchedules : Promise.resolve(response({ ...profile, collegeName: 'Alice College' }))
    return Promise.resolve(response(isSchedule(url) ? schedules(direction('PLANNED', bus('ACTIVE', 'Bob bus'))) : { name: 'Bob', collegeName: 'Bob College' }))
  })
  vi.stubGlobal('fetch', fetcher)
  const view = render(wrap(alice))
  expect(await screen.findByText('Alice College')).toBeInTheDocument()
  const oldSignal = fetcher.mock.calls.find(([url]) => isSchedule(url))?.[1].signal
  current = 'bob'
  view.rerender(wrap(bob))
  expect(oldSignal?.aborted).toBe(true)
  expect(screen.queryByText('Alice College')).not.toBeInTheDocument()
  expect(await screen.findByText(/Bob bus/)).toBeInTheDocument()
  await act(async () => resolveOld(response(schedules(direction('PLANNED', bus('ACTIVE', 'Alice bus'))))))
  expect(screen.queryByText(/Alice bus/)).not.toBeInTheDocument()
  expect(screen.getByText('Bob College')).toBeInTheDocument()
  view.rerender(wrap(null))
  expect(screen.queryByText('Bob College')).not.toBeInTheDocument()
  expect(screen.queryByText(/Bob bus/)).not.toBeInTheDocument()
})
