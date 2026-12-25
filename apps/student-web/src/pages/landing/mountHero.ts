import type { HeroScene, ShuttleView } from './shuttleScene'
import type { ShuttleRequest, ShuttleResponse } from './shuttleScene.worker'

type IdleWindow = Window & {
  requestIdleCallback?: (callback: () => void, options: { timeout: number }) => number
  cancelIdleCallback?: (id: number) => void
}

function mountWorker(canvas: HTMLCanvasElement, initialView: ShuttleView, onReadyChange: (ready: boolean) => void, onFailure: () => void): HeroScene {
  const worker = new Worker(new URL('./shuttleScene.worker.ts', import.meta.url), { type: 'module' })
  let waiting = true
  let nextView: ShuttleView | undefined = initialView

  function sendView() {
    if (waiting || !nextView) return
    worker.postMessage({ view: nextView } satisfies ShuttleRequest)
    nextView = undefined
    waiting = true
  }

  worker.onmessage = ({ data }: MessageEvent<ShuttleResponse>) => {
    if (data.type === 'ready') onReadyChange(data.ready)
    else if (data.type === 'unavailable') onFailure()
    else {
      waiting = false
      sendView()
    }
  }
  worker.onerror = onFailure
  worker.onmessageerror = onFailure
  try {
    const surface = canvas.transferControlToOffscreen()
    worker.postMessage({ canvas: surface } satisfies ShuttleRequest, [surface])
  } catch (error) {
    worker.terminate()
    throw error
  }
  return {
    update(view) {
      // Keep just the newest scroll and size when startup or a slow frame is in flight.
      nextView = view
      sendView()
    },
    dispose() {
      worker.terminate()
      canvas.remove()
    },
  }
}

export function mountHero(host: HTMLElement, reduced: () => boolean) {
  let scene: HeroScene | undefined
  let visible = false
  let disposed = false
  let failed = false
  let pending = false
  let useWorker = typeof Worker === 'function' && typeof HTMLCanvasElement.prototype.transferControlToOffscreen === 'function'
  let cancelScheduled: (() => void) | undefined
  const idle = window as IdleWindow
  let view: ShuttleView = { width: 0, height: 0, pixelRatio: 1, progress: 0, active: false }

  function reset() {
    host.removeAttribute('data-ready')
    scene?.dispose()
    scene = undefined
  }

  function canLoad() {
    return !disposed && !failed && !reduced() && visible && !document.hidden
  }

  function onReadyChange(ready: boolean) {
    host.toggleAttribute('data-ready', ready)
  }

  async function load() {
    try {
      if (!canLoad()) return
      if (!('WebGL2RenderingContext' in window)) {
        failed = true
        return
      }
      const canvas = document.createElement('canvas')
      if (useWorker) {
        try {
          const renderer = mountWorker(canvas, view, ready => {
            if (scene === renderer) onReadyChange(ready)
          }, () => {
            if (scene !== renderer) return
            useWorker = false
            reset()
            schedule()
          })
          scene = renderer
          host.appendChild(canvas)
          return
        } catch {
          useWorker = false
        }
      }
      const { createShuttleScene, loadCoachLighting } = await import('./shuttleScene')
      if (!canLoad()) return
      const lighting = await loadCoachLighting()
      if (!canLoad()) return
      // A transferred canvas cannot be reused for the main-thread fallback.
      const rendererCanvas = document.createElement('canvas')
      const renderer = createShuttleScene(rendererCanvas, lighting, onReadyChange)
      if (!renderer) {
        failed = true
        return
      }
      scene = {
        update: renderer.update,
        dispose() {
          renderer.dispose()
          rendererCanvas.remove()
        },
      }
      renderer.update(view)
      host.appendChild(rendererCanvas)
    } catch {
      failed = true
      reset()
    } finally {
      pending = false
    }
  }

  function schedule() {
    if (pending || scene || !canLoad()) return
    pending = true
    const start = () => {
      cancelScheduled = undefined
      void load()
    }
    if (idle.requestIdleCallback) {
      const id = idle.requestIdleCallback(start, { timeout: 500 })
      cancelScheduled = () => idle.cancelIdleCallback?.(id)
    } else {
      const id = window.setTimeout(start, 50)
      cancelScheduled = () => window.clearTimeout(id)
    }
  }

  function updateActivity() {
    const active = visible && !document.hidden
    if (active !== view.active) {
      view = { ...view, active }
      scene?.update(view)
    }
    if (active) schedule()
  }

  function resize() {
    const width = host.clientWidth
    const height = host.clientHeight
    const pixelRatio = window.devicePixelRatio || 1
    if (width === view.width && height === view.height && pixelRatio === view.pixelRatio) return
    view = { ...view, width, height, pixelRatio }
    scene?.update(view)
  }

  function cancelLoad() {
    if (!cancelScheduled) return
    cancelScheduled()
    cancelScheduled = undefined
    pending = false
  }

  const observer = typeof IntersectionObserver === 'function'
    ? new IntersectionObserver(([entry]) => {
        visible = entry.isIntersecting
        updateActivity()
      }, { rootMargin: '8% 0px' })
    : undefined
  const hostSize = typeof ResizeObserver === 'function' ? new ResizeObserver(resize) : undefined
  hostSize?.observe(host)
  document.addEventListener('visibilitychange', updateActivity)
  window.addEventListener('resize', resize, { passive: true })
  resize()
  if (observer) observer.observe(host)
  else {
    visible = true
    updateActivity()
  }

  return {
    setProgress(progress: number) {
      if (view.progress === progress) return
      view = { ...view, progress }
      if (view.active) scene?.update(view)
    },
    updatePreference() {
      if (reduced()) {
        cancelLoad()
        reset()
      } else schedule()
    },
    dispose() {
      disposed = true
      cancelLoad()
      observer?.disconnect()
      hostSize?.disconnect()
      document.removeEventListener('visibilitychange', updateActivity)
      window.removeEventListener('resize', resize)
      reset()
    },
  }
}
