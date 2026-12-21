<template>
  <section class="preferences" v-loading="busy">
    <el-alert v-if="!preferencesReady" title="操作偏好未加载，请刷新页面重试。" type="error" :closable="false" />
    <div class="preference-row">
      <div>
        <strong>自动记住操作习惯</strong>
        <p>按账号和租户同步到其他电脑。关闭后暂停读取和保存，保留已有偏好。</p>
      </div>
      <el-switch :model-value="preferencesEnabled" :disabled="!preferencesReady || busy"
        aria-label="自动记住操作习惯" @change="changeEnabled" />
    </div>
    <div v-for="(label, group) in preferenceGroups" :key="group" class="preference-row">
      {{ label }}
      <el-button link type="primary" :disabled="!preferencesReady || busy" @click="reset(group)">重置</el-button>
    </div>
    <p>重新打开页面后生效。重置不改变订单、检验结果、签名和审批记录，也不清除设备配置或表格列设置。</p>
    <el-button plain type="danger" :disabled="!preferencesReady || busy" @click="reset('all')">重置全部操作偏好</el-button>
  </section>
</template>
<script setup lang="ts">
import { preferenceGroups, preferencesEnabled, preferencesReady, resetPreferences, setPreferencesEnabled } from '@/hooks/web/useOperationPreferences'
import { ElMessage, ElMessageBox } from 'element-plus'
const busy = ref(false)
async function changeEnabled(value: string | number | boolean) {
  busy.value = true
  try { await setPreferencesEnabled(value === true) } finally { busy.value = false }
}
async function reset(group: keyof typeof preferenceGroups | 'all') {
  const name = group === 'all' ? '全部' : preferenceGroups[group]
  const accepted = await ElMessageBox.confirm(`确认清除${name}操作偏好？`, '重置操作偏好', { type: 'warning' })
    .then(() => true, error => {
      if (error === 'cancel' || error === 'close') return false
      throw error
    })
  if (!accepted) return
  busy.value = true
  try {
    await resetPreferences(group)
    ElMessage.success('已重置，请重新打开相关页面')
  } finally { busy.value = false }
}
</script>
<style scoped>
.preferences { max-width: 680px; padding: 8px 16px 24px; }
.preference-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 14px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
p { color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.6; }
</style>
