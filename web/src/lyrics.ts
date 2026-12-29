import type { Track } from './track'

/** raw zachowuje znaczniki czasu słów, jeśli tekst je ma. */
export interface Verse { seconds: number | null; words: string; raw: string }
/** Słowo i chwila, od której do której jest śpiewane, licząc w sekundach utworu. gap mówi, czy po nim jest odstęp. */
export interface Sung { text: string; from: number; to: number; gap: boolean }

const inner = /<(\d+):(\d{2}(?:\.\d+)?)>/g
const seconds = (m: RegExpMatchArray) => Number(m[1]) * 60 + Number(m[2])
const plainWords = (line: string) => line.replace(inner, ' ').replace(/ +/g, ' ').trim()

export function verses(source: string): Verse[] {
  return source.split(/\r?\n/).flatMap((line) => {
    const stamp = line.match(/\[(\d+):(\d{2}(?:\.\d+)?)\]/)
    const rest = stamp ? line.slice(stamp.index! + stamp[0].length) : line
    const words = plainWords(rest)
    return words ? [{ seconds: stamp ? seconds(stamp) : null, words, raw: rest.trim() }] : []
  })
}

/**
 * Rozkłada wers na słowa. Gdy tekst ma znaczniki słów, bierze czasy z nich.
 * Zwykle zna tylko początek wersu, więc szacuje tempo z liczby liter i czasu do następnego wersu.
 */
export function sung(line: string, from: number, next: number | null): Sung[] {
  const marks = [...line.matchAll(inner)]
  if (marks.length) {
    return marks.flatMap((mark, i) => {
      const at = seconds(mark)
      const text = line.slice(mark.index + mark[0].length, marks[i + 1]?.index ?? line.length).trim()
      const end = marks[i + 1] ? seconds(marks[i + 1]) : (next ?? at + 0.6)
      return text ? [{ text, from: at, to: Math.min(at + 4, Math.max(at + 0.05, end)), gap: true }] : []
    })
  }
  const words = line.split(' ').filter(Boolean)
  // Języki bez spacji, na przykład japoński, zapalają się znak po znaku.
  const signs = words.length === 1 && line.length > 5 && /[\u3040-\u9fff\uac00-\ud7af]/.test(line)
  const units = signs ? [...line] : words
  const weight = units.reduce((sum, unit) => sum + unit.length + 1.5, 0)
  const room = Math.max(0.4, next === null ? 6 : next - from)
  const length = Math.min(room * 0.94, weight * 0.115 + 0.35)
  let at = from
  return units.map((text) => {
    const start = at
    at += (length * (text.length + 1.5)) / weight
    return { text, from: start, to: at, gap: !signs }
  })
}

/** Wybiera tekst dla nagrania o tej samej długości. Tekst z czasem wygrywa ze zwykłym. */
export function pickLyrics(body: string, length: number): string {
  type Row = { duration?: number; syncedLyrics?: string | null; plainLyrics?: string | null }
  const near = (JSON.parse(body) as Row[]).filter((row) => typeof row?.duration === 'number' && Math.abs(row.duration - length) <= 4).sort((a, b) => Math.abs(a.duration! - length) - Math.abs(b.duration! - length))
  return near.find((row) => row.syncedLyrics?.trim())?.syncedLyrics ?? near.find((row) => row.plainLyrics?.trim())?.plainLyrics ?? ''
}
/** Pyta otwartą bazę LRCLIB. Wysyła tylko tytuł i artystę. */
export async function findLyrics(song: Track, length: number): Promise<string> {
  const ask = new URLSearchParams({ track_name: song.name, ...(song.artist ? { artist_name: song.artist } : {}) })
  const answer = await fetch(`https://lrclib.net/api/search?${ask}`, { signal: AbortSignal.timeout(12000), credentials: 'omit' })
  if (!answer.ok) throw new Error(`HTTP ${answer.status}`)
  return pickLyrics(await answer.text(), length)
}
