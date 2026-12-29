<template>
  <div class="archive-layout">
    <ContentWrap>
      <h4>作废文件夹</h4>
      <div class="archive-actions">
        <el-button @click="dialog?.open('CREATE', selected)">新增文件夹</el-button>
        <el-button :disabled="!selected" @click="dialog?.open('RENAME', selected)">编辑文件夹</el-button>
        <el-button :disabled="!selected" @click="dialog?.open('MOVE', selected)">移动文件夹</el-button>
        <el-button :disabled="!selected" @click="dialog?.open('DELETE', selected)">删除文件夹</el-button>
      </div>
      <el-tree :data="tree" node-key="id" :current-node-key="selected || '0'" highlight-current default-expand-all
        :props="{ label: 'name' }" @node-click="selectFolder" />
      <LibraryFolderDialog ref="dialog" @saved="refresh" />
    </ContentWrap>
  <ContentWrap>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-form inline @submit.prevent="search">
        <el-form-item label="项目"><el-select v-model="projectId" filterable remote clearable :remote-method="loadProjects" placeholder="搜索原项目"><el-option v-for="project in projects" :key="project.id" :value="project.id" :label="`${project.projectName} / ${project.projectCode}`" /></el-select></el-form-item>
        <el-form-item label="名称或编号"><el-input v-model="keyword" clearable @keyup.enter="search" /></el-form-item>
        <el-button @click="search">检索</el-button>
      </el-form>
      <el-table :data="rows" v-loading="loading">
        <el-table-column prop="fileName" label="名称" min-width="180" /><el-table-column prop="fileNumber" label="编号" />
        <el-table-column prop="projectName" label="原项目" /><el-table-column prop="directoryPath" label="原目录" />
        <el-table-column prop="projectFolderName" label="文件夹" /><el-table-column prop="versionNo" label="版本" />
        <el-table-column label="归档方式" width="110"><template #default="{ row }">{{ row.status === 'SUPERSEDED' ? '升版' : row.status === 'OBSOLETE' ? '作废' : '目录迁入' }}</template></el-table-column>
        <el-table-column label="作废时间" min-width="170"><template #default="{ row }">{{ formatDateTimeValue(row.obsoletedTime, '未记录') }}</template></el-table-column><el-table-column prop="obsoleteReason" label="原因" min-width="180" />
        <el-table-column label="替换版本"><template #default="{ row }"><el-button v-if="row.supersededByFileId" link @click="detail({ ...row, id: row.supersededByFileId })">查看替换版本</el-button><span v-else>未关联替换版本</span></template></el-table-column>
        <el-table-column label="操作" width="260"><template #default="{ row }">
          <el-button link @click="detail(row)">只读详情</el-button><el-button link @click="download(row.id)">下载盖章副本</el-button>
          <el-button v-if="canDelete" link type="danger" :disabled="loading" @click="removeFile(row)">删除</el-button>
        </template></el-table-column>
      </el-table>
    <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="total, prev, pager, next" @current-change="load" />
  </ContentWrap>
  </div>
</template>
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import request from '@/config/axios'
import { ElMessageBox } from 'element-plus'
import { downloadControlledFileVariantWithName } from '@/api/dcc/controlledFile/workflow'
import { buildControlledFileTraceabilityPath } from '../view/presentation'
import { downloadByData } from '@/utils/filt'
import { formatDateTimeValue } from '@/utils/formatTime'
import { useUserStore } from '@/store/modules/user'
import { deleteControlledFileFromBrowser } from '@/api/dcc/controlledFile/workflow'
import { useMessage } from '@/hooks/web/useMessage'

import LibraryFolderDialog, { type FolderNode } from './LibraryFolderDialog.vue'
type TreeNode = { id: string; name: string; children: TreeNode[] }
const dialog = ref<InstanceType<typeof LibraryFolderDialog>>()
const selected = ref<string>()
const tree = ref<TreeNode[]>([])
const selectFolder = (node: TreeNode) => {
  selected.value = node.id === '0' ? undefined : node.id
  return search()
}
const refresh = async () => {
  const nodes = await request.get<FolderNode[]>({ url: '/dcc/project-codes/library/tree' })
  const rows = nodes.filter(n => n.scope === 'ARCHIVE')
  const root: TreeNode = { id: '0', name: '作废文件夹（全部）', children: [] }
  const byId = new Map<string, TreeNode>([['0', root]])
  for (const n of rows) byId.set(String(n.id), { id: String(n.id), name: n.name, children: [] })
  for (const n of rows) {
    const parent = byId.get(String(n.parentId))
    if (!parent) throw new Error('作废文件夹上级目录缺失')
    parent.children.push(byId.get(String(n.id))!)
  }
  tree.value = [root]
  if (!byId.has(selected.value || '0')) selected.value = undefined
  await loadProjects()
  await search()
}
const page=ref(1), total=ref(0), rows=ref<any[]>([]), loading=ref(false), error=ref('')
const user = useUserStore(), message = useMessage()
const canDelete = user.getRoles.some((role: string) => ['super_admin', 'tenant_admin', 'doc_control'].includes(role))
const keyword=ref(''), projectId=ref(''), projects=ref<any[]>([])
const loadProjects=async()=>{projects.value=await request.get({url:'/dcc/controlled-files/archive-projects'})}
const router=useRouter(), route=useRoute()
const load=async()=>{
  loading.value=true; error.value=''; rows.value=[]
  try {
    const result=await request.get({url:'/dcc/controlled-files/archive-page',
      params:{pageNo:page.value,pageSize:20,projectFolderId:selected.value,keyword:keyword.value||undefined,dccProjectCodeId:projectId.value||undefined}})
    rows.value=result.list;total.value=result.total
  } catch(e:any) { error.value=e.message || '读取失败' } finally {loading.value=false}
}
const search=()=>{page.value=1;return load()}
const removeFile=async(row:any)=>{
  if(!canDelete) return
  try {
    await message.delConfirm('删除后，该文件的所有版本会从所有文件夹中移除，历史审批和签名记录会保留。')
    await deleteControlledFileFromBrowser(row.id)
    message.success('删除成功')
    await load()
  } catch(e) { if(e !== 'cancel' && e !== 'close') throw e }
}
const detail=(row:any)=>router.push(buildControlledFileTraceabilityPath(row.id,'browser',route.fullPath,'trace'))
const download=async(id:string)=>{
  await ElMessageBox.confirm('下载后的副本为非受控文件，是否继续？','下载确认')
  const result=await downloadControlledFileVariantWithName(id,'archive')
  downloadByData(result.blob,result.fileName,result.blob.type||'application/octet-stream')
}
onMounted(refresh)
</script>
<style scoped>
.archive-layout { display: grid; grid-template-columns: minmax(245px, 22%) minmax(0, 1fr); gap: 12px; }
.archive-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; margin-bottom: 12px; }
.archive-actions .el-button { margin: 0; }
@media (max-width: 860px) { .archive-layout { grid-template-columns: 1fr; } }
</style>
