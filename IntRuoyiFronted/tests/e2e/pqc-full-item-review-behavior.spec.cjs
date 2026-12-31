const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const root = path.resolve(__dirname, '../..')
function load(relative) {
  const filename = path.join(root, relative)
  const source = ts.transpileModule(fs.readFileSync(filename, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const mod = { exports: {} }
  new Function('require', 'module', 'exports', source)(name => {
    assert.equal(name, '@/utils/exactIntegerJson')
    return load('src/utils/exactIntegerJson.ts')
  }, mod, mod.exports)
  return mod.exports
}
const { buildPqcReviewItems, isPqcReviewComplete, pqcReviewContextKey, formatPqcReviewStandard } = load('src/views/mes/pro/processpool/components/pqcInspectionReview.ts')
const expected = id => ({ eventId: id, payloadHash: `hash-${id}`, revisionId: id, reviewId: id, reviewRound: 1 })
const item = (overrides = {}) => ({ itemCode: 'I1', itemName: '直径', standardText: '外径要求', standardLowerLimit: 0, standardUpperLimit: 2, standardPrecision: 2, standardUnit: 'mm', inspectionMethod: '测量', resultType: 'DECIMAL', sampleValues: ['0.00', '1.20'], selectedEquipmentCode: 'G01', selectedEquipmentName: '卡尺', selectedEquipmentNumber: '001', judgement: 'SUCCESS', ...overrides })
const submission = (id, changes = {}, itemChanges = {}, config = {}) => ({ id, qaProcessId: 10, qaProcessName: '工序A', inspectionType: 'FIRST', roundNo: 1,
  originalPayloadJson: JSON.stringify({ businessDate: '2026-01-01', scrapQuantity: 3, pqcItemDetails: [item(itemChanges)], selectedProcess: { inspectionItems: [{ itemCode: 'I1', inspectionTool: '游标卡尺', samplingPlanText: '全检', ...config }] } }), ...changes })
const detail = submissions => ({ expectedReviews: submissions.map(row => expected(row.id)), pqcProcessSubmissions: submissions })
test('检验项目只关联本次提交的签名，缺失时不借用组内签名或提交时间', () => {
  const first = { signatureId: '9007199254740993', signerName: '首检员', signedAt: 1100, completedAt: 1000 }
  const patrol = { signatureId: 22, signerName: '巡检员', signedAt: 2100, completedAt: 2000 }
  const value = detail([
    submission(1, first),
    submission(2, { ...patrol, inspectionType: 'PATROL', initialSubmittedAt: 1200, submittedAt: 2200 }),
    submission(3, { actualEmployeeUserName: '检验员', submittedAt: 3100, signatureId: 33 })
  ])
  const { rows } = buildPqcReviewItems(value)
  assert.deepEqual(rows.map(row => row.signature), [
    { signatureId: first.signatureId, signer: '首检员', signedAt: 1100, completedAt: 1000 },
    { signatureId: 22, signer: '巡检员', signedAt: 2100, completedAt: 2000 },
    undefined
  ])
})

test('缺少展示名或实际完成时间时仍保留有编号和签署时间的真实签名', () => {
  const { rows, error } = buildPqcReviewItems(detail([
    submission(1, { signatureId: '9007199254740993', signedAt: 1100 }),
    submission(2, { signatureId: 22, signerName: '', signedAt: 2100, completedAt: 2000 }),
    submission(3, { signatureId: 33, signerName: '检验员', signedAt: 3100 }),
    submission(4, { signerName: '未签人员', signedAt: 4100, submittedAt: 4200 })
  ]))
  assert.equal(error, undefined)
  assert.deepEqual(rows.map(row => row.signature), [
    { signatureId: '9007199254740993', signer: undefined, signedAt: 1100, completedAt: undefined },
    { signatureId: 22, signer: '', signedAt: 2100, completedAt: 2000 },
    { signatureId: 33, signer: '检验员', signedAt: 3100, completedAt: undefined },
    undefined
  ])
})

test('缺签只在签名单元格显示空态，不增加整表红色提示', () => {
  const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/processpool/components/PqcInspectionReviewTable.vue'), 'utf8')
  const column = source.match(/<el-table-column label="检验员签名"[^>]*>([\s\S]*?)<\/el-table-column>/)[1]
  assert.match(column, /<SignatureTimeLink v-if="row.signature" v-bind="row.signature" show-signer \/>/)
  assert.match(column, /<span v-else>--<\/span>/)
  assert.doesNotMatch(source, /result\.rows\.some\(row => !row\.signature\)|部分检验记录缺少完整的电子签名信息/)
})

test('same formal item merges across rounds while retaining every sample, equipment and per-inspection loss', () => {
  const value = detail([submission(1), submission(2, { inspectionType: 'PATROL', roundNo: 2 })])
  value.scrapQuantity = 999
  const result = buildPqcReviewItems(value)
  assert.equal(result.error, undefined)
  assert.equal(result.rows.length, 2)
  assert.equal(result.rows[0].groupKey, result.rows[1].groupKey)
  assert.deepEqual(result.rows.map(row => row.sampleValues), [['0.00', '1.20'], ['0.00', '1.20']])
  assert.deepEqual(result.rows.map(row => row.lossQuantity), [3, 3])
  assert.equal(result.rows[0].selectedEquipmentNumber, '001')
  assert.equal(result.rows[0].standardPrecision, 2)
  assert.equal(result.rows[0].businessDate, '2026-01-01')
  assert.equal(formatPqcReviewStandard(result.rows[0]), '外径要求；0 ~ 2mm')
})
test('different process, standard, method, precision, tool or sampling plan remains separate', () => {
  for (const other of [submission(2, { qaProcessId: 11, qaProcessName: '工序B' }), submission(2, {}, { standardUpperLimit: 3 }), submission(2, {}, { inspectionMethod: '目视' }), submission(2, {}, { standardPrecision: 3 }), submission(2, {}, {}, { inspectionTool: '千分尺' }), submission(2, {}, {}, { samplingPlanText: '抽检' })]) {
    const result = buildPqcReviewItems(detail([submission(1), other]))
    assert.equal(result.error, undefined)
    assert.notEqual(result.rows[0].groupKey, result.rows[1].groupKey)
  }
})
test('every expected group member needs every item checked, reference items never expand signature scope', () => {
  const value = detail([submission(1), submission(2), submission(3)])
  value.expectedReviews = [expected(1), expected(2)]
  const { rows } = buildPqcReviewItems(value)
  const checked = rows.filter(row => row.inSignature).map(row => row.key)
  assert.equal(rows[2].inSignature, false)
  assert.equal(isPqcReviewComplete(rows, checked, ['1', '2']), true)
  assert.equal(isPqcReviewComplete(rows, checked.slice(1), ['1', '2']), false)
  assert.equal(isPqcReviewComplete(rows, checked, ['1', '2', '4']), false)
  assert.equal(isPqcReviewComplete(rows, checked, []), false)
})
test('missing member, malformed snapshot and blank sample surface errors and cannot be reviewed', () => {
  const missing = detail([submission(1)])
  missing.expectedReviews.push(expected(2))
  for (const value of [missing, detail([submission(1, { originalPayloadJson: '{}' })]), detail([submission(1, { originalPayloadJson: '{broken' })]), detail([submission(1, {}, { sampleValues: [''] })]), detail([submission(1, { qaProcessId: undefined })])]) {
    const result = buildPqcReviewItems(value)
    assert.ok(result.error)
    assert.deepEqual(result.rows, [])
    assert.equal(isPqcReviewComplete(result.rows, [], ['1']), false)
  }
})
test('signature fingerprint tolerates ordering and invalidates any changed formal review context', () => {
  const values = [expected(1), expected(2)]
  assert.equal(pqcReviewContextKey(values), pqcReviewContextKey([...values].reverse()))
  for (const field of ['payloadHash', 'revisionId', 'reviewId', 'reviewRound']) {
    const changed = structuredClone(values)
    changed[0][field] = 'changed'
    assert.notEqual(pqcReviewContextKey(values), pqcReviewContextKey(changed))
  }
})
test('单条复核保留生产全况和项目明细，批量审核的已复核列自动勾选且只读', () => {
  const read = relative => fs.readFileSync(path.join(root, relative), 'utf8')
  const leader = read('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
  const batch = read('src/views/mes/pro/processpool/components/BatchSubmissionApprovalDialog.vue')
  assert.match(read('src/views/mes/pro/processpool/components/PqcInspectionReviewTable.vue'), /<FrontlinePqcSampleResults/)
  assert.match(read('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), /<FrontlinePqcSampleResults/)
  assert.match(leader, /<PqcReviewProductionOverview/)
  assert.match(leader, /<PqcInspectionReviewTable/)
  assert.match(leader, /activeLeaderTab.value === 'PQC' && reviewBlocked.value/)
  assert.match(batch, /!allPqcReviewed.value/)
  assert.match(batch, /String\(row.activeOrderId\) !== String\(detail.activeOrderId\)/)
  assert.match(batch, /String\(row.workOrderId\) !== String\(detail.workOrderId\)/)
  assert.match(leader, /<PqcReviewOrderContext/)
  assert.doesNotMatch(batch, /PqcReviewOrderContext|订单生产数量|产品批号|产品规格|pqcOrderDetails/)
  assert.doesNotMatch(batch, /PqcReviewProductionOverview|PqcInspectionReviewTable|生产全况|PQC项目明细/)
  const summaryTable = batch.match(/<el-table\s[^>]*:data="pendingRows"[\s\S]*?<\/el-table>/)[0]
  assert.match(summaryTable, /label="生产订单号" prop="workOrderCode"/)
  assert.match(summaryTable, /label="已复核"[\s\S]*?<el-checkbox\s+:model-value="allPqcReviewed"\s+disabled\s/)
})

test('从待审列表打开详情时必须与点击行的活跃订单和生产订单一致', async () => {
  const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
  const method = source.slice(source.indexOf('const loadSubmissionDetail ='), source.indexOf('const backToPqcManagement ='))
  const row = { id: 1, activeOrderId: '9007199254740993', workOrderId: 42 }
  const errors = []
  const state = {
    submissionDetailReadGeneration: 0, detailLoading: {}, detail: {}, pqcDetailQuery: {},
    getTeamLeaderPqcProcessDetail: () => state.response,
    resolveErrorMessage: error => error.message, ElMessage: { error: message => errors.push(message) }
  }
  const code = ts.transpileModule(method + '\nreturn loadSubmissionDetail', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const loadDetail = new Function(...Object.keys(state), code)(...Object.values(state))
  state.response = { ...row, workOrderId: '42' }
  await loadDetail(row.id, { history: false, row })
  assert.equal(state.detail.value, state.response)
  assert.deepEqual(errors, [])
  for (const change of [{ activeOrderId: '9007199254740992' }, { workOrderId: 43 }]) {
    state.response = { ...row, ...change }
    await loadDetail(row.id, { history: false, row })
    assert.equal(state.detail.value, undefined)
    assert.match(errors.pop(), /订单信息不一致/)
  }
})
