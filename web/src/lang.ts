import { signal } from '@preact/signals'
import { words } from './words'

/** Teksty, które ma tylko wersja w przeglądarce. */
const extra: Record<string, string> = {
  'Zainstaluj aplikację': 'Install the app',
  Zainstaluj: 'Install',
  'Dodaj FreeWave do ekranu początkowego': 'Add FreeWave to your Home Screen',
  'Będzie działać na pełnym ekranie, jak zwykła aplikacja.': 'It will run full screen, like a regular app.',
  'Otwórz tę stronę w Safari.': 'Open this page in Safari.',
  'Dotknij przycisku Udostępnij.': 'Tap the Share button.',
  'Wybierz Do ekranu początkowego.': 'Choose Add to Home Screen.',
  'W menu przeglądarki wybierz instalację aplikacji lub dodanie do ekranu głównego.': "In your browser's menu choose to install the app or add it to your home screen.",
  'Dodaję muzykę': 'Adding music',
  'Zabrakło miejsca w pamięci przeglądarki.': 'The browser ran out of storage.',
  'Nie ma tu plików z muzyką.': 'There are no music files here.',
  'Upuść muzykę tutaj': 'Drop music here',
  'Muzyka na urządzeniu': 'Music on this device',
  'Nie udało się przygotować aktualizacji.': "Couldn't get the update ready.",
  Odśwież: 'Refresh',
  'Zagra w oknie z oficjalnym odtwarzaczem SoundCloud, poza kolejką.': 'Plays in a window with the official SoundCloud player, outside the queue.',
  'Zagra w oknie z oficjalnym odtwarzaczem YouTube, poza kolejką.': 'Plays in a window with the official YouTube player, outside the queue.',
  Telewizor: 'TV',
}

/** Aplikacja mówi po polsku albo po angielsku. Zmiana odświeża od razu wszystkie ekrany. */
export const english = signal(false)
export const t = (text: string) => (english.value ? (words[text] ?? extra[text] ?? text) : text)
export const known = (text: string) => text in words || text in extra

export const plural = (n: number, one: string, few: string, many: string) =>
  `${n} ${n === 1 ? one : n % 10 >= 2 && n % 10 <= 4 && !(n % 100 >= 12 && n % 100 <= 14) ? few : many}`
export const songCount = (n: number) => (english.value ? `${n} song${n === 1 ? '' : 's'}` : plural(n, 'utwór', 'utwory', 'utworów'))
export const personCount = (n: number) => (english.value ? `${n} ${n === 1 ? 'person' : 'people'}` : plural(n, 'osoba', 'osoby', 'osób'))
export function clock(seconds: number) {
  const s = Math.max(0, Math.trunc(seconds))
  return `${Math.trunc(s / 60)}:${String(s % 60).padStart(2, '0')}`
}
