const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { compileTemplate } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')
const signatureEvidence = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/views/signature-governance/components/signatureRecordEvidence.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(signatureEvidence)
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const marker = source.indexOf('    data-team-leader-submission-detail-drawer')
const body = source.slice(source.indexOf('    <div v-loading=', marker), source.indexOf('    <template #footer>', marker))
const compiled = compileTemplate({ source: body, filename: 'submission-detail.vue', id: 'submission-detail' })
assert.deepEqual(compiled.errors, [])
const out = {}
vm.runInNewContext(ts.transpileModule(compiled.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText, { exports: out, require: () => vue })
const helper = source.match(/const resolveProductionClearanceConfirmationText = \([\s\S]*?\n\}/)[0]
const confirmation = vm.runInNewContext(ts.transpileModule(helper + '\nresolveProductionClearanceConfirmationText', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, {
  resolvePqcPayloadPair: row => ({ rootPayload: JSON.parse(row.originalPayloadJson || '{}') }),
  normalizeSubmissionArray: value => Array.isArray(value) ? value : [],
  isRecord: value => value !== null && typeof value === 'object'
})
const shell = vue.defineComponent({ setup: (_, { slots }) => () => vue.h('section', slots.default?.()) })
async function render(pqc, payload = {}) {
  const context = {
    detailLoading: false, detail: {
      id: 327854, actualEmployeeUserName: '真实提交员工', processName: '正式工序',
      submittedSummary: '生产提交摘要', originalPayloadJson: JSON.stringify(payload), workOrderCode: 'WO-327854',
      submissionSignatures: [{ signatureId: '601', signerName: '真实提交员工', signedAt: '2026-12-30T09:00:00', completedAt: '2026-12-29T16:00:00' }],
      reviewSignatures: [{ signatureId: '602', signerName: '真实复核员工', signedAt: '2026-12-30T10:00:00', completedAt: '2026-12-30T10:00:00' }]
    },
    isPqcSubmissionRow: () => pqc, formatDateTime: () => '真实提交时间',
    resolveSubmissionCompletionQuantity: () => 17, resolveSubmissionLossQuantity: () => 3,
    pqcDetailProductionQuantity: '1800 支',
    resolveSubmissionReviewStatusText: () => '待复核', resolveProductionClearanceConfirmationText: confirmation,
    resolveSubmissionEquipmentItems: () => [{ key: 'device', label: '设备', valueText: '设备甲' }],
    resolveSubmissionParameterItems: () => [{ key: 'parameter', label: '温度', valueText: '27℃' }],
    resolveSubmissionLossBreakdownItems: () => [], pqcDetailQuery: {}, pqcDetailRows: [], pagedPqcDetailRows: [], pqcDetailFilterDefinitions: [], pqcDetailQuickFilterState: {}, pqcDetailOperatorOptions: [], pqcDetailColumns: [], pqcDetailTotal: 0
  }
  const app = vue.createSSRApp({ setup: () => context, render: out.render })
  for (const name of ['el-table', 'el-table-column', 'el-empty', 'el-descriptions', 'el-descriptions-item', 'el-tag', 'UnifiedListTemplate']) app.component(name, shell)
  app.component('WorkOrderCodeLink', { props: ['code'], setup: props => () => vue.h('span', props.code) })
  app.component('SignatureTimeLink', {
    props: { signatureId: String, signer: String, signedAt: String, completedAt: String, showSigner: Boolean },
    setup: (props, { slots }) => {
      assert.equal(slots.default, undefined)
      assert.equal(props.showSigner, true)
      return () => vue.h('button', { 'data-signature-id': props.signatureId }, signatureEvidence.formatSignatureLinkText(props.signer, props.completedAt, props.signedAt))
    }
  })
  app.directive('loading', {})
  return renderToString(app)
}
test('production drawer renders submission content and distinguishes missing confirmations', async () => {
  const html = await render(false)
  for (const value of ['正式工序', 'WO-327854', '17', '设备甲', '27℃', '未记录']) assert.ok(html.includes(value), value)
  assert.match(html, /data-signature-id="601">真实提交员工（2026-12-29 16:00:00）/)
  assert.match(html, /data-signature-id="602">真实复核员工（2026-12-30 10:00:00）/)
  for (const value of ['真实提交时间', '电子签名编号', '签名人编号']) assert.ok(!html.includes(value), value)
  assert.ok(!html.includes('未分配'))
  assert.ok(!html.includes('已选'))
  assert.ok(!html.includes('生产提交摘要'))
  assert.ok(!html.includes('1800 支'))
  const confirmed = await render(false, { clearanceConfirmations: [{ key: 'workplace', confirmed: true }, { key: 'material', confirmed: false }] })
  assert.ok(confirmed.includes('已选'))
  assert.ok(confirmed.includes('未选'))
})
test('PQC drawer excludes production summary and completion values', async () => {
  const html = await render(true)
  assert.match(html, /data-signature-id="601">真实提交员工（2026-12-29 16:00:00）/)
  assert.equal((html.match(/真实提交员工/g) || []).length, 1)
  assert.match(html, /WO-327854[\s\S]*生产数量[\s\S]*1800 支[\s\S]*损耗数量/)
  for (const value of ['生产提交摘要', '17', '设备甲', '27℃', '未记录']) assert.ok(!html.includes(value), value)
})
