import { readFixture } from './fixtures'

export function createFixtureFetch(origin: string): typeof fetch {
  return async (input, init) => {
    const request = input instanceof Request ? input : undefined
    const url = new URL(request?.url ?? String(input), origin)
    const signal = init?.signal ?? request?.signal
    signal?.throwIfAborted()
    if (url.origin !== origin) return Response.json({ code: 'BETA_EXTERNAL_DISABLED' }, { status: 403 })
    if ((init?.method ?? request?.method ?? 'GET').toUpperCase() !== 'GET' || init?.body != null || request?.body != null) {
      return Response.json({ code: 'BETA_READ_ONLY' }, { status: 405 })
    }
    const data = readFixture(url.pathname, url.search)
    if (data === undefined) return Response.json({ code: 'BETA_ROUTE_UNAVAILABLE' }, { status: 404 })
    return Response.json(data, { headers: { 'Cache-Control': 'no-store' } })
  }
}
