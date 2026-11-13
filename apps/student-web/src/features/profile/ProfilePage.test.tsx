import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { ProfilePage } from './ProfilePage'
const refresh=vi.fn(async()=>{})
const alice={name:'Alice',email:'alice@example.test',collegeId:'a',studentNumber:'1',role:'STUDENT'}
const bob={...alice,name:'Bob',email:'bob@example.test',collegeId:'b'}
function page(student:AuthState['student']) { return <AuthContext.Provider value={{student,refresh,loading:false,error:false,hadSession:true,login:vi.fn(),logout:vi.fn()}}><MemoryRouter><ProfilePage/></MemoryRouter></AuthContext.Provider> }
function response(data:unknown,status=200) {return {ok:status===200,status,json:async()=>data} }
afterEach(()=>{cleanup();vi.unstubAllGlobals();vi.clearAllMocks()})
it('shows official read-only information and missing values',async()=>{vi.stubGlobal('fetch',vi.fn(async()=>response({name:'Alice',studentNumber:'S1',collegeName:null})));render(page(alice));expect(await screen.findByText('Alice')).toBeInTheDocument();expect(screen.getByText('S1')).toBeInTheDocument();expect(screen.getByText('Not available')).toBeInTheDocument();expect(screen.getByText(alice.email)).toBeInTheDocument();expect(screen.queryByRole('textbox')).not.toBeInTheDocument();expect(screen.getByRole('link',{name:'View My Bus'})).toHaveAttribute('href','/my-bus')})
it('shows failure and keyboard retry',async()=>{vi.stubGlobal('fetch',vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(response({name:'Alice',studentNumber:'1',collegeName:'Fictional College'})));render(page(alice));const button=await screen.findByRole('button',{name:'Retry profile'});button.focus();await userEvent.keyboard('{Enter}');expect(await screen.findByText('Fictional College')).toBeInTheDocument()})
it.each([401,403])('hides private data on rejection %s',async status=>{vi.stubGlobal('fetch',vi.fn(async()=>response({},status)));render(page(alice));await waitFor(()=>expect(refresh).toHaveBeenCalled());expect(screen.queryByText(alice.email)).not.toBeInTheDocument();if(status===401) expect(screen.getByRole('status')).toHaveTextContent('Checking your session');else expect(screen.getByText('Profile unavailable')).toBeInTheDocument()})
it('ignores delayed old account data and clears on sign out',async()=>{let resolve:(x:ReturnType<typeof response>)=>void=()=>{};const delayed=new Promise<ReturnType<typeof response>>(r=>{resolve=r});const fetcher=vi.fn().mockReturnValueOnce(delayed).mockResolvedValueOnce(response({name:'Bob',studentNumber:'2',collegeName:'Bob College'}));vi.stubGlobal('fetch',fetcher);const view=render(page(alice));view.rerender(page(bob));expect(await screen.findByText('Bob College')).toBeInTheDocument();await act(async()=>resolve(response({name:'Alice',studentNumber:'1',collegeName:'Alice College'})));expect(screen.queryByText('Alice College')).not.toBeInTheDocument();view.rerender(page(null));expect(screen.queryByText('Bob College')).not.toBeInTheDocument()})
