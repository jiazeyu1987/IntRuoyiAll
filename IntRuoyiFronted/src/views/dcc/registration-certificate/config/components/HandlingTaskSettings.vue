<template>
  <el-card shadow="never" class="handling-settings">
    <template #header
      ><div class="handling-header"
        ><h2>注册证办理负责人及期限</h2
        ><span :class="configured ? 'configured' : 'unconfigured'">{{
          loaded ? (configured ? '已配置' : '尚未配置') : '未加载'
        }}</span></div
      ></template
    >
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-16px" />
    <el-form
      v-if="loaded"
      v-loading="loading"
      label-position="top"
      :disabled="!canUpdate || loading || saving || !loaded"
      class="handling-form"
    >
      <el-form-item label="注册证负责人" required>
        <el-select
          v-model="form.responsibleUserId"
          remote
          filterable
          :remote-method="search"
          :loading="searching"
          placeholder="输入姓名查询"
        >
          <el-option
            v-for="user in candidates"
            :key="user.id"
            :value="user.id"
            :label="user.name"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="项目上传期限（天）" required
        ><el-input-number
          v-model="form.projectUploadDays"
          :min="1"
          :max="3650"
          :precision="0"
          :step-strictly="true"
          placeholder="请输入天数"
      /></el-form-item>
      <el-form-item label="失效换证期限（天）" required
        ><el-input-number
          v-model="form.renewalDays"
          :min="1"
          :max="3650"
          :precision="0"
          :step-strictly="true"
          placeholder="请输入天数"
      /></el-form-item>
    </el-form>
    <details
      ><summary>查看任务生成及办理权限说明</summary
      ><p
        >新项目创建后向负责人发送注册证上传任务；目标市场为“不适用”的项目不生成上传任务，也不要求此配置。证件失效后仍发送换证任务。负责人可在任务消息中授权他人办理。请先给负责人分配上传及延续上传权限，可办理当前租户所有公司的资料。</p
      ></details
    >
    <template #footer
      ><div class="handling-footer">
        <span :class="configured ? 'configured' : 'unconfigured'">{{
          configured
            ? '办理配置已完整填写'
            : '新建项目（目标市场非“不适用”）或失效换证任务须先明确负责人和期限。'
        }}</span>
        <el-button
          v-if="canUpdate"
          type="primary"
          :loading="saving"
          :disabled="loading || !loaded"
          @click="save"
          >保存办理配置</el-button
        >
      </div></template
    >
  </el-card>
</template>
<script setup lang="ts">
import {
  getHandlingConfig,
  saveHandlingConfig,
  getHandlingCandidates
} from '@/api/dcc/registrationCertificate/handlingTasks'
const props = defineProps<{ canUpdate: boolean }>()
const loading = ref(false)
const saving = ref(false)
const searching = ref(false)
const loaded = ref(false)
const configured = ref(false)
const error = ref('')
const form = reactive<{
  responsibleUserId?: string
  projectUploadDays?: number
  renewalDays?: number
}>({})
const candidates = ref<Array<{ id: string; name: string }>>([])
const message = useMessage()
let searchVersion = 0
const search = async (keyword: string) => {
  const version = ++searchVersion
  searching.value = true
  error.value = ''
  try {
    const users = await getHandlingCandidates(keyword)
    if (version === searchVersion) candidates.value = users
  } catch (e) {
    if (version === searchVersion) error.value = e instanceof Error ? e.message : String(e)
  } finally {
    if (version === searchVersion) searching.value = false
  }
}
const load = async () => {
  loading.value = true
  error.value = ''
  try {
    const value = await getHandlingConfig()
    if (value) {
      Object.assign(form, value)
      candidates.value = [{ id: value.responsibleUserId, name: value.responsibleName }]
    }
    configured.value = !!value
    loaded.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}
const save = async () => {
  if (!props.canUpdate || !loaded.value || loading.value || saving.value) return
  error.value = ''
  if (
    !form.responsibleUserId ||
    ![form.projectUploadDays, form.renewalDays].every(
      (days) => Number.isInteger(days) && days! >= 1 && days! <= 3650
    )
  ) {
    error.value = '请选择注册证负责人，两个办理期限均须为 1～3650 的整数'
    return
  }
  saving.value = true
  try {
    const value = await saveHandlingConfig({
      responsibleUserId: form.responsibleUserId,
      projectUploadDays: form.projectUploadDays!,
      renewalDays: form.renewalDays!
    })
    Object.assign(form, value)
    configured.value = true
    message.success('办理配置已保存')
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>
<style scoped>
.handling-header,
.handling-footer {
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
.handling-form {
  display: grid;
  grid-template-columns: 1.4fr 1fr 1fr;
  gap: 20px;
}
.handling-form :deep(.el-input-number) {
  width: 100%;
}
.configured {
  color: var(--el-color-primary);
  font-size: 13px;
}
.unconfigured {
  color: var(--el-color-warning-dark-2);
  font-size: 13px;
}
details {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
summary {
  cursor: pointer;
}
p {
  line-height: 1.7;
}
@media (max-width: 900px) {
  .handling-form {
    grid-template-columns: 1fr;
    gap: 0;
  }
}
</style>
