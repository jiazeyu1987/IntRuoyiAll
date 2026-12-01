const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
test('workshop failure stays visible and retry restores selected workshop', async () => {
  const source = fs.readFileSync(
    'src/views/mes/md/workstation/components/MdWorkshopSelect.vue',
    'utf8'
  )
  const code = source.slice(
    source.indexOf('const loadWorkshops ='),
    source.indexOf('\nonMounted(loadWorkshops)')
  )
  const ref = (value) => ({ value })
  const c = {
    loading: ref(false),
    loadError: ref(''),
    allList: ref([]),
    filteredList: ref([]),
    selectedItem: ref(undefined),
    props: { modelValue: 7 },
    Error,
    MdWorkshopApi: {
      getWorkshopSimpleList: async () => {
        throw new Error('Network Error')
      }
    }
  }
  const load = vm.runInNewContext(
    ts.transpileModule(code + '\nloadWorkshops', {
      compilerOptions: { target: ts.ScriptTarget.ES2022 }
    }).outputText,
    c
  )
  await load()
  assert.match(c.loadError.value, /车间加载失败.*Network Error/)
  assert.equal(c.loading.value, false)
  assert.equal(c.props.modelValue, 7)
  c.MdWorkshopApi.getWorkshopSimpleList = async () => [{ id: 7, name: '车间' }]
  await load()
  assert.equal(c.loadError.value, '')
  assert.equal(c.selectedItem.value.id, 7)
})
const { ref, shallowRef, watch, nextTick } = require('vue')
test('route failure retry rebuilds form and preserves static version binding contract', async () => {
  const source = fs.readFileSync('src/views/mes/pro/route/RouteEditPage.vue', 'utf8')
  const code = source.slice(
    source.indexOf('const loadRoute = async'),
    source.indexOf('const submitRouteCandidateVersion =')
  )
  const calls = []
  let failing = true
  const c = {
    contentRef: shallowRef(),
    loadedRouteRequestKey: ref(),
    isCurrentRouteEditPage: ref(true),
    routeIdInvalidError: ref(''),
    routeLoadError: ref(''),
    routeId: ref(123),
    initialTab: ref('flow'),
    buildRouteRequestKey: () => '123:flow:99:V2:SUPERSEDED:true',
    nextTick,
    resolveRouteOperationErrorMessage: (error) => error.message,
    message: { error() {} }
  }
  // Model the template's v-if teardown/recreation during Vue's render tick.
  const createForm = () => ({
    open: async (...args) => {
      calls.push(args)
      if (failing) throw new Error('无权读取路线')
    }
  })
  c.contentRef.value = createForm()
  const stop = watch(
    c.routeLoadError,
    (error) => {
      c.contentRef.value = error ? undefined : createForm()
    },
    { flush: 'pre' }
  )
  const load = vm.runInNewContext(code + '\nloadRoute', { ...c, loadedRouteContent: undefined })
  await load()
  await nextTick()
  assert.equal(c.routeLoadError.value, '无权读取路线')
  assert.equal(c.contentRef.value, undefined)
  assert.equal(c.loadedRouteRequestKey.value, undefined)
  assert.equal(c.routeIdInvalidError.value, '')
  assert.match(
    source,
    /<span v-if="routeIdInvalidError">请从工艺流程列表选择有效路线后再进入编辑。<\/span>/
  )
  assert.match(source, /v-if="!routeIdInvalidError" type="primary" @click="loadRoute"/)
  assert.match(source, /:route-version-edit-context="routeVersionEditContext"/)
  failing = false
  await load()
  assert.equal(c.routeLoadError.value, '')
  assert.equal(c.loadedRouteRequestKey.value, '123:flow:99:V2:SUPERSEDED:true')
  assert.equal(calls.length, 2)
  assert.deepEqual(Array.from(calls[1]), ['update', 123, 'flow'])
  stop()
})
