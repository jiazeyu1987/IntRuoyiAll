<template>
  <el-tree
    ref="tree" class="source-tree" :data="folders" node-key="value" :default-expanded-keys="expandedRoots" highlight-current
    :expand-on-click-node="false" :props="{ label: 'name', children: 'children' }"
    empty-text="没有可用目录" @node-click="select" @node-collapse="collapse">
    <template #default="{ data }">
      <span :title="data.path" :class="{ unavailable: data.disabled }">
        {{ data.name }}{{ data.disabled ? '（不可选择）' : '' }}
      </span>
    </template>
  </el-tree>
</template>

<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import type { TreeInstance } from 'element-plus'
import type { QmsFolderOption } from './qms-folder-options'

const tree = ref<TreeInstance>()
const props = defineProps<{ folders: QmsFolderOption[] }>()
const expandedRoots = computed(() => props.folders.map(node => node.value))
const emit = defineEmits<{ select: [folder: QmsFolderOption]; clear: [] }>()
const selected = ref<string>()
const select = (folder: QmsFolderOption) => {
  if (folder.disabled) {
    selected.value = undefined
    emit('clear')
    return
  }
  selected.value = folder.value
  emit('select', folder)
}
const collapse = (folder: QmsFolderOption) => {
  const containsSelection = (node: QmsFolderOption): boolean =>
    node.value === selected.value || node.children.some(containsSelection)
  if (!selected.value || !folder.children.some(containsSelection)) return
  tree.value?.setCurrentKey(folder.value, false)
  select(folder)
}
const jump = async (folder: QmsFolderOption) => {
  if (folder.disabled) return
  tree.value?.setCurrentKey(folder.value, true)
  select(folder)
  await nextTick()
  tree.value?.$el.querySelector('.is-current > .el-tree-node__content')?.scrollIntoView({ block: 'nearest' })
}
defineExpose({ jump })
</script>

<style scoped>
.source-tree {
  --folder-row-height: 34px;
  box-sizing: content-box;
  height: calc(5 * var(--folder-row-height));
  overflow: auto;
  overscroll-behavior: contain;
  scrollbar-gutter: stable;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}
.source-tree :deep(.el-tree-node__content) { height: var(--folder-row-height); min-width: max-content; }
.unavailable { color: var(--el-text-color-disabled); cursor: not-allowed; }
</style>
