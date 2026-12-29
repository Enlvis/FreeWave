import { readdirSync, readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { known } from '../src/lang'
import { moods } from '../src/sources'

const all = (folder: string): string[] => readdirSync(new URL(folder, import.meta.url), { withFileTypes: true }).flatMap((f) => (f.isDirectory() ? all(`${folder}${f.name}/`) : [readFileSync(new URL(folder + f.name, import.meta.url), 'utf8')]))
const code = all('../src/').join('\n')

/** Nazwy własne i słowa takie same w obu językach. */
const same = moods.map((m) => m.label)
test('każdy tekst ma angielską wersję', () => {
  const used = [...code.matchAll(/\bt\('((?:[^'\\]|\\.)+)'\)/g)].map((m) => m[1])
  expect(used.length).toBeGreaterThan(150)
  expect([...new Set(used)].filter((text) => !known(text) && !same.includes(text))).toEqual([])
})
test('teksty nie mają długich myślników', () => { expect(code.includes(String.fromCharCode(0x2014))).toBe(false) })
