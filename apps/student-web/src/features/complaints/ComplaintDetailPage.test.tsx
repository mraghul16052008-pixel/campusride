import { cleanup,render,screen } from '@testing-library/react'
import { MemoryRouter,Route,Routes } from 'react-router-dom'
import { afterEach,expect,it,vi } from 'vitest'
import { ComplaintDetailPage } from './ComplaintDetailPage'
vi.mock('../auth/authContext',()=>({useAuth:()=>({student:{collegeId:'c',email:'one@example.test'},refresh:vi.fn(async()=>{})})}))
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('shows plain text and labels a fictional reply',async()=>{vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify({reference:'CR-example',category:'OTHER',status:'OPEN',createdAt:'2026-01-01T00:00:00Z',description:'<script>literal text</script>',events:[{sequence:1,eventType:'SUBMITTED',status:'OPEN',message:null,origin:'STUDENT',createdAt:'2026-01-01T00:00:00Z'},{sequence:2,eventType:'REPLY',status:null,message:'<img src=x> fictional',origin:'LOCAL_DEMO',createdAt:'2026-01-01T00:00:00Z'}]}))));render(<MemoryRouter initialEntries={['/complaints/CR-example']}><Routes><Route path="/complaints/:reference" element={<ComplaintDetailPage/>}/></Routes></MemoryRouter>);expect(await screen.findByText('<script>literal text</script>')).toBeInTheDocument();expect(screen.getByText('<img src=x> fictional')).toBeInTheDocument();expect(screen.getByText('College office reply · Local demonstration')).toBeInTheDocument();expect(document.querySelector('img')).toBeNull()})
