import type { Store } from './player'

/** Pamięć przeglądarki: biblioteka, pliki z muzyką i okładki. Nic z niej nie wychodzi z urządzenia. */
type Shelf = 'data' | 'songs' | 'covers' | 'pictures'
const shelves: Shelf[] = ['data', 'songs', 'covers', 'pictures']

const wait = <T>(ask: IDBRequest<T>) => new Promise<T>((done, fail) => { ask.onsuccess = () => done(ask.result); ask.onerror = () => fail(ask.error) })
const base = new Promise<IDBDatabase>((done, fail) => {
  const ask = indexedDB.open('freewave', 1)
  ask.onupgradeneeded = () => { for (const name of shelves) ask.result.createObjectStore(name) }
  ask.onsuccess = () => done(ask.result)
  ask.onerror = () => fail(ask.error)
})
base.catch(() => {})
const shelf = async (name: Shelf, mode: IDBTransactionMode) => (await base).transaction(name, mode).objectStore(name)
export const take = async <T>(name: Shelf, key: string): Promise<T | undefined> => wait((await shelf(name, 'readonly')).get(key))
export const drop = async (name: Shelf, key: string) => { await wait((await shelf(name, 'readwrite')).delete(key)) }
/** Czeka na koniec transakcji, bo dopiero wtedy wiadomo, że starczyło miejsca. */
export async function put(name: Shelf, key: string, value: unknown) {
  const store = await shelf(name, 'readwrite')
  await new Promise<void>((done, fail) => {
    store.transaction.oncomplete = () => done()
    store.transaction.onabort = store.transaction.onerror = () => fail(store.transaction.error)
    store.put(value, key)
  })
}

/** Czyta bibliotekę przed pierwszym rysowaniem, a potem zapisuje każdą zmianę. Kilka zmian naraz to jeden zapis. */
export async function openStore(): Promise<Store> {
  const first = await take<string>('data', 'library').catch(() => undefined)
  let next: string | null = null
  const flush = () => { if (next !== null) { const value = next; next = null; put('data', 'library', value).catch(() => {}) } }
  addEventListener('pagehide', flush)
  return { read: () => first ?? null, write(value) { if (next === null) setTimeout(flush, 150); next = value } }
}
