import { useSignal } from '@preact/signals'
import type { ComponentChildren, CSSProperties, RefObject } from 'preact'
import { useEffect, useLayoutEffect, useRef, useState } from 'preact/hooks'
import { artwork, preset } from '../art'
import { hazeOf, ownPicture, picture, pictureFailed } from '../covers'
import { brands, glyphs, logoPath, type Brand, type Glyph } from '../glyphs'
import { songCount, t } from '../lang'
import { nav } from '../nav'
import type { Playlist } from '../player'
import { sourceOf } from '../sources'
import { player } from '../state'
import { artSeed, track, type Track } from '../track'

type Style = CSSProperties & Record<`--${string}`, string | number>
export const cx = (...names: (string | false | null | undefined)[]) => names.filter(Boolean).join(' ')

export function Icon({ name, size = 24, class: cls, style }: { name: Glyph | Brand; size?: number; class?: string; style?: Style }) {
  if (name in brands) return <svg class={cls} style={style} width={size} height={size} viewBox="0 0 24 24" aria-hidden="true"><path d={brands[name as Brand].path} fill="currentColor" /></svg>
  const [line, fill, width] = glyphs[name as Glyph]
  return (
    <svg class={cls} style={style} width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      {fill && <path d={fill} fill="currentColor" />}
      {line && <path d={line} fill="none" stroke="currentColor" stroke-width={width} stroke-linecap="round" stroke-linejoin="round" />}
    </svg>
  )
}
export const Logo = ({ size, class: cls, style }: { size?: number; class?: string; style?: Style }) => <svg class={cls} style={style} width={size} height={size} viewBox="0 0 1254 1254" aria-hidden="true"><path d={logoPath} fill="currentColor" /></svg>
export const Spinner = ({ size = 40 }: { size?: number }) => <span class="spinner" style={{ width: size, height: size }} role="status" aria-label={t('Wczytywanie')} />

export const IconTap = ({ icon, label, size = 24, class: cls, on, action }: { icon: Glyph; label: string; size?: number; class?: string; on?: boolean; action: () => void }) => (
  <button type="button" class={cx('tap press', cls)} aria-label={label} title={label} aria-pressed={on} onClick={(event) => { event.stopPropagation(); action() }}><Icon name={icon} size={size} /></button>
)
export const GlassTap = ({ icon, label, action }: { icon: Glyph; label: string; action: () => void }) => <button type="button" class="round glass clear press" aria-label={label} title={label} onClick={action}><Icon name={icon} size={21} /></button>
export const Pill = ({ label, icon, strong, disabled, class: cls, action }: { label: string; icon?: Glyph; strong?: boolean; disabled?: boolean; class?: string; action: () => void }) => (
  <button type="button" class={cx('pill press', strong && 'strong', cls)} disabled={disabled} onClick={action}>{icon && <Icon name={icon} size={20} />}<span>{label}</span></button>
)
export const Toggle = ({ on }: { on: boolean }) => <span class={cx('toggle', on && 'on')} aria-hidden="true" />

/** Okładka utworu, a gdy jej nie ma, grafika wygenerowana z nazwy albumu lub utworu. */
export function Cover({ song, class: cls, big, style }: { song: Track; class?: string; big?: boolean; style?: Style }) {
  const { src, cors } = picture(song).value
  if (!src) return <img class={cx('cover', cls)} style={style} src={artwork(artSeed(song), big)} alt="" draggable={false} />
  return <img key={`${src}${cors}`} class={cx('cover', cls)} style={style} src={src} crossOrigin={cors ? 'anonymous' : undefined} referrerpolicy="no-referrer" alt="" loading={big ? 'eager' : 'lazy'} decoding="async" draggable={false} onError={() => pictureFailed(song)} />
}
/** Obraz z sieci spoza biblioteki, na przykład okładka albumu w wynikach. */
export const Picture = ({ url, name, class: cls }: { url: string; name: string; class?: string }) => <Cover song={track(name, url || `brak:${name}`, { art: url })} class={cls} />
export function PlaylistCover({ list, class: cls }: { list: Playlist; class?: string }) {
  const mine = list.cover.startsWith('own:') ? ownPicture(list.cover.slice(4)).value : null
  const first = player.resolve(list.urls.slice(0, 1))[0]
  if (!mine && !list.cover.startsWith('set:') && first) return <Cover song={first} class={cls} />
  return <img class={cx('cover', cls)} src={mine ?? preset(Number(list.cover.slice(4)) || 0)} alt="" draggable={false} />
}
/** Kolory okładki rozlane po całym tle. */
export function Mood({ song, class: cls }: { song: Track; class?: string }) {
  const { image, shade } = hazeOf(song).value
  return (
    <div class={cx('mood', cls)} aria-hidden="true">
      <img key={image} src={image} alt="" />
      <div style={{ background: `linear-gradient(rgba(0,0,0,${shade}), rgba(0,0,0,${Math.min(0.78, shade + 0.22)}))` }} />
    </div>
  )
}

/** Ekran z dużym tytułem, który przy przewijaniu zmienia się w mały nagłówek na górze. */
export function Screen({ title, back, large = true, actions, children, class: cls }: { title: string; back?: boolean; large?: boolean; actions?: ComponentChildren; children: ComponentChildren; class?: string }) {
  const moved = useSignal(false)
  const scroll = useScroll((top) => { moved.value = top > 110 })
  return (
    <div class={cx('screen', back && 'deep', cls)}>
      <div class="scroll" ref={scroll}>
        {large && <h1 class="title">{title}</h1>}
        {children}
      </div>
      <div class={cx('minihead', moved.value && 'on')} aria-hidden="true"><span>{title}</span></div>
      <div class="actions">
        {back && <GlassTap icon="back" label={t('Wróć')} action={() => nav.back()} />}
        <span class="grow" />
        {actions}
      </div>
    </div>
  )
}
/** Pamięta przewinięcie strony i zwija dolny pasek, gdy lista jedzie w dół. */
export function useScroll(moved: (top: number) => void) {
  const ref = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const el = ref.current!
    const place = nav.place
    let last = (el.scrollTop = nav.scrolls.get(place) ?? 0)
    moved(last)
    const run = () => {
      const top = Math.max(0, Math.min(el.scrollTop, el.scrollHeight - el.clientHeight))
      if (top > last + 5) nav.compact.value = true
      else if (top < last - 5) nav.compact.value = false
      last = top
      nav.scrolls.set(place, top)
      moved(top)
    }
    el.addEventListener('scroll', run, { passive: true })
    return () => el.removeEventListener('scroll', run)
  }, [])
  return ref
}

/** Przesuwanie rzędu myszą. Palec obsługuje sam rząd. */
export function Row({ children, class: cls, box, scrolled }: { children: ComponentChildren; class?: string; box?: RefObject<HTMLDivElement | null>; scrolled?: () => void }) {
  const mine = useRef<HTMLDivElement>(null)
  const ref = box ?? mine
  useEffect(() => {
    const el = ref.current!
    let from = 0
    let start = 0
    let state: 'no' | 'held' | 'going' = 'no'
    const move = (e: PointerEvent) => {
      if (state === 'held' && Math.abs(e.clientX - from) > 6) { state = 'going'; el.classList.add('dragging') }
      if (state === 'going') el.scrollLeft = start - (e.clientX - from)
    }
    const end = (e: PointerEvent) => {
      removeEventListener('pointermove', move)
      if (state !== 'going') { state = 'no'; return }
      setTimeout(() => { state = 'no' })
      // Baner zatrzymuje się na całej planszy, a zwykły rząd tam, gdzie go puszczono.
      if (box) {
        const by = e.clientX - from
        el.scrollTo({ left: (Math.round(start / el.clientWidth) + (by < -40 ? 1 : by > 40 ? -1 : 0)) * el.clientWidth, behavior: 'smooth' })
        setTimeout(() => el.classList.remove('dragging'), 450)
      } else el.classList.remove('dragging')
    }
    const down = (e: PointerEvent) => { if (e.pointerType !== 'mouse' || e.button) return; from = e.clientX; start = el.scrollLeft; state = 'held'; addEventListener('pointermove', move); addEventListener('pointerup', end, { once: true }) }
    const click = (e: MouseEvent) => { if (state === 'going') { e.stopPropagation(); e.preventDefault() } }
    el.addEventListener('pointerdown', down)
    el.addEventListener('click', click, true)
    return () => { el.removeEventListener('pointerdown', down); el.removeEventListener('click', click, true); removeEventListener('pointermove', move) }
  }, [])
  return <div class={cx('row', cls)} ref={ref} onScroll={scrolled}>{children}</div>
}

export const Heading = ({ label, more }: { label: string; more?: () => void }) => (more
  ? <h2 class="heading"><button type="button" class="press" onClick={more}>{label}<Icon name="next" size={20} /></button></h2>
  : <h2 class="heading">{label}</h2>)
const Names = ({ song }: { song: Track }) => <><b class={cx('name', player.current.value?.url === song.url && 'active')}>{song.name}</b>{song.artist && <small>{song.artist}</small>}</>
export const Tile = ({ song, action }: { song: Track; action: () => void }) => <button type="button" class="tile press" onClick={action}><Cover song={song} /><Names song={song} /></button>
export const Shelf = ({ songs, open }: { songs: Track[]; open: (song: Track) => void }) => <Row>{songs.map((song) => <Tile key={song.url} song={song} action={() => open(song)} />)}</Row>

export function SongRow({ song, number, list = null, action }: { song: Track; number?: number; list?: string | null; action: () => void }) {
  const menu = () => { nav.menu.value = { song, list, choosing: false } }
  const under = [song.artist, sourceOf(song.url)?.label].filter(Boolean).join(' · ')
  return (
    <div class={cx('song', number !== undefined && 'numbered', player.current.value?.url === song.url && 'active')} onContextMenu={(event) => { event.preventDefault(); menu() }}>
      <button type="button" class="main" onClick={action}>
        {number !== undefined ? <span class="number">{number}</span> : <Cover song={song} />}
        <span class="names"><b>{song.name}</b>{under && number === undefined && <small>{under}</small>}</span>
        {player.likes.value.has(song.url) && <Icon name="heartFull" size={14} class="mark" />}
      </button>
      <IconTap icon="more" label={t('Więcej opcji')} size={21} class="muted" action={menu} />
    </div>
  )
}
export const GroupRow = ({ cover, name, info, action }: { cover: ComponentChildren; name: string; info: string; action: () => void }) => (
  <button type="button" class="group" onClick={action}>{cover}<span class="names"><b>{name}</b><small>{info}</small></span><Icon name="next" size={18} class="muted" /></button>
)
export const Songs = ({ songs, from, numbered, list, note = '' }: { songs: Track[]; from: string; numbered?: boolean; list?: string | null; note?: string }) => (
  <>
    {songs.map((song, i) => <SongRow key={song.url} song={song} number={numbered ? i + 1 : undefined} list={list} action={() => player.play(songs, song, { from })} />)}
    <p class="count">{songCount(songs.length)}{note}</p>
  </>
)
export const PlayButtons = ({ songs, from }: { songs: Track[]; from: string }) => (
  <div class="playbuttons">
    <Pill label={t('Odtwórz')} icon="play" strong action={() => player.play(songs, null, { from })} />
    <Pill label={t('Losowo')} icon="shuffle" action={() => player.play(songs, null, { shuffle: true, from })} />
  </div>
)
export const Empty = ({ title, text, children }: { title: string; text: string; children?: ComponentChildren }) => <div class="empty"><b>{title}</b><p>{text}</p>{children}</div>

/** Stan pobierania: jeszcze trwa, gotowe albo błąd z możliwością ponowienia. Gotowe odpowiedzi zostają, więc powrót na stronę nic nie wczytuje. */
export interface Fetch<T> { value: T | undefined; failed: boolean; retry: () => void }
const answers = new Map<string, unknown>()
export function useFetch<T>(key: string, load: () => Promise<T>): Fetch<T> {
  const [attempt, again] = useState(0)
  const [, redraw] = useState(0)
  const box = useRef<{ key: string; value: T | undefined; failed: boolean } | null>(null)
  if (box.current?.key !== key) box.current = { key, value: answers.get(key) as T | undefined, failed: false }
  const mine = box.current
  useEffect(() => {
    if (!key || mine.value !== undefined) return
    const done = () => { if (box.current === mine) redraw((n) => n + 1) }
    load().then((value) => { if (answers.size > 60) answers.delete(answers.keys().next().value!); answers.set(key, value); mine.value = value }, () => { mine.failed = true }).then(done)
  }, [key, attempt])
  return { value: mine.value, failed: mine.failed, retry: () => { mine.failed = false; again((n) => n + 1) } }
}
/** Kółko, błąd z ponowieniem albo informacja, że nic nie ma. */
export function Waiting({ fetch, empty }: { fetch: Fetch<unknown>; empty: string }) {
  if (fetch.failed) return <Empty title={t('Nie udało się pobrać')} text={t('Sprawdź internet i spróbuj jeszcze raz.')}><Pill label={t('Spróbuj ponownie')} action={fetch.retry} /></Empty>
  return <div class="empty">{fetch.value === undefined ? <Spinner /> : <p>{empty}</p>}</div>
}

export function group(songs: Track[], key: (song: Track) => string): [string, Track[]][] {
  const out = new Map<string, Track[]>()
  for (const song of songs) if (key(song)) out.set(key(song), [...(out.get(key(song)) ?? []), song])
  return [...out]
}

/** Trzyma zamykane okno na ekranie do końca animacji, razem z ostatnią treścią. */
export function useClosing<T>(value: T | null, ms: number): [T | null, boolean] {
  const [last, keep] = useState<T | null>(value)
  useEffect(() => {
    if (value !== null) { keep(value); return }
    const timer = setTimeout(() => keep(null), ms)
    return () => clearTimeout(timer)
  }, [value])
  return [value ?? last, value !== null]
}
/** Przenosi zaznaczenie klawiatury do okna, a po zamknięciu tam, gdzie było. */
export function useFocus(on: boolean) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!on) return
    const before = document.activeElement as HTMLElement | null
    ref.current?.focus({ preventScroll: true })
    return () => before?.focus?.({ preventScroll: true })
  }, [on])
  return ref
}

/** Panel wysuwany od dołu. */
export function Sheet<T>({ value, close, label, children }: { value: T | null; close: () => void; label: string; children: (value: T) => ComponentChildren }) {
  const [shown, open] = useClosing(value, 220)
  const ref = useFocus(shown !== null)
  if (shown === null) return null
  return (
    <div class={cx('veil sheetveil', !open && 'leaving')} onClick={close}>
      <div class="sheet" role="dialog" aria-modal="true" aria-label={label} tabIndex={-1} ref={ref} onClick={(event) => event.stopPropagation()}>{children(shown)}</div>
    </div>
  )
}
export const MenuRow = ({ icon, label, strong, action }: { icon: Glyph; label: string; strong?: boolean; action: () => void }) => <button type="button" class={cx('menurow', strong && 'accent')} onClick={action}><Icon name={icon} size={22} />{label}</button>

export const PopupTitle = ({ icon, color, title, close }: { icon?: Glyph | Brand; color?: string; title: string; close: () => void }) => (
  <header class="popuptitle">
    {icon && <span class="badge" style={{ background: color }}><Icon name={icon} size={24} /></span>}
    <h2>{title}</h2>
    <button type="button" class="closer press" aria-label={t('Zamknij')} onClick={close}><Icon name="close" size={16} /></button>
  </header>
)

export function Entry({ value, change, hint, submit, secret, focus, max }: { value: string; change: (value: string) => void; hint: string; submit?: () => void; secret?: boolean; focus?: boolean; max?: number }) {
  const ref = useRef<HTMLInputElement>(null)
  useEffect(() => { if (focus) ref.current?.focus() }, [])
  return (
    <input ref={ref} class="entry" {...({ type: secret ? 'password' : 'text' } as { type: 'text' })} value={value} placeholder={hint} aria-label={hint} maxLength={max} autocomplete="off" autocapitalize={secret ? 'none' : undefined} spellcheck={false}
      onInput={(event) => change(event.currentTarget.value)} onKeyDown={(event) => { if (event.key === 'Enter') { event.currentTarget.blur(); submit?.() } }} />
  )
}
export function NameField({ hint, done }: { hint: string; done: (name: string) => void }) {
  const [text, set] = useState('')
  return <div class="namefield"><Entry value={text} change={set} hint={hint} focus submit={() => done(text)} /><IconTap icon="check" label={t('Zapisz')} class={text.trim() ? 'accent' : 'muted'} action={() => done(text)} /></div>
}

/** Cienki suwak bez uchwytu, który grubieje pod palcem. */
export function Bar({ value, label, disabled, change, done, text, class: cls }: { value: number; label: string; disabled?: boolean; change: (value: number) => void; done?: (value: number) => void; text?: string; class?: string }) {
  const held = useSignal(false)
  const at = (event: PointerEvent & { currentTarget: HTMLElement }) => { const box = event.currentTarget.getBoundingClientRect(); return Math.min(1, Math.max(0, (event.clientX - box.left) / box.width)) }
  const step = (by: number) => { const next = Math.min(1, Math.max(0, value + by)); change(next); done?.(next) }
  return (
    <div class={cx('bar', held.value && 'held', cls)} role="slider" tabIndex={disabled ? -1 : 0} aria-label={label} aria-disabled={disabled} aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(value * 100)} aria-valuetext={text}
      onPointerDown={(event) => { if (disabled || event.button) return; event.stopPropagation(); event.currentTarget.setPointerCapture(event.pointerId); held.value = true; change(at(event)) }}
      onPointerMove={(event) => { if (held.value) change(at(event)) }}
      onPointerUp={(event) => { if (held.value) { held.value = false; done?.(at(event)) } }}
      onPointerCancel={() => { if (held.value) { held.value = false; done?.(value) } }}
      onKeyDown={(event) => { const by = { ArrowRight: 0.02, ArrowUp: 0.05, ArrowLeft: -0.02, ArrowDown: -0.05 }[event.key]; if (by && !disabled && !event.ctrlKey && !event.metaKey) { event.preventDefault(); step(by) } }}>
      <i><u style={{ width: `${value * 100}%` }} /></i>
    </div>
  )
}
