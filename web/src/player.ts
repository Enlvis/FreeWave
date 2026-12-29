import { batch, computed, effect, signal } from '@preact/signals'
import { english, t } from './lang'
import { shuffled as mix, sourceOf, streamUrl, YouTube, type Catalog } from './sources'
import { online, similar, Taste } from './taste'
import { pack, unpack, type Track } from './track'

/** cover: "set:3" to gotowa okładka, "own:plik" to wgrana, a pusta oznacza okładkę pierwszego utworu. */
export interface Playlist { name: string; urls: string[]; cover: string }

/** Zwykły odtwarzacz dźwięku. Prawdziwy jest w audio.ts, a testy podstawiają własny. */
export interface Sound {
  readonly playing: boolean
  readonly loading: boolean
  readonly ended: boolean
  readonly failed: boolean
  readonly time: number
  readonly duration: number
  /** Czy strona jest w tle. Filmy z YouTube są wtedy pomijane. */
  readonly away: boolean
  /** Gdzie teraz gra dźwięk. Puste oznacza to urządzenie. */
  readonly output: string
  readonly tube: Film | null
  start(url: string): void
  toggle(): void
  stop(): void
  seek(seconds: number): void
  volume(level: number): void
  /** Przygotowuje następny utwór, żeby przejście działało też przy zablokowanym ekranie. */
  prepare(url: string | null): void
  /** Kasuje plik utworu z pamięci przeglądarki. */
  drop(url: string): void
  dropImage(name: string): void
}
/** Oficjalny odtwarzacz YouTube z tube.ts. */
export interface Film {
  readonly playing: boolean
  readonly loading: boolean
  readonly ended: boolean
  readonly failed: boolean
  readonly error: number
  readonly time: number
  readonly duration: number
  start(id: string): void
  toggle(): void
  stop(): void
  seek(seconds: number): void
  volume(level: number): void
  poll(): void
}
/** Miejsce na dane, które mają przetrwać zamknięcie aplikacji. */
export interface Store { read(): string | null; write(value: string): void }

export type Loop = 'off' | 'all' | 'one'
/** Polecenie z odtwarzacza gościa, które wykonuje prowadzący pokój. */
export interface Order { name: string; songs: Track[]; value: number }
export const presetCount = 9

const strings = (value: unknown) => (Array.isArray(value) ? value.filter((v) => typeof v === 'string' || typeof v === 'number').map(String) : [])
const word = (value: unknown) => (typeof value === 'string' ? value : '')
const without = (list: Track[], song: Track) => { const at = list.findIndex((s) => s.url === song.url); return list.filter((_, i) => i !== at) }

export class Player {
  readonly songs = signal<Track[]>([])
  readonly likes = signal<ReadonlySet<string>>(new Set())
  readonly recent = signal<string[]>([])
  readonly playlists = signal<Playlist[]>([])
  readonly lyrics = signal<Record<string, string>>({})
  readonly host = signal('')
  readonly jamendo = signal('')
  readonly taste = signal(new Taste())
  /** Czy po ostatnim utworze z sieci grać dalej podobne. */
  readonly flowing = signal(true)
  /** "pl" albo "en". Pusty oznacza pierwsze uruchomienie, więc aplikacja pokazuje powitanie. */
  readonly language = signal('')
  /** Imię widoczne w pokojach. */
  readonly nick = signal('')
  /** Utwory z sieci, które były słuchane, ale nie trafiły do biblioteki. */
  private readonly guests = signal<Track[]>([])

  readonly queue = signal<Track[]>([])
  readonly index = signal(-1)
  /** Skąd pochodzi kolejka, na przykład nazwa playlisty. */
  readonly source = signal('')
  readonly shuffled = signal(false)
  readonly loop = signal<Loop>('off')
  readonly playing = signal(false)
  readonly failed = signal(false)
  readonly loading = signal(false)
  readonly output = signal('')
  readonly time = signal(0)
  readonly total = signal(0)
  readonly gain = signal(1)
  /** Czy bieżący utwór gra w odtwarzaczu YouTube, a nie w zwykłym. */
  readonly video = signal(false)
  readonly loaded = signal(false)
  /** Gość nie dobiera sam podobnych utworów, robi to prowadzący. */
  readonly leads = signal(true)
  private readonly blocked = signal(false)

  private ordered: Track[] = []
  /** Utwór, którego odsłuch jeszcze nie został oceniony. */
  private hearing: Track | null = null
  /** Ustawienia zapisane przez inną wersję aplikacji, których ta nie zna. */
  private foreign: Record<string, unknown> = {}
  /** W cudzym pokoju polecenia jadą do prowadzącego. Prawda znaczy, że ktoś się nimi zajął. */
  guide: ((order: Order) => boolean) | null = null

  readonly current = computed<Track | null>(() => this.queue.value[this.index.value] ?? null)
  readonly newest = computed(() => [...this.songs.value].reverse())
  readonly liked = computed(() => this.newest.value.filter((s) => this.likes.value.has(s.url)))
  private readonly library = computed(() => new Map([...this.guests.value, ...this.songs.value].map((s) => [s.url, s])))
  /** Komunikat pod tytułem, gdy utwór nie chce grać. */
  readonly problem = computed(() => {
    if (!this.failed.value) return ''
    const code = this.audio.tube?.error ?? 0
    if (this.video.value) return code === 101 || code === 150 ? t('YouTube nie pozwala zagrać tego filmu w aplikacji') : `${t('Nie można odtworzyć filmu')} (${code})`
    if (this.blocked.value) return this.current.value?.url.startsWith(YouTube.prefix) ? t('Nie można odtworzyć filmu') : t('Podaj klucz Jamendo w Ustawieniach')
    return online(this.current.value) ? t('Nie można odtworzyć. Sprawdź internet') : t('Nie można odtworzyć pliku')
  })

  constructor(readonly audio: Sound, private readonly store: Store = { read: () => null, write: () => {} }, readonly now: () => number = Date.now) { this.restore() }

  private guided(name: string, songs: Track[] = [], value = 0) { return this.guide?.({ name, songs, value }) === true }
  /** Wykonuje polecenie pokoju na tym urządzeniu, z pominięciem guide. */
  direct(action: () => void) { const keep = this.guide; this.guide = null; try { action() } finally { this.guide = keep } }
  /** Ustawia kolejkę pokoju. Gdy bieżący utwór się zgadza, gra dalej bez przerwy. */
  obey(list: Track[]) {
    const same = this.loaded.peek() && this.current.peek()?.url === list[0].url
    batch(() => { this.queue.value = list; this.shuffled.value = false; this.loop.value = 'off'; this.source.value = ''; this.index.value = 0 })
    this.ordered = list
    if (!same) this.begin(0)
  }

  private get film() { return this.video.peek() ? this.audio.tube : null }
  private get engine() { return this.film ?? this.audio }

  poll() {
    const film = this.film
    film?.poll()
    const on = this.loaded.peek()
    const it = this.engine
    batch(() => {
      this.playing.value = it.playing
      this.loading.value = on && it.loading
      this.output.value = film ? '' : this.audio.output
      this.time.value = on && Number.isFinite(it.time) ? it.time : 0
      this.total.value = on && Number.isFinite(it.duration) && it.duration > 0 ? it.duration : 0
      this.failed.value = on && (it.failed || this.blocked.peek())
    })
    if (on && it.ended) this.finished()
  }
  private finished() {
    const next = this.after(this.index.peek() + 1)
    if (this.loop.peek() === 'one' && this.fits(this.index.peek())) this.begin(this.index.peek())
    else if (next !== null) this.begin(next)
    else if (this.loop.peek() === 'all') { const first = this.after(0); if (first !== null) this.begin(first) }
  }
  private fits(at: number) { return !(this.audio.away && this.queue.peek()[at].url.startsWith(YouTube.prefix)) }
  /** Najbliższy utwór od from, który może teraz zagrać. */
  private after(from: number) {
    for (let i = from; i < this.queue.peek().length; i++) if (this.fits(i)) return i
    return null
  }
  /** Ocenia kończący się odsłuch: dosłuchany uczy, że się podobał, a szybko pominięty, że nie. */
  private judge() {
    const song = this.hearing
    if (!song) return
    this.hearing = null
    const time = this.time.peek()
    const total = this.total.peek()
    if (this.failed.peek() || total <= 0 || this.engine.failed) return
    const part = time / total
    const signal = this.engine.ended || part > 0.8 || time > 240 ? 1 : part > 0.4 || time > 90 ? 0.4 : time >= 2 && time <= 30 && part < 0.25 ? -0.8 : 0
    if (signal) this.taste.value = this.taste.peek().learn(song, signal, this.now(), true)
  }
  private begin(at: number) {
    const song = this.queue.peek()[at]
    if (!song) return
    this.judge()
    this.hearing = song
    const film = song.url.startsWith(YouTube.prefix) && this.audio.tube ? song.url.slice(YouTube.prefix.length) : null
    if (this.video.peek() && film === null) this.audio.tube?.stop()
    const address = film !== null ? null : streamUrl(song.url, this.jamendo.peek())
    batch(() => {
      this.index.value = at
      this.loaded.value = true
      this.time.value = 0
      this.total.value = 0
      this.failed.value = false
      this.video.value = film !== null
      this.blocked.value = address === null && film === null
      this.recent.value = [song.url, ...this.recent.peek().filter((url) => url !== song.url)].slice(0, 24)
      this.guests.value = [song, ...this.guests.peek().filter((s) => s.url !== song.url)].filter((s) => this.recent.peek().includes(s.url) && !this.owns(s))
    })
    if (address !== null) this.audio.start(address)
    else this.audio.stop()
    if (film !== null) { this.audio.tube?.start(film); this.audio.tube?.volume(this.gain.peek()) }
    const next = this.queue.peek()[at + 1]
    this.audio.prepare(next ? streamUrl(next.url, this.jamendo.peek()) : null)
    this.save()
  }

  /** Gra listę w tej kolejności, w jakiej widać ją na ekranie. */
  play(list: Track[], song: Track | null = null, { shuffle = false, from = '' } = {}) {
    if (!list.length) return
    const first = song ?? (shuffle ? list[Math.floor(Math.random() * list.length)] : list[0])
    const at = Math.max(0, list.findIndex((s) => s.url === first.url))
    if (this.guide && this.guided('play', [first, ...(shuffle ? mix(without(list, first)) : list.slice(at + 1))])) return
    this.ordered = list
    batch(() => {
      this.source.value = from
      this.shuffled.value = shuffle
      this.queue.value = shuffle ? [first, ...mix(without(list, first))] : list
    })
    this.begin(shuffle ? 0 : at)
  }
  jump(at: number) { if (!this.guided('jump', [], at - this.index.peek())) this.begin(at) }
  toggle() {
    if (this.guided('toggle') || !this.current.peek()) return
    if (!this.loaded.peek() || this.failed.peek() || this.engine.failed || this.engine.ended) this.begin(this.index.peek())
    else this.engine.toggle()
    this.poll()
  }
  next() {
    if (this.guided('next') || !this.queue.peek().length) return
    const at = this.after(this.index.peek() + 1) ?? (this.loop.peek() !== 'off' ? this.after(0) : null)
    if (at !== null) this.begin(at)
  }
  previous() {
    if (this.guided('previous') || !this.queue.peek().length) return
    const at = this.index.peek()
    if (this.time.peek() > 3 || at === 0) {
      if (this.loaded.peek()) this.seek(0)
      else this.begin(at)
      return
    }
    for (let i = at - 1; i >= 0; i--) if (this.fits(i)) return this.begin(i)
  }
  seek(seconds: number) {
    if (!this.loaded.peek() || this.guided('seek', [], seconds)) return
    this.time.value = seconds
    this.engine.seek(seconds)
  }
  volume(level: number) { this.gain.value = level; this.audio.volume(level); this.audio.tube?.volume(level) }

  shuffle(random: () => number = Math.random) {
    const song = this.current.peek()
    // Wspólnej kolejki gość nie miesza.
    if (!song || this.guided('shuffle')) return
    const queue = this.queue.peek()
    const at = this.index.peek()
    batch(() => {
      if (!this.shuffled.peek()) {
        this.ordered = queue
        this.queue.value = [...queue.slice(0, at + 1), ...mix(queue.slice(at + 1), random)]
      } else {
        const here = new Set(queue.map((s) => s.url))
        const before = new Set(this.ordered.map((s) => s.url))
        this.queue.value = [...this.ordered.filter((s) => here.has(s.url)), ...queue.filter((s) => !before.has(s.url))]
        this.index.value = this.queue.peek().findIndex((s) => s.url === song.url)
      }
      this.shuffled.value = !this.shuffled.peek()
    })
  }
  cycle() { if (!this.guided('loop')) this.loop.value = this.loop.peek() === 'off' ? 'all' : this.loop.peek() === 'all' ? 'one' : 'off' }
  playNext(song: Track) {
    if (this.guided('after', [song])) return
    if (!this.current.peek()) return this.play([song])
    this.queue.value = this.queue.peek().toSpliced(this.index.peek() + 1, 0, song)
  }
  enqueue(song: Track) {
    if (this.guided('add', [song])) return
    if (!this.current.peek()) this.play([song])
    else this.queue.value = [...this.queue.peek(), song]
  }
  dequeue(at: number) {
    const here = this.index.peek()
    if (at === here || !this.queue.peek()[at] || this.guided('drop', [], at - here)) return
    batch(() => { this.queue.value = this.queue.peek().toSpliced(at, 1); if (at < here) this.index.value = here - 1 })
  }

  owns(song: Track) { return this.songs.value.some((s) => s.url === song.url) }
  add(tracks: Track[]) {
    const known = new Set(this.songs.peek().map((s) => s.url))
    this.songs.value = [...this.songs.peek(), ...tracks.filter((s) => !known.has(s.url) && known.add(s.url))]
    this.save()
  }
  remove(song: Track) {
    const other = (s: Track) => s.url !== song.url
    const active = this.current.peek()?.url === song.url
    const go = this.playing.peek()
    batch(() => {
      this.songs.value = this.songs.peek().filter(other)
      this.likes.value = new Set([...this.likes.peek()].filter((url) => url !== song.url))
      this.recent.value = this.recent.peek().filter((url) => url !== song.url)
      const { [song.url]: _, ...rest } = this.lyrics.peek()
      this.lyrics.value = rest
      this.playlists.value = this.playlists.peek().map((p) => ({ ...p, urls: p.urls.filter((url) => url !== song.url) }))
      this.ordered = this.ordered.filter(other)
      const before = this.queue.peek().slice(0, Math.max(0, this.index.peek())).filter((s) => !other(s)).length
      this.queue.value = this.queue.peek().filter(other)
      this.index.value = this.index.peek() - before
      if (active) {
        this.audio.stop()
        this.audio.tube?.stop()
        this.video.value = false
        this.loaded.value = false
        this.playing.value = false
        this.time.value = 0
        this.total.value = 0
        this.index.value = this.queue.peek().length ? Math.min(Math.max(0, this.index.peek()), this.queue.peek().length - 1) : -1
      }
    })
    if (active && go && this.index.peek() >= 0) this.begin(this.index.peek())
    this.audio.drop(song.url)
    this.save()
  }
  like(song: Track) {
    this.keep(song)
    const on = this.likes.peek().has(song.url)
    this.taste.value = this.taste.peek().learn(song, on ? -2.5 : 2.5, this.now())
    const next = new Set(this.likes.peek())
    if (!next.delete(song.url)) next.add(song.url)
    this.likes.value = next
    this.save()
  }
  write(song: Track, text: string) { this.lyrics.value = { ...this.lyrics.peek(), [song.url]: text }; this.save() }
  /** Ulubione i playlisty trzymają tylko utwory z biblioteki, więc utwór z sieci trafia do niej od razu. */
  private keep(song: Track) {
    if (this.songs.peek().some((s) => s.url === song.url)) return
    this.songs.value = [...this.songs.peek(), song]
    this.guests.value = this.guests.peek().filter((s) => s.url !== song.url)
  }
  /** Poprawia nazwę utworu, którą serwis podał dopiero po włączeniu. */
  rename(song: Track) {
    const fix = (all: Track[]) => (all.some((s) => s.url === song.url) ? all.map((s) => (s.url === song.url ? song : s)) : all)
    batch(() => { for (const list of [this.songs, this.guests, this.queue]) list.value = fix(list.peek()) })
    this.ordered = fix(this.ordered)
    this.save()
  }

  setKey(value: string) { this.jamendo.value = value.trim(); this.save() }
  setHost(value: string) { this.host.value = value; this.save() }
  setFlow(value: boolean) { this.flowing.value = value; this.save() }
  setNick(value: string) { this.nick.value = value.slice(0, 20); this.save() }
  prefer(liked: Set<string>, asked: string[]) { this.taste.value = this.taste.peek().choose(liked, asked, this.now()); this.save() }
  forget() { this.taste.value = new Taste(); this.save() }
  speak(value: string) { batch(() => { this.language.value = value; english.value = value === 'en' }); this.save() }

  create(name: string) {
    const title = name.trim()
    if (!title || this.playlists.peek().some((p) => p.name === title)) return false
    this.playlists.value = [...this.playlists.peek(), { name: title, urls: [], cover: `set:${this.playlists.peek().length % presetCount}` }]
    this.save()
    return true
  }
  delete(list: string) { this.dress(list, ''); this.playlists.value = this.playlists.peek().filter((p) => p.name !== list); this.save() }
  dress(list: string, cover: string) {
    const old = this.playlists.peek().find((p) => p.name === list)?.cover
    if (old === undefined) return
    if (old !== cover && old.startsWith('own:')) this.audio.dropImage(old.slice(4))
    this.edit(list, (p) => ({ ...p, cover }))
  }
  put(list: string, song: Track) {
    this.keep(song)
    this.taste.value = this.taste.peek().learn(song, 1.5, this.now())
    this.edit(list, (p) => (p.urls.includes(song.url) ? p : { ...p, urls: [...p.urls, song.url] }))
  }
  take(list: string, song: Track) { this.edit(list, (p) => ({ ...p, urls: p.urls.filter((url) => url !== song.url) })) }
  private edit(list: string, change: (p: Playlist) => Playlist) { this.playlists.value = this.playlists.peek().map((p) => (p.name === list ? change(p) : p)); this.save() }
  resolve(urls: string[]) { const all = this.library.value; return urls.flatMap((url) => all.get(url) ?? []) }

  private save() {
    this.store.write(JSON.stringify({
      ...this.foreign,
      songs: this.songs.peek().map(pack), guests: this.guests.peek().map(pack), likes: [...this.likes.peek()], recent: this.recent.peek(), playlists: this.playlists.peek(), lyrics: this.lyrics.peek(),
      host: this.host.peek(), jamendo: this.jamendo.peek(), language: this.language.peek(), nick: this.nick.peek(), flowing: this.flowing.peek(), taste: this.taste.peek().save(),
    }))
  }
  private restore() {
    let root: Record<string, unknown>
    try { root = JSON.parse(this.store.read() ?? '{}') } catch { return }
    if (typeof root !== 'object' || root === null) return
    this.foreign = root
    const rows = (value: unknown) => (Array.isArray(value) ? value.flatMap((row) => unpack(row) ?? []) : [])
    this.songs.value = rows(root.songs)
    this.guests.value = rows(root.guests)
    this.likes.value = new Set(strings(root.likes))
    this.recent.value = strings(root.recent)
    this.playlists.value = (Array.isArray(root.playlists) ? root.playlists : []).flatMap((p) => (word(p?.name) ? [{ name: p.name, urls: strings(p.urls), cover: word(p.cover) }] : []))
    if (typeof root.lyrics === 'object' && root.lyrics) this.lyrics.value = Object.fromEntries(Object.entries(root.lyrics).filter(([, text]) => typeof text === 'string'))
    this.host.value = word(root.host)
    this.jamendo.value = word(root.jamendo)
    this.nick.value = word(root.nick)
    this.flowing.value = root.flowing !== false
    this.taste.value = Taste.load(root.taste)
    this.language.value = word(root.language)
    // Ostatni utwór wraca do miniodtwarzacza, ale nie gra bez kliknięcia.
    const last = this.resolve(this.recent.peek().slice(0, 1))[0]
    if (!last) return
    this.ordered = this.owns(last) ? this.newest.peek() : [last]
    this.queue.value = this.ordered
    this.index.value = this.ordered.findIndex((s) => s.url === last.url)
  }
}

/** Dokłada podobne utwory, gdy kolejka z muzyką z sieci dochodzi do końca. */
export function keepPlaying(player: Player, catalog: Catalog) {
  const last = computed(() => {
    const song = player.current.value
    return player.flowing.value && player.leads.value && player.loop.value === 'off' && player.playing.value && player.index.value === player.queue.value.length - 1 && song && sourceOf(song.url) ? song : null
  })
  return effect(() => {
    const song = last.value
    if (!song) return
    void similar(catalog, song, player.taste.peek(), player.now(), new Set(player.queue.peek().map((s) => s.url))).then((more) => { if (last.peek()?.url === song.url) for (const one of more) player.enqueue(one) }).catch(() => {})
  })
}
