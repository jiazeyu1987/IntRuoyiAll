<template>
  <div class="erp-configuration-screen">
    <el-alert
      v-if="!canConfigure"
      title="当前未开启测试模式或缺少ERP同步配置权限。"
      type="error"
      :closable="false"
    />
    <template v-else>
      <el-tabs v-model="section" class="erp-list-tabs">
        <el-tab-pane label="同步配置" name="settings" />
        <el-tab-pane label="运行记录与对账" name="runtime" />
      </el-tabs>
      <TableAutoSyncSetting v-show="section === 'settings'" class="erp-configuration-content" />
      <SyncRuntime v-if="section === 'runtime'" class="erp-configuration-content" />
    </template>
  </div>
</template>
<script setup lang="ts">
import '@/views/erp/components/viewport-list.css'
import TableAutoSyncSetting from './config/components/TableAutoSyncSetting.vue'
import SyncRuntime from './SyncRuntime.vue'
import { hasErpConfigCapability } from '@/utils/businessConfigAccess'
import { useTestMode } from '@/store/modules/testMode'

defineOptions({ name: 'ErpKingdeeSync' })
const testMode = useTestMode()
const section = ref<'settings' | 'runtime'>('settings')
const canConfigure = computed(
  () => testMode.value && hasErpConfigCapability(['erp:kingdee-sync:query'])
)
</script>
