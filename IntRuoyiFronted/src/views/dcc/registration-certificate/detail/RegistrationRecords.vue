<template>
  <div v-if="!records.length" class="empty">暂无业务记录</div>
  <div v-else class="records panel">
    <div class="panelhead"><strong>{{ filing || fda ? '变更记录' : '变更与延续记录' }}</strong><span>{{ records.length }} 条</span></div>
    <p class="pad muted small">按业务日期倒序展示。通过业务记录可查看当时详情。</p>
    <div v-for="record in records" :key="record.key" class="event">
      <button type="button" class="eventhead" :aria-expanded="opened.has(record.key)" @click="toggle(record.key, $event)"><strong>{{ record.title }}</strong><span>{{ record.date }}</span><span class="grow record-reason">{{ record.reason }}</span><span v-if="record.changeStatus" class="chip">{{ record.changeStatus }}</span><span>{{ opened.has(record.key) ? '⌃' : '⌄' }}</span></button>
      <div
:hidden="!opened.has(record.key)" :data-testid="record.entry?.operation === 'renewal'
        ? 'registration-certificate-renewal-history' : record.changeStatus
          ? 'registration-certificate-change-history' : undefined" class="eventbody">
          <div class="tools">
            <span v-if="record.changeStatus" class="chip">{{ record.changeStatus }}</span>
            <span v-if="record.entry && sharedSnapshot(record.entry)">本次未生成独立字段快照</span>
            <button
type="button" class="link" v-else-if="record.snapshotId != null"
              @click="emit('select', record.archive.version.id, record.snapshotId)">查看当时详情</button>
            <button type="button" class="link" v-if="record.entry && (!filing || record.materials.length)" @click="emit('focus', record.key)">材料处理详情</button>
            <button type="button" class="link" v-if="record.request" @click="emit('approval', record.request.id)">对应审批</button>
          </div>
        <div class="fields record-fields">
          <div class="field" v-for="f in record.fields" :key="f.label"><div class="label">{{ f.label }}</div><div class="fieldval">{{ f.value }}</div></div>
          <template v-if="record.entry?.operation === 'renewal'">
            <div
class="field"
              v-for="f in audits.get(auditKey(record.archive.version.id))?.fields"
              :key="f.label"><div class="label">{{ f.label }}</div><div class="fieldval">{{ f.value }}</div></div>
            <div class="field" v-if="audits.get(auditKey(record.archive.version.id))?.message"><div class="label">延续审计</div><div class="fieldval">
              {{ audits.get(auditKey(record.archive.version.id))?.message }}
            </div></div>
          </template>
          <div class="field" v-if="record.request"><div class="label">提交人</div><div class="fieldval">{{ record.request.requesterName || '—' }}</div></div>
          <div class="field" v-if="record.request"><div class="label">审批人</div><div class="fieldval">{{ record.request.reviewerName || '—' }}</div></div>
          <div class="field" v-if="record.request"><div class="label">审批结果</div><div class="fieldval">{{ approvalLabels[record.request.status] || record.request.status || '—' }}</div></div>
          <div class="field" v-if="record.request"><div class="label">提交时间</div><div class="fieldval">{{ dateTime(record.request.requestedAt, '—') }}</div></div>
          <div class="field" v-if="record.request"><div class="label">审批完成时间</div><div class="fieldval">{{ dateTime(record.request.completedAt, '—') }}</div></div>
          <div class="field wide" v-if="record.reason"><div class="label">说明或原因</div><div class="fieldval"><span class="long-text">{{ record.reason }}</span></div></div>
        </div>
        <table v-if="record.changes.length" class="change-table">
          <thead><tr><th>项目</th><th>原内容</th><th>本次内容</th></tr></thead><tbody><tr v-for="row in record.changes" :key="row.label"><td>{{ row.label }}</td><td><div class="long-text">{{ row.before }}</div></td><td><div class="long-text">{{ row.after }}</div></td></tr></tbody>
        </table>
        <div v-if="record.relations.length" class="relations">
          <strong>原证与批件处理</strong>
          <p v-for="(line, i) in record.relations" :key="i">{{ line }}</p>
        </div>
        <p v-if="record.materials.length" class="material-counts">{{ counts(record.materials) }}</p>
        <details v-if="record.materials.length"><summary>当次材料与来源</summary>
            <MaterialRows
:rows="record.materials" :authorized="authorized" :busy="busy"
              @preview="emit('preview', $event, record.materials)" @download="emit('download', $event)" />
        </details>
      </div>
    </div>
  </div>
</template>
<script setup lang="ts">
import { ref, shallowReactive, watch } from 'vue'
import { getRegistrationCertificateHistory } from '@/api/dcc/registrationCertificate'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { displayText, resolveRegistrationCertificateUserMessage } from '../shared/state'
import { materialCountText, same, sharedSnapshot, type Material } from './materials'
import type { buildRecords } from './records'
import MaterialRows from './MaterialRows.vue'
const approvalLabels: Record<string, string> = {
  APPROVED: '审批通过', REJECTED: '已驳回', WITHDRAWN: '已撤回', SUBMITTED: '已提交', BPM_BOUND: '审批中'
}
const props = defineProps<{
  records: ReturnType<typeof buildRecords>; certificateId: Id; active: boolean; authorized: Set<string>; busy: string; fda?: boolean; filing?: boolean
}>()
const emit = defineEmits<{
  select: [Id, Id]; focus: [string]; approval: [Id]; preview: [Material, Material[]]; download: [Id]
}>()

const opened = ref(new Set<string>())
watch(() => [props.certificateId, ...props.records.map(r => r.key)].join('/'), () => {
  opened.value = new Set(props.records.length ? [props.records[0].key] : [])
}, { immediate: true })
const toggle = (key: string, event: Event) => {
  if (event.defaultPrevented) return
  event.preventDefault()
  const next = new Set(opened.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  opened.value = next
}
const counts = materialCountText

// The authorized history endpoint scopes each response to one target version.
type Audit = { fields?: { label: string; value: string }[]; message?: string; failed?: boolean }
const audits = shallowReactive(new Map<string, Audit>())
const auditKey = (versionId: Id) => [props.certificateId, versionId].join('/')
const loadAudit = async (versionId: Id) => {
  const key = auditKey(versionId)
  const previous = audits.get(key)
  if (previous && !previous.failed) return
  audits.set(key, { message: '正在读取延续审计记录' })
  try {
    const history = await getRegistrationCertificateHistory(props.certificateId, versionId)
    const matches = history.filter(item => item.eventType === 'RENEWAL_UPLOADED' && same(item.targetVersionId, versionId))
    if (matches.length !== 1) throw new Error(matches.length ? '延续审计记录不唯一' : '未找到该版本的延续审计记录')
    const item = matches[0]
    audits.set(key, { fields: [
      { label: '延续操作人', value: displayText(item.renewalOperatorName?.trim()) },
      { label: '延续操作时间（北京时间）', value: dateTime(item.renewalOperatedAt, '—') },
      { label: '延续审批人', value: displayText(item.renewalApproverName?.trim()) },
      { label: '延续正式建档时间（北京时间）', value: dateTime(item.renewalApprovedAt, '—') }
    ] })
  } catch (error) {
    audits.set(key, { failed: true, message: resolveRegistrationCertificateUserMessage(error, '延续审计读取失败') })
  }
}
watch(() => [props.active, props.certificateId, props.records] as const, ([active, , records]) => {
  if (!active) return
  for (const record of records) {
    if (record.entry?.operation === 'renewal') void loadAudit(record.archive.version.id)
  }
}, { immediate: true })
</script>
<style scoped>
.records > .pad { margin: 0; }
.record-fields .field { padding: 5px 8px; gap: 5px; }
.record-fields .label { overflow-wrap: anywhere; }
.records .eventbody { padding: 10px 14px; }
.records summary { cursor: pointer; }
@container archive-left (min-width: 1000px) {
  .record-fields { grid-template-columns: repeat(3, minmax(0,1fr)); }
}
@container archive-left (max-width: 580px) {
  .eventhead { flex-wrap: wrap; }
  .record-reason { flex-basis: 100%; }
}
.record-reason { min-width: 0; flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tools { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin-bottom: 8px; }
.relations { padding: 8px 0; line-height: 1.65; }
.relations p { margin: 5px 0 0; overflow-wrap: anywhere; }
.long-text { white-space: pre-wrap; overflow-wrap: anywhere; }
.material-counts { margin: 8px 0; color: var(--muted); font-size: 12px; }
@media(max-width:600px) { .eventhead { flex-wrap: wrap; gap: 6px; } .record-reason { flex-basis: 100%; } }
</style>
