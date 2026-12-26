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

const panel = require('node:fs').readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue','utf8')
const signature = panel.match(/<ElectronicSignatureDialog\s+v-if="submitConfirmationOpen && !isPqcMode"[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
assert.match(signature, /:append-to-body="!isProductionFullscreen"/)
assert.match(signature, /v-model:credential="productionSignaturePassword"[\s\S]*employeeScope: employeeSignaturePasswordScope[\s\S]*frontlineScope: productionSignatureScope/)
assert.match(signature, /:confirm-action="confirmProductionFormalSubmitConfirmation"/)
assert.match(
  declaration('productionSignatureScope'),
  /const employee = deviceState\.selectedEmployee[\s\S]*actualEmployeeId: employee\.userId/
)
assert.match(
  declaration('confirmProductionFormalSubmitConfirmation'),
  /请输入所选员工的电子签名凭据/
)
assert.doesNotMatch(signature, /当前登录账号/)
