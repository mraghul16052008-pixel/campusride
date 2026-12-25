import { expect, test } from '@playwright/test'

test.describe.configure({ timeout: 75_000 })
test.use({
  reducedMotion: 'no-preference',
  viewport: { width: 1440, height: 900 },
  launchOptions: {
    executablePath: process.env.CAMPUSRIDE_CHROME_PATH,
    args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'],
  },
})

test('keeps the poster until the shuttle renders and restores the same scene after context loss', async ({ page }) => {
  await page.addInitScript(() => {
    // Exercise the main-thread fallback where the test can access its WebGL context.
    Object.defineProperty(HTMLCanvasElement.prototype, 'transferControlToOffscreen', { value: undefined })
    const draw = WebGL2RenderingContext.prototype.drawElements
    WebGL2RenderingContext.prototype.drawElements = function (...args) {
      const host = this.canvas instanceof HTMLCanvasElement ? this.canvas.closest('[data-hero-3d]') : null
      if (host && !host.hasAttribute('data-first-draw-ready')) {
        host.setAttribute('data-first-draw-ready', String(host.hasAttribute('data-ready')))
      }
      return Reflect.apply(draw, this, args)
    }
  })
  await page.goto('/')
  const host = page.locator('[data-hero-3d]')
  const poster = page.locator('#ride')
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  await expect(host).toHaveAttribute('data-first-draw-ready', 'false')

  const canvas = host.locator('canvas')
  await canvas.evaluate((element: HTMLCanvasElement) => {
    const extension = element.getContext('webgl2')?.getExtension('WEBGL_lose_context')
    if (!extension) throw new Error('Chrome must support simulated context loss')
    element.addEventListener('webglcontextlost', () => {
      element.addEventListener('campusride-test-restore', () => extension.restoreContext(), { once: true })
    }, { once: true })
    extension.loseContext()
  })
  await expect(host).not.toHaveAttribute('data-ready')
  await expect(poster).toHaveCSS('opacity', '1')
  await canvas.dispatchEvent('campusride-test-restore')
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  await expect(canvas).toHaveCount(1)

  await page.locator('.scene').evaluate(scene => {
    const travel = (scene as HTMLElement).offsetHeight - scene.querySelector<HTMLElement>('.scene-main')!.offsetHeight
    window.scrollTo({ top: travel * 0.6, behavior: 'instant' })
  })
  await expect(page.locator('#phase')).toHaveText(/On the route/)
  await page.getByRole('button', { name: 'Sign in', exact: true }).first().click()
  await page.getByRole('dialog').getByRole('link', { name: /^Student / }).click()
  await expect(page).toHaveURL(/\/login$/)
  await expect(canvas).toHaveCount(0)
  await page.goBack()
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  await expect(canvas).toHaveCount(1)
})

test('responds to system and saved motion preferences without reloading', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/')
  const host = page.locator('[data-hero-3d]')
  const landing = page.locator('.cr-landing')
  await expect(landing).toHaveClass(/\breduce\b/)
  await expect(host.locator('canvas')).toHaveCount(0)
  await expect(page.locator('#phase')).toHaveText('Pickup to campus')

  await page.emulateMedia({ reducedMotion: 'no-preference' })
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  // The Settings preference applies this attribute to the document root.
  await page.locator('html').evaluate(element => element.setAttribute('data-reduce-motion', ''))
  await expect(host.locator('canvas')).toHaveCount(0)
  await expect(page.locator('#ride')).toHaveCSS('opacity', '1')
  await page.locator('html').evaluate(element => element.removeAttribute('data-reduce-motion'))
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  await expect(host.locator('canvas')).toHaveCount(1)
})

test('uses the poster and keeps scroll motion and navigation when WebGL is unavailable', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(HTMLCanvasElement.prototype, 'transferControlToOffscreen', { value: undefined })
    const getContext = HTMLCanvasElement.prototype.getContext
    HTMLCanvasElement.prototype.getContext = function (type: string, ...args: unknown[]) {
      if (type === 'webgl2') {
        document.documentElement.setAttribute('data-test-webgl-attempted', '')
        return null
      }
      return Reflect.apply(getContext, this, [type, ...args])
    } as typeof getContext
  })
  await page.goto('/')
  await expect(page.locator('html')).toHaveAttribute('data-test-webgl-attempted', '', { timeout: 15_000 })
  await expect(page.locator('[data-hero-3d] canvas')).toHaveCount(0)
  await expect(page.locator('#ride')).toHaveCSS('opacity', '1')
  await page.locator('#journey-title').scrollIntoViewIfNeeded()
  await expect(page.locator('#phase')).toHaveText(/Campus stop/)
  await page.getByRole('button', { name: 'Sign in', exact: true }).first().click()
  await expect(page.getByRole('dialog', { name: 'Sign in' })).toBeVisible()
})

test('renders changing shuttle frames in the worker and returns to the pickup pose when scrolling back', async ({ page }) => {
  const worker = page.waitForEvent('worker', { predicate: worker => /shuttleScene\.worker/.test(worker.url()) })
  await page.goto('/')
  await worker
  const host = page.locator('[data-hero-3d]')
  const canvas = host.locator('canvas')
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  await expect(host).toHaveCSS('opacity', '1')
  const transferred = await canvas.evaluate((element: HTMLCanvasElement) => {
    try {
      element.getContext('webgl2')
      return false
    } catch (error) {
      return error instanceof DOMException && error.name === 'InvalidStateError'
    }
  })
  expect(transferred).toBe(true)

  const pickup = await canvas.screenshot()
  await page.locator('.scene').evaluate(scene => {
    const travel = (scene as HTMLElement).offsetHeight - scene.querySelector<HTMLElement>('.scene-main')!.offsetHeight
    window.scrollTo({ top: travel * 0.6, behavior: 'instant' })
  })
  await expect(page.locator('#phase')).toHaveText(/On the route/)
  await expect.poll(async () => (await canvas.screenshot()).equals(pickup)).toBe(false)

  await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'instant' }))
  await expect(page.locator('#phase')).toHaveText(/Pickup stop/)
  await expect.poll(async () => (await canvas.screenshot()).equals(pickup)).toBe(true)
})

test('starts main-thread WebGL when the worker cannot load', async ({ page }) => {
  await page.route(/shuttleScene\.worker/, route => route.abort())
  await page.goto('/')
  const host = page.locator('[data-hero-3d]')
  await expect(host).toHaveAttribute('data-ready', '', { timeout: 25_000 })
  await expect(host.locator('canvas')).toHaveCount(1)
  expect(await host.locator('canvas').evaluate((element: HTMLCanvasElement) => Boolean(element.getContext('webgl2')))).toBe(true)
})
