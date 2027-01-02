const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { compileScript, parse } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const dir = path.resolve(__dirname, '../../src/views/mes/pro/processpool/components')
function compile(source, imports) {
  const code = ts.transpileModule(source, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText
  const exports = {}
  Function('require', 'exports', code)(key => {
    assert.ok(Object.hasOwn(imports, key), key)
    return imports[key]
  }, exports)
  return exports
}
const viewer = compile(fs.readFileSync(path.join(dir, 'activeOrderSignatureEvidenceViewer.ts'), 'utf8'), { vue })
const filename = path.join(dir, 'ActiveOrderReleaseOpinion.vue')
const source = compileScript(parse(fs.readFileSync(filename, 'utf8'), { filename }).descriptor,
  { id: 'releaseOpinion', inlineTemplate: true }).content
const production = { actorUserId: 12, signatureId: 71, operationType: 'PQC_PRODUCTION_RELEASE_APPROVED' }
const market = { actorUserId: 12, signatureId: 72, operationType: 'BATCH_RECORD_RELEASE_APPROVED' }
function record(fact, evidence = {}, status = 'VALID') {
  return {
    activeOrderId: 3,
    evidence: { id: fact.signatureId, actorId: 12,
      actionCode: fact === production ? 'PQC_RELEASE' : 'MARKET_RELEASE', reason: '原签署意见', ...evidence },
    verification: { signatureId: fact.signatureId, verificationStatus: status }
  }
}
function mount(t, fact, load) {
  const props = vue.reactive({ context: { activeOrderId: 3, scope: 'TEAM', identity: { activeOrderId: 3 } }, fact })
  const component = compile(source, {
    vue, './activeOrderSignatureEvidenceViewer': viewer,
    '@/api/mes/pro/edhr/activeOrderSignature': { getActiveOrderSignatureEvidence: load }
  }).default
  const scope = vue.effectScope()
  t.after(() => scope.stop())
  const render = scope.run(() => component.setup(props, { expose() {} }))
  return { props, async html() {
    await new Promise(resolve => setImmediate(resolve))
    return renderToString(render())
  } }
}

test('the two opinions show only the original matching signed text', async t => {
  for (const [fact, label] of [[production, '生产放行意见'], [market, '上市放行意见']]) {
    const view = mount(t, fact, async (scope, identity, id) => {
      assert.equal(scope, 'TEAM')
      assert.deepEqual(identity, { activeOrderId: 3 })
      assert.equal(id, fact.signatureId)
      return record(fact)
    })
    assert.match(await view.html(), new RegExp(label + '.*原签署意见'))
  }
})
test('an empty valid BPM reason is distinct from a failed verification', async t => {
  const bpm = { actionCode: 'APPROVE', moduleCode: 'BPM', subjectType: 'BPM_APPROVAL_TASK',
    subjectId: 'EDHR_RELEASE:41', reason: ' ' }
  assert.match(await mount(t, market, async () => record(market, bpm)).html(), /未填写/)
  const invalid = { ...record(market), activeOrderId: 4 }
  for (const response of [invalid, record(market, { id: 71 }), record(market, { actorId: 13 }),
    record(market, { actionCode: 'PQC_RELEASE' }), record(market, { ...bpm, subjectId: 'OTHER:41' }),
    record(market, {}, 'INVALID')]) {
    const html = await mount(t, market, async () => response).html()
    assert.match(html, /记录待核/)
    assert.doesNotMatch(html, /未填写|原签署意见/)
  }
})
test('an earlier submission cannot replace the next release opinion', async t => {
  let finish
  const view = mount(t, production, async (_, __, id) =>
    id === 71 ? new Promise(resolve => { finish = resolve }) : record(market, { reason: '本次上市' }))
  view.props.fact = market
  assert.match(await view.html(), /本次上市/)
  finish(record(production))
  assert.match(await view.html(), /本次上市/)
  assert.doesNotMatch(await view.html(), /原签署意见/)
})
