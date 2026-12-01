<template>
  <section class="pick-source">
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="state">
      <p
        >当前领料来源：<strong>{{ manual ? '组长手工登记' : 'ERP 领料单' }}</strong>
        <span v-if="manual">
          · {{ manual.billNo }} · 登记人 {{ manual.actorId }} · {{ formatDateTimeValue(manual.registeredAt) }}</span
        >
      </p>
      <p v-if="manual"
        >登记原因：{{ manual.reason }}
        <span v-if="manual.paperNo"> · 纸质单号：{{ manual.paperNo }}</span></p
      >
      <el-table v-if="manual" :data="manual.rows" size="small">
        <el-table-column prop="code" label="物料编码" /><el-table-column
          prop="name"
          label="物料名称"
        />
        <el-table-column prop="lot" label="批号" /><el-table-column
          prop="quantity"
          label="实领数量"
        /><el-table-column prop="unit" label="单位" />
      </el-table>
      <el-button v-if="state.editable" type="primary" @click="start">{{
        manual ? '编辑手工登记' : '手工登记'
      }}</el-button>
      <el-button
        v-if="manual && state.editable"
        :disabled="busy || !erpRows.length || !!erpError"
        @click="save('ERP')"
        >改用 ERP 单据</el-button
      >
      <p v-if="!state.editable">当前工单已锁定领料来源。</p>
    </template>
    <details :open="!manual"
      ><summary>ERP 原领料单（只读）</summary>
      <el-alert v-if="erpError" :title="erpError" type="warning" :closable="false" />
      <el-table
        v-else
        v-loading="erpLoading"
        :data="erpRows"
        empty-text="未查到对应的 ERP 领料单"
        size="small"
      >
        <el-table-column prop="billNo" label="领料单号" /><el-table-column
          prop="code"
          label="物料编码"
        />
        <el-table-column prop="lot" label="批号" /><el-table-column
          prop="quantity"
          label="实发数量"
        /><el-table-column prop="unit" label="单位" />
      </el-table>
    </details>
    <el-dialog
      v-model="editing"
      title="手工登记本工单领料"
      width="min(900px,95vw)"
      :close-on-click-modal="false"
    >
      <p>确认后，本工单只使用以下明细，ERP 原单保留。</p>
      <el-alert v-if="materialError" type="error" :title="materialError" :closable="false" />
      <el-button @click="add">新增一行</el-button
      ><el-button :disabled="!erpRows.length" @click="copyErp">复制 ERP 明细</el-button>
      <div v-for="(r, i) in draft" :key="r.key" class="pick-row">
        <el-select v-model="r.materialListId" filterable placeholder="选择工单用料">
          <el-option
            v-for="m in materials"
            :key="String(m.id)"
            :value="String(m.id)"
            :label="
              [
                m.childMaterialCode,
                m.childMaterialName,
                m.childMaterialSpecification,
                m.childUnitName
              ]
                .filter(Boolean)
                .join(' · ')
            "
          />
        </el-select>
        <el-input v-model="r.lot" maxlength="128" placeholder="批号" />
        <el-input v-model="r.quantity" placeholder="实领数量" />
        <el-button @click="draft.splice(i, 1)">移除</el-button>
      </div>
      <el-input v-model="paperNo" maxlength="128" placeholder="纸质单号（如有）" />
      <el-input
        v-model="reason"
        type="textarea"
        maxlength="500"
        placeholder="手工登记原因（必填）"
      />
      <el-alert v-if="formError" :title="formError" type="error" :closable="false" />
      <template #footer
        ><el-button @click="editing = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="save('MANUAL')"
          >确认使用手工记录</el-button
        ></template
      >
    </el-dialog>
  </section>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import request from '@/config/axios'
import { formatDateTimeValue } from '@/utils/formatTime'
import type { ErpProductionMaterialListVO } from '@/api/erp/production/material-list'
const props = defineProps<{
  activeOrderId: string
  materials: ErpProductionMaterialListVO[]
  materialError: string
}>()
const emit = defineEmits<{ saved: [] }>()
interface Row {
  materialListId: string
  lot: string
  quantity: string
  key: number
}
interface Selection {
  mode: string
  billNo: string
  actorId: string
  registeredAt: string
  reason: string
  paperNo: string
  rows: Row[]
}
interface State {
  revision: number
  selection?: Selection
  editable: boolean
}
interface ErpRow {
  billNo: string
  code: string
  unit: string
  lot: string
  quantity: string
}
const base = '/mes/pro/process-pool/team-leader/active-order/pick-source'
const params = { activeOrderId: props.activeOrderId }
const state = ref<State>(),
  erpRows = ref<ErpRow[]>([]),
  erpError = ref(''),
  error = ref(''),
  formError = ref('')
const erpLoading = ref(true),
  busy = ref(false),
  editing = ref(false),
  reason = ref(''),
  paperNo = ref(''),
  draft = ref<Row[]>([])
const manual = computed(() =>
  state.value?.selection?.mode === 'MANUAL' ? state.value.selection : undefined
)
let key = 0
const add = () => draft.value.push({ materialListId: '', lot: '', quantity: '', key: ++key })
function start() {
  reason.value = manual.value?.reason || ''
  paperNo.value = manual.value?.paperNo || ''
  formError.value = ''
  draft.value = (manual.value?.rows || []).map((r) => ({
    ...r,
    materialListId: String(r.materialListId),
    quantity: String(r.quantity),
    key: ++key
  }))
  if (!draft.value.length) add()
  editing.value = true
}
function copyErp() {
  draft.value = erpRows.value.map((r) => {
    const candidates = props.materials.filter(
      (m) => m.childMaterialCode === r.code && m.childUnitName === r.unit
    )
    return {
      key: ++key,
      materialListId: candidates.length === 1 ? String(candidates[0].id) : '',
      lot: r.lot || '',
      quantity: r.quantity == null ? '' : String(r.quantity)
    }
  })
}
const message = (e: unknown) => (e instanceof Error ? e.message : String(e))
async function save(mode: string) {
  if (busy.value || !state.value) return
  formError.value = ''
  if (
    mode === 'MANUAL' &&
    (!reason.value.trim() ||
      !draft.value.length ||
      draft.value.some(
        (r) =>
          !r.materialListId ||
          !r.lot.trim() ||
          !/^\d+(\.\d{1,6})?$/.test(r.quantity) ||
          !(Number(r.quantity) > 0)
      ))
  ) {
    formError.value = '请填写原因，并逐行选择物料、填写批号和正数数量（最多六位小数）'
    return
  }
  busy.value = true
  try {
    await request.put({
      url: base,
      params,
      data: {
        revision: state.value.revision,
        mode,
        paperNo: paperNo.value,
        reason: mode === 'ERP' ? '改用 ERP 单据' : reason.value,
        rows:
          mode === 'ERP'
            ? []
            : draft.value.map(({ materialListId, lot, quantity }) => ({
                materialListId,
                lot,
                quantity
              }))
      }
    })
    editing.value = false
    emit('saved')
  } catch (e) {
    if (editing.value) formError.value = message(e)
    else error.value = message(e)
  } finally {
    busy.value = false
  }
}
onMounted(async () => {
  await Promise.all([
    request
      .get<State>({ url: base, params, ignoreErrorMessage: true })
      .then((v) => {
        state.value = v
      })
      .catch((e) => {
        error.value = message(e)
      }),
    request
      .get<ErpRow[]>({ url: base + '/erp', params, ignoreErrorMessage: true })
      .then((v) => {
        erpRows.value = v
      })
      .catch((e) => {
        erpError.value = 'ERP 领料单查询失败：' + message(e)
      })
      .finally(() => {
        erpLoading.value = false
      })
  ])
})
</script>
<style scoped>
.pick-source {
  margin-bottom: 18px;
}
.pick-source details {
  margin-top: 12px;
}
.pick-row {
  display: grid;
  grid-template-columns: 2fr 1fr 1fr auto;
  gap: 8px;
  margin: 8px 0;
}
</style>
