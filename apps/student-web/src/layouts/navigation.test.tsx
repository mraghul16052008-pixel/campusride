import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it } from 'vitest'
import { MobileNavigation } from './MobileNavigation'
afterEach(cleanup)
it('opens mobile navigation and closes with Escape, returning focus', async () => {
 const user = userEvent.setup()
 render(<MemoryRouter><MobileNavigation/><button>Background action</button></MemoryRouter>)
 const trigger = screen.getByRole('button', { name: 'Open navigation' })
 trigger.focus(); await user.keyboard('{Enter}')
 expect(screen.getByRole('dialog', { name: 'Student navigation' })).toBeInTheDocument()
 expect(screen.getByRole('button', { name: 'Background action', hidden: true }).closest('[aria-hidden="true"]')).not.toBeNull()
 await user.keyboard('{Escape}')
 expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
 expect(trigger).toHaveFocus()
})
it('closes mobile navigation after choosing a destination', async () => {
 const user = userEvent.setup()
 render(<MemoryRouter><MobileNavigation/></MemoryRouter>)
 await user.click(screen.getByRole('button', { name: 'Open navigation' }))
 await user.click(screen.getByRole('link', { name: 'My Bus' }))
 expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})
