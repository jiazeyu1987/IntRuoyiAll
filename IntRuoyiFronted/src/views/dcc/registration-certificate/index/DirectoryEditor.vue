<template>
  <el-dialog
    v-model="visible"
    :title="title"
    width="min(530px, 94vw)"
    append-to-body
    destroy-on-close
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
    class="certificate-directory-editor"
  >
    <template v-if="impact">
      <el-alert
        :title="impact.crossSource ? '请确认跨来源移动' : '请确认移动目录'"
        type="warning" :closable="false" show-icon
      />
      <div class="paths">
        <div>原路径</div><strong>{{ impact.originalPath }}</strong>
        <div>目标路径</div><strong>{{ impact.targetPath }}</strong>
        <div>影响范围</div><strong>{{ impact.details }} 条产品明细，{{ impact.certificates }} 张证件</strong>
      </div>
    </template>
    <template v-else-if="deleting && current">
      <p>确认删除空节点「{{ nodeLabel(current) }}」吗？</p>
      <p class="hint">{{ tree.fullPath(current.id) }}</p>
    </template>
    <template v-else>
      <p v-if="form.depth === 1 && current" class="hint">
        改名后来源筛选和路径将同步更新，原有序号、编码和证件关联保持不变。
      </p>
      <el-form label-position="top" :disabled="busy || (!!current && !canUpdate)" @submit.prevent="save">
        <el-form-item v-if="form.depth !== 1" label="上级目录">
          <el-select v-model="form.parentId" filterable placeholder="选择上级目录">
            <el-option v-for="item in parents" :key="item.id" :value="item.id" :label="tree.fullPath(item.id)" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.depth === 4" label="产品序号">
          <el-input v-model="form.productSequence" maxlength="64" placeholder="例如 01" @keydown.enter.prevent="save" />
        </el-form-item>
        <el-form-item :label="levelNames[form.depth] + '名称'">
          <el-input v-model="form.name" :maxlength="nameLimit" autocomplete="off" @keydown.enter.prevent="save" />
        </el-form-item>
      </el-form>
      <div v-if="current && current.depth > 1" class="order">
        <template v-if="canUpdate">
          <span>同级排序</span>
          <el-button :disabled="busy || position < 1" @click="reorder(-1)">上移</el-button>
          <el-button :disabled="busy || position >= siblings.length - 1" @click="reorder(1)">下移</el-button>
        </template>
        <el-button v-if="canDelete" type="danger" plain :disabled="busy || occupied" @click="deleting = true">删除</el-button>
      </div>
      <p v-if="occupied && canDelete && current && current.depth > 1" class="hint">已有下级目录或产品明细，不能删除。</p>
    </template>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <template #footer>
      <el-button :disabled="busy" @click="cancel">取消</el-button>
      <el-button v-if="deleting" type="danger" :loading="busy" @click="remove">确认删除</el-button>
      <el-button v-else-if="!current || canUpdate" type="primary" :loading="busy" @click="save">
        {{ impact ? '确认移动' : '保存' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createNode, editNode, previewMove, orderNode, deleteNode,
  type CatalogEdit, type CatalogNode, type CatalogMove
} from '@/api/dcc/registrationCertificate/catalog'
import { levelNames, nodeLabel, type DirectoryTree } from './directoryModel'

const props = defineProps<{ tree: DirectoryTree; canDelete: boolean; canUpdate: boolean }>()
const emit = defineEmits<{ changed: [id: number, parentId: number] }>()
const visible = ref(false)
const busy = ref(false)
const deleting = ref(false)
const error = ref('')
const current = ref<CatalogNode>()
const impact = ref<CatalogMove>()
const form = ref<CatalogEdit>({ name: '', depth: 1, parentId: 0 })
const title = computed(() => deleting.value ? '删除空节点' : impact.value ? '移动目录'
  : (current.value ? form.value.depth === 1 ? '修改' : '编辑' : '新增') +
    levelNames[form.value.depth] + (current.value && form.value.depth === 1 ? '名称' : ''))
const nameLimit = computed(() => [2, 3].includes(form.value.depth) ? 255 : 512)
const parents = computed(() => [...props.tree.nodes.values()].filter(node =>
  node.depth === form.value.depth - 1 || node.id === current.value?.parentId))
const siblings = computed(() => (props.tree.children.get(current.value?.parentId ?? 0) ?? [])
  .filter(node => node.depth === current.value?.depth))
const position = computed(() => siblings.value.findIndex(node => node.id === current.value?.id))
const occupied = computed(() => !!current.value && (props.tree.children.has(current.value.id) || props.tree.codes.has(current.value.id)))

function open(node: CatalogNode, adding: boolean) {
  current.value = adding ? undefined : node
  form.value = adding
    ? { parentId: node.id, depth: node.depth + 1, name: '' }
    : { parentId: node.parentId, depth: node.depth, name: node.name, productSequence: node.productSequence }
  error.value = ''
  impact.value = undefined
  deleting.value = false
  visible.value = true
}
defineExpose({ open })

function cancel() {
  if (impact.value || deleting.value) {
    impact.value = undefined
    deleting.value = false
    error.value = ''
  } else visible.value = false
}

async function execute(action: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await action()
  } catch (reason) {
    impact.value = undefined
    error.value = reason instanceof Error ? reason.message : String(reason)
  } finally {
    busy.value = false
  }
}
function finish(id: number, parentId: number) {
  visible.value = false
  ElMessage.success('目录已更新')
  emit('changed', id, parentId)
}
const remove = () => execute(async () => {
  const node = current.value!
  await deleteNode(node.id)
  finish(node.parentId, node.parentId)
})
const reorder = (direction: -1 | 1) => execute(async () => {
  const node = current.value!
  await orderNode(node.id, direction)
  finish(node.id, node.parentId)
})
const save = () => execute(async () => {
  if (current.value && !props.canUpdate) return
  const data: CatalogEdit = {
    ...form.value, name: form.value.name.trim(), productSequence: form.value.productSequence?.trim()
  }
  const node = current.value
  if (!data.name) throw new Error('名称不能为空')
  if (data.depth === 4 && !data.productSequence && (!node || node.productSequence))
    throw new Error('产品序号不能为空')
  const duplicate = props.tree.children.get(data.parentId)?.some(item =>
    item.id !== node?.id && item.depth === data.depth &&
    item.name.toLowerCase() === data.name.toLowerCase() &&
    (data.depth !== 4 || (item.productSequence || '') === (data.productSequence || '')))
  if (duplicate) throw new Error(data.depth === 4 ? '同级已存在相同名称和序号的产品' : '同级已存在相同名称')
  if (!node) {
    finish(await createNode(data), data.parentId)
    return
  }
  if (data.parentId !== node.parentId && !impact.value) {
    const result = await previewMove(node.id, data)
    if (result.crossSource || result.details > 0) {
      impact.value = result
      return
    }
  }
  await editNode(node.id, { ...data, confirmedMove: impact.value })
  finish(node.id, data.parentId)
})
</script>

<style scoped>
.order { display: flex; align-items: center; gap: 10px; padding: 14px 0; border-top: 1px solid var(--el-border-color-lighter); }
.order .el-button { margin: 0; }
.order .el-button--danger { margin-left: auto; }
.paths { display: grid; grid-template-columns: 68px 1fr; gap: 14px; margin: 18px 0; line-height: 1.65; }
.paths strong, .hint { overflow-wrap: anywhere; }
.hint { margin: 0 0 14px; color: var(--el-text-color-secondary); line-height: 1.6; }
</style>
