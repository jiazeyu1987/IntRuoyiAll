<template>
  <ContentWrap>
    <section data-testid="dcc-distribution-read">
      <p>本次下发文件：{{ fileName || '正在核对文件' }}；版本：{{ identity?.versionNo || '未记录' }}</p>
      <p>查阅和电子签名均限定本次下发版本。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <template v-if="identity && authorized">
        <ProtectedPdfViewer :preview-source="previewSource" :title="fileName" @opened="confirmOfficeOpened" @pdf-opened="confirmPdfOpened" />
        <el-alert v-if="openedError" :title="openedError" type="error" :closable="false" show-icon />
        <p v-if="openedRecorded">本次正文打开记录已保存。</p>
        <el-alert v-if="receiptAcknowledged" title="该文件已签收，无需重复签收。" type="success" :closable="false" show-icon />
        <template v-else-if="identityRole === 'DEPARTMENT_LEADER'">
          <p>请从本部门及下属部门（含小组）选择实际签收人员；名单中的部门用于区分人员。</p>
          <p v-if="signersAssigned">本部门签收人已指定，签收由指定人员完成。</p>
          <el-button v-else type="primary" :disabled="!openedRecorded" @click="openAssignment">指定签收人</el-button>
          <el-dialog v-model="assignmentVisible" title="指定签收人" width="min(760px, calc(100vw - 32px))" destroy-on-close>
            <el-alert v-if="assignmentError" :title="assignmentError" type="error" :closable="false" show-icon />
            <el-form-item label="签收人" required>
              <el-select v-model="selectedUserIds" multiple filterable collapse-tags collapse-tags-tooltip class="w-full" :loading="assignmentLoading" placeholder="搜索姓名或部门，选择一名或多名人员">
                <el-option v-for="user in assignableUsers" :key="user.id" :label="`${user.name}（${user.departmentName}）`" :value="user.id">
                  <div class="receipt-user-option"><span>{{ user.name }}</span><small>{{ user.departmentName }}</small></div>
                </el-option>
              </el-select>
            </el-form-item>
            <template #footer>
              <el-button type="primary" :loading="assignmentSubmitting" @click="submitAssignment">确认指定</el-button>
              <el-button :disabled="assignmentSubmitting" @click="assignmentVisible = false">取消</el-button>
            </template>
          </el-dialog>
        </template>
        <DistributionReceiptConfirm v-else-if="identityRole === 'SIGNER'" :key="identity.recipientId"
          :controlled-file-id="identity.controlledFileId"
          :distribution-id="identity.distributionId" :recipient-id="identity.recipientId"
          :version-no="identity.versionNo" :context-key="contextKey" :can-acknowledge="authorized"
          :save="saveReceipt" @saved="returnToTodo" />
      </template>
    </section>
  </ContentWrap>
</template>
<script setup lang="ts">
import { signatureFieldsOf } from '@/components/SignatureCredentialInput/signatureTime'
import { computed, ref, watch, onActivated, onDeactivated, onBeforeUnmount } from 'vue'
import { readDccDistributionRoute, type DccDistributionReadIdentity } from '@/utils/dccDistributionNavigation'
import { getControlledFilePreviewMetadata, acknowledgeElectronicDistribution, confirmDistributionOfficeOpened,
  getDistributionAssignableUsers, createDistributionRecipientSignTask,
  type ControlledFilePreviewMetadataVO } from '@/api/dcc/controlledFile/workflow'
import type { OnlineFilePreviewSource } from '@/api/common/filePreview'
import ProtectedPdfViewer from '../view/index.vue'
import DistributionReceiptConfirm from '../workflow/DistributionReceiptConfirm.vue'
import type { DistributionReceiptCommand } from '../workflow/distribution-facts'

const props = defineProps<{ fileId: string; query: Record<string, unknown>; contextKey: string }>()
const router = useRouter()
const returnToTodo = () => router.push({ name: 'ApprovalCenterTodo' })
const identity = ref<DccDistributionReadIdentity>(), error = ref(''), fileName = ref(''), authorized = ref(false)
const receiptAcknowledged = ref(false)
const identityRole = ref<'DEPARTMENT_LEADER' | 'SIGNER'>(), signersAssigned = ref(false)
const assignmentVisible = ref(false), assignmentLoading = ref(false), assignmentSubmitting = ref(false)
const assignmentError = ref(''), selectedUserIds = ref<number[]>([]), assignableUsers = ref<Array<{ id: number; name: string; departmentName: string }>>([])
const openedError = ref(''), openedRecorded = ref(false), opening = ref(false)
let generation = 0
const previewSource = computed<OnlineFilePreviewSource | null>(() => identity.value && authorized.value
  ? { type: 'DCC_CONTROLLED_FILE', controlledFileId: identity.value.controlledFileId, distribution: identity.value } : null)
const load = async () => {
  const attempt = ++generation
  identity.value = undefined; error.value = ''; fileName.value = ''; authorized.value = false; receiptAcknowledged.value = false
  identityRole.value = undefined; signersAssigned.value = false; assignmentVisible.value = false
  openedError.value = ''; openedRecorded.value = false; opening.value = false
  try {
    const task = readDccDistributionRoute(props.fileId, props.query)
    identity.value = task
    const metadata = await getControlledFilePreviewMetadata(task.controlledFileId, task)
    if (attempt !== generation) return
    if (metadata.previewUnavailableReason) throw new Error(metadata.previewUnavailableReason)
    if (typeof metadata.receiptAcknowledged !== 'boolean') throw new Error('下发签收状态读取失败')
    if (metadata.distributionRecipientRole !== 'DEPARTMENT_LEADER' && metadata.distributionRecipientRole !== 'SIGNER') throw new Error('下发接收人身份读取失败')
    if (typeof metadata.distributionSignersAssigned !== 'boolean') throw new Error('指定签收人状态读取失败')
    if (typeof metadata.distributionBodyOpened !== 'boolean') throw new Error('正文阅读状态读取失败')
    receiptAcknowledged.value = metadata.receiptAcknowledged
    identityRole.value = metadata.distributionRecipientRole
    signersAssigned.value = metadata.distributionSignersAssigned
    openedRecorded.value = metadata.distributionBodyOpened
    fileName.value = metadata.fileName
    authorized.value = true
  } catch (cause) {
    if (attempt === generation) error.value = cause instanceof Error ? cause.message : '下发版本查阅失败'
  }
}
const openAssignment = async () => {
  const task = identity.value
  if (!task || !authorized.value || identityRole.value !== 'DEPARTMENT_LEADER' || !openedRecorded.value || signersAssigned.value) return
  assignmentVisible.value = true; assignmentLoading.value = true; assignmentError.value = ''; selectedUserIds.value = []
  try { assignableUsers.value = await getDistributionAssignableUsers(task.controlledFileId, task.distributionId, task.recipientId) }
  catch (cause) { assignableUsers.value = []; assignmentError.value = cause instanceof Error ? cause.message : '读取本部门可选签收人失败' }
  finally { assignmentLoading.value = false }
}
const submitAssignment = async () => {
  const task = identity.value
  if (!task || !selectedUserIds.value.length) { assignmentError.value = '请选择至少一名签收人。'; return }
  assignmentSubmitting.value = true; assignmentError.value = ''
  try {
    await createDistributionRecipientSignTask(task.controlledFileId, task.distributionId, task.recipientId, { userIds: selectedUserIds.value })
    signersAssigned.value = true; assignmentVisible.value = false
  } catch (cause) { assignmentError.value = cause instanceof Error ? cause.message : '指定签收人失败' }
  finally { assignmentSubmitting.value = false }
}
watch(() => props.contextKey, load, { immediate: true, flush: 'sync' })
let deactivated = false
onDeactivated(() => { deactivated = true; generation++; authorized.value = false })
onActivated(() => { if (deactivated) { deactivated = false; void load() } })
const saveReceipt = async (command: DistributionReceiptCommand): Promise<boolean> => {
  const task = identity.value
  if (!authorized.value || !task || String(command.controlledFileId) !== task.controlledFileId
    || String(command.distributionId) !== task.distributionId || String(command.recipientId) !== task.recipientId
    || command.versionNo !== task.versionNo) throw new Error('签收命令与当前精确下发上下文不一致')
  const attempt = generation
  const metadata = await getControlledFilePreviewMetadata(task.controlledFileId, task)
  if (attempt !== generation) throw new Error('下发签收上下文已变更')
  if (metadata.distributionRecipientRole !== 'SIGNER') throw new Error('当前接收义务是部门负责人分配职责，不能直接签收')
  if (typeof metadata.receiptAcknowledged !== 'boolean') throw new Error('下发签收状态读取失败')
  receiptAcknowledged.value = metadata.receiptAcknowledged
  if (receiptAcknowledged.value) throw new Error('该文件已签收，请勿重复签收')
  return acknowledgeElectronicDistribution(task.controlledFileId, task.distributionId, task.recipientId,
    {
      ...signatureFieldsOf(command),
      password: command.password, comment: command.comment
    })
}
const confirmOfficeOpened = async (event: { source: OnlineFilePreviewSource; metadata: ControlledFilePreviewMetadataVO }) => {
  const task = identity.value, attempt = generation
  if (opening.value || openedRecorded.value || !authorized.value || !task) return
  openedError.value = ''
  const source = event.source
  if (source.type !== 'DCC_CONTROLLED_FILE' || !source.distribution
    || String(source.controlledFileId) !== task.controlledFileId
    || source.distribution.controlledFileId !== task.controlledFileId
    || source.distribution.distributionId !== task.distributionId || source.distribution.recipientId !== task.recipientId
    || source.distribution.versionNo !== task.versionNo || source.distribution.approvalProcessInstanceId !== task.approvalProcessInstanceId) {
    openedError.value = '正文打开事件与当前精确下发上下文不一致'
    return
  }
  opening.value = true
  try {
    await confirmDistributionOfficeOpened(task, event.metadata)
    if (attempt === generation) openedRecorded.value = true
  } catch (cause) {
    if (attempt === generation) openedError.value = cause instanceof Error ? cause.message : '正文打开记录保存失败'
  } finally { if (attempt === generation) opening.value = false }
}
const confirmPdfOpened = async (event: { source: OnlineFilePreviewSource; metadata: ControlledFilePreviewMetadataVO }) => {
  const task = identity.value, attempt = generation, source = event.source
  if (!authorized.value || !task || openedRecorded.value || event.metadata.previewKind !== 'PDF'
    || source.type !== 'DCC_CONTROLLED_FILE' || String(source.controlledFileId) !== task.controlledFileId
    || !source.distribution || source.distribution.controlledFileId !== task.controlledFileId
    || source.distribution.distributionId !== task.distributionId || source.distribution.recipientId !== task.recipientId
    || source.distribution.versionNo !== task.versionNo
    || source.distribution.approvalProcessInstanceId !== task.approvalProcessInstanceId) return
  try {
    const metadata = await getControlledFilePreviewMetadata(task.controlledFileId, task)
    if (attempt !== generation) return
    if (metadata.distributionBodyOpened !== true) throw new Error('正文打开记录尚未保存，请重新打开正文')
    openedRecorded.value = true
    openedError.value = ''
  } catch (cause) {
    if (attempt === generation) openedError.value = cause instanceof Error ? cause.message : '正文打开状态读取失败'
  }
}
onBeforeUnmount(() => { generation++; authorized.value = false })
</script>
<style scoped>
.receipt-user-option { display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.receipt-user-option small { color: var(--el-text-color-secondary); }
</style>
