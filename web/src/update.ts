import { signal } from '@preact/signals'

interface Prompt extends Event { prompt(): Promise<void>; userChoice: Promise<{ outcome: string }> }

/** Gotowa nowa wersja, która czeka na odświeżenie strony. */
export const fresh = signal<ServiceWorker | null>(null)
export const hidden = signal(false)
export const checking = signal<'' | 'busy' | 'latest' | 'offline'>('')
let entry: ServiceWorkerRegistration | null = null

/** Aplikacja uruchomiona z ekranu początkowego, a nie w karcie przeglądarki. */
export const installed = signal(matchMedia('(display-mode: standalone)').matches || (navigator as Navigator & { standalone?: boolean }).standalone === true)
export const apple = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
const prompt = signal<Prompt | null>(null)

export function watchVersions() {
  addEventListener('beforeinstallprompt', (event) => { event.preventDefault(); prompt.value = event as Prompt })
  addEventListener('appinstalled', () => { installed.value = true })
  if (!import.meta.env.PROD || !('serviceWorker' in navigator)) return
  const work = navigator.serviceWorker
  // Przy pierwszej wizycie strona zaczyna być obsługiwana bez zmiany wersji, więc nie ma po co jej odświeżać.
  let first = !work.controller
  let reloaded = false
  work.addEventListener('controllerchange', () => {
    if (first) first = false
    else if (!reloaded) { reloaded = true; location.reload() }
  })
  work.register('./sw.js', { updateViaCache: 'none' }).then((found) => {
    entry = found
    const look = () => { if (found.waiting && work.controller) fresh.value = found.waiting }
    look()
    found.addEventListener('updatefound', () => found.installing?.addEventListener('statechange', look))
    setInterval(() => void found.update().catch(() => {}), 6 * 60 * 60 * 1000)
  }).catch(() => {})
}
export async function check() {
  checking.value = 'busy'
  try { await entry?.update(); checking.value = navigator.onLine ? 'latest' : 'offline' } catch { checking.value = 'offline' }
}
/** Przełącza stronę na nową wersję. Odświeża się dopiero, gdy ta przejmie sterowanie. */
export const update = () => fresh.peek()?.postMessage('teraz')
/** Prawda, gdy przeglądarka pokazała własne okno instalacji. */
export async function install() {
  const ask = prompt.peek()
  if (!ask) return false
  prompt.value = null
  await ask.prompt()
  return true
}
