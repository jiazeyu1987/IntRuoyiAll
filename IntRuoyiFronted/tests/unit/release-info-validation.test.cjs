const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const moduleExports = {}
const helper = ts.transpileModule(fs.readFileSync(path.join(root, 'src/components/ReleaseInfoDock/releaseInfo.ts'), 'utf8'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
Function('exports', helper)(moduleExports)
const { readReleaseInfo } = moduleExports
const jsonResponse = value => new Response(JSON.stringify(value), { headers: { 'content-type': 'application/json; charset=utf-8' } })

test('valid release metadata remains readable', async () => {
  const value = { releaseTag: '2026-11-14-14-12-24', changeSet: { gitChanges: ['修复签名详情'] } }
  assert.deepEqual(await readReleaseInfo(jsonResponse(value)), value)
})
test('HTML, missing resources and broken JSON provide actionable errors', async () => {
  await assert.rejects(readReleaseInfo(new Response('<!DOCTYPE html>', { headers: { 'content-type': 'text/html' } })), /返回的内容不是版本信息/)
  await assert.rejects(readReleaseInfo(new Response('', { status: 404 })), /版本信息请求未成功/)
  await assert.rejects(readReleaseInfo(new Response('{', { headers: { 'content-type': 'application/json' } })), /版本信息内容格式错误/)
})
test('invalid release tags and malformed change lists fail before rendering', async () => {
  for (const value of [null, [], {}, { releaseTag: 123 }, { releaseTag: ' ' }]) {
    await assert.rejects(readReleaseInfo(jsonResponse(value)), /缺少有效的发布版本/)
  }
  for (const changeSet of [null, [], 'text', { gitChanges: 'text' }, { gitChanges: [1] }]) {
    await assert.rejects(readReleaseInfo(jsonResponse({ releaseTag: '2026-11-14-14-12-24', changeSet })), /版本变化说明格式错误/)
  }
})
function dock(development, response, clipboard = { writeText: async () => {} }) {
  const notifications = []
  const source = parse(fs.readFileSync(path.join(root, 'src/components/ReleaseInfoDock/ReleaseInfoDock.vue'), 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('dock.ts', source, ts.ScriptTarget.Latest, true)
  const script = ast.statements.filter(s => !ts.isImportDeclaration(s)).map(s => s.getText(ast)).join('\n')
    .replaceAll('import.meta.env.DEV', String(development)).replaceAll('import.meta.env.BASE_URL', "'/app/'")
  const code = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  let mounted
  const requests = []
  const state = Function('defineProps', 'ref', 'computed', 'onMounted', 'readReleaseInfo', 'fetch', 'useMessage', 'navigator', `${code}; return {statusText, loadError, copyVersion};`)(
    () => ({ collapsed: false }),
    vue.ref, vue.computed, fn => { mounted = fn }, readReleaseInfo, async url => { requests.push(url); if (response instanceof Error) throw response; return response }, () => ({ success: text => notifications.push(text), error: text => notifications.push(text) }), { clipboard })
  return { state, requests, notifications, mount: () => mounted() }
}
test('development identifies itself explicitly and never requests nonexistent published metadata', async () => {
  const { state, requests, mount } = dock(true)
  await mount()
  assert.deepEqual(requests, [])
  assert.equal(state.statusText.value, '本地开发')
  assert.equal(state.loadError.value, '')
})
test('published mode reads metadata under the application base path and displays the release date', async () => {
  const { state, requests, mount } = dock(false, jsonResponse({ releaseTag: '2026-11-14-14-12-24' }))
  await mount()
  assert.deepEqual(requests, ['/app/release-info.json'])
  assert.equal(state.statusText.value, '版本 2026-11-14')
  assert.equal(state.loadError.value, '')
})
test('published mode exposes an HTML metadata response as failure, without inventing a release', async () => {
  const { state, mount } = dock(false, new Response('<!DOCTYPE html>', { headers: { 'content-type': 'text/html' } }))
  await mount()
  assert.equal(state.statusText.value, '版本信息读取失败')
  assert.match(state.loadError.value, /返回的内容不是版本信息/)
})

test('published mode reports a network failure in readable Chinese without exposing the fetch exception', async () => {
  const { state, mount } = dock(false, new TypeError('Failed to fetch: internal transport detail'))
  await mount()
  assert.equal(state.statusText.value, '版本信息读取失败')
  assert.match(state.loadError.value, /无法连接版本信息服务/)
  assert.doesNotMatch(state.loadError.value, /Failed to fetch|internal transport detail/)
})


test('real source repository manifests remain readable and malformed entries fail', async () => {
  const repo = { name: 'IntRuoyiAll', pathRole: 'frontend', commit: 'b711b76a32', branch: 'int_main', dirty: false, dirtySummaryHash: null }
  const value = { releaseTag: '2026-12-08-12-34-56', sourceRepos: [repo] }
  assert.deepEqual(await readReleaseInfo(jsonResponse(value)), value)
  for (const sourceRepos of [123, {}, null, [{ ...repo, commit: 123 }], [{ ...repo, dirty: 'false' }]]) {
    await assert.rejects(readReleaseInfo(jsonResponse({ releaseTag: value.releaseTag, sourceRepos })), /源码仓库格式错误/)
  }
})

test('copy preserves the full version and exposes clipboard failure', async () => {
  const copied = []
  const success = dock(true, undefined, { writeText: async value => copied.push(value) })
  await success.state.copyVersion('2026-12-08-12-34-56')
  assert.deepEqual(copied, ['2026-12-08-12-34-56'])
  assert.deepEqual(success.notifications, ['已复制'])
  const failure = dock(true, undefined, { writeText: async () => { throw new Error('denied') } })
  await failure.state.copyVersion('full-commit')
  assert.deepEqual(failure.notifications, ['复制失败，请手动选择文本复制'])
})
