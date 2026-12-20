const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const Vue = require('vue')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const source = fs.readFileSync(filename, 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
const ast = ts.createSourceFile('workbench.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['normalizeProductionParameterStatus', 'isActiveOrderFrozen', 'canApplyActiveOrderRelease']
const declarations = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
assert.equal(declarations.length, names.length)
const compiled = ts.transpileModule(declarations.map(statement => statement.getText(ast)).join('\n') +
  `\nObject.assign(exports, { ${names.join(', ')} });`,
{ compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const handlers = {}
Function('exports', 'handoffReadOnly', compiled)(handlers, { value: false })

test('correction rows retain reference warnings and historical single-limit statuses', () => {
  for (const status of ['BELOW_LOWER', 'ABOVE_UPPER', 'OUT_OF_RANGE', 'NORMAL']) {
    assert.equal(handlers.normalizeProductionParameterStatus(status), status)
  }
  assert.equal(handlers.normalizeProductionParameterStatus(undefined), 'NORMAL')
})

test('parameter warning is advisory and leaves formal abnormal and release prerequisites intact', () => {
  const complete = { batchCode: 'LOT-1', productionProgressPercent: 100, inspectionProgressPercent: 100, formalProductionReviewComplete: true, hasParameterAbnormal: true }
  assert.equal(handlers.canApplyActiveOrderRelease(complete), true)
  assert.equal(handlers.canApplyActiveOrderRelease({ ...complete, abnormal: true }), false)
  assert.equal(handlers.canApplyActiveOrderRelease({ ...complete, readBlocked: true }), false)
  assert.equal(handlers.canApplyActiveOrderRelease({ ...complete, productionProgressPercent: 50 }), true)
})

test('workbench template compiles after removing the list parameter warning', () => {
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'parameter-warning' }).errors, [])
})

test('parameter warnings never change the order identity, frozen marker or formal abnormal marker', async () => {
  const marker = descriptor.template.content.indexOf('class="team-leader-workbench__active-order-code-cell"')
  const start = descriptor.template.content.lastIndexOf('<div', marker)
  const end = descriptor.template.content.indexOf('</div>', marker) + '</div>'.length
  const render = Vue.compile(descriptor.template.content.slice(start, end))
  for (const flags of [{}, { hasQuantityConflict: true }, { temporaryFrozen: true }, { abnormal: true }]) {
    const renderOrder = hasParameterAbnormal => renderToString(Vue.createSSRApp({
      data: () => ({ row: { workOrderCode: 'WO-627', ...flags, hasParameterAbnormal } }),
      components: { ElLink: require('element-plus').ElLink },
      methods: { checkPermi: () => false, isActiveOrderFrozen: handlers.isActiveOrderFrozen },
      render
    }))
    const html = await renderOrder(true)
    assert.equal(html, await renderOrder(false))
    assert.ok(html.includes('WO-627'))
    assert.equal(html.includes('abnormal-work-order-id'), Boolean(flags.temporaryFrozen || flags.abnormal))
    assert.equal(html.includes('数量超限（仅提示）'), false)
    assert.equal(html.includes('参数异常（仅提示）'), false)
  }
})
