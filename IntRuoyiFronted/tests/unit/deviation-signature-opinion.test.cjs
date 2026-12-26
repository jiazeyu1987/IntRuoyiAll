const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const file = path.resolve(__dirname, '../../src/views/mes/pro/edhr-deviation/DeviationDetail.vue')
const source = fs.readFileSync(file, 'utf8')
const descriptor = parse(source, { filename: file }).descriptor
const rowsKey = Symbol('tableRows')
const Table = vue.defineComponent({
  props: ['data'],
  setup(props, { slots }) {
    vue.provide(rowsKey, () => props.data)
    return () => vue.h('table', slots.default?.())
  }
})
const Column = vue.defineComponent({
  props: ['label', 'prop'],
  setup(props, { slots }) {
    const rows = vue.inject(rowsKey)
    return () => vue.h('tbody', { 'data-column': props.label }, rows().map(row =>
      vue.h('tr', [vue.h('td', slots.default ? slots.default({ row }) : row[props.prop])])
    ))
  }
})

function findTable(node, field) {
  if (node.tag === 'el-table' && node.props.some(prop => prop.type === 7 &&
      prop.name === 'bind' && prop.arg?.content === 'data' && prop.exp?.content === `handling.${field}`)) return node
  for (const child of node.children || []) {
    const found = findTable(child, field)
    if (found) return found
  }
}

async function render(field, rows) {
  const table = findTable(descriptor.template.ast, field)
  assert.ok(table, `missing actual ${field} table`)
  const app = vue.createSSRApp({
    setup: () => ({ handling: { [field]: rows }, nodeLabels: { QA: 'QA关闭确认' },
      resolveUserName: () => '签署人', signatureRecordSignedAt: value => value }),
    render: vue.compile(table.loc.source)
  })
  app.component('el-table', Table)
  app.component('el-table-column', Column)
  return renderToString(app)
}

test('current signature table renders the stored opinion as complete escaped text', async () => {
  const opinion = '核对完成✅\n条件 <保留> & 后续说明' + '长意见'.repeat(500)
  const html = await render('signatureEvidence', [{ id: 1, node: 'QA', reason: opinion, signedAt: '2026-12-25 12:00:00' }])
  assert.match(html, /data-column="签名意见"/)
  assert.ok(html.includes(opinion.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')))
  assert.match(source, /\.signature-opinion\s*\{[^}]*white-space:\s*pre-wrap;[^}]*overflow-wrap:\s*anywhere;/)
})

test('signature history keeps the old and current opinions attached to their own records', async () => {
  const html = await render('signatureHistory', [
    { id: 1, node: 'QA', reason: '旧版待补证据', validityStatus: 'SUPERSEDED_INVALID' },
    { id: 2, node: 'QA', reason: '新版证据已补齐', validityStatus: 'CURRENT_VALID' }
  ])
  assert.match(html, /旧版待补证据[\s\S]*新版证据已补齐/)
  assert.match(html, /已被替代，失效/)
  assert.match(html, /当前有效/)
})

test('both signature tables preserve an empty stored opinion without inventing one', async () => {
  for (const field of ['signatureEvidence', 'signatureHistory']) {
    const html = await render(field, [{ id: 1, node: 'QA', reason: '' }])
    assert.match(html, /class="signature-opinion"><\/span>/)
  }
})
