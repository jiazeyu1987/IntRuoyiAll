<template>
  <aside class="directory" aria-label="产品目录" data-testid="certificate-directory">
    <header>
      <strong>产品目录</strong>
      <el-button
        v-if="canCreate || canUpdate || canDelete" link type="primary"
        :disabled="!ready" @click="managing = !managing">{{ managing ? '完成' : '管理目录' }}</el-button>
      <el-button link @click="collapse">收起全部</el-button>
      <el-button link aria-label="隐藏目录" title="隐藏目录" @click="emit('hide')">
        <Icon icon="ep:d-arrow-left" />
      </el-button>
    </header>
    <el-input v-model="term" clearable placeholder="搜索来源、类别、序号、产品或编码" aria-label="查找产品目录">
      <template #prefix><Icon icon="ep:search" /></template>
    </el-input>
    <div class="legend">来源 <span>›</span> 类别Ⅰ <span>›</span> 类别Ⅱ <span>›</span> 序号及产品</div>
    <div ref="panel" class="nodes" @scroll="recordScroll">
      <div
        v-for="{node, hasChildren, expanded} in rows" :key="node.id"
        :class="['line', { selected: selectedId === node.id, source: node.depth === 1 }]"
        :data-node-id="node.id" :data-depth="node.depth"
        :style="{ paddingLeft: Math.max(0, node.depth - 1) * 13 + 3 + 'px' }"
      >
        <button
          v-if="hasChildren" class="arrow" :aria-expanded="expanded"
          :aria-label="(expanded ? '收起' : '展开') + nodeLabel(node)" @click.stop="toggle(node.id)">
          <Icon :icon="expanded ? 'ep:arrow-down' : 'ep:arrow-right'" :size="12" />
        </button>
        <span v-else-if="node.depth" class="leaf"></span>
        <button
          class="node" :title="tree.fullPath(node.id)" :aria-current="node.id === selectedId"
          @click.stop="choose(node.id)">
          <span v-if="node.productSequence" class="sequence">{{ node.productSequence }}</span>
          <span class="name">{{ node.name }}</span>
          <span class="count">{{ counts[node.id] ?? 0 }}</span>
        </button>
        <template v-if="managing && ready">
          <el-button
            v-if="canCreate && node.depth < 4" link type="primary"
            :title="'新增' + levelNames[node.depth + 1]" :aria-label="'新增' + levelNames[node.depth + 1]"
            @click.stop="editor?.open(node, true)">
            <Icon icon="ep:plus" :size="15" /><span v-if="!node.depth">新增来源</span>
          </el-button>
          <el-button
            v-if="node.depth === 1 && canUpdate" link type="primary" title="修改来源名称"
            @click.stop="editor?.open(node, false)">改名</el-button>
          <el-button
            v-else-if="node.depth > 1 && (canUpdate || canDelete)" link type="primary"
            :aria-label="'编辑' + nodeLabel(node)" title="编辑、移动、排序或删除"
            @click.stop="editor?.open(node, false)"><Icon icon="ep:edit" :size="16" /></el-button>
        </template>
      </div>
      <div v-if="term && rows.length === 1" class="nothing">未找到产品</div>
    </div>
    <DirectoryEditor
      ref="editor" :tree="tree" :can-update="canUpdate" :can-delete="canDelete"
      @changed="(id) => emit('changed', id)" />
  </aside>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { checkPermi } from '@/utils/permission'
import { levelNames, nodeLabel, root, type DirectoryTree } from './directoryModel'
import type { CatalogNode } from '@/api/dcc/registrationCertificate/catalog'
import DirectoryEditor from './DirectoryEditor.vue'

const props = defineProps<{
  tree: DirectoryTree
  selectedId: number
  counts: Record<number, number>
  ready: boolean
}>()
const opened = defineModel<number[]>('opened', { required: true })
const emit = defineEmits<{ select: [id: number]; changed: [id: number]; hide: []; scroll: [top: number] }>()
const canQueryProjects = computed(() => checkPermi(['dcc:project-code:query']))
const canCreate = computed(() => canQueryProjects.value && checkPermi(['dcc:project-code:create']))
const canUpdate = computed(() => canQueryProjects.value && checkPermi(['dcc:project-code:update']))
const canDelete = computed(() => canQueryProjects.value && checkPermi(['dcc:project-code:delete']))
const managing = ref(false)
const term = ref('')
const searchCollapsed = ref<number[]>([])
const editor = ref<InstanceType<typeof DirectoryEditor>>()
const panel = ref<HTMLElement>()
const matches = computed(() => props.tree.search(term.value))
const rows = computed(() => {
  const result: { node: CatalogNode; hasChildren: boolean; expanded: boolean }[] = []
  const visit = (node: CatalogNode) => {
    const children = (props.tree.children.get(node.id) ?? []).filter(child =>
      !matches.value || matches.value.has(child.id))
    const expanded = !node.depth || (matches.value
      ? !searchCollapsed.value.includes(node.id) : opened.value.includes(node.id))
    result.push({ node, hasChildren: node.depth > 0 && children.length > 0, expanded })
    if (expanded) children.forEach(visit)
  }
  visit(root)
  return result
})
function toggle(id: number) {
  const ids = matches.value ? searchCollapsed : opened
  ids.value = ids.value.includes(id) ? ids.value.filter(item => item !== id) : [...ids.value, id]
}
function collapse() {
  opened.value = []
  if (matches.value) searchCollapsed.value = [...matches.value]
}
async function reveal(id: number) {
  opened.value = [...new Set([...opened.value, ...props.tree.ancestors(id)])]
  await nextTick()
  const container = panel.value
  const row = container?.querySelector<HTMLElement>('[data-node-id="' + id + '"]')
  if (!container || !row) return
  const rect = row.getBoundingClientRect()
  const box = container.getBoundingClientRect()
  if (rect.top < box.top || rect.bottom > box.bottom)
    container.scrollTop += rect.top - box.top - (box.height - rect.height) / 2
}
function choose(id: number) {
  void reveal(id)
  emit('select', id)
}
watch(term, value => {
  searchCollapsed.value = []
  if (!value.trim()) void reveal(props.selectedId)
  else if (panel.value) panel.value.scrollTop = 0
})
function recordScroll() {
  if (!matches.value && panel.value) emit('scroll', panel.value.scrollTop)
}
function restore(top: number) {
  if (panel.value) panel.value.scrollTop = top
}
function exitManagement() {
  managing.value = false
}
async function locate(id: number) {
  term.value = ''
  await nextTick()
  await reveal(id)
}
defineExpose({ restore, reveal, exitManagement, locate })
</script>

<style scoped>
.directory { display: flex; flex-direction: column; box-sizing: border-box; min-height: 0; min-width: 0; padding: 0 10px 6px; }
header, .line, .node, .arrow, .legend, .leaf { display: flex; align-items: center; }
header { gap: 10px; min-height: 43px; white-space: nowrap; }
header strong { margin-right: auto; color: var(--el-text-color-primary); font-size: 15px; }
.directory :deep(.el-button) { margin: 0; padding: 2px 1px; font-size: 13px; }
.legend { gap: 6px; padding: 10px 2px; font-size: 12px; color: var(--el-text-color-secondary); }
.legend span { color: var(--el-border-color-darker); }
.nodes { flex: 1; min-height: 0; overflow: auto; overscroll-behavior: contain; scrollbar-width: thin; }
.line { gap: 3px; min-height: 34px; border-radius: 5px; padding-right: 5px; color: var(--el-text-color-regular); }
.line:hover { background: var(--el-fill-color-light); }
.source { margin-top: 3px; color: var(--el-text-color-primary); font-weight: 600; }
.line.selected { background: var(--el-color-primary-light-9); color: var(--el-color-primary); font-weight: 600; }
.node, .arrow { padding: 0; border: 0; font-size: 13px; font-weight: inherit; cursor: pointer; background: transparent; color: inherit; }
.node { flex: 1; gap: 6px; min-width: 0; height: 34px; text-align: left; }
.name, .sequence { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sequence { flex: none; max-width: 32%; color: var(--el-color-primary); font-variant-numeric: tabular-nums; }
.count { margin-left: auto; padding: 1px 5px; min-width: 12px; border-radius: 10px; background: var(--el-fill-color-light); color: var(--el-text-color-secondary); font-size: 12px; text-align: center; }
.selected .count { color: var(--el-color-primary); background: var(--el-bg-color); }
.arrow, .leaf { flex: none; width: 20px; height: 32px; justify-content: center; color: var(--el-text-color-secondary); }
.leaf::after { width: 4px; height: 4px; border-radius: 50%; background: var(--el-border-color-darker); content: ''; }
.nothing { padding: 28px 0; color: var(--el-text-color-secondary); text-align: center; }
</style>
