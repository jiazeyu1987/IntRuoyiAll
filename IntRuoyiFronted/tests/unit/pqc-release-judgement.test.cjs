const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { test } = require('node:test')

const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/pqcReleaseJudgement.ts'), 'utf8')
const context = { exports: {} }
vm.runInNewContext(ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText, context)
const { summarizeReleaseJudgements, releaseMeasurementText, releaseRawEvidenceText, mergeReleaseItemJudgements, isReleaseInspectionIncomplete } = context.exports

test('all samples must have a passing judgement and any failure wins over unfinished samples', () => {
  assert.equal(summarizeReleaseJudgements([{ judgement: '通过' }, { judgement: '合格' }]), '合格')
  assert.equal(summarizeReleaseJudgements([{ judgement: '通过' }, { judgement: 'NG' }, {}]), '不合格')
  assert.equal(summarizeReleaseJudgements([{ judgement: '通过' }, {}]), '待判定')
  assert.equal(summarizeReleaseJudgements([]), '待判定')
  assert.equal(summarizeReleaseJudgements([{ judgement: '通过' }], true), '待判定')
  assert.equal(summarizeReleaseJudgements([{ judgement: '不通过' }], true), '不合格')
})

test('a measurement or unrecognised judgement cannot invent a passing result', () => {
  assert.equal(summarizeReleaseJudgements([{ measuredValue: 'OK', itemResult: '通过' }]), '待判定')
  assert.equal(summarizeReleaseJudgements([{ judgement: '尚未通过' }]), '待判定')
})

test('unfinished task stays pending and QA concession closes work without changing a failed quality judgement', () => {
  assert.equal(isReleaseInspectionIncomplete({ taskStatus: 'PENDING' }), true)
  assert.equal(isReleaseInspectionIncomplete({ taskStatus: 'SUBMITTED' }), true)
  assert.equal(isReleaseInspectionIncomplete({}), true)
  assert.equal(isReleaseInspectionIncomplete({ taskStatus: 'CONFIRMED' }), false)
  const concession = { taskStatus: 'SUBMITTED', qaConcessionClosed: true }
  assert.equal(isReleaseInspectionIncomplete(concession), false)
  assert.equal(summarizeReleaseJudgements([{ judgement: '不合格' }], isReleaseInspectionIncomplete(concession)), '不合格')
})

test('measurements stay visible and categorical sample results remain in original evidence', () => {
  const samples = [{ sampleNo: 1, measuredValue: '1.20', judgement: '通过' }, { sampleNo: 2, measuredValue: 'OK', itemResult: '合格', judgement: '通过' }, { sampleNo: 3, measuredValue: '表面划伤', judgement: '不通过' }]
  assert.equal(releaseMeasurementText(samples), '1.20，表面划伤')
  assert.equal(releaseMeasurementText([{ measuredValue: '通过' }, { measuredValue: '合格' }]), '—')
  assert.equal(releaseRawEvidenceText(samples), '样本 1 1.20 / 通过；样本 2 OK / 合格 / 通过；样本 3 表面划伤 / 不通过')
})

test('one judgement covers repeated inspections of the same project while processes and distinct project identities stay separate', () => {
  const row = (process, identity, judgement) => ({ sequenceText: process, itemIdentityKey: identity, judgementText: judgement })
  const result = mergeReleaseItemJudgements([
    row('1', 'item-code:A', '合格'), row('1', 'item-code:A', '不合格'), row('1', 'item-code:A', '待判定'),
    row('1', 'item-code:B', '合格'), row('2', 'item-code:A', '合格')
  ])
  assert.deepEqual(JSON.parse(JSON.stringify(result.map(item => [item.judgementText, item.isJudgementFirstRow, item.judgementRowSpan]))), [
    ['不合格', true, 3], ['不合格', false, 3], ['不合格', false, 3], ['合格', true, 1], ['合格', true, 1]
  ])
})

test('pending repeated inspection keeps the project pending', () => {
  const rows = [{ sequenceText: '1', itemIdentityKey: 'A', judgementText: '合格' }, { sequenceText: '1', itemIdentityKey: 'A', judgementText: '待判定' }]
  assert.equal(mergeReleaseItemJudgements(rows)[0].judgementText, '待判定')
})

test('the rendered release sheet shows one result per item and one final result, preserving individual readings', async () => {
  const { compile, createSSRApp } = require('vue')
  const { renderToString } = require('vue/server-renderer')
  const panel = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
  const script = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
  const declarations = ast.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(
    d => ['pqcInspectionRecordRows', 'pqcInspectionRecordSummary'].includes(d.name.getText(ast))))
  const start = panel.indexOf('<span>{{ pqcReleaseApplicationId != null ? \'最终检验结论\'')
  const table = panel.indexOf('data-pqc-inspection-record-form-table', start)
  assert.ok(start > 0 && table > start)
  const template = '<div>' + panel.slice(start, panel.indexOf('</strong>', start) + 9)
    + panel.slice(panel.lastIndexOf('<table', table), panel.indexOf('</table>', table) + 8) + '</div>'
  const render = compile(template)
  for (const [status, expected] of [['SUCCESS', '合格'], ['FAILURE', '不合格']]) {
    const samples = ['SUCCESS', status].map((judgement, i) => ({ judgement, measuredValue: String(1.5 + i) }))
    const submissions = samples.map(sample => ({ taskStatus: 'CONFIRMED', processInspectionItems: [sample] }))
    const ctx = {
      ...context.exports, exports: {}, props: { pqcReleaseApplicationId: '123' },
      pqcProcessGroups: { value: [{ submissions }] }, computed: f => ({ value: f() }), formatTraceQuantity: () => '1',
      buildPqcInspectionRecordRows: () => samples.map((sample, index) => ({
        key: String(index), sequenceText: '1', itemIdentityKey: 'A', resultText: sample.measuredValue,
        rawEvidenceText: releaseRawEvidenceText([sample]), judgementText: summarizeReleaseJudgements([sample]),
        submitterSignatures: [], reviewerSignatures: []
      }))
    }
    const code = declarations.map(s => s.getText(ast)).join('\n') +
      '\nexports.rows = pqcInspectionRecordRows.value; exports.summary = pqcInspectionRecordSummary.value;'
    vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, ctx)
    assert.equal(ctx.exports.summary.itemCount, 1)
    const app = createSSRApp({ render, setup: () => ({
      pqcReleaseApplicationId: '123', pqcInspectionRecordRows: ctx.exports.rows, pqcInspectionRecordSummary: ctx.exports.summary
    }) })
    const html = await renderToString(app)
    assert.equal((html.match(/data-pqc-judgement=/g) || []).length, 2)
    assert.ok(html.includes('<span>最终检验结论</span>'))
    assert.ok(html.includes('<strong data-pqc-judgement="' + expected + '">' + expected + '</strong>'))
    assert.match(html, /<td rowspan="2" class="[^"]*judgement-cell"/)
    const visible = html.replace(/<details>[\s\S]*?<\/details>/g, '').replace(/<[^>]*>/g, '')
    assert.equal(visible.split(expected).length - 1, 2)
    assert.match(visible, /1\.5[\s\S]*2\.5/)
  }
})

test('the panel enables concise judgements only for production release details', () => {
  const panel = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
  const script = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
  const names = ['normalizeActiveOrderPqcText', 'normalizePqcInspectionJudgement', 'normalizePqcPassFailText', 'formatPqcInspectionMeasuredValues', 'summarizePqcInspectionJudgements']
  const declarations = ast.statements.filter(statement => ts.isVariableStatement(statement)
    && statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(declarations.length, names.length)
  const panelContext = { exports: {}, props: {}, summarizeReleaseJudgements, releaseMeasurementText, displayDecimal: value => value }
  vm.runInNewContext(ts.transpileModule(declarations.map(statement => statement.getText(ast)).join('\n')
    + '\nexports.summarize = summarizePqcInspectionJudgements; exports.measure = formatPqcInspectionMeasuredValues;', {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, panelContext)
  const items = [{ measuredValue: 'OK', judgement: '通过' }, { measuredValue: 'OK', judgement: '通过' }]
  assert.equal(panelContext.exports.summarize(items), '通过')
  assert.equal(panelContext.exports.measure(items), '通过，通过')
  panelContext.props.pqcReleaseApplicationId = 123
  assert.equal(panelContext.exports.summarize(items), '合格')
  assert.equal(panelContext.exports.measure(items), '—')
})
