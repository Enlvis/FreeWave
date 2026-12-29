import type { ComponentChildren } from 'preact'
import { useState } from 'preact/hooks'
import type { Brand, Glyph } from '../glyphs'
import { english, t } from '../lang'
import { nav } from '../nav'
import { soundCloudLogin, soundCloudName, validHost, validKey } from '../sources'
import { player } from '../state'
import { apple, check, checking, fresh, install, installed, update } from '../update'
import { cx, Entry, Icon, Logo, Pill, PopupTitle, Screen, Toggle } from './bits'

export const version = '0.2 beta'
const jamendoColor = '#FF5A3C'

const Group = ({ title, children, note }: { title?: string; children: ComponentChildren; note?: string }) => <section class="setgroup">{title && <h2>{title}</h2>}<div>{children}</div>{note && <p>{note}</p>}</section>
/** Wiersz z kolorową ikoną. Wartość stoi po prawej, a strzałka mówi, że wiersz coś otwiera. */
function Line({ icon, color, title, value, action, href, end }: { icon: Glyph | Brand; color: string; title: string; value?: string; action?: () => void; href?: string; end?: ComponentChildren }) {
  const inside = <><span class="badge" style={{ background: color }}><Icon name={icon} size={20} /></span><span class="grow">{title}</span>{value && <small>{value}</small>}{end ?? <Icon name="next" size={20} class="muted" />}</>
  if (href) return <a class="setline" href={href} target="_blank" rel="noopener noreferrer">{inside}</a>
  return action ? <button type="button" class="setline" onClick={action}>{inside}</button> : <div class="setline">{inside}</div>
}

export function Settings() {
  const popup = (name: NonNullable<typeof nav.popup.value>) => () => { nav.popup.value = name }
  const taste = player.taste.value
  return (
    <Screen title={t('Ustawienia')} back>
      <div class="settings">
        <Group>
          <Line icon="globe" color="#7C4DFF" title={t('Język')} end={<span class="tongues">{[['pl', 'Polski'], ['en', 'English']].map(([code, name]) => <button key={code} type="button" class={cx('press', (code === 'en') === english.value && 'on')} aria-pressed={(code === 'en') === english.value} onClick={() => player.speak(code)}>{name}</button>)}</span>} />
          {!installed.value && <Line icon="phone" color="#1FA971" title={t('Zainstaluj aplikację')} action={async () => { if (!(await install())) nav.popup.value = 'install' }} />}
        </Group>
        <Group title={t('Źródła muzyki')} note={t('Audius i Internet Archive grają od razu, bez konta i klucza.')}>
          <Line icon="note" color={jamendoColor} title="Jamendo" value={validKey(player.jamendo.value) ? t('Podłączone') : t('Wyłączone')} action={popup('jamendo')} />
          <Line icon="youtube" color="#FF0000" title="YouTube" value={validHost(player.host.value) ? t('Wyszukiwanie włączone') : t('Tylko linki')} action={popup('youtube')} />
          <Line icon="soundCloud" color="#FF5500" title="SoundCloud" value={soundCloudName.value || t('Tylko linki')} action={popup('soundcloud')} />
        </Group>
        <Group title={t('Polecane')} note={t('FreeWave uczy się z tego, co kończysz, pomijasz i lubisz. Wszystko zostaje na tym urządzeniu.')}>
          <button type="button" class="setline" role="switch" aria-checked={player.flowing.value} onClick={() => player.setFlow(!player.flowing.value)}><span class="badge" style={{ background: 'var(--accent)' }}><Icon name="playNext" size={20} /></span><span class="grow">{t('Graj dalej podobne')}</span><Toggle on={player.flowing.value} /></button>
          <Line icon="note" color="#7B4DFF" title={t('Ulubione gatunki')} action={() => { nav.asking.value = true }} />
          <Line icon="trash" color="#5B6B8C" title={t('Zacznij od nowa')} value={taste.events ? '' : t('Jeszcze się uczę')} action={() => { if (taste.events) nav.popup.value = 'reset' }} />
        </Group>
        <Group title={t('Aplikacja')}>
          <Line icon="refresh" color="#1FA971" title={t('Aktualizacje')} action={() => { if (fresh.value) update(); else void check() }}
            value={fresh.value ? t('Zaktualizuj') : { '': t('Sprawdź'), busy: t('Sprawdzam…'), latest: t('Masz najnowszą'), offline: t('Brak połączenia') }[checking.value]} />
          <Line icon="document" color="#5B6B8C" title={t('Polityka prywatności')} action={() => nav.open('privacy')} />
          <Line icon="document" color="#5B6B8C" title={t('Regulamin')} action={() => nav.open('terms')} />
          <Line icon="gitHub" color="#3A3F4B" title={t('Kod na GitHubie')} href="https://github.com/Enlvis/FreeWave" />
        </Group>
        <footer><Logo size={54} class="logo" />FreeWave {version}</footer>
      </div>
    </Screen>
  )
}

const Note = ({ text, wrong }: { text: string; wrong?: boolean }) => <p class={cx('note', wrong && 'wrong')}>{text}</p>
function SoundCloud() {
  const [input, set] = useState('')
  const [busy, work] = useState(false)
  const [message, say] = useState('')
  const login = async () => {
    if (busy || !input.trim()) return
    set('')
    work(true)
    say(await soundCloudLogin(input))
    work(false)
  }
  if (soundCloudName.value) return <Pill label={t('Wyloguj')} action={() => { soundCloudName.value = '' }} />
  return (
    <>
      <Note text={t('Na razie tylko sprawdza konto, bo API SoundCloud daje aplikacjom 30-sekundowe fragmenty. Linki grają bez logowania. Token trafia tylko do SoundCloud i znika po zamknięciu aplikacji.')} />
      <Entry value={input} change={set} hint="oauth_token" secret submit={login} />
      <Pill label={busy ? t('Sprawdzam…') : t('Zaloguj się')} strong disabled={busy || !input.trim()} action={login} />
      {message && <Note text={message} wrong />}
    </>
  )
}
/** Treść okien otwieranych z wierszy Ustawień. */
export function SettingsPopup({ name, close }: { name: string; close: () => void }) {
  const key = player.jamendo.value
  const host = player.host.value
  switch (name) {
    case 'jamendo': return (
      <>
        <PopupTitle icon="note" color={jamendoColor} title="Jamendo" close={close} />
        <Note text={t('Muzyka na wolnych licencjach. Załóż darmową aplikację na devportal.jamendo.com i wklej jej Client ID.')} />
        <Entry value={key} change={(v) => player.setKey(v)} hint="Client ID" submit={close} />
        {key && <Note text={validKey(key) ? t('Zapisany. Wyniki pojawią się w wyszukiwarce.') : t('Client ID to same litery i cyfry.')} wrong={!validKey(key)} />}
        <Pill label={t('Gotowe')} strong action={close} />
      </>
    )
    case 'youtube': return (
      <>
        <PopupTitle icon="youtube" color="#FF0000" title="YouTube" close={close} />
        <Note text={t('Adres serwera Invidious włącza wyniki w zakładce Przeglądaj. Linki z YouTube działają bez niego.')} />
        <Entry value={host} change={(v) => player.setHost(v)} hint={t('https://adres-serwera')} submit={close} />
        {host.trim() && !validHost(host) && <Note text={t('Adres musi zaczynać się od https:// i nie może mieć ścieżki.')} wrong />}
        <Pill label={t('Gotowe')} strong action={close} />
      </>
    )
    case 'soundcloud': return <><PopupTitle icon="soundCloud" color="#FF5500" title="SoundCloud" close={close} /><SoundCloud /></>
    case 'install': return (
      <>
        <PopupTitle icon="phone" color="#1FA971" title={t('Zainstaluj aplikację')} close={close} />
        <Note text={t('Będzie działać na pełnym ekranie, jak zwykła aplikacja.')} />
        {apple ? <ol class="steps">{['Otwórz tę stronę w Safari.', 'Dotknij przycisku Udostępnij.', 'Wybierz Do ekranu początkowego.'].map((step) => <li key={step}>{t(step)}</li>)}</ol> : <Note text={t('W menu przeglądarki wybierz instalację aplikacji lub dodanie do ekranu głównego.')} />}
        <Pill label={t('Gotowe')} strong action={close} />
      </>
    )
    case 'reset': return (
      <>
        <PopupTitle icon="trash" color="#5B6B8C" title={t('Zacząć od nowa?')} close={close} />
        <Note text={t('Polecane zapomną, co lubisz. Biblioteka, ulubione i playlisty zostaną.')} />
        <div class="two"><Pill label={t('Anuluj')} action={close} /><Pill label={t('Zapomnij')} strong action={() => { player.forget(); close() }} /></div>
      </>
    )
  }
  return null
}
