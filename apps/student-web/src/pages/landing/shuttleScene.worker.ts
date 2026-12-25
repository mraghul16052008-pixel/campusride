/// <reference lib="webworker" />
import { createShuttleScene, loadCoachLighting } from './shuttleScene'
import type { HeroScene, ShuttleView } from './shuttleScene'

export type ShuttleRequest = { view: ShuttleView } | { canvas: OffscreenCanvas }
export type ShuttleResponse = { type: 'accepted' | 'unavailable' } | { type: 'ready'; ready: boolean }

const worker = self as unknown as DedicatedWorkerGlobalScope
const send = (response: ShuttleResponse) => worker.postMessage(response)
let scene: HeroScene | undefined

worker.onmessage = async ({ data }: MessageEvent<ShuttleRequest>) => {
  if ('canvas' in data) {
    if (typeof worker.requestAnimationFrame !== 'function') {
      send({ type: 'unavailable' })
      return
    }
    try {
      const lighting = await loadCoachLighting()
      scene = createShuttleScene(data.canvas, lighting, ready => send({ type: 'ready', ready }))
    } catch {
      send({ type: 'unavailable' })
      return
    }
    if (!scene) {
      send({ type: 'unavailable' })
      return
    }
  } else scene?.update(data.view)
  send({ type: 'accepted' })
}
