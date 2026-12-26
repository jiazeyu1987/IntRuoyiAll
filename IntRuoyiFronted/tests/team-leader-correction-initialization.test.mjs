import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import { createRequire } from 'node:module'
import ts from 'typescript'

const require = createRequire(import.meta.url)
const bindSignature = require('./helpers/load-signature-session.cjs')
const { displayDecimal } = require('./helpers/decimalDisplay.cjs')
const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const guardSource = readFileSync(new URL('../src/store/modules/approvalCenterInvalidationState.ts', import.meta.url), 'utf8')
const extract = (text, begin, end) => {
  const a = text.indexOf(begin), b = text.indexOf(end, a)
  assert.ok(a >= 0 && b > a, begin)
  return text.slice(a, b)
}
const deferred = () => {
  let resolve, reject
  const promise = new Promise((a, b) => { resolve = a; reject = b })
  return { promise, resolve, reject }
}
const tick = () => new Promise(setImmediate)
const event = (id, loss) => ({ id, routeProcessId: 501, outputQuantity: 6000,
  materialDetails: [{ materialId: 11, materialName: '', outputQuantity: 6000, lossQuantity: loss,
    lossDetails: [{ reasonId: 1, quantity: loss }], deviceParameterReadings: [] }],
  lossDetails: [{ reasonId: 1, quantity: loss }], deviceParameterReadings: [],
  displayedRevisionId: 0, displayedPayloadHash: 'hash-' + id })

const harness = (checkChanges = false) => {
  const reads = new Map(), names = new Map(), errors = [], watchers = [], writes = []
  const context = {
    requiresOwnProductionReturnCorrection: () => false,
    route: { fullPath: '/leader' }, approvalInvalidation: { syncSession: () => ({ key: 'session1' }) },
    watch: (getter, callback) => watchers.push({ getter, callback }), onBeforeUnmount() {}, onDeactivated() {},
    processConfigRows: { value: [] }, correctionForm: {}, correctionEvent: { value: undefined },
    correctionVisible: { value: false }, correctionSubmitting: { value: false },
    correctionCredentialType: { value: undefined },
    correctionFields: bindSignature({}), correctionQuantityReduced: { value: false }, displayDecimal,
    computed: getter => ({ get value() { return getter() } }),
    isRecord: v => v !== null && typeof v === "object", normalizeSubmissionArray: v => v || [],
    correctionChangePreview: { value: ['changed'] }, correctionFormRef: { value: { validate: async () => true } },
    requireWritableHandoff: () => true, requirePositiveNumber: value => value,
    requireExactJavaLong: value => String(value),
    canCorrectSubmission: () => true, isPqcSubmissionRow: value => value.kind === 'PQC',
    resolveCurrentLeaderType: () => 'PRODUCTION',
    getTeamLeaderSubmissionDetail(id) { const read = deferred(); reads.set(id, read); return read.promise },
    requireLossReasonId: value => String(value),
    initializeCorrectionMaterialDeviceTabs() {}, resolveProductionMaterialRows: value => value.materialDetails,
    resolveCorrectionMaterialNames(rows) { const read = deferred(); names.set(rows[0]?.lossQuantity, read); return read.promise },
    resolveCorrectionMaterialDevices: () => [],
    ElMessage: { error: message => errors.push(message), success() {} }, resolveErrorMessage: error => error.message,
    correctProcessPoolProductionReport: async request => writes.push(request), getSubmissionList: async () => {},
    resolvePqcPayloadPair: event => ({ rootPayload: event.rawPayload || {} }),
    readSubmissionPayloadValue: (_root, keys) => keys[0] === 'inspectionItemPlan' ? { check: 1 }
      : keys[0] === 'inspectionQuantity' ? 1 : 0,
    resolvePqcItemSnapshotDetails: () => [{ itemCode: 'check', sampleValues: [1] }],
    normalizePqcSampleText: values => values.join(',')
  }
  const code = extract(guardSource, 'export const createFormalActionGuard =', '// A completed write').replace('export ', '') +
    extract(source, 'const correctionGuard =', 'const activeOrderOptions =') +
    extract(source, 'const loadProductionCorrectionCredentialType =', '// 完工只读') +
    extract(source, 'const normalizeCorrectionOptionValues =', 'const resolveCorrectionMaterialDevices =') +
    extract(source, 'const formatSubmissionText =', 'const readSubmissionPayloadValue =') +
    extract(source, 'const normalizeProductionParameterRules =', 'const resolveProductionParameterItems =') +
    extract(source, 'const normalizeProductionParameterStatus =', 'const isPlaceholderMaterialName =') +
    extract(source, 'const correctionValueText =', 'const normalizePqcSampleText =') +
    (checkChanges ? extract(source, 'const correctionChangePreview =', 'const abnormalForm =') : '') +
    extract(source, 'const resetCorrectionFormForEvent =', 'const getPqcCorrectionActualQuantity =') +
    extract(source, 'const submitCorrection =', 'const disposition =') +
    '\nglobalThis.open = openCorrection; globalThis.build = buildProductionCorrectionRequest;' +
    'globalThis.edit = setCorrectionParameterValue; globalThis.submit = submitCorrection; globalThis.reset = resetCorrectionContext;'
  runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText, context)
  const finish = async (record) => {
    reads.get(record.id).resolve(record)
    await tick()
    names.get(record.materialDetails[0]?.lossQuantity).resolve(structuredClone(record.materialDetails))
  }
  return { context, reads, names, errors, watchers, writes, finish }
}

test('late material names cannot overwrite the newer report or its outgoing request', async () => {
  const h = harness(), a = event(101, 1), b = event(102, 2)
  const first = h.context.open(a)
  h.reads.get(101).resolve(a)
  await tick()
  const second = h.context.open(b)
  assert.equal(h.context.correctionVisible.value, false)
  assert.equal(h.context.correctionEvent.value, undefined)
  await h.finish(b)
  await second
  h.names.get(1).resolve(a.materialDetails)
  await first
  h.context.correctionForm.changeReason = 'Correct B'
  h.context.correctionForm.signaturePassword = 'test-only'
  const request = h.context.build()
  assert.equal(request.eventId, 102)
  assert.equal(request.expectedPayloadHash, 'hash-102')
  assert.equal(request.materialDetails[0].lossQuantity, 2)
  assert.equal(request.lossDetails[0].quantity, 2)
  assert.deepEqual(h.errors, [])
})

test('late submission detail never starts material reads for an obsolete report', async () => {
  const h = harness(), a = event(101, 1), b = event(102, 2)
  const first = h.context.open(a), second = h.context.open(b)
  await h.finish(b)
  await second
  h.reads.get(101).resolve(a)
  await first
  assert.equal(h.names.has(1), false)
  assert.equal(h.context.correctionEvent.value.id, 102)
})

test('a pending production read cannot overwrite a newer PQC correction', async () => {
  const h = harness(), a = event(101, 1), b = { ...event(102, 2), kind: 'PQC' }
  const first = h.context.open(a)
  h.reads.get(101).resolve(a)
  await tick()
  const second = h.context.open(b)
  h.reads.get(102).resolve(b)
  await second
  h.names.get(1).resolve(a.materialDetails)
  await first
  assert.equal(h.context.correctionForm.correctionMode, 'PQC')
  assert.equal(h.context.correctionForm.eventId, 102)
  assert.equal(h.context.correctionForm.materialDetails.length, 0)
})

for (const invalidation of ['close', 'route', 'session']) {
  test(invalidation + ' invalidates an unfinished correction', async () => {
    const h = harness(), a = event(101, 1), pending = h.context.open(a)
    h.reads.get(101).resolve(a)
    await tick()
    if (invalidation === 'close') h.watchers.find(w => w.getter === h.context.correctionVisible).callback(false)
    if (invalidation === 'route') h.context.route.fullPath = '/elsewhere'
    if (invalidation === 'session') h.context.approvalInvalidation.syncSession = () => ({ key: 'session2' })
    h.names.get(1).resolve(a.materialDetails)
    await pending
    assert.equal(h.context.correctionVisible.value, false)
    assert.equal(h.context.correctionEvent.value, undefined)
  })
}

test('current read failure is visible and leaves no editable partial record', async () => {
  const h = harness(), a = event(101, 1), pending = h.context.open(a)
  h.reads.get(101).resolve(a)
  await tick()
  h.names.get(1).reject(new Error('Material name unavailable'))
  await pending
  assert.deepEqual(h.errors, ['Material name unavailable'])
  assert.equal(h.context.correctionVisible.value, false)
  assert.equal(h.context.correctionEvent.value, undefined)
})

test('superseded failures cannot display an error over the newer record', async () => {
  const h = harness(), a = event(101, 1), b = event(102, 2)
  const first = h.context.open(a), second = h.context.open(b)
  await h.finish(b)
  await second
  h.reads.get(101).reject(new Error('Obsolete request'))
  await first
  assert.deepEqual(h.errors, [])
  assert.equal(h.context.correctionEvent.value.id, 102)
})

test('validation finishing after a new correction opens cannot submit that new record', async () => {
  const h = harness(), a = event(101, 1), b = event(102, 2)
  const opened = h.context.open(a)
  await h.finish(a)
  await opened
  const validation = deferred()
  h.context.correctionFormRef.value.validate = () => validation.promise
  const submit = h.context.submit()
  const next = h.context.open(b)
  await h.finish(b)
  await next
  validation.resolve(true)
  await submit
  assert.equal(h.writes.length, 0)
  assert.equal(h.context.correctionForm.eventId, 102)
})

test('concurrent validation cannot send the same correction twice', async () => {
  const h = harness(), a = event(101, 1), opened = h.context.open(a)
  await h.finish(a)
  await opened
  h.context.correctionForm.changeReason = 'Correct A'
  h.context.correctionForm.signaturePassword = 'test-only'
  const validation = deferred(), write = deferred()
  h.context.correctionFormRef.value.validate = () => validation.promise
  h.context.correctProcessPoolProductionReport = request => { h.writes.push(request); return write.promise }
  const first = h.context.submit(), second = h.context.submit()
  validation.resolve(true)
  await tick()
  assert.equal(h.writes.length, 1)
  write.resolve()
  await Promise.all([first, second])
})

for (const outcome of ['success', 'failure']) {
  test('an old write ' + outcome + ' cannot alter a new correction dialog', async () => {
    const h = harness(), a = event(101, 1), b = event(102, 2), opened = h.context.open(a)
    await h.finish(a)
    await opened
    h.context.correctionForm.changeReason = 'Correct A'
    h.context.correctionForm.signaturePassword = 'test-only'
    const write = deferred()
    h.context.correctProcessPoolProductionReport = () => write.promise
    const submitted = h.context.submit()
    await tick()
    h.context.correctionVisible.value = false
    h.watchers.find(w => w.getter === h.context.correctionVisible).callback(false)
    const next = h.context.open(b)
    await h.finish(b)
    await next
    h.context.correctionForm.signaturePassword = 'new-record-credential'
    if (outcome === 'success') write.resolve()
    else write.reject(new Error('Old write error'))
    await submitted
    assert.equal(h.context.correctionVisible.value, true)
    assert.equal(h.context.correctionForm.eventId, 102)
    assert.equal(h.context.correctionForm.signaturePassword, 'new-record-credential')
    assert.deepEqual(h.errors, [])
  })
}

test('parameter-only edits use the displayed material and report values in the signed request', async () => {
  const h = harness(true), report = event(111, 0)
  const pressure = { deviceId: 3, parameterCode: 'pressure', valueType: 'DECIMAL', value: 1.25 }
  const medium = { deviceId: 3, parameterCode: 'medium', valueType: 'SELECT', textValue: 'water' }
  report.materialDetails.push({ ...report.materialDetails[0], materialId: 12 })
  for (const material of report.materialDetails) material.deviceParameterReadings = [{ ...pressure }]
  report.deviceParameterReadings = [pressure, medium]
  const opened = h.context.open(report)
  await h.finish(report)
  await opened
  const form = h.context.correctionForm
  form.changeReason = 'Correct readings'
  form.signaturePassword = 'test-only'
  assert.throws(() => h.context.build(), /没有可提交的变更/)
  const row = form.materialDetails[0].deviceParameterReadings[0]
  h.context.edit(row, 0)
  let request = h.context.build()
  assert.deepEqual(Array.from(request.materialDetails, m => m.deviceParameterReadings[0].value), [0, 0])
  assert.equal(request.deviceParameterReadings.find(r => r.parameterCode === 'medium').textValue, 'water')
  h.context.edit(row, 1.25)
  assert.throws(() => h.context.build(), /没有可提交的变更/)
  h.context.edit(form.deviceParameterReadings[0], 'steam')
  request = h.context.build()
  assert.equal(request.deviceParameterReadings.find(r => r.parameterCode === 'medium').textValue, 'steam')
  h.context.edit(form.deviceParameterReadings[0], '')
  assert.throws(() => h.context.build(), /不能为空/)
})

test('reports without material details retain text, boolean and integer reading types', async () => {
  const h = harness(true), report = event(112, 0)
  report.materialDetails = []
  report.deviceParameterReadings = [
    { deviceId: 3, parameterCode: 'note', textValue: 'dry' },
    { deviceId: 3, parameterCode: 'enabled', valueType: 'BOOLEAN', value: 1 },
    { deviceId: 4, parameterCode: 'count', valueType: 'INTEGER', value: 4 }
  ]
  const opened = h.context.open(report)
  await h.finish(report)
  await opened
  const form = h.context.correctionForm
  form.changeReason = 'Correct parameters'
  form.signaturePassword = 'test-only'
  const [note, enabled, count] = form.deviceParameterReadings
  assert.equal(note.value, 'dry')
  h.context.edit(note, 'wet')
  h.context.edit(enabled, 0)
  h.context.edit(count, 7)
  const request = h.context.build()
  assert.deepEqual(Array.from(request.deviceParameterReadings, r => r.textValue ?? r.value), ['wet', 0, 7])
  assert.equal(request.outputQuantity, report.outputQuantity)
})

test('material loss reasons can change at the same total; the report preserves unassigned loss and sums shared reasons', async () => {
  const h = harness(true), report = event(113, 1)
  report.materialDetails.push({ ...structuredClone(report.materialDetails[0]), materialId: 12 })
  report.lossDetails = [{reasonId: 1, quantity: 1}, {reasonId: 1, quantity: 2}]
  h.context.processConfigRows.value = [{routeProcessId: 501, lossReasons: [{id: 2, reasonName: '设备故障', enabled: true}]}]
  const opened = h.context.open(report)
  await h.finish(report)
  await opened
  const form = h.context.correctionForm
  form.changeReason = '修改损耗原因'
  form.signaturePassword = 'test-only'
  assert.throws(() => h.context.build(), /没有可提交的变更/)
  assert.equal(form.lossDetails[0].quantity, 1)
  const reasons = form.materialDetails[0].lossDetails
  reasons.find(r => String(r.reasonId) === '1').quantity = 0
  reasons.find(r => String(r.reasonId) === '2').quantity = 1
  const request = h.context.build()
  assert.deepEqual(Object.fromEntries(request.lossDetails.map(r => [r.reasonId, r.quantity])), {'1': 2, '2': 1})
  assert.equal(request.materialDetails[0].lossDetails[0].reasonId, '2')
  assert.equal(request.materialDetails[1].lossDetails[0].reasonId, '1')
})

test('a report without materials can clear a loss without changing the output', async () => {
  const h = harness(true), report = event(114, 2)
  report.materialDetails = []
  const opened = h.context.open(report)
  await h.finish(report)
  await opened
  const form = h.context.correctionForm
  form.changeReason = '更正损耗'
  form.signaturePassword = 'test-only'
  form.lossDetails[0].quantity = 0
  const request = h.context.build()
  assert.equal(request.lossDetails.length, 0)
  assert.equal(request.outputQuantity, report.outputQuantity)
})

test('report correction reads the frozen standard by device code and parameter code when bounds are null', async () => {
  const h = harness(), report = event(120, 0)
  report.materialDetails = []
  report.deviceParameterReadings = ['p001', 'p002'].map(parameterCode => ({
    deviceId: 12, deviceCode: 'B09026', deviceName: '硅油喷雾阀系统', parameterCode, value: 60,
    lowerLimit: null, upperLimit: null
  }))
  report.rawPayload = {equipmentParameterRules: { B09026: [
    { parameterCode: 'p001', standardText: '20', lowerLimit: null, upperLimit: null },
    { parameterCode: 'p002', standardText: '10-11', lowerLimit: 10, upperLimit: 11 }
  ]}}
  const opened = h.context.open(report)
  await h.finish(report)
  await opened
  const [pressure, scale] = h.context.correctionForm.deviceParameterReadings
  assert.equal(pressure.standardText, '20')
  assert.equal(pressure.upperLimit, undefined)
  assert.equal(scale.lowerLimit, 10)
  assert.equal(scale.upperLimit, 11)
})
