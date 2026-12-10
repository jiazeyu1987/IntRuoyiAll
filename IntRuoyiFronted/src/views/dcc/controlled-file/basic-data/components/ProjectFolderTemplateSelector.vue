<template>
  <Dialog v-model="visible" title="选择文件夹模板" width="900px" @close="close">
    <div v-loading="loading">
      <el-alert title="应用后将模板目录复制到当前项目；随后可通过“编辑文件夹”修改，原始模板不变。已有目录保留，同级重名时本次应用会被取消。" type="info" :closable="false" class="mb-12px" />
      <el-table :data="templates" highlight-current-row @current-change="choose" max-height="220">
        <el-table-column prop="name" label="模板名称" />
        <el-table-column prop="description" label="说明" />
        <el-table-column width="100" label="选择">
          <template #default="{ row }"><el-radio :model-value="selected?.id" :value="row.id" :disabled="writing" @change="choose(row)"><span class="sr-only">{{ row.name }}</span></el-radio></template>
        </el-table-column>
      </el-table>
      <template v-if="selected">
        <div class="my-12px font-600">目录预览：{{ selected.name }}</div>
        <el-table :data="nodes" max-height="280">
          <el-table-column prop="name" label="文件夹名称" />
          <el-table-column label="上级文件夹"><template #default="{ row }">{{ row.parentKey == null ? '项目根目录' : nodes.find(node => node.key === row.parentKey)?.name }}</template></el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="100" />
        </el-table>
        <el-form label-width="100px" class="mt-12px" :disabled="writing">
          <el-form-item label="应用原因" required><el-input v-model="changeReason" maxlength="500" /></el-form-item>
        </el-form>
      </template>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="mt-12px" />
    </div>
    <template #footer>
      <el-button type="primary" :loading="writing" :disabled="loading || !selected || !nodes.length" @click="apply">应用到当前项目</el-button>
      <el-button :disabled="writing" @click="close">关闭</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getFolderTemplates, applyProjectFolderTemplate, type FolderTemplate, type FolderNode } from '@/api/dcc/controlledFile/projectAttributes'

const emit = defineEmits<{ applied: [projectId: number | string] }>()
const visible = ref(false), loading = ref(false), writing = ref(false), error = ref('')
const projectId = ref<number | string>()
const templates = ref<FolderTemplate[]>([]), selected = ref<FolderTemplate>()
const nodes = ref<FolderNode[]>([]), changeReason = ref('')
let revision = 0
const close = () => { revision++; visible.value = false; loading.value = false }
const choose = (row?: FolderTemplate) => {
  if (!row || writing.value || loading.value || !visible.value) return
  selected.value = undefined; nodes.value = []; error.value = ''
  try {
    const structure = JSON.parse(row.structureJson)
    if (!Array.isArray(structure?.nodes) || !structure.nodes.length) throw new Error('模板目录结构缺失，请联系模板维护人员')
    nodes.value = structure.nodes; selected.value = row
  } catch (cause) { error.value = cause instanceof Error ? cause.message : String(cause) }
}
const open = async (id: number | string) => {
  if (writing.value) return
  const current = ++revision
  projectId.value = id; visible.value = true; loading.value = true; error.value = ''
  templates.value = []; selected.value = undefined; nodes.value = []; changeReason.value = ''
  try {
    const rows = await getFolderTemplates()
    if (current === revision) templates.value = rows.filter(row => row.active)
  } catch (cause) { if (current === revision) error.value = cause instanceof Error ? cause.message : String(cause) }
  finally { if (current === revision) loading.value = false }
}
const apply = async () => {
  if (writing.value || loading.value || !visible.value || !selected.value || projectId.value === undefined) return
  const id = projectId.value, current = revision
  if (!changeReason.value.trim() || changeReason.value.length > 500) { error.value = '请填写500字以内的应用原因'; return }
  writing.value = true; error.value = ''
  try {
    const saved = await applyProjectFolderTemplate(id, { templateId: selected.value.id, changeReason: changeReason.value.trim() })
    if (saved !== true) throw new Error('模板应用未确认成功，请刷新项目目录核对')
    emit('applied', id)
    if (current === revision) { ElMessage.success('模板已应用，可通过“编辑文件夹”调整当前项目目录'); close() }
  } catch (cause) { if (current === revision) error.value = cause instanceof Error ? cause.message : String(cause) }
  finally { writing.value = false }
}
defineExpose({ open })
</script>
