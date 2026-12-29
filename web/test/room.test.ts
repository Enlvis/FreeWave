import { schnorr } from '@noble/curves/secp256k1.js'
import { hexToBytes } from '@noble/hashes/utils.js'
import { beforeEach, expect, test } from 'vitest'
import { Keys, newCode, Signer, tidyCode, validCode } from '../src/cipher'
import type { Wire } from '../src/nostr'
import { Player } from '../src/player'
import { Room, safeTrack } from '../src/room'
import { track } from '../src/track'
import { FakeSound, now } from './fake'
import kotlin from './kotlin.json'

let time = 1_000_000_000
let seats: Seat[] = []
let post: [Tap, string][] = []
const cut = new Set<Tap>()
class Tap implements Wire { links = 1; listen() { return () => {} } send(_: string, text: string) { if (!cut.has(this)) post.push([this, text]) } }
class Seat {
  audio = new FakeSound()
  tap = new Tap()
  player: Player
  room: Room
  constructor(name: string, founder: boolean, skew = 0) {
    this.player = new Player(this.audio, undefined, () => time + skew)
    this.player.setNick(name)
    this.room = new Room(this.player, kotlin.code, founder, this.tap)
    this.player.guide = (order) => this.room.guide(order)
    seats.push(this)
  }
}
beforeEach(() => { seats = []; post = []; cut.clear() })
function run(seconds: number) {
  for (let i = 0; i < Math.round(seconds * 5); i++) {
    time += 200
    for (const s of seats) { if (s.audio.playing) s.audio.time += 0.2; s.player.poll(); if (!cut.has(s.tap)) s.room.tick() }
    const mail = post
    post = []
    for (const [from, text] of mail) for (const s of seats) if (s.tap !== from && !cut.has(s.tap)) s.room.hear(text)
  }
}
const song = (id: number) => track(`Utwór ${id}`, `audius:abc${id}`, { artist: `Artysta ${id}` })
const songs = [1, 2, 3, 4, 5].map(song)
const gap = (a: Seat, b: Seat) => Math.abs(a.audio.time - b.audio.time)

test('kody', () => {
  for (let i = 0; i < 200; i++) expect(validCode(newCode())).toBe(true)
  expect(tidyCode(' 4n3e e5d9xx')).toBe('4N3E-E5D9'); expect(tidyCode('4n3')).toBe('4N3'); expect(validCode('4N3E-E5D0')).toBe(false)
})
test('szyfr jest taki sam jak w aplikacji na telefon i komputer', () => {
  const keys = new Keys(kotlin.code)
  expect(keys.tag).toBe(kotlin.tag); expect(keys.open(kotlin.locked)).toBe(kotlin.text)
  const locked = keys.lock('cześć'); expect(keys.open(locked)).toBe('cześć')
  expect(new Keys('4N3E-E5D8').open(locked)).toBeNull(); expect(keys.open((locked[0] === 'A' ? 'B' : 'A') + locked.slice(1))).toBeNull(); expect(keys.open('bzdury')).toBeNull()
})
test('zdarzenie ma poprawny podpis', () => {
  const event = new Signer().event(21717, 'pokoj', 'YWJj', 1700000000)
  expect(schnorr.verify(hexToBytes(event.sig), hexToBytes(event.id), hexToBytes(event.pubkey))).toBe(true)
})
test('gość słyszy tę samą sekundę mimo innego zegara', () => {
  const host = new Seat('Ola', true); const guest = new Seat('Jan', false, 40_000)
  host.player.play(songs); run(30)
  expect(now(guest.player)).toBe('Utwór 1'); expect(guest.audio.playing).toBe(true); expect(gap(host, guest)).toBeLessThan(1)
  expect(host.room.people.value.map((p) => p.name)).toEqual(['Ola', 'Jan'])
  host.player.seek(120); run(5); expect(gap(host, guest)).toBeLessThan(1)
  host.player.toggle(); run(3); expect(guest.audio.playing).toBe(false)
  host.player.toggle(); host.player.next(); run(6); expect(now(guest.player)).toBe('Utwór 2'); expect(guest.audio.playing).toBe(true)
})
test.each([1.5, 3, 100])('dołączenie w środku utworu, sekunda %d', (at) => {
  const host = new Seat('Ola', true); host.player.play(songs); run(1); host.audio.time = at
  const guest = new Seat('Jan', false, -7000); run(12); expect(gap(host, guest)).toBeLessThan(0.7)
})
test('przyciski gościa trafiają do prowadzącego', () => {
  const host = new Seat('Ola', true); const guest = new Seat('Jan', false)
  host.player.play(songs); run(6)
  guest.player.next(); run(3); expect(now(host.player)).toBe('Utwór 2'); expect(now(guest.player)).toBe('Utwór 2')
  guest.player.enqueue(song(9)); run(3); expect(guest.player.queue.value.at(-1)!.name).toBe('Utwór 9')
  guest.player.play([track('Plik', 'file:1')]); run(2); expect(now(host.player)).toBe('Utwór 2'); expect(guest.room.note.value).not.toBe('')
  host.room.share(false); run(3); guest.player.next(); run(3); expect(now(host.player)).toBe('Utwór 2')
  guest.player.enqueue(song(8)); run(3); expect(host.player.queue.value.at(-1)!.name).toBe('Utwór 8')
  guest.room.react(1); run(0.6); expect(host.room.sparks.value.map((s) => s.kind)).toEqual([1])
})
test('pokój przeżywa prowadzącego', () => {
  const host = new Seat('Ola', true); host.player.play(songs); run(1)
  const first = new Seat('Jan', false); run(2); const second = new Seat('Ewa', false); run(8)
  cut.add(host.tap); run(40)
  expect(first.room.leading.value).toBe(true); expect(second.room.leading.value).toBe(false)
  first.player.next(); run(4); expect(now(first.player)).toBe(now(second.player))
  cut.delete(host.tap); run(12); expect(seats.filter((s) => s.room.leading.value)).toHaveLength(1); expect(new Set(seats.map((s) => now(s.player))).size).toBe(1)
})
test('plik z urządzenia zostaje u prowadzącego', () => {
  const host = new Seat('Ola', true); const guest = new Seat('Jan', false)
  host.player.play([track('Tajny plik', 'file:1'), songs[0]]); run(6)
  expect(guest.room.foreign.value).toBe('Tajny plik'); expect(guest.audio.started).toEqual([])
  host.player.next(); run(5); expect(guest.room.foreign.value).toBe(''); expect(guest.audio.playing).toBe(true)
})
test('obce adresy są sprawdzane, a stare wiadomości pomijane', () => {
  const row = (url: string) => [url, 'a', 'b', 'c', 'javascript:x', 'https://x.example', '']
  expect(safeTrack(row('audius:x5dg3'))!.art).toBe(''); expect(safeTrack(row('ia:musopen-chopin/Ballade%20no.%201.mp3'))).not.toBeNull()
  for (const bad of ["yt:');alert(1);//", 'file:1', 'ia:a/../../b', 'audius:x?y=1', 'jamendo:abc', 'ia:a/b?c']) expect(safeTrack(row(bad))).toBeNull()
  const host = new Seat('Ola', true); const guest = new Seat('Jan', false); host.player.play(songs); run(3)
  guest.player.next(); const order = post.at(-1)![1]; host.room.hear(order); host.room.hear(order); expect(now(host.player)).toBe('Utwór 2')
})
