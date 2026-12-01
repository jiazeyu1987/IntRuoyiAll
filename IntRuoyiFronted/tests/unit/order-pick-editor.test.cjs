const assert = require('node:assert/strict')
const test = require('node:test')
const fs = require('node:fs')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const { ref, computed } = require('vue')
const path = require('node:path')
const file = path.resolve(
  __dirname,
  '../../src/views/mes/pro/processpool/components/OrderPickEditor.vue'
)
const { descriptor } = parse(fs.readFileSync(file, 'utf8'))
const { errors } = compileTemplate({
  source: descriptor.template.content,
  filename: file,
  id: 'pick-editor'
})
assert.deepEqual(errors, [])
const src = ts.createSourceFile(
  'editor.ts',
  descriptor.scriptSetup.content,
  ts.ScriptTarget.Latest,
  true
)
const js = ts.transpile(
  src.statements
    .filter((n) => !ts.isImportDeclaration(n))
    .map((n) => n.getText(src))
    .join('\n'),
  { target: ts.ScriptTarget.ES2022 }
)
for (const scenario of ['existing', 'empty', 'error'])
  test('explicit manual selection: ' + scenario, async () => {
    const calls = []
    let init,
      saved = false
    const state = { revision: 3, selection: null, editable: true }
    const request = {
      get: async ({ url }) => {
        if (!url.endsWith('/erp')) return state
        if (scenario === 'error') throw new Error('读取失败')
        return scenario === 'existing'
          ? [{ billNo: 'E1', code: 'M1', unit: '件', lot: 'A', quantity: '10' }]
          : []
      },
      put: async (v) => {
        calls.push(v)
      }
    }
    const editor = Function(
      'ref',
      'computed',
      'onMounted',
      'request',
      'defineProps',
      'defineEmits',
      js + ';return {start,copyErp,save,add,draft,reason,erpError,formError}'
    )(
      ref,
      computed,
      (f) => {
        init = f
      },
      request,
      () => ({
        activeOrderId: '10000000000001234',
        materials: [{ id: 12, childMaterialCode: 'M1', childUnitName: '件' }]
      }),
      () => () => {
        saved = true
      }
    )
    await init()
    assert.equal(Boolean(editor.erpError.value), scenario === 'error')
    assert.equal(calls.length, 0)
    editor.start()
    if (scenario === 'existing') {
      editor.copyErp()
      assert.equal(editor.draft.value[0].quantity, '10')
    }
    await editor.save('MANUAL')
    assert.ok(editor.formError.value)
    assert.equal(calls.length, 0)
    editor.reason.value = '实物分批'
    editor.draft.value = [
      { materialListId: '12', lot: 'A', quantity: '6' },
      { materialListId: '12', lot: 'B', quantity: '4' }
    ]
    await editor.save('MANUAL')
    assert.equal(saved, true)
    assert.equal(calls[0].params.activeOrderId, '10000000000001234')
    assert.deepEqual(calls[0].data.rows, editor.draft.value)
    assert.equal(calls[0].data.revision, 3)
    assert.equal(calls[0].data.mode, 'MANUAL')
  })
