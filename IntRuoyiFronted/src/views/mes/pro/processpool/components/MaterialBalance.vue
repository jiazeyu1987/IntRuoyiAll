<template>
  <section>
    <p v-if="loading">正在核对工单领料…</p>
    <el-alert v-else-if="result.error" :title="result.error" type="warning" :closable="false" />
    <el-table v-else-if="result.data" :data="result.data.rows" border empty-text="范围内没有输入物料">
      <el-table-column prop="code" label="物料编码" min-width="130" />
      <el-table-column prop="name" label="输入物料" min-width="130" />
      <el-table-column prop="issued" label="实际领料量" min-width="100" />
      <el-table-column prop="used" label="合格品理论用料" min-width="130" />
      <el-table-column prop="productLoss" label="成品损耗折料" min-width="114" />
      <el-table-column prop="loss" label="配件损耗" min-width="90" />
      <el-table-column label="平衡率" min-width="100">
        <template #default="{ row }">
          {{ row.ratio == null ? '—' : row.ratio.toFixed(2) + '%' }}
          <div v-if="row.note">{{ row.note }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="difference" label="待核差额" />
    </el-table>
    <p>合格品理论用料按已批准包装数量和单件用量计算。待核差额为实际领料量减去理论用料、成品损耗折料和已批准的配件损耗。</p>
    <p v-if="order.previousLossCycles?.length">损耗包含返工前各周期的有效批准记录。包装数量和领料量只取本周期。</p>
    <InputLossDetails :order="order" />
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import InputLossDetails from './InputLossDetails.vue'
import request from '@/config/axios'
import type { TeamLeaderActiveOrderDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { materialBalance, type PickLine } from './materialBalance'

const props = defineProps<{ order: TeamLeaderActiveOrderDetailRespVO; useOrderPick: boolean }>()
const picks = ref<PickLine[]>()
const loading = ref(false)
const pickError = ref('')
const previewPick = computed(() => props.useOrderPick && !props.order.completionPickSnapshotPresent)
watch([() => props.order, previewPick], async ([order, current], _, onCleanup) => {
  let obsolete = false
  onCleanup(() => { obsolete = true })
  picks.value = undefined
  pickError.value = ''
  loading.value = current
  if (!current) return
  const url = '/mes/pro/process-pool/team-leader/active-order/pick-source'
  const params = { activeOrderId: order.activeOrderId }
  try {
    const { selection } = await request.get<{ selection?: { mode: string; rows: PickLine[] } }>({ url, params })
    if (obsolete) return
    if (selection && !['MANUAL', 'ERP'].includes(selection.mode)) throw new Error('未知的工单领料来源')
    const lines = selection?.mode === 'MANUAL' ? selection.rows :
      await request.get<PickLine[]>({ url: url + '/erp', params })
    if (!Array.isArray(lines)) throw new Error('未返回工单领料明细')
    if (!obsolete) picks.value = lines
  } catch (e) {
    if (!obsolete) pickError.value = '工单领料核对失败：' + (e instanceof Error ? e.message : String(e))
  } finally {
    if (!obsolete) loading.value = false
  }
}, { immediate: true })
const result = computed(() => {
  if (previewPick.value && !picks.value) return { error: pickError.value }
  try { return { data: materialBalance(props.order, picks.value) } }
  catch (error) { return { error: error instanceof Error ? error.message : String(error) } }
})
</script>
