/* Trzyma samą aplikację, żeby otwierała się bez internetu. Muzyki ani odpowiedzi serwisów nie zapisuje. */
const name = 'freewave-e33cb47157f1'
const files = ["./","assets/APEv2Parser-B8bmSrBh.js","assets/APEv2Parser-cxoU1PUd.js","assets/AbstractID3v1Parser-B_s7aL3m.js","assets/AiffParser-CLATwBlq.js","assets/AmrParser-DpuMTKtC.js","assets/AsfParser-DY7ucfkl.js","assets/BasicParser-BXwAgTz8.js","assets/CafParser-DIJsbcsI.js","assets/DsdiffParser-DgF3qSge.js","assets/DsfParser-CNsWAebw.js","assets/EmbeddedID3v2-C7EA-7tl.js","assets/FlacParser-BpBQ0FYj.js","assets/FlacParser-DprfNkLd.js","assets/FlacStream-DNxsFpOH.js","assets/FlacToken-CC4bJhtP.js","assets/FrameParser-Ca2FUUPz.js","assets/ID3v1Parser-oVfWQdVH.js","assets/ID3v2Loader-gexOPxu0.js","assets/ID3v2Parser-Bw5Ab4Nv.js","assets/ID3v2Token-BaW-LJNv.js","assets/MP4Parser-WRKo-vNt.js","assets/MatroskaParser-CldMwPOR.js","assets/MediaFileType-BlhfQ9Rn.js","assets/MetadataCollector-COyvYM2S.js","assets/MpegParser-BR0HeVKK.js","assets/MusepackParser-CF0yTnja.js","assets/OggParser-BDwN6gi5.js","assets/SphericalVideo-BHTx33t3.js","assets/TokenizerView-i27SQWcc.js","assets/TrackInfo-DBrHMFuw.js","assets/Util-DS9AG4Hy.js","assets/VorbisTag-DMZG9r1w.js","assets/WavPackParser-QV_vxL2D.js","assets/WaveChunk-DjiWusLP.js","assets/WaveParser-CvcZEXay.js","assets/core-C4sR1Z8N.js","assets/core-CLq-IRI1.js","assets/flac-zM86gaMM.js","assets/id3v2-DmHQwe0L.js","assets/index-B3m_NAWD.js","assets/index-BOjrMJCg.css","assets/preload-helper-DVGy2Y_0.js","assets/type-e2Nbi0a8.js","assets/validate-jsAleQZ7.js","icon-180.png","icon-192.png","icon-512.png","icon-mask-512.png","icon.svg","manifest.webmanifest"]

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
