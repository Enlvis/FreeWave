import { useEffect, useLayoutEffect, useRef } from 'preact/hooks'
import { useSignal } from '@preact/signals'
import { adding, addFiles, dropped, pickImage } from '../add'
import { preset } from '../art'
import type { Glyph } from '../glyphs'
import { t } from '../lang'
import { nav, type Kind, type Tab } from '../nav'
import { presetCount } from '../player'
import { sourceOf } from '../sources'
import { catalog, landscape, player, room, size, tube, wide } from '../state'
import { similar } from '../taste'
import { stage, tubeSmall } from '../tube'
import { fresh, hidden, update } from '../update'
import { Cover, cx, Icon, IconTap, Logo, MenuRow, Mood, NameField, PlaylistCover, Sheet, useClosing, useFocus } from './bits'
import { Home } from './home'
import { Library, LibraryPage } from './library'
import { PlayerSheet, PlayTap, roomLine } from './nowplaying'
import { RoomPopup, RoomSky } from './room'
import { Search } from './search'
import { SettingsPopup } from './settings'
import { Welcome } from './welcome'

const tabs: [Tab, string, Glyph][] = [['home', 'Start', 'home'], ['search', 'Przeglądaj', 'browse'], ['library', 'Biblioteka', 'library']]

export function App() {
  // Film stoi poza ekranami, bo przeniesiony w inne miejsce zacząłby się od nowa.
  return <>{!player.language.value ? <Welcome key="first" /> : nav.asking.value ? <Welcome key="genres" only /> : <Shell />}<TubeWindow /></>
}

function Shell() {
  const tab = nav.tab.value
  const page = nav.page.value
  const over = useSignal(false)
  const song = player.current.value
  const root = page.kind === 'root'
  useEffect(() => {
    // Upuszczenie pliku poza aplikacją otworzyłoby go zamiast strony.
    let inside = 0
    const files = (e: DragEvent) => e.dataTransfer?.types.includes('Files')
    const enter = (e: DragEvent) => { if (files(e)) { inside++; over.value = true } }
    const leave = (e: DragEvent) => { if (files(e) && --inside <= 0) { inside = 0; over.value = false } }
    const hold = (e: DragEvent) => { if (files(e)) e.preventDefault() }
    const drop = (e: DragEvent) => { if (!files(e)) return; e.preventDefault(); inside = 0; over.value = false; void dropped(e.dataTransfer!).then((all) => addFiles(player, all)) }
    addEventListener('dragenter', enter); addEventListener('dragleave', leave); addEventListener('dragover', hold); addEventListener('drop', drop)
    return () => { removeEventListener('dragenter', enter); removeEventListener('dragleave', leave); removeEventListener('dragover', hold); removeEventListener('drop', drop) }
  }, [])
  return (
    <div class={cx('shell', wide.value && 'railed', song && 'loaded')}>
      {/* Pod otwartym oknem nic nie da się zaznaczyć klawiaturą. */}
      <div class="behind" inert={nav.player.value || nav.menu.value !== null || nav.dressing.value !== null || nav.popup.value !== null || !!nav.embed.value}>
        <main key={`${tab}/${nav.depth.value}/${page.kind}/${page.key}`} class={cx('page', nav.way, root && tab === 'home' && 'full')}>
          {!root ? <LibraryPage /> : tab === 'home' ? <Home /> : tab === 'library' ? <Library /> : <Search />}
        </main>
        <div class="floor" />
        {wide.value ? (
          <>
            {song && !(tab === 'home' && root) && <div class="railmood"><Mood song={song} /></div>}
            <Sidebar />
            {song && <div class="dock"><Mini /></div>}
          </>
        ) : <BottomBar />}
        <UpdatePill />
      </div>
      <p class={cx('toast glass', adding.value && 'on')} role="status">{adding.value}</p>
      {over.value && <div class="dropzone"><Icon name="note" size={54} /><b>{t('Upuść muzykę tutaj')}</b></div>}
      <PlayerSheet />
      <SongMenu />
      <CoverMenu />
      <Popups />
      <Embed />
      <RoomSky />
    </div>
  )
}

/** Pływający pasek. Przy przewijaniu zwija się do ikony, a miniodtwarzacz zjeżdża obok niej. */
function BottomBar() {
  const song = player.current.value
  const folded = nav.compact.value && song !== null
  const at = tabs.findIndex(([tab]) => tab === nav.tab.value)
  return (
    <div class={cx('bottombar', folded && 'folded')}>
      {song && <Mini />}
      <nav class="tabs glass">
        <div class="cells" inert={folded}>
          <i style={{ transform: `translateX(${at * 100}%)` }} />
          {tabs.map(([tab, label, icon]) => <button key={tab} type="button" class={cx(nav.tab.value === tab && 'on')} aria-current={nav.tab.value === tab ? 'page' : undefined} onClick={() => nav.choose(tab)}><Icon name={icon} size={25} />{t(label)}</button>)}
        </div>
        <button type="button" class="unfold" inert={!folded} aria-label={t('Pokaż zakładki')} onClick={() => { nav.compact.value = false }}><Icon name={tabs[at][2]} size={26} /></button>
      </nav>
    </div>
  )
}
function Mini() {
  const song = player.current.value!
  const under = player.problem.value || roomLine() || song.artist
  const open = () => { nav.view.value = 'cover'; nav.player.value = true }
  return (
    <div class="mini glass">
      <button type="button" class="main" aria-label={`${t('Otwórz odtwarzacz')}: ${song.name}`} onClick={open}><Cover song={song} /><span class="names"><b>{song.name}</b>{under && <small class={cx(player.failed.value && 'accent')}>{under}</small>}</span></button>
      <PlayTap size={25} />
      <IconTap icon="forward" label={t('Następny')} size={27} class="skip" action={() => player.next()} />
    </div>
  )
}

/** Szklany panel z całą nawigacją: zakładki, biblioteka, playlisty i ustawienia. */
function Sidebar() {
  const page = nav.page.value
  const shelf: [Kind, string, Glyph][] = [['songs', 'Utwory', 'note'], ['liked', 'Ulubione', 'heart'], ['albums', 'Albumy', 'album'], ['artists', 'Artyści', 'artist']]
  const Entry = ({ icon, label, on, action }: { icon: Glyph; label: string; on: boolean; action: () => void }) => <button type="button" class={cx('press', on && 'on')} aria-current={on ? 'page' : undefined} onClick={action}><Icon name={icon} size={22} /><span>{label}</span></button>
  return (
    <aside class="sidebar glass">
      <header><Logo size={40} class="logo" />FreeWave</header>
      <nav class="scroll">
        {tabs.map(([tab, label, icon]) => <Entry key={tab} icon={icon} label={t(label)} on={nav.tab.value === tab && page.kind === 'root'} action={() => nav.choose(tab)} />)}
        <Entry icon="people" label={room.value?.code ?? t('Słuchaj razem')} on={nav.popup.value === 'room'} action={() => { nav.popup.value = 'room' }} />
        <h2>{t('Biblioteka')}</h2>
        {shelf.map(([kind, label, icon]) => <Entry key={kind} icon={icon} label={t(label)} on={page.kind === kind} action={() => nav.jump(kind)} />)}
        <h2>{t('Playlisty')}</h2>
        <Entry icon="playlist" label={t('Wszystkie')} on={page.kind === 'playlists'} action={() => nav.jump('playlists')} />
        {player.playlists.value.map((list) => <button key={list.name} type="button" class={cx('press', page.kind === 'list' && page.key === list.name && 'on')} onClick={() => nav.jump('list', list.name)}><PlaylistCover list={list} /><span>{list.name}</span></button>)}
      </nav>
      <Entry icon="gear" label={t('Ustawienia')} on={['settings', 'privacy', 'terms'].includes(page.kind)} action={() => { if (page.kind !== 'settings') nav.open('settings') }} />
    </aside>
  )
}

/** Szklana kapsuła z nową wersją. Znika po zamknięciu do następnego uruchomienia. W Ustawieniach aktualizacja ma własny wiersz. */
function UpdatePill() {
  if (!fresh.value || hidden.value || nav.page.value.kind === 'settings') return null
  return <div class="updatepill glass"><Logo size={38} class="logo" /><b>{t('Nowa wersja')}</b><button type="button" class="chip on press" onClick={update}>{t('Zaktualizuj')}</button><IconTap icon="close" label={t('Zamknij')} size={16} class="muted" action={() => { hidden.value = true }} /></div>
}

function SongMenu() {
  const naming = useSignal(false)
  const close = () => { nav.menu.value = null }
  const menu = nav.menu.value
  useLayoutEffect(() => { naming.value = false }, [menu])
  return (
    <Sheet value={menu} close={close} label={t('Więcej opcji')}>
      {({ song, list, choosing }) => {
        const done = (action: () => void) => () => { action(); close() }
        const source = sourceOf(song.url)
        const liked = player.likes.value.has(song.url)
        return (
          <>
            <header class="menuhead"><Cover song={song} /><span class="names"><b>{song.name}</b><small>{song.artist || t('Nieznany artysta')}</small></span></header>
            {choosing ? (
              <>
                {naming.value ? <NameField hint={t('Nazwa playlisty')} done={(name) => { if (player.create(name)) done(() => player.put(name.trim(), song))() }} /> : <MenuRow icon="plus" label={t('Nowa playlista')} strong action={() => { naming.value = true }} />}
                {player.playlists.value.map((p) => <MenuRow key={p.name} icon="playlist" label={p.name} action={done(() => player.put(p.name, song))} />)}
              </>
            ) : (
              <>
                <MenuRow icon={liked ? 'heartFull' : 'heart'} label={liked ? t('Usuń z ulubionych') : t('Dodaj do ulubionych')} action={done(() => player.like(song))} />
                <MenuRow icon="playNext" label={t('Odtwórz jako następny')} action={done(() => player.playNext(song))} />
                <MenuRow icon="shuffle" label={t('Graj podobne')} action={done(() => {
                  // Utwór rusza od razu, a podobne dochodzą do kolejki, bo Safari gra tylko w odpowiedzi na dotknięcie.
                  player.play([song], song, { from: song.name })
                  void similar(catalog, song, player.taste.peek(), player.now(), new Set([song.url]), 30).then((more) => { if (player.current.peek()?.url === song.url && player.queue.peek().length === 1) for (const one of more) player.enqueue(one) })
                })} />
                <MenuRow icon="queue" label={t('Dodaj na koniec kolejki')} action={done(() => player.enqueue(song))} />
                <MenuRow icon="playlist" label={t('Dodaj do playlisty')} action={() => { nav.menu.value = { song, list, choosing: true } }} />
                {list !== null && <MenuRow icon="close" label={t('Usuń z tej playlisty')} action={done(() => player.take(list, song))} />}
                {source && song.link && <MenuRow icon="link" label={`${t('Otwórz w')} ${source.label}`} action={done(() => { open(song.link, '_blank', 'noopener,noreferrer') })} />}
                {player.owns(song) ? <MenuRow icon="trash" label={t('Usuń z biblioteki')} strong action={done(() => player.remove(song))} /> : <MenuRow icon="plus" label={t('Dodaj do biblioteki')} strong action={done(() => player.add([song]))} />}
              </>
            )}
          </>
        )
      }}
    </Sheet>
  )
}
function CoverMenu() {
  const close = () => { nav.dressing.value = null }
  return (
    <Sheet value={nav.dressing.value} close={close} label={t('Okładka playlisty')}>
      {(name) => {
        const list = player.playlists.value.find((p) => p.name === name)
        const choose = (cover: string) => { player.dress(name, cover); close() }
        return (
          <>
            <h2 class="sheettitle">{t('Okładka playlisty')}</h2>
            <div class="presets">{Array.from({ length: presetCount }, (_, i) => <button key={i} type="button" class={cx('press', list?.cover === `set:${i}` && 'on')} aria-pressed={list?.cover === `set:${i}`} aria-label={`${t('Okładka')} ${i + 1}`} onClick={() => choose(`set:${i}`)}><img src={preset(i)} alt="" /></button>)}</div>
            <MenuRow icon="image" label={t('Wgraj własną')} strong action={() => pickImage((file) => choose(`own:${file}`))} />
            {list && list.urls.length > 0 && <MenuRow icon="album" label={t('Użyj okładki pierwszego utworu')} action={() => choose('')} />}
          </>
        )
      }}
    </Sheet>
  )
}

/** Okna z płynnego szkła na środku ekranu: ustawienia i pokój. */
function Popups() {
  const [name, open] = useClosing(nav.popup.value, 180)
  const ref = useFocus(name !== null)
  const close = () => { nav.popup.value = null }
  if (!name) return null
  return (
    <div class={cx('veil', !open && 'leaving')} onClick={close}>
      <div class="popup glass" role="dialog" aria-modal="true" tabIndex={-1} ref={ref} onClick={(event) => event.stopPropagation()}>{name === 'room' ? <RoomPopup close={close} /> : <SettingsPopup name={name} close={close} />}</div>
    </div>
  )
}
/** Oficjalny odtwarzacz SoundCloud. Gra poza kolejką i milknie po zamknięciu okna. */
function Embed() {
  const address = nav.embed.value
  if (!address) return null
  const close = () => { nav.embed.value = '' }
  return <div class="veil" onClick={close}><div class="popup glass embed" role="dialog" aria-modal="true" aria-label="SoundCloud" onClick={(event) => event.stopPropagation()}><header class="popuptitle"><h2>SoundCloud</h2><button type="button" class="closer press" aria-label={t('Zamknij')} onClick={close}><Icon name="close" size={16} /></button></header><iframe src={address} title="SoundCloud" allow="autoplay; encrypted-media" /></div></div>
}

/** Okno filmu: duże w otwartym odtwarzaczu, a poza nim najmniejsze dozwolone, w rogu. Jest nad wszystkim, żeby nic go nie zasłoniło. */
function TubeWindow() {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => { ref.current!.append(tube.box) }, [])
  const { w, h, top, left, right, bottom } = size.value
  const sheet = nav.menu.value !== null || nav.popup.value !== null || nav.dressing.value !== null
  const open = nav.player.value
  const full = open && !sheet
  const at = stage(w, h, top, left)
  // Panele wysuwają się od dołu, więc okienko ucieka wtedy do góry.
  const box = full ? at : { x: w - right - tubeSmall - 12, y: sheet || open ? top + 8 : h - bottom - tubeSmall - (wide.value ? 90 : 150), w: tubeSmall, h: tubeSmall }
  return <div ref={ref} class={cx('tubewindow', player.video.value && 'on', full && !landscape.value && 'edge')} style={{ left: `${box.x}px`, top: `${box.y}px`, width: `${box.w}px`, height: `${box.h}px` }} />
}

/** Skróty klawiszowe. Spacja i strzałki sterują muzyką tylko wtedy, gdy nikt nie pisze w polu tekstowym. */
export function shortcuts() {
  addEventListener('keydown', (event) => {
    const el = event.target as HTMLElement
    const writing = el.matches?.('input, textarea')
    const command = event.ctrlKey || event.metaKey
    const free = !writing && player.current.peek() !== null
    if (event.key === 'Escape' && nav.canGoBack.peek()) nav.back()
    else if (command && !event.shiftKey && event.key.toLowerCase() === 'f' && player.language.peek()) { nav.player.value = false; nav.search() }
    else if (event.key === ' ' && free && !command && !el.matches?.('button, a, [role=slider]')) player.toggle()
    else if (command && event.key === 'ArrowRight' && free) player.next()
    else if (command && event.key === 'ArrowLeft' && free) player.previous()
    else return
    event.preventDefault()
  })
}
