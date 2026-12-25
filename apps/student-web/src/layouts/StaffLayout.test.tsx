import { StaffLayout as LazyStaffLayout } from '../app/lazyPages'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, matchRoutes, MemoryRouter, Route, RouterProvider, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../features/auth/authContext'
import type { AuthState } from '../features/auth/authContext'
import { StaffGuard } from '../features/staff/StaffPages'
import { routeDefinitions } from '../app/router'
import { StaffLayout } from './StaffLayout'

const staff = { name: 'Fictional staff', collegeName: 'Fictional college', sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const }
const auth = (extra: Partial<AuthState> = {}): AuthState => ({ student: null, staff, hadSession: true, loading: false, error: false, refresh: vi.fn().mockResolvedValue(undefined), login: vi.fn(), logout: vi.fn().mockResolvedValue(undefined), ...extra })
const paths = [
 ['/staff','Overview'], ['/staff/account','Staff Account / Session'], ['/staff/fleet','Fleet'], ['/staff/fleet/new','Fleet'], ['/staff/fleet/bus-1','Fleet'],
 ['/staff/routes','Routes & Stops'], ['/staff/routes/new','Routes & Stops'], ['/staff/routes/route-1','Routes & Stops'],
 ['/staff/assignments','Student Assignments'], ['/staff/assignments/new','Student Assignments'], ['/staff/assignments/a-1','Student Assignments'],
 ['/staff/schedules','Planned Schedules'], ['/staff/schedules/new','Planned Schedules'], ['/staff/schedules/s-1','Planned Schedules'], ['/staff/schedules/s-1/edit','Planned Schedules'],
]
afterEach(() => { cleanup(); vi.restoreAllMocks() })
function show(path: string, state = auth()) {
 return render(<AuthContext.Provider value={state}><MemoryRouter initialEntries={[path]}><Routes><Route element={<StaffGuard/>}><Route element={<StaffLayout/>}><Route path="/staff/*" element={<h1>Protected staff content</h1>}/></Route></Route><Route path="/staff/login" element={<h1>Staff sign in</h1>}/></Routes></MemoryRouter></AuthContext.Provider>)
}
it('keeps all existing staff URLs behind the guard and shell, with the correct active section', async () => {
 for (const [path, title] of paths) {
  const matches = matchRoutes(routeDefinitions, path)!
  expect(matches.some(m => m.route.element?.type === StaffGuard)).toBe(true)
  expect(matches.some(m => m.route.element?.props?.page === LazyStaffLayout)).toBe(true)
  const view = show(path)
  expect(within(await screen.findByRole('navigation', { name: 'Staff navigation' })).getByRole('link', { name: title })).toHaveAttribute('aria-current', 'page')
  expect(screen.getByRole('link', { name: 'Skip to main content' })).toHaveAttribute('href', '#staff-main')
  view.unmount()
 }
})
it('denies students and redirects anonymous and expired sessions', () => {
 const student = {name:'Student',email:'student@example.test',studentNumber:'1',collegeId:'one',role:'STUDENT'}
 for (const state of [auth({staff:null,student}), auth({staff:null,hadSession:false}), auth({staff:null,hadSession:true})]) {
  const view = show('/staff/fleet/bus-1',state)
  expect(screen.queryByText('Protected staff content')).not.toBeInTheDocument()
  expect(screen.getByRole('heading', { name: state.student ? 'Access denied' : 'Staff sign in' })).toBeInTheDocument()
  view.unmount()
 }
})
it('removes protected content and drawer when the session is revoked or switched', async () => {
 const renderTree = (state: AuthState) => <AuthContext.Provider value={state}><MemoryRouter initialEntries={['/staff/fleet']}><Routes><Route element={<StaffGuard/>}><Route element={<StaffLayout/>}><Route path="/staff/fleet" element={<h1>Protected staff content</h1>}/></Route></Route><Route path="/staff/login" element={<h1>Staff sign in</h1>}/></Routes></MemoryRouter></AuthContext.Provider>
 const view=render(renderTree(auth())); const user=userEvent.setup()
 await user.click(screen.getByRole('button',{name:'Open staff navigation'}))
 expect(screen.getByRole('dialog',{name:'Staff navigation'})).toBeInTheDocument()
 view.rerender(renderTree(auth({staff:null,loading:true})))
 expect(screen.queryByText('Protected staff content')).not.toBeInTheDocument()
 expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
 view.rerender(renderTree(auth({staff:{...staff,name:'Other staff',collegeName:'Other college'}})))
 expect(screen.getByText('Other staff')).toBeInTheDocument()
 expect(screen.queryByText('Fictional staff')).not.toBeInTheDocument()
})
it('opens the drawer with keyboard and restores focus on Escape', async () => {
 show('/staff');const user=userEvent.setup();const trigger=screen.getByRole('button',{name:'Open staff navigation'})
 trigger.focus();await user.keyboard('{Enter}')
 const dialog=screen.getByRole('dialog',{name:'Staff navigation'})
 expect(within(dialog).getByRole('link',{name:'Fleet'})).toBeInTheDocument()
 await user.keyboard('{Escape}')
 expect(screen.queryByRole('dialog')).not.toBeInTheDocument();expect(trigger).toHaveFocus()
})
it('closes the drawer on navigation and reaches the selected page', async () => {
 const router=createMemoryRouter([{element:<StaffLayout/>,children:[{path:'/staff',element:<h1>Overview content</h1>},{path:'/staff/fleet',element:<h1>Fleet content</h1>}]}],{initialEntries:['/staff']})
 render(<AuthContext.Provider value={auth()}><RouterProvider router={router}/></AuthContext.Provider>)
 const user=userEvent.setup();await user.click(screen.getByRole('button',{name:'Open staff navigation'}))
 await user.click(within(screen.getByRole('dialog')).getByRole('link',{name:'Fleet'}))
 expect(screen.queryByRole('dialog')).not.toBeInTheDocument();expect(screen.getByRole('heading',{name:'Fleet content'})).toBeInTheDocument()
})
it('marks the account page active in the mobile drawer', async () => {
 show('/staff/account');const user=userEvent.setup();await user.click(screen.getByRole('button',{name:'Open staff navigation'}))
 expect(within(screen.getByRole('dialog')).getByRole('link',{name:'Staff Account / Session'})).toHaveAttribute('aria-current','page')
})
it('guards account and overview against anonymous and student access', () => {
 const student={name:'Student',email:'student@example.test',studentNumber:'1',collegeId:'one',role:'STUDENT'}
 for(const path of ['/staff','/staff/account'])for(const state of [auth({staff:null,student}),auth({staff:null,hadSession:false}),auth({staff:null,hadSession:true})]){
  const view=show(path,state);expect(screen.queryByText('Protected staff content')).not.toBeInTheDocument();expect(screen.getByRole('heading',{name:state.student?'Access denied':'Staff sign in'})).toBeInTheDocument();view.unmount()
 }
})
it('signs out through the existing auth action and returns to staff sign in', async () => {
 const logout=vi.fn().mockResolvedValue(undefined)
 const router=createMemoryRouter([{element:<StaffLayout/>,children:[{path:'/staff',element:<h1>Overview content</h1>}]},{path:'/staff/login',element:<h1>Staff sign in</h1>}],{initialEntries:['/staff']})
 render(<AuthContext.Provider value={auth({logout})}><RouterProvider router={router}/></AuthContext.Provider>)
 await userEvent.setup().click(screen.getByRole('button',{name:'Sign out'}))
 expect(logout).toHaveBeenCalledOnce()
 expect(await screen.findByRole('heading',{name:'Staff sign in'})).toBeInTheDocument()
})
