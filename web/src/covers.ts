import { signal, type Signal } from '@preact/signals'
import { artHaze, artwork, haze, type Haze } from './art'
import { local } from './audio'
import { take } from './disk'
import { artSeed, type Track } from './track'

/** src równe null znaczy, że okładki nie ma i rysujemy własną. cors pozwala odczytać kolory z obrazu. */
interface Picture { src: string | null; cors: boolean }
const pictures = new Map<string, Signal<Picture>>()
const blob = async (shelf: 'covers' | 'pictures', key: string) => { const found = await take<Blob>(shelf, key).catch(() => undefined); return found ? URL.createObjectURL(found) : null }

/** Okładka utworu. Obraz z sieci próbujemy pobrać najpierw z prawem odczytu, potem zwyczajnie. */
export function picture(song: Track): Signal<Picture> {
  let found = pictures.get(song.url)
  if (!found) {
    found = signal<Picture>({ src: song.art || null, cors: true })
    pictures.set(song.url, found)
    if (song.url.startsWith(local)) { const it = found; void blob('covers', song.url).then((src) => { it.value = { src, cors: true } }) }
  }
  return found
}
export const pictureFailed = (song: Track) => { const it = picture(song); it.value = it.peek().cors && it.peek().src?.startsWith('https:') ? { src: it.peek().src, cors: false } : { src: null, cors: false } }

const own = new Map<string, Signal<string | null>>()
/** Okładka playlisty wgrana przez użytkownika. */
export function ownPicture(name: string) {
  let found = own.get(name)
  if (!found) {
    found = signal<string | null>(null)
    own.set(name, found)
    const it = found
    void blob('pictures', name).then((src) => { it.value = src })
  }
  return found
}

const hazes = new Map<string, Haze>()
const drawnHaze = (song: Track) => {
  const key = `art:${artSeed(song)}`
  let made = hazes.get(key)
  if (!made) hazes.set(key, (made = artHaze(artSeed(song))))
  return made
}
const waiting = new Map<string, Signal<Haze>>()
/** Kolory okładki. Zanim obraz się wczyta albo gdy serwis nie pozwala go odczytać, bierze je z własnej grafiki. */
export function hazeOf(song: Track): Signal<Haze> {
  const { src, cors } = picture(song).value
  const key = src && cors ? src : `art:${artSeed(song)}`
  let found = waiting.get(key)
  if (!found) {
    found = signal(drawnHaze(song))
    if (waiting.size > 80) waiting.clear()
    waiting.set(key, found)
    if (src && cors) {
      const it = found
      const image = new Image()
      image.crossOrigin = 'anonymous'
      image.onload = () => { try { it.value = haze(image) } catch { /* zostają kolory z grafiki */ } }
      image.src = src
    }
  }
  return found
}
/** Adres okładki na ekran blokady. */
export const artAddress = (song: Track) => picture(song).value.src ?? artwork(artSeed(song))
