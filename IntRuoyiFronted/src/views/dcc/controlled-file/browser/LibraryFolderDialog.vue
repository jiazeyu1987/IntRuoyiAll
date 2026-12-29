<template>
  <Dialog v-model="visible" :title="labels[action] + '文件夹'" width="580px" @closed="pin = ''">
    <el-form label-width="100px" :disabled="busy">
      <el-form-item label="当前位置">{{ currentPath }}</el-form-item>
      <el-form-item v-if="signed" label="影响范围">
        {{ affected.length - 1 }} 个子文件夹，{{ files }} 个文件版本
      </el-form-item>
      <el-form-item v-if="action === 'MOVE'" label="移至" required>
        <el-select v-model="target" filterable placeholder="选择目标目录" class="w-full">
          <el-option v-for="item in options" :key="item.id" :value="item.id" :label="item.path" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="!signed" label="文件夹名称" required>
        <el-input v-model="name" maxlength="128" />
      </el-form-item>
      <el-alert v-if="action === 'MOVE'" title="移动仅改变位置。作废目录内的文件输出作废盖章副本，移出后按文件自身状态盖章。" :closable="false" class="mb-16px" />
      <el-form-item label="操作原因" required>
        <el-input v-model="reason" type="textarea" maxlength="500" show-word-limit />
      </el-form-item>
      <el-form-item v-if="signed" label="电子签名" required>
        <el-input v-model="pin" type="password" autocomplete="off" placeholder="请输入本人电子签名 PIN 码" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">取消</el-button>
      <el-button :type="action === 'DELETE' ? 'danger' : 'primary'" :loading="busy"
        :disabled="!reason.trim() || (signed ? !pin : !name.trim()) || (action === 'MOVE' && !destination)"
        @click="submit">{{ signed ? '签名并' + labels[action] : '保存' }}</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/config/axios'

export interface FolderNode {
  id: string
  parentId: string
  name: string
  scope: 'QMS' | 'GENERAL' | 'ARCHIVE'
  files: number
  root: boolean
}
const labels = { MOVE: '移动', DELETE: '删除', CREATE: '新增', RENAME: '重命名' }
type Action = keyof typeof labels
const emit = defineEmits<{ saved: [] }>()
const visible = ref(false), busy = ref(false)
const action = ref<Action>('MOVE')
const pin = ref(''), reason = ref(''), name = ref(''), target = ref('')
const nodes = ref<FolderNode[]>([])
const current = ref<FolderNode>()
const signed = computed(() => action.value === 'MOVE' || action.value === 'DELETE')
const root: FolderNode = { id: '0', parentId: '0', name: '作废文件夹', scope: 'ARCHIVE', files: 0, root: true }
const byId = computed(() => new Map(nodes.value.map(n => [n.id, n])))
const path = (node: FolderNode) => {
  const parts = [node.name]
  const seen = new Set([node.id])
  while (node.parentId !== '0') {
    const parent = byId.value.get(node.parentId)
    if (!parent || seen.has(parent.id)) throw new Error('文件夹层级异常，请刷新')
    seen.add(parent.id)
    parts.unshift(parent.name)
    node = parent
  }
  if (node.scope === 'ARCHIVE' && node.id !== '0') parts.unshift(root.name)
  return parts.join(' / ')
}
const currentPath = computed(() => current.value ? path(current.value) : '')
const affected = computed(() => {
  if (!current.value) return []
  const list = [current.value]
  const seen = new Set([current.value.id])
  for (const item of list) {
    for (const child of nodes.value) {
      if (child.parentId === item.id && !seen.has(child.id)) {
        list.push(child)
        seen.add(child.id)
      }
    }
  }
  return list
})
const files = computed(() => affected.value.reduce((sum, n) => sum + Number(n.files), 0))
const options = computed(() => [root, ...nodes.value].filter(n =>
  (current.value?.scope === 'ARCHIVE' || n.scope === 'ARCHIVE' || current.value?.scope === n.scope) &&
  !(current.value?.scope === n.scope && current.value.parentId === n.id) &&
  !affected.value.some(item => item.id === n.id)
).map(n => ({ ...n, path: path(n) })))
const destination = computed(() => options.value.find(n => n.id === target.value))
const open = async (kind: Action, id?: string) => {
  if (busy.value) return
  busy.value = true
  try {
    const rows = await request.get<FolderNode[]>({ url: '/dcc/project-codes/library/tree' })
    nodes.value = rows.map(n => ({ ...n, id: String(n.id), parentId: String(n.parentId) }))
    current.value = id && id !== '0' ? byId.value.get(String(id)) : root
    if (!current.value || (kind !== 'CREATE' && current.value.root)) return ElMessage.warning('请选择非根目录')
    if (kind === 'DELETE' && (affected.value.length > 1 || files.value)) return ElMessage.warning('仅允许删除空文件夹')
    action.value = kind
    name.value = kind === 'RENAME' ? current.value.name : ''
    target.value = reason.value = pin.value = ''
    visible.value = true
  } finally { busy.value = false }
}
const submit = async () => {
  if (busy.value || !current.value) return
  busy.value = true
  try {
    const move = action.value === 'MOVE'
    await request.post({ url: '/dcc/project-codes/library/tree/change', data: {
      action: action.value, id: action.value === 'CREATE' ? undefined : current.value.id,
      name: name.value.trim(), reason: reason.value.trim(), signaturePassword: pin.value,
      scope: move ? destination.value?.scope : current.value.scope,
      parentId: move ? target.value : current.value.id,
      expectedPath: currentPath.value, targetPath: move ? destination.value?.path : '',
      folders: affected.value.length - 1, files: files.value
    } })
    visible.value = false
    ElMessage.success(labels[action.value] + '成功')
    emit('saved')
  } finally { pin.value = ''; busy.value = false }
}
defineExpose({ open })
</script>
