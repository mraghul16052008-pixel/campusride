import { expect, it } from 'vitest'
import { createFixtureFetch } from './fixtureFetch'

const origin = 'https://campusride-beta.example.test'
const read = createFixtureFetch(origin)
const assignmentPath = '/api/v1/students/me/assignments'

it('returns fresh, deterministic fixture reads consistent across student pages', async () => {
  const assignments = await read(assignmentPath)
  const data = await assignments.json()
  const schedule = await (await read('/api/v1/students/me/schedules')).json()
  expect(assignments.headers.get('Cache-Control')).toBe('no-store')
  expect(schedule.serviceDate).toBe(data.serviceDate)
  expect(schedule.inbound.assignment).toEqual(data.inbound)
  expect(schedule.outbound.stops.at(-1).plannedTime).toBeNull()
  data.inbound.bus.name = 'Local mutation'
  expect((await (await read(assignmentPath)).json()).inbound.bus.name).toBe('Harbor Shuttle')
})

it.each(['DRAFT', 'PUBLISHED'])('returns only the requested %s plan in staff previews', async status => {
  const result = await (await read(`/api/v1/staff/schedules?status=${status}`)).json()
  expect(result.items).toHaveLength(1)
  expect(result.items[0].status).toBe(status)
  expect(result.nextCursor).toBeNull()
})

it.each(['POST', 'PUT', 'PATCH', 'DELETE'])('rejects %s even for a supported read path', async method => {
  const request = new Request(origin + assignmentPath, { method })
  const response = await read(request)
  expect(response.status).toBe(405)
  expect(await response.json()).toEqual({ code: 'BETA_READ_ONLY' })
})

it('rejects external origins, real auth and unsupported endpoints', async () => {
  expect((await read('https://outside.example.test' + assignmentPath)).status).toBe(403)
  expect((await read('/api/v1/auth/session')).status).toBe(404)
  expect((await read('/api/v1/auth/login', { method: 'POST', body: '{}' })).status).toBe(405)
  expect((await read('/api/v1/students/me/bus-pass')).status).toBe(404)
  expect((await read('/api/v1/staff/schedules?status=INVALID')).status).toBe(404)
})

it('honors abort signals supplied by existing page hooks', async () => {
  await expect(read(assignmentPath, { signal: AbortSignal.abort() })).rejects.toHaveProperty('name', 'AbortError')
})
