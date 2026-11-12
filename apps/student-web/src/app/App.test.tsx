import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { SystemStatus } from '../features/system-status/SystemStatus'
afterEach(() => { cleanup(); vi.unstubAllGlobals() })
it('shows the connected backend status', async () => {
 vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => ({ status: 'UP' }) }))
 render(<SystemStatus/>)
 expect(await screen.findByText('Backend connected')).toBeInTheDocument()
})
it('shows when the backend is unavailable', async () => {
 vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
 render(<SystemStatus/>)
 expect(await screen.findByText('Backend unavailable')).toBeInTheDocument()
})
