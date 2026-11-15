import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it } from 'vitest'
import { Button } from './Button'
import { Dialog } from './Dialog'
import { Input } from './Input'
afterEach(cleanup)
it('labels inputs and associates validation messages', () => {
 render(<Input label="Example" error="Enter a value"/>)
 expect(screen.getByRole('textbox', { name: 'Example' })).toHaveAccessibleDescription('Enter a value')
 expect(screen.getByRole('textbox')).toHaveAttribute('aria-invalid', 'true')
})
it('opens and closes a dialog with the keyboard and restores focus', async () => {
 const user = userEvent.setup()
 render(<Dialog trigger={<Button>Open example</Button>} title="Example dialog" description="An example"><p>Example content</p></Dialog>)
 const trigger = screen.getByRole('button', { name: 'Open example' })
 trigger.focus(); await user.keyboard('{Enter}')
 expect(screen.getByRole('dialog', { name: 'Example dialog' })).toBeInTheDocument()
 await user.keyboard('{Escape}')
 expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
 expect(trigger).toHaveFocus()
})
it('retains both external descriptions and its own hint', () => {
 render(<><p id="extra-help">Additional guidance</p><Input label="Example" hint="Built-in hint" aria-describedby="extra-help"/></>)
 expect(screen.getByRole('textbox', { name: 'Example' })).toHaveAccessibleDescription('Additional guidance Built-in hint')
})
