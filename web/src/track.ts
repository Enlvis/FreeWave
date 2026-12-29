import { t } from './lang'

/** art i link mają tylko utwory z sieci: adres okładki i strona utworu w serwisie. */
export interface Track {
  name: string
  /** Adres w stylu "audius:x5dg3" albo "file:…" dla pliku zapisanego w przeglądarce. */
  url: string
  artist: string
  album: string
  art: string
  link: string
  /** Cechy do polecania, na przykład "g:Electronic;m:Peaceful;t:techno". Mają je utwory z sieci. */
  tags: string
}
export const track = (name: string, url: string, more: Partial<Track> = {}): Track => ({ name, url, artist: '', album: '', art: '', link: '', tags: '', ...more })
export const sameText = (a: string, b: string) => a.toLowerCase() === b.toLowerCase()

/** Zapis utworu w bibliotece i w pokojach. Kolejność pól jest wspólna z aplikacją na telefon i komputer. */
export const pack = (s: Track) => [s.url, s.name, s.artist, s.album, s.art, s.link, s.tags]
/** Starsze zapisy mają cztery pola, bo nie znały utworów z sieci. */
export function unpack(row: unknown): Track | null {
  if (!Array.isArray(row) || row.length < 4) return null
  const [url, name, artist, album, art = '', link = '', tags = ''] = row.map(String)
  return { url, name, artist, album, art, link, tags }
}

export const extensions = ['mp3', 'm4a', 'aac', 'wav', 'flac', 'ogg', 'oga', 'opus', 'aif', 'aiff', 'wma', 'mp4', 'mka', 'amr', 'weba']

/** Tytuł i artysta z tagów, a gdy ich nie ma, z nazwy pliku "Artysta - Tytuł.mp3". */
export function trackOf(file: string, url: string, title = '', artist = '', album = ''): Track {
  const dot = file.lastIndexOf('.')
  const plain = dot > 0 && extensions.includes(file.slice(dot + 1).toLowerCase()) ? file.slice(0, dot) : file
  const cut = plain.indexOf(' - ')
  return track(title.trim() || (cut >= 0 ? plain.slice(cut + 3) : plain).trim() || t('Bez tytułu'), url, {
    artist: artist.trim() || (cut >= 0 ? plain.slice(0, cut).trim() : ''),
    album: album.trim(),
  })
}

/** Ten sam skrót co w Kotlinie, więc utwór bez okładki dostaje tę samą grafikę w każdej wersji. */
export function hashCode(text: string) {
  let h = 0
  for (let i = 0; i < text.length; i++) h = (Math.imul(h, 31) + text.charCodeAt(i)) | 0
  return h
}
export const seed = (text: string) => ((hashCode(text) % 60) + 60) % 60
export const artSeed = (s: Track) => seed(s.album || s.name)
