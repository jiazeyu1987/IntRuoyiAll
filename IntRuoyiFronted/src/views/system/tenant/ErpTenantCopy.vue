<template>
  <Dialog v-model="visible" title="复制其他租户的 ERP 数据" width="760px"
    :close-on-click-modal="false" :close-on-press-escape="!busy" :before-close="beforeClose">
    <el-alert type="info" :closable="false" class="mb-16px">
      <template #title>复制到空租户：{{ target?.name }}</template>
      目标租户须先配置自己的 ERP 连接，地址和账套必须与来源一致。已有业务数据或同步历史时拒绝复制。
      复制物料、客户、供应商、订单、BOM、库存及领补料等已有数据，重新建立内部关联。
      不复制密码、同步进度、生产执行、审批签名和文件；生产执行状态与产品主档绑定会重置。
    </el-alert>
    <el-form label-width="100px">
      <el-form-item label="来源租户" required>
        <el-select v-model="sourceTenantId" filterable placeholder="请选择数据来源租户"
          :disabled="busy || !!result?.copied" class="!w-full" @change="result = undefined">
          <el-option v-for="tenant in sources" :key="tenant.id" :label="tenant.name" :value="tenant.id" />
        </el-select>
      </el-form-item>
    </el-form>
    <el-alert v-if="result?.copied" type="success" :closable="false" class="mb-16px"
      title="复制完成。请进入目标租户，在 ERP 配置中执行全量同步补齐，再使用增量同步。" />
    <el-alert v-else type="warning" :closable="false" class="mb-16px"
      title="复制后双方独立；历史遗漏需通过目标租户的全量同步补齐，最近 N 天同步仅覆盖所选时间范围。" />
    <template v-if="result">
      <p>{{ result.sourceTenantName }} → {{ result.targetTenantName }}，共 {{ result.total }} 条记录</p>
      <el-table :data="result.tables" max-height="360">
        <el-table-column prop="label" label="数据范围" />
        <el-table-column prop="count" :label="result.copied ? '已复制条数' : '可复制条数'" width="140" />
      </el-table>
    </template>
    <p v-if="copying" role="status">正在复制并校验关联，请保持页面打开。百万级数据可能需要数十分钟，最长等待约一小时。</p>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">{{ result?.copied ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!result?.copied" :disabled="!sourceTenantId || busy" :loading="previewing" @click="preview">
        检查并预览
      </el-button>
      <el-button v-if="result && !result.copied" type="primary" :disabled="busy" :loading="copying" @click="copy">
        确认复制
      </el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import * as TenantApi from '@/api/system/tenant'
import { executeErpTenantCopy, previewErpTenantCopy, type ErpTenantCopyResult } from '@/api/erp/tenantCopy'

const visible = ref(false)
const target = ref<{ id: number; name: string }>()
const sources = ref<{ id: number; name: string }[]>([])
const sourceTenantId = ref<number>()
const result = ref<ErpTenantCopyResult>()
const previewing = ref(false)
const copying = ref(false)
const busy = computed(() => previewing.value || copying.value)
const beforeClose = (done: () => void) => { if (!busy.value) done() }

const open = async (tenant: { id: number; name: string }) => {
  target.value = tenant
  sourceTenantId.value = undefined
  result.value = undefined
  sources.value = []
  visible.value = true
  previewing.value = true
  try {
    const tenants: { id: number; name: string }[] = await TenantApi.getTenantList()
    sources.value = tenants.filter((item) => item.id !== tenant.id)
  } finally {
    previewing.value = false
  }
}

const preview = async () => {
  if (!sourceTenantId.value || !target.value) return
  result.value = undefined
  previewing.value = true
  try {
    result.value = await previewErpTenantCopy({ sourceTenantId: sourceTenantId.value, targetTenantId: target.value.id })
  } finally {
    previewing.value = false
  }
}

const copy = async () => {
  if (!result.value || busy.value) return
  copying.value = true
  try {
    result.value = await executeErpTenantCopy({
      sourceTenantId: result.value.sourceTenantId,
      targetTenantId: result.value.targetTenantId
    })
  } finally {
    copying.value = false
  }
}

defineExpose({ open })
</script>
