import assert from 'node:assert/strict'
import { createServer } from 'node:http'
import { once } from 'node:events'
import test from 'node:test'
import { createServer as createViteServer } from 'vite'

test('Office descriptor CORS permits same-host port 8080 and leaves other resources closed', async () => {
  const vite = await createViteServer({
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
    for (const [path, origin, expected, method = 'GET'] of [
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8080', 'allowed'],
      ['/sub/dcc-office-navigation/config.json?v=1', 'http://127.0.0.1:8080', 'allowed'],
      ['/sub/dcc-office-navigation/config.json', 'http://unrelated.invalid:8080', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8089', 'closed'],
      ['/sub/dcc-office-navigation/config.json', 'http://127.0.0.1:8080', 'allowed', 'HEAD'],
      ['/sub/dcc-office-navigation/navigation.js', 'http://127.0.0.1:8080', 'unchanged']
    ]) {
      const response = await fetch(base + path, { method, headers: { Origin: origin } })
      const body = await response.text()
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
  }
})
