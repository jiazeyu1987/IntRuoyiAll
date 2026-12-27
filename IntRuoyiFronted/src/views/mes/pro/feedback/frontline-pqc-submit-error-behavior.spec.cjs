const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const axios = require('axios')
const { ref } = require('vue')
const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const recovery = {}
new Function('exports', ts.transpileModule(fs.readFileSync(path.join(__dirname, 'frontlineRecovery.ts'), 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText)(recovery)
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const statements = ast.statements.filter((s) => ts.isVariableStatement(s) &&
  s.declarationList.declarations.every((d) => /^(handleConfirmPqcSubmit|recoverPqcSubmitReceiptAfterUncertainError|isPqcSubmitTimeout)$/.test(d.name.getText(ast))))
const executable = ts.transpileModule(statements.map((s) => s.getText(ast)).join('\n') +
  '\nreturn { handleConfirmPqcSubmit }', { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
function harness(error, receipt = { pqcTaskId: 1, pqcEventId: 88 }, payloads = [{ pqcTaskId: 1 }]) {
  const observed = { reads: 0, resets: 0, cleared: [], successes: [], errors: [], submits: [], returns: [] }
  const frontlineErrorMessage = ref('')
  const dependencies = {
    ...recovery, frontlineErrorMessage,
    FRONTLINE_PQC_RESULTS: { DETECTION_FAILED: 'DETECTION_FAILED' },
    pqcRowSignatureTaskId: ref(), pqcBatchSignatureTaskIds: ref([]), pqcBatchSignedCount: ref(0),
    allSwitchablePqcProcessOptions: ref([]), nextPqcProcess: ref(),
    savePendingInspectionDrafts: inputs => inputs.map(() => []),
    describePqcSubmissionIdentity: p => p.pqcTaskId,
    resetPqcBatchSignatureState() {}, syncPqcSubmittedInspectionInBackground() {},
    cleanupPqcReturnQueryAfterSubmit() {},
    syncPqcSubmissionReceipts: (_, receipts) => observed.successes.push(...receipts.map(r => r.pqcEventId)),
    submitReturnedPqcInspection: async returned => {
      observed.returns.push(returned.row.rejectedReviewId)
      throw error
    },
    pqcSignatureCredentialType: ref('PASSWORD'), pqcFields: { capture: () => ({}) },
    pqcSubmitGuard: { capture: () => () => true },
    approvalInvalidation: {
      syncSession: () => ({ key: 'session' }),
      captureHandoffSourceSuccess: () => ({ session: { key: 'session' } }),
      publishEdhrSuccess() {}, isCurrent: () => true
    },
    assertPqcFormalSubmissionReady() {},
    verifyPendingPqcSubmission: async (tasks, current) => current() && tasks.length > 0,
    cloneDeep: structuredClone,
    pqcMethodKey: (session, payload) => session + '/' + payload.pqcTaskId,
    pqcMethodWrites: new Set(), pqcUncertainMethods: new Set(), pqcMethodReceipts: new Map(),
    pqcActionInProgress: ref(false), currentLoginUserId: ref(9), route: { query: {} },
    applyPqcTaskSnapshotToDraft() {},
    isAxiosError: axios.isAxiosError,
    hasReturnNotification: ref(false), isInitialHandoffBlocked: ref(false),
    activePqcTaskOption: ref({ pqcTaskId: 1 }),
    deviceState: { selectedProcess: { pqcTaskOptions: [] } }, isFrontlinePqcProcess: () => true,
    pqcSubmitResultUncertain: ref(false), pqcSignatureDialogVisible: ref(true),
    payloadLoading: ref(false), pqcSignaturePassword: ref('test-only'),
    assertPqcSignatureAndQuantityReady: () => {}, assertPqcCurrentProcessAllMethodSubmissionReady: () => {},
    buildPqcInspectionSubmitPayloads: () => payloads.map(p => ({qaProcessId: p.pqcTaskId, ...p})),
    resetPqcSubmissionDraft: () => { observed.resets++ },
    resetPqcSubmissionDrafts: ids => { observed.resets++; observed.cleared.push(...ids) },
    clearFrontlineError: () => { observed.errors = [] },
    resolveErrorMessage: (e) => e instanceof Error ? e.message : String(e),
    showFrontlineError: (e) => {
      frontlineErrorMessage.value = e instanceof Error ? e.message : String(e)
      observed.errors.push(frontlineErrorMessage.value)
    },
    message: { success: (text) => observed.successes.push(text) },
    ProFeedbackApi: {
      getPqcProcesses: async () => [{ pqcTaskOptions: [] }],
      submitFrontlinePqcInspection: async (payload) => {
        observed.submits.push(payload.pqcTaskId)
        const failure = typeof error === 'function' ? error(payload) : error
        if (failure) throw failure
        return { pqcTaskId: payload.pqcTaskId, pqcEventId: 99 }
      },
      getFrontlinePqcSubmitReceipt: async () => {
        observed.reads++
        if (receipt instanceof Error) throw receipt
        return receipt
      }
    }
  }
  return { ...dependencies, observed, ...new Function(...Object.keys(dependencies), executable)(...Object.values(dependencies)) }
}
for (const error of [Object.assign(new Error('content conflict'), { code: 409 }),
  Object.assign(new Error('audit failed'), { code: 100900 }), new Error('timeout is business text'),
  new axios.AxiosError('server rejected', 'ECONNABORTED', undefined, undefined, { status: 409 }),
  Object.assign(new Error('not axios'), { code: 'ECONNABORTED' })]) {
  test(`explicit failure ${error.message} never reads old receipt or succeeds`, async () => {
    const h = harness(error); await h.handleConfirmPqcSubmit()
    assert.equal(h.observed.reads, 0)
    assert.deepEqual(h.observed.successes, [])
    assert.equal(h.observed.resets, 0)
    assert.deepEqual(h.observed.errors, [error.message])
    assert.equal(h.payloadLoading.value, false)
    assert.equal(h.pqcSignaturePassword.value, '')
  })
}
test('returned inspection lock rollback leaves the draft editable without reading the original receipt', async () => {
  const failure = Object.assign(new Error('本次修改和签名均未保存'), { code: 1040760423 })
  const h = harness(failure)
  h.allSwitchablePqcProcessOptions.value = [{ pqcTaskOptions: [{ pqcTaskId: 1, returnedSubmission: { row: { rejectedReviewId: 31 } } }] }]
  await h.handleConfirmPqcSubmit()
  assert.deepEqual(h.observed.returns, [31])
  assert.deepEqual(h.observed.errors, [failure.message])
  assert.equal(h.observed.reads, 0)
  assert.equal(h.observed.resets, 0)
  assert.equal(h.pqcSignatureDialogVisible.value, false)
  assert.equal(h.pqcSignaturePassword.value, '')
  assert.equal(h.pqcUncertainMethods.size, 0)
  assert.equal(h.pqcMethodWrites.size, 0)
})
for (const code of [500, 'INVALID_RECEIPT']) {
  test('unconfirmed return ' + code + ' blocks repeat signing without using the original receipt', async () => {
    const h = harness(Object.assign(new Error('未确认'), {code}))
    h.allSwitchablePqcProcessOptions.value = [{ pqcTaskOptions: [{ pqcTaskId: 1, returnedSubmission: { row: { rejectedReviewId: 31 } } }] }]
    await h.handleConfirmPqcSubmit()
    await h.handleConfirmPqcSubmit()
    assert.deepEqual(h.observed.returns, [31])
    assert.equal(h.observed.reads, 0)
    assert.equal(h.observed.resets, 0)
    assert.match(h.observed.errors[0], /检验重签结果不确定.*核对本次退回的更正记录.*请勿重复签名/)
    assert.equal(h.pqcSubmitResultUncertain.value, true)
  })
}
for (const code of ['ECONNABORTED', 'ETIMEDOUT', 'ERR_NETWORK', 'ERR_CANCELED']) {
  for (const receipt of [{ pqcTaskId: 1, pqcEventId: 88 },
    { pqcTaskId: 1, pqcEventId: 88, sourceRevision: 3, payloadHash: 'server-canonical-hash' },
    null, new Error('receipt read failed')]) {
    test(`${code} without matching request evidence stays uncertain (${receipt === null ? 'absent' : receipt instanceof Error ? 'read failed' : 'old receipt'})`, async () => {
      const h = harness(new axios.AxiosError('structured transport failure', code), receipt)
      await h.handleConfirmPqcSubmit()
      assert.equal(h.observed.reads, 1)
      assert.equal(h.pqcSubmitResultUncertain.value, true)
      assert.equal(h.observed.resets, 0)
      assert.deepEqual(h.observed.successes, [])
      assert.match(h.observed.errors[0], /检验提交结果待核实.*核对后再操作/)
      assert.equal(h.pqcSignatureDialogVisible.value, false)
      assert.equal(h.payloadLoading.value, false)
      await h.handleConfirmPqcSubmit()
      assert.equal(h.observed.submits.length, 1)
    })
  }
}
test('formal success retains normal completion', async () => {
  const h = harness(undefined); await h.handleConfirmPqcSubmit()
  assert.equal(h.observed.resets, 1)
  assert.equal(h.observed.reads, 0)
  assert.equal(h.observed.successes.length, 1)
  assert.equal(h.observed.successes[0], 99)
  assert.deepEqual(h.observed.errors, [])
})

test('actual Axios response rejection preserves timeout identity and code', async () => {
  const service = fs.readFileSync(path.resolve(__dirname, '../../../../config/axios/service.ts'), 'utf8')
  const serviceAst = ts.createSourceFile('service.ts', service, ts.ScriptTarget.Latest, true)
  const registration = serviceAst.statements.find((s) => ts.isExpressionStatement(s) &&
    ts.isCallExpression(s.expression) && s.expression.expression.getText(serviceAst) === 'service.interceptors.response.use')
  assert.ok(registration)
  const rejectSource = registration.expression.arguments[1].getText(serviceAst)
  const code = ts.transpileModule(`const reject = ${rejectSource}; return reject`, {
    compilerOptions: { target: ts.ScriptTarget.ES2020 }
  }).outputText
  const load = (relativePath, imports = {}) => {
    const exports = {}
    const compiled = ts.transpileModule(fs.readFileSync(path.resolve(__dirname, relativePath), 'utf8'), {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
    }).outputText
    Function('require', 'exports', compiled)(id => imports[id], exports)
    return exports
  }
  const codes = load('../../../../config/axios/errorCode.ts')
  const { localizeRequestError } = load('../../../../utils/errorMessage.ts', { '../config/axios/errorCode': codes })
  const reject = new Function('useI18n', 'ElMessage', 'console', 'assertRequestContextCurrent', 'localizeRequestError', 'logTransportFailure', code)(
    () => ({ t: (key) => key }), { error() {} }, { log() {} }, () => {}, localizeRequestError, () => {})
  const original = new axios.AxiosError('transport timeout', 'ECONNABORTED', { ignoreErrorMessage: true })
  await assert.rejects(reject(original), (error) => error === original &&
    axios.isAxiosError(error) && error.code === 'ECONNABORTED' && !error.response)
})
test('second method failure does not claim all methods successful', async () => {
  const h = harness((p) => p.pqcTaskId === 2 ? new Error('audit failed') : undefined,
    { pqcTaskId: 2, pqcEventId: 88 }, [{ pqcTaskId: 1 }, { pqcTaskId: 2 }, { pqcTaskId: 3 }])
  await h.handleConfirmPqcSubmit()
  assert.deepEqual(h.observed.submits, [1, 2])
  assert.deepEqual(h.observed.successes, [99])
  assert.deepEqual(h.observed.cleared, [1])
  assert.match(h.observed.errors.at(-1), /已确认提交 1 项.*audit failed/)
})

test('historical missing performedBy snapshot fails without receipt lookup or draft reset', async () => {
  const error = Object.assign(new Error('历史提交缺少 performedBy 身份快照，无法通过审计校验'), {
    code: 100900, details: { field: 'performedBy' }
  })
  const h = harness(error, { pqcTaskId: 1, pqcEventId: 88, sourceRevision: 1 })
  await h.handleConfirmPqcSubmit()
  assert.equal(h.observed.reads, 0)
  assert.equal(h.observed.resets, 0)
  assert.deepEqual(h.observed.successes, [])
  assert.deepEqual(h.observed.errors, [error.message])
  assert.equal(h.pqcSubmitResultUncertain.value, false)
})

test('second method timeout stops third and preserves uncertainty instead of overwriting it', async () => {
  const h = harness((p) => p.pqcTaskId === 2
    ? new axios.AxiosError('transport timeout', 'ETIMEDOUT') : undefined,
  { pqcTaskId: 2, pqcEventId: 88 }, [{ pqcTaskId: 1 }, { pqcTaskId: 2 }, { pqcTaskId: 3 }])
  await h.handleConfirmPqcSubmit()
  assert.deepEqual(h.observed.submits, [1, 2])
  assert.equal(h.observed.reads, 1)
  assert.deepEqual(h.observed.cleared, [1])
  assert.deepEqual(h.observed.successes, [99])
  assert.match(h.observed.errors.at(-1), /已确认提交 1 项，结果待核实 1 项，尚未提交 1 项.*不要重复签署.*查到以前的检验记录.*无法确认本次是否提交成功/)
  assert.equal(h.pqcSubmitResultUncertain.value, true)
})
