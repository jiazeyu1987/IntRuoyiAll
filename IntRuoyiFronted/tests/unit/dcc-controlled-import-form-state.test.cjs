const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const { body, load } = require('./dcc-detail-read-test-loader.cjs')
const qmsFolderOptions = load('src/views/dcc/controlled-file/controlled-upload/qms-folder-options.ts', {
  '../basic-data/components/project-folder-tree': load('src/views/dcc/controlled-file/basic-data/components/project-folder-tree.ts')
})
const drain = async () => { for (let i = 0; i < 30; i++) await Promise.resolve(); await vue.nextTick() }
const projects = [{ id: '11', projectName: '任务项目', projectCode: 'TASK' }, { id: '12', projectName: '另一项目', projectCode: 'NEXT' }]
const options = () => {
  const folders = [{ id: '21', parentId: '0', name: '技术资料' }, { id: '22', parentId: '21', name: '规范' }]
  return {
    projects, folders,
    qmsFolders: folders.map((folder, sortOrder) => ({ ...folder, projectCodeId: '71', sortOrder, active: true })),
    fileTypes: [{ categoryId: '31', fileTypeTaxonomyId: '41', label: '其他' }],
    departments: [{ id: '51', name: '文控' }]
  }
}
function mount(api = {}) {
  const filename = 'src/views/dcc/controlled-file/controlled-upload/index.vue'
  const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
  const script = compileScript(descriptor, { id: filename })
  assert.deepEqual(compileTemplate({ id: filename, source: descriptor.template.content, compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  const exports = {}, calls = [], navigation = []
  let uuid = 0
  new Function('exports', 'require', ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText)(exports, id => {
    if (id === 'vue') return vue
    if (id === '@/components/SignatureCredentialInput/signatureTime') return load('src/components/SignatureCredentialInput/signatureTime.ts')
    if (id === './qms-folder-options') return qmsFolderOptions
    if (id === 'vue-router') return { useRouter: () => ({ push: value => navigation.push(value) }) }
    if (id === '@/api/dcc/controlledFile/bodyReadContext') return body
    if (id === '@/utils') return { generateUUID: () => `uuid-${++uuid}` }
    if (id === '@/utils/formatTime') return { formatDateTimeValue: x => x }
    if (id === '@/api/dcc/controlledFile/controlledImports') return {
      getControlledImportOptions: async () => options(),
      getControlledImportLibrary: async scope => ({ id: scope === 'QMS' ? '71' : '72', projectName: scope, projectCode: scope }),
      getRevisionArchiveFolders: async () => [
        { id: '82', parentId: '81', name: '历史' }, { id: '81', parentId: 0, name: '制度' }
      ],
      importControlledFile: async data => { calls.push(data); return { id: '61', importSource: 'CONTROLLED_IMPORT' } }, ...api
    }
    if (id.endsWith('.vue')) return { default: {} }
    throw Error('Unexpected import: ' + id)
  })
  exports.default.render = () => vue.h('section')
  const renderer = vue.createRenderer({ createElement: () => ({ children: [] }), createComment: () => ({}), createText: () => ({}), insert: (c, p) => p.children.push(c), remove() {}, setText() {}, setElementText() {}, patchProp() {}, parentNode: () => null, nextSibling: () => null })
  const app = renderer.createApp(exports.default), host = app.mount({ children: [] })
  return { state: host.$.setupState, app, calls, navigation }
}
async function fill(c) {
  await drain(); const s = c.state
  s.projectId = '11'; await s.loadProject()
  s.folderId = '22'; s.categoryId = '31'; s.fileNumber = ' TASK-001 '; s.versionNo = ' A/1 '
  s.file = new File(['actual content'], 'original-name.pdf', { type: 'application/pdf' })
}
test('actual independent upload sends server-authorized mapping and original file, with automatic name and attachment bytes', async () => {
  const c = mount()
  try {
    await fill(c); assert.deepEqual(c.state.folderOptions.map(x => x.path), ['技术资料', '技术资料 / 规范'])
    c.state.attachmentFiles = [{ name: 'evidence.txt', raw: new File(['evidence'], 'evidence.txt', { type: 'text/plain' }) }]
    await c.state.submit(); assert.equal(c.calls.length, 1)
    assert.equal(await c.calls[0].get('attachments').text(), 'evidence')
    const data = c.calls[0]
    for (const [key, value] of Object.entries({ dccProjectCodeId: '11', projectFolderId: '22', categoryId: '31', fileTypeTaxonomyId: '41', fileNumber: 'TASK-001', versionNo: 'A/1' })) assert.equal(data.get(key), value)
    for (const key of ['controlledTime', 'effectiveTime', 'distributionDepartmentIds']) assert.equal(data.get(key), null)
    assert.equal(data.get('file').name, 'original-name.pdf')
    assert.equal(await data.get('file').text(), 'actual content')
    for (const key of ['fileName', 'uploadedBy', 'importedBy', 'importedTime', 'source']) assert.equal(data.get(key), null)
    assert.equal(c.state.result.id, '61')
  } finally { c.app.unmount() }
})
test('missing metadata, empty material and forged unauthorized IDs never post', async () => {
  const c = mount()
  try {
    await fill(c); c.state.categoryId = '999'; await c.state.submit(); assert.match(c.state.error, /当前授权/)
    c.state.categoryId = '31'; c.state.versionNo = 'I/1'; await c.state.submit(); assert.match(c.state.error, /版本格式/)
    c.state.versionNo = 'A/1'; c.state.file = new File([], 'empty.pdf'); await c.state.submit(); assert.match(c.state.error, /非空/)
    assert.equal(c.calls.length, 0)
  } finally { c.app.unmount() }
})
test('failed POST retains one idempotency key; successful next form gets a new key', async () => {
  const keys = []; let failed = true
  const c = mount({ importControlledFile: async data => { keys.push(data.get('idempotencyKey')); if (failed) { failed = false; throw Error('上传未完成') } return { id: '61' } } })
  try {
    await fill(c); const key = c.state.idempotencyKey
    await c.state.submit(); assert.match(c.state.error, /上传未完成/)
    await c.state.submit(); assert.deepEqual(keys, [key, key])
    c.state.reset(); assert.notEqual(c.state.idempotencyKey, key); assert.equal(c.state.file, undefined)
  } finally { c.app.unmount() }
})

test('upload keeps the server selected-type denial and distinct directory/configuration errors', async () => {
  for (const message of [
    ...['包装设计', '检验规范'].map(name => `当前账号无权上传“${name}”类型的文件，请选择已授权的文件类型，或联系文控管理员申请授权。`),
    '文件类型“包装设计”未配置有效且唯一的存储目录，请联系文控管理员维护。',
    '项目文件夹不存在或不属于当前项目'
  ]) {
    const c = mount({ importControlledFile: async () => { throw Error(message) } })
    try {
      await fill(c); await c.state.submit()
      assert.equal(c.state.error, message)
      assert.equal(c.state.result, undefined)
      assert.equal(c.state.submitting, false)
      assert.equal(c.state.categoryId, '31')
    } finally { c.app.unmount() }
  }
})
test('project switch clears mapping and ignores a previous project late response', async () => {
  let resolveFirst
  const c = mount({ getControlledImportOptions: id => id === '11' ? new Promise(resolve => { resolveFirst = resolve }) : Promise.resolve({ ...options(), folders: [{ id: '99', parentId: '0', name: '新项目目录' }] }) })
  try {
    await drain(); c.state.projectId = '11'; const first = c.state.loadProject()
    c.state.projectId = '12'; await c.state.loadProject(); resolveFirst(options()); await first
    assert.deepEqual(c.state.folderOptions, [{ id: '99', path: '新项目目录' }])
    assert.equal(c.state.folderId, ''); assert.equal(c.state.categoryId, '')
  } finally { c.app.unmount() }
})
test('scope and project switches clear local files, preview source and registration data before loading', async () => {
  const c = mount()
  const s = c.state
  const select = () => {
    s.selectFile({ uid: 1, name: 'main.pdf', raw: new File(['main'], 'main.pdf') })
    s.selectAttachment({}, [{ uid: 2, name: 'attachment.txt', raw: new File(['attachment'], 'attachment.txt') }])
    s.fileNumber = 'OLD-001'; s.versionNo = 'A/2'
  }
  const cleared = key => {
    assert.equal(s.file, undefined, 'preview must receive no file')
    assert.equal(s.files.length, 0)
    assert.equal(s.attachmentFiles.length, 0)
    assert.equal(s.fileNumber, '')
    assert.equal(s.versionNo, '')
    assert.notEqual(s.idempotencyKey, key)
    assert.equal(s.folderId, '')
    assert.equal(s.categoryId, '')
  }
  try {
    await fill(c)
    for (const scope of ['QMS', 'GENERAL', 'PROJECT']) {
      select(); const key = s.idempotencyKey
      s.libraryScope = scope
      const pending = s.loadScope()
      cleared(key)
      await pending
      cleared(key)
      assert.equal(s.optionsReady, scope !== 'PROJECT')
      if (scope === 'QMS') {
        const child = s.qmsFolderOptions[0].children[0]
        assert.equal(child.path, '技术资料 / 规范')
        assert.equal(child.disabled, false)
      }
    }
    for (const project of ['12', '']) {
      select(); const key = s.idempotencyKey
      s.projectId = project
      const pending = s.loadProject()
      cleared(key)
      await pending
      cleared(key)
    }
    s.projectId = '12'; await s.loadProject()
    s.folderId = '22'; s.categoryId = '31'; s.fileNumber = 'NEW-001'; s.versionNo = 'A/1'
    await s.submit()
    assert.match(s.error, /请选择非空受控文件/)
    assert.equal(c.calls.length, 0, 'the previous scope file cannot be submitted')
    s.selectFile({ uid: 3, name: 'new.pdf', raw: new File(['new'], 'new.pdf') })
    await s.submit()
    assert.equal(c.calls.length, 1)
    assert.equal(c.calls[0].get('file').name, 'new.pdf')
    assert.equal(c.calls[0].getAll('attachments').length, 0)
  } finally { c.app.unmount() }
})

test('scope option load failure keeps the new scope empty and reports the error', async () => {
  const c = mount({ getControlledImportLibrary: async () => { throw Error('无文件库编辑权限') } })
  try {
    await fill(c)
    c.state.selectAttachment({}, [{ uid: 2, raw: new File(['a'], 'a.txt') }])
    c.state.libraryScope = 'QMS'
    await c.state.loadScope()
    assert.equal(c.state.file, undefined)
    assert.equal(c.state.attachmentFiles.length, 0)
    assert.equal(c.state.optionsReady, false)
    assert.equal(c.state.error, '无文件库编辑权限')
  } finally { c.app.unmount() }
})

test('invalid project folder shape leaves form blocked and shows the real error', async () => {
  const c = mount({ getControlledImportOptions: async () => ({ ...options(), folders: [{ id: '21', parentId: '99', name: '孤立目录' }] }) })
  try {
    await drain(); c.state.projectId = '11'; await c.state.loadProject()
    assert.match(c.state.error, /上级缺失/); assert.equal(c.state.optionsReady, false)
    await c.state.submit(); assert.equal(c.calls.length, 0)
  } finally { c.app.unmount() }
})
test('future import success navigation carries canonical version context on the first detail request', async () => {
  const c = mount()
  try {
    await drain()
    c.state.result = { id: '61', versionNo: 'A/1', status: 'CONTROLLED_PENDING_EFFECTIVE', importSource: 'CONTROLLED_IMPORT' }
    c.state.openResult()
    assert.equal(c.navigation[0].path, '/dcc/controlled-file/detail/61')
    const context = body.readDccBodyReadContextRoute('61', c.navigation[0].query)
    assert.equal(context.intent, 'VERSION_HISTORY'); assert.equal(context.expectedVersionNo, 'A/1')
    assert.equal(context.bpmRound, undefined)
    assert.equal(c.navigation[0].query.from, 'controlled-import')
    assert.equal(c.navigation[0].query.management, '1')
    assert.equal(c.navigation[0].query.returnTo, '/dcc/controlled-file/controlled-upload')
    c.state.result.status = 'ACTIVE'; c.state.openResult()
    assert.equal(body.readDccBodyReadContextRoute('61', c.navigation[1].query).intent, 'DAILY')
    assert.equal(c.navigation[1].query.from, 'controlled-import')
  } finally { c.app.unmount() }
})

test('blocked duplicate type stays visible but cannot submit while a valid type can submit', async () => {
  const c = mount({ getControlledImportOptions: async () => ({ ...options(), fileTypes: [
    { categoryId: '31', fileTypeTaxonomyId: '41', label: '有效类型' },
    { categoryId: '32', fileTypeTaxonomyId: '42', label: '重复类型（关联多个启用文件类别）', uploadBlocker: '关联多个启用文件类别' }
  ] }) })
  try {
    await fill(c); assert.equal(c.state.options.fileTypes.length, 2)
    c.state.categoryId = '32'; await c.state.submit(); assert.match(c.state.error, /多个启用/); assert.equal(c.calls.length, 0)
    c.state.categoryId = '31'; await c.state.submit(); assert.equal(c.calls.length, 1)
    const source = fs.readFileSync('src/views/dcc/controlled-file/controlled-upload/index.vue', 'utf8')
    assert.match(source, /:disabled="Boolean\(item.uploadBlocker\)"/)
  } finally { c.app.unmount() }
})

test('controlled upload only normalizes manually entered fields and keeps the exact original name', async () => {
  for (const slash of ['/', '∕', '／', '⁄']) {
    const c = mount()
    try {
      await fill(c)
      const filename = 'INT∕QP（E∕0）2025年质量方针与目标.pdf'
      c.state.file = new File(['original'], filename, { type: 'application/pdf' })
      c.state.fileNumber = ''
      c.state.versionNo = ''
      await c.state.submit()
      assert.equal(c.calls.length, 0)
      assert.equal(c.state.fileNumber, '')
      assert.equal(c.state.versionNo, '')
      c.state.fileNumber = ` Int ${slash} Pd ${slash} 7.1-01 `
      c.state.versionNo = ` e ${slash} 2 `
      await c.state.submit()
      assert.equal(c.calls.length, 1)
      assert.equal(c.calls[0].get('fileNumber'), 'INT/PD/7.1-01')
      assert.equal(c.calls[0].get('versionNo'), 'E/2')
      assert.equal(c.calls[0].get('file').name, filename)
    } finally { c.app.unmount() }
  }
})

test('offline revisions bind the chosen source, require evidence and explicit confirmation', async () => {
  const c = mount()
  try {
    await fill(c)
    const s = c.state
    s.offline = true
    s.switchMode()
    await s.chooseSource({ id: '44', categoryId: '31', fileNumber: 'OLD', fileName: '旧文件', versionNo: 'A/0' }, '21')
    assert.equal(s.folderId, '21')
    s.archiveFolder = '82'
    assert.equal(s.archivePath, '作废文件夹 / 制度 / 历史')
    const select = name => s.selectFile({ raw: new File(['body'], name) })
    select('INT∕QP（E∕0）质量方针.pdf')
    assert.deepEqual([s.fileNumber, s.versionNo, s.fileName], ['INT/QP', 'E/0', '质量方针'])
    s.included = false
    s.changeForms = [{ raw: new File(['form'], 'old.pdf') }]
    select('QP-001 文件控制程序 A1.pdf')
    assert.deepEqual([s.fileNumber, s.versionNo, s.fileName], ['QP-001', 'A/1', '文件控制程序'])
    assert.equal(s.included, undefined)
    assert.equal(s.changeForms.length, 0)
    await s.submit()
    assert.match(s.error, /请确认/)
    s.included = false
    await s.submit()
    assert.match(s.error, /单独上传/)
    s.changeForms = [{ raw: new File(['form'], 'form.pdf') }]
    s.fileName = '修正名称'
    await s.submit()
    assert.equal(s.confirming, true)
    assert.equal(c.calls.length, 0)
    await s.confirmRevision()
    assert.equal(c.calls.length, 0)
    assert.match(s.error, /电子签名/)
    s.signature.bind(() => ({ signatureBusinessOccurredAt: '2026-01-01T12:00:00' }))
    s.credential = 'test-credential'
    await s.confirmRevision()
    assert.equal(s.credential, '')
    assert.equal(s.confirming, false)
    const data = c.calls[0]
    assert.equal(data.get('signaturePassword'), 'test-credential')
    for (const [k, v] of Object.entries({ predecessorId: '44', originalFolderId: '21', obsoleteFolderId: '82',
      fileName: '修正名称', fileNumber: 'QP-001', versionNo: 'A/1', changeFormIncluded: 'false' })) assert.equal(data.get(k), v)
    assert.equal(data.get('changeForm').name, 'form.pdf')
    assert.equal(data.has('attachments'), false)
  } finally { c.app.unmount() }
})
test('embedded evidence needs no separate file, unknown names leave number and version empty', async () => {
  const c = mount({ getRevisionArchiveFolders: async () => [] })
  try {
    await fill(c)
    const s = c.state
    s.offline = true
    await s.chooseSource({ id: '44', categoryId: '31', fileName: '旧文件', fileNumber: 'OLD', versionNo: 'A/0' }, '21')
    s.archiveFolder = '0'
    assert.equal(s.archivePath, '作废文件夹')
    s.selectFile({ raw: new File(['body'], '新版规程.pdf') })
    assert.deepEqual([s.fileName, s.fileNumber, s.versionNo], ['新版规程', '', ''])
    s.fileNumber = 'DOC-2'
    s.versionNo = 'B/0'
    s.included = true
    await s.submit()
    s.signature.bind(() => ({}))
    s.credential = 'test-credential'
    await s.confirmRevision()
    assert.equal(c.calls[0].get('changeFormIncluded'), 'true')
    assert.equal(c.calls[0].get('obsoleteFolderId'), '0')
    assert.equal(c.calls[0].has('changeForm'), false)
  } finally { c.app.unmount() }
})

test('failed signature clears the credential and keeps the document for a new attempt', async () => {
  const c = mount({ importControlledFile: async (data, fields) => {
    assert.equal(fields.signatureBusinessOccurredAt, '2026-01-01T12:00:00')
    assert.equal(data.get('signaturePassword'), 'test-credential')
    throw new Error('签名未通过')
  } })
  try {
    await fill(c)
    const s = c.state
    s.offline = true
    await s.chooseSource({ id: '44', categoryId: '31', fileName: '旧文件', fileNumber: 'OLD', versionNo: 'A/0' }, '21')
    s.archiveFolder = '82'
    s.selectFile({ raw: new File(['body'], 'QP-001 文件控制程序 A1.pdf') })
    s.included = true
    await s.submit()
    s.signature.bind(() => ({ signatureBusinessOccurredAt: '2026-01-01T12:00:00' }))
    s.credential = 'test-credential'
    await s.confirmRevision()
    assert.equal(s.error, '签名未通过')
    assert.equal(s.credential, '')
    assert.equal(s.confirming, true)
    assert.equal(s.file.name, 'QP-001 文件控制程序 A1.pdf')
    assert.equal(s.result, undefined)
  } finally { c.app.unmount() }
})

test('search selection resolves the exact project or library and previews each document in order', async () => {
  const c = mount()
  try {
    await drain()
    const s = c.state
    s.offline = true
    s.switchMode()
    const legacy = { id: '45', categoryId: '31', fileNumber: 'QMS-E2E-1230-1205',
      fileName: 'QMS-E2E-1230-1205（A／0）升版测试.pdf', versionNo: 'A/0' }
    await s.chooseMatch({ source: legacy, libraryScope: 'PROJECT', projectId: '12', folderId: '21' })
    s.selectFile({ raw: new File(['body'], 'QMS-E2E-1230-1205（A／1）升版测试.pdf') })
    assert.deepEqual(s.issues, [])
    assert.equal(s.sourceLocation, '另一项目 / 技术资料')
    s.projects = [{ id: '12', projectName: '技术资料', projectCode: 'NEXT' }]
    assert.equal(s.sourceLocation, '技术资料')
    s.fileName = '新名称'
    assert.deepEqual(s.issues, ['名称变化：升版测试 → 新名称'])
    s.reset()
    const source = { id: '44', categoryId: '31', fileNumber: 'INT-SOP-001', fileName: '产品检验操作规程', versionNo: 'A/0' }
    for (const [libraryScope, projectId] of [['PROJECT', '12'], ['QMS', '71'], ['GENERAL', '72']]) {
      await s.chooseMatch({ source, libraryScope, projectId, folderId: '21' })
      assert.equal(s.error, '')
      assert.deepEqual([s.projectId, s.folderId, s.categoryId, s.preview], [projectId, '21', '31', 'old'])
      assert.equal(s.archiveTree[0].disabled, false)
      assert.equal(s.archiveTree[0].value, '0')
      assert.equal(s.archiveTree[0].children[0].value, '81')
      assert.equal(s.archiveTree[0].children[0].disabled, false)
      s.selectFile({ raw: new File(['body'], 'INT-SOP-001 产品检验操作规程 A1.pdf') })
      assert.deepEqual(s.issues, [])
      assert.equal(s.editing, false)
      assert.equal(s.preview, 'new')
      s.included = false
      s.changeForms = [{ raw: new File(['form'], '审批.pdf') }]
      s.previewEvidence()
      assert.equal(s.preview, 'form')
      s.clearEvidence()
      assert.equal(s.preview, 'new')
      s.reset()
      assert.equal(s.file, undefined)
      assert.equal(s.source, undefined)
      assert.equal(s.included, undefined)
    }
    await s.chooseMatch({ source, libraryScope: 'PROJECT', projectId: '11', folderId: '999' })
    assert.match(s.error, /目录已不可用/)
    assert.equal(s.source, undefined)
  } finally { c.app.unmount() }
})

test('changed fields are expanded and reused versions cannot reach signature', async () => {
  const c = mount()
  try {
    await fill(c)
    const s = c.state
    s.offline = true
    await s.chooseSource({ id: '44', categoryId: '31', fileNumber: 'QP-001', fileName: '原名', versionNo: 'A/0' }, '21')
    s.selectFile({ raw: new File(['body'], 'QP-002 新名 A0.pdf') })
    assert.equal(s.editing, true)
    assert.equal(s.issues.length, 3)
    s.archiveFolder = '22'
    s.included = true
    await s.submit()
    assert.match(s.error, /版本号相同/)
    assert.equal(s.confirming, false)
    s.versionNo = 'A/1'
    await s.submit()
    assert.match(s.error, /请选择作废文件存放目录/)
    assert.equal(s.confirming, false)
    s.archiveFolder = '82'
    s.folderId = '81'
    await s.submit()
    assert.match(s.error, /当前授权/)
    assert.equal(s.confirming, false)
    s.folderId = '21'
    await s.submit()
    assert.equal(s.confirming, true)
    assert.equal(c.calls.length, 0)
  } finally { c.app.unmount() }
})

test('archive choices are bound to the current predecessor and do not survive reset or failed lookups', async () => {
  let finish, count = 0
  const c = mount({ getRevisionArchiveFolders: async id => {
    count++
    if (id === '44') return new Promise(resolve => { finish = resolve })
    if (count === 2) throw Error('原文件已失效')
    if (count === 3) return [{ id: 90, parentId: 99, name: '缺少上级' }]
    return [{ id: 92, parentId: 0, name: '新目录' }]
  } })
  try {
    await fill(c)
    assert.equal(count, 0)
    const s = c.state
    s.offline = true
    const first = s.chooseSource({ id: '44', categoryId: '31' }, '21')
    assert.equal(s.archiveLoading, true)
    await s.chooseSource({ id: '45', categoryId: '31' }, '21')
    assert.match(s.archiveError, /原文件已失效/)
    assert.equal(s.archiveTree.length, 0)
    await s.loadArchiveFolders()
    assert.match(s.archiveError, /上级缺失/)
    assert.equal(s.archiveTree.length, 0)
    await s.loadArchiveFolders()
    s.archiveFolder = '92'
    finish([{ id: 91, parentId: 0, name: '旧目录' }])
    await first
    assert.equal(s.archivePath, '作废文件夹 / 新目录')
    assert.equal(s.archiveError, '')
    s.reset()
    assert.equal(s.archiveFolder, '')
    assert.equal(s.archiveTree.length, 0)
  } finally { c.app.unmount() }
})
