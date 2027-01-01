const assert = require('node:assert/strict')
const { test } = require('node:test')
const {
  element,
  declaration,
  assertStyle,
  loadPanelFunctions
} = require('./frontline-production-panel.cjs')

const root = element('frontline-operator-panel')
const dialog = require('node:fs').readFileSync(require('node:path').resolve(__dirname,
  '../../src/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'), 'utf8')
const matchingDialogs = Array.from(root.matchAll(/<ElectronicSignatureDialog\b[^>]*data-production-submit-confirmation-dialog[\s\S]*?<\/ElectronicSignatureDialog>/g))
assert.equal(matchingDialogs.length, 1)
const source = matchingDialogs[0][0]
assert.match(dialog, /<el-dialog[\s\S]*:append-to="dialogTarget"/)
assert.match(dialog, /dialogTarget\.value = \(document\.fullscreenElement as HTMLElement \| null\) \|\| 'body'/)
assert.match(source, /:signature="productionFields"/)
assert.match(source, /collapseCompletionTime: true/)
assert.doesNotMatch(source, /data-production-submit-clearance-summary|productionClearanceConfirmationDraft/)
assert.ok(root.includes(source), 'Confirmation must be inside the fullscreen panel.')
assert.doesNotMatch(root, /<Teleport[^>]*>\s*<div\s+v-if="submitConfirmationOpen/)
assert.match(
  source,
  /:title="internalReporting \? '报工确认' : '确认正式提交'"[\s\S]*data-production-submit-confirmation-dialog[\s\S]*:append-to-body="!isProductionFullscreen"/,
  'production submit confirmation must be an accessible in-component dialog.'
)
assert.match(
  source,
  /data-production-submit-confirmation-message[\s\S]*\{\{\s*productionFormalSubmitConfirmationText\s*\}\}/,
  'confirmation dialog must render the same formal submit summary that used to be passed to MessageBox.'
)
assert.match(
  source,
  /data-production-submit-confirm-cancel[\s\S]*@click="cancelProductionFormalSubmitConfirmation"/,
  'confirmation dialog must expose an explicit cancel action.'
)
assert.match(
  source,
  /:confirm-action="confirmProductionFormalSubmitConfirmation"[\s\S]*data-production-submit-confirm-accept[\s\S]*@click="confirm"/,
  'confirmation dialog must expose an explicit confirm action.'
)

const productionSubmitHandler = declaration('handleProductionFormalSubmit')
assert.doesNotMatch(
  productionSubmitHandler,
  /message\.confirm|ElMessageBox/,
  'production fullscreen submit must not use global MessageBox because body-mounted overlays are hidden behind the fullscreen top layer.'
)
assert.match(
  productionSubmitHandler,
  /const pending = buildProductionFormalSubmitConfirmation\(materialDetails\)\s*const signatureFields = await requestProductionFormalSubmitConfirmation\(pending\.text\)[\s\S]*if \(!signatureFields \|\| !isCurrent\(\)\) \{\s*return\s*\}[\s\S]*buildFrontlineFormalSubmitPayload\(templatePayload, pending\)[\s\S]*await ProFeedbackApi\.frontlineSubmit\(formalPayload, \{ signatureFields,/,
  'production submit must wait for the in-component confirmation and stop cleanly on cancel.'
)
assert.strictEqual(
  (productionSubmitHandler.match(/ProFeedbackApi\.frontlineSubmit\(/g) || []).length,
  1,
  'confirmed production submit must still call the formal submit endpoint exactly once.'
)

assertStyle('.frontline-production-submit-confirmation-modal', {
  position: 'absolute',
  inset: '0',
  'z-index': '120'
})
assertStyle('.frontline-production-submit-confirmation-dialog', {
  'max-width': '860px',
  'max-height': '100%',
  'overflow-y': 'auto',
  'font-size': '28px'
})

assertStyle('.frontline-production-submit-confirmation-dialog [data-production-submit-confirmation-message]', {
  'white-space': 'pre-line',
  'overflow-wrap': 'anywhere'
})
assertStyle('[data-production-submit-confirmation-message].internal-reporting', {
  'white-space': 'pre-line',
  'overflow-wrap': 'anywhere'
})

test('Confirmation clears cancelled credentials and cannot accept incomplete input', async () => {
  const password = { value: 'old' }
  const open = { value: false }
  const summary = { value: '' }
  const errors = []
  const lots = { value: {} }
  let selectedTime = '2026-12-23T15:27:36'
  const dialog = loadPanelFunctions(
    [
      'confirmedPickLots',
      'clearProductionFormalSubmitConfirmation',
      'resolveProductionFormalSubmitConfirmation',
      'requestProductionFormalSubmitConfirmation',
      'cancelProductionFormalSubmitConfirmation',
      'confirmProductionFormalSubmitConfirmation'
    ],
    {
      productionFields: {
        capture() {
          assert.equal(open.value, true, 'Capture the signer declaration before closing the popup')
          return selectedTime ? { signatureBusinessOccurredAt: selectedTime } : {}
        }
      },
      productionFormalSubmitConfirmationResolver: undefined,
      productionFormalSubmitConfirmationText: summary,
      submitConfirmationOpen: open,
      productionSignaturePassword: password,
      payloadLoading: { value: false },
      showFrontlineError: (error) => errors.push(error),
      manualPickMaterials: { value: [{ materialId: 1, materialName: '物料A' }] },
      manualPickLots: lots
    }
  )
  const cancelled = dialog.requestProductionFormalSubmitConfirmation('本次报工生产数量10')
  assert.equal(open.value, true)
  assert.equal(summary.value, '本次报工生产数量10')
  assert.equal(password.value, '')
  password.value = 'cancelled-input'
  dialog.cancelProductionFormalSubmitConfirmation()
  assert.equal(await cancelled, false)
  assert.equal(password.value, '')
  assert.equal(open.value, false)
  const confirmed = dialog.requestProductionFormalSubmitConfirmation('本次报工生产数量12')
  password.value = '  '
  dialog.confirmProductionFormalSubmitConfirmation()
  assert.match(errors.at(-1), /所选员工的电子签名凭据/)
  assert.equal(open.value, true)
  password.value = 'input'
  dialog.confirmProductionFormalSubmitConfirmation()
  assert.match(errors.at(-1), /实际领料批号/)
  assert.equal(open.value, true)
  lots.value[1] = ['lot-a']
  dialog.confirmProductionFormalSubmitConfirmation()
  assert.equal((await confirmed).signatureBusinessOccurredAt, '2026-12-23T15:27:36')
  assert.equal(open.value, false)
  assert.equal(summary.value, '')
  selectedTime = undefined
  const useSigningTime = dialog.requestProductionFormalSubmitConfirmation('未选择完成时间')
  password.value = 'input'
  dialog.confirmProductionFormalSubmitConfirmation()
  assert.deepEqual(await useSigningTime, {})
  assert.equal(open.value, false)
})
