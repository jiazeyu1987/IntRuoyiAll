const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readUtf8 = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const panel = readUtf8('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const feedbackApi = readUtf8('src/api/mes/pro/feedback/index.ts')

assert.match(
  feedbackApi,
  /frontlineSubmit\s*:\s*async/,
  'frontline feedback API must expose the formal frontlineSubmit wrapper.'
)
assert.match(
  feedbackApi,
  /\/mes\/pro\/feedback\/frontline\/submit/,
  'frontlineSubmit must call the formal one-step frontline submit endpoint.'
)
assert.match(
  feedbackApi,
  /FrontlineProductionSubmitContextVO[\s\S]*productionSubmitContext/s,
  'runtime config API must expose server-resolved production submit context instead of URL-only formal fields.'
)
assert.match(
  feedbackApi,
  /signaturePassword:\s*string/,
  'frontline production submit request must carry the employee signature password for server-side signature creation.'
)
assert.match(
  feedbackApi,
  /ProFrontlineFeedbackMaterialReqVO[\s\S]*materialId:\s*number[\s\S]*outputQuantity:\s*number[\s\S]*lossQuantity:\s*number[\s\S]*deviceParameterReadings/,
  'formal submission API must carry one independent fact for every process material.'
)
assert.match(
  feedbackApi,
  /ProFrontlineFeedbackSubmitReqVO[\s\S]*materialDetails:\s*ProFrontlineFeedbackMaterialReqVO\[\]/,
  'formal submission must send all material facts in one request.'
)

assert.match(
  panel,
  /import\s+\{[\s\S]*ProFeedbackApi[\s\S]*\}\s+from\s+'@\/api\/mes\/pro\/feedback'/,
  'employee fill panel must import the formal ProFeedbackApi, not only the template validation API.'
)
assert.match(
  panel,
  /buildFrontlineFormalSubmitPayload/,
  'employee fill panel must build an explicit formal submit payload.'
)
assert.match(
  panel,
  /assertFrontlineFormalSubmitContext/,
  'employee fill panel must fail fast when formal submit prerequisites are missing.'
)
assert.match(
  panel,
  /deviceState\.runtimeConfig\?\.productionSubmitContext/,
  'formal production context must be read from backend runtime config.'
)
assert.doesNotMatch(
  panel,
  /recordbookId:\s*firstRouteQueryNumber|signatureId:\s*firstRouteQueryNumber|taskId:\s*firstRouteQueryNumber/,
  'formal production context must not depend on URL query for recordbook, signature, or task identity.'
)
assert.match(
  panel,
  /assertProductionSubmissionReady/,
  'production submit must run local business readiness validation before opening confirmation.'
)
assert.match(
  panel,
  /outputQuantity: productionMaterialOutputQuantity\(materialDraft\)/,
  'production submit must include the normalized quantity for each material.'
)
assert.match(
  panel,
  /BigInt\(detail\.outputQuantity\) \* factorDenominator \/ factorNumerator/,
  'the frontend process quantity must be derived from output quantities and their coefficients.'
)
assert.match(panel, /const directProductionProgress = computed\(\(\) => \{\s*const process = deviceState\.selectedProcess\s*if \([^\n]*\|\| configuredProductionMaterials\.value\.length\) \{\s*return undefined/,
  'direct quantity entry must be disabled when output materials exist.')
assert.match(panel, /v-if="directProductionProgress"[\s\S]*?aria-label="本次报工生产数量"\s+data-submitted-production-quantity/,
  'manual process quantity must only be shown when the process has no output materials.')
assert.doesNotMatch(panel, /未填写的产出数量按|工序数量按各物料产出数量|损耗和设备对应物料/,
  'the output list must not display calculation or material context notes.')
assert.match(
  panel,
  /materialDetails,\s*\n\s*feedbackPayload:/,
  'all process material facts must be included in the same formal submit request.'
)
assert.match(
  panel,
  /请填写设备参数/,
  'production submit must reject missing numeric device parameter readings before sending a request.'
)
const productionReadiness = panel.match(
  /const assertProductionSubmissionReady\s*=\s*\(\)\s*:\s*ProFrontlineFeedbackMaterialReqVO\[\]\s*=>\s*\{[\s\S]*?(?=\nconst resolveProductionProgressQuantity)/
)?.[0]
assert.ok(productionReadiness, 'production submission readiness validator must exist.')
assert.doesNotMatch(
  productionReadiness,
  /当前工序缺少正式设备配置，无法提交/,
  'a process without formal equipment must not be rejected only because no device is configured.'
)
assert.match(
  productionReadiness,
  /const missingParameters = findMissingProductionDeviceParameters\(materialDetails\)[\s\S]*if \(missingParameters\.length\)/,
  'readiness must validate device parameters for the submitted material facts.'
)
const deviceParameterValidation = panel.match(
  /const findMissingProductionDeviceParameters\s*=\s*\([\s\S]*?(?=\nconst buildProductionDeviceParameterReadingsFromDraft)/
)?.[0]
assert.ok(deviceParameterValidation, 'production device parameter validator must exist.')
assert.match(deviceParameterValidation,
  /const validationScopes = materialDetails\.length\s*\? materialDetails[\s\S]*selectedDevices: buildProductionSelectedDevicesPayload\(\)/,
  'device validation must cover material devices and process devices when no materials are configured.')
assert.match(deviceParameterValidation,
  /\(scope\.selectedDevices \|\| \[\]\)\.flatMap/,
  'device-free scopes must produce no required device parameters.')
assert.match(deviceParameterValidation,
  /findProductionDeviceCardById\(selectedDevice\.deviceId\)[\s\S]*if \(!device\) \{[\s\S]*设备未在当前工序快照中/,
  'a submitted device missing from the frozen process snapshot must fail validation.')
assert.match(deviceParameterValidation,
  /getProductionSubmittableParameters\(device\)[\s\S]*!isTextStandardParameter\(parameter\)[\s\S]*!hasProductionRequiredParameterReading\(readings, device\.deviceId, parameter\)/,
  'each submitted device must include its required numeric parameter readings.')
const formalContextAssertion = panel.match(
  /const assertFrontlineFormalSubmitContext\s*=\s*\([\s\S]*?(?=\nconst buildFrontlineFormalSubmitPayload)/
)?.[0]
assert.ok(formalContextAssertion, 'formal submit context assertion must exist.')
assert.doesNotMatch(
  formalContextAssertion,
  /\['deviceId',\s*'设备'\]/,
  'formal submit context must not make deviceId mandatory for device-free processes.'
)
assert.doesNotMatch(
  formalContextAssertion,
  /\['workOrderId', '订单上下文'\]|\['taskId', '生产任务'\]|\['itemId', '产品物料'\]|\['recordbookId', '记录本'\]/,
  'formal submit context must not make work order, task, item, or recordbook mandatory for frontline production.'
)
assert.match(
  panel,
  /deviceId:\s*formalContext\.deviceId,\s*\n\s*deviceAccountUserId:/,
  'process-pool payload must preserve an optional deviceId without a non-null assertion.'
)
assert.match(
  panel,
  /const recordbookPayload = formalContext\.recordbookId[\s\S]*: undefined/,
  'recordbook payload must be optional when frontline production has no recordbook context.'
)
assert.match(
  panel,
  /<ElectronicSignatureDialog\b[^>]*:title="internalReporting \? '报工确认' : '确认正式提交'"[^>]*data-production-submit-confirmation-dialog[\s\S]*?data-production-submit-confirm-accept[^>]*>确认提交</,
  'production submit must show an explicit irreversible confirmation with the formal summary inside the component.'
)
assert.match(
  panel,
  /data-production-submit-signature-password[\s\S]*productionSignaturePassword/,
  'production submit confirmation must collect the actual employee signature password before calling the formal endpoint.'
)
assert.doesNotMatch(
  panel.match(/const handleProductionFormalSubmit\s*=\s*async\s*\(\)\s*=>\s*\{[\s\S]*?(?=\nconst assertPqcFormalSubmissionReady)/)?.[0] || '',
  /message\.confirm|ElMessageBox/,
  'production formal submit must not rely on body-mounted global MessageBox in fullscreen mode.'
)
assert.match(
  panel,
  /data-production-submit-confirmation-message[\s\S]*?productionFormalSubmitConfirmationText/,
  'formal confirmation must display the explicit production and material summary.'
)
assert.match(
  panel,
  /const requireProductionReceipt = [^\n]+\{\s*if \(result\?\.submissionStatus !== 'SUBMITTED' \|\| !result\.processPoolEventId\) \{\s*throw /,
  'production must reject a receipt without a submitted status and a process pool event.'
)
assert.match(
  panel,
  /feedbackPayload[\s\S]*recordbookPayload[\s\S]*processPoolContext[\s\S]*actualEmployeeId[\s\S]*signatureEmployeeId[\s\S]*signaturePassword[\s\S]*rawPayload/,
  'formal submit payload must include feedback, optional recordbook, process-pool, signature password, employee, and raw payload sections.'
)
assert.doesNotMatch(
  panel,
  /signatureId:\s*formalContext\.signatureId/,
  'production submit must not require a pre-supplied signature id; the backend must create it from the signature password.'
)
assert.match(
  panel,
  /deviceAccountUserId:\s*Number\(userStore\.getUser\?\.id/,
  'process-pool context must use the current login user as the device account user.'
)
const submitButtonBlock = panel.match(
  /<button\s+v-else\s+class="frontline-production-submit-button submit-btn"[\s\S]*?data-production-submit-open-confirmation[\s\S]*?<\/button>/
)?.[0]
assert.ok(submitButtonBlock, 'the production submit button must be implemented.')
assert.match(
  panel,
  /const openProductionSubmitSuccessDialog = \(\) => \{[\s\S]*productionSubmitSuccessText\.value = `\$\{selectedEmployeeLabel\.value\}[\s\S]*selectedProcessLabel\.value[\s\S]*resolveProductionProgressQuantity\(materialDetails\)[\s\S]*productionSubmitSuccessOpen\.value = true/,
  'the success prompt must capture the submitted employee, process, and independent production quantity before opening.'
)
assert.doesNotMatch(
  submitButtonBlock,
  /isProductionSubmitted|is-submitted|data-formal-|已正式提交|<small|报工\s|记录本\s|工序池\s/,
  'the submit button must return to its original state for the next employee and process.'
)
const productionSubmitHandler = panel.match(
  /const handleProductionFormalSubmit\s*=\s*async\s*\(\)\s*=>\s*\{[\s\S]*?(?=\nconst handleValidate)/
)?.[0]
assert.ok(productionSubmitHandler, 'production formal submit handler must be implemented.')
assert.match(
  productionSubmitHandler,
  /await\s+ProFeedbackApi\.frontlineSubmit\(formalPayload,\s*\{[\s\S]*?isRequestContextCurrent:\s*isCurrent[\s\S]*?submitResult = requireProductionReceipt\(result\)[\s\S]*?resetProductionSubmissionDraft\(\)/,
  'submit action must start a clean independent draft only after validating the formal receipt.'
)
assert.doesNotMatch(
  productionSubmitHandler,
  /FrontlineTemplateApi\.validatePayload/,
  'production formal submit must not send a separate pre-validation write request before the transactional endpoint.'
)
assert.strictEqual(
  (productionSubmitHandler.match(/ProFeedbackApi\.frontlineSubmit\(/g) || []).length,
  1,
  'one confirmed action must invoke the formal submit endpoint exactly once.'
)
assert.match(
  productionSubmitHandler,
  /productionSubmitReceipts\.complete\(key, \{ finish \}\)[\s\S]*openProductionSubmitSuccessDialog\(\)[\s\S]*refreshProductionSelectedProcessSubmittedQuantity\(isCurrent\)[\s\S]*finish\(\)/,
  'successful receipt must preserve a cleanup callback, show success, and clean the draft after the quantity read succeeds.'
)
assert.match(
  productionSubmitHandler,
  /resetProductionSubmissionDraft\(\)[\s\S]*openProductionSubmitSuccessDialog\(\)/,
  'the success receipt must register draft cleanup before the fullscreen-root success dialog opens.'
)
assert.doesNotMatch(
  productionSubmitHandler,
  /message\.success/,
  'production success must not depend on a body-mounted toast that fullscreen can cover.'
)

console.log('PASS: frontline formal submit static contract is wired')
