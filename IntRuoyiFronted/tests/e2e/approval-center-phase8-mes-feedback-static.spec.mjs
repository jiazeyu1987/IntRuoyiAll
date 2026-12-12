import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import assert from 'node:assert/strict'

const root = resolve(process.cwd())
const api = readFileSync(resolve(root, 'src/api/approval-center/index.ts'), 'utf8')
const page = readFileSync(resolve(root, 'src/views/approval-center/index.vue'), 'utf8')
const feedbackPage = readFileSync(resolve(root, 'src/views/mes/pro/feedback/index.vue'), 'utf8')

assert.match(api, /ApprovalModuleCode[\s\S]*'MES_FEEDBACK'/,
  'approval center API type must include MES_FEEDBACK module code')
const supportedModules = page.match(/const supportedModuleCodes[^=]*=\s*\[([^\]]*)\]/)?.[1]
assert.ok(supportedModules, 'approval center must declare supported route modules')
assert.doesNotMatch(supportedModules, /MES_FEEDBACK/,
  'ordinary feedback must not be accepted as an approval center route module')
const workbench = readFileSync(resolve(root, 'src/workbench-sources/mes/registration.ts'), 'utf8')
assert.doesNotMatch(workbench, /sourceId:\s*['"](?:MES_FEEDBACK|MES_PRO_FEEDBACK)['"]/,
  'ordinary feedback must not be registered as a workbench source')
assert.match(page, /row\.detailRoute/,
  'approval center must keep module formal detail route handoff')
assert.match(feedbackPage, /route\.query\.feedbackId/,
  'MES feedback formal page must support feedbackId query from unified approval center')
assert.doesNotMatch(page, /ProFeedbackApi\.approveFeedback|approveFeedback\(/,
  'approval center must not execute MES feedback approval actions')

console.log('ordinary feedback approval-center and workbench exclusion contract passed')
