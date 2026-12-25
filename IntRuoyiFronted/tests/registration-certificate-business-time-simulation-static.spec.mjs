import fs from 'node:fs'
import path from 'node:path'
import assert from 'node:assert/strict'

const repoRoot = process.cwd()
const pagePath = path.resolve(
  repoRoot,
  'src/views/dcc/registration-certificate/index/index.vue'
)
const apiPath = path.resolve(repoRoot, 'src/api/dcc/registrationCertificate/index.ts')

const pageSource = fs.readFileSync(pagePath, 'utf8')
const apiSource = fs.readFileSync(apiPath, 'utf8')

const testTabMatch = pageSource.match(
  /<el-tab-pane\b(?=[^>]*\bname="test")(?=[^>]*\blabel="注册测试")(?=[^>]*\bv-if="canRunRegistrationCertificateBusinessTimeSimulation")[^>]*>([\s\S]*?)<\/el-tab-pane>/
)
assert.ok(testTabMatch, '注册测试页签须受业务时间操作权限控制。')
assert.match(
  pageSource,
  /const canRunRegistrationCertificateBusinessTimeSimulation = computed\(\(\) =>\s*checkPermi\(\['dcc:registration-certificate:config:update'\]\)\s*\)/
)

const testTab = testTabMatch[1]
assert.match(testTab, /data-testid="registration-certificate-test-tab"/)
assert.match(testTab, /data-testid="registration-certificate-business-date"/)
assert.match(testTab, /data-testid="registration-certificate-simulate-daily-run"/)
assert.match(testTab, /<el-date-picker[\s\S]*type="date"[\s\S]*value-format="YYYY-MM-DD"/)
assert.match(testTab, /<el-button\b[^>]*:disabled="!businessTimeSimulationDate"[^>]*@click="runBusinessTimeSimulation"[^>]*>\s*触发每日任务\s*<\/el-button>/)
assert.match(testTab, /当前租户所有符合条件的注册证/)
assert.match(testTab, /businessTimeSimulationResult/)
assert.equal(
  (testTab.match(/<el-date-picker/g) || []).length,
  1,
  '注册测试页签只能有一个日期选择控件。'
)
assert.equal(
  (testTab.match(/<el-button/g) || []).length,
  1,
  '注册测试页签只能有一个模拟按钮。'
)
assert.equal(
  (testTab.match(/<el-input|<el-select|<el-upload/g) || []).length,
  0,
  '注册测试页签不得加入额外输入、下拉或上传控件。'
)

const handler = pageSource.match(/const runBusinessTimeSimulation = async \(\) => \{([\s\S]*?)\r?\n\}/)?.[1]
assert.ok(handler)
assert.match(handler, /if \(!businessTimeSimulationDate\.value\)\s*\{[^}]*return/)
assert.match(
  handler,
  /await ElMessageBox\.confirm\([\s\S]*?if \(action === 'cancel' \|\| action === 'close'\) return\s+throw action[\s\S]*?await simulateRegistrationCertificateBusinessTimeDailyRun\(\{\s*businessDate: businessTimeSimulationDate\.value\s*\}\)/,
  '每日任务须经确认，取消和关闭均须停止。'
)
assert.equal(handler.match(/simulateRegistrationCertificateBusinessTimeDailyRun\(/g)?.length, 1)
assert.match(
  apiSource,
  /export const simulateRegistrationCertificateBusinessTimeDailyRun = async \([^)]*\) => \{\s*return await request\.post<[^>]+>\(\{\s*url:\s*'\/dcc\/registration-certificates\/business-time\/simulate-daily-run',\s*data\s*\}\)/,
  '业务日期通过正式 POST 路由提交。'
)

const controller = fs.readFileSync(
  path.resolve(repoRoot, '../IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/businesstime/DccRegistrationCertificateBusinessTimeSimulationController.java'),
  'utf8'
)
assert.match(controller, /@RequestMapping\("\/dcc\/registration-certificates\/business-time"\)/)
assert.match(controller, /@PostMapping\("\/simulate-daily-run"\)[^{}]*@PreAuthorize\("@ss\.hasPermission\('dcc:registration-certificate:config:update'\)"\)[^{}]*simulateDailyRun\(/)
assert.match(controller, /simulateMorningRun\(\s*TenantContextHolder\.getRequiredTenantId\(\), reqVO\.getBusinessDate\(\)\)/)

console.log('registration certificate business time simulation static contract: PASS')
