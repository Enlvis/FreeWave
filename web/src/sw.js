/* Trzyma samą aplikację, żeby otwierała się bez internetu. Muzyki ani odpowiedzi serwisów nie zapisuje. */
const name = 'freewave-__VERSION__'
const files = __FILES__

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(name).then((cache) => cache.addAll(files.map((file) => new Request(file, { cache: 'reload' })))))
})
self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys().then((all) => Promise.all(all.filter((key) => key.startsWith('freewave-') && key !== name).map((key) => caches.delete(key)))).then(() => self.clients.claim()))
})
// Nowa wersja czeka, aż ktoś dotknie Zaktualizuj, żeby nie przerywać muzyki.
self.addEventListener('message', (event) => { if (event.data === 'teraz') self.skipWaiting() })
self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url)
  if (event.request.method !== 'GET' || url.origin !== location.origin || !url.href.startsWith(self.registration.scope)) return
  const page = event.request.mode === 'navigate'
  event.respondWith(caches.open(name).then(async (cache) => {
    const kept = await cache.match(page ? './' : event.request, { ignoreSearch: page })
    if (kept) return kept
    const answer = await fetch(event.request)
    // Czcionki dokłada dopiero, gdy są potrzebne.
    if (answer.ok && url.pathname.endsWith('.woff2')) await cache.put(event.request, answer.clone())
    return answer
  }))
})
