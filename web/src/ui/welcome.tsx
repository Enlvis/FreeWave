import { useSignal } from '@preact/signals'
import { useEffect, useLayoutEffect, useRef, useState } from 'preact/hooks'
import { artwork } from '../art'
import { english, t } from '../lang'
import { nav } from '../nav'
import { moods } from '../sources'
import { player, size } from '../state'
import { seed, track } from '../track'
import { cx, Icon, Logo, Mood, Pill } from './bits'
import { glows, Mark } from './search'

const scene = track('Neon Coast', 'welcome', { artist: 'Vela', album: 'Sól' })

/** Pierwsze uruchomienie: powitanie, wybór języka i pytanie o gatunki. only pokazuje samo pytanie o gatunki. */
export function Welcome({ only }: { only?: boolean }) {
  const step = useSignal(only ? 2 : 0)
  const speech = useSignal(player.language.peek() || (english.peek() ? 'en' : 'pl'))
  const done = () => { if (only) nav.asking.value = false; else player.speak(speech.value) }
  return (
    <main class={cx('welcomes', step.value > 0 && 'glow')}>
      <Mood song={scene} />
      <div class="dusk" />
      {step.value === 0 && (
        <section class="hello" key="hello">
          <div class="pile">{['Sól', 'Zorza', 'Kwiaty', 'Peron 4'].map((album, deep) => <img key={album} src={artwork(seed(album))} alt="" style={{ '--deep': deep, zIndex: 4 - deep }} />)}</div>
          <Logo class="logo" />
          <div class="words">
            <h1>{t('Witaj w FreeWave')}</h1>
            <p>{t('Twoja muzyka i otwarte serwisy w jednym miejscu. Bez reklam.')}</p>
            <Pill label={t('Zaczynamy')} strong action={() => { step.value = 1 }} />
          </div>
        </section>
      )}
      {step.value === 1 && <Tongues key="tongues" done={(code) => { speech.value = code; english.value = code === 'en'; step.value = 2 }} />}
      {step.value === 2 && <Liked key="liked" done={done} />}
    </main>
  )
}

/** Powitanie, które przechodzi z jednego języka w drugi, i dwa szklane przyciski. Dotknięcie od razu wybiera. */
function Tongues({ done }: { done: (code: string) => void }) {
  const [polish, turn] = useState(!english.peek())
  const [chosen, choose] = useState('')
  useEffect(() => {
    if (!chosen) { const timer = setInterval(() => turn((p) => !p), 2600); return () => clearInterval(timer) }
    turn(chosen === 'pl')
    const timer = setTimeout(() => done(chosen), 650)
    return () => clearTimeout(timer)
  }, [chosen])
  return (
    <section class={cx('tongue', chosen && 'chosen')}>
      <div key={String(polish)} class="greeting"><strong>{polish ? 'Cześć' : 'Hello'}</strong><h1>{polish ? 'Wybierz język' : 'Choose your language'}</h1></div>
      <div class="choices">{[['pl', 'Polski'], ['en', 'English']].map(([code, name]) => <button key={code} type="button" lang={code} class="glass press" onClick={() => { if (!chosen) choose(code) }}>{name}</button>)}</div>
    </section>
  )
}

/** Pytanie o gust: kolorowe kule ułożone jak plaster miodu. Wybrane rosną i się zapalają. */
function Liked({ done }: { done: () => void }) {
  const asked = moods.map((m) => m.audius)
  const [liked, set] = useState(() => new Set(asked.filter((genre) => player.taste.peek().likes(genre, player.now()))))
  const box = useRef<HTMLDivElement>(null)
  const [step, fit] = useState(0)
  const [rows, arrange] = useState([3, 2, 3, 2, 3])
  const { w, h } = size.value
  useLayoutEffect(() => {
    const { clientWidth: x, clientHeight: y } = box.current!
    // Rzędy na przemian dłuższe i krótsze, żeby kółka wchodziły między siebie.
    const next = x > y ? [4, 5, 4] : [3, 2, 3, 2, 3]
    arrange(next)
    fit(Math.min(x / Math.max(...next), y / (next.length * 0.88 + 0.12), 190))
  }, [w, h])
  let index = 0
  return (
    <section class="liked">
      <h1>{t('Czego lubisz słuchać?')}</h1>
      <p>{t('Wybierz gatunki, a my zaczniemy od nich.')}</p>
      <div class="comb" ref={box} style={{ '--step': `${step}px` }}>
        {step > 0 && rows.map((count, r) => (
          <div key={r}>
            {Array.from({ length: count }, () => {
              const i = index++
              const genre = moods[i]
              const on = liked.has(genre.audius)
              return (
                <button key={genre.label} type="button" class={cx('bubble', on && 'on')} aria-pressed={on} style={{ '--light': glows[i][0], '--deep': glows[i][1] }} onClick={() => { const next = new Set(liked); if (!next.delete(genre.audius)) next.add(genre.audius); set(next) }}>
                  <Mark index={i} /><b>{t(genre.label)}</b><i><Icon name="check" size={step * 0.15} /></i>
                </button>
              )
            })}
          </div>
        ))}
      </div>
      <Pill label={liked.size ? t('Gotowe') : t('Pomiń')} strong={liked.size > 0} action={() => { player.prefer(liked, asked); done() }} />
    </section>
  )
}
