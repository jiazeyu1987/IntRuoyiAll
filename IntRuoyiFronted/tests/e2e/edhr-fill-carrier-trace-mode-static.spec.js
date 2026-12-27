const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '..', '..')
const detailPath = path.join(
  repoRoot,
  'src',
  'views',
  'mes',
  'pro',
  'edhr-batch',
  'BatchExecutionDetailPage.vue'
)
const domainTraceDetailPath = path.join(
  repoRoot,
  'src',
  'views',
  'mes',
  'pro',
  'edhr',
  'DomainTraceDetailPage.vue'
)

const detailSource = fs.readFileSync(detailPath, 'utf8')
const detailTemplate = detailSource.slice(0, detailSource.indexOf('<script'))
const domainTraceDetailSource = fs.readFileSync(domainTraceDetailPath, 'utf8')
const executionFormPath = path.join(
  repoRoot,
  'src',
  'views',
  'mes',
  'pro',
  'edhr',
  'ExecutionPage.vue'
)
const executionFormSource = fs.readFileSync(executionFormPath, 'utf8')

assert(
  detailSource.includes('填写方式') &&
    detailSource.includes('resolveFillCarrierLabel') &&
    detailTemplate.includes('edhr-batch-detail__preview-carrier-option'),
  '批次详情必须把 recordCategory 展示为明确的填写方式，而不是模糊的未知类型。'
)

assert(
  detailSource.includes("if (recordCategory === 'BATCH_RECORD') return recordbookEnabled ? 'RECORDBOOK' : 'FORM'") &&
    detailSource.includes("if (recordCategory === 'INTERNAL_RECORD') return 'RECORDBOOK'") &&
    detailSource.includes("return 'UNCONFIGURED'") &&
    detailSource.includes("if (!isGlobalRecordbookEnabled.value) return 'FORM'"),
  '填写方式须根据工序配置和记录本开关确定，缺少配置时保留未配置状态。'
)

assert(
  detailSource.includes('resolveOpenProcessEvidenceLabel') &&
    detailSource.includes('打开表单') &&
    detailSource.includes('填写记录本') &&
    detailSource.includes('配置填写方式'),
  '打开工序入口必须按填写方式显示表单、记录本或未配置动作。'
)

const carrierButtons = detailTemplate.match(/<button\b[^>]*class="edhr-batch-detail__preview-carrier-option"[^>]*>[\s\S]*?<\/button>/g)
assert.equal(carrierButtons?.length, 2, '预览区必须提供批记录和记录本两个填写选项。')
for (const [carrier, label] of [['FORM', '正式批记录'], ['RECORDBOOK', '记录本']]) {
  const button = carrierButtons.find(text => text.includes("selectFillCarrier('" + carrier + "')"))
  assert(button?.includes(label) && button.includes("currentProcessFillCarrier === '" + carrier + "'"),
    label + '必须选择对应的填写方式并展示选中状态。')
  if (carrier === 'RECORDBOOK') assert(button.includes('v-if="isRecordbookEnabledForCurrentTask"'))
}
const selectCarrier = detailSource.slice(detailSource.indexOf('const selectFillCarrier ='), detailSource.indexOf('const batchProcessRouteId ='))
const openCarrier = detailSource.slice(detailSource.indexOf('const openPendingTaskByFillCarrier ='), detailSource.indexOf('const handleSelectedPendingTaskAction ='))
const pendingAction = detailSource.slice(detailSource.indexOf('const handleSelectedPendingTaskAction ='), detailSource.indexOf('const handlePendingTaskAction ='))
assert(
  selectCarrier.includes('!isGlobalRecordbookEnabled.value') &&
    selectCarrier.includes('!isRecordbookEnabledForCurrentTask.value') &&
    selectCarrier.includes('selectedFillCarrier.value = fillCarrier') &&
    detailTemplate.includes('@click.stop="handleSelectedPendingTaskAction(task)"') &&
    pendingAction.includes('const fillCarrier = currentProcessFillCarrier.value') &&
    pendingAction.includes("if (fillCarrier === 'UNCONFIGURED')") &&
    pendingAction.includes('await openPendingTaskByFillCarrier(row, fillCarrier)') &&
    openCarrier.includes('resolveTaskSlotBlocker(row)') && openCarrier.includes('!canOpenTask(row)') &&
    openCarrier.includes('isGlobalRecordbookEnabled.value') && openCarrier.includes('isRecordbookEnabledForContext(row)') &&
    openCarrier.includes("await handleOpenTask(row, 'RECORDBOOK')") && openCarrier.includes("await handleOpenTask(row, 'FORM')"),
  '先选择填写方式，再从工序按钮进入填写页，必须校验表单槽位、工序状态和记录本开关。'
)

assert(
  detailSource.includes('resolveRecordCategoryByFillCarrier') &&
    detailSource.includes("if (fillCarrier === 'FORM') return 'BATCH_RECORD'") &&
    detailSource.includes("return 'INTERNAL_RECORD'") &&
    detailSource.includes('recordCategory: resolveRecordCategoryByFillCarrier(fillCarrier)') &&
    detailSource.includes('fillCarrier,'),
  '选择批记录或记录本时，跳转和追溯参数必须按用户当前选择覆盖 recordCategory/fillCarrier。'
)

assert(
  !detailSource.includes('<div class="edhr-batch-detail__rail-label">填写方式</div>') &&
    !detailSource.includes('填写方式：{{ resolveFillCarrierLabel(currentProcessFillCarrier) }}'),
  '填写方式控件不得继续放在右侧摘要或详情弹层里。'
)

assert(
  detailSource.includes('fillCarrier') &&
    detailSource.includes('buildSelectedProcessEvidenceQuery') &&
    detailSource.includes('RECORDBOOK_UNRESTRICTED_FILL_MODE') &&
    detailSource.includes("path: '/mes/pro/feedback/edhr-execution/form'") &&
    detailSource.includes("fillMode = RECORDBOOK_UNRESTRICTED_FILL_MODE") &&
    detailSource.includes("await handleOpenTask(row, 'RECORDBOOK')") &&
    !detailSource.includes('openRecordbookForSelectedProcess'),
  '记录本填写方式必须复用批次执行表单，并携带不受控填写模式，不能再进入独立记录本页。'
)

assert(
  executionFormSource.includes('RECORDBOOK_UNRESTRICTED_FILL_MODE') &&
    executionFormSource.includes('isRecordbookUnrestrictedMode') &&
    executionFormSource.includes('记录本不受控填写') &&
    executionFormSource.includes(':required="isFieldRequiredForCurrentMode(field)"') &&
    executionFormSource.includes('formRenderError.value || isRecordbookUnrestrictedMode.value') &&
    executionFormSource.includes('if (!isRecordbookUnrestrictedMode.value)') &&
    executionFormSource.includes('resolveRuleConstraintValidation(field, newValueJson)') &&
    executionFormSource.includes('saveEdhrFieldChanges') &&
    executionFormSource.includes('const password = changeCredential.value') &&
    executionFormSource.includes('...changeFields.capture()') &&
    executionFormSource.includes('submitForm.password.trim()') &&
    executionFormSource.includes('...submitFields.capture()'),
  '记录本不受控填写只放开字段/附件必填校验，必须保留字段审计保存、电子签名和提交签名证据。'
)

assert(
  detailSource.includes('currentProcessFillCarrier') &&
    detailSource.includes('selectedProcessEvidenceItems') &&
    detailSource.includes('domain-trace'),
  '主数据追溯入口必须使用当前工序填写方式上下文。'
)

assert(
  domainTraceDetailSource.includes('填写方式') &&
    domainTraceDetailSource.includes('resolveFillCarrierLabel') &&
    domainTraceDetailSource.includes('route.query.fillCarrier'),
  '主数据追溯详情必须展示从批次详情传入的填写方式。'
)

console.log('PASS: EDHR fill carrier trace mode static contract')
