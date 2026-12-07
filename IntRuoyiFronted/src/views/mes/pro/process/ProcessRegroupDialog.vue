<template>
  <Dialog v-model="visible" :title="merge ? '合并工序' : '拆分工序'" width="85%" :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
    <el-form label-width="100px" :disabled="busy">
      <el-form-item label="来源工序">
        <el-select v-model="sources" multiple filterable :multiple-limit="merge ? 0 : 1" @change="resetImpact">
          <el-option v-for="p in activeOptions" :key="p.id" :value="p.id!" :label="p.code + ' / ' + p.name" />
        </el-select>
      </el-form-item>
      <el-form-item label="目标工序">
        <el-select v-model="targets" multiple filterable :multiple-limit="merge ? 1 : 0" @change="resetImpact">
          <el-option v-for="p in options" :key="p.id" :value="p.id!" :label="p.code + ' / ' + p.name + (p.status === 1 ? '（将重新启用）' : '')" />
        </el-select>
        <span>可选原工序。需要新工序时，请先在工序设置中新增。</span>
      </el-form-item>
      <el-form-item label="变更原因"><el-input v-model="reason" type="textarea" maxlength="512" @input="confirmed = false" /></el-form-item>
      <el-alert :closable="false" type="info" title="按现有路线步骤分配。步骤沿用已有 SOP、表单和工作站配置，工艺保留各自参数。目标工序沿用自己的基础资料和人工班产能。"
        description="生效后，未列为目标的来源工序停用。独立工作站仍归原工序，可在工作站设置中调整。" />
      <ProcessRegroupDetails v-if="impact" class="mt-12px" :impact="impact">
        <template v-if="!merge" #assignment="{ row }">
          <el-select v-model="assignments[row.key]" placeholder="选择目标工序" @change="confirmed = false">
            <el-option v-for="id in targets" :key="id" :value="id" :label="impact.processes[id].code + ' / ' + impact.processes[id].name" />
          </el-select>
        </template>
      </ProcessRegroupDetails>
    </el-form>
    <el-alert v-for="blocker in impact?.blockers" :key="blocker" :title="blocker" type="warning" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">关闭</el-button>
      <el-button :loading="busy" :disabled="!valid" @click="preview">预览变更</el-button>
      <el-button v-if="canSubmit" type="primary" :loading="busy" :disabled="!confirmed" @click="submit">确认并提交整批变更</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { ProProcessApi, type ProProcessVO, type ProcessRegroupImpact } from '@/api/mes/pro/process'
import type { CraftRegroupRequest } from '@/api/mes/pro/craft'
import { createSecureUuid } from '@/utils/uuid'
import { checkPermi } from '@/utils/permission'
import ProcessRegroupDetails from './ProcessRegroupDetails.vue'

const emit = defineEmits<{ submitted: [] }>()
const visible = ref(false), busy = ref(false), confirmed = ref(false)
const options = ref<ProProcessVO[]>([]), impact = ref<ProcessRegroupImpact>()
const activeOptions = computed(() => options.value.filter(p => p.status === 0))
const sources = ref<number[]>([]), targets = ref<number[]>([])
const assignments = ref<Record<string, number>>({})
const mode = ref<CraftRegroupRequest['mode']>('MERGE')
const merge = computed(() => mode.value === 'MERGE')
const reason = ref(''), requestId = ref(''), error = ref('')
const valid = computed(() => !!reason.value.trim() && (merge.value
  ? sources.value.length >= 2 && targets.value.length === 1
  : sources.value.length === 1 && targets.value.length >= 2))
const canSubmit = ['mes:pro-process:update', 'mes:pro-craft:update', 'mes:pro-route:version-create',
  'mes:pro-route:version-update', 'mes:pro-route:version-submit'].every(p => checkPermi([p]))
const message = useMessage()

function resetImpact() {
  confirmed.value = false
  impact.value = undefined
  assignments.value = {}
  error.value = ''
}
async function open(value: CraftRegroupRequest['mode']) {
  if (busy.value) return
  mode.value = value
  requestId.value = createSecureUuid()
  sources.value = []
  targets.value = []
  reason.value = ''
  options.value = []
  resetImpact()
  visible.value = true
  busy.value = true
  try {
    options.value = await ProProcessApi.regroupOptions()
  } catch (e) { report(e) } finally { busy.value = false }
}
function request(): CraftRegroupRequest {
  return { mode: mode.value, requestId: requestId.value, sourceIds: sources.value, targetIds: targets.value,
    assignments: assignments.value, reason: reason.value.trim() }
}
function report(e: unknown) {
  error.value = e instanceof Error ? e.message : String(e)
}
async function preview() {
  if (busy.value) return
  confirmed.value = false
  error.value = ''
  busy.value = true
  try {
    impact.value = await ProProcessApi.regroupPreview(request())
    confirmed.value = impact.value.complete && !impact.value.blockers.length
    if (!impact.value.complete) error.value = '请为每项关联内容选择目标工序，然后再次预览。'
  } catch (e) { report(e) } finally { busy.value = false }
}
async function submit() {
  if (!confirmed.value || !impact.value || busy.value) return
  busy.value = true
  try {
    const result = await ProProcessApi.regroup({ ...request(), impactToken: impact.value.impactToken })
    message.success(result.status === 'APPLIED' ? '工序变更已生效' : '工序变更已提交审批')
    visible.value = false
    emit('submitted')
  } catch (e) { report(e) } finally { busy.value = false }
}
defineExpose({ open })
</script>
