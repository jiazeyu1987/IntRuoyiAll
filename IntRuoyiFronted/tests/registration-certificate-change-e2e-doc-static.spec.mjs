import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../../', import.meta.url))
const docs = [
  ['change', 'e2e_test/registration/biangeng/registration-certificate-change-e2e-acceptance.md'],
  ['qa change', 'docs/qa/registration-certificate-change-e2e-acceptance.md'],
  ['upload', 'e2e_test/registration/upload/registration-certificate-upload-e2e-acceptance.md']
]

for (const [name, path] of docs) {
  const text = readFileSync(join(root, path), 'utf8')
  const check = (pattern, rule) => assert.ok(pattern.test(text), name + ': ' + rule)
  const reject = (pattern, rule) => assert.ok(!pattern.test(text), name + ': ' + rule)

  check(/12月测试/, 'use the task tenant')
  check(/仅用 Playwright 操作真实前端/, 'use the real UI')
  check(/缺少合法账号.*BLOCKED/, 'report missing access')
  reject(/芋道源码|密码|补齐权限|最小化补齐|已授权调整|分配注册部经理角色/, 'no credentials or permission setup')
  check(/新建和修改正式提交前必须选择有效的系统项目代码/, 'require a project for writes')
  if (name !== 'upload') {
    check(/点击“修改”/, 'enter through the unified modify action')
    reject(/点击“变更”|“变更”入口/, 'no separate change entry')
  }
  check(/历史文件缺少项目代码时仍可申请下载.*审批摘要中的项目代码可以为空/, 'allow read-only historical downloads')
  check(/仅限申请人本人和获批文件.*长期重复下载.*每次下载.*独立审计/, 'scope and audit repeat downloads')
  check(/授权撤销或不再满足访问条件后禁止下载/, 'respect revocation and access changes')
  check(/单件下载保留上传原文件名/, 'preserve the original filename')
  reject(/(?:24|72)\s*小时|3\s*天|三天|有效截止时间|空项目代码段/, 'remove stale expiry and naming rules')
}

console.log('PASS: registration certificate change/upload E2E docs verify project and download rules')
