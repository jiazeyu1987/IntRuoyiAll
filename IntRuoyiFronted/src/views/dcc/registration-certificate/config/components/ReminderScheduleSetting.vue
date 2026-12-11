<template>
  <el-card
    class="registration-certificate-config"
    data-testid="registration-certificate-config"
    shadow="never"
  >
    <template #header>
      <div class="config-header"
        ><h2>提醒运行设置</h2><small v-if="loaded">{{ timezoneLabel }}</small></div
      >
    </template>
    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      :closable="false"
      show-icon
      class="mb-16px"
    />
    <el-form
      class="run-form"
      inline
      :disabled="loading || saving || !loaded || !canUpdate"
      @submit.prevent
    >
      <el-form-item label="启用提醒">
        <el-switch v-model="form.enabled" :disabled="!canUpdate" />
        <span v-if="loaded" class="run-state" :class="{ enabled: form.enabled }">{{
          form.enabled ? '已启用' : '已停用'
        }}</span>
      </el-form-item>
      <el-form-item label="每日运行时间">
        <el-time-picker
          v-model="form.dailyRunTime"
          value-format="HH:mm"
          format="HH:mm"
          :clearable="false"
          :disabled="!canUpdate"
        />
      </el-form-item>
    </el-form>
    <div class="run-actions">
      <el-button :loading="loading" :disabled="saving" @click="loadConfig">刷新配置</el-button>
      <el-button
        type="primary"
        :loading="saving"
        :disabled="!canUpdate || !loaded || loading"
        @click="handleSave"
        >保存配置</el-button
      >
    </div>
    <template #footer>
      <div class="config-footer">
        <small
          >修改提醒启停及运行时间需要独立修改权限。{{
            !canUpdate ? '当前账号仅可查看。' : ''
          }}</small
        >
        <details v-if="loaded"
          ><summary>配置技术详情</summary><p>业务时区：{{ form.timezone }}</p
          ><p>原始月数配置：{{ form.thresholdDaysJson }}</p></details
        >
      </div>
    </template>
  </el-card>
</template>

<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'

import {
  getRegistrationCertificateReminderConfig,
  updateRegistrationCertificateReminderSchedule,
  type DccRegistrationCertificateReminderConfigRespVO,
  type RegistrationCertificateThresholdRecipientUserIds
} from '@/api/dcc/registrationCertificate/reminderConfig'

const props = defineProps<{
  canUpdate: boolean
}>()

const message = useMessage()

const loading = ref(false)
const saving = ref(false)
const loaded = ref(false)
const loadError = ref('')
const emit = defineEmits<{ success: [config: DccRegistrationCertificateReminderConfigRespVO] }>()
interface RegistrationCertificateReminderConfigForm {
  enabled: boolean
  dailyRunTime: string
  timezone: string
  thresholdDaysJson: string
  thresholdRecipientUserIds: RegistrationCertificateThresholdRecipientUserIds
  rowVersion: number
}

const form = reactive<RegistrationCertificateReminderConfigForm>({
  enabled: true,
  dailyRunTime: '09:00',
  timezone: 'Asia/Shanghai',
  thresholdDaysJson: '',
  thresholdRecipientUserIds: {
    T_30: [],
    T_8: [],
    T_2: [],
    T_1: [],
    CE_T_18: [],
    CE_T_12: [],
    CE_T_3: []
  },
  rowVersion: 0
})
const recipientsUnconfigured = computed(() =>
  ['T_30', 'T_8', 'T_2', 'T_1', 'CE_T_18', 'CE_T_12', 'CE_T_3'].some(
    (key) =>
      form.thresholdRecipientUserIds[key as keyof RegistrationCertificateThresholdRecipientUserIds]
        ?.length === 0
  )
)

const timezoneLabel = computed(() =>
  form.timezone === 'Asia/Shanghai' ? '北京时间（UTC+8）' : form.timezone
)
const domesticThresholdMonths = [30, 8, 2, 1]
const ceThresholdMonths = [18, 12, 3]

const resolveErrorMessage = (error: unknown, defaultMessage: string) => {
  if (error instanceof Error && error.message.trim()) return toChineseErrorMessage(error.message)
  const responseData =
    typeof error === 'object' && error !== null && 'response' in error
      ? (error as { response?: { data?: { msg?: unknown; message?: unknown } } }).response?.data
      : undefined
  const responseMessage = responseData?.msg || responseData?.message
  return typeof responseMessage === 'string' && responseMessage.trim()
    ? toChineseErrorMessage(responseMessage)
    : defaultMessage
}

const assertConfigShape = (data: DccRegistrationCertificateReminderConfigRespVO) => {
  if (!data || typeof data.rowVersion !== 'number') {
    throw new Error('注册证提醒配置返回格式无效：缺少版本号。')
  }
  if (typeof data.dailyRunTime !== 'string' || !/^\d{2}:\d{2}$/.test(data.dailyRunTime)) {
    throw new Error('注册证提醒配置返回格式无效：每日运行时间必须为 HH:mm。')
  }
  if (typeof data.timezone !== 'string' || !data.timezone.trim()) {
    throw new Error('注册证提醒配置返回格式无效：缺少业务时区。')
  }
  if (typeof data.thresholdDaysJson !== 'string' || !data.thresholdDaysJson.trim()) {
    throw new Error('注册证提醒配置返回格式无效：缺少阈值规则。')
  }
  let days: unknown
  try {
    days = JSON.parse(data.thresholdDaysJson)
  } catch {
    throw new Error('注册证提醒配置无效：提醒天数格式错误。')
  }
  if (
    !Array.isArray(days) ||
    !days.length ||
    days.some((day) => !Number.isInteger(day) || day < 0)
  ) {
    throw new Error('注册证提醒配置无效：提醒天数必须为非负整数列表。')
  }
  if (!data.thresholdRecipientUserIds || typeof data.thresholdRecipientUserIds !== 'object') {
    throw new Error('注册证提醒配置返回格式无效：缺少阈值收件人。')
  }
  for (const key of ['T_30', 'T_8', 'T_2', 'T_1'] as const) {
    if (!Array.isArray(data.thresholdRecipientUserIds[key])) {
      throw new Error(`注册证提醒配置返回格式无效：${key} 收件人必须为数组。`)
    }
  }
  for (const key of ['CE_T_18', 'CE_T_12', 'CE_T_3'] as const) {
    if (
      data.thresholdRecipientUserIds[key] !== undefined &&
      !Array.isArray(data.thresholdRecipientUserIds[key])
    ) {
      throw new Error(`注册证提醒配置返回格式无效：${key} 收件人必须为数组。`)
    }
  }
  if (
    data.thresholdRecipientUserIds.CHANGE_CONFIRMATION !== undefined &&
    !Array.isArray(data.thresholdRecipientUserIds.CHANGE_CONFIRMATION)
  ) {
    throw new Error('注册证配置返回格式无效：变更确认收件人必须为数组。')
  }
}

const applyConfig = (data: DccRegistrationCertificateReminderConfigRespVO) => {
  assertConfigShape(data)
  form.enabled = data.enabled === true
  form.dailyRunTime = data.dailyRunTime
  form.timezone = data.timezone
  form.thresholdDaysJson = data.thresholdDaysJson
  form.thresholdRecipientUserIds = {
    T_30: [...data.thresholdRecipientUserIds.T_30],
    T_8: [...data.thresholdRecipientUserIds.T_8],
    T_2: [...data.thresholdRecipientUserIds.T_2],
    T_1: [...data.thresholdRecipientUserIds.T_1],
    CE_T_18:
      data.thresholdRecipientUserIds.CE_T_18 === undefined
        ? []
        : [...data.thresholdRecipientUserIds.CE_T_18],
    CE_T_12:
      data.thresholdRecipientUserIds.CE_T_12 === undefined
        ? []
        : [...data.thresholdRecipientUserIds.CE_T_12],
    CE_T_3:
      data.thresholdRecipientUserIds.CE_T_3 === undefined
        ? []
        : [...data.thresholdRecipientUserIds.CE_T_3],
    ...(data.thresholdRecipientUserIds.CHANGE_CONFIRMATION === undefined
      ? {}
      : {
          CHANGE_CONFIRMATION: [...data.thresholdRecipientUserIds.CHANGE_CONFIRMATION]
        })
  }
  form.rowVersion = data.rowVersion
  loaded.value = true
}

const loadConfig = async () => {
  loading.value = true
  loadError.value = ''
  try {
    const config = await getRegistrationCertificateReminderConfig()
    applyConfig(config)
  } catch (error) {
    loaded.value = false
    loadError.value = resolveErrorMessage(error, '注册证提醒配置加载失败。')
    message.error(loadError.value)
  } finally {
    loading.value = false
  }
}

const handleSave = async () => {
  if (loading.value || saving.value) return
  if (!props.canUpdate) {
    message.error('无权修改注册证配置。')
    return
  }
  if (!loaded.value) {
    message.error('请先加载注册证提醒配置。')
    return
  }
  saving.value = true
  try {
    const updated = await updateRegistrationCertificateReminderSchedule({
      enabled: form.enabled,
      dailyRunTime: form.dailyRunTime,
      expectedRowVersion: form.rowVersion
    })
    applyConfig(updated)
    emit('success', updated)
    message.success('注册证配置已保存')
  } catch (error) {
    message.error(resolveErrorMessage(error, '注册证提醒配置保存失败。'))
  } finally {
    saving.value = false
  }
}

onMounted(loadConfig)
const syncRecipientConfig = (config: DccRegistrationCertificateReminderConfigRespVO) => {
  assertConfigShape(config)
  form.thresholdRecipientUserIds = structuredClone(config.thresholdRecipientUserIds)
  form.rowVersion = config.rowVersion
}
defineExpose({ loadConfig, syncRecipientConfig })
</script>

<style scoped>
.config-header,
.config-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}
h2 {
  margin: 0;
  font-size: 16px;
}
small,
details {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.run-form {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 12px;
}
.run-form :deep(.el-form-item) {
  margin-bottom: 0;
}
.run-form :deep(.el-date-editor) {
  width: 150px;
}
.run-state {
  margin-left: 12px;
  color: var(--el-text-color-secondary);
}
.enabled {
  color: var(--el-color-primary);
}
.run-actions {
  float: right;
}
@media (max-width: 900px) {
  .run-form {
    display: flex;
  }
  .run-actions {
    float: none;
    margin-top: 16px;
    text-align: right;
  }
}
</style>
