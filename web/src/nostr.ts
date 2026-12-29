import { Signer } from './cipher'

/** Łącze między osobami w pokoju. Przenosi już zaszyfrowane wiadomości. */
export interface Wire {
  /** Liczba działających połączeń. */
  readonly links: number
  /** Oddaje funkcję, która kończy słuchanie. */
  listen(room: string, hear: (text: string) => void): () => void
  send(room: string, text: string): void
}

/** Rodzaj wiadomości Nostr, którego przekaźniki nie zapisują, tylko od razu podają dalej (20000-29999). */
const kind = 21717
export const relays = ['wss://relay.damus.io', 'wss://relay.primal.net', 'wss://nos.lol', 'wss://relay.snort.social', 'wss://offchain.pub']

/** Publiczne przekaźniki Nostr. Każda wiadomość idzie przez wszystkie, więc awaria jednego nie psuje pokoju. */
export class Nostr implements Wire {
  private readonly signer = new Signer()
  private readonly open = new Set<WebSocket>()
  private readonly known = new Set<string>()
  /** Wiadomości sprzed połączenia. Każdy serwer dostaje je po otwarciu. */
  private readonly early = new Map<string, string[]>()
  constructor(private readonly now: () => number = Date.now, private readonly servers = relays) { for (const server of servers) this.early.set(server, []) }
  get links() { return this.open.size }

  send(room: string, text: string) {
    const message = JSON.stringify(['EVENT', this.signer.event(kind, room, text, Math.floor(this.now() / 1000))])
    for (const socket of this.open) socket.send(message)
    for (const waiting of this.early.values()) { waiting.push(message); if (waiting.length > 64) waiting.shift() }
  }
  listen(room: string, hear: (text: string) => void) {
    let live = true
    const sockets = new Map<string, WebSocket>()
    const timers = new Set<ReturnType<typeof setTimeout>>()
    const connect = (server: string, wait: number) => {
      if (!live) return
      let next = wait
      const socket = new WebSocket(server)
      sockets.set(server, socket)
      socket.onopen = () => {
        next = 1000
        socket.send(JSON.stringify(['REQ', 'pokoj', { kinds: [kind], '#t': [room], since: Math.floor(this.now() / 1000) - 5 }]))
        for (const message of this.early.get(server) ?? []) socket.send(message)
        this.early.delete(server)
        this.open.add(socket)
      }
      socket.onmessage = (event) => { if (live && typeof event.data === 'string') this.take(event.data, hear) }
      socket.onclose = () => {
        this.open.delete(socket)
        if (!live) return
        this.early.set(server, [])
        const timer = setTimeout(() => { timers.delete(timer); connect(server, Math.min(30000, next * 2)) }, next)
        timers.add(timer)
      }
    }
    for (const server of this.servers) connect(server, 1000)
    return () => {
      live = false
      for (const timer of timers) clearTimeout(timer)
      for (const socket of sockets.values()) socket.close()
      this.open.clear()
    }
  }
  private take(text: string, hear: (text: string) => void) {
    let row: unknown
    try { row = JSON.parse(text) } catch { return }
    if (!Array.isArray(row) || row[0] !== 'EVENT') return
    const event = row[2] as { id?: unknown; pubkey?: unknown; content?: unknown } | undefined
    // Ta sama wiadomość przychodzi z kilku przekaźników. Własne też wracają.
    if (typeof event?.id !== 'string' || this.known.has(event.id)) return
    this.known.add(event.id)
    if (this.known.size > 600) this.known.delete(this.known.values().next().value!)
    if (event.pubkey !== this.signer.public && typeof event.content === 'string') hear(event.content)
  }
}
