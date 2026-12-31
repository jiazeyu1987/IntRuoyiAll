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
        <el-tree-select v-model="target" :data="tree" node-key="folderId" :props="treeProps" check-strictly
          filterable default-expand-all placeholder="请选择 QMS 文件夹" class="w-1/1" :disabled="busy" />
        <span v-if="target">{{ paths.get(target) }}</span>
      </el-form-item>
      <el-alert title="仅移动选中文件。移动后，浏览和下载权限按目标文件夹重新计算。" type="warning" :closable="false" />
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
import type { DirectoryNode } from '../relations/DccFileSelector.vue'
import type { FileCandidate } from '../relations/selector-state'

const props = defineProps<{ source: string; tree: DirectoryNode[]; paths: Map<string, string> }>()
const emit = defineEmits<{ saved: [] }>()
const visible = ref(false)
const busy = ref(false)
const target = ref('')
const pin = ref('')
const reason = ref('')
const error = ref('')
const files = ref<FileCandidate[]>([])
const treeProps = { label: 'name', children: 'children', disabled: (node: DirectoryNode) => node.folderId === props.source }
const ready = computed(() => !busy.value && files.value.length > 0 && props.paths.has(target.value)
  && target.value !== props.source && !!pin.value.trim() && !!reason.value.trim())
const open = (selected: FileCandidate[]) => {
  if (busy.value || !selected.length) return
  files.value = [...selected]
  target.value = reason.value = error.value = pin.value = ''
  visible.value = true
}
const submit = async () => {
  if (!ready.value) return
  busy.value = true
  error.value = ''
  try {
    const saved = await request.post({ url: '/dcc/project-codes/library/qms/move-files', ignoreErrorMessage: true,
      data: { sourceId: props.source, targetId: target.value, fileIds: files.value.map(file => file.controlledFileId),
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
