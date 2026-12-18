const assert = require('node:assert/strict')
const { element, declaration, assertStyle } = require('./frontline-production-panel.cjs')

const stage = '.frontline-production-stage '
const top = element('frontline-production-top-actions')
assert.ok(top.includes(element('frontline-production-fullscreen-toggle')))
assertStyle(stage + '.frontline-production-fullscreen-toggle', { 'white-space': 'nowrap' })
assertStyle(stage + '.frontline-production-top-actions > button', {
  'font-size': 'clamp(16px, 1.04vw, 20px)'
})
const scale = declaration('productionStageStyle')
assert.match(scale, /const scale = productionViewportScale\.value/)
for (const [action, size] of [
  ['reset', 30],
  ['submit', 36]
]) {
  const variable = `--frontline-production-${action}-font-size`
  assert.ok(
    scale.includes(`'${variable}': \`\${${size} / scale}px\``),
    `${action} must compensate for viewport scale`
  )
  assertStyle(stage + `.frontline-production-${action}-button`, {
    'font-size': `var(${variable}, ${size}px)`,
    'white-space': 'nowrap'
  })
}
