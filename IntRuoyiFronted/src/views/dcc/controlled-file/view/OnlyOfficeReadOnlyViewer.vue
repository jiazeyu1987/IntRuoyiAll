<template>
  <div class="onlyoffice-viewer-shell" :class="{ 'onlyoffice-viewer-shell--compact': compact }">
    <div v-if="isWordDocument" class="office-navigation" data-testid="office-navigation">
      <div class="office-navigation__group">
        <el-input v-model="searchQuery" size="small" aria-label="正文搜索关键词" placeholder="搜索正文" @keyup.enter="searchDocument(0)" />
        <el-button size="small" :disabled="!navigationReady || navigationBusy || !searchQuery.trim()" @click="searchDocument(0)">搜索</el-button>
        <el-button size="small" :disabled="!hasCurrentMatches || navigationBusy" @click="searchDocument(matchIndex - 1)">上一处</el-button>
        <el-button size="small" :disabled="!hasCurrentMatches || navigationBusy" @click="searchDocument(matchIndex + 1)">下一处</el-button>
        <span role="status">{{ navigationMessage }}</span>
      </div>
      <div class="office-navigation__group">
        <el-button size="small" :disabled="!navigationReady || navigationBusy || currentPage <= 1" @click="goToPage(currentPage - 1)">上一页</el-button>
        <span>第 {{ currentPage }} / {{ pageCount }} 页</span>
        <el-button size="small" :disabled="!navigationReady || navigationBusy || currentPage >= pageCount" @click="goToPage(currentPage + 1)">下一页</el-button>
        <el-input v-model="pageInput" size="small" class="office-navigation__page" aria-label="正文页码" inputmode="numeric" @keyup.enter="goToPage(Number(pageInput))" />
        <el-button size="small" :disabled="!navigationReady || navigationBusy" @click="goToPage(Number(pageInput))">跳转</el-button>
      </div>
      <span v-if="navigationError" role="alert">{{ navigationError }}</span>
    </div>
    <el-alert
      v-if="errorMessage"
      :closable="false"
      class="mb-16px"
      show-icon
      type="error"
      :title="errorMessage"
    />
    <div v-else class="onlyoffice-viewer-frame">
      <div class="onlyoffice-viewer-toolbar">
        <div class="onlyoffice-viewer-toolbar__hint">
          <span>Ctrl + 滚轮可缩放预览</span>
          <span>仅调整查看比例和方向；分页、正文搜索使用文档内工具</span>
        </div>
        <div class="onlyoffice-viewer-toolbar__actions">
          <el-button
            text
            bg
            size="small"
            aria-label="缩小预览"
            :disabled="!canZoomOut"
            @click="decreaseZoom"
          >
            缩小
          </el-button>
          <el-button text bg size="small" aria-label="旋转预览" @click="rotatePreview">旋转</el-button>
          <el-button text bg size="small" aria-label="复原预览" :disabled="previewRotationDegrees === 0 && previewZoomValue === DEFAULT_ZOOM_VALUE" @click="resetView">复原</el-button>
          <span class="onlyoffice-viewer-toolbar__rotation" aria-live="polite">{{ previewRotationDegrees }}°</span>
          <div class="onlyoffice-viewer-toolbar__value">{{ previewZoomLabel }}</div>
          <el-button
            text
            bg
            size="small"
            aria-label="重置缩放"
            :disabled="previewZoomValue === DEFAULT_ZOOM_VALUE"
            @click="resetZoom"
          >
            重置
          </el-button>
          <el-button
            text
            bg
            size="small"
            aria-label="放大预览"
            :disabled="!canZoomIn"
            @click="increaseZoom"
          >
            放大
          </el-button>
        </div>
      </div>
      <div
        class="onlyoffice-viewer-frame__stage"
        ref="stageRef"
        @mouseenter="isPointerInsideStage = true"
        @mouseleave="handleStageLeave"
        @wheel="handleWheelZoom"
      >
        <div v-if="wheelZoomArmed" class="onlyoffice-viewer-frame__wheel-mask">
          滚轮缩放已激活
        </div>
        <div class="onlyoffice-viewer-frame__scroll" :class="{ 'onlyoffice-viewer-frame__scroll--transformed': previewZoomValue !== DEFAULT_ZOOM_VALUE || previewRotationDegrees !== 0 }">
          <div class="onlyoffice-viewer-frame__viewport" :style="viewportStyle">
            <div class="onlyoffice-viewer-frame__scaler" :style="scalerStyle">
              <div
                ref="mountRef"
                :id="containerId"
                class="onlyoffice-viewer-frame__mount"
                :class="{ 'onlyoffice-viewer-frame__mount--wheel-armed': wheelZoomArmed }"
              ></div>
            </div>
          </div>
        </div>
      </div>
      <div
        v-if="watermarkBackground"
        class="onlyoffice-viewer-frame__overlay"
        :style="{ backgroundImage: watermarkBackground }"
      ></div>
      <div
        v-if="watermarkDetail && !hideTraceDetails"
        class="onlyoffice-viewer-frame__watermark"
      >
        <div class="onlyoffice-viewer-frame__watermark-title">
          <span>{{ watermarkLabel }}</span>
          <span>禁止截图/外传</span>
        </div>
        <div>{{ watermarkDetail }}</div>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import { toChineseErrorMessage } from '@/utils/errorMessage'
declare global {
  interface Window {
    DocsAPI?: {
      DocEditor: new (id: string, config: Record<string, unknown>) => {
        destroyEditor?: () => void
      }
    }
    __dccOnlyOfficeScriptPromise?: Promise<void>
    __dccOnlyOfficeScriptBaseUrl?: string
  }
}

const props = defineProps<{
  hideTraceDetails?: boolean
  compact?: boolean
  baseUrl?: string
  documentUrl?: string
  documentTitle?: string
  watermarkLabel?: string
  watermarkDetail?: string
  watermarkBackground?: string
  unavailableReason?: string
}>()
const emit = defineEmits<{
  opened: [event: { documentUrl: string }]
  error: [event: { documentUrl: string; message: string }]
}>()

const containerId = `dcc-onlyoffice-${Math.random().toString(36).slice(2, 10)}`
const DEFAULT_ZOOM_VALUE = 100
const MIN_ZOOM_VALUE = 60
const MAX_ZOOM_VALUE = 200
const ZOOM_STEP_VALUE = 10
const VIEWER_STAGE_HEIGHT = 720
const errorMessage = ref('')
const mountRef = ref<HTMLDivElement>()
const stageRef = ref<HTMLDivElement>()
const stageWidth = ref(0)
const stageHeight = ref(VIEWER_STAGE_HEIGHT)
let stageResizeObserver: ResizeObserver | null = null
const previewZoomValue = ref(DEFAULT_ZOOM_VALUE)
const previewRotationDegrees = ref(0)
const isPointerInsideStage = ref(false)
const isZoomModifierPressed = ref(false)
let editorInstance: { destroyEditor?: () => void } | null = null
let editorGeneration = 0
let viewerUnmounted = false
const isWordDocument = computed(() => resolveDocumentType(resolveFileExtension(props.documentTitle || props.documentUrl)) === 'word')
const navigationReady = ref(false)
const navigationBusy = ref(false)
const navigationError = ref('')
const searchQuery = ref('')
const searchedQuery = ref('')
const matchCount = ref(0)
const matchIndex = ref(-1)
const currentPage = ref(1)
const pageCount = ref(0)
const pageInput = ref('1')
const hasSearchResult = computed(() => navigationReady.value && !navigationError.value && !!searchedQuery.value && searchedQuery.value === searchQuery.value.trim())
const hasCurrentMatches = computed(() => hasSearchResult.value && matchCount.value > 0)
const navigationMessage = computed(() => !navigationReady.value ? '正文导航加载中' : navigationBusy.value ? '正文导航中…'
  : hasSearchResult.value ? (hasCurrentMatches.value ? `“${searchedQuery.value}”：第 ${matchIndex.value + 1} / ${matchCount.value} 处匹配` : `未找到“${searchedQuery.value}”`) : '')
let navigationWindow: Window | null = null
let navigationRequest = 0
let navigationTimer: ReturnType<typeof setTimeout> | undefined

const sendNavigation = (action: string, data: Record<string, unknown> = {}) => {
  if (!navigationWindow || navigationBusy.value) return
  navigationError.value = ''
  navigationBusy.value = true
  clearTimeout(navigationTimer)
  navigationWindow.postMessage({ type: 'dcc-office-command', id: ++navigationRequest, action, ...data }, window.location.origin)
  navigationTimer = setTimeout(() => {
    navigationBusy.value = false
    navigationError.value = '正文导航响应超时，请重新打开预览'
  }, 15000)
}
const searchDocument = (index: number) => {
  if (!navigationReady.value || navigationBusy.value || !searchQuery.value.trim()) return
  const query = searchQuery.value.trim()
  sendNavigation('search', { query, index: query === searchedQuery.value ? index : 0 })
  searchedQuery.value = query
}
const goToPage = (page: number) => {
  if (!Number.isInteger(page) || page < 1 || page > pageCount.value) {
    navigationError.value = `请输入 1 至 ${pageCount.value} 的页码`
    return
  }
  sendNavigation('page', { page })
}
const handleNavigationMessage = (event: MessageEvent) => {
  if (event.origin !== window.location.origin || event.data?.type !== 'dcc-office-navigation' || !event.source) return
  const editorWindow = stageRef.value?.querySelector('iframe')?.contentWindow
  if (!editorWindow || (event.source as Window).parent !== editorWindow) return
  if (event.data.ready) {
    navigationWindow = event.source as Window
    sendNavigation('state')
    return
  }
  if (event.source !== navigationWindow || event.data.id !== navigationRequest) return
  clearTimeout(navigationTimer)
  navigationBusy.value = false
  const result = event.data.result
  if (!result || result.error) {
    navigationError.value = result?.error || '正文导航未返回有效结果'
    return
  }
  navigationReady.value = true
  pageCount.value = result.total
  currentPage.value = result.current
  pageInput.value = String(result.current)
  if (event.data.action === 'search') {
    matchCount.value = result.count
    matchIndex.value = result.index
  }
}

const onlyOfficeReadOnlyPermissions = {
  edit: false,
  comment: false,
  review: false,
  download: false,
  print: false,
  copy: false
}

const onlyOfficeReadOnlyUser = {
  id: 'dcc-readonly-viewer',
  name: '受控预览'
}

const normalizeZoomValue = (value: number) => {
  if (!Number.isFinite(value)) {
    return DEFAULT_ZOOM_VALUE
  }
  return Math.min(MAX_ZOOM_VALUE, Math.max(MIN_ZOOM_VALUE, Math.round(value)))
}

const previewZoomLabel = computed(() => `${previewZoomValue.value}%`)
const canZoomOut = computed(() => previewZoomValue.value > MIN_ZOOM_VALUE)
const canZoomIn = computed(() => previewZoomValue.value < MAX_ZOOM_VALUE)
const wheelZoomArmed = computed(() => isPointerInsideStage.value && isZoomModifierPressed.value)
const viewportStyle = computed(() => {
  const quarterTurn = previewRotationDegrees.value % 180 !== 0
  const width = stageWidth.value || stageRef.value?.clientWidth || 0
  return {
    width: `${Math.ceil((quarterTurn ? stageHeight.value : width) * previewZoomValue.value / 100)}px`,
    height: `${Math.ceil((quarterTurn ? width : stageHeight.value) * previewZoomValue.value / 100)}px`
  }
})
const scalerStyle = computed(() => {
  const zoomScale = previewZoomValue.value / 100
  const width = stageWidth.value || stageRef.value?.clientWidth || 0
  return {
    width: `${width}px`,
    height: `${stageHeight.value}px`,
    transform: `translate(-50%, -50%) rotate(${previewRotationDegrees.value}deg) scale(${zoomScale})`
  }
})

const trimTrailingSlash = (value?: string) => {
  let output = String(value || '').trim()
  while (output.endsWith('/')) {
    output = output.slice(0, -1)
  }
  return output
}

const resolveFileExtension = (value?: string) => {
  const cleanValue = String(value || '').trim().toLowerCase()
  const index = cleanValue.lastIndexOf('.')
  return index >= 0 ? cleanValue.slice(index + 1) : 'docx'
}

const resolveDocumentType = (extension: string) => {
  if (['xls', 'xlsx', 'ods', 'csv'].includes(extension)) {
    return 'cell'
  }
  if (['ppt', 'pptx', 'odp'].includes(extension)) {
    return 'slide'
  }
  return 'word'
}

const buildDocumentKey = (value: string) => {
  let hash = 0
  for (let index = 0; index < value.length; index += 1) {
    hash = (hash << 5) - hash + value.charCodeAt(index)
    hash |= 0
  }
  return `dcc-${Math.abs(hash)}`
}

const resolveOnlyOfficeErrorMessage = (error: unknown) => {
  if (error instanceof Error && error.message) {
    return toChineseErrorMessage(error.message)
  }
  if (typeof error === 'string' && error.trim()) {
    return toChineseErrorMessage(error.trim())
  }
  return 'OnlyOffice 预览初始化失败'
}

const resolveOnlyOfficeDocumentErrorMessage = (event: unknown) => {
  const eventRecord = event && typeof event === 'object' ? event as Record<string, unknown> : {}
  const dataRecord = eventRecord.data && typeof eventRecord.data === 'object'
    ? eventRecord.data as Record<string, unknown>
    : eventRecord
  const errorCode = dataRecord.errorCode || eventRecord.errorCode
  const errorDescription = dataRecord.errorDescription || eventRecord.errorDescription
  const details = [
    errorCode ? `错误码 ${String(errorCode)}` : '',
    errorDescription ? toChineseErrorMessage(String(errorDescription)) : '预览服务未提供具体原因，请联系管理员'
  ].filter(Boolean).join('，')
  return details ? `OnlyOffice 文档加载失败：${details}` : 'OnlyOffice 文档加载失败'
}

const loadOnlyOfficeScript = async (baseUrl: string) => {
  const scriptBaseUrl = trimTrailingSlash(baseUrl)
  if ((window.DocsAPI?.DocEditor || window.__dccOnlyOfficeScriptPromise) && !window.__dccOnlyOfficeScriptBaseUrl) {
    throw new Error('OnlyOffice 预览服务来源未记录，无法核验当前文档的预览服务')
  }
  if (window.__dccOnlyOfficeScriptBaseUrl && window.__dccOnlyOfficeScriptBaseUrl !== scriptBaseUrl) {
    throw new Error('OnlyOffice 预览服务地址发生变化，不能复用其他服务的预览脚本')
  }
  if (!window.DocsAPI?.DocEditor && !window.__dccOnlyOfficeScriptPromise) {
    window.__dccOnlyOfficeScriptBaseUrl = scriptBaseUrl
    window.__dccOnlyOfficeScriptPromise = new Promise<void>((resolve, reject) => {
      const script = document.createElement('script')
      script.src = `${trimTrailingSlash(baseUrl)}/web-apps/apps/api/documents/api.js`
      script.async = true
      script.onload = () => resolve()
      script.onerror = () => {
        reject(new Error('OnlyOffice 预览脚本加载失败'))
      }
      document.head.appendChild(script)
    })
  }
  const pending = window.__dccOnlyOfficeScriptPromise
  try {
    await pending
    const DocEditor = window.DocsAPI?.DocEditor
    if (typeof DocEditor !== 'function') {
      throw new Error('OnlyOffice 预览脚本已加载，但文档服务接口未就绪')
    }
    // Check constructibility without executing the SDK constructor or creating a document.
    Reflect.construct(Object, [], DocEditor)
    return DocEditor
  } catch (error) {
    if (window.__dccOnlyOfficeScriptPromise === pending && window.__dccOnlyOfficeScriptBaseUrl === scriptBaseUrl) {
      window.__dccOnlyOfficeScriptPromise = undefined
      window.__dccOnlyOfficeScriptBaseUrl = undefined
      window.DocsAPI = undefined
    }
    throw error
  }
}

const destroyEditor = () => {
  clearTimeout(navigationTimer)
  navigationWindow = null
  navigationReady.value = false
  navigationBusy.value = false
  navigationError.value = ''
  searchQuery.value = ''
  searchedQuery.value = ''
  matchCount.value = 0
  matchIndex.value = -1
  pageCount.value = 0
  currentPage.value = 1
  pageInput.value = '1'
  const instance = editorInstance
  editorInstance = null
  instance?.destroyEditor?.()
}

const applyZoom = (value: number) => {
  previewZoomValue.value = normalizeZoomValue(value)
}

const decreaseZoom = () => {
  applyZoom(previewZoomValue.value - ZOOM_STEP_VALUE)
}

const increaseZoom = () => {
  applyZoom(previewZoomValue.value + ZOOM_STEP_VALUE)
}

const resetZoom = () => {
  applyZoom(DEFAULT_ZOOM_VALUE)
}

const rotatePreview = () => {
  previewRotationDegrees.value = (previewRotationDegrees.value + 90) % 360
}

const resetView = () => {
  resetZoom()
  previewRotationDegrees.value = 0
}

defineExpose({ previewZoomValue, canZoomOut, canZoomIn, decreaseZoom, increaseZoom, rotatePreview, resetView })

watch(stageRef, (element) => {
  stageResizeObserver?.disconnect()
  if (viewerUnmounted) return
  stageWidth.value = element?.clientWidth || 0
  stageHeight.value = props.compact ? (element?.clientHeight || VIEWER_STAGE_HEIGHT) : VIEWER_STAGE_HEIGHT
  if (!element) return
  stageResizeObserver = new ResizeObserver(() => {
    if (!viewerUnmounted && stageRef.value === element) {
      stageWidth.value = element.clientWidth
      stageHeight.value = props.compact ? element.clientHeight : VIEWER_STAGE_HEIGHT
    }
  })
  stageResizeObserver.observe(element)
})

const syncZoomModifierState = (event?: KeyboardEvent) => {
  isZoomModifierPressed.value = Boolean(event?.ctrlKey || event?.metaKey)
}

const handleWindowKeydown = (event: KeyboardEvent) => {
  syncZoomModifierState(event)
}

const handleWindowKeyup = (event: KeyboardEvent) => {
  syncZoomModifierState(event)
}

const handleWindowBlur = () => {
  isZoomModifierPressed.value = false
}

const handleStageLeave = () => {
  isPointerInsideStage.value = false
}

const handleWheelZoom = (event: WheelEvent) => {
  if (!wheelZoomArmed.value || !event.ctrlKey) {
    return
  }
  event.preventDefault()
  if (event.deltaY > 0) {
    decreaseZoom()
    return
  }
  if (event.deltaY < 0) {
    increaseZoom()
  }
}

const mountEditor = async () => {
  const generation = ++editorGeneration
  let documentReadyEmitted = false
  resetView()
  isPointerInsideStage.value = false
  isZoomModifierPressed.value = false
  errorMessage.value = props.unavailableReason || ''
  const baseUrl = trimTrailingSlash(props.baseUrl)
  const documentUrl = String(props.documentUrl || '').trim()
  const documentTitle = String(props.documentTitle || '')
  const matchesEditorSource = () => baseUrl === trimTrailingSlash(props.baseUrl)
    && documentUrl === String(props.documentUrl || '').trim()
    && documentTitle === String(props.documentTitle || '') && !props.unavailableReason
  const isCurrentEditorSource = () => !viewerUnmounted && generation === editorGeneration && matchesEditorSource()
  try {
    destroyEditor()
    if (errorMessage.value) return
    if (!baseUrl || !documentUrl) {
      errorMessage.value = 'OnlyOffice 预览地址未准备好'
      return
    }
    const started = performance.now()
    const DocEditor = await loadOnlyOfficeScript(baseUrl)
    const scriptReady = performance.now()
    if (!isCurrentEditorSource()) return
    const extension = resolveFileExtension(documentTitle || documentUrl)
    const documentType = resolveDocumentType(extension)
    const instance = new DocEditor(containerId, {
      document: {
        fileType: extension,
        key: buildDocumentKey(documentUrl),
        title: props.compact ? '受控预览' : documentTitle || 'Office 受控预览',
        url: documentUrl,
        permissions: onlyOfficeReadOnlyPermissions
      },
      documentType,
      editorConfig: {
        mode: 'view',
        lang: 'zh-CN',
        user: onlyOfficeReadOnlyUser,
        ...(documentType === 'word' ? { plugins: {
          autostart: ['asc.{4B72DF08-FF56-4E8A-8F7C-50EB83F9DA31}'],
          pluginsData: [new URL(`${import.meta.env.BASE_URL}dcc-office-navigation/config.json`, window.location.origin).href]
        } } : {}),
        customization: {
          anonymous: {
            request: false
          },
          chat: false,
          comments: false,
          compactHeader: true,
          compactToolbar: true,
          help: false,
          ...(props.compact ? { zoom: -2 } : {})
        }
      },
      events: {
        onDocumentReady: () => {
          if (!isCurrentEditorSource() || documentReadyEmitted || errorMessage.value) return
          documentReadyEmitted = true
          const end = performance.now()
          const measure = 'dcc.office.document-ready'
          performance.clearMeasures(measure)
          performance.measure(measure, {
            start: started, end,
            detail: { scriptMs: scriptReady - started, editorMs: end - scriptReady }
          })
          if (documentType === 'word' && !navigationReady.value && !navigationBusy.value) {
            navigationTimer = setTimeout(() => {
              navigationError.value = '正文导航未就绪，请重新打开预览'
            }, 30000)
          }
          emit('opened', { documentUrl })
        },
        onError: (event: unknown) => {
          if (!isCurrentEditorSource()) return
          let message = resolveOnlyOfficeDocumentErrorMessage(event)
          const failureGeneration = ++editorGeneration
          try {
            destroyEditor()
          } catch (error) {
            message += `；关闭 Office 预览失败：${resolveOnlyOfficeErrorMessage(error)}`
          }
          if (viewerUnmounted || editorGeneration !== failureGeneration || !matchesEditorSource()) return
          errorMessage.value = message
          emit('error', { documentUrl, message })
        }
      },
      type: props.compact && documentType !== 'word' ? 'embedded' : 'desktop',
      width: '100%',
      height: '100%'
    })
    // SDK callbacks may invalidate the source synchronously before the constructor returns.
    if (!isCurrentEditorSource()) {
      instance.destroyEditor?.()
      return
    }
    editorInstance = instance
  } catch (error) {
    if (isCurrentEditorSource()) {
      errorMessage.value = resolveOnlyOfficeErrorMessage(error)
      emit('error', { documentUrl, message: errorMessage.value })
    }
  }
}

watch(
  () => [props.baseUrl, props.documentUrl, props.documentTitle, props.unavailableReason],
  () => {
    void mountEditor()
  },
  { immediate: true }
)

onMounted(() => {
  window.addEventListener('message', handleNavigationMessage)
  window.addEventListener('keydown', handleWindowKeydown)
  window.addEventListener('keyup', handleWindowKeyup)
  window.addEventListener('blur', handleWindowBlur)
})

onBeforeUnmount(() => {
  window.removeEventListener('message', handleNavigationMessage)
  stageResizeObserver?.disconnect()
  viewerUnmounted = true
  editorGeneration++
  window.removeEventListener('keydown', handleWindowKeydown)
  window.removeEventListener('keyup', handleWindowKeyup)
  window.removeEventListener('blur', handleWindowBlur)
  destroyEditor()
})
</script>

<style scoped>
.office-navigation { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 8px; padding: 8px 0; flex-shrink: 0; }
.office-navigation__group { display: flex; align-items: center; gap: 6px; white-space: nowrap; }
.office-navigation__group .el-input { width: 160px; }
.office-navigation__group .office-navigation__page { width: 52px; }
.onlyoffice-viewer-shell {
  min-height: 560px;
}

.onlyoffice-viewer-frame {
  position: relative;
  min-height: 812px;
  padding: 18px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #f4f7fb;
}

.onlyoffice-viewer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #ffffff;
}

.onlyoffice-viewer-toolbar__hint {
  display: flex;
  flex-direction: column;
  gap: 2px;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.onlyoffice-viewer-toolbar__hint span:first-child {
  color: #172033;
  font-weight: 600;
}

.onlyoffice-viewer-toolbar__actions {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.onlyoffice-viewer-toolbar__value {
  min-width: 62px;
  padding: 0 10px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #f7f9fc;
  color: #172033;
  font-size: 13px;
  font-weight: 600;
  line-height: 30px;
  text-align: center;
}

.onlyoffice-viewer-frame__stage {
  position: relative;
  height: 720px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fff;
}

.onlyoffice-viewer-frame__scroll {
  height: 100%;
  overflow: auto;
  overscroll-behavior: contain;
}

.onlyoffice-viewer-frame__viewport {
  position: relative;
  margin: 0 auto;
}

.onlyoffice-viewer-frame__scaler {
  position: absolute;
  top: 50%;
  left: 50%;
  transform-origin: center center;
  transition: transform 0.16s ease;
}

.onlyoffice-viewer-frame__mount {
  height: 100%;
  overflow: hidden;
  background: #fff;
}

.onlyoffice-viewer-frame__mount--wheel-armed :deep(iframe) {
  pointer-events: none;
}

.onlyoffice-viewer-frame__wheel-mask {
  position: absolute;
  top: 12px;
  right: 12px;
  z-index: 4;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(22, 119, 255, 0.12);
  border: 1px solid rgba(22, 119, 255, 0.28);
  color: #1677ff;
  font-size: 12px;
  font-weight: 600;
  line-height: 18px;
  pointer-events: none;
}

.onlyoffice-viewer-frame__overlay {
  position: absolute;
  inset: 72px 18px 18px;
  pointer-events: none;
  background-repeat: repeat;
  background-position: 0 0;
  border-radius: 6px;
  z-index: 2;
}

.onlyoffice-viewer-frame__watermark {
  position: absolute;
  right: 30px;
  bottom: 28px;
  z-index: 3;
  max-width: 360px;
  padding: 10px 14px;
  border-radius: 14px;
  background: rgba(55, 65, 81, 0.58);
  border: 1px solid rgba(251, 191, 36, 0.9);
  color: #f9fafb;
  pointer-events: none;
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.28);
  backdrop-filter: blur(6px);
  font-size: 12px;
  line-height: 18px;
}

.onlyoffice-viewer-frame__watermark-title {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}

.onlyoffice-viewer-frame__watermark-title span:first-child {
  color: #fcd34d;
  font-weight: 800;
}

.onlyoffice-viewer-frame__watermark-title span:last-child {
  color: #fdba74;
  font-weight: 700;
}

.onlyoffice-viewer-shell--compact,
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  min-width: 0;
}
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame {
  flex: 1;
  padding: 0;
  overflow: hidden;
}
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame__stage {
  flex: 1;
  height: auto;
  min-height: 0;
  overflow: hidden;
}
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame__scroll { overflow: hidden; }
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame__scroll--transformed { overflow: auto; }
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame__overlay { inset: 0; }
.onlyoffice-viewer-shell--compact .onlyoffice-viewer-frame__watermark {
  position: static;
  flex-shrink: 0;
  max-width: none;
  padding: 4px 8px;
  border-radius: 0;
  background: #f8fafc;
  color: #4b5563;
  box-shadow: none;
  backdrop-filter: none;
}
</style>
