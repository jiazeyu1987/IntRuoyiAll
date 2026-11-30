const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { ref } = require('vue')
const source = fs.readFileSync(
  'src/views/mes/dv/machinery/type/components/DvMachineryTypeSelect.vue',
  'utf8'
)
test('设备类型首次失败明确显示原因，重试恢复树和选择，分支保持禁选', async () => {
  const parent = { id: 1, children: [{ id: 2, name: '设备类型' }] }
  const c = {
    loading: ref(false),
    loadError: ref(''),
    allList: ref([]),
    treeData: ref([]),
    selectedItem: ref(),
    props: { modelValue: 2 },
    Error,
    handleTree: () => [parent],
    DvMachineryTypeApi: {
      getMachineryTypeSimpleList: async () => {
        throw new Error('无权读取设备类型')
      }
    }
  }
  const mark = source.slice(
    source.indexOf('const markParentsDisabled ='),
    source.indexOf('/** 根据 modelValue')
  )
  const load = source.slice(
    source.indexOf('const loadMachineryTypes ='),
    source.indexOf('\nonMounted(loadMachineryTypes)')
  )
  const run = vm.runInNewContext(
    ts.transpileModule(mark + load + '\nloadMachineryTypes', {
      compilerOptions: { target: ts.ScriptTarget.ES2022 }
    }).outputText,
    c
  )
  await run()
  assert.match(c.loadError.value, /设备类型加载失败.*无权读取设备类型/)
  assert.equal(c.loading.value, false)
  assert.equal(c.props.modelValue, 2)
  assert.match(source, /@click.stop="loadMachineryTypes"/)
  c.DvMachineryTypeApi.getMachineryTypeSimpleList = async () => [{ id: 2, name: '设备类型' }]
  await run()
  assert.equal(c.loadError.value, '')
  assert.equal(c.selectedItem.value.id, 2)
  assert.equal(c.treeData.value[0].disabled, true)
  assert.equal(c.treeData.value[0].children[0].disabled, undefined)
})
