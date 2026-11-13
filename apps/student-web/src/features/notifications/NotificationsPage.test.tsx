import { act, cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import { NotificationsPage } from './NotificationsPage'
const { refresh, session }=vi.hoisted(()=>({refresh:vi.fn(async()=>{}),session:{student:{collegeId:'fictional',email:'student@example.test'}}}))
vi.mock('../auth/authContext',()=>({useAuth:()=>({student:session.student,refresh})}))
afterEach(()=>{cleanup();vi.unstubAllGlobals();vi.clearAllMocks()})
it('shows empty state and refreshes using the keyboard',async()=>{
 const fetcher=vi.fn(async()=>new Response(JSON.stringify({items:[],nextCursor:null,unreadCount:0})))
 vi.stubGlobal('fetch',fetcher);render(<NotificationsPage/>);expect(await screen.findByText('No notifications')).toBeInTheDocument()
 screen.getByRole('button',{name:'Refresh'}).focus();await userEvent.keyboard('{Enter}');await vi.waitFor(()=>expect(fetcher).toHaveBeenCalledTimes(2))
})
it('shows plain text, marks unread as read with csrf, and refreshes',async()=>{
 const item={id:'123',title:'Notice',message:'<script>not HTML</script>',publishedAt:'2026-11-12T00:00:00Z',readAt:null}
 const fetcher=vi.fn().mockResolvedValueOnce(new Response(JSON.stringify({items:[item],nextCursor:null,unreadCount:1}))).mockResolvedValueOnce(new Response(JSON.stringify({headerName:'X-CSRF-TOKEN',token:'fictional'}))).mockResolvedValueOnce(new Response(null,{status:204})).mockResolvedValueOnce(new Response(JSON.stringify({items:[{...item,readAt:'2026-11-12T01:00:00Z'}],nextCursor:null,unreadCount:0})))
 vi.stubGlobal('fetch',fetcher);render(<NotificationsPage/>);expect(await screen.findByText('<script>not HTML</script>')).toBeInTheDocument();await userEvent.click(screen.getByRole('button',{name:'Mark as read: Notice'}));expect(await screen.findByText('Read')).toBeInTheDocument();expect(fetcher.mock.calls[2][1].headers['X-CSRF-TOKEN']).toBe('fictional')
})
it('retries connection errors and handles unauthorized sessions',async()=>{
 const fetcher=vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(new Response(null,{status:401}))
 vi.stubGlobal('fetch',fetcher);render(<NotificationsPage/>);expect(await screen.findByText('Unable to load notifications')).toBeInTheDocument();await userEvent.click(screen.getByRole('button',{name:'Try again'}));await vi.waitFor(()=>expect(refresh).toHaveBeenCalled())
})

it('does not display a delayed response after switching students',async()=>{
 let resolveFirst!:(response:Response)=>void
 const delayed=new Promise<Response>(resolve=>{resolveFirst=resolve})
 const fetcher=vi.fn().mockReturnValueOnce(delayed).mockResolvedValueOnce(new Response(JSON.stringify({items:[],nextCursor:null,unreadCount:0})))
 vi.stubGlobal('fetch',fetcher);const view=render(<NotificationsPage/>);expect(screen.getByRole('status')).toHaveTextContent('Loading')
 session.student={collegeId:'fictional',email:'second@example.test'};view.rerender(<NotificationsPage/>);expect(await screen.findByText('No notifications')).toBeInTheDocument()
 await act(async()=>resolveFirst(new Response(JSON.stringify({items:[{id:'old',title:'Private old notice',message:'private',publishedAt:'2026-11-12T00:00:00Z',readAt:null}],nextCursor:null,unreadCount:1}))))
 expect(screen.queryByText('Private old notice')).not.toBeInTheDocument();session.student={collegeId:'fictional',email:'student@example.test'}
})
it('hides notice content immediately when a mark-read request loses the session',async()=>{
 const item={id:'123',title:'Private notice',message:'Only this student',publishedAt:'2026-11-12T00:00:00Z',readAt:null}
 const fetcher=vi.fn().mockResolvedValueOnce(new Response(JSON.stringify({items:[item],nextCursor:null,unreadCount:1}))).mockResolvedValueOnce(new Response(null,{status:401}))
 vi.stubGlobal('fetch',fetcher);render(<NotificationsPage/>);expect(await screen.findByText('Private notice')).toBeInTheDocument();await userEvent.click(screen.getByRole('button',{name:'Mark as read: Private notice'}));await vi.waitFor(()=>expect(refresh).toHaveBeenCalled());expect(screen.queryByText('Private notice')).not.toBeInTheDocument()
})
it.each([401,403])('shows an accessible denied state for %s without notices',async status=>{vi.stubGlobal('fetch',vi.fn(async()=>new Response(null,{status})));render(<NotificationsPage/>);expect(await screen.findByText('Notifications unavailable')).toBeInTheDocument();expect(screen.queryByText('Loading your notifications…')).not.toBeInTheDocument();expect(screen.getByRole('button',{name:'Retry session'})).toBeInTheDocument()})
