import { batch, computed, effect, signal } from '@preact/signals'
import type { Track } from './track'

export type Tab = 'home' | 'search' | 'library'
export type Kind = 'root' | 'songs' | 'liked' | 'artists' | 'albums' | 'playlists' | 'artist' | 'album' | 'list' | 'settings' | 'privacy' | 'terms' | 'genre' | 'online'
export interface Page { kind: Kind; key: string }
export interface Menu { song: Track; list: string | null; choosing: boolean }
export type Popup = 'jamendo' | 'youtube' | 'soundcloud' | 'reset' | 'install' | 'room'
const root: Page = { kind: 'root', key: '' }

/** Gdzie jest użytkownik: zakładka, otwarte strony, odtwarzacz i menu utworu. */
class Nav {
  readonly tab = signal<Tab>('home')
  private readonly stacks = signal<Record<Tab, Page[]>>({ home: [], search: [], library: [] })
  readonly depth = computed(() => this.stacks.value[this.tab.value].length)
  readonly page = computed(() => this.stacks.value[this.tab.value].at(-1) ?? root)
  /** Kierunek ostatniego przejścia: w głąb, z powrotem albo na inną zakładkę. */
  way: 'in' | 'out' | 'tab' = 'tab'
  /** Miejsca przewinięcia stron, do których można wrócić. */
  readonly scrolls = new Map<string, number>()
  get place() { return `${this.tab.peek()}/${this.depth.peek()}` }
  readonly query = signal('')
  /** Serwis wybrany nad wynikami. Pusty oznacza wszystkie. */
  readonly filter = signal('')
  /** Prosi pole wyszukiwania o klawiaturę po dotknięciu lupy na Starcie. */
  typing = false
  readonly player = signal(false)
  readonly view = signal<'cover' | 'lyrics' | 'queue'>('cover')
  readonly menu = signal<Menu | null>(null)
  /** Nazwa playlisty, dla której otwarto wybór okładki. */
  readonly dressing = signal<string | null>(null)
  readonly compact = signal(false)
  readonly popup = signal<Popup | null>(null)
  /** Otwarte pytanie o ulubione gatunki. */
  readonly asking = signal(false)
  /** Adres oficjalnego odtwarzacza SoundCloud w osobnym oknie. */
  readonly embed = signal('')

  search() { this.typing = true; this.choose('search') }
  open(kind: Kind, key = '') {
    const tab = this.tab.peek()
    this.way = 'in'
    batch(() => { this.stacks.value = { ...this.stacks.peek(), [tab]: [...this.stacks.peek()[tab], { kind, key }] }; this.compact.value = false })
    this.scrolls.delete(this.place)
  }
  choose(next: Tab) {
    const again = this.tab.peek() === next
    this.way = again ? 'out' : 'tab'
    batch(() => { if (again) this.stacks.value = { ...this.stacks.peek(), [next]: [] }; this.tab.value = next; this.compact.value = false })
  }
  /** Skrót z panelu bocznego: zakładka i od razu jedna strona. */
  jump(kind: Kind, key = '') {
    this.way = 'tab'
    batch(() => { this.tab.value = 'library'; this.stacks.value = { ...this.stacks.peek(), library: [{ kind, key }] } })
    this.scrolls.delete(this.place)
  }
  readonly canGoBack = computed(() => !!this.embed.value || this.popup.value !== null || this.menu.value !== null || this.dressing.value !== null || this.asking.value || this.player.value || this.depth.value > 0 || this.tab.value !== 'home')
  back() {
    const tab = this.tab.peek()
    this.way = 'out'
    this.compact.value = false
    if (this.embed.peek()) this.embed.value = ''
    else if (this.popup.peek()) this.popup.value = null
    else if (this.menu.peek()) this.menu.value = null
    else if (this.dressing.peek() !== null) this.dressing.value = null
    else if (this.asking.peek()) this.asking.value = false
    else if (this.player.peek()) { if (this.view.peek() !== 'cover') this.view.value = 'cover'; else this.player.value = false }
    else if (this.depth.peek()) this.stacks.value = { ...this.stacks.peek(), [tab]: this.stacks.peek()[tab].slice(0, -1) }
    else if (tab !== 'home') { this.way = 'tab'; this.tab.value = 'home' }
  }
}
export const nav = new Nav()

/**
 * Systemowe cofanie, czyli przycisk w Androidzie i gest w przeglądarce, robi to samo co strzałka w aplikacji.
 * Wystarcza jeden zapasowy wpis w historii, dokładany zawsze, gdy jest do czego wracać.
 */
export function followHistory() {
  let spare = history.state === 'spare'
  let own = false
  addEventListener('popstate', () => {
    if (own) { own = false; return }
    spare = false
    if (!nav.canGoBack.peek()) return
    nav.back()
    if (nav.canGoBack.peek() && !spare) { history.pushState('spare', ''); spare = true }
  })
  effect(() => {
    const need = nav.canGoBack.value
    if (need && !spare) { history.pushState('spare', ''); spare = true }
    else if (!need && spare) { spare = false; own = true; history.back() }
  })
}
