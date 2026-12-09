<template>
  <el-card
    class="registration-certificate-config"
    data-testid="registration-certificate-config"
    shadow="never"
  >
    <template #header>
      <div class="registration-certificate-config__header">
        <div>
          <div class="registration-certificate-config__title">注册证配置</div>
          <div class="registration-certificate-config__subtitle">
            仅拥有注册证配置权限的账号可查看；修改提醒启停和每日运行时间需要独立修改权限。
          </div>
        </div>
        <el-tag v-if="loaded" type="info" effect="plain">{{ timezoneLabel }}</el-tag>
      </div>
    </template>

    <el-alert
      v-if="loadError"
      class="registration-certificate-config__alert"
      :title="loadError"
      type="error"
      :closable="false"
      show-icon
    />
    <el-alert
      v-if="!canUpdate"
      class="registration-certificate-config__alert"
      title="当前账号只有注册证配置查看权限，不能保存修改。"
      type="warning"
      :closable="false"
      show-icon
    />

    <el-form
      class="registration-certificate-config__form"
      label-width="120px"
      :disabled="loading || saving"
    >
      <el-form-item label="启用提醒">
        <el-switch v-model="form.enabled" :disabled="!canUpdate" />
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
      <el-form-item label="业务时区">
        <span v-if="loaded">{{ timezoneLabel }}</span>
      </el-form-item>
      <el-form-item label="接收规则">
        <div>
          <el-alert
            :title="loaded && recipientsUnconfigured
              ? '国内或 CE 提醒接收人尚未配置完整，请通过通知设置补齐实际接收人。'
              : '提醒及变更确认接收人通过通知设置维护。'"
            type="info"
            :closable="false"
            show-icon
          />
          <el-button v-if="canUpdate && loaded" @click="reminderConfigDialog?.open()">
            通知设置
          </el-button>
        </div>
      </el-form-item>
      <el-form-item label="到期提醒节点">
        <div v-if="loaded">
          <div>国内注册证</div>
          <el-space wrap><el-tag v-for="month in domesticThresholdMonths" :key="month" type="info">到期前 {{ month }} 个自然月</el-tag></el-space>
          <div class="mt-10px">CE 证书</div>
          <el-space wrap><el-tag v-for="month in ceThresholdMonths" :key="month" type="info">到期前 {{ month }} 个自然月</el-tag></el-space>
          <details class="mt-10px"><summary>配置技术详情</summary><p>业务时区：{{ form.timezone }}</p><p>原始月数配置：{{ form.thresholdDaysJson }}</p></details>
        </div>
      </el-form-item>
      <el-form-item>
        <el-button :loading="loading" @click="loadConfig">刷新配置</el-button>
        <el-button
          type="primary"
          :loading="saving"
          :disabled="!canUpdate || !loaded"
          @click="handleSave"
        >
          保存配置
        </el-button>
      </el-form-item>
    </el-form>
  </el-card>
  <ReminderConfigDialog ref="reminderConfigDialog" @success="loadConfig" />
</template>

<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'

import {
  getRegistrationCertificateReminderConfig,
  updateRegistrationCertificateReminderConfig,
  type DccRegistrationCertificateReminderConfigRespVO,
  type RegistrationCertificateThresholdRecipientUserIds
} from '@/api/dcc/registrationCertificate/reminderConfig'
import ReminderConfigDialog from '../ReminderConfigDialog.vue'

const props = defineProps<{
  canUpdate: boolean
}>()

const message = useMessage()

const loading = ref(false)
const saving = ref(false)
const loaded = ref(false)
const loadError = ref('')
const reminderConfigDialog = ref<InstanceType<typeof ReminderConfigDialog>>()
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
  thresholdRecipientUserIds: { T_30: [], T_8: [], T_2: [], T_1: [], CE_T_18: [], CE_T_12: [], CE_T_3: [] },
  rowVersion: 0
})
const recipientsUnconfigured = computed(() =>
  ['T_30', 'T_8', 'T_2', 'T_1', 'CE_T_18', 'CE_T_12', 'CE_T_3'].some((key) =>
    form.thresholdRecipientUserIds[key as keyof RegistrationCertificateThresholdRecipientUserIds]?.length === 0
  )
)

const timezoneLabel = computed(() => form.timezone === 'Asia/Shanghai' ? '北京时间（UTC+8）' : form.timezone)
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
  try { days = JSON.parse(data.thresholdDaysJson) } catch { throw new Error('注册证提醒配置无效：提醒天数格式错误。') }
  if (!Array.isArray(days) || !days.length || days.some((day) => !Number.isInteger(day) || day < 0)) {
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
    if (data.thresholdRecipientUserIds[key] !== undefined && !Array.isArray(data.thresholdRecipientUserIds[key])) {
      throw new Error(`注册证提醒配置返回格式无效：${key} 收件人必须为数组。`)
    }
  }
  if (data.thresholdRecipientUserIds.CHANGE_CONFIRMATION !== undefined
      && !Array.isArray(data.thresholdRecipientUserIds.CHANGE_CONFIRMATION)) {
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
    CE_T_18: data.thresholdRecipientUserIds.CE_T_18 === undefined ? [] : [...data.thresholdRecipientUserIds.CE_T_18],
    CE_T_12: data.thresholdRecipientUserIds.CE_T_12 === undefined ? [] : [...data.thresholdRecipientUserIds.CE_T_12],
    CE_T_3: data.thresholdRecipientUserIds.CE_T_3 === undefined ? [] : [...data.thresholdRecipientUserIds.CE_T_3],
    ...(data.thresholdRecipientUserIds.CHANGE_CONFIRMATION === undefined ? {} : {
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
    applyConfig(await getRegistrationCertificateReminderConfig())
  } catch (error) {
    loaded.value = false
    loadError.value = resolveErrorMessage(error, '注册证提醒配置加载失败。')
    message.error(loadError.value)
  } finally {
    loading.value = false
  }
}

const handleSave = async () => {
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
    const updated = await updateRegistrationCertificateReminderConfig({
      enabled: form.enabled,
      dailyRunTime: form.dailyRunTime,
      thresholdRecipientUserIds: form.thresholdRecipientUserIds,
      expectedRowVersion: form.rowVersion
    })
    applyConfig(updated)
    message.success('注册证配置已保存')
  } catch (error) {
    message.error(resolveErrorMessage(error, '注册证提醒配置保存失败。'))
  } finally {
    saving.value = false
  }
}

onMounted(loadConfig)
defineExpose({ loadConfig })
</script>

<style scoped>
.registration-certificate-config {
  max-width: 920px;
}

.registration-certificate-config__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.registration-certificate-config__title {
  color: #1f2d3d;
  font-size: 16px;
  font-weight: 600;
}

.registration-certificate-config__subtitle {
  margin-top: 4px;
  color: #6b778c;
  font-size: 13px;
}

.registration-certificate-config__alert {
  margin-bottom: 14px;
}

.registration-certificate-config__form {
  margin-top: 4px;
}
</style>
