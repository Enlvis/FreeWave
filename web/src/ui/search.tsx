import type { ComponentChildren } from 'preact'
import { useEffect, useRef, useState } from 'preact/hooks'
import { brands, glyphs, marks, type Brand, type Glyph } from '../glyphs'
import { songCount, t } from '../lang'
import { nav } from '../nav'
import { albumsFrom, Archive, Audius, discKey, findVideos, genres, Jamendo, moods, soundCloudPlayer, tubeTrack, validHost, validKey, youtubeId, type Disc, type Source } from '../sources'
import { catalog, player, wide, columns } from '../state'
import type { Track } from '../track'
import { cx, GlassTap, GroupRow, Heading, Icon, IconTap, Picture, Pill, Row, Screen, SongRow, useFetch, Waiting, type Fetch } from './bits'

/** Barwy gatunków, w kolejności z moods: jasna strona i cień. */
export const glows = [['#FF7AC0', '#E0106E'], ['#FFB35C', '#E0521C'], ['#FF7A6B', '#B8142E'], ['#5CE1FF', '#1766E0'], ['#B6F26B', '#1E9A5A'], ['#E28CFF', '#7A22D6'], ['#FFD69A', '#B9683A'], ['#8CA0FF', '#3A2BD0'], ['#FFE27A', '#DE8A12'], ['#FFA27A', '#9C2F6B'], ['#B9C3D6', '#4B566E'], ['#8CF5DC', '#127F92'], ['#F4D9FF', '#8F63C9']]
export const Mark = ({ index, class: cls }: { index: number; class?: string }) => <svg class={cls} viewBox="0 0 24 24" aria-hidden="true"><path d={marks[index]} fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" /></svg>

function Field() {
  const ref = useRef<HTMLInputElement>(null)
  useEffect(() => { if (nav.typing) { nav.typing = false; ref.current?.focus() } })
  const query = nav.query.value
  return (
    <form class="searchfield" role="search" onSubmit={(event) => { event.preventDefault(); ref.current?.blur() }}>
      <Icon name="search" size={20} class="muted" />
      <input ref={ref} type="search" value={query} placeholder={t('Utwór, artysta lub link YouTube')} aria-label={t('Szukaj muzyki')} enterkeyhint="search" autocomplete="off" autocorrect="off" spellcheck={false} onInput={(event) => { nav.query.value = event.currentTarget.value }} />
      {query && <IconTap icon="close" label={t('Wyczyść')} size={18} class="muted" action={() => { nav.query.value = ''; ref.current?.focus() }} />}
    </form>
  )
}

function LinkRow({ icon, title, info, href, action }: { icon: Glyph | Brand; title: string; info?: string; href?: string; action?: () => void }) {
  const color = icon in glyphs ? undefined : brands[icon as Brand].color
  const inside = <><span class="badge" style={{ background: color }}><Icon name={icon} size={color ? 26 : 20} /></span><span class="names"><b>{title}</b>{info && <small>{info}</small>}</span></>
  return href ? <a class="group" href={href} target="_blank" rel="noopener noreferrer">{inside}</a> : <button type="button" class="group" onClick={action}>{inside}</button>
}

/** Wyniki z jednego serwisu. Na liście wszystkich widać tylko kilka pierwszych, a pusty serwis nie zajmuje miejsca. */
function Results<T>({ found, title, single, row }: { found: Fetch<T[]>; title: string; single: boolean; row: (one: T, all: T[]) => ComponentChildren }) {
  const all = found.value ?? []
  if (!single && found.value && !all.length) return null
  return <><Heading label={title} more={!single && all.length > 4 ? () => { nav.filter.value = title } : undefined} />{all.length ? (single ? all : all.slice(0, 4)).map((one) => row(one, all)) : <Waiting fetch={found} empty={t('Brak wyników')} />}</>
}
function Found({ source, query, single, load }: { source: Source; query: string; single: boolean; load: () => Promise<Track[]> }) {
  return <Results found={useFetch(`${source.id}:${query}`, load)} title={source.label} single={single} row={(song, all) => <SongRow key={song.url} song={song} action={() => player.play(all, song, { from: source.label })} />} />
}
function Albums({ query, single }: { query: string; single: boolean }) {
  return <Results found={useFetch(`archive:${query}`, () => catalog.archive(query))} title={Archive.label} single={single} row={(disc) => <GroupRow key={disc.id} cover={<Picture url={disc.art} name={disc.title} />} name={disc.title} info={disc.artist || 'Album'} action={() => nav.open('online', discKey(disc))} />} />
}
/** Albumy z serwisu jako okładki przewijane w bok. */
function Discs({ source, query, load }: { source: Source; query: string; load: () => Promise<Disc[]> }) {
  const all = useFetch(`${source.id}-albums:${query}`, load).value ?? []
  if (!all.length) return null
  return (
    <>
      <Heading label={albumsFrom(source)} />
      <Row>{all.map((disc) => <button key={disc.id} type="button" class="tile small press" onClick={() => nav.open('online', discKey(disc))}><Picture url={disc.art} name={disc.title} /><b class="name">{disc.title}</b><small>{[disc.artist, disc.count > 0 && songCount(disc.count)].filter(Boolean).join(', ')}</small></button>)}</Row>
    </>
  )
}
function Videos({ query }: { query: string }) {
  const host = player.host.value
  const ready = validHost(host)
  const found = useFetch(ready ? `youtube:${host}:${query}` : '', async () => (await findVideos(host, query)).map((v) => tubeTrack(v.id, v.title, v.channel)))
  const note = !ready ? '' : found.failed ? t('Serwer Invidious nie odpowiedział. Sprawdź adres w Ustawieniach.') : !found.value ? t('Szukam w YouTube…') : found.value.length ? '' : t('Brak wyników w YouTube.')
  return (
    <>
      <Heading label={t('YouTube i Spotify')} />
      {found.value?.map((song, _, all) => <SongRow key={song.url} song={song} action={() => player.play(all, song, { from: 'YouTube' })} />)}
      {note && <p class="under">{note}</p>}
      <LinkRow icon="youtube" title={t('Szukaj w YouTube')} info={t('Otwiera YouTube. Skopiowany link zagra tutaj')} href={`https://www.youtube.com/results?search_query=${encodeURIComponent(query)}`} />
    </>
  )
}
/** Link YouTube wklejony w pole wyszukiwania. */
function Film({ id }: { id: string }) {
  const found = useFetch(`film:${id}`, () => catalog.tube(id))
  // Bez opisu film i tak zagra, a jego nazwę podpowie potem odtwarzacz.
  const song = player.resolve([`yt:${id}`])[0] ?? found.value ?? (found.failed ? tubeTrack(id, 'YouTube', '') : null)
  if (!song) return <Waiting fetch={found} empty="" />
  const play = () => player.play([song], song, { from: 'YouTube' })
  return (
    <>
      <SongRow song={song} action={play} />
      <div class="playbuttons"><Pill label={t('Odtwórz')} icon="play" strong action={play} /><Pill label={t('Do kolejki')} icon="queue" action={() => player.enqueue(song)} /></div>
      <p class="under">{t('Film gra w oficjalnym odtwarzaczu YouTube, który musi być widoczny. Po wyjściu z aplikacji muzyka się zatrzyma.')}</p>
    </>
  )
}

function Genres() {
  return (
    <>
      <Heading label={t('Gatunki')} />
      <div class="genres" style={{ gridTemplateColumns: `repeat(${wide.value ? Math.min(4, columns.value) : 2}, 1fr)` }}>
        {genres.map((genre) => {
          const index = Math.max(0, moods.findIndex((m) => m.audius === genre.audius))
          return <button key={genre.label} type="button" class="genre press" style={{ background: `linear-gradient(135deg, ${glows[index].join()})` }} onClick={() => nav.open('genre', genre.label)}><Mark index={index} /><b>{t(genre.label)}</b></button>
        })}
      </div>
    </>
  )
}
const filters = ['', 'Biblioteka', Audius.label, Archive.label, Jamendo.label, 'YouTube']

export function Search() {
  const query = nav.query.value.trim()
  const film = query.includes('youtu') ? youtubeId(query) : null
  const cloud = soundCloudPlayer(query)
  // Serwisy pytamy dopiero, gdy użytkownik przestanie pisać.
  const [asked, ask] = useState(query)
  useEffect(() => { const timer = setTimeout(() => ask(query), 450); return () => clearTimeout(timer) }, [query])
  const ready = asked.length >= 2 && query.length >= 2 ? asked : ''
  const filter = nav.filter.value
  const single = filter !== ''
  const shows = (name: string) => !single || filter === name
  const low = query.toLowerCase()
  const mine = query ? player.newest.value.filter((s) => [s.name, s.artist, s.album].some((text) => text.toLowerCase().includes(low))) : []
  const key = player.jamendo.value
  const open = validKey(key)
  return (
    <Screen title={t('Przeglądaj')} actions={!wide.value && <GlassTap icon="gear" label={t('Ustawienia')} action={() => nav.open('settings')} />}>
      <Field />
      {!query ? <Genres /> : film ? <Film id={film} /> : cloud ? (
        <div class="card link">
          <h2>{t('Link z')} SoundCloud</h2>
          <p>{t('Zagra w oknie z oficjalnym odtwarzaczem SoundCloud, poza kolejką.')}</p>
          <Pill label={t('Odtwórz')} icon="play" strong action={() => { nav.embed.value = cloud }} />
        </div>
      ) : (
        <>
          <Row class="filters">{filters.map((name) => <button key={name} type="button" class={cx('chip press', filter === name && 'on')} aria-pressed={filter === name} onClick={() => { nav.filter.value = name }}>{t(name || 'Wszystko')}</button>)}</Row>
          {shows('Biblioteka') && (mine.length > 0 ? (
            <><Heading label={t('W Twojej bibliotece')} />{(single ? mine : mine.slice(0, 4)).map((song) => <SongRow key={song.url} song={song} action={() => player.play(mine, song, { from: t('Wyniki wyszukiwania') })} />)}</>
          ) : single && <p class="under">{t('Nie masz takiego utworu.')}</p>)}
          {ready && (
            <>
              {filter === Audius.label && <Discs source={Audius} query={ready} load={() => catalog.audiusAlbums(ready)} />}
              {shows(Audius.label) && <Found source={Audius} query={ready} single={single} load={() => catalog.audius(ready)} />}
              {!single && <Discs source={Audius} query={ready} load={() => catalog.audiusAlbums(ready)} />}
              {filter === Jamendo.label && open && <Discs source={Jamendo} query={ready} load={() => catalog.jamendoAlbums(ready, key)} />}
              {shows(Jamendo.label) && open && <Found source={Jamendo} query={ready} single={single} load={() => catalog.jamendo(ready, key)} />}
              {!single && open && <Discs source={Jamendo} query={ready} load={() => catalog.jamendoAlbums(ready, key)} />}
              {shows(Archive.label) && <Albums query={ready} single={single} />}
            </>
          )}
          {filter === Jamendo.label && !open && <LinkRow icon="link" title={t('Podłącz Jamendo')} info={t('Wklej darmowy klucz w Ustawieniach')} action={() => { nav.popup.value = 'jamendo' }} />}
          {shows('YouTube') && <Videos query={ready || query} />}
          {!single && <LinkRow icon="spotify" title={t('Szukaj w Spotify')} info={t('Otwiera Spotify')} href={`https://open.spotify.com/search/${encodeURIComponent(query)}`} />}
        </>
      )}
    </Screen>
  )
}
