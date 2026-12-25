<template>
  <section class="pick-source" v-loading="loading">
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="state">
      <div class="source-header">
        <div>
          <div class="source-title"
            >本工单领料
            <el-tag :type="manual ? 'success' : 'info'">{{
              manual ? '手工登记' : 'ERP 领料单'
            }}</el-tag></div
          >
          <p class="muted">{{
            manual
              ? '已登记的批号和数量将用于本工单生产报工。'
              : '可使用 ERP 领料单，也可按本工单用料手工登记。'
          }}</p>
        </div>
        <div class="source-actions">
          <el-button v-if="state.editable" type="primary" @click="start">{{
            manual ? '编辑手工登记' : '手工登记'
          }}</el-button>
          <el-button
            v-if="manual && state.editable"
            :disabled="busy || !erpRows.length || !!erpError"
            @click="save('ERP')"
            >改用 ERP 单据</el-button
          >
        </div>
      </div>
      <template v-if="manual">
        <div class="registration-meta"
          ><span>登记单号：{{ manual.billNo }}</span
          ><span>登记人编号：{{ manual.actorId }}</span
          ><span>登记时间：{{ formatDateTimeValue(manual.registeredAt) }}</span
          ><span v-if="manual.paperNo">纸质单号：{{ manual.paperNo }}</span></div
        >
        <el-table :data="manual.rows" size="small">
          <el-table-column prop="name" label="物料名称" min-width="160" />
          <el-table-column prop="code" label="物料编码" min-width="140" />
          <el-table-column prop="specification" label="规格" min-width="120" />
          <el-table-column prop="lot" label="批号" min-width="140" />
          <el-table-column :formatter="decimalColumn" prop="quantity" label="实领数量" min-width="110" /><el-table-column
            prop="unit"
            label="单位"
            width="80"
          />
        </el-table>
      </template>
      <p v-if="!state.editable" class="muted"
        >工单已结束或领料记录已被生产使用，当前记录不可修改。</p
      >
    </template>
    <details :open="!manual" class="erp-details">
      <summary>查看 ERP 原领料单</summary>
      <el-alert v-if="erpError" :title="erpError" type="warning" :closable="false" />
      <el-table
        v-else
        v-loading="erpLoading"
        :data="erpRows"
        :empty-text="
          state?.editable && !manual
            ? '暂无 ERP 领料单，可点击上方“手工登记”填写'
            : '暂无 ERP 领料单'
        "
        size="small"
      >
        <el-table-column prop="billNo" label="领料单号" min-width="150" /><el-table-column
          prop="name"
          label="物料名称"
          min-width="150"
        />
        <el-table-column prop="code" label="物料编码" min-width="140" /><el-table-column
          prop="lot"
          label="批号"
          min-width="140"
        />
        <el-table-column :formatter="decimalColumn" prop="quantity" label="实发数量" min-width="100" /><el-table-column
          prop="unit"
          label="单位"
          width="80"
        />
      </el-table>
    </details>
    <el-dialog
      v-model="editing"
      top="5vh"
      title="手工登记领料"
      width="min(1160px,95vw)"
      :close-on-click-modal="false"
      :close-on-press-escape="!busy"
      :show-close="!busy"
    >
      <div v-loading="catalogLoading" class="pick-form" @input="formError = ''">
        <el-alert v-if="catalogError" :title="catalogError" type="error" :closable="false" />
        <template v-else>
          <div class="table-actions">
            <el-button
              type="primary"
              :disabled="catalogLoading || busy || !materials.length"
              @click="addRow()"
              >新增行</el-button
            >
            <el-button
              v-if="erpRows.length"
              :disabled="catalogLoading || !!erpError || busy || !materials.length"
              @click="copyErp"
            >
              带入 ERP 明细
            </el-button>
          </div>
          <el-table
            :data="tableRows"
            row-key="key"
            border
            stripe
            class="manual-pick-table"
            max-height="55vh"
            empty-text="本工单暂无用料明细"
          >
            <el-table-column label="物料编码" min-width="240">
              <template #default="{ row }">
                <el-select
                  v-model="row.batch.materialId"
                  filterable
                  placeholder="选择物料"
                  :disabled="busy"
                  :aria-label="`第${row.index + 1}行物料`"
                  @change="changeMaterial(row.batch)"
                >
                  <el-option
                    v-for="material in materials"
                    :key="material.materialId"
                    :value="String(material.materialId)"
                    :label="material.code + ' · ' + material.name"
                  />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column prop="group.name" label="物料名称" min-width="140" />
            <el-table-column
              prop="group.specification"
              label="规格型号"
              min-width="120"
              show-overflow-tooltip
            />
            <el-table-column prop="group.unit" label="单位" width="70" align="center" />
            <el-table-column label="批号" min-width="190">
              <template #default="{ row }">
                <el-input
                  v-model="row.batch.lot"
                  :aria-label="`第${row.index + 1}行批号`"
                  maxlength="128"
                  placeholder="填写批号"
                  :disabled="busy"
                />
              </template>
            </el-table-column>
            <el-table-column label="实领数量" min-width="150" align="right">
              <template #default="{ row }">
                <el-input
                  v-model="row.batch.quantity"
                  :aria-label="`第${row.index + 1}行数量`"
                  inputmode="decimal"
                  placeholder="填写数量"
                  :disabled="busy"
                />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="160" align="center">
              <template #default="{ row }">
                <el-button
                  link
                  type="primary"
                  :disabled="busy || !row.batch.materialId"
                  @click="addRow(row.batch.materialId)"
                >
                  添加批号
                </el-button>
                <el-button
                  link
                  type="danger"
                  :disabled="busy"
                  :aria-label="`删除第${row.index + 1}行`"
                  @click="removeRow(row.batch.key)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
      <el-alert v-if="formError" :title="formError" type="error" :closable="false" />
      <template #footer>
        <el-button :disabled="busy" @click="editing = false">取消</el-button>
        <el-button
          type="primary"
          :disabled="catalogLoading || !!catalogError || !materials.length"
          :loading="busy"
          @click="save('MANUAL')"
          >保存</el-button
        >
      </template>
    </el-dialog>
  </section>
</template>
<script setup lang="ts">
import { decimalColumn } from '@/utils/decimalDisplay'
import { computed, onMounted, ref } from 'vue'
import request from '@/config/axios'
import { formatDateTimeValue } from '@/utils/formatTime'
const props = defineProps<{ activeOrderId: string }>()
const emit = defineEmits<{ saved: [] }>()
interface BatchRow {
  materialId: string
  lot: string
  quantity: string
  key: number
}
interface Material {
  materialId: string
  code: string
  name: string
  specification: string
  unit: string
  processes: { routeProcessId: string; code: string; name: string }[]
}
interface SavedRow {
  materialId?: string
  code: string
  name: string
  specification: string
  unit: string
  lot: string
  quantity: string
}
interface Selection {
  mode: string
  actorId: string
  billNo: string
  registeredAt: string
  reason: string
  paperNo: string
  rows: SavedRow[]
}
interface State {
  revision: number
  selection?: Selection
  editable: boolean
}
interface ErpRow {
  billNo: string
  code: string
  name: string
  unit: string
  lot: string
  quantity: string
}
const base = '/mes/pro/process-pool/team-leader/active-order/pick-source'
const params = { activeOrderId: props.activeOrderId }
const state = ref<State>(),
  erpRows = ref<ErpRow[]>([]),
  materials = ref<Material[]>([]),
  draftRows = ref<BatchRow[]>([])
const error = ref(''),
  erpError = ref(''),
  catalogError = ref(''),
  formError = ref('')
const loading = ref(true),
  erpLoading = ref(true),
  catalogLoading = ref(false),
  busy = ref(false),
  editing = ref(false)
const manual = computed(() =>
  state.value?.selection?.mode === 'MANUAL' ? state.value.selection : undefined
)
let key = 0
const emptyRow = (materialId = ''): BatchRow => ({ materialId, lot: '', quantity: '', key: ++key })
function addRow(materialId = '') {
  draftRows.value.push(emptyRow(materialId))
  formError.value = ''
}
function removeRow(rowKey: number) {
  draftRows.value = draftRows.value.filter((row) => row.key !== rowKey)
  formError.value = ''
}
function changeMaterial(row: BatchRow) {
  row.lot = ''
  row.quantity = ''
  formError.value = ''
}
const touched = (r: BatchRow) => !!(r.lot.trim() || r.quantity.trim())
const validQuantity = (value: string) =>
  /^\d+(\.\d{1,6})?$/.test(value) &&
  /[1-9]/.test(value) &&
  value.split('.')[0].replace(/^0+/, '').length <= 12
function totalQuantity(values: string[]) {
  const total = values
    .reduce((sum, value) => {
      const [whole, fraction = ''] = value.split('.')
      return sum + BigInt(whole + fraction.padEnd(6, '0'))
    }, BigInt(0))
    .toString()
    .padStart(7, '0')
  const fraction = total.slice(-6).replace(/0+$/, '')
  return total.slice(0, -6) + (fraction ? '.' + fraction : '')
}
const tableRows = computed(() =>
  draftRows.value.map((batch, index) => ({
    batch,
    index,
    key: batch.key,
    group: materials.value.find((m) => String(m.materialId) === batch.materialId)
  }))
)
const message = (e: unknown) => (e instanceof Error ? e.message : String(e))
async function start() {
  editing.value = true
  catalogLoading.value = true
  catalogError.value = ''
  formError.value = ''
  materials.value = []
  draftRows.value = []
  try {
    materials.value = await request.get<Material[]>({
      url: base + '/materials',
      params,
      ignoreErrorMessage: true
    })
    for (const row of manual.value?.rows || []) {
      const matches = materials.value.filter((g) =>
        row.materialId
          ? String(g.materialId) === String(row.materialId)
          : g.code === row.code && g.unit === row.unit
      )
      if (matches.length !== 1)
        throw new Error(
          `已登记物料“${row.name}（${row.code}）”与当前工单用料不一致，请先核对，原记录未改动`
        )
      draftRows.value.push({
        materialId: String(matches[0].materialId),
        lot: row.lot,
        quantity: String(row.quantity),
        key: ++key
      })
    }
    if (!manual.value) draftRows.value = materials.value.map((m) => emptyRow(String(m.materialId)))
  } catch (e) {
    catalogError.value = message(e)
  } finally {
    catalogLoading.value = false
  }
}
function copyErp() {
  formError.value = ''
  const copied = new Map<string, BatchRow[]>()
  for (const row of erpRows.value) {
    const matches = materials.value.filter((g) => g.code === row.code && g.unit === row.unit)
    if (matches.length !== 1) {
      formError.value = `ERP 物料“${row.name || row.code}”与本工单领料物料或单位不一致，无法带入，请手动填写`
      return
    }
    const id = String(matches[0].materialId)
    const rows = copied.get(id) || []
    const existing = rows.find((r) => r.lot === (row.lot || '').trim())
    if (!validQuantity(String(row.quantity))) {
      formError.value = `ERP 物料“${row.name || row.code}”的实发数量无效，未带入明细，请核对原单`
      return
    }
    if (existing) existing.quantity = totalQuantity([existing.quantity, String(row.quantity)])
    else
      rows.push({
        key: ++key,
        materialId: id,
        lot: (row.lot || '').trim(),
        quantity: row.quantity == null ? '' : String(row.quantity)
      })
    copied.set(id, rows)
  }
  draftRows.value = [...copied.values()].flat()
}
async function save(mode: string) {
  if (busy.value || !state.value) return
  formError.value = ''
  const rows = draftRows.value
    .filter(touched)
    .map((r) => ({ materialId: r.materialId, lot: r.lot.trim(), quantity: r.quantity.trim() }))
  if (mode === 'MANUAL') {
    if (catalogLoading.value || catalogError.value) return
    if (rows.some((r) => !materials.value.some((m) => String(m.materialId) === r.materialId))) {
      formError.value = '请选择本工单物料'
      return
    }
    if (!rows.length) {
      formError.value = '请至少填写一种物料的批号和实领数量'
      return
    }
    if (rows.some((r) => !r.lot || !validQuantity(r.quantity))) {
      formError.value = '请补全已填写的批号和实领数量，数量须大于 0、最多六位小数'
      return
    }
    if (new Set(rows.map((r) => `${r.materialId}:${r.lot}`)).size !== rows.length) {
      formError.value = '同一物料的同一批号请合并为一行'
      return
    }
  }
  busy.value = true
  try {
    state.value = await request.put<State>({
      url: base,
      params,
      data: {
        revision: state.value.revision,
        mode,
        paperNo: manual.value?.paperNo,
        rows: mode === 'ERP' ? [] : rows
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
      })
      .finally(() => {
        loading.value = false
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
.source-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.source-title {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 16px;
  font-weight: 600;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.6;
}
p.muted {
  margin: 8px 0 12px;
}
.registration-meta {
  display: flex;
  gap: 8px 24px;
  flex-wrap: wrap;
  font-size: 13px;
  color: var(--el-text-color-regular);
  margin-bottom: 12px;
}
.erp-details {
  margin-top: 20px;
}
summary {
  cursor: pointer;
  color: var(--el-text-color-regular);
  padding: 8px 0;
}
.pick-form {
  min-height: 120px;
}
.table-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-bottom: 12px;
}
.manual-pick-table :deep(.el-input__inner) {
  font-variant-numeric: tabular-nums;
}
@media (max-width: 600px) {
  .source-actions {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }
  .source-actions :deep(.el-button) {
    margin-left: 0;
  }
}
</style>
