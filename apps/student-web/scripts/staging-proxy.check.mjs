import test from 'node:test'
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import proxy from '../api/campusride-staging.mjs'

const preview = 'https://campusride.example'
const key = 'a'.repeat(43)
function settings(){
  process.env.VERCEL_ENV='preview'
  process.env.VERCEL_TARGET_ENV='preview'
  process.env.CR_STAGING_API_ORIGIN='https://campusride-fixture.up.railway.app'
  process.env.CR_STAGING_PROXY_KEY=key
}
test('does not operate on production or without a staging secret',async()=>{
  settings()
  process.env.VERCEL_TARGET_ENV='production'
  assert.equal((await proxy.fetch(new Request(preview+'/api/v1/auth/csrf'))).status,404)
  process.env.VERCEL_TARGET_ENV='preview'
  delete process.env.CR_STAGING_PROXY_KEY
  assert.equal((await proxy.fetch(new Request(preview+'/api/v1/auth/csrf'))).status,503)
})
test('proxies only the application session and does not follow redirects',async t=>{
  settings()
  const mocked=t.mock.method(globalThis,'fetch',async(url,options)=>{
    assert.equal(url.href,'https://campusride-fixture.up.railway.app/api/v1/auth/login?x=1')
    assert.equal(options.headers.get('cookie'),'JSESSIONID=local_session')
    assert.equal(options.headers.get('x-campusride-staging-key'),key)
    assert.equal(options.headers.get('x-csrf-token'),'example')
    assert.equal(options.redirect,'manual')
    return new Response('{}',{headers:[
      ['set-cookie','JSESSIONID=good; Path=/; Secure; HttpOnly; SameSite=Lax'],
      ['set-cookie','VERCEL=value; Path=/; Secure; HttpOnly'],
    ]})
  })
  const res=await proxy.fetch(new Request(preview+'/api/campusride-staging?__cr_route=auth%2Flogin&x=1',{
    method:'POST',body:'{}',headers:{
      Cookie:'vercel_session=never-forward; JSESSIONID=local_session',
      'X-CampusRide-Staging-Key':'never-trust-browser','X-CSRF-Token':'example',
    },
  }))
  assert.equal(res.status,200)
  assert.equal(mocked.mock.callCount(),1)
  assert.deepEqual(res.headers.getSetCookie(),['JSESSIONID=good; Path=/; Secure; HttpOnly; SameSite=Lax'])
})
test('refuses off-host origin, non-API paths and test recovery',async()=>{
  settings()
  const req=(path)=>new Request(preview+path)
  assert.equal((await proxy.fetch(req('/api/campusride-staging?__cr_route=..%2Fadmin'))).status,404)
  assert.equal((await proxy.fetch(req('/api/v1/auth/forgot-password'))).status,404)
  process.env.CR_STAGING_API_ORIGIN='https://untrusted.invalid'
  assert.equal((await proxy.fetch(req('/api/v1/auth/csrf'))).status,503)
})

test('the preview permits the exact theme bootstrap and keeps preview pages out of search', () => {
  const read = path => readFileSync(new URL(path, import.meta.url), 'utf8')
  const settings = JSON.parse(read('../vercel.json'))
  const headers = new Map(settings.headers.find(entry => entry.source === '/(.*)').headers.map(({ key, value }) => [key, value]))
  const script = read('../index.html').replace(/\r\n/g, '\n').match(/<script>([\s\S]*?)<\/script>/)[1]
  const hash = createHash('sha256').update(script).digest('base64')
  assert.equal(headers.get('X-Robots-Tag'), 'noindex, nofollow')
  assert.equal(headers.get('Referrer-Policy'), 'no-referrer')
  assert.ok(headers.get('Content-Security-Policy').includes(`script-src 'self' 'sha256-${hash}'`))
})
