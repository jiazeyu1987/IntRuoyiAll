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
        if (url.endsWith('/materials'))
          return [
            {
              materialId: '12',
              code: 'M1',
              name: '原料',
              unit: '件',
              processes: [{ name: '装配' }]
            },
            {
              materialId: '13',
              code: 'M2',
              name: '半成品',
              unit: '件',
              processes: [{ name: '包装' }]
            }
          ]
        if (!url.endsWith('/erp')) return { ...state }
        if (scenario === 'error') throw new Error('读取失败')
        return scenario === 'existing'
          ? [{ billNo: 'E1', code: 'M1', unit: '件', lot: 'A', quantity: '10' }]
          : []
      },
      put: async (v) => {
        calls.push(v)
        state.revision++
        state.selection = {
          mode: 'MANUAL',
          rows: v.data.rows.map((r) => ({
            ...r,
            code: r.materialId === '12' ? 'M1' : 'M2',
            unit: '件'
          }))
        }
        return { ...state }
      }
    }
    const editor = Function(
      'ref',
      'computed',
      'onMounted',
      'request',
      'defineProps',
      'defineEmits',
      js +
        ';return {start,copyErp,save,materials,draftRows,tableRows,erpError,formError,addRow,removeRow,changeMaterial}'
    )(
      ref,
      computed,
      (f) => {
        init = f
      },
      request,
      () => ({
        activeOrderId: '10000000000001234'
      }),
      () => () => {
        saved = true
      }
    )
    await init()
    assert.equal(Boolean(editor.erpError.value), scenario === 'error')
    assert.equal(calls.length, 0)
    await editor.start()
    assert.equal(editor.materials.value.length, 2)
    assert.equal(editor.tableRows.value[1].group.code, 'M2')
    if (scenario === 'existing') {
      editor.copyErp()
      assert.equal(editor.draftRows.value[0].quantity, '10')
    }
    editor.draftRows.value[0] = { materialId: '12', lot: 'A', quantity: '', key: 1 }
    await editor.save('MANUAL')
    assert.ok(editor.formError.value)
    assert.equal(calls.length, 0)
    editor.draftRows.value = []
    editor.addRow('12')
    editor.addRow('13')
    editor.removeRow(editor.draftRows.value[1].key)
    assert.equal(editor.draftRows.value.length, 1)
    const first = editor.draftRows.value[0]
    Object.assign(first, { lot: 'old', quantity: '20', materialId: '13' })
    editor.changeMaterial(first)
    assert.equal(first.lot, '')
    assert.equal(first.quantity, '')
    Object.assign(first, { materialId: '12', lot: 'A', quantity: '6' })
    editor.addRow('12')
    Object.assign(editor.draftRows.value[1], { lot: 'B', quantity: '4' })
    await editor.save('MANUAL')
    assert.equal(saved, true)
    assert.equal(calls[0].params.activeOrderId, '10000000000001234')
    assert.equal(Object.hasOwn(calls[0].data, 'reason'), false)
    assert.deepEqual(calls[0].data.rows, [
      { materialId: '12', lot: 'A', quantity: '6' },
      { materialId: '12', lot: 'B', quantity: '4' }
    ])
    assert.equal(calls[0].data.revision, 3)
    assert.equal(calls[0].data.mode, 'MANUAL')
    await editor.start()
    assert.equal(editor.draftRows.value.length, 2)
    assert.ok(editor.draftRows.value.every((r) => r.materialId === '12'))
    editor.removeRow(editor.draftRows.value[0].key)
    editor.removeRow(editor.draftRows.value[0].key)
    await editor.save('MANUAL')
    assert.match(editor.formError.value, /至少填写/)
    assert.equal(calls.length, 1)
    await editor.start()
    assert.equal(editor.draftRows.value.length, 2)
  })
