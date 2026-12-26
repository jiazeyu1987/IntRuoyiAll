<template>
  <el-dialog v-model="visible" title="我的草稿" width="860px" append-to-body destroy-on-close @open="load">
    <p class="draft-note">这里只显示本人暂存、尚未提交审批的新建注册证。</p>
    <el-alert v-if="error" type="error" :title="error" :closable="false">
      <el-button link type="primary" @click="load">重新加载</el-button>
    </el-alert>
    <el-table v-else v-loading="loading" :data="items" row-key="id" max-height="53vh" empty-text="暂无草稿">
      <el-table-column label="类型及分类" width="165">
        <template #default="{ row }">
          <div>{{ [row.certificateType === 'DOMESTIC' ? '国内' : row.certificateType, row.classification].filter(Boolean).join(' · ') }}</div>
          <small v-if="row.submissionType">{{ submissionLabel(row.submissionType) }}</small>
        </template>
      </el-table-column>
      <el-table-column label="产品名称" min-width="170">
        <template #default="{ row }">
          <div v-for="name in names(row)" :key="name">{{ name }}</div>
          <span v-if="!names(row).length">未填写</span>
        </template>
      </el-table-column>
      <el-table-column label="证件 / 列名编号" min-width="140">
        <template #default="{ row }">{{ row.number || '未填写' }}</template>
      </el-table-column>
      <el-table-column label="上次暂存（北京时间）" width="182">
        <template #default="{ row }">{{ formatRegistrationCertificateDateTime(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column width="95" label="操作" fixed="right">
        <template #default="{ row }"><el-button link type="primary" @click="emit('resume', row.id)">继续编辑</el-button></template>
      </el-table-column>
    </el-table>
  </el-dialog>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { getMyUploadDrafts, type UploadDraftSummary } from '@/api/dcc/registrationCertificate'
import { submissionTypes } from '../shared/facts'
import { formatRegistrationCertificateDateTime } from '../shared/dateTimeDisplay'

const visible = defineModel<boolean>({ required: true })
const emit = defineEmits<{ resume: [id: string] }>()
const items = ref<UploadDraftSummary[]>([])
const loading = ref(false)
const error = ref('')
const names = (row: UploadDraftSummary) =>
  [...new Set([row.productNameEn?.trim(), row.productName?.trim()].filter(Boolean))]
const submissionLabel = (type: string) => submissionTypes.find(item => item.value === type)?.label ?? type

let version = 0
const load = async () => {
  const current = ++version
  items.value = []
  loading.value = true
  error.value = ''
  try {
    const data = await getMyUploadDrafts()
    if (current === version) items.value = data
  } catch (e) {
    if (current === version) error.value = e instanceof Error ? e.message : String(e)
  } finally {
    if (current === version) loading.value = false
  }
}
</script>
<style scoped>
.draft-note { margin: 0 0 12px; color: var(--el-text-color-secondary); font-size: 13px; }
small { color: var(--el-text-color-secondary); }
</style>
