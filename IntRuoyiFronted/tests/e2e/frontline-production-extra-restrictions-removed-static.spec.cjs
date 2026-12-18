const assert = require('node:assert/strict')
const { element, declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')

const activeProductionDevice = { value: undefined }
const { readFrontlineFormalSubmitContext } = loadPanelFunctions(
  ['readFrontlineFormalSubmitContext'],
  {
    activeProductionDevice,
    deviceState: {
      selectedProcess: { deviceId: 101 },
      runtimeConfig: { productionSubmitContext: { deviceId: 102 } }
    },
    userStore: { getUser: { id: 1 } },
    context: { actualEmployeeId: 2 },
    productionSignaturePassword: { value: '' }
  }
)
assert.equal(
  readFrontlineFormalSubmitContext().deviceId,
  undefined,
  'No device: never submit a candidate device.'
)
activeProductionDevice.value = { key: '7', deviceId: '9007199254740993' }
assert.equal(
  readFrontlineFormalSubmitContext().deviceId,
  '9007199254740993',
  'Keep the exact server identifier, not the tab key.'
)
assert.doesNotMatch(declaration('assertFrontlineFormalSubmitContext'), /\['deviceId',/)
assert.match(
  declaration('buildFrontlineFormalSubmitPayload'),
  /processPoolContext: \{[\s\S]*deviceId: formalContext\.deviceId,/
)

const signature = element('frontline-production-submit-confirmation-signature')
assert.match(
  signature,
  /<SignatureCredentialInput[\s\S]*v-model="productionSignaturePassword"[\s\S]*:employee-scope="employeeSignaturePasswordScope"[\s\S]*:frontline-scope="productionSignatureScope"/
)
assert.match(
  declaration('productionSignatureScope'),
  /const employee = deviceState\.selectedEmployee[\s\S]*actualEmployeeId: employee\.userId/
)
assert.match(
  declaration('confirmProductionFormalSubmitConfirmation'),
  /请输入所选员工的电子签名凭据/
)
assert.doesNotMatch(element('frontline-production-submit-confirmation-modal'), /当前登录账号/)
