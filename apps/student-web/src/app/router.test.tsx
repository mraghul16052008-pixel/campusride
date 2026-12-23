import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, MemoryRouter, Route, RouterProvider, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
vi.mock('../features/auth/authContext', () => ({ useAuth: () => ({ student: { name: 'Demo' }, loading: false, error: false, refresh: async () => {}, logout: async () => {} }) }))
import { StudentLayout } from '../layouts/StudentLayout'
import { studentPages } from './routes'
import { routeDefinitions } from './router'

afterEach(cleanup)
it('renders every planned student and account route as unavailable', async () => {
 for (const page of studentPages.filter(item => item.path !== '/profile' && item.path !== '/settings' && item.path !== '/my-bus' && item.path !== '/dashboard' && item.path !== '/route-stops' && item.path !== '/schedule' && item.path !== '/bus-pass' && item.path !== '/notifications' && item.path !== '/fees' && item.path !== '/complaints' && item.path !== '/feedback' && item.path !== '/lost-found')) {
  const view = render(<RouterProvider router={createMemoryRouter(routeDefinitions, { initialEntries: [page.path] })} />)
  expect(await screen.findByRole('heading', { level: 1, name: page.title })).toBeInTheDocument()
  expect(screen.getByText('Not available yet')).toBeInTheDocument()
  view.unmount()
 }
})
it('navigates with keyboard and identifies the active route', async () => {
 const user = userEvent.setup()
 render(<MemoryRouter initialEntries={['/dashboard']}><Routes><Route element={<StudentLayout/>}><Route path="/dashboard" element={<h1>Dashboard page</h1>}/><Route path="/my-bus" element={<h1>My Bus page</h1>}/></Route></Routes></MemoryRouter>)
 const link = screen.getByRole('link', { name: 'My Bus' })
 link.focus(); await user.keyboard('{Enter}')
 expect(screen.getByRole('heading', { name: 'My Bus page' })).toBeInTheDocument()
 expect(link).toHaveAttribute('aria-current', 'page')
 expect(screen.getByRole('link', { name: 'Skip to main content' })).toHaveAttribute('href', '#main-content')
})
it('denies students every staff schedule route', () => {
 for (const path of ['/staff/schedules','/staff/schedules/new','/staff/schedules/fictional','/staff/schedules/fictional/edit']) {
  const view=render(<RouterProvider router={createMemoryRouter(routeDefinitions,{initialEntries:[path]})}/>)
  expect(screen.getByRole('heading',{name:'Access denied'})).toBeInTheDocument()
  expect(screen.queryByLabelText('Publication reason')).not.toBeInTheDocument()
  view.unmount()
 }
})
it('loads the real student dashboard route through the guard',async()=>{render(<RouterProvider router={createMemoryRouter(routeDefinitions,{initialEntries:['/dashboard']})}/>);expect(await screen.findByRole('heading',{level:1,name:'Welcome'})).toBeInTheDocument()})
