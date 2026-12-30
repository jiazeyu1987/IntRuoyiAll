import assert from 'node:assert/strict'
import { createServer, request } from 'node:http'
import { once } from 'node:events'
import test from 'node:test'
import { createServer as createViteServer } from 'vite'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

test('Office descriptor CORS permits same-host and local aliases on port 8080 only for the descriptor', async () => {
  const cacheDir = await mkdtemp(join(tmpdir(), 'pqc-office-cors-'))
  const vite = await createViteServer({
    cacheDir,
    configFile: 'vite.config.ts',
    mode: 'env.local',
    base: '/sub/',
    server: { middlewareMode: true, hmr: false },
    appType: 'custom'
  })
  assert.equal(vite.config.server.cors, undefined)
  const server = createServer(vite.middlewares)
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  const base = `http://127.0.0.1:${server.address().port}`
  try {
    for (const [path, origin, expected, method = 'GET', host = new URL(base).host] of [
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8080', 'allowed'],
      ['/sub/dcc-office-navigation/config.json?v=1', 'http://127.0.0.1:8080', 'allowed'],
      ['/sub/dcc-office-navigation/config.json', 'http://localhost:8080', 'allowed'],
      ['/sub/dcc-office-navigation/config.json', 'https://localhost:8080', 'allowed'],
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8080', 'allowed', 'GET', `localhost:${server.address().port}`],
      ['/sub/dcc-office-navigation/config.json', 'http://office.example:8080', 'allowed', 'GET', `office.example:${server.address().port}`],
      ['/sub/dcc-office-navigation/config.json', 'ftp://localhost:8080', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://localhost.evil.invalid:8080', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://localhost:8080', 'closed', 'GET', `office.example:${server.address().port}`],
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.2:8080', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://unrelated.invalid:8080', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8089', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8080', 'allowed', 'HEAD'],
      ['/sub/dcc-office-navigation/navigation.js', 'http://localhost:8080', 'unchanged'],
      ['/sub/dcc-office-navigation/config.json/extra', 'http://localhost:8080', 'unchanged'],
      ['/sub/dcc-office-navigation/config.json', 'http://localhost:8080', 'unchanged', 'POST']
    ]) {
      const { response, body } = await new Promise((resolve, reject) => {
        const outgoing = request(base + path, { method, headers: { Origin: origin, Host: host } }, response => {
          let body = ''
          response.setEncoding('utf8')
          response.on('data', chunk => { body += chunk })
          response.on('end', () => resolve({ response: {
            status: response.statusCode,
            headers: { get: name => response.headers[name.toLowerCase()] ?? null }
          }, body }))
          response.on('error', reject)
        })
        outgoing.on('error', reject)
        outgoing.end()
      })
      if (expected === 'allowed') {
        assert.equal(response.status, 200)
        assert.equal(response.headers.get('Access-Control-Allow-Origin'), origin)
        assert.equal(response.headers.get('Vary'), 'Origin')
        if (method === 'HEAD') assert.equal(body, '')
        else assert.match(body, /受控正文导航/)
      } else if (expected === 'closed') {
        assert.equal(response.headers.get('Access-Control-Allow-Origin'), null)
      } else {
        assert.equal(response.headers.get('Access-Control-Allow-Origin'), expected === 'closed' ? null : '*')
      }
    }
  } finally {
    server.closeAllConnections()
    await new Promise((resolve, reject) => server.close(error => error ? reject(error) : resolve()))
    await vite.close()
    await rm(cacheDir, { recursive: true, force: true })
  }
})
