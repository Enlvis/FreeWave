import { expect, test } from 'vitest'
import { songCount } from '../src/lang'
import { pickLyrics, sung, verses } from '../src/lyrics'
import { Player } from '../src/player'
import { dice } from '../src/sources'
import { hashCode, track, trackOf } from '../src/track'
import { a, b, c, FakeFilm, FakeSound, MemoryStore, now, ready } from './fake'

const finish = (p: Player, audio: FakeSound) => { audio.ended = true; audio.playing = false; p.poll() }
const names = (p: Player) => p.queue.value.map((s) => s.name).join('')

test('następny idzie w kolejności z ekranu', () => {
  const p = ready()
  p.play(p.newest.value, c)
  p.next(); expect(now(p)).toBe('B')
  p.next(); expect(now(p)).toBe('A')
  p.next(); expect(now(p)).toBe('A')
})
test('kolejka idzie dalej i staje na końcu', () => {
  const audio = new FakeSound(); const p = ready(audio)
  p.play(p.newest.value, b)
  finish(p, audio); expect(now(p)).toBe('A')
  finish(p, audio); p.poll(); expect(audio.started).toEqual(['b', 'a'])
})
test('powtarzanie', () => {
  const audio = new FakeSound(); const p = ready(audio)
  p.play(p.newest.value, a)
  p.cycle(); finish(p, audio); expect(now(p)).toBe('C')
  p.cycle(); finish(p, audio); expect(now(p)).toBe('C')
})
test('losowanie zostawia bieżący utwór i umie wrócić do kolejności', () => {
  const p = ready()
  p.play(p.newest.value, b)
  p.shuffle(dice(4)); expect(now(p)).toBe('B'); expect(new Set(p.queue.value).size).toBe(3)
  p.shuffle(); expect(names(p)).toBe('CBA'); expect(now(p)).toBe('B')
})
test('poprzedni zaczyna dłużej grany utwór od nowa', () => {
  const audio = new FakeSound(); const p = ready(audio)
  p.play(p.newest.value, b)
  audio.time = 30; p.poll(); p.previous(); expect(now(p)).toBe('B'); expect(audio.time).toBe(0)
  p.previous(); expect(now(p)).toBe('C')
})
test('zmiany w kolejce', () => {
  const p = ready()
  p.play(p.newest.value, b)
  p.playNext(c); expect(names(p)).toBe('CBCA')
  p.dequeue(0); expect(now(p)).toBe('B')
  p.remove(c); expect(names(p)).toBe('BA'); expect(now(p)).toBe('B')
  p.remove(b); expect(now(p)).toBe('A')
  p.remove(a); expect(now(p)).toBeUndefined()
})
test('biblioteka wraca po ponownym otwarciu', () => {
  const store = new MemoryStore(); const p = ready(new FakeSound(), store)
  p.like(a); p.create('Trasa'); p.put('Trasa', a); p.write(b, '[00:01.00] Tak'); p.setHost('https://x.pl'); p.play(p.newest.value, b)
  const audio = new FakeSound(); const again = new Player(audio, store)
  expect(again.songs.value).toEqual(p.songs.value); expect(again.likes.value.has('a')).toBe(true); expect(again.playlists.value).toEqual(p.playlists.value)
  expect(again.lyrics.value.b).toBe('[00:01.00] Tak'); expect(again.host.value).toBe('https://x.pl')
  expect(now(again)).toBe('B'); expect(audio.started).toEqual([])
  again.toggle(); expect(audio.started).toEqual(['b'])
})
test('zapis z aplikacji nie traci pól, których strona nie zna', () => {
  const store = new MemoryStore('{"songs":[["a","A","Ola","Lato"]],"sharing":false,"nowe":1}')
  const p = new Player(new FakeSound(), store)
  expect(p.songs.value).toEqual([a])
  p.setNick('Ola'); expect(JSON.parse(store.value!)).toMatchObject({ sharing: false, nowe: 1, nick: 'Ola' })
})
test('uszkodzony zapis zaczyna od pustej biblioteki', () => { for (const bad of ['{oops', 'null', '[]', '{"songs":5,"playlists":[null,{"name":3}],"taste":{"marks":1}}']) expect(new Player(new FakeSound(), new MemoryStore(bad)).songs.value).toEqual([]) })
test('okładki playlist', () => {
  const audio = new FakeSound(); const p = ready(audio)
  p.create('X'); expect(p.playlists.value[0].cover).toBe('set:0')
  p.dress('X', 'own:moja'); p.dress('X', 'set:4'); expect(audio.dropped).toEqual(['moja'])
})
test('utwór z sieci gra i zostaje po ponownym otwarciu', () => {
  const store = new MemoryStore(); const audio = new FakeSound(); const p = ready(audio, store)
  const web = track('Sieć', 'audius:x5dg3', { artist: 'ATTLAS', art: 'https://a/b.jpg' })
  p.play([web]); expect(audio.started.at(-1)).toBe('https://api.audius.co/v1/tracks/x5dg3/stream?app_name=FreeWave')
  expect(p.owns(web)).toBe(false); expect(new Player(new FakeSound(), store).current.value).toEqual(web)
  p.like(web); expect(p.owns(web)).toBe(true)
})
test('Jamendo potrzebuje klucza', () => {
  const audio = new FakeSound(); const p = ready(audio)
  p.play([track('J', 'jamendo:12')]); p.poll(); expect(audio.started).toEqual([]); expect(p.problem.value).toContain('Jamendo')
  p.setKey('abc12345'); p.toggle(); p.poll(); expect(audio.started[0]).toContain('id=12'); expect(p.problem.value).toBe('')
})
test('kolejka przechodzi między filmem a plikiem', () => {
  const audio = new FakeSound(); const film = audio.tube = new FakeFilm(); const p = new Player(audio)
  p.play([track('Film', 'yt:abcdEFG-123'), track('Plik', 'plik')])
  expect(p.video.value).toBe(true); expect(audio.started).toEqual([]); expect(film.started).toEqual(['abcdEFG-123'])
  film.time = 12.5; film.duration = 200; p.poll(); expect(p.time.value).toBe(12.5)
  film.ended = true; film.playing = false; p.poll()
  expect(p.video.value).toBe(false); expect(audio.started).toEqual(['plik'])
  p.previous(); film.error = 150; p.poll(); expect(p.problem.value).toBe('YouTube nie pozwala zagrać tego filmu w aplikacji')
})
test('w tle filmy są pomijane', () => {
  const audio = new FakeSound(); audio.tube = new FakeFilm(); const p = new Player(audio)
  p.play([track('Plik', 'plik'), track('Film', 'yt:abcdEFG-123'), track('Drugi', 'drugi')])
  audio.away = true; audio.ended = true; p.poll(); expect(now(p)).toBe('Drugi')
  p.previous(); expect(now(p)).toBe('Plik')
})
test('gust uczy się z odsłuchów', () => {
  const store = new MemoryStore(); const audio = new FakeSound(); const p = new Player(audio, store, () => 0)
  p.play([1, 2, 3].map((i) => track(`Utwór ${i}`, `audius:${i}`, { tags: 'g:Rock' })))
  audio.time = 195; p.poll(); p.next(); expect(p.taste.value.weight('g:Rock', 0)).toBeGreaterThan(0.9)
  audio.time = 10; p.poll(); p.next(); expect(p.taste.value.weight('g:Rock', 0)).toBeLessThan(0.5)
  expect(new Player(audio, store, () => 0).taste.value.weight('g:Rock', 0)).toBeCloseTo(p.taste.value.weight('g:Rock', 0), 6)
})
test('nazwy plików i liczebniki', () => {
  expect(trackOf('Ola - Tytuł.mp3', 'u')).toEqual(track('Tytuł', 'u', { artist: 'Ola' }))
  expect(trackOf('Mr. Kos', 'u').name).toBe('Mr. Kos')
  expect(trackOf('plik.flac', 'u', 'T', 'X', 'Y')).toEqual(track('T', 'u', { artist: 'X', album: 'Y' }))
  expect([1, 3, 12, 22].map(songCount)).toEqual(['1 utwór', '3 utwory', '12 utworów', '22 utwory'])
  expect(hashCode('Sól')).toBe(83 * 961 + 243 * 31 + 108)
})
test('tekst pasuje do nagrania', () => {
  const body = '[{"duration":300,"syncedLyrics":"[00:01.00] zla wersja"},{"duration":201.0,"plainLyrics":"zwykly","syncedLyrics":null},{"duration":203,"syncedLyrics":"[00:01.00] dobra"}]'
  expect([200, 197.5, 100].map((length) => pickLyrics(body, length))).toEqual(['[00:01.00] dobra', 'zwykly', ''])
})
test('karaoke', () => {
  const words = sung('Ala ma bardzo długiego kota', 10, 14)
  expect(words.map((w) => w.text)).toEqual(['Ala', 'ma', 'bardzo', 'długiego', 'kota']); expect(words[0].from).toBe(10); expect(words[4].to).toBeLessThanOrEqual(14)
  expect(sung('Hej ty', 0, 30).at(-1)!.to).toBeLessThan(3)
  const line = verses('[00:10.00] <00:10.00> Raz <00:11.50> dwa')[0]
  expect(line.words).toBe('Raz dwa'); expect(sung(line.raw, 10, null)[0]).toEqual({ text: 'Raz', from: 10, to: 11.5, gap: true })
  expect(sung('夜に駆ける君の声', 0, null)).toHaveLength(8)
})
