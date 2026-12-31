<template>
  <div
    v-loading="loading"
    ref="viewerShellRef"
    class="protected-viewer-shell"
    :class="{ 'protected-viewer-shell--compact': compact, 'protected-viewer-shell--expanded': expanded, 'protected-viewer-shell--review': reviewToolbar }"
    @keyup.esc="expanded = false"
    @copy="blockPreviewInteraction"
    @cut="blockPreviewInteraction"
    @paste="blockPreviewInteraction"
    @contextmenu="blockPreviewInteraction"
    @dragstart="blockPreviewInteraction"
    @scroll.capture="handlePdfScroll"
  >
    <div v-if="!reviewToolbar" class="protected-viewer-toolbar">
      <div>
        <div class="protected-viewer-title">{{ compact ? '提交前预览' : (title || '受控文件预览') }}</div>
      </div>
      <div class="protected-viewer-toolbar__actions">
        <span v-if="registeredPreviewVisible && !hideReadingDetails" class="protected-preview-registered-at" data-testid="preview-registered-at" aria-live="polite">
          本次预览登记时间：{{ registeredPreviewLabel }}
        </span>
        <div
          v-if="resolvedWatermarkText"
          class="protected-preview-badge"
          data-testid="protected-preview-badge"
        >
          <span>{{ resolvedWatermarkLabel }}</span>
          <span class="protected-preview-badge__hint">禁止截图/外传</span>
        </div>
        <slot name="actions"></slot>
      </div>
    </div>

    <div v-if="compact" class="protected-viewer-compact-tools" data-testid="upload-preview-toolbar">
      <slot v-if="reviewToolbar" name="document-entry"></slot>
      <el-button size="small" aria-label="缩小" :disabled="!compactCanZoomOut" @click="resolvedPreviewKind === 'OFFICE' ? officeViewerRef?.decreaseZoom() : handleZoomOut()">缩小</el-button>
      <span aria-live="polite">{{ compactZoomPercent }}%</span>
      <el-button size="small" aria-label="放大" :disabled="!compactCanZoomIn" @click="resolvedPreviewKind === 'OFFICE' ? officeViewerRef?.increaseZoom() : handleZoomIn()">放大</el-button>
      <el-button v-if="canTransformPreview || resolvedPreviewKind === 'OFFICE'" size="small" aria-label="旋转" @click="resolvedPreviewKind === 'OFFICE' ? officeViewerRef?.rotatePreview() : handleRotateRight()">旋转</el-button>
      <el-button v-if="canTransformPreview || resolvedPreviewKind === 'OFFICE'" size="small" aria-label="复原" @click="resolvedPreviewKind === 'OFFICE' ? officeViewerRef?.resetView() : handleResetViewerTransform()">复原</el-button>
      <template v-if="readingMode && pageEntries.length">
        <el-button size="small" :type="!fitPage && viewerZoomPercent === 100 ? 'primary' : 'default'" plain @click="setFit(false)">适应宽度</el-button>
        <el-button size="small" :type="fitPage && viewerZoomPercent === 100 ? 'primary' : 'default'" plain @click="setFit(true)">适应整页</el-button>
      </template>
      <el-button v-if="!readingMode" size="small" @click="expanded = !expanded">{{ expanded ? '退出放大预览' : '放大预览' }}</el-button>
      <div v-if="reviewToolbar && resolvedWatermarkText" class="protected-preview-badge review-preview-badge" data-testid="protected-preview-badge">
        <span>{{ resolvedWatermarkLabel }}</span>
        <span class="protected-preview-badge__hint">禁止截图/外传</span>
      </div>
    </div>

    <div v-if="readingSupported && !hideReadingDetails" class="protected-viewer-reading-summary" data-testid="preview-reading-summary" role="status" aria-live="polite">
      <template v-if="readingSummary">
        <span>累计有效阅读时间：{{ readingSummary.accumulatedSeconds }} 秒</span>
        <span>首次打开：{{ formatReadingOpenedAt(readingSummary.firstOpenedAt) }}</span>
        <span>最近打开：{{ formatReadingOpenedAt(readingSummary.lastOpenedAt) }}</span>
      </template>
      <span v-else>{{ readingError ? '阅读统计未取得，请查看错误提示' : '正在读取服务端阅读统计…' }}</span>
    </div>
    <div v-if="readingError" class="protected-viewer-reading-error" data-testid="preview-reading-error">
      <el-alert :closable="false" show-icon type="error" :title="'阅读计时或统计失败：' + readingError" />
      <el-button size="small" @click="loadPreview">重新加载正文后重试计时</el-button>
    </div>
    <el-alert
      v-if="readingCloseError"
      :closable="false"
      class="mb-16px"
      show-icon
      type="error"
      data-testid="preview-reading-close-error"
      :title="'上一正文阅读会话结束未确认：' + readingCloseError"
    />

    <el-alert
      v-if="errorMessage"
      :closable="false"
      class="mb-16px"
      show-icon
      type="error"
      :title="errorMessage"
    />

    <template v-if="resolvedPreviewKind === 'PDF'">
      <div v-if="pageEntries.length" class="protected-viewer-pdf-tools" data-testid="protected-viewer-pdf-tools">
        <div v-if="!readingMode || pdfCanSearch" class="protected-viewer-pdf-tools__row">
          <el-input v-model="pdfSearchQuery" class="protected-viewer-pdf-tools__query" size="small" aria-label="PDF 正文关键字" :disabled="!pdfCanSearch" placeholder="搜索 PDF 正文" @keyup.enter="handlePdfSearch" />
          <el-button size="small" aria-label="搜索 PDF 正文" :disabled="!pdfCanSearch || !pdfSearchQuery.trim()" @click="handlePdfSearch">搜索</el-button>
          <el-button size="small" aria-label="上一处匹配" :disabled="!pdfSearchMatches.length" @click="handlePdfSearchPrevious">上一处</el-button>
          <el-button size="small" aria-label="下一处匹配" :disabled="!pdfSearchMatches.length" @click="handlePdfSearchNext">下一处</el-button>
          <span role="status" aria-live="polite">{{ pdfSearchMessage }}</span>
        </div>
        <div class="protected-viewer-pdf-tools__row preview-navigation">
          <el-button size="small" aria-label="上一页" :disabled="pdfCurrentPage <= 1" @click="goToPdfPage(pdfCurrentPage - 1)">上一页</el-button>
          <span aria-live="polite">第 {{ pdfCurrentPage }} / {{ pageEntries.length }} 页</span>
          <el-button size="small" aria-label="下一页" :disabled="pdfCurrentPage >= pageEntries.length" @click="goToPdfPage(pdfCurrentPage + 1)">下一页</el-button>
          <el-input v-model="pdfPageInput" class="protected-viewer-pdf-tools__page" size="small" aria-label="PDF 页码" inputmode="numeric" @keyup.enter="handlePdfPageJump" />
          <el-button size="small" aria-label="跳转页码" @click="handlePdfPageJump">跳转</el-button>
          <span v-if="pdfNavigationError" role="alert" class="protected-viewer-pdf-tools__error">{{ pdfNavigationError }}</span>
        </div>
        <div v-if="pdfSearchMatches[pdfSearchMatchIndex]" class="protected-viewer-pdf-tools__excerpt">
          第 {{ pdfSearchMatches[pdfSearchMatchIndex].pageNumber }} 页：{{ pdfSearchMatches[pdfSearchMatchIndex].excerpt }}
        </div>
        <div v-if="pdfSearchError" role="alert" class="protected-viewer-pdf-tools__error">{{ pdfSearchError }}</div>
      </div>
      <div v-if="pageEntries.length" ref="viewerFrameRef" class="protected-viewer-frame protected-viewer-frame--transformable">
        <div
          v-if="canTransformPreview && !compact"
          class="protected-viewer-transform-controls protected-viewer-transform-controls--sticky"
          data-testid="protected-viewer-transform-controls"
        >
          <span class="protected-viewer-transform-controls__status">
            {{ viewerZoomPercent }}% / {{ viewerRotationDegrees }}°
          </span>
          <div class="protected-viewer-transform-controls__grid">
            <el-button
              size="small"
              :disabled="viewerZoomPercent >= MAX_VIEWER_ZOOM_PERCENT"
              aria-label="放大"
              @click="handleZoomIn"
            >
              放大
            </el-button>
            <el-button
              size="small"
              :disabled="viewerZoomPercent <= MIN_VIEWER_ZOOM_PERCENT"
              aria-label="缩小"
              @click="handleZoomOut"
            >
              缩小
            </el-button>
            <el-button size="small" aria-label="旋转" @click="handleRotateRight">
              旋转
            </el-button>
            <el-button
              size="small"
              :disabled="viewerZoomPercent === DEFAULT_VIEWER_ZOOM_PERCENT && viewerRotationDegrees === 0"
              aria-label="复原"
              @click="handleResetViewerTransform"
            >
              复原
            </el-button>
          </div>
        </div>
        <div
          v-if="resolvedWatermarkText && !hideReadingDetails"
          class="protected-viewer-corner-watermark"
          data-testid="protected-preview-corner-watermark"
        >
          <div class="protected-viewer-corner-watermark__title">
            <span>{{ resolvedWatermarkLabel }}</span>
            <span class="protected-viewer-corner-watermark__hint">禁止截图/外传</span>
          </div>
          <div class="protected-viewer-corner-watermark__detail">
            {{ watermarkDetail }}
          </div>
        </div>

        <div v-for="page in pageEntries" :key="`${renderVersion}-${page.pageNumber}`" :ref="(element) => bindPdfPageRef(page.pageNumber, element)" class="protected-viewer-page">
          <div v-if="!readingMode" class="protected-viewer-page__header">第 {{ page.pageNumber }} / {{ pageEntries.length }} 页</div>
          <div class="protected-viewer-page__canvas-wrap">
            <div class="protected-viewer-page__canvas-viewport" :style="getPdfPageViewportStyle(page)">
              <div class="protected-viewer-transform-stage" :style="getPdfPreviewTransformStyle(page)">
                <div v-for="(box, index) in pdfMatchBoxes(page.pageNumber)" :key="index" class="protected-viewer-pdf-match" :style="box" data-testid="pdf-active-match"></div>
                <canvas
                  :ref="(element) => bindCanvasRef(page.pageNumber, element)"
                  class="protected-viewer-canvas"
                  height="0"
                  width="0"
                ></canvas>
                <div
                  v-if="watermarkBackground"
                  class="protected-viewer-page__overlay"
                  data-testid="protected-preview-watermark-overlay"
                  :style="{ backgroundImage: watermarkBackground }"
                ></div>
              </div>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else-if="!loading && !errorMessage" description="暂无可预览的 PDF 内容" />
    </template>

    <template v-else-if="resolvedPreviewKind === 'IMAGE'">
      <div v-if="mediaObjectUrl" class="protected-viewer-frame protected-viewer-frame--media protected-viewer-frame--transformable">
        <div
          v-if="canTransformPreview && !compact"
          class="protected-viewer-transform-controls protected-viewer-transform-controls--sticky"
          data-testid="protected-viewer-transform-controls"
        >
          <span class="protected-viewer-transform-controls__status">
            {{ viewerZoomPercent }}% / {{ viewerRotationDegrees }}°
          </span>
          <div class="protected-viewer-transform-controls__grid">
            <el-button
              size="small"
              :disabled="viewerZoomPercent >= MAX_VIEWER_ZOOM_PERCENT"
              aria-label="放大"
              @click="handleZoomIn"
            >
              放大
            </el-button>
            <el-button
              size="small"
              :disabled="viewerZoomPercent <= MIN_VIEWER_ZOOM_PERCENT"
              aria-label="缩小"
              @click="handleZoomOut"
            >
              缩小
            </el-button>
            <el-button size="small" aria-label="旋转" @click="handleRotateRight">
              旋转
            </el-button>
            <el-button
              size="small"
              :disabled="viewerZoomPercent === DEFAULT_VIEWER_ZOOM_PERCENT && viewerRotationDegrees === 0"
              aria-label="复原"
              @click="handleResetViewerTransform"
            >
              复原
            </el-button>
          </div>
        </div>
        <div
          v-if="resolvedWatermarkText && !hideReadingDetails"
          class="protected-viewer-corner-watermark"
          data-testid="protected-preview-corner-watermark"
        >
          <div class="protected-viewer-corner-watermark__title">
            <span>{{ resolvedWatermarkLabel }}</span>
            <span class="protected-viewer-corner-watermark__hint">禁止截图/外传</span>
          </div>
          <div class="protected-viewer-corner-watermark__detail">
            {{ watermarkDetail }}
          </div>
        </div>
        <div ref="flatPreviewContainerRef" class="protected-viewer-image-wrap protected-viewer-flat-container">
          <div class="protected-viewer-flat-viewport" :style="flatPreviewViewportStyle">
            <div ref="flatPreviewStageRef" class="protected-viewer-transform-stage protected-viewer-flat-stage" :style="flatPreviewTransformStyle">
              <img
                :key="renderVersion" :data-preview-generation="renderVersion" @load="handleMediaLoaded" @error="handleMediaError"
                class="protected-viewer-image" :src="mediaObjectUrl" :alt="resolvedFileName || '受控图片预览'" />
              <div
                v-if="watermarkBackground"
                class="protected-viewer-page__overlay"
                data-testid="protected-preview-watermark-overlay"
                :style="{ backgroundImage: watermarkBackground }"
              ></div>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else-if="!loading && !errorMessage" description="暂无可预览的图片内容" />
    </template>

    <template v-else-if="resolvedPreviewKind === 'VIDEO'">
      <div v-if="mediaObjectUrl" class="protected-viewer-frame protected-viewer-frame--media protected-viewer-frame--transformable">
        <div
          v-if="canTransformPreview && !compact"
          class="protected-viewer-transform-controls protected-viewer-transform-controls--sticky"
          data-testid="protected-viewer-transform-controls"
        >
          <span class="protected-viewer-transform-controls__status">
            {{ viewerZoomPercent }}% / {{ viewerRotationDegrees }}°
          </span>
          <div class="protected-viewer-transform-controls__grid">
            <el-button size="small" :disabled="viewerZoomPercent >= MAX_VIEWER_ZOOM_PERCENT" aria-label="放大" @click="handleZoomIn">放大</el-button>
            <el-button size="small" :disabled="viewerZoomPercent <= MIN_VIEWER_ZOOM_PERCENT" aria-label="缩小" @click="handleZoomOut">缩小</el-button>
            <el-button size="small" aria-label="旋转" @click="handleRotateRight">旋转</el-button>
            <el-button size="small" :disabled="viewerZoomPercent === DEFAULT_VIEWER_ZOOM_PERCENT && viewerRotationDegrees === 0" aria-label="复原" @click="handleResetViewerTransform">复原</el-button>
          </div>
        </div>
        <div
          v-if="resolvedWatermarkText && !hideReadingDetails"
          class="protected-viewer-corner-watermark"
          data-testid="protected-preview-corner-watermark"
        >
          <div class="protected-viewer-corner-watermark__title">
            <span>{{ resolvedWatermarkLabel }}</span>
            <span class="protected-viewer-corner-watermark__hint">禁止截图/外传</span>
          </div>
          <div class="protected-viewer-corner-watermark__detail">
            {{ watermarkDetail }}
          </div>
        </div>
        <div ref="flatPreviewContainerRef" class="protected-viewer-media-wrap protected-viewer-flat-container">
          <div class="protected-viewer-flat-viewport" :style="flatPreviewViewportStyle">
            <div ref="flatPreviewStageRef" class="protected-viewer-transform-stage protected-viewer-flat-stage" :style="flatPreviewTransformStyle">
              <video
                :key="renderVersion" :data-preview-generation="renderVersion" @loadeddata="handleMediaLoaded" @error="handleMediaError"
                class="protected-viewer-video"
                :src="mediaObjectUrl"
                controls
                controlslist="nodownload noplaybackrate nofullscreen noremoteplayback"
                disableremoteplayback
                disablepictureinpicture
              ></video>
              <div
                v-if="watermarkBackground"
                class="protected-viewer-page__overlay"
                data-testid="protected-preview-watermark-overlay"
                :style="{ backgroundImage: watermarkBackground }"
              ></div>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else-if="!loading && !errorMessage" description="暂无可预览的视频内容" />
    </template>

    <template v-else-if="resolvedPreviewKind === 'AUDIO'">
      <div v-if="mediaObjectUrl" class="protected-viewer-frame protected-viewer-frame--media protected-viewer-frame--audio">
        <div
          v-if="resolvedWatermarkText && !hideReadingDetails"
          class="protected-viewer-corner-watermark"
          data-testid="protected-preview-corner-watermark"
        >
          <div class="protected-viewer-corner-watermark__title">
            <span>{{ resolvedWatermarkLabel }}</span>
            <span class="protected-viewer-corner-watermark__hint">禁止截图/外传</span>
          </div>
          <div class="protected-viewer-corner-watermark__detail">
            {{ watermarkDetail }}
          </div>
        </div>
        <div class="protected-viewer-audio-card">
          <div class="protected-viewer-audio-title">{{ resolvedFileName || title || '受控音频预览' }}</div>
          <audio
            :key="renderVersion" :data-preview-generation="renderVersion" @loadeddata="handleMediaLoaded" @error="handleMediaError"
            class="protected-viewer-audio"
            :src="mediaObjectUrl"
            controls
            controlslist="nodownload noplaybackrate"
          ></audio>
          <div
            v-if="watermarkBackground"
            class="protected-viewer-page__overlay"
            data-testid="protected-preview-watermark-overlay"
            :style="{ backgroundImage: watermarkBackground }"
          ></div>
        </div>
      </div>
      <el-empty v-else-if="!loading && !errorMessage" description="暂无可预览的音频内容" />
    </template>

    <template v-else-if="resolvedPreviewKind === 'TEXT'">
      <template v-if="textPreviewContent">
        <div class="protected-viewer-text-tools" data-testid="protected-viewer-text-tools">
          <div class="protected-viewer-text-tools__row">
            <el-input v-model="textSearchQuery" class="protected-viewer-text-tools__query" size="small" aria-label="文本正文关键字" placeholder="搜索文本正文" @keyup.enter="handleTextSearch" />
            <el-button size="small" aria-label="搜索文本正文" :disabled="!textSearchQuery.trim()" @click="handleTextSearch">搜索</el-button>
            <el-button size="small" aria-label="上一处匹配" :disabled="!textSearchMatches.length" @click="moveTextSearchMatch(-1)">上一处</el-button>
            <el-button size="small" aria-label="下一处匹配" :disabled="!textSearchMatches.length" @click="moveTextSearchMatch(1)">下一处</el-button>
            <span role="status" aria-live="polite">{{ textSearchMessage }}</span>
          </div>
          <div class="protected-viewer-text-tools__row preview-navigation">
            <el-button size="small" aria-label="上一页" :disabled="textCurrentPage <= 1" @click="goToTextPage(textCurrentPage - 1)">上一页</el-button>
            <span aria-live="polite">第 {{ textCurrentPage }} / {{ textPageEntries.length }} 页（每 {{ TEXT_LINES_PER_PAGE }} 行）</span>
            <el-button size="small" aria-label="下一页" :disabled="textCurrentPage >= textPageEntries.length" @click="goToTextPage(textCurrentPage + 1)">下一页</el-button>
            <el-input v-model="textPageInput" class="protected-viewer-text-tools__page" size="small" aria-label="文本页码" inputmode="numeric" @keyup.enter="handleTextPageJump" />
            <el-button size="small" aria-label="跳转页码" @click="handleTextPageJump">跳转</el-button>
            <span v-if="textNavigationError" role="alert">{{ textNavigationError }}</span>
          </div>
        </div>
      <div class="protected-viewer-frame protected-viewer-frame--text protected-viewer-frame--transformable">
        <div v-if="canTransformPreview && !compact" class="protected-viewer-transform-controls protected-viewer-transform-controls--sticky" data-testid="protected-viewer-transform-controls">
          <span class="protected-viewer-transform-controls__status">{{ viewerZoomPercent }}% / {{ viewerRotationDegrees }}°</span>
          <div class="protected-viewer-transform-controls__grid">
            <el-button size="small" :disabled="viewerZoomPercent >= MAX_VIEWER_ZOOM_PERCENT" aria-label="放大" @click="handleZoomIn">放大</el-button>
            <el-button size="small" :disabled="viewerZoomPercent <= MIN_VIEWER_ZOOM_PERCENT" aria-label="缩小" @click="handleZoomOut">缩小</el-button>
            <el-button size="small" aria-label="旋转" @click="handleRotateRight">旋转</el-button>
            <el-button size="small" :disabled="viewerZoomPercent === DEFAULT_VIEWER_ZOOM_PERCENT && viewerRotationDegrees === 0" aria-label="复原" @click="handleResetViewerTransform">复原</el-button>
          </div>
        </div>
        <div
          v-if="resolvedWatermarkText && !hideReadingDetails"
          class="protected-viewer-corner-watermark"
          data-testid="protected-preview-corner-watermark"
        >
          <div class="protected-viewer-corner-watermark__title">
            <span>{{ resolvedWatermarkLabel }}</span>
            <span class="protected-viewer-corner-watermark__hint">禁止截图/外传</span>
          </div>
          <div class="protected-viewer-corner-watermark__detail">
            {{ watermarkDetail }}
          </div>
        </div>
        <div ref="flatPreviewContainerRef" class="protected-viewer-text-wrap protected-viewer-flat-container">
          <div class="protected-viewer-flat-viewport" :style="flatPreviewViewportStyle">
            <div ref="flatPreviewStageRef" class="protected-viewer-transform-stage protected-viewer-flat-stage" :style="flatPreviewTransformStyle">
              <pre class="protected-viewer-text"><template v-for="segment in textPageSegments" :key="segment.startIndex"><mark v-if="segment.match" :ref="bindTextSearchMatchRef" :data-active-match="segment.active ? 'true' : undefined" :class="{ 'protected-viewer-text-match--active': segment.active }">{{ segment.text }}</mark><template v-else>{{ segment.text }}</template></template></pre>
              <div
                v-if="watermarkBackground"
                class="protected-viewer-page__overlay"
                data-testid="protected-preview-watermark-overlay"
                :style="{ backgroundImage: watermarkBackground }"
              ></div>
            </div>
          </div>
        </div>
      </div>
      </template>
      <el-empty v-else-if="!loading && !errorMessage" description="暂无可预览的文本内容" />
    </template>

    <template v-else-if="resolvedPreviewKind === 'OFFICE'">
      <OnlyOfficeReadOnlyViewer
        ref="officeViewerRef"
        :compact="compact"
        :hide-trace-details="hideReadingDetails"
        :key="renderVersion"
        :base-url="resolvedOnlyOfficeBaseUrl"
        :document-url="resolvedOnlyOfficeDocumentUrl"
        @opened="handleOfficeOpened"
        @error="handleOfficeError"
        :document-title="resolvedFileName || title || 'Office 受控预览'"
        :watermark-label="resolvedWatermarkLabel"
        :watermark-detail="watermarkDetail"
        :watermark-background="watermarkBackground"
        :unavailable-reason="resolvedPreviewUnavailableReason"
      />
    </template>

    <template v-else-if="resolvedPreviewKind === 'DOWNLOAD_ONLY' && !errorMessage">
      <el-empty description="当前文件类型仅支持下载，不提供在线预览" />
    </template>

    <el-empty
      v-else-if="!loading && !errorMessage"
      description="暂无可预览的文件内容"
    />
    <details v-if="hideReadingDetails && !reviewToolbar && watermarkDetail" class="protected-viewer-trace-details">
      <summary>预览追溯信息</summary>
      <div>{{ watermarkDetail }}</div>
      <div v-if="registeredPreviewVisible">本次预览登记时间：{{ registeredPreviewLabel }}</div>
    </details>
  </div>
</template>

<script lang="ts" setup>
import type {
  ControlledFilePreviewMetadataVO,
  ControlledFilePreviewKind,
  ControlledPreviewWatermark
} from '@/api/dcc/controlledFile/workflow'
import {
  buildDccControlledFilePreviewSource,
  getOnlineFilePreviewMetadata,
  previewOnlineFileWithWatermark,
  type OnlineFilePreviewSource
} from '@/api/common/filePreview'
import { getDocument, GlobalWorkerOptions } from './vendor/pdf.min.mjs'
import {
  beginPreviewTiming,
  buildPreviewWatermarkBackground,
  buildPreviewWatermarkDetail,
  getPreviewWatermarkBadgeLabel,
  getProtectedPdfFitScale,
  resolveViewerErrorMessage,
  shouldBlockPreviewShortcut
} from './presentation'
import OnlyOfficeReadOnlyViewer from './OnlyOfficeReadOnlyViewer.vue'
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { extractPdfTextPages, findPdfTextMatches, type PdfTextMatch, type PdfTextPage } from './pdf-tools'
import { createPreviewReadingApi, type PreviewReadingScope, type PreviewReadingSummary } from '@/api/dcc/controlledFile/readingSession'
import { createPreviewReadingLifecycle } from './reading-lifecycle'
import { getAccessToken, getTenantId, getVisitTenantId } from '@/utils/auth'
import { createSecureUuid } from '@/utils/uuid'
import { useCache, CACHE_KEY } from '@/hooks/web/useCache'

defineOptions({ name: 'ProtectedPdfViewer' })

const protectedViewerWorkerBaseUrl = import.meta.env.BASE_URL.endsWith('/')
  ? import.meta.env.BASE_URL
  : `${import.meta.env.BASE_URL}/`

GlobalWorkerOptions.workerSrc = `${protectedViewerWorkerBaseUrl}pdfjs/pdf.worker.mjs`

const props = defineProps<{
  controlledFileId?: number | string | null
  previewSource?: OnlineFilePreviewSource | null
  previewBlob?: Blob | Uint8Array | null
  previewKind?: ControlledFilePreviewKind | null
  onlyofficeBaseUrl?: string
  onlyofficeDocumentUrl?: string
  previewUnavailableReason?: string
  watermark?: ControlledPreviewWatermark | null
  title?: string
  compact?: boolean
  reviewToolbar?: boolean
  readingMode?: boolean
  hideReadingDetails?: boolean
}>()
const expanded = ref(false)
const viewerShellRef = ref<HTMLDivElement>()
const pdfAvailableWidth = ref(0)
const pdfAvailableHeight = ref(0)
const fitPage = ref(false)
const setFit = (whole: boolean) => {
  fitPage.value = whole
  viewerZoomPercent.value = DEFAULT_VIEWER_ZOOM_PERCENT
}
let pdfResizeObserver: ResizeObserver | null = null
const pdfOutputPixelRatio = ref(window.devicePixelRatio || 1)
let pdfRedrawTimer: ReturnType<typeof setTimeout> | undefined
let pdfPaintQueue: Promise<void> = Promise.resolve()
const measurePdfWidth = () => {
  const width = viewerFrameRef.value?.clientWidth || viewerShellRef.value?.clientWidth
  if (props.readingMode && viewerFrameRef.value) {
    pdfAvailableHeight.value = Math.max(1, viewerFrameRef.value.clientHeight - 32)
  }
  if (width) pdfAvailableWidth.value = Math.max(1, width - 64)
  pdfOutputPixelRatio.value = window.devicePixelRatio || 1
}

const officeViewerRef = ref<InstanceType<typeof OnlyOfficeReadOnlyViewer>>()
const compactZoomPercent = computed(() => resolvedPreviewKind.value === 'OFFICE'
  ? (officeViewerRef.value?.previewZoomValue ?? 100) : viewerZoomPercent.value)
const compactCanZoomOut = computed(() => resolvedPreviewKind.value === 'OFFICE'
  ? officeViewerRef.value?.canZoomOut : canTransformPreview.value && !loading.value && !errorMessage.value && viewerZoomPercent.value > MIN_VIEWER_ZOOM_PERCENT)
const compactCanZoomIn = computed(() => resolvedPreviewKind.value === 'OFFICE'
  ? officeViewerRef.value?.canZoomIn : canTransformPreview.value && !loading.value && !errorMessage.value && viewerZoomPercent.value < MAX_VIEWER_ZOOM_PERCENT)
const emit = defineEmits<{
  opened: [event: { source: OnlineFilePreviewSource; metadata: ControlledFilePreviewMetadataVO }]
  pdfOpened: [event: { source: OnlineFilePreviewSource; metadata: ControlledFilePreviewMetadataVO }]
}>()

interface ViewerCanvasPageProxy extends PdfTextPage {
  getViewport: (params: { scale: number }) => { width: number; height: number; convertToViewportRectangle?: (rect: number[]) => number[] }
  render: (params: {
    canvasContext: CanvasRenderingContext2D
    viewport: { width: number; height: number }
  }) => { promise: Promise<void> }
  cleanup?: () => void
}

interface ViewerCanvasDocumentProxy {
  numPages: number
  getPage: (pageNumber: number) => Promise<ViewerCanvasPageProxy>
  cleanup?: () => Promise<void> | void
  destroy?: () => Promise<void> | void
}

interface ViewerLoadingTask {
  destroy?: () => Promise<void> | void
}

const loading = ref(false)
const errorMessage = ref('')
const viewerFrameRef = ref<HTMLDivElement>()
const pageEntries = ref<Array<{ pageNumber: number; width: number; height: number }>>([])
const canvasRefMap = new Map<number, HTMLCanvasElement>()
const pdfPageRefMap = new Map<number, HTMLElement>()
const pdfCurrentPage = ref(1)
const pdfPageInput = ref('1')
const pdfNavigationError = ref('')
const pdfTextGeometry = shallowRef<Record<number, Array<{ start: number; end: number; left: number; top: number; width: number; height: number }>>>({})
const pdfMatchBoxes = (pageNumber: number) => {
  const match = pdfSearchMatches.value[pdfSearchMatchIndex.value]
  if (!match || match.pageNumber !== pageNumber) return []
  const end = match.offset + pdfSubmittedSearchQuery.value.normalize('NFKC').replace(/\s+/gu, ' ').length
  return (pdfTextGeometry.value[pageNumber] || []).filter(box => box.end > match.offset && box.start < end).map(box => ({
    left: `${box.left + box.width * Math.max(0, match.offset - box.start) / (box.end - box.start)}px`, top: `${box.top}px`,
    width: `${box.width * (Math.min(box.end, end) - Math.max(box.start, match.offset)) / (box.end - box.start)}px`, height: `${box.height}px`
  }))
}
const pdfTextPages = ref<string[]>([])
const pdfTextStatus = ref<'idle' | 'loading' | 'ready' | 'error'>('idle')
const pdfSearchError = ref('')
const pdfSearchQuery = ref('')
const pdfSubmittedSearchQuery = ref('')
const pdfSearchMatches = ref<PdfTextMatch[]>([])
const pdfSearchMatchIndex = ref(-1)
const pdfCanSearch = computed(() => pdfTextStatus.value === 'ready' && pdfTextPages.value.some(text => text.trim()))
const pdfSearchMessage = computed(() => {
  if (pdfTextStatus.value === 'loading') return '正在读取 PDF 正文文本…'
  if (pdfTextStatus.value === 'error') return 'PDF 正文搜索不可用，请查看错误提示。'
  if (pdfTextStatus.value !== 'ready') return ''
  if (!pdfCanSearch.value) return '当前 PDF 无可搜索文本，扫描件或纯图页面不支持文字搜索。'
  if (!pdfSubmittedSearchQuery.value) return '可搜索 PDF 正文文本'
  if (!pdfSearchMatches.value.length) return '未找到匹配内容'
  return `第 ${pdfSearchMatchIndex.value + 1} / ${pdfSearchMatches.value.length} 处匹配`
})
const renderVersion = ref(0)
let previewUnmounted = false
interface PreviewIdentitySnapshot {
  actorId: string
  baseTenantId: string
  visitTenantId: string | null
}
const { wsCache: previewIdentityCache } = useCache()
let previewIdentitySnapshot: PreviewIdentitySnapshot | null = null
let previewIdentityInvalidated = false
const identityId = (value: unknown): string => {
  if (typeof value === 'number' && !Number.isSafeInteger(value)) throw new Error('正文身份缓存不合法')
  if ((typeof value !== 'number' && typeof value !== 'string') || !/^[1-9][0-9]*$/.test(String(value))) throw new Error('正文身份缓存尚未就绪')
  return String(value)
}
const readPreviewIdentity = (): PreviewIdentitySnapshot => {
  if (!getAccessToken()) throw new Error('当前登录身份已失效，请重新登录后加载正文')
  const visit = getVisitTenantId()
  return {
    actorId: identityId(previewIdentityCache.get(CACHE_KEY.USER)?.user?.id),
    baseTenantId: identityId(getTenantId()),
    visitTenantId: visit === undefined || visit === null ? null : identityId(visit)
  }
}
const matchesPreviewIdentity = (snapshot: PreviewIdentitySnapshot) => {
  try {
    const current = readPreviewIdentity()
    return current.actorId === snapshot.actorId && current.baseTenantId === snapshot.baseTenantId
      && current.visitTenantId === snapshot.visitTenantId
  } catch {
    // An absent/invalid authenticated cache is an identity loss, handled explicitly below.
    return false
  }
}
const pdfLoadingTask = shallowRef<ViewerLoadingTask | null>(null)
const pdfDocument = shallowRef<ViewerCanvasDocumentProxy | null>(null)
const resolvedPreviewMetadata = shallowRef<ControlledFilePreviewMetadataVO | null>(null)
const registeredPreviewVisible = ref(false)
const clearRegisteredPreview = () => {
  registeredPreviewVisible.value = false
  closePreviewReading()
}
const registeredPreviewLabel = computed(() => {
  if (!registeredPreviewVisible.value) return ''
  const value = resolvedPreviewMetadata.value?.previewRegisteredAt
  if (!value) return '未记录'
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?(?:Z|[+-]\d{2}:\d{2})$/.test(value) || !Number.isFinite(Date.parse(value))) {
    throw new Error('本次浏览登记时间缺少有效服务器时区')
  }
  return new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(new Date(value)) + '（Asia/Shanghai，UTC+08:00）'
})
const markRegisteredPreviewVisible = (generation: number) => {
  if (!isCurrentRenderVersion(generation) || errorMessage.value || resolvedPreviewUnavailableReason.value) return
  registeredPreviewVisible.value = true
  void startPreviewReading(generation).catch(error => {
    if (!isCurrentRenderVersion(generation)) return
    const owner = previewReadingOwner
    if (owner?.generation === generation) reportReadingFailure(owner, error)
    else readingError.value = toChineseErrorMessage(resolveViewerErrorMessage(error, '正文阅读会话启动失败'))
  })
}
const handleMediaLoaded = (event: Event) => {
  const element = event.currentTarget as (HTMLElement & { currentSrc?: string }) | null
  if (!element || element.dataset.previewGeneration !== String(renderVersion.value)
    || element.getAttribute('src') !== mediaObjectUrl.value || element.currentSrc !== mediaObjectUrl.value) return
  markRegisteredPreviewVisible(renderVersion.value)
}
const handleMediaError = (event: Event) => {
  const element = event.currentTarget as (HTMLElement & { currentSrc?: string }) | null
  if (!element || element.dataset.previewGeneration !== String(renderVersion.value) || element.getAttribute('src') !== mediaObjectUrl.value) return
  clearRegisteredPreview()
  errorMessage.value = '当前图片或音视频正文加载失败，请查看文件和受控阅读权限'
}
const resolvedWatermark = shallowRef<ControlledPreviewWatermark | null>(null)
const resolvedPreviewKind = ref<ControlledFilePreviewKind | ''>('')
const resolvedOnlyOfficeBaseUrl = ref('')
const resolvedOnlyOfficeDocumentUrl = ref('')
const resolvedPreviewUnavailableReason = ref('')
const resolvedFileName = ref('')
const mediaObjectUrl = ref('')
const textPreviewContent = ref('')
const flatPreviewContainerRef = ref<HTMLDivElement>()
const flatPreviewStageRef = ref<HTMLDivElement>()
const flatPreviewSize = ref({ width: 0, height: 0 })
const flatPreviewContainerWidth = ref(0)
let flatPreviewResizeObserver: ResizeObserver | null = null
const TEXT_LINES_PER_PAGE = 80
const textCurrentPage = ref(1)
const textPageInput = ref('1')
const textNavigationError = ref('')
const textSearchQuery = ref('')
const textSubmittedSearchQuery = ref('')
const textSearchMatches = ref<Array<{ pageNumber: number; startIndex: number; endIndex: number }>>([])
const textSearchMatchIndex = ref(-1)
const currentPdfBytes = shallowRef<Uint8Array | null>(null)
const MIN_VIEWER_ZOOM_PERCENT = 50
const MAX_VIEWER_ZOOM_PERCENT = 250
const VIEWER_ZOOM_STEP_PERCENT = 25
const DEFAULT_VIEWER_ZOOM_PERCENT = 100
const viewerZoomPercent = ref(DEFAULT_VIEWER_ZOOM_PERCENT)
const viewerRotationDegrees = ref(0)

const invalidatePreviewIdentity = () => {
  if (previewIdentityInvalidated || previewUnmounted) return
  previewIdentityInvalidated = true
  renderVersion.value += 1
  clearRegisteredPreview()
  resolvedPreviewMetadata.value = null
  resolvedOnlyOfficeDocumentUrl.value = ''
  resolvedOnlyOfficeBaseUrl.value = ''
  resolvedPreviewKind.value = ''
  resolvedWatermark.value = null
  loading.value = false
  errorMessage.value = '当前用户或租户已变化，旧正文与阅读会话已失效，请重新加载正文'
  void resetPreviewState().catch(error => {
    console.error('旧身份正文清理失败：' + resolveViewerErrorMessage(error, '正文资源清理失败'))
  })
}
const isCurrentRenderVersion = (currentRenderVersion: number) => {
  if (previewUnmounted || currentRenderVersion !== renderVersion.value || previewIdentityInvalidated) return false
  if (previewIdentitySnapshot && !matchesPreviewIdentity(previewIdentitySnapshot)) {
    invalidatePreviewIdentity()
    return false
  }
  return true
}
const handlePreviewIdentityChange = () => {
  if (previewIdentitySnapshot) isCurrentRenderVersion(renderVersion.value)
}

const resolvedWatermarkText = computed(() => String(resolvedWatermark.value?.text || '').trim())
const resolvedWatermarkLabel = computed(() => getPreviewWatermarkBadgeLabel(resolvedWatermark.value))
const watermarkDetail = computed(() => buildPreviewWatermarkDetail(resolvedWatermark.value))
const watermarkBackground = computed(() => buildPreviewWatermarkBackground(resolvedWatermark.value))
const canTransformPreview = computed(() => ['PDF', 'IMAGE', 'VIDEO', 'TEXT'].includes(resolvedPreviewKind.value))
const viewerScale = computed(() => viewerZoomPercent.value / 100)
const previewTransform = computed(
  () => `scale(${viewerScale.value}) rotate(${viewerRotationDegrees.value}deg)`
)
const getPdfScale = (page: { width: number; height: number }) => {
  const rotation = viewerRotationDegrees.value
  const widthScale = getProtectedPdfFitScale(page.width, page.height, pdfAvailableWidth.value, rotation)
  const height = rotation % 180 === 0 ? page.height : page.width
  const scale = fitPage.value && pdfAvailableHeight.value ? Math.min(widthScale, pdfAvailableHeight.value / height) : widthScale
  return viewerScale.value * scale
}
const getPdfPreviewTransformStyle = (page: { width: number; height: number }) => ({
  transform: `translate(-50%, -50%) scale(${getPdfScale(page)}) rotate(${viewerRotationDegrees.value}deg)`,
  transformOrigin: 'center center'
})
const flatPreviewViewportStyle = computed(() => getPdfPageViewportStyle(flatPreviewSize.value))
const flatPreviewTransformStyle = computed(() => ({
  width: `${flatPreviewContainerWidth.value}px`,
  transform: `translate(-50%, -50%) ${previewTransform.value}`,
  transformOrigin: 'center center'
}))
const normalizedTextContent = computed(() => textPreviewContent.value.replace(/\r\n?/g, '\n'))
const textPageEntries = computed(() => {
  const lines = normalizedTextContent.value.split('\n')
  const pages: Array<{ text: string; startIndex: number; endIndex: number }> = []
  let startIndex = 0
  for (let index = 0; index < lines.length; index += TEXT_LINES_PER_PAGE) {
    const text = lines.slice(index, index + TEXT_LINES_PER_PAGE).join('\n')
    pages.push({ text, startIndex, endIndex: startIndex + text.length })
    startIndex += text.length + 1
  }
  return pages
})
const textPageSegments = computed(() => {
  const page = textPageEntries.value[textCurrentPage.value - 1]
  if (!page) return []
  const segments: Array<{ text: string; startIndex: number; match: boolean; active: boolean }> = []
  let offset = page.startIndex
  textSearchMatches.value.forEach((match, index) => {
    if (match.endIndex <= page.startIndex || match.startIndex >= page.endIndex) return
    const start = Math.max(page.startIndex, match.startIndex)
    const end = Math.min(page.endIndex, match.endIndex)
    if (start > offset) segments.push({ text: normalizedTextContent.value.slice(offset, start), startIndex: offset, match: false, active: false })
    segments.push({ text: normalizedTextContent.value.slice(start, end), startIndex: start, match: true, active: index === textSearchMatchIndex.value })
    offset = end
  })
  if (offset < page.endIndex) segments.push({ text: normalizedTextContent.value.slice(offset, page.endIndex), startIndex: offset, match: false, active: false })
  return segments
})
const textSearchMessage = computed(() => {
  if (!textSubmittedSearchQuery.value) return '可搜索文本正文'
  if (!textSearchMatches.value.length) return '未找到匹配内容'
  return `第 ${textSearchMatchIndex.value + 1} / ${textSearchMatches.value.length} 处匹配`
})
const resolvedOnlinePreviewSource = computed<OnlineFilePreviewSource | null>(() => {
  if (props.previewSource) {
    const source = props.previewSource
    if (source.type === 'DCC_CONTROLLED_FILE') {
      if (props.controlledFileId !== undefined && props.controlledFileId !== null && props.controlledFileId !== ''
        && String(props.controlledFileId) !== String(source.controlledFileId)) throw new Error('正文source与所选文件身份不一致')
      if (source.distribution && source.bodyReadContext !== undefined) throw new Error('下发义务与正文业务上下文不能混用')
      if (!source.distribution) return buildDccControlledFilePreviewSource(source.controlledFileId, source.bodyReadContext)
    }
    return props.previewSource
  }
  if (props.controlledFileId !== undefined && props.controlledFileId !== null && props.controlledFileId !== '') {
    return buildDccControlledFilePreviewSource(props.controlledFileId)
  }
  return null
})


interface ViewerReadingOwner {
  generation: number
  api: ReturnType<typeof createPreviewReadingApi>
  lifecycle: ReturnType<typeof createPreviewReadingLifecycle>
  summarySequence: number
  failed: boolean
  reportedErrors: Set<string>
  identity: PreviewIdentitySnapshot
}
const readingSummary = shallowRef<PreviewReadingSummary | null>(null)
const readingError = ref('')
const readingCloseError = ref('')
const readingSupported = ref(false)
const readingSourceSnapshot = shallowRef<OnlineFilePreviewSource | null>(null)
let previewReadingOwner: ViewerReadingOwner | null = null
let readingClosePending: Promise<void> = Promise.resolve()
let readingPausedForSignature = false
const readingSummaryPending = new Set<Promise<void>>()
let readingPageActive = true
const isReadingOwner = (owner: ViewerReadingOwner) =>
  isCurrentRenderVersion(owner.generation) && previewReadingOwner === owner
const assertReadingIdentity = (owner: ViewerReadingOwner) => {
  if (matchesPreviewIdentity(owner.identity)) return
  if (owner.generation === renderVersion.value) invalidatePreviewIdentity()
  throw new Error('当前用户或租户已变化，不能使用旧身份的阅读凭证')
}
const reportReadingFailure = (owner: ViewerReadingOwner, error: unknown) => {
  owner.failed = true
  const message = toChineseErrorMessage(resolveViewerErrorMessage(error, '正文阅读计时或统计请求失败'))
  if (owner.reportedErrors.has(message)) return
  owner.reportedErrors.add(message)
  if (isReadingOwner(owner)) {
    readingError.value = message
  } else {
    // Old cleanup failures must be observable without exposing token-bearing request objects.
    console.error('旧正文阅读会话结束未确认：' + message)
  }
}
const refreshReadingSummary = (owner: ViewerReadingOwner): Promise<void> => {
  if (readingPausedForSignature) return Promise.resolve()
  const pending = (async () => {
    const sequence = ++owner.summarySequence
    try {
      assertReadingIdentity(owner)
      const summary = await owner.api.summary()
      if (isReadingOwner(owner) && sequence === owner.summarySequence && !owner.failed) readingSummary.value = summary
    } catch (error) {
      if (!isReadingOwner(owner) || sequence !== owner.summarySequence) return
      reportReadingFailure(owner, error)
      // Summary failure must not lose a session that was already accepted by the server.
      void owner.lifecycle.pause().catch(closeError => reportReadingFailure(owner, closeError))
    }
  })()
  readingSummaryPending.add(pending)
  void pending.then(() => readingSummaryPending.delete(pending))
  return pending
}
const closePreviewReading = () => {
  const owner = previewReadingOwner
  previewReadingOwner = null
  readingSummary.value = null
  readingError.value = ''
  readingSupported.value = false
  readingSourceSnapshot.value = null
  if (!owner) return
  readingClosePending = Promise.all([readingClosePending, owner.lifecycle.dispose()])
    .then(() => undefined)
    .catch(error => {
      reportReadingFailure(owner, error)
      readingCloseError.value = toChineseErrorMessage(resolveViewerErrorMessage(error, '旧正文阅读会话停止失败'))
    })
}
const startPreviewReading = async (generation: number) => {
  await readingClosePending
  if (readingPausedForSignature || !isCurrentRenderVersion(generation) || !registeredPreviewVisible.value || props.previewBlob || props.previewKind
    || errorMessage.value || resolvedPreviewUnavailableReason.value) return
  if (previewReadingOwner?.generation === generation) return
  const source = readingSourceSnapshot.value
  const metadata = resolvedPreviewMetadata.value
  if (!source || !metadata || !['PDF', 'TEXT', 'OFFICE', 'IMAGE', 'AUDIO', 'VIDEO'].includes(resolvedPreviewKind.value)) return
  let scope: PreviewReadingScope
  if (source.type === 'DCC_CONTROLLED_FILE' && !source.distribution) {
    // The captured formal source carries its normalized exact context; never infer distribution/attachment identity.
    if (!source.bodyReadContext) throw new Error('正文阅读计时缺少正规版本上下文')
    scope = { kind: 'CONTROLLED_FILE', fileId: String(source.controlledFileId), bodyReadContext: source.bodyReadContext }
  } else if (source.type === 'EDHR_SPECIAL_NODE_ATTACHMENT') {
    if (typeof source.fileId === 'number' && !Number.isSafeInteger(source.fileId)) throw new Error('正文阅读文件身份超出安全整数范围')
    scope = { kind: 'ONLINE_FILE', fileId: String(source.fileId) }
  } else {
    return
  }
  readingSupported.value = true
  if (!previewIdentitySnapshot) throw new Error('正文阅读缺少已验证的用户与租户身份')
  const api = createPreviewReadingApi(scope, metadata)
  const owner: ViewerReadingOwner = {
    generation, api, summarySequence: 0, failed: false, reportedErrors: new Set(), identity: previewIdentitySnapshot,
    lifecycle: createPreviewReadingLifecycle({
      api: {
        start: async clientId => {
          assertReadingIdentity(owner)
          const session = await api.start(clientId)
          if (isReadingOwner(owner) && !owner.failed) void refreshReadingSummary(owner)
          return session
        },
        heartbeat: async sessionId => {
          assertReadingIdentity(owner)
          const session = await api.heartbeat(sessionId)
          if (isReadingOwner(owner) && !owner.failed) void refreshReadingSummary(owner)
          return session
        },
        stop: async sessionId => {
          assertReadingIdentity(owner)
          const session = await api.stop(sessionId)
          if (isReadingOwner(owner) && !owner.failed) void refreshReadingSummary(owner)
          return session
        }
      },
      visible: () => !readingPausedForSignature && isReadingOwner(owner) && !owner.failed && registeredPreviewVisible.value
        && !errorMessage.value && !resolvedPreviewUnavailableReason.value
        && readingPageActive && document.visibilityState === 'visible' && document.hasFocus(),
      newClientId: createSecureUuid,
      schedule: (tick, intervalMs) => {
        const timer = window.setInterval(() => {
          void tick().catch(error => reportReadingFailure(owner, error))
        }, intervalMs)
        return () => window.clearInterval(timer)
      },
      onError: error => reportReadingFailure(owner, error)
    })
  }
  previewReadingOwner = owner
  if (readingPageActive && document.visibilityState === 'visible' && document.hasFocus()) {
    await owner.lifecycle.resume()
  } else {
    void refreshReadingSummary(owner)
  }
}
const handleReadingActivityChange = () => {
  if (readingPausedForSignature || !isCurrentRenderVersion(renderVersion.value)) return
  const owner = previewReadingOwner
  if (!owner || owner.failed) return
  const action = readingPageActive && document.visibilityState === 'visible' && document.hasFocus()
    ? owner.lifecycle.resume() : owner.lifecycle.pause()
  void action.catch(error => reportReadingFailure(owner, error))
}
const handleReadingPageHide = () => {
  readingPageActive = false
  const owner = previewReadingOwner
  if (owner) void owner.lifecycle.pause().catch(error => reportReadingFailure(owner, error))
}
const handleReadingPageShow = () => {
  readingPageActive = true
  handleReadingActivityChange()
}
const pauseReading = async () => {
  readingPausedForSignature = true
  await readingClosePending
  if (readingCloseError.value) throw new Error(readingCloseError.value)
  try {
    await previewReadingOwner?.lifecycle.pause()
  } catch (error) {
    readingCloseError.value = toChineseErrorMessage(resolveViewerErrorMessage(error, '正文阅读会话停止失败'))
    throw error
  }
  await Promise.all([...readingSummaryPending])
}
const resumeReading = async () => {
  if (readingCloseError.value) throw new Error(readingCloseError.value)
  readingPausedForSignature = false
  if (previewReadingOwner) {
    if (!previewReadingOwner.failed) await previewReadingOwner.lifecycle.resume()
  } else {
    await startPreviewReading(renderVersion.value)
  }
}
defineExpose({ pauseReading, resumeReading })
const formatReadingOpenedAt = (value: string | null) => value === null ? '未记录'
  : new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
      hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(new Date(value)) + '（Asia/Shanghai）'

const bindCanvasRef = (pageNumber: number, element: unknown) => {
  if (element instanceof HTMLCanvasElement) {
    canvasRefMap.set(pageNumber, element)
    return
  }
  canvasRefMap.delete(pageNumber)
}

const bindPdfPageRef = (pageNumber: number, element: unknown) => {
  if (element instanceof HTMLElement) {
    pdfPageRefMap.set(pageNumber, element)
    return
  }
  pdfPageRefMap.delete(pageNumber)
}

const resetPdfTools = () => {
  pdfCurrentPage.value = 1
  pdfPageInput.value = '1'
  pdfNavigationError.value = ''
  pdfTextGeometry.value = {}
  pdfTextPages.value = []
  pdfTextStatus.value = 'idle'
  pdfSearchError.value = ''
  pdfSearchQuery.value = ''
  pdfSubmittedSearchQuery.value = ''
  pdfSearchMatches.value = []
  pdfSearchMatchIndex.value = -1
  pdfPageRefMap.clear()
}

const resetTextTools = () => {
  textCurrentPage.value = 1
  textPageInput.value = '1'
  textNavigationError.value = ''
  textSearchQuery.value = ''
  textSubmittedSearchQuery.value = ''
  textSearchMatches.value = []
  textSearchMatchIndex.value = -1
}

const goToTextPage = (pageNumber: number) => {
  if (!Number.isInteger(pageNumber) || pageNumber < 1 || pageNumber > textPageEntries.value.length) {
    textNavigationError.value = `请输入 1 至 ${textPageEntries.value.length} 之间的整数页码`
    return
  }
  textNavigationError.value = ''
  textCurrentPage.value = pageNumber
  textPageInput.value = String(pageNumber)
}

const handleTextPageJump = () => {
  const input = textPageInput.value.trim()
  if (!/^[1-9]\d*$/.test(input)) {
    textNavigationError.value = `请输入 1 至 ${textPageEntries.value.length} 之间的整数页码`
    return
  }
  goToTextPage(Number(input))
}

const handleTextSearch = () => {
  const query = textSearchQuery.value.trim()
  textSubmittedSearchQuery.value = query
  textSearchMatches.value = []
  if (query) {
    const literalPattern = new RegExp(query.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'giu')
    let pageIndex = 0
    for (const match of normalizedTextContent.value.matchAll(literalPattern)) {
      const startIndex = match.index!
      while (pageIndex + 1 < textPageEntries.value.length && textPageEntries.value[pageIndex + 1].startIndex <= startIndex) pageIndex++
      textSearchMatches.value.push({ pageNumber: pageIndex + 1, startIndex, endIndex: startIndex + match[0].length })
    }
  }
  textSearchMatchIndex.value = textSearchMatches.value.length ? 0 : -1
  if (textSearchMatches.value.length) goToTextPage(textSearchMatches.value[0].pageNumber)
}

const moveTextSearchMatch = (step: number) => {
  const count = textSearchMatches.value.length
  if (!count) return
  textSearchMatchIndex.value = (textSearchMatchIndex.value + step + count) % count
  goToTextPage(textSearchMatches.value[textSearchMatchIndex.value].pageNumber)
}

const goToPdfPage = (pageNumber: number) => {
  if (!Number.isInteger(pageNumber) || pageNumber < 1 || pageNumber > pageEntries.value.length) {
    pdfNavigationError.value = `请输入 1 至 ${pageEntries.value.length} 之间的整数页码`
    return
  }
  const pageElement = pdfPageRefMap.get(pageNumber)
  const frame = viewerFrameRef.value
  if (!pageElement || !frame) {
    pdfNavigationError.value = '正文页面尚未准备好，请等待加载完成'
    return
  }
  pdfNavigationError.value = ''
  pdfCurrentPage.value = pageNumber
  pdfPageInput.value = String(pageNumber)
  frame.scrollTo({ top: pageElement.offsetTop, behavior: 'instant' })
  schedulePdfPaint()
}

const handlePdfPageJump = () => {
  const input = pdfPageInput.value.trim()
  if (!/^[1-9]\d*$/.test(input)) {
    pdfNavigationError.value = `请输入 1 至 ${pageEntries.value.length} 之间的整数页码`
    return
  }
  goToPdfPage(Number(input))
}

const handlePdfScroll = (event: Event) => {
  const frame = viewerFrameRef.value
  if (!frame || event.target !== frame) return
  const page = pdfPageAtOffset(frame.scrollTop + 24)
  pdfCurrentPage.value = page
  pdfPageInput.value = String(page)
  schedulePdfPaint()
}

const handlePdfSearch = () => {
  pdfSubmittedSearchQuery.value = pdfSearchQuery.value.trim()
  pdfSearchMatches.value = pdfCanSearch.value
    ? findPdfTextMatches(pdfTextPages.value, pdfSubmittedSearchQuery.value) : []
  pdfSearchMatchIndex.value = pdfSearchMatches.value.length ? 0 : -1
  if (pdfSearchMatches.value.length) goToPdfPage(pdfSearchMatches.value[0].pageNumber)
}

const movePdfSearchMatch = (step: number) => {
  const count = pdfSearchMatches.value.length
  if (!count) return
  pdfSearchMatchIndex.value = (pdfSearchMatchIndex.value + step + count) % count
  goToPdfPage(pdfSearchMatches.value[pdfSearchMatchIndex.value].pageNumber)
}
const handlePdfSearchNext = () => movePdfSearchMatch(1)
const handlePdfSearchPrevious = () => movePdfSearchMatch(-1)

watch(pdfSearchQuery, () => {
  pdfSubmittedSearchQuery.value = ''
  pdfSearchMatches.value = []
  pdfSearchMatchIndex.value = -1
}, { flush: 'sync' })

const bindTextSearchMatchRef = (element: unknown) => {
  if (element instanceof HTMLElement && element.dataset.activeMatch === 'true') {
    element.scrollIntoView({ block: 'nearest', inline: 'nearest' })
  }
}

watch([flatPreviewContainerRef, flatPreviewStageRef], ([container, stage]) => {
  flatPreviewResizeObserver?.disconnect()
  if (!container || !stage || previewUnmounted) return
  const generation = renderVersion.value
  const measure = () => {
    if (!isCurrentRenderVersion(generation) || container !== flatPreviewContainerRef.value || stage !== flatPreviewStageRef.value) return
    flatPreviewContainerWidth.value = container.clientWidth
    flatPreviewSize.value = { width: stage.offsetWidth, height: stage.offsetHeight }
  }
  flatPreviewResizeObserver = new ResizeObserver(measure)
  flatPreviewResizeObserver.observe(container)
  flatPreviewResizeObserver.observe(stage)
  measure()
}, { flush: 'post' })

watch(textSearchQuery, () => {
  textSubmittedSearchQuery.value = ''
  textSearchMatches.value = []
  textSearchMatchIndex.value = -1
}, { flush: 'sync' })

const blockPreviewInteraction = (event: Event) => {
  event.preventDefault()
  event.stopPropagation()
}

const resetViewerTransformState = () => {
  fitPage.value = false
  viewerZoomPercent.value = DEFAULT_VIEWER_ZOOM_PERCENT
  viewerRotationDegrees.value = 0
}

const handleZoomOut = () => {
  if (viewerZoomPercent.value <= MIN_VIEWER_ZOOM_PERCENT) {
    return
  }
  viewerZoomPercent.value = Math.max(
    MIN_VIEWER_ZOOM_PERCENT,
    viewerZoomPercent.value - VIEWER_ZOOM_STEP_PERCENT
  )
}

const handleZoomIn = () => {
  if (viewerZoomPercent.value >= MAX_VIEWER_ZOOM_PERCENT) {
    return
  }
  viewerZoomPercent.value = Math.min(
    MAX_VIEWER_ZOOM_PERCENT,
    viewerZoomPercent.value + VIEWER_ZOOM_STEP_PERCENT
  )
}

const normalizeRotationDegrees = (degrees: number) => ((degrees % 360) + 360) % 360

const handleRotateRight = () => {
  viewerRotationDegrees.value = normalizeRotationDegrees(viewerRotationDegrees.value + 90)
}

const handleResetViewerTransform = () => {
  resetViewerTransformState()
}

const getPdfPageViewportStyle = (page: { width: number; height: number }) => {
  const scale = resolvedPreviewKind.value === 'PDF' ? getPdfScale(page) : viewerScale.value
  const isQuarterTurn = viewerRotationDegrees.value % 180 !== 0
  const width = isQuarterTurn ? page.height : page.width
  const height = isQuarterTurn ? page.width : page.height
  return {
    width: `${Math.ceil(width * scale)}px`,
    height: `${Math.ceil(height * scale)}px`
  }
}

const normalizePreviewKind = (value?: ControlledFilePreviewKind | null) => {
  if (value) {
    return value
  }
  if (props.previewBlob) {
    return 'PDF' as ControlledFilePreviewKind
  }
  return '' as ControlledFilePreviewKind | ''
}

const withTraceableWatermark = (
  watermark: ControlledPreviewWatermark | null | undefined,
  traceCode?: string | null
) => {
  if (!watermark) {
    return watermark || null
  }
  const resolvedTraceCode = String(traceCode || watermark.traceCode || '').trim()
  if (!resolvedTraceCode) {
    return watermark
  }
  return {
    ...watermark,
    traceCode: resolvedTraceCode
  }
}

const revokeMediaObjectUrl = () => {
  if (mediaObjectUrl.value) {
    URL.revokeObjectURL(mediaObjectUrl.value)
    mediaObjectUrl.value = ''
  }
}

const destroyPdfArtifacts = async (currentRenderVersion?: number) => {
  if (currentRenderVersion !== undefined && !isCurrentRenderVersion(currentRenderVersion)) {
    return
  }
  clearTimeout(pdfRedrawTimer)
  pdfPlanVersion++
  pdfVisibleRange = ''
  const documentToDestroy = pdfDocument.value
  const loadingTaskToDestroy = pdfLoadingTask.value
  // Detach immediately: a newer load must never destroy the same old document twice.
  pdfDocument.value = null
  pdfLoadingTask.value = null
  pageEntries.value = []
  canvasRefMap.clear()
  resetPdfTools()
  // destroy() cancels active rendering/text tasks; cleanup() rejects while a page renders.
  if (documentToDestroy?.destroy) {
    await documentToDestroy.destroy()
  } else if (loadingTaskToDestroy?.destroy) {
    await loadingTaskToDestroy.destroy()
  }
}

const resetPreviewState = async (currentRenderVersion?: number) => {
    if (currentRenderVersion !== undefined && !isCurrentRenderVersion(currentRenderVersion)) {
      return
    }
  clearRegisteredPreview()
  flatPreviewResizeObserver?.disconnect()
  flatPreviewSize.value = { width: 0, height: 0 }
  flatPreviewContainerWidth.value = 0
  revokeMediaObjectUrl()
  textPreviewContent.value = ''
  resetTextTools()
  currentPdfBytes.value = null
  await destroyPdfArtifacts(currentRenderVersion)
  if (currentRenderVersion !== undefined && !isCurrentRenderVersion(currentRenderVersion)) {
    return
  }
}

const resolvePreviewBlob = async (currentRenderVersion: number) => {
  if (props.previewBlob instanceof Uint8Array) {
    if (!isCurrentRenderVersion(currentRenderVersion)) {
      return null
    }
    return { bytes: props.previewBlob, blob: new Blob([props.previewBlob]) }
  }
  if (props.previewBlob instanceof Blob) {
    const bytes = new Uint8Array(await props.previewBlob.arrayBuffer())
    if (!isCurrentRenderVersion(currentRenderVersion)) {
      return null
    }
    return {
      bytes,
      blob: props.previewBlob
    }
  }
  if (resolvedOnlinePreviewSource.value) {
    const preview = await previewOnlineFileWithWatermark(
      resolvedOnlinePreviewSource.value,
      resolvedPreviewMetadata.value || undefined
    )
    if (!isCurrentRenderVersion(currentRenderVersion)) {
      return null
    }
    resolvedWatermark.value = withTraceableWatermark(
      preview.watermark,
      resolvedWatermark.value?.traceCode
    )
    const bytes = new Uint8Array(await preview.blob.arrayBuffer())
    if (!isCurrentRenderVersion(currentRenderVersion)) {
      return null
    }
    return {
      bytes,
      blob: preview.blob
    }
  }
  return null
}

const clonePdfBytesForWorker = (pdfBytes: Uint8Array) => pdfBytes.slice()

const renderPdfPages = async (
  pdfBytes: Uint8Array,
  currentRenderVersion: number,
  scale: number,
  timing?: ReturnType<typeof beginPreviewTiming>
) => {
  const loadingTask = getDocument({
    data: clonePdfBytesForWorker(pdfBytes),
    cMapUrl: `${protectedViewerWorkerBaseUrl}pdfjs/cmaps/`,
    cMapPacked: true,
    useWorkerFetch: false,
    isEvalSupported: false,
    enableXfa: false,
    stopAtErrors: true
  })
  pdfLoadingTask.value = loadingTask
  const loadedDocument = (await loadingTask.promise) as ViewerCanvasDocumentProxy
  if (!isCurrentRenderVersion(currentRenderVersion)) {
    await loadingTask.destroy?.()
    return
  }
  timing?.step('parseMs')
  pdfDocument.value = loadedDocument
  // Reserve scroll positions without fetching every page before first paint.
  const first = await loadedDocument.getPage(1)
  if (!isCurrentRenderVersion(currentRenderVersion)) return
  const { width, height } = first.getViewport({ scale })
  pageEntries.value = Array.from({ length: loadedDocument.numPages }, (_, index) => ({
    pageNumber: index + 1, width, height
  }))
  await nextTick()
  if (!isCurrentRenderVersion(currentRenderVersion)) {
    return
  }
  // The frame exists only after pageEntries mounts. Measure it before drawing.
  measurePdfWidth()
  timing?.step('layoutMs')
  await paintPdfPages(loadedDocument, currentRenderVersion, scale)
}

const paintPdfPages = (
  loadedDocument: ViewerCanvasDocumentProxy,
  currentRenderVersion: number,
  scale: number,
  pageNumber = 1,
  isActive: () => boolean = () => true
) => {
  const paint = async () => {
    const pageEntry = pageEntries.value[pageNumber - 1]
    const outputScale = pdfOutputPixelRatio.value
    if (!isActive() || !isCurrentRenderVersion(currentRenderVersion)) {
      return
    }
    const page = await loadedDocument.getPage(pageEntry.pageNumber)
    if (!isActive() || !isCurrentRenderVersion(currentRenderVersion)) {
      page.cleanup?.()
      return
    }
    const canvas = canvasRefMap.get(pageEntry.pageNumber)
    if (!canvas) {
      throw new Error(`第 ${pageEntry.pageNumber} 页预览画布未准备好`)
    }
    const viewport = page.getViewport({ scale })
    if (pageEntry.width !== viewport.width || pageEntry.height !== viewport.height) {
      pageEntry.width = viewport.width
      pageEntry.height = viewport.height
    }
    // Layout/search coordinates stay in page units; pixels match the final display.
    const renderViewport = page.getViewport({ scale: scale * getPdfScale(pageEntry) * outputScale })
    const pixelWidth = Math.ceil(renderViewport.width)
    const pixelHeight = Math.ceil(renderViewport.height)
    if (canvas.width === pixelWidth && canvas.height === pixelHeight && canvas.dataset.pdfPainted === String(currentRenderVersion)) {
      page.cleanup?.()
      return
    }
    delete canvas.dataset.pdfPainted
    canvas.width = pixelWidth
    canvas.height = pixelHeight
    canvas.style.width = `${viewport.width}px`
    canvas.style.height = `${viewport.height}px`
    const context = canvas.getContext('2d', { alpha: false })
    if (!context) {
      throw new Error(`第 ${pageEntry.pageNumber} 页无法创建预览画布`)
    }
    await page.render({
      canvasContext: context,
      viewport: renderViewport
    }).promise
    if (!isCurrentRenderVersion(currentRenderVersion)) {
      page.cleanup?.()
      return
    }
    if (!isActive()) {
      canvas.width = canvas.height = 0
      page.cleanup?.()
      return
    }
    canvas.dataset.pdfPainted = String(currentRenderVersion)
    // 正式受控章由文件产物承载；页面仅叠加可追溯的预览水印。
    page.cleanup?.()
  }
  // Serialize canvas writes, including resize/zoom requests arriving during a draw.
  const previous = pdfPaintQueue
  let releaseQueue!: () => void
  pdfPaintQueue = new Promise<void>(resolve => { releaseQueue = resolve })
  return (async () => {
    await previous
    try {
      await paint()
    } finally {
      releaseQueue()
    }
  })()
}

// Search coordinates are needed only for the active hit, never for first paint.
watch(() => pdfSearchMatches.value[pdfSearchMatchIndex.value]?.pageNumber, async (pageNumber, _, onCleanup) => {
  const document = pdfDocument.value
  if (!pageNumber || !document || pdfTextGeometry.value[pageNumber]) return
  const currentRenderVersion = renderVersion.value
  let cancelled = false
  onCleanup(() => { cancelled = true })
  try {
    const page = await document.getPage(pageNumber)
    if (cancelled || !isCurrentRenderVersion(currentRenderVersion)) return
    const viewport = page.getViewport({ scale: 1 })
    const content = await page.getTextContent()
    if (cancelled || !isCurrentRenderVersion(currentRenderVersion)) return
    let rawText = ''
    const boxes: typeof pdfTextGeometry.value[number] = []
    for (const item of content.items) {
      if (typeof item.str !== 'string') continue
      const start = rawText.normalize('NFKC').replace(/\s+/gu, ' ').trimStart().length
      rawText += item.str
      const end = rawText.normalize('NFKC').replace(/\s+/gu, ' ').trimStart().length
      if (item.transform && item.width !== undefined && item.height !== undefined && viewport.convertToViewportRectangle) {
        const [x, y] = item.transform.slice(4)
        const rect = viewport.convertToViewportRectangle([x, y, x + item.width, y + item.height])
        boxes.push({ start, end, left: Math.min(rect[0], rect[2]), top: Math.min(rect[1], rect[3]), width: Math.abs(rect[2] - rect[0]), height: Math.abs(rect[3] - rect[1]) })
      }
      if (item.hasEOL) rawText += '\n'
    }
    pdfTextGeometry.value = { [pageNumber]: boxes }
  } catch (error) {
    if (!cancelled && isCurrentRenderVersion(currentRenderVersion)) {
      pdfSearchError.value = toChineseErrorMessage(resolveViewerErrorMessage(error, 'PDF 搜索高亮失败'))
    }
  }
})

const pdfPageAtOffset = (offset: number) => {
  let low = 1
  let high = pageEntries.value.length
  while (low < high) {
    const mid = Math.floor((low + high) / 2)
    const element = pdfPageRefMap.get(mid)
    if (!element || element.offsetTop + element.offsetHeight > offset) high = mid
    else low = mid + 1
  }
  return low
}

const pdfPaintOrder = (first: number, last: number, count: number, bytes: number, pixels: number) => {
  const order: number[] = []
  for (let n = first; n <= last; n++) order.push(n)
  // At four bytes per pixel, 32 megapixels is about 122 MiB of canvas storage.
  const keepAll = count <= 50 && bytes <= 32 * 1024 * 1024 && pixels * count <= 32_000_000
  const distance = keepAll ? count : 2
  for (let i = 1; i <= distance; i++) {
    if (last + i <= count) order.push(last + i)
    if (first - i >= 1) order.push(first - i)
  }
  return order
}

let pdfPlanVersion = 0
let pdfVisibleRange = ''
const schedulePdfPaint = (force = false) => {
  const document = pdfDocument.value
  const bytes = currentPdfBytes.value
  const frame = viewerFrameRef.value
  if (loading.value || errorMessage.value || !document || !bytes || !frame || !pageEntries.value.length) return
  const first = pdfPageAtOffset(frame.scrollTop)
  const last = pdfPageAtOffset(frame.scrollTop + frame.clientHeight)
  const range = first + '-' + last
  if (!force && range === pdfVisibleRange) return
  pdfVisibleRange = range
  clearTimeout(pdfRedrawTimer)
  const plan = ++pdfPlanVersion
  const generation = renderVersion.value
  const current = () => plan === pdfPlanVersion && isCurrentRenderVersion(generation)
  const draw = async () => {
    if (!current()) return
    const entries = pageEntries.value
    const dimensions = (entry: typeof entries[number]) => {
      const scale = getPdfScale(entry) * pdfOutputPixelRatio.value
      return { width: Math.ceil(entry.width * scale), height: Math.ceil(entry.height * scale) }
    }
    const pixels = document.numPages <= 50
      ? Math.max(...entries.map(dimensions).map(size => size.width * size.height)) : 0
    const order = pdfPaintOrder(first, last, document.numPages, bytes.byteLength, pixels)
    const keep = new Set(order)
    for (const [n, canvas] of canvasRefMap) {
      if (!keep.has(n) && canvas.dataset.pdfPainted) {
        delete canvas.dataset.pdfPainted
        canvas.width = canvas.height = 0
      }
    }
    for (const n of order) {
      if (!current()) return
      const entry = entries[n - 1]
      const canvas = canvasRefMap.get(n)
      const size = dimensions(entry)
      if (canvas?.dataset.pdfPainted === String(generation) && canvas.width === size.width && canvas.height === size.height) continue
      const { width, height } = entry
      await paintPdfPages(document, generation, 1, n, current)
      if (!current()) return
      if (width !== entry.width || height !== entry.height) {
        // Mixed page sizes can change both the visible range and the cache budget.
        await nextTick()
        if (current()) schedulePdfPaint(true)
        return
      }
      if (document.numPages > 5 && (n > last || n < first)) {
        await new Promise<void>(resolve => setTimeout(resolve, 16))
      }
    }
  }
  pdfRedrawTimer = setTimeout(() => {
    void draw().catch(error => {
      if (!isCurrentRenderVersion(generation)) return
      errorMessage.value = toChineseErrorMessage(resolveViewerErrorMessage(error, 'PDF 页面绘制失败'))
      clearRegisteredPreview()
    })
  }, 0)
}

watch(viewerFrameRef, (frame, previous) => {
  if (props.readingMode) {
    if (previous) pdfResizeObserver?.unobserve(previous)
    if (frame) pdfResizeObserver?.observe(frame)
  }
  measurePdfWidth()
})
watch([fitPage, pdfAvailableHeight, pdfAvailableWidth, viewerRotationDegrees, viewerZoomPercent], () => {
  if (!props.readingMode || !viewerFrameRef.value || loading.value) return
  const page = pdfCurrentPage.value
  void nextTick(() => {
    if (pdfPageRefMap.has(page)) goToPdfPage(page)
  })
})
watch([pdfAvailableWidth, viewerZoomPercent, viewerRotationDegrees, pdfOutputPixelRatio, loading, fitPage, pdfAvailableHeight],
  () => schedulePdfPaint(true), { flush: 'post' })

const loadPdfTextIndex = async (document: ViewerCanvasDocumentProxy, currentRenderVersion: number) => {
  if (!isCurrentRenderVersion(currentRenderVersion)) return
  pdfTextStatus.value = 'loading'
  try {
    const textPages = await extractPdfTextPages(document, () => isCurrentRenderVersion(currentRenderVersion))
    if (textPages === null || !isCurrentRenderVersion(currentRenderVersion)) return
    pdfTextPages.value = textPages
    pdfTextStatus.value = 'ready'
  } catch (error) {
    if (!isCurrentRenderVersion(currentRenderVersion)) return
    pdfTextStatus.value = 'error'
    pdfSearchError.value = toChineseErrorMessage(resolveViewerErrorMessage(error, 'PDF 正文文本读取失败，无法搜索。'))
  }
}

const loadPreview = async () => {
  const currentRenderVersion = renderVersion.value + 1
  renderVersion.value = currentRenderVersion
  previewIdentityInvalidated = false
  previewIdentitySnapshot = null
  loading.value = true
  clearRegisteredPreview()
  errorMessage.value = ''
  resetViewerTransformState()
  resolvedWatermark.value = props.watermark || null
  resolvedPreviewMetadata.value = null
  resolvedPreviewKind.value = ''
  resolvedOnlyOfficeBaseUrl.value = props.onlyofficeBaseUrl || ''
  resolvedOnlyOfficeDocumentUrl.value = props.onlyofficeDocumentUrl || ''
  resolvedPreviewUnavailableReason.value = props.previewUnavailableReason || ''
  resolvedFileName.value = props.title || ''
  try {
    const source = resolvedOnlinePreviewSource.value
    const timing = beginPreviewTiming(source?.type === 'DCC_CONTROLLED_FILE' ? source.controlledFileId : undefined)
    previewIdentitySnapshot = source ? readPreviewIdentity() : null
    await resetPreviewState(currentRenderVersion)
    if (!isCurrentRenderVersion(currentRenderVersion)) return
    if (resolvedOnlinePreviewSource.value && !props.previewKind) {
      const sourceSnapshot = JSON.parse(JSON.stringify(resolvedOnlinePreviewSource.value)) as OnlineFilePreviewSource
      timing?.step('setupMs')
      const metadata = await getOnlineFilePreviewMetadata(sourceSnapshot)
      timing?.step('metadataMs')
      if (!isCurrentRenderVersion(currentRenderVersion)) {
        return
      }
      resolvedPreviewMetadata.value = metadata
      readingSourceSnapshot.value = sourceSnapshot
      resolvedPreviewKind.value = metadata.previewKind
      resolvedOnlyOfficeBaseUrl.value = metadata.onlyofficeBaseUrl || ''
      resolvedOnlyOfficeDocumentUrl.value = metadata.onlyofficeDocumentUrl || ''
      resolvedPreviewUnavailableReason.value = metadata.previewUnavailableReason || ''
      resolvedWatermark.value =
        withTraceableWatermark(metadata.watermark || resolvedWatermark.value, metadata.watermarkTraceCode) ||
        resolvedWatermark.value
      resolvedFileName.value = metadata.fileName || resolvedFileName.value
    } else {
      resolvedPreviewKind.value = normalizePreviewKind(props.previewKind)
    }

    if (resolvedPreviewUnavailableReason.value) {
      if (resolvedPreviewKind.value !== 'OFFICE') {
        errorMessage.value = resolvedPreviewUnavailableReason.value
      }
      return
    }

    if (resolvedPreviewKind.value === 'OFFICE' || resolvedPreviewKind.value === 'DOWNLOAD_ONLY') {
      return
    }

    timing?.step('prepareMs')
    const previewPayload = await resolvePreviewBlob(currentRenderVersion)
    timing?.step(source ? 'downloadMs' : 'localReadMs')
    if (!previewPayload) {
      return
    }

    if (['IMAGE', 'VIDEO', 'AUDIO'].includes(resolvedPreviewKind.value)) {
      if (!isCurrentRenderVersion(currentRenderVersion)) {
        return
      }
      mediaObjectUrl.value = URL.createObjectURL(previewPayload.blob)
      return
    }

    if (resolvedPreviewKind.value === 'TEXT') {
      if (!isCurrentRenderVersion(currentRenderVersion)) {
        return
      }
      textPreviewContent.value = new TextDecoder().decode(previewPayload.bytes)
      await nextTick()
      if (textPreviewContent.value) markRegisteredPreviewVisible(currentRenderVersion)
      return
    }

    if (!isCurrentRenderVersion(currentRenderVersion)) {
      return
    }
    const scale = 1
    currentPdfBytes.value = previewPayload.bytes
    await renderPdfPages(previewPayload.bytes, currentRenderVersion, scale, timing)
    if (!isCurrentRenderVersion(currentRenderVersion)) return
    timing?.finish()
    if (isCurrentRenderVersion(currentRenderVersion) && pageEntries.value.length
      && readingSourceSnapshot.value && resolvedPreviewMetadata.value) {
      emit('pdfOpened', { source: readingSourceSnapshot.value, metadata: { ...resolvedPreviewMetadata.value } })
    }
    markRegisteredPreviewVisible(currentRenderVersion)
    if (isCurrentRenderVersion(currentRenderVersion) && pdfDocument.value) {
      void loadPdfTextIndex(pdfDocument.value, currentRenderVersion)
    }
  } catch (error) {
    if (isCurrentRenderVersion(currentRenderVersion)) {
      errorMessage.value = toChineseErrorMessage(resolveViewerErrorMessage(error, '受控预览加载失败，请查看错误提示后重试。'))
      clearRegisteredPreview()
    }
  } finally {
    if (isCurrentRenderVersion(currentRenderVersion)) {
      loading.value = false
    }
  }
}

const handleWindowKeydown = (event: KeyboardEvent) => {
  if (shouldBlockPreviewShortcut(event)) {
    blockPreviewInteraction(event)
  }
}

onMounted(() => {
  previewUnmounted = false
  if (viewerShellRef.value) {
    pdfResizeObserver = new ResizeObserver(() => {
      measurePdfWidth()
      schedulePdfPaint()
    })
    pdfResizeObserver.observe(viewerShellRef.value)
    measurePdfWidth()
  }
  window.addEventListener('resize', measurePdfWidth)
  window.addEventListener('keydown', handleWindowKeydown, true)
  window.addEventListener('focus', handleReadingActivityChange)
  window.addEventListener('blur', handleReadingActivityChange)
  window.addEventListener('pagehide', handleReadingPageHide)
  window.addEventListener('pageshow', handleReadingPageShow)
  window.addEventListener('storage', handlePreviewIdentityChange)
  document.addEventListener('visibilitychange', handleReadingActivityChange)
})

const handleOfficeOpened = (event: { documentUrl: string }) => {
  if (!isCurrentRenderVersion(renderVersion.value)) return
  const source = resolvedOnlinePreviewSource.value
  const metadata = resolvedPreviewMetadata.value
  if (previewUnmounted || resolvedPreviewKind.value !== 'OFFICE' || resolvedPreviewUnavailableReason.value
    || !source || !metadata || event.documentUrl !== resolvedOnlyOfficeDocumentUrl.value
    || event.documentUrl !== metadata.onlyofficeDocumentUrl) return
  const sourceSnapshot = source.type === 'DCC_CONTROLLED_FILE' && source.distribution
    ? { ...source, distribution: { ...source.distribution } } : { ...source }
  emit('opened', { source: sourceSnapshot, metadata: { ...metadata } })
  markRegisteredPreviewVisible(renderVersion.value)
}
const handleOfficeError = (event: { documentUrl: string; message: string }) => {
  if (previewUnmounted || event.documentUrl !== resolvedOnlyOfficeDocumentUrl.value
    || resolvedPreviewKind.value !== 'OFFICE') return
  clearRegisteredPreview()
  errorMessage.value = event.message
}

onBeforeUnmount(() => {
  previewUnmounted = true
  pdfResizeObserver?.disconnect()
  renderVersion.value += 1
  void resetPreviewState()
  clearRegisteredPreview()
  clearTimeout(pdfRedrawTimer)
  window.removeEventListener('resize', measurePdfWidth)
  window.removeEventListener('keydown', handleWindowKeydown, true)
  window.removeEventListener('focus', handleReadingActivityChange)
  window.removeEventListener('blur', handleReadingActivityChange)
  window.removeEventListener('pagehide', handleReadingPageHide)
  window.removeEventListener('pageshow', handleReadingPageShow)
  window.removeEventListener('storage', handlePreviewIdentityChange)
  document.removeEventListener('visibilitychange', handleReadingActivityChange)
})

watch(
  () => [
    props.controlledFileId,
    props.previewSource,
    props.previewBlob,
    props.previewKind,
    props.onlyofficeBaseUrl,
    props.onlyofficeDocumentUrl,
    props.previewUnavailableReason,
    props.watermark?.text,
    props.watermark?.traceCode
  ],
  () => {
    loadPreview()
  },
  { immediate: true, deep: true }
)
</script>

<style scoped>
.protected-viewer-compact-tools {
  position: sticky;
  top: 0;
  z-index: 5;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 0;
  background: var(--el-bg-color);
}

.protected-viewer-shell--compact :deep(.onlyoffice-viewer-toolbar) {
  display: none;
}

.protected-viewer-shell--expanded {
  position: fixed;
  inset: 20px;
  z-index: 3000;
  padding: 16px;
  overflow: auto;
  background: var(--el-bg-color);
  box-shadow: 0 0 0 20px rgb(0 0 0 / 40%);
}

.protected-viewer-shell {
  min-width: 0;
  max-width: 100%;
  font-size: 13px;
  user-select: none;
  -webkit-user-select: none;
}

.protected-viewer-reading-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  padding: 8px 12px;
  border: 1px solid #dbe3e7;
  border-radius: 4px;
  background: #f5faf9;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.protected-viewer-reading-error {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 8px;
}

.protected-viewer-pdf-tools {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 8px;
  padding: 12px;
  border: 1px solid #dbe3e7;
  border-radius: 6px;
  font-size: 13px;
}

.protected-viewer-pdf-tools__row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.protected-viewer-pdf-tools__page {
  width: 64px;
  max-width: 100%;
}

.protected-viewer-pdf-tools__query {
  width: min(100%, 240px);
}

.protected-viewer-pdf-tools__error {
  color: var(--el-color-danger);
}

.protected-viewer-pdf-tools__excerpt {
  overflow-wrap: anywhere;
}

.protected-viewer-toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px 12px;
  flex-wrap: wrap;
  margin-bottom: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid #dbe3e7;
}

.protected-viewer-toolbar__actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
  min-width: 0;
  overflow-wrap: anywhere;
}

.protected-viewer-title {
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 22px;
  overflow-wrap: anywhere;
}

.protected-preview-badge {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border-radius: 4px;
  background: #fff5f5;
  border: 1px solid #efcccc;
  color: #c94848;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.protected-preview-badge__hint {
  color: #c94848;
}

.protected-viewer-transform-controls {
  display: flex;
  flex-direction: row;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  width: fit-content;
  max-width: 100%;
  padding: 6px;
  border: 1px solid #dbe3e7;
  border-radius: 6px;
  background: #ffffff;
}

.protected-viewer-transform-controls--sticky {
  position: sticky;
  top: 0;
  z-index: 12;
  align-self: flex-end;
  box-shadow: 0 2px 6px rgb(23 32 51 / 6%);
}

.protected-viewer-transform-controls__status {
  color: #172033;
  font-size: 12px;
  font-weight: 700;
  line-height: 18px;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.protected-viewer-transform-controls__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 4px;
}

.protected-viewer-transform-controls__grid :deep(.el-button) {
  width: 100%;
  min-width: 0;
  padding-right: 10px;
  padding-left: 10px;
}

.protected-viewer-transform-controls__grid :deep(.el-button + .el-button) {
  margin-left: 0;
}

.protected-viewer-frame {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  max-width: 100%;
  overflow: auto;
  padding: 12px;
  border: 1px solid #dbe3e7;
  border-radius: 6px;
  background: #f5f7f8;
}

.protected-viewer-frame--transformable {
  max-height: calc(100vh - 180px);
  overscroll-behavior: contain;
}

.protected-viewer-frame--media,
.protected-viewer-frame--text {
  min-height: 480px;
}

.protected-viewer-frame--audio {
  justify-content: center;
}

.protected-viewer-text-tools {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  border: 1px solid #dbe3e7;
  border-radius: 6px;
  background: #fff;
  font-size: 13px;
}

.protected-viewer-text-tools__row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.protected-viewer-text-tools__page {
  width: 64px;
  max-width: 100%;
}

.protected-viewer-text-tools__query {
  width: min(100%, 240px);
}

.protected-viewer-page {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: center;
}

.protected-viewer-page__header {
  align-self: stretch;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
  text-align: right;
}

.protected-viewer-page__canvas-wrap,
.protected-viewer-image-wrap,
.protected-viewer-media-wrap,
.protected-viewer-text-wrap {
  position: relative;
  display: inline-flex;
  width: 100%;
  justify-content: center;
}

.protected-viewer-page__canvas-wrap,
.protected-viewer-image-wrap {
  overflow: visible;
  padding: 12px;
}

.protected-viewer-page__canvas-viewport {
  position: relative;
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
}

.protected-viewer-page__canvas-viewport > .protected-viewer-transform-stage {
  position: absolute;
  top: 50%;
  left: 50%;
  width: max-content;
}

.protected-viewer-transform-stage {
  position: relative;
  display: inline-flex;
  justify-content: center;
  transition: transform 0.16s ease;
}

.protected-viewer-flat-container {
  display: block;
  min-width: 0;
  padding: 0;
}

.protected-viewer-flat-viewport {
  position: relative;
  margin: 12px auto;
}

.protected-viewer-flat-stage {
  position: absolute;
  top: 50%;
  left: 50%;
  align-items: flex-start;
}

.protected-viewer-canvas,
.protected-viewer-image,
.protected-viewer-video,
.protected-viewer-audio-card {
  max-width: 100%;
  border: 1px solid #dbe3e7;
  border-radius: 6px;
  background: #fff;
  box-shadow: 0 8px 24px rgb(23 32 51 / 8%);
}

.protected-viewer-canvas {
  max-width: none;
  flex-shrink: 0;
  transition: transform 0.16s ease;
}

.protected-viewer-page__canvas-wrap {
  justify-content: safe center;
}

.protected-viewer-video {
  width: min(100%, 960px);
  max-height: 70vh;
}

.protected-viewer-audio-card {
  position: relative;
  width: min(100%, 760px);
  padding: 22px;
}

.protected-viewer-audio-title {
  margin-bottom: 14px;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  word-break: break-word;
}

.protected-viewer-audio {
  position: relative;
  z-index: 1;
  width: 100%;
}

.protected-viewer-text {
  box-sizing: border-box;
  width: 100%;
  min-height: 420px;
  margin: 0;
  padding: 12px;
  border: 1px solid #dbe3e7;
  border-radius: 6px;
  background: #fff;
  box-shadow: 0 8px 24px rgb(23 32 51 / 8%);
  white-space: pre-wrap;
  word-break: break-word;
  color: #172033;
  font-size: 13px;
  line-height: 20px;
}

.protected-viewer-text mark {
  background: #fff1a8;
  color: inherit;
}

.protected-viewer-text mark.protected-viewer-text-match--active {
  background: #ffcc80;
  box-shadow: inset 0 0 0 1px #a85a00;
}

.protected-viewer-page__overlay {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-repeat: repeat;
  background-position: 0 0;
  border-radius: 6px;
}

.protected-viewer-corner-watermark {
  position: sticky;
  bottom: 16px;
  margin-left: auto;
  max-width: min(420px, calc(100% - 32px));
  padding: 10px 14px;
  border-radius: 6px;
  background: rgba(55, 65, 81, 0.58);
  border: 1px solid rgba(251, 191, 36, 0.9);
  color: #f9fafb;
  display: flex;
  flex-direction: column;
  gap: 6px;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.12);
  pointer-events: none;
  z-index: 7;
  backdrop-filter: blur(6px);
}

.protected-viewer-corner-watermark__title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.protected-viewer-corner-watermark__title span:first-child {
  font-size: 13px;
  font-weight: 800;
  color: #fcd34d;
}

.protected-viewer-corner-watermark__hint {
  font-size: 12px;
  font-weight: 700;
  color: #fdba74;
}

.protected-viewer-corner-watermark__detail {
  font-size: 12px;
  line-height: 1.45;
  color: rgba(255, 255, 255, 0.92);
  word-break: break-all;
}
.protected-preview-registered-at {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.protected-viewer-reading-summary span:first-child {
  color: #008f86;
  font-weight: 600;
}

.protected-viewer-shell :deep(.el-button--small) {
  min-height: 32px;
  height: auto;
}

.protected-viewer-pdf-tools__row :deep(.el-button + .el-button),
.protected-viewer-text-tools__row :deep(.el-button + .el-button) {
  margin-left: 0;
}

.protected-viewer-pdf-tools :deep(.el-input__wrapper),
.protected-viewer-text-tools :deep(.el-input__wrapper) {
  min-height: 34px;
}

@media (max-width: 700px) {
  .protected-viewer-toolbar__actions {
    justify-content: flex-start;
    width: 100%;
  }

  .protected-viewer-reading-summary {
    flex-direction: column;
    gap: 6px;
    overflow-wrap: anywhere;
  }

  .protected-viewer-pdf-tools__row,
  .protected-viewer-text-tools__row {
    overflow-wrap: anywhere;
  }

  .protected-viewer-frame {
    padding: 8px;
  }

  .protected-viewer-transform-controls {
    align-self: flex-start;
  }

  .protected-viewer-corner-watermark {
    max-width: 100%;
    padding: 8px;
  }

  .protected-viewer-corner-watermark__title {
    flex-wrap: wrap;
  }

  .protected-viewer-reading-error :deep(.el-button) {
    max-width: 100%;
    white-space: normal;
  }
}

.protected-viewer-shell--compact {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
.protected-viewer-shell--compact > .protected-viewer-toolbar,
.protected-viewer-shell--compact > .protected-viewer-compact-tools { flex-shrink: 0; }
.protected-viewer-shell--compact > :deep(.onlyoffice-viewer-shell) { flex: 1; min-height: 0; }
.protected-viewer-shell--compact > .protected-viewer-frame { flex: 1; min-height: 0; overflow: auto; }
.protected-viewer-shell--compact .protected-viewer-toolbar { padding-bottom: 6px; margin-bottom: 0; }
.protected-viewer-shell--compact.protected-viewer-shell--expanded { height: auto; }
.protected-viewer-shell--review { height: auto; }
.protected-viewer-shell--review.protected-viewer-shell--expanded { z-index: var(--el-index-popper); }
.protected-viewer-shell--review .review-preview-badge { margin-left: auto; }
.protected-viewer-shell--review > .protected-viewer-frame { max-height: 75vh; padding-bottom: 24px; }
.protected-viewer-shell--review > :deep(.onlyoffice-viewer-shell) { flex: none; height: 75vh; min-height: 360px; }
.protected-viewer-trace-details { flex-shrink: 0; margin-top: 8px; padding: 8px 0; color: var(--el-text-color-secondary); font-size: 12px; overflow-wrap: anywhere; }
.protected-viewer-trace-details summary { cursor: pointer; }
</style>

<style scoped>
.protected-viewer-pdf-tools,
.protected-viewer-text-tools { display: flex; flex-direction: row; flex-wrap: wrap; align-items: center; gap: 8px; }
.protected-viewer-pdf-tools__row,
.protected-viewer-text-tools__row { flex: 1; }
.protected-viewer-pdf-tools__row > [role="status"],
.protected-viewer-text-tools__row > [role="status"] { white-space: nowrap; }
.preview-navigation { flex: 0 0 auto; margin-left: auto; }
.protected-viewer-pdf-match { position: absolute; background: rgb(255 176 0 / 45%); outline: 2px solid #e08a00; pointer-events: none; z-index: 1; }
.protected-viewer-pdf-tools__excerpt { flex-basis: 100%; }
</style>
