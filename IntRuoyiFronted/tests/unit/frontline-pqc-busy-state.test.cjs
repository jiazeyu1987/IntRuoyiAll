const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { computed, reactive, ref } = require('vue')

const source = fs.readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
const names = ['isPqcInteractionPending', 'isPqcWorkspaceLocked', 'isPqcNavigationUnavailable',
  'isPqcProcessNavigationBlocked', 'isPqcProcessPreviousDisabled', 'isPqcProcessNextDisabled']
const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') +
  `\nreturn {${names.join(',')}}`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function harness() {
  const deps = { pqcPatrolQuantitySavingKeys: reactive(new Set()), activeOrderSelectionLoading: ref(false), pqcPostSubmitRefreshing: ref(false), computed, isPqcMode: ref(true), frontlineInitializing: ref(false),
    pqcCheckingProcess: ref(false), pqcSamplingPreviewPending: ref(false), pqcPatrolRoundCreating: ref(false), payloadLoading: ref(false),
    pqcSignatureDialogVisible: ref(false), pqcSubmitResultUncertain: ref(false),
    previousPqcProcess: ref({ id: 1 }), nextPqcProcess: ref({ id: 3 }),
    deviceState: reactive({ loadingActiveOrders: false, loadingProcesses: false,
      loadingEmployees: false, loadingTemplate: false }) }
  return { ...deps, ...new Function(...Object.keys(deps), code)(...Object.values(deps)) }
}

for (const flag of ['frontlineInitializing', 'pqcCheckingProcess', 'pqcSamplingPreviewPending', 'pqcPatrolRoundCreating', 'payloadLoading',
  'activeOrderSelectionLoading', 'loadingActiveOrders', 'loadingProcesses', 'loadingEmployees', 'loadingTemplate']) {
  test(`${flag}: blocks navigation during waiting without dimming available arrows`, () => {
    const h = harness()
    const set = value => flag in h ? h[flag].value = value : h.deviceState[flag] = value
    set(true)
    assert.equal(h.isPqcInteractionPending.value, true)
    assert.equal(h.isPqcWorkspaceLocked.value, true)
    assert.equal(h.isPqcProcessNavigationBlocked.value, true)
    assert.equal(h.isPqcProcessPreviousDisabled.value, false)
    assert.equal(h.isPqcProcessNextDisabled.value, false)
    set(false)
    assert.equal(h.isPqcWorkspaceLocked.value, false)
    assert.equal(h.isPqcProcessNavigationBlocked.value, false)
  })
}

test('opening a signature dialog locks the background without reporting a pending request', () => {
  const h = harness()
  h.pqcSignatureDialogVisible.value = true
  assert.equal(h.isPqcInteractionPending.value, false)
  assert.equal(h.isPqcWorkspaceLocked.value, true)
  assert.equal(h.isPqcProcessNavigationBlocked.value, true)
  assert.equal(h.isPqcProcessNextDisabled.value, false)
})

test('missing adjacent processes and uncertain submissions retain their disabled appearance', () => {
  const h = harness()
  h.previousPqcProcess.value = undefined
  assert.equal(h.isPqcProcessPreviousDisabled.value, true)
  assert.equal(h.isPqcProcessNextDisabled.value, false)
  h.payloadLoading.value = true
  assert.equal(h.isPqcProcessPreviousDisabled.value, true)
  h.pqcSubmitResultUncertain.value = true
  assert.equal(h.isPqcNavigationUnavailable.value, true)
  assert.equal(h.isPqcProcessNextDisabled.value, true)
})

test('patrol quantity writes lock the workspace until the last item is saved', () => {
  const h = harness()
  h.pqcPatrolQuantitySavingKeys.add('item1').add('item2')
  assert.equal(h.isPqcWorkspaceLocked.value, true)
  h.pqcPatrolQuantitySavingKeys.delete('item1')
  assert.equal(h.isPqcWorkspaceLocked.value, true)
  h.pqcPatrolQuantitySavingKeys.delete('item2')
  assert.equal(h.isPqcWorkspaceLocked.value, false)
})

test('order controls keep their appearance during process loading while the workspace blocks input', () => {
  const { parse } = require('vue/compiler-sfc')
  const template = parse(source).descriptor.template.ast
  function binding(node, matches, name) {
    if (matches(node)) return node.props.find(p => p.name === 'bind' && p.arg?.content === name)?.exp.content
    for (const child of node.children || []) {
      const found = binding(child, matches, name)
      if (found) return found
    }
  }
  const disabled = new Function('isPqcNavigationUnavailable', 'deviceState',
    `return ${binding(template, node => node.props?.some(p => p.name === 'data-pqc-order-summary-card'), 'disabled')}`)
  const inert = new Function('isPqcWorkspaceLocked',
    `return ${binding(template, node => node.props?.some(p => p.name === 'class' &&
      p.value?.content === 'frontline-pqc-workspace'), 'inert')}`)
  const h = harness()
  h.deviceState.selectedActiveOrder = { activeOrderId: 7 }
  for (const loading of ['loadingEmployees', 'loadingTemplate']) {
    for (const pending of [false, true, false]) {
      h.deviceState[loading] = pending
      assert.equal(disabled(h.isPqcNavigationUnavailable.value, h.deviceState), false)
      assert.equal(inert(h.isPqcWorkspaceLocked.value), pending || undefined)
    }
  }
  h.deviceState.selectedActiveOrder = undefined
  assert.equal(disabled(h.isPqcNavigationUnavailable.value, h.deviceState), false)
  h.deviceState.selectedActiveOrder = { activeOrderId: 7 }
  h.pqcSubmitResultUncertain.value = true
  assert.equal(disabled(h.isPqcNavigationUnavailable.value, h.deviceState), true)
})

test('post-submit background work does not lock context', () => {
  const h = harness()
  // Background errors are informational and cannot prevent the next operation.
  h.pqcPostSubmitSyncError = ref('后台核验失败')
  assert.equal(h.isPqcWorkspaceLocked.value, false)
  assert.equal(h.isPqcProcessNavigationBlocked.value, false)
  h.pqcPostSubmitSyncError.value = ''
  assert.equal(h.isPqcWorkspaceLocked.value, false)
})
