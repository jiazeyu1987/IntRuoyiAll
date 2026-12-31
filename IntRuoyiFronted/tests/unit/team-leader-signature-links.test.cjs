const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const signatureEvidence = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/views/signature-governance/components/signatureRecordEvidence.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(signatureEvidence)
const read = file => fs.readFileSync(path.join(__dirname, '../../src', file), 'utf8')
const leader = parse(read('views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')).descriptor
const handoff = parse(read('views/mes/pro/feedback/CompletedHandoffDetail.vue')).descriptor
const signatures = [
  { signatureId: '701', signerName: '员工甲', signedAt: '2026-12-30T10:00:00', completedAt: '2026-12-29T08:00:00' },
  { signatureId: '702', signerName: '员工乙', signedAt: '2026-12-30T11:00:00', completedAt: '2026-12-30T09:00:00' },
  { signatureId: '703', signerName: '员工丙', signedAt: '2026-12-30T12:00:00' }
]

function column(marker) {
  const content = leader.template.content
  const at = content.indexOf(marker)
  assert.ok(at >= 0, marker)
  return content.slice(content.lastIndexOf('<el-table-column', at), content.indexOf('</el-table-column>', at) + '</el-table-column>'.length)
}

async function render(template, context, row) {
  const compiled = compileTemplate({ source: template, filename: 'signature-view.vue', id: 'signature-view' })
  assert.deepEqual(compiled.errors, [])
  const result = {}
  Function('exports', 'require', ts.transpileModule(compiled.code, {
    compilerOptions: { module: ts.ModuleKind.CommonJS }
  }).outputText)(result, () => vue)
  const seen = []
  const app = vue.createSSRApp({ setup: () => context, render: result.render })
  for (const name of ['ContentWrap', 'el-descriptions', 'el-descriptions-item']) {
    app.component(name, { inheritAttrs: false, setup: (_, { slots }) => () => vue.h('section', slots.default?.()) })
  }
  app.component('el-table-column', {
    inheritAttrs: false,
    setup: (_, { slots }) => () => vue.h('section', slots.default?.({ row }))
  })
  app.component('SignatureTimeLink', {
    props: { signatureId: String, signer: String, signedAt: String, completedAt: String, showSigner: Boolean },
    setup(props, { slots }) {
      seen.push({ ...props })
      assert.equal(slots.default, undefined)
      return () => vue.h('button', { 'data-signature-id': props.signatureId },
        signatureEvidence.formatSignatureLinkText(props.signer, props.completedAt, props.signedAt))
    }
  })
  for (const name of ['el-alert', 'ReadableData']) app.component(name, { setup: () => () => null })
  app.directive('loading', {})
  return { html: await renderToString(app), seen }
}

const columnContext = {
  isSubmissionColumnVisible: () => true,
  getSubmissionColumnWidthString: () => undefined,
  getSubmissionColumnMinWidthString: () => '160',
  isProductionReportHistoryTab: true,
  isPqcFormHistoryTab: true
}

test('leader submission and review cells show each real signature separately with each signer and chosen time or signedAt', async () => {
  for (const [marker, key] of [
    ["v-if=\"isSubmissionColumnVisible('submittedAt')\"", 'submissionSignatures'],
    ["v-if=\"isProductionReportHistoryTab && isSubmissionColumnVisible('approvedAt')\"", 'reviewSignatures'],
    ["v-if=\"isPqcFormHistoryTab && isSubmissionColumnVisible('approvedAt')\"", 'reviewSignatures']
  ]) {
    const template = column(marker)
    const { html, seen } = await render(template, columnContext, {
      [key]: signatures, id: 999, electronicSignatureId: 998,
      actualEmployeeUserName: '代表员工', submittedAt: '2026-12-31T23:59:00'
    })
    assert.deepEqual(seen, signatures.map(({ signerName, ...signature }) => ({ completedAt: undefined, ...signature, signer: signerName, showSigner: true })))
    assert.equal(html.replace(/<[^>]*>/g, '').trim(), '员工甲（2026-12-29 08:00:00）员工乙（2026-12-30 09:00:00）员工丙（2026-12-30 12:00:00）')
    assert.match(html, /<div><button[^>]*data-signature-id="701"[^>]*>员工甲（2026-12-29 08:00:00）<\/button><\/div>[\s\S]*<div><button[^>]*data-signature-id="702"/)
    const empty = await render(template, columnContext, { id: 999, electronicSignatureId: 998 })
    assert.equal(empty.seen.length, 0)
    assert.equal(empty.html.replace(/<[^>]*>/g, '').trim(), '--')
  }
  assert.doesNotMatch(leader.template.content, /prop="employeeUser"|prop="approvedBy"/)
})

test('completed production and PQC handoffs keep business context and show only real submission signature links', async () => {
  for (const mode of ['production', 'pqc']) {
    const { html, seen } = await render(handoff.template.content, {
      mode, loading: false, error: '', formatDateTimeValue: value => value,
      detail: {
        task: { completedAt: '交接完成日期', activeOrderId: '内部周期', roundId: '内部轮次', sourceId: '内部任务' },
        submission: { submissionSignatures: signatures, id: '内部事件', electronicSignatureId: '内部代表签名',
          workOrderCode: 'WO-71', productName: '产品甲', processName: '装配', submittedSummary: '正式提交摘要',
          actualEmployeeUserName: '填写人甲', signatureEmployeeUserName: '签名人甲', submittedAt: '提交日期' }
      }
    })
    assert.equal(seen.length, 3)
    assert.match(html, /WO-71[\s\S]*产品甲[\s\S]*交接完成日期/)
    assert.match(html, /正式提交摘要/)
    assert.equal(html.includes('装配'), mode === 'production')
    for (const text of ['内部周期', '内部轮次', '内部任务', '内部事件', '内部代表签名', '填写人甲', '签名人甲', '提交日期']) {
      assert.ok(!html.includes(text), text)
    }
  }
})

test('PQC side panel removes duplicate submitter and time while keeping order and inspection content', () => {
  const content = leader.template.content
  const aside = content.slice(content.indexOf('<aside class="team-leader-workbench__pqc-summary"'), content.indexOf('</aside>', content.indexOf('<aside class="team-leader-workbench__pqc-summary"')))
  assert.doesNotMatch(aside, /submittedAt|initialSubmittedAt|actualEmployeeUserName|employeeDetailLabel/)
  assert.match(aside, /PqcReviewOrderContext/)
  assert.match(aside, /生产数量/)
  assert.match(aside, /本条记录的检验结论/)
})

test('affected Vue scripts and templates compile', () => {
  for (const [name, descriptor] of [['leader', leader], ['handoff', handoff]]) {
    const script = compileScript(descriptor, { id: name })
    const template = compileTemplate({ source: descriptor.template.content, filename: `${name}.vue`, id: name,
      compilerOptions: { bindingMetadata: script.bindings } })
    assert.deepEqual(template.errors, [])
  }
})

test('signature column settings preserve date and employee filter fields and serialized queries', () => {
  const scriptAst = ts.createSourceFile('leader.ts', leader.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const names = ['productionSubmissionDefaultColumns', 'productionReportHistoryDefaultColumns',
    'pqcSubmissionDefaultColumns', 'pqcFormHistoryDefaultColumns', 'listColumnFilterDefinitions3']
  const statements = scriptAst.statements.filter(ts.isVariableStatement)
    .filter(statement => statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(scriptAst))))
  const filters = read('hooks/web/useListColumnFilter.ts')
  const filtersAst = ts.createSourceFile('filters.ts', filters, ts.ScriptTarget.Latest, true)
  const filterNames = ['FUNCTION_COLUMNS', 'buildListColumnFilters', 'serializeListFilters']
  const helpers = filtersAst.statements.filter(ts.isVariableStatement)
    .filter(statement => statement.declarationList.declarations.some(declaration => filterNames.includes(declaration.name.getText(filtersAst))))
    .map(statement => statement.getText(filtersAst).replace(/^export /, ''))
  const context = Function('computed', 'showProductionReportModule', 'showProductionReportHistoryModule',
    'employeeColumnLabel', 'completionQuantityColumnLabel', ts.transpileModule([
      ...statements.map(statement => statement.getText(scriptAst)), ...helpers,
      `return { ${names.join(', ')}, buildListColumnFilters, serializeListFilters }`
    ].join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText)(
    callback => ({ get value() { return callback() } }), { value: true }, { value: false },
    { value: '员工' }, { value: '完成数量' })
  for (const name of names.slice(0, 4)) {
    const columns = context[name]
    assert.equal(columns.find(column => column.key === 'submittedAt').label, '提交签名')
    const reviewedAt = columns.find(column => column.key === 'approvedAt')
    if (reviewedAt) assert.equal(reviewedAt.label, '审核签名')
    const fields = context.buildListColumnFilters(columns, context.listColumnFilterDefinitions3.value)
    assert.equal(fields.find(field => field.key === 'submittedAt').type, 'dateRange')
    assert.equal(fields.find(field => field.key === 'employeeUser').getValue({ actualEmployeeUserName: '员工甲' }), '员工甲')
    assert.equal(fields.find(field => field.key === 'approvedBy').getValue({ submissionReviewLeaderUserName: '审核甲' }), '审核甲')
    if (reviewedAt) assert.equal(fields.find(field => field.key === 'approvedAt').type, 'dateRange')
    const conditions = [{ key: 'submittedAt', operator: 'between', value: '2026-12-01', valueEnd: '2026-12-31' },
      { key: 'employeeUser', operator: 'contains', value: '员工甲' }]
    assert.deepEqual(JSON.parse(context.serializeListFilters(conditions, fields)), conditions)
  }
})
