import { Player, type Film, type Sound, type Store } from '../src/player'
import { track } from '../src/track'

export class FakeSound implements Sound {
  started: string[] = []
  dropped: string[] = []
  tube: Film | null = null
  away = false
  output = ''
  playing = false
  loading = false
  ended = false
  failed = false
  time = 0
  duration = 0
  volume() {}
  prepare() {}
  drop() {}
  dropImage(name: string) { this.dropped.push(name) }
  start(url: string) { this.started.push(url); this.playing = true; this.ended = false; this.failed = false; this.time = 0; this.duration = 200 }
  toggle() { this.playing = !this.playing }
  stop() { this.playing = false }
  seek(seconds: number) { this.time = seconds }
}
export class FakeFilm implements Film {
  started: string[] = []
  playing = false
  loading = false
  ended = false
  error = 0
  time = 0
  duration = 0
  get failed() { return this.error !== 0 }
  start(id: string) { this.started.push(id); this.playing = true; this.ended = false; this.error = 0; this.time = 0; this.duration = 0 }
  toggle() { this.playing = !this.playing }
  stop() { this.playing = false; this.ended = false }
  seek(seconds: number) { this.time = seconds }
  volume() {}
  poll() {}
}
export class MemoryStore implements Store {
  constructor(public value: string | null = null) {}
  read() { return this.value }
  write(value: string) { this.value = value }
}
export const a = track('A', 'a', { artist: 'Ola', album: 'Lato' })
export const b = track('B', 'b')
export const c = track('C', 'c')
export function ready(audio = new FakeSound(), store?: Store) {
  const player = new Player(audio, store)
  player.add([a, b, c])
  return player
}
export const now = (p: Player) => p.current.value?.name
