<template>
  <div class="input-loss">
    <section :aria-label="internalReporting ? '配件损耗数量' : '输入物料损耗数量'" class="materials">
      <div class="heading" aria-hidden="true">
        <span>{{ internalReporting ? '配件名称' : '输入物料' }}</span>
        <span>损耗数量</span>
      </div>
      <div v-for="m in materials" :key="m.materialId" class="material-row"
        :class="{ active: quantity(m) > 0 }">
        <span class="name" :title="[m.materialCode, m.materialSpecification].filter(Boolean).join(' / ')">
          {{ m.materialName }}
        </span>
        <button type="button" :aria-label="m.materialName + '减少'"
          :disabled="!(quantity(m) > 0)" @click="adjust(m, -1)">−</button>
        <input :value="quantity(m)" type="number" min="0" step="any" :disabled="!reasons.length"
          @input="setQuantity(m, Number(($event.target as HTMLInputElement).value))"
          :aria-label="m.materialName + '损耗数量'" />
        <button type="button" :aria-label="m.materialName + '增加'" :disabled="!reasons.length"
          @click="adjust(m, 1)">+</button>
        <span>{{ inputLossUnit(m) }}</span>
      </div>
    </section>
    <div v-if="canFillSets" class="line kit">
      <input v-model.number="sets" type="number" min="1" step="1" aria-label="整套损耗数量" />
      <span>套</span>
      <button type="button" :disabled="!validSets || !reasons.length" @click="fillSets">按套填入</button>
      <small v-if="!validSets" class="issue">套数必须是正整数</small>
    </div>
    <section class="reasons" :aria-label="internalReporting ? '配件损耗原因' : '输入损耗原因'">
      <strong v-if="!internalReporting">本次配件损耗原因（可多选）</strong>
      <strong v-else>损耗原因{{ reasons.length > 1 ? '（可多选）' : '' }}</strong>
      <div class="options">
        <label v-for="r in reasons" :key="r.reasonId" :class="{ checked: reasonIds.includes(String(r.reasonId)) }">
          <input type="checkbox" :checked="reasonIds.includes(String(r.reasonId))"
            @change="chooseReason(String(r.reasonId), $event)" />
          {{ r.label }}
        </label>
      </div>
      <small v-if="!reasons.length" class="issue">当前工序未配置损耗原因</small>
    </section>
    <small v-if="invalidCount" class="issue">损耗数量不能为负数</small>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { FrontlineRuntimeMaterialVO } from '@/api/mes/pro/feedback'
import { expandInputLosses, inputLossUnit, toggleInputLossReason, type InputLossDraft } from './inputLoss'

type LossReason = { reasonId: number | string; label: string }
const props = defineProps<{
  internalReporting?: boolean
  materials: FrontlineRuntimeMaterialVO[]
  reasons: LossReason[]
}>()
const rows = defineModel<InputLossDraft[]>('rows', { required: true })
const reasonIds = defineModel<string[]>('reasonIds', { required: true })
const sets = ref(1)
const current = computed(() => new Map(rows.value.map(r => [r.materialId, r])))
const invalidCount = computed(() => rows.value.some(row => row.quantity < 0))
const quantity = (m: FrontlineRuntimeMaterialVO) => current.value.get(String(m.materialId))?.quantity ?? 0

const setQuantity = (m: FrontlineRuntimeMaterialVO, value: number) => {
  const row = current.value.get(String(m.materialId))
  if (value === 0) {
    if (row) rows.value = rows.value.filter(item => item !== row)
  } else if (row) {
    row.quantity = value
  } else {
    rows.value = [...rows.value, ...expandInputLosses([m], false, value)]
  }
}
const adjust = (m: FrontlineRuntimeMaterialVO, delta: number) => {
  setQuantity(m, Math.max(0, Number((quantity(m) + delta).toFixed(12))))
}
const chooseReason = (id: string, event: Event) => {
  const next = toggleInputLossReason(reasonIds.value, id)
  const checkbox = event.target as HTMLInputElement
  checkbox.checked = next.includes(id)
  reasonIds.value = next
}

const canFillSets = computed(() => !current.value.size && props.materials.length > 1 &&
  props.materials.every(m => Number(m.bomQuantity) > 0))
const validSets = computed(() => Number.isSafeInteger(sets.value) && sets.value > 0)
const fillSets = () => {
  if (!canFillSets.value || !validSets.value || !props.reasons.length) return
  rows.value = expandInputLosses(props.materials, true, sets.value)
  sets.value = 1
}
const reset = () => {
  sets.value = 1
}
defineExpose({ reset })
</script>

<style scoped>
.input-loss, .materials, .reasons {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  align-content: start;
  gap: 7px;
}
.input-loss { overflow: auto; min-height: 0; gap: 10px; font-size: 16px; }
.line, .options { display: flex; gap: 8px; align-items: center; }
.line { justify-content: space-between; }
input, button { min-width: 0; border: 1px solid #b7cdc6; border-radius: 7px; padding: 7px; background: white; font: inherit; }
input[type=number] { appearance: textfield; font-weight: 600; text-align: center; }
input[type=number]::-webkit-inner-spin-button { appearance: none; }
.line input[type=number] { width: 24%; }
button { color: #04765d; cursor: pointer; }
button:disabled { opacity: .45; cursor: not-allowed; }
.heading, .material-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 42px 76px 42px 32px;
  align-items: center;
  gap: 7px;
  min-height: 46px;
  padding: 4px 8px;
  border-radius: 9px;
}
.heading { min-height: 38px; background: #edf4f6; color: #4c5a60; font-weight: 700; }
.heading span:last-child { grid-column: 2 / 5; text-align: center; }
.material-row { border: 1px solid var(--frontline-line); background: #f8faf8; }
.name { font-size: 18px; overflow-wrap: anywhere; }
.material-row button, .material-row input { height: 36px; padding: 0; font-size: 20px; }
.line.kit { justify-content: flex-start; }
.options { flex-wrap: wrap; }
.options label { display: flex; align-items: center; gap: 6px; border: 1px solid var(--frontline-line); border-radius: 8px; padding: 7px 10px; cursor: pointer; }
.options input { margin: 0; width: 21px; height: 21px; accent-color: #087b61; }
.material-row.active, .options .checked { background: #e7f5f1; border-color: #33ac90; }
.issue { color: #b54708; }
</style>
