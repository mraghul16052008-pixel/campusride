import { cleanup,render,screen } from '@testing-library/react'
import { MemoryRouter,Route,Routes } from 'react-router-dom'
import { afterEach,expect,it,vi } from 'vitest'
import { LostReportDetailPage } from './LostReportDetailPage'
vi.mock('../auth/authContext',()=>({useAuth:()=>({student:{collegeId:'c',email:'one@example.test'},refresh:vi.fn(async()=>{})})}))
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('renders plain text and explains a local possible match',async()=>{vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify({reference:'LR-example',category:'OTHER',status:'FOUND',createdAt:'2026-01-01T00:00:00Z',approximateLossDate:null,description:'<script>literal object</script>',events:[{sequence:1,status:'REPORTED',origin:'STUDENT',createdAt:'2026-01-01T00:00:00Z'},{sequence:2,status:'FOUND',origin:'LOCAL_DEMO',createdAt:'2026-01-01T00:00:00Z'}]}))));render(<MemoryRouter initialEntries={['/lost-found/LR-example']}><Routes><Route path="/lost-found/:reference" element={<LostReportDetailPage/>}/></Routes></MemoryRouter>);expect(await screen.findByText('<script>literal object</script>')).toBeInTheDocument();expect(screen.getByText('Possible match · Local demonstration')).toBeInTheDocument();expect(screen.getByText(/does not prove ownership/)).toBeInTheDocument();expect(document.querySelector('script')).toBeNull()})
