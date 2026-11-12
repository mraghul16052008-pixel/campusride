import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { TransportSchedulePage } from './TransportSchedulePage'
const { refresh } = vi.hoisted(() => ({ refresh: vi.fn(async()=>{}) }))
vi.mock('../auth/authContext', () => ({ useAuth: () => ({ student:{email:'fictional@example.test',collegeId:'c'},refresh }) }))
const stops=[{code:'a',name:'First stop',order:1,plannedTime:'08:00:00'},{code:'b',name:'Last stop',order:2,plannedTime:null}]
const assignment={direction:'INBOUND',bus:{name:'Fictional bus',code:'B1',status:'ACTIVE'},route:{name:'Fictional route',code:'R1',stops},boardingStop:stops[0],alightingStop:stops[1]}
const payload=(state:string)=>({serviceDate:'2026-11-12',timezone:'UTC',inbound:{state,reason:state==='SPECIAL'?'Examination day':null,assignment,stops},outbound:{state:'NO_ASSIGNMENT',reason:null,assignment:null,stops:[]}})
afterEach(()=>{cleanup();vi.unstubAllGlobals();vi.clearAllMocks()})
it('shows planned time, missing time, route highlights and truthful service language',async()=>{
 vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify(payload('PLANNED')))))
 render(<MemoryRouter><TransportSchedulePage/></MemoryRouter>)
 expect(await screen.findByText('Planned schedule')).toBeInTheDocument();expect(screen.getByText('08:00')).toBeInTheDocument();expect(screen.getByText('Time not provided')).toBeInTheDocument()
 expect(screen.getByText('Your boarding stop')).toBeInTheDocument();expect(screen.getByText('Your alighting stop')).toBeInTheDocument();expect(screen.getByText(/do not confirm that a bus/)).toBeInTheDocument()
 expect(screen.getByText('No assignment')).toBeInTheDocument()
})
it.each([['SPECIAL','Special schedule'],['CANCELLED','Planned service cancelled'],['CLOSED','College closure · no planned service'],['NO_SERVICE','No planned service for this date'],['NO_SCHEDULE','No planned schedule has been published']])('shows the %s state',async(state,label)=>{
 vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify(payload(state)))))
 render(<MemoryRouter><TransportSchedulePage/></MemoryRouter>);expect(await screen.findByText(label)).toBeInTheDocument()
})
it('supports keyboard retry after a network failure',async()=>{
 vi.stubGlobal('fetch',vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(new Response(JSON.stringify(payload('SPECIAL')))))
 render(<MemoryRouter><TransportSchedulePage/></MemoryRouter>);expect(await screen.findByText('Unable to load your schedule')).toBeInTheDocument()
 const retry=screen.getByRole('button',{name:'Retry schedule'});retry.focus();await userEvent.keyboard('{Enter}');expect(await screen.findByText('Special schedule')).toBeInTheDocument()
})

it('shows maintenance without hiding a planned schedule',async()=>{
 const item=payload('PLANNED');item.inbound.assignment={...assignment,bus:{...assignment.bus,status:'MAINTENANCE'}}
 vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify(item))))
 render(<MemoryRouter><TransportSchedulePage/></MemoryRouter>);expect(await screen.findByText('Bus currently unavailable')).toBeInTheDocument();expect(screen.getByText('Planned schedule')).toBeInTheDocument()
})
it('reports missing configuration and refreshes a rejected session',async()=>{
 vi.stubGlobal('fetch',vi.fn(async()=>new Response('{}',{status:503})))
 const view=render(<MemoryRouter><TransportSchedulePage/></MemoryRouter>);expect(await screen.findByText('Transport information is not configured')).toBeInTheDocument();view.unmount()
 vi.stubGlobal('fetch',vi.fn(async()=>new Response('{}',{status:401})))
 render(<MemoryRouter><TransportSchedulePage/></MemoryRouter>);await screen.findByRole('status');await vi.waitFor(()=>expect(refresh).toHaveBeenCalled())
 expect(screen.queryByText('Fictional route')).not.toBeInTheDocument()
})
