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

assert.doesNotMatch(pageSource, /<el-tabs?\b|activeTab|handleTabChange|\.el-tabs__/)
assert.doesNotMatch(
  pageSource,
  /注册测试|触发每日任务|[bB]usinessTimeSimulation|simulateRegistrationCertificateBusinessTimeDailyRun|showSimulation/,
  '注册证首页不再提供注册测试或触发每日任务。'
)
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
