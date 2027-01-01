<template>
  <div class="config-migration-links">
    <el-button v-if="canErp" @click="configRouter.push({ name: 'ErpTableAutoSyncConfig' })"
      >数据连接 · 自动更新配置</el-button
    >
    <el-button v-if="canDcc" @click="configRouter.push({ name: 'DccRegistrationCertificateConfig' })"
      >DCC · 注册证配置</el-button
    >
    <el-button v-if="canInfra" @click="configRouter.push({ name: 'InfraBasicConfig' })"
      >基础设施 · 基础配置</el-button
    >
  </div>
  <el-alert
    v-if="!canErp && !canDcc && !canInfra"
    title="当前账号没有业务配置查看权限。"
    type="warning"
    :closable="false"
  />
</template>
<script setup lang="ts">
const configRouter = useRouter()
import { useTestMode } from '@/store/modules/testMode'
import {
  hasExplicitConfigPermission,
  hasInfraConfigPermission,
  hasErpConfigCapability
} from '@/utils/businessConfigAccess'
const testMode = useTestMode()
const canErp = computed(() => testMode.value && hasErpConfigCapability(['erp:kingdee-sync:query']))
const canDcc = computed(() =>
  testMode.value && hasExplicitConfigPermission('dcc:registration-certificate:config:query')
)
const canInfra = computed(() => hasInfraConfigPermission('infra:config:query'))
</script>
<style scoped>
.config-migration-links {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin: 16px 0;
}
.config-migration-links :deep(.el-button) {
  margin-left: 0;
}
</style>
