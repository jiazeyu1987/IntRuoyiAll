<template>
  <section class="internal-process-mapping">
    <strong>内部工序映射</strong>
    <template v-if="readOnly">
      <span v-if="!modelValue">未配置</span>
      <span v-else-if="modelValue.mode === 'TIME'">不报工（计时）</span>
      <template v-else>
        <span>计件报工</span>
        <ol>
          <li v-for="(name, index) in modelValue.names" :key="index">{{ name }}</li>
        </ol>
      </template>
    </template>
    <template v-else>
      <el-select
        aria-label="内部报工方式"
        :model-value="modelValue?.mode ?? 'UNSET'"
        :disabled="disabled"
        @change="changeMode"
      >
        <el-option label="未配置" value="UNSET" />
        <el-option label="不报工（计时）" value="TIME" />
        <el-option label="计件报工" value="PIECE" />
      </el-select>
      <template v-if="modelValue?.mode === 'PIECE'">
        <div v-for="(name, index) in modelValue.names" :key="index" class="mapping-row">
          <span>{{ index + 1 }}</span>
          <el-input
            :model-value="name"
            :disabled="disabled"
            :aria-label="`内部工序名称 ${index + 1}`"
            placeholder="内部工序名称"
            @update:model-value="setName(index, $event)"
          />
          <el-button link type="danger" :disabled="disabled" @click="setName(index)">
            删除
          </el-button>
        </div>
        <el-button link type="primary" :disabled="disabled" @click="setName(modelValue.names.length, '')">
          ＋ 添加内部工序
        </el-button>
      </template>
    </template>
  </section>
</template>

<script setup lang="ts">
import type { InternalProcessMapping } from '@/api/mes/pro/route'

const props = defineProps<{
  modelValue?: InternalProcessMapping
  readOnly: boolean
  disabled: boolean
}>()
const emit = defineEmits<{ 'update:modelValue': [value: InternalProcessMapping | undefined] }>()

const changeMode = (mode: InternalProcessMapping['mode'] | 'UNSET') => {
  if (props.readOnly || props.disabled || mode === props.modelValue?.mode) return
  if (mode === 'UNSET') emit('update:modelValue', undefined)
  if (mode === 'TIME') emit('update:modelValue', { mode })
  if (mode === 'PIECE') emit('update:modelValue', { mode, names: [''] })
}

const setName = (index: number, value?: string) => {
  if (props.readOnly || props.disabled || props.modelValue?.mode !== 'PIECE') return
  const names = [...props.modelValue.names]
  if (value === undefined) names.splice(index, 1)
  else names[index] = value
  emit('update:modelValue', { mode: 'PIECE', names })
}
</script>

<style scoped>
.internal-process-mapping {
  display: grid;
  gap: 8px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
  overflow-wrap: anywhere;
}

.mapping-row {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 8px;
  align-items: center;
}

ol {
  margin: 0;
  padding-left: 1.5em;
}
</style>
