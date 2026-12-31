<template>
  <el-table :data="page?.list" height="100%" row-key="id" empty-text="没有符合条件的人员">
    <slot name="before-selection"></slot>
    <el-table-column v-if="selected" :label="selectionLabel" :width="selectionLabel ? 64 : 42">
      <template #default="{ row }">
        <el-checkbox
          :model-value="selected.includes(row.id)" :aria-label="'选择 ' + row.username"
          :disabled="!row.selectable && !selected.includes(row.id) && !original?.includes(row.id)"
          @change="emit('toggle', row.id)" />
      </template>
    </el-table-column>
    <el-table-column prop="nickname" label="用户昵称" min-width="90" />
    <el-table-column prop="username" label="用户名称" min-width="96" />
    <el-table-column prop="department" label="部门" min-width="110" show-overflow-tooltip />
    <el-table-column v-if="!hidePositions" prop="positions" label="岗位" min-width="80" show-overflow-tooltip />
    <el-table-column :label="sourceLabel || '下载授权来源'" min-width="150">
      <template #default="{ row }">
        <span v-if="row.unavailable || !row.sources.length" class="empty">{{ row.unavailable || '未授权' }}</span>
        <div v-for="source in row.sources" :key="source">{{ source }}</div>
      </template>
    </el-table-column>
  </el-table>
  <el-pagination
    small layout="total, prev, pager, next" :pager-count="5" :page-size="10"
    :total="page?.total || 0" :current-page="pageNo" @current-change="emit('page', $event)" />
</template>
<script setup lang="ts">
import type { Options } from './qms-grants'
defineProps<{ selectionLabel?: string; hidePositions?: boolean; sourceLabel?: string; page?: Options['users']; pageNo: number; selected?: string[]; original?: string[] }>()
const emit = defineEmits<{ toggle: [id: string]; page: [page: number] }>()
</script>
<style scoped>
.empty { color: var(--el-text-color-secondary); }
</style>
