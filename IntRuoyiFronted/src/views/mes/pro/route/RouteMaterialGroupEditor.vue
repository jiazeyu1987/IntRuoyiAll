<template>
  <div class="material-groups" :data-material-groups="label">
    <el-button v-if="!groups" link type="primary" :disabled="disabled || !options.length" @click="start">
      设置{{ label }}分组
    </el-button>
    <template v-else>
      <div class="group-actions">
        <strong>{{ label }}分组</strong>
        <el-button link type="primary" :disabled="disabled" @click="add">新增组</el-button>
        <el-button link :disabled="disabled" @click="emit('change', undefined)">取消分组，全部必需</el-button>
      </div>
      <span>各组都要满足。每种物料只能属于一组，加入订单后锁定结果。</span>
      <span v-if="unassigned.length" class="unassigned">待分组：{{ unassigned.join('、') }}</span>
      <div v-for="(group, index) in groups" :key="index" class="group">
        <div class="group-actions">
          <strong>第 {{ index + 1 }} 组</strong>
          <el-select
            :aria-label="`${label}第${index + 1}组规则`"
            :model-value="group.mode"
            :disabled="disabled"
            @change="changeMode(index, $event)"
          >
            <el-option label="全部必需" value="ALL" />
            <el-option label="任选一种（组长选择）" value="ANY" />
            <el-option label="按订单用料清单" value="ORDER_LIST" />
            <el-option label="按明确型号匹配" value="MODEL" />
          </el-select>
          <el-button v-if="groups.length > 1" link :disabled="disabled" @click="remove(index)">删除组</el-button>
        </div>
        <span>{{ hints[group.mode] }}</span>
        <el-select
          multiple filterable
          :aria-label="`${label}第${index + 1}组物料`"
          :model-value="group.materialIds"
          :disabled="disabled"
          placeholder="选择本组物料"
          @change="update(index, setGroupMembers(group, $event))"
        >
          <el-option
            v-for="item in options" :key="item.id" :value="item.id" :label="item.label"
            :disabled="groups.some((other, i) => i !== index && other.materialIds.includes(item.id))"
          />
        </el-select>
        <template v-if="group.mode === 'MODEL'">
          <label v-for="id in group.materialIds" :key="id">
            {{ options.find((item) => item.id === String(id))?.label }}
            <el-input
              placeholder="填写工单上的完整规格型号" :disabled="disabled"
              :model-value="group.modelByMaterialId?.[String(id)]"
              @input="update(index, { ...group, modelByMaterialId: { ...group.modelByMaterialId, [String(id)]: $event } })"
            />
          </label>
        </template>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { RouteMaterialGroup } from '@/api/mes/pro/route/flowconfig'
import { setGroupMembers } from './routeMaterialGroups'

const props = defineProps<{
  label: string
  groups?: RouteMaterialGroup[]
  options: { id: string; label: string }[]
  disabled: boolean
  legacyMode?: 'ALL' | 'ANY'
}>()
const emit = defineEmits<{ change: [groups: RouteMaterialGroup[] | undefined] }>()
const hints = {
  ALL: '本组每种物料都必需。',
  ANY: '组长加入订单时，必须从本组选择一种物料。',
  ORDER_LIST: '可配置一种或多种候选物料。正式生产用料清单须按编码精确匹配其中一种，且应发量大于零，否则不能加入订单。',
  MODEL: '工单规格型号须与本组一项完整匹配，不能重复。'
}
const unassigned = computed(() => props.options
  .filter((option) => !props.groups?.some((group) => group.materialIds.includes(option.id)))
  .map((option) => option.label))
const start = () => emit('change', [{
  mode: props.legacyMode === 'ANY' ? 'ORDER_LIST' : 'ALL',
  materialIds: props.options.map((item) => item.id)
}])
const add = () => emit('change', [...props.groups!, { mode: 'ALL', materialIds: [] }])
const remove = (index: number) => emit('change', props.groups!.filter((_, i) => i !== index))
const update = (index: number, next: RouteMaterialGroup) =>
  emit('change', props.groups!.map((group, i) => i === index ? next : group))
const changeMode = (index: number, mode: RouteMaterialGroup['mode']) => {
  const group = props.groups![index]
  update(index, setGroupMembers({ ...group, mode }, group.materialIds.map(String)))
}
</script>

<style scoped>
.material-groups, .group { display: grid; gap: 8px; min-width: 0; font-size: 13px; }
.group { padding: 10px; border: 1px solid var(--el-border-color); border-radius: 5px; }
.group-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.group-actions .el-select { flex: 1; min-width: 170px; }
.group-actions .el-button { margin: 0; }
.unassigned { color: var(--el-color-warning-dark-2); }
</style>
