const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '..', '..')
const pageSource = fs.readFileSync(
  path.join(repoRoot, 'src/views/mes/pro/scheduler-workbench/index.vue'),
  'utf8'
).replace(/\r\n/g, '\n')
const packageJson = JSON.parse(fs.readFileSync(path.join(repoRoot, 'package.json'), 'utf8'))

assert.equal(
  packageJson.scripts?.['e2e:mes:scheduler-workbench-policy-refresh:static'],
  'node tests/e2e/scheduler-workbench-policy-refresh-static.spec.js',
  'package.json must expose the scheduler workbench policy refresh static gate'
)

const savePolicyMatch = pageSource.match(
  /const saveSchedulerSettings = async \(\) => \{[\s\S]*?\n\}/
)
assert.ok(savePolicyMatch, 'saveSchedulerSettings function must exist')
const savePolicySource = savePolicyMatch[0]

assert.ok(
  savePolicySource.includes('await SchedulerWorkbenchApi.saveSettings({'),
  'savePolicySettings must continue saving through the formal scheduler workbench policy API'
)
assert.ok(
  savePolicySource.includes('await loadSummary()\n    await loadProcessWipStatistics()'),
  'savePolicySettings must refresh summary and process WIP after saving policy settings'
)
assert.ok(
  savePolicySource.indexOf('await loadSummary()\n    await loadProcessWipStatistics()') >
    savePolicySource.indexOf('await SchedulerWorkbenchApi.saveSettings({'),
  'refresh must happen after policy settings are saved'
)

console.log('PASS: scheduler workbench policy save refreshes visible capacity outputs')
