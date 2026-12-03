<template>
  <section v-loading="loading" class="material-registration">
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="state">
      <p
        >可使用 ERP
        生产用料清单，或按本订单已确定的工序输入物料手工登记。请逐项确认需要领用或工序间流转。</p
      >
      <p v-if="state.selection">
        手工单号：{{ state.selection.billNo }} · 登记人编号：{{ state.selection.actorId }} ·
        {{ formatDateTimeValue(state.selection.registeredAt) }} · 第
        {{ state.selection.revision }} 版
      </p>
      <el-button v-if="state.editable" type="primary" @click="start">{{
        state.selection ? '编辑手工清单' : '手工登记生产用料清单'
      }}</el-button>
      <p v-else>工单已结束或领料已登记、已使用，生产用料清单不可修改。</p>
      <details v-if="state.history.length">
        <summary>查看登记历史</summary>
        <div v-for="revision in state.history" :key="revision.revision">
          <p
            >第 {{ revision.revision }} 版 · 登记人编号 {{ revision.actorId }} ·
            {{ formatDateTimeValue(revision.registeredAt) }} · {{ revision.reason }}</p
          >
          <el-table :data="revision.rows" size="small">
            <el-table-column prop="material.code" label="物料编码" />
            <el-table-column prop="material.name" label="物料名称" />
            <el-table-column label="用途"
              ><template #default="{ row }">{{
                row.usage === 'ISSUE' ? '需要领用' : '工序间流转'
              }}</template></el-table-column
            >
            <el-table-column prop="quantity" label="应发数量" />
          </el-table>
        </div>
      </details>
    </template>
    <el-dialog
      v-model="editing"
      title="手工登记生产用料清单"
      width="min(1200px,95vw)"
      :close-on-click-modal="false"
      :show-close="!busy"
    >
      <el-alert
        title="物料来自本订单已确定的工序配置。半成品在工序间流转时请选择“工序间流转”；只有需要领用的物料填写应发数量。"
        type="info"
        :closable="false"
      />
      <el-table :data="rows" border empty-text="本订单已确定的工序没有输入物料，请先核对工艺配置">
        <el-table-column prop="material.code" label="物料编码" min-width="150" />
        <el-table-column prop="material.name" label="物料名称" min-width="130" />
        <el-table-column prop="material.specification" label="规格" />
        <el-table-column prop="material.unit" label="单位" width="65" />
        <el-table-column label="输入工序" min-width="150"
          ><template #default="{ row }">{{
            row.material.processes.map((p) => p.name).join('、')
          }}</template></el-table-column
        >
        <el-table-column label="用途" min-width="165"
          ><template #default="{ row }">
            <el-select
              v-model="row.usage"
              placeholder="请确认用途"
              :disabled="busy"
              @change="row.quantity = ''"
            >
              <el-option label="需要领用" value="ISSUE" /><el-option
                label="工序间流转"
                value="TRANSFER"
              />
            </el-select> </template
        ></el-table-column>
        <el-table-column label="应发数量" min-width="150"
          ><template #default="{ row }">
            <el-input
              v-model="row.quantity"
              inputmode="decimal"
              :disabled="busy || row.usage !== 'ISSUE'"
              placeholder="填写应发数量"
            /> </template
        ></el-table-column>
      </el-table>
      <el-input
        v-model="reason"
        type="textarea"
        maxlength="500"
        show-word-limit
        placeholder="填写登记或修改原因"
        :disabled="busy"
      />
      <el-alert v-if="formError" :title="formError" type="error" :closable="false" />
      <template #footer
        ><el-button :disabled="busy" @click="editing = false">取消</el-button
        ><el-button type="primary" :loading="busy" :disabled="!rows.length" @click="save"
          >保存</el-button
        ></template
      >
    </el-dialog>
  </section>
</template>
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import request from '@/config/axios'
import { formatDateTimeValue } from '@/utils/formatTime'
const props = defineProps<{ activeOrderId: string }>()
const emit = defineEmits<{ saved: [] }>()
interface Material {
  materialId: string
  code: string
  name: string
  specification: string
  unit: string
  processes: { name: string }[]
}
interface Line {
  material: Material
  usage: string
  quantity: string | null
}
interface Selection {
  revision: number
  billNo: string
  actorId: string
  registeredAt: string
  reason: string
  rows: Line[]
}
interface View {
  editable: boolean
  selection: Selection | null
  materials: Material[]
  history: Selection[]
}
const state = ref<View>()
const rows = ref<{ material: Material; usage: string; quantity: string }[]>([])
const loading = ref(false),
  busy = ref(false),
  editing = ref(false)
const error = ref(''),
  formError = ref(''),
  reason = ref('')
const url = '/mes/pro/process-pool/team-leader/active-order/material-registration'
const message = (e: unknown) => (e instanceof Error ? e.message : String(e))
async function load() {
  loading.value = true
  error.value = ''
  try {
    state.value = await request.get<View>({
      url,
      params: { activeOrderId: props.activeOrderId },
      ignoreErrorMessage: true
    })
  } catch (e) {
    error.value = message(e)
  } finally {
    loading.value = false
  }
}
function start() {
  rows.value = (state.value?.materials || []).map((material) => {
    const saved = state.value?.selection?.rows.find(
      (row) => String(row.material.materialId) === String(material.materialId)
    )
    return {
      material,
      usage: saved?.usage || '',
      quantity: saved?.quantity == null ? '' : String(saved.quantity)
    }
  })
  reason.value = ''
  formError.value = ''
  editing.value = true
}
async function save() {
  if (busy.value || !state.value) return
  formError.value = ''
  if (
    !reason.value.trim() ||
    rows.value.some(
      (row) =>
        !['ISSUE', 'TRANSFER'].includes(row.usage) ||
        (row.usage === 'ISSUE' &&
          (!/^\d+(\.\d{1,6})?$/.test(row.quantity) ||
            !/[1-9]/.test(row.quantity) ||
            row.quantity.split('.')[0].replace(/^0+/, '').length > 12))
    )
  ) {
    formError.value = '请确认每项物料用途，填写有效应发数量及登记原因'
    return
  }
  busy.value = true
  try {
    state.value = await request.put<View>({
      url,
      params: { activeOrderId: props.activeOrderId },
      ignoreErrorMessage: true,
      data: {
        revision: state.value.selection?.revision || 0,
        reason: reason.value.trim(),
        rows: rows.value.map((row) => ({
          materialId: row.material.materialId,
          usage: row.usage,
          quantity: row.usage === 'ISSUE' ? row.quantity : null
        }))
      }
    })
    editing.value = false
    emit('saved')
  } catch (e) {
    formError.value = message(e)
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<style scoped>
.material-registration {
  margin-bottom: 16px;
}
.material-registration details {
  margin-top: 12px;
}
</style>
