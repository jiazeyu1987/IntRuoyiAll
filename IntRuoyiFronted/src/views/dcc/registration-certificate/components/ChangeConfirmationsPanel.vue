<template>
  <el-card v-if="loading || error || records.length" shadow="never" class="mt-16px" header="变更生效通知与确认" v-loading="loading">
    <el-alert v-if="error" type="error" :closable="false" :title="error" />
    <el-table v-else-if="records.length" :data="records" empty-text="暂无变更通知记录">
      <el-table-column label="版本"><template #default="{ row }">{{ row.versionNo == null ? '版本号未记录' : '第 ' + row.versionNo + ' 版' }}</template></el-table-column>
      <el-table-column label="接收人"><template #default="{ row }">{{ row.recipientName || '接收人姓名未记录' }}</template></el-table-column>
      <el-table-column prop="sentAt" label="发送时间（北京时间）" :formatter="registrationCertificateDateTimeFormatter" />
      <el-table-column label="确认记录（北京时间）">
        <template #default="{ row }">
          <span v-if="row.confirmedAt">已确认：{{ formatRegistrationCertificateDateTime(row.confirmedAt) }}</span>
          <el-button v-else-if="messageId" type="primary" :loading="saving" @click="confirm">
            确认已知悉本次变更
          </el-button>
          <span v-else>待本人确认</span>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { registrationCertificateDateTimeFormatter, formatRegistrationCertificateDateTime } from '../shared/dateTimeDisplay'
import { listChangeConfirmations, getMyChangeConfirmation, confirmMyCertificateChange,
  type ChangeConfirmation } from '@/api/dcc/registrationCertificate/changeConfirmations'

const props = defineProps<{ certificateId?: number | string; messageId?: number | string }>()
const emit = defineEmits<{ stateChanged: [{ loading: boolean; count: number; error: string }] }>()
const records = ref<ChangeConfirmation[]>([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
let generation = 0
watch(() => [props.certificateId, props.messageId], async () => {
  const token = ++generation
  records.value = []
  error.value = ''
  loading.value = true
  emit('stateChanged', { loading: true, count: 0, error: '' })
  try {
    if (Boolean(props.certificateId) === Boolean(props.messageId)) throw new Error('变更通知入口信息缺失或冲突，请从注册证详情或通知列表重新打开。')
    const result = props.messageId
      ? [await getMyChangeConfirmation(props.messageId)]
      : await listChangeConfirmations(props.certificateId!)
    if (token === generation) records.value = result
  } catch (cause) {
    if (token === generation) error.value = cause instanceof Error ? cause.message : '读取变更通知记录失败'
  } finally { if (token === generation) { loading.value = false; emit('stateChanged', { loading: false, count: records.value.length, error: error.value }) } }
}, { immediate: true })

const confirm = async () => {
  if (!props.messageId || saving.value || loading.value) return
  const token = generation
  saving.value = true
  error.value = ''
  try {
    const result = await confirmMyCertificateChange(props.messageId)
    if (token === generation) records.value = [result]
  } catch (cause) {
    if (token === generation) error.value = cause instanceof Error ? cause.message : '确认本次变更失败'
  } finally { saving.value = false }
}
</script>
