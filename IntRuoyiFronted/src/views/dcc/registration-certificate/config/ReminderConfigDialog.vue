<template>
  <Dialog v-model="dialogVisible" title="通知设置" width="640px">
    <el-alert
      v-if="loaded && recipientsUnconfigured"
      title="国内或 CE 提醒接收人尚未配置完整，请按实际职责补齐后保存。"
      type="info"
      :closable="false"
      show-icon
    />
    <el-form
      ref="formRef"
      v-loading="loading"
      :model="formData"
      :rules="formRules"
      label-width="150px"
      data-testid="registration-certificate-notification-settings"
    >
      <el-form-item
        v-for="threshold in thresholds"
        :key="threshold.key"
        :label="threshold.label"
        :prop="`thresholdRecipientUserIds.${threshold.key}`"
      >
        <div class="recipient-editor">
          <div
            v-if="formData.thresholdRecipientUserIds[threshold.key].length"
            class="selected-recipient-tags"
            data-testid="selected-recipient-tags"
          >
            <el-tag
              v-for="userId in formData.thresholdRecipientUserIds[threshold.key]"
              :key="userId"
              closable
              @close="removeRecipient(threshold.key, userId)"
            >
              {{ formatRecipientLabel(userId) }}
            </el-tag>
          </div>
          <UserSelectV2
            v-model="formData.thresholdRecipientUserIds[threshold.key]"
            class="recipient-picker-trigger"
            :multiple="true"
            :hide-selected-label="true"
            :user-options="userOptions"
            :placeholder="formData.thresholdRecipientUserIds[threshold.key].length ? '' : '选择通知接收人'"
            @change="handleRecipientChange(threshold.key, $event)"
          />
        </div>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button
        v-hasPermi="['dcc:registration-certificate:config:update']"
        type="primary"
        :loading="saving"
        @click="submit"
      >
        保存
      </el-button>
    </template>
  </Dialog>

</template>

<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { hasExplicitConfigPermission } from '@/utils/businessConfigAccess'
import {
  getRegistrationCertificateReminderConfig,
  updateRegistrationCertificateReminderConfig,
  type RegistrationCertificateThresholdRecipientUserIds
} from '@/api/dcc/registrationCertificate/reminderConfig'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import UserSelectV2 from '@/views/system/user/components/UserSelectV2.vue'

type ThresholdKey = keyof RegistrationCertificateThresholdRecipientUserIds

const thresholds: Array<{ key: ThresholdKey; label: string }> = [
  { key: 'CHANGE_CONFIRMATION', label: '变更生效确认人员' },
  { key: 'T_30', label: '国内到期前 30 个月' },
  { key: 'T_8', label: '国内到期前 8 个月' },
  { key: 'T_2', label: '国内到期前 2 个月' },
  { key: 'T_1', label: '国内到期前 1 个月' },
  { key: 'CE_T_18', label: 'CE 到期前 18 个月' },
  { key: 'CE_T_12', label: 'CE 到期前 12 个月' },
  { key: 'CE_T_3', label: 'CE 到期前 3 个月' }
]

const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const dialogVisible = ref(false)
const loading = ref(false)
const saving = ref(false)
const loaded = ref(false)
const formRef = ref<FormInstance>()
const userOptions = ref<UserVO[]>([])
const formData = reactive({
  enabled: true,
  dailyRunTime: '09:00',
  rowVersion: 0,
  thresholdRecipientUserIds: createEmptyRecipients()
})
const recipientsUnconfigured = computed(() =>
  ['T_30', 'T_8', 'T_2', 'T_1', 'CE_T_18', 'CE_T_12', 'CE_T_3'].some((key) =>
    formData.thresholdRecipientUserIds[key as ThresholdKey]?.length === 0
  )
)
const formRules: FormRules = Object.fromEntries(
  thresholds.map(({ key }) => [
    `thresholdRecipientUserIds.${key}`,
    [{ required: true, type: 'array', min: 1, message: '请至少选择一名通知接收人', trigger: 'change' }]
  ])
)

const open = async () => {
  if (!hasExplicitConfigPermission('dcc:registration-certificate:config:query')) {
    message.error('无权查看通知设置。')
    return
  }
  dialogVisible.value = true
  loaded.value = false
  loading.value = true
  try {
    const [config, users] = await Promise.all([
      getRegistrationCertificateReminderConfig(),
      getSimpleUserList()
    ])
    // /system/user/simple-list already returns enabled users; UserSimpleRespVO has no status field.
    userOptions.value = users.filter((user) => user.disabled !== true)
    formData.enabled = config.enabled
    formData.dailyRunTime = config.dailyRunTime
    formData.rowVersion = config.rowVersion
    for (const { key } of thresholds) {
      formData.thresholdRecipientUserIds[key] = normalizeUserIds(
        (key === 'CHANGE_CONFIRMATION' || key.startsWith('CE_')) && config.thresholdRecipientUserIds[key] === undefined
          ? []
          : config.thresholdRecipientUserIds[key]
      )
    }
    loaded.value = true
  } catch (error) {
    dialogVisible.value = false
    throw error
  } finally {
    loading.value = false
  }
}

const submit = async () => {
  if (loading.value || saving.value || !loaded.value) return
  if (!hasExplicitConfigPermission('dcc:registration-certificate:config:update')) {
    message.error('无权修改通知设置。')
    return
  }
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || loading.value || saving.value || !loaded.value) return
  if (!hasExplicitConfigPermission('dcc:registration-certificate:config:update')) {
    message.error('无权修改通知设置。')
    return
  }
  saving.value = true
  try {
    const updated = await updateRegistrationCertificateReminderConfig({
      enabled: formData.enabled,
      dailyRunTime: formData.dailyRunTime,
      expectedRowVersion: formData.rowVersion,
      thresholdRecipientUserIds: {
        T_30: normalizeUserIds(formData.thresholdRecipientUserIds.T_30),
        T_8: normalizeUserIds(formData.thresholdRecipientUserIds.T_8),
        T_2: normalizeUserIds(formData.thresholdRecipientUserIds.T_2),
        CE_T_18: normalizeUserIds(formData.thresholdRecipientUserIds.CE_T_18),
        CE_T_12: normalizeUserIds(formData.thresholdRecipientUserIds.CE_T_12),
        CE_T_3: normalizeUserIds(formData.thresholdRecipientUserIds.CE_T_3),
        T_1: normalizeUserIds(formData.thresholdRecipientUserIds.T_1),
        CHANGE_CONFIRMATION: normalizeUserIds(formData.thresholdRecipientUserIds.CHANGE_CONFIRMATION)
      }
    })
    formData.rowVersion = updated.rowVersion
    message.success('通知设置已保存')
    dialogVisible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

const validateRecipients = async (threshold: ThresholdKey) => {
  await nextTick()
  await formRef.value?.validateField(`thresholdRecipientUserIds.${threshold}`).catch(() => false)
}

const handleRecipientChange = (threshold: ThresholdKey, users: UserVO | UserVO[] | undefined) => {
  const changedUsers = Array.isArray(users) ? users : users ? [users] : []
  for (const user of changedUsers) {
    const userId = normalizeUserId(user.id)
    if (!userOptions.value.some((candidate) => normalizeUserId(candidate.id) === userId)) {
      userOptions.value.push(user)
    }
  }
  void validateRecipients(threshold)
}

const removeRecipient = (threshold: ThresholdKey, userId: number) => {
  const normalizedUserId = normalizeUserId(userId)
  formData.thresholdRecipientUserIds[threshold] = (formData.thresholdRecipientUserIds[threshold] || [])
    .filter((currentUserId) => normalizeUserId(currentUserId) !== normalizedUserId)
  void validateRecipients(threshold)
}

function createEmptyRecipients(): RegistrationCertificateThresholdRecipientUserIds {
  return { T_30: [], T_8: [], T_2: [], T_1: [], CE_T_18: [], CE_T_12: [], CE_T_3: [], CHANGE_CONFIRMATION: [] }
}

function formatUserLabel(user: UserVO) {
  return user.deptName ? `${user.nickname}（${user.deptName}）` : user.nickname
}

function formatRecipientLabel(userId: number) {
  const user = userOptions.value.find(
    (candidate) => normalizeUserId(candidate.id) === normalizeUserId(userId)
  )
  return user ? formatUserLabel(user) : `未识别用户（ID ${userId}）`
}

function normalizeUserId(userId: number | string) {
  return Number(userId)
}

function normalizeUserIds(userIds: unknown) {
  if (!Array.isArray(userIds)) {
    throw new Error('注册证提醒配置返回格式无效：阈值收件人必须为数组。')
  }
  return Array.from(new Set(userIds.map(normalizeUserId))).filter((userId) => Number.isFinite(userId))
}

defineExpose({ open })
</script>

<style scoped>
.recipient-editor {
  display: flex;
  width: 100%;
  min-width: 0;
  min-height: 32px;
  box-sizing: border-box;
  align-items: center;
  flex-wrap: wrap;
  padding: 0 10px;
  border: 1px solid var(--el-border-color);
  border-radius: var(--el-border-radius-base);
}

.recipient-editor:focus-within {
  border-color: var(--el-color-primary);
}

.el-form-item.is-error .recipient-editor {
  border-color: var(--el-color-danger);
}

.selected-recipient-tags {
  display: flex;
  max-width: 100%;
  flex-wrap: wrap;
  gap: 6px;
  padding: 3px 0;
}

.selected-recipient-tags :deep(.el-tag) {
  max-width: 100%;
}

.selected-recipient-tags :deep(.el-tag__content) {
  overflow: hidden;
  text-overflow: ellipsis;
}

.recipient-picker-trigger {
  flex: 1;
  min-width: 32px;
}

.recipient-picker-trigger :deep(.el-input .el-input__wrapper) {
  padding: 0;
  background: transparent;
  box-shadow: none;
}
</style>
