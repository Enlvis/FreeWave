import { useSignal, useSignalEffect } from '@preact/signals'
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'preact/hooks'
import { hazeOf } from '../covers'
import type { Glyph } from '../glyphs'
import { clock, personCount, t } from '../lang'
import { findLyrics, sung, verses, type Verse } from '../lyrics'
import { nav } from '../nav'
import { landscape, player, room, size, sound } from '../state'
import { online } from '../taste'
import type { Track } from '../track'
import { stage } from '../tube'
import { Bar, Cover, cx, Icon, IconTap, Mood, Pill, Spinner, useClosing, useFocus } from './bits'

export const roomLine = () => (room.value ? `${t('Pokój')} ${room.value.code}, ${personCount(room.value.people.value.length)}` : '')
const like = (song: Track) => (player.likes.value.has(song.url) ? t('Usuń z ulubionych') : t('Dodaj do ulubionych'))
const loopLabel = () => ({ off: t('Powtarzaj kolejkę'), all: t('Powtarzaj utwór'), one: t('Wyłącz powtarzanie') })[player.loop.value]
const loopIcon = (): Glyph => (player.loop.value === 'one' ? 'repeatOne' : 'repeat')

/** Odtwórz lub pauza, a podczas wczytywania z sieci kółko postępu. */
export const PlayTap = ({ size: side }: { size: number }) => (player.loading.value
  ? <span class="tap"><Spinner size={side * 0.72} /></span>
  : <IconTap icon={player.playing.value ? 'pause' : 'play'} label={player.playing.value ? t('Pauza') : t('Odtwórz')} size={side} action={() => player.toggle()} />)

/** Wysuwa odtwarzacz od dołu i pozwala go zamknąć przeciągnięciem w dół. */
export function PlayerSheet() {
  const song = player.current.value
  const [shown, open] = useClosing(nav.player.value && song ? song : null, 420)
  const ref = useFocus(shown !== null)
  const [up, rise] = useState(false)
  useLayoutEffect(() => {
    if (!open) { rise(false); return }
    const frame = requestAnimationFrame(() => requestAnimationFrame(() => rise(true)))
    return () => cancelAnimationFrame(frame)
  }, [open])
  useEffect(() => {
    const el = ref.current
    if (!el) return
    let from: { x: number; y: number; at: number } | null = null
    let going = false
    const down = (e: PointerEvent) => { if (e.button || (e.target as Element).closest('.lyrics, .queue, .bar')) return; from = { x: e.clientX, y: e.clientY, at: e.timeStamp }; going = false }
    const move = (e: PointerEvent) => {
      if (!from) return
      const by = e.clientY - from.y
      if (!going) {
        if (by < 8 || by < Math.abs(e.clientX - from.x)) return
        going = true
        el.setPointerCapture(e.pointerId)
        el.style.transition = 'none'
      }
      el.style.transform = `translateY(${Math.max(0, by)}px)`
    }
    const end = (e: PointerEvent) => {
      if (!from) return
      const by = e.clientY - from.y
      const speed = by / Math.max(1, e.timeStamp - from.at)
      from = null
      if (!going) return
      el.style.transition = el.style.transform = ''
      if (e.type === 'pointerup' && (by > el.clientHeight * 0.22 || speed > 0.9)) nav.player.value = false
    }
    el.addEventListener('pointerdown', down)
    el.addEventListener('pointermove', move)
    el.addEventListener('pointerup', end)
    el.addEventListener('pointercancel', end)
    return () => { el.removeEventListener('pointerdown', down); el.removeEventListener('pointermove', move); el.removeEventListener('pointerup', end); el.removeEventListener('pointercancel', end) }
  }, [shown !== null])
  if (!shown) return null
  const now = song ?? shown
  return (
    <div class={cx('player', up && 'up')} role="dialog" aria-modal="true" aria-label={now.name} tabIndex={-1} ref={ref}>
      {landscape.value ? <Wide song={now} /> : <Stacked song={now} />}
    </div>
  )
}

const Handle = () => <button type="button" class="handle" aria-label={t('Zamknij odtwarzacz')} onClick={() => { nav.player.value = false }}><i /></button>
const RoomChip = () => (room.value ? <button type="button" class="roomchip press" onClick={() => { nav.popup.value = 'room' }}><Icon name="people" size={15} />{roomLine()}</button> : null)
/** Okładka, która powoli oddycha, dopóki gra muzyka. */
const LivingCover = ({ song }: { song: Track }) => <div class={cx('living', player.playing.value && 'moving')}><Cover key={song.url} song={song} big /></div>

/**
 * Układ poziomy na telefonie, tablecie i komputerze. Okładka rozlewa się od lewej krawędzi, a obok zmieniają się panele:
 * sterowanie, tekst albo kolejka. Na wysokim ekranie sterowanie zostaje pod tekstem i kolejką.
 */
function Wide({ song }: { song: Track }) {
  const { w, h } = size.value
  const tall = h >= 560
  const art = Math.min(w * 0.56, h * 1.12)
  const { image, tone, pale } = hazeOf(song).value
  const view = nav.view.value
  const flip = (name: 'lyrics' | 'queue') => () => { nav.view.value = view === name ? 'cover' : name }
  return (
    <div class={cx('wide', tall && 'tall')} style={{ background: tone, '--art': `${art}px`, '--pale': pale }}>
      <img key={image} class="spill" src={image} alt="" />
      {!player.video.value && <LivingCover song={song} />}
      <div class="shadow" />
      <div class="panels">
        <Panel icon="lyrics" label={t('Tekst utworu')} on={view === 'lyrics'} action={flip('lyrics')} />
        {sound.nearby.value && <Panel icon="tv" label={t('Odtwarzaj na telewizorze')} on={!!player.output.value} action={() => sound.route()} />}
        <Panel icon="queue" label={t('Kolejka')} on={view === 'queue'} action={flip('queue')} />
      </div>
      <div class="side">
        {view === 'cover' && (
          <div class="controls" key="cover">
            <Title song={song} />
            <RoomChip />
            {tall && <Teaser song={song} />}
            <Progress />
            <Buttons size={tall ? 84 : 68} />
            <Volume />
          </div>
        )}
        {view === 'lyrics' && <Lyrics key="lyrics" song={song} room={tall ? 0.32 : 0.27} />}
        {view === 'queue' && <Queue key="queue" />}
        {tall && view !== 'cover' && <div class="under"><Title song={song} /><Progress inline /><Buttons size={60} /></div>}
      </div>
      <Handle />
    </div>
  )
}
/** Przycisk panelu. Zaznaczony wypełnia się jasnym kolorem okładki. */
const Panel = ({ icon, label, on, action }: { icon: Glyph; label: string; on: boolean; action: () => void }) => <button type="button" class={cx('panel press', on && 'on')} aria-label={label} title={label} aria-pressed={on} onClick={action}><Icon name={icon} size={25} /></button>

function Stacked({ song }: { song: Track }) {
  const view = nav.view.value
  const film = player.video.value
  // Film zajmuje swoje miejsce także nad tekstem i kolejką, bo YouTube nie pozwala go zasłaniać.
  const room4film = film ? 54 + stage(size.value.w, size.value.h, 0, 0).h + 10 : 0
  const from = player.output.value ? `${t('Gra na:')} ${player.output.value}` : player.source.value || song.album ? `${t('Gra z:')} ${player.source.value || song.album}` : ''
  return (
    <div class="stacked">
      <Mood song={song} />
      {!film && <div class={cx('poster', view !== 'cover' && 'gone')}><LivingCover song={song} /></div>}
      {view !== 'cover' && <div class="reader" key={view} style={{ paddingTop: `calc(var(--top) + ${film ? room4film : 34}px)` }}>{view === 'lyrics' ? <Lyrics song={song} room={0.24} /> : <Queue />}</div>}
      <div class="front">
        <Handle />
        {view === 'cover' && (room.value ? <RoomChip /> : from && <p class="from">{from}</p>)}
        <span class="grow" />
        {view === 'cover' ? (
          <div class="controls">
            <Title song={song} />
            <Teaser song={song} />
            <Progress />
            <Buttons size={84} />
            {/* Przy filmie na małym telefonie ważniejsze jest miejsce, a głośność mają przyciski z boku. */}
            {!film && <Volume />}
            <div class="bottom">
              <IconTap icon="lyrics" label={t('Tekst utworu')} size={27} action={() => { nav.view.value = 'lyrics' }} />
              <div class="modes glass frost">
                <Mode icon="shuffle" label={player.shuffled.value ? t('Wyłącz losowanie') : t('Losowo')} on={player.shuffled.value} action={() => player.shuffle()} />
                {sound.nearby.value && <Mode icon="tv" label={t('Odtwarzaj na telewizorze')} on={!!player.output.value} action={() => sound.route()} />}
                <Mode icon={loopIcon()} label={loopLabel()} on={player.loop.value !== 'off'} action={() => player.cycle()} />
              </div>
              <IconTap icon="queue" label={t('Kolejka')} size={27} action={() => { nav.view.value = 'queue' }} />
            </div>
          </div>
        ) : <ControlCard song={song} view={view} />}
      </div>
    </div>
  )
}
const Mode = ({ icon, label, on, action }: { icon: Glyph; label: string; on: boolean; action: () => void }) => <button type="button" class={cx('mode', on && 'on')} aria-label={label} title={label} aria-pressed={on} onClick={action}><Icon name={icon} size={22} /></button>

/** Sterowanie zebrane w jednej karcie pod tekstem lub kolejką. */
function ControlCard({ song, view }: { song: Track; view: 'lyrics' | 'queue' }) {
  const liked = player.likes.value.has(song.url)
  const label = view === 'lyrics' ? t('Ukryj tekst') : t('Ukryj kolejkę')
  return (
    <div class="controlcard glass frost">
      <b>{song.name}</b>
      <span>{player.problem.value || song.artist || t('Nieznany artysta')}</span>
      <Progress inline />
      <div class="buttons" style={{ '--side': '60px' }}>
        <IconTap icon={liked ? 'heartFull' : 'heart'} label={like(song)} size={25} class={cx('little', liked && 'accent')} action={() => player.like(song)} />
        <IconTap icon="rewind" label={t('Poprzedni')} size={40} action={() => player.previous()} />
        <PlayTap size={42} />
        <IconTap icon="forward" label={t('Następny')} size={40} action={() => player.next()} />
        <button type="button" class="hide press" aria-label={label} title={label} onClick={() => { nav.view.value = 'cover' }}><Icon name={view === 'lyrics' ? 'lyrics' : 'queue'} size={24} /></button>
      </div>
    </div>
  )
}
function Title({ song }: { song: Track }) {
  const liked = player.likes.value.has(song.url)
  return (
    <div class="songtitle">
      <div><h2>{song.name}</h2><p>{player.problem.value || song.artist || t('Nieznany artysta')}</p></div>
      <button type="button" class={cx('round glass frost press', liked && 'accent')} aria-label={like(song)} title={like(song)} onClick={() => player.like(song)}><Icon name={liked ? 'heartFull' : 'heart'} size={19} /></button>
      <button type="button" class="round glass frost press" aria-label={t('Więcej opcji')} title={t('Więcej opcji')} onClick={() => { nav.menu.value = { song, list: null, choosing: false } }}><Icon name="more" size={19} /></button>
    </div>
  )
}
const Buttons = ({ size: side }: { size: number }) => (
  <div class="buttons" style={{ '--side': `${side}px` }}>
    <IconTap icon="rewind" label={t('Poprzedni')} size={side * 0.66} action={() => player.previous()} />
    <PlayTap size={side * 0.69} />
    <IconTap icon="forward" label={t('Następny')} size={side * 0.66} action={() => player.next()} />
  </div>
)
const Volume = () => (sound.adjustable ? <div class="volume"><Icon name="quiet" size={19} /><Bar value={player.gain.value} label={t('Głośność')} change={(v) => player.volume(v)} /><Icon name="loud" size={21} /></div> : null)
function Progress({ inline }: { inline?: boolean }) {
  const aim = useSignal<number | null>(null)
  const total = player.total.value
  const part = aim.value ?? (total ? Math.min(1, player.time.value / total) : 0)
  const left = clock(part * total)
  const right = total ? `-${clock(total - part * total)}` : '0:00'
  return (
    <div class={cx('progress', inline && 'inline')}>
      <span>{left}</span>
      <Bar value={part} label={t('Pozycja utworu')} text={`${left} / ${clock(total)}`} disabled={!total} class={inline ? 'thin' : 'thick'} change={(v) => { aim.value = v }} done={(v) => { player.seek(v * total); aim.value = null }} />
      <span>{right}</span>
    </div>
  )
}

const useVerses = (song: Track) => { const source = player.lyrics.value[song.url] ?? ''; return useMemo(() => verses(source), [source]) }
const verseAt = (lines: Verse[], time: number) => lines.findLastIndex((line) => line.seconds !== null && line.seconds <= time + 0.15)
/** Wers, który właśnie leci. Widać go tylko, gdy tekst jest już pobrany. */
function Teaser({ song }: { song: Track }) {
  const line = useVerses(song)
  const at = verseAt(line, player.time.value)
  if (at < 0) return null
  return <button type="button" class="teaser press" aria-label={t('Pokaż tekst')} onClick={() => { nav.view.value = 'lyrics' }}><Icon name="note" size={19} /><span key={at}>{line[at].words}</span><Icon name="next" size={16} /></button>
}

/** room to wysokość, na której stoi śpiewany wers, licząc od góry okna z tekstem. */
function Lyrics({ song, room: height }: { song: Track; room: number }) {
  const lines = useVerses(song)
  const [state, set] = useState<'loading' | 'missing' | 'failed'>('loading')
  const [attempt, again] = useState(0)
  const known = player.total.value > 0
  useEffect(() => {
    // Długość utworu odróżnia właściwą wersję od coverów i remiksów.
    if (lines.length || !known) return
    let live = true
    set('loading')
    findLyrics(song, player.total.peek()).then((found) => { if (found) player.write(song, found); else if (live) set('missing') }, () => { if (live) set('failed') })
    return () => { live = false }
  }, [song.url, attempt, known, lines.length])

  const box = useRef<HTMLDivElement>(null)
  const free = useSignal(false)
  const now = useSignal(-1)
  useSignalEffect(() => { now.value = verseAt(lines, player.time.value) })
  // Po ręcznym przewinięciu tekst wraca do bieżącego wersu dopiero po chwili.
  useEffect(() => {
    const el = box.current
    if (!el) return
    let timer: ReturnType<typeof setTimeout>
    const hold = () => { free.value = true; clearTimeout(timer); timer = setTimeout(() => { free.value = false }, 3500) }
    el.addEventListener('wheel', hold, { passive: true })
    el.addEventListener('touchmove', hold, { passive: true })
    return () => { clearTimeout(timer); el.removeEventListener('wheel', hold); el.removeEventListener('touchmove', hold) }
  }, [lines])
  const at = now.value
  useEffect(() => {
    const el = box.current
    const line = el?.children[at] as HTMLElement | undefined
    if (el && line && !free.value) el.scrollTo({ top: line.offsetTop - el.clientHeight * height, behavior: 'smooth' })
  }, [at, free.value, lines])

  if (!lines.length) {
    return (
      <div class="nolyrics">
        {!known ? <p>{t('Włącz utwór, aby wczytać tekst.')}</p>
          : state === 'loading' ? <Spinner />
            : state === 'failed' ? <><b>{t('Nie udało się pobrać tekstu')}</b><p>{t('Sprawdź połączenie z internetem.')}</p><Pill label={t('Spróbuj ponownie')} strong action={() => again((n) => n + 1)} /></>
              : <><b>{t('Brak tekstu')}</b><p>{t('Nie ma go w bazie LRCLIB.')}</p></>}
      </div>
    )
  }
  const timed = lines.some((line) => line.seconds !== null)
  return (
    <div class={cx('lyrics', timed && 'timed', free.value && 'free')} ref={box}>
      {lines.map((line, i) => {
        const far = at < 0 ? 0 : Math.abs(i - at)
        const seek = line.seconds
        return (
          <button key={i} type="button" class={cx('verse', i === at && 'now', i < at && 'past')} aria-label={line.words} aria-current={i === at || undefined} disabled={seek === null} onClick={() => { if (seek !== null) player.seek(seek) }}
            style={{ '--fog': timed && at >= 0 && far ? `${Math.min(3.6, 0.8 + 0.7 * far)}px` : '0px', '--dim': !timed || !far ? 1 : far === 1 ? 0.62 : 0.42 }}>
            {i === at && seek !== null ? <Sung line={line.raw} from={seek} next={lines[i + 1]?.seconds ?? null} /> : line.words}
          </button>
        )
      })}
    </div>
  )
}
/** Wers, w którym światło przechodzi przez litery. Śpiewane słowo unosi się, a na jego brzegu iskrzy. */
function Sung({ line, from, next }: { line: string; from: number; next: number | null }) {
  const words = useMemo(() => sung(line, from, next), [line, from, next])
  const box = useRef<HTMLSpanElement>(null)
  useEffect(() => {
    let base = { time: player.time.peek(), at: performance.now() }
    let shown = base.time
    let frame = 0
    const stop = player.time.subscribe((time) => { base = { time, at: performance.now() }; if (Math.abs(time - shown) > 1) shown = time })
    const draw = () => {
      // Odtwarzacz podaje czas kilka razy na sekundę, więc między odczytami liczy go zegar. Drobne cofnięcia są pomijane, żeby światło nie drgało.
      if (player.playing.peek()) shown = Math.max(shown, base.time + Math.min(0.6, (performance.now() - base.at) / 1000))
      words.forEach((word, i) => {
        const part = Math.min(1, Math.max(0, (shown + 0.1 - word.from) / (word.to - word.from)))
        const el = box.current?.children[i] as HTMLElement | undefined
        if (el && el.dataset.part !== String(part)) { el.dataset.part = String(part); el.style.setProperty('--p', part.toFixed(3)); el.classList.toggle('lit', part > 0 && part < 1) }
      })
      frame = requestAnimationFrame(draw)
    }
    draw()
    return () => { cancelAnimationFrame(frame); stop() }
  }, [words])
  return <span class="sung" ref={box}>{words.map((word, i) => <span key={i} class="word" aria-hidden="true"><span>{word.text}</span><i /><i /><i />{word.gap && ' '}</span>)}</span>
}

function Queue() {
  const at = player.index.value
  const rest = player.queue.value.slice(at + 1)
  const off = player.loop.value === 'off'
  const Switch = ({ icon, label, on, action }: { icon: Glyph; label: string; on: boolean; action: () => void }) => <button type="button" class={cx('switch press', on && 'on')} aria-label={label} title={label} aria-pressed={on} onClick={action}><Icon name={icon} size={21} /></button>
  return (
    <div class="queue">
      <div class="switches">
        <Switch icon="shuffle" label={player.shuffled.value ? t('Wyłącz losowanie') : t('Losowo')} on={player.shuffled.value} action={() => player.shuffle()} />
        <Switch icon={loopIcon()} label={loopLabel()} on={!off} action={() => player.cycle()} />
        <Switch icon="endless" label={t('Graj dalej podobne')} on={player.flowing.value} action={() => player.setFlow(!player.flowing.value)} />
      </div>
      <h2>{t('Następne')}</h2>
      {!rest.length && <p>{off && player.flowing.value && online(player.current.value) ? t('Zaraz dobiorę podobne utwory.') : off ? t('To ostatni utwór w kolejce.') : t('Dalej kolejka zagra od początku.')}</p>}
      {rest.map((song, i) => (
        <div key={`${song.url}${i}`} class="song">
          <button type="button" class="main" onClick={() => player.jump(at + 1 + i)}><Cover song={song} /><span class="names"><b>{song.name}</b>{song.artist && <small>{song.artist}</small>}</span></button>
          <IconTap icon="close" label={t('Usuń z kolejki')} size={17} action={() => player.dequeue(at + 1 + i)} />
        </div>
      ))}
    </div>
  )
}
