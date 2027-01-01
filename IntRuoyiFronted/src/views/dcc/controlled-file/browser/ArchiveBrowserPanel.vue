<template>
  <div class="archive-layout">
    <aside>
      <h4>作废文件夹</h4>
      <div v-if="canDelete || canMove" class="archive-actions">
        <el-button v-if="canDelete" @click="dialog?.open('CREATE', selected)">新增文件夹</el-button>
        <el-button v-if="canDelete" :disabled="!selected" @click="dialog?.open('RENAME', selected)">编辑文件夹</el-button>
        <el-button v-if="canMove" :disabled="!selected" @click="dialog?.open('MOVE', selected)">移动文件夹</el-button>
        <el-button v-if="canDelete" :disabled="!selected" @click="dialog?.open('DELETE', selected)">删除文件夹</el-button>
      </div>
      <el-tree
        :data="tree"
        node-key="id"
        :current-node-key="selected || '0'"
        :props="{ label: 'name' }"
        highlight-current
        default-expand-all
        @node-click="selectFolder"
      />
      <LibraryFolderDialog ref="dialog" @saved="refresh" />
    </aside>
    <section class="archive-files">
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-form class="archive-search" @submit.prevent="search">
        <el-form-item label="项目">
          <el-select v-model="projectId" filterable clearable placeholder="搜索原项目">
            <el-option
              v-for="project in projects"
              :key="project.id"
              :value="project.id"
              :label="project.projectName + ' / ' + project.projectCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="名称或编号">
          <el-input v-model="keyword" clearable placeholder="输入文件名称或编号" />
        </el-form-item>
        <el-button type="primary" native-type="submit">检索</el-button>
        <el-button v-if="canMove" type="primary" :disabled="loading || !checked.length"
          @click="openMove">批量移动{{ checked.length ? '（' + checked.length + '）' : '' }}</el-button>
      </el-form>
      <QmsFileMoveDialog v-if="canMove" ref="fileMove" :source="moveSource" @saved="refresh" />
      <div class="archive-table">
        <el-table ref="table" v-loading="loading" :data="rows" row-key="id" height="100%" scrollbar-always-on
          @selection-change="changeSelection">
          <el-table-column v-if="canMove" type="selection" width="46" :selectable="selectable" />
          <el-table-column label="文件" min-width="232">
            <template #default="{ row }">
              <div class="single-line" :title="row.fileName">{{ row.fileName }}</div>
              <div class="single-line secondary" :title="row.fileNumber">{{ row.fileNumber }}</div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="92">
            <template #default="{ row }">
              <el-tag type="danger" size="small">{{ row.status === 'ACTIVE' ? '归档中' : '已作废' }}</el-tag>
              <div class="secondary">{{ archiveMethod(row) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="版本" width="116">
            <template #default="{ row }">
              <div class="single-line" :title="row.versionNo">{{ row.versionNo }}</div>
              <el-button v-if="row.supersededByFileId" link type="primary" @click="openReplacement(row.supersededByFileId)">
                查看替换版本
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="文件位置" min-width="200">
            <template #default="{ row }">
              <div class="single-line" :title="[row.location, row.directoryPath].filter(Boolean).join('\n')">{{ row.location }}</div>
              <div v-if="row.projectName && row.location !== row.projectName" class="single-line secondary" :title="row.projectName">
                原项目：{{ row.projectName }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="作废时间 / 原因" min-width="185">
            <template #default="{ row }">
              <div>{{ formatDateTimeValue(row.obsoletedTime, '未记录') }}</div>
              <div v-if="row.obsoleteReason" class="single-line secondary" :title="row.obsoleteReason">
                {{ row.obsoleteReason }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="操作" fixed="right" :width="canDelete ? 212 : 164">
            <template #default="{ row }">
              <el-button link type="primary" @click="preview = row">浏览</el-button>
              <el-button link type="primary" @click="download(row.id)">下载盖章副本</el-button>
              <el-button v-if="canDelete" link type="danger" :disabled="loading" @click="removeFile(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <el-pagination
        :current-page="page"
        :page-size="20"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </section>
    <el-dialog
      :model-value="!!preview"
      title="作废文件浏览"
      width="min(1120px, 94vw)"
      top="4vh"
      append-to-body
      destroy-on-close
      @close="preview = undefined"
    >
      <template #header>
        <div v-if="preview" class="archive-heading">
          <el-tag type="danger">{{ preview.status === 'ACTIVE' ? '目录迁入' : '已作废' }}</el-tag>
          <strong class="single-line" :title="preview.fileName">{{ preview.fileName }}</strong>
          <span>{{ preview.fileNumber }} · {{ preview.versionNo }}</span>
        </div>
      </template>
      <ProtectedPdfViewer
        v-if="preview"
        :key="preview.id"
        :controlled-file-id="preview.id"
        title="作废文件浏览"
        class="archive-preview"
        hide-reading-details
      />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox, type ElTable } from 'element-plus'
import request from '@/config/axios'
import {
  type ControlledFileVO,
  deleteControlledFileFromBrowser,
  downloadControlledFileVariantWithName
} from '@/api/dcc/controlledFile/workflow'
import { useMessage } from '@/hooks/web/useMessage'
import { useUserStore } from '@/store/modules/user'
import { downloadByData } from '@/utils/filt'
import { formatDateTimeValue } from '@/utils/formatTime'
import ProtectedPdfViewer from '../view/index.vue'
import { buildControlledFileTraceabilityPath } from '../view/presentation'
import QmsFileMoveDialog from './QmsFileMoveDialog.vue'
import LibraryFolderDialog, { type FolderNode } from './LibraryFolderDialog.vue'

type TreeNode = { id: string; name: string; children: TreeNode[] }
type Project = { id: string; projectName: string; projectCode: string }
type ArchiveRow = ControlledFileVO & { location: string }
const dialog = ref<InstanceType<typeof LibraryFolderDialog>>()
const table = ref<InstanceType<typeof ElTable>>()
const selected = ref<string>()
const tree = ref<TreeNode[]>([])
const folders = new Map<string, FolderNode>()
const page = ref(1)
const total = ref(0)
const rows = ref<ArchiveRow[]>([])
const loading = ref(false)
const error = ref('')
const preview = ref<ArchiveRow>()
const user = useUserStore()
const message = useMessage()
const canDelete = computed(() =>
  user.getRoles.some((role: string) => ['super_admin', 'tenant_admin', 'doc_control'].includes(role))
)
const canMove = ref(false)
const fileMove = ref<InstanceType<typeof QmsFileMoveDialog>>()
const checked = ref<ArchiveRow[]>([])
const moveSource = computed(() => String(checked.value[0]?.projectFolderId ?? '0'))
const selectable = (row: ArchiveRow) => row.status === 'ACTIVE' && row.projectFolderId != null
  && (!checked.value.length || String(row.projectFolderId) === moveSource.value)
const changeSelection = (items: ArchiveRow[]) => { checked.value = items }
const openMove = async () => {
  if (checked.value.some(row => !selectable(row))) return message.warning('请选择同一目录下的生效文件')
  await fileMove.value?.open(checked.value.map(row => ({
    controlledFileId: String(row.id), fileNumber: row.fileNumber, fileName: row.fileName, versionNo: row.versionNo
  })))
}
const keyword = ref('')
const projectId = ref<string>()
const projects = ref<Project[]>([])
const router = useRouter()
const route = useRoute()

const archiveMethod = (row: ControlledFileVO) =>
  row.status === 'SUPERSEDED' || row.supersededByFileId
    ? '升版替换'
    : row.status === 'OBSOLETE' ? '正式作废' : '目录迁入'

const locationOf = (file: ControlledFileVO) => {
  let folder = folders.get(String(file.projectFolderId))
  if (!folder) return file.projectFolderName || file.directoryPath || '未记录'
  const parts: string[] = []
  const seen = new Set<string>()
  const scope = folder.scope
  while (folder) {
    if (seen.has(folder.id) || folder.scope !== scope) throw new Error('文件夹层级异常，请刷新')
    seen.add(folder.id)
    parts.unshift(folder.name)
    if (folder.parentId === '0') break
    folder = folders.get(folder.parentId)
    if (!folder) throw new Error('文件夹上级目录缺失')
  }
  if (scope === 'ARCHIVE') parts.unshift('作废文件夹')
  return parts.join(' / ')
}

const selectFolder = (node: TreeNode) => {
  selected.value = node.id === '0' ? undefined : node.id
  return search()
}
onMounted(async () => {
  canMove.value = (await request.get<string[]>({ url: '/dcc/project-codes/library/move-scopes' })).includes('ARCHIVE')
})
const refresh = async () => {
  const nodes = await request.get<FolderNode[]>({ url: '/dcc/project-codes/library/tree' })
  folders.clear()
  const root: TreeNode = { id: '0', name: '作废文件夹（全部）', children: [] }
  const byId = new Map<string, TreeNode>([['0', root]])
  for (const node of nodes) {
    const id = String(node.id)
    folders.set(id, { ...node, id, parentId: String(node.parentId) })
    if (node.scope === 'ARCHIVE') byId.set(id, { id, name: node.name, children: [] })
  }
  for (const node of folders.values()) {
    if (node.scope !== 'ARCHIVE') continue
    const parent = byId.get(node.parentId)
    if (!parent) throw new Error('作废文件夹上级目录缺失')
    parent.children.push(byId.get(node.id)!)
  }
  tree.value = [root]
  if (!byId.has(selected.value || '0')) selected.value = undefined
  projects.value = await request.get<Project[]>({ url: '/dcc/controlled-files/archive-projects' })
  await search()
}

let requestId = 0
const load = async (pageNo: number) => {
  const current = ++requestId
  loading.value = true
  error.value = ''
  checked.value = []
  rows.value = []
  page.value = pageNo
  try {
    const result = await request.get<{ list: ControlledFileVO[]; total: number }>({
      url: '/dcc/controlled-files/archive-page',
      params: {
        pageNo,
        pageSize: 20,
        projectFolderId: selected.value,
        keyword: keyword.value.trim() || undefined,
        dccProjectCodeId: projectId.value || undefined
      }
    })
    if (current !== requestId) return
    rows.value = result.list.map(file => ({ ...file, location: locationOf(file) }))
    total.value = result.total
    table.value?.setScrollTop(0)
  } catch (e) {
    if (current === requestId) error.value = e instanceof Error ? e.message : String(e)
  } finally {
    if (current === requestId) loading.value = false
  }
}
const search = () => load(1)
const removeFile = async (row: ArchiveRow) => {
  if (!canDelete.value) return
  try {
    await message.delConfirm('删除后，该文件的所有版本会从所有文件夹中移除，历史审批和签名记录会保留。')
    await deleteControlledFileFromBrowser(row.id)
    message.success('删除成功')
    await load(rows.value.length === 1 && page.value > 1 ? page.value - 1 : page.value)
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') throw e
  }
}
const openReplacement = (id: number | string) =>
  router.push(buildControlledFileTraceabilityPath(id, 'browser', route.fullPath, 'trace'))
const download = async (id: number | string) => {
  try {
    await ElMessageBox.confirm('下载后的副本为非受控文件，是否继续？', '下载确认')
    const result = await downloadControlledFileVariantWithName(id, 'archive')
    downloadByData(result.blob, result.fileName, result.blob.type || 'application/octet-stream')
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') throw e
  }
}
onMounted(refresh)
</script>

<style scoped>
.archive-layout {
  display: grid;
  height: calc(100dvh - var(--top-tool-height) - var(--tags-view-height) - 85px);
  grid-template-columns: minmax(260px, 18%) minmax(0, 1fr);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  background: var(--el-bg-color);
}
aside, .archive-files {
  display: flex;
  min-width: 0;
  min-height: 0;
  padding: 14px;
  flex-direction: column;
  gap: 12px;
}
aside { overflow: auto; border-right: 1px solid var(--el-border-color-light); }
aside h4 { margin: 0; font-size: 16px; }
aside :deep(.el-tree-node__content) { height: 34px; border-radius: 4px; }
.archive-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; }
.archive-actions .el-button { margin: 0; padding-inline: 6px; }
.archive-search { display: flex; flex-wrap: wrap; gap: 10px 16px; }
.archive-search .el-form-item { margin: 0; flex: 1; min-width: 175px; max-width: 250px; }
.archive-search .el-form-item:nth-child(2) { flex: 1.3; min-width: 230px; max-width: 320px; }
.archive-table { min-height: 0; flex: 1; }
.archive-table :deep(th.el-table__cell) { background: var(--el-fill-color-light); }
.archive-table :deep(.el-scrollbar__bar.is-horizontal) { height: 9px; background: var(--el-fill-color-light); }
.archive-table :deep(.el-table__body-wrapper .el-scrollbar__view) { padding-bottom: 12px; }
.archive-files .el-pagination { flex: none; overflow-x: auto; }
.single-line { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.secondary { color: var(--el-text-color-secondary); font-size: 13px; line-height: 20px; }
.archive-heading { display: flex; align-items: center; gap: 12px; padding-right: 24px; overflow-wrap: anywhere; }
.archive-heading strong { font-size: 17px; }
.archive-preview :deep(.protected-viewer-frame) { max-height: calc(90dvh - 220px); }

@media (max-width: 900px) {
  .archive-layout { grid-template-columns: 1fr; grid-template-rows: minmax(0, 26%) minmax(0, 1fr); }
  aside { border-right: 0; border-bottom: 1px solid var(--el-border-color-light); }
  .archive-actions { grid-template-columns: repeat(4, minmax(100px, 1fr)); }
}
</style>
