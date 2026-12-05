// Stamps the built service worker with this build's version: a hash of the built files' names,
// which carry their contents' hashes. A new release then means a new worker, which the app
// offers as "A new version of Birl is ready"; a build with nothing changed keeps the same one.
// Runs after `vite build` (package.json).
import { createHash } from 'node:crypto'
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'

const names = readdirSync('dist/assets').sort()
const version = createHash('sha256').update(names.join(' ')).digest('hex').slice(0, 12)
const worker = readFileSync('dist/sw.js', 'utf8')
if (!worker.includes('__BIRL_BUILD__')) throw new Error('dist/sw.js has no __BIRL_BUILD__ to stamp')
writeFileSync('dist/sw.js', worker.replace('__BIRL_BUILD__', version))
console.log(`sw.js stamped ${version}`)
