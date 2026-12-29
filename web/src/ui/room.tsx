import { useSignal } from '@preact/signals'
import { useEffect, useState } from 'preact/hooks'
import { accentPair } from '../art'
import { tidyCode, validCode } from '../cipher'
import type { Glyph } from '../glyphs'
import { personCount, t } from '../lang'
import { nav } from '../nav'
import type { Room } from '../room'
import { create, enter, leave, player, room } from '../state'
import { hashCode } from '../track'
import { cx, Entry, Icon, Pill, PopupTitle, Toggle } from './bits'

/** Reakcje: ikona i kolor. Numer jedzie w wiadomości, więc kolejność musi zostać. */
const feelings: [Glyph, string][] = [['heartFull', '#FF4D9E'], ['fire', '#FF8A3D'], ['star', '#FFD257'], ['note', '#7FA8FF'], ['bolt', '#6BF0C2']]

/** Okno pokoju: zakładanie, dołączanie, a w środku kod, ludzie i reakcje. */
export const RoomPopup = ({ close }: { close: () => void }) => <><PopupTitle title={room.value ? t('Pokój') : t('Słuchaj razem')} close={close} />{room.value ? <Inside key={room.value.code} it={room.value} /> : <Door />}</>

function Door() {
  const code = useSignal('')
  const ready = validCode(code.value)
  const join = () => { if (ready) enter(code.value, false) }
  return (
    <>
      <p class="note">{t('Załóż pokój i podaj kod znajomym. Wszyscy usłyszą to samo w tej samej chwili.')}</p>
      <label class="nick"><span>{t('Twoje imię w pokoju')}</span><Entry value={player.nick.value} change={(v) => player.setNick(v)} hint={t('Słuchacz')} max={20} /></label>
      <Pill label={t('Załóż pokój')} strong action={create} />
      <div class="or">{t('albo dołącz')}</div>
      <input class={cx('code', ready && 'ready')} value={code.value} placeholder="4N3E-E5D9" aria-label={t('Kod pokoju')} autocapitalize="characters" autocomplete="off" autocorrect="off" spellcheck={false} enterkeyhint="go"
        onInput={(event) => { code.value = tidyCode(event.currentTarget.value); event.currentTarget.value = code.value }} onKeyDown={(event) => { if (event.key === 'Enter') join() }} />
      {code.value.length === 9 && !ready && <p class="note wrong center">{t('Kod nie ma liter I i O ani cyfr 0 i 1.')}</p>}
      <Pill label={t('Dołącz')} strong={ready} disabled={!ready} action={join} />
      <p class="note tiny center">{t('Kod i to, czego słuchacie, są zaszyfrowane. Publiczne przekaźniki Nostr widzą tylko adresy IP.')}</p>
    </>
  )
}
function Inside({ it }: { it: Room }) {
  const [copied, set] = useState(false)
  const [late, wait] = useState(false)
  useEffect(() => { const timer = setTimeout(() => wait(true), 12000); return () => clearTimeout(timer) }, [])
  useEffect(() => { if (!copied) return; const timer = setTimeout(() => set(false), 1800); return () => clearTimeout(timer) }, [copied])
  const people = it.people.value
  const state = !it.links.value ? (late ? t('Brak połączenia. Sprawdź internet.') : t('Łączę…')) : !it.found.value ? (late ? t('Nikogo tu nie ma. Sprawdź kod.') : t('Szukam pokoju…')) : it.foreign.value ? t('Leci plik z urządzenia prowadzącego. Słyszy go tylko on.') : ''
  return (
    <>
      <button type="button" class="ticket press" aria-label={`${t('Skopiuj kod')} ${it.code}`} onClick={() => navigator.clipboard?.writeText(it.code).then(() => set(true), () => {})}>
        <b>{it.code}</b><span><Icon name={copied ? 'check' : 'copy'} size={15} />{copied ? t('Skopiowano') : t('Dotknij, aby skopiować')}</span>
      </button>
      {state && <p class="note center" role="status">{state}</p>}
      <h3>{personCount(people.length)}</h3>
      <ul class="people">{people.map((who) => <li key={who.id}><i style={{ background: accentPair((hashCode(who.id) & 0xffff) % 6) }}>{who.name.slice(0, 1).toUpperCase()}</i><span>{who.name}</span>{who.leads && <small>{t('prowadzi')}</small>}</li>)}</ul>
      <div class="feelings">{feelings.map(([icon, color], i) => <button key={icon} type="button" class="press" style={{ color }} aria-label={`${t('Reakcja')} ${i + 1}`} onClick={() => it.react(i)}><Icon name={icon} size={24} /></button>)}</div>
      {it.leading.value && <button type="button" class="sharing" role="switch" aria-checked={it.shared.value} onClick={() => it.share(!it.shared.value)}><span class="grow">{t('Wszyscy mogą sterować')}</span><Toggle on={it.shared.value} /></button>}
      <Pill label={t('Wyjdź z pokoju')} action={() => { nav.popup.value = null; void leave() }} />
    </>
  )
}

/** Krótkie komunikaty pokoju i reakcje, które wznoszą się po lewej stronie ekranu. */
export function RoomSky() {
  const it = room.value
  if (!it) return null
  return (
    <div class="sky">
      <p class={cx('toast glass', it.note.value && 'on')} role="status">{it.note.value}</p>
      {it.sparks.value.map((spark) => <span key={spark.key} class="spark" style={{ color: feelings[spark.kind][1], '--drift': (spark.key % 1000) / 1000 }} onAnimationEnd={(event) => { if (event.animationName === 'rise') it.fade(spark) }}><Icon name={feelings[spark.kind][0]} size={34} /><small>{spark.name}</small></span>)}
    </div>
  )
}
