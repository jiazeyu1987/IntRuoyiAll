import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import { ref, computed } from 'vue'
import { parse, compileTemplate } from 'vue/compiler-sfc'
import ts from 'typescript'

const read = path => readFileSync(new URL(`../src/${path}`, import.meta.url), 'utf8')
function component(filename) {
  const { descriptor, errors } = parse(read(`views/mes/pro/processpool/${filename}`))
  assert.deepEqual(errors, [])
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'update' }).errors, [])
  return descriptor
}
const page = component('TeamLeaderWorkbenchPage.vue')
const dialog = component('components/ActiveOrderUpdateDialog.vue')
const ast = ts.createSourceFile('dialog.ts', dialog.scriptSetup.content, ts.ScriptTarget.Latest, true)
const setup = ast.statements.filter(s => !ts.isImportDeclaration(s)).map(s => s.getText(ast)).join('\n')
const code = ts.transpileModule(`${read('utils/exactJavaLong.ts').replace('export const', 'const')}
${setup}
Object.assign(globalThis, { route, qa, preview, reason, confirmed, failure, selections, canSave, refresh, changeScope, submit })`,
{ compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const order = { id: '9007199254740999', version: 3 }
function harness() {
  const sent = [], events = [], requests = []
  const ctx = {
    ref, computed,
    defineProps: () => ({ order, errorMessage: e => e.message }),
    defineEmits: () => event => events.push(event),
    onMounted: fn => { ctx.mount = fn },
    previewActiveOrderUpdate: async data => { requests.push(data); return { previewHash: 'reviewed' } },
    updateActiveOrder: async data => { sent.push(JSON.parse(JSON.stringify(data))); return true }
  }
  runInNewContext(code, ctx)
  return { ctx, sent, events, requests }
}

test('更新 requires preview, reason and explicit confirmation and sends the exact selected order once', async () => {
  assert.match(page.template.content, /data-team-leader-active-order-update\s+@click="updateTarget = row"\s*>\s*更新/)
  const { ctx, sent, events } = harness()
  await ctx.submit()
  await ctx.mount()
  ctx.reason.value = '  '
  ctx.confirmed.value = true
  await ctx.submit()
  ctx.reason.value = '  修订检验要求  '
  ctx.confirmed.value = false
  await ctx.submit()
  assert.equal(sent.length, 0)
  ctx.confirmed.value = true
  await Promise.all([ctx.submit(), ctx.submit()])
  assert.deepEqual(sent, [{ activeOrderId: order.id, expectedVersion: 3, route: true, qa: true,
    materialSelections: {}, previewHash: 'reviewed', confirmed: true, reason: '修订检验要求' }])
  assert.deepEqual(events, ['updated'])
})

test('changing scope discards old material choices, confirmation and late previews', async () => {
  const { ctx, requests } = harness()
  let resolve
  const load = ctx.previewActiveOrderUpdate
  ctx.previewActiveOrderUpdate = () => new Promise(done => { resolve = done })
  const first = ctx.mount()
  ctx.confirmed.value = true
  ctx.selections.value = { part: '20' }
  ctx.route.value = false
  ctx.previewActiveOrderUpdate = load
  ctx.changeScope()
  assert.equal(ctx.confirmed.value, false)
  assert.equal(ctx.canSave.value, false)
  assert.equal(requests[0].route, false)
  assert.equal(requests[0].qa, true)
  assert.deepEqual(Object.keys(requests[0].materialSelections), [])
  resolve({ previewHash: 'obsolete' })
  await first
  assert.equal(ctx.preview.value.previewHash, 'reviewed')
})

test('latest version, expired preview or missing receipt does not report success', async () => {
  const { ctx, events } = harness()
  ctx.reason.value = '工艺修订'
  const load = ctx.previewActiveOrderUpdate
  ctx.previewActiveOrderUpdate = async () => ({ previewHash: null })
  await ctx.mount()
  ctx.confirmed.value = true
  assert.equal(ctx.canSave.value, false)
  ctx.previewActiveOrderUpdate = load
  for (const action of [async () => { throw new Error('已过期') }, async () => false]) {
    await ctx.refresh()
    ctx.confirmed.value = true
    ctx.updateActiveOrder = action
    await ctx.submit()
    assert.equal(ctx.preview.value, undefined)
    assert.equal(ctx.confirmed.value, false)
    assert.ok(ctx.failure.value)
    assert.equal(ctx.canSave.value, false)
  }
  assert.deepEqual(events, [])
})
