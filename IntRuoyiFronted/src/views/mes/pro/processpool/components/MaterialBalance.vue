<template>
  <section>
    <p v-if="loading">正在核对工单领料…</p>
    <el-alert v-else-if="result.error" :title="result.error" type="warning" :closable="false" />
    <el-table v-else-if="result.data" :data="result.data.rows" border empty-text="范围内没有输入物料">
      <el-table-column prop="code" label="物料编码" min-width="130" />
      <el-table-column prop="name" label="输入物料" min-width="130" />
      <el-table-column prop="issued" label="实领量" />
      <el-table-column prop="used" label="合格品用料" min-width="100" />
      <el-table-column prop="productLoss" label="成品损耗折料" min-width="114" />
      <el-table-column prop="loss" label="配件损耗" min-width="90" />
      <el-table-column label="平衡率" min-width="100">
        <template #default="{ row }">
          {{ row.ratio == null ? '—' : row.ratio.toFixed(2) + '%' }}
          <div v-if="row.mapped && row.note">{{ row.note }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="difference" label="待核差额" />
    </el-table>
    <h3>全批配件损耗明细</h3>
    <el-table :data="details" :span-method="spanReasons" border empty-text="暂无输入损耗记录">
      <el-table-column prop="process" label="工序" />
      <el-table-column label="报工记录" min-width="210">
        <template #default="{ row }">
          <SignatureTimeLink v-if="row.submitterSignature?.signatureId != null && row.submitterSignature.signedAt != null" show-signer
            :signature-id="row.submitterSignature.signatureId" :signer="row.submitterSignature.signerName"
            :signed-at="row.submitterSignature.signedAt" :completed-at="row.submitterSignature.completedAt" />
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column prop="materialCode" label="物料编码" />
      <el-table-column prop="materialName" label="输入物料" />
      <el-table-column prop="pickLots" label="领料批号" />
      <el-table-column prop="quantity" label="损耗量" />
      <el-table-column prop="unitName" label="单位" />
      <el-table-column prop="submissionReasons" label="损耗原因" min-width="155">
        <template #default="{ row }">
          <span v-if="row.submissionReasons">本次报工：{{ row.submissionReasons }}</span>
          <span v-if="row.reasonName">{{ row.reasonName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="审批">
        <template #default="{ row }">{{ row.status === 'APPROVED' ? '已批准' : row.status === 'REJECTED' ? '已拒绝' : '未批准' }}</template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import request from '@/config/axios'
import type { TeamLeaderActiveOrderDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { inputLossDetails, materialBalance, type PickLine } from './materialBalance'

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
const details = computed(() => inputLossDetails(props.order))
const spanReasons = ({ row, column }: { row: { reasonSpan: number }; column: { property: string } }) => {
  if (column.property === 'submissionReasons') return { rowspan: row.reasonSpan, colspan: row.reasonSpan ? 1 : 0 }
  return { rowspan: 1, colspan: 1 }
}
const result = computed(() => {
  if (previewPick.value && !picks.value) return { error: pickError.value }
  try { return { data: materialBalance(props.order, picks.value) } }
  catch (error) { return { error: error instanceof Error ? error.message : String(error) } }
})
</script>
