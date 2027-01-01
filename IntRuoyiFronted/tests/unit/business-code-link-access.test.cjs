const assert = require('node:assert/strict'), fs = require('node:fs'), path = require('node:path'), ts = require('typescript')
const { test } = require('node:test'), { chromium } = require('playwright')
const { createRouter, createMemoryHistory } = require('vue-router')
const read = file => fs.readFileSync(path.resolve(__dirname, '../..', file), 'utf8')
const helperCode = ts.transpileModule(read('src/utils/businessLinkAccess.ts').replace(/^import .*$/mg, '').replaceAll('export function', 'function'), {}).outputText

test('real router accepts hidden details and parent redirect, rejects missing/error/leaf redirect and revoked grants', () => {
  let allowed = true
  const canOpen = Function('checkPermi', helperCode + ';return canOpenBusinessLink')(() => allowed)
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/parent', redirect: '/parent/detail', children: [{ path: 'detail', component: {}, meta: { hidden: true } }] },
    { path: '/leaf', redirect: '/403' }, { path: '/403', component: {} }, { path: '/:path(.*)*', name: '404Page', component: {} }
  ] })
  assert.equal(canOpen(router, '/parent/detail', 'query'), true)
  for (const target of ['/missing', '/403', '/leaf']) assert.equal(canOpen(router, target, 'query'), false)
  assert.equal(canOpen(router, { name: 'not-installed' }, 'query'), false)
  allowed = false; assert.equal(canOpen(router, '/parent/detail', 'query'), false)
})

test('actual Vue template preserves text through denied/granted/revoked state and blocks stale click', async () => {
  const source = read('src/components/BusinessCodeLink.vue')
  const template = source.match(/<template>([\s\S]*?)<\/template>/)[1]
  const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const setupCode = ts.transpileModule(script.slice(script.indexOf('let visit = 0')), {}).outputText
  const browser = await chromium.launch({ headless: true })
  try {
    const page = await browser.newPage(); await page.setContent('<div id="app"></div>')
    await page.addScriptTag({ path: require.resolve('vue/dist/vue.global.js') })
    const actual = await page.evaluate(async ({ template, helperCode, setupCode }) => {
      const allowed = Vue.ref(false), calls = []
      const router = { resolve: () => ({ href: '/detail', path: '/detail', matched: [{ path: '/detail' }], query: {} }), push: target => calls.push(target) }
      const canOpenBusinessLink = Function('checkPermi', helperCode + ';return canOpenBusinessLink')(() => allowed.value)
      const props = Vue.reactive({ code: '编号甲', to: '/detail', permission: 'query', emptyText: '-' })
      const setup = Function('computed', 'props', 'router', 'canOpenBusinessLink', setupCode + ';return { normalizedCode, permitted, navigate }')
      const app = Vue.createApp({ template, setup: () => ({ ...setup(Vue.computed, props, router, canOpenBusinessLink), ...Vue.toRefs(props), router }) })
      app.mount('#app')
      const state = () => ({ links: document.querySelectorAll('a').length, text: document.querySelector('#app').textContent })
      const denied = state(); allowed.value = true; await Vue.nextTick(); const granted = state()
      const link = document.querySelector('a'); allowed.value = false; link.click(); await Vue.nextTick()
      const revoked = state(); app.unmount(); return { denied, granted, revoked, calls }
    }, { template, helperCode, setupCode })
    assert.deepEqual(actual.denied, { links: 0, text: '编号甲' }); assert.deepEqual(actual.granted, { links: 1, text: '编号甲' })
    assert.deepEqual(actual.revoked, actual.denied); assert.deepEqual(actual.calls, [])
  } finally { await browser.close() }
})

test('existing code-link query mappings retain controller-declared grants', () => {
  const backend = path.resolve(__dirname, '../../../IntRuoyiBackend')
  const controllers = []
  function walk(dir) { for (const entry of fs.readdirSync(dir, { withFileTypes: true })) { if (entry.name === 'target' || entry.name === '.git') continue; const file = path.join(dir, entry.name); if (entry.isDirectory()) walk(file); else if (entry.name.endsWith('Controller.java')) controllers.push(fs.readFileSync(file, 'utf8')) } }
  walk(backend)
  const mappings = {
    Material: ['mes:md-item:query', '/mes/md/item'], Product: ['erp:product:query', '/mes/business-data/product'],
    Machinery: ['mes:dv-machinery:query', '/mes/dv/machinery'], Workstation: ['mes:md-workstation:query', '/mes/md/workstation'],
    Process: ['mes:pro-process:query', '/mes/pro/process'], Route: ['mes:pro-route:query', '/mes/pro/route'],
    Execution: ['mes:pro-batch-record-execution:query', '/mes/pro/feedback/edhr-execution/form'],
    BatchExecution: ['mes:pro-edhr-batch-execution:query', '/mes/pro/feedback/edhr-batch-execution/detail'],
    Storage: ['mes:wm-warehouse:query', '/mes/wm/warehouse'], WorkOrder: ['mes:pro-work-order:query', '/mes/pro/work-order']
  }
  for (const [name, [permission, target]] of Object.entries(mappings)) {
    const component = read(`src/components/${name}CodeLink.vue`)
    assert.ok(component.includes(permission), `${name} query grant`); assert.ok(component.includes(target), `${name} destination`)
    assert.ok(controllers.some(source => source.includes(`hasPermission('${permission}')`)), `${name} actual backend grant`)
  }
  for (const kind of ['iqc', 'ipqc', 'oqc', 'rqc']) assert.ok(controllers.some(source => source.includes(`hasPermission('mes:qc-${kind}:query')`)))
  for (const kind of ['client', 'vendor']) assert.ok(controllers.some(source => source.includes(`hasPermission('mes:md-${kind}:query')`)))
  // ERP sale-order deliberately uses sale-out:query: its real controller declares that grant.
  const documentSource = read('src/utils/documentCodeLink.ts')
  for (const permission of [...documentSource.matchAll(/permission: '([^']+)'/g)].map(match => match[1]))
    assert.ok(controllers.some(source => source.includes(`hasPermission('${permission}')`)), permission)
})

test('actual CRM own/associated and IoT product templates retain names and require grants, installed route and CRM object capability', async () => {
  const crm = read('src/views/crm/business/index.vue')
  const iot = read('src/views/iot/device/device/index.vue')
  const slots = source => [...source.matchAll(/<template #default="scope">([\s\S]*?)<\/template>/g)].map(match => match[1])
  const templates = [slots(crm).find(slot => slot.includes('CrmBusinessDetail')), slots(crm).find(slot => slot.includes('CrmCustomerDetail')), slots(iot).find(slot => slot.includes('IoTProductDetail'))]
  assert.ok(templates.every(Boolean))
  const browser = await chromium.launch({ headless: true })
  try {
    const page = await browser.newPage(); await page.setContent('<div id="fixtures"></div>')
    await page.addScriptTag({ path: require.resolve('vue/dist/vue.global.js') })
    await page.addScriptTag({ path: require.resolve('element-plus/dist/index.full.js') })
    const results = await page.evaluate(async ({ templates, helperCode }) => {
      const results = []
      for (const [index, template] of templates.entries()) {
        const allowed = Vue.ref(false), installed = Vue.ref(true), calls = []
        const scope = Vue.reactive({ row: { id: 1, customerId: 2, productId: 3, name: '商机甲', customerName: '客户乙', canReadDetail: true, canReadCustomer: true } })
        const businessLinkRouter = { hasRoute: () => installed.value, resolve: () => ({ matched: [{ path: '/detail' }] }) }
        const canOpenBusinessLink = Function('checkPermi', helperCode + ';return canOpenBusinessLink')(() => allowed.value)
        const app = Vue.createApp({ template, setup: () => ({ scope, businessLinkRouter, canOpenBusinessLink, checkPermi: () => allowed.value, products: [{ id: 3, name: '产品丙' }], openDetail: id => calls.push(id), openCustomerDetail: id => calls.push(id), openProductDetail: id => calls.push(id) }) })
        app.use(ElementPlus)
        const container = document.createElement('div'); document.querySelector('#fixtures').append(container); app.mount(container)
        const state = () => ({ links: container.querySelectorAll('.el-link').length, text: container.textContent.trim() })
        const denied = state(); allowed.value = true; await Vue.nextTick(); const granted = state()
        installed.value = false; await Vue.nextTick(); const missing = state()
        installed.value = true; await Vue.nextTick(); allowed.value = false; await Vue.nextTick(); const revoked = state()
        allowed.value = true; scope.row.canReadDetail = false; scope.row.canReadCustomer = false; await Vue.nextTick(); const objectDenied = state()
        results.push({ index, denied, granted, missing, revoked, objectDenied }); app.unmount(); container.remove()
      }
      return results
    }, { templates, helperCode })
    for (const result of results) {
      assert.equal(result.denied.links, 0); assert.equal(result.granted.links, 1)
      assert.deepEqual(result.missing, result.denied); assert.deepEqual(result.revoked, result.denied)
      assert.equal(result.granted.text, result.denied.text)
      if (result.index < 2) assert.deepEqual(result.objectDenied, result.denied)
    }
    assert.deepEqual(results.map(result => result.denied.text), ['商机甲', '客户乙', '产品丙'])
  } finally { await browser.close() }
})
