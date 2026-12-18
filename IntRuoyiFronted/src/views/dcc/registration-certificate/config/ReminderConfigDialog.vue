<template>
  <component
    :is="embedded ? ElCard : Dialog"
    v-model="dialogVisible"
    title="通知设置"
    width="960px"
    shadow="never"
    class="notification-settings"
  >
    <template v-if="embedded" #header
      ><div class="settings-header"
        ><div><h2>通知接收规则</h2><p>按证件所属公司和固定提醒节点设置通知接收人</p></div
        ><small>8 项通知规则</small></div
      ></template
    >
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon />
    <el-alert
      v-if="loaded && recipientsUnconfigured"
      title="国内或 CE 提醒接收人尚未配置完整，请按实际职责补齐后保存。"
      type="info"
      :closable="false"
      show-icon
    />
    <div class="mb-16px">
      <label for="reminder-owner-company">证件所属公司</label>
      <el-select
        id="reminder-owner-company"
        v-model="ownerCompanyId"
        filterable
        placeholder="请选择证件所属公司"
        :disabled="loading || saving"
        @change="open"
      >
        <el-option
          v-for="company in companies"
          :key="company.id"
          :label="company.name"
          :value="company.id"
        />
      </el-select>
      <p>到期提醒仅发送给所选公司配置的人员；变更生效确认人员为统一配置。</p>
    </div>
    <el-form
      ref="formRef"
      v-loading="loading"
      :model="formData"
      :rules="formRules"
      label-width="140px"
      :disabled="!canUpdate || loading || saving || !loaded || !ownerCompanyId"
      data-testid="registration-certificate-notification-settings"
    >
      <div class="rule-groups">
        <section
          v-for="group in thresholdGroups"
          :key="group.title"
          class="rule-group"
          :class="{ 'confirmation-group': group.confirmation }"
        >
          <div v-if="!group.confirmation" class="group-header"
            ><h3>{{ group.title }}</h3
            ><small>{{ group.thresholds.length }} 个到期提醒节点</small></div
          >
          <el-form-item
            v-for="threshold in group.thresholds"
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
                  :closable="canUpdate && !loading && !saving"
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
                :clearable="false"
                :user-options="userOptions"
                placeholder="＋ 添加"
                @change="handleRecipientChange(threshold.key, $event)"
              />
            </div>
          </el-form-item>
        </section>
      </div>
    </el-form>

    <template #footer>
      <small v-if="embedded">提醒节点为固定规则，仅维护通知接收人。</small>
      <el-button v-if="embedded" :disabled="loading || saving" @click="open"
        >刷新通知配置</el-button
      >
      <el-button v-else @click="dialogVisible = false">取消</el-button>
      <el-button
        v-hasPermi="['dcc:registration-certificate:config:update']"
        type="primary"
        :loading="saving"
        :disabled="!canUpdate || !loaded || loading || !ownerCompanyId"
        @click="submit"
      >
        保存通知配置
      </el-button>
    </template>
  </component>
</template>

<script setup lang="ts">
import { ElCard, type FormInstance, type FormRules } from 'element-plus'
import { Dialog } from '@/components/Dialog'
import { hasExplicitConfigPermission } from '@/utils/businessConfigAccess'
import {
  getRegistrationCertificateReminderConfig,
  getRegistrationCertificateReminderCompanies,
  getRegistrationCertificateCompanyReminderConfig,
  updateRegistrationCertificateReminderConfig,
  type DccRegistrationCertificateReminderConfigRespVO,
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

const thresholdGroups = [
  {
    title: '国内注册证',
    thresholds: thresholds
      .filter(({ key }) => key.startsWith('T_'))
      .map((item) => ({ ...item, label: item.label.replace('国内', '') })),
    confirmation: false
  },
  {
    title: 'CE 证书',
    thresholds: thresholds
      .filter(({ key }) => key.startsWith('CE_'))
      .map((item) => ({ ...item, label: item.label.replace('CE ', '') })),
    confirmation: false
  },
  {
    title: '变更生效确认',
    thresholds: thresholds.filter(({ key }) => key === 'CHANGE_CONFIRMATION'),
    confirmation: true
  }
]
const props = defineProps<{ embedded?: boolean }>()
const canUpdate = computed(() =>
  hasExplicitConfigPermission('dcc:registration-certificate:config:update')
)
const loadError = ref('')
const message = useMessage()
const emit = defineEmits<{ success: [config: DccRegistrationCertificateReminderConfigRespVO] }>()
const dialogVisible = ref(false)
const loading = ref(false)
const saving = ref(false)
const loaded = ref(false)
const formRef = ref<FormInstance>()
const userOptions = ref<UserVO[]>([])
const companies = ref<Array<{ id: number | string; name: string }>>([])
const ownerCompanyId = ref<number | string>()
const formData = reactive({
  enabled: true,
  dailyRunTime: '09:00',
  rowVersion: 0,
  thresholdRecipientUserIds: createEmptyRecipients()
})
const recipientsUnconfigured = computed(() =>
  ['T_30', 'T_8', 'T_2', 'T_1', 'CE_T_18', 'CE_T_12', 'CE_T_3'].some(
    (key) => formData.thresholdRecipientUserIds[key as ThresholdKey]?.length === 0
  )
)
const formRules: FormRules = Object.fromEntries(
  thresholds.map(({ key }) => [
    `thresholdRecipientUserIds.${key}`,
    [
      {
        required: true,
        type: 'array',
        min: 1,
        message: '请至少选择一名通知接收人',
        trigger: 'change'
      }
    ]
  ])
)

const open = async () => {
  if (!hasExplicitConfigPermission('dcc:registration-certificate:config:query')) {
    message.error('无权查看通知设置。')
    return
  }
  loadError.value = ''
  dialogVisible.value = true
  loaded.value = false
  loading.value = true
  try {
    const [config, users, companyOptions] = await Promise.all([
      ownerCompanyId.value
        ? getRegistrationCertificateCompanyReminderConfig(ownerCompanyId.value)
        : getRegistrationCertificateReminderConfig(),
      getSimpleUserList(),
      getRegistrationCertificateReminderCompanies()
    ])
    companies.value = companyOptions
    // /system/user/simple-list already returns enabled users; UserSimpleRespVO has no status field.
    userOptions.value = users.filter((user) => user.disabled !== true)
    formData.enabled = config.enabled
    formData.dailyRunTime = config.dailyRunTime
    formData.rowVersion = config.rowVersion
    for (const { key } of thresholds) {
      formData.thresholdRecipientUserIds[key] = normalizeUserIds(
        (key === 'CHANGE_CONFIRMATION' || key.startsWith('CE_')) &&
          config.thresholdRecipientUserIds[key] === undefined
          ? []
          : config.thresholdRecipientUserIds[key]
      )
    }
    if (!ownerCompanyId.value) {
      for (const { key } of thresholds) {
        if (key !== 'CHANGE_CONFIRMATION') formData.thresholdRecipientUserIds[key] = []
      }
    }
    loaded.value = true
    await nextTick()
    formRef.value?.clearValidate()
  } catch (error) {
    loadError.value = error instanceof Error ? error.message : '通知配置加载失败'
    dialogVisible.value = false
    throw error
  } finally {
    loading.value = false
  }
}

const submit = async () => {
  if (loading.value || saving.value || !loaded.value || !ownerCompanyId.value) return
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
      ownerCompanyId: ownerCompanyId.value,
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
        CHANGE_CONFIRMATION: normalizeUserIds(
          formData.thresholdRecipientUserIds.CHANGE_CONFIRMATION
        )
      }
    })
    formData.rowVersion = updated.rowVersion
    message.success('通知设置已保存')
    dialogVisible.value = false
    emit('success', updated)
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
  formData.thresholdRecipientUserIds[threshold] = (
    formData.thresholdRecipientUserIds[threshold] || []
  ).filter((currentUserId) => normalizeUserId(currentUserId) !== normalizedUserId)
  void validateRecipients(threshold)
}

function createEmptyRecipients(): RegistrationCertificateThresholdRecipientUserIds {
  return {
    T_30: [],
    T_8: [],
    T_2: [],
    T_1: [],
    CE_T_18: [],
    CE_T_12: [],
    CE_T_3: [],
    CHANGE_CONFIRMATION: []
  }
}

function formatUserLabel(user: UserVO) {
  const identity = [user.nickname, user.username].filter(Boolean).join(' / ')
  return user.deptName ? `${identity}（${user.deptName}）` : identity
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
  return Array.from(new Set(userIds.map(normalizeUserId))).filter((userId) =>
    Number.isFinite(userId)
  )
}

const syncScheduleConfig = (config: DccRegistrationCertificateReminderConfigRespVO) => {
  formData.enabled = config.enabled
  formData.dailyRunTime = config.dailyRunTime
  formData.rowVersion = config.rowVersion
}
onMounted(() => {
  if (props.embedded)
    void open().catch((error) =>
      message.error(error instanceof Error ? error.message : '通知配置加载失败')
    )
})
defineExpose({ open, syncScheduleConfig })
</script>

<style scoped>
.settings-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}
h2 {
  margin: 0;
  font-size: 16px;
}
h3 {
  margin: 0;
  font-size: 14px;
}
p {
  margin: 6px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
small {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.rule-groups {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.rule-group {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  overflow: hidden;
}
.group-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 16px;
  background: var(--el-fill-color-light);
}
.rule-group :deep(.el-form-item) {
  margin: 0;
  padding: 14px 16px;
  border-top: 1px solid var(--el-border-color-lighter);
}
.confirmation-group {
  grid-column: 1 / -1;
}
.confirmation-group :deep(.el-form-item) {
  border-top: 0;
}
.notification-settings :deep(.el-card__footer) {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}
.notification-settings :deep(.el-alert) {
  margin-bottom: 16px;
}
@media (max-width: 900px) {
  .rule-groups {
    grid-template-columns: 1fr;
  }
}

.recipient-editor {
  display: flex;
  width: 100%;
  min-width: 0;
  min-height: 32px;
  box-sizing: border-box;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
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

.recipient-editor :deep(.recipient-picker-trigger) {
  flex: 0 0 80px;
  width: 80px;
  min-width: 80px;
}

.recipient-editor :deep(.recipient-picker-trigger .el-input__wrapper) {
  padding: 0;
  background: transparent;
  box-shadow: none;
}
</style>
