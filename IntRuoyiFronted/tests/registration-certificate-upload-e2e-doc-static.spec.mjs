import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd().endsWith('IntRuoyiFronted') ? join(process.cwd(), '..') : process.cwd()
const doc = readFileSync(
  join(root, 'e2e_test/registration/upload/registration-certificate-upload-e2e-acceptance.md'),
  'utf8'
)

assert.ok(
  /上传人字段按系统用户真实姓名展示/.test(doc),
  'upload E2E doc must verify the uploader by the displayed real name'
)
assert.ok(
  /页面中的用户字段优先按真实姓名展示.*不能用账号字符串代替姓名断言/.test(doc),
  'the login account must not be used to assert the visible name'
)
assert.ok(
  !/本账号当前预期显示为|上传人显示\s*`|登录身份标签为\s*`/.test(doc),
  'upload E2E doc must not hard-code personal identities'
)

console.log('PASS: registration certificate upload E2E doc treats visible real names as correct')
