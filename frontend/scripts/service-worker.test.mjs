import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import vm from 'node:vm'

const code = await readFile(new URL('../dist/sw.js', import.meta.url), 'utf8')
function worker(offline = false) {
  const events = new Map(), cached = []
  let skipped = 0
  const self = { location: { origin: 'https://learn.example.invalid' }, addEventListener: (name, handler) => events.set(name, handler), skipWaiting: () => skipped++ }
  const context = { self, URL, Request, fetch: async () => { if (offline) throw new Error('offline'); return 'network' }, caches: { open: async () => ({ match: async path => { cached.push(path); return 'cached:' + path } }) } }
  vm.runInNewContext(code, context)
  async function fetchRequest(path, options = {}) {
    let response
    const request = { url: 'https://learn.example.invalid' + path, method: 'GET', headers: new Headers(), mode: 'cors', ...options }
    events.get('fetch')({ request, respondWith: value => { response = value } })
    return response === undefined ? 'bypass' : await response
  }
  return { fetchRequest, cached, events, skipped: () => skipped }
}
test('private, mutation, auth, external and query requests bypass service worker', async () => {
  const w = worker()
  for (const path of ['/api/v1/members/me', '/api', '/auth/github/result', '/login?token=sensitive', '/assets/not-in-build.js']) assert.equal(await w.fetchRequest(path), 'bypass')
  assert.equal(await w.fetchRequest('/login', { method: 'POST' }), 'bypass')
  assert.equal(await w.fetchRequest('/offline.html', { headers: new Headers({ Authorization: 'Bearer sensitive' }) }), 'bypass')
  assert.equal(await w.fetchRequest('/', { url: 'https://another.example.invalid/' }), 'bypass')
  assert.deepEqual(w.cached, [])
})
test('online navigation is never cached; offline navigation returns only public notice', async () => {
  const online = worker()
  assert.equal(await online.fetchRequest('/settings', { mode: 'navigate' }), 'network')
  assert.deepEqual(online.cached, [])
  const offline = worker(true)
  assert.equal(await offline.fetchRequest('/settings', { mode: 'navigate' }), 'cached:/offline.html')
  assert.equal(await offline.fetchRequest('/mycode?conceptCode=DB-02-03-03', { mode: 'navigate' }), 'cached:/offline.html')
  assert.deepEqual(offline.cached, ['/offline.html', '/offline.html'])
})
test('waiting worker activates only after explicit update message', () => {
  const w = worker()
  assert.equal(w.skipped(), 0)
  w.events.get('message')({ data: { type: 'OTHER' } })
  assert.equal(w.skipped(), 0)
  w.events.get('message')({ data: { type: 'SKIP_WAITING' } })
  assert.equal(w.skipped(), 1)
})
