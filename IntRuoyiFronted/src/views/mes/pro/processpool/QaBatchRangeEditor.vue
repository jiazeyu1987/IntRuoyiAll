<template>
  <el-card shadow="never" v-loading="loading">
    <template #header>
      <div class="range-header">
        <strong>批量操作的检验范围</strong>
        <el-button type="primary" plain :disabled="readonly || !steps.length || !!error || !!product.issue"
          @click="ranges = [...ranges, { name: '', mode: 'ONLY' }]">新增范围</el-button>
      </div>
    </template>
    <p>按检验填写页的工序顺序分段，每道工序只能归入一个范围。保存草稿并发布后生效，不分段时可整单操作。</p>
    <el-alert v-if="error || product.issue" type="error" :closable="false" :title="error || product.issue" />
    <template v-else-if="!loading">
      <el-empty v-if="!ranges.length" description="未分段。点击“新增范围”设置分工。" :image-size="64" />
      <el-form v-else :disabled="readonly">
        <div v-for="(rule, i) in ranges" :key="i" class="range-row">
          <div class="range-fields">
            <el-input v-model="rule.name" placeholder="范围名称" :aria-label="`第 ${i + 1} 段名称`" />
            <el-select v-model="rule.mode" aria-label="分段条件" @change="changeMode(i, rule)">
              <el-option v-for="(label, key) in rangeConditions" :key="key" :value="key" :label="label" />
            </el-select>
            <div class="range-targets">
              <el-select v-if="rule.mode === 'CUSTOM'" v-model="rule.processKeys" filterable multiple
                placeholder="选择一道或多道工序" aria-label="自选工序">
                <el-option v-for="step in steps" :key="step.key" :label="step.name" :value="step.key" />
              </el-select>
              <template v-else>
                <el-select v-model="rule.startKey" filterable placeholder="选择工序" aria-label="指定工序">
                  <el-option v-for="step in steps" :key="step.key" :label="step.name" :value="step.key" />
                </el-select>
                <template v-if="rule.mode === 'BETWEEN'">
                  <el-checkbox v-model="rule.includeStart">含起点</el-checkbox>
                  <el-select v-model="rule.endKey" filterable placeholder="结束工序" aria-label="结束工序">
                    <el-option v-for="step in steps" :key="step.key" :label="step.name" :value="step.key" />
                  </el-select>
                  <el-checkbox v-model="rule.includeEnd">含终点</el-checkbox>
                </template>
              </template>
            </div>
            <el-button link type="danger" @click="ranges.splice(i, 1)">删除</el-button>
          </div>
          <div class="range-preview">包含：{{ preview.members[i] || '未选择工序' }}</div>
        </div>
      </el-form>
      <el-alert v-if="preview.issues.length" type="warning" :closable="false" :title="preview.issues.join('；')" />
    </template>
  </el-card>
</template>

<script setup lang="ts">
import { QcTemplateApi, type QaBatchRange } from '@/api/mes/qc/template'
import { commonPqcDisplayName } from '@/api/mes/pro/feedback/pqcProjection'
import { previewBatchRanges, rangeConditions, type QaRangeStep } from './qaBatchRanges'

const ranges = defineModel<QaBatchRange[]>({ required: true })
const props = defineProps<{
  productProcesses: () => { code: string; name: string }[]
  commonVersionIds: (number | undefined)[]
  readonly: boolean
}>()
const changeMode = (i: number, rule: QaBatchRange) => {
  const { name, mode, startKey } = rule
  ranges.value[i] = mode === 'CUSTOM' ? { name, mode, processKeys: [] }
    : mode === 'BETWEEN' ? { name, mode, startKey, includeStart: true, includeEnd: true }
    : { name, mode, startKey }
}
const error = ref('')
const loading = ref(false)
const common = ref<QaRangeStep[]>([])
watch(() => JSON.stringify(props.commonVersionIds), async (_, __, onCleanup) => {
  let current = true
  onCleanup(() => { current = false })
  loading.value = true
  error.value = ''
  common.value = []
  try {
    const versions = await Promise.all(props.commonVersionIds.map(async id => {
      if (!id) throw new Error('请先在“关联”中选择通用规程版本或删除空白行')
      const snapshot = await QcTemplateApi.getCommonRegulationPublishedVersion(id)
      if (String(snapshot.publishedVersionId) !== String(id) || !snapshot.processes.length) {
        throw new Error('通用规程版本不匹配或缺少工序')
      }
      return snapshot.processes.map(process => {
        if (!process.qaProcessId) throw new Error('通用规程缺少工序编号')
        const name = commonPqcDisplayName(process.processName)
        return { key: `C:${id}:${process.processCode.trim()}`, name, id: process.qaProcessId,
          rank: name === '小包装' ? 1 : name === '中大包装' ? 2 : 3 }
      })
    }))
    if (current) common.value = versions.flat().sort((a, b) => a.rank - b.rank || (a.rank === 3 ? 0 : a.id - b.id))
  } catch (e) {
    if (current) error.value = e instanceof Error ? e.message : String(e)
  } finally {
    if (current) loading.value = false
  }
}, { immediate: true })
const product = computed(() => {
  try {
    return { steps: props.productProcesses().map(p => ({ key: `P:${p.code}`, name: p.name })), issue: '' }
  } catch (e) {
    return { steps: [], issue: e instanceof Error ? e.message : String(e) }
  }
})
const steps = computed(() => [...product.value.steps, ...common.value]
  .map((step, i) => ({ key: step.key, name: `${i + 1}. ${step.name}` })))
const preview = computed(() => previewBatchRanges(ranges.value, steps.value))
</script>

<style scoped>
.range-header, .range-targets { display: flex; align-items: center; gap: 12px; }
.range-header { justify-content: space-between; }
.range-row { padding: 14px 0; border-top: 1px solid var(--el-border-color-lighter); }
.range-fields { display: grid; grid-template-columns: minmax(130px, 1fr) 210px minmax(260px, 3fr) auto; gap: 12px; }
.range-targets { flex-wrap: wrap; }
.range-targets .el-select { flex: 1; min-width: 150px; }
.range-preview, p { margin: 8px 0; color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.6; }
@media (max-width: 980px) { .range-fields { grid-template-columns: 1fr; } }
</style>
