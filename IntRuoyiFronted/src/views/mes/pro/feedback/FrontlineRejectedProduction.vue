<template>
  <main class="rejected-report" data-production-rejected-report>
    <section class="rejection" role="status" aria-label="报工已撤回批准">
      <strong class="badge"><Icon icon="ep:warning-filled" :size="68" />报工已撤回批准</strong>
      <div class="review">
        <strong :title="record.event.submissionReviewRemark">撤回原因：{{ record.event.submissionReviewRemark }}</strong>
        <div>
          <span>撤回人：{{ record.event.submissionReviewLeaderUserName }}</span>
          <time>{{ formatDateTimeValue(record.event.submissionReviewedAt).slice(0, 16) }}</time>
        </div>
      </div>
    </section>
    <section class="columns">
      <section class="card product">
        <header>
          <h2><Icon icon="ep:box" :size="38" />产品报工</h2>
          <span v-if="materialProgress">折算工序进度 <b>{{ displayDecimal(materialProgress.quantity ?? '—') }}</b> 支</span>
          <span v-else>本次报工 <b>{{ displayDecimal(draft.outputQuantity) }}</b> 支</span>
        </header>
        <template v-if="materialProgress">
          <div class="product-grid titles"><span>序号</span><span>物料名称</span><span>产出数量（支）</span></div>
          <div v-for="(item, index) in draft.materials" :key="item.materialId" class="product-grid attention">
            <span class="index">{{ String(index + 1).padStart(2, '0') }}</span>
            <div class="name">{{ item.name }}</div>
            <div class="stepper">
              <button type="button" :aria-label="item.name + '产出数量减少'" :disabled="item.outputQuantity <= 0" @click="item.outputQuantity--">−</button>
              <input v-decimal-display v-model.number="item.outputQuantity" type="number" min="0" step="1" :aria-label="item.name + '产出数量'" />
              <button type="button" :aria-label="item.name + '产出数量增加'" @click="item.outputQuantity++">+</button>
            </div>
          </div>
          <strong class="verify" role="status"><Icon icon="ep:warning-filled" :size="28" />{{ materialProgress.error || '请核对产出数量' }}</strong>
        </template>
        <template v-else>
          <div class="product-grid titles"><span>序号</span><span>产品名称</span><span>本次报工（支）</span></div>
          <div class="product-grid attention">
            <span class="index">01</span>
            <div class="name">{{ product }}<small>订单数量：{{ displayDecimal(quantity) }} 支</small></div>
            <div>
              <div class="stepper">
                <button type="button" aria-label="减少报工数量" :disabled="draft.outputQuantity <= 1" @click="draft.outputQuantity--">−</button>
                <input v-decimal-display v-model.number="draft.outputQuantity" type="number" min="1" step="1" aria-label="更正报工数量" />
                <button type="button" aria-label="增加报工数量" @click="draft.outputQuantity++">+</button>
              </div>
              <strong class="verify"><Icon icon="ep:warning-filled" :size="28" />请核对报工数量</strong>
            </div>
          </div>
        </template>
      </section>
      <section class="card loss">
        <header>
          <h2><Icon icon="ep:warning-filled" :size="38" />损耗登记</h2>
          <span>合计 <b>{{ displayDecimal(totalLoss) }}</b> 支</span>
        </header>
        <div class="loss-grid titles"><span>损耗原因</span><span>损耗数量（支）</span></div>
        <section v-for="group in lossGroups" :key="group.key">
          <h3 v-if="group.name">{{ group.name }}</h3>
          <div v-for="loss in group.rows" :key="loss.reasonId" class="loss-grid loss-row">
            <span>{{ loss.name }}</span>
            <div class="stepper">
              <button type="button" :disabled="loss.quantity <= 0" :aria-label="'减少' + loss.name" @click="loss.quantity--">−</button>
              <input v-decimal-display v-model.number="loss.quantity" type="number" min="0" :aria-label="loss.name + '数量'" />
              <button type="button" :aria-label="'增加' + loss.name" @click="loss.quantity++">+</button>
            </div>
          </div>
        </section>
        <p v-if="!lossGroups.length">原报工未记录损耗</p>
      </section>
      <div class="equipment">
        <section class="card devices">
          <header>
            <h2><Icon icon="ep:monitor" :size="34" />设备选择</h2>
            <span>已选 <b>{{ draft.devices.length }}</b> 台</span>
          </header>
          <button
            v-for="device in draft.devices"
            :key="device.deviceId"
            type="button"
            class="device"
            :aria-pressed="currentDevice === device.deviceId"
            @click="currentDevice = device.deviceId"
          >
            <Icon icon="ep:select" :size="24" />{{ device.deviceCode }}
            <span v-if="device.metering != null" :class="{ invalid: !device.metering }">
              <Icon :icon="device.metering ? 'ep:select' : 'ep:warning-filled'" :size="24" />
              {{ device.metering ? '在计量有效期内' : '不在计量有效期内' }}
            </span>
          </button>
          <p v-if="!draft.devices.length">原报工未选择设备</p>
        </section>
        <section class="card parameters">
          <header><h2><Icon icon="ep:operation" :size="34" />工艺参数</h2></header>
          <div v-for="[key, row] of readings" :key="key" class="parameter">
            <div class="name">{{ row.parameterName }}<small v-if="range(row)">目标范围：{{ range(row) }} {{ row.unit }}</small></div>
            <select v-if="row.textValue != null && row.optionValues?.length" v-model="row.textValue" :aria-label="row.parameterName">
              <option v-for="option of row.optionValues" :key="option" :value="option">{{ option }}</option>
            </select>
            <input v-else-if="row.textValue != null" v-model="row.textValue" :aria-label="row.parameterName" />
            <select v-else-if="row.valueType === 'BOOLEAN'" v-model="row.value" :aria-label="row.parameterName">
              <option :value="1">是</option><option :value="0">否</option>
            </select>
            <div v-else class="stepper">
              <button type="button" :aria-label="'减少' + row.parameterName" @click="row.value = Number(row.value) - 1">−</button>
              <input v-decimal-display v-model.number="row.value" type="number" step="any" :aria-label="row.parameterName" />
              <button type="button" :aria-label="'增加' + row.parameterName" @click="row.value = Number(row.value) + 1">+</button>
            </div>
            <span>{{ row.unit }}</span>
          </div>
          <p v-if="!readings.length">原报工未记录该设备的工艺参数</p>
        </section>
      </div>
    </section>
    <footer class="card">
      <h2>提交前确认</h2>
      <div class="checks">
        <button v-for="item in record.snapshot.clearanceConfirmations" :key="item.key" type="button" @click="showCheck(item)">
          <Icon :icon="item.confirmed ? 'ep:circle-check-filled' : 'ep:circle-close'" :size="43" :class="{ invalid: !item.confirmed }" />
          {{ item.label }}确认<Icon icon="ep:arrow-right" :size="25" />
        </button>
      </div>
      <button type="button" class="undo" @click="undo"><Icon icon="ep:refresh-left" :size="38" />撤销修改</button>
      <button type="button" class="submit" :disabled="!!materialProgress?.error" @click="openDialog('sign')"><Icon icon="ep:check" :size="54" />修改并重新提交</button>
    </footer>
    <div v-if="dialog" class="mask" @click.self="closeDialog" @keydown.esc.stop="closeDialog">
      <section class="popup card" role="dialog" aria-modal="true" aria-labelledby="return-dialog-title">
        <header>
          <h2 id="return-dialog-title">{{ dialog === 'sign' ? '确认重新提交' : check?.label + '确认' }}</h2>
          <button ref="closeButton" type="button" :disabled="saving" aria-label="关闭" @click="closeDialog"><Icon icon="ep:close" :size="28" /></button>
        </header>
        <template v-if="dialog === 'check'">
          <p>原报工：{{ check?.confirmed ? '已确认' : '未确认' }}</p><p>{{ check?.description }}</p>
        </template>
        <template v-else>
          <p>请{{ employeeSigns ? '原签名员工 ' + record.event.actualEmployeeUserName : '责任班长' }}核对以下内容并签名。</p>
          <p v-for="line in differences" :key="line">{{ line }}</p>
          <p v-if="!differences.length">报工数据未修改，请核对原记录。</p>
          <label>更正原因<textarea v-model="reason" :disabled="saving" maxlength="500"></textarea></label>
      <ElectronicSignatureDialog v-model="signatureOpen" title="确认重新提交"
        v-model:credential="password" :signature="signatureFields"
        :confirm-action="submit" :loading="saving"
        :field-error="error" :credential-label="employeeSigns ? '原员工签名' : '班长签名'" :input-attrs="{ frontlineScope: employeeSigns ? signatureScope : undefined }">
        <p>{{ reason }}</p>
      </ElectronicSignatureDialog>
          <p v-if="error" role="alert" class="invalid">{{ error }}</p>
          <button type="button" class="submit" :disabled="saving" @click="signatureOpen = true">{{ saving ? '提交中…' : '确认重新提交' }}</button>
        </template>
      </section>
    </div>
  </main>
</template>

<script setup lang="ts">
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import { displayDecimal } from '@/utils/decimalDisplay'
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { handoffNavigationContext } from '@/api/mes/pro/handoff'
import { correctProcessPoolProductionReport } from '@/api/mes/pro/processpool/eventRevision'
import type { ProcessPoolTimelineDeviceParameterReadingVO } from '@/api/mes/pro/processpool'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { formatParameterRanges, inParameterRanges, parameterReadingError } from '../shared/parameterRanges'
import { formatDateTimeValue } from '@/utils/formatTime'
import { buildReturnRequest, createReturnDraft, isProductionReturnTask, type ProductionReturn, type ProductionReturnScope, type ReturnedMaterialProgress } from './productionRejectedReport'
const signatureOpen = ref(false)
const signatureFields = createSignature()

const props = defineProps<{
  record: ProductionReturn
  scope: ProductionReturnScope
  reasons: { key: string; label: string }[]
  resolveProgress: ReturnedMaterialProgress
  materialFactors: Record<string, number | null | undefined>
  product: string
  quantity: string
}>()
const emit = defineEmits<{ corrected: []; lock: [value: boolean] }>()
const approval = useApprovalCenterInvalidationStore()
const original = createReturnDraft(props.record, props.reasons)
const draft = ref(createReturnDraft(props.record, props.reasons))
const materialProgress = computed(() => draft.value.materials.length
  ? props.resolveProgress(draft.value.materials, props.materialFactors,
      original.outputQuantity === 0 && Number(props.record.event.lossQuantity) > 0)
  : undefined)
const employeeSigns = props.scope.identityDomain === 'SYSTEM_USER'
const { activeOrderId, routeId, routeProcessId, processId, actualEmployeeId, identityDomain } = props.scope
const signatureScope = { activeOrderId, routeId, routeProcessId, processId, actualEmployeeId, identityDomain }
const currentDevice = ref(original.devices[0]?.deviceId)
const readings = computed(() => [...draft.value.parameters].filter(([, row]) =>
  !currentDevice.value || String(row.deviceId) === currentDevice.value))
const lossGroups = computed(() => [
  { key: 'report', name: '', rows: draft.value.losses },
  ...draft.value.materials.map(item => ({ key: item.materialId, name: item.name, rows: item.losses }))
].filter(group => group.rows.length))
const totalLoss = computed(() => Number(lossGroups.value.flatMap(group => group.rows)
  .reduce((sum, item) => sum + Number(item.quantity), 0).toFixed(3)))
const range = (row: ProcessPoolTimelineDeviceParameterReadingVO) => {
  if (row.ranges) {
    const outside = row.value != null && row.value !== '' && !inParameterRanges(row.ranges, Number(row.value))
    return formatParameterRanges(row) + (outside ? '（已越界）' : '')
  }
  const { lowerLimit, upperLimit } = row
  if (lowerLimit != null && upperLimit != null) return lowerLimit + ' - ' + upperLimit
  if (lowerLimit != null) return '≥ ' + lowerLimit
  if (upperLimit != null) return '≤ ' + upperLimit
  return ''
}
const differences = computed(() => {
  const lines: string[] = []
  const compare = (label: string, before: unknown, after: unknown) => {
    if (String(before) !== String(after)) lines.push(label + '：' + displayDecimal(before) + ' → ' + displayDecimal(after))
  }
  if (materialProgress.value) compare('折算工序进度', original.outputQuantity, materialProgress.value.quantity)
  else compare('报工数量', original.outputQuantity, draft.value.outputQuantity)
  draft.value.losses.forEach((row, i) => compare('损耗 · ' + row.name, original.losses[i].quantity, row.quantity))
  draft.value.materials.forEach((item, i) => {
    const before = original.materials[i]
    compare(item.name + '产出数量', before.outputQuantity, item.outputQuantity)
    item.losses.forEach((row, j) => compare(item.name + ' · ' + row.name, before.losses[j].quantity, row.quantity))
  })
  draft.value.parameters.forEach((row, key) => {
    const before = original.parameters.get(key)!
    compare(row.deviceCode + ' · ' + row.parameterName, before.textValue ?? before.value, row.textValue ?? row.value)
  })
  return lines
})
const dialog = ref<'sign' | 'check'>()
const check = ref<NonNullable<ProductionReturn['snapshot']['clearanceConfirmations']>[number]>()
const closeButton = ref<HTMLButtonElement>()
const reason = ref('')
const password = ref('')
const saving = ref(false)
const error = ref('')
let active = true
onBeforeUnmount(() => {
  active = false
  password.value = ''
  emit('lock', false)
})
const openDialog = (name: NonNullable<typeof dialog.value>) => {
  dialog.value = name
  emit('lock', true)
  nextTick(() => closeButton.value?.focus())
}
const showCheck = (item: NonNullable<typeof check.value>) => {
  check.value = item
  openDialog('check')
}
const closeDialog = () => {
  if (saving.value) return
  password.value = ''
  error.value = ''
  dialog.value = undefined
  emit('lock', false)
}
const undo = () => {
  draft.value = createReturnDraft(props.record, props.reasons)
  reason.value = ''
  closeDialog()
}
const submit = async () => {
  if (saving.value || dialog.value !== 'sign') return
  saving.value = true
  error.value = ''
  try {
    const { task, event } = props.record
    for (const row of draft.value.parameters.values()) {
      if (!row.ranges || row.value == null || row.value === '') continue
      const issue = parameterReadingError(row, Number(row.value))
      if (issue) throw new Error(`${row.parameterName || row.parameterCode}：${issue}`)
    }
    const progress = materialProgress.value
    if (progress && progress.quantity === undefined) throw new Error(progress.error)
    const correction = progress ? { ...draft.value, outputQuantity: progress.quantity } : draft.value
    const request = buildReturnRequest(props.record, correction, reason.value, password.value)
    const success = approval.captureHandoffSourceSuccess('PROCESS_POOL_EVENT', event.id)
    const context = await handoffNavigationContext(task.id)
    if (!active || !approval.isCurrent(success.session.key)) return
    if (!context.current || !context.processable || !context.profileLeaderCorrection ||
        !isProductionReturnTask(context.task, props.scope) || String(context.task.id) !== String(task.id) ||
        String(context.task.sourceId) !== String(event.id) || String(context.task.roundId) !== String(task.roundId)) {
      throw new Error('该次报工的整改待办已变化，请刷新核对。')
    }
    const revision = await correctProcessPoolProductionReport({ ...request, ...signatureFields.capture() })
    if (!Number.isSafeInteger(revision) || revision <= 0) throw new Error('未收到有效的报工更正结果，请联系班长核对。')
    signatureOpen.value = false
    approval.publishEdhrSuccess(success)
    if (active && approval.isCurrent(success.session.key)) emit('corrected')
  } catch (cause) {
    if (active) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    password.value = ''
    saving.value = false
  }
}
</script>

<style scoped lang="scss">
.rejected-report {
  display: grid;
  min-height: 0;
  grid-template-rows: 114px minmax(0, 1fr) 116px;
  gap: 15px;
  color: #0d1518;
  font-size: 23px;
  button { display: inline-flex; align-items: center; justify-content: center; gap: 10px; border: 0; background: transparent; cursor: pointer; }
  button:disabled { cursor: not-allowed; opacity: .55; }
  .card, .rejection { min-width: 0; min-height: 0; border: 1px solid #d1ded8; border-radius: 20px; background: white; box-shadow: 0 5px 13px #29483a10; }
  .rejection { display: flex; align-items: center; gap: 44px; padding: 0 30px; color: #cd1427; background: #fff1f2; border-color: #fe929c; box-shadow: none; }
  .badge { display: flex; align-items: center; gap: 20px; font-size: 50px; line-height: 1.05; white-space: nowrap; }
  .badge::after { content: ''; height: 54px; width: 1px; margin-left: 25px; background: #e55565; }
  .review { min-width: 0; flex: 1; color: #454e55; font-size: 25px; line-height: 1.35; }
  .review strong { display: block; max-height: 2.7em; overflow: auto; overflow-wrap: anywhere; font-size: 25px; color: #151c26; }
  .review time { margin-left: 48px; }
  .columns { display: grid; gap: 15px; grid-template-columns: minmax(0, 1.08fr) minmax(0, .8fr) minmax(0, 1fr); min-height: 0; }
  .columns .card { padding: 0 19px 14px; overflow: auto; }
  header, header span, h2, .verify, .checks { display: flex; align-items: center; gap: 12px; }
  header { justify-content: space-between; min-height: 77px; }
  h2 { margin: 0; font-size: 35px; font-weight: 700; }
  h2 :deep(.el-icon), b, .devices header span, .checks button > :first-child { color: #088566; }
  b { font-size: 44px; line-height: 1.1; }
  .loss h2 :deep(.el-icon), .loss b { color: #f29404; }
  .loss b { border: 1px solid #efa44a; border-radius: 10px; padding: 5px 18px; background: #fff9f0; font-size: 34px; }
  .product-grid, .loss-grid, .parameter { display: grid; align-items: center; gap: 12px; }
  .product-grid { grid-template-columns: 61px minmax(0, 1fr) 270px; }
  .loss-grid { grid-template-columns: minmax(0, 1fr) 204px; }
  .titles { min-height: 52px; border-radius: 10px; background: #ebf2f5; padding: 0 14px; color: #3a474e; font-weight: 600; }
  .titles span:last-child, .index { text-align: center; }
  .attention { margin: 12px -8px 0; padding: 12px 20px; background: #fff0f1; border-radius: 13px; }
  .index { font-size: 26px; color: #414c54; }
  .name { font-size: 28px; font-weight: 700; overflow-wrap: anywhere; }
  .name small { display: block; margin-top: 3px; font-size: 20px; color: #37444a; font-weight: 400; }
  .stepper { display: grid; grid-template-columns: 50px minmax(0, 1fr) 50px; gap: 6px; }
  .stepper button, input, select { width: 100%; min-width: 0; height: 51px; border: 2px solid #cbd7d2; border-radius: 11px; background: #f8fbf9; font-size: 30px; text-align: center; font-weight: 700; color: #101616; }
  input[type=number] { appearance: textfield; }
  input::-webkit-inner-spin-button, input::-webkit-outer-spin-button { appearance: none; }
  .attention .stepper { overflow: hidden; border: 2px solid #e21a33; border-radius: 13px; gap: 0; grid-template-columns: 54px minmax(0, 1fr) 54px; }
  .attention .stepper button, .attention input { height: 53px; border: none; border-radius: 0; color: #078663; background: #e6f7f2; }
  .attention .stepper button:first-child, .verify, .invalid { color: #cf162b; }
  .attention input { color: #131919; background: white; font-size: 36px; }
  .verify { margin: 8px 0 0 6px; font-size: 23px; }
  .loss-row { margin-top: 12px; padding: 5px 13px; border: 1px solid #d8e3df; border-radius: 12px; background: #f8fbfa; }
  .loss-row .stepper > * { height: 44px; background: white; font-size: 25px; }
  .equipment { display: flex; flex-direction: column; min-width: 0; min-height: 0; gap: 13px; }
  .equipment header { min-height: 56px; }
  .equipment h2 { font-size: 31px; }
  .devices { max-height: 40%; flex: none; }
  .devices b { font-size: 28px; }
  .device { width: 100%; justify-content: flex-start; min-height: 49px; padding: 5px 13px; border: 1px solid #c9dbd5; border-radius: 10px; font-size: 22px; font-weight: 600; }
  .device[aria-pressed=true] { border-color: #6ac7ad; background: #e7f6f1; }
  .device span { margin-left: auto; display: inline-flex; gap: 7px; align-items: center; font-size: 21px; }
  .device :deep(.el-icon) { background: #088566; color: white; border-radius: 5px; }
  .parameters { flex: 1; }
  .parameters header { border-bottom: 1px solid #dfeae4; margin-bottom: 8px; }
  .parameter { grid-template-columns: minmax(0, .75fr) minmax(0, 1.1fr) 48px; min-height: 67px; font-weight: 700; }
  .parameter > input, .parameter > select { grid-column: 2 / 4; }
  .parameter > span:empty { display: none; }
  footer { display: grid; grid-template-columns: auto minmax(0, 1fr) 260px 450px; padding: 18px 22px 18px 30px; gap: 20px; align-items: center; }
  footer h2 { margin-right: 30px; }
  .checks button { flex: 1; border-left: 2px solid #cddbd5; font-size: 28px; }
  .undo, .submit { height: 72px; border: 3px solid #c5d1ca; border-radius: 16px; font-size: 30px; }
  .submit { border: 0; background: #058564; color: white; font-size: 43px; font-weight: bold; gap: 17px; }
  .mask { position: absolute; inset: 0; z-index: 100; display: grid; place-items: center; background: #14281e66; }
  .popup { width: 780px; padding: 12px 32px 32px; max-height: 86%; overflow: auto; overflow-wrap: anywhere; }
  .popup header { border-bottom: 1px solid #d1ded8; }
  .popup textarea { display: block; width: 100%; margin: 8px 0 16px; font: inherit; border: 1px solid #c2d2cb; border-radius: 8px; padding: 10px; }
  .popup .submit { width: 100%; margin-top: 20px; font-size: 30px; }

  .popup :deep(.signature-credential-input) { font-size: 20px; }
}
</style>
