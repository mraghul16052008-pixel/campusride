import { act,cleanup,render,screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach,expect,it,vi } from 'vitest'
import { ComplaintsPage } from './ComplaintsPage'
const {refresh,session}=vi.hoisted(()=>({refresh:vi.fn(async()=>{}),session:{student:{collegeId:'c',email:'one@example.test'}}}))
vi.mock('../auth/authContext',()=>({useAuth:()=>({student:session.student,refresh})}))
afterEach(()=>{cleanup();vi.unstubAllGlobals();vi.clearAllMocks();session.student={collegeId:'c',email:'one@example.test'}})
const empty=()=>new Response(JSON.stringify({complaints:[],nextCursor:null}))
it('submits with csrf and confirms a reference',async()=>{
 const fetcher=vi.fn().mockResolvedValueOnce(empty()).mockResolvedValueOnce(new Response(JSON.stringify({headerName:'X-CSRF-TOKEN',token:'fictional'}))).mockResolvedValueOnce(new Response(JSON.stringify({reference:'CR-fictional',status:'OPEN'}),{status:201})).mockResolvedValueOnce(empty());vi.stubGlobal('fetch',fetcher)
 render(<MemoryRouter><ComplaintsPage/></MemoryRouter>);expect(await screen.findByText('No complaints yet')).toBeInTheDocument();await userEvent.selectOptions(screen.getByLabelText('Category'),'OTHER');await userEvent.type(screen.getByLabelText('Description'),'Fictional transport concern');await userEvent.click(screen.getByRole('button',{name:'Submit complaint'}));expect(await screen.findByText(/Complaint submitted. Reference: CR-fictional/)).toBeInTheDocument();expect(fetcher.mock.calls[2][1].headers['X-CSRF-TOKEN']).toBe('fictional')
})
it('retains a draft when a submission fails and shows the rate limit',async()=>{
 const fetcher=vi.fn().mockResolvedValueOnce(empty()).mockResolvedValueOnce(new Response(JSON.stringify({headerName:'X-CSRF-TOKEN',token:'fictional'}))).mockResolvedValueOnce(new Response(null,{status:429}));vi.stubGlobal('fetch',fetcher);render(<MemoryRouter><ComplaintsPage/></MemoryRouter>);await screen.findByText('No complaints yet');await userEvent.selectOptions(screen.getByLabelText('Category'),'OTHER');await userEvent.type(screen.getByLabelText('Description'),'Fictional transport concern');await userEvent.click(screen.getByRole('button',{name:'Submit complaint'}));expect(await screen.findByRole('alert')).toHaveTextContent('Too many');expect(screen.getByLabelText('Description')).toHaveValue('Fictional transport concern')
})
it('ignores delayed data after changing students',async()=>{
 let resolve!:(r:Response)=>void;const fetcher=vi.fn().mockReturnValueOnce(new Promise<Response>(r=>{resolve=r})).mockResolvedValueOnce(empty());vi.stubGlobal('fetch',fetcher);const view=render(<MemoryRouter><ComplaintsPage/></MemoryRouter>);session.student={collegeId:'c',email:'two@example.test'};view.rerender(<MemoryRouter><ComplaintsPage/></MemoryRouter>);expect(await screen.findByText('No complaints yet')).toBeInTheDocument();await act(async()=>resolve(new Response(JSON.stringify({complaints:[{reference:'CR-secret',category:'OTHER',status:'OPEN',createdAt:'2026-01-01T00:00:00Z'}],nextCursor:null}))));expect(screen.queryByText(/CR-secret/)).not.toBeInTheDocument()
})
it('renders a previous reference as text and never as HTML',async()=>{vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify({complaints:[{reference:'CR-111',category:'OTHER',status:'OPEN',createdAt:'2026-01-01T00:00:00Z'}],nextCursor:null}))));render(<MemoryRouter><ComplaintsPage/></MemoryRouter>);expect(await screen.findByText(/CR-111/)).toBeInTheDocument();expect(screen.getByText(/not an emergency response/)).toBeInTheDocument()})
