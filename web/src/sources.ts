import { signal } from '@preact/signals'
import { english, t } from './lang'
import { track, trackOf, type Track } from './track'

/** Serwisy, których utwory grają w odtwarzaczu. Przedrostek zapisuje się w adresie utworu. */
export interface Source { id: 'audius' | 'archive' | 'jamendo' | 'youtube'; label: string; prefix: string }
export const Audius: Source = { id: 'audius', label: 'Audius', prefix: 'audius:' }
export const Archive: Source = { id: 'archive', label: 'Internet Archive', prefix: 'ia:' }
export const Jamendo: Source = { id: 'jamendo', label: 'Jamendo', prefix: 'jamendo:' }
/** Gra tylko w oficjalnym odtwarzaczu z tube.ts. */
export const YouTube: Source = { id: 'youtube', label: 'YouTube', prefix: 'yt:' }
const sources = [Audius, Archive, Jamendo, YouTube]
export const sourceOf = (url: string) => sources.find((s) => url.startsWith(s.prefix)) ?? null
export const albumsFrom = (source: Source) => (english.value ? 'Albums from ' : 'Albumy z ') + source.label

export const validKey = (key: string) => /^[a-zA-Z0-9]{6,64}$/.test(key)
/** Adres, z którego da się odtworzyć utwór. Pliki z urządzenia zostają bez zmian. */
export function streamUrl(url: string, jamendoKey: string): string | null {
  const source = sourceOf(url)
  if (!source) return url
  const id = url.slice(source.prefix.length)
  switch (source.id) {
    case 'audius': return `https://api.audius.co/v1/tracks/${id}/stream?app_name=FreeWave`
    case 'archive': return `https://archive.org/download/${id}`
    case 'jamendo': return validKey(jamendoKey) ? `https://api.jamendo.com/v3.0/tracks/file/?client_id=${jamendoKey}&id=${id}&action=stream&audioformat=mp32` : null
    case 'youtube': return null
  }
}

export type Web = (url: string) => Promise<string>
export const internet: Web = async (url) => {
  if (!url.startsWith('https://')) throw new Error('https')
  const answer = await fetch(url, { signal: AbortSignal.timeout(20000), credentials: 'omit' })
  if (!answer.ok) throw new Error(`HTTP ${answer.status}`)
  return answer.text()
}

/** Album z sieci na liście wyników. Utwory dociągają się po otwarciu. count równe zero znaczy, że liczba utworów nie jest znana. */
export interface Disc { id: string; title: string; artist: string; source: Source; art: string; count: number }
export const discKey = (d: Disc) => d.source.prefix + d.id
const disc = (id: string, title: string, artist: string, source: Source, art = '', count = 0): Disc => ({ id, title, artist, source, art: source === Archive ? archiveArt(id) : art, count })

type Row = Record<string, unknown>
const isRow = (v: unknown): v is Row => typeof v === 'object' && v !== null && !Array.isArray(v)
const single = (v: unknown) => (typeof v === 'string' || typeof v === 'number' || typeof v === 'boolean' ? String(v) : '')
const text = (row: Row | undefined, key: string): string => {
  const v = row?.[key]
  return Array.isArray(v) ? v.map(single).filter(Boolean).join(', ') : single(v)
}
const child = (row: Row | undefined, key: string) => (isRow(row?.[key]) ? (row[key] as Row) : undefined)
const list = (row: Row | undefined, key: string) => (Array.isArray(row?.[key]) ? (row[key] as unknown[]).filter(isRow) : [])
const root = (body: string) => {
  const value: unknown = JSON.parse(body)
  if (!isRow(value)) throw new Error('JSON')
  return value
}
const plain = (s: string) => s.replaceAll('&quot;', '"').replaceAll('&#039;', "'").replaceAll('&#39;', "'").replaceAll('&lt;', '<').replaceAll('&gt;', '>').replaceAll('&amp;', '&').trim()
const safe = (url: string) => (url.startsWith('https://') ? url : '')
const unique = <T>(all: T[], key: (one: T) => string) => {
  const seen = new Set<string>()
  return all.filter((one) => !seen.has(key(one)) && seen.add(key(one)))
}
export const byUrl = (all: Track[]) => unique(all, (s) => s.url)
const plainId = /^[a-zA-Z0-9]+$/

export const parseAudius = (body: string): Track[] => byUrl(list(root(body), 'data').flatMap((row) => {
  const id = text(row, 'id')
  const open = text(row, 'is_streamable') !== 'false' && text(row, 'is_stream_gated') !== 'true' && text(row, 'is_delete') !== 'true' && text(child(row, 'access'), 'stream') !== 'false'
  if (!open || !plainId.test(id)) return []
  const page = text(row, 'permalink')
  const tags = [`g:${text(row, 'genre')}`, `m:${text(row, 'mood')}`, ...text(row, 'tags').split(',').slice(0, 8).map((tag) => `t:${tag.trim().toLowerCase()}`)]
  return [track(text(row, 'title').trim() || t('Bez tytułu'), Audius.prefix + id, {
    artist: text(child(row, 'user'), 'name').trim(),
    album: text(child(row, 'album_backlink'), 'playlist_name'),
    art: safe(text(child(row, 'artwork'), '480x480')),
    link: page.startsWith('/') ? `https://audius.co${page}` : '',
    tags: tags.filter((tag) => tag.length > 2).map((tag) => tag.replaceAll(';', ' ')).join(';'),
  })]
}))

const jamendoRows = (body: string) => {
  const answer = root(body)
  if (text(child(answer, 'headers'), 'status') === 'failed') throw new Error('Jamendo')
  return list(answer, 'results')
}
export const parseJamendo = (body: string): Track[] => jamendoRows(body).flatMap((row) => {
  const id = text(row, 'id')
  if (!/^[0-9]+$/.test(id)) return []
  const kinds = child(child(row, 'musicinfo'), 'tags')?.genres
  return [track(plain(text(row, 'name')), Jamendo.prefix + id, {
    artist: plain(text(row, 'artist_name')), album: plain(text(row, 'album_name')), art: safe(text(row, 'image')), link: safe(text(row, 'shareurl')),
    tags: (Array.isArray(kinds) ? kinds.map(single).filter(Boolean) : []).map((kind) => `g:${kind[0].toUpperCase()}${kind.slice(1)}`).join(';'),
  })]
})

export const parseAudiusAlbums = (body: string): Disc[] => unique(list(child(root(body), 'data'), 'albums').flatMap((row) => {
  const id = text(row, 'id')
  const count = Math.trunc(Number(text(row, 'track_count'))) || 0
  const open = text(row, 'is_album') === 'true' && text(row, 'is_stream_gated') !== 'true' && text(row, 'is_delete') !== 'true' && text(child(row, 'access'), 'stream') !== 'false'
  return !open || !count || !plainId.test(id) ? [] : [disc(id, text(row, 'playlist_name').trim() || 'Album', text(child(row, 'user'), 'name').trim(), Audius, safe(text(child(row, 'artwork'), '480x480')), count)]
}), discKey)

const jamendoDisc = (row: Row) => disc(text(row, 'id'), plain(text(row, 'name')), plain(text(row, 'artist_name')), Jamendo, safe(text(row, 'image')))
export const parseJamendoAlbums = (body: string): Disc[] => jamendoRows(body).filter((row) => plainId.test(text(row, 'id'))).map(jamendoDisc)
export type Album = [Disc, Track[]]
/** Utwory albumu z Jamendo. Dane artysty i okładka są przy albumie, a nie przy utworach. */
export function parseJamendoAlbum(body: string): Album | null {
  const row = jamendoRows(body)[0]
  if (!row) return null
  const one = jamendoDisc(row)
  const place = (r: Row) => parseInt(text(r, 'position')) || Infinity
  return [one, list(row, 'tracks').filter((r) => plainId.test(text(r, 'id'))).sort((a, b) => place(a) - place(b) || 0).map((r) =>
    track(plain(text(r, 'name')), Jamendo.prefix + text(r, 'id'), { artist: one.artist, album: one.title, art: one.art, link: `https://www.jamendo.com/track/${text(r, 'id')}` }))]
}

export const parseArchive = (body: string): Disc[] => list(child(root(body), 'response'), 'docs').flatMap((row) => {
  const id = text(row, 'identifier')
  return /^[a-zA-Z0-9._-]+$/.test(id) ? [disc(id, text(row, 'title') || id, text(row, 'creator'), Archive)] : []
})
export const archiveArt = (id: string) => `https://archive.org/services/img/${id}`

/** Każdy utwór ma w Archive kilka formatów. Wybieramy jeden plik MP3 na utwór, w kolejności z albumu. */
export function parseArchiveAlbum(id: string, body: string): Album {
  const all = root(body)
  const info = child(all, 'metadata')
  const one = disc(id, text(info, 'title') || id, text(info, 'creator'), Archive)
  const best = ['VBR MP3', '320Kbps MP3', '256Kbps MP3', '192Kbps MP3', 'MP3', '128Kbps MP3', '64Kbps MP3']
  const rank = (file: Row) => (best.indexOf(text(file, 'format')) + best.length + 1) % (best.length + 1)
  const groups = new Map<string, Row>()
  for (const file of list(all, 'files')) {
    if (!/\.mp3$/i.test(text(file, 'name')) || text(file, 'private') === 'true') continue
    const name = (text(file, 'original') || text(file, 'name')).replace(/\.[^.]*$/, '').replace(/_64kb$/, '').replace(/_vbr$/, '')
    const old = groups.get(name)
    if (!old || rank(file) < rank(old)) groups.set(name, file)
  }
  const number = (file: Row) => { const n = parseInt(text(file, 'track')); return Number.isNaN(n) ? Number.MAX_SAFE_INTEGER : n }
  const files = [...groups.values()].sort((a, b) => number(a) - number(b) || (text(a, 'name') < text(b, 'name') ? -1 : 1))
  return [one, files.map((file) => {
    const name = text(file, 'name')
    const artist = text(file, 'artist') || one.artist
    const full = text(file, 'title')
    const title = (full.startsWith(`${artist} - `) ? full.slice(artist.length + 3) : full).trim()
    return track(title || trackOf(name.slice(name.lastIndexOf('/') + 1), '').name, `${Archive.prefix}${id}/${name.split('/').map(encodeURIComponent).join('/')}`,
      { artist, album: one.title, art: archiveArt(id), link: `https://archive.org/details/${id}` })
  })]
}

export interface Genre { label: string; audius: string }
const genre = (label: string, audius = label): Genre => ({ label, audius })
export const genres = [genre('Pop'), genre('Elektronika', 'Electronic'), genre('R&B', 'R&B/Soul'), genre('Jazz'), genre('Hip-hop', 'Hip-Hop/Rap'), genre('Rock'),
  genre('Klasyka', 'Classical'), genre('Lo-fi', 'Lo-Fi'), genre('Indie', 'Alternative'), genre('Ambient'), genre('Techno'), genre('Metal')]
/** Gatunki do pytania o gust. */
export const moods = [genre('Pop'), genre('Hip-hop', 'Hip-Hop/Rap'), genre('Rock'), genre('Elektronika', 'Electronic'), genre('House'), genre('R&B', 'R&B/Soul'), genre('Lo-fi', 'Lo-Fi'),
  genre('Techno'), genre('Indie', 'Alternative'), genre('Jazz'), genre('Metal'), genre('Ambient'), genre('Klasyka', 'Classical')]

/** Losowość z ziarna, żeby lista z danego dnia była za każdym razem ta sama. */
export function dice(start: number) {
  let a = (start ^ (start / 2 ** 32)) >>> 0
  return () => {
    a = (a + 0x6d2b79f5) | 0
    let x = Math.imul(a ^ (a >>> 15), 1 | a)
    x = (x + Math.imul(x ^ (x >>> 7), 61 | x)) ^ x
    return ((x ^ (x >>> 14)) >>> 0) / 2 ** 32
  }
}
export function shuffled<T>(all: T[], random: () => number = Math.random): T[] {
  const out = [...all]
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1))
    ;[out[i], out[j]] = [out[j], out[i]]
  }
  return out
}

/** Nagrania z domeny publicznej w Internet Archive: komplet Chopina i symfonie Beethovena z Musopen. */
const halls = [['musopen-chopin', 'Fryderyk Chopin'], ['Musopen-Libre', 'Ludwig van Beethoven']]
const composers = ['Bach', 'Mozart', 'Debussy', 'Vivaldi', 'Satie', 'Liszt', 'Tchaikovsky', 'Schubert', 'Grieg', 'Rachmaninoff']
const modern = /remix|\btrap\b|type beat|lo-?fi|techno|\bedm\b|dubstep|drill|phonk|synth|\bhouse\b|\brap\b|disco|hardstyle|\bbass\b/i
/** Pod gatunkiem Classical ludzie wrzucają na Audius wszystko. Zostają utwory z nazwiskiem kompozytora i bez współczesnych przeróbek. */
export const trueClassics = (found: Track[], composer: string) =>
  found.filter((s) => s.name.toLowerCase().includes(composer.toLowerCase()) && s.tags.includes('g:Classical') && !modern.test(`${s.name} ${s.tags}`))

export const orNull = <T>(work: Promise<T>): Promise<T | null> => work.catch(() => null)
/** Przeplata listy, żeby pierwsze miejsca z każdej były traktowane jako równie popularne. */
export const weave = (lists: Track[][]) => byUrl(Array.from({ length: Math.max(0, ...lists.map((l) => l.length)) }, (_, i) => lists.flatMap((l) => l[i] ?? [])).flat())

const audiusApi = 'https://api.audius.co/v1/'
const jamendoApi = 'https://api.jamendo.com/v3.0/'

/** Zapytania do serwisów. Ostatnie odpowiedzi zostają w pamięci, żeby powrót na ekran nie pobierał ich od nowa. */
export class Catalog {
  private memory = new Map<string, unknown>()
  /** Albumy z wyników. Audius podaje potem same utwory, więc tytuł i okładkę trzeba zapamiętać. */
  private discs = new Map<string, Disc>()
  constructor(private web: Web = internet) {}

  private async once<T>(url: string, parse: (body: string) => T): Promise<T> {
    if (this.memory.has(url)) return this.memory.get(url) as T
    const value = parse(await this.web(url))
    if (this.memory.size >= 48) this.memory.delete(this.memory.keys().next().value!)
    this.memory.set(url, value)
    return value
  }
  private keep(found: Disc[]) {
    for (const one of found) this.discs.set(discKey(one), one)
    return found
  }

  trending(kind = '', time = 'week'): Promise<Track[]> {
    if (kind === 'Classical') return this.classical()
    return this.once(`${audiusApi}tracks/trending?time=${time}&limit=30&app_name=FreeWave${kind ? `&genre=${encodeURIComponent(kind)}` : ''}`, parseAudius)
  }
  /** Muzyka poważna: nagrania Musopen i wykonania znanych kompozytorów z Audius. day zmienia wybór. */
  async classical(day = 0): Promise<Track[]> {
    const random = dice(day)
    const asks = [
      ...halls.map(async ([id, artist]) => shuffled((await this.album(Archive.prefix + id))[1].map((s) => ({ ...s, artist, tags: 'g:Classical;t:piano' })), random)),
      ...shuffled(composers, random).slice(0, 5).map(async (who) => trueClassics(await this.once(`${audiusApi}tracks/search?query=${who}&genre=Classical&limit=30&app_name=FreeWave`, parseAudius), who)),
    ]
    const found = await Promise.all(asks.map(async (ask) => (await orNull(ask)) ?? []))
    if (found.every((l) => !l.length)) throw new Error('Brak sieci')
    return weave(found)
  }
  /** Popularne utwory od mniej znanych artystów. */
  underground() { return this.once(`${audiusApi}tracks/trending/underground?limit=30&app_name=FreeWave`, parseAudius) }
  audius(query: string) { return this.once(`${audiusApi}tracks/search?query=${encodeURIComponent(query)}&limit=20&app_name=FreeWave`, parseAudius) }
  jamendo(query: string, key: string) { return this.once(`${jamendoApi}tracks/?client_id=${key}&format=json&limit=20&imagesize=400&include=musicinfo&search=${encodeURIComponent(query)}`, parseJamendo) }
  async archive(query: string): Promise<Disc[]> {
    // Zostają same słowa, bo znaki specjalne mają w tej wyszukiwarce własne znaczenie.
    const words = query.split(/[^\p{L}\p{N}]+/u).filter(Boolean).map((w) => w.toLowerCase()).join(' AND ')
    if (!words) return []
    const ask = encodeURIComponent(`mediatype:audio AND collection:(netlabels OR etree) AND (title:(${words}) OR creator:(${words}))`)
    return this.once(`https://archive.org/advancedsearch.php?q=${ask}&fl=identifier,title,creator&sort%5B%5D=downloads+desc&rows=15&output=json`, parseArchive)
  }
  tube(id: string) { return this.once(tubeInfo(id), (body) => parseTube(id, body)) }
  async audiusAlbums(query: string) { return this.keep(await this.once(`${audiusApi}search/autocomplete?kind=albums&query=${encodeURIComponent(query)}&limit=12&app_name=FreeWave`, parseAudiusAlbums)) }
  async jamendoAlbums(query: string, key: string) {
    const ask = (by: string) => `${jamendoApi}albums/?client_id=${key}&format=json&limit=12&imagesize=400&order=popularity_total&${by}=${encodeURIComponent(query)}`
    const named = await this.once(ask('namesearch'), parseJamendoAlbums)
    // Zapytanie może być nazwą artysty, a nie albumu.
    const made = named.length >= 12 ? [] : ((await orNull(this.once(ask('artist_name'), parseJamendoAlbums))) ?? [])
    return this.keep(unique([...made, ...named], (d) => d.id))
  }
  async album(address: string, key = ''): Promise<Album> {
    const source = sourceOf(address)
    const id = address.slice(source?.prefix.length ?? 0)
    if (source === Audius) {
      const songs = await this.once(`${audiusApi}playlists/${id}/tracks?app_name=FreeWave`, parseAudius)
      const one = this.discs.get(address) ?? disc(id, songs[0]?.album || 'Album', songs[0]?.artist ?? '', Audius)
      return [one, songs.map((s) => ({ ...s, album: one.title }))]
    }
    if (source === Jamendo) return this.once(`${jamendoApi}albums/tracks/?client_id=${key}&format=json&imagesize=400&id=${id}`, (body) => { const found = parseJamendoAlbum(body); if (!found) throw new Error('Jamendo'); return found })
    if (source === Archive) return this.once(`https://archive.org/metadata/${id}`, (body) => parseArchiveAlbum(id, body))
    throw new Error('YouTube')
  }
}

// YouTube: nazwy, linki i wyniki z Invidious

/** Tytuły filmów mają zwykle artystę w środku i dopiski w nawiasach. Tekst piosenki da się znaleźć tylko po czystej nazwie. */
export function tubeNames(title: string, channel: string): [name: string, artist: string] {
  const clean = title.replace(/\s*[([][^)\]]*(official|oficjaln|lyric|audio|video|teledysk|visuali[sz]er|\bhd\b|\b4k\b)[^)\]]*[)\]]/gi, '').trim() || title.trim()
  const topic = channel.endsWith(' - Topic')
  const cut = clean.match(/^(.*?)\s[-–]\s(.*)$/s)
  return cut && !topic ? [cut[2].trim(), cut[1].trim()] : [clean, channel.replace(/ - Topic$/, '').replace(/VEVO$/, '').trim()]
}
export function tubeTrack(id: string, title: string, channel: string): Track {
  const [name, artist] = tubeNames(title, channel)
  return track(name, YouTube.prefix + id, { artist, art: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`, link: `https://www.youtube.com/watch?v=${id}` })
}
/** Publiczny opis filmu, dostępny bez klucza. */
export const parseTube = (id: string, body: string) => { const row = root(body); return tubeTrack(id, text(row, 'title') || 'YouTube', text(row, 'author_name')) }
const tubeInfo = (id: string) => `https://www.youtube.com/oembed?format=json&url=${encodeURIComponent(`https://www.youtube.com/watch?v=${id}`)}`

const film = /^[a-zA-Z0-9_-]{11}$/
const address = (raw: string) => { try { return new URL(raw.includes('://') ? raw : `https://${raw}`) } catch { return null } }
export function youtubeId(input: string): string | null {
  const raw = input.trim()
  if (film.test(raw)) return raw
  const url = address(raw)
  if (!url || !/^https?:$/.test(url.protocol)) return null
  const parts = url.pathname.replace(/^\/+|\/+$/g, '').split('/')
  let id: string | null | undefined
  if (url.hostname === 'youtu.be') id = parts.length === 1 ? parts[0] : null
  else if (['youtube.com', 'www.youtube.com', 'music.youtube.com', 'm.youtube.com'].includes(url.hostname)) {
    if (parts[0] === 'watch') id = url.searchParams.get('v')
    else if (['shorts', 'embed', 'live'].includes(parts[0])) id = parts[1]
  }
  return id && film.test(id) ? id : null
}
/** Link do utworu, playlisty lub profilu, który zagra oficjalny odtwarzacz SoundCloud. */
export function soundCloudPlayer(input: string): string | null {
  const raw = input.trim()
  if (!raw.includes('soundcloud.com') || /\s/.test(raw)) return null
  const url = address(raw)
  if (!url || !['soundcloud.com', 'www.soundcloud.com', 'm.soundcloud.com'].includes(url.hostname)) return null
  const path = url.pathname.replace(/^\/+|\/+$/g, '')
  return path ? `https://w.soundcloud.com/player/?url=${encodeURIComponent(`https://soundcloud.com/${path}`)}&color=%23fd037a&auto_play=true&visual=true` : null
}

export interface Video { id: string; title: string; channel: string }
/** Kanały "Artysta - Topic" mają zamiast teledysku nieruchomą okładkę płyty, więc idą na początek. */
export const coversFirst = (found: Video[]) => [...found].sort((a, b) => Number(b.channel.endsWith(' - Topic')) - Number(a.channel.endsWith(' - Topic')))
export const parseVideos = (body: string): Video[] => {
  const rows: unknown = JSON.parse(body)
  return (Array.isArray(rows) ? rows.slice(0, 30).filter(isRow) : []).flatMap((row) => (film.test(text(row, 'videoId')) && text(row, 'title') ? [{ id: text(row, 'videoId'), title: text(row, 'title'), channel: text(row, 'author') }] : []))
}
const cleanHost = (host: string) => host.trim().replace(/\/+$/, '')
export const validHost = (host: string) => /^https:\/\/[a-zA-Z0-9.-]+(:[0-9]{1,5})?$/.test(cleanHost(host))
export const findVideos = async (host: string, query: string) => coversFirst(parseVideos(await internet(`${cleanHost(host)}/api/v1/search?q=${encodeURIComponent(query)}&type=video`)))

// SoundCloud

/** Zostaje sama nazwa konta, do zamknięcia karty. Tokena strona nie trzyma, bo po sprawdzeniu nie jest już potrzebny. */
export const soundCloudName = signal('')
export async function soundCloudLogin(value: string): Promise<string> {
  const key = value.trim().replace(/^oauth_token=/, '').replace(/^OAuth /, '').trim()
  if (!/^[\x21-\x3a\x3c-\x7e]+$/.test(key)) return t('Wklej tylko wartość oauth_token.')
  try {
    const answer = await fetch('https://api.soundcloud.com/me', { headers: { Authorization: `OAuth ${key}`, Accept: 'application/json' }, redirect: 'error', credentials: 'omit', signal: AbortSignal.timeout(15000) })
    if (answer.status === 401 || answer.status === 403) return t('SoundCloud odrzucił token. Token sesji strony może nie działać w publicznym API.')
    if (answer.status !== 200) return `${t('SoundCloud zwrócił błąd HTTP')} ${answer.status}.`
    const name = text(root(await answer.text()), 'username')
    if (!name.trim()) return t('Brak nazwy użytkownika w odpowiedzi.')
    soundCloudName.value = name
    return ''
  } catch { return t('Nie udało się sprawdzić konta. Spróbuj ponownie.') }
}
