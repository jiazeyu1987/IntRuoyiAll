const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { stripTypeScriptTypes } = require('node:module')
const { runInNewContext } = require('node:vm')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const source = fs.readFileSync(filename, 'utf8').replace(/\r\n/g, '\n')
const { descriptor, errors } = parse(source, { filename })
assert.deepEqual(errors, [])
const script = compileScript(descriptor, { id: 'pqc-combined-facts' })
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename,
  id: 'pqc-combined-facts', compilerOptions: { bindingMetadata: script.bindings } }).errors, [])

assert.match(descriptor.template.content, /data-pqc-facts-button\s+:disabled="!row.taskOption \|\| isPqcNavigationUnavailable"\s+@click="openPqcInspectionRowFacts\(row\)"/)
const methodColumn = descriptor.template.content.match(/<el-table-column label="检验方法 \/ 标准"[\s\S]*?<\/el-table-column>/)?.[0]
assert.ok(methodColumn?.includes('data-pqc-facts-button'))
assert.doesNotMatch(methodColumn, /el-tooltip|show-overflow-tooltip|\btitle=|@mouseenter/)
assert.doesNotMatch(descriptor.template.content, /data-pqc-standard-button|data-pqc-method-button/)
assert.equal((descriptor.template.content.match(/data-pqc-facts-dialog\s/g) || []).length, 1)
const dialog = source.slice(source.indexOf('v-if="activePqcFactsItem"'), source.indexOf('<main class="frontline-operator-main is-pqc'))
for (const token of ['role="dialog"', 'aria-labelledby="pqc-facts-dialog-title"',
  'activePqcFactsItem.standardText', 'formatPqcMethodSummary(activePqcFactsItem)',
  'activePqcFactsItem.samplingPlanText', 'activePqcFactsItem.inspectionTool',
  '@click.self="closePqcFactsDialog"', 'aria-label="关闭方法和标准弹框"']) {
  assert.ok(dialog.includes(token), `combined facts must retain ${token}`)
}
assert.ok(source.indexOf('data-pqc-facts-dialog') > source.indexOf('data-pqc-fullscreen-root'))

const failures = []
const runtime = {
  activePqcFacts: { value: undefined },
  mapPqcInspectionItem: item => ({ ...item, key: item.itemCode }),
  showFrontlineError: error => failures.push(String(error))
}
const start = source.indexOf('const requirePqcInspectionDisplayFields = (')
const end = source.indexOf('const applyPqcTaskSnapshotToDraft = (', start)
runInNewContext(stripTypeScriptTypes(source.slice(start, end)) + '\nglobalThis.open = openPqcInspectionRowFacts; globalThis.close = closePqcFactsDialog', runtime)
for (const taskStatus of ['PENDING', 'SUBMITTED', 'CONFIRMED']) {
  const snapshot = { itemCode: 'appearance', standardText: `标准-${taskStatus}`, inspectionTool: '目测', samplingPlanText: '全检' }
  const row = { item: { key: 'appearance' }, process: { regulationCode: ` QA-${taskStatus} ` },
    taskOption: { taskStatus, inspectionItems: [{ itemCode: 'other' }, snapshot] } }
  runtime.open(row)
  assert.equal(runtime.activePqcFacts.value.item.standardText, snapshot.standardText)
  assert.equal(runtime.activePqcFacts.value.regulationCode, `QA-${taskStatus}`)
  runtime.close()
  assert.equal(runtime.activePqcFacts.value, undefined)
}
assert.deepEqual(failures, [])
const invalid = { item: { key: 'missing' }, taskOption: { inspectionItems: [] } }
runtime.open(invalid)
assert.equal(runtime.activePqcFacts.value, undefined)
assert.match(failures[0], /不在当前QA规程快照中/)
invalid.taskOption.inspectionItems.push({ itemCode: 'missing' })
runtime.open(invalid)
assert.equal(runtime.activePqcFacts.value, undefined)
assert.match(failures[1], /缺少正式检验器具及设备、抽样方案/)
console.log('PASS: combined PQC facts entry, formal contents, close and error paths')
