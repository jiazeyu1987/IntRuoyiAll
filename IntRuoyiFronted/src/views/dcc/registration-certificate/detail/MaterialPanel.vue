<template>
  <div class="material-panel">
    <div v-if="focus" class="toolbar">
      <el-button text type="primary" @click="emit('clear')">返回全部记录</el-button>
      <strong>{{ focused ? entryTitle(focused) : '本次材料' }}</strong>
    </div>
    <el-radio-group v-else v-model="scope" class="filters">
      <el-radio-button value="current">{{ pending ? '待生效材料' : historical ? '当时适用' : '当前适用' }}</el-radio-button>
      <el-radio-button value="initial">新建</el-radio-button>
      <el-radio-button value="change">变更</el-radio-button>
      <el-radio-button v-if="facts.certificateType !== 'FDA'" value="renewal">延续</el-radio-button>
      <el-radio-button value="history">历史材料</el-radio-button>
    </el-radio-group>
    <div class="toolbar">
      <el-input v-model="keyword" clearable :placeholder="facts.certificateType === 'FDA' ? '搜索文件名、日期或 K 号' : '搜索文件名或日期'" />
      <el-select v-if="!focus && scope !== 'current' && numbers.length" v-model="kpNumber" clearable placeholder="全部 K 号">
        <el-option v-for="number in numbers" :key="number" :value="number" :label="number" />
      </el-select>
      <el-select v-model="category" clearable placeholder="全部分类">
        <el-option v-for="label in labels" :key="label" :value="label" :label="label" />
      </el-select>
      <el-button @click="clearFilters">重置</el-button>
    </div>
    <div v-if="mergeSelection" class="merge">
      <strong>K 号 {{ mergeSelection.kpNumber || '—' }}</strong>
      <el-button type="primary" plain :disabled="!!mergeReason || !!busy" :loading="busy === 'merged'"
        @click="merge">合并 PDF 下载</el-button>
      <span>{{ mergeReason || '按所选快照合并全部三类文件，筛选不影响下载内容。' }}</span>
    </div>
    <el-alert v-for="(msg,n) in notices" :key="n" type="warning" :closable="false" :title="msg" class="mb-12px" />
    <template v-if="!focus && scope === 'current'">
      <MaterialRows v-if="currentRows.length" v-bind="rowProps" :rows="currentRows"
        @preview="preview($event, currentRows)" @download="emit('download', $event)" />
      <el-empty v-else description="没有符合条件的适用材料" />
    </template>
    <template v-else>
      <el-empty v-if="!groups.length" description="本次没有符合条件的材料" />
      <el-card v-for="group in groups" :key="group.entry.key" shadow="never" class="mb-16px">
        <template #header>
          <div class="toolbar">
            <strong>{{ entryTitle(group.entry) }}</strong>
            <el-tag v-if="group.entry.archive.version.status === 'PENDING_EFFECTIVE'" type="warning">待生效</el-tag>
            <el-button v-if="!focus" link type="primary" @click="emit('focus', group.entry.key)">本次处理详情</el-button>
            <span v-if="sharedSnapshot(group.entry)">本次未生成独立字段快照</span>
            <el-button v-else-if="group.entry.operation !== 'support'" link type="primary"
              @click="emit('select', group.entry.archive.version.id, group.entry.snapshot.id)">查看当时详情</el-button>
          </div>
        </template>
        <MaterialRows v-bind="rowProps" :rows="primaryRows(group.rows)"
          @preview="preview($event, group.rows)" @download="emit('download', $event)" />
        <el-collapse v-if="focus && priorRows(group.rows).length">
          <el-collapse-item title="原材料及处理结果">
            <MaterialRows v-bind="rowProps" :rows="priorRows(group.rows)"
              @preview="preview($event, group.rows)" @download="emit('download', $event)" />
          </el-collapse-item>
        </el-collapse>
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { ArchiveSnapshot, Id, RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { is510k, type CertificateFacts } from '../shared/facts'
import { beforeActivation, filterGroups, operationLabel, same, selectionFor, sharedSnapshot, type Entry, type Material, type MaterialView, type Scope } from './materials'
import MaterialRows from './MaterialRows.vue'

const props = defineProps<{
  view: MaterialView; archive: RegistrationArchive; snapshot: ArchiveSnapshot; facts: CertificateFacts
  focus: string; historical: boolean; busy: string; authorized: Set<string>
}>()
const emit = defineEmits<{
  clear: []; focus: [string]; select: [Id, Id]; preview: [Material, Material[]]; download: [Id]
  merge: [Id, Id, boolean]; resetPreview: []
}>()
const scope = ref<Scope>('current')
const keyword = ref('')
const kpNumber = ref('')
const category = ref('')
const pending = computed(() => beforeActivation(props.archive, props.snapshot))
const rowProps = computed(() => ({ busy: props.busy, authorized: props.authorized }))
const focused = computed(() => props.view.groups.find(g => g.entry.key === props.focus)?.entry)
const mergeArchive = computed(() => focused.value?.archive ?? props.archive)
const mergeSnapshot = computed(() => focused.value?.snapshot ?? props.snapshot)
const mergeSelection = computed(() => {
  if ((!props.focus && scope.value !== 'current') || (props.focus && !focused.value) ||
    !is510k(focused.value?.facts ?? props.facts)) return undefined
  return selectionFor(mergeArchive.value, mergeSnapshot.value.id)
})
const mergeReason = computed(() => {
  const selected = mergeSelection.value
  if (!selected) return ''
  if (mergeArchive.value.version.status === 'PENDING_EFFECTIVE') return '待生效材料不能合并。'
  if (selected.errors.length) return selected.errors.join('；')
  if (selected.parts.length !== 3) return '三类指定材料不完整。'
  if (selected.parts.some(p => !props.authorized.has(String(p.fileId)))) return '需先取得三份文件各自的下载授权。'
  return ''
})
const merge = () => {
  if (!mergeSelection.value || mergeReason.value || props.busy) return
  emit('merge', mergeArchive.value.version.id, mergeSnapshot.value.id,
    props.historical || mergeArchive.value.version.status === 'OLD' || !same(mergeSnapshot.value.id, mergeArchive.value.snapshotId))
}
const notices = computed(() => props.focus || scope.value !== 'current' ? [] : props.view.notices.filter(n => !mergeReason.value.includes(n)))
const clearFilters = () => { keyword.value = ''; category.value = ''; kpNumber.value = ''; emit('resetPreview') }
watch(() => [props.archive.version.id, props.snapshot.id, props.focus], () => { scope.value = 'current'; clearFilters() })
watch(scope, clearFilters)
watch(kpNumber, () => { category.value = ''; emit('resetPreview') })
watch([keyword, category], () => emit('resetPreview'))
const numbers = computed(() => [...new Set(filterGroups(props.view, scope.value, '', '', '')
  .filter(g => is510k(g.entry.facts)).map(g => g.entry.facts.kpNumber as string).filter(Boolean))])
const matched = (q: string, label: string) => filterGroups(props.view, scope.value, props.focus, q, label, kpNumber.value)
const labels = computed(() => [...new Set(matched('', '').flatMap(g => g.rows.map(f => f.label)))])
const groups = computed(() => matched(keyword.value, category.value))
const currentRows = computed(() => {
  const matches = new Set(groups.value.flatMap(g => g.rows.map(r => String(r.id))))
  return props.view.current.filter(r => matches.has(String(r.id)))
})
const entryTitle = (e: Entry) => [operationLabel[e.operation], e.date, e.facts.kpNumber].filter(Boolean).join(' · ')
const previous = (row: Material) => props.focus && ['退出关联', '已替换', '已作废', '历史留档'].includes(row.treatment)
const primaryRows = (rows: Material[]) => rows.filter(r => !previous(r))
const priorRows = (rows: Material[]) => rows.filter(r => previous(r))
const preview = (file: Material, rows: Material[]) => emit('preview', file, rows)
</script>
<style scoped>
.toolbar, .merge { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; }
.toolbar { margin: 0 0 14px; }
.toolbar:last-child { margin: 0; }
.toolbar .el-input { width: min(100%, 320px); }
.toolbar .el-select { width: 240px; }
.filters { margin-bottom: 16px; }
.merge { margin-bottom: 12px; padding: 14px; border-radius: 5px; background: var(--el-color-primary-light-9); }
.merge span { color: var(--el-text-color-regular); }
</style>
