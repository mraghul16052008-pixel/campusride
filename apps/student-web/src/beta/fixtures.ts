import type { Staff, Student } from '../features/auth/authApi'
import type { Profile } from '../features/dashboard/profileApi'
import type { Bus } from '../features/fleet/fleetApi'
import type { Assignment, Assignments } from '../features/my-bus/myBusApi'
import type { Schedules } from '../features/schedule/scheduleApi'
import type { RouteRow } from '../features/staff-routes/routeApi'
import type { Schedule } from '../features/staff-schedules/scheduleManagementApi'

const collegeName = 'Fictional Harbor College'
const calendar = { serviceDate: '2026-12-04', timezone: 'Asia/Kolkata' }
const createdAt = '2026-12-01T00:00:00Z'
const validFrom = '2026-12-01'
const bus = { id: 'beta-bus', code: 'DEMO-07', displayName: 'Harbor Shuttle', capacity: 32, status: 'ACTIVE', version: 0, createdAt } satisfies Bus
const station = { code: 'STATION', name: 'Harbor station', order: 1 }
const library = { code: 'LIBRARY', name: 'Library entrance', order: 2 }
const campus = { code: 'CAMPUS', name: 'North campus gate', order: 3 }
const morning = [station, library, campus]
const evening = [campus, library, station].map((stop, index) => ({ ...stop, order: index + 1 }))

export const demoStudent = {
  name: 'Demo Student', email: 'student@example.test', collegeId: 'beta-college',
  studentNumber: 'DEMO-001', role: 'STUDENT',
} satisfies Student
export const demoStaff = {
  name: 'Demo Transport Admin', collegeName, role: 'TRANSPORT_ADMIN', sessionBinding: 'beta-fixture-only',
} satisfies Staff

const profile = { name: demoStudent.name, collegeName, studentNumber: demoStudent.studentNumber } satisfies Profile
const assignedBus: Assignment['bus'] = { code: bus.code, name: bus.displayName, status: bus.status, capacity: bus.capacity }
const inbound: Assignment = {
  direction: 'INBOUND', bus: assignedBus, route: { code: 'HB-IN', name: 'Harbor campus loop', stops: morning },
  boardingStop: morning[1], alightingStop: morning[2], validFrom, validThrough: null,
}
const outbound: Assignment = {
  direction: 'OUTBOUND', bus: assignedBus, route: { code: 'HB-OUT', name: 'Harbor return loop', stops: evening },
  boardingStop: evening[0], alightingStop: evening[1], validFrom, validThrough: null,
}
const assignments = { ...calendar, inbound, outbound } satisfies Assignments
const schedules = {
  ...calendar,
  inbound: {
    state: 'PLANNED', reason: null, assignment: inbound,
    stops: morning.map((stop, index) => ({ ...stop, plannedTime: ['08:00:00', '08:10:00', '08:25:00'][index] })),
  },
  outbound: {
    state: 'SPECIAL', reason: 'Fictional college event schedule.', assignment: outbound,
    stops: evening.map((stop, index) => ({ ...stop, plannedTime: ['17:05:00', '17:20:00', null][index] })),
  },
} satisfies Schedules

const routes = [inbound, outbound].map((item, index): RouteRow => ({
  id: `beta-route-${index}`, code: item.route.code, name: item.route.name, status: 'ACTIVE', direction: item.direction, createdAt,
}))
const previewSchedules: Record<'DRAFT' | 'PUBLISHED', Schedule> = {
  DRAFT: {
    ...calendar, id: 'beta-draft', routeId: routes[1].id, routeCode: outbound.route.code,
    routeName: outbound.route.name, routeStatus: 'ACTIVE', direction: 'OUTBOUND', status: 'DRAFT',
    managementVersion: 0, managedByStaff: true, effectiveFrom: '2026-12-07', effectiveThrough: null,
    applicability: 'FUTURE', weekdays: [1, 2, 3, 4, 5], stops: [],
  },
  PUBLISHED: {
    ...calendar, id: 'beta-published', routeId: routes[0].id, routeCode: inbound.route.code,
    routeName: inbound.route.name, routeStatus: 'ACTIVE', direction: 'INBOUND', status: 'PUBLISHED',
    managementVersion: 1, managedByStaff: true, effectiveFrom: validFrom, effectiveThrough: null,
    applicability: 'CURRENT', weekdays: [1, 2, 3, 4, 5], stops: [],
  },
}

const records = new Map<string, unknown>([
  ['/api/v1/students/me', profile],
  ['/api/v1/students/me/assignments', assignments],
  ['/api/v1/students/me/schedules', schedules],
  ['/api/v1/staff/fleet/buses', { items: [bus], nextCursor: null }],
  ['/api/v1/staff/routes', { items: routes, nextCursor: null }],
])

export function readFixture(path: string, query: string): unknown {
  if (path === '/api/v1/staff/schedules') {
    const status = new URLSearchParams(query).get('status')
    if (status === 'DRAFT' || status === 'PUBLISHED') return { items: [previewSchedules[status]], nextCursor: null }
    return undefined
  }
  return records.get(path)
}
