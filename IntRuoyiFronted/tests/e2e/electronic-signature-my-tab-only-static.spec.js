const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readText = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const pageSource = readText('src/views/signature-governance/index.vue')
const permissionSource = readText('src/store/modules/permission.ts')

const profile = readText('src/views/Profile/Index.vue')
const pane = readText('src/views/signature-governance/components/SignatureGovernanceMySignaturePane.vue')
const route = readText('src/router/modules/remaining.ts')
assert.match(profile, /name="signatureSettings" lazy>\s*<SignatureGovernanceMySignaturePane v-if="activeName === 'signatureSettings'" \/>/)
assert.equal((pane.match(/<SignatureCredentialSettings\s*\/>/g) || []).length, 1)
assert.match(pane, /data-testid="dcc-my-signature-image-actions"/)
assert.doesNotMatch(route, /path:\s*'my-signature'/)
assert.doesNotMatch(pageSource, /SignatureGovernanceMySignaturePane|'my-signature'/)
const hiddenShellStart = permissionSource.indexOf('const mergeHiddenStaticShellRoute =')
const hiddenShellEnd = permissionSource.indexOf('const mergeStaticRoutesWithDynamicRoutes', hiddenShellStart)
assert.notEqual(hiddenShellStart, -1, 'hidden shell merge function must exist')
assert.notEqual(hiddenShellEnd, -1, 'hidden shell merge function must be inspectable')
const hiddenShellSource = permissionSource.slice(hiddenShellStart, hiddenShellEnd)

assert.match(
  hiddenShellSource,
  /const appendUncoveredHiddenStaticChildren = !isSignatureGovernanceShellRoute\(staticRoute\)/,
  'signature-governance must not append unauthorized hidden static children for ordinary users'
)
assert.match(
  hiddenShellSource,
  /appendUncoveredHiddenStaticChildren\s*\?\s*hiddenStaticChildren/,
  'non-signature hidden shells must keep the existing hidden-child merge behavior'
)

console.log('PASS: profile owns personal signature settings')
