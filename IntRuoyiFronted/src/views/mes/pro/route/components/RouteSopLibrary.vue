<template>
  <el-button v-if="projectId" plain type="primary" @click="open">
    <Icon icon="ep:folder-opened" class="mr-6px" />eDHR 工序 SOP
  </el-button>
  <el-button v-else link type="primary" @click="open">查看流程 SOP 历史版本</el-button>
  <el-dialog
    v-model="visible"
    title="eDHR 工序 SOP"
    width="min(1050px, 96vw)"
    append-to-body
    destroy-on-close
    @close="reset"
  >
    <el-tabs v-model="tab" @tab-change="load">
      <el-tab-pane label="当前版本" name="current">
        <template #label>
          当前版本
          <Tooltip message="仅显示当前生效的 SOP。请在工艺流程的候选版本中上传或删除。" />
        </template>
      </el-tab-pane>
      <el-tab-pane label="历史版本" name="history">
        <template #label>
          历史版本
          <Tooltip message="按已发布的工艺版本查看 SOP，包括当前版本已删除的 SOP。" />
        </template>
      </el-tab-pane>
    </el-tabs>
    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error">
      <el-button link type="primary" @click="load">重试</el-button>
    </el-alert>
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      max-height="55vh"
      stripe
      :empty-text="
        loading
          ? '正在读取…'
          : tab === 'history'
            ? '暂无历史 SOP'
            : '当前版本未绑定 SOP，可切换至历史版本查看'
      "
    >
      <el-table-column label="工艺流程" prop="routeName" min-width="170" show-overflow-tooltip />
      <el-table-column label="工艺版本" prop="versionNo" width="105" />
      <el-table-column label="工序" min-width="155" show-overflow-tooltip>
        <template #default="{ row }">{{ row.sort }} · {{ row.processName }}</template>
      </el-table-column>
      <el-table-column label="文件名称" prop="fileName" min-width="210" show-overflow-tooltip />
      <el-table-column label="操作" fixed="right" :width="canDownload ? 126 : 80">
        <template #default="{ row }">
          <el-button link type="primary" @click="viewer?.open(row.fileName, fileParams(row), true)"
            >查看</el-button
          >
          <el-button v-if="canDownload" link type="primary" @click="download(row)">下载</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>
  <RouteSopPreviewDialog ref="viewer" />
</template>

<script setup lang="ts">
import { Tooltip } from '@/components/Tooltip'
import request from '@/config/axios'
import { checkPermi } from '@/utils/permission'
import { authContextRevision } from '@/utils/auth'
import { toChineseErrorMessage } from '@/utils/errorMessage'
import RouteSopPreviewDialog from './RouteSopPreviewDialog.vue'

type Id = number | string
type Row = {
  versionId: Id
  versionNo: string
  routeProcessId: Id
  routeName: string
  processName: string
  sort: number
  fileName: string
}
const props = defineProps<{ projectId?: Id; routeId?: Id }>()
const scope = () => ({ projectId: props.projectId, routeId: props.routeId })
const fileParams = (row: Row) => ({
  ...scope(),
  versionId: row.versionId,
  nodeId: row.routeProcessId
})
const canDownload = computed(
  () =>
    !props.projectId ||
    checkPermi(['dcc:controlled-file:edit', 'dcc:controlled-file:download-read-only'])
)
const viewer = ref<InstanceType<typeof RouteSopPreviewDialog>>()
const visible = ref(false)
const tab = ref('current')
const loading = ref(false)
const error = ref('')
const rows = shallowRef<Row[]>([])
const message = useMessage()
const url = '/mes/pro/route-process-flow/sop-library'
let sequence = 0
const reset = () => {
  sequence++
  visible.value = false
  viewer.value?.closePreview()
  rows.value = []
}
watch([authContextRevision, () => props.projectId, () => props.routeId], reset)
onBeforeUnmount(reset)
const load = async () => {
  const id = ++sequence
  rows.value = []
  loading.value = true
  error.value = ''
  try {
    const result = await request.get<Row[]>({
      url,
      params: { ...scope(), history: tab.value === 'history' }
    })
    if (!Array.isArray(result)) throw new Error('工序 SOP 目录返回数据格式错误')
    if (id === sequence) rows.value = result
  } catch (e) {
    if (id === sequence)
      error.value = toChineseErrorMessage(e instanceof Error ? e.message : '读取 SOP 失败')
  } finally {
    if (id === sequence) loading.value = false
  }
}
const open = async () => {
  visible.value = true
  tab.value = props.projectId ? 'current' : 'history'
  await load()
}
const download = async (row: Row) => {
  if (!canDownload.value) return
  const id = sequence
  try {
    const blob = await request.download<Blob>({
      url: url + '/content',
      params: { ...fileParams(row), download: true }
    })
    if (id !== sequence) return
    const anchor = document.createElement('a')
    anchor.download = row.fileName
    anchor.href = URL.createObjectURL(blob)
    anchor.click()
    setTimeout(() => URL.revokeObjectURL(anchor.href), 60000)
  } catch (e) {
    if (id === sequence)
      message.error(toChineseErrorMessage(e instanceof Error ? e.message : '下载 SOP 失败'))
  }
}
</script>
