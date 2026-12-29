import { createHash } from 'node:crypto'
import { readdirSync, readFileSync } from 'node:fs'
import { defineConfig, type Plugin } from 'vite'

/** Wpisuje do sw.js listę plików aplikacji. Wersja to skrót z ich treści, więc zmienia się tylko razem z nimi. */
const offline = (): Plugin => ({
  name: 'offline',
  apply: 'build',
  enforce: 'post',
  generateBundle(_, bundle) {
    const hash = createHash('sha256')
    const add = (name: string, body: string | Uint8Array) => hash.update(name).update(body)
    const made = Object.values(bundle).sort((a, b) => (a.fileName < b.fileName ? -1 : 1))
    for (const file of made) add(file.fileName, file.type === 'chunk' ? file.code : file.source)
    const fixed = readdirSync('public').sort()
    for (const name of fixed) add(name, readFileSync(`public/${name}`))
    const source = readFileSync('src/sw.js', 'utf8')
    add('sw.js', source)
    const files = ['./', ...made.map((file) => file.fileName).filter((name) => !/\.(html|woff2|map)$/.test(name)), ...fixed]
    this.emitFile({ type: 'asset', fileName: 'sw.js', source: source.replace('__VERSION__', hash.digest('hex').slice(0, 12)).replace('__FILES__', JSON.stringify(files)) })
  },
})

// Adresy są względne, więc strona działa pod /FreeWave/, pod własną domeną i w dowolnym folderze.
export default defineConfig({ base: './', plugins: [offline()], build: { target: ['safari16', 'chrome111', 'firefox115'], sourcemap: false } })
