const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const panelPath = path.join(
  frontendRoot,
  'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'
)
const source = fs.readFileSync(panelPath, 'utf8').replace(/\r\n/g, '\n')

const extractFunctionBlock = (name) => {
  const start = source.indexOf('const ' + name + ' =')
  assert.ok(start >= 0, 'missing function: ' + name)
  const openIndex = source.indexOf('{', start)
  assert.ok(openIndex > start, 'missing function body: ' + name)
  let depth = 0
  for (let index = openIndex; index < source.length; index += 1) {
    const char = source[index]
    if (char === '{') depth += 1
    if (char === '}') {
      depth -= 1
      if (depth === 0) {
        return source.slice(openIndex + 1, index)
      }
    }
  }
  assert.fail('unterminated function: ' + name)
}

const pqcHeaderStart = source.indexOf('<header class="frontline-pqc-page-toolbar" data-pqc-page-toolbar>')
const pqcHeaderEnd = source.indexOf('</header>', pqcHeaderStart)
assert.ok(pqcHeaderStart >= 0 && pqcHeaderEnd > pqcHeaderStart, 'PQC standard page toolbar must exist.')
const pqcHeader = source.slice(pqcHeaderStart, pqcHeaderEnd)

// The list spans processes; navigation selects a task date / patrol round, then a row.
assert.match(pqcHeader, /data-pqc-daily-record[\s\S]*:disabled="pqcTaskSwitchBlocked"[\s\S]*@change="handlePqcBusinessDateChange"/)
assert.match(pqcHeader, /:model-value="selectedPqcPatrolRound"[\s\S]*:disabled="pqcTaskSwitchBlocked"[\s\S]*@change="selectPqcPatrolRound"/)
assert.match(source, /:data="pqcRouteInspectionRows"[\s\S]*data-pqc-row-signature/)
assert.match(source, /const activatePqcInspectionRow =[\s\S]*await handleSelectProcess\(process, false, row\)/)
assert.doesNotMatch(pqcHeader, /data-pqc-fullscreen-toggle|最大化/)

for (const requiredToken of [
  'const filteredPqcProcessOptions = computed',
  'const selectedPqcProcessIndex = computed',
  'const previousPqcProcess = computed',
  'const nextPqcProcess = computed',
  'const isPqcProcessNavigationBlocked = computed',
  'const isPqcProcessPreviousDisabled = computed',
  'const isPqcProcessNextDisabled = computed',
  'const handleNavigatePqcProcess = async'
]) {
  assert.ok(source.includes(requiredToken), 'missing PQC process navigation token: ' + requiredToken)
}

const navigateBlock = extractFunctionBlock('handleNavigatePqcProcess')
assert.match(
  navigateBlock,
  /const targetProcess = direction < 0[\s\S]*previousPqcProcess\.value[\s\S]*nextPqcProcess\.value/,
  'PQC navigation handler must choose the adjacent formal PQC process from computed neighbors.'
)
assert.match(
  navigateBlock,
  /if \(!targetProcess \|\| isPqcProcessNavigationBlocked\.value\) \{[\s\S]*return[\s\S]*\}/,
  'PQC navigation handler must not switch when there is no adjacent process or interaction is blocked.'
)
assert.match(
  navigateBlock,
  /await handleSelectProcess\(targetProcess\)/,
  'PQC navigation handler must reuse the formal process selection workflow.'
)
assert.doesNotMatch(
  navigateBlock,
  /deviceState\.selectedProcess\s*=/,
  'PQC navigation handler must not mutate selectedProcess directly.'
)
assert.match(
  source,
  /const selectedPqcProcessIndex = computed\(\(\) => \{[\s\S]*filteredPqcProcessOptions\.value\.findIndex/,
  'PQC process navigation must locate the current process in the selected-rule filtered process list.'
)
assert.match(
  source,
  /const previousPqcProcess = computed\(\(\) => \{[\s\S]*filteredPqcProcessOptions\.value\[selectedIndex - 1\]/,
  'PQC previous arrow must use the selected-rule filtered process list.'
)
assert.match(
  source,
  /const nextPqcProcess = computed\(\(\) => \{[\s\S]*filteredPqcProcessOptions\.value\[selectedIndex \+ 1\]/,
  'PQC next arrow must use the selected-rule filtered process list.'
)

console.log('PASS: frontline PQC date, round and row navigation static contract')
