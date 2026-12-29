import type { Film } from './player'

interface Frame { loadVideoById(id: string): void; stopVideo(): void; pauseVideo(): void; playVideo(): void; seekTo(s: number, ahead: boolean): void; setVolume(v: number): void; getPlayerState(): number; getCurrentTime(): number; getDuration(): number; getVideoData?(): { title?: string; author?: string; video_id?: string } }
declare global { interface Window { YT?: { Player: new (box: HTMLElement, options: object) => unknown }; onYouTubeIframeAPIReady?: () => void } }

/**
 * Oficjalny odtwarzacz YouTube. Aplikacja tylko nim steruje, a skrypt YouTube wczytuje dopiero przy pierwszym filmie.
 * Zasady YouTube: co najmniej 200x200, zawsze widoczny podczas grania i nic go nie zasłania.
 */
export class Tube implements Film {
  /** Miejsce na film. Zostaje na stronie przez cały czas, żeby film nie zaczynał się od nowa przy zmianie ekranu. */
  readonly box = document.createElement('div')
  private frame: Frame | null = null
  private asked = false
  private want = ''
  private startedAt = 0
  private state = -1
  private level = 100
  error = 0
  time = 0
  duration = 0
  changed = () => {}

  constructor() { this.box.className = 'tube'; this.box.append(document.createElement('div')) }
  get playing() { return this.want !== '' && this.state === 1 }
  get ended() { return this.want !== '' && this.state === 0 }
  get failed() { return this.error !== 0 }
  get loading() { return this.want !== '' && !this.error && (!this.frame || this.state === 3) }
  /** Tytuł i kanał filmu, gdy odtwarzacz już je zna. */
  get about() { const data = this.frame?.getVideoData?.(); return data?.title && data.video_id === this.want ? { id: this.want, title: data.title, channel: data.author ?? '' } : null }

  private load() {
    if (this.asked) return
    this.asked = true
    window.onYouTubeIframeAPIReady = () => {
      new window.YT!.Player(this.box.firstElementChild as HTMLElement, {
        width: '100%', height: '100%', playerVars: { playsinline: 1, rel: 0, fs: 0, origin: location.origin },
        events: {
          onReady: (event: { target: Frame }) => { this.frame = event.target; this.frame.setVolume(this.level); if (this.want) this.frame.loadVideoById(this.want) },
          onStateChange: (event: { data: number }) => { if (this.want) { this.state = event.data; this.changed() } },
          onError: (event: { data: number }) => { this.error = event.data; this.changed() },
        },
      })
    }
    const script = document.createElement('script')
    script.src = 'https://www.youtube.com/iframe_api'
    script.onerror = () => { this.asked = false; script.remove(); if (this.want) this.error = -1; this.changed() }
    document.head.append(script)
  }
  start(id: string) {
    if (!/^[a-zA-Z0-9_-]{11}$/.test(id)) return
    this.want = id
    this.state = -1
    this.error = this.time = this.duration = 0
    this.startedAt = Date.now()
    this.load()
    this.frame?.loadVideoById(id)
  }
  stop() { if (this.want) { this.want = ''; this.state = -1; this.error = this.time = this.duration = 0; this.frame?.stopVideo() } }
  toggle() { if (this.playing) this.frame?.pauseVideo(); else this.frame?.playVideo() }
  seek(seconds: number) { if (this.state === 0) this.state = 3; this.frame?.seekTo(Math.max(0, seconds), true) }
  volume(level: number) { this.level = Math.round(level * 100); this.frame?.setVolume(this.level) }
  poll() {
    if (!this.want) return
    // Po 20 sekundach ciszy uznajemy, że strona nie dostanie odtwarzacza.
    if (!this.frame) { if (Date.now() - this.startedAt > 20000) this.error = -1; return }
    this.time = this.frame.getCurrentTime() || 0
    this.duration = this.frame.getDuration() || 0
  }
}

/** Miejsce filmu, gdy odtwarzacz jest otwarty. Układ odtwarzacza zostawia je puste. */
export const tubeSmall = 200
export function stage(width: number, height: number, top: number, start: number) {
  if (width > height * 1.15) {
    const art = Math.min(width * 0.56, height * 1.12)
    const room = art * 0.92 - start
    const w = Math.max(tubeSmall, Math.min(room - 28, 820))
    const h = Math.max(tubeSmall, (w * 9) / 16)
    return { x: start + (room - w) / 2 + 10, y: Math.max(top + 8, (height - h - 60) / 2), w, h }
  }
  const w = Math.min(width, 760)
  return { x: (width - w) / 2, y: top + 54, w, h: Math.max(tubeSmall, (w * 9) / 16) }
}
