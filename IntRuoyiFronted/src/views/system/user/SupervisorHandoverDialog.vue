<template>
  <Dialog
    v-model="visible"
    :title="lifecycle ? '确认人员任务交接' : '确认主管待办交接'"
    width="1080px"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
  >
    <el-alert v-if="context?.lifecycleDocumentNo" :title="`本次确认将记入${context.lifecycleDocumentType === 'TRANSFER' ? '转岗单' : '离职单'}：${context.lifecycleDocumentNo}`" type="info" :closable="false" class="mb-12px" />
    <el-alert :title="context?.notice" type="info" :closable="false" class="mb-12px" />
    <el-radio-group v-if="lifecycle" v-model="source" :disabled="saving" @change="changeSource">
      <el-radio-button value="BPM">普通流程</el-radio-button>
      <el-radio-button value="EDHR_TASK">eDHR任务</el-radio-button>
      <el-radio-button value="DCC_TASK">文控任务</el-radio-button>
    </el-radio-group>
    <el-alert
      title="请逐类核对未完成任务。接收人须符合任务当前办理条件，交接不会代替填写、复核或审批。"
      type="warning"
      :closable="false"
      class="mb-12px"
    />
    <div class="mb-12px"
      >原处理人：{{ context?.assigneeName }}（{{ context?.assigneeUserId }}）</div
    >
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-12px" />
    <el-table :data="rows" v-loading="loading || saving" empty-text="当前类别没有待交接任务，请继续核对其他类别">
      <el-table-column prop="name" label="待办名称" min-width="150" />
      <el-table-column
        v-if="source === 'BPM'"
        prop="processInstanceId"
        label="流程实例"
        min-width="160"
        show-overflow-tooltip
      />
      <el-table-column label="原处理人" min-width="160">
        <template #default="{ row }">
          {{ source === 'DCC_TASK' ? context?.assigneeName : row.assigneeName || '账号不可用' }}（{{ row.assigneeUserId }}）
          <el-tag v-if="row.assigneeAvailable === false" type="danger" size="small">不可用</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="交接" min-width="230">
        <template #default="{ row }">
          <el-button
            v-if="row.transferable && canUpdate"
            link
            type="primary"
            :disabled="saving"
            @click="selectTask(row)"
            >确认接收人</el-button
          >
          <span v-else>{{ row.blocker || (!canUpdate ? '当前账号没有交接权限' : '') }}</span>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      :total="total"
      v-model:page="pageNo"
      v-model:limit="pageSize"
      :disabled="saving"
      @pagination="load"
    />
    <template v-if="selected">
      <el-divider />
      <el-form ref="form" :model="handover" :rules="rules" label-width="90px" :disabled="saving">
        <el-form-item label="待办">{{ selected.name }}</el-form-item>
        <el-form-item label="接收人" prop="assigneeUserId">
          <UserSelectV2
            v-model="handover.assigneeUserId"
            :user-options="users"
            :disabled-ids="[
              selected.assigneeUserId,
              ...(context?.applicantUserId ? [context.applicantUserId] : [])
            ]"
            :disabled="Boolean(context?.suggestedAssigneeUserId) || saving"
            placeholder="请选择接收人"
          />
        </el-form-item>
        <el-form-item label="交接原因" prop="reason">
          <el-input v-model="handover.reason" type="textarea" maxlength="500" show-word-limit />
        </el-form-item>
      <ElectronicSignatureDialog v-model="signatureOpen" title="本人签名确认交接"
        v-model:credential="handover.password" :signature="handoverFields"
        :confirm-action="submit" :loading="saving" :blocked="!canUpdate || !selected"
        :field-error="error" v-if="source === 'DCC_TASK' && selected" :input-attrs="{ allowPinVisibility: true, assignmentPresentation: true }">
        <p>{{ handover.reason }}</p>
      </ElectronicSignatureDialog>
        <el-form-item>
          <el-button type="primary" :loading="saving" @click="source === 'DCC_TASK' ? signatureOpen = true : submit()">确认交接</el-button>
          <el-button :disabled="saving" @click="selected = undefined">取消选择</el-button>
        </el-form-item>
      </el-form>
    </template>
    <template #footer>
      <el-button :disabled="loading || saving || !canQuery" @click="load">刷新待办</el-button>
      <el-button :disabled="saving" @click="visible = false">{{
        total ? '稍后交接' : '关闭'
      }}</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import UserSelectV2 from '@/views/system/user/components/UserSelectV2.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import request from '@/config/axios'
import { useUserStore } from '@/store/modules/user'
import * as UserApi from '@/api/system/user'
import { checkPermi } from '@/utils/permission'
import type { SupervisorHandoverContext } from './supervisor-handover'
const signatureOpen = ref(false)
const handoverFields = createSignature()
interface HandoverTask {
  id: string
  name: string
  processInstanceId: string
  assigneeUserId: string
  assigneeName?: string
  assigneeAvailable: boolean
  transferable: boolean
  blocker?: string
}
const userStore = useUserStore()
const message = useMessage()
const visible = ref(false),
  loading = ref(false),
  saving = ref(false)
const error = ref('')
const context = ref<SupervisorHandoverContext>()
const rows = ref<HandoverTask[]>([])
const total = ref(0),
  pageNo = ref(1),
  pageSize = ref(10)
const selected = ref<HandoverTask>()
const users = ref<UserApi.UserVO[]>([])
const form = ref()
type Source = 'BPM' | 'EDHR_TASK' | 'DCC_TASK'
const source = ref<Source>('BPM')
const lifecycle = computed(() => !context.value?.applicantUserId && ['TRANSFER', 'RESIGNATION'].includes(context.value?.lifecycleDocumentType || '') && Boolean(context.value?.lifecycleDocumentNo))
const endpoints: Record<Source, string> = { BPM: '/bpm/task/supervisor-handover', EDHR_TASK: '/mes/pro/edhr-lifecycle-handover', DCC_TASK: '/dcc/lifecycle-handover' }
const canQuery = computed(() => source.value === 'BPM' ? checkPermi(['bpm:task:manager-query']) : source.value === 'EDHR_TASK' ? checkPermi(['system:user:query']) : checkPermi(['system:user:update']) && checkPermi(['dcc:controlled-file:approve']))
const canUpdate = computed(() => source.value === 'BPM' ? canQuery.value && checkPermi(['bpm:task:update']) : source.value === 'EDHR_TASK' ? checkPermi(['system:user:update']) : canQuery.value)
const changeSource = () => { pageNo.value = 1; handover.password = ''; void load() }
const handover = reactive({ assigneeUserId: undefined as number | string | undefined, reason: '', password: '' })
const rules = {
  assigneeUserId: [{ required: true, message: '请选择接收人', trigger: 'change' }],
  reason: [{ required: true, whitespace: true, message: '请输入交接原因', trigger: 'blur' }]
}
let generation = 0
const load = async () => {
  const current = ++generation
  rows.value = []
  total.value = 0
  selected.value = undefined
  if (!context.value || !canQuery.value || (source.value !== 'BPM' && !lifecycle.value)) {
    loading.value = false
    error.value = '当前账号没有待办管理查询权限，请联系有权限的管理员办理交接'
    return
  }
  loading.value = true
  error.value = ''
  rows.value = []
  selected.value = undefined
  try {
    const page = await request.get({
      url: endpoints[source.value] + '/page',
      params: {
        pageNo: pageNo.value,
        pageSize: pageSize.value,
        assigneeUserId: context.value.assigneeUserId,
        applicantUserId: context.value.applicantUserId
      }
    })
    if (current !== generation) return
    rows.value = page.list
    total.value = page.total
    if (!page.list.length && page.total > 0 && pageNo.value > 1) {
      pageNo.value--
      await load()
    }
  } catch (cause) {
    if (current === generation)
      error.value =
        '待办查询失败，请刷新重试：' + String(cause instanceof Error ? cause.message : cause)
  } finally {
    if (current === generation) loading.value = false
  }
}
const open = async (value: SupervisorHandoverContext) => {
  source.value = 'BPM'
  handover.password = ''
  context.value = value
  pageNo.value = 1
  total.value = 0
  rows.value = []
  selected.value = undefined
  visible.value = true
  await load()
}
const selectTask = async (task: HandoverTask) => {
  const current = generation
  error.value = ''
  let candidates: UserApi.UserVO[]
  try { candidates = await UserApi.getSimpleUserList() } catch (cause) {
    if (current === generation && visible.value) error.value = '接收人查询失败：' + String(cause instanceof Error ? cause.message : cause)
    return
  }
  if (current !== generation || !visible.value) return
  users.value = candidates
  handover.assigneeUserId = context.value?.suggestedAssigneeUserId
  handover.reason = context.value?.reason || ''
  selected.value = task
  await nextTick()
  form.value?.clearValidate()
}
const submit = async () => {
  if (!canUpdate.value || saving.value || !selected.value || !(await form.value.validate())) return
  const current = generation
  saving.value = true
  error.value = ''
  try {
    await request.put({
      url: endpoints[source.value],
      data: {
        id: selected.value.id,
        previousAssigneeUserId: selected.value.assigneeUserId,
        assigneeUserId: handover.assigneeUserId,
        applicantUserId: context.value?.applicantUserId,
        lifecycleDocumentType: context.value?.lifecycleDocumentType,
        lifecycleDocumentNo: context.value?.lifecycleDocumentNo,
        reason: handover.reason.trim(),
        ...(source.value === 'DCC_TASK' ? { ...handoverFields.capture(), password: handover.password } : {})
      }
    })
    if (current !== generation || !visible.value) return
    signatureOpen.value = false
    message.success('任务已交接，仍须接收人继续办理')
    await load()
  } catch (cause) {
    if (current !== generation || !visible.value) return
    error.value = '交接未完成：' + String(cause instanceof Error ? cause.message : cause)
  } finally {
    handover.password = ''
    saving.value = false
  }
}
watch(visible, (value) => {
  if (!value) { signatureOpen.value = false; generation++; rows.value = []; selected.value = undefined; handover.password = '' }
})
watch(() => userStore.getUser.id, () => { visible.value = false; generation++; rows.value = []; total.value = 0; selected.value = undefined; handover.password = '' })
onBeforeUnmount(() => { generation++; handover.password = '' })
defineExpose({ open })
</script>
