<template>
  <Dialog v-model="visible" title="报工只读追溯" width="800px">
    <div v-loading="loading">
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-descriptions v-if="record" :column="2" border>
        <el-descriptions-item label="报工单号">{{ record.code }}</el-descriptions-item>
        <el-descriptions-item label="报工编号">{{ record.id }}</el-descriptions-item>
        <el-descriptions-item label="生产订单">{{ record.workOrderCode || '未关联工单' }}</el-descriptions-item>
        <el-descriptions-item label="工单批次">{{ record.batchCode || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="工序">{{ record.processName }}</el-descriptions-item>
        <el-descriptions-item label="报工人">{{ record.feedbackUserNickname }}</el-descriptions-item>
        <el-descriptions-item label="报工数量">{{ displayDecimal(record.feedbackQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="良品数量">{{ displayDecimal(record.qualifiedQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="不良品数量">{{ displayDecimal(record.unqualifiedQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="待检数量">{{ displayDecimal(record.uncheckQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="工废数量">{{ displayDecimal(record.laborScrapQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="料废数量">{{ displayDecimal(record.materialScrapQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="其他损耗数量">{{ displayDecimal(record.otherScrapQuantity) }}</el-descriptions-item>
        <el-descriptions-item label="损耗原因">{{ record.lossReasonNameSnapshot || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="导入来源" :span="2">
          <template v-if="record.sourceImportRecordId">{{ record.sourceImportFileName }} / {{ record.sourceImportSheetName }} / 第 {{ record.sourceImportRowNo }} 行</template>
          <template v-else>非导入记录</template>
        </el-descriptions-item>
      </el-descriptions>
      <template v-if="record">
        <el-divider>正式提交签名</el-divider>
        <el-alert v-if="!canReadSignatures" title="当前账号没有签名查询权限" type="info" :closable="false" />
        <template v-else>
          <el-button :loading="signatureLoading" @click="loadSignatures">查询签名证据</el-button>
          <el-alert v-if="signatureError" :title="signatureError" type="error" :closable="false" />
          <el-table v-if="signatures" :data="signatures" empty-text="此条报工没有关联的正式生产提交签名">
            <el-table-column prop="eventId" label="提交记录" />
            <el-table-column prop="signatureId" label="签名编号" />
            <el-table-column prop="signerId" label="签署身份编号" />
            <el-table-column prop="signerName" label="签署人" />
            <el-table-column label="身份类型"><template #default="{ row }">{{ row.identityDomain === 'SYSTEM_USER' ? '系统用户' : row.identityDomain === 'MES_EMPLOYEE_PROFILE' ? '员工档案' : row.identityDomain }}</template></el-table-column>
            <el-table-column label="实际完成时间" min-width="180"><template #default="{ row }">
              <SignatureTimeLink :signer="row.signerName" :signature-id="row.signatureId"
                :completed-at="row.completedAt" :signed-at="row.signedAt" />
            </template></el-table-column>
            <el-table-column prop="meaning" label="签署含义" />
            <el-table-column prop="evidenceHash" label="证据摘要" min-width="180" show-overflow-tooltip />
          </el-table>
        </template>
      </template>
    </div>
    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </Dialog>
</template>

<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { displayDecimal } from '@/utils/decimalDisplay'
import { ProFeedbackApi, type ProFeedbackVO } from '@/api/mes/pro/feedback'
import request from '@/config/axios'
import { checkPermi } from '@/utils/permission'
const canReadSignatures = computed(() => checkPermi(['mes:pro-batch-record-execution:signature-query']))
const signatures = ref<Array<{ eventId: number; signatureId: number; signerId: number; identityDomain: string; signerName?: string; signedAt: string; completedAt: string; meaning: string; evidenceHash: string }>>()
const signatureLoading = ref(false)
const signatureError = ref('')
const loadSignatures = async () => {
  if (!record.value || !canReadSignatures.value) return
  signatureLoading.value = true
  signatureError.value = ''
  signatures.value = undefined
  try {
    signatures.value = await request.get({ url: '/mes/pro/feedback/trace/signatures', params: { feedbackId: record.value.id } })
  } catch (cause) {
    signatureError.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    signatureLoading.value = false
  }
}
const visible = ref(false)
const loading = ref(false)
const record = ref<ProFeedbackVO>()
const error = ref('')
const open = async (id: number) => {
  if (loading.value || signatureLoading.value) return
  visible.value = true
  record.value = undefined
  signatures.value = undefined
  signatureError.value = ''
  error.value = ''
  loading.value = true
  try {
    const result = await ProFeedbackApi.getFeedback(id)
    if (!result) throw new Error('报工记录不存在或已删除')
    record.value = result
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
