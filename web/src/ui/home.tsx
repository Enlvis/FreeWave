import { useSignal } from '@preact/signals'
import type { ComponentChildren } from 'preact'
import { useLayoutEffect, useRef } from 'preact/hooks'
import { addMusic } from '../add'
import { songCount, t } from '../lang'
import { nav } from '../nav'
import { catalog, player, wide } from '../state'
import { day, forYou } from '../taste'
import type { Track } from '../track'
import { Cover, cx, group, Heading, Icon, Logo, Mood, Pill, PlaylistCover, Row, Shelf, useFetch, useScroll } from './bits'

/** Jedna plansza dużego baneru na Starcie. */
interface Spot { title: string; button: string; songs: Track[]; open: () => void }

function spots(popular: Track[], mine: Track[], recent: Track[]): Spot[] {
  const out: Spot[] = []
  const liked = player.liked.value
  if (mine.length >= 8) out.push({ title: t('Miks dla Ciebie'), button: t('Odtwórz'), songs: mine, open: () => player.play(mine, null, { from: t('Miks dla Ciebie') }) })
  const hits: Spot = { title: t('Popularne w tym tygodniu'), button: t('Odtwórz'), songs: popular, open: () => player.play(popular, null, { from: t('Popularne, Audius') }) }
  if (!player.songs.value.length) return popular.length ? [...out, hits] : out
  const mix = liked.length >= 3 ? liked : player.newest.value
  out.push({ title: liked.length >= 3 ? t('Ulubione w nowej kolejności') : t('Cała biblioteka w nowej kolejności'), button: t('Odtwórz'), songs: mix, open: () => player.play(mix, null, { shuffle: true, from: t('Twój miks') }) })
  const list = player.playlists.value.findLast((p) => player.resolve(p.urls).length)
  if (list) out.push({ title: list.name, button: t('Otwórz'), songs: player.resolve(list.urls), open: () => nav.open('list', list.name) })
  if (recent[0]) out.push({ title: recent[0].name, button: t('Słuchaj dalej'), songs: recent, open: () => player.play(recent, recent[0], { from: t('Ostatnio słuchane') }) })
  if (popular.length) out.push(hits)
  return out
}
function stack(songs: Track[]) {
  const seen = new Set<string>()
  const albums = songs.filter((s) => !seen.has(s.album || s.url) && seen.add(s.album || s.url))
  return [...new Map([...albums, ...songs, ...player.newest.value].map((s) => [s.url, s])).values()].slice(0, 4)
}

/** Baner ze stosem okładek. Tło bierze kolory z pierwszej z nich. */
function Hero({ all }: { all: Spot[] }) {
  const pager = useRef<HTMLDivElement>(null)
  const at = useSignal(0)
  const slide = () => {
    const el = pager.current!
    const place = el.scrollLeft / el.clientWidth
    at.value = Math.round(place)
    // Dalsze okładki wolniej jadą z palcem, więc stos ma głębię.
    ;[...el.children].forEach((page, i) => (page as HTMLElement).style.setProperty('--away', String(i - place)))
  }
  useLayoutEffect(slide, [all.length])
  return (
    <section class="hero">
      <Row class="pages" box={pager} scrolled={slide}>
          {all.map((spot, i) => {
            const covers = stack(spot.songs)
            return (
              <article key={i} class="spot" aria-hidden={at.value !== i}>
                <Mood song={covers[0]} />
                <Logo class="watermark" />
                {covers.map((song, deep) => <Cover key={song.url} song={song} class="card" style={{ '--deep': deep, zIndex: 4 - deep }} />)}
                <div class="fade" />
                <div class="words"><h2>{spot.title}</h2><Pill label={spot.button} strong action={spot.open} /></div>
              </article>
            )
          })}
      </Row>
      {all.length > 1 && <div class="dots" aria-hidden="true">{all.map((_, i) => <button key={i} type="button" tabIndex={-1} class={cx(at.value === i && 'on')} onClick={() => pager.current!.scrollTo({ left: i * pager.current!.clientWidth, behavior: 'smooth' })} />)}</div>}
    </section>
  )
}

interface Pick { name: string; info: string; cover: ComponentChildren; open: () => void }
function picks(): Pick[] {
  const newest = player.newest.value
  const lists = [...player.playlists.value].reverse().map((p) => ({ p, songs: player.resolve(p.urls) })).filter(({ songs }) => songs.length).slice(0, 3)
    .map(({ p, songs }): Pick => ({ name: p.name, info: `${t('Playlista')}, ${songCount(songs.length)}`, cover: <PlaylistCover list={p} />, open: () => nav.open('list', p.name) }))
  const albums = group(newest, (s) => s.album).slice(0, 4).map(([name, songs]): Pick => ({ name, info: `Album, ${songs[0].artist || songCount(songs.length)}`, cover: <Cover song={songs[0]} />, open: () => nav.open('album', name) }))
  const artists = group(newest, (s) => s.artist).filter(([, songs]) => songs.length > 1).slice(0, 3).map(([name, songs]): Pick => ({ name, info: `${t('Artysta')}, ${songCount(songs.length)}`, cover: <Cover song={songs.at(-1)!} />, open: () => nav.open('artist', name) }))
  return [0, 1, 2, 3].flatMap((i) => [lists[i], albums[i], artists[i]]).filter(Boolean)
}

export function Home() {
  const moved = useSignal(false)
  const scroll = useScroll((top) => { moved.value = top > 340; scroll.current?.style.setProperty('--scrolled', String(Math.min(top, 600))) })
  const recent = player.resolve(player.recent.value)
  const liked = player.liked.value
  const newest = player.newest.value
  const hits = useFetch('trending:', () => catalog.trending())
  const popular = hits.value ?? []
  // Polecane odświeżają się codziennie i co kilka nowych sygnałów, a nie przy każdym powrocie na ekran.
  const taste = player.taste.value
  const now = player.now()
  const mine = useFetch(taste.known ? `mine:${Math.floor(now / day)}:${Math.floor(taste.events / 6)}:${taste.genres(now).sort()}` : '', () => forYou(catalog, player)).value ?? []
  const all = spots(popular, mine, recent)
  const cards = picks()
  const shelf = (title: string, songs: Track[], from: string, more?: () => void, whole = songs) => songs.length > 0 && <><Heading label={title} more={more} /><Shelf songs={songs} open={(song) => player.play(whole, song, { from })} /></>
  return (
    <div class="screen home">
      <div class="scroll" ref={scroll}>
        {all.length > 0 && <Hero all={all} />}
        <div class="beside">
          {shelf(t('Polecane dla Ciebie'), mine, t('Miks dla Ciebie'))}
          {cards.length > 0 && (
            <>
              <Heading label={t('Z Twojej biblioteki')} />
              <Row>{cards.map((pick) => <button key={pick.info + pick.name} type="button" class="pick press" onClick={pick.open}>{pick.cover}<span class="names"><b>{pick.name}</b><small>{pick.info}</small></span></button>)}</Row>
            </>
          )}
          {newest.length > 0 && shelf(t('Wróć do słuchania'), recent, t('Ostatnio słuchane'))}
          {shelf(t('Popularne na Audius'), popular.slice(0, 15), t('Popularne, Audius'), () => nav.open('genre'), popular)}
          {shelf(t('Ostatnio dodane'), newest.slice(0, 12), t('Ostatnio dodane'), () => nav.jump('songs'), newest)}
          {shelf(t('Ulubione'), liked.slice(0, 12), t('Ulubione'), () => nav.jump('liked'), liked)}
          {!newest.length && (
            <div class={cx('empty welcome', !all.length && 'alone')}>
              <Logo size={150} />
              <b>{t('Twoja muzyka, bez reklam')}</b>
              <p>{t('Dodaj pliki z urządzenia. Tytuły, artystów i okładki FreeWave odczyta sam.')}</p>
              <Pill label={t('Dodaj muzykę')} icon="plus" strong action={() => addMusic(player)} />
            </div>
          )}
        </div>
      </div>
      <div class={cx('minihead plain', moved.value && 'on')} />
      {!wide.value && (
        <div class="topbar">
          <Logo size={46} />
          <button type="button" class="searchpill glass clear press" onClick={() => nav.search()}><Icon name="search" size={17} />{t('Szukaj')}</button>
          <button type="button" class="round glass clear press" aria-label={t('Ustawienia')} onClick={() => nav.open('settings')}><Icon name="gear" size={22} /></button>
        </div>
      )}
    </div>
  )
}
