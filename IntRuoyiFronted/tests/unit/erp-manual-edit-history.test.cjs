const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const ts = require('typescript')

const read = name => readFileSync(join(__dirname, '../..', name), 'utf8')
function compile(name) {
  const filename = 'src/views/' + name + '.vue'
  const { descriptor, errors } = parse(read(filename), { filename })
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: name })
  const template = compileTemplate({ source: descriptor.template.content, filename, id: name,
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [], filename)
  return { template: descriptor.template.content, script: script.content }
}
const transpile = code => ts.transpileModule(code, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const displayTools = require('../helpers/load-chinese-errors.cjs')()
const api = {}
const calls = []
new Function('exports', 'require', transpile(read('src/api/erp/edit-history/index.ts')))(
  api, () => ({ default: { get: req => calls.push(req) } })
)
const pages = {
  product: ['erp/product/product', 'row.id', "openForm('update', row.id)"],
  stock: ['erp/stock/stock', 'row.id', 'openEditForm(row)'],
  bom: ['erp/production/bom-list', 'row.historyKey', 'editFormRef?.open(row.id)'],
  material: ['erp/production/material-list', 'row.sourceBillNo', 'editFormRef?.open(row.sourceBillNo)'],
  pick: ['erp/production/pick-list', 'row.id', 'createFormRef?.open(row.id)'],
  replenish: ['erp/production/replenishment-list', 'row.id', 'openEdit(row.id)'],
  inventory: ['erp/production/inventory-list', 'row.id', 'formRef?.open(row.id)'],
  workorder: ['mes/pro/workorder', 'row.id', "openForm('update', row.id)"]
}
const backend = read('../IntRuoyiBackend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/datasync/DataSyncEditHistoryService.java')
for (const [resource, [name, key, action]] of Object.entries(pages)) {
  test(name + ' 的最后一列固定在右侧，隐藏修改，保留删除和当前行的修改记录', () => {
    const { template } = compile(name + '/index')
    const index = template.indexOf('<DataSyncEditHistory')
    assert.ok(index > 0)
    const lastColumn = template.slice(template.lastIndexOf('<el-table-column', index), template.indexOf('</el-table>', index))
    assert.match(lastColumn, /^<el-table-column label="操作" fixed="right"/)
    assert.equal(lastColumn.match(/<el-table-column/g).length, 1)
    assert.doesNotMatch(template, />\s*修改\s*<\/el-button/)
    assert.ok(!template.includes('@click="' + action + '"'))
    assert.ok(lastColumn.includes('resource="' + resource + '" :record-id="' + key + '"'))
    const permission = api.editPermissions[resource]
    assert.match(lastColumn, /<DataSyncDelete\b/)
    assert.match(lastColumn, /description="仅在本系统删除，原始数据不变。[^"]*后续更新会跳过/)
    assert.match(read('src/views/erp/components/DataSyncEditHistory.vue'), /editPermissions\[/)
    assert.ok(backend.includes('case "' + resource + '" -> "' + permission + '"'))
  })
}

const component = compile('erp/components/DataSyncEditHistory')
function mount(getEditHistoryPage) {
  const props = vue.reactive({ resource: 'product', recordId: '9007199254740993' })
  const exports = {}
  const imports = {
    vue, '@/utils/errorMessage': displayTools, '@/api/erp/edit-history': { ...api, getEditHistoryPage },
    '@/utils/formatTime': { formatDateTimeValue: String }
  }
  new Function('exports', 'require', 'ref', 'watch', transpile(component.script))(
    exports, name => imports[name], vue.ref, vue.watch
  )
  const state = exports.default.setup(props, { expose() {} })
  return { state, props }
}

test('点击才查当前行，每次重开从第一页重新读取，查询传递原始编号', async () => {
  const queries = []
  const { state } = mount(async params => {
    queries.push(params)
    return { list: [{ id: 'entry-' + params.pageNo }], total: 12 }
  })
  assert.equal(queries.length, 0)
  await state.open()
  const first = { resource: 'product', recordId: '9007199254740993', pageNo: 1, pageSize: 5 }
  assert.deepEqual(queries[0], first)
  await state.loadPage(2)
  assert.equal(state.entries.value[0].id, 'entry-2')
  assert.equal(state.total.value, 12)
  state.visible.value = false
  await vue.nextTick()
  assert.deepEqual(state.entries.value, [])
  await state.open()
  assert.deepEqual(queries, [first, { ...first, pageNo: 2 }, first])
  api.getEditHistoryPage(first)
  assert.deepEqual(calls, [{ url: '/system/data-sync-edit-history/page', params: first }])
})

test('翻页复用同一行组件时，上一行迟到的历史不能覆盖新行', async () => {
  let resolveOld
  const pending = new Promise(resolve => { resolveOld = resolve })
  const { state, props } = mount(params => params.recordId === 5 ? { list: [{ id: 'new' }], total: 1 } : pending)
  const previous = state.open()
  await vue.nextTick()
  props.recordId = 5
  await vue.nextTick()
  assert.equal(state.visible.value, false)
  await state.open()
  resolveOld({ list: [{ id: 'old' }], total: 100 })
  await previous
  assert.equal(state.entries.value[0].id, 'new')
  assert.equal(state.total.value, 1)
  assert.equal(state.loading.value, false)
})

test('读取失败传播错误并关闭弹窗，不能误报无记录', async () => {
  const { state } = mount(async () => { throw new Error('无权限') })
  await assert.rejects(state.open(), /无权限/)
  assert.equal(state.visible.value, false)
  assert.equal(state.loading.value, false)
})

test('历史区分清空、空文本和零，保留数量精度，显示明细编号和操作人', () => {
  const { state } = mount()
  assert.equal(state.displayValue('quantity', '123456789123456789.123456'), '123456789123456789.123456')
  assert.equal(state.displayValue('quantity', '0'), '0')
  assert.equal(state.displayValue('status', '0'), '开启')
  assert.equal(state.displayValue('remark', undefined), '（未填写）')
  assert.notEqual(state.displayValue('remark', null), state.displayValue('remark', ''))
  for (const token of ['entry.operatorId', 'entry.operatorName', 'entry.createTime', 'change.detailId',
    'change.before', 'change.after', 'editPermissions[resource]']) assert.ok(component.template.includes(token))
})
