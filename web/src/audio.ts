import { signal } from '@preact/signals'
import { drop, take } from './disk'
import type { Film, Sound } from './player'

/** Pliki dodane z urządzenia mają adres "file:" i leżą w pamięci przeglądarki. */
export const local = 'file:'
/** Króciutka cisza. Safari pozwala grać dalej bez dotknięcia dopiero, gdy pierwsze dźwięki ruszyły razem z nim. */
const silence = 'data:audio/wav;base64,UklGRiYAAABXQVZFZm10IBAAAAABAAEAQB8AAIA+AAACABAAZGF0YQIAAAAAAA=='

type Remote = { state: string; prompt(): Promise<void>; watchAvailability(change: (free: boolean) => void): Promise<number>; addEventListener(name: string, run: () => void): void }
type Speaker = HTMLAudioElement & { remote?: Remote; webkitShowPlaybackTargetPicker?: () => void; webkitCurrentPlaybackTargetIsWireless?: boolean }

/** Odtwarzacz na zwykłym elemencie audio, bo tylko on gra dalej przy zablokowanym ekranie. */
export class WebSound implements Sound {
  private readonly el = document.createElement('audio') as Speaker
  /** Numer ostatniego polecenia. Spóźniony plik ze starszego niczego już nie włączy. */
  private turn = 0
  private loaded = false
  private finding = false
  private broken = false
  private unlocked = false
  /** Adresy plików trzymanych w pamięci: grany i następny. */
  private readonly links = new Map<string, string>()
  /** Wywoływane przy każdej zmianie stanu, także gdy zegary w tle zwalniają. */
  changed = () => {}
  /** Czy w pobliżu jest telewizor lub głośnik, na którym da się grać. */
  readonly nearby = signal(false)
  /** iPhone zmienia głośność tylko przyciskami z boku. */
  readonly adjustable: boolean

  constructor(readonly tube: Film | null) {
    const el = this.el
    el.preload = 'auto'
    el.setAttribute('x-webkit-airplay', 'allow')
    el.volume = 0.5
    this.adjustable = el.volume === 0.5
    el.volume = 1
    for (const name of ['play', 'playing', 'pause', 'waiting', 'ended', 'error', 'loadedmetadata', 'durationchange', 'seeked']) el.addEventListener(name, () => this.changed())
    el.addEventListener('timeupdate', () => { if (document.hidden) this.changed() })
    if (el.webkitShowPlaybackTargetPicker) el.addEventListener('webkitplaybacktargetavailabilitychanged', (event) => { this.nearby.value = (event as Event & { availability: string }).availability === 'available' })
    else if (el.remote) {
      el.remote.watchAvailability((free) => { this.nearby.value = free }).catch(() => {})
      for (const name of ['connect', 'disconnect']) el.remote.addEventListener(name, () => this.changed())
    }
  }
  get away() { return document.hidden }
  get playing() { return this.finding || (this.loaded && !this.el.paused && !this.el.ended && !this.failed) }
  get loading() { return !this.failed && (this.finding || (this.loaded && !this.el.paused && this.el.readyState < 3)) }
  get ended() { return this.loaded && this.el.ended }
  get failed() { return this.broken || (this.loaded && this.el.error !== null) }
  get time() { return this.loaded ? this.el.currentTime : 0 }
  get duration() { return this.loaded ? this.el.duration : 0 }
  get output() { return this.el.webkitCurrentPlaybackTargetIsWireless || this.el.remote?.state === 'connected' ? 'TV' : '' }
  /** Systemowe okno wyboru telewizora: AirPlay w Safari, Chromecast w Chrome. */
  route() { if (this.el.webkitShowPlaybackTargetPicker) this.el.webkitShowPlaybackTargetPicker(); else this.el.remote?.prompt().catch(() => {}) }

  start(url: string) {
    const mine = ++this.turn
    this.broken = false
    const ready = url.startsWith(local) ? this.links.get(url) : url
    if (ready) return this.open(ready)
    this.loaded = false
    this.finding = true
    if (this.unlocked) this.el.pause()
    else { this.unlocked = true; this.el.src = silence; this.el.play().catch(() => {}) }
    void this.link(url).then((found) => {
      if (mine !== this.turn) return
      this.finding = false
      if (found) this.open(found)
      else { this.broken = true; this.changed() }
    })
  }
  private open(address: string) {
    this.finding = false
    this.loaded = true
    this.unlocked = true
    this.el.src = address
    this.run()
  }
  /** Odmowa odtwarzania bez dotknięcia to zwykła pauza, a nie błąd. Błąd pliku zgłasza sam element. */
  private run() { this.el.play().catch(() => this.changed()) }
  private async link(url: string) {
    const old = this.links.get(url)
    if (old) return old
    const file = await take<Blob>('songs', url).catch(() => undefined)
    if (!file) return null
    const made = this.links.get(url) ?? URL.createObjectURL(file)
    this.links.set(url, made)
    return made
  }
  prepare(url: string | null) {
    if (url?.startsWith(local)) void this.link(url)
    for (const [key, link] of this.links) if (this.links.size > 3 && key !== url && link !== this.el.src) { URL.revokeObjectURL(link); this.links.delete(key) }
  }
  toggle() { if (this.el.paused) this.run(); else this.el.pause() }
  stop() {
    this.turn++
    this.finding = this.loaded = this.broken = false
    this.el.pause()
    this.el.removeAttribute('src')
    this.el.load()
  }
  seek(seconds: number) { if (this.loaded) this.el.currentTime = seconds }
  volume(level: number) { this.el.volume = level }
  drop(url: string) { if (url.startsWith(local)) { void drop('songs', url).catch(() => {}); void drop('covers', url).catch(() => {}) } }
  dropImage(name: string) { void drop('pictures', name).catch(() => {}) }
}
