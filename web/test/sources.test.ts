import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { Catalog, coversFirst, parseArchive, parseArchiveAlbum, parseAudius, parseAudiusAlbums, parseJamendo, parseJamendoAlbum, soundCloudPlayer, streamUrl, tubeNames, validHost, youtubeId, type Web } from '../src/sources'
import { forYou, keepTo, suggest, Taste } from '../src/taste'
import { track, type Track } from '../src/track'
import { Player } from '../src/player'
import { FakeSound } from './fake'

// Te same odpowiedzi serwisów, na których sprawdza się aplikacja.
const kotlin = readFileSync(new URL('../../src/commonTest/kotlin/SourcesTest.kt', import.meta.url), 'utf8')
const sample = (name: string) => kotlin.match(new RegExp(`const val ${name}="""([\\s\\S]*?)"""`))![1]

test('Audius pomija utwory za bramką', () => {
  const found = parseAudius(sample('AudiusSample'))
  expect(found).toHaveLength(6)
  expect(found[0]).toEqual(track('The Night Air Was Cool', 'audius:x5dg3', { artist: 'ATTLAS', art: 'https://img/480x480.jpg', link: 'https://audius.co/attlas/the-night-air' }))
  expect(found[1].album).toBe('Roads')
  expect(parseAudiusAlbums(sample('AudiusAlbumsSample')).map((d) => d.id)).toEqual(['kpgMNk3', 'aAQ4g', 'J5lvd'])
})
test('Jamendo', () => {
  const [disc, songs] = parseJamendoAlbum(sample('JamendoAlbumSample'))!
  expect(disc.title).toBe('Rock & Night'); expect(songs.map((s) => s.url)).toEqual(['jamendo:11', 'jamendo:22'])
  expect(() => parseJamendo('{"headers":{"status":"failed"},"results":[]}')).toThrow(); expect(streamUrl('jamendo:1', '')).toBeNull()
})
test('Internet Archive bierze jeden plik na utwór', () => {
  expect(parseArchive(sample('ArchiveSearchSample')).map((d) => [d.id, d.artist])).toEqual([['rainbow', 'Monday Night Fever'], ['live1', 'Ola, Jan']])
  const [disc, songs] = parseArchiveAlbum('rainbow', sample('ArchiveAlbumSample'))
  expect(disc.title).toBe('Rainbow Reef EP'); expect(songs.slice(0, 2).map((s) => s.name)).toEqual(['Sunday Lovers', 'Samba'])
  expect(songs.map((s) => s.url)).toEqual(['ia:rainbow/01-Sunday%20Lovers.mp3', 'ia:rainbow/02%20Samba.mp3', 'ia:rainbow/03_vbr.mp3'])
})
test('linki', () => {
  expect(soundCloudPlayer('https://m.soundcloud.com/ola/utwor?si=1')).toBe('https://w.soundcloud.com/player/?url=https%3A%2F%2Fsoundcloud.com%2Fola%2Futwor&color=%23fd037a&auto_play=true&visual=true')
  for (const bad of ['ola utwor', 'https://soundcloud.com/', 'https://soundcloud.com.zly.pl/a', 'https://zly.pl/soundcloud.com/a']) expect(soundCloudPlayer(bad)).toBeNull()
  for (const good of ['https://youtu.be/abcdEFG-123?t=1', 'music.youtube.com/watch?v=abcdEFG-123&list=x', 'https://www.youtube.com/shorts/abcdEFG-123']) expect(youtubeId(good)).toBe('abcdEFG-123')
  for (const bad of ['https://youtube.com.zly.pl/watch?v=abcdEFG-123', 'javascript:abcdEFG-123', 'https://youtu.be/a/b']) expect(youtubeId(bad)).toBeNull()
  expect(['https://x.pl/', 'https://x.pl:3000', 'http://x.pl', 'https://x.pl/api'].map(validHost)).toEqual([true, true, false, false])
})
test('nazwy filmów', () => {
  expect(tubeNames('Ola - Noc (Official Video)', 'Wytwórnia')).toEqual(['Noc', 'Ola'])
  expect(tubeNames('Noc', 'Ola - Topic')).toEqual(['Noc', 'Ola']); expect(tubeNames('Noc [Lyrics]', 'OlaVEVO')).toEqual(['Noc', 'Ola'])
  expect(coversFirst([{ id: 'a', title: 'A', channel: 'OlaVEVO' }, { id: 'c', title: 'C', channel: 'Ola - Topic' }]).map((v) => v.id)).toEqual(['c', 'a'])
})

const day = 24 * 60 * 60 * 1000
const song = (id: number, genre: string, artist = `Artysta ${id}`) => track(`Utwór ${id}`, `audius:${id}`, { artist, tags: `g:${genre}` })
const range = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, i) => from + i)
const rock = range(1, 15).map((i) => song(i, 'Rock'))
const techno = range(16, 30).map((i) => song(i, 'Techno'))
const count = (all: Track[], tag: string) => all.filter((s) => s.tags.includes(tag)).length

test('polecane trzymają się gustu, ale nie zamykają się w jednym gatunku', () => {
  const likes = range(100, 104).reduce((sum, i) => sum.learn(song(i, 'Techno'), 1, 0, true), new Taste())
  const out = suggest([...rock, ...techno], likes, 0, 10)
  expect(count(out, 'Techno')).toBeGreaterThanOrEqual(7); expect(count(out, 'Rock')).toBeGreaterThan(0)
  const skips = range(100, 104).reduce((sum, i) => sum.learn(song(i, 'Rock'), -0.8, 0, true), new Taste())
  expect(count(suggest([...rock, ...techno], skips, 0, 10), 'Rock')).toBeLessThanOrEqual(2)
  const same = range(1, 20).map((i) => song(i, 'Rock', 'Vela'))
  expect(suggest([...same, ...techno], new Taste().learn(same[0], 3, 0), 0, 12).filter((s) => s.artist === 'Vela')).toHaveLength(2)
})
test('niedawno słuchane i posiadane czekają', () => {
  const taste = new Taste().learn(rock[0], 1, 0, true)
  expect(suggest(rock, taste, day, 10)).not.toContain(rock[0]); expect(suggest(rock, taste, 60 * day, 15)).toContain(rock[0])
  const owned = new Set(rock.slice(0, 5).map((s) => s.url))
  expect(suggest(rock, new Taste().learn(rock[0], 2.5, 0), 0, 8, 0, owned).some((s) => owned.has(s.url))).toBe(false)
})
test('wybrane gatunki działają od razu', () => {
  const taste = new Taste().choose(new Set(['Techno']), ['Rock', 'Techno'], 0)
  expect(taste.known).toBe(true); expect(new Taste().choose(new Set(), ['Rock'], 0).known).toBe(false)
  expect(taste.choose(new Set(['Rock']), ['Rock', 'Techno'], 0).likes('Techno', 0)).toBe(false)
  expect(count(keepTo(taste.genres(0), [...rock, ...techno], taste, 0), 'Rock')).toBe(0)
  expect(taste.weight('g:Techno', 30 * day)).toBeCloseTo(2, 3)
})
test('klasyka to klasyka', async () => {
  const row = (id: string, title: string, genre: string) => ({ id, title, genre, user: { name: `Autor ${id}` }, is_streamable: true })
  const web: Web = async (url) => {
    if (url.includes('metadata/musopen-chopin')) return JSON.stringify({ metadata: { title: 'Chopin' }, files: range(1, 12).map((i) => ({ name: `Nocturne ${i}.mp3`, format: 'VBR MP3', title: `Nocturne ${i}` })) })
    if (url.includes('metadata')) throw new Error('brak')
    if (url.includes('query=Bach')) return JSON.stringify({ data: [row('b1', 'Bach - Air', 'Classical'), row('b2', 'Bach Remix', 'Classical'), row('b4', 'Bach w klubie', 'House')] })
    if (url.includes('search')) return '{"data":[]}'
    return JSON.stringify({ data: range(1, 20).map((i) => row(`d${i}`, `Disco polo ${i}`, i % 2 ? 'Classical' : 'Pop')) })
  }
  const out: Track[] = []
  for (const at of range(0, 9)) {
    const player = new Player(new FakeSound(), undefined, () => at * day)
    player.prefer(new Set(['Classical']), ['Classical', 'Pop'])
    out.push(...(await forYou(new Catalog(web), player)))
  }
  expect(out.some((s) => s.artist === 'Fryderyk Chopin')).toBe(true); expect(out.some((s) => s.name === 'Bach - Air')).toBe(true)
  expect(out.filter((s) => /Remix|klubie|Disco/.test(s.name))).toEqual([])
})
