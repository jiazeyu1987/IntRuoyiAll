const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const { parse, compileStyle } = require('vue/compiler-sfc')
const sass = require('sass')
const { chromium } = require('playwright')

// Component layout checks with real source styles; these are not business E2E tests.
const root = path.resolve(__dirname, '../..')
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8')
const layout = read('src/layout/components/useRenderLayout.tsx')
const hiddenVars = layout.match(/:\s*(\{ '--top-tool-height': '0px', '--tags-view-height': '0px' \})/)
assert.ok(hiddenVars, 'AppView must release both header heights when hidden')
const hiddenStyle = Object.entries(new Function(`return (${hiddenVars[1]})`)())
  .map(([key, value]) => `${key}:${value}`).join(';')
const cases = [
  ['feedback', 'src/views/mes/pro/feedback/index.vue', 'feedback-fixed-list', 180, 520],
  ['execution', 'src/views/mes/pro/edhr/ExecutionPage.vue', 'edhr-fill-workspace', 142, 620],
  ['file-storage', 'src/views/dcc/controlled-file/browser/index.vue', 'browser-page-layout', 120, 520],
  ['project-files', 'src/views/dcc/controlled-file/browser/ProjectBrowserPanel.vue', 'project-browser', 170, 0],
  ['route-page', 'src/views/mes/pro/route/RouteEditPage.vue', 'route-edit-page', 120, 0],
  ['route-graph', 'src/views/mes/pro/route/RouteFlowGraphDesigner.vue', 'route-flow-graph-designer', 210, 480],
  ['registration', 'src/views/dcc/registration-certificate/index/index.vue', 'registration-certificate-current-list', 180, 520],
  ['workstation', 'src/views/mes/md/workstation/index.vue', '', 300, 360],
  ['stock-move', 'src/views/erp/stock/kingdeeStockMove/index.vue', '', 304, 0],
  ['redis', 'src/views/infra/redis/index.vue', '', 178, 0]
].map(([name, file, className, reserved, minimum]) => {
  const source = read(file)
  const { descriptor, errors } = parse(source, { filename: file })
  assert.deepEqual(errors, [])
  const css = descriptor.styles.map((style) => {
    const content = style.lang === 'scss'
      ? sass.compileString(style.content, { logger: sass.Logger.silent }).css
      : style.content
    const compiled = compileStyle({ source: content, filename: file, id: 'layout-check', scoped: false })
    assert.deepEqual(compiled.errors, [])
    return compiled.code
  }).join('\n')
  let inline = ''
  if (name === 'workstation') {
    assert.match(descriptor.template.content, /:height="workstationMainTableHeight"/)
    inline = source.match(/const workstationMainTableHeight\s*=\s*'([^']+)'/)[1]
  } else if (name === 'stock-move' || name === 'redis') {
    inline = descriptor.template.content.match(/height="(calc\([^"]+\))"/)[1]
  }
  return { name, className, reserved, minimum, css, inline }
})

test('header toggles resize all affected layouts and restore their original heights', async () => {
  const browser = await chromium.launch({ headless: true })
  try {
    const page = await browser.newPage()
    for (const viewport of [{ width: 1513, height: 939 }, { width: 1280, height: 800 }, { width: 1280, height: 600 }]) {
      await page.setViewportSize(viewport)
      for (const item of cases) {
        await page.setContent(`<style>${read('src/styles/var.css')}
          body{margin:0} #header{height:calc(var(--top-tool-height) + var(--tags-view-height))}
          #subject{box-sizing:border-box}
          ${item.css}</style><div id="header"></div><main id="app"><div id="subject"
          class="${item.className}" style="${item.inline ? `height:${item.inline}` : ''}"></div></main>`)
        const height = () => page.locator('#subject').evaluate(el => el.getBoundingClientRect().height)
        const expected = Math.max(item.minimum, viewport.height - item.reserved)
        assert.equal(await height(), expected, `${item.name}: existing visible-header height`)
        for (let round = 0; round < 2; round++) {
          await page.locator('#app').evaluate((el, style) => el.setAttribute('style', style), hiddenStyle)
          await page.locator('#header').evaluate(el => { el.style.display = 'none' })
          assert.equal(await height(), Math.max(item.minimum, viewport.height - item.reserved + 85),
            `${item.name}: use released header space at ${viewport.height}px`)
          await page.locator('#app').evaluate(el => el.removeAttribute('style'))
          await page.locator('#header').evaluate(el => el.removeAttribute('style'))
          assert.equal(await height(), expected, `${item.name}: restore without accumulating height`)
        }
      }
    }
  } finally { await browser.close() }
})

test('file browser mobile layout and graph maximization keep their existing sizing', async () => {
  const browser = await chromium.launch({ headless: true })
  try {
    const page = await browser.newPage({ viewport: { width: 650, height: 939 } })
    for (const name of ['file-storage', 'project-files', 'registration']) {
      const item = cases.find(item => item.name === name)
      await page.setContent(`<style>${read('src/styles/var.css')}${item.css}</style>
        <main style="${hiddenStyle}"><div class="${item.className}" id="subject"></div></main>`)
      assert.equal(await page.locator('#subject').evaluate(el => getComputedStyle(el).height), '0px',
        `${name}: empty mobile container stays content-sized`)
    }
    const graph = cases.find(item => item.name === 'route-graph')
    await page.setContent(`<style>${read('src/styles/var.css')}${graph.css}</style>
      <main style="${hiddenStyle}"><div class="${graph.className} is-maximized" id="subject"></div></main>`)
    assert.equal(await page.locator('#subject').evaluate(el => el.getBoundingClientRect().height), 939)
    const execution = cases.find(item => item.name === 'execution')
    await page.setContent(`<style>${read('src/styles/var.css')}${execution.css}</style>
      <div class="${execution.className}" id="subject"></div>`)
    await page.locator('#subject').evaluate(el => el.requestFullscreen())
    assert.equal(await page.locator('#subject').evaluate(el => el.getBoundingClientRect().height), 939)
  } finally { await browser.close() }
})
