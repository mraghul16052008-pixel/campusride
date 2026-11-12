import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { RouteStopsPage } from './RouteStopsPage'
vi.mock('../auth/authContext', () => { const refresh=async()=>{}; return { useAuth: () => ({ student:{email:'fictional@example.test',collegeId:'c'},refresh }) } })
const stops=[{code:'a',name:'First stop',order:1},{code:'b',name:'Last stop',order:2}]
const assignment={direction:'INBOUND',bus:{name:'Fictional bus',code:'B1',status:'ACTIVE'},route:{name:'Fictional route',code:'R1',stops},boardingStop:stops[0],alightingStop:stops[1]}
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('shows ordered stops and switches directions by keyboard',async()=>{
 vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify({serviceDate:'2026-11-12',timezone:'UTC',inbound:assignment,outbound:null}))))
 render(<MemoryRouter><RouteStopsPage/></MemoryRouter>)
 expect(await screen.findByText('Fictional route')).toBeInTheDocument()
 expect(screen.getByText('Your boarding stop')).toBeInTheDocument();expect(screen.getByText('Your alighting stop')).toBeInTheDocument()
 expect(screen.getAllByRole('listitem').map(item=>item.textContent)).toEqual(['1First stopYour boarding stop','2Last stopYour alighting stop'])
 const evening=screen.getByRole('button',{name:'Evening · Outbound'});evening.focus();await userEvent.keyboard('{Enter}')
 expect(screen.getByText('No evening assignment')).toBeInTheDocument();expect(evening).toHaveAttribute('aria-pressed','true')
})
it('shows an unavailable bus without hiding its route',async()=>{
 vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify({serviceDate:'2026-11-12',timezone:'UTC',inbound:{...assignment,bus:{...assignment.bus,status:'INACTIVE'}},outbound:null}))))
 render(<MemoryRouter><RouteStopsPage/></MemoryRouter>);expect(await screen.findByText('Bus currently unavailable')).toBeInTheDocument();expect(screen.getByText('Fictional route')).toBeInTheDocument()
})
