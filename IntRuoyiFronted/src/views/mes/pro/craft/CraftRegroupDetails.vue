<template>
  <el-table :data="impact.rows" max-height="320" border>
    <el-table-column prop="route" label="路线" />
    <el-table-column prop="version" label="版本" width="80" />
    <el-table-column prop="node" label="工序步骤" />
    <el-table-column prop="device" label="执行设备" />
    <el-table-column label="原工艺"><template #default="{row}">{{ label(row.sourceId) }}</template></el-table-column>
    <el-table-column label="目标工艺"><template #default="{row}">
      <slot name="assignment" :row="row">{{ row.targetId ? label(row.targetId) : '待分配' }}</slot>
    </template></el-table-column>
    <template #empty>没有需要调整的正式路线设备绑定</template>
  </el-table>
  <el-collapse class="mt-12px">
    <el-collapse-item v-for="item in standards" :key="item.title" :title="item.title" :name="item.title">
      <el-table :data="item.parameters" border>
        <el-table-column prop="parameterCode" label="编码" /><el-table-column prop="parameterName" label="参数" />
        <el-table-column label="类型"><template #default="{ row }">{{ types[row.valueType] }}</template></el-table-column>
        <el-table-column prop="standardText" label="标准说明" /><el-table-column prop="unit" label="单位" />
        <el-table-column label="数值校验 / 型号区间" min-width="180"><template #default="{row}">{{ formatParameterRanges(row) }}</template></el-table-column>
        <el-table-column prop="lowerLimit" label="下限" /><el-table-column prop="upperLimit" label="上限" />
        <el-table-column label="默认值"><template #default="{row}">{{ row.defaultValue ?? row.defaultText }}</template></el-table-column>
        <el-table-column label="选项"><template #default="{row}">{{ row.optionValuesJson && JSON.parse(row.optionValuesJson).join('、') }}</template></el-table-column>
        <el-table-column prop="decimalScale" label="小数位数" /><el-table-column prop="sort" label="顺序" />
      </el-table>
    </el-collapse-item>
  </el-collapse>
</template>
<script setup lang="ts">
import { formatParameterRanges } from '../shared/parameterRanges'
import type { CraftRegroupImpact } from '@/api/mes/pro/craft'
const props = defineProps<{impact: CraftRegroupImpact}>()
const types: Record<string,string> = {INTEGER:'整数', DECIMAL:'小数', BOOLEAN:'是否', SELECT:'下拉选项', TEXT_STANDARD:'文本标准'}
const standards = computed(() => [
  ...props.impact.sources.map(craft => ({craft, scope:'变更前'})),
  ...props.impact.targets.map(craft => ({craft, scope:'变更后'}))
].map(({craft,scope}) => ({title: scope + ' · ' + craft.code + ' ' + craft.name, parameters: JSON.parse(craft.parametersJson)})))
function label(id: number) {
  const item = [...props.impact.sources,...props.impact.targets].find(craft => craft.id === id)
  return item ? item.code + ' ' + item.name : String(id)
}
</script>
