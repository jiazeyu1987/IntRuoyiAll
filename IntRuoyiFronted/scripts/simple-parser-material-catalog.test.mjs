import assert from 'node:assert/strict'
import test from 'node:test'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, watch, nextTick, effectScope } from 'vue'

const source = readFileSync(new URL('../src/views/form-center/parser/SimpleParserPage.vue', import.meta.url), 'utf8')
const controller = source.slice(source.indexOf('const catalogVisible ='), source.indexOf('function addGroup()'))
const js = ts.transpile(controller, { target: ts.ScriptTarget.ES2022 })
test('编码查找、名称翻页、旧结果隔离、错误显示和当前行回填', async () => {
  const scope = effectScope()
  let timer
  const requests = []
  const api = { getItemPage: query => new Promise((resolve, reject) => requests.push({ query, resolve, reject })) }
  const materialError = ref('')
  const c = scope.run(() => new Function('ref','watch','MdItemApi','setTimeout','clearTimeout','materialError','errorText','mutate',
    js + '; return {openMaterialCatalog, catalogField, catalogKeyword, catalogPage, catalogRows, catalogTotal, selectCatalogItem}')(ref, watch, api, fn => { timer = fn }, () => {}, materialError, String, fn => fn()))
  const run = async () => { await nextTick(); void timer(); return requests.at(-1) }
  try {
    const rows = [{ name: '原料', code: 'SRC' }, { name: '其他', code: 'KEEP' }]
    c.openMaterialCatalog(rows[0])
    const old = await run()
    assert.deepEqual(old.query, { code: 'SRC', status: 0, pageNo: 1, pageSize: 30 })
    c.catalogField.value = 'name'
    c.catalogKeyword.value = ' 同名 '
    const first = await run()
    assert.deepEqual(first.query, { name: '同名', status: 0, pageNo: 1, pageSize: 30 })
    first.resolve({ list: [], total: 31 })
    await Promise.resolve()
    assert.equal(c.catalogTotal.value, 31)
    c.catalogPage.value = 2
    const second = await run()
    assert.equal(second.query.pageNo, 2)
    second.resolve({ list: [{ code: '31', name: '同名' }], total: 31 })
    old.resolve({ list: [], total: 0 })
    await Promise.resolve()
    c.selectCatalogItem(c.catalogRows.value[0])
    assert.deepEqual(rows, [{ code: '31', name: '同名' }, { name: '其他', code: 'KEEP' }])
    await nextTick()
    c.openMaterialCatalog(rows[1])
    const denied = await run()
    denied.reject(new Error('禁止访问'))
    await Promise.resolve()
    assert.match(materialError.value, /禁止访问/)
    assert.deepEqual(c.catalogRows.value, [])
  } finally { scope.stop() }
})
