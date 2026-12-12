import assert from 'node:assert/strict'
import fs from 'node:fs'

const loginForm = fs.readFileSync('src/views/Login/components/LoginForm.vue', 'utf8')
const profile = fs.readFileSync('src/views/Profile/Index.vue', 'utf8')
const types = fs.readFileSync('src/api/login/types.ts', 'utf8')
const loginApi = fs.readFileSync('src/api/login/index.ts', 'utf8')

assert.match(types, /passwordChangeRequired\?: boolean/)
assert.match(loginForm, /code === 1002000011 \|\| code === 1002000009/)
assert.match(loginForm, /isPasswordChangeRequiredError\(error\)[\s\S]*passwordChangeRequired\.value = true/)
assert.match(loginForm, /data-testid="required-password-change-form"/)
assert.match(loginForm, /await LoginApi\.changePasswordBeforeLogin\([\s\S]*await completeLogin\(changedLoginForm, tenantId\)/)
assert.match(loginApi, /url: '\/system\/auth\/change-password-before-login'[\s\S]*isToken: false/)
// Account/password login now changes an expired password before creating a
// session. Existing authenticated reset-password links still open the profile tab.
assert.match(profile, /route\.query\.tab === 'resetPwd'/)

console.log('forced password change login contract: PASS')
