<template>
  <el-dialog v-model="visible" title="批量移动文件" width="min(560px, 94vw)" append-to-body
    :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy" @closed="pin = ''">
    <el-form label-position="top" @submit.prevent>
      <el-form-item label="原文件夹">{{ paths.get(source) }}</el-form-item>
      <details class="files">
        <summary>已选 {{ files.length }} 个当前生效文件</summary>
        <div v-for="file in files" :key="file.controlledFileId">{{ file.fileNumber }}　{{ file.fileName }}（{{ file.versionNo }}）</div>
      </details>
      <el-form-item label="目标文件夹" required>
        <el-tree-select v-model="target" :data="tree" node-key="id" :props="treeProps" check-strictly
          filterable default-expand-all placeholder="请选择目标文件夹" class="w-1/1" :disabled="busy" />
        <span v-if="target">{{ paths.get(target) }}</span>
      </el-form-item>
      <el-alert title="仅移动选中文件，权限按目标目录重新计算。移入作废库不改变文件状态，下载时输出作废盖章副本。" type="warning" :closable="false" />
      <el-form-item label="移动原因" required>
        <el-input v-model="reason" maxlength="500" :disabled="busy" />
      </el-form-item>
      <el-form-item label="签名 PIN" required>
        <el-input v-model="pin" type="password" autocomplete="off" placeholder="请输入本人电子签名 PIN 码" :disabled="busy" />
      </el-form-item>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
    </el-form>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="!ready" :loading="busy" @click="submit">确认移动</el-button>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/config/axios'
import type { FolderNode } from './LibraryFolderDialog.vue'

type MoveFile = { controlledFileId: string; fileNumber?: string; fileName?: string; versionNo?: string }
type Branch = FolderNode & { children: Branch[] }
const props = defineProps<{ source: string }>()
const tree = ref<Branch[]>([])
const nodes = new Map<string, Branch>()
const paths = new Map<string, string>()
const emit = defineEmits<{ saved: [] }>()
const visible = ref(false)
const busy = ref(false)
const target = ref('')
const pin = ref('')
const reason = ref('')
const error = ref('')
const files = ref<MoveFile[]>([])
const treeProps = { label: 'name', children: 'children', disabled: (node: Branch) => node.id === props.source }
const ready = computed(() => !busy.value && files.value.length > 0 && paths.has(target.value)
  && target.value !== props.source && !!pin.value.trim() && !!reason.value.trim())
const open = async (selected: MoveFile[]) => {
  if (busy.value || !selected.length) return
  busy.value = true
  files.value = [...selected]
  target.value = reason.value = error.value = pin.value = ''
  try {
    const rows = await request.get<FolderNode[]>({ url: '/dcc/project-codes/library/move-tree' })
    nodes.clear()
    paths.clear()
    for (const row of rows) {
      const id = String(row.id)
      nodes.set(id, { ...row, id, parentId: String(row.parentId), children: [] })
    }
    const roots: Branch[] = []
    nodes.forEach(node => {
      if (node.id === '0' || node.parentId === '0' && node.scope !== 'ARCHIVE') roots.push(node)
      else {
        const parent = nodes.get(node.parentId)
        if (!parent || parent.scope !== node.scope) throw new Error('目标文件夹层级异常，请刷新')
        parent.children.push(node)
      }
    })
    const addPaths = (list: Branch[], prefix: string) => {
      for (const node of list) {
        const name = prefix + node.name
        paths.set(node.id, name)
        addPaths(node.children, name + ' / ')
      }
    }
    addPaths(roots, '')
    if (!paths.has(props.source) || paths.size !== nodes.size) throw new Error('目录或移动权限已变化，请刷新')
    tree.value = roots
    visible.value = true
  } finally { busy.value = false }
}
const submit = async () => {
  if (!ready.value) return
  busy.value = true
  error.value = ''
  try {
    const saved = await request.post({ url: '/dcc/project-codes/library/move-files', ignoreErrorMessage: true,
      data: { sourceId: props.source, targetId: target.value,
        sourceScope: nodes.get(props.source)!.scope, targetScope: nodes.get(target.value)!.scope,
        fileIds: files.value.map(file => file.controlledFileId),
        reason: reason.value.trim(), signaturePassword: pin.value } })
    if (saved !== true) throw new Error('服务器未确认移动成功')
    visible.value = false
    ElMessage.success('已移动 ' + files.value.length + ' 个文件')
    emit('saved')
  } catch (cause: any) {
    error.value = cause?.message || String(cause)
  } finally {
    pin.value = ''
    busy.value = false
  }
}
defineExpose({ open })
</script>
<style scoped>
.files { margin-bottom: 16px; max-height: 132px; overflow: auto; overflow-wrap: anywhere; }
.files summary { cursor: pointer; }
.el-alert { margin-bottom: 16px; }
</style>
