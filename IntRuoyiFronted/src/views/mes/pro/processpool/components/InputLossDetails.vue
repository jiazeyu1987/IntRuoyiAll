<template>
  <section>
    <h3>全批配件损耗明细</h3>
    <el-table :data="details" :span-method="spanReasons" border empty-text="暂无输入损耗记录">
      <el-table-column label="工序" min-width="140">
        <template #default="{ row }">
          {{ row.process }}
          <div v-if="row.internal">{{ row.internal.sequence }}. {{ row.internal.name }}</div>
          <div v-if="row.previous">返工前订单 {{ row.activeOrderId }}</div>
          <div v-if="!row.matched">工序或物料归属待核对</div>
        </template>
      </el-table-column>
      <el-table-column label="报工记录" min-width="210">
        <template #default="{ row }">
          <SignatureTimeLink v-if="row.submitterSignature?.signatureId != null && row.submitterSignature.signedAt != null" show-signer
            :signature-id="row.submitterSignature.signatureId" :signer="row.submitterSignature.signerName"
            :signed-at="row.submitterSignature.signedAt" :completed-at="row.submitterSignature.completedAt" />
          <span v-else>—</span>
          <div v-if="row.internal">报工单号 {{ row.internal.feedbackId }}</div>
          <div>事件编号 {{ row.eventId }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="materialCode" label="物料编码" />
      <el-table-column prop="materialName" label="输入物料" />
      <el-table-column label="领料批号" min-width="135">
        <template #default="{ row }">
          <span v-if="row.candidateLots">候选批号 </span>{{ row.pickLots }}
          <div v-if="row.missingLots">领料批号待核对</div>
        </template>
      </el-table-column>
      <el-table-column prop="quantity" label="损耗量" />
      <el-table-column prop="unitName" label="单位" />
      <el-table-column prop="submissionReasons" label="损耗原因" min-width="155">
        <template #default="{ row }">
          <span v-if="row.submissionReasons">本次报工：{{ row.submissionReasons }}</span>
          <span v-if="row.reasonName">{{ row.reasonName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="审批" min-width="154">
        <template #default="{ row }">
          <template v-if="row.internal">
            <template v-if="row.status === 'APPROVED'">
              已复核
              <div>审批编号 {{ row.internal.reviewId }}</div>
              <div>班长签名 {{ row.internal.reviewSignatureId }}</div>
            </template>
            <span v-else>待复核</span>
          </template>
          <span v-else>{{ row.status === 'APPROVED' ? '已批准' : row.status === 'REJECTED' ? '已拒绝' : '未批准' }}</span>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import type { TeamLeaderActiveOrderDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { inputLossDetails } from './materialBalance'

const props = defineProps<{ order: TeamLeaderActiveOrderDetailRespVO }>()
const details = computed(() => inputLossDetails(props.order))
const spanReasons = ({ row, column }: { row: { reasonSpan: number }; column: { property: string } }) => {
  if (column.property === 'submissionReasons') return { rowspan: row.reasonSpan, colspan: row.reasonSpan ? 1 : 0 }
  return { rowspan: 1, colspan: 1 }
}
</script>
