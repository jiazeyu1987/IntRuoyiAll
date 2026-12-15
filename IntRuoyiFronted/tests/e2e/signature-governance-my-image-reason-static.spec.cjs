const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '..', '..')
const source = fs.readFileSync(
  path.join(repoRoot, 'src/views/signature-governance/components/SignatureGovernanceMySignaturePane.vue'),
  'utf8'
)

assert.doesNotMatch(source, /签名图片变更原因|dcc-my-signature-image-reason|signatureImageReason/)

const extractHandler = (name, nextName) => {
  const start = source.indexOf(`const ${name} = async`)
  const end = source.indexOf(`const ${nextName} = async`, start + 1)
  assert.notEqual(start, -1, `${name} handler must exist`)
  assert.notEqual(end, -1, `${nextName} boundary must exist`)
  return source.slice(start, end)
}

const uploadHandler = extractHandler(
  'handleSignatureImageFileChange',
  'handleEnableSignatureImage'
)
assert.doesNotMatch(uploadHandler, /getRequiredSignatureImageReason|reason/)
assert.match(uploadHandler, /uploadDccElectronicSignatureImage\(rawFile\)/)
assert.match(uploadHandler, /enableDccElectronicSignatureImage\(uploaded\.id\)/)

const enableHandler = extractHandler('handleEnableSignatureImage', 'handleDisableSignatureImage')
assert.doesNotMatch(enableHandler, /getRequiredSignatureImageReason|reason/)
assert.match(enableHandler, /enableDccElectronicSignatureImage\(mySignatureImage\.value\.id\)/)

const disableStart = source.indexOf('const handleDisableSignatureImage = async')
const disableEnd = source.indexOf('onMounted(() =>', disableStart)
assert.notEqual(disableStart, -1, 'disable handler must exist')
assert.notEqual(disableEnd, -1, 'disable handler boundary must exist')
const disableHandler = source.slice(disableStart, disableEnd)
assert.doesNotMatch(disableHandler, /getRequiredSignatureImageReason|reason/)
assert.match(disableHandler, /disableDccElectronicSignatureImage\(\)/)
assert.doesNotMatch(source, /用户上传签名图片|用户启用签名图片/)

console.log('PASS: signature image changes do not require a written reason')
