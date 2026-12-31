const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const root = path.resolve(__dirname, '../..')
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const filename = 'src/views/signature-governance/components/SignatureTimeLink.vue'
const { descriptor, errors } = parse(read(filename), { filename })
assert.deepEqual(errors, [])
const script = compileScript(descriptor, { id: 'signature-time', inlineTemplate: true })
const evidenceSource = read('src/views/signature-governance/components/signatureRecordEvidence.ts')

function load(source, imports) {
  const exports = {}
  const js = ts.transpileModule(source, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText
  Function('exports', 'require', js)(exports, id => {
    if (Object.hasOwn(imports, id)) return imports[id]
    throw new Error(`Unexpected dependency ${id}`)
  })
  return exports
}

async function render(props, { open = false, slot } = {}) {
  const component = load(script.content, {
    vue: open ? { ...vue, ref: () => vue.ref(true) } : vue,
    '@/views/signature-governance/components/signatureRecordEvidence': load(
      evidenceSource, {})
  }).default
  const app = vue.createSSRApp({ render: () => vue.h(component, props,
    slot == null ? undefined : { default: () => slot }) })
  for (const name of ['el-dialog', 'el-descriptions', 'el-descriptions-item', 'el-button']) {
    app.component(name, { inheritAttrs: false, setup: (_, { slots, attrs }) =>
      () => vue.h('section', [attrs.label, slots.default?.()]) })
  }
  app.config.warnHandler = message => { throw new Error(message) }
  return (await renderToString(app)).replace(/<!--.*?-->/g, '')
}

const formal = {
  showSigner: true, signer: '签署员工甲', signatureId: '711',
  signedAt: '2026-12-31T10:30:15', completedAt: '2026-12-30T08:20:01'
}

test('signature link shows original signer and selected completion time', async () => {
  const html = await render(formal)
  assert.match(html, /<button[^>]*>签署员工甲（2026-12-30 08:20:01）<\/button>/)
  assert.doesNotMatch(html, /2026-12-31 10:30:15|>电子签名</)
})

test('legacy time columns retain their display when an original signer is passed', async () => {
  const { showSigner, ...props } = formal
  assert.match(await render(props), /<button[^>]*>2026-12-30 08:20:01<\/button>/)
  const { signer, ...timeOnly } = props
  assert.match(await render(timeOnly), /<button[^>]*>2026-12-30 08:20:01<\/button>/)
  assert.match(await render(props, { slot: '原业务显示' }), />原业务显示<\/button>/)
})

test('common signature formatter supports local strings, timestamps and date arrays', () => {
  const { formatSignatureLinkText: text } = load(evidenceSource, {})
  for (const time of ['2026-12-30T08:20:01', '2026-12-30T00:20:01Z', Date.UTC(2026, 11, 30, 0, 20, 1),
    [2026, 12, 30, 8, 20, 1], '2026-12-30T08:20:01.123456789',
    [2026, 12, 30, 8, 20, 1, 123456789]]) {
    assert.equal(text('员工甲', time, formal.signedAt), '员工甲（2026-12-30 08:20:01）')
  }
  assert.equal(text('员工甲', undefined, undefined), '员工甲（未记录）')
  assert.equal(text(null, null, formal.signedAt), '签名人未记录（2026-12-31 10:30:15）')
})

test('only an unselected completion time uses the original signature time', async () => {
  for (const completedAt of [undefined, null, '']) {
    assert.match(await render({ ...formal, completedAt }), /签署员工甲（2026-12-31 10:30:15）/)
  }
  assert.match(await render({ ...formal, completedAt: 'invalid' }), /invalid（时间格式无效）/)
})

test('missing original signer is reported without inventing a name', async () => {
  for (const signer of [undefined, '', '   ']) {
    assert.match(await render({ ...formal, signer }), /签名人未记录（2026-12-30 08:20:01）/)
  }
})

test('existing default and custom slot displays retain their behavior', async () => {
  assert.match(await render({ ...formal, showSigner: false }), /<button[^>]*>2026-12-30 08:20:01<\/button>/)
  assert.match(await render({ ...formal, showSigner: false, completedAt: undefined }), /实际完成时间未记录/)
  assert.match(await render({ ...formal, showSigner: false }, { slot: '原业务显示' }), />原业务显示<\/button>/)
  assert.doesNotMatch(await render({ ...formal, signedAt: null }), /<button/)
})

test('signature dialog preserves signer, selected completion time and original signature time separately', async () => {
  const html = await render(formal, { open: true })
  assert.match(html, /签名人[\s\S]*签署员工甲/)
  assert.match(html, /实际完成时间[\s\S]*2026-12-30 08:20:01/)
  assert.match(html, /签署时间[\s\S]*2026-12-31 10:30:15/)
  assert.match(html, /签名编号[\s\S]*711/)
})

test('four affected signature locations pass original evidence and use signer display', () => {
  for (const [file, expression] of [
    ['src/views/mes/pro/feedback/FeedbackTraceDetail.vue', 'row'],
    ['src/views/mes/pro/processpool/components/ActiveOrderReworkSourcePanel.vue', 'source.qaSignature'],
    ['src/views/mes/pro/edhr-batch/components/MarketReleaseReceipt.vue', 'receipt'],
    ['src/views/mes/pro/edhr-batch/BatchExecutionListPage.vue', 'confirmedMarketReceipt']
  ]) {
    const { descriptor, errors } = parse(read(file), { filename: file })
    assert.deepEqual(errors, [])
    const tag = [...descriptor.template.content.matchAll(/<SignatureTimeLink\b[^>]*>/g)]
      .map(match => match[0]).find(tag => tag.includes(`:signature-id="${expression}.signatureId"`))
    assert.ok(tag, file)
    assert.ok(tag.includes('show-signer'), file)
    for (const [prop, key] of [['signer', 'signerName'], ['signed-at', 'signedAt'], ['completed-at', 'completedAt']]) {
      assert.ok(tag.includes(`:${prop}="${expression}.${key}"`), `${file} ${prop}`)
    }
    assert.ok(tag.endsWith('/>'), file)
    const compiled = compileScript(descriptor, { id: file })
    assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: file, id: file,
      compilerOptions: { bindingMetadata: compiled.bindings } }).errors, [])
  }
})
