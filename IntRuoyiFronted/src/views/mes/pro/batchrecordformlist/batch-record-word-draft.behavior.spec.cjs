const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { computed, reactive, ref } = require('vue')
const compiler = require('vue/compiler-sfc')
const read = (file) => fs.readFileSync(path.resolve(__dirname, file), 'utf8')
const view = read('index.vue')

function load(source, names, deps) {
  const body = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)?.[1] || source
  const ast = ts.createSourceFile('source.ts', body, ts.ScriptTarget.Latest, true)
  const statements = ast.statements.filter((s) => ts.isVariableStatement(s) &&
    s.declarationList.declarations.every((d) => names.includes(d.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = statements.map((s) => s.getText(ast).replace(/^export\s+/, '')).join('\n')
  const script = ts.transpileModule(code + `\nreturn {${names.join(',')}}`, {
    compilerOptions: { target: ts.ScriptTarget.ES2020 }
  }).outputText
  return new Function(...Object.keys(deps), script)(...Object.values(deps))
}

function createPage(api) {
  const wordImportDialog = reactive({ mode: 'DRAFT_ONLY', selectedFormSlotType: 'MAIN', visible: true,
    file: { name: '生产记录.doc' }, selectedDccProjectCodeId: '2116486795646726145' })
  const state = load(view, ['isMainWordImport', 'isDraftOnly', 'canSaveDraft', 'wordPreviewGeneration',
    'resetWordImportPreflightState', 'clearWordImportState', 'resolveWordImportRouteKey', 'loadWordImportPreflight',
    'saveWordDraft', 'confirmWordImportDialog'], {
    computed, wordImportDialog, wordImportFileInputRef: ref(), wordImporting: ref(false),
    DEFAULT_WORD_IMPORT_FORM_SLOT_TYPE: 'MAIN', BatchRecordReportApi: api,
    resolveWordImportSubjectName: () => '产品甲', resolveErrorMessage: e => e.message,
    getSelectedWordImportProject: () => ({ projectName: '产品甲', id: wordImportDialog.selectedDccProjectCodeId }),
    queryParams: {}, getList: async () => {}, message: { success() {}, error() {} }
  })
  return { ...state, dialog: wordImportDialog }
}

const preview = { tables: [{ rows: [[{ text: '原始正文' }]] }], targetVersionNo: 'V1.0', snapshotToken: 'token', changes: [], blockers: [] }

test('draft requests include the real file and exact project ID, never route rebuild or approval flags', async () => {
  const calls = []
  const { BatchRecordReportApi: api } = load(read('../../../../api/mes/pro/batchrecordreport/index.ts'),
    ['WORD_IMPORT_REQUEST_TIMEOUT', 'wordDraftData', 'BatchRecordReportApi'],
    { request: { upload: async options => { calls.push(options); return { data: preview } } } })
  const file = new Blob(['正文'])
  const input = { file, routeKey: 'B', batchRecordName: '产品甲', dccProjectCodeId: '2116486795646726145' }
  await api.previewWordDraft(input)
  await api.importWordDraft(input, 'token')
  assert.match(calls[0].url, /draft-preview$/)
  assert.match(calls[1].url, /draft-only$/)
  for (const { data } of calls) {
    assert.equal(data.get('importMode'), 'DRAFT_ONLY')
    assert.equal(await data.get('file').text(), '正文')
    assert.equal(data.get('dccProjectCodeId'), input.dccProjectCodeId)
    assert.ok(![...data.keys()].some(k => /^(upgrade|rebuild|selected|routeUpgrade|importAction)/.test(k)))
  }
  assert.equal(calls[1].data.get('snapshotToken'), 'token')
})

test('stale preview cannot overwrite a newer blocked file or enable submission', async () => {
  let finish
  const page = createPage({ previewWordDraft: ({ file }) => file.name === '生产记录.doc'
    ? new Promise(resolve => { finish = resolve }) : { ...preview, blockers: ['工序不匹配'] } })
  const older = page.loadWordImportPreflight()
  page.dialog.file = { name: '另一份.doc' }
  await page.loadWordImportPreflight()
  finish(preview)
  await older
  assert.deepEqual(page.dialog.draftPreview.blockers, ['工序不匹配'])
  assert.equal(page.canSaveDraft.value, false)
  await page.confirmWordImportDialog()
  assert.equal(page.dialog.visible, true)
})

test('first import submits once to the draft endpoint, without entering automatic approval', async () => {
  const calls = []
  const page = createPage({ previewWordDraft: async () => preview, importWordDraft: async (input, token) => {
    calls.push({ input, token })
    return { versionNo: 'V1.0', versionStatus: 'DRAFT', batchRecordVersionId: '19', updatedCount: 0, createdCount: 1 }
  } })
  await page.loadWordImportPreflight()
  assert.equal(page.canSaveDraft.value, true)
  await Promise.all([page.confirmWordImportDialog(), page.confirmWordImportDialog()])
  assert.equal(calls.length, 1)
  assert.equal(calls[0].token, 'token')
  assert.equal(page.dialog.visible, false)
  assert.equal(page.canSaveDraft.value, false)
})

test('a failed or unexpected receipt invalidates the preview, never assumes success', async () => {
  const page = createPage({ previewWordDraft: async () => preview, importWordDraft: async () => ({ versionStatus: 'APPROVED' }) })
  await page.loadWordImportPreflight()
  await page.confirmWordImportDialog()
  assert.equal(page.dialog.visible, true)
  assert.equal(page.canSaveDraft.value, false)
  assert.match(page.dialog.preflightErrorMessage, /回执/)
})

test('independent approval is limited to identified Word drafts, with permission and ready evidence', () => {
  const current = ref({ versionStatus: 'DRAFT' })
  const diff = ref({ items: [], approvalReady: true })
  let authorized = true
  const { canSubmit } = load(read('BatchRecordVersionReviewDialog.vue'), ['isWordDraft', 'canSubmit'], {
    computed, version: current, diff, busy: ref(false), recheckRequired: ref(false), pendingAttempt: ref(),
    errorMessage: ref(''), hasPermission: () => authorized, SUBMIT_PERMISSION: 'mes:pro-batch-record-template:version-approve'
  })
  assert.equal(canSubmit.value, false)
  diff.value.items.push({ diffType: 'WORD_DRAFT_ONLY' })
  assert.equal(canSubmit.value, true)
  diff.value.approvalReady = false
  assert.equal(canSubmit.value, false)
  authorized = false
  diff.value.approvalReady = true
  assert.equal(canSubmit.value, false)
})

test('all changed Vue templates compile; Word cells are interpolated as text', () => {
  for (const filename of ['index.vue', 'BatchRecordWordDraftPreview.vue', 'BatchRecordVersionReviewDialog.vue']) {
    const { descriptor, errors } = compiler.parse(read(filename), { filename })
    assert.deepEqual(errors, [])
    const script = compiler.compileScript(descriptor, { id: 'word-draft' })
    const result = compiler.compileTemplate({ id: 'word-draft', filename, source: descriptor.template.content,
      compilerOptions: { bindingMetadata: script.bindings } })
    assert.deepEqual(result.errors, [])
    if (filename.includes('WordDraft')) {
      assert.match(descriptor.template.content, /{{ cell.text }}/)
      assert.doesNotMatch(descriptor.template.content, /v-html/)
    }
  }
})
