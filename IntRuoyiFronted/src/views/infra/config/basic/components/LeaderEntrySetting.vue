<template>
  <el-card class="leader-entry-setting" shadow="never">
    <template #header>工作台身份验证</template>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div v-loading="loading">
      <template v-if="draft">
        <div class="setting-row">
          <span>生产班长进入时验证电子签名</span>
          <el-switch
            v-model="draft.productionRequired"
            aria-label="生产班长进入时验证电子签名"
            :disabled="!canUpdate || saving"
          />
        </div>
        <div class="setting-row">
          <span>包装组长进入时验证电子签名</span>
          <el-switch
            v-model="draft.packagingRequired"
            aria-label="包装组长进入时验证电子签名"
            :disabled="!canUpdate || saving"
          />
        </div>
      </template>
      <p>仅对当前租户生效，保存后下次进入工作台时生效。开启后每次进入都需验证本人电子签名；关闭后，有访问权限的用户可直接进入。报工复核、修改和放行等业务签名要求不变。</p>
      <el-button type="primary" :loading="saving" :disabled="!canSave" @click="save">保存</el-button>
      <el-button :disabled="saving || loading" @click="load">刷新</el-button>
    </div>
  </el-card>
</template>
<script setup lang="ts">
import {
  getLeaderEntrySetting,
  updateLeaderEntrySetting,
  type LeaderEntrySetting
} from '@/api/mes/pro/processpool/teamLeader'
import { authContextRevision } from '@/utils/auth'
import { toChineseErrorMessage } from '@/utils/errorMessage'

const props = defineProps<{ canUpdate: boolean }>()
const message = useMessage()
const draft = ref<LeaderEntrySetting>()
const saved = ref<LeaderEntrySetting>()
const active = ref(true)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
let generation = 0
const canSave = computed(() =>
  props.canUpdate && !saving.value && !!draft.value && !!saved.value &&
  (draft.value.productionRequired !== saved.value.productionRequired ||
    draft.value.packagingRequired !== saved.value.packagingRequired)
)

const load = async () => {
  const current = ++generation
  draft.value = saved.value = undefined
  error.value = ''
  saving.value = false
  if (!active.value) return
  loading.value = true
  try {
    const result = await getLeaderEntrySetting()
    if (current !== generation) return
    if (typeof result?.productionRequired !== 'boolean' || typeof result.packagingRequired !== 'boolean') {
      throw new Error('工作台身份验证配置无效。')
    }
    saved.value = result
    draft.value = { ...result }
  } catch (failure) {
    if (current === generation) {
      error.value = toChineseErrorMessage(failure instanceof Error ? failure.message : String(failure))
    }
  } finally {
    if (current === generation) loading.value = false
  }
}

const save = async () => {
  if (!canSave.value || !draft.value) return
  const current = generation
  const changes = { ...draft.value }
  saving.value = true
  error.value = ''
  try {
    const success = await updateLeaderEntrySetting(changes)
    if (current !== generation) return
    if (success !== true) throw new Error('工作台身份验证配置保存失败，请刷新核对。')
    saved.value = changes
    message.success('工作台身份验证配置已保存')
  } catch (failure) {
    if (current === generation) {
      error.value = toChineseErrorMessage(failure instanceof Error ? failure.message : String(failure))
    }
  } finally {
    if (current === generation) saving.value = false
  }
}

watch([active, authContextRevision], load, { immediate: true, flush: 'sync' })
onActivated(() => { active.value = true })
onDeactivated(() => { active.value = false })
onBeforeUnmount(() => { generation++ })
</script>
<style scoped>
.leader-entry-setting { margin-top: 16px; }
.setting-row {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 8px;
}
p { color: var(--el-text-color-secondary); line-height: 1.6; }
</style>
