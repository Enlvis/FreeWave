import { computed, effect, signal } from '@preact/signals'
import { WebSound } from './audio'
import { openStore } from './disk'
import { english } from './lang'
import { nav } from './nav'
import { Nostr } from './nostr'
import { keepPlaying, Player } from './player'
import { Room } from './room'
import { Catalog, tubeNames, YouTube } from './sources'
import { t } from './lang'
import { Tube } from './tube'
import { newCode } from './cipher'

/** Jedna aplikacja na stronę, więc jej części są wspólne dla wszystkich ekranów. */
export const tube = new Tube()
export const sound = new WebSound(tube)
export const player = new Player(sound, await openStore())
export const catalog = new Catalog()
english.value = (player.language.peek() || navigator.language.slice(0, 2)) !== 'pl'

/** Rozmiar okna i miejsce na wcięcie ekranu. */
export const size = signal({ w: innerWidth, h: innerHeight, top: 0, left: 0, right: 0, bottom: 0 })
export function watchSize() {
  const probe = document.createElement('div')
  probe.className = 'probe'
  document.body.append(probe)
  const look = () => {
    const edge = getComputedStyle(probe)
    size.value = { w: innerWidth, h: innerHeight, top: parseFloat(edge.paddingTop), left: parseFloat(edge.paddingLeft), right: parseFloat(edge.paddingRight), bottom: parseFloat(edge.paddingBottom) }
  }
  look()
  addEventListener('resize', look)
}
/** Tablet i komputer dostają panel boczny. Telefon obrócony na bok nie. */
export const wide = computed(() => size.value.w >= 720 && size.value.h >= 560)
/** Ile kafelków mieści się obok siebie. */
export const columns = computed(() => (wide.value ? Math.min(6, Math.max(3, Math.floor((size.value.w - 262) / 165))) : 2))
export const landscape = computed(() => size.value.w > size.value.h * 1.15)

// Pokój
export const room = signal<Room | null>(null)
let hang = () => {}
export function enter(code: string, founder: boolean) {
  if (!player.nick.peek().trim()) player.setNick(`${t('Słuchacz')} ${Math.floor(Math.random() * 90) + 10}`)
  room.value = new Room(player, code, founder, new Nostr(player.now))
  hang = room.value.live()
}
export const create = () => enter(newCode(), true)
export async function leave() {
  await room.peek()?.leave()
  hang()
  room.value = null
}

/** Zegar aplikacji. W tle przeglądarka go spowalnia, dlatego odtwarzacz sam zgłasza zmiany. */
export function run() {
  sound.changed = tube.changed = () => player.poll()
  setInterval(() => player.poll(), 200)
  keepPlaying(player, catalog)
  // Film z linku mógł nie mieć nazwy. Odtwarzacz zna ją, gdy film ruszy.
  effect(() => {
    const song = player.current.value
    if (!player.playing.value || !player.video.value || song?.name !== 'YouTube') return
    const about = tube.about
    if (!about || song.url !== YouTube.prefix + about.id) return
    const [name, artist] = tubeNames(about.title, about.channel)
    player.rename({ ...song, name, artist })
  })
  effect(() => { if (!player.current.value) nav.player.value = false })
  // SoundCloud gra poza kolejką, więc kolejka milknie.
  effect(() => { if (nav.embed.value && player.playing.peek()) player.toggle() })
}
