const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const filename = path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))

test('所有订单详情从页签开始，返回按钮位于详情下方', () => {
  const children = node => node.children.filter(child => child.type !== 3 && !(child.type === 2 && !child.content.trim()))
  const tags = node => children(node).map(child => child.tag)
  const panel = 'ActiveOrderSubmissionDetailPanel'
  const layout = file => {
    const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro', file), 'utf8')
    const root = children(parse(source).descriptor.template.ast)[0]
    return children(root).find(child => child.tag === 'ActiveOrderDetailLayout')
  }
  const batch = layout('edhr-batch/BatchExecutionActiveOrderDetailPage.vue')
  assert.deepEqual(tags(batch), [panel, 'BatchReverseTracePanel', 'el-button'])
  const shared = fs.readFileSync(path.join(path.dirname(filename), 'ActiveOrderDetailLayout.vue'), 'utf8')
  const container = children(parse(shared).descriptor.template.ast)[0]
  assert.deepEqual(tags(container), ['slot'])
  assert.equal(children(container)[0].props.length, 0)
  for (const file of [
    'processpool/ActiveOrderSubmissionDetailPage.vue',
    'edhr-batch/BatchVoidedPage.vue',
    'edhr-nonconformance/NonconformanceReviewPage.vue'
  ]) {
    assert.deepEqual(tags(layout(file)), [panel, 'el-button'], file)
  }
  const pqc = layout('production-release/PqcProductionReleasePage.vue')
  assert.deepEqual(tags(pqc), ['el-tabs', panel, 'el-button'])
  assert.match(children(pqc)[0].loc.source, /^<el-tabs v-if="rejectedDecision"/)
  assert.match(children(pqc)[1].loc.source, /^<ActiveOrderSubmissionDetailPanel\s+v-else/)
  const root = children(descriptor.template.ast)[0]
  assert.deepEqual(tags(root), ['el-alert', 'template'])
  const [error, loaded] = children(root)
  assert.match(error.loc.source, /v-if="error"/)
  assert.match(error.loc.source, /重新加载/)
  assert.match(loaded.loc.source, /^<template v-else-if="detail">/)
  assert.equal(tags(loaded)[0], 'el-tabs')
  assert.match(children(loaded)[0].loc.source, /data-team-leader-active-order-detail-main-tabs/)
})

test('detail tabs follow the requested business order and optional tabs depend on records', () => {
  const template = descriptor.template.content.replace(/\r\n/g, '\n')
  const start = template.indexOf('        <el-tab-pane')
  const end = template.indexOf('\n      </el-tabs>', start)
  const blocks = template.slice(start, end).split(/(?=^        <el-tab-pane\b)/m).filter(Boolean)
  const openings = blocks.map(block => block.slice(0, block.indexOf('>\n') + 1))
  assert.deepEqual(openings.map(opening => /\s:?label="([^"]+)"/.exec(opening)?.[1]), [
    '总表', '`异常（${exceptionCount}）`', '损耗汇总', '生产表单', '过程检表单', '领料单', '补料单', '生产用料清单', '生产订单',
    'category.label', '偏差', '评审摘要', '作废来源', '返工', 'PQC检验损耗记录', '更正', '补正历史', '操作记录'
  ])
  assert.match(openings[1], /v-if="exceptionCount"/)
  assert.match(blocks[1], /v-for="message in conditionalTabErrors"/)
  assert.doesNotMatch(blocks[1], /重新加载/)
  assert.match(blocks[2], /<ActiveOrderFormalLossSummary/)
  assert.match(openings[2], /showSummaryTab && \(detail.formalLossSummary \|\| pqcReleaseApplicationId != null \|\| recordScope === 'FORMAL_BATCH_SOURCE_DETAIL'\)/)
  assert.match(blocks[1], /<ReleaseOrderExceptions :order-exceptions="orderExceptions"/)
  for (const [label, condition] of [
    ['补料单', "displayMode === 'full' && replenishmentMaterials.length > 0"],
    ['偏差', 'showSummaryTab && hasDeviations'], ['返工', "detail.reworkSource || detail.activeOrderStatus?.status === 'NONCONFORMANCE_REWORK'"],
    ['评审摘要', "$slots['review-summary']"], ['作废来源', "$slots['void-source']"],
    ['PQC检验损耗记录', 'showSummaryTab && pqcLossReportRows.length > 0'],
    ['更正', 'hasReleasedCorrections'], ['补正历史', 'hasCorrections']
  ]) {
    assert.ok(openings.find(opening => opening.includes(`label="${label}"`)).includes(`v-if="${condition}"`), label)
  }
  assert.deepEqual(compileTemplate({ source: template, filename, id: 'tabs' }).errors, [])
})

function harness(deviations, corrections, released = {}) {
  const ast = ts.createSourceFile(filename, descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.filter(ts.isVariableStatement)
    .flatMap(statement => [...statement.declarationList.declarations])
    .find(declaration => declaration.name.getText(ast) === 'loadConditionalTabs')
  const expression = ts.transpileModule(`const load = ${declaration.initializer.getText(ast)}`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const state = { props: { detail: { activeOrderId: '100' } }, hasDeviations: { value: false },
    hasCorrections: { value: false }, hasReleasedCorrections: { value: false },
    activeTab: { value: 'summary' }, ...released, conditionalTabErrors: { value: [] }, showSummaryTab: { value: true } }
  const load = Function(...Object.keys(state), 'getDeviationPage', 'getActiveOrderCorrections',
    `let conditionalTabGeneration = 0; ${expression}; return load`)(...Object.values(state), deviations, corrections)
  return { ...state, load }
}

test('empty results hide tabs and actual records show tabs', async () => {
  for (const present of [false, true]) {
    const state = harness(async () => ({ total: present ? 1 : 0, list: present ? [{}] : [] }),
      async () => ({ activeOrderId: '100', corrections: present ? [{}] : [] }))
    await state.load()
    assert.equal(state.hasDeviations.value, present)
    assert.equal(state.hasCorrections.value, present)
    assert.deepEqual(state.conditionalTabErrors.value, [])
  }
})

test('published field revisions and attachment versions independently enable the correction tab', async () => {
  for (const [fields, versions, expected] of [[[], [], false], [[{ revision: 1 }], [], true], [[], [{}], true]]) {
    const state = harness(async () => ({ total: 0, list: [] }), async () => ({ activeOrderId: '100', corrections: [] }), {
      getReleasedCorrections: async id => { assert.equal(id, '20'); return fields },
      getReleasedAttachmentVersions: async id => { assert.equal(id, '20'); return versions }
    })
    state.props.releasedBatchId = '20'
    await state.load()
    assert.deepEqual(state.conditionalTabErrors.value, [])
    assert.equal(state.hasReleasedCorrections.value, expected)
    assert.equal(state.hasCorrections.value, false)
  }
})

test('one failed lookup reports its error while the other tab remains available', async () => {
  const state = harness(async () => { throw new Error('无偏差查询权限') },
    async () => ({ activeOrderId: '100', corrections: [{}] }))
  await state.load()
  assert.equal(state.hasDeviations.value, false)
  assert.equal(state.hasCorrections.value, true)
  assert.deepEqual(state.conditionalTabErrors.value, ['偏差查询失败：无偏差查询权限'])
})

test('three lookup failures stay separate and clear when switching orders', async () => {
  const state = harness(async ({ activeOrderId }) => {
    if (activeOrderId === '100') throw new Error('偏差不可用')
    return { total: 0, list: [] }
  }, async (_, activeOrderId) => {
    if (activeOrderId === '100') throw new Error('补正不可用')
    return { activeOrderId, corrections: [] }
  }, {
    getReleasedCorrections: async () => { throw new Error('更正不可用') },
    getReleasedAttachmentVersions: async () => []
  })
  state.props.releasedBatchId = '20'
  await state.load()
  assert.deepEqual([...state.conditionalTabErrors.value].sort(), [
    '偏差查询失败：偏差不可用', '补正历史查询失败：补正不可用', '更正记录查询失败：更正不可用'
  ].sort())
  state.props.detail = { activeOrderId: '200' }
  state.props.releasedBatchId = undefined
  await state.load()
  assert.deepEqual(state.conditionalTabErrors.value, [])
})

test('switching orders discards stale lookup responses', async () => {
  let resolveOld
  const state = harness(({ activeOrderId }) => activeOrderId === '100'
    ? new Promise(resolve => { resolveOld = resolve }) : Promise.resolve({ total: 0, list: [] }),
  async (_, id) => ({ activeOrderId: id, corrections: [] }))
  const old = state.load()
  state.props.detail = { activeOrderId: '200' }
  await state.load()
  resolveOld({ total: 1, list: [{}] })
  await old
  assert.equal(state.hasDeviations.value, false)
  assert.equal(state.hasCorrections.value, false)
})
