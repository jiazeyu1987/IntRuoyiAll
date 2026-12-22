const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')

const component = name =>
  parse(fs.readFileSync('src/views/dcc/controlled-file/browser/' + name + '.vue', 'utf8')).descriptor
const transpile = source => ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText
const choices = { departments: [], users: [] }
const grant = (folderId = '1') => ({ folderId, inheritedFrom: [], deptIds: [], userIds: [] })

function host(request) {
  const source = component('QmsFolderDownloadGrants').scriptSetup.content
    .replace(/^import .*$/gm, '')
    .replace('defineExpose({ open })',
      'Object.assign(exports,{open,save,deptIds,userIds,inheritedFrom,error,loaded,visible})')
  const c = { exports: {}, ref: vue.ref, reactive: vue.reactive, request, ElMessage: { success() {} } }
  vm.runInNewContext(transpile(source), c)
  return c.exports
}

test('preserves long IDs and only revokes direct grants', async () => {
  const calls = []
  const h = host({
    get: async ({ url }) => url.endsWith('/options') ? choices : {
      folderId: '123', inheritedFrom: [{ folderId: '12', deptIds: ['7'], userIds: [] }],
      deptIds: ['9223372036854775000'], userIds: ['72']
    },
    put: async request => calls.push(request)
  })
  await h.open('123', '目录')
  assert.equal(h.loaded.value, true)
  assert.equal(h.deptIds.value[0], '9223372036854775000')
  assert.equal(h.inheritedFrom.value[0].deptIds[0], '7')
  h.deptIds.value = []
  h.userIds.value = []
  await h.save()
  assert.equal(calls[0].url, '/dcc/qms-folder-download-grants/123')
  assert.equal(JSON.stringify(calls[0].data), '{"deptIds":[],"userIds":[]}')
  assert.equal(h.visible.value, false)
})

test('load failure or a mismatched folder blocks saving', async () => {
  let writes = 0
  const h = host({ get: async () => { throw Error('权限不足') }, put: async () => writes++ })
  await h.open('1', '目录')
  await h.save()
  assert.equal(h.error.value, '权限不足')
  const mismatch = host({ get: async ({ url }) => url.endsWith('/options') ? choices : grant('2'),
    put: async () => writes++ })
  await mismatch.open('1', '目录')
  await mismatch.save()
  assert.equal(mismatch.loaded.value, false)
  assert.equal(writes, 0)
})

test('save failure keeps the current dialog open', async () => {
  const h = host({
    get: async ({ url }) => url.endsWith('/options') ? choices : grant(),
    put: async () => { throw Error('保存冲突') }
  })
  await h.open('1', '目录')
  await h.save()
  assert.equal(h.visible.value, true)
  assert.equal(h.error.value, '保存冲突')
})

test('late response from a previous folder never overwrites the new selection', async () => {
  let resolveOld
  const first = new Promise(resolve => { resolveOld = resolve })
  const h = host({
    get: async ({ url }) => url.endsWith('/options') ? choices : url.endsWith('/1') ? first
      : { ...grant('2'), userIds: ['22'] }
  })
  const old = h.open('1', '上一个目录')
  await h.open('2', '当前目录')
  resolveOld({ ...grant('1'), userIds: ['11'] })
  await old
  assert.equal(h.userIds.value.join(','), '22')
})

test('only QMS recognizes folder grants and only doc_control can manage them', () => {
  const source = component('ProjectBrowserPanel').scriptSetup.content
  const ast = ts.createSourceFile('p.ts', source, ts.ScriptTarget.Latest, true)
  const declaration = name => ast.statements.find(n =>
    n.declarationList?.declarations.some(d => d.name.text === name)).getText(ast)
  const c = {
    exports: {}, props: vue.reactive({ libraryScope: 'QMS' }), user: vue.reactive({ getRoles: [] }),
    libraryCanEdit: vue.ref(false), computed: vue.computed
  }
  vm.runInNewContext(transpile([declaration('canDownloadLibraryFile'), declaration('canGrantQmsFolder'),
    'Object.assign(exports,{canDownloadLibraryFile,canGrantQmsFolder})'].join('\n')), c)
  const { canDownloadLibraryFile: allowed, canGrantQmsFolder: manage } = c.exports
  assert.equal(allowed({}), false)
  assert.equal(allowed({ canDownloadOriginal: true }), true)
  assert.equal(allowed({ canDownloadOriginal: false }), false)
  assert.equal(manage.value, false)
  c.user.getRoles = ['doc_control']
  assert.equal(manage.value, true)
  c.props.libraryScope = 'GENERAL'
  assert.equal(manage.value, false)
  assert.equal(allowed({ canDownloadOriginal: true }), false)
  c.libraryCanEdit.value = true
  assert.equal(allowed({}), true)
})

test('a folder-only grant opens the protected body without loading project details', async () => {
  const source = component('ProjectBrowserPanel').scriptSetup.content
  const ast = ts.createSourceFile('p.ts', source, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.find(n => n.declarationList?.declarations.some(
    d => d.name.text === 'previewRow')).getText(ast)
  const navigated = []
  const c = {
    exports: {}, props: { libraryScope: 'QMS' }, state: { error: '' },
    folderPreview: vue.ref(), folderPreviewVisible: vue.ref(false),
    preview: async row => navigated.push(row)
  }
  vm.runInNewContext(transpile(declaration + '\nexports.previewRow=previewRow'), c)
  const row = {
    folderGrantOnly: true, controlledFileId: '1001', currentActiveControlledFileId: '1001',
    status: 'ACTIVE', executable: true, canPreview: true
  }
  await c.exports.previewRow(row)
  assert.equal(c.folderPreview.value.controlledFileId, '1001')
  assert.equal(c.folderPreviewVisible.value, true)
  c.folderPreviewVisible.value = false
  await c.exports.previewRow({ ...row, currentActiveControlledFileId: '1002' })
  assert.match(c.state.error, /不可预览/)
  assert.equal(c.folderPreviewVisible.value, false)
  assert.equal(navigated.length, 0)
  await c.exports.previewRow({ ...row, folderGrantOnly: false })
  assert.equal(navigated.length, 1)
})

test('library files table hides reference counts and management actions for library readers', () => {
  const template = component('ProjectFolderFileTable').template.content
  assert.match(template, /v-if="!readOnly" label="引用情况"/)
  assert.match(template, /v-if="canManage \?/)
  assert.match(template, /v-if="canDelete && !row.file.folderGrantOnly"/)
})
