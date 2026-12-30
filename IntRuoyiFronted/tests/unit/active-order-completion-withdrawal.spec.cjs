const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const read = file => fs.readFileSync(path.resolve(__dirname, '../../src', file), 'utf8')
const page = parse(read('views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')).descriptor
function definitions(source, names) {
  const ast = ts.createSourceFile('source.ts', source, ts.ScriptTarget.Latest, true)
  const body = ast.statements.filter(node => ts.isVariableStatement(node) &&
    names.includes(node.declarationList.declarations[0].name.getText(ast)))
    .map(node => node.getText(ast).replace(/^export /, '')).join('\n')
  assert.equal(body.match(/^const /gm).length, names.length)
  return ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
}
const script = definitions(page.scriptSetup.content, [
  'canWithdrawActiveOrderRelease', 'withdrawActiveOrderRelease', 'requireActiveOrderReleaseIdentity',
  'isActiveOrderReleaseApplicationLocked', 'formatActiveOrderProgressPercent'
]) + definitions(read('api/mes/pro/processpool/teamLeader.ts'), ['withdrawTeamLeaderActiveOrderRelease'])

test('an old PQC link reports the withdrawn round only after checking its identity', () => {
  const pqc = parse(read('views/mes/pro/production-release/PqcProductionReleasePage.vue')).descriptor
  const source = definitions(pqc.scriptSetup.content, [
    'isExactPositiveId', 'isFormalSignedTime', 'requirePqcReleaseAuthority'
  ])
  const check = new Function(source + '\nreturn requirePqcReleaseAuthority')()
  const context = { applicationId: '465', pqcReleaseWorkTaskId: '900000006598' }
  const receipt = { ...context, status: 'PQC_RELEASE_WITHDRAWN' }
  assert.throws(() => check(receipt, context), /已撤销完工/)
  assert.throws(() => check(receipt, { ...context, applicationId: '466' }), /不一致/)
  assert.equal(check({ ...receipt, status: 'PQC_RELEASE_PENDING' }, context), 'PENDING')
})

function setup() {
  const row = {
    id: '2134219677844803584', workOrderCode: 'WO-1', batchCode: 'B-1', inspectionProgressPercent: '17.8',
    releaseApplicationId: '2134219677844803585', releaseApplicationVersion: 2,
    releaseApplicationStatus: 'PQC_RELEASE_PENDING', completionWithdrawable: true
  }
  const calls = []
  const ctx = {
    handoffReadOnly: { value: false }, requireWritableHandoff: () => !ctx.handoffReadOnly.value,
    activeOrderTestResetSubmitting: {}, activeOrderSimulationSubmittingId: {}, releaseApplicationSubmittingId: {},
    releaseApplicationLocks: new Map(), releaseApplicationIdempotencyKeys: new Map([[row.id, 'old']]),
    activeOrderReadGeneration: 3, leaderReleaseGuard: { invalidate() {}, capture: () => () => ctx.current },
    current: true,
    approvalInvalidation: {
      syncSession: () => ({ key: 'one' }), isCurrent: () => ctx.current,
      captureHandoffReceiptSuccess: (_, type, id) => ({ type, id }),
      publishEdhrSuccess: event => calls.push({ event })
    },
    ElMessageBox: { prompt: async (message, title, options) => {
      calls.push({ message, title, options })
      return { value: '  误点完工  ' }
    } },
    ElMessage: {
      success: success => calls.push({ success }), error: error => calls.push({ error }),
      warning: warning => calls.push({ warning })
    },
    resolveErrorMessage: error => error.message,
    request: { post: async req => { calls.push({ req }); return true } },
    loadActiveOrders: async () => { calls.push({ refresh: true }) }
  }
  const actions = Function(...Object.keys(ctx), script +
    ';return { show: canWithdrawActiveOrderRelease, submit: withdrawActiveOrderRelease }')(...Object.values(ctx))
  return { row, calls, ctx, ...actions }
}

test('incomplete pending orders show the action only when the server grants it', () => {
  const { show, row, ctx } = setup()
  assert.match(page.template.content, /v-if="canWithdrawActiveOrderRelease\(row\)"[^>]*release-apply[^>]*@click="withdrawActiveOrderRelease\(row\)"/)
  assert.equal(show(row), true)
  assert.equal(show({ ...row, inspectionProgressPercent: 0 }), true)
  for (const pct of [100, '100.0', null, undefined, '', -1, '未知']) {
    assert.equal(show({ ...row, inspectionProgressPercent: pct }), false)
  }
  for (const override of [{ completionWithdrawable: false }, { temporaryFrozen: true }, { readBlocked: true },
    { releaseApplicationStatus: 'RELEASED' }, { pendingNonconformanceReviews: [{}] }]) {
    assert.equal(show({ ...row, ...override }), false)
  }
  ctx.handoffReadOnly.value = true
  assert.equal(show(row), false)
})

test('reason and exact original application identity are submitted once, then refresh follows the receipt', async () => {
  const { submit, row, calls, ctx } = setup()
  await Promise.all([submit(row), submit(row)])
  const [{ options, message }, { req }, { event }, { success }, { refresh }] = calls
  assert.match(message, /WO-1.*B-1.*17\.8%/)
  assert.equal(typeof options.inputValidator('  '), 'string')
  assert.equal(typeof options.inputValidator('a'.repeat(201)), 'string')
  assert.equal(options.inputValidator('误点'), true)
  assert.equal(req.url, '/mes/pro/process-pool/team-leader/active-order/release/withdraw')
  assert.deepEqual(req.data, { activeOrderId: row.id, applicationId: row.releaseApplicationId, expectedVersion: 2, reason: '误点完工' })
  assert.deepEqual(event, { type: 'ACTIVE_ORDER', id: row.id })
  assert.match(success, /已撤销完工/)
  assert.equal(refresh, true)
  assert.equal(calls.length, 5)
  assert.equal(ctx.releaseApplicationIdempotencyKeys.size, 0)
  assert.equal(ctx.releaseApplicationSubmittingId.value, undefined)
})

test('cancel, changed session and changed application prevent submission', async () => {
  for (const scenario of ['cancel', 'session', 'version']) {
    const { submit, row, calls, ctx } = setup()
    ctx.ElMessageBox.prompt = async () => {
      if (scenario === 'cancel') throw 'cancel'
      if (scenario === 'session') ctx.current = false
      if (scenario === 'version') row.releaseApplicationVersion++
      return { value: '误点' }
    }
    await submit(row)
    assert.equal(calls.some(call => call.req || call.success || call.refresh), false)
  }
})

test('write failure keeps the request key and the original status', async () => {
  const { submit, row, calls, ctx } = setup()
  ctx.request.post = async () => { throw new Error('PQC已处理') }
  await submit(row)
  assert.equal(calls[1].error, 'PQC已处理')
  assert.equal(calls.length, 2)
  assert.equal(row.releaseApplicationStatus, 'PQC_RELEASE_PENDING')
  assert.equal(ctx.releaseApplicationIdempotencyKeys.get(row.id), 'old')
  assert.equal(ctx.releaseApplicationSubmittingId.value, undefined)
})
