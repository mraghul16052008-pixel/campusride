import type { HeroScene } from './shuttleScene'

type IdleWindow = Window & {
  requestIdleCallback?: (callback: () => void, options: { timeout: number }) => number
  cancelIdleCallback?: (id: number) => void
}

export function mountHero(host: HTMLElement, reduced: () => boolean) {
  let scene: HeroScene | undefined
  let progress = 0
  let visible = false
  let disposed = false
  let failed = false
  let pending = false
  let cancelScheduled: (() => void) | undefined
  const idle = window as IdleWindow

  function reset() {
    host.removeAttribute('data-ready')
    scene?.dispose()
    scene = undefined
  }

  async function load() {
    try {
      if (disposed || reduced() || !visible || document.hidden) return
      if (!('WebGL2RenderingContext' in window)) { failed = true; return }
      const { createShuttleScene, loadCoachLighting } = await import('./shuttleScene')
      if (disposed || reduced() || !visible || document.hidden) return
      const lighting = await loadCoachLighting()
      if (disposed || reduced() || !visible || document.hidden) return
      scene = createShuttleScene(host, lighting, (ready) => host.toggleAttribute('data-ready', ready))
      if (!scene) { failed = true; return }
      scene.setProgress(progress)
    } catch {
      failed = true
      reset()
    } finally {
      pending = false
    }
  }

  function schedule() {
    if (pending || scene || disposed || failed || reduced() || !visible || document.hidden) return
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

  const observer = typeof IntersectionObserver === 'function'
    ? new IntersectionObserver(([entry]) => {
        visible = entry.isIntersecting
        scene?.setActive(visible && !document.hidden)
        if (visible) {
          scene?.setProgress(progress)
          schedule()
        }
      }, { rootMargin: '8% 0px' })
    : undefined
  function onVisibilityChange() {
    scene?.setActive(visible && !document.hidden)
    if (document.hidden) return
    if (visible) scene?.setProgress(progress)
    schedule()
  }

  function cancelLoad() {
    if (!cancelScheduled) return
    cancelScheduled()
    cancelScheduled = undefined
    pending = false
  }
  document.addEventListener('visibilitychange', onVisibilityChange)
  if (observer) observer.observe(host)
  else { visible = true; schedule() }

  return {
    setProgress(value: number) {
      progress = value
      if (visible && !document.hidden) scene?.setProgress(value)
    },
    updatePreference() {
      if (reduced()) {
        cancelLoad()
        reset()
      }
      else schedule()
    },
    dispose() {
      disposed = true
      cancelLoad()
      observer?.disconnect()
      document.removeEventListener('visibilitychange', onVisibilityChange)
      reset()
    },
  }
}
