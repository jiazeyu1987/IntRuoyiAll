<template>
  <ContentWrap v-loading="loading" data-completed-handoff-detail>
    <h2>{{ mode === 'pqc' ? 'PQC' : '生产' }}已办交接记录</h2>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-else-if="detail">
      <el-alert title="此交接已完成，以下为原周期关联的正式提交记录，仅供查看。" type="info" :closable="false" />
      <el-descriptions :column="2" border class="mt-16px">
        <el-descriptions-item label="工单">{{ detail.submission.workOrderCode }}</el-descriptions-item>
        <el-descriptions-item label="产品">{{ detail.submission.productName }}</el-descriptions-item>
        <el-descriptions-item label="原周期">{{ detail.task.activeOrderId }}</el-descriptions-item>
        <el-descriptions-item label="原交接轮次">{{ detail.task.roundId }}</el-descriptions-item>
        <el-descriptions-item label="交接完成时间">{{ formatDateTimeValue(detail.task.completedAt) }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ formatDateTimeValue(detail.submission.submittedAt) }}</el-descriptions-item>
        <el-descriptions-item label="填写人">{{ detail.submission.actualEmployeeUserName }}</el-descriptions-item>
        <el-descriptions-item label="签名人">{{ detail.submission.signatureEmployeeUserName }}</el-descriptions-item>
        <el-descriptions-item label="提交记录">{{ detail.submission.id }}</el-descriptions-item>
        <el-descriptions-item label="电子签名">{{ detail.submission.electronicSignatureId }}</el-descriptions-item>
        <el-descriptions-item v-if="mode === 'production'" label="工序">{{ detail.submission.processName }}</el-descriptions-item>
        <el-descriptions-item v-if="mode === 'pqc'" label="原检验任务">{{ detail.task.sourceId }}</el-descriptions-item>
        <el-descriptions-item label="提交摘要">{{ detail.submission.submittedSummary }}</el-descriptions-item>
      </el-descriptions>
      <ReadableData title="正式提交内容" :source="detail.submission.originalPayloadJson" class="mt-16px" />
    </template>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { formatDateTimeValue } from '@/utils/formatTime'
import ReadableData from '@/components/BusinessData/ReadableData.vue'
import { completedHandoffDetail, type CompletedHandoffDetail } from '@/api/mes/pro/handoff'
import { resolveActiveOrderHandoffTarget } from '@/utils/activeOrderHandoffNavigation'

const props = defineProps<{ mode: 'production' | 'pqc' }>()
const route = useRoute()
const detail = ref<CompletedHandoffDetail>()
const loading = ref(false)
const error = ref('')
let generation = 0
watch(() => route.fullPath, async () => {
  const current = ++generation
  detail.value = undefined
  error.value = ''
  loading.value = true
  try {
    const id = route.query.handoffTaskId
    if (route.query.handoffReadOnly !== '1' || typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id))
      throw new Error('已办交接身份或只读标识无效。')
    const result = await completedHandoffDetail(id)
    if (current !== generation) return
    const task = result.task
    const target = resolveActiveOrderHandoffTarget({ actionUrl: task.actionUrl, handoffTaskId: task.id,
      handoffType: task.taskType, activeOrderId: task.activeOrderId })
    if (!target || target.path !== route.path || task.status !== 'DONE' || String(task.id) !== id
      || task.taskType !== (props.mode === 'pqc' ? 'PQC_HANDOFF' : 'PRODUCTION_HANDOFF')
      || Object.entries(target.query).some(([key, value]) => route.query[key] !== value)
      || Object.keys(route.query).some(key => key !== 'handoffReadOnly' && !Object.hasOwn(target.query, key))
      || String(result.submission.id) !== String(task.completionSourceId))
      throw new Error('已办入口与原任务、周期、来源或轮次不一致，不能查看其他记录。')
    detail.value = result
  } catch (cause) {
    if (current === generation) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (current === generation) loading.value = false
  }
}, { immediate: true })
</script>
