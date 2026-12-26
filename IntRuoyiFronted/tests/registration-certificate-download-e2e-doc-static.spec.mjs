import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd().endsWith('IntRuoyiFronted') ? join(process.cwd(), '..') : process.cwd()
const doc = readFileSync(
  join(root, 'e2e_test/registration/download/registration-certificate-download-e2e-acceptance.md'),
  'utf8'
)

// Keep assertion failures small. A regressed document may include credentials.
const requireRule = (pattern, reason) => assert.ok(pattern.test(doc), reason)
requireRule(/127\.0\.0\.1:8061\/mdm\/registration-certificate.*“12月测试”租户/, 'use the task tenant and local frontend')
requireRule(/仅通过 Playwright 操作真实前端页面.*禁止直接调用接口、读写数据库/, 'use only actual UI actions')
requireRule(/缺少合法账号.*BLOCKED.*禁止自行补权/, 'missing access must block the scenario')
requireRule(/注册部经理角色及审批权限/, 'direct manager downloads require the authorized role')
requireRule(/普通用户.*未获授权.*没有“单独下载”/, 'unauthorized users cannot download an original')
requireRule(/审批中不可重复申请，不可直接下载/, 'a pending request is not a grant')
requireRule(/当前租户、申请人、注册证和业务文件 ID/, 'scope the grant to the requester and selected business file')
requireRule(/未选文件不得自动获得授权/, 'unselected files must stay outside a grant')
requireRule(/可长期重复下载，无固定到期时间/, 'long-term grants are reusable')
requireRule(/每次.*校验授权和访问条件.*独立审计/, 'each delivery must be checked and audited')
requireRule(/授权撤销或不再满足访问条件.*禁止继续下载/, 'revoked or inaccessible files must not be delivered')
requireRule(/旧证查看授权与下载授权相互独立/, 'old-version access is not a download grant')
requireRule(/非注册部普通用户不得申请或下载该过期材料/, 'expired materials require department eligibility')
requireRule(/上传原文件名.*originalName.*保留扩展名/, 'preserve the original filename and extension')
requireRule(/原名缺失或包含非法路径字符.*拒绝交付/, 'reject invalid filenames')
requireRule(/download\.suggestedFilename\(\).*download\.saveAs\(\).*文件非空/, 'verify a real saved download')
requireRule(/同名文件分目录保存.*未选文件.*不得交付部分压缩包/, 'ZIP delivery must be complete and scoped')
requireRule(/对应快照的三份材料均有权下载时才能合并/, 'check all three FDA grants before merging')

for (const rule of [
  /(?:24\s*小时|二十四小时|[13]\s*天|三天|授权截止时间)/,
  /项目代码_注册证批准日期|下载授权审批通过日期|批准日期与 E2E-4 记录的审批通过日期一致/,
  /(?:追加|拼接).*?`(?:变更文件|已失效)`/,
  /芋道源码|int_main|:8081\b|:48081\b|允许.*补齐|已授权调整.*权限|只读 API|只读 DB/,
  /(?:账号|用户名|密码|口令)\s*[:：=]\s*\S|(?:注册部经理 B|普通用户 C)\s*`[a-z\d_-]+`/i
]) {
  assert.ok(!rule.test(doc), 'obsolete or unsafe download guidance: ' + rule)
}

console.log('PASS: registration download acceptance uses scoped long-term grants and original filenames')
