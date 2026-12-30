const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const read = file => fs.readFileSync(file, 'utf8')
const filename = 'src/views/mes/pro/processpool/components/PqcProjectNotificationsDialog.vue'
const { descriptor } = parse(read(filename), { filename })
const script = compileScript(descriptor, { id: 'pqc-notifications' })
const endpoint = '/mes/pro/process-pool/team-leader/pqc-project-notifications'

function load(source, imports, globals = {}) {
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const exports = {}
  new Function('exports', 'require', ...Object.keys(globals), code)(
    exports, name => {
      assert.ok(Object.hasOwn(imports, name), name)
      return imports[name]
    }, ...Object.values(globals))
  return exports
}

async function dialog({ reject = false, confirm = true } = {}) {
  const projects = [
    { projectId: 1, projectCode: 'XM001', projectName: '压力泵', userIds: [10, 30] },
    { projectId: 2, projectCode: 'XM002', projectName: '导管', userIds: [] }
  ]
  const inspectors = [
    { userId: 10, username: 'yan', nickname: '小严' },
    { userId: '9007199254740995', username: 'lin', nickname: '小林' }
  ]
  const writes = []
  const api = load(read('src/api/mes/pro/processpool/pqcProjectNotifications.ts'), {
    '@/utils/exactJavaLong': load(read('src/utils/exactJavaLong.ts'), {}),
    '@/config/axios': { default: {
      get: async ({ url }) => {
        assert.equal(url, endpoint)
        return { projects, inspectors }
      },
      put: async ({ url, data }) => {
        assert.equal(url, endpoint)
        if (reject) throw new Error('组员已停用')
        writes.push(data)
        projects.find(p => String(p.projectId) === data.projectId).userIds = [...data.userIds]
        return true
      }
    } }
  })
  let mounted
  const component = load(script.content, {
    vue,
    '@element-plus/icons-vue': { Search: {} },
    'element-plus': {
      ElMessage: { success: () => {} },
      ElMessageBox: { confirm: async () => { if (!confirm) throw 'cancel' } }
    },
    '@/api/mes/pro/processpool/pqcProjectNotifications': api
  }, { ref: vue.ref, computed: vue.computed, watch: vue.watch, onMounted: fn => { mounted = fn } })
  const state = component.default.setup({}, { emit: () => {}, expose: () => {} })
  await mounted()
  return { state, writes }
}

test('检验组长的人员管理内提供多选设置，模板可编译', () => {
  const page = read('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
  const section = page.slice(page.indexOf('data-pqc-leader-personnel-tab'), page.indexOf('data-pqc-personnel-add-dialog'))
  assert.match(section, /pqc_leader_permission[\s\S]*mes:pro-process-pool-team-leader:maintain[\s\S]*项目通知设置/)
  assert.match(descriptor.template.content, /<el-select\s[^>]*multiple/)
  const result = compileTemplate({ id: 'pqc-notifications', filename, source: descriptor.template.content,
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(result.errors, [])
})

test('筛选、多人保存和刷新使用同一项目，停用人员不进入待保存名单', async () => {
  const { state, writes } = await dialog()
  state.onlyUnassigned.value = true
  assert.deepEqual(state.pageRows.value.map(p => p.projectCode), ['XM002'])
  state.onlyUnassigned.value = false
  state.keyword.value = '小严'
  assert.equal(state.pageRows.value.length, 1)
  const row = state.pageRows.value[0]
  assert.equal(row.inactiveCount, 1)
  state.edit(row)
  assert.deepEqual(state.selected.value, ['10'])
  state.selected.value.push('9007199254740995')
  assert.deepEqual(row.userIds, ['10', '30'])
  await state.save(row)
  assert.deepEqual(writes, [{ projectId: '1', userIds: ['10', '9007199254740995'] }])
  state.keyword.value = 'LIN'
  assert.equal(state.pageRows.value[0].projectCode, 'XM001')
  assert.equal(state.pageRows.value[0].inactiveCount, 0)
  assert.equal(state.editing.value, undefined)
})

test('清除需要确认，取消保留原分工', async () => {
  for (const confirm of [false, true]) {
    const { state, writes } = await dialog({ confirm })
    const row = state.pageRows.value[0]
    state.edit(row)
    state.selected.value = []
    await state.save(row)
    assert.deepEqual(writes, confirm ? [{ projectId: '1', userIds: [] }] : [])
    assert.equal(state.pageRows.value[0].activeIds.length, confirm ? 0 : 1)
  }
})

test('保存失败明确显示错误并保留未保存的选择', async () => {
  const { state } = await dialog({ reject: true })
  const row = state.pageRows.value[1]
  state.edit(row)
  state.selected.value = ['10']
  await state.save(row)
  assert.equal(state.error.value, '组员已停用')
  assert.equal(state.editing.value, '2')
  assert.deepEqual(state.selected.value, ['10'])
  assert.deepEqual(row.userIds, [])
})
