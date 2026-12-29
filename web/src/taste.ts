import { byUrl, dice, orNull, sourceOf, weave, type Catalog } from './sources'
import { sameText, type Track } from './track'
import type { Player } from './player'

export const day = 24 * 60 * 60 * 1000

/** Cechy utworu: "a:" artysta, "g:" gatunek, "m:" nastrój, "t:" tag. */
const marksOf = (song: Track) => song.tags.split(';').filter((tag) => tag.length > 2)
export const traits = (song: Track) => (song.artist.trim() ? [...marksOf(song), `a:${song.artist.trim().toLowerCase()}`] : marksOf(song))
type Mark = [value: number, at: number]
const clamp = (v: number, low: number, high: number) => Math.min(high, Math.max(low, v))

/**
 * Gust, którego aplikacja uczy się na urządzeniu. Każda cecha ma wagę: rośnie, gdy utwór został dosłuchany
 * lub polubiony, i maleje, gdy został pominięty. Po 30 dniach stara waga liczy się o połowę mniej, więc gust może się zmieniać.
 */
export class Taste {
  constructor(private marks = new Map<string, Mark>(), private heard = new Map<string, number>(), private skipped = new Map<string, number>(), readonly events = 0) {}

  /** Od kilku sygnałów można coś sensownie polecić. */
  get known() { return this.events >= 3 && [...this.marks.values()].some(([value]) => value > 0) }
  weight(key: string, now: number) {
    const mark = this.marks.get(key)
    return mark ? mark[0] * 0.5 ** (Math.max(0, now - mark[1]) / (30 * day)) : 0
  }
  top(kind: string, count: number, now: number) {
    return [...this.marks.keys()].filter((key) => key.startsWith(kind)).map((key) => [key, this.weight(key, now)] as const).filter(([, w]) => w > 0.2).sort((a, b) => b[1] - a[1]).slice(0, count).map(([key]) => key.slice(2))
  }
  since(url: string, now: number) { const at = this.heard.get(url); return at === undefined ? null : now - at }
  skippedLately(url: string, now: number) { const at = this.skipped.get(url); return at !== undefined && now - at < 14 * day }

  /** Gatunki wskazane przez słuchacza. Wskazany dostaje mocny start, a odznaczony jest zapominany. */
  choose(liked: Set<string>, asked: string[], now: number) {
    const next = new Map(this.marks)
    for (const genre of asked) {
      const key = `g:${genre}`
      if (liked.has(genre)) next.set(key, [Math.max(4, this.weight(key, now)), now])
      else if (this.likes(genre, now)) next.delete(key)
    }
    // Sam wybór wystarcza, żeby od razu polecać.
    return new Taste(next, this.heard, this.skipped, liked.size ? Math.max(3, this.events) : this.events)
  }
  likes(genre: string, now: number) { return this.weight(`g:${genre}`, now) >= 1.5 }
  /** Gatunki, które słuchacz lubi na tyle, żeby trzymać się tylko ich. */
  genres(now: number) { return this.top('g:', 6, now).filter((genre) => this.likes(genre, now)) }

  /** Dopisuje sygnał. Dodatni znaczy, że się podobało. */
  learn(song: Track, signal: number, now: number, played = false) {
    let next = new Map(this.marks)
    const tags = Math.max(1, song.tags.split(';').filter((tag) => tag.startsWith('t:')).length)
    for (const key of traits(song)) {
      // Gatunek mówi najwięcej, a pojedynczy tag tym mniej, im więcej ich jest.
      const share = key[0] === 'a' || key[0] === 'g' ? 1 : key[0] === 'm' ? 0.5 : 1.2 / tags
      next.set(key, [clamp(this.weight(key, now) + signal * share, -12, 24), now])
    }
    if (next.size > 400) next = new Map([...next].sort((a, b) => Math.abs(this.weight(b[0], now)) - Math.abs(this.weight(a[0], now))).slice(0, 300))
    const recent = (map: Map<string, number>) => {
      const all = new Map(map).set(song.url, now)
      return all.size <= 500 ? all : new Map([...all].sort((a, b) => b[1] - a[1]).slice(0, 400))
    }
    return new Taste(next, played ? recent(this.heard) : this.heard, played && signal < 0 ? recent(this.skipped) : this.skipped, this.events + 1)
  }

  save() { return { events: this.events, marks: Object.fromEntries(this.marks), heard: Object.fromEntries(this.heard), skipped: Object.fromEntries(this.skipped) } }
  static load(value: unknown) {
    try {
      const root = value as { events: number; marks: Record<string, Mark>; heard: Record<string, number>; skipped: Record<string, number> }
      const marks = new Map(Object.entries(root.marks).map(([key, row]) => [key, [Number(row[0]) || 0, Number(row[1]) || 0] as Mark]))
      const times = (rows: Record<string, number>) => new Map(Object.entries(rows).map(([url, at]) => [url, Number(at) || 0]))
      return new Taste(marks, times(root.heard), times(root.skipped), Math.trunc(root.events) || 0)
    } catch { return new Taste() }
  }
}

/** Jak bardzo podobne są dwa utwory, od 0 do 1. */
export function alike(a: Track, b: Track) {
  if (a.artist.trim() && sameText(a.artist, b.artist)) return 1
  const x = new Set(a.tags.split(';').filter(Boolean))
  const y = new Set(b.tags.split(';').filter(Boolean))
  if (!x.size || !y.size) return 0
  const both = [...x].filter((tag) => y.has(tag)).length
  return (0.6 * both) / (x.size + y.size - both)
}

const talk = ['g:Podcasts', 'g:Audiobooks', 'g:Comedy', 'g:Spoken Word']

/**
 * Układa polecane z pool, w której utwory stoją od najpopularniejszych.
 * Najpierw ocenia każdy utwór, a potem wybiera po jednym, odejmując punkty za podobieństwo do już wybranych.
 * Co piąte miejsce dostaje coś spoza znanych gatunków, żeby lista nie zamknęła się w jednym stylu.
 */
export function suggest(pool: Track[], taste: Taste, now: number, count: number, start = Math.floor(now / day), owned = new Set<string>()): Track[] {
  const random = dice(start)
  const songs = byUrl(pool).filter((song) => !song.tags.split(';').some((tag) => talk.includes(tag)))
  const peak = Math.max(1, ...songs.flatMap(traits).filter((key) => !key.startsWith('a:')).map((key) => Math.abs(taste.weight(key, now))))
  const kind = (song: Track, prefix: string) => traits(song).filter((key) => key.startsWith(prefix)).map((key) => taste.weight(key, now) / peak)
  const most = (all: number[]) => (all.length ? Math.max(...all) : 0)
  let rows = songs.map((song, i) => {
    const genre = most(kind(song, 'g:'))
    const mood = most(kind(song, 'm:'))
    const tags = clamp(kind(song, 't:').reduce((a, b) => a + b, 0), -1, 1)
    const who = traits(song).find((key) => key.startsWith('a:'))
    const artist = who ? Math.tanh(taste.weight(who, now) / 3) : 0
    const ago = taste.since(song.url, now)
    const tired = (ago === null ? 0 : ago < 2 * day ? 1.4 : ago < 14 * day ? 0.5 : 0.1) + (owned.has(song.url) ? 1.2 : 0)
    const score = genre + 0.35 * mood + 0.45 * tags + 0.8 * artist + 0.35 * (1 - i / songs.length) + 0.2 * random() - tired - (taste.skippedLately(song.url, now) ? 2 : 0)
    return { song, score, fresh: Math.abs(genre) < 0.08 && artist === 0 && ago === null }
  })
  const out: Track[] = []
  while (out.length < count && rows.length) {
    const near = out.slice(-6)
    const open = rows.filter(({ song }) => !song.artist.trim() || out.filter((s) => sameText(s.artist, song.artist)).length < (song.tags.includes('g:Classical') ? 6 : 2))
    if (!open.length) break
    const fresh = out.length % 5 === 4 ? open.filter((row) => row.fresh) : []
    let best = open[0]
    let top = -Infinity
    for (const row of fresh.length ? fresh : open) {
      const score = row.score - 0.9 * most(near.map((s) => alike(s, row.song)))
      if (score > top) { top = score; best = row }
    }
    out.push(best.song)
    rows = rows.filter((row) => row !== best)
  }
  return out
}

/** Zostawia utwory z genres i od lubianych artystów. Bez znanych gatunków przepuszcza wszystko. */
export function keepTo(genres: string[], pool: Track[], taste: Taste, now: number) {
  if (!genres.length) return pool
  const wanted = genres.map((genre) => `g:${genre}`)
  return pool.filter((song) => traits(song).some((key) => wanted.includes(key) || (key.startsWith('a:') && taste.weight(key, now) > 0.8)))
}
/** Zbiera kandydatów tylko z lubianych gatunków i od lubianych artystów. Ogólne hity są dopiero wtedy, gdy nic o guście nie wiadomo. */
async function gather(catalog: Catalog, taste: Taste, now: number, genres: string[]) {
  const asks: Promise<Track[]>[] = [
    ...genres.slice(0, 4).flatMap((genre) => (genre === 'Classical' ? [catalog.classical(Math.floor(now / day))] : [catalog.trending(genre), catalog.trending(genre, 'month')])),
    ...taste.top('a:', 3, now).map(async (artist) => (await catalog.audius(artist)).filter((s) => sameText(s.artist, artist))),
    // Oznaczenie Classical na Audius nic nie znaczy, więc klasyka jest tylko z wybranych źródeł.
    catalog.underground().then((all) => all.filter((s) => !s.tags.includes('g:Classical'))),
    ...(genres.length ? [] : [catalog.trending()]),
  ]
  const found = await Promise.all(asks.map(async (ask) => (await orNull(ask)) ?? []))
  return keepTo(genres, weave(found), taste, now)
}
/** Utwory, które już masz w bibliotece lub ulubionych, ustępują miejsca nowym. */
export async function forYou(catalog: Catalog, player: Player, count = 30) {
  const taste = player.taste.peek()
  const now = player.now()
  if (!taste.known) return []
  const pool = await gather(catalog, taste, now, taste.genres(now))
  const mine = new Set([...player.songs.peek().map((s) => s.url), ...player.likes.peek()])
  return suggest(pool, taste, now, count, undefined, new Set(pool.map((s) => s.url).filter((url) => mine.has(url))))
}
/** Radio z utworu: jego cechy ważą więcej niż cały dotychczasowy gust. */
export async function similar(catalog: Catalog, song: Track, taste: Taste, now: number, known: Set<string>, count = 20) {
  const focus = taste.learn(song, 8, now).learn(song, 8, now)
  // Radio trzyma się gatunku utworu, a gdy go nie zna, gatunków słuchacza.
  const own = song.tags.split(';').filter((tag) => tag.startsWith('g:')).map((tag) => tag.slice(2))
  const pool = await gather(catalog, focus, now, own.length ? own : taste.genres(now))
  return suggest(pool.filter((s) => s.url !== song.url && !known.has(s.url)), focus, now, count, now)
}
export const online = (song: Track | null) => song !== null && sourceOf(song.url) !== null
