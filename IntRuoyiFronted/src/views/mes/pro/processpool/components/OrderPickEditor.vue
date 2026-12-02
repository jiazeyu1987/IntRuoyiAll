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
              : '可使用 ERP 领料单，也可按工序所需物料手工登记。'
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
        <p class="muted">登记原因：{{ manual.reason }}</p>
        <el-table :data="manual.rows" size="small">
          <el-table-column prop="name" label="物料名称" min-width="160" />
          <el-table-column prop="code" label="物料编码" min-width="140" />
          <el-table-column prop="specification" label="规格" min-width="120" />
          <el-table-column prop="lot" label="批号" min-width="140" />
          <el-table-column prop="quantity" label="实领数量" min-width="110" /><el-table-column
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
        <el-table-column prop="quantity" label="实发数量" min-width="100" /><el-table-column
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
      width="min(960px,95vw)"
      :close-on-click-modal="false"
      :close-on-press-escape="!busy"
      :show-close="!busy"
    >
      <div v-loading="catalogLoading" class="pick-form" @input="formError = ''">
        <div class="form-intro"
          ><strong>物料已按本工单工艺路线列好</strong
          ><p>请核对物料，填写实际领到的批号和数量。同一物料有多个批号时，点击“添加批号”。</p></div
        >
        <el-alert v-if="catalogError" :title="catalogError" type="error" :closable="false" />
        <template v-else-if="!catalogLoading">
          <div class="materials-heading"
            ><span
              >需要领用的物料 <strong>{{ groups.length }}</strong> 种 · 已填写
              {{ completedCount }} 种</span
            ><el-button
              v-if="erpRows.length"
              :disabled="!!erpError || busy || !groups.length"
              @click="copyErp"
              >带入 ERP 批号和数量</el-button
            ></div
          >
          <p v-if="groups.length" class="muted"
            >未领用的物料可暂留空；已填写的批号和数量须完整。数量按实际领用填写。</p
          >
          <el-empty v-else description="本工单没有需要从仓库领用的工序输入物料" :image-size="70" />
          <article v-for="(group, index) in groups" :key="group.materialId" class="material-card">
            <div class="material-heading"
              ><div
                ><strong>{{ index + 1 }}. {{ group.name }}</strong
                ><div class="muted material-code"
                  >{{ group.code
                  }}<span v-if="group.specification"> · {{ group.specification }}</span> · 单位：{{
                    group.unit
                  }}</div
                ></div
              ><el-tag :type="groupComplete(group) ? 'success' : 'info'" size="small">{{
                groupComplete(group) ? '已填写' : '待填写'
              }}</el-tag></div
            >
            <div class="process-usage"
              ><span class="muted">使用工序</span
              ><el-tag
                v-for="process in group.processes"
                :key="process.routeProcessId"
                size="small"
                type="info"
                effect="plain"
                >{{ process.name }}<span v-if="process.code">（{{ process.code }}）</span></el-tag
              ></div
            >
            <div v-for="(row, rowIndex) in group.rows" :key="row.key" class="batch-row">
              <label
                ><span>物料批号 <span class="required">*</span></span
                ><el-input
                  v-model="row.lot"
                  :aria-label="`${group.name}批号${rowIndex + 1}`"
                  maxlength="128"
                  placeholder="填写实际物料批号"
                  :disabled="busy"
              /></label>
              <label
                ><span>实领数量 <span class="required">*</span></span
                ><el-input
                  v-model="row.quantity"
                  :aria-label="`${group.name}实领数量${rowIndex + 1}`"
                  inputmode="decimal"
                  placeholder="填写实际领用数量"
                  :disabled="busy"
                  ><template #append>{{ group.unit }}</template></el-input
                ></label
              >
              <el-button
                class="remove-batch"
                :aria-label="`移除${group.name}批号${rowIndex + 1}`"
                :disabled="busy || group.rows.length === 1"
                @click="group.rows.splice(rowIndex, 1)"
                >移除</el-button
              >
            </div>
            <div class="material-footer"
              ><el-button link type="primary" :disabled="busy" @click="group.rows.push(emptyRow())"
                >＋ 添加批号</el-button
              ><span v-if="groupComplete(group)" class="muted"
                >已填合计 {{ groupTotal(group) }} {{ group.unit }}</span
              ></div
            >
          </article>
          <details v-if="internalMaterials.length" class="internal-materials"
            ><summary>工序内部流转物料 {{ internalMaterials.length }} 种，无需重复领料</summary
            ><p class="muted">这些物料由本工单工序产出，供其他工序使用，不计入仓库领料。</p
            ><div
              v-for="material in internalMaterials"
              :key="material.materialId"
              class="internal-row"
              ><strong>{{ material.name }}</strong
              ><span class="muted"
                >{{ material.code }} · 使用工序：{{
                  material.processes.map((p) => p.name).join('、')
                }}</span
              ></div
            ></details
          >
        </template>
        <el-form label-position="top" class="registration-form" :disabled="busy">
          <el-form-item label="纸质领料单号（选填）"
            ><el-input
              v-model="paperNo"
              maxlength="128"
              placeholder="有纸质领料单时填写，便于后续核对"
          /></el-form-item>
          <el-form-item label="手工登记原因" required
            ><el-input
              v-model="reason"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              placeholder="例如：现场已领料，ERP 领料单尚未同步"
          /></el-form-item>
        </el-form>
      </div>
      <el-alert v-if="formError" :title="formError" type="error" :closable="false" />
      <template #footer
        ><div class="dialog-footer"
          ><span class="muted">保存后，本工单使用本次手工登记的领料明细。</span
          ><div
            ><el-button :disabled="busy" @click="editing = false">取消</el-button
            ><el-button
              type="primary"
              :disabled="catalogLoading || !!catalogError || !groups.length"
              :loading="busy"
              @click="save('MANUAL')"
              >保存并使用手工登记</el-button
            ></div
          ></div
        ></template
      >
    </el-dialog>
  </section>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import request from '@/config/axios'
import { formatDateTimeValue } from '@/utils/formatTime'
const props = defineProps<{ activeOrderId: string }>()
const emit = defineEmits<{ saved: [] }>()
interface BatchRow {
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
  internalTransfer: boolean
  processes: { routeProcessId: string; code: string; name: string }[]
}
interface Group extends Material {
  rows: BatchRow[]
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
  groups = ref<Group[]>([]),
  internalMaterials = ref<Material[]>([])
const error = ref(''),
  erpError = ref(''),
  catalogError = ref(''),
  formError = ref('')
const loading = ref(true),
  erpLoading = ref(true),
  catalogLoading = ref(false),
  busy = ref(false),
  editing = ref(false)
const reason = ref(''),
  paperNo = ref('')
const manual = computed(() =>
  state.value?.selection?.mode === 'MANUAL' ? state.value.selection : undefined
)
let key = 0
const emptyRow = (): BatchRow => ({ lot: '', quantity: '', key: ++key })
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
const groupComplete = (g: Group) =>
  g.rows.some(touched) &&
  g.rows.filter(touched).every((r) => r.lot.trim() && validQuantity(r.quantity))
const groupTotal = (g: Group) => totalQuantity(g.rows.filter(touched).map((r) => r.quantity))
const completedCount = computed(() => groups.value.filter(groupComplete).length)
const message = (e: unknown) => (e instanceof Error ? e.message : String(e))
async function start() {
  editing.value = true
  catalogLoading.value = true
  catalogError.value = ''
  formError.value = ''
  reason.value = manual.value?.reason || ''
  paperNo.value = manual.value?.paperNo || ''
  groups.value = []
  internalMaterials.value = []
  try {
    const materials = await request.get<Material[]>({
      url: base + '/materials',
      params,
      ignoreErrorMessage: true
    })
    groups.value = materials.filter((m) => !m.internalTransfer).map((m) => ({ ...m, rows: [] }))
    internalMaterials.value = materials.filter((m) => m.internalTransfer)
    for (const row of manual.value?.rows || []) {
      const matches = groups.value.filter((g) =>
        row.materialId
          ? String(g.materialId) === String(row.materialId)
          : g.code === row.code && g.unit === row.unit
      )
      if (matches.length !== 1)
        throw new Error(
          `已登记物料“${row.name}（${row.code}）”与当前工序用料不一致，请先核对，原记录未改动`
        )
      matches[0].rows.push({ lot: row.lot, quantity: String(row.quantity), key: ++key })
    }
    groups.value.forEach((g) => {
      if (!g.rows.length) g.rows.push(emptyRow())
    })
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
    const matches = groups.value.filter((g) => g.code === row.code && g.unit === row.unit)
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
        lot: (row.lot || '').trim(),
        quantity: row.quantity == null ? '' : String(row.quantity)
      })
    copied.set(id, rows)
  }
  groups.value.forEach((g) => {
    g.rows = copied.get(String(g.materialId)) || [emptyRow()]
  })
}
async function save(mode: string) {
  if (busy.value || !state.value) return
  formError.value = ''
  const rows = groups.value.flatMap((g) =>
    g.rows
      .filter(touched)
      .map((r) => ({ materialId: g.materialId, lot: r.lot.trim(), quantity: r.quantity.trim() }))
  )
  if (mode === 'MANUAL') {
    if (catalogLoading.value || catalogError.value) return
    if (!reason.value.trim()) {
      formError.value = '请填写手工登记原因'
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
        paperNo: paperNo.value.trim(),
        reason: mode === 'ERP' ? '改用 ERP 单据' : reason.value.trim(),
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
.source-header,
.material-heading,
.materials-heading,
.material-footer,
.dialog-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.source-header {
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
  min-height: 180px;
  max-height: calc(90vh - 170px);
  overflow-y: auto;
  padding-right: 6px;
}
.form-intro {
  padding: 16px 18px;
  background: var(--el-fill-color-light);
  border-radius: 8px;
  margin-bottom: 20px;
}
.form-intro strong {
  color: var(--el-text-color-primary);
  font-size: 15px;
}
.form-intro p {
  margin: 6px 0 0;
  line-height: 1.6;
  color: var(--el-text-color-regular);
}
.materials-heading {
  flex-wrap: wrap;
}
.material-card {
  padding: 18px;
  margin: 14px 0;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
}
.material-heading {
  align-items: flex-start;
}
.material-heading strong {
  color: var(--el-text-color-primary);
  font-size: 15px;
}
.material-code {
  margin-top: 5px;
  overflow-wrap: anywhere;
}
.process-usage {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin: 12px 0 16px;
}
.batch-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto;
  gap: 12px;
  align-items: end;
  margin: 12px 0;
}
.batch-row label > span {
  display: block;
  margin-bottom: 6px;
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.required {
  color: var(--el-color-danger);
}
.material-footer {
  margin-top: 12px;
}
.internal-materials {
  border-top: 1px solid var(--el-border-color-lighter);
  margin-top: 20px;
  padding-top: 8px;
}
.internal-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
  padding: 8px 0;
}
.registration-form {
  margin-top: 24px;
}
.dialog-footer {
  text-align: left;
  flex-wrap: wrap;
}
.dialog-footer > div {
  margin-left: auto;
}
@media (max-width: 600px) {
  .batch-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
  }
  .remove-batch {
    justify-self: end;
  }
  .material-card {
    padding: 14px;
  }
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
