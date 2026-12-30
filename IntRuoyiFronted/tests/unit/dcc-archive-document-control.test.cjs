const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = 'src/views/dcc/controlled-file/'
const source = fs.readFileSync(root + 'browser/index.vue', 'utf8')
const ast = ts.createSourceFile('browser.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const { computed, ref, watch } = require('vue')
const { setImmediate: flushPromises } = require('node:timers/promises')
const start = ast.statements.findIndex(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.text === 'archiveAdmin'))
const end = ast.statements.findIndex((s, i) => i > start && ts.isExpressionStatement(s) && s.getText(ast).startsWith('watch(browserMode,'))
const access = ast.statements.slice(start, end + 1).map(s => s.getText(ast)).join('\n')
const script = ts.transpileModule(access + '\nexports = { showArchiveTab, canAccessArchive, archiveCheckError, checkingArchive }', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function browser(roles, granted, refresh, mode = 'project') {
  const browserMode = ref(mode)
  const context = { userStore: { getRoles: roles, setUserInfoAction: refresh }, computed, ref, watch, browserMode,
    checkPermi: ([key]) => key === 'dcc:controlled-file:archive:query' && granted.value }
  vm.runInNewContext(script, context)
  return { ...context.exports, browserMode }
}

test('document control sees the top-level tab, archive contents still require a grant', () => {
  for (const roles of [[], ['super_admin'], ['tenant_admin'], ['dcc_project_leader'], ['dcc_uncontrolled_upload_v2'], ['dcc_20261203_910233'], ['dcc_20261203_910233', 'doc_control']]) {
    for (const granted of [false, true]) {
      const state = browser(roles, ref(granted))
      const admin = roles.includes('super_admin') || roles.includes('tenant_admin')
      assert.equal(state.showArchiveTab.value, admin || roles.includes('doc_control'))
      assert.equal(state.canAccessArchive.value, admin || (roles.includes('doc_control') && granted))
    }
  }
  assert.match(source, /<el-radio-button v-if="showArchiveTab" value="archive">作废文件夹/)
  assert.match(source, /<ArchiveBrowserPanel v-if="browserMode === 'archive' && canAccessArchive"/)
})

test('opening the tab refreshes a missing grant and direct links fail closed on errors', async () => {
  const granted = ref(false)
  const state = browser(['doc_control'], granted, async () => { granted.value = true })
  assert.equal(state.canAccessArchive.value, false)
  state.browserMode.value = 'archive'
  await flushPromises()
  assert.equal(state.canAccessArchive.value, true)
  const missing = browser(['doc_control'], ref(false), async () => {}, 'archive')
  await flushPromises()
  assert.equal(missing.canAccessArchive.value, false)
  assert.equal(missing.checkingArchive.value, false)
  const denied = browser(['doc_control'], ref(false), async () => { throw Error('offline') }, 'archive')
  await flushPromises()
  assert.equal(denied.canAccessArchive.value, false)
  assert.match(denied.archiveCheckError.value, /失败/)
  assert.equal(denied.checkingArchive.value, false)
})

test('archive panel and obsolete-reference indicator compile without the retired application workflow', () => {
  for (const file of ['browser/index.vue', 'browser/ArchiveBrowserPanel.vue', 'shared/ArchiveDownloadEntry.vue']) {
    const source = fs.readFileSync(root + file, 'utf8')
    const { descriptor, errors } = parse(source)
    assert.deepEqual(errors, [])
    compileScript(descriptor, { id: file })
    assert.deepEqual(compileTemplate({ id: file, filename: file, source: descriptor.template.content }).errors, [])
    assert.doesNotMatch(source, /archive-download-requests|archiveFileId|提交申请|我的下载申请|下载审批|申请下载/)
  }
})
