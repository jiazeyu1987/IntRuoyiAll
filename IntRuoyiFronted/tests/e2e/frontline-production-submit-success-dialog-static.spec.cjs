const assert = require('node:assert/strict')
const { element, declaration, assertStyle } = require('./frontline-production-panel.cjs')

const root = element('frontline-operator-panel')
const source = element('frontline-production-submit-success-modal')
assert.match(root, /ref="frontlinePanelRef"/)
assert.match(
  declaration('syncPqcFullscreenState'),
  /isProductionFullscreen\.value = !isPqcMode\.value && document\.fullscreenElement === frontlinePanelRef\.value/
)
assert.ok(root.includes(source))
assert.match(
  root,
  /<Teleport to="body" :disabled="isProductionFullscreen">\s*<div\s+v-if="productionSubmitSuccessOpen && !isPqcMode"\s+class="frontline-production-submit-success-modal"/,
  'Fullscreen must keep the receipt under the fullscreen element; normal mode uses the body overlay.'
)
assert.match(
  source,
  /data-production-submit-success-dialog[\s\S]*role="dialog"[\s\S]*aria-modal="true"[\s\S]*提交成功/,
  'success result must be an accessible in-component modal.'
)
assert.match(
  source,
  /data-production-submit-success-message[\s\S]*\{\{\s*productionSubmitSuccessText\s*\}\}/,
  'success dialog must identify the employee captured for the completed submission.'
)
assert.match(
  source,
  /icon="ep:circle-check-filled"[\s\S]*:size="96"[\s\S]*frontline-production-submit-success-icon/,
  'success state icon must remain legible on the 1920x1080 operator canvas.'
)
assert.match(
  source,
  /data-production-submit-success-continue[\s\S]*@click="closeProductionSubmitSuccessDialog"[\s\S]*继续报工/,
  'success dialog must expose an explicit continue action.'
)

const submitHandler = declaration('handleProductionFormalSubmit')
const requestIndex = submitHandler.indexOf('await ProFeedbackApi.frontlineSubmit(formalPayload,')
const validReceiptIndex = submitHandler.indexOf('submitResult = requireProductionReceipt(result)')
assert.match(
  declaration('requireProductionReceipt'),
  /result\?\.submissionStatus !== 'SUBMITTED' \|\| !result\.processPoolEventId[\s\S]*throw/
)
const refreshIndex = submitHandler.indexOf(
  'await refreshProductionSelectedProcessSubmittedQuantity(isCurrent)'
)
const openIndex = submitHandler.indexOf('openProductionSubmitSuccessDialog(')
assert.ok(requestIndex >= 0, 'formal submit request must still be awaited.')
assert.ok(
  validReceiptIndex > requestIndex && openIndex > validReceiptIndex,
  'success dialog requires an awaited valid formal receipt.'
)
assert.ok(refreshIndex > openIndex, 'quantity GET must not delay the confirmed success receipt.')
assert.match(
  submitHandler,
  /productionSubmitReadPending\.value/,
  'unreconciled quantity must block another formal submit.'
)
assert.match(
  declaration('selectedEmployeeLabel'),
  /formatEmployeeLabel\(deviceState\.selectedEmployee\)/
)
assert.match(
  declaration('openProductionSubmitSuccessDialog'),
  /productionSubmitSuccessText\.value = `\$\{selectedEmployeeLabel\.value\}[\s\S]*selectedProcessLabel\.value[\s\S]*displayDecimal\(resolveProductionProgressQuantity\(materialDetails\)\)[\s\S]*productionSubmitSuccessOpen\.value = true/,
  'Capture the employee, process and reported quantity before opening the receipt.'
)
assert.match(
  source,
  /productionSubmitReadPending \? '关闭回执，查看数量核验状态' : '继续报工'/,
  'pending read must expose its status when closing the receipt.'
)
assert.doesNotMatch(
  submitHandler,
  /message\.success/,
  'production success must use the fullscreen-root dialog instead of a body-level toast.'
)

const closeHandler = declaration('closeProductionSubmitSuccessDialog')
assert.match(
  closeHandler,
  /productionSubmitSuccessOpen\.value\s*=\s*false/,
  'continue action must close the success modal without changing formal facts.'
)
assert.match(
  declaration('isSubmitBlocked'),
  /const isSubmitBlocked = computed\(\(\) =>[\s\S]*productionSubmitSuccessOpen\.value/,
  'submit controls must remain blocked while the modal covers the page.'
)

assertStyle('.frontline-production-submit-success-modal', {
  position: 'fixed',
  inset: '0',
  'z-index': '3000',
  'overflow-y': 'auto'
})
assertStyle('.frontline-production-submit-success-dialog', {
  width: 'min(100%, 720px)',
  background: '#ffffff',
  'max-height': 'calc(100dvh - 32px)'
})
