import { expect, test } from '@playwright/test'
test.use({ reducedMotion: 'reduce' })

test('Chrome reaches the real API through Vite and protects the student dashboard', async ({ page, request }) => {
  const status = await request.get('/api/v1/system/status')
  expect(status.ok()).toBe(true)
  await expect(status.json()).resolves.toEqual({ service: 'CampusRide', status: 'UP' })

  const session = await request.get('/api/v1/auth/session')
  expect(session.status()).toBe(401)

  await page.goto('/dashboard')
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible()
})

test('the recovered role chooser opens account access and restores keyboard focus', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Know your campus ride.' })).toBeVisible()
  const trigger = page.getByRole('button', { name: 'Sign in', exact: true }).first()
  await trigger.focus()
  await page.keyboard.press('Enter')
  const chooser = page.getByRole('dialog', { name: 'Sign in' })
  await expect(chooser).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(chooser).toBeHidden()
  await expect(trigger).toBeFocused()

  await trigger.click()
  await chooser.getByRole('link', { name: /^Parent / }).click()
  await expect(page).toHaveURL(/\/parent\/login$/)
  await expect(page.getByRole('heading', { name: 'Parent sign in' })).toBeVisible()
  await expect(page.getByLabel('Email address')).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Sign in', exact: true })).toBeDisabled()
  await page.reload()
  await expect(page.getByText('Sign-in unavailable')).toBeVisible()

  await page.getByRole('link', { name: 'Create account' }).click()
  await expect(page.getByRole('button', { name: 'Account type Parent' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Create account' })).toBeDisabled()
})
