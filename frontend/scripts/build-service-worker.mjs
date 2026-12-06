import { createHash } from 'node:crypto'
import { readFile, readdir, writeFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { dirname, resolve } from 'node:path'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const assets = (await readdir(resolve(root, 'dist/assets'))).filter(name => /\.(js|css|woff2?)$/.test(name)).sort().map(name => '/assets/' + name)
const files = ['/offline.html', '/manifest.webmanifest', '/icons/app-192.png', '/icons/app-512.png', '/icons/app-maskable-512.png', ...assets]
const digest = createHash('sha256')
for (const file of files) { digest.update(file); digest.update(await readFile(resolve(root, 'dist' + file))) }
const template = await readFile(resolve(root, 'scripts/service-worker.template.js'), 'utf8')
await writeFile(resolve(root, 'dist/sw.js'), template.replace('__CACHE_NAME__', JSON.stringify('codeitda-static-' + digest.digest('hex').slice(0, 16))).replace('__STATIC_FILES__', JSON.stringify(files)))
console.log(`PWA: generated service worker for ${files.length} public static assets`)
