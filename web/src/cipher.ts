import { chacha20 } from '@noble/ciphers/chacha.js'
import { schnorr } from '@noble/curves/secp256k1.js'
import { hmac } from '@noble/hashes/hmac.js'
import { sha256 } from '@noble/hashes/sha2.js'
import { bytesToHex, concatBytes, randomBytes, utf8ToBytes } from '@noble/hashes/utils.js'

export const chance = (size = 32) => randomBytes(size)
export const hex = bytesToHex

/** Bez I, O, 0 i 1, bo łatwo je pomylić przy dyktowaniu kodu. */
const signs = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
export const newCode = () => { const all = [...chance(8)].map((b) => signs[b % 32]).join(''); return `${all.slice(0, 4)}-${all.slice(4)}` }
/** Porządkuje wpisany kod: wielkie litery i myślnik po czterech znakach. */
export const tidyCode = (text: string) => { const all = text.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 8); return all.length > 4 ? `${all.slice(0, 4)}-${all.slice(4)}` : all }
export const validCode = (code: string) => code.length === 9 && [...code.replaceAll('-', '')].every((sign) => signs.includes(sign))

const toBase64 = (data: Uint8Array) => btoa(Array.from(data, (b) => String.fromCharCode(b)).join(''))
const fromBase64 = (text: string) => Uint8Array.from(atob(text), (sign) => sign.charCodeAt(0))

/**
 * Klucze pokoju wyliczone z kodu, takie same jak w aplikacji na telefon i komputer. Przekaźnik widzi tylko tag, z którego
 * kodu nie da się odczytać, a wielokrotne liczenie skrótu spowalnia zgadywanie kodów.
 */
export class Keys {
  private readonly cipher: Uint8Array
  private readonly seal: Uint8Array
  readonly tag: string
  constructor(code: string) {
    let root = sha256(utf8ToBytes(`FreeWave pokój 1 ${code}`))
    for (let i = 0; i < 20000; i++) root = sha256(root)
    const part = (name: string) => hmac(sha256, root, utf8ToBytes(name))
    this.cipher = part('szyfr')
    this.seal = part('pieczęć')
    this.tag = hex(part('adres')).slice(0, 40)
  }
  lock(text: string) {
    const nonce = chance(12)
    const body = concatBytes(nonce, chacha20(this.cipher, nonce, utf8ToBytes(text), undefined, 1))
    return toBase64(concatBytes(body, hmac(sha256, this.seal, body).slice(0, 16)))
  }
  /** Oddaje nic, gdy wiadomość jest uszkodzona albo napisał ją ktoś bez kodu. */
  open(text: string): string | null {
    if (text.length > 60000) return null
    let all: Uint8Array
    try { all = fromBase64(text) } catch { return null }
    if (all.length <= 28) return null
    const body = all.slice(0, -16)
    const mark = hmac(sha256, this.seal, body)
    let wrong = 0
    for (let i = 0; i < 16; i++) wrong |= mark[i] ^ all[body.length + i]
    return wrong ? null : new TextDecoder().decode(chacha20(this.cipher, body.slice(0, 12), body.slice(12), undefined, 1))
  }
}

/** Klucz podpisu jest jednorazowy, na czas pobytu w pokoju. Wymagają go przekaźniki Nostr. */
export class Signer {
  private readonly secret = schnorr.utils.randomSecretKey()
  readonly public = hex(schnorr.getPublicKey(this.secret))
  /** Zdarzenie Nostr. Treść to Base64, więc nie wymaga znaków specjalnych w JSON. */
  event(kind: number, room: string, text: string, seconds: number) {
    const tags = [['t', room]]
    const id = sha256(utf8ToBytes(JSON.stringify([0, this.public, seconds, kind, tags, text])))
    return { id: hex(id), pubkey: this.public, created_at: seconds, kind, tags, content: text, sig: hex(schnorr.sign(id, this.secret)) }
  }
}
