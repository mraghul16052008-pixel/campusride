import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MyBusPage } from './MyBusPage'

const refresh = vi.fn(async () => {})
vi.mock('../auth/authContext', () => ({ useAuth: () => ({ refresh, student: { email: 'rider@example.test', collegeId: 'college' } }) }))
const first = { code: 'A', name: 'First stop', order: 1 }
const last = { code: 'B', name: 'Last stop', order: 2 }
const assignment = { direction: 'INBOUND', bus: { code: 'B1', name: 'College bus', status: 'ACTIVE', capacity: 40 }, route: { code: 'R1', name: 'College route', stops: [first, last] }, boardingStop: first, alightingStop: last, validFrom: '2026-01-01', validThrough: null }
const data = { serviceDate: '2026-11-12', timezone: 'UTC', inbound: assignment, outbound: null }
const response = (body: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(body), { status }))
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.clearAllMocks() })
describe('My Bus', () => {
 it('shows the official route and switches to an empty evening assignment with keyboard access', async () => {
  const fetchMock = vi.fn(() => response(data)); vi.stubGlobal('fetch', fetchMock)
  render(<MemoryRouter><MyBusPage /></MemoryRouter>)
  expect(await screen.findByText('College bus')).toBeInTheDocument()
  expect(screen.getByText('College route')).toBeInTheDocument()
  expect(screen.getAllByText('First stop')).toHaveLength(2)
  expect(screen.getByRole('list').textContent).toMatch(/First stop.*Your boarding stop.*Last stop.*Your alighting stop/)
  expect(screen.getByRole('link', { name: 'View Transport Schedule' })).toHaveAttribute('href', '/schedule')
  const evening = screen.getByRole('button', { name: /Evening/ })
  evening.focus(); await userEvent.keyboard('{Enter}')
  expect(screen.getByText('No evening assignment')).toBeInTheDocument()
  expect(evening).toHaveAttribute('aria-pressed', 'true')
  expect(fetchMock).toHaveBeenCalledTimes(1)
 })
 it('shows an unavailable bus without losing the assignment', async () => {
  vi.stubGlobal('fetch', vi.fn(() => response({ ...data, inbound: { ...assignment, bus: { ...assignment.bus, status: 'MAINTENANCE' } } })))
  render(<MemoryRouter><MyBusPage /></MemoryRouter>)
  expect(await screen.findByText('Bus currently unavailable')).toBeInTheDocument()
  expect(screen.getByText('College bus')).toBeInTheDocument()
 })
 it('allows retry after a backend error', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValueOnce(new Error('offline')).mockImplementationOnce(() => response(data)))
  render(<MemoryRouter><MyBusPage /></MemoryRouter>)
  expect(await screen.findByText('Unable to load your assignment')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText('College bus')).toBeInTheDocument()
 })
 it('refreshes authentication when the session has expired', async () => {
  vi.stubGlobal('fetch', vi.fn(() => response({}, 401)))
  render(<MemoryRouter><MyBusPage /></MemoryRouter>)
  await waitFor(() => expect(refresh).toHaveBeenCalled())
  expect(screen.getByRole('status')).toHaveTextContent('Checking your session')
  expect(screen.queryByText('College bus')).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'View Transport Schedule' })).not.toBeInTheDocument()
 })
})

it('explicitly reports an empty stop list without losing the verified boarding and alighting stops', async () => {
  vi.stubGlobal('fetch', vi.fn(() => response({ ...data, inbound: { ...assignment, route: { ...assignment.route, stops: [] } } })))
  render(<MemoryRouter><MyBusPage /></MemoryRouter>)
  expect(await screen.findByText('No stops are listed for this route.')).toBeInTheDocument()
  expect(screen.getByText('First stop')).toBeInTheDocument()
  expect(screen.getByText('Last stop')).toBeInTheDocument()
})
