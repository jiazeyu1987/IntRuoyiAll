<template>
  <section class="snapshots panel">
    <div class="panelhead"><strong>字段留档</strong><span>{{ rows.length }} 条</span></div>
    <p class="note">字段留档独立于审批申请，按已授权的业务时点查看。</p>
    <div v-if="!rows.length" class="empty">未返回可查看的字段留档</div>
    <div v-for="row in rows" :key="row.key" class="file">
      <div class="fileline"><strong>{{ row.label }} · {{ dateTime(row.snapshot.recordedAt, '未记录时间') }}</strong>
        <button type="button" class="link" @click="expanded = row.key">查看字段快照</button>
        <button type="button" class="link" @click="emit('select', row.versionId, row.snapshot.id)">查看完整详情</button>
      </div>
    </div>
    <el-dialog v-if="showSnapshot" v-model="showSnapshot" title="字段快照" width="min(760px, 94vw)" append-to-body destroy-on-close>
      <template v-if="selectedRow">
        <p class="muted">{{ selectedRow.label }} · {{ dateTime(selectedRow.snapshot.recordedAt, '未记录时间') }}</p>
        <div class="fields">
          <div v-for="field in selectedRow.fields" :key="field.key" class="field" :class="{ wide: field.text.length > 35 || field.text.includes('\n') }"><div class="label">{{ field.label }}</div><div class="fieldval">{{ field.text }}</div></div>
        </div>
      </template>
    </el-dialog>
  </section>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import type { Id, RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { buildFields } from './fields'
import type { DccRegistrationCertificateDetailVO as Detail } from '@/api/dcc/registrationCertificate'
import { same } from './materials'
import { formatRegistrationCertificateDate as date } from '../shared/state'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
const props = defineProps<{ detail: Detail; archives: RegistrationArchive[]; activeVersion: Id; activeSnapshot: Id; historical: boolean; options: { key: string; action: string }[] }>()
const expanded = ref('')
const showSnapshot = computed({ get: () => !!expanded.value, set: value => { if (!value) expanded.value = '' } })
const selectedRow = computed(() => rows.value.find(row => row.key === expanded.value))
const emit = defineEmits<{ select: [Id, Id] }>()
const rows = computed(() => {
  const selected = props.archives.find(a => same(a.version.id, props.activeVersion))
  const current = selected?.snapshots.find(s => same(s.id, props.activeSnapshot))
  const actions = new Map(props.options.map(o => [o.key, o.action]))
  return props.archives.flatMap(archive => archive.snapshots
    .filter(s => props.options.some(option => option.key === [archive.version.id, s.id].join('/')))
    .filter(s => !props.historical || (same(archive.version.id, props.activeVersion) && current != null && s.revisionNo <= current.revisionNo))
    .map(snapshot => {
      const data = buildFields(props.detail, archive, snapshot, true)
      const fields = [
        { key: 'title', label: '产品名称', text: [data.title, data.subtitle].filter(Boolean).join(' / ') || '—' },
        ...(!data.exempt ? [{ key: 'number', label: data.numberLabel, text: data.number || '—' }] : []),
        ...(data.type === 'CE' && data.facts.firstObtainedDate
          ? [{ key: 'firstObtainedDate', label: '首次批准日期', text: date(data.facts.firstObtainedDate) }] : []),
        ...data.primary,
        ...data.revisionRows.map((r, i) => ({ key: 'rev-' + i, label: 'CE 证书记录',
          text: ['Rev. ' + (r.revision || '—'), r.certificateNo, date(r.issueDate)].filter(Boolean).join(' · ') })),
        ...data.products.map((p, i) => ({ key: 'product-' + i, label: '关联产品',
          text: [p.productCode, p.productName].filter(Boolean).join(' · ') || '—' })),
        ...data.groups.filter(group => group.title !== '上传与建档').flatMap(group => group.fields)
      ]
      const key = [archive.version.id, snapshot.id].join('/')
      return { key, versionId: archive.version.id, snapshot, label: actions.get(key) + '留档', fields }
    })).sort((a, b) => dateTime(b.snapshot.recordedAt, '').localeCompare(dateTime(a.snapshot.recordedAt, '')))
})
</script>
<style scoped>
.file { flex-wrap: wrap; }
.fileline { display: contents; }
.fileline strong { flex: 1; min-width: 180px; }
.note { padding: 9px 14px; margin: 0; }
.fields { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); }
.field { display: grid; grid-template-columns: minmax(96px,30%) minmax(0,1fr); gap: 10px; padding: 10px 12px; border-bottom: 1px solid var(--el-border-color-lighter); }
.wide { grid-column: 1/-1; }
.label { color: var(--el-text-color-secondary); }
.fieldval { white-space: pre-wrap; overflow-wrap: anywhere; }
@media(max-width:600px) { .fields { grid-template-columns: 1fr; } }
</style>
