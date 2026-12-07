const fs = require('fs')
const path = require('path')
const assert = require('assert')

const repoRoot = path.resolve(__dirname, '..', '..')
const pageSource = fs.readFileSync(
  path.join(repoRoot, 'src/views/mes/pro/scheduler-workbench/index.vue'),
  'utf8'
)
const apiSource = fs.readFileSync(
  path.join(repoRoot, 'src/api/mes/pro/schedulerWorkbench/index.ts'),
  'utf8'
)

for (const label of [
  '自动重排时间',
  '优先级',
  '开始日期',
  '产能口径',
]) {
  assert(pageSource.includes(label), `排产员工作台必须显示 ${label}`)
}

for (const token of [
  'policySettingsForm.nightlyReplanTime',
  'policySettingsForm.priorityRule',
  'policySettingsForm.manualReplanStartOffsetDays',
  'policySettingsForm.manualReplanRuntimeCapacityBasis',
]) {
  assert(pageSource.includes(token), `排产员工作台策略表单缺少 ${token}`)
}

assert(
  apiSource.includes('/mes/pro/scheduler-workbench/policy-settings') &&
    apiSource.includes('getPolicySettings') &&
    apiSource.includes('savePolicySettings'),
  '排产员工作台 API 必须提供策略设置读写接口。'
)

console.log('mes-scheduler-workbench-policy-settings-static.spec.js passed')
