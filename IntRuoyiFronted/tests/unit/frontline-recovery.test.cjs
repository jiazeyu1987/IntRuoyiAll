const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
const recovery = require('../../src/views/mes/pro/feedback/frontlineRecovery.ts')

function memory() {
  const entries = new Map()
  return { entries, setItem: (k, v) => entries.set(k, v), getItem: k => entries.get(k) ?? null,
    removeItem: k => entries.delete(k) }
}

test('recovery slots exclude signing secrets, block duplicate writes across reloads and ignore stale cleanup', () => {
  const storage = memory()
  const input = { processPoolContext: { activeOrderId: 4 }, processPoolSubmissionIdempotencyKey: 'one',
    signaturePassword: 'DO_NOT_STORE', rawPayload: { value: 'DO_NOT_STORE' }, frontlineSessionSnapshotHash: 'DO_NOT_STORE' }
  recovery.beginProductionWrite(storage, 'slot', input)
  assert.doesNotMatch(storage.getItem('slot'), /DO_NOT_STORE/)
  assert.throws(() => recovery.beginProductionWrite(storage, 'slot', input), /核实/)
  recovery.finishProductionWrite(storage, 'slot', 'other')
  assert.ok(storage.getItem('slot'))
  recovery.finishProductionWrite(storage, 'slot', 'one')
  assert.equal(storage.getItem('slot'), null)
})

test('no response, server error and malformed receipt require verification, explicit rejection does not', () => {
  for (const e of [{ isAxiosError: true, code: 'ERR_NETWORK' }, { isAxiosError: true, code: 'ETIMEDOUT' },
    { isAxiosError: true, response: { status: 502 } }, { code: 500 }, { code: 'INVALID_RECEIPT' }]) {
    assert.equal(recovery.isUncertainWrite(e), true)
  }
  for (const e of [{ code: 404 }, { isAxiosError: true, response: { status: 403 } }, { code: 1004001002 }]) {
    assert.equal(recovery.isUncertainWrite(e), false)
  }
})

const src = fs.readFileSync(require.resolve('../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
const block = src.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', block, ts.ScriptTarget.Latest, true)
const names = ['saveInspectionDraft', 'restoreInspectionDraft', 'inspectionDraftKey', 'restoredInspectionKeys', 'storedInspectionDraftKeys',
  'recoveryOwner', 'savePqcInspectionRowResultDetail', 'inspectionEmployeeKey', 'trackInspectionOwner', 'requirePqcScrapQuantity']
const source = ast.statements.filter(n => ts.isVariableStatement(n) &&
  names.includes(n.declarationList.declarations[0].name.getText(ast))).map(n => n.getText(ast)).join('\n')
const code = ts.transpileModule(source + '\nglobalThis.actions = { savePqcInspectionRowResultDetail, restoreInspectionDraft, trackInspectionOwner }',
  { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function panel(storage, changes = {}) {
  const task = { taskStatus: 'PENDING', pqcTaskId: 2, qaProcessId: 3, roundNo: 1, regulationVersionId: 4,
    ...changes.task }
  const item = { key: changes.item ?? 'visual', type: 'choice' }
  const draft = { scrapQuantity: changes.scrap ?? 1 }
  const errors = []
  const ctx = {
    ...recovery, localStorage: storage, getTenantId: () => changes.tenant ?? 1, getVisitTenantId: () => undefined,
    isPqcMode: { value: true }, getPqcInspectionQuantityForTask: () => 2,
    clearPqcPieceValues() { ctx.pqcPieceValues = {} }, clearAllPqcTaskDrafts() { draft.scrapQuantity = undefined },
    userStore: { getUser: { id: changes.login ?? 9 } }, deviceState: { selectedEmployee: { userId: changes.employee ?? 8 } },
    getPqcProcessForTaskOption: () => ({ activeOrderId: changes.order ?? 20 }), getPqcItemSelection: () => ({}),
    getPqcTaskDraft: () => draft, pqcDraft: {}, getPqcPieceStateKeyForTask: () => 'item', pqcPieceValues: {},
    activePqcTaskOptionId: { value: 2 }, getPqcInspectionQuantityForItem: () => changes.count ?? 2,
    pqcChoiceEditingStateKeys: {}, activePqcResultDetailEditable: { value: true },
    activePqcResultDetail: { value: { item, taskOption: task } }, pqcResultDetailValues: { value: ['合格', '不合格'] },
    updatePqcItemPieceValues: () => true, markPqcTaskTouched() {}, closePqcInspectionRowResultDetail() {},
    message: { success() {} }, resolveErrorMessage: e => e.message, showFrontlineError: e => errors.push(e)
  }
  vm.runInNewContext(code, ctx)
  return { save: ctx.actions.savePqcInspectionRowResultDetail, errors, draft, owner: ctx.actions.trackInspectionOwner, read() {
    ctx.actions.restoreInspectionDraft(task, item)
    return ctx.pqcPieceValues.item
  } }
}

test('detail save survives fresh component; never transfers between owners, orders, revisions, rounds or signed tasks', () => {
  const store = memory()
  panel(store).save()
  assert.deepEqual([...panel(store).read()], ['合格', '不合格'])
  for (const changes of [{ tenant: 2 }, { employee: 10 }, { login: 11 }, { order: 21 }, { task: { roundNo: 2 } },
    { task: { taskStatus: 'SUBMITTED' } }, { task: { taskStatus: 'CONFIRMED' } }, { task: { pqcTaskId: 3 } },
    { task: { returnedSubmission: { row: { rejectedReviewId: 60 } } } }]) {
    assert.equal(panel(store, changes).read(), undefined)
  }
  assert.throws(() => panel(store, { count: 3 }).read(), /样本/)
  const blocked = panel({ ...memory(), setItem() { throw Error('quota') } })
  blocked.save()
  assert.match(blocked.errors[0], /保存失败.*quota/)
})

test('switching process temporarily deselects the same employee without erasing typed loss; actual user changes clear it', () => {
  const p = panel(memory())
  p.owner('one', false)
  p.owner(undefined, false)
  p.owner('one', false)
  assert.equal(p.draft.scrapQuantity, 1)
  p.owner(undefined, false)
  p.owner('two', false)
  assert.equal(p.draft.scrapQuantity, undefined)
  p.draft.scrapQuantity = 2
  p.owner(undefined, true)
  assert.equal(p.draft.scrapQuantity, undefined)
})

test('loss belongs to the task: restoring either item reads the latest saved loss with its own samples', () => {
  const storage = memory()
  panel(storage, { item: 'size', scrap: 0 }).save()
  panel(storage, { item: 'visual', scrap: 1 }).save()
  assert.equal(storage.entries.size, 1)
  for (const item of ['visual', 'size']) {
    const refreshed = panel(storage, { item, scrap: 0 })
    assert.deepEqual([...refreshed.read()], ['合格', '不合格'])
    assert.equal(refreshed.draft.scrapQuantity, 1)
  }
})
