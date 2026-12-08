<template>
  <el-descriptions :column="1" border>
    <el-descriptions-item label="来源工序">{{ names(impact.input.sourceIds) }}</el-descriptions-item>
    <el-descriptions-item label="目标工序">{{ names(impact.input.targetIds) }}</el-descriptions-item>
  </el-descriptions>
  <el-table :data="impact.rows" max-height="360" empty-text="没有关联的正式路线步骤、工艺或设备产能">
    <el-table-column prop="kind" label="类别" width="100" />
    <el-table-column label="关联内容" min-width="200">
      <template #default="{ row }">
        <div>{{ row.label }}</div>
        <div v-for="p in row.parameters" :key="p.parameterCode" class="text-secondary text-12px">
          {{ p.parameterName }} {{ p.standardText }} <span v-if="p.defaultValue != null">（默认 {{ p.defaultValue }}{{ p.unit }}）</span>
        </div>
      </template>
    </el-table-column>
    <el-table-column prop="source" label="原工序" min-width="120" />
    <el-table-column label="目标工序" min-width="180">
      <template #default="{ row }"><slot name="assignment" :row="row">{{ row.target }}</slot></template>
    </el-table-column>
  </el-table>
</template>
<script setup lang="ts">
import type { ProcessRegroupImpact } from '@/api/mes/pro/process'
const props = defineProps<{ impact: ProcessRegroupImpact }>()
const names = (ids: number[]) => ids.map(id => {
  const process = props.impact.processes[id]
  return process.code + ' / ' + process.name
}).join('、')
</script>
