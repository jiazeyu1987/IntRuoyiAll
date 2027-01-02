<template>
  <el-dialog
    v-model="visible"
    width="100vw"
    class="frontline-return-correction-dialog"
    fullscreen
    :teleported="false"
    title="本人退回更正"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="false"
    @closed="clearSensitive"
  >
    <main class="return-correction-page" data-own-return-correction-page>
      <p v-if="errorText" role="alert" class="return-error">{{ errorText }}</p>
      <button v-if="errorText && !draft && !result" type="button" class="return-error-close" @click="close">关闭</button>
      <section v-if="result" role="status" aria-label="重提结果" class="return-result-card">
        <h1>已重新提交</h1>
        <button type="button" class="return-result-close" @click="close">关闭</button>
        <p>已签名重提，等待组长复核。</p>
        <details><summary>本次更正记录</summary><p>原事件：{{ result.eventId }}，新修订：{{ result.revisionId }}</p></details>
        <el-table :data="result.changes">
          <el-table-column prop="fieldName" label="修改字段" />
          <el-table-column prop="beforeValue" label="修改前" />
          <el-table-column prop="afterValue" label="修改后" />
        </el-table>
      </section>
      <template v-else-if="draft">
        <header class="return-page-header">
          <div class="return-order-icon" aria-hidden="true"><Icon icon="ep:tickets" :size="32" /></div>
          <div class="return-order-summary">
            <strong>{{ contextForDraft?.workOrderCode || draft.row.workOrderCode }}<template v-if="contextForDraft?.batchCode"> / {{ contextForDraft.batchCode }}</template></strong>
            <span>
              <template v-if="contextForDraft?.productName">{{ contextForDraft.productName }}</template><template v-else>报工表单：{{ draft.row.formName }}</template>
              <template v-if="contextForDraft?.orderQuantity"> | 订单数量 {{ displayDecimal(contextForDraft.orderQuantity) }} 支</template>
            </span>
          </div>
          <span class="return-header-divider" aria-hidden="true"></span>
          <div class="return-process-summary">
            <strong>{{ contextForDraft?.processName || '本人退回报工' }}</strong>
            <span v-if="contextForDraft?.processSubmittedQuantity">工序完成量 {{ displayDecimal(contextForDraft.processSubmittedQuantity) }} 支</span>
          </div>
          <span class="return-header-divider" aria-hidden="true"></span>
          <div v-if="contextForDraft?.employeeName" class="return-employee"><Icon icon="ep:user" :size="28" /> {{ contextForDraft.employeeName }}</div>
          <button class="return-exit-button" type="button" :disabled="busy" @click="close">退出更正</button>
        </header>

        <section class="return-rejection-banner" role="status" data-own-return-rejection-banner>
          <span class="return-rejection-icon" aria-hidden="true">!</span>
          <div class="return-rejection-copy">
            <strong>{{ draft.row.approvalWithdrawn ? '已撤回批准' : '报工已驳回' }}</strong>
            <span class="return-rejection-divider" aria-hidden="true"></span>
            <div>
              <p><b>{{ draft.row.approvalWithdrawn ? '撤回原因' : '驳回原因' }}：</b>{{ draft.row.rejectionReason }}</p>
              <small>
                <template v-if="draft.production">{{ draft.row.approvalWithdrawn ? '撤回人' : '驳回人' }}：{{ draft.rejectedByName }}　</template>
                {{ draft.row.approvalWithdrawn ? '撤回时间' : '驳回时间' }}：{{ formatDateTimeValue(draft.row.rejectedAt) }}
              </small>
            </div>
          </div>
        </section>

        <fieldset :disabled="busy" class="return-correction-workspace">
          <section class="return-data-card return-product-card" aria-label="产品报工">
            <header class="return-card-heading">
              <h2><span class="return-card-icon" aria-hidden="true"><Icon icon="ep:box" :size="32" /></span>产品报工</h2>
              <div v-if="materialProgress" class="return-card-total">折算工序进度 <strong>{{ displayDecimal(materialProgress.quantity ?? '—') }}</strong> 支</div>
              <div v-else-if="draft.production" class="return-card-total">本次报工 <strong>{{ displayDecimal(draft.production.outputQuantity) }}</strong> 支</div>
              <div v-else-if="draft.pqc" class="return-card-total">检验数量 <strong>{{ displayDecimal(draft.pqc.actualInspectionQuantity) }}</strong> 支</div>
            </header>
            <div class="return-table-heading">
              <span>序号</span><span>{{ materialProgress ? '物料名称' : '产品名称' }}</span>
              <span>{{ materialProgress ? '产出数量（支）' : '本次报工（支）' }}</span>
            </div>
            <template v-if="draft.production && materialProgress">
              <div v-for="(material, index) in draft.production.materialDetails" :key="material.materialId" class="return-product-row is-rejected">
                <span class="return-row-number">{{ String(index + 1).padStart(2, '0') }}</span>
                <div class="return-product-name"><strong>{{ materialLabel(material.materialId) }}</strong></div>
                <div class="return-stepper">
                  <button type="button" :aria-label="materialLabel(material.materialId) + '产出数量减少'" :disabled="material.outputQuantity <= 0" @click="material.outputQuantity--">−</button>
                  <input v-decimal-display v-model.number="material.outputQuantity" type="number" min="0" step="1" :aria-label="materialLabel(material.materialId) + '产出数量'" />
                  <button type="button" :aria-label="materialLabel(material.materialId) + '产出数量增加'" @click="material.outputQuantity++">＋</button>
                  <span>支</span>
                </div>
              </div>
              <p class="return-field-error" role="status">{{ materialProgress.error || '请核对产出数量' }}</p>
            </template>
            <template v-else-if="draft.production">
              <div class="return-product-row" :class="{ 'is-rejected': outputQuantityRejected }">
                <span class="return-row-number">01</span>
                <div class="return-product-name">
                  <strong><template v-if="contextForDraft?.productName">{{ contextForDraft.productName }}</template><template v-else>报工表单：{{ draft.row.formName }}</template></strong>
                  <small v-if="contextForDraft?.orderQuantity">订单数量：{{ displayDecimal(contextForDraft.orderQuantity) }} 支</small>
                  <small v-else>订单：{{ draft.row.workOrderCode }}</small>
                </div>
                <div class="return-stepper">
                  <button type="button" aria-label="减少报工数量" :disabled="draft.production.outputQuantity <= 1" @click="draft.production.outputQuantity--">−</button>
                  <input v-decimal-display v-model.number="draft.production.outputQuantity" type="number" min="1" step="1" aria-label="更正完成数量" />
                  <button type="button" aria-label="增加报工数量" @click="draft.production.outputQuantity++">＋</button>
                  <span>支</span>
                </div>
                <p v-if="outputQuantityRejected" class="return-field-error" role="note">!　请核对报工数量</p>
              </div>
              <p class="return-correction-hint">请按现场实际情况修改本次报工数量和损耗记录。</p>
            </template>
            <template v-else-if="draft.pqc">
              <div class="return-product-row">
                <span class="return-row-number">01</span>
                <div class="return-product-name"><strong>{{ draft.row.formName }}</strong><small>正式检验数量</small></div>
                <div class="return-stepper"><input :value="draft.pqc.actualInspectionQuantity" type="number" disabled aria-label="正式检验数量" /><span>支</span></div>
              </div>
              <label class="return-inline-field">损耗数量
                <input v-decimal-display v-model.number="draft.pqc.scrapQuantity" type="number" min="0" :max="draft.pqc.actualInspectionQuantity" step="1" aria-label="更正PQC损耗数量" /> 支
              </label>
              <article v-for="item in draft.pqc.items" :key="item.itemCode" class="return-item-card">
                <h3>{{ item.itemName }}（<MaterialCodeLink :code="item.itemCode" />）</h3>
                <p>接收标准：{{ item.standardText }}<template v-if="item.lowerLimit != null || item.upperLimit != null">（{{ item.lowerLimit }} ～ {{ item.upperLimit }} {{ item.unit }}）</template></p>
                <p>原检验设备：{{ item.selectedEquipmentNumber }}</p>
                <div class="return-samples">
                  <label v-for="(_, index) in item.sampleValues" :key="index">第 {{ index + 1 }} 支
                    <select v-if="isBoolean(item)" v-model="item.sampleValues[index]" :aria-label="`${item.itemName}第${index + 1}支`"><option value="合格">合格</option><option value="不合格">不合格</option></select>
                    <input v-else v-model="item.sampleValues[index]" :type="item.resultType === 'NUMERIC' ? 'number' : 'text'" step="any" :aria-label="`${item.itemName}第${index + 1}支`" />
                  </label>
                </div>
              </article>
            </template>
          </section>

          <section class="return-data-card return-loss-card" aria-label="损耗登记">
            <header class="return-card-heading">
              <h2><span class="return-card-icon is-warning" aria-hidden="true"><Icon icon="ep:warning-filled" :size="32" /></span>损耗登记</h2>
              <div v-if="draft.production" class="return-card-total">合计 <strong>{{ displayDecimal(productionLossTotal) }}</strong> 支</div>
              <div v-else-if="draft.pqc" class="return-card-total">损耗 <strong>{{ displayDecimal(draft.pqc.scrapQuantity) }}</strong> 支</div>
            </header>
            <div class="return-table-heading"><span>损耗原因</span><span>损耗数量（支）</span></div>
            <template v-if="draft.production">
              <label v-for="loss in draft.production.lossDetails" :key="`loss:${loss.reasonId}`" class="return-loss-row">
                <span>{{ recordedObjectLabel('lossReasons', loss.reasonId, '损耗原因') }}</span>
                <div class="return-stepper is-compact">
                  <button type="button" aria-label="减少损耗数量" :disabled="loss.quantity <= 0" @click="loss.quantity--">−</button>
                  <input v-decimal-display v-model.number="loss.quantity" type="number" min="0" step="1" aria-label="更正损耗数量" />
                  <button type="button" aria-label="增加损耗数量" @click="loss.quantity++">＋</button>
                </div>
              </label>
              <article v-for="material in draft.production.materialDetails" :key="`material-loss:${material.materialId}`" class="return-material-loss">
                <h3>{{ materialLabel(material.materialId) }}</h3>
                <label class="return-loss-row"><span>物料损耗数量</span><input v-decimal-display v-model.number="material.lossQuantity" type="number" min="0" step="1" aria-label="更正物料损耗数量" /></label>
                <label v-if="material.lossQuantity > 0 && !material.lossDetails?.length" class="return-loss-row">
                  <span>新增损耗原因</span>
                  <select v-model="newLossReasonIds[material.materialId]" :aria-label="materialLabel(material.materialId) + '新增损耗原因'">
                    <option disabled :value="undefined">请选择损耗原因</option>
                    <option v-for="option in draft.newMaterialLossReasons" :key="option.reasonId" :value="option.reasonId">
                      {{ option.reasonName }}
                    </option>
                  </select>
                </label>
                <label v-for="loss in material.lossDetails" :key="`material-reason:${material.materialId}:${loss.reasonId}`" class="return-loss-row">
                  <span>{{ recordedObjectLabel('lossReasons', loss.reasonId, '损耗原因') }}</span>
                  <input v-decimal-display v-model.number="loss.quantity" type="number" min="0" step="1" aria-label="更正物料损耗数量" />
                </label>
              </article>
              <p v-if="draft.production.lossDetails.length === 0 && draft.production.materialDetails.length === 0" class="return-empty">原报工未记录损耗</p>
            </template>
            <p v-else-if="draft.pqc" class="return-loss-row"><span>检验损耗</span><strong>{{ displayDecimal(draft.pqc.scrapQuantity) }} 支</strong></p>
          </section>

          <section class="return-data-card return-equipment-card" aria-label="设备与工艺参数">
            <header class="return-card-heading"><h2><span class="return-card-icon" aria-hidden="true"><Icon icon="ep:monitor" :size="30" /></span>设备选择</h2></header>
            <template v-if="draft.production">
              <div v-for="id in recordedDevices" :key="id" class="return-device-row">
                <span class="return-device-check" aria-hidden="true">✓</span>
                <strong>{{ recordedObjectLabel('devices', id, '设备') }}</strong>
              </div>
              <div v-if="!recordedDevices.length" class="return-empty">原报工未记录设备</div>
              <div class="return-parameter-heading"><h2><span class="return-card-icon" aria-hidden="true"><Icon icon="ep:operation" :size="30" /></span>工艺参数</h2></div>
              <template v-for="material in draft.production.materialDetails" :key="`parameters:${material.materialId}`">
                <h3 v-if="material.deviceParameterReadings.length" class="return-parameter-group">{{ materialLabel(material.materialId) }}</h3>
                <label v-for="reading in material.deviceParameterReadings" :key="`${reading.deviceId}:${reading.parameterCode}`" class="return-parameter-row">
                  <span>{{ recordedParameterLabel(reading.deviceId, reading.parameterCode) }}</span>
                  <input v-if="reading.value != null" v-decimal-display v-model.number="reading.value" type="number" step="any" :aria-label="recordedParameterLabel(reading.deviceId, reading.parameterCode)" />
                  <input v-else v-model="reading.textValue" :aria-label="recordedParameterLabel(reading.deviceId, reading.parameterCode)" />
                </label>
              </template>
              <label v-for="reading in draft.production.deviceParameterReadings" :key="`parameter:${reading.deviceId}:${reading.parameterCode}`" class="return-parameter-row">
                <span>{{ recordedParameterLabel(reading.deviceId, reading.parameterCode) }}</span>
                <input v-if="reading.value != null" v-decimal-display v-model.number="reading.value" type="number" step="any" :aria-label="recordedParameterLabel(reading.deviceId, reading.parameterCode)" />
                <input v-else v-model="reading.textValue" :aria-label="recordedParameterLabel(reading.deviceId, reading.parameterCode)" />
              </label>
              <p v-if="productionParameterCount === 0" class="return-empty">原报工未记录工艺参数</p>
            </template>
            <template v-else-if="draft.pqc">
              <article v-for="item in draft.pqc.items" :key="`pqc-device:${item.itemCode}`" class="return-device-row">
                <span v-if="item.selectedEquipmentId != null" class="return-device-check" aria-hidden="true">✓</span><span v-else class="return-device-check is-empty" aria-hidden="true">○</span><strong>{{ item.itemName }}</strong><span>{{ item.selectedEquipmentNumber || '原记录未选择设备' }}</span>
              </article>
              <div class="return-parameter-heading"><h2>检验项目</h2></div>
              <p v-for="item in draft.pqc.items" :key="`pqc-standard:${item.itemCode}`" class="return-parameter-row">{{ item.itemName }}：{{ item.standardText }}</p>
            </template>
          </section>
        </fieldset>

        <section class="return-correction-credentials" aria-label="更正签名信息">
          <label>更正原因<textarea v-model="reason" maxlength="500" aria-label="更正原因" placeholder="请说明本次修改内容"></textarea></label>
      <ElectronicSignatureDialog v-model="signatureOpen" title="签名并重新提交"
        v-model:credential="password" :signature="signatureFields"
        :confirm-action="resubmit" :loading="busy" :blocked="!!materialProgress?.error"
        :field-error="errorText" >
        <p>{{ reason }}</p>
      </ElectronicSignatureDialog>
        </section>
        <footer class="return-correction-footer">
          <div class="return-footer-confirmation"><strong>提交前确认</strong><span>核对原退回记录，填写更正原因并本人签名</span></div>
          <button type="button" :disabled="busy" class="return-reset-button" @click="resetCorrection">撤销修改</button>
          <button type="button" :disabled="busy || !!materialProgress?.error" class="return-submit-button" @click="signatureOpen = true"><span aria-hidden="true">✓</span>{{ busy ? '正在提交' : '重新提交' }}</button>
        </footer>
      </template>
      <p v-else-if="busy" role="status">正在读取上次报工…</p>
    </main>
  </el-dialog>
</template>

<script setup lang="ts">
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import { displayDecimal } from '@/utils/decimalDisplay'
import MaterialCodeLink from '@/components/MaterialCodeLink.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
const approvalInvalidation = useApprovalCenterInvalidationStore()
import { computed, ref, watch, onBeforeUnmount, onDeactivated } from 'vue'
import { useRouter } from 'vue-router'
const router = useRouter()
import { formatDateTimeValue } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'
import {
  listOwnReturns,
  getOwnReturnDetail,
  resubmitOwnProduction,
  resubmitOwnPqc,
  type OwnReturnRow,
  type OwnReturnDetail,
  type OwnReturnCorrectionResult,
  type OwnReturnPqcItem
} from '@/api/mes/pro/processpool/frontlineReturnCorrection'
import type { ReturnedMaterialProgress } from './productionRejectedReport'
const signatureOpen = ref(false)
const signatureFields = createSignature()
interface ReturnCorrectionContext {
  activeOrderId?: number
  routeProcessId?: number
  employeeId?: number
  workOrderCode?: string
  batchCode?: string
  productName?: string
  orderQuantity?: string
  processName?: string
  processSubmittedQuantity?: string
  employeeName?: string
}
const props = defineProps<{ mode: 'production' | 'pqc'; context?: ReturnCorrectionContext; resolveProgress: ReturnedMaterialProgress }>()
const emit = defineEmits<{
  corrected: [result: OwnReturnCorrectionResult]
}>()
const leaderType = computed(() =>
  props.mode === 'pqc' ? ('PQC' as const) : ('PRODUCTION' as const)
)
const visible = ref(false),
  busy = ref(false),
  rows = ref<OwnReturnRow[]>([])
const draft = ref<OwnReturnDetail>(),
  originalDraft = ref<OwnReturnDetail>(),
  result = ref<OwnReturnCorrectionResult>()
const reason = ref(''),
  password = ref(''),
  errorText = ref('')
const newLossReasonIds = ref<Record<string, number | string>>({})
let originalValues = ''
let contextGeneration = 0
const resetContext = () => {
  signatureOpen.value = false
  contextGeneration++
  visible.value = false
  busy.value = false
  rows.value = []
  draft.value = undefined
  originalDraft.value = undefined
  newLossReasonIds.value = {}
  result.value = undefined
  reason.value = ''
  password.value = ''
  errorText.value = ''
  originalValues = ''
}
const captureContext = () => {
  const generation = contextGeneration
  const sessionKey = approvalInvalidation.syncSession().key
  const routeKey = router.currentRoute.value.fullPath
  const mode = props.mode
  return () => generation === contextGeneration && visible.value &&
    approvalInvalidation.isCurrent(sessionKey) && routeKey === router.currentRoute.value.fullPath && mode === props.mode
}
watch(() => [approvalInvalidation.contextKey, router.currentRoute.value.fullPath, props.mode], resetContext, { flush: 'sync' })
watch(visible, (value) => { if (!value) resetContext() }, { flush: 'sync' })
onBeforeUnmount(resetContext)
onDeactivated(resetContext)
const errorMessage = (error: unknown) => (error instanceof Error ? error.message : String(error))
const businessValues = (detail: OwnReturnDetail) => JSON.stringify(detail.production ?? detail.pqc)
const contextForDraft = computed(() => {
  const context = props.context
  const row = draft.value?.row
  if (!context || !row ||
      String(context.activeOrderId) !== String(row.activeOrderId) ||
      String(context.routeProcessId) !== String(row.routeProcessId) ||
      !context.employeeId || context.employeeId !== row.actualEmployeeId) return undefined
  return context
})
const materialProgress = computed(() => {
  const details = draft.value?.production?.materialDetails
  return details?.length ? props.resolveProgress(details, draft.value?.outputMaterialFactors,
    draft.value?.production?.outputQuantity === 0 && productionLossTotal.value > 0) : undefined
})
const outputQuantityRejected = computed(() =>
  props.mode === 'production' && /报工数量|完成数量|产量/.test(draft.value?.row.rejectionReason ?? '')
)
const productionLossTotal = computed(() => {
  const production = draft.value?.production
  if (!production) return 0
  const recorded = production.lossDetails.reduce((total, item) => total + Number(item.quantity), 0)
  return production.materialDetails.reduce((total, material) =>
    !material.lossDetails?.length && material.lossQuantity > 0 ? total + material.lossQuantity : total, recorded)
})
// 原报工合计已包含原物料原因。仅在待签副本中加入本次从零补录的损耗，失败重试不累加。
const applyNewMaterialLosses = (detail: OwnReturnDetail) => {
  const production = detail.production!
  for (const material of production.materialDetails) {
    if (material.lossDetails?.length || !material.lossQuantity) continue
    const selected = newLossReasonIds.value[material.materialId]
    const option = detail.newMaterialLossReasons?.find(item => item.reasonId === selected)
    if (!option) throw new Error(`请为${materialLabel(material.materialId)}选择新增损耗原因`)
    const quantity = material.lossQuantity
    if (!Number.isSafeInteger(quantity) || quantity < 0) throw new Error('新增物料损耗须为正整数')
    const reasonId = option.reasonId
    material.lossDetails = [{ reasonId, quantity }]
    const total = production.lossDetails.find(item => String(item.reasonId) === String(reasonId))
    if (total) total.quantity = Number(total.quantity) + quantity
    else production.lossDetails.push({ reasonId, quantity })
  }
}
const recordedDevices = computed(() => {
  const production = draft.value?.production
  if (!production) return []
  const ids = new Set(Object.keys(draft.value?.productionDisplayNames?.devices ?? {}))
  for (const row of production.deviceParameterReadings) ids.add(String(row.deviceId))
  for (const material of production.materialDetails) {
    if (material.selectedDevice) ids.add(String(material.selectedDevice.deviceId))
    for (const row of material.deviceParameterReadings) ids.add(String(row.deviceId))
  }
  return [...ids]
})
const productionParameterCount = computed(() => {
  const production = draft.value?.production
  if (!production) return 0
  return production.deviceParameterReadings.length +
    production.materialDetails.reduce((total, material) => total + material.deviceParameterReadings.length, 0)
})
const resetCorrection = () => {
  if (busy.value || !originalDraft.value) return
  draft.value = JSON.parse(JSON.stringify(originalDraft.value))
  newLossReasonIds.value = {}
  reason.value = ''
  password.value = ''
  errorText.value = ''
}
const isBoolean = (item: OwnReturnPqcItem) => item.resultType === 'BOOLEAN'
const clearSensitive = () => {
  password.value = ''
}
const close = () => {
  if (!busy.value) {
    password.value = ''
    visible.value = false
  }
}
const open = async () => {
  if (busy.value) return
  if (!checkPermi(['mes:pro-feedback:query'])) {
    errorText.value = '没有读取本人退回待办的权限'
    return
  }
  resetContext()
  visible.value = true
  draft.value = undefined
  result.value = undefined
  password.value = ''
  reason.value = ''
  errorText.value = ''
  busy.value = true
  rows.value = []
  const isCurrent = captureContext()
  try {
    const loaded = await listOwnReturns(leaderType.value, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return
    rows.value = loaded
  } catch (error) {
    if (isCurrent()) errorText.value = errorMessage(error)
  } finally {
    if (isCurrent()) busy.value = false
  }
}
const choose = async (row: OwnReturnRow) => {
  if (busy.value) return
  if (!checkPermi(['mes:pro-feedback:query'])) {
    errorText.value = '没有读取本人退回表单的权限'
    return
  }
  contextGeneration++
  const isCurrent = captureContext()
  busy.value = true
  draft.value = undefined
  result.value = undefined
  errorText.value = ''
  password.value = ''
  reason.value = ''
  try {
    const selectedRow = { ...row }
    const detail = await getOwnReturnDetail(selectedRow, leaderType.value, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return
    if (
      !detail?.row ||
      ['returnTaskId', 'eventId', 'activeOrderId', 'rejectedReviewId', 'expectedRevisionId',
        'workOrderId', 'routeId', 'routeProcessId', 'processId', 'actualEmployeeId'].some(
        (key) => detail.row[key as keyof OwnReturnRow] !== selectedRow[key as keyof OwnReturnRow]
      )
    )
      throw Error('退回轮次已变化，请重新打开待办')
    if (props.mode === 'production' ? !detail.production : !detail.pqc)
      throw Error('退回表单正式字段缺失')
    newLossReasonIds.value = {}
    originalDraft.value = JSON.parse(JSON.stringify(detail))
    draft.value = JSON.parse(JSON.stringify(detail))
    originalValues = businessValues(detail)
  } catch (error) {
    if (isCurrent()) errorText.value = errorMessage(error)
  } finally {
    if (isCurrent()) busy.value = false
  }
}
const openTask = async (query: Record<string, unknown>) => {
  if (busy.value) return
  const previousGeneration = contextGeneration
  await open()
  if (contextGeneration !== previousGeneration + 1 || !visible.value || errorText.value) return
  const queryId = (key: string) =>
    typeof query[key] === 'string' && /^[1-9]\d*$/.test(query[key] as string)
      ? (query[key] as string)
      : ''
  const taskId = queryId('returnTaskId')
  const cycleId = queryId('activeOrderId')
  const eventId = queryId('eventId')
  const reviewId = queryId('rejectedReviewId')
  if (
    !taskId ||
    !cycleId ||
    !eventId ||
    !reviewId ||
    queryId('handoffTaskId') !== taskId ||
    queryId('roundId') !== reviewId ||
    query.handoffType !== `${leaderType.value}_RETURN`
  ) {
    errorText.value = '退回通知上下文无效，请从本人待办重新打开'
    return
  }
  const exactId = (value: unknown) =>
    typeof value === 'string' && /^[1-9]\d*$/.test(value)
      ? value
      : typeof value === 'number' && Number.isSafeInteger(value) && value > 0
        ? String(value)
        : ''
  const matches = rows.value.filter(
    (row) =>
      row.returnTaskId === taskId &&
      exactId(row.activeOrderId) === cycleId &&
      exactId(row.eventId) === eventId &&
      exactId(row.rejectedReviewId) === reviewId
  )
  if (matches.length !== 1) {
    errorText.value = '该退回待办已失效或不属于本人当前周期，请重新查看待办'
    return
  }
  await choose(matches[0])
}
const openSelected = async (row: OwnReturnRow) => {
  if (busy.value) return
  resetContext()
  visible.value = true
  await choose(row)
}
const resubmit = async () => {
  if (busy.value) return
  errorText.value = ''
  if (!checkPermi(['mes:pro-feedback:query'])) {
    errorText.value = '没有本人退回表单的访问权限'
    password.value = ''
    return
  }
  if (!draft.value) {
    errorText.value = '请先打开本人退回表单'
    password.value = ''
    return
  }
  if (businessValues(draft.value) === originalValues) {
    errorText.value = '请实际修改至少一个业务值'
    password.value = ''
    return
  }
  if (!reason.value.trim() || !password.value) {
    errorText.value = '请填写更正原因和本人签名凭据'
    password.value = ''
    return
  }
  const isCurrent = captureContext()
  busy.value = true
  try {
    const detail: OwnReturnDetail = JSON.parse(JSON.stringify(draft.value)),
      context = {
        activeOrderId: detail.row.activeOrderId,
        rejectedReviewId: detail.row.rejectedReviewId,
        expectedRevisionId: detail.row.expectedRevisionId
      }
    const progress = materialProgress.value
    if (detail.production && progress) {
      if (progress.quantity === undefined) throw new Error(progress.error)
      detail.production.outputQuantity = progress.quantity
      applyNewMaterialLosses(detail)
    }
    const signed = {
      eventId: detail.row.eventId,
      changeReason: reason.value.trim(),
      signaturePassword: password.value
    }
    const approvalEvent = approvalInvalidation.captureEdhrSuccess({ sourceTaskType: 'ACTIVE_ORDER_HANDOFF', sourceTaskId: String(detail.row.returnTaskId), businessSourceType: 'PROCESS_POOL_EVENT', businessSourceId: String(detail.row.eventId) })
    const options = { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent, isSuccessReceiptContextCurrent: () => approvalInvalidation.isCurrent(approvalEvent.session.key) }
    const saved =
      props.mode === 'production'
        ? await resubmitOwnProduction({
            ...signatureFields.capture(), ...context,
            correction: { ...JSON.parse(JSON.stringify(detail.production!)), ...signed }
          }, options)
        : await resubmitOwnPqc({
            ...signatureFields.capture(), ...context,
            correction: {
              ...signed,
              actualInspectionQuantity: detail.pqc!.actualInspectionQuantity,
              scrapQuantity: detail.pqc!.scrapQuantity,
              itemResults: detail.pqc!.items.map((item) => ({
                itemCode: item.itemCode,
                selectedEquipmentId: item.selectedEquipmentId,
                selectedEquipmentNumber: item.selectedEquipmentNumber,
                sampleValues: [...item.sampleValues]
              }))
            }
          }, options)
    if (
      !saved ||
      saved.eventId !== detail.row.eventId ||
      !(saved.revisionId > 0) ||
      !saved.changes?.length
    )
      throw Error('重提结果缺少正式修订或业务差异，请核对后操作')
    approvalInvalidation.publishEdhrSuccess(approvalEvent)
    if (!isCurrent()) return
    if (props.mode === 'production') {
      resetContext()
    } else {
      result.value = saved
      rows.value = rows.value.filter((row) => row.eventId !== saved.eventId)
    }
    signatureOpen.value = false
    emit('corrected', saved)
  } catch (error) {
    if (isCurrent()) errorText.value = errorMessage(error)
  } finally {
    if (isCurrent()) password.value = ''
    if (isCurrent()) busy.value = false
  }
}
defineExpose({ openSelected, openTask })

const recordedObjectLabel = (group: 'materials' | 'lossReasons' | 'devices', id: number | string, kind: string) => {
  if (!draft.value?.productionDisplayNames) return '原记录名称信息未返回，请刷新或联系管理员'
  const recorded = draft.value.productionDisplayNames[group]?.[String(id)]
  if (!recorded?.name) return `历史未记录${kind}名称，请展开技术标识核查`
  return group === 'lossReasons' || !recorded.code ? recorded.name : `${recorded.name}（${recorded.code}）`
}
const materialLabel = (id: number | string) => recordedObjectLabel('materials', id, '物料')
const recordedParameterLabel = (deviceId: string, code: string) => {
  if (!draft.value?.productionDisplayNames) return '原记录参数名称信息未返回，请刷新或联系管理员'
  const recorded = draft.value.productionDisplayNames.parameters?.[`${deviceId}:${code}`]
  return recorded?.name ? `${recorded.name}（${code}）` : '历史未记录参数名称，请展开技术标识核查'
}
</script>

<style scoped>
:global(.frontline-return-correction-dialog.el-dialog) {
  position: fixed;
  inset: 0;
  display: flex;
  flex-direction: column;
  width: 100vw !important;
  height: 100vh;
  max-height: 100vh;
  padding: 0;
  margin: 0 !important;
  overflow: hidden;
  border-radius: 0;
  background: #edf3f0;
}
:global(.frontline-return-correction-dialog .el-dialog__header) { display: none; }
:global(.frontline-return-correction-dialog .el-dialog__body) {
  display: flex;
  flex: 1;
  min-height: 0;
  box-sizing: border-box;
  overflow: hidden;
  padding: clamp(8px, 1vw, 18px);
}
.return-correction-page {
  display: grid;
  grid-template-rows: auto auto minmax(0, 1fr) auto auto;
  gap: clamp(8px, 1vw, 14px);
  width: min(100%, 1800px);
  height: 100%;
  flex: 1;
  min-width: 0;
  min-height: 0;
  margin: 0 auto;
  color: #111827;
  font-family: Arial, "Microsoft YaHei", sans-serif;
}
.return-page-header,
.return-rejection-banner,
.return-data-card,
.return-correction-credentials,
.return-correction-footer,
.return-result-card {
  border: 1px solid #d7e2dd;
  border-radius: 18px;
  background: #fff;
  box-shadow: 0 3px 12px rgb(37 61 51 / 7%);
}
.return-page-header {
  display: grid;
  grid-template-columns: 56px minmax(180px, 1.4fr) 1px minmax(170px, 1fr) 1px minmax(100px, auto) auto;
  align-items: center;
  gap: clamp(10px, 1vw, 20px);
  min-height: 78px;
  padding: 10px clamp(14px, 1.5vw, 26px);
}
.return-order-icon { display: grid; width: 52px; height: 52px; place-items: center; border-radius: 12px; color: #fff; background: #0c8c68; font-size: 34px; }
.return-order-summary { display: grid; gap: 2px; min-width: 0; }
.return-order-summary strong { overflow: hidden; color: #3f4b50; font-size: clamp(17px, 1.55vw, 27px); text-overflow: ellipsis; white-space: nowrap; }
.return-order-summary span { overflow: hidden; color: #57636a; font-size: clamp(14px, 1.25vw, 21px); text-overflow: ellipsis; white-space: nowrap; }
.return-header-divider { width: 1px; height: 48px; background: #dbe4e0; }
.return-process-summary { display: grid; justify-items: center; gap: 2px; min-width: 0; color: #07815f; text-align: center; }
.return-process-summary strong { overflow: hidden; font-size: clamp(19px, 1.8vw, 30px); text-overflow: ellipsis; white-space: nowrap; }
.return-process-summary span { color: #59666c; font-size: clamp(12px, 1vw, 17px); }
.return-employee { font-size: clamp(16px, 1.35vw, 23px); font-weight: 700; white-space: nowrap; }
.return-exit-button { min-height: 48px; padding: 0 18px; border: 1px solid #cbd7d1; border-radius: 12px; background: #fff; color: #3e4d49; font-size: 16px; cursor: pointer; }
.return-rejection-banner {
  display: grid;
  grid-template-columns: 58px minmax(0, 1fr);
  align-items: center;
  gap: 18px;
  min-height: 88px;
  padding: 12px clamp(14px, 1.5vw, 26px);
  border-color: #f2a0a8;
  background: linear-gradient(100deg, #fff0f1, #fffafa 65%, #fff);
}
.return-rejection-icon { display: grid; width: 52px; height: 52px; place-items: center; border-radius: 50%; color: #fff; background: #d91f32; font-size: 38px; font-weight: 800; }
.return-rejection-copy { display: flex; align-items: center; gap: 20px; min-width: 0; }
.return-rejection-copy > strong { flex: 0 0 auto; color: #c8192e; font-size: clamp(22px, 2vw, 34px); white-space: nowrap; }
.return-rejection-divider { align-self: stretch; width: 1px; min-height: 44px; background: #e76a76; }
.return-rejection-copy p, .return-rejection-copy small { margin: 0; }
.return-rejection-copy p { max-height: 4.2em; overflow: auto; overflow-wrap: anywhere; font-size: clamp(15px, 1.35vw, 22px); font-weight: 650; line-height: 1.4; }
.return-rejection-copy small { display: block; margin-top: 4px; color: #667079; font-size: 14px; }
.return-correction-workspace { display: grid; grid-template-columns: 1.12fr .85fr 1fr; gap: clamp(8px, 1vw, 14px); min-width: 0; min-height: 0; margin: 0; padding: 0; border: 0; }
.return-data-card { display: flex; flex-direction: column; min-width: 0; min-height: 0; overflow: auto; padding: clamp(12px, 1vw, 18px); }
.return-card-heading { display: flex; align-items: center; justify-content: space-between; gap: 10px; min-height: 42px; margin-bottom: 10px; }
.return-card-heading h2, .return-parameter-heading h2 { display: flex; align-items: center; gap: 9px; margin: 0; font-size: clamp(18px, 1.55vw, 27px); line-height: 1.2; }
.return-card-icon { color: #07815f; font-size: 27px; }
.return-card-icon.is-warning { color: #e99b15; }
.return-card-total { color: #111827; font-size: clamp(14px, 1vw, 18px); white-space: nowrap; }
.return-card-total strong { margin: 0 4px; color: #07815f; font-size: clamp(24px, 2vw, 36px); }
.return-loss-card .return-card-total strong { color: #e69213; }
.return-table-heading { display: grid; grid-template-columns: 52px minmax(80px, 1fr) minmax(180px, auto); align-items: center; min-height: 42px; padding: 0 12px; border-radius: 8px; background: #edf4f6; color: #48535a; font-size: clamp(13px, 1.05vw, 18px); font-weight: 700; }
.return-loss-card .return-table-heading { grid-template-columns: minmax(0, 1fr) minmax(130px, .8fr); }
.return-product-row { display: grid; grid-template-columns: 52px minmax(100px, 1fr) minmax(170px, auto); align-items: center; gap: 8px; margin-top: 10px; padding: 12px 8px; border-bottom: 1px solid #e4e9e7; }
.return-product-row.is-rejected { border: 1px solid #f2b1b6; border-radius: 12px; background: #fff1f2; }
.return-row-number { color: #66727a; font-size: 18px; text-align: center; }
.return-product-name { display: grid; gap: 3px; min-width: 0; }
.return-product-name strong { font-size: clamp(15px, 1.25vw, 21px); overflow-wrap: anywhere; }
.return-product-name small { color: #647078; font-size: 13px; }
.return-stepper { display: grid; grid-template-columns: 46px minmax(62px, 1fr) 46px auto; align-items: center; min-width: 0; overflow: hidden; border: 1px solid #cbd7d3; border-radius: 12px; background: #fff; }
.return-stepper button { height: 46px; border: 0; color: #07815f; background: #e8f6f2; font-size: 24px; font-weight: 700; cursor: pointer; }
.return-stepper button:first-child { color: #535f64; background: #eef2f3; }
.return-stepper button:disabled { color: #aab4b2; cursor: not-allowed; }
.return-stepper input { box-sizing: border-box; width: 100%; min-width: 0; height: 46px; border: 0; border-right: 1px solid #dfe7e3; border-left: 1px solid #dfe7e3; border-radius: 0; color: #111; background: #fff; font-size: clamp(20px, 1.8vw, 30px); font-weight: 750; text-align: center; }
.return-stepper span { padding: 0 8px; font-size: 15px; }
.return-product-row.is-rejected .return-stepper { border-color: #d91f32; }
.return-field-error { grid-column: 3; margin: 0; color: #c8192e; font-size: 14px; font-weight: 700; }
.return-correction-hint, .return-empty { color: #6b777b; font-size: 14px; }
.return-loss-row { display: grid; grid-template-columns: minmax(100px, 1fr) minmax(130px, .8fr); align-items: center; gap: 8px; min-height: 50px; padding: 4px 8px; border-bottom: 1px solid #e6ebea; font-size: clamp(14px, 1.15vw, 19px); }
.return-stepper.is-compact { grid-template-columns: 38px minmax(48px, 1fr) 38px; border-radius: 9px; }
.return-stepper.is-compact button, .return-stepper.is-compact input { height: 38px; font-size: 19px; }
.return-loss-row > select, .return-loss-row > input, .return-inline-field input, .return-parameter-row input, .return-samples input, .return-samples select { box-sizing: border-box; width: 100%; min-width: 0; min-height: 38px; padding: 6px 9px; border: 1px solid #cbd7d3; border-radius: 8px; background: #fbfdfc; font-size: 17px; }
.return-material-loss { margin: 10px 0; padding: 8px; border: 1px solid #e2e9e5; border-radius: 10px; }
.return-material-loss h3, .return-item-card h3 { margin: 2px 0 6px; font-size: 16px; }
.return-device-row { display: grid; grid-template-columns: 25px minmax(70px, auto) minmax(90px, 1fr); align-items: center; gap: 8px; min-height: 42px; padding: 4px 7px; border-bottom: 1px solid #e7ecea; font-size: 15px; }
.return-device-row strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.return-device-row > span:last-child { text-align: right; }
.return-device-check { display: grid; width: 22px; height: 22px; place-items: center; border-radius: 5px; color: #fff; background: #11896a; font-weight: 700; }
.return-device-check.is-empty { color: #7a8582; background: #eef2f0; }
.return-result-close { margin: 8px 0; padding: 8px 16px; border: 1px solid #cad6d1; border-radius: 8px; background: #fff; cursor: pointer; }
.return-error-close { position: fixed; z-index: 10001; top: 74px; left: 50%; margin: 8px 0; transform: translateX(-50%); padding: 8px 16px; border: 1px solid #cad6d1; border-radius: 8px; background: #fff; cursor: pointer; }
.return-parameter-heading { margin-top: 14px; padding: 8px 0; border-bottom: 1px solid #e1e8e4; }
.return-parameter-heading h2 { font-size: clamp(17px, 1.35vw, 23px); }
.return-parameter-group { margin: 9px 0 3px; color: #5c686c; font-size: 14px; }
.return-parameter-row { display: grid; grid-template-columns: minmax(100px, .9fr) minmax(100px, 1.1fr); align-items: center; gap: 8px; min-height: 44px; font-size: clamp(14px, 1.1vw, 18px); }
.return-correction-credentials { display: grid; grid-template-columns: minmax(220px, 1fr) minmax(220px, .7fr); align-items: center; gap: 14px; padding: 8px 14px; }
.return-correction-credentials > label { display: grid; grid-template-columns: auto minmax(0, 1fr); align-items: center; gap: 10px; font-weight: 700; }
.return-correction-credentials textarea { box-sizing: border-box; width: 100%; min-height: 42px; max-height: 72px; resize: vertical; padding: 8px 10px; border: 1px solid #cbd7d3; border-radius: 8px; font: inherit; font-weight: 400; }
.return-correction-footer { display: grid; grid-template-columns: minmax(200px, 1fr) minmax(145px, .25fr) minmax(220px, .55fr); align-items: center; gap: 14px; min-height: 72px; padding: 8px 14px; }
.return-footer-confirmation { display: grid; grid-template-columns: auto 1fr; align-items: center; gap: 14px; }
.return-footer-confirmation strong { font-size: clamp(18px, 1.55vw, 26px); white-space: nowrap; }
.return-footer-confirmation span { padding-left: 14px; border-left: 1px solid #cbd5d1; color: #4c595e; font-size: 14px; }
.return-reset-button, .return-submit-button { min-height: 54px; border: 1px solid #cbd7d3; border-radius: 12px; background: #fff; font-size: clamp(18px, 1.6vw, 27px); cursor: pointer; }
.return-submit-button { border: 0; color: #fff; background: #078b68; font-size: clamp(22px, 2.1vw, 36px); font-weight: 750; }
.return-submit-button span { margin-right: 12px; }
.return-reset-button:disabled, .return-submit-button:disabled { opacity: .65; cursor: wait; }
.return-result-card { align-self: start; padding: 22px; }
.return-result-card h1 { margin: 0 0 8px; }

.return-error { position: fixed; z-index: 10000; top: 12px; left: 50%; box-sizing: border-box; width: min(720px, calc(100vw - 32px)); margin: 0; padding: 9px 14px; transform: translateX(-50%); border: 1px solid #f2b4ba; border-radius: 8px; color: #b42318; background: #fff1f2; white-space: pre-wrap; }
.return-inline-field { display: flex; align-items: center; gap: 10px; margin: 12px 0; }
.return-inline-field input { width: 110px; min-height: 38px; padding: 6px; border: 1px solid #cbd7d3; border-radius: 8px; }
.return-item-card { margin-top: 12px; padding: 10px; border: 1px solid #dfe7e3; border-radius: 10px; }
.return-item-card p { margin: 5px 0; color: #59656b; }
.return-samples { display: grid; grid-template-columns: repeat(auto-fit, minmax(110px, 1fr)); gap: 8px; }
.return-samples label { display: grid; gap: 4px; font-size: 13px; }
@media (max-width: 1050px) {
  .return-correction-workspace { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); overflow: auto; }
  .return-equipment-card { grid-column: 1 / -1; }
  .return-correction-page { grid-template-rows: auto auto minmax(320px, 1fr) auto auto; overflow: auto; }
  :global(.frontline-return-correction-dialog .el-dialog__body) { overflow: auto; }
}
@media (max-width: 700px) {
  .return-correction-page { display: flex; flex-direction: column; overflow: auto; }
  .return-page-header { grid-template-columns: 42px minmax(0, 1fr) auto; gap: 8px; padding: 9px; }
  .return-order-icon { width: 40px; height: 40px; font-size: 26px; }
  .return-header-divider, .return-process-summary, .return-employee { display: none; }
  .return-exit-button { min-height: 40px; padding: 0 9px; font-size: 13px; }
  .return-rejection-banner { grid-template-columns: 40px minmax(0, 1fr); gap: 10px; padding: 10px; }
  .return-rejection-icon { width: 38px; height: 38px; font-size: 28px; }
  .return-rejection-copy { align-items: flex-start; flex-direction: column; gap: 6px; }
  .return-rejection-divider { display: none; }
  .return-correction-workspace { display: flex; flex-direction: column; overflow: visible; }
  .return-data-card { min-height: 180px; overflow: visible; }
  .return-product-row { grid-template-columns: 34px minmax(90px, 1fr); }
  .return-product-row .return-stepper { grid-column: 2; }
  .return-field-error { grid-column: 2; }
  .return-correction-credentials, .return-correction-footer { display: flex; flex-direction: column; align-items: stretch; }
  .return-correction-credentials > label { grid-template-columns: 1fr; }
  .return-footer-confirmation { grid-template-columns: 1fr; }
  .return-footer-confirmation span { padding: 0; border: 0; }
}
</style>
