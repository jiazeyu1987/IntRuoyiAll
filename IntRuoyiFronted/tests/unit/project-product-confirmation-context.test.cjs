const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const elementPlus = require('element-plus')

test('项目确认框继承页面层级和计数器，取消继续阻止提交', async () => {
  const file = 'src/views/dcc/controlled-file/basic-data/components/'
  const source = fs.readFileSync(file + 'ProductCatalogTabPanel.vue', 'utf8')
  const contextSetup = source.slice(source.indexOf('const projectConfirmationInstance ='), source.indexOf('\n}', source.indexOf('const projectConfirmationContext =')) + 2)
  const renderer = vue.createRenderer({
    patchProp() {}, insert() {}, remove() {}, createElement: () => ({}),
    createText: () => ({}), createComment: () => ({}), setText() {},
    setElementText() {}, parentNode: () => null, nextSibling: () => null
  })
  const counter = { current: 2100 }
  let context, parentLayer, confirmationLayer, receivedContext
  const child = vue.defineComponent({ setup() {
    context = Function('getCurrentInstance', ts.transpileModule(contextSetup + '\nreturn projectConfirmationContext', {}).outputText)(vue.getCurrentInstance)
    parentLayer = elementPlus.useZIndex().nextZIndex()
    return () => null
  } })
  const parent = vue.defineComponent({ setup() {
    vue.provide(elementPlus.zIndexContextKey, vue.ref(7000))
    vue.provide(elementPlus.configProviderContextKey, vue.ref({ zIndex: 7000 }))
    return () => vue.h(child)
  } })
  const app = renderer.createApp(parent)
  app.provide(elementPlus.ZINDEX_INJECTION_KEY, counter)
  app.mount({})
  const exports = {}
  Function('exports', 'require', ts.transpileModule(fs.readFileSync(file + 'project-product-confirmation.ts', 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS }
  }).outputText)(exports, name => {
    if (name === 'vue') return vue
    if (name === '@/components/ProductCodeLink.vue') return { default: {} }
    if (name === './project-reviewer') return { reviewerIdentity: String }
    if (name === '../../project-attributes/state') return { validateAttributes: value => value }
    if (name === './project-product-role') return { requireProjectReviewerRole: () => { throw Error('not a resubmission') } }
    if (name === 'element-plus') return { ElMessageBox: { confirm: async (_body, _title, _options, appContext) => {
      receivedContext = appContext
      const service = vue.createVNode(vue.defineComponent({ setup() {
        const base = elementPlus.useGlobalConfig('zIndex')
        confirmationLayer = elementPlus.useZIndex(base).nextZIndex()
        return () => null
      } }))
      service.appContext = appContext
      renderer.render(service, {})
      throw 'cancel'
    } } }
    throw Error('Unexpected dependency: ' + name)
  })
  try {
    await assert.rejects(exports.confirmProjectProductApplication({
      projectName: '项目', projectCode: 'P', productCode: 'P', productName: '产品',
      projectLeaderUserId: 1, folderTemplateId: 2,
      defaultAttributes: { targetMarkets: ['NA'], licenseHolder: 'NA', actualManufacturer: 'NA', documentTransfer: 'N' }
    }, [{ id: 1, nickname: '负责人' }], [{ id: 2, name: '模板', active: true }], undefined, false, context), value => value === 'cancel')
    assert.equal(receivedContext, context)
    assert.equal(parentLayer, 9101)
    assert.equal(confirmationLayer, parentLayer + 1)
  } finally { app.unmount() }
})
