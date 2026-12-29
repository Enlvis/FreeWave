import { useSignal } from '@preact/signals'
import type { ComponentChildren } from 'preact'
import { addMusic } from '../add'
import type { Glyph } from '../glyphs'
import { english, songCount, t } from '../lang'
import { privacy, terms } from '../legal'
import { nav } from '../nav'
import { genres, type Album } from '../sources'
import { catalog, columns, player, room, wide } from '../state'
import type { Track } from '../track'
import { Cover, Empty, GlassTap, group, GroupRow, Heading, Icon, NameField, Pill, PlayButtons, PlaylistCover, Screen, Songs, Tile, useFetch, Waiting } from './bits'
import { Settings } from './settings'

const Line = ({ icon, label, count, action }: { icon: Glyph; label: string; count: number; action: () => void }) => (
  <button type="button" class="line" onClick={action}><Icon name={icon} size={25} class="accent" /><span>{label}</span>{count > 0 && <small>{count}</small>}<Icon name="next" size={18} class="muted" /></button>
)
const Tiles = ({ children }: { children: ComponentChildren }) => <div class="tiles" style={{ gridTemplateColumns: `repeat(${columns.value}, minmax(0, 1fr))` }}>{children}</div>
const names = (key: (s: Track) => string) => new Set(player.songs.value.map(key).filter(Boolean)).size

export function Library() {
  const newest = player.newest.value
  return (
    <Screen title={t('Biblioteka')} actions={<><GlassTap icon="plus" label={t('Dodaj muzykę')} action={() => addMusic(player)} />{!wide.value && <GlassTap icon="gear" label={t('Ustawienia')} action={() => nav.open('settings')} />}</>}>
      {/* Na tablecie te same skróty stoją już w panelu bocznym. */}
      {!wide.value && (
        <nav>
          <Line icon="people" label={room.value ? `${t('Pokój')} ${room.value.code}` : t('Słuchaj razem')} count={room.value?.people.value.length ?? 0} action={() => { nav.popup.value = 'room' }} />
          <Line icon="playlist" label={t('Playlisty')} count={player.playlists.value.length} action={() => nav.open('playlists')} />
          <Line icon="artist" label={t('Artyści')} count={names((s) => s.artist)} action={() => nav.open('artists')} />
          <Line icon="album" label={t('Albumy')} count={names((s) => s.album)} action={() => nav.open('albums')} />
          <Line icon="note" label={t('Utwory')} count={newest.length} action={() => nav.open('songs')} />
          <Line icon="heart" label={t('Ulubione')} count={player.likes.value.size} action={() => nav.open('liked')} />
        </nav>
      )}
      {newest.length ? (
        <><Heading label={t('Ostatnio dodane')} /><Tiles>{newest.map((song) => <Tile key={song.url} song={song} action={() => player.play(newest, song, { from: t('Biblioteka') })} />)}</Tiles></>
      ) : (
        <Empty title={t('Tu pojawi się Twoja muzyka')} text={t('Zacznij od dodania plików z urządzenia.')}><Pill label={t('Dodaj muzykę')} icon="plus" strong action={() => addMusic(player)} /></Empty>
      )}
    </Screen>
  )
}

const artists = (songs: Track[]) => { const all = [...new Set(songs.map((s) => s.artist).filter(Boolean))]; return all.length > 2 ? t('Różni artyści') : all.join(', ') }
const byName = (all: [string, Track[]][]) => all.sort((a, b) => a[0].localeCompare(b[0], 'pl'))

function SongList({ title, songs, empty, hint }: { title: string; songs: Track[]; empty: string; hint: string }) {
  return <Screen title={title} back>{songs.length ? <><PlayButtons songs={songs} from={title} /><Songs songs={songs} from={title} /></> : <Empty title={empty} text={hint} />}</Screen>
}

/** Strona albumu lub playlisty z dużą okładką. */
function Collection({ title, songs, list = null, note }: { title: string; songs: Track[]; list?: string | null; note?: string }) {
  const asking = useSignal(false)
  const own = player.playlists.value.find((p) => p.name === list)
  const by = list !== null ? t('Playlista') : artists(songs)
  return (
    <Screen title={title} back large={false} actions={own && <><GlassTap icon="image" label={t('Zmień okładkę')} action={() => { nav.dressing.value = own.name }} /><GlassTap icon="trash" label={t('Usuń playlistę')} action={() => { asking.value = true }} /></>}>
      <div class="collection">
        {own ? <PlaylistCover list={own} /> : songs[0] && <Cover song={songs[0]} big />}
        <div>
          <h1>{title}</h1>
          <p>{wide.value ? [by, songCount(songs.length)].filter(Boolean).join(', ') : by}</p>
          {songs.length > 0 && <PlayButtons songs={songs} from={title} />}
        </div>
      </div>
      {asking.value && (
        <div class="card ask">
          <p>{t('Usunąć tę playlistę? Utwory zostaną w bibliotece.')}</p>
          <Pill label={t('Usuń')} strong action={() => { nav.back(); player.delete(title) }} />
          <Pill label={t('Anuluj')} action={() => { asking.value = false }} />
        </div>
      )}
      {songs.length ? <Songs songs={songs} from={title} numbered={list === null} list={list} note={note} /> : <Empty title={t('Pusta playlista')} text={t('Dodaj utwory z menu z trzema kropkami przy tytule.')} />}
    </Screen>
  )
}

function Playlists() {
  const naming = useSignal(false)
  return (
    <Screen title={t('Playlisty')} back actions={<GlassTap icon={naming.value ? 'close' : 'plus'} label={naming.value ? t('Anuluj') : t('Nowa playlista')} action={() => { naming.value = !naming.value }} />}>
      {naming.value && <NameField hint={t('Nazwa playlisty')} done={(name) => { if (player.create(name)) naming.value = false }} />}
      {!player.playlists.value.length && !naming.value && <Empty title={t('Brak playlist')} text={t('Utwórz pierwszą przyciskiem plus u góry.')} />}
      {player.playlists.value.map((p) => <GroupRow key={p.name} cover={<PlaylistCover list={p} />} name={p.name} info={songCount(player.resolve(p.urls).length)} action={() => nav.open('list', p.name)} />)}
    </Screen>
  )
}

/** Popularne utwory z Audius, wszystkie albo z jednego gatunku. */
function GenrePage({ name }: { name: string }) {
  const genre = genres.find((g) => g.label === name)
  const title = t(genre?.label ?? 'Popularne')
  const found = useFetch(`trending:${genre?.audius ?? ''}`, () => catalog.trending(genre?.audius))
  const songs = found.value ?? []
  const from = `${title}, Audius`
  return (
    <Screen title={title} back>
      {songs.length ? <><p class="under">{t('Najczęściej słuchane w tym tygodniu na Audius')}</p><PlayButtons songs={songs} from={from} /><Songs songs={songs} from={from} /></> : <Waiting fetch={found} empty={t('Nic tu teraz nie ma')} />}
    </Screen>
  )
}
function Online({ address }: { address: string }) {
  const found = useFetch<Album>(`album:${address}`, () => catalog.album(address, player.jamendo.peek()))
  if (!found.value?.[1].length) return <Screen title="Album" back><Waiting fetch={found} empty={t('Tego albumu nie da się teraz odtworzyć.')} /></Screen>
  const [disc, songs] = found.value
  return <Collection title={disc.title} songs={songs} note={(english.value ? ' from ' : ' z ') + disc.source.label} />
}
const Reading = ({ title, parts }: { title: string; parts: [string, string][] }) => <Screen title={title} back>{parts.map(([head, text]) => <section key={head} class="reading"><h2>{head}</h2><p>{text}</p></section>)}</Screen>

export function LibraryPage() {
  const { kind, key } = nav.page.value
  const newest = player.newest.value
  switch (kind) {
    case 'songs': return <SongList title={t('Utwory')} songs={newest} empty={t('Brak utworów')} hint={t('Dodaj muzykę przyciskiem plus w Bibliotece.')} />
    case 'liked': return <SongList title={t('Ulubione')} songs={player.liked.value} empty={t('Brak ulubionych')} hint={t('Dotknij serca w odtwarzaczu, a utwór pojawi się tutaj.')} />
    case 'artist': return <SongList title={key} songs={newest.filter((s) => s.artist === key)} empty={t('Brak utworów')} hint={t('Ten artysta nie ma już utworów w bibliotece.')} />
    case 'artists': {
      const all = byName(group(player.songs.value, (s) => s.artist))
      return <Screen title={t('Artyści')} back>{all.length ? all.map(([name, songs]) => <GroupRow key={name} cover={<Cover song={songs[0]} class="circle" />} name={name} info={songCount(songs.length)} action={() => nav.open('artist', name)} />) : <Empty title={t('Brak artystów')} text={t('Pojawią się, gdy dodasz pliki z zapisanym wykonawcą.')} />}</Screen>
    }
    case 'albums': {
      const all = byName(group(player.songs.value, (s) => s.album))
      return <Screen title={t('Albumy')} back>{all.length ? <Tiles>{all.map(([name, songs]) => <button key={name} type="button" class="tile press" onClick={() => nav.open('album', name)}><Cover song={songs[0]} /><b class="name">{name}</b><small>{artists(songs)}</small></button>)}</Tiles> : <Empty title={t('Brak albumów')} text={t('Pojawią się, gdy dodasz pliki z zapisaną nazwą albumu.')} />}</Screen>
    }
    case 'album': return <Collection title={key} songs={player.songs.value.filter((s) => s.album === key)} />
    case 'list': return <Collection title={key} songs={player.resolve(player.playlists.value.find((p) => p.name === key)?.urls ?? [])} list={key} />
    case 'playlists': return <Playlists />
    case 'settings': return <Settings />
    case 'genre': return <GenrePage name={key} />
    case 'online': return <Online address={key} />
    case 'privacy': return <Reading title={t('Polityka prywatności')} parts={privacy()} />
    case 'terms': return <Reading title={t('Regulamin')} parts={terms()} />
    case 'root': return null
  }
}
