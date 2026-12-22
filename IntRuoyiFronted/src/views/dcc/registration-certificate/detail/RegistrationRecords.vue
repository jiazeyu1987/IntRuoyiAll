<template>
  <el-empty v-if="!records.length" description="暂无业务记录" />
  <el-timeline v-else class="records">
    <el-timeline-item v-for="record in records" :key="record.key" :timestamp="record.date" placement="top" type="primary" hollow>
      <el-card shadow="never" :data-testid="record.entry?.operation === 'renewal'
        ? 'registration-certificate-renewal-history' : record.changeStatus
          ? 'registration-certificate-change-history' : undefined">
        <template #header>
          <div class="tools">
            <strong>{{ record.title }}</strong>
            <el-tag v-if="record.changeStatus" size="small">{{ record.changeStatus }}</el-tag>
            <span v-if="record.entry && sharedSnapshot(record.entry)">本次未生成独立字段快照</span>
            <el-button v-else-if="record.snapshotId != null" link type="primary"
              @click="emit('select', record.archive.version.id, record.snapshotId)">查看当时详情</el-button>
            <el-button v-if="record.entry" link type="primary" @click="emit('focus', record.key)">本次材料（{{ record.materials.length }}）</el-button>
            <el-button v-if="record.request" link type="primary" @click="emit('approval', record.request.id)">对应审批</el-button>
          </div>
        </template>
        <el-descriptions border :column="2">
          <el-descriptions-item v-for="f in record.fields" :key="f.label" :label="f.label">{{ f.value }}</el-descriptions-item>
          <template v-if="record.entry?.operation === 'renewal'">
            <el-descriptions-item
              v-for="f in audits.get(auditKey(record.archive.version.id))?.fields"
              :key="f.label" :label="f.label">{{ f.value }}</el-descriptions-item>
            <el-descriptions-item v-if="audits.get(auditKey(record.archive.version.id))?.message" label="延续审计" :span="2">
              {{ audits.get(auditKey(record.archive.version.id))?.message }}
            </el-descriptions-item>
          </template>
          <el-descriptions-item v-if="record.request" label="提交人">{{ record.request.requesterName || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="record.request" label="审批人">{{ record.request.reviewerName || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="record.request" label="审批结果">{{ approvalLabels[record.request.status] || record.request.status || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="record.request" label="提交时间">{{ dateTime(record.request.requestedAt, '—') }}</el-descriptions-item>
          <el-descriptions-item v-if="record.request" label="审批完成时间">{{ dateTime(record.request.completedAt, '—') }}</el-descriptions-item>
          <el-descriptions-item v-if="record.reason" :span="2" label="说明或原因"><span class="long-text">{{ record.reason }}</span></el-descriptions-item>
        </el-descriptions>
        <el-table v-if="record.changes.length" :data="record.changes" border class="mt-12px">
          <el-table-column label="项目" prop="label" width="150" />
          <el-table-column label="原内容"><template #default="{ row }"><div class="long-text">{{ row.before }}</div></template></el-table-column>
          <el-table-column label="本次内容"><template #default="{ row }"><div class="long-text">{{ row.after }}</div></template></el-table-column>
        </el-table>
        <div v-if="record.relations.length" class="relations">
          <strong>原证与批件处理</strong>
          <p v-for="(line, i) in record.relations" :key="i">{{ line }}</p>
        </div>
        <el-collapse v-if="record.materials.length">
          <el-collapse-item title="当次材料与来源">
            <MaterialRows :rows="record.materials" :authorized="authorized" :busy="busy"
              @preview="emit('preview', $event, record.materials)" @download="emit('download', $event)" />
          </el-collapse-item>
        </el-collapse>
      </el-card>
    </el-timeline-item>
  </el-timeline>
</template>
<script setup lang="ts">
import { shallowReactive, watch } from 'vue'
import { getRegistrationCertificateHistory } from '@/api/dcc/registrationCertificate'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { displayText, resolveRegistrationCertificateUserMessage } from '../shared/state'
import { same, sharedSnapshot, type Material } from './materials'
import type { buildRecords } from './records'
import MaterialRows from './MaterialRows.vue'
const approvalLabels: Record<string, string> = {
  APPROVED: '审批通过', REJECTED: '已驳回', WITHDRAWN: '已撤回', SUBMITTED: '已提交', BPM_BOUND: '审批中'
}
const props = defineProps<{
  records: ReturnType<typeof buildRecords>; certificateId: Id; active: boolean; authorized: Set<string>; busy: string
}>()
const emit = defineEmits<{
  select: [Id, Id]; focus: [string]; approval: [Id]; preview: [Material, Material[]]; download: [Id]
}>()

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
.records { padding-left: 4px; }
.tools { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; }
.tools strong { margin-right: auto; }
.relations { padding: 14px 0; line-height: 1.65; }
.relations p { margin: 5px 0 0; overflow-wrap: anywhere; }
.long-text { white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
