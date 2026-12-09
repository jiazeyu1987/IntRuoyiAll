const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '..', '..')
const pageSource = fs.readFileSync(
  path.join(repoRoot, 'src/views/mes/pro/scheduler-workbench/index.vue'),
  'utf8'
)

const settings = pageSource.slice(pageSource.indexOf('v-model="schedulerSettingsDialogVisible"'), pageSource.indexOf('</Dialog>'))
assert.equal((settings.match(/label-position="top"/g) || []).length, 3, '所有设置表单的标签应位于输入框上方，避免横向挤压。')
assert.doesNotMatch(settings, /label-width="0"/, '顶部标签不应继续使用零宽标签列。')
const labelRule = pageSource.match(/\.scheduler-workbench__settings-dialog :deep\(\.el-form-item__label\) \{[\s\S]*?\n\}/)
assert.ok(labelRule, '设置表单必须统一标签间距。')
assert.match(labelRule[0], /height:\s*auto/)
assert.match(labelRule[0], /margin-bottom:\s*8px/)
assert.match(pageSource, /grid-template-columns: repeat\(3, minmax\(0, 1fr\)\)/)
console.log('mes-scheduler-workbench-settings-label-overlap-static.spec.js passed')
