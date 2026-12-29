import { batch, signal } from '@preact/signals'
import { chance, hex, Keys } from './cipher'
import { t } from './lang'
import type { Wire } from './nostr'
import type { Order, Player } from './player'
import { Archive, Audius, Jamendo, sourceOf, YouTube, type Source } from './sources'
import { online } from './taste'
import { pack, type Track } from './track'

export interface Person { id: string; name: string; since: number; seen: number; leads: boolean }
export interface Spark { key: number; kind: number; name: string }

const addresses = new Map<Source, RegExp>([[Audius, /^[a-zA-Z0-9]{1,20}$/], [Jamendo, /^[0-9]{1,12}$/], [YouTube, /^[a-zA-Z0-9_-]{11}$/], [Archive, /^[a-zA-Z0-9._-]{1,120}\/[^\\?#<>"]{1,300}$/]])
/** Utwór od innej osoby. Adres trafia do odtwarzacza, więc przechodzi tylko w znanej postaci. */
export function safeTrack(row: unknown): Track | null {
  if (!Array.isArray(row) || row.length < 7) return null
  const s = row.map((v) => (typeof v === 'object' || v === undefined ? '' : String(v).slice(0, 500)))
  const source = sourceOf(s[0])
  if (!source) return null
  const id = s[0].slice(source.prefix.length)
  if (!addresses.get(source)!.test(id) || id.includes('..')) return null
  const link = (at: number) => (s[at].startsWith('https://') ? s[at] : '')
  return { name: s[1].trim() ? s[1] : '?', url: s[0], artist: s[2], album: s[3], art: link(4), link: link(5), tags: s[6] }
}
const same = (a: Track[], b: Track[]) => a.length === b.length && a.every((s, i) => s.url === b[i].url)
const elder = (a: Person, b: Person) => a.since - b.since || (a.id < b.id ? -1 : 1)
const clamp = (v: number, low: number, high: number) => Math.min(high, Math.max(low, v))

/**
 * Pokój, w którym wszyscy słyszą to samo. Muzyka nim nie płynie: prowadzący mówi, co gra i w której sekundzie,
 * a każdy pobiera utwór sam. Gdy prowadzący wyjdzie, przejmuje go osoba, która jest w pokoju najdłużej.
 */
export class Room {
  private readonly keys: Keys
  private readonly me = hex(chance(6))
  private get now() { return this.player.now() }
  private readonly since: number
  readonly leading
  /** Czy goście mogą zatrzymywać i zmieniać utwory. Dodawać do kolejki może każdy. */
  readonly shared = signal(true)
  readonly people
  readonly links = signal(0)
  /** Czy ktoś już prowadzi. Gość bez prowadzącego jeszcze szuka pokoju. */
  readonly found
  readonly sparks = signal<Spark[]>([])
  /** Krótki komunikat, na przykład że ktoś dołączył. */
  readonly note = signal('')
  private noteAt = 0
  /** Utwór prowadzącego, którego nie da się pobrać, bo jest plikiem na jego urządzeniu. */
  readonly foreign = signal('')

  private count: number
  private readonly last = new Map<string, number>()

  constructor(private readonly player: Player, readonly code: string, founder: boolean, private readonly wire: Wire) {
    this.keys = new Keys(code)
    this.since = this.now
    this.count = this.now
    this.leading = signal(founder)
    this.found = signal(founder)
    this.people = signal<Person[]>([{ id: this.me, name: player.nick.peek(), since: this.since, seen: this.since, leads: founder }])
  }

  private say(kind: string, more: Record<string, unknown> = {}) { this.wire.send(this.keys.tag, this.keys.lock(JSON.stringify({ k: kind, m: this.me, n: ++this.count, d: this.now, ...more }))) }
  private tell(text: string) { this.note.value = text; this.noteAt = this.now }

  /** Łączy z pokojem. Oddaje funkcję, która rozłącza. */
  live() {
    const hang = this.wire.listen(this.keys.tag, (text) => this.hear(text))
    this.player.guide = (order) => this.guide(order)
    const step = () => { this.tick(); this.player.leads.value = this.leading.peek() || !this.found.peek() }
    step()
    const timer = setInterval(step, 200)
    return () => { clearInterval(timer); hang(); this.player.guide = null; this.player.leads.value = true }
  }
  /** Żegna się, zanim połączenie zniknie, żeby inni nie czekali. */
  async leave() { this.player.guide = null; this.say('bye'); await new Promise((done) => setTimeout(done, 500)) }
  share(value: boolean) { if (this.leading.peek()) { this.shared.value = value; this.sentAt = 0 } }
  react(kind: number) { this.say('wow', { w: kind }); this.spark(kind, this.player.nick.peek()) }
  private spark(kind: number, name: string) { if (kind >= 0 && kind <= 4) this.sparks.value = [...this.sparks.peek(), { key: Math.floor(Math.random() * 2 ** 48), kind, name }].slice(-14) }
  fade(spark: Spark) { this.sparks.value = this.sparks.peek().filter((s) => s !== spark) }

  // Prowadzący
  private sentAt = 0
  private sentWhat = ''
  private sentPlace = 0
  private sentPlaying = false
  private revision = 0
  private sentList: Track[] = []
  private get ahead16() { return this.player.queue.peek().slice(Math.max(0, this.player.index.peek())).slice(0, 16).filter(online) }
  private lead(full = false) {
    const p = this.player
    const song = p.current.peek()
    const list = this.ahead16
    const changed = !same(list, this.sentList)
    if (changed) { this.revision++; this.sentList = list }
    this.sentAt = this.now
    this.sentWhat = song?.url ?? ''
    this.sentPlace = p.time.peek()
    this.sentPlaying = p.playing.peek()
    this.say('state', {
      s: this.since, p: p.time.peek(), on: p.playing.peek() || p.loading.peek(), wait: p.loading.peek(), all: this.shared.peek(), r: this.revision,
      u: song && online(song) ? song.url : '',
      ...(song && !online(song) ? { x: song.name.slice(0, 120) } : {}),
      ...(changed || full ? { q: list.map(pack) } : {}),
    })
  }

  // Gość
  private state: { at: number; place: number; on: boolean; waiting: boolean; url: string; revision: number } | null = null
  private stateSeen = 0
  private leader = ''
  private list: Track[] = []
  private listRevision = -1
  private askedAt = 0
  /** O ile zegar prowadzącego wyprzedza nasz. Liczy się pomiar z najkrótszą drogą tam i z powrotem. */
  private ahead: number | null = null
  private bestTrip = Infinity
  private pingAt = 0
  private pings = 0
  private joinedAt = 0
  private fixAt = 0
  private oddAt = 0
  /** Poprawka na czas buforowania po przewinięciu. Uczy się tylko z błędu, który został po własnej korekcie. */
  private boost = 0
  private corrected = false
  private target() {
    const s = this.state
    if (!s) return null
    return s.on && !s.waiting ? s.place + Math.max(0, this.now + (this.ahead ?? 0) - s.at) / 1000 : s.place
  }

  private follow() {
    const s = this.state
    const p = this.player
    const now = this.now
    if (!s) return
    if (s.revision !== this.listRevision) { if (now - this.askedAt > 2000) { this.askedAt = now; this.say('want') } return }
    if (!s.url || this.list[0]?.url !== s.url) { if (p.playing.peek()) p.direct(() => p.toggle()); return }
    const here = p.current.peek()?.url
    if (here !== s.url || !p.loaded.peek()) {
      // Na końcu utworu gość bywa o chwilę szybszy, więc nie cofa się od razu.
      if (!this.oddAt) this.oddAt = now
      const early = here !== undefined && here === this.list[1]?.url && p.time.peek() < 8
      if (now - this.oddAt < (early ? 3500 : 0)) return
      this.oddAt = 0; this.boost = 0; this.corrected = false; this.fixAt = now + 1500
      p.direct(() => p.obey(this.list))
      return
    }
    this.oddAt = 0
    if (!same(p.queue.peek().slice(p.index.peek()), this.list)) p.direct(() => p.obey(this.list))
    if (p.failed.peek() || p.loading.peek() || p.total.peek() <= 0) return
    const place = this.target()
    if (place === null) return
    if (s.on !== p.playing.peek() && now > this.fixAt) { this.fixAt = now + 1200; p.direct(() => p.toggle()); return }
    const late = place - p.time.peek()
    if (now > this.fixAt && Math.abs(late) > (s.on && now - this.joinedAt > 20000 ? 0.7 : 0.35) && place < p.total.peek() - 1) {
      if (this.corrected && s.on && Math.abs(late) < 4) this.boost = clamp(this.boost + late * 0.8, 0, 3)
      this.corrected = true
      this.fixAt = now + 3500
      p.direct(() => p.seek(Math.max(0, place + (s.on ? this.boost : 0))))
    } else if (now > this.fixAt + 4000) this.corrected = false
  }

  /** Przechwytuje przyciski gościa. Oddaje prawdę, gdy polecenie pojechało do prowadzącego. */
  guide(order: Order): boolean {
    if (this.leading.peek() || !this.found.peek()) return false
    const adds = order.name === 'add' || order.name === 'after'
    if (!adds && !this.shared.peek()) { this.tell(t('Teraz steruje tylko prowadzący')); return true }
    const songs = order.songs.filter(online).slice(0, 20)
    if (order.songs.length && !songs.length) { this.tell(t('Plików z urządzenia inni nie usłyszą. Wybierz muzykę z sieci.')); return true }
    this.say('do', { o: order.name, v: order.value, q: songs.map(pack) })
    if (adds) this.tell(t('Dodano do wspólnej kolejki'))
    return true
  }
  private apply({ name, songs, value }: Order, who: string) {
    const p = this.player
    const step = Math.trunc(value)
    switch (name) {
      case 'toggle': p.toggle(); break
      case 'next': p.next(); break
      case 'previous': p.previous(); break
      case 'seek': p.seek(clamp(value, 0, 36000)); break
      case 'jump': p.jump(p.index.peek() + clamp(step, 0, 40)); break
      case 'drop': p.dequeue(p.index.peek() + clamp(step, 1, 40)); break
      case 'play': if (songs.length) p.play(songs, null, { from: who }); break
      case 'add': for (const song of songs) p.enqueue(song); break
      case 'after': if (songs[0]) p.playNext(songs[0]); break
    }
    this.sentAt = 0
  }

  private hereAt = 0
  tick() {
    const p = this.player
    const now = this.now
    const nick = p.nick.peek()
    this.links.value = this.wire.links
    if (this.note.peek() && now - this.noteAt > 3500) this.note.value = ''
    if (now - this.hereAt > 7000 || !this.hereAt) { this.hereAt = now; this.say('here', { a: nick, s: this.since, l: this.leading.peek() }) }
    const people = this.people.peek()
    const alive = people.filter((who) => who.id === this.me || now - who.seen < 24000).map((who) => (who.id === this.me && (who.leads !== this.leading.peek() || who.name !== nick) ? { ...who, name: nick, leads: this.leading.peek() } : who))
    if (alive.length !== people.length || alive.some((who, i) => who !== people[i])) this.people.value = alive
    if (this.leading.peek()) {
      const drift = Math.abs(p.time.peek() - (this.sentPlace + (this.sentPlaying ? (now - this.sentAt) / 1000 : 0)))
      const news = (p.current.peek()?.url ?? '') !== this.sentWhat || p.playing.peek() !== this.sentPlaying || drift > 1.2 || !same(this.ahead16, this.sentList)
      if (now - this.sentAt > 4000 || (news && now - this.sentAt > 350)) this.lead()
      return
    }
    if (this.found.peek() && now - this.stateSeen > 13000) {
      // Prowadzący zniknął. Wszyscy wybierają tak samo, więc nie muszą się naradzać.
      const heir = this.people.peek().filter((who) => who.id !== this.leader).sort(elder)[0]
      if (heir?.id === this.me) {
        this.leading.value = true
        this.foreign.value = ''
        this.sentList = []
        this.revision = this.listRevision + 1
        this.tell(t('Teraz prowadzisz ten pokój'))
        return
      }
    }
    // Pierwszy pomiar potrafi czekać na połączenie, dlatego na początku jest ich kilka.
    if (this.found.peek() && now - this.pingAt > (this.pings < 6 ? 700 : 15000)) { this.pingAt = now; this.pings++; this.say('ping', { t: now }) }
    this.follow()
  }

  hear(message: string) {
    const body = this.keys.open(message)
    if (body === null) return
    let row: Record<string, unknown>
    try { row = JSON.parse(body) } catch { return }
    if (typeof row !== 'object' || row === null || Array.isArray(row)) return
    const word = (key: string) => (typeof row[key] === 'object' || row[key] === undefined ? '' : String(row[key]))
    const number = (key: string) => { const v = Number(word(key) || 0); return Number.isFinite(v) ? v : 0 }
    const now = this.now
    const from = word('m').slice(0, 20)
    if (!from || from === this.me) return
    // Stara albo powtórzona wiadomość nic nie zmienia.
    if (Math.abs(now - number('d')) > 15 * 60 * 1000 || number('n') <= (this.last.get(from) ?? 0)) return
    if (this.last.size > 200) this.last.clear()
    this.last.set(from, number('n'))
    const people = this.people.peek()
    const name = people.find((who) => who.id === from)?.name ?? t('Słuchacz')
    const songs = () => (Array.isArray(row.q) ? row.q.slice(0, 20).flatMap((s) => safeTrack(s) ?? []) : [])
    batch(() => {
      switch (word('k')) {
        case 'here': {
          const who: Person = { id: from, name: word('a').replace(/[\u0000-\u001f]/g, '').trim().slice(0, 20) || t('Słuchacz'), since: number('s'), seen: now, leads: word('l') === 'true' }
          const fresh = !people.some((p) => p.id === from)
          if (fresh && people.length >= 50) return
          this.people.value = [...people.filter((p) => p.id !== from), who].sort(elder)
          if (fresh) {
            this.hereAt = 0
            if (this.found.peek()) this.tell(`${who.name} ${t('dołącza')}`)
            if (this.leading.peek()) this.lead(true)
          }
          break
        }
        case 'bye':
          this.people.value = people.filter((p) => p.id !== from)
          this.tell(`${name} ${t('wychodzi')}`)
          if (from === this.leader) this.stateSeen = 0
          break
        case 'want': if (this.leading.peek()) this.lead(true); break
        case 'ping': if (this.leading.peek()) this.say('pong', { to: from, t: number('t'), h: now }); break
        case 'pong':
          if (from === this.leader && word('to') === this.me) {
            const trip = now - number('t')
            if (trip >= 0 && trip <= 8000 && trip <= this.bestTrip) { this.bestTrip = trip + 30; this.ahead = number('h') - (number('t') + now) / 2 }
          }
          break
        case 'wow': this.spark(Math.trunc(number('w')), name); break
        case 'do': if (this.leading.peek() && (this.shared.peek() || word('o') === 'add' || word('o') === 'after')) this.apply({ name: word('o').slice(0, 10), songs: songs(), value: number('v') }, name); break
        case 'state':
          // Dwóch prowadzących naraz zdarza się po zerwaniu sieci. Zostaje ten, kto jest dłużej.
          if (this.leading.peek()) {
            if (!(number('s') < this.since || (number('s') === this.since && from < this.me))) return
            this.leading.value = false
          }
          if (from !== this.leader) { this.leader = from; this.listRevision = -1; this.ahead = null; this.bestTrip = Infinity; this.pings = 0; this.joinedAt = now }
          this.found.value = true
          this.stateSeen = now
          this.shared.value = word('all') === 'true'
          this.foreign.value = word('x').slice(0, 120)
          if (Array.isArray(row.q)) { this.list = songs(); this.listRevision = Math.trunc(number('r')) }
          if (this.ahead === null) this.ahead = number('d') - now
          this.state = { at: number('d'), place: clamp(number('p'), 0, 360000), on: word('on') === 'true', waiting: word('wait') === 'true', url: word('u'), revision: Math.trunc(number('r')) }
          break
      }
    })
  }
}
