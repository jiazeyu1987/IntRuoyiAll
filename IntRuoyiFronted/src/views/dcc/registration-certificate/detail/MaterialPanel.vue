<template>
  <div class="navbox ops">
    <template v-if="!focus">
      <button v-for="item in scopes" :key="item.value" type="button" :class="{ chosen: scope === item.value }" @click="scope = item.value">{{ item.label }}</button>
    </template>
    <template v-else><button type="button" class="link" @click="emit('clear')">返回全部记录</button><strong>{{ focused ? entryTitle(focused) : '本次材料' }}</strong></template>
    <input id="fq" v-model="keyword" aria-label="搜索材料" :placeholder="facts.certificateType === 'FDA' ? '搜索文件、日期或 K 号' : '搜索文件或日期'" />
    <select v-if="!focus && scope !== 'current' && numbers.length" v-model="kpNumber" aria-label="K 号"><option value="">全部 K 号</option><option v-for="n in numbers" :key="n">{{ n }}</option></select>
    <select id="cat" v-model="category" aria-label="材料分类"><option value="">全部材料分类</option><option v-for="n in labels" :key="n">{{ n }}</option></select>
    <button type="button" class="link" @click="clearFilters">重置</button>
  </div>
  <div v-if="requestPicker" class="mb-12px"><slot name="access"></slot></div>
  <div class="scroll material-scroll" data-testid="registration-certificate-material-scroll">
    <div v-if="mergeSelection" class="note row merge">
      <strong>K 号 {{ mergeSelection.kpNumber || '—' }}</strong>
      <button type="button" class="primary" :disabled="!!mergeReason || !!busy" @click="merge">合并 PDF 下载</button>
      <span>{{ mergeReason || '按所选快照合并全部三类文件，筛选不影响下载内容。' }}</span>
    </div>
    <div v-for="(msg,n) in notices" :key="n" class="note warning">{{ msg }}</div>
    <template v-if="!focus && scope === 'current'">
      <section v-if="currentRows.length" class="panel">
        <div class="panelhead"><strong>{{ pending ? '待生效材料' : historical ? '当时适用材料' : '当前适用材料' }}</strong><span>{{ currentRows.length }} 份</span></div>
        <MaterialRows
v-bind="rowProps" :rows="currentRows" :historical="historical"
          @preview="preview($event, currentRows)" @download="emit('download', $event)" />
      </section>
      <div v-else class="empty">没有符合条件的适用材料。</div>
    </template>
    <template v-else>
      <div v-if="!isFiling(facts) && !focus && scope === 'history' && !sourceAvailable" class="note warning">当前档案未返回可查看的延续原证。旧证材料需有对应的查看权限。</div>
      <div v-if="!groups.length" class="empty">{{ keyword || category || kpNumber ? '没有符合筛选条件的材料' : scope === 'history' && !focus ? '当前可见范围内暂无历史材料' : '本次没有符合条件的材料' }}</div>
      <section v-for="group in groups" :key="group.entry.key" class="panel">
        <div class="panelhead"><strong>{{ entryTitle(group.entry) }}</strong><span>{{ materialCountText(group.rows) }}</span><template v-if="group.entry.archive.version.status === 'PENDING_EFFECTIVE'"><span class="mtag">待生效</span></template>
          <button v-if="!focus" type="button" class="link" @click="emit('focus', group.entry.key)">本次处理详情</button>
          <span v-if="sharedSnapshot(group.entry)">本次未生成独立字段快照</span>
          <button v-else-if="group.entry.operation !== 'support'" type="button" class="link" @click="emit('select', group.entry.archive.version.id, group.entry.snapshot.id)">查看当时详情</button>
        </div>
        <MaterialRows :rows="primaryRows(group.rows)" batch :historical="historical" v-bind="rowProps" @preview="preview($event, group.rows)" @download="emit('download', $event)" />
        <details v-if="priorRows(group.rows).length" :open="!!(keyword || category || !primaryRows(group.rows).length)">
          <summary class="note">原材料及处理结果 · {{ materialCountText(priorRows(group.rows)) }}</summary>
          <MaterialRows :rows="priorRows(group.rows)" batch :historical="historical" v-bind="rowProps" @preview="preview($event, group.rows)" @download="emit('download', $event)" />
        </details>
      </section>
    </template>
    <slot v-if="!requestPicker" name="access"></slot>
  </div>
</template>
<script setup lang="ts">
import type { RequestPicker } from '../download/types'
import { computed, ref, watch } from 'vue'
import type { ArchiveSnapshot, Id, RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { isFiling, is510k, type CertificateFacts } from '../shared/facts'
import { beforeActivation, materialCountText, filterGroups, operationLabel, same, selectionFor, selectionProblems, sharedSnapshot, type Entry, type Material, type MaterialView, type Scope } from './materials'
import MaterialRows from './MaterialRows.vue'

const props = defineProps<{
  requestPicker?: RequestPicker
  view: MaterialView; archive: RegistrationArchive; snapshot: ArchiveSnapshot; facts: CertificateFacts
  focus: string; sourceAvailable: boolean; historical: boolean; busy: string; authorized: Set<string>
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
const rowProps = computed(() => ({ busy: props.busy, authorized: props.authorized, requestPicker: props.requestPicker }))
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
  const problems = selectionProblems(selected, (focused.value?.facts ?? props.facts).kpNumber)
  if (problems.length) return problems.join('；')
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
const scopes = computed<{ value: Scope; label: string }[]>(() => {
  const items: { value: Scope; label: string }[] = [
    { value: 'current', label: pending.value ? '待生效材料' : props.historical ? '当时适用' : '当前适用' },
    { value: 'initial', label: '新建' },
    { value: 'modification', label: '管理员修改' },
    { value: 'change', label: '变更' }
  ]
  if (!isFiling(props.facts) && props.facts.certificateType !== 'FDA') items.push({ value: 'renewal', label: '延续' })
  return [...items, { value: 'history', label: '历史材料' }]
})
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
