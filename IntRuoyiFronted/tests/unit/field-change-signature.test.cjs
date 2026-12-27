const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileTemplate } = require('vue/compiler-sfc')

const file = 'src/views/mes/pro/edhr/ExecutionPage.vue'
const { descriptor, errors } = parse(fs.readFileSync(file, 'utf8'))
assert.deepEqual(errors, [])
const script = ts.createSourceFile('form.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = [
  'fieldAuditOpenGateError', 'fieldAuditBaseReady', 'canSaveFieldAuditChanges', 'fieldAuditSaveGateError',
  'hasPendingFieldChanges', 'hasPendingAttachmentChanges', 'hasPendingFieldAuditChanges',
  'createFieldAuditIdempotencyKey', 'buildFieldAuditChangeRequest', 'buildAttachmentChangeRequest',
  'buildPendingAuditChanges', 'changeContext', 'closeChangeSignDialog', 'openChangeSignDialog',
  'handleSignFieldChanges', 'normalizeSignatureActionType', 'resolveSignatureCellActionDisabledReason',
  'handleSignatureCellAction', 'formReviewSignGateError', 'openSubmitDialog', 'handleSubmitExecution',
  'resolveFieldAuditDraftReasonCategory', 'resolveFieldAuditDraftReasonText', 'handleSaveFieldAuditChanges',
  'submitReviewSource', 'submitReviewAssigneeOptions', 'hasSubmitReviewAssigneeOptions',
  'resetSubmitReviewAssigneeSelections', 'buildSubmitReviewAssigneeSelections',
  'hasMissingSubmitReviewAssigneeSelection', 'resetSubmitForm', 'executionSubmitBlocker',
  'resetFormReviewSignForm', 'handleFormReviewSign', 'resetArchiveForm', 'handleGenerateArchive',
  'DEFAULT_FIELD_AUDIT_DRAFT_REASON_CATEGORY', 'DEFAULT_FIELD_AUDIT_DRAFT_REASON_TEXT', 'changeSignContext'
]
const declarations = script.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.some(d => names.includes(d.name.getText(script))))
assert.equal(declarations.length, names.length)
const js = ts.transpileModule(declarations.map(s => s.getText(script)).join('\n') +
  '\nreturn { openChangeSignDialog, closeChangeSignDialog, handleSignFieldChanges, handleSignatureCellAction, ' +
  'handleSaveFieldAuditChanges, formReviewSignGateError, openSubmitDialog, handleSubmitExecution, handleFormReviewSign, handleGenerateArchive }',
  { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const exact = {}
new Function('exports', ts.transpileModule(fs.readFileSync('src/utils/exactJavaLong.ts', 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(exact)

function harness() {
  const writes = [], successes = [], errors = []
  const ref = vue.ref
  const state = {
    isCurrent: true, captureExecutionContext: () => () => state.isCurrent,
    ...exact, computed: vue.computed, executionReadSerial: 8, executionReadSignature: () => 'form-3',
    execution: ref({ id: 3, fieldAuditRevision: 2, fieldAuditHeadHash: 'head', cellValuesHash: 'cells' }),
    workTaskId: ref('901'), hasFieldAuditUpdatePermission: ref(true), hasExecutionUpdatePermission: ref(true),
    isFormReviewSignStatusAllowed: ref(true), isInactiveRevisionDraft: ref(false), isReadonly: ref(false),
    isRecordbookUnrestrictedMode: ref(false), RECORDBOOK_UNRESTRICTED_FILL_MODE: 'RECORDBOOK_UNRESTRICTED',
    loading: ref(false), fieldAuditSaveLoading: ref(false), changeSignVisible: ref(false), changeCredential: ref(''),
    createSecureUuid: () => 'request-' + writes.length, fieldAuditIdempotencyKey: ref(''),
    fieldAuditLastResult: ref(), fieldAuditSaveError: ref(''), fieldAuditReasonForm: { reasonText: '' },
    formRenderError: ref(''), formSubmitGateError: ref(''), hasSlotContextBlockers: ref(false),
    pendingFieldChanges: ref([{ fieldKey: 'value', fieldPath: 'R1C1', newValueDisplay: 'new',
      newValueJson: { value: 'new' }, expectedOldValueJson: { value: 'old' } }]),
    pendingAttachmentChanges: ref([{ workTaskId: '901', fieldKey: 'attachment', attachmentAction: 'ADD',
      fileId: 712, sha256: 'content-digest', fileName: 'sample.pdf' }]),
    EDHR_EXECUTION_STATUS: { REOPENED: 5 }, hasGoldenFingerPermission: ref(false),
    readonlySubmitReason: ref('已只读'), submitDialogVisible: ref(false), submitLoading: ref(false),
    submitForm: { password: 'credential' }, submitReviewAssigneeSelections: vue.reactive({}),
    submitFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-12-23T10:20:30' }) },
    formReviewSignForm: { password: 'review', comment: '  复核  ' },
    reviewFields: { capture: () => ({}) }, formReviewSignDialogVisible: ref(true),
    formReviewSignError: ref(''), formReviewSignLoading: ref(false),
    ProFeedbackApi: {
      submitEdhrExecution: async input => { writes.push(input); return state.submitted },
      cosignEdhrExecution: async input => { writes.push(input); return state.reviewed }
    },
    canGenerateCurrentArchive: ref(true), archiveGenerateLoading: ref(false), archiveError: ref(''),
    archiveForm: { sealPassword: 'seal', comment: '归档', regenerate: false }, archiveArtifactType: 'PDF',
    archiveFields: { capture: () => ({}) }, archiveDialogVisible: ref(true), latestArchive: ref(),
    EDHR_EXECUTION_ARCHIVE_STATUS_SEALED: 'SEALED', loadLatestArchive: async () => {},
    generateEdhrExecutionArchive: async input => { writes.push(input); return state.sealed },
    message: { error: value => errors.push(value), success: value => successes.push(value) },
    changeFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-12-23T10:20:30' }) },
    loadExecution: async () => {}, showFillActionResultDialog: value => successes.push(value),
    saveEdhrFieldChanges: async input => { writes.push(input); return state.reply },
    resolveErrorMessage: e => e.message
  }
  state.reply = { executionId: '3', auditBatchId: '9223372036854775807', signatureId: 502,
    hashVerification: { status: 'VALID' } }
  const methods = new Function(...Object.keys(state), js)(...Object.values(state))
  const fill = () => {
    Object.assign(state.fieldAuditReasonForm, { reasonCategory: 'OPERATOR_ENTRY', reasonText: '  现场复核  ' })
    state.changeCredential.value = '  exact input  '
  }
  return { ...methods, state, fill, writes, errors, successes }
}

test('save draft and sign changes have separate buttons, sessions and request types', async () => {
  const { errors } = compileTemplate({ source: descriptor.template.content, filename: file, id: 'form' })
  assert.deepEqual(errors, [])
  const rail = descriptor.template.content.split('class="edhr-fill-workspace__rail-actions"')[1].split('</div>')[0]
  assert.match(rail, /@click="handleSaveFieldAuditChanges"\s*>\s*保存草稿/)
  assert.match(rail, /@click="openChangeSignDialog"\s*>\s*签署变更/)
  assert.match(descriptor.template.content, /<ElectronicSignatureDialog\s+v-model="changeSignVisible"[\s\S]*?:signature="changeFields"[\s\S]*?:confirm-action="handleSignFieldChanges"/)
  const h = harness()
  await h.handleSaveFieldAuditChanges()
  assert.deepEqual(h.successes, ['save-success'])
  assert.equal(h.state.changeSignVisible.value, false)
  assert.equal(h.writes[0].reasonText, '保存草稿')
  assert.equal('signature' in h.writes[0], false)
  assert.equal('signatureBusinessOccurredAt' in h.writes[0], false)
})

test('FIELD_CHANGE opens a common dialog, signs the exact fields, attachments and completion time once', async () => {
  const h = harness()
  h.state.isRecordbookUnrestrictedMode.value = true
  h.handleSignatureCellAction({ signatureActionType: 'FIELD_CHANGE' })
  assert.equal(h.state.changeSignVisible.value, true)
  assert.equal(h.writes.length, 0)
  await assert.rejects(h.handleSignFieldChanges(), /原因分类/)
  h.fill()
  h.state.changeCredential.value = ' '
  await assert.rejects(h.handleSignFieldChanges(), /凭据/)
  assert.equal(h.writes.length, 0)
  h.fill()
  await Promise.all([h.handleSignFieldChanges(), h.handleSignFieldChanges()])
  assert.equal(h.writes.length, 1)
  const [req] = h.writes
  assert.deepEqual(req.signature, { password: '  exact input  ' })
  assert.equal(req.signatureBusinessOccurredAt, '2026-12-23T10:20:30')
  assert.equal(req.reasonText, '现场复核')
  assert.equal(req.baseFieldAuditRevision, 2)
  assert.equal(req.fillCarrier, 'RECORDBOOK')
  assert.equal(req.workTaskId, '901')
  assert.equal(req.attachmentChanges[0].sha256, 'content-digest')
  assert.equal(req.changes[0].newValueJson.value, 'new')
  assert.deepEqual(h.successes, ['变更已签署并保存'])
  assert.equal(h.state.changeSignVisible.value, false)
  assert.equal(h.state.changeCredential.value, '')
})

test('attachment-only edits block review and submission until saved and can be signed separately', async () => {
  const h = harness()
  h.state.pendingFieldChanges.value = []
  assert.match(h.formReviewSignGateError.value, /附件/)
  h.openSubmitDialog()
  await h.handleSubmitExecution()
  assert.equal(h.errors.length, 2)
  assert.ok(h.errors.every(message => message.includes('附件')))
  h.openChangeSignDialog()
  h.fill()
  h.state.changeCredential.value = '123456'
  h.state.changeFields.capture = () => ({})
  await h.handleSignFieldChanges()
  assert.equal('signatureBusinessOccurredAt' in h.writes[0], false)
  assert.deepEqual(h.writes[0].changes, [])
  assert.deepEqual(h.writes[0].signature, { password: '123456' })
  assert.equal(h.writes[0].attachmentChanges[0].fileId, 712)
})

test('permission, task, revision and pending content are checked before signing and on late replies', async () => {
  for (const mutate of [
    s => { s.workTaskId.value = '902' }, s => { s.execution.value.fieldAuditRevision++ },
    s => { s.pendingFieldChanges.value[0].newValueJson.value = 'different' },
    s => { s.pendingAttachmentChanges.value[0].fileId++ }, s => { s.hasFieldAuditUpdatePermission.value = false }
  ]) {
    const h = harness()
    h.openChangeSignDialog()
    h.fill()
    mutate(h.state)
    await assert.rejects(h.handleSignFieldChanges(), /已变化|权限/)
    assert.equal(h.writes.length, 0)
  }
  const h = harness()
  h.openChangeSignDialog()
  h.fill()
  const pending = h.handleSignFieldChanges()
  h.closeChangeSignDialog()
  await pending
  assert.deepEqual(h.successes, [])
  assert.equal(h.state.fieldAuditLastResult.value, undefined)
})

test('wrong, missing and imprecise signed receipts never close the dialog or retry automatically', async () => {
  for (const patch of [{ executionId: 2 }, { auditBatchId: '' }, { signatureId: null }, { signatureId: 0 },
    { signatureId: 2 ** 54 }, { signatureId: '1e4' }, { hashVerification: { status: 'INVALID' } }]) {
    const h = harness()
    h.openChangeSignDialog()
    h.fill()
    const valid = h.state.reply
    h.state.reply = { ...valid, ...patch }
    await assert.rejects(h.handleSignFieldChanges(), /编号|回执|校验/)
    assert.deepEqual(h.successes, [])
    assert.equal(h.state.changeSignVisible.value, true)
    assert.equal(h.writes.length, 1)
    h.state.reply = valid
    await h.handleSignFieldChanges()
    assert.equal(h.writes[0].idempotencyKey, h.writes[1].idempotencyKey)
    assert.equal(h.writes.length, 2)
  }
})

function savedExecution() {
  const h = harness()
  h.state.pendingFieldChanges.value = []
  h.state.pendingAttachmentChanges.value = []
  h.state.submitted = true
  return h
}

test('ordinary, route-bound and direct fills never send review assignments', async () => {
  for (const branch of ['ordinary', 'binding', 'snapshot', 'privileged']) {
    const h = savedExecution()
    const record = h.state.execution.value
    if (branch === 'binding') record.routeBindingId = 3
    if (branch === 'snapshot') record.routeBindingSnapshotHash = 'binding'
    if (branch === 'privileged') h.state.hasGoldenFingerPermission.value = true
    if (branch !== 'ordinary') {
      record.reviewAssigneeOptions = [{ signatureCellKey: 'R1C1', candidates: [{ userId: 42 }] }]
      record.reviewAssigneeOptionError = '非该提交分支'
    }
    h.openSubmitDialog()
    assert.equal(h.state.submitDialogVisible.value, true)
    h.state.submitForm.password = '  original  '
    await h.handleSubmitExecution()
    assert.deepEqual(JSON.parse(JSON.stringify(h.writes)), [{
      id: 3, workTaskId: '901', password: '  original  ', signatureBusinessOccurredAt: '2026-12-23T10:20:30'
    }])
    assert.deepEqual(h.successes, ['submit-success'])
  }
})

test('review submission binds current candidates per cell, including reopened work', async () => {
  for (const reopened of [false, true]) {
    const h = savedExecution()
    const s = h.state
    s.execution.value.status = reopened ? 5 : 0
    s.hasGoldenFingerPermission.value = reopened
    s.execution.value.reviewAssigneeOptions = [
      { signatureCellKey: 'R1C1', candidates: [{ userId: 42 }] },
      { signatureCellKey: 'R2C1', candidates: [{ userId: 43 }, { userId: 44 }] }
    ]
    s.submitReviewAssigneeSelections.R2C1 = 43
    h.openSubmitDialog()
    assert.deepEqual({ ...s.submitReviewAssigneeSelections }, { R1C1: 42 })
    s.submitForm.password = 'review credential'
    await h.handleSubmitExecution()
    s.submitReviewAssigneeSelections.R2C1 = 44
    s.execution.value.reviewAssigneeOptions[1].candidates.pop()
    await h.handleSubmitExecution()
    assert.deepEqual(h.errors, ['请选择审核/批准人。', '请选择审核/批准人。'])
    assert.equal(h.writes.length, 0)
    s.submitReviewAssigneeSelections.R2C1 = 43
    await h.handleSubmitExecution()
    assert.equal(h.writes[0].signatureBusinessOccurredAt, '2026-12-23T10:20:30')
    assert.deepEqual(h.writes[0].reviewAssigneeSelections, [
      { signatureCellKey: 'R1C1', selectedUserId: 42 }, { signatureCellKey: 'R2C1', selectedUserId: 43 }
    ])
    assert.deepEqual(h.successes, ['submit-success'])
    assert.equal(s.submitForm.password, '')
  }
})

test('candidate load errors, missing candidates and changed permission stop the signature before submission', async () => {
  const h = savedExecution()
  const s = h.state
  s.execution.value.reviewAssigneeOptionError = '候选人加载失败'
  h.openSubmitDialog()
  assert.equal(s.submitDialogVisible.value, false)
  assert.equal(h.errors.at(-1), '候选人加载失败')
  delete s.execution.value.reviewAssigneeOptionError
  s.execution.value.reviewAssigneeOptions = [{ signatureCellKey: 'R1C1', candidates: [] }]
  h.openSubmitDialog()
  assert.equal(s.submitDialogVisible.value, false)
  assert.match(h.errors.at(-1), /没有可选/)
  s.execution.value.reviewAssigneeOptions[0].candidates.push({ userId: 2 ** 54 })
  h.openSubmitDialog()
  s.submitForm.password = 'confirm'
  await h.handleSubmitExecution()
  assert.match(h.errors.at(-1), /精确标识/)
  s.isReadonly.value = true
  await h.handleSubmitExecution()
  assert.equal(h.errors.at(-1), '已只读')
  assert.equal(h.writes.length, 0)
})

test('only a positive submit receipt can advance the active task', async () => {
  for (const result of [undefined, false, { success: true }, true]) {
    const h = savedExecution()
    h.state.submitted = result
    h.state.submitDialogVisible.value = true
    const pending = h.handleSubmitExecution()
    if (result === true) h.state.isCurrent = false
    await pending
    assert.equal(h.writes.length, 1)
    assert.equal(h.state.submitDialogVisible.value, true)
    assert.deepEqual(h.successes, result === true ? [] : ['submit-failed'])
    assert.equal(h.state.submitLoading.value, false)
  }
})

test('cosign requires a signed receipt for the same execution, action and exact revision', async () => {
  for (const patch of [{ actionType: 'SUBMIT' }, { executionId: '4' }, { fieldAuditRevision: 1 },
    { fieldAuditHeadHash: 'old' }, { cellValuesHash: 'old' }, { signatureId: null }, {}]) {
    const h = savedExecution()
    h.state.reviewed = { executionId: '3', actionType: 'FORM_REVIEW', signatureId: 5,
      fieldAuditRevision: 2, fieldAuditHeadHash: 'head', cellValuesHash: 'cells', ...patch }
    await h.handleFormReviewSign()
    const rejected = Object.keys(patch).length > 0
    assert.equal(h.state.formReviewSignDialogVisible.value, rejected)
    assert.equal(h.errors.length, Number(rejected))
    assert.equal(h.successes.length, Number(!rejected))
    assert.deepEqual(h.writes, [{ executionId: 3, workTaskId: '901', password: 'review', comment: '复核' }])
  }
})

test('PDF archive and reseal require the current execution, PDF type, sealed status and signature', async () => {
  for (const regenerate of [false, true]) {
    for (const patch of [{ executionId: 4 }, { archiveStatus: 'PENDING' }, { sealSignatureId: '' },
      { artifactType: 'EXCEL' }, { id: null }, {}]) {
      const h = savedExecution()
      h.state.archiveForm.regenerate = regenerate
      h.state.sealed = { executionId: 3, id: '8', archiveStatus: 'SEALED', artifactType: 'PDF',
        sealSignatureId: 5, ...patch }
      await h.handleGenerateArchive()
      const rejected = Object.keys(patch).length > 0
      assert.equal(h.writes[0].regenerate, regenerate)
      assert.equal(h.state.archiveDialogVisible.value, rejected)
      assert.equal(h.errors.length, Number(rejected))
      assert.equal(h.successes.length, Number(!rejected))
      assert.equal(h.state.latestArchive.value?.id, rejected ? undefined : '8')
    }
  }
})
