<template>
  <div class="edhr-files">
    <div class="edhr-toolbar">
      <span>{{ projectName }} / eDHR 文件{{ sop ? ' / SOP' : '' }}</span>
      <el-input v-model="keyword" clearable placeholder="文件名称或工序" />
      <el-radio-group v-model="history" @change="load">
        <el-radio-button :value="false">当前版本</el-radio-button>
        <el-radio-button :value="true">历史版本</el-radio-button>
      </el-radio-group>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>
    <el-alert v-if="error" type="error" :title="error" :closable="false" />
    <el-table v-else v-loading="loading" :data="filtered" empty-text="暂无文件" height="100%">
      <el-table-column
        v-if="sop"
        label="工序"
        prop="processName"
        min-width="155"
        show-overflow-tooltip
      />
      <el-table-column v-else label="类型" width="130">
        <template #default="{ row }">{{
          row.kind === 'record' ? '生产记录表' : '检验规程'
        }}</template>
      </el-table-column>
      <el-table-column label="文件名称" prop="name" min-width="200" show-overflow-tooltip />
      <el-table-column label="业务版本" prop="versionNo" min-width="105" />
      <el-table-column label="操作" fixed="right" width="130">
        <template #default="{ row }">
          <el-button link type="primary" @click="viewer?.open(row.name, params(row), true)"
            >预览</el-button
          >
          <el-button v-if="canDownload" link type="primary" @click="download(row)">下载</el-button>
        </template>
      </el-table-column>
    </el-table>
    <RouteSopPreviewDialog ref="viewer" />
  </div>
</template>
<script setup lang="ts">
import request from '@/config/axios'
import { checkPermi } from '@/utils/permission'
import { authContextRevision } from '@/utils/auth'
import RouteSopPreviewDialog from '@/views/mes/pro/route/components/RouteSopPreviewDialog.vue'
import { saveVersionFile, type VersionFile } from '@/api/mes/versionFile'

type Row = {
  versionId: string | number
  versionNo: string
  name: string
  kind?: 'record' | 'inspection'
  processName?: string
  routeProcessId?: string | number
  file?: VersionFile
}
const props = defineProps<{ projectId: string; projectName: string; sop: boolean }>()
const viewer = ref<InstanceType<typeof RouteSopPreviewDialog>>()
const history = ref(false)
const loading = ref(false)
const keyword = ref('')
const error = ref('')
const rows = shallowRef<Row[]>([])
const filtered = computed(() =>
  rows.value.filter((row) =>
    [row.name, row.processName].some((value) =>
      value?.toLowerCase().includes(keyword.value.trim().toLowerCase())
    )
  )
)
const canDownload = computed(() =>
  checkPermi(['dcc:controlled-file:edit', 'dcc:controlled-file:download-read-only'])
)
const base = props.sop ? '/mes/pro/route-process-flow/sop-library' : '/mes/version-file'
const params = (row: Row) => ({
  projectId: props.projectId,
  versionId: row.versionId,
  ...(props.sop ? { nodeId: row.routeProcessId } : { kind: row.kind, fileId: row.file?.fileId })
})
let sequence = 0
function reset() {
  sequence++
  rows.value = []
  viewer.value?.closePreview()
}
async function load() {
  reset()
  const current = sequence
  loading.value = true
  error.value = ''
  try {
    const data = await request.get<(Row & { fileName?: string })[]>({
      url: props.sop ? base : base + '/list',
      params: { projectId: props.projectId, history: history.value }
    })
    if (current !== sequence) return
    rows.value = data.map((row) => {
      const name = props.sop ? row.fileName : row.file?.name
      if (!name || !row.versionId || !row.versionNo) throw new Error('文件版本信息不完整')
      return { ...row, name }
    })
  } catch (cause) {
    if (current === sequence)
      error.value = cause instanceof Error ? cause.message : '读取项目文件失败'
  } finally {
    if (current === sequence) loading.value = false
  }
}
async function download(row: Row) {
  const current = sequence
  const blob = await request.download<Blob>({
    url: base + '/content',
    params: { ...params(row), download: true }
  })
  if (current !== sequence) return
  saveVersionFile(blob, row.name)
}
onMounted(load)
watch(authContextRevision, reset)
onBeforeUnmount(reset)
</script>
<style scoped>
.edhr-files {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 320px;
  gap: 14px;
}
.edhr-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.edhr-toolbar > span {
  margin-right: auto;
  overflow-wrap: anywhere;
}
.edhr-toolbar .el-input {
  width: 200px;
}
</style>
