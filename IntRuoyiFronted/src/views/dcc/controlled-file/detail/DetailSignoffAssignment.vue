<template>
  <ContentWrap v-loading="loading">
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <SignoffAssignmentPanel
      ref="assignmentPanelRef"
      v-if="context && !context.assigned && context.canAssign"
      :key="contextKey"
      :file-id="context.controlledFileId"
      :process-instance-id="context.processInstanceId"
      :task-id="context.taskId"
      :department-name="assignmentDepartmentName"
      :current-user-id="userStore.getUser.id"
      :supplemental-count="supplementalFiles.length"
      :arrangement-count="arrangementCount"
      :users="assignmentUsers"
      :assigned="context.assigned"
      :blocked="blocked"
      :arrangements-ready="ready && context.canAssign && !supplementLoading && !supplementVisible"
      :save="saveAssignment"
      @saved="onSaved"
    >
      <template #actions="{ disabled }">
        <slot name="actions" :disabled="disabled"></slot>
      </template>
      <template #relation-arrangements="{ disabled }">
        <div class="relation-toolbar">
          <el-button v-if="canSupplement" :disabled="disabled || supplementLoading" :loading="supplementLoading" @click="openSupplement">补充关联文件</el-button>
          <span v-if="ready">原有关联 {{ relations.length - removedRelatedMasterIds.length }} 份 · 本次补充 {{ supplementalFiles.length }} 份 · 移除 {{ removedRelatedMasterIds.length }} 份</span>
        </div>
        <el-alert v-if="supplementError" :title="supplementError" type="error" :closable="false" />
        <p v-if="error">原有关联文件或整改安排读取失败，请处理上方错误后重新打开当前任务。</p>
        <p v-else-if="!ready">原有关联文件正在加载，请稍候核对。</p>
        <DetailRelationArrangements
          v-if="ready"
          ref="arrangementsRef"
          :context-key="contextKey"
          :relations="displayRelations"
          :users="users"
          :saved="savedArrangements"
          :remediable="canRemediate"
          :removable="canSupplement"
          :disabled="disabled || !ready || !context.canAssign"
          @remove="removeRelation"
          @count-change="arrangementCount = $event"
        />
      </template>
    </SignoffAssignmentPanel>
    <!-- 候选目录由既有选择器按正式来源项目自行读取。 -->
    <DccFileSelector
      v-if="supplementSource && canSupplement"
      v-model="supplementVisible"
      :source="supplementSource"
      purpose="relations"
      supplemental
      :directories="[]"
      :selected="supplementalFiles"
      :locked-relations="relations"
      :load-page="loadSupplementPage"
      :persist="confirmSupplement"
      :open-preview="previewSupplement"
    />
  </ContentWrap>
</template>
<script setup lang="ts">
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { useUserStore } from '@/store/modules/user'
import {
  getSignoffAssignmentContext,
  getControlledFileRelationPermissions,
  type SignoffAssignmentContext
} from '@/api/dcc/controlledFile/applicationRead'
import { assignWorkflowSignoff } from '@/api/dcc/controlledFile/workflowLifecycle'
import { getControlledFile } from '@/api/dcc/controlledFile/workflow'
import {
  listHistoricalRelations,
  listRelationArrangements,
  loadSelectorBrowserPage
} from '@/api/dcc/controlledFile/relations'
import { getSimpleUserList } from '@/api/system/user'
import SignoffAssignmentPanel from '../workflow/SignoffAssignmentPanel.vue'
import DetailRelationArrangements from './DetailRelationArrangements.vue'
import DccFileSelector from '../relations/DccFileSelector.vue'
import type { SelectorSource } from '../relations/DccFileSelector.vue'
import type { FileCandidate, SelectorQuery } from '../relations/selector-state'
import {
  isWorkflowId,
  type SignoffAssignment,
  type ArrangementCommand
} from '../workflow/workflow-actions'
const props = defineProps<{
  fileId: number | string; processInstanceId: string; taskId: string; blocked?: boolean
  departmentNames?: ReadonlyMap<number, string>
  userNames?: ReadonlyMap<number, string>
}>()
const userStore = useUserStore()
const arrangementCount = ref(0)
const assignmentPanelRef = ref<InstanceType<typeof SignoffAssignmentPanel>>()
defineExpose({ scrollToForm: () => assignmentPanelRef.value?.scrollToForm() })
const emit = defineEmits<{
  saved: []
  state: [value: { fileId: string; taskId: string; assigned: boolean | undefined }]
}>()
const context = ref<SignoffAssignmentContext>(),
  error = ref(''),
  loading = ref(false),
  ready = ref(false)
const displayName = (names: ReadonlyMap<number, string> | undefined, id: string) =>
  Array.from(names || []).find(([key]) => String(key) === id)?.[1]?.trim()
const assignmentDepartmentName = computed(() => context.value
  ? displayName(props.departmentNames, context.value.departmentId) || context.value.departmentName?.trim() || '' : '')
const assignmentUsers = computed(() => (context.value?.assigneeOptions || []).map(user => ({
  ...user, name: displayName(props.userNames, user.id) || user.name?.trim() || user.username?.trim() || ''
})))
const users = ref<Array<{ id: string; name: string }>>([])
const relations = ref<Array<{ masterId: string; fileName: string; fileNumber?: string; versionNo: string; defaultAssigneeUserId?: string }>>([])
const savedArrangements = ref<ArrangementCommand[]>([])
const arrangementsRef = ref<InstanceType<typeof DetailRelationArrangements>>()
const supplementSource = ref<SelectorSource>()
const supplementalFiles = ref<Array<FileCandidate & { defaultAssigneeUserId?: string }>>([])
const removedRelatedMasterIds = ref<string[]>([])
const displayRelations = computed(() => [
  ...relations.value.filter(file => !removedRelatedMasterIds.value.includes(file.masterId)).map(file => ({ ...file, supplemental: false })),
  ...supplementalFiles.value.map(file => ({ ...file, supplemental: true }))
])
const removeRelation = (masterId: string) => {
  if (props.blocked || context.value?.assigned || !canSupplement.value || supplementLoading.value || supplementVisible.value) return
  if (relations.value.some(file => file.masterId === masterId)) removedRelatedMasterIds.value.push(masterId)
  supplementalFiles.value = supplementalFiles.value.filter(file => file.masterId !== masterId)
}
const supplementVisible = ref(false), supplementLoading = ref(false), supplementError = ref('')
const canRemediate = computed(() => ['dcc-controlled-file-upload', 'dcc-controlled-file-revision'].includes(context.value?.processDefinitionKey || ''))
const canSupplement = computed(() => ready.value && context.value?.canAssign && !context.value.assigned
  && context.value.controlledFileId === String(props.fileId)
  && context.value.processInstanceId === props.processInstanceId && context.value.taskId === props.taskId
  && ['dcc-controlled-file-upload', 'dcc-controlled-file-revision'].includes(context.value.processDefinitionKey))
const contextKey = computed(() =>
  JSON.stringify([String(props.fileId), props.processInstanceId, props.taskId])
)
let generation = 0
const relationList = (history: Array<{ masterId: string | number; controlledFileId: string | number; fileName: string; fileNumber?: string; versionNo: string }>) => {
  if (!Array.isArray(history) || history.some(row => !isWorkflowId(row.masterId) || !row.fileName || !row.versionNo))
    throw new Error('本次审阅关联版本快照不完整')
  return history.map(row => ({ masterId: String(row.masterId), controlledFileId: String(row.controlledFileId), fileName: row.fileName, fileNumber: row.fileNumber, versionNo: row.versionNo }))
}
// Keep the fixed review version; only the suggested responsible person comes from the latest version.
const withLatestUploaders = async <T extends { masterId: string; controlledFileId: string; fileName: string }>(files: T[]) =>
  Promise.all(files.map(async file => {
    const identity = await getControlledFileRelationPermissions(file.controlledFileId)
    if (identity.masterId !== file.masterId || !identity.latestControlledFileId)
      throw new Error(`无法确认《${file.fileName}》对应的最新版本，请重新打开当前任务；仍有问题时请联系管理员核对。`)
    const latest = await getControlledFile(identity.latestControlledFileId)
    if (String(latest.id) !== identity.latestControlledFileId || String(latest.masterId) !== file.masterId
      || !isWorkflowId(latest.requesterId))
      throw new Error(`${file.fileName}的最新版本上传人缺失或版本不匹配`)
    const uploader = String(latest.requesterId)
    if (!users.value.some(user => user.id === uploader))
      throw new Error(`${file.fileName}的最新版本上传人不在可选人员中，请核对账号`)
    return { ...file, defaultAssigneeUserId: uploader }
  }))
onBeforeUnmount(() => {
  generation++
})
watch(
  contextKey,
  async () => {
    const token = ++generation
    context.value = undefined
    error.value = ''
    loading.value = true
    ready.value = false
    relations.value = []
    users.value = []
    savedArrangements.value = []
    arrangementCount.value = 0
    supplementSource.value = undefined
    supplementalFiles.value = []
    removedRelatedMasterIds.value = []
    supplementVisible.value = false
    supplementLoading.value = false
    supplementError.value = ''
    emit('state', { fileId: String(props.fileId), taskId: props.taskId, assigned: undefined })
    try {
      const result = await getSignoffAssignmentContext(props.fileId, props.taskId)
      if (token !== generation) return
      if (result.controlledFileId !== String(props.fileId) || result.taskId !== props.taskId)
        throw new Error('会签响应不属于当前文件和任务')
      if (result.processInstanceId !== props.processInstanceId)
        throw new Error('会签任务不属于当前申请流程')
      if (!['dcc-controlled-file-upload', 'dcc-controlled-file-revision', 'dcc-controlled-file-obsolete'].includes(result.processDefinitionKey))
        throw new Error('会签任务缺少准确的当前流程类型')
      context.value = result
      emit('state', {
        fileId: result.controlledFileId,
        taskId: result.taskId,
        assigned: result.assigned
      })
      if (result.assigned) return
      if (!result.assigned && !result.canAssign) throw new Error('当前任务不允许本账号指派')
      if (!canRemediate.value) {
        const history = await listHistoricalRelations(result.controlledFileId,
          result.processDefinitionKey === 'dcc-controlled-file-obsolete'
            ? { processInstanceId: result.processInstanceId, taskId: result.taskId } : undefined)
        if (token !== generation) return
        relations.value = relationList(history)
        ready.value = true
        return
      }
      const [history, people, saved] = await Promise.all([
        listHistoricalRelations(result.controlledFileId),
        getSimpleUserList(),
        listRelationArrangements(result.controlledFileId, result.processInstanceId)
      ])
      if (token !== generation) return
      users.value = people.map((person) => {
        if (!isWorkflowId(person.id) || !person.nickname) throw new Error('整改负责人账号信息不完整或无效，请重新打开当前任务；仍有问题时请联系管理员核对。')
        return { id: String(person.id), name: person.nickname }
      })
      const files = await withLatestUploaders(relationList(history))
      if (token !== generation) return
      relations.value = files
      savedArrangements.value = saved
      ready.value = true
    } catch (cause) {
      if (token === generation) error.value = cause instanceof Error ? cause.message : String(cause)
    } finally {
      if (token === generation) loading.value = false
    }
  },
  { immediate: true, flush: 'sync' }
)
const openSupplement = async () => {
  const current = context.value
  if (!canSupplement.value || supplementLoading.value || !current) return
  const token = generation, key = contextKey.value, fileId = current.controlledFileId
  supplementLoading.value = true; supplementError.value = ''
  try {
    const file = await getControlledFileRelationPermissions(fileId)
    if (token !== generation || key !== contextKey.value || !canSupplement.value) return
    if (file.controlledFileId !== fileId) throw new Error('后补关联来源不属于当前文件和任务')
    supplementSource.value = {
      contextKey: key, controlledFileId: file.controlledFileId, tenantId: file.tenantId,
      masterId: file.masterId, projectId: file.projectId, projectName: file.projectName,
      folderId: file.projectFolderId ?? undefined, folderName: file.projectFolderName ?? '未记录',
      fileName: file.fileName, fileNumber: file.fileNumber, versionNo: file.versionNo
    }
    supplementVisible.value = true
  } catch (cause) {
    if (token === generation) supplementError.value = cause instanceof Error ? cause.message : String(cause)
  } finally { if (token === generation) supplementLoading.value = false }
}
const currentSupplementSource = () => {
  const source = supplementSource.value
  if (!canSupplement.value || !supplementVisible.value || !source || source.contextKey !== contextKey.value)
    throw new Error('后补关联上下文已变化，请重新打开当前任务选择器')
  return source
}
const loadSupplementPage = (query: SelectorQuery) => {
  const source = currentSupplementSource()
  return loadSelectorBrowserPage(source.tenantId, { ...query, projectId: source.projectId })
}
const confirmSupplement = async (rows: FileCandidate[]) => {
  const source = currentSupplementSource(), masters = new Set<string>()
  const selected = rows.map(row => {
    if (row.tenantId !== source.tenantId || row.projectId !== source.projectId
      || typeof row.controlledFileId !== 'string' || !isWorkflowId(row.controlledFileId)
      || typeof row.masterId !== 'string' || !isWorkflowId(row.masterId)
      || row.masterId === source.masterId || relations.value.some(file => file.masterId === row.masterId) || masters.has(row.masterId)
      || !row.controlled || row.status !== 'ACTIVE' || row.pendingEffect || !row.executable || !row.canPreview)
      throw new Error('只能后补当前项目中有正文查看权限的其他已生效固定版本，且不能重复')
    masters.add(row.masterId)
    return { ...row }
  })
  const token = generation
  const files = await withLatestUploaders(selected)
  if (token !== generation) throw new Error('指派上下文已变化，请重新读取')
  supplementalFiles.value = files
}
const previewSupplement = async (row: FileCandidate) => {
  const source = currentSupplementSource()
  if (row.tenantId !== source.tenantId || row.projectId !== source.projectId
    || !isWorkflowId(row.controlledFileId) || !row.canPreview)
    throw new Error('没有当前项目所选固定版本的正文查看权限')
  const opened = window.open(`/dcc/controlled-file/detail/${row.controlledFileId}?viewer=1&from=relation-selector`, '_blank')
  if (!opened) throw new Error('预览窗口未能打开，请允许此站点打开新窗口')
  opened.opener = null
}
const saveAssignment = async (request: SignoffAssignment) => {
  const current = context.value
  if (
    !current ||
    !ready.value ||
    supplementLoading.value || supplementVisible.value ||
    !current.canAssign ||
    (canRemediate.value && !arrangementsRef.value) ||
    request.taskId !== current.taskId ||
    current.taskId !== props.taskId ||
    current.controlledFileId !== String(props.fileId) ||
    current.processInstanceId !== props.processInstanceId
  )
    throw new Error('指派上下文已变化，请重新读取')
  if (!Array.isArray(request.assigneeUserIds) || !request.assigneeUserIds.length
    || new Set(request.assigneeUserIds.map(String)).size !== request.assigneeUserIds.length
    || request.assigneeUserIds.some(id => !current.assigneeOptions.some(user => String(user.id) === String(id))))
    throw new Error('请从当前正式候选目录选择一名或多名会签人，可包含本人')
  const payload = { ...request }
  if (removedRelatedMasterIds.value.length) payload.removedRelatedMasterIds = [...removedRelatedMasterIds.value]
  if (supplementalFiles.value.length)
    payload.supplementalRelatedControlledFileIds = supplementalFiles.value.map(file => file.controlledFileId)
  else delete payload.supplementalRelatedControlledFileIds
  if (canRemediate.value) {
    const relationArrangements = arrangementsRef.value!.validate()
    return assignWorkflowSignoff(current.controlledFileId, { ...payload, relationArrangements })
  }
  delete payload.relationArrangements
  return assignWorkflowSignoff(current.controlledFileId, payload)
}
const onSaved = (value: { fileId: number | string; processInstanceId: string; taskId: string }) => {
  if (
    String(value.fileId) === String(props.fileId) &&
    value.processInstanceId === props.processInstanceId &&
    value.taskId === props.taskId
  ) {
    if (context.value) context.value.assigned = true
    emit('state', { fileId: String(value.fileId), taskId: value.taskId, assigned: true })
    emit('saved')
  }
}
</script>

<style scoped>
.relation-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin-bottom: 12px; }
.relation-toolbar span { color: var(--el-text-color-secondary); font-size: 13px; }
</style>
