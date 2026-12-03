const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), vm = require('node:vm'), ts = require('typescript')
const { body, resolveDetailReadSelection } = require('./dcc-detail-read-test-loader.cjs')
function load(file) {
  const host = { exports: {} }
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(file, 'utf8'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, host)
  return host.exports
}
const identity = load('src/views/bpm/processInstance/detail/dcc-business-identity.ts')
const progress = load('src/views/dcc/controlled-file/detail/native-approval-progress.ts')
const FILE = '2054545668044070447', KEY = 'dcc-external-file-review'
const instance = () => ({ id: 'external-round', businessKey: FILE, processDefinitionId: 'external-definition' })
const task = () => ({ id: 'external-task', processInstanceId: 'external-round' })
const file = () => ({ id: FILE, versionNo: 'V1.0' })
const plain = value => JSON.parse(JSON.stringify(value))

test('existing upload training wire retains its canonical bytes when external contexts are added', () => {
  const context = { intent: 'TRAINING_APPLICATION', controlledFileId: FILE, expectedVersionNo: 'V1.0', applicationType: 'UPLOAD', bpmRound: 'training-round' }
  const wire = Buffer.from(JSON.stringify(context)).toString('base64url')
  assert.equal(body.serializeDccBodyReadContext(FILE, context), wire)
  assert.deepEqual(plain(body.readDccBodyReadContextRoute(FILE, { bodyReadContext: wire })), context)
})

test('external actual task keeps exact file, round, task and version through navigation and body wire', () => {
  const context = identity.resolveDccApprovalBodyReadContext(instance(), KEY, file(), undefined, task())
  assert.deepEqual(plain(context), { intent: 'APPROVAL_TASK', controlledFileId: FILE, expectedVersionNo: 'V1.0',
    applicationType: 'EXTERNAL_REVIEW', bpmRound: 'external-round', taskId: 'external-task' })
  const wire = body.serializeDccBodyReadContext(FILE, context)
  const selected = resolveDetailReadSelection(FILE, { bodyReadContext: wire })
  assert.deepEqual(plain(selected.bodyReadContext), plain(context))
  assert.equal(selected.lockRound, true)
  assert.equal(identity.resolveDccTaskHandlingLocation(instance(), KEY, task()).query.taskId, 'external-task')
  assert.equal(identity.resolveDccApprovalBodyReadContext(instance(), KEY, file(), 'completed-task').intent, 'APPROVAL_HISTORY')
})

test('external identity rejects another file, unsafe business key, missing version, mixed navigation and wrong task round', () => {
  for (const bad of [{ ...instance(), businessKey: Number(FILE) }, { ...instance(), businessKey: 'FORM_ACTION:other' }])
    assert.equal(identity.resolveDccControlledFileBusinessId(bad, KEY), '')
  assert.throws(() => identity.resolveDccApprovalBodyReadContext(instance(), KEY, { ...file(), id: '12' }, undefined, task()))
  assert.throws(() => identity.resolveDccApprovalBodyReadContext(instance(), KEY, { ...file(), versionNo: '' }, undefined, task()))
  assert.throws(() => identity.resolveDccApprovalBodyReadContext(instance(), KEY, file(), undefined, { ...task(), processInstanceId: 'other' }))
  assert.throws(() => identity.resolveDccTaskHandlingLocation(instance(), KEY, { ...task(), processInstanceId: 'other' }))
  const context = identity.resolveDccApprovalBodyReadContext(instance(), KEY, file(), undefined, task())
  assert.throws(() => body.serializeDccBodyReadContext('12', context))
  assert.throws(() => resolveDetailReadSelection(FILE, { bodyReadContext: body.serializeDccBodyReadContext(FILE, context), taskId: 'other' }))
  assert.throws(() => body.normalizeDccBodyReadContext(FILE, { ...context, intent: 'TRAINING_APPLICATION' }))
})

test('external progress uses its exact BPM definition and current file binding without fabricating a modern attribute round', () => {
  const input = { fileId: FILE, bpmRound: 'external-round', nativeBpmRound: 'external-round', rounds: [],
    approvalDetail: { processInstance: instance(), processDefinition: { id: 'external-definition', key: KEY } } }
  const scope = progress.resolveApprovalProgressScope(input)
  assert.equal(scope.applicationType, 'EXTERNAL_REVIEW')
  assert.equal(scope.flowContract, undefined)
  assert.match(progress.getNativeApprovalProcessText(scope), /文控初审.*会签.*批准.*文控终审/)
  assert.throws(() => progress.buildNativeApprovalProgress(scope, { fileId: FILE }, []))
  for (const changes of [{ nativeBpmRound: 'old' }, { fileId: '12' },
    { approvalDetail: { ...input.approvalDetail, processDefinition: { id: 'other', key: KEY } } }])
    assert.throws(() => progress.resolveApprovalProgressScope({ ...input, ...changes }))
})
