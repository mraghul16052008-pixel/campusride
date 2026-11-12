import { act, cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthProvider } from './AuthProvider'
import { useAuth } from './authContext'
import { authApi } from './authApi'

vi.mock('./authApi', () => ({
 ApiError: class extends Error { status: number; constructor(status: number) { super(); this.status = status } },
 authApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn() },
}))
const alice = { name: 'Alice', email: 'alice@example.test', collegeId: 'a', studentNumber: '1', role: 'STUDENT' }
const bob = { ...alice, name: 'Bob', email: 'bob@example.test', collegeId: 'b' }
function SessionControls() {
 const { student, login, logout, refresh } = useAuth()
 return <><p>{student?.name ?? 'Signed out'}</p><button onClick={() => void login('fictional', 'fictional')}>Login</button><button onClick={() => void logout()}>Logout</button><button onClick={() => void refresh()}>Refresh</button></>
}
afterEach(() => { cleanup(); vi.resetAllMocks() })
it('does not let an earlier session refresh replace a later sign-in or sign-out', async () => {
 let resolveOld: (value: typeof alice) => void = () => {}
 const old = new Promise<typeof alice>(resolve => { resolveOld = resolve })
 vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockReturnValueOnce(old)
 vi.mocked(authApi.login).mockResolvedValue(bob); vi.mocked(authApi.logout).mockResolvedValue()
 render(<AuthProvider><SessionControls/></AuthProvider>)
 expect(await screen.findByText('Alice')).toBeInTheDocument()
 await userEvent.click(screen.getByRole('button', { name: 'Refresh' }))
 await userEvent.click(screen.getByRole('button', { name: 'Login' }))
 expect(await screen.findByText('Bob')).toBeInTheDocument()
 await userEvent.click(screen.getByRole('button', { name: 'Logout' }))
 expect(screen.getByText('Signed out')).toBeInTheDocument()
 await act(async () => resolveOld(alice))
 expect(screen.getByText('Signed out')).toBeInTheDocument()
 expect(screen.queryByText('Alice')).not.toBeInTheDocument()
})
