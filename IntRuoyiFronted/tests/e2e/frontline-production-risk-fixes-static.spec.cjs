const assert = require('node:assert/strict')
const { panel, declaration } = require('./frontline-production-panel.cjs')

const payload = declaration('buildFrontlineFormalSubmitPayload')
assert.doesNotMatch(panel, /请输入当前登录账号的电子签名(?:密码|凭据)/)
assert.match(
  payload,
  /const signaturePassword = productionSignaturePassword\.value\.trim\(\)\s*if \(!signaturePassword\) \{\s*throw new Error\('请输入所选员工的电子签名凭据。'\)\s*\}[\s\S]*return \{[\s\S]*signatureEmployeeId: formalContext\.signatureEmployeeId![\s\S]*signaturePassword,/
)
assert.match(
  declaration('handleProductionFormalSubmit'),
  /try \{\s*return buildFrontlineFormalSubmitPayload\(templatePayload, materialDetails\)\s*\} finally \{\s*productionSignaturePassword\.value = ''\s*\}[\s\S]*await ProFeedbackApi\.frontlineSubmit\(formalPayload,/,
  'Clear credentials even if payload validation throws, before waiting for the write.'
)

assert.match(
  declaration('readFrontlineFormalSubmitContext'),
  /deviceId: activeProductionDevice\.value\?\.deviceId,/
)
assert.match(
  declaration('activeProductionDevice'),
  /selectedProductionDeviceKeys\.value\.includes\(selectedProductionDeviceKey\.value \|\| ''\)\s*\? visibleDeviceCards\.value\.find\(\(device\) => device\.key === selectedProductionDeviceKey\.value\)\s*: undefined/
)
assert.doesNotMatch(panel, /configuredDeviceCards\.value\.slice\(0,\s*3\)/)
assert.match(declaration('visibleDeviceCards'), /computed\(\(\) => configuredDeviceCards\.value\)/)
