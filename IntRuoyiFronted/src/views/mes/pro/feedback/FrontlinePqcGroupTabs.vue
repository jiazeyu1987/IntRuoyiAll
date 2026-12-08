<template>
  <div class="pqc-group-tabs" data-pqc-inspection-group-tabs>
    <div class="pqc-group-tabs__list" role="tablist" aria-label="检验分组">
      <div v-for="group in groups" :key="group.groupNo" class="pqc-group-tabs__item" :class="{ active: selectedGroupNo === group.groupNo }">
        <button
          type="button" role="tab" :aria-selected="selectedGroupNo === group.groupNo"
          :data-fill-state="group.fillState"
          :title="group.fillState === 'complete' ? '首检、巡检已全部填完' : group.fillState === 'partial' ? '首检、巡检已有填写，尚未全部完成' : '首检、巡检均未填写'"
          :data-pqc-inspection-group="group.groupNo" :disabled="disabled" @click="emit('select', group.groupNo)">
          第 {{ group.groupNo }} 组
        </button>
        <button
          type="button" class="pqc-group-tabs__delete" :disabled="disabled || group.hasSubmission"
          :aria-label="`删除第 ${group.groupNo} 组`"
          :title="group.hasSubmission ? '已有提交记录，不能删除' : '删除此组及其未提交的填写内容'"
          @click="emit('delete', group.groupNo)">×</button>
      </div>
    </div>
    <button type="button" class="pqc-group-tabs__add" aria-label="新增检验组" :disabled="disabled" @click="emit('create')">＋</button>
  </div>
</template>

<script setup lang="ts">
import type { PqcGroupFillState } from './frontlinePqcGroups'

defineProps<{
  groups: { groupNo: number; hasSubmission: boolean; fillState: PqcGroupFillState }[]
  selectedGroupNo?: number
  disabled: boolean
}>()
const emit = defineEmits<{
  (event: 'select', groupNo: number): void
  (event: 'delete', groupNo: number): void
  (event: 'create'): void
}>()
</script>

<style scoped lang="scss">
.pqc-group-tabs { display: flex; gap: 12px; min-width: 0; }
.pqc-group-tabs__list { display: flex; gap: 10px; flex: 1; overflow-x: auto; min-width: 0; padding: 4px; }
.pqc-group-tabs__item { display: flex; flex-shrink: 0; border: 2px solid var(--frontline-dark); border-radius: 12px; background: var(--frontline-dark); }
.pqc-group-tabs button { min-height: 52px; border: 0; background: transparent; color: var(--frontline-ink); font: inherit; font-size: 24px; cursor: pointer; border-radius: 10px; padding: 4px 14px; }
.pqc-group-tabs__item button { color: #fff; }
.pqc-group-tabs__item.active { border-color: #86c8ad; }
.pqc-group-tabs__item [data-fill-state='complete'] { color: #70dba8; }
.pqc-group-tabs__item [data-fill-state='partial'] { color: #ffd666; }
.pqc-group-tabs .pqc-group-tabs__delete { font-size: 28px; padding: 4px 10px; }
.pqc-group-tabs .pqc-group-tabs__add { flex-shrink: 0; width: 52px; height: 52px; border: 2px solid #128260; border-radius: 50%; margin: 4px 0; padding: 0; background: #128260; color: #fff; font-size: 32px; font-weight: 700; line-height: 1; }
.pqc-group-tabs .pqc-group-tabs__add:hover:not(:disabled) { background: #0e684d; border-color: #0e684d; }
.pqc-group-tabs button:disabled { opacity: 0.45; cursor: not-allowed; }
.pqc-group-tabs button:focus-visible { outline: 4px solid #86c8ad; outline-offset: 2px; }
</style>
