import { Buffer } from 'node:buffer'
import { log } from 'node:console'
import { readFile, writeFile } from 'node:fs/promises'
import { stripTypeScriptTypes } from 'node:module'
import { env } from 'node:process'
import { URL } from 'node:url'
import { gzipSync } from 'node:zlib'
import { chromium } from '@playwright/test'

const rendererModule = new URL(import.meta.resolve('three'))
const studioModule = new URL('../src/pages/landing/coachStudio.ts', import.meta.url)
const output = new URL('../src/pages/landing/coach-studio.bin', import.meta.url)
const studio = stripTypeScriptTypes(await readFile(studioModule, 'utf8')).replace("'three'", "'./three.module.js'")
const browser = await chromium.launch({
  channel: 'chrome',
  executablePath: env.CAMPUSRIDE_CHROME_PATH,
  args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'],
})

try {
  const page = await browser.newPage()
  const origin = 'http://coach-lighting.test'
  await page.route(origin + '/**', async route => {
    const path = new URL(route.request().url()).pathname
    const modules = {
      '/studio.js': studio,
      '/three.module.js': () => readFile(rendererModule, 'utf8'),
      '/three.core.js': () => readFile(new URL('./three.core.js', rendererModule), 'utf8'),
    }
    if (path === '/') {
      return route.fulfill({ contentType: 'text/html', body: '<!doctype html><title>Coach lighting bake</title>' })
    }
    const module = modules[path]
    if (!module) return route.fulfill({ status: 404 })
    return route.fulfill({ contentType: 'text/javascript', body: typeof module === 'function' ? await module() : module })
  })
  await page.goto(origin)
  const baked = await page.evaluate(async () => {
    const THREE = await import('/three.module.js')
    const { coachStudio } = await import('/studio.js')
    const renderer = new THREE.WebGLRenderer()
    const generator = new THREE.PMREMGenerator(renderer)
    const source = coachStudio()
    const target = generator.fromEquirectangular(source)
    const gl = renderer.getContext()
    const stride = 4 // The 128×64 source is upsampled to 256px faces by Three.js.
    if (target.width !== 256 || target.texture.mipmaps.length !== 6) {
      throw new Error('Update the baked texture reader and writer together before regenerating the asset')
    }
    const bytes = new Uint8Array(6 * target.texture.mipmaps.reduce((size, mip) => size + (mip.width / stride) ** 2, 0) * 6)
    const output = new DataView(bytes.buffer)
    let offset = 0

    for (let face = 0; face < 6; face++) {
      for (const [level, { width: sourceWidth }] of target.texture.mipmaps.entries()) {
        // Uploaded cube maps and rendered cube maps use opposite X handedness.
        renderer.setRenderTarget(target, face < 2 ? 1 - face : face, level)
        const sourcePixels = new Float32Array(sourceWidth ** 2 * 4)
        gl.readPixels(0, 0, sourceWidth, sourceWidth, gl.RGBA, gl.FLOAT, sourcePixels)
        if (gl.getError()) throw new Error('Could not read the prefiltered texture')
        const width = sourceWidth / stride
        for (let channel = 0; channel < 3; channel++) {
          let previous = 0
          for (let y = 0; y < width; y++) {
            for (let x = 0; x < width; x++) {
              let sum = 0
              for (let dy = 0; dy < stride; dy++) {
                for (let dx = 0; dx < stride; dx++) {
                  const sx = (width - 1 - x) * stride + dx
                  const sy = y * stride + dy
                  sum += sourcePixels[(sy * sourceWidth + sx) * 4 + channel]
                }
              }
              const next = THREE.DataUtils.toHalfFloat(sum / (stride ** 2))
              output.setUint16(offset, next - previous, true)
              offset += 2
              previous = next
            }
          }
        }
      }
    }
    renderer.setRenderTarget(null)
    source.dispose()
    target.dispose()
    generator.dispose()
    renderer.dispose()
    return bytes.toBase64()
  })
  await writeFile(output, gzipSync(Buffer.from(baked, 'base64'), { level: 9 }))
  log('Wrote ' + output.pathname)
} finally {
  await browser.close()
}
