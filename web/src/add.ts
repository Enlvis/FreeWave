import { signal } from '@preact/signals'
import { local } from './audio'
import { put } from './disk'
import { t } from './lang'
import type { Player } from './player'
import { extensions, trackOf, type Track } from './track'

/** Postęp dodawania plików albo krótki komunikat po nim. */
export const adding = signal('')

const isSound = (file: File) => file.type.startsWith('audio/') || extensions.includes(file.name.slice(file.name.lastIndexOf('.') + 1).toLowerCase())
/** Ten sam plik dodany drugi raz dostaje ten sam adres, więc się nie powtarza. */
async function name(file: File) {
  const key = new TextEncoder().encode(`${file.name}|${file.size}|${file.lastModified}`)
  return local + [...new Uint8Array(await crypto.subtle.digest('SHA-256', key))].slice(0, 12).map((b) => b.toString(16).padStart(2, '0')).join('')
}

/** Kopiuje pliki do pamięci przeglądarki, bo strona nie może wrócić do nich na dysku. Tagi i okładki czyta na miejscu. */
export async function addFiles(player: Player, files: File[]) {
  const sounds = files.filter(isSound)
  const say = (text: string) => { adding.value = text; setTimeout(() => { if (adding.peek() === text) adding.value = '' }, 4000) }
  if (!sounds.length) { if (files.length) say(t('Nie ma tu plików z muzyką.')); return }
  // Bez tej zgody przeglądarka może skasować muzykę, gdy brakuje miejsca.
  void navigator.storage?.persist?.().catch(() => false)
  adding.value = `${t('Dodaję muzykę')}: 0 / ${sounds.length}`
  const { parseBlob, selectCover } = await import('music-metadata')
  let ready: Track[] = []
  for (const [i, file] of sounds.entries()) {
    const url = await name(file)
    const tags = await parseBlob(file, { duration: false }).then((found) => found.common, () => null)
    try {
      await put('songs', url, file)
      const cover = selectCover(tags?.picture)
      if (cover) await put('covers', url, new Blob([cover.data as Uint8Array<ArrayBuffer>], { type: cover.format }))
    } catch {
      player.add(ready)
      return say(t('Zabrakło miejsca w pamięci przeglądarki.'))
    }
    ready.push(trackOf(file.name, url, tags?.title, tags?.artist, tags?.album))
    if (ready.length >= 10) { player.add(ready); ready = [] }
    adding.value = `${t('Dodaję muzykę')}: ${i + 1} / ${sounds.length}`
  }
  player.add(ready)
  adding.value = ''
}

/** Systemowe okno wyboru plików. */
export function choose(accept: string, many: boolean, done: (files: File[]) => void) {
  const input = document.createElement('input')
  input.type = 'file'
  input.accept = accept
  input.multiple = many
  input.style.display = 'none'
  input.onchange = () => { done([...(input.files ?? [])]); input.remove() }
  input.oncancel = () => input.remove()
  document.body.append(input)
  input.click()
}
export const addMusic = (player: Player) => choose(`audio/*,${extensions.map((e) => `.${e}`).join(',')}`, true, (files) => void addFiles(player, files))
export const pickImage = (done: (name: string) => void) => choose('image/*', false, ([file]) => {
  if (!file) return
  const id = crypto.randomUUID()
  put('pictures', id, file).then(() => done(id), () => { adding.value = t('Zabrakło miejsca w pamięci przeglądarki.') })
})

/** Upuszczone pliki i całe foldery z zawartością. */
export async function dropped(data: DataTransfer): Promise<File[]> {
  const read = async (entry: FileSystemEntry | null): Promise<File[]> => {
    if (!entry) return []
    if (entry.isFile) return new Promise((done) => (entry as FileSystemFileEntry).file((file) => done([file]), () => done([])))
    const reader = (entry as FileSystemDirectoryEntry).createReader()
    const inside: FileSystemEntry[] = []
    for (;;) {
      const part = await new Promise<FileSystemEntry[]>((done) => reader.readEntries(done, () => done([])))
      if (!part.length) break
      inside.push(...part)
    }
    inside.sort((a, b) => a.name.localeCompare(b.name))
    return (await Promise.all(inside.map(read))).flat()
  }
  return (await Promise.all([...data.items].filter((item) => item.kind === 'file').map((item) => read(item.webkitGetAsEntry())))).flat()
}
