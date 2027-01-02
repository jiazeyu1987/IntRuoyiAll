const assert = require('node:assert/strict')
const { test } = require('node:test')
const { computed, ref } = require('vue')
const { loadPanelFunctions, panel } = require('../e2e/frontline-production-panel.cjs')

function setup() {
  const process = { qaProcessId: 3, regulationVersionId: 7 }
  const next = { qaProcessId: 4, regulationVersionId: 7 }
  const anotherVersion = { qaProcessId: 4, regulationVersionId: 8 }
  const row = (process, label, id, taskStatus = 'PENDING') => ({
    rowKey: `${process.regulationVersionId}:${process.qaProcessId}:${label}:${id}`,
    process, item: { label, key: label },
    taskOption: { pqcTaskId: id, taskStatus, submittedById: 1, submittedByName: 'A', submittedAt: 123 }
  })
  const rows = ref([
    row(process, 'A', 11), row(process, 'A', 12), row(process, 'B', 11), row(process, 'B', 13),
    row(next, 'B', 21, 'SUBMITTED'), row(next, 'B', 22), row(anotherVersion, 'B', 31, 'CONFIRMED')
  ])
  const checked = [], errors = [], activated = [], single = []
  const ctx = {
    computed, toDateTimeValue: value => new Date(value), pqcRouteInspectionRows: rows,
    pqcBatchSelectedTaskIds: ref([]), pqcBatchSelectedProcessCount: ref(0),
    pqcBatchSignatureTaskIds: ref([]), pqcBatchSelectionMode: ref(false),
    pqcBatchSignatureValidating: ref(false), pqcSubmitResultUncertain: ref(false),
    isPqcNavigationUnavailable: ref(false), payloadLoading: ref(false),
    hasReturnNotification: ref(false), isInitialHandoffBlocked: ref(false),
    activePqcTaskOptionId: ref(), deviceState: {}, describePqcTaskIdentity: t => t.pqcTaskId,
    console: { info() {} }, pqcSignatureDialogVisible: ref(false), pqcRowSignatureTaskId: ref(),
    pqcSignaturePassword: ref(''), pqcMissingInspectionCell: ref(),
    pqcSubmitGuard: { capture: () => () => true }, clearFrontlineError() {},
    showFrontlineError: error => errors.push(String(error)),
    allSwitchablePqcProcessOptions: { value: [{ pqcTaskOptions: rows.value.map(r => r.taskOption) }] },
    hasPqcTaskOptionSnapshot: task => task.taskStatus === 'PENDING',
    activatePqcInspectionRow(r) {
      activated.push(r.taskOption.pqcTaskId)
      ctx.activePqcTaskOptionId.value = r.taskOption.pqcTaskId
    },
    handleValidate: task => single.push(task.pqcTaskId),
    assertPqcFormalSubmissionReady() {}, assertPqcSignatureAndQuantityReady() {},
    assertPqcCurrentProcessAllMethodSubmissionReady() {}, assertPqcCurrentProcessInspectionDisplayFieldsReady() {},
    findPqcMissingInspectionCell(task) { checked.push(task.pqcTaskId) },
    focusPqcMissingInspectionCell(cell) { ctx.pqcMissingInspectionCell.value = cell }
  }
  const api = loadPanelFunctions([
    'isFrontlinePqcProcess', 'isSameProcess', 'pqcSignatureGroups', 'pqcInspectionCellSpanMethod',
    'isPqcBatchRowSelectable', 'handlePqcBatchSelectionChange', 'signPqcInspectionRow', 'handlePqcBatchSignatureAction'
  ], ctx)
  return { ctx, api, rows: rows.value, checked, errors, activated, single }
}

test('checkbox and signature span exactly the visible process, not each item or inspection type', () => {
  const { rows, api } = setup()
  const spans = column => rows.map((row, rowIndex) => api.pqcInspectionCellSpanMethod({ row, rowIndex, column }).rowspan)
  for (const key of ['pqc-process', 'pqc-signature', 'pqc-item']) assert.ok(panel.includes(`column-key="${key}"`))
  for (const column of [{ type: 'selection' }, { columnKey: 'pqc-process' }, { columnKey: 'pqc-signature' }]) {
    assert.deepEqual(spans(column), [4, 0, 0, 0, 2, 0, 1])
  }
  assert.deepEqual(spans({ columnKey: 'pqc-item' }), [2, 0, 2, 0, 2, 0, 1])
  assert.deepEqual(spans({ type: 'default' }), [1, 1, 1, 1, 1, 1, 1])
})

test('select all, deselect and clear include only pending tasks once, in table order', () => {
  const { ctx, api, rows } = setup()
  assert.deepEqual(rows.map(api.isPqcBatchRowSelectable), [true, false, false, false, true, false, false])
  api.handlePqcBatchSelectionChange([...rows].reverse())
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [11, 12, 13, 22])
  assert.equal(ctx.pqcBatchSelectedProcessCount.value, 2)
  api.handlePqcBatchSelectionChange([rows[4]])
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [22])
  api.handlePqcBatchSelectionChange([])
  assert.equal(ctx.pqcBatchSelectedTaskIds.value.length, 0)
  assert.equal(ctx.pqcBatchSelectedProcessCount.value, 0)
})

test('one process opens one dialog for all its pending tasks, independent of other checks', async () => {
  const { api, ctx, checked, rows, errors } = setup()
  api.handlePqcBatchSelectionChange([rows[4]])
  await api.signPqcInspectionRow(rows[0])
  assert.deepEqual(errors, [])
  assert.deepEqual(checked, [11, 12, 13])
  assert.deepEqual([...ctx.pqcBatchSignatureTaskIds.value], checked)
  assert.equal(ctx.pqcSignatureDialogVisible.value, true)
})

test('signed first row leaves only remaining tasks actionable, retaining names and dates after signing', async () => {
  const { api, rows, activated, single } = setup()
  await api.signPqcInspectionRow(rows[4])
  await api.signPqcInspectionRow(rows[6])
  assert.deepEqual(activated, [22])
  assert.deepEqual(single, [22])
  rows[5].taskOption.taskStatus = 'CONFIRMED'
  rows[5].taskOption.submittedByName = 'B'
  rows[5].taskOption.submittedById = 2
  assert.equal(api.isPqcBatchRowSelectable(rows[4]), false)
  const signers = api.pqcSignatureGroups.value.get(rows[4].rowKey).signers
  assert.deepEqual([...signers.values()].map(s => s.name), ['A', 'B'])
  assert.equal(signers.get(2).at.getTime(), 123)
})

test('a report warning changes only the relevant signature color, never signing eligibility', async () => {
  const { api, rows, ctx } = setup()
  rows[1].taskOption.productionTimeWarning = true
  rows[4].taskOption.productionTimeWarning = true
  const groups = api.pqcSignatureGroups.value
  assert.equal(groups.get(rows[0].rowKey).pendingTimeWarning, true)
  assert.equal(groups.get(rows[4].rowKey).signers.get(1).timeWarning, true)
  assert.ok(!groups.get(rows[4].rowKey).pendingTimeWarning)
  assert.equal(groups.get(rows[6].rowKey).signers.get(1).timeWarning, false)
  assert.equal(api.isPqcBatchRowSelectable(rows[0]), true)
  await api.signPqcInspectionRow(rows[0])
  assert.equal(ctx.pqcSignatureDialogVisible.value, true)
})

test('daily report warnings do not cross dates or disappear behind a later signature', () => {
  const { api, rows } = setup()
  rows.slice(0, 4).forEach((row, i) => {
    row.inspectionDay = i < 2 ? '2026-12-23' : '2026-12-24'
    Object.assign(row.taskOption, { taskStatus: 'SUBMITTED', submittedAt: 123 + i, productionTimeWarning: i === 0 })
  })
  const groups = api.pqcSignatureGroups.value
  assert.equal(groups.get(rows[0].rowKey).signers.get(1).timeWarning, true)
  assert.equal(groups.get(rows[2].rowKey).signers.get(1).timeWarning, false)
})

test('production refresh updates only the matching signed event color and keeps signing enabled', async () => {
  const { api, rows, single } = setup()
  const { syncPqcReportedProduction } = loadPanelFunctions(['syncPqcReportedProduction'], {})
  const early = rows[4].taskOption
  const onTime = rows[6].taskOption
  Object.assign(early, { submittedEventId: 101, productionTimeWarning: false,
    businessDate: '2026-12-27', dailyProductionQuantity: 7013, productionEvidence: 'original' })
  Object.assign(onTime, { submittedEventId: 102, productionTimeWarning: true })
  const selected = { pqcTaskOptions: [early, onTime] }
  const signer = index => api.pqcSignatureGroups.value.get(rows[index].rowKey).signers.get(1)
  assert.equal(signer(4).timeWarning, false)
  assert.equal(signer(6).timeWarning, true)
  syncPqcReportedProduction(selected, { pqcTaskOptions: [
    { ...early, productionTimeWarning: true, submittedAt: 999, productionEvidence: 'changed' },
    { ...onTime, productionTimeWarning: false }
  ] })
  assert.equal(signer(4).timeWarning, true)
  assert.equal(signer(4).at.getTime(), 123)
  assert.equal(early.productionEvidence, 'original')
  assert.equal(signer(6).timeWarning, false)
  syncPqcReportedProduction(selected, { pqcTaskOptions: [
    { ...early, submittedEventId: 103, productionTimeWarning: false },
    { ...onTime, businessDate: '2026-12-26', productionTimeWarning: true }
  ] })
  assert.equal(signer(4).timeWarning, true)
  assert.equal(signer(6).timeWarning, false)
  await api.signPqcInspectionRow(rows[4])
  assert.deepEqual(single, [22])
})

test('historical rows show only the latest time per inspector even out of order', () => {
  const { api, rows } = setup()
  rows.slice(0, 4).forEach((row, i) => Object.assign(row.taskOption, {
    taskStatus: 'SUBMITTED', submittedAt: [120, 150, 120, 140][i]
  }))
  const signers = api.pqcSignatureGroups.value.get(rows[0].rowKey).signers
  assert.equal(signers.size, 1)
  assert.equal(signers.get(1).at.getTime(), 150)
})

test('the inspector cell displays only the selected Beijing time of the latest submission', async () => {
  const { api, rows } = setup()
  Object.assign(rows[4].taskOption, {
    submittedAt: '2026-12-29T11:00:00', businessOccurredAt: '2026-12-28T23:59:58'
  })
  Object.assign(rows[5].taskOption, {
    taskStatus: 'CONFIRMED', submittedAt: '2026-12-29T10:00:00', businessOccurredAt: '2026-12-29T09:00:00'
  })
  const ts = require('typescript')
  const source = require('node:fs').readFileSync('src/views/signature-governance/components/signatureRecordEvidence.ts', 'utf8')
  const helpers = {}
  new Function('exports', ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText)(helpers)
  const template = panel.match(/<div v-for="\[id, signer\] in pqcSignatureGroups[^]*?<\/div>/)[0]
  const link = require('node:fs').readFileSync('src/views/signature-governance/components/SignatureTimeLink.vue', 'utf8')
  const { descriptor } = require('vue/compiler-sfc').parse(link)
  const render = () => require('vue/server-renderer').renderToString(require('vue').createSSRApp({
    components: {
      SignatureTimeLink: {
        props: ['signer', 'signedAt', 'completedAt'],
        template: descriptor.template.content,
        setup: () => ({ visible: false })
      }
    },
    template, setup: () => ({ row: rows[4], pqcSignatureGroups: api.pqcSignatureGroups,
      signatureRecordSignedAt: helpers.signatureRecordSignedAt })
  }))
  const html = await render()
  assert.match(html, /data-pqc-row-signed[^>]*>A<\/span>/)
  assert.deepEqual(html.match(/\d{4}-\d\d-\d\d \d\d:\d\d:\d\d/g), ['2026-12-28 23:59:58'])
  rows[4].taskOption.businessOccurredAt = null
  const noBusinessTime = await render()
  assert.match(noBusinessTime, /<small[^>]*>未记录<\/small>/)
  assert.doesNotMatch(noBusinessTime, /\d{4}-\d\d-\d\d|\d\d:\d\d:\d\d/)
})

test('a missing result on the last task blocks the whole process and targets that cell', async () => {
  const { ctx, api, rows, errors } = setup()
  ctx.findPqcMissingInspectionCell = task => task.pqcTaskId === 13
    ? { taskId: 13, itemName: 'B', field: 'result' } : undefined
  await api.signPqcInspectionRow(rows[0])
  assert.match(errors[0], /B检验结果/)
  assert.equal(ctx.pqcMissingInspectionCell.value.taskId, 13)
  assert.equal(ctx.pqcSignatureDialogVisible.value, false)
})
