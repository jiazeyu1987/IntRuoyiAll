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

assert.match(
  pqcHeader,
  /data-pqc-process-nav-card/,
  'PQC process context must expose a stable navigation selector.'
)
assert.match(
  pqcHeader,
  /data-pqc-process-previous[\s\S]*handleNavigatePqcProcess\(-1\)[\s\S]*上一工序/,
  'PQC toolbar must show a previous-process action wired to adjacent navigation.'
)
assert.match(
  pqcHeader,
  /data-pqc-process-next[\s\S]*handleNavigatePqcProcess\(1\)[\s\S]*下一工序/,
  'PQC toolbar must show a next-process action wired to adjacent navigation.'
)
assert.match(
  pqcHeader,
  /:disabled="isPqcProcessPreviousDisabled"/,
  'PQC previous process button must be disabled when no previous process exists or switching is blocked.'
)
assert.match(
  pqcHeader,
  /:disabled="isPqcProcessNextDisabled"/,
  'PQC next process button must be disabled when no next process exists or switching is blocked.'
)
assert.match(pqcHeader, /data-pqc-process-current[\s\S]*openPicker\('process'\)/)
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

console.log('PASS: frontline PQC process navigation buttons static contract')
