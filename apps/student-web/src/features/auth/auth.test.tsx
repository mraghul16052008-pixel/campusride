import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, Link, RouterProvider } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthProvider } from './AuthProvider'
import { LoginPage, ForgotPasswordPage } from './AuthPages'
import { ProtectedRoute } from './ProtectedRoute'

afterEach(() => { cleanup(); vi.unstubAllGlobals() })
function response(ok: boolean, status: number, body: unknown) { return { ok, status, json: async () => body } }
it('redirects an unauthenticated student to login', async () => {
 vi.stubGlobal('fetch',vi.fn().mockResolvedValue(response(false,401,{})))
 const router=createMemoryRouter([{element:<ProtectedRoute/>,children:[{path:'/dashboard',element:<h1>Protected</h1>}]},{path:'/login',element:<LoginPage/>}],{initialEntries:['/dashboard']})
 render(<AuthProvider><RouterProvider router={router}/></AuthProvider>)
 expect(await screen.findByRole('heading',{name:'Student sign in'})).toBeInTheDocument()
})
it('sends CSRF-protected login and enters the student area', async () => {
 let authenticated=false
 const fetcher=vi.fn(async (url: string, options?: RequestInit) => {
  if(url.endsWith('/csrf')) return response(true,200,{headerName:'X-CSRF-TOKEN',token:'example-token'})
  if(url.endsWith('/login')) { expect(new Headers(options?.headers).get('X-CSRF-TOKEN')).toBe('example-token'); authenticated=true; return response(true,200,{name:'Demo',role:'STUDENT'}) }
  return authenticated?response(true,200,{name:'Demo',role:'STUDENT'}):response(false,401,{})
 })
 vi.stubGlobal('fetch',fetcher)
 const router=createMemoryRouter([{path:'/login',element:<LoginPage/>},{element:<ProtectedRoute/>,children:[{path:'/dashboard',element:<h1>Protected</h1>}]}],{initialEntries:['/login']})
 render(<AuthProvider><RouterProvider router={router}/></AuthProvider>)
 const user=userEvent.setup(); await user.type(screen.getByLabelText('Email address'),'demo@example.test'); await user.type(screen.getByLabelText('Password'),'correct passphrase'); await user.click(screen.getByRole('button',{name:'Sign in'}))
 expect(await screen.findByRole('heading',{name:'Protected'})).toBeInTheDocument()
})
it('shows generic recovery confirmation', async () => {
 vi.stubGlobal('fetch',vi.fn(async (url:string) => url.endsWith('/csrf')?response(true,200,{headerName:'X-CSRF-TOKEN',token:'example-token'}):response(true,200,{message:'sent'})))
 const router=createMemoryRouter([{path:'/forgot-password',element:<ForgotPasswordPage/>}],{initialEntries:['/forgot-password']})
 render(<RouterProvider router={router}/>)
 const user=userEvent.setup();await user.type(screen.getByLabelText('Email address'),'unknown@example.test');await user.click(screen.getByRole('button',{name:'Send recovery link'}))
 expect(await screen.findByText(/If the account is eligible/)).toBeInTheDocument()
})

it('redirects with a session-ended message after a later session check fails', async () => {
 let valid=true
 vi.stubGlobal('fetch',vi.fn(async () => valid ? response(true,200,{name:'Demo',role:'STUDENT'}) : response(false,401,{})))
 const router=createMemoryRouter([{element:<ProtectedRoute/>,children:[{path:'/dashboard',element:<Link to="/other">Another page</Link>},{path:'/other',element:<h1>Other</h1>}]},{path:'/login',element:<LoginPage/>}],{initialEntries:['/dashboard']})
 render(<AuthProvider><RouterProvider router={router}/></AuthProvider>)
 const link=await screen.findByRole('link',{name:'Another page'}); valid=false; await userEvent.setup().click(link)
 expect(await screen.findByText('Please sign in again to continue.')).toBeInTheDocument()
})
