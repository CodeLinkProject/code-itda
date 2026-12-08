/* Generated during production build. Never cache API responses or page HTML. */
const CACHE_NAME = __CACHE_NAME__
const STATIC_FILES = __STATIC_FILES__
const allowed = new Set(STATIC_FILES)

self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE_NAME).then(cache => cache.addAll(STATIC_FILES.map(path => new Request(path, { cache: 'reload', credentials: 'omit' })))))
})
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(key => key.startsWith('codeitda-static-') && key !== CACHE_NAME).map(key => caches.delete(key)))))
})
self.addEventListener('message', event => {
  if (event.data?.type === 'SKIP_WAITING') self.skipWaiting()
})
self.addEventListener('fetch', event => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== 'GET' || url.origin !== self.location.origin || request.headers.has('Authorization')
      || url.pathname === '/api' || url.pathname.startsWith('/api/') || url.pathname.startsWith('/auth/')) return
  if (request.mode === 'navigate') {
    // Navigations can contain personal state. Do not write their responses to Cache Storage.
    event.respondWith(fetch(request).catch(() => caches.open(CACHE_NAME).then(cache => cache.match('/offline.html'))))
  } else if (!url.search && allowed.has(url.pathname)) {
    event.respondWith(caches.open(CACHE_NAME).then(cache => cache.match(url.pathname)).then(cached => cached || fetch(request)))
  }
})
