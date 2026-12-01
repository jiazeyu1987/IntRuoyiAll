const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
const path = require('node:path')
const context = { exports: {} }
vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../../src/utils/operationLogNavigation.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText, context)
const destination = context.exports.operationLogDestination
const query = { jobId: '17', createTime: ['start', 'end'], logSource: 'wrong' }
const result = destination('/infra/job-log/', query, '#evidence')
assert.equal(result.path, '/system/log/operate-log')
assert.equal(result.query.logSource, 'job')
assert.equal(result.query.jobId, '17')
assert.equal(result.query.createTime, query.createTime)
assert.equal(result.hash, '#evidence')
assert.equal(query.logSource, 'wrong')
assert.equal(destination('/system/log/operate-log', {}), undefined)
assert.equal(destination('/mes/pro/feedback', {}), undefined)
assert.equal(destination('/pay/notify', {}).query.logSource, 'payment')
console.log('operation log navigation: passed')
// Exercise the actual cold-start redirect block with Vue Router, then the old-log migration.
const { createRouter, createMemoryHistory } = require('vue-router')
const router = createRouter({ history: createMemoryHistory(), routes: [
  { path: '/:pathMatch(.*)*', component: {} }
] })
const guard = fs.readFileSync(path.join(__dirname, '../../src/permission.ts'), 'utf8')
const coldStart = guard.slice(guard.indexOf('        const redirectPath ='), guard.indexOf('        next(nextData)') + '        next(nextData)'.length)
const run = new Function('router', 'to', 'from', 'next', ts.transpileModule(coldStart, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText)
for (const viaLogin of [false, true]) {
  const original = '/system/log/login-log?e2e=operation-logs&tag=first&tag=second&value=a%23b%26c%25&empty#history'
  const to = router.resolve(viaLogin ? '/login' : original)
  const from = { query: viaLogin ? { redirect: original } : {} }
  let next
  run(router, to, from, value => { next = value })
  const migrated = destination(next.path, next.query, next.hash)
  const resolved = router.resolve(migrated)
  assert.equal(resolved.hash, '#history')
  assert.equal(resolved.query.e2e, 'operation-logs')
  assert.deepEqual(resolved.query.tag, ['first', 'second'])
  assert.equal(resolved.query.value, 'a#b&c%')
  assert.equal(resolved.query.empty, null)
  assert.equal(resolved.query.logSource, 'login')
}
console.log('cold-start query and hash preservation: passed')
