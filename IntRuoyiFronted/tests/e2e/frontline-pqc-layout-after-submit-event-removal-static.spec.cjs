const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const source = fs
  .readFileSync(path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
  .replace(/\r\n/g, '\n')
const template = source.slice(0, source.indexOf('<script'))
const style = source.slice(source.indexOf('<style'))

const mainStart = template.indexOf('<main class="frontline-operator-main is-pqc frontline-pqc-admin-layout">')
const mainEnd = template.indexOf('\n      </main>', mainStart)
assert.ok(mainStart >= 0 && mainEnd > mainStart, 'PQC table layout block must exist.')
const mainTemplate = template.slice(mainStart, mainEnd)

assert.doesNotMatch(
  template,
  /data-pqc-production-submit-select|<span>生产提交事件<\/span>|frontline-pqc-submit-receipt/,
  'Deleted production-submit-event UI must stay removed from the PQC operator.'
)
assert.match(template, /data-pqc-daily-record[\s\S]*:model-value="selectedPqcBusinessDate"/)
assert.match(template, /data-pqc-append-inspection[\s\S]*openPqcAppendDialog[\s\S]*data-pqc-confirm-append/)
assert.match(template, /data-pqc-batch-signature-submit[\s\S]*handlePqcBatchSignatureAction/)
assert.match(mainTemplate, /data-pqc-inspection-item-table[\s\S]*PQC_INSPECTION_RULE_LABELS\[row.ruleKey\][\s\S]*data-pqc-inspection-entry[\s\S]*data-pqc-row-signature/)

assert.match(
  style,
  /\.frontline-operator-screen\.is-pqc \.frontline-operator-main\.is-pqc\.frontline-pqc-admin-layout\s*\{[\s\S]*grid-template-columns:\s*minmax\(0,\s*1fr\)/,
  'PQC panels must use the full-width standard page flow.'
)
assert.match(style, /\.frontline-pqc-admin-layout :deep\(\.el-table\)[\s\S]*font-size:\s*14px/)
assert.match(style, /\.frontline-pqc-admin-layout \.frontline-work-panel[\s\S]*border:\s*1px solid var\(--el-border-color\)/)
assert.match(style, /\.frontline-operator-panel\.is-pqc-mode\s*\{[\s\S]*background:\s*#f5f7fa/)

console.log('PASS: PQC daily tasks and inspection entries share one route inspection table')
