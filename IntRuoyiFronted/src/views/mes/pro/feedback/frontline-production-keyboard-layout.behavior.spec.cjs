const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const sass = require('sass')
const { parse } = require('vue/compiler-sfc')
const { chromium } = require('playwright')

const source = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
const script = descriptor.scriptSetup.content
const css = sass.compile(path.join(__dirname, 'frontlineFixedTemplate.scss'), { logger: sass.Logger.silent }).css
const definitions = script.slice(script.indexOf('const productionKeyboardViewport ='), script.indexOf('const pqcStageStyle ='))
const stageStyle = script.slice(script.indexOf('const productionStageStyle ='), script.indexOf('const currentLoginUserId ='))
const pqcStageStyle = script.slice(script.indexOf('const pqcStageStyle ='), script.indexOf('let productionViewportScaleFrame'))
const handlers = script.slice(script.indexOf('const parseCssPixelValue ='), script.indexOf('const syncPqcFullscreenState ='))
const fullscreenSync = script.slice(script.indexOf('const syncPqcFullscreenState ='), script.indexOf('const enterPqcFullscreen ='))
// Keep the actual root/wrapper bindings: locking the fullscreen root instead of its child must fail.
const rootStart = descriptor.template.content.indexOf('<section')
const rootEnd = descriptor.template.content.indexOf('<FrontlineReturnCorrectionPanel')
const root = descriptor.template.content.slice(rootStart, rootEnd)
assert.match(root, /class="frontline-production-viewport"/)
const fixture = `${root}<div :class="isPqcMode ? 'frontline-pqc-stage' : 'frontline-production-stage'"
    :style="isPqcMode ? pqcStageStyle : productionStageStyle">
  <div class="frontline-operator-screen" :class="{ 'is-pqc': isPqcMode }"><input aria-label="数量" type="number"></div>
  </div></div></section>`
const setup = ts.transpileModule(`
  const { ref, computed, nextTick } = Vue
  const isProductionFullscreen = ref(false)
  const isPqcFullscreen = ref(false)
  const isPqcMode = ref(window.keyboardTestMode === 'pqc')
  const frontlinePanelRef = ref()
  const productionViewportScale = ref(1)
  const PRODUCTION_CANVAS_WIDTH = 1920
  const PRODUCTION_CANVAS_HEIGHT = 1080
  let productionViewportScaleFrame
  ${definitions}
  ${stageStyle}
  ${pqcStageStyle}
  ${handlers}
  ${fullscreenSync}
  const enterFullscreen = async () => {
    await frontlinePanelRef.value.requestFullscreen()
    syncPqcFullscreenState()
    await nextTick()
    updateProductionViewportScale()
  }
  document.addEventListener('fullscreenchange', syncPqcFullscreenState)
  window.addEventListener('resize', scheduleProductionViewportScaleUpdate)
  window.visualViewport.addEventListener('resize', scheduleProductionViewportScaleUpdate)
  return { frontlinePanelRef, isProductionFullscreen, isPqcFullscreen, isPqcMode,
    productionKeyboardViewport, productionKeyboardPanelStyle, productionStageStyle, pqcStageStyle,
    lockProductionViewportForKeyboard, scheduleProductionViewportScaleUpdate, enterFullscreen }
`, { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText

for (const mode of ['production', 'pqc']) {
test(`${mode}: real fullscreen keeps the inner canvas geometry while the outer viewport shrinks`, async () => {
  const browser = await chromium.launch({ headless: true })
  try {
    const page = await browser.newPage({ viewport: { width: 1280, height: 800 }, hasTouch: true })
    const cdp = await page.context().newCDPSession(page)
    // Model a keyboard changing the viewport while the physical screen stays the same size.
    const resizeViewport = height => cdp.send('Emulation.setDeviceMetricsOverride', {
      width: 1280, height, screenWidth: 1280, screenHeight: 800, deviceScaleFactor: 1, mobile: false
    })
    await page.setContent('<div id="app"></div>')
    await page.addStyleTag({ content: css })
    await page.addScriptTag({ path: require.resolve('vue/dist/vue.global.js') })
    await page.evaluate(({ fixture, setup, mode }) => {
      window.keyboardTestMode = mode
      Vue.createApp({ template: `<button @click="enterFullscreen">全屏</button>${fixture}`, setup: new Function(setup) }).mount('#app')
    }, { fixture, setup, mode })
    await page.getByRole('spinbutton', { name: '数量' }).focus()
    const keyboardOpenSelector = `.is-${mode}-keyboard-open`
    assert.equal(await page.locator(keyboardOpenSelector).count(), 0)
    assert.equal(await page.locator('.frontline-production-viewport').evaluate(el => getComputedStyle(el).display), 'contents')
    await page.getByRole('spinbutton', { name: '数量' }).blur()
    await page.getByRole('button', { name: '全屏', exact: true }).click()
    await page.waitForFunction(mode => document.fullscreenElement && document.querySelector(`.is-${mode}-fullscreen`), mode)
    const geometry = () => page.evaluate(mode => {
      const root = document.querySelector('.frontline-operator-panel')
      const inner = document.querySelector('.frontline-production-viewport')
      const stage = document.querySelector(`.frontline-${mode}-stage`)
      const rect = stage.getBoundingClientRect()
      return { outerHeight: root.getBoundingClientRect().height, innerHeight: inner.getBoundingClientRect().height,
        top: rect.top + root.scrollTop, width: rect.width, height: rect.height,
        scale: stage.style.getPropertyValue(`--frontline-${mode}-scale`) }
    }, mode)
    await page.getByRole('spinbutton', { name: '数量' }).focus()
    await page.waitForFunction(selector => document.querySelector(selector), keyboardOpenSelector)
    const before = await geometry()
    for (const height of [650, 500, 430, 500, 800, 430]) {
      await resizeViewport(height)
      await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))
      const after = await geometry()
      assert.equal(after.outerHeight, height)
      assert.equal(after.innerHeight, before.innerHeight)
      assert.equal(after.top, before.top, 'canvas must not recenter during keyboard animation')
      assert.equal(after.width, before.width)
      assert.equal(after.height, before.height)
      assert.equal(after.scale, before.scale)
    }
    await page.getByRole('spinbutton', { name: '数量' }).blur()
    assert.equal(await page.locator(keyboardOpenSelector).count(), 1)
    await resizeViewport(800)
    await page.waitForFunction(selector => !document.querySelector(selector), keyboardOpenSelector)
    await page.getByRole('spinbutton', { name: '数量' }).focus()
    await page.waitForFunction(selector => document.querySelector(selector), keyboardOpenSelector)
    await page.evaluate(() => document.exitFullscreen())
    await page.waitForFunction(selector => !document.querySelector(selector), keyboardOpenSelector)
    assert.equal(await page.locator('.frontline-production-viewport').evaluate(el => getComputedStyle(el).display), 'contents')
  } finally {
    await browser.close()
  }
})
}
