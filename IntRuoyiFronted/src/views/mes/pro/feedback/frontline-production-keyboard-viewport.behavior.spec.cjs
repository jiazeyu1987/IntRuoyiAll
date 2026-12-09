const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const start = source.indexOf('const isProductionKeyboardInput =')
const end = source.indexOf('const scheduleProductionViewportScaleUpdate =', start)
assert.ok(start >= 0 && end > start)
const code = ts.transpileModule(source.slice(start, end) +
  '\nreturn { lockProductionViewportForKeyboard, updateProductionViewportScale }',
  { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText

function page({ touch = true, fullscreen = true, visualViewport = true, mode = 'production' } = {}) {
  class HTMLElement {}
  class HTMLInputElement extends HTMLElement { type = 'number'; readOnly = false; disabled = false }
  class HTMLTextAreaElement extends HTMLElement {}
  const input = new HTMLInputElement()
  const document = { activeElement: input }
  const window = { innerWidth: 1280, innerHeight: 800,
    visualViewport: visualViewport ? { height: 800 } : null }
  const locked = { value: undefined }
  const full = { value: fullscreen }
  const scale = { value: 0.7 }
  let measured = 0
  let scheduled = 0
  let panelHeight = 800
  const callbacks = []
  const functions = new Function('HTMLElement', 'HTMLInputElement', 'HTMLTextAreaElement',
    'document', 'window', 'navigator', 'isProductionFullscreen', 'isPqcFullscreen', 'productionKeyboardViewport',
    'frontlinePanelRef', 'productionViewportScale', 'resolveProductionViewportScale', 'nextTick',
    'scheduleProductionViewportScaleUpdate', code)(
    HTMLElement, HTMLInputElement, HTMLTextAreaElement, document, window,
    { maxTouchPoints: touch ? 5 : 0 }, mode === 'production' ? full : { value: false },
    mode === 'pqc' ? full : { value: false }, locked,
    { value: { getBoundingClientRect: () => ({ height: panelHeight }), contains: el => el === input } },
    scale, () => { measured++; return 0.5 }, callback => callbacks.push(callback), () => scheduled++)
  return { ...functions, input, document, window, locked, full, scale, callbacks,
    get measured() { return measured }, get scheduled() { return scheduled },
    set panelHeight(value) { panelHeight = value } }
}

for (const mode of ['production', 'pqc']) {
test(`${mode}: keyboard opening, closing and repeated focus keep the original canvas size`, () => {
  const p = page({ mode })
  p.lockProductionViewportForKeyboard({ target: p.input })
  assert.equal(p.locked.value.panelHeight, 800)
  p.window.innerHeight = 430
  p.window.visualViewport.height = 430
  p.panelHeight = 430
  p.updateProductionViewportScale()
  p.lockProductionViewportForKeyboard({ target: p.input })
  assert.equal(p.locked.value.panelHeight, 800)
  assert.equal(p.scale.value, 0.7)
  assert.equal(p.measured, 0)
  p.window.innerHeight = 800
  p.window.visualViewport.height = 800
  p.updateProductionViewportScale() // The keyboard can close while input stays focused.
  assert.equal(p.scale.value, 0.7)
  assert.equal(p.measured, 0)
})

test(`${mode}: blur waits for both keyboard viewport animations before restoring measurement`, () => {
  const p = page({ mode })
  p.lockProductionViewportForKeyboard({ target: p.input })
  p.document.activeElement = null
  p.window.innerHeight = 430
  p.window.visualViewport.height = 430
  p.updateProductionViewportScale()
  assert.ok(p.locked.value)
  p.window.innerHeight = 800
  p.updateProductionViewportScale()
  assert.ok(p.locked.value)
  p.window.visualViewport.height = 800
  p.updateProductionViewportScale()
  assert.equal(p.locked.value, undefined)
  assert.equal(p.measured, 0, 'must wait for Vue to remove the fixed panel height')
  p.callbacks.shift()()
  assert.equal(p.scheduled, 1)
  p.updateProductionViewportScale()
  assert.equal(p.measured, 1)
})

test(`${mode}: orientation changes and exiting fullscreen release the fixed viewport`, () => {
  for (const change of [p => { p.window.innerWidth = 800 }, p => { p.full.value = false }]) {
    const p = page({ mode })
    p.lockProductionViewportForKeyboard({ target: p.input })
    change(p)
    p.updateProductionViewportScale()
    assert.equal(p.locked.value, undefined)
    assert.equal(p.callbacks.length, 1)
  }
})

test(`${mode}: desktop, non-fullscreen and readonly fields keep the existing layout behavior`, () => {
  for (const options of [{ touch: false }, { fullscreen: false }, { readonly: true }]) {
    const p = page({ ...options, mode })
    p.input.readOnly = Boolean(options.readonly)
    p.lockProductionViewportForKeyboard({ target: p.input })
    p.updateProductionViewportScale()
    assert.equal(p.locked.value, undefined)
    assert.equal(p.measured, 1)
  }
})

test(`${mode}: window resize events preserve the keyboard lock without a visual viewport API`, () => {
  const p = page({ visualViewport: false, mode })
  p.lockProductionViewportForKeyboard({ target: p.input })
  p.window.innerHeight = 430
  p.document.activeElement = null
  p.updateProductionViewportScale()
  assert.ok(p.locked.value)
  p.window.innerHeight = 800
  p.updateProductionViewportScale()
  assert.equal(p.locked.value, undefined)
})
}

test('panel height and focus/resize listeners are connected and cleaned up', () => {
  assert.match(panel, /:style="productionKeyboardPanelStyle"/)
  assert.match(panel, /@focusin="lockProductionViewportForKeyboard"/)
  assert.match(panel, /@focusout="scheduleProductionViewportScaleUpdate"/)
  assert.match(source, /height: `\$\{productionKeyboardViewport.value.panelHeight\}px`/)
  assert.ok(source.includes("window.visualViewport?.addEventListener('resize', scheduleProductionViewportScaleUpdate)"))
  assert.ok(source.includes("window.visualViewport?.removeEventListener('resize', scheduleProductionViewportScaleUpdate)"))
})
