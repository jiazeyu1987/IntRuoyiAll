<template>
  <section v-if="source" class="active-order-rework-source" data-active-order-rework-source>
    <el-alert v-if="location.error" :title="location.error" type="error" :closable="false" show-icon />
    <el-descriptions v-else :column="2" :label-width="112" border size="small">
      <el-descriptions-item label="当前生产周期"><span data-active-order-rework-current-cycle>{{ source.currentActiveOrderId }}</span></el-descriptions-item>
      <el-descriptions-item label="原生产周期">
        <router-link v-if="location.target && canOpenBusinessLink(router, location.target, 'mes:pro-edhr-batch-execution:query')" :to="location.target" data-active-order-rework-source-link>{{ source.sourceActiveOrderId }}</router-link>
        <span v-else data-active-order-rework-source-readonly>{{ source.sourceActiveOrderId }}（完整原周期批记录需历史追溯权限）</span>
      </el-descriptions-item>
      <el-descriptions-item label="原周期状态">已结束并转入返工</el-descriptions-item>
      <el-descriptions-item label="不合格评审">{{ source.reviewCode }}（{{ source.reviewId }}）</el-descriptions-item>
      <el-descriptions-item label="QA处置">返工</el-descriptions-item>
      <el-descriptions-item label="不合格原因">{{ source.nonconformanceReason }}</el-descriptions-item>
      <el-descriptions-item label="QA意见">{{ source.reviewOpinion }}</el-descriptions-item>
      <el-descriptions-item label="QA签署人">{{ source.qaSignature.signerName }}（账号 {{ source.qaUserId }}）</el-descriptions-item>
      <el-descriptions-item label="QA签名编号"><span data-active-order-rework-qa-signature>{{ source.qaSignature.signatureId }}</span></el-descriptions-item>
      <el-descriptions-item label="QA实际完成时间">
        <SignatureTimeLink :signer="source.qaSignature.signerName" :signature-id="source.qaSignature.signatureId"
          :signed-at="source.qaSignature.signedAt" :completed-at="source.qaSignature.completedAt" />
      </el-descriptions-item>
      <el-descriptions-item label="证据核验">{{ verificationStatusLabel(source.qaSignatureVerification.verificationStatus) }}</el-descriptions-item>
    </el-descriptions>
  </section>
</template>

<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { useRouter } from 'vue-router'
import { canOpenBusinessLink } from '@/utils/businessLinkAccess'
const router = useRouter()
import { computed } from 'vue'
import { useUserStore } from '@/store/modules/user'
import type { TeamLeaderActiveOrderReworkSourceRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { buildReworkSourceDetailLocation } from './activeOrderReworkSourceLocation'
import { verificationStatusLabel } from './activeOrderDisplayLabels'

const props = defineProps<{ activeOrderId: number | string; source?: TeamLeaderActiveOrderReworkSourceRespVO }>()
const userStore = useUserStore()
const canOpenSourceHistory = computed(() => userStore.permissions.has('*:*:*') || userStore.permissions.has('mes:pro-edhr-batch-execution:query'))
const location = computed(() => {
  try {
    return { target: buildReworkSourceDetailLocation(props.activeOrderId, props.source, canOpenSourceHistory.value), error: '' }
  } catch (error) {
    return { target: undefined, error: error instanceof Error ? error.message : '返工来源读取失败' }
  }
})
</script>

<style scoped>
.active-order-rework-source :deep(.el-descriptions__table) {
  table-layout: fixed;
}

.active-order-rework-source :deep(.el-descriptions__label) {
  width: 112px;
  white-space: nowrap;
}

.active-order-rework-source :deep(.el-descriptions__content) {
  overflow-wrap: anywhere;
}
</style>
