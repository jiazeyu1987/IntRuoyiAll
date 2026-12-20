const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')

const read = file => readFileSync(resolve(__dirname, '../../src', file), 'utf8')
const template = read('views/mes/pro/workorder/index.vue')
const marker = template.indexOf('prop="batchCode"')
const column = vue.compile(template.slice(template.lastIndexOf('<el-table-column', marker),
  template.indexOf('</el-table-column>', marker) + '</el-table-column>'.length))

function load(file, deps) {
  const js = ts.transpileModule(read(file), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }
  }).outputText
  const exports = {}
  new Function('require', 'exports', js)(name => {
    assert.ok(name in deps, name)
    return deps[name]
  }, exports)
  return exports
}

function host(options = {}) {
  const list = vue.ref([{ id: 51, code: 'WO-51', productName: '产品甲', batchCode: null, batchCodeSupplementable: true }])
  const row = list.value[0]
  const loading = vue.ref(false)
  const calls = { prompts: [], confirms: [], writes: [], refresh: 0, errors: [], success: [] }
  const api = load('api/mes/pro/workorder/index.ts', { '@/config/axios': { put: async request => {
    calls.writes.push(request)
    return options.put ? options.put() : true
  } } })
  const { useBatchCodeSupplement } = load('views/mes/pro/workorder/useBatchCodeSupplement.ts', {
    vue,
    '@/api/mes/pro/workorder': api,
    '@/utils/permission': { checkPermi: required => {
      assert.deepEqual(required, ['mes:pro-work-order:update'])
      return options.permission !== false
    } },
    '@/hooks/web/useMessage': { useMessage: () => ({
      prompt: async (text, title, config) => {
        calls.prompts.push({ text, title, config })
        if (options.cancelPrompt) throw 'close'
        return { value: options.input ?? '  00106164  ' }
      },
      confirm: async text => {
        calls.confirms.push(text)
        if (options.cancelConfirm) throw 'cancel'
        options.beforeWrite?.({ list, row, loading })
      },
      error: text => calls.errors.push(text), success: text => calls.success.push(text)
    }) }
  })
  const state = useBatchCodeSupplement(list, loading, async () => {
    calls.refresh++
    if (options.refreshError) throw new Error('刷新失败')
    return true
  })
  async function render() {
    const app = vue.createSSRApp({
      setup: () => ({ ...state, loading, isWorkOrderColumnVisible: () => true, sortColumnAttrs: () => ({}) }),
      render: column
    })
    app.component('ElTableColumn', (_, { slots }) => slots.default({ row }))
    app.component('ElButton', (props, { slots }) => {
      calls.click = () => props.onClick({ stopPropagation() {} })
      return slots.default()
    })
    app.component('ProductionBatchCodeLink', props => `批号链接:${props.code}`)
    return (await renderToString(app)).replace(/<[^>]*>/g, '').trim()
  }
  return { row, calls, state, render, submit: () => state.supplementBatchCode(row) }
}

test('列表批次号列：须有更新权限、服务端允许且原批号为空，已有批号保留原链接', async () => {
  for (const options of [{ permission: false }, { allowed: false }, { allowed: undefined }, { batch: '106164' }]) {
    const h = host(options)
    if ('allowed' in options) h.row.batchCodeSupplementable = options.allowed
    if (options.batch) h.row.batchCode = options.batch
    assert.equal(await h.render(), `批号链接:${h.row.batchCode}`)
    await h.submit()
    assert.equal(h.calls.prompts.length, 0)
    assert.equal(h.calls.writes.length, 0)
  }
})

test('从空输入开始，二次核对工单与真实批号，保留前导零且单次只交 id 和批号', async () => {
  const h = host()
  assert.equal(await h.render(), '补录批号')
  await Promise.all([h.calls.click(), h.submit()])
  const { prompts, confirms, writes, refresh, success } = h.calls
  assert.equal(prompts.length, 1)
  assert.equal(prompts[0].config.inputValue, '')
  assert.match(prompts[0].text, /WO-51.*产品甲/)
  assert.equal(confirms.length, 1)
  assert.match(confirms[0], /WO-51.*00106164/)
  assert.deepEqual(writes, [{ url: '/mes/pro/work-order/supplement-batch-code',
    data: { id: 51, batchCode: '00106164' }, ignoreErrorMessage: true, skipAuthRefreshReplay: true }])
  assert.equal(refresh, 1)
  assert.equal(success.length, 1)
  assert.equal(await h.render(), '批号链接:00106164')
})

test('空值、占位符、控制符、超长、取消、权限或订单变化均不提交', async () => {
  for (const input of ['', '　 ', '-', '--', '—', 'A\n2', 'B'.repeat(65)]) {
    const h = host({ input })
    await h.submit()
    const validate = h.calls.prompts[0].config.inputValidator
    assert.notEqual(validate(input), true)
    assert.equal(validate('X'.repeat(64)), true)
    assert.equal(h.calls.confirms.length, 0)
    assert.equal(h.calls.writes.length, 0)
  }
  const revoked = { beforeWrite: () => { revoked.permission = false } }
  for (const options of [{ cancelPrompt: true }, { cancelConfirm: true },
    { beforeWrite: ({ row }) => { row.batchCode = 'ERP' } },
    { beforeWrite: ({ list }) => { list.value = [] } },
    revoked]) {
    const h = host(options)
    await h.submit()
    assert.equal(h.calls.writes.length, 0)
    assert.equal(h.state.batchCodeBusy.value, false)
  }
})

test('拒绝、未确认、刷新失败都不报假成功；已提交的旧行不可再点', async () => {
  for (const put of [() => false, () => { throw new Error('已放行') }]) {
    const h = host({ put })
    await h.submit()
    assert.equal(h.calls.errors.length, 1)
    assert.equal(h.calls.refresh, 0)
    assert.equal(h.calls.success.length, 0)
    assert.equal(h.row.batchCode, null)
  }
  const h = host({ refreshError: true })
  await h.submit()
  await h.submit()
  assert.match(h.calls.errors[0], /已补录.*刷新失败/)
  assert.equal(h.calls.writes.length, 1)
})
