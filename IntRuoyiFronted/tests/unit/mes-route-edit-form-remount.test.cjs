const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const { ref, shallowRef, watch, nextTick } = require('vue')

const source = readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/route/RouteEditPage.vue'),
  'utf8'
).replace(/\r\n/g, '\n')
const loadSource = source.slice(
  source.indexOf('const loadRoute = async'),
  source.indexOf('const submitRouteCandidateVersion =')
)
const watchStart = source.indexOf('watch(\n  contentRef,')
assert.notEqual(watchStart, -1, '表单实例重建必须触发初始化')
const watchSource = source.slice(watchStart, source.indexOf('\n</script>', watchStart))

const createPage = () => {
  const errors = []
  const context = vm.createContext({
    contentRef: shallowRef(),
    loadedRouteRequestKey: ref(),
    isCurrentRouteEditPage: ref(true),
    routeIdInvalidError: ref(''),
    routeLoadError: ref(''),
    routeVersionChecking: ref(true),
    routeVersionStateReady: ref(false),
    routeVersionEditContext: ref(),
    isRouteEditing: ref(true),
    ProRouteApi: { getRouteVersion: async () => ({ routeId: 980214, lifecycleStatus: 'DRAFT' }) },
    routeId: ref(980214),
    initialTab: ref('flow'),
    buildRouteRequestKey: () => '980214:flow:active',
    nextTick,
    watch,
    resolveRouteOperationErrorMessage: (error) => error.message,
    message: { error: (message) => errors.push(message) }
  })
  vm.runInContext(
    `let loadedRouteContent; let routeLoadSequence = 0; ${loadSource}; ${watchSource}; globalThis.loadRoute = loadRoute`,
    context
  )
  return { context, errors }
}

const settle = async () => {
  await nextTick()
  await new Promise(setImmediate)
}

test('同一表单与路线重复加载不清空已有状态', async () => {
  const { context } = createPage()
  let calls = 0
  context.contentRef.value = { open: async () => { calls += 1 } }
  await context.loadRoute()
  await context.loadRoute()
  assert.equal(calls, 1)
})

test('热更新更换表单实例后以当前路线和编辑模式重新初始化', async () => {
  const { context } = createPage()
  context.contentRef.value = { open: async () => {} }
  await context.loadRoute()
  context.contentRef.value = undefined
  await nextTick()
  const calls = []
  context.contentRef.value = { open: async (...args) => { calls.push(args) } }
  await settle()
  assert.deepEqual(calls, [['update', 980214, 'flow']])
})

test('首次请求未完成时重建表单仍须初始化新实例', async () => {
  const { context } = createPage()
  let finishOldLoad
  context.contentRef.value = {
    open: () => new Promise((resolve) => { finishOldLoad = resolve })
  }
  const loading = context.loadRoute()
  await settle()
  let calls = 0
  context.contentRef.value = { open: async () => { calls += 1 } }
  await nextTick()
  finishOldLoad()
  await loading
  assert.equal(calls, 1)
})

test('重建后加载失败保留明确错误且不循环重试', async () => {
  const { context, errors } = createPage()
  context.contentRef.value = { open: async () => {} }
  await context.loadRoute()
  let calls = 0
  context.contentRef.value = {
    open: async () => { calls += 1; throw new Error('路线加载失败') }
  }
  await settle()
  context.contentRef.value = undefined
  await settle()
  assert.equal(calls, 1)
  assert.equal(context.routeLoadError.value, '路线加载失败')
  assert.deepEqual(errors, ['路线加载失败'])
})

test('已取消草稿的旧地址在加载表单前被拦截', async () => {
  const { context } = createPage()
  context.routeVersionEditContext.value = { routeVersionId: 805, lifecycleStatus: 'DRAFT' }
  context.ProRouteApi.getRouteVersion = async () => ({ routeId: 980214, lifecycleStatus: 'CANCELLED' })
  let opens = 0
  context.contentRef.value = { open: async () => { opens += 1 } }
  await context.loadRoute()
  assert.equal(opens, 0)
  assert.equal(context.routeVersionStateReady.value, false)
  assert.match(context.routeLoadError.value, /草稿已取消/)
  assert.equal(context.routeVersionChecking.value, false)
})

test('返回同一缓存页仍检查服务端状态；有效草稿不重置编辑，取消后禁止继续', async () => {
  const { context } = createPage()
  context.routeVersionEditContext.value = { routeVersionId: 805, lifecycleStatus: 'DRAFT' }
  let status = 'DRAFT'
  let reads = 0
  let opens = 0
  context.ProRouteApi.getRouteVersion = async () => {
    reads += 1
    return { routeId: 980214, lifecycleStatus: status }
  }
  context.contentRef.value = { open: async () => { opens += 1 } }
  await context.loadRoute()
  await context.loadRoute()
  assert.equal(opens, 1)
  assert.equal(reads, 2)
  status = 'CANCELLED'
  await context.loadRoute()
  assert.equal(reads, 3)
  assert.equal(opens, 1)
  assert.match(context.routeLoadError.value, /草稿已取消/)
})

test('版本读取失败不开放编辑，重试成功后才加载有效草稿', async () => {
  const { context } = createPage()
  context.routeVersionEditContext.value = { routeVersionId: 805, lifecycleStatus: 'DRAFT' }
  let finish
  context.ProRouteApi.getRouteVersion = () => new Promise((resolve, reject) => { finish = reject })
  let opens = 0
  context.contentRef.value = { open: async () => { opens += 1 } }
  const loading = context.loadRoute()
  assert.equal(context.routeVersionChecking.value, true)
  assert.equal(context.routeVersionStateReady.value, false)
  finish(new Error('版本读取失败'))
  await loading
  assert.equal(opens, 0)
  assert.equal(context.routeLoadError.value, '版本读取失败')
  context.ProRouteApi.getRouteVersion = async () => ({ routeId: 980214, lifecycleStatus: 'DRAFT' })
  await context.loadRoute()
  assert.equal(opens, 1)
  assert.equal(context.routeLoadError.value, '')
})

test('已提交版本和其他路线的版本不能用旧草稿地址编辑', async () => {
  for (const version of [
    { routeId: 980214, lifecycleStatus: 'PENDING_APPROVAL' },
    { routeId: 777, lifecycleStatus: 'DRAFT' }
  ]) {
    const { context } = createPage()
    context.routeVersionEditContext.value = { routeVersionId: 805, lifecycleStatus: 'DRAFT' }
    context.ProRouteApi.getRouteVersion = async () => version
    context.contentRef.value = { open: async () => { assert.fail('不应加载无效草稿') } }
    await context.loadRoute()
    assert.ok(context.routeLoadError.value)
    assert.equal(context.routeVersionStateReady.value, false)
  }
})

test('切换路线后迟到的旧版本响应不能覆盖新页面', async () => {
  const { context } = createPage()
  context.routeVersionEditContext.value = { routeVersionId: 805, lifecycleStatus: 'DRAFT' }
  let finishOld
  context.ProRouteApi.getRouteVersion = () => new Promise(resolve => { finishOld = resolve })
  let opens = 0
  context.contentRef.value = { open: async () => { opens += 1 } }
  const oldLoading = context.loadRoute()
  context.routeVersionEditContext.value = undefined
  await context.loadRoute()
  finishOld({ routeId: 980214, lifecycleStatus: 'CANCELLED' })
  await oldLoading
  assert.equal(opens, 1)
  assert.equal(context.routeLoadError.value, '')
  assert.equal(context.routeVersionChecking.value, false)
})

test('缓存页激活触发验证，检查期间编辑区域不可操作', () => {
  assert.match(source, /onActivated\(\(\) => \{[\s\S]*?void loadRoute\(\)/)
  assert.match(source, /:inert="routeVersionChecking \|\| undefined"/)
  assert.match(source, /v-else-if="routeVersionStateReady"/)
})
