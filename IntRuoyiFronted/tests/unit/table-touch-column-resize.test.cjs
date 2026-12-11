const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { chromium } = require('playwright')

const hook = ts.transpileModule(fs.readFileSync('src/hooks/web/useTableTouchColumnResize.ts', 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText
const css = fs.readFileSync('src/styles/table-touch-column-resize.css', 'utf8')
const vueScript = path.resolve('node_modules/vue/dist/vue.global.prod.js')
const elementScript = path.resolve('node_modules/element-plus/dist/index.full.min.js')
const enhancerSource = fs.readFileSync('src/components/UserTableColumnGlobalEnhancer/index.vue', 'utf8')
const sourceBetween = (start, end) => enhancerSource.slice(enhancerSource.indexOf(start), enhancerSource.indexOf(end))
// Execute the production snapshot/save handlers against the real Element Plus table.
// Only the persistence boundary is recorded locally in this component test.
const managedResize = ts.transpileModule([
  "const STRUCTURAL_LABELS = new Set(['操作', '启用', '选择', '展开']); const tableMap = new Map(); let resizeTableKey;",
  sourceBetween('const normalizeText', 'const routeTableKeyPrefix'),
  sourceBetween('const isExplicitlyConfigured', 'const resolveTableIdentity'),
  sourceBetween('const resolveColumnKey', 'const mergeSavedColumns'),
  sourceBetween('const isHeaderResizeGesture', 'const registerTable'),
  sourceBetween('const savePanel', 'const resetPanel'),
  `const tableEl = document.querySelector('#standard');
   const table = { tableKey: 'unit.managed', tableEl, columns: readColumns(tableEl) };
   tableEl.dataset.userTableColumnGlobalKey = table.tableKey;
   tableMap.set(table.tableKey, table);
   tableEl.addEventListener('mousedown', handleManagedHeaderPointerDown, true);
   tableEl.addEventListener('pointerdown', handleManagedHeaderPointerDown, true);
   window.addEventListener('mouseup', finalizeManagedColumnResize);
   window.addEventListener('pointerup', finalizeManagedColumnResize);`
].join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

async function fixture(browser, touch = true, managed = false) {
  const context = await browser.newContext({ hasTouch: touch, viewport: { width: 1000, height: 700 } })
  const page = await context.newPage()
  await page.setContent('<meta name="viewport" content="width=device-width,initial-scale=1"><div id="app"></div>')
  await page.addStyleTag({ path: path.resolve('node_modules/element-plus/dist/index.css') })
  await page.addStyleTag({ content: `${css}\nbody{margin:20px}.unified-list-template{width:600px}` })
  await page.addScriptTag({ path: vueScript })
  await page.addScriptTag({ path: elementScript })
  await page.evaluate(({ code, managed }) => {
    const exports = {}
    new Function('require', 'exports', code)(id => {
      if (id === 'vue') return window.Vue
      if (id.endsWith('.css')) return {}
      throw new Error(`Unexpected dependency: ${id}`)
    }, exports)
    const { h, ref, reactive } = window.Vue
    const { ElTable, ElTableColumn } = window.ElementPlus
    window.state = reactive({ widths: {}, commits: [], managedSaves: [], sorts: [], visible: true, extra: false })
    const rows = [{ name: 'B', quantity: 2 }, { name: 'A', quantity: 1 }]
    const makeTable = id => h(ElTable, {
      id, data: rows, border: true,
      onHeaderDragend: (width, oldWidth, column) => {
        if (!managed) window.state.widths[column.property] = width
        window.state.commits.push({ width, oldWidth, prop: column.property })
      },
      onSortChange: ({ prop, order }) => window.state.sorts.push({ prop, order })
    }, () => [
      h(ElTableColumn, { prop: 'name', label: '名称', width: window.state.widths.name || 300, sortable: true }),
      h(ElTableColumn, { prop: 'quantity', label: '数量', width: 260 }),
      h(ElTableColumn, { prop: 'locked', label: '固定宽度', width: 260, resizable: false }),
      window.state.extra ? h(ElTableColumn, { prop: 'extra', label: '新增列', width: 120 }) : null
    ])
    window.app = window.Vue.createApp({
      setup() {
        const root = ref()
        exports.useTableTouchColumnResize(root)
        return () => h('main', {}, [
          h('section', { ref: root, class: 'unified-list-template' }, [
            h('div', { class: 'unified-list-template__table-shell' }, window.state.visible ? [makeTable('standard')] : [])
          ]),
          h('aside', { style: 'margin-top:30px;width:600px' }, [makeTable('outside')])
        ])
      }
    })
    window.app.mount('#app')
  }, { code: hook, managed })
  await page.waitForSelector('#standard th .table-touch-column-resize', { state: 'attached' })
  if (managed) {
    await page.evaluate(code => {
      new Function('nextTick', 'saveUserTableColumnConfig', 'ElMessage', 'updatePanelPosition', code)(
        window.Vue.nextTick,
        async config => { state.managedSaves.push(config) },
        { error: message => { throw new Error(message) } },
        () => {}
      )
    }, managedResize)
  }
  const cdp = await context.newCDPSession(page)
  const width = () => page.locator('#standard th').first().evaluate(el => el.getBoundingClientRect().width)
  const handle = async (index = 0) => {
    const box = await page.locator('#standard th .table-touch-column-resize').nth(index).boundingBox()
    return { x: box.x + 5, y: box.y + box.height / 2 }
  }
  const start = point => cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [point] })
  const move = point => cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [point] })
  const end = () => cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
  const cancel = () => cdp.send('Input.dispatchTouchEvent', { type: 'touchCancel', touchPoints: [] })
  return { context, page, width, handle, start, move, end, cancel }
}

test('standard list column resize uses real Element Plus headers with touch and mouse input', async t => {
  const browser = await chromium.launch({ headless: true })
  try {
    await t.test('touch previews, commits once and preserves the new width after a table remount', async () => {
      const f = await fixture(browser)
      try {
        const before = await f.width()
        const point = await f.handle()
        await f.start(point)
        await f.move({ x: point.x + 80, y: point.y })
        assert.equal(await f.page.locator('.table-touch-column-resize-guide').count(), 1)
        assert.equal(await f.width(), before, 'preview must not change or save the table width')
        assert.equal(await f.page.evaluate(() => state.commits.length), 0)
        await f.end()
        await f.page.waitForFunction(() => state.commits.length === 1)
        assert.equal(await f.width(), before + 80)
        assert.deepEqual(await f.page.evaluate(() => state.commits[0]), { width: before + 80, oldWidth: before, prop: 'name' })
        assert.equal(await f.page.evaluate(() => state.sorts.length), 0, 'resize must not sort the table')
        await f.page.evaluate(() => { state.visible = false })
        await f.page.waitForSelector('#standard', { state: 'detached' })
        await f.page.evaluate(() => { state.visible = true })
        await f.page.waitForSelector('#standard th .table-touch-column-resize')
        assert.equal(await f.width(), before + 80)
        assert.equal(await f.page.locator('#outside .table-touch-column-resize').count(), 0)
      } finally { await f.context.close() }
    })

    await t.test('cancelled drags and taps never resize, save or sort', async () => {
      const f = await fixture(browser)
      try {
        const before = await f.width()
        let point = await f.handle()
        await f.start(point)
        await f.move({ x: point.x + 70, y: point.y })
        await f.cancel()
        assert.equal(await f.page.locator('.table-touch-column-resize-guide').count(), 0)
        assert.equal(await f.width(), before)
        point = await f.handle()
        await f.start(point)
        await f.end()
        assert.deepEqual(await f.page.evaluate(() => [state.commits.length, state.sorts.length]), [0, 0])
      } finally { await f.context.close() }
    })

    await t.test('global managed tables persist the rendered width once per touch or mouse release', async () => {
      const f = await fixture(browser, true, true)
      try {
        const before = await f.width()
        const point = await f.handle()
        await f.start(point)
        await f.move({ x: point.x + 80, y: point.y })
        await f.end()
        await f.page.waitForFunction(() => state.managedSaves.length === 1, undefined, { timeout: 3000 })
        const saved = await f.page.evaluate(() => state.managedSaves[0])
        assert.equal(saved.tableKey, 'unit.managed')
        assert.equal(saved.columns.find(column => column.key === '名称').width, before + 80)
        assert.equal(await f.width(), before + 80)
        const box = await f.page.locator('#standard th').first().boundingBox()
        await f.page.mouse.move(box.x + box.width - 2, box.y + box.height / 2)
        await f.page.mouse.down()
        await f.page.mouse.move(box.x + box.width + 38, box.y + box.height / 2, { steps: 5 })
        await f.page.mouse.up()
        await f.page.waitForFunction(() => state.managedSaves.length === 2, undefined, { timeout: 3000 })
        assert.equal(await f.page.evaluate(() => state.managedSaves[1].columns.find(column => column.key === '名称').width), before + 120)
        const next = await f.handle()
        await f.start(next)
        await f.move({ x: next.x - 70, y: next.y })
        await f.end()
        await f.page.waitForFunction(() => state.managedSaves.length === 3, undefined, { timeout: 3000 })
        assert.equal(await f.page.evaluate(() => state.managedSaves[2].columns.find(column => column.key === '名称').width), before + 50)
        assert.equal(await f.width(), before + 50)
      } finally { await f.context.close() }
    })

    await t.test('ordinary header taps still sort and body swipes still scroll horizontally', async () => {
      const f = await fixture(browser)
      try {
        await f.page.locator('#standard th .cell').first().tap({ position: { x: 40, y: 10 } })
        await f.page.waitForFunction(() => state.sorts.length === 1)
        assert.equal(await f.page.locator('#standard .el-table__body td .cell').first().innerText(), 'A')
        const box = await f.page.locator('#standard .el-table__body-wrapper').boundingBox()
        const point = { x: box.x + 450, y: box.y + 20 }
        await f.start(point)
        for (let delta = 20; delta <= 240; delta += 20) {
          await f.move({ x: point.x - delta, y: point.y })
        }
        await f.end()
        await f.page.waitForFunction(() => document.querySelector('#standard .el-scrollbar__wrap').scrollLeft > 30)
        assert.equal(await f.page.evaluate(() => state.commits.length), 0)
      } finally { await f.context.close() }
    })

    await t.test('non-resizable columns keep their width and minimum width matches mouse resizing', async () => {
      const f = await fixture(browser)
      try {
        const initial = await f.handle()
        await f.start(initial)
        await f.move({ x: initial.x + 40, y: initial.y })
        await f.cancel()
        // Scroll so the deliberately non-resizable third column is visible.
        await f.page.locator('#standard .el-scrollbar__wrap').evaluate(el => { el.scrollLeft = 400 })
        await f.page.waitForFunction(() => document.querySelector('#standard .el-table__header-wrapper').scrollLeft === document.querySelector('#standard .el-scrollbar__wrap').scrollLeft)
        let point = await f.handle(2)
        await f.start(point)
        await f.move({ x: point.x - 50, y: point.y })
        await f.end()
        assert.equal(await f.page.evaluate(() => state.commits.length), 0)
        await f.page.locator('#standard .el-scrollbar__wrap').evaluate(el => { el.scrollLeft = 0 })
        await f.page.waitForFunction(() => document.querySelector('#standard .el-table__header-wrapper').scrollLeft === 0)
        point = await f.handle()
        await f.start(point)
        await f.move({ x: point.x - 350, y: point.y })
        await f.end()
        await f.page.waitForFunction(() => state.commits.length === 1)
        assert.equal(await f.page.evaluate(() => state.commits[0].width), 30)
        assert.ok(await f.width() >= 30, 'Element Plus may expand a short table to fill its container')
      } finally { await f.context.close() }
    })

    await t.test('dynamic headers get handles; unmount cancels an active gesture', async () => {
      const f = await fixture(browser)
      try {
        await f.page.evaluate(() => { state.extra = true })
        await f.page.waitForFunction(() => document.querySelectorAll('#standard .table-touch-column-resize').length === 4)
        const point = await f.handle()
        await f.start(point)
        await f.move({ x: point.x + 40, y: point.y })
        await f.page.evaluate(() => { app.unmount() })
        await f.end()
        assert.equal(await f.page.locator('.table-touch-column-resize-guide').count(), 0)
        assert.equal(await f.page.evaluate(() => state.commits.length), 0)
      } finally { await f.context.close() }
    })

    await t.test('desktop mouse resizing still uses the existing header-dragend path', async () => {
      const f = await fixture(browser, false)
      try {
        assert.equal(await f.page.locator('#standard .table-touch-column-resize').first().isVisible(), false)
        const before = await f.width()
        const box = await f.page.locator('#standard th').first().boundingBox()
        await f.page.mouse.move(box.x + box.width - 2, box.y + box.height / 2)
        await f.page.mouse.down()
        await f.page.mouse.move(box.x + box.width + 58, box.y + box.height / 2, { steps: 5 })
        await f.page.mouse.up()
        await f.page.waitForFunction(() => state.commits.length === 1)
        assert.equal(await f.width(), before + 60)
      } finally { await f.context.close() }
    })
  } finally {
    await browser.close()
  }
})
