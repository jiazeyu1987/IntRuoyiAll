const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { webcrypto } = require('node:crypto')
const loadUuid = require('../helpers/load-secure-uuid.cjs')
const { batchInterruption, writeResultDraft } = require('../../src/views/mes/pro/feedback/frontlineRecovery.ts')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
const availability = {}
const availabilitySource = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/feedback/frontlinePqcTaskAvailability.ts'), 'utf8')
vm.runInNewContext(ts.transpileModule(availabilitySource, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText, { exports: availability })
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
const names = ['buildPqcInspectionSubmitPayloads', 'handleConfirmPqcSubmit', 'handlePqcBatchSignatureAction', 'showSubmittedWarning',
  'savePendingInspectionDrafts', 'saveInspectionDraft', 'inspectionDraftKey', 'storedInspectionDraftKeys', 'requirePqcScrapQuantity',
  'assertPqcFormalSubmissionReady', 'getPqcProcessForTaskOption', 'isFrontlinePqcProcess', 'hasPqcTaskOptionSnapshot']
const statements = ast.statements.filter(node => ts.isFunctionDeclaration(node)
  ? names.includes(node.name.text)
  : ts.isVariableStatement(node) && node.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const code = ts.transpileModule(statements.map(node => node.getText(ast)).join('\n') +
  '\nexports.actions = { buildPqcInspectionSubmitPayloads, handleConfirmPqcSubmit, handlePqcBatchSignatureAction };', {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const plain = value => JSON.parse(JSON.stringify(value))
const pattern = /^PQC-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/

function setup(crypto = { getRandomValues: bytes => webcrypto.getRandomValues(bytes) }, single = false) {
  const options = (single ? [11] : [11, 12]).map(pqcTaskId => ({
    pqcTaskId, taskStatus: 'PENDING', regulationVersionId: 2, qaProcessId: 3, inspectionType: 'FIRST',
    businessDate: '2026-12-19', shiftCode: 'A', roundNo: 1, plannedInspectionQuantity: 1, inspectionItems: [{}]
  }))
  const payloads = options.map(({ pqcTaskId }) => ({ pqcTaskId, activeOrderId: 1, qaProcessId: 3, regulationVersionId: 2,
    itemResults: [{ itemCode: 'appearance', sampleValues: ['合格'] }], rawPayload: { original: pqcTaskId } }))
  const errors = [], writes = [], warnings = []
  const batchIds = { value: [] }, rowId = { value: undefined }
  let singleBuilds = 0
  const context = {
    batchInterruption, recoveryOwner: () => [10, 10, 4, 'SYSTEM_USER', 9],
    getPqcItemSelection: () => ({}), getPqcTaskDraft: () => ({ scrapQuantity: 0 }),
    writeResultDraft, getPqcInspectionQuantityForTask: () => 1,
    localStorage: { data: new Map(), getItem(k) { return this.data.get(k) ?? null },
      setItem(k, v) { this.data.set(k, v) }, removeItem(k) { this.data.delete(k) } },
    exports: {}, ...loadUuid(crypto), ...availability,
    FRONTLINE_PQC_RESULTS: { DETECTION_FAILED: 'DETECTION_FAILED' },
    ElMessage: { warning: ({ message }) => warnings.push(message) },
    persistCurrentPqcTaskDraft() {}, getPqcCurrentSubmitTaskContexts: () => options.map(taskOption => ({ taskOption })),
    pqcRowSignatureTaskId: rowId, pqcBatchSignatureTaskIds: batchIds,
    pqcBatchSignedCount: { value: 0 },
    pqcRouteInspectionRows: { value: options.map(taskOption => ({ taskOption })) },
    nextPqcProcess: { value: undefined },
    allSwitchablePqcProcessOptions: { value: [{ activeOrderId: 1, regulationVersionId: 2, qaProcessId: 3, taskSummary: { totalCount: options.length }, pqcTaskOptions: options }] },
    pqcSamplingPreviewPending: { value: false }, pqcPatrolRoundCreating: { value: false },
    pqcPatrolQuantitySavingKeys: new Set(), pqcBatchSignatureValidating: { value: false },
    pqcBatchSelectionMode: { value: true }, pqcMissingInspectionCell: {}, pqcTaskAvailabilityIssue: {},
    findPqcMissingInspectionCell() {},
    activePqcTaskOptionId: { value: options[0].pqcTaskId },
    buildPqcInspectionSubmitPayloadForTask: option => payloads.find(p => p.pqcTaskId === option.pqcTaskId),
    activePqcTaskOption: { value: options[0] },
    buildPqcInspectionSubmitPayload: () => { singleBuilds++; return { ...payloads[0], itemResults: ['single-task-items'] } },
    hasReturnNotification: { value: false }, isInitialHandoffBlocked: { value: false },
    pqcPostSubmitRefreshing: { value: false }, payloadLoading: { value: false }, pqcSubmitResultUncertain: { value: false },
    pqcFields: { capture: () => ({}) }, pqcSignaturePassword: { value: 'test-signature' },
    pqcSubmitGuard: { capture: () => () => true },
    approvalInvalidation: {
      syncSession: () => ({ key: 'session' }), captureHandoffSourceSuccess: () => ({ session: { key: 'session' } }),
      publishEdhrSuccess() {}, isCurrent: () => true
    },
    assertPqcSignatureAndQuantityReady() {},
    verifyPendingPqcSubmission: async (payloads, current) => current() &&
      payloads.every(p => context.allSwitchablePqcProcessOptions.value.some(process =>
        process.pqcTaskOptions.some(task => task.pqcTaskId === p.pqcTaskId && task.taskStatus === 'PENDING'))),
    assertPqcCurrentProcessAllMethodSubmissionReady() {}, assertPqcCurrentProcessInspectionDisplayFieldsReady() {},
    cloneDeep: plain, deviceState: { selectedEmployee: { userId: 9 }, selectedActiveOrder: { activeOrderId: 1 } },
    pqcActionInProgress: { value: false }, pqcSignatureDialogVisible: { value: true },
    pqcMethodKey: (_, payload) => payload.pqcTaskId, pqcMethodWrites: new Set(),
    pqcUncertainMethods: new Set(), pqcMethodReceipts: new Map(), describePqcSubmissionIdentity: p => p.pqcTaskId,
    clearFrontlineError() {}, resetPqcSubmissionDrafts() {}, resetPqcBatchSignatureState() {},
    syncPqcSubmissionReceipts() {}, syncPqcSubmittedInspectionInBackground() {}, cleanupPqcReturnQueryAfterSubmit() {},
    showFrontlineError: error => errors.push(error.message || String(error)),
    ProFeedbackApi: {
      submitFrontlinePqcProcess(payloads) {
        writes.push(payloads)
        return payloads.map(({ pqcTaskId }) => ({ pqcTaskId, pqcEventId: 1000 + pqcTaskId, signatureId: 23, serverSubmitTime: 42 }))
      },
      submitFrontlinePqcInspection(payload) {
        writes.push(payload)
        return { pqcEventId: 1000 + payload.pqcTaskId }
      }
    }
  }
  vm.runInNewContext(code, context)
  return { ...context.exports.actions, context, batchIds, rowId, errors, writes, warnings, payloads, singleBuilds: () => singleBuilds }
}

test('opening and confirming a new range ignore the previous submitted or confirmed process', async () => {
  for (const taskStatus of ['SUBMITTED', 'CONFIRMED']) {
    const h = setup()
    const c = h.context
    c.deviceState.selectedProcess = { activeOrderId: 1, regulationVersionId: 1, qaProcessId: 3,
      taskSummary: { totalCount: 1 }, pqcTaskOptions: [{ pqcTaskId: 7, taskStatus }] }
    c.pqcTaskAvailabilityIssue.value = availability.resolveFrontlinePqcTaskAvailabilityIssue(c.deviceState.selectedProcess)
    assert.equal(c.pqcTaskAvailabilityIssue.value.code, 'NO_PENDING_TASK')
    c.activePqcTaskOptionId.value = 7
    c.activePqcTaskOption.value = c.deviceState.selectedProcess.pqcTaskOptions[0]
    c.pqcSignatureDialogVisible.value = false
    await h.handlePqcBatchSignatureAction([12])
    assert.deepEqual(h.errors, [])
    assert.equal(c.pqcSignatureDialogVisible.value, true)
    assert.deepEqual([...h.batchIds.value], [12])
    c.pqcSignaturePassword.value = 'test-signature'
    await h.handleConfirmPqcSubmit()
    assert.deepEqual(h.errors, [])
    assert.deepEqual(h.writes.map(p => p.pqcTaskId), [12])
  }
})

test('confirmation rechecks selected process, employee, task, range and order before writing', async () => {
  for (const change of [
    c => { c.allSwitchablePqcProcessOptions.value[0].taskSummary = undefined },
    c => { c.deviceState.selectedEmployee = undefined },
    c => { c.pqcRouteInspectionRows.value[1].taskOption.taskStatus = 'SUBMITTED' },
    c => { c.pqcRouteInspectionRows.value[1].outsideBatchRange = true },
    c => { c.deviceState.selectedActiveOrder.activeOrderId = 2 }
  ]) {
    const h = setup()
    await h.handlePqcBatchSignatureAction([11, 12])
    assert.deepEqual(h.errors, [])
    h.context.pqcSignaturePassword.value = 'test-signature'
    change(h.context)
    await h.handleConfirmPqcSubmit()
    assert.equal(h.errors.length, 1)
    assert.deepEqual(h.writes, [])
  }
})

test('one process sends one request while keeping tasks independent for review', async () => {
  const batch = setup()
  batch.batchIds.value = [11, 12]
  await batch.handleConfirmPqcSubmit()
  assert.deepEqual(batch.errors, [])
  assert.deepEqual(batch.warnings, [])
  assert.equal(batch.writes.length, 1)
  assert.deepEqual(Array.from(batch.writes[0], p => p.pqcTaskId), [11, 12])
  assert.equal(batch.writes[0][1].quantitySourceEventId, undefined)
  assert.equal(batch.context.pqcBatchSignedCount.value, 2)
  for (const payload of batch.writes[0]) {
    assert.equal(payload.rawPayload.pqcSubmissionGroupId, undefined)
    assert.equal(payload.rawPayload.original, payload.pqcTaskId)
  }

  const row = setup()
  row.rowId.value = 11
  await row.handleConfirmPqcSubmit()
  assert.deepEqual(row.errors, [])
  assert.deepEqual(row.writes, [batch.writes[0][0]])
})

test('each production day of one process is signed in a separate request', async () => {
  const h = setup()
  h.batchIds.value = [11, 12]
  h.payloads[0].businessDate = '2026-12-19'
  h.payloads[1].businessDate = '2026-12-20'
  await h.handleConfirmPqcSubmit()
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.writes.map(p => p.pqcTaskId), [11, 12])
  assert.equal(h.context.pqcBatchSignedCount.value, 2)
})

test('PQC dialog shows the first failed group and clears its message before a fresh signature', async () => {
  const dialog = source.match(/<ElectronicSignatureDialog\s+v-if="pqcSignatureDialogVisible"[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
  assert.match(dialog, /:field-error="frontlineErrorMessage"/)
  assert.match(dialog, /:blocked="pqcSubmitResultUncertain \|\| isPqcInteractionPending"/)
  assert.match(dialog, /:disabled="pqcSubmitResultUncertain \|\| isPqcInteractionPending" data-pqc-submit-confirm-accept/)
  for (const ids of [[11], [11, 12]]) {
    const h = setup(), c = h.context
    h.batchIds.value = ids
    h.payloads[1].qaProcessId = 4
    c.resolveErrorMessage = e => e.message
    c.recoverPqcSubmitReceiptAfterUncertainError = async () => false
    c.frontlineErrorMessage = { value: '旧提示' }
    c.clearFrontlineError = () => { c.frontlineErrorMessage.value = '' }
    c.showFrontlineError = error => { c.frontlineErrorMessage.value = String(error) }
    const write = c.ProFeedbackApi.submitFrontlinePqcInspection
    const messages = []
    c.ProFeedbackApi.submitFrontlinePqcInspection = payload => {
      messages.push(c.frontlineErrorMessage.value)
      if (messages.length === 1) throw Error('签名校验失败')
      return write(payload)
    }
    await h.handleConfirmPqcSubmit()
    assert.equal(c.pqcSignatureDialogVisible.value, true)
    assert.ok(c.frontlineErrorMessage.value.includes(`已确认提交 0 项，提交失败 1 项，尚未提交 ${ids.length - 1} 项`))
    assert.match(c.frontlineErrorMessage.value, /签名校验失败/)
    c.pqcSignaturePassword.value = 'new-signature'
    await h.handleConfirmPqcSubmit()
    assert.deepEqual(messages, Array(ids.length + 1).fill(''))
    assert.deepEqual(h.writes.map(p => p.pqcTaskId), ids)
  }
})

test('uncertain first group keeps its warning and blocks retries', async () => {
  const h = setup(), c = h.context
  h.batchIds.value = [11, 12]
  c.resolveErrorMessage = e => e.message
  c.frontlineErrorMessage = { value: '' }
  c.clearFrontlineError = () => { c.frontlineErrorMessage.value = '' }
  c.showFrontlineError = error => { c.frontlineErrorMessage.value = String(error) }
  c.recoverPqcSubmitReceiptAfterUncertainError = async () => {
    c.pqcSubmitResultUncertain.value = true
    c.showFrontlineError('回执待核对')
    return true
  }
  let attempts = 0
  c.ProFeedbackApi.submitFrontlinePqcProcess = () => { attempts++; throw Error('超时') }
  await h.handleConfirmPqcSubmit()
  await h.handleConfirmPqcSubmit()
  assert.equal(attempts, 1)
  assert.match(c.frontlineErrorMessage.value, /已确认提交 0 项，结果待核实 2 项，尚未提交 0 项.*回执待核对/)
  assert.equal(c.pqcUncertainMethods.size, 2)
})

test('batch progress counts confirmed tasks only and reuses their receipts on retry', async () => {
  const h = setup()
  const c = h.context
  h.batchIds.value = [11, 12]
  h.payloads[1].qaProcessId = 4
  c.pqcBatchSignedCount.value = 5
  c.pqcFields.capture = () => ({ signatureBusinessOccurredAt: '2026-12-28T09:00:00' })
  c.resolveErrorMessage = error => error.message
  c.recoverPqcSubmitReceiptAfterUncertainError = async () => false
  const attempts = []
  c.ProFeedbackApi.submitFrontlinePqcInspection = ({ pqcTaskId }) => {
    attempts.push([pqcTaskId, c.pqcBatchSignedCount.value, c.pqcActionInProgress.value])
    if (attempts.length === 2) throw new Error('second task failed')
    return { pqcEventId: 1000 + pqcTaskId }
  }

  await h.handleConfirmPqcSubmit()
  assert.deepEqual(attempts, [[11, 0, true], [12, 1, true]])
  assert.match(h.errors[0], /已确认提交 1 项，提交失败 1 项，尚未提交 0 项.*second task failed/)
  assert.equal(c.localStorage.data.size, 1)
  assert.equal(c.pqcBatchSignedCount.value, 1)
  assert.equal(c.pqcActionInProgress.value, false)
  assert.equal(c.pqcSignatureDialogVisible.value, true)

  c.pqcSignaturePassword.value = 'test-signature'
  c.pqcFields.capture = () => ({ signatureBusinessOccurredAt: '2026-12-28T10:00:00' })
  await h.handleConfirmPqcSubmit()
  assert.deepEqual(attempts, [[11, 0, true], [12, 1, true], [12, 1, true]])
  assert.equal(c.pqcMethodReceipts.get(11).businessOccurredAt, '2026-12-28T09:00:00')
  assert.equal(c.pqcMethodReceipts.get(12).businessOccurredAt, '2026-12-28T10:00:00')
  assert.equal(c.pqcBatchSignedCount.value, 2)
  assert.equal(c.pqcActionInProgress.value, false)
  assert.equal(c.pqcSignatureDialogVisible.value, false)
})

test('batch with a failed inspection warns once after both tasks are submitted', async () => {
  const batch = setup()
  batch.batchIds.value = [11, 12]
  batch.payloads[1].rawPayload.inspectionResult = 'DETECTION_FAILED'
  await batch.handleConfirmPqcSubmit()
  assert.deepEqual(batch.errors, [])
  assert.equal(batch.writes.length, 1)
  assert.equal(batch.writes[0].length, 2)
  assert.equal(batch.warnings.length, 1)
  assert.match(batch.warnings[0], /检验已提交，包含不合格结果/)
})

for (const sizes of [[1, 1, 1, 4, 2, 4, 14, 2, 10, 12, 5, 6], [1, 1, 4, 12, 12, 12, 5, 6]]) {
  const total = sizes.reduce((a, b) => a + b)
  test(`${total} inspections: failed process keeps only unsigned drafts; retry signs remaining tasks once`, async () => {
    const h = setup(), c = h.context
    const processes = c.allSwitchablePqcProcessOptions.value
    const base = processes[0], option = base.pqcTaskOptions[0], payload = h.payloads[0]
    processes.length = h.payloads.length = 0
    const submitted = [], taskIds = []
    sizes.forEach((size, i) => {
      const qaProcessId = 30 + i
      const pqcTaskOptions = Array.from({ length: size }, () => {
        const pqcTaskId = 501 + taskIds.length
        taskIds.push(pqcTaskId)
        h.payloads.push({ ...payload, pqcTaskId, qaProcessId })
        return { ...option, pqcTaskId, qaProcessId }
      })
      processes.push({ ...base, qaProcessId, taskSummary: { totalCount: size }, pqcTaskOptions })
    })
    c.pqcRouteInspectionRows.value = processes.flatMap(p => p.pqcTaskOptions.map(taskOption => ({ taskOption })))
    h.batchIds.value = taskIds
    c.resolveErrorMessage = e => e.message
    c.recoverPqcSubmitReceiptAfterUncertainError = async () => false
    c.resetPqcSubmissionDrafts = ids => submitted.push(...ids)
    const writeGroup = c.ProFeedbackApi.submitFrontlinePqcProcess
    c.ProFeedbackApi.submitFrontlinePqcProcess = () => { throw Error('请求的资料不存在') }
    await h.handleConfirmPqcSubmit()
    const count = sizes.findIndex(n => n > 1)
    assert.deepEqual(submitted, taskIds.slice(0, count))
    assert.ok(h.errors[0].includes(`已确认提交 ${count} 项，提交失败 4 项，尚未提交 ${total - count - 4} 项`))
    assert.equal(c.localStorage.data.size, total - count)
    c.ProFeedbackApi.submitFrontlinePqcProcess = writeGroup
    h.batchIds.value = taskIds.slice(count)
    c.pqcSignaturePassword.value = 'test-signature'
    await h.handleConfirmPqcSubmit()
    assert.deepEqual(submitted, taskIds)
    assert.equal(c.localStorage.data.size, 0)
    assert.equal(h.writes.length, sizes.length)
  })
}

test('HTTP PQC method payloads share one UUID v4 group and a new submission creates a fresh group', () => {
  const h = setup()
  const payloads = h.buildPqcInspectionSubmitPayloads()
  const key = payloads[0].rawPayload.pqcSubmissionGroupId
  assert.match(key, pattern)
  assert.equal(payloads.length, 2)
  assert.equal(payloads[1].rawPayload.pqcSubmissionGroupId, key)
  assert.deepEqual(plain(payloads.map(p => p.rawPayload.original)), [11, 12])
  assert.equal(h.payloads[0].rawPayload.pqcSubmissionGroupId, undefined)
  assert.notEqual(h.buildPqcInspectionSubmitPayloads()[0].rawPayload.pqcSubmissionGroupId, key)
})

test('single active PQC task keeps its specialized payload and receives the same group format', () => {
  const h = setup(undefined, true)
  const payloads = h.buildPqcInspectionSubmitPayloads()
  assert.equal(h.singleBuilds(), 1)
  assert.deepEqual(plain(payloads[0].itemResults), ['single-task-items'])
  assert.match(payloads[0].rawPayload.pqcSubmissionGroupId, pattern)
})

test('missing or failing entropy stops actual formal submit before any API write', async () => {
  for (const crypto of [{}, { getRandomValues() { throw new Error('entropy failed') } }]) {
    const h = setup(crypto)
    await h.handleConfirmPqcSubmit()
    assert.equal(h.writes.length, 0)
    assert.equal(h.errors.length, 1)
    assert.match(h.errors[0], /不支持安全随机数|entropy failed/)
  }
})

test('a partial process receipt or mismatched signature cannot mark any task submitted', async () => {
  for (const invalid of ['partial', 'signature']) {
    const h = setup()
    h.batchIds.value = [11, 12]
    const c = h.context
    c.resolveErrorMessage = e => e.message
    c.recoverPqcSubmitReceiptAfterUncertainError = async () => false
    c.ProFeedbackApi.submitFrontlinePqcProcess = () => [11, 12].slice(0, invalid === 'partial' ? 1 : 2)
      .map(pqcTaskId => ({ pqcTaskId, pqcEventId: 1000 + pqcTaskId, signatureId: pqcTaskId, serverSubmitTime: 42 }))
    await h.handleConfirmPqcSubmit()
    assert.match(h.errors[0], /工序签名回执/)
    assert.equal(c.pqcBatchSignedCount.value, 0)
    assert.equal(c.pqcMethodReceipts.size, 0)
  }
})
