const assert = require('node:assert/strict')
const { element, declaration, assertStyle } = require('./frontline-production-panel.cjs')

const deviceSection = element('frontline-production-device-param')

assert.match(
  deviceSection,
  /class="device-param-label"[\s\S]*class="device-param-name"[\s\S]*parameter\.parameterName \|\| parameter\.parameterCode/,
  'device parameter label must keep a dedicated name line driven by the formal parameter name/code.'
)
assert.match(
  deviceSection,
  /data-frontline-device-parameter-range[\s\S]*formatProductionParameterTargetRange\(parameter\)/,
  'numeric device parameters with formal limits must render their target range under the name.'
)
assert.match(
  deviceSection,
  /v-if="!isTextStandardParameter\(parameter\) && formatProductionParameterTargetRange\(parameter\)"/,
  'target range must only appear for non-text parameters with formal lower or upper limits.'
)

const formatterBlock = declaration('formatProductionParameterTargetRange')
assert.match(
  formatterBlock,
  /toFiniteProductionParameterNumber\(parameter\.lowerLimit\)[\s\S]*toFiniteProductionParameterNumber\(parameter\.upperLimit\)/,
  'target range formatter must derive display values from formal lowerLimit and upperLimit.'
)
assert.match(
  formatterBlock,
  /lowerLimit === undefined && upperLimit === undefined[\s\S]*return undefined/,
  'target range formatter must not render a placeholder when both formal limits are missing.'
)
for (const token of ['目标范围：', '≥', '≤', 'parameter.unit']) {
  assert.ok(formatterBlock.includes(token), `target range formatter must include ${token}`)
}

const row = '.frontline-production-device-param'
assertStyle(row + ' .device-param-label', {
  display: 'flex',
  'flex-direction': 'column',
  'overflow-wrap': 'anywhere',
  'min-width': '0'
})
assertStyle(row + ' .device-param-name', { display: 'block', 'min-width': '0' })
assertStyle(row + ' .device-param-range', { display: 'block', 'line-height': '1.15' })
assertStyle('.frontline-production-device-current ' + row + ' .device-param-range', {
  'font-size': '12px'
})
