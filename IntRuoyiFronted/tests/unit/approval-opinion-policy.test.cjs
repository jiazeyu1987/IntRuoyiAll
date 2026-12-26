const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const { createRequire } = require('node:module')
const ts = require('typescript')
const bindSignature = require('../helpers/load-signature-session.cjs')
const { parse } = require('vue/compiler-sfc')
const { computed, reactive, ref } = require('vue')
const Schema = createRequire(require.resolve('element-plus'))('async-validator').default

function declarations(file, names, runtime = {}) {
  const source = parse(fs.readFileSync(`src/views/${file}`, 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile(file + '.ts', source, ts.ScriptTarget.Latest, true)
  const selected = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(declaration => names.includes(declaration.name.text)))
  assert.equal(selected.length, names.length)
  const code = selected.map(statement => statement.getText(ast)).join('\n') + `\nexports = {${names.join(',')}}`
  const env = { computed, reactive, ref, ...runtime }
  vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, env)
  return env.exports
}

const blankReasons = ['', ' \t\n', '\u3000']

function dccActions() {
  const exports = {}, sent = []
  const source = fs.readFileSync('src/views/dcc/controlled-file/detail/approval-actions.ts', 'utf8')
  new Function('exports', 'require', ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText)(exports, name => {
    if (name === '@/utils/errorMessage') return require('../helpers/load-chinese-errors.cjs')()

    if (name.endsWith('/workflow')) {
      const transport = action => async (id, payload) => { sent.push({ action, payload }); return { controlledFileId: id } }
      return { approveControlledFileTask: transport('approve'), rejectControlledFileTask: transport('reject'),
        DccTaskActionError: Error, isControlledFileTaskPasswordInvalidError: () => false }
    }
    if (name === '../shared/lifecycle') return { getDccControlledFileStageByKey: () => undefined }
    throw Error(name)
  })
  return { ...exports, sent }
}

test('DCC sends empty approval opinions, blocks blank rejections, and still requires signing password', async () => {
  for (const reason of blankReasons) {
    const h = dccActions()
    const approved = await h.submitDccApprovalAction({ fileId: '10', taskId: 'task', action: 'approve', form: { password: 'secret', reason } })
    assert.equal(approved.success, true)
    assert.equal(h.sent[0].payload.reason, '')
    const rejected = await h.submitDccApprovalAction({ fileId: '10', taskId: 'task', action: 'reject', form: { password: 'secret', reason } })
    assert.equal(rejected.field, 'reason')
    assert.equal(h.sent.length, 1)
  }
  const h = dccActions()
  assert.ok(h.validateDccApprovalActionForm('approve', { password: ' ', reason: '' }).password)
  const result = await h.submitDccApprovalAction({ fileId: '10', taskId: 'task', action: 'reject', form: { password: 'secret', reason: ' 驳回说明 ' } })
  assert.equal(result.success, true)
  assert.equal(h.sent[0].payload.reason, '驳回说明')
})

test('BPM opinion rules ignore old node requirement and reject whitespace while preserving signature requirements', async () => {
  const rules = declarations('bpm/processInstance/detail/ProcessInstanceOperationButton.vue', ['approveReasonRule', 'rejectReasonRule'], {
    reasonRequire: ref(true), nodeTypeName: ref('审批')
  })
  assert.equal(rules.approveReasonRule.value.signPicUrl[0].required, true)
  assert.equal(rules.approveReasonRule.value.nextAssignees[0].required, true)
  for (const reason of blankReasons) {
    await new Schema({ reason: rules.approveReasonRule.value.reason || [] }).validate({ reason })
    await assert.rejects(new Schema({ reason: rules.rejectReasonRule.value.reason }).validate({ reason }))
  }
  await new Schema({ reason: rules.rejectReasonRule.value.reason }).validate({ reason: ' 拒绝说明 ' })
  for (const name of ['approveReasonRule', 'rejectReasonRule']) {
    await new Schema({ reason: rules[name].value.reason }).validate({ reason: '字'.repeat(1000) })
    await assert.rejects(new Schema({ reason: rules[name].value.reason }).validate({ reason: '字'.repeat(1001) }))
  }
})

for (const [moduleCode, sourceTaskType] of [
  ['BPM', 'BPM_TASK'],
  ['DCC', 'DCC_PROJECT_PRODUCT_REVIEW'],
  ['DCC', 'DCC_PROJECT_PRODUCT_APPROVAL']
]) test(`approval center ${sourceTaskType} submits empty APPROVE and blocks empty REJECT before transport`, async () => {
  for (const result of ['APPROVE', 'REJECT']) for (const reason of [...blankReasons, ' 有效说明 ']) {
    const sent = [], errors = []
    const h = declarations('approval-center/index.vue', ['reviewOpinionLimit', 'submitReview'], {
      reviewFields: bindSignature({ signatureBusinessOccurredAt: '2026-12-23T12:34:56' }),
      reviewSubmitting: ref(false), reviewTask: ref({ moduleCode, sourceTaskType, sourceTaskId: 'task', availableActions: ['APPROVE', 'REJECT'] }),
      canReview: () => true, reviewForm: { result, reason, signaturePassword: ' unit-only ' },
      ElMessage: { error: text => errors.push(text), success() {}, warning() {} },
      approvalInvalidation: { syncSession: () => ({ key: 'session' }), isCurrent: () => true },
      buildApprovalCenterRouteStateKey: () => 'route', reviewGeneration: 0, approvalTaskIdentityKey: () => 'task',
      completeApprovalWrite: async ({ write }) => write(),
      reviewApprovalTask: async payload => { sent.push(payload); return true }, resolveErrorMessage: error => error.message
    })
    await h.submitReview()
    assert.equal(sent.length, result === 'REJECT' && !reason.trim() ? 0 : 1)
    if (sent.length) {
      assert.equal(sent[0].reason, reason.trim())
      assert.equal(sent[0].signaturePassword, ' unit-only ')
      assert.equal(sent[0].signatureBusinessOccurredAt, '2026-12-23T12:34:56')
      assert.equal(sent[0].moduleCode, moduleCode)
      assert.equal(sent[0].sourceTaskType, sourceTaskType)
    }
    else assert.match(errors[0], /必须填写原因/)
  }
})

test('MES unified change approval permits empty opinion and retains evidence and submission reason requirements', () => {
  const changeMode = ref('APPROVE'), changeError = ref('')
  const changeForm = { changeRequestId: 10, reason: '', approvalOpinion: '', signoffEvidenceHash: 'hash', idempotencyKey: 'key' }
  const h = declarations('mes/pro/edhr-unified-change/UnifiedChangePage.vue', ['validateActionForm'], { changeMode, changeError, changeForm })
  assert.equal(h.validateActionForm().approvalOpinion, '')
  changeForm.signoffEvidenceHash = ''
  assert.equal(h.validateActionForm(), undefined)
  assert.match(changeError.value, /签核证据/)
  changeForm.signoffEvidenceHash = 'hash'
  changeMode.value = 'SUBMIT'
  assert.equal(h.validateActionForm(), undefined)
  assert.match(changeError.value, /提交原因/)
})

// SRM was retired in d6f3f91755. Approval checks cover the active modules below.
for (const [file, name, field] of [
  ['mall/trade/brokerage/withdraw/BrokerageWithdrawRejectForm.vue', 'formRules', 'auditReason']
]) test(`${file} reject validation blocks empty and whitespace-only reasons`, async () => {
  const h = declarations(file, [name])
  for (const reason of blankReasons) await assert.rejects(new Schema({ [field]: h[name][field] }).validate({ [field]: reason }))
  await new Schema({ [field]: h[name][field] }).validate({ [field]: '拒绝说明' })
})

test('policy switch signs only on confirmation, keeps the target after denial and never writes on cancel', async () => {
  const writes = [], successes = []
  let reloads = 0
  const policySwitch = ref(), switchingPolicyId = ref()
  const credential = ref('unit-first')
  const h = declarations('bpm/businessApprovalPolicy/index.vue',
    ['handlePolicyModeSwitch', 'cancelPolicySwitch', 'confirmPolicySwitch'], {
      policySwitch, switchingPolicyId, policyCredential: credential,
      policySignature: bindSignature({ signatureBusinessOccurredAt: '2026-12-24T07:11:29' }),
      formatPolicyObjectType: x => x, formatPolicyActionCode: x => x,
      getList: async () => { reloads++ }, message: { success: msg => successes.push(msg) },
      resolveBusinessApprovalPolicyErrorMessage: e => e.message,
      BusinessApprovalPolicyApi: {
        async switchPolicyMode(id, data) {
          writes.push({ id, data })
          if (writes.length === 1) throw new Error('签署未成功')
          return { id, policyMode: data.policyMode }
        }
      }
    })
  const row = { id: 33, objectType: '工单', actionCode: '提交', policyMode: 'DIRECT' }
  h.handlePolicyModeSwitch(row, true)
  await h.cancelPolicySwitch(false)
  assert.equal(policySwitch.value, undefined)
  assert.equal(writes.length, 0)
  h.handlePolicyModeSwitch(row, true)
  await assert.rejects(h.confirmPolicySwitch(), /签署未成功/)
  assert.equal(policySwitch.value.id, 33)
  assert.equal(switchingPolicyId.value, undefined)
  assert.deepEqual(successes, [])
  credential.value = ' unit-retry '
  await h.confirmPolicySwitch()
  assert.equal(writes.length, 2)
  assert.ok(writes.every(w => w.id === 33 && w.data.policyMode === 'BPM_REQUIRED'))
  assert.equal(writes[1].data.signaturePassword, credential.value)
  assert.equal(writes[1].data.signatureBusinessOccurredAt, '2026-12-24T07:11:29')
  assert.equal(policySwitch.value, undefined)
  assert.equal(reloads, 3)
  assert.deepEqual(successes, ['审批流程已开启'])
})
