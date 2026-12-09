<!-- MES 工艺路线编辑页面 -->
<template>
  <ContentWrap
    v-loading="routeVersionChecking"
    :inert="routeVersionChecking || undefined"
    class="route-edit-page"
  >
    <el-alert
      v-if="routeEditBlockingError"
      class="route-edit-page__error"
      type="error"
      :title="routeEditBlockingError"
      :closable="false"
      show-icon
    >
      <template #default>
        <div class="route-edit-page__error-content">
          <span v-if="routeIdInvalidError">请从工艺流程列表选择有效路线后再进入编辑。</span>
          <span v-else>请根据上述错误处理后重新加载。</span>
          <el-button v-if="!routeIdInvalidError" type="primary" @click="loadRoute">
            重新加载
          </el-button>
          <el-button type="primary" link @click="handleBackToList">
            <Icon icon="ep:arrow-left" class="mr-5px" />
            返回
          </el-button>
        </div>
      </template>
    </el-alert>
    <RouteFormContent
      v-else-if="routeVersionStateReady"
      ref="contentRef"
      mode="page"
      :basic-readonly="true"
      :page-editing="isRouteEditing"
      :target-route-process-id="targetRouteProcessId"
      :route-version-edit-context="routeVersionEditContext"
      :route-version-action-loading="routeVersionActionLoading"
      @back="handleBackToList"
      @request-candidate-edit="handleEditProductionConfig"
      @request-route-version-submit="handleSubmitRouteCandidateVersion"
      @success="handleSaved"
      @name-draft-saved="handleNameDraftSaved"
    />
    <div
      v-if="routeVersionStateReady && !routeEditBlockingError && !['flow', 'basic', 'product', 'dcc'].includes(activeRouteTab)"
      class="route-edit-page__actions"
    >
      <el-button
        type="primary"
        :disabled="contentRef?.formLoading"
        @click="contentRef?.handleSubmitRequest()"
      >
        保 存
      </el-button>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ElMessageBox } from 'element-plus'
import type { RouteLocationNormalizedLoaded } from 'vue-router'
import {
  ProRouteApi,
  type ProRouteVersionVO,
  type ProRouteVersionLifecycleStatus,
  type RouteVersionEditContext
} from '@/api/mes/pro/route'
import RouteFormContent from './RouteFormContent.vue'
import { submitRouteVersionWithTreeReview } from './routeTreePublish'
import {
  buildRouteCandidateEditQuery,
  ensureSameSourceDraftCandidateForProductionConfig
} from './routeCandidateEntry'
import { isRouteConfirmCancel, resolveRouteOperationErrorMessage } from './routeError'
import { useTagsViewStore } from '@/store/modules/tagsView'
import { parsePositiveRouteQueryId } from '@/utils/routeQueryId'

defineOptions({ name: 'MesProRouteEdit' })

const route = useRoute()
const router = useRouter()
const message = useMessage()
const tagsViewStore = useTagsViewStore()
const contentRef = ref<InstanceType<typeof RouteFormContent>>()
const loadedRouteRequestKey = ref<string>()
let loadedRouteContent: InstanceType<typeof RouteFormContent> | undefined
const routeVersionActionLoading = ref(false)
const routeLoadError = ref('')
const routeVersionChecking = ref(true)
const routeVersionStateReady = ref(false)
let routeLoadSequence = 0
const LIST_EDIT_ROUTE_DRAFT_ORIGIN = 'list-edit'
const LIST_EDIT_DISCARD_ON_UNSAVED_EXIT = '1'
const INVALID_ROUTE_EDIT_MESSAGE = '编辑工艺路线失败：缺少有效路线编号'

const routeId = computed(() => parsePositiveRouteQueryId(route.params.id || route.query.id))
const isCurrentRouteEditPage = computed(() => route.name === 'MesProRouteEdit')
const routeIdInvalidError = computed(() =>
  isCurrentRouteEditPage.value && !routeId.value
    ? INVALID_ROUTE_EDIT_MESSAGE
    : ''
)
const routeEditBlockingError = computed(() => routeIdInvalidError.value || routeLoadError.value)
const normalizeRouteQueryText = (value: unknown) => {
  if (Array.isArray(value)) return value[0] ? String(value[0]) : ''
  return value ? String(value) : ''
}
const routeDraftOrigin = computed(() => normalizeRouteQueryText(route.query.routeDraftOrigin))
const isRouteEditing = computed(() => normalizeRouteQueryText(route.query.routeEditMode) === 'edit')
const discardOnUnsavedExit = computed(() => normalizeRouteQueryText(route.query.discardOnUnsavedExit))
const targetRouteProcessId = computed(() => {
  return parsePositiveRouteQueryId(route.query.routeProcessId)
})
const routeVersionEditContext = computed<RouteVersionEditContext | undefined>(() => {
  const routeVersionId = parsePositiveRouteQueryId(route.query.routeVersionId)
  if (!routeVersionId) {
    return undefined
  }
  const versionNo = normalizeRouteQueryText(route.query.routeVersionNo)
  const lifecycleStatus = normalizeRouteQueryText(
    route.query.routeVersionStatus
  ) as ProRouteVersionLifecycleStatus
  if (!versionNo || !lifecycleStatus) {
    throw new Error('编辑候选版本失败：缺少路线版本上下文')
  }
  return { routeVersionId, versionNo, lifecycleStatus }
})
const initialTab = computed(() => {
  const tab = String(route.query.tab || '')
  if (['basic', 'flow', 'product', 'dcc'].includes(tab)) {
    return tab as 'basic' | 'flow' | 'product' | 'dcc'
  }
  return 'flow'
})
const activeRouteTab = computed(() => contentRef.value?.getActiveTab() ?? initialTab.value)
const routeVersionEditContextKey = computed(() => {
  const context = routeVersionEditContext.value
  return context
    ? `${context.routeVersionId}:${context.versionNo}:${context.lifecycleStatus}`
    : 'active'
})
const listEditCandidateDraftSaved = ref(false)
const listEditCandidateDraftDiscarded = ref(false)
const routeLeaveAlreadyConfirmed = ref(false)
const routeEditTabSnapshot = ref<RouteLocationNormalizedLoaded>()
const routeEditTabSynced = ref(false)
const routeCandidateDraftKey = computed(
  () => `${routeId.value}:${routeVersionEditContextKey.value}:${routeDraftOrigin.value}:${discardOnUnsavedExit.value}`
)
const isListEditCandidateDraftExitGuardEnabled = computed(
  () =>
    routeDraftOrigin.value === LIST_EDIT_ROUTE_DRAFT_ORIGIN &&
    discardOnUnsavedExit.value === LIST_EDIT_DISCARD_ON_UNSAVED_EXIT
)
const hasRouteCandidateDraftChanges = () =>
  Boolean(contentRef.value?.hasRouteCandidateDraftChanges?.())
const shouldPromptUnsavedCandidateDraftBeforeExit = computed(() => {
  const context = routeVersionEditContext.value
  return (
    isRouteEditing.value && context?.lifecycleStatus === 'DRAFT' &&
    hasRouteCandidateDraftChanges()
  )
})
const shouldDiscardListEditCandidateDraftBeforeExit = computed(() => {
  const context = routeVersionEditContext.value
  return (
    isRouteEditing.value && context?.lifecycleStatus === 'DRAFT' &&
    isListEditCandidateDraftExitGuardEnabled.value &&
    !listEditCandidateDraftSaved.value &&
    !listEditCandidateDraftDiscarded.value
  )
})
const buildRouteRequestKey = () =>
  `${routeId.value}:${initialTab.value}:${routeVersionEditContextKey.value}:${isRouteEditing.value}`

const hasRouteEditTopTag = () => {
  const routeEditIdentity = tagsViewStore.getViewIdentity(route)
  return tagsViewStore.getVisitedViews.some(
    (visitedView) => tagsViewStore.getViewIdentity(visitedView) === routeEditIdentity
  )
}

const syncRouteEditTopTag = () => {
  if (!routeEditTabSynced.value || !hasRouteEditTopTag()) {
    routeEditTabSnapshot.value = tagsViewStore.replaceActiveMenuView(route)
    routeEditTabSynced.value = true
    return
  }
  tagsViewStore.updateVisitedView(route)
}

const restoreRouteEditTopTag = () => {
  if (!routeEditTabSynced.value) return
  tagsViewStore.restoreActiveMenuView(route, routeEditTabSnapshot.value)
  routeEditTabSnapshot.value = undefined
  routeEditTabSynced.value = false
}

type SubmitRouteCandidateVersionOptions = {
  confirmMessage?: string
  confirmTitle?: string
}

const resolveRoutePublishSuccessMessage = (version: ProRouteVersionVO | undefined) => {
  if (version?.lifecycleStatus === 'PENDING_APPROVAL') {
    return '候选版本已提交发布，等待审批'
  }
  if (version?.lifecycleStatus === 'ACTIVE') {
    return '候选版本已提交并发布生效'
  }
  return '候选版本已提交，发布策略已执行'
}

const buildPostSubmitPublishQuery = (version: ProRouteVersionVO) => {
  const nextQuery = { ...route.query }
  delete nextQuery.routeEditMode
  delete nextQuery.routeDraftOrigin
  delete nextQuery.discardOnUnsavedExit
  if (version.lifecycleStatus === 'ACTIVE') {
    delete nextQuery.routeVersionId
    delete nextQuery.routeVersionNo
    delete nextQuery.routeVersionStatus
    return nextQuery
  }
  nextQuery.routeVersionId = String(version.id)
  nextQuery.routeVersionNo = version.versionNo
  nextQuery.routeVersionStatus = version.lifecycleStatus
  return nextQuery
}

const syncRouteQueryAfterLatestSubmitStatus = async (latestVersion: ProRouteVersionVO) => {
  await router.replace({
    name: 'MesProRouteEdit',
    params: { id: routeId.value },
    query: buildPostSubmitPublishQuery(latestVersion)
  })
}

const loadRoute = async () => {
  const sequence = ++routeLoadSequence
  if (!isCurrentRouteEditPage.value) {
    routeLoadError.value = ''
    loadedRouteRequestKey.value = undefined
    routeVersionStateReady.value = false
    routeVersionChecking.value = false
    return
  }
  if (routeIdInvalidError.value) {
    routeLoadError.value = ''
    loadedRouteRequestKey.value = undefined
    routeVersionStateReady.value = false
    routeVersionChecking.value = false
    return
  }
  const nextRouteRequestKey = buildRouteRequestKey()
  const requestedRouteId = routeId.value
  const context = routeVersionEditContext.value
  const editing = isRouteEditing.value
  routeVersionChecking.value = true
  try {
    // 地址和缓存中的 DRAFT 仅是进入页面时的状态；重新进入时以服务端版本为准。
    if (context) {
      const latestVersion = await ProRouteApi.getRouteVersion(context.routeVersionId)
      if (sequence !== routeLoadSequence) return
      if (String(latestVersion.routeId) !== String(requestedRouteId)) {
        throw new Error('加载工艺流程失败：版本不属于当前路线')
      }
      if (latestVersion.lifecycleStatus === 'CANCELLED') {
        throw new Error('该候选版本草稿已取消，请返回工艺流程，从流程树重新打开有效版本。')
      }
      if (editing && latestVersion.lifecycleStatus !== 'DRAFT') {
        throw new Error('该版本已不再是草稿，请返回工艺流程，从流程树重新打开当前版本。')
      }
    }
    if (sequence !== routeLoadSequence) return
    if (
      !routeLoadError.value &&
      loadedRouteRequestKey.value === nextRouteRequestKey &&
      loadedRouteContent === contentRef.value
    ) {
      return
    }
    routeLoadError.value = ''
    routeVersionStateReady.value = true
    await nextTick()
    if (sequence !== routeLoadSequence) return
    const content = contentRef.value
    if (!content) throw new Error('编辑工艺路线失败：表单组件未加载')
    await content.open('update', requestedRouteId, initialTab.value)
    if (sequence !== routeLoadSequence) return
    loadedRouteContent = content
    loadedRouteRequestKey.value = nextRouteRequestKey
    // 热更新期间表单可能已重建，旧实例完成加载不能代表新实例已初始化。
    if (contentRef.value && contentRef.value !== content) {
      await loadRoute()
    }
  } catch (error) {
    if (sequence !== routeLoadSequence) return
    const errorMessage = resolveRouteOperationErrorMessage(
      error,
      '加载工艺流程失败，请查看后端返回错误'
    )
    routeLoadError.value = errorMessage
    loadedRouteRequestKey.value = undefined
    message.error(errorMessage)
  } finally {
    if (sequence === routeLoadSequence) routeVersionChecking.value = false
  }
}

const submitRouteCandidateVersion = async (options: SubmitRouteCandidateVersionOptions = {}) => {
  const context = routeVersionEditContext.value
  if (!context || context.lifecycleStatus !== 'DRAFT') {
    message.error('提交候选版本失败：只有草稿候选版本允许提交发布。')
    return
  }
  routeVersionActionLoading.value = true
  try {
    const latestVersion = await ProRouteApi.getRouteVersion(context.routeVersionId)
    if (latestVersion.lifecycleStatus !== 'DRAFT') {
      if (latestVersion.active || latestVersion.lifecycleStatus === 'ACTIVE') {
        message.success('候选版本已发布生效，无需重复提交')
      } else {
        message.warning(
          `提交候选版本已取消：当前版本状态为${latestVersion.lifecycleStatus}，只有草稿候选版本允许提交发布。`
        )
      }
      await syncRouteQueryAfterLatestSubmitStatus(latestVersion)
      return
    }
    await message.confirm(
      options.confirmMessage ||
        '提交后当前候选版本将进入审批阶段；审批通过后自动发布生效，本次候选版本中的多项生产配置会统一发布。是否继续？',
      options.confirmTitle || '提交发布'
    )
    const nextVersion = await submitRouteVersionWithTreeReview(latestVersion)
    message.success(resolveRoutePublishSuccessMessage(nextVersion))
    await router.replace({
      name: 'MesProRouteEdit',
      params: { id: routeId.value },
      query: buildPostSubmitPublishQuery(nextVersion)
    })
  } catch (error) {
    if (isRouteConfirmCancel(error)) return
    message.error(resolveRouteOperationErrorMessage(error, '提交候选版本失败，请查看后端返回错误'))
  } finally {
    routeVersionActionLoading.value = false
  }
}

const markListEditCandidateDraftSaved = () => {
  if (routeDraftOrigin.value === LIST_EDIT_ROUTE_DRAFT_ORIGIN) {
    listEditCandidateDraftSaved.value = true
  }
}

const clearListEditDraftExitQuery = async () => {
  if (
    routeDraftOrigin.value !== LIST_EDIT_ROUTE_DRAFT_ORIGIN &&
    discardOnUnsavedExit.value !== LIST_EDIT_DISCARD_ON_UNSAVED_EXIT
  ) {
    return
  }
  const nextQuery = { ...route.query }
  delete nextQuery.routeDraftOrigin
  delete nextQuery.discardOnUnsavedExit
  await router.replace({
    name: 'MesProRouteEdit',
    params: { id: routeId.value },
    query: nextQuery
  })
}

const handleSaved = async () => {
  markListEditCandidateDraftSaved()
  await clearListEditDraftExitQuery()
}

const handleNameDraftSaved = async (candidate: ProRouteVersionVO) => {
  await router.replace({
    name: 'MesProRouteEdit',
    params: { id: routeId.value },
    query: buildRouteCandidateEditQuery(candidate, { ...route.query, tab: 'basic' })
  })
}

const handleEditProductionConfig = async () => {
  if (!routeId.value) {
    message.error('进入候选版本失败：缺少有效路线编号')
    return
  }
  routeVersionActionLoading.value = true
  try {
    const candidateResult = await ensureSameSourceDraftCandidateForProductionConfig({
      routeId: routeId.value,
      actionName: '编辑生产配置',
      changeReason: '生产配置编辑创建候选版本',
      confirm: (content, title) => message.confirm(content, title),
      success: (content) => message.success(content),
      existingConfirmMessage:
        '当前路线已有草稿候选版本。确认后进入该候选版本，后续修改会合并到同一个候选版本，发布前不影响生效版本。是否继续？',
      existingConfirmTitle: '进入候选版本',
      createConfirmMessage:
        '生效版本为只读。确认后创建候选版本，后续生产配置修改会在候选版本中连续编辑，发布前不影响生效版本。是否继续？',
      createConfirmTitle: '创建候选版本',
      existingSuccessMessage: '正在进入候选版本编辑',
      createdSuccessMessage: '候选版本已创建，正在进入编辑'
    })
    if (!candidateResult) return
    await router.push({
      name: 'MesProRouteEdit',
      params: { id: routeId.value },
      query: buildRouteCandidateEditQuery(candidateResult.candidate, {
        ...route.query,
        tab: contentRef.value?.isProductTabActive ? 'product' : activeRouteTab.value || initialTab.value || 'flow'
      })
    })
  } catch (error) {
    message.error(resolveRouteOperationErrorMessage(error, '进入候选版本失败，请查看后端返回错误'))
  } finally {
    routeVersionActionLoading.value = false
  }
}

const handleSubmitRouteCandidateVersion = async () => {
  await submitRouteCandidateVersion({
    confirmMessage:
      '提交后当前候选版本将进入审批阶段；审批通过后自动发布生效，本次候选版本中的多项生产配置会统一发布。是否继续？',
    confirmTitle: '提交发布'
  })
}

const discardListEditCandidateDraft = async (notify = true) => {
  const context = routeVersionEditContext.value
  if (!context) {
    message.error('退出候选版本失败：缺少路线版本上下文')
    return false
  }
  routeVersionActionLoading.value = true
  try {
    const latestVersion = await ProRouteApi.getRouteVersion(context.routeVersionId)
    if (latestVersion.lifecycleStatus !== 'CANCELLED') {
      const result = await ProRouteApi.cancelRouteCandidateVersion(context.routeVersionId, true)
      if (result.lifecycleStatus !== 'CANCELLED') {
        listEditCandidateDraftSaved.value = true
        contentRef.value?.discardRouteCandidateDraftChanges?.()
        message.info('候选版本已被保存或状态已变更，已保留该版本，仅放弃本页未保存修改')
        return true
      }
    }
    contentRef.value?.discardRouteCandidateDraftChanges?.()
    listEditCandidateDraftDiscarded.value = true
    if (notify) message.success('未保存的候选版本草稿已丢弃')
    return true
  } catch (error) {
    message.error(resolveRouteOperationErrorMessage(error, '丢弃候选版本草稿失败，请查看后端返回错误'))
    return false
  } finally {
    routeVersionActionLoading.value = false
  }
}

const confirmUnsavedCandidateDraftBeforeExit = async () => {
  if (
    shouldPromptUnsavedCandidateDraftBeforeExit.value ||
    shouldDiscardListEditCandidateDraftBeforeExit.value
  ) {
    const context = routeVersionEditContext.value
    if (!context) {
      message.error('退出候选版本失败：缺少路线版本上下文')
      return false
    }
    try {
      const latestVersion = await ProRouteApi.getRouteVersion(context.routeVersionId)
      if (latestVersion.lifecycleStatus === 'CANCELLED') {
        contentRef.value?.discardRouteCandidateDraftChanges?.()
        listEditCandidateDraftDiscarded.value = true
        return true
      }
      if (latestVersion.lastSavedBy != null || latestVersion.lifecycleStatus !== 'DRAFT') {
        listEditCandidateDraftSaved.value = true
      }
    } catch (error) {
      message.error(resolveRouteOperationErrorMessage(error, '读取候选版本状态失败，请查看后端返回错误'))
      return false
    }
  }
  if (!shouldPromptUnsavedCandidateDraftBeforeExit.value) {
    if (shouldDiscardListEditCandidateDraftBeforeExit.value) {
      return await discardListEditCandidateDraft(false)
    }
    return undefined
  }
  const context = routeVersionEditContext.value
  const content = contentRef.value
  if (!context) {
    message.error('退出候选版本失败：缺少路线版本上下文')
    return false
  }
  if (!content?.submitForm) {
    message.error('保存候选草稿失败：表单组件未加载')
    return false
  }
  try {
    await ElMessageBox.confirm(
      shouldDiscardListEditCandidateDraftBeforeExit.value
        ? '当前候选版本还没有保存，是否保存？选择“不保存”会自动丢弃本次列表编辑创建的候选版本。'
        : '当前草稿有未保存修改，是否保存？选择“不保存”会放弃当前页面未保存的修改，已有草稿会保留。',
      '退出确认',
      {
        confirmButtonText: '保存',
        cancelButtonText: '不保存',
        distinguishCancelAndClose: true,
        type: 'warning'
      }
    )
    await content.submitForm()
    markListEditCandidateDraftSaved()
    return true
  } catch (error) {
    if (error === 'cancel') {
      if (shouldDiscardListEditCandidateDraftBeforeExit.value) {
        return await discardListEditCandidateDraft()
      } else {
        content.discardRouteCandidateDraftChanges?.()
        message.success('未保存的草稿修改已放弃')
        return true
      }
    }
    if (error === 'close') {
      return false
    }
    message.error(resolveRouteOperationErrorMessage(error, '保存候选草稿失败，请查看后端返回错误'))
    return false
  }
}

const confirmRouteEditPageLeave = async () => {
  const unsavedCandidateResult = await confirmUnsavedCandidateDraftBeforeExit()
  if (unsavedCandidateResult !== undefined) {
    return unsavedCandidateResult
  }
  const content = contentRef.value
  if (!content?.confirmFlowGraphDraftSaveBeforeExit) return true
  return await content.confirmFlowGraphDraftSaveBeforeExit()
}

const handleBackToList = async () => {
  const canLeave = await confirmRouteEditPageLeave()
  if (canLeave === false) return
  routeLeaveAlreadyConfirmed.value = true
  try {
    restoreRouteEditTopTag()
    await router.push('/mes/pro/route')
  } finally {
    routeLeaveAlreadyConfirmed.value = false
  }
}

onBeforeRouteLeave(async (to) => {
  if (routeLeaveAlreadyConfirmed.value) {
    routeLeaveAlreadyConfirmed.value = false
    return true
  }
  const canLeave = await confirmRouteEditPageLeave()
  if (canLeave && to.path === String(route.meta.activeMenu || '')) {
    restoreRouteEditTopTag()
  }
  return canLeave
})

onMounted(() => {
  void nextTick(syncRouteEditTopTag)
})

onActivated(() => {
  void nextTick(syncRouteEditTopTag)
  void loadRoute()
})

watch(
  () => route.fullPath,
  () => {
    if (routeEditTabSynced.value) {
      tagsViewStore.updateVisitedView(route)
    }
  }
)

watch(
  routeCandidateDraftKey,
  () => {
    listEditCandidateDraftSaved.value = false
    listEditCandidateDraftDiscarded.value = false
  },
  { immediate: true }
)

watch(
  () => [isCurrentRouteEditPage.value, routeId.value, initialTab.value, routeVersionEditContextKey.value, isRouteEditing.value],
  async () => {
    await loadRoute()
  },
  { immediate: true }
)

watch(
  contentRef,
  (content) => {
    if (content && loadedRouteRequestKey.value && content !== loadedRouteContent) {
      void loadRoute()
    }
  },
  { flush: 'post' }
)
</script>

<style scoped lang="scss">
.route-edit-page {
  min-height: calc(100vh - var(--top-tool-height) - var(--tags-view-height) - 35px);
}

.route-edit-page__error {
  margin: 8px 0;
}

.route-edit-page__error-content {
  display: flex;
  align-items: center;
  gap: 12px;
  color: #4b5563;
}

.route-edit-page__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 16px 10px 0;
}
</style>
