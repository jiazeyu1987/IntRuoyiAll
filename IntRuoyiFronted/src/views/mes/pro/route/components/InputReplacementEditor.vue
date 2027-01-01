<template>
  <section class="replacement-editor" v-if="rows.length || (!disabled && options.length)">
    <div class="flex flex-wrap items-center justify-between">
      <strong>工艺物料映射总开关</strong>
      <el-switch aria-label="工艺物料映射总开关" :model-value="enabled" :disabled="disabled"
        inline-prompt active-text="开" inactive-text="关" @change="emit('update:enabled', $event === true)" />
    </div>
    <p>{{ enabled ? '本工艺只使用已启用的组。' : '本工艺所有工序都不使用映射，保留各组设置。' }}发布后仅影响新加入的活跃订单。</p>
    <div class="flex flex-wrap items-center justify-between">
      <strong>本工序物料替换</strong>
      <el-button v-if="!disabled" link type="primary" @click="add">添加替换关系</el-button>
    </div>
    <p v-if="rows.length">
      同一产品的一件组合料可同时对应多个原物料。配套使用的物料逐行添加，方案名填相同或都留空。任选方案请分别命名。
    </p>
    <div v-for="(row, index) in rows" :key="index" class="replacement-line">
      <div class="flex flex-wrap items-center justify-between">
        <strong>第 {{ switches[index].number }} 组{{ switches[index].members.length > 1 ? ' · 配套物料一起启停' : '' }}</strong>
        <el-switch v-if="switches[index].first === index" :aria-label="'第 ' + switches[index].number + ' 组物料映射'"
          :model-value="row.enabled !== false" :disabled="disabled" inline-prompt active-text="启用" inactive-text="停用"
          @change="change(index, { enabled: $event === true })" />
        <span v-else>{{ row.enabled === false ? '已停用' : '已启用' }}</span>
      </div>
      <label>适用产品
        <el-select class="replacement-code" filterable remote :remote-method="search" :disabled="disabled" :model-value="row.productCode"
          placeholder="查找产品编码或名称" @change="change(index, { productCode: $event })">
          <el-option v-for="item in choices" :key="item.code" :value="item.code" :label="item.code + ' ' + item.name" />
        </el-select>
      </label>
      <label>原输入物料
        <el-select multiple filterable :disabled="disabled" :model-value="row.inputIds"
          placeholder="选择本工序的输入" @change="change(index, { inputIds: $event })">
          <el-option v-for="input in options" :key="input.id" :value="input.id" :label="input.label" />
        </el-select>
      </label>
      <label v-for="id in row.inputIds" :key="id">
        注册要求 · {{ options.find(item => item.id === id)?.label }}
        <el-input :model-value="row.registrationRequirements?.[id]" :disabled="disabled"
          placeholder="可选，填写文件中的零件要求或材质"
          @update:model-value="change(index, { registrationRequirements: { ...row.registrationRequirements, [id]: $event } })" />
      </label>
      <label>实际物料
        <el-select class="replacement-code" filterable remote :remote-method="search" :disabled="disabled" :model-value="row.materialCode"
          placeholder="查找实际物料编码或名称" @change="change(index, { materialCode: $event })">
          <el-option v-for="item in choices" :key="item.code" :value="item.code" :label="item.code + ' ' + item.name" />
        </el-select>
      </label>
      <label>方案名
        <el-input :model-value="row.plan" :disabled="disabled" placeholder="可选"
          @update:model-value="change(index, { plan: $event })" />
      </label>
      <div class="replacement-quantity">
        <label>每套用量
          <el-input-number :model-value="row.quantity" :disabled="disabled" :controls="false"
            placeholder="可选" @update:model-value="change(index, { quantity: $event })" />
        </label>
        <label>单位
          <el-input :model-value="row.unit" :disabled="disabled" @update:model-value="change(index, { unit: $event })" />
        </label>
        <el-button v-if="!disabled" link type="danger" @click="emit('change', rows.filter((_, i) => i !== index))">删除</el-button>
      </div>
    </div>
    <div v-if="enabled && rows.some(row => row.enabled !== false) && canPreview" class="replacement-preview">
      <div class="grid gap-2">
        <el-input v-model="orderCode" placeholder="生产工单编号" clearable />
        <el-button :disabled="!orderCode.trim()" :loading="loading" @click="previewOrder">预览本工序</el-button>
      </div>
      <template v-if="result">
        <p>产品 {{ result.productCode }} · 仅核对已同步单据，不写入工单。共用分录只计一次。</p>
        <div v-for="warning in result.warnings" :key="warning">{{ warning }}</div>
        <div v-for="input in result.inputs" :key="input.inputId" class="preview-input">
          <strong>{{ options.find(item => item.id === input.inputId)?.label }}</strong>
          <div v-for="value in input.evidence.registrationRequirements" :key="value">注册要求 · {{ value }}</div>
          <div v-for="demand in input.demands" :key="demand.billNo + '/' + demand.entryId">
            应发 {{ demand.code }} · {{ demand.quantity ?? '待核对' }} {{ demand.unit }} · {{ demand.billNo }}
          </div>
          <div v-if="!input.demands.length">用料清单未匹配</div>
          <div v-if="input.evidence.warning">{{ input.evidence.warning }}</div>
          <div v-if="input.evidence.materials.length">
            领料 {{ replacementQuantity({ replacements: input.evidence.materials, sourceMatchWarning: input.evidence.warning }) }}
          </div>
          <template v-for="part in input.evidence.materials" :key="part.materialCode">
            <div v-for="line in part.picks" :key="line.documentId + '/' + line.lineKey">
              {{ part.materialCode }} · 原批号 {{ line.lotNumber || '缺少批号' }} · {{ line.quantity }} {{ line.unit }} · {{ line.billNo }}
              <div v-if="line.mappedLotNumber">映射批号 {{ line.mappedLotNumber }}</div>
            </div>
          </template>
          <div v-for="line in input.evidence.supplements" :key="line.itemId">
            补料 {{ line.materialCode }} · {{ supplementStatus(line.documentStatus) }} · 原批号 {{ line.lot || '缺少补料批号' }} · {{ line.quantity }} · {{ line.billNo }}
            <div v-if="line.mappedLotNumber">映射批号 {{ line.mappedLotNumber }}</div>
          </div>
          <div v-if="!input.evidence.supplements.length">无对应补料</div>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { replacementGroups, updateReplacement } from './replacementGroups'
import { checkPermi } from '@/utils/permission'
import { replacementQuantity, supplementStatus } from '../../processpool/components/replacementTrace'
import { MdItemApi, type MdItemVO } from '@/api/mes/md/item'
import type { InputReplacement, InputReplacementPreview, RouteMaterialGroup } from '@/api/mes/pro/route/flowconfig'

const props = defineProps<{
  enabled: boolean
  rows: InputReplacement[]
  groups?: RouteMaterialGroup[]
  options: { id: string; label: string }[]
  disabled: boolean
  preview: (orderCode: string) => Promise<InputReplacementPreview>
}>()
const emit = defineEmits<{ change: [rows: InputReplacement[]]; 'update:enabled': [enabled: boolean] }>()
const switches = computed(() => replacementGroups(props.rows))
const canPreview = [
  'mes:pro-route:batch-record-config:query', 'mes:pro-work-order:query', 'erp:production-material-list:query',
  'erp:production-pick-list:query', 'erp:production-replenishment-list:query'
].every(permission => checkPermi([permission]))
const orderCode = ref('')
const result = ref<InputReplacementPreview>()
const loading = ref(false)
let revision = 0
watch([orderCode, () => props.rows, () => props.groups, () => props.enabled], () => {
  revision++
  result.value = undefined
}, { deep: true })
const previewOrder = async () => {
  const current = revision
  loading.value = true
  result.value = undefined
  try {
    const response = await props.preview(orderCode.value.trim())
    if (current === revision) result.value = response
  } finally {
    loading.value = false
  }
}

const choices = ref<MdItemVO[]>([])
let requestId = 0
const search = async (text: string) => {
  const id = ++requestId
  const query = text.trim()
  const pages = await Promise.all((query ? [{ code: query }, { name: query }] : [{}])
    .map(filter => MdItemApi.getItemPage({ ...filter, pageNo: 1, pageSize: 50 })))
  if (id !== requestId) return
  const found: MdItemVO[] = pages.flatMap(page => page.list)
  choices.value = [...new Map(found.map(item => [item.code, item])).values()]
}
const add = () => emit('change', [...props.rows, { productCode: '', inputIds: [], materialCode: '' }])
const change = (index: number, changes: Partial<InputReplacement>) =>
  emit('change', updateReplacement(props.rows, index, changes))
</script>

<style scoped>
.replacement-editor { width: 100%; padding: 8px 0; }
.replacement-editor p { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
.replacement-line { display: grid; gap: 8px; margin-top: 10px; padding: 10px; background: var(--el-fill-color-lighter); }
.replacement-line label { display: grid; gap: 3px; min-width: 0; font-size: 12px; }
.replacement-code :deep(.el-select__selection) { display: grid; grid-template-columns: minmax(0, 1fr); }
.replacement-code :deep(.el-select__selected-item) { grid-area: 1 / 1; min-width: 0; }
.replacement-code :deep(.el-select__placeholder) { position: static; transform: none; }
.replacement-code :deep(.el-select__placeholder),
.replacement-line :deep(.el-select__tags-text) { font-size: 12px; white-space: normal; overflow-wrap: anywhere; }
.replacement-line :deep(.el-select__selection .el-tag) { height: auto; padding-block: 3px; line-height: 1.4; }
.replacement-quantity { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 8px; }
.replacement-quantity .el-button { grid-column: 1 / -1; justify-self: end; }
.replacement-line :deep(.el-input-number) { width: 100%; }
.replacement-preview { margin-top: 12px; font-size: 12px; line-height: 1.65; overflow-wrap: anywhere; }
.preview-input { border-top: 1px solid var(--el-border-color); padding: 8px 0; }
</style>
