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
const helpers = {}
vm.runInNewContext(transpile(fs.readFileSync('src/views/dcc/controlled-file/browser/qms-grants.ts', 'utf8')), { exports: helpers })
const grant = (folderId = '1') => ({ folderId, path: '根 / 子', revision: 'rev', direct: [], deptIds: [], userIds: [] })
const options = () => ({ departments: [], users: {list: [{ id: '2', selectable: true }],total: 3},
  selected: [], eligibleIds: ['2','3'], eligible: 2, preview: 'verified' })

function host(request) {
  const source = component('QmsFolderDownloadGrants').scriptSetup.content
    .replace(/^import .*$/gm, '')
    .replace('defineExpose({ open })',
      'Object.assign(exports,{open,save,pin,review,deptIds,userIds,error,loaded,visible,batch,undo,toggle,dirty,restore,close,switchTab})')
  const c = { exports: {}, ref: vue.ref, reactive: vue.reactive, computed: vue.computed, ...helpers,
    request: { post: async () => options(), ...request }, clearTimeout, setTimeout, defineEmits: () => () => {},
    ElMessage: { success() {}, info() {} }, ElMessageBox: { confirm: async () => true } }
  vm.runInNewContext(transpile(source), c)
  return c.exports
}

test('preserves long IDs and submits only reviewed direct grants', async () => {
  const calls = []
  const h = host({
    get: async () => ({ ...grant('123'), inheritedFrom: [{ folderId: '12', deptIds: ['7'], userIds: [] }],
      deptIds: ['9223372036854775000'], userIds: ['72'] }),
    put: async request => { calls.push(request); return true }
  })
  await h.open('123', '目录')
  assert.equal(h.loaded.value, true)
  assert.equal(h.deptIds.value[0], '9223372036854775000')
  await h.save()
  assert.equal(calls.length, 0)
  await h.toggle('USER','72')
  await h.review()
  await h.save()
  assert.equal(calls.length, 0)
  h.pin.value = 'test-pin'
  await Promise.all([h.save(), h.save()])
  assert.equal(h.pin.value, '')
  assert.equal(calls[0].url, '/dcc/qms-folder-download-grants/123')
  assert.equal(calls.length, 1)
  assert.deepEqual(JSON.parse(JSON.stringify(calls[0].data)),
    {deptIds:['9223372036854775000'],userIds:[],revision:'rev',preview:'verified',signaturePassword:'test-pin'})
  assert.equal(h.visible.value, false)
})

test('load failure or a mismatched folder blocks saving', async () => {
  let writes = 0
  const h = host({ get: async () => { throw Error('权限不足') }, put: async () => writes++ })
  await h.open('1', '目录')
  await h.save()
  assert.equal(h.error.value, '权限不足')
  const mismatch = host({ get: async () => grant('2'), put: async () => writes++ })
  await mismatch.open('1', '目录')
  await mismatch.save()
  assert.equal(mismatch.loaded.value, false)
  assert.equal(writes, 0)
})

test('save conflict keeps draft, refresh merges concurrent additions', async () => {
  const h = host({ get: async () => grant(), put: async () => { throw Error('保存冲突') } })
  await h.open('1', '目录')
  await h.toggle('USER','7')
  await h.review()
  h.pin.value = 'test-pin'
  await h.save()
  assert.equal(h.visible.value, true)
  assert.equal(h.error.value, '保存冲突')
  assert.equal(h.userIds.value.join(','),'7')
  assert.equal(helpers.mergeDraft(['1'],['7'],['1','3']).join(','),'3,7')
})

test('late response from a previous folder never overwrites the new selection', async () => {
  let resolveOld
  const first = new Promise(resolve => { resolveOld = resolve })
  const h = host({ get: async ({ url }) => url.endsWith('/1') ? first : { ...grant('2'), userIds: ['22'] } })
  const old = h.open('1', '上一个目录')
  await h.open('2', '当前目录')
  resolveOld({ ...grant('1'), userIds: ['11'] })
  await old
  assert.equal(h.userIds.value.join(','), '22')
})

test('page and all results are distinct, undo preserves existing people and later changes', async () => {
  const requests = []
  const h = host({get: async () => ({...grant(), userIds:['1']}), post:async r=>{requests.push(r.data);return options()}})
  await h.open('1','目录')
  await h.batch(false)
  assert.equal(h.userIds.value.join(','),'1,2')
  await h.undo()
  await h.batch(true)
  assert.equal(h.userIds.value.join(','),'1,2,3')
  await h.toggle('TREE','55')
  await h.switchTab('lookup')
  assert.equal(requests.at(-1).draft,null)
  await h.switchTab('manage')
  await h.undo()
  assert.equal(h.userIds.value.join(','),'1')
  assert.equal(h.deptIds.value.join(','),'55')
  await h.restore()
  assert.equal(h.dirty.value,false)
})

test('removed objects can be recovered separately from overlapping sources', () => {
  const original = [{id:'1',type:'DEPT',name:'部门'},{id:'1',type:'USER',name:'同名'}]
  const selected = [original[0], {id:'2',type:'USER',name:'同名'}]
  const changes = helpers.selectedTargets(original,selected,'变更','同名')
  assert.equal(changes.map(c=>c.state).join(','),'新增,待移除')
})

test('only QMS recognizes folder grants and only the server management decision enables the button', () => {
  const source = component('ProjectBrowserPanel').scriptSetup.content
  const ast = ts.createSourceFile('p.ts', source, ts.ScriptTarget.Latest, true)
  const declaration = name => ast.statements.find(n =>
    n.declarationList?.declarations.some(d => d.name.text === name)).getText(ast)
  const c = {
    exports: {}, props: vue.reactive({ libraryScope: 'QMS' }), grantAllowed: vue.ref(false),
    libraryCanEdit: vue.ref(false), computed: vue.computed
  }
  vm.runInNewContext(transpile([declaration('canDownloadLibraryFile'), declaration('canGrantQmsFolder'),
    'Object.assign(exports,{canDownloadLibraryFile,canGrantQmsFolder})'].join('\n')), c)
  const { canDownloadLibraryFile: allowed, canGrantQmsFolder: manage } = c.exports
  assert.equal(allowed({}), false)
  assert.equal(allowed({ canDownloadOriginal: true }), true)
  assert.equal(allowed({ canDownloadOriginal: false }), false)
  assert.equal(manage.value, false)
  c.grantAllowed.value = true
  assert.equal(manage.value, true)
  c.props.libraryScope = 'GENERAL'
  assert.equal(manage.value, false)
  assert.equal(allowed({ canDownloadOriginal: true }), false)
  c.libraryCanEdit.value = true
  assert.equal(allowed({}), true)
})

test('folder grants do not introduce a preview path', () => {
  const source = component('ProjectBrowserPanel').scriptSetup.content
  assert.doesNotMatch(source, /folderPreview|ProtectedPdfViewer/)
  assert.match(source, /await preview\(row, bodyReadContext\)/)
})

test('library files table hides reference counts and management actions for library readers', () => {
  const template = component('ProjectFolderFileTable').template.content
  assert.match(template, /v-if="!readOnly" label="引用情况"/)
  assert.match(template, /v-if="canManage \?/)
  assert.match(template, /v-if="canDelete && !row.file.folderGrantOnly"/)
})

test('browse requests use a separate scope and only send the PIN at confirmation', async () => {
  const reads = [], writes = []
  const h = host({
    get: async req => { reads.push(req); return grant() },
    post: async req => { reads.push(req); return options() },
    put: async req => { writes.push(req); throw Error('签名失败') }
  })
  await h.open('1','目录','BROWSE')
  await h.toggle('USER','72')
  await h.review()
  h.pin.value = 'test-pin'
  await h.save()
  assert.ok(reads.length >= 2)
  assert.ok(reads.every(req => req.url.startsWith('/dcc/qms-folder-browse-grants/1') && !JSON.stringify(req).includes('test-pin')))
  assert.equal(writes[0].url, '/dcc/qms-folder-browse-grants/1')
  assert.equal(writes[0].data.signaturePassword, 'test-pin')
  assert.equal(h.pin.value, '')
  assert.equal(h.visible.value, true)
  assert.equal(h.error.value, '签名失败')
})
