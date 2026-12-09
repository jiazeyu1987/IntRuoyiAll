<template>
  <Dialog v-model="visible" :title="merge ? '合并工艺' : '拆分工艺'" width="92%" :close-on-click-modal="false">
    <el-form label-width="110px" :disabled="busy">
      <el-form-item label="所属工序">
        <el-select v-model="processId" filterable @change="resetScope">
          <el-option v-for="p in processes" :key="p.id" :value="p.id!" :label="p.code + ' ' + p.name" />
        </el-select>
      </el-form-item>
      <el-form-item label="来源工艺">
        <el-select v-model="sourceIds" multiple :multiple-limit="merge ? 0 : 1" filterable @change="resetPreview">
          <el-option v-for="c in options" :key="c.id" :label="c.code + ' ' + c.name" :value="c.id" />
        </el-select>
      </el-form-item>
      <el-form-item :label="merge ? '合并后采用' : '拆分为'">
        <el-select v-model="targetIds" multiple :multiple-limit="merge ? 1 : 0" filterable @change="resetPreview">
          <el-option v-for="c in options" :key="c.id" :label="c.code + ' ' + c.name" :value="c.id" />
        </el-select>
        <el-button v-if="source" v-hasPermi="['mes:pro-craft:create']" class="ml-8px" @click="$emit('newTarget',source)">新增目标工艺</el-button>
      </el-form-item>
      <el-form-item label="变更原因"><el-input v-model="reason" maxlength="512" type="textarea" @input="confirmed=false" /></el-form-item>
      <el-alert type="info" :closable="false" title="目标采用所选工艺的参数。生效后，未列为目标的来源工艺将归档。新增目标会先保存到工艺库。" />
      <CraftRegroupDetails v-if="impact" class="mt-12px" :impact="impact">
        <template v-if="!merge" #assignment="{row}">
          <el-select v-model="assignments[row.key]" placeholder="选择目标工艺" @change="confirmed=false">
            <el-option v-for="c in impact.targets" :key="c.id" :label="c.code + ' ' + c.name" :value="c.id" />
          </el-select>
        </template>
      </CraftRegroupDetails>
    </el-form>
    <el-alert v-for="blocker in impact?.blockers" :key="blocker" type="warning" :title="blocker" :closable="false" />
    <el-alert v-if="error" class="mt-12px" type="error" :title="error" :closable="false" />
    <template #footer>
      <el-button :disabled="busy" @click="visible=false">关闭</el-button>
      <el-button :loading="busy" :disabled="!valid" @click="preview">预览变更</el-button>
      <el-button v-if="canSubmit" type="primary" :disabled="!confirmed" :loading="busy" @click="submit">确认并提交整批变更</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { CraftApi, type Craft, type CraftRegroupImpact, type CraftRegroupRequest } from '@/api/mes/pro/craft'
import type { ProProcessVO } from '@/api/mes/pro/process'
import { createSecureUuid } from '@/utils/uuid'
import { checkPermi } from '@/utils/permission'
import CraftRegroupDetails from './CraftRegroupDetails.vue'

const props = defineProps<{crafts: Craft[]; processes: ProProcessVO[]}>()
const emit = defineEmits<{submitted: []; newTarget: [source: Craft]}>()
const visible = ref(false), busy = ref(false), confirmed = ref(false)
const requestId = ref('')
const mode = ref<CraftRegroupRequest['mode']>('MERGE')
const merge = computed(() => mode.value === 'MERGE')
const processId = ref<number>(), sourceIds = ref<number[]>([]), targetIds = ref<number[]>([])
const reason = ref(''), error = ref(''), assignments = ref<Record<string, number>>({})
const impact = ref<CraftRegroupImpact>()
const options = computed(() => props.crafts.filter(c => c.processId === processId.value))
const source = computed(() => options.value.find(c => c.id === sourceIds.value[0]))
const valid = computed(() => reason.value.trim() && (merge.value
  ? sourceIds.value.length >= 2 && targetIds.value.length === 1
  : sourceIds.value.length === 1 && targetIds.value.length >= 2))
const canSubmit = ['mes:pro-craft:update','mes:pro-route:version-create','mes:pro-route:version-update','mes:pro-route:version-submit'].every(p => checkPermi([p]))
const message = useMessage()
function resetPreview() {
  assignments.value = {}
  impact.value = undefined
  confirmed.value = false
  error.value = ''
}
function resetScope() {
  sourceIds.value = []
  targetIds.value = []
  resetPreview()
}
function open(value: CraftRegroupRequest['mode']) {
  requestId.value = createSecureUuid()
  mode.value = value
  processId.value = undefined
  reason.value = ''
  resetScope()
  visible.value = true
}
function addTarget(id: number) {
  targetIds.value = merge.value ? [id] : [...targetIds.value,id]
  resetPreview()
}
function request(): CraftRegroupRequest {
  return {requestId:requestId.value, mode:mode.value, sourceIds:sourceIds.value, targetIds:targetIds.value, assignments:assignments.value, reason:reason.value.trim()}
}
function report(e: unknown) {
  error.value = e instanceof Error ? e.message : String(e)
}
async function preview() {
  busy.value = true
  confirmed.value = false
  error.value = ''
  try {
    impact.value = await CraftApi.regroupPreview(request())
    confirmed.value = impact.value.complete && !impact.value.blockers.length
    if (!impact.value.complete) error.value = '请为每台设备选择目标工艺，再次预览。'
  } catch (e) { report(e) } finally { busy.value = false }
}
async function submit() {
  if (!confirmed.value || !impact.value || busy.value) return
  busy.value = true
  try {
    const change = await CraftApi.regroup({...request(),impactToken:impact.value.impactToken})
    message.success(change.status === 'APPLIED' ? '工艺变更已生效' : '工艺变更已提交审批')
    visible.value = false
    emit('submitted')
  } catch (e) { confirmed.value=false; report(e) } finally { busy.value=false }
}
defineExpose({open,addTarget})
</script>
