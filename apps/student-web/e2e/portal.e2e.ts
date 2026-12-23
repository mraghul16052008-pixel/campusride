import { expect, test } from '@playwright/test'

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
