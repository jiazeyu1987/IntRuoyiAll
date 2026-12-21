<template>
  <section class="word-draft">
    <el-alert v-for="(reason, i) in preview.blockers" :key="i" type="error" show-icon :closable="false" :title="reason" />
    <div class="word-draft__versions">
      <span>当前批记录：{{ preview.currentVersionNo || '无' }}</span>
      <strong>拟建草稿：{{ preview.targetVersionNo }}</strong>
      <span v-if="preview.activeRouteVersionNo">
        {{ preview.routeName }} · 正式 {{ preview.activeRouteVersionNo }} ·
        {{ preview.candidateVersionNo ? `更新候选 ${preview.candidateVersionNo}` : '新建绑定候选' }}
      </span>
      <span v-else-if="!preview.blockers.length">无正式路线绑定，仅保存表单，不新建路线。</span>
    </div>
    <el-tabs v-model="tab">
      <el-tab-pane :label="`Word 正文（${preview.tables.length} 张表）`" name="body">
        <el-select v-model="tableIndex" aria-label="选择正文表格">
          <el-option v-for="(table, i) in preview.tables" :key="table.index" :value="i"
            :label="`表 ${table.index} · ${table.title}`" />
        </el-select>
        <div v-if="current" class="word-draft__body">
          <table :aria-label="current.title">
            <tbody>
              <tr v-for="(row, r) in current.rows" :key="r">
                <td v-for="(cell, c) in row" :key="c" :colspan="cell.colSpan" :rowspan="cell.rowSpan"
                  :class="{ 'is-fillable': cell.fillable }">{{ cell.text }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </el-tab-pane>
      <el-tab-pane :label="`配置对比（${changedCount} 项变化）`" name="changes">
        <el-table :data="pageRows" border max-height="320" size="small">
          <el-table-column prop="item" label="核对项" min-width="155" />
          <el-table-column label="变化" width="70">
            <template #default="{ row }">{{ typeLabels[row.type] }}</template>
          </el-table-column>
          <el-table-column label="现有配置" min-width="180">
            <template #default="{ row }">{{ row.before ?? '无' }}</template>
          </el-table-column>
          <el-table-column label="导入后草稿" min-width="180">
            <template #default="{ row }">{{ row.after ?? '无' }}</template>
          </el-table-column>
        </el-table>
        <el-pagination v-if="preview.changes.length > pageSize" v-model:current-page="page"
          :page-size="pageSize" :total="preview.changes.length" layout="total, prev, pager, next" />
      </el-tab-pane>
    </el-tabs>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { BatchRecordWordDraftPreview } from '@/api/mes/pro/batchrecordreport'

const props = defineProps<{ preview: BatchRecordWordDraftPreview }>()
const typeLabels: Record<string, string> = { ADDED: '新增', REMOVED: '移除', CHANGED: '修改', UNCHANGED: '相同' }
const tab = ref('body')
const tableIndex = ref(0)
const current = computed(() => props.preview.tables[tableIndex.value])
const changedCount = computed(() => props.preview.changes.filter((item) => item.type !== 'UNCHANGED').length)
const page = ref(1)
const pageSize = 30
const pageRows = computed(() => props.preview.changes.slice((page.value - 1) * pageSize, page.value * pageSize))
</script>

<style scoped>
.word-draft { display: grid; gap: 8px; min-width: 0; }
.word-draft__versions { display: flex; flex-wrap: wrap; gap: 4px 24px; }
.word-draft__body { margin-top: 10px; max-height: 36vh; overflow: auto; }
.word-draft__body table { width: 100%; border-collapse: collapse; }
.word-draft__body td { min-width: 52px; height: 24px; padding: 4px 8px; white-space: pre-wrap; border: 1px solid var(--el-border-color); }
.word-draft__body .is-fillable { background: var(--el-color-primary-light-9); }
.word-draft :deep(.el-tabs) { min-width: 0; }
.word-draft :deep(.el-table .cell) { overflow-wrap: anywhere; white-space: pre-wrap; }
</style>
