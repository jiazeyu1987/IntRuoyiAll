<template>
  <div v-if="canQuery" class="registration-config-page">
    <header class="page-heading"
      ><h1>注册证配置</h1><p>管理到期提醒、通知接收规则及注册证办理任务。</p></header
    >
    <ReminderScheduleSetting
      ref="scheduleRef"
      :can-update="canUpdate"
      @success="reminderRef?.syncScheduleConfig($event)"
    />
    <ReminderConfigDialog
      ref="reminderRef"
      embedded
      @success="scheduleRef?.syncRecipientConfig($event)"
    />
    <HandlingTaskSettings :can-update="canUpdate" />
  </div>
  <el-alert v-else title="无权查看注册证配置。" type="error" :closable="false" show-icon />
</template>
<script setup lang="ts">
import { hasExplicitConfigPermission } from '@/utils/businessConfigAccess'
import ReminderScheduleSetting from './components/ReminderScheduleSetting.vue'
import ReminderConfigDialog from './ReminderConfigDialog.vue'
import HandlingTaskSettings from './components/HandlingTaskSettings.vue'
defineOptions({ name: 'DccRegistrationCertificateConfig' })
const scheduleRef = ref<InstanceType<typeof ReminderScheduleSetting>>()
const reminderRef = ref<InstanceType<typeof ReminderConfigDialog>>()
const canQuery = computed(() =>
  hasExplicitConfigPermission('dcc:registration-certificate:config:query')
)
const canUpdate = computed(() =>
  hasExplicitConfigPermission('dcc:registration-certificate:config:update')
)
</script>
<style scoped>
.registration-config-page {
  max-width: 1440px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.page-heading {
  padding: 4px 0;
}
h1 {
  margin: 0 0 6px;
  font-size: 24px;
}
p {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 14px;
}
</style>
