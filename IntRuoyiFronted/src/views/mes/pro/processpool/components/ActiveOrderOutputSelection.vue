<template>
  <div class="output-selection">
    <label v-if="result.outputCandidates?.length" class="output-selection__process">
      成品计量工序（选填）
      <select v-model="snapshotId" @change="notifyChange">
        <option value="">待核实</option>
        <option v-for="item in result.outputCandidates" :key="item.snapshotId" :value="item.snapshotId">
          {{ item.processName }}
        </option>
      </select>
    </label>
    <label v-if="result.rework" class="output-selection__rework">
      <input v-model="wholeOrderRework" type="checkbox" @change="notifyChange" />
      本轮为整单返工，按本轮成品产出计量
    </label>
    <div class="output-selection__note" aria-live="polite">
      <template v-if="result.outputSelectionIssue">{{ result.outputSelectionIssue }}</template>
      <template v-else-if="result.rework && !wholeOrderRework">
        未确认整单返工，按部分返工或范围未明处理，不合并产量。可继续提交，产量待核实。
      </template>
      <template v-else-if="!snapshotId">
        {{ result.outputCandidates?.length ? '未选择成品计量工序' : '暂无可选的成品计量工序' }}，可继续提交，产量待核实。
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import type { TeamLeaderActiveOrderCompletionExceptionsRespVO } from '@/api/mes/pro/processpool/teamLeader'

const props = defineProps<{
  result: TeamLeaderActiveOrderCompletionExceptionsRespVO
  initialSnapshotId?: number | string
}>()
const emit = defineEmits<{
  change: [snapshotId: number | string | undefined, wholeOrderRework: boolean]
}>()
const snapshotId = ref(props.initialSnapshotId ?? '')
const wholeOrderRework = ref(false)
const notifyChange = () => emit('change', snapshotId.value === '' ? undefined : snapshotId.value, wholeOrderRework.value)
</script>

<style scoped>
.output-selection {
  margin-bottom: 14px;
}

.output-selection__process,
.output-selection__rework {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 6px;
}

.output-selection__process {
  flex-wrap: wrap;
}

.output-selection select {
  flex: 1 1 180px;
  min-width: 0;
  height: 32px;
  padding: 0 8px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: var(--el-border-radius-base);
}

.output-selection__note {
  font-size: 14px;
  color: var(--el-text-color-regular);
}
</style>
