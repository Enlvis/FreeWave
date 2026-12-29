import { effect } from '@preact/signals'
import { artAddress } from './covers'
import type { Player } from './player'

/** Ekran blokady, Centrum sterowania, powiadomienie i klawisze słuchawek. */
export function lockScreen(player: Player) {
  const session = navigator.mediaSession
  if (!session) return
  const on = (name: MediaSessionAction, run: (details: MediaSessionActionDetails) => void) => { try { session.setActionHandler(name, (details) => { run(details); player.poll() }) } catch { /* starsza przeglądarka */ } }
  // YouTube nie może grać w tle, więc z ekranu blokady nie da się go włączyć.
  const allowed = () => !(player.video.peek() && player.audio.away)
  on('play', () => { if (allowed() && !player.playing.peek()) player.toggle() })
  on('pause', () => { if (player.playing.peek()) player.toggle() })
  on('nexttrack', () => player.next())
  on('previoustrack', () => player.previous())
  on('seekto', ({ seekTime }) => { if (seekTime !== undefined) player.seek(seekTime) })

  effect(() => {
    const song = player.current.value
    if (!song || !player.loaded.value || player.video.value) { session.metadata = null; return }
    session.metadata = new MediaMetadata({ title: song.name, artist: song.artist, album: song.album, artwork: [{ src: new URL(artAddress(song), location.href).href, sizes: '480x480' }] })
  })
  effect(() => { session.playbackState = !player.loaded.value || player.video.value ? 'none' : player.playing.value ? 'playing' : 'paused' })
  let shown = { at: 0, time: -1, total: 0, playing: false }
  effect(() => {
    const total = player.total.value
    const playing = player.playing.value
    const time = Math.min(player.time.value, total)
    if (!total || player.video.value) return
    const guess = shown.time + (shown.playing ? (Date.now() - shown.at) / 1000 : 0)
    // Zwykły upływ czasu system liczy sam.
    if (shown.total === total && shown.playing === playing && Math.abs(guess - time) < 2) return
    shown = { at: Date.now(), time, total, playing }
    try { session.setPositionState({ duration: total, position: time, playbackRate: 1 }) } catch { /* starsza przeglądarka */ }
  })
}
