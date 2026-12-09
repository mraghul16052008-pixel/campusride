const methods = new Set(['GET', 'HEAD', 'POST', 'PATCH', 'PUT', 'DELETE'])
const hidden = ['activate', 'reset-password', 'forgot-password']
const cap = 1024 * 1024
const answer = (status, code) => Response.json({ code }, { status, headers: { 'Cache-Control': 'no-store' } })

export default {
  async fetch(request) {
    if (process.env.VERCEL_ENV !== 'preview' || process.env.VERCEL_TARGET_ENV !== 'preview') return answer(404, 'NOT_FOUND')
    const key = process.env.CR_STAGING_PROXY_KEY ?? ''
    if (!/^[A-Za-z0-9_-]{43,128}$/.test(key)) return answer(503, 'STAGING_NOT_CONFIGURED')
    let origin
    try {
      origin = new URL(process.env.CR_STAGING_API_ORIGIN)
      if (origin.protocol !== 'https:' || !/^[a-z0-9-]+\.up\.railway\.app$/.test(origin.hostname) ||
          origin.port || origin.username || origin.password || origin.pathname !== '/' || origin.search || origin.hash) throw Error()
    } catch {
      return answer(503, 'STAGING_NOT_CONFIGURED')
    }
    const url = new URL(request.url)
    const routed = url.searchParams.getAll('__cr_route')
    const original = url.pathname.match(/^\/api\/v1\/([A-Za-z0-9/_-]+)$/)?.[1]
    const path = original ?? (routed.length === 1 ? routed[0] : '')
    if (!methods.has(request.method) || !/^[A-Za-z0-9_-]+(?:\/[A-Za-z0-9_-]+)*$/.test(path)) return answer(404, 'NOT_FOUND')
    if (path.includes('auth/') && hidden.includes(path.split('/').at(-1))) return answer(404, 'STAGING_RECOVERY_DISABLED')
    url.searchParams.delete('__cr_route')
    const target = new URL('/api/v1/' + path, origin)
    target.search = url.search
    const headers = new Headers({ 'X-CampusRide-Staging-Key': key })
    for (const name of ['accept', 'content-type', 'x-csrf-token', 'x-xsrf-token']) {
      if (request.headers.has(name)) headers.set(name, request.headers.get(name))
    }
    const session = request.headers.get('cookie')?.split(';').map(v=>v.trim()).find(v=>/^JSESSIONID=[A-Za-z0-9._-]+$/.test(v))
    if (session) headers.set('cookie', session)
    if (Number(request.headers.get('content-length') ?? 0) > cap) return answer(413, 'INVALID_BODY_SIZE')
    try {
      const body = request.method === 'GET' || request.method === 'HEAD' ? undefined : await request.arrayBuffer()
      if (body && body.byteLength > cap) return answer(413, 'INVALID_BODY_SIZE')
      const response = await fetch(target, { method: request.method, headers, body, redirect: 'manual', signal: AbortSignal.timeout(45_000) })
      if (response.status >= 300 && response.status < 400) return answer(502, 'STAGING_REDIRECT_REFUSED')
      const out = new Headers({ 'Cache-Control': 'no-store' })
      for (const name of ['content-type','content-disposition']) if(response.headers.has(name))out.set(name,response.headers.get(name))
      for (const cookie of response.headers.getSetCookie()) {
        if (/^JSESSIONID=/.test(cookie) && /;\s*HttpOnly(?:;|$)/i.test(cookie) &&
            /;\s*Secure(?:;|$)/i.test(cookie) && !/;\s*Domain=/i.test(cookie)) out.append('set-cookie',cookie)
      }
      return new Response(response.status === 204 || request.method === 'HEAD' ? null : response.body, {status:response.status,headers:out})
    } catch {
      return answer(503, 'STAGING_BACKEND_UNAVAILABLE')
    }
  },
}
