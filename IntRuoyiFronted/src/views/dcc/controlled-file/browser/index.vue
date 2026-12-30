<template>
  <div class="mb-8px flex">
    <el-radio-group v-model="browserMode" @change="handleBrowserModeChange" class="browser-mode-switch">
      <el-radio-button value="project">项目文件与引用</el-radio-button>
      <el-radio-button value="QMS">QMS文件夹</el-radio-button>
      <el-radio-button value="GENERAL">通用文件夹</el-radio-button>
      <el-radio-button v-if="showArchiveTab" value="archive">作废文件夹</el-radio-button>
      <el-radio-button value="storage">存储目录</el-radio-button>
    </el-radio-group>
  </div>
  <ProjectBrowserPanel v-if="browserMode === 'project' || browserMode === 'QMS' || browserMode === 'GENERAL'" :key="browserMode" :library-scope="browserMode === 'project' ? undefined : browserMode" />
  <ArchiveBrowserPanel v-if="browserMode === 'archive' && canAccessArchive" />
  <el-alert v-else-if="browserMode === 'archive' && checkingArchive" title="正在核对作废归档权限" type="info" :closable="false" />
  <el-alert v-else-if="browserMode === 'archive'" :title="archiveCheckError || (showArchiveTab ? '当前账号缺少「文控作废归档」权限，请联系管理员。' : '作废归档仅限有权限的文控人员或管理员访问')" type="error" :closable="false" />
  <el-row v-show="browserMode === 'storage' || browserMode === 'working'" :gutter="8" class="browser-page-layout">
    <el-col :span="6">
      <ContentWrap class="browser-directory-wrap">
        <div class="mb-12px flex items-center justify-between gap-8px">
          <el-input
            v-model="directoryKeyword"
            class="flex-1"
            clearable
            placeholder="搜索目录"
          >
            <template #prefix>
              <Icon icon="ep:search" />
            </template>
          </el-input>
          <el-button :loading="directoryLoading" @click="refreshDirectories">
            <Icon icon="ep:refresh-right" class="mr-5px" />
            刷新
          </el-button>
        </div>

        <div class="browser-directory-scroll">
          <div v-if="directoryKeyword.trim()" class="browser-directory-search">
            <div v-loading="directorySearchLoading" class="browser-directory-search__list">
              <el-empty
                v-if="!directorySearchLoading && !directorySearchResults.length"
                description="未找到匹配目录"
              />
              <button
                v-for="item in directorySearchResults"
                :key="item.id"
                class="browser-directory-search__item"
                type="button"
                @click="handleDirectorySearchSelect(item)"
              >
                <span class="browser-directory-search__name">{{ item.name }}</span>
                <span class="browser-directory-search__path">
                  {{ item.directoryPath || item.name }}
                </span>
              </button>
            </div>
          </div>

          <el-tree
            ref="directoryTreeRef"
            v-loading="directoryLoading"
            :data="directories"
            :props="directoryTreeProps"
            empty-text="暂无可见目录"
            :expand-on-click-node="false"
            highlight-current
            node-key="id"
            @node-click="handleDirectoryClick"
            @node-expand="handleDirectoryNodeExpand"
            @node-collapse="handleDirectoryNodeCollapse"
          >
            <template #default="{ data }">
              <div class="browser-directory-node">
                <span class="browser-directory-node__name">{{ data.name }}</span>
              </div>
            </template>
          </el-tree>
        </div>
      </ContentWrap>
    </el-col>

    <el-col :span="18">
      <ContentWrap class="browser-list-wrap">
        <el-alert
          v-if="checkinRefreshPending"
          class="mb-12px"
          :closable="false"
          type="warning"
          show-icon
        >
          <template #title>
            文件已检入，新版本为 {{ getDccVersionDisplayText(checkinRefreshPending.versionNo) }}，但列表刷新失败。
          </template>
          <template #default>
            <div class="flex items-center gap-8px">
              <span>请重新加载列表确认最新版本。</span>
              <el-button link type="primary" :loading="checkinRefreshLoading" @click="retryCheckinListRefresh">
                重新加载
              </el-button>
            </div>
          </template>
        </el-alert>
        <UnifiedListTemplate
          class="browser-list-template"
          :table-key="DCC_BROWSER_COLUMN_TABLE_KEY"
          :query-model="queryParams"
          label-width="68px"
          :filter-definitions="dccBrowserQuickFilterDefinitions"
          :quick-filter-state="dccBrowserQuickFilter.state"
          :selected-filter-definition="dccBrowserQuickFilter.selectedDefinition.value"
          :operator-options="dccBrowserQuickFilter.operatorOptions.value"
          :columns="dccBrowserColumns"
          :column-saving="dccBrowserColumnSaving"
          :show-column-reset="false"
          :total="total"
          v-model:page="queryParams.pageNo"
          v-model:limit="queryParams.pageSize"
          @update:quick-filter-state="dccBrowserQuickFilter.updateState"
          @quick-filter-query="dccBrowserQuickFilter.applyQuickFilter"
          @column-change="saveDccBrowserColumnConfig"
          @column-reset="resetDccBrowserColumnConfig"
          @pagination="handlePagination"
          server-filter
          :server-filter-query="getList"
          :column-filter-definitions="listColumnFilterDefinitions0"
        >
          <template #extra-filters>
          <el-form-item class="browser-search-scope-filter" label-width="0">
            <el-segmented
              v-model="searchScope"
              :options="browserSearchScopeOptions"
              @change="handleSearchScopeChange"
            />
          </el-form-item>
          </template>
          <template #actions>
            <el-form-item v-if="canEditMetadata">
              <el-popover
                trigger="click"
                v-model:visible="advancedActionsVisible"
                placement="bottom-end"
                width="360"
                popper-class="browser-advanced-actions-popover"
              >
                <div class="browser-advanced-actions">
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    type="primary"
                    :loading="metadataExporting"
                    @click="handleAdvancedAction(handleMetadataExport)"
                  >
                    <Icon icon="ep:download" class="mr-5px" />
                    导出名编
                  </el-button>
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    @click="handleAdvancedAction(openMetadataImportDialog)"
                  >
                    <Icon icon="ep:upload" class="mr-5px" />
                    导入名编
                  </el-button>
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    type="primary"
                    data-testid="dcc-browser-recognition-record-export"
                    :loading="recognitionRecordExporting"
                    @click="handleAdvancedAction(handleRecognitionRecordExport)"
                  >
                    <Icon icon="ep:download" class="mr-5px" />
                    导出记录
                  </el-button>
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    type="primary"
                    data-testid="dcc-browser-recognition-migration-export"
                    :loading="recognitionMigrationExporting"
                    @click="handleAdvancedAction(handleRecognitionMigrationExport)"
                  >
                    <Icon icon="ep:download" class="mr-5px" />
                    导出迁移
                  </el-button>
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    data-testid="dcc-browser-recognition-migration-import"
                    @click="handleAdvancedAction(openRecognitionMigrationImportDialog)"
                  >
                    <Icon icon="ep:upload" class="mr-5px" />
                    导入迁移
                  </el-button>
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    type="primary"
                    data-testid="dcc-browser-batch-recognition-trigger"
                    :loading="batchRecognitionCreating"
                    @click="handleAdvancedAction(openBatchRecognitionDialog)"
                  >
                    <Icon icon="ep:operation" class="mr-5px" />
                    批量识别
                  </el-button>
                  <el-button
                    plain
                    data-testid="dcc-browser-extension-blacklist-open"
                    @click="handleAdvancedAction(openExtensionBlacklistDialog)"
                  >
                    <Icon icon="ep:hide" class="mr-5px" />
                    后缀黑名单
                  </el-button>
                  <el-button
                    v-if="canEditMetadata"
                    plain
                    type="primary"
                    data-testid="dcc-browser-file-number-recognition-trigger"
                    :loading="batchRecognitionCreating"
                    @click="handleAdvancedAction(openFileNumberRecognitionDialog)"
                  >
                    <Icon icon="ep:operation" class="mr-5px" />
                    识别编号
                  </el-button>
                </div>
                <template #reference>
                  <el-button type="primary" plain>
                    <Icon icon="ep:more-filled" class="mr-5px" />
                    高级
                  </el-button>
                </template>
              </el-popover>
            </el-form-item>
          </template>

          <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
        <el-table
          v-loading="loading"
          border
          data-user-table-column-explicit
          :data-user-table-key="DCC_BROWSER_COLUMN_TABLE_KEY"
          :data="resolveRows(list)"
          :empty-text="tableEmptyText"
          height="100%"
          @header-dragend="handleDccBrowserHeaderDragend"
          @sort-change="handleTemplateSortChange"
        >
          <template #empty>
            <div class="browser-permission-empty-state" data-testid="dcc-browser-permission-empty-state">
              <div class="browser-permission-empty-state__title">{{ tableEmptyText }}</div>
              <div class="browser-permission-empty-state__description">{{ tableEmptyHint }}</div>
            </div>
          </template>
          <el-table-column
            v-if="isDccBrowserColumnVisible('fileName')"
            label="文件名称"
            prop="fileName"
            :min-width="getDccBrowserColumnMinWidthString('fileName', 280)"
            v-bind="sortColumnAttrs('fileName')"
          >
            <template #default="{ row }">
              <el-tooltip
                :content="getBrowserFileNameTooltip(row)"
                placement="top"
                :show-after="300"
              >
                <span class="browser-file-name-wrapper">
                  <el-button
                    v-if="getBrowserRowActionState(getSelectedVersion(row)).canPreview"
                    class="browser-file-name browser-file-name--link"
                    link
                    type="primary"
                    @click="openPreview(getSelectedVersion(row))"
                  >
                    <span class="browser-file-name__text">{{ getBrowserFileDisplayName(row) }}</span>
                  </el-button>
                  <span v-else class="browser-file-name">
                    <span class="browser-file-name__text">{{ getBrowserFileDisplayName(row) }}</span>
                  </span>
                </span>
              </el-tooltip>
              <div
                v-for="metadata in [getBrowserCurrentActiveRowSummary(row)]"
                :key="`${metadata.versionNo}-${metadata.directoryPath}`"
                class="browser-current-active-row-summary"
                data-testid="dcc-browser-current-active-row-summary"
              >
                <el-tag size="small" :type="metadata.versionKindTagType" effect="dark">{{ metadata.versionKindText }}</el-tag>
                <span>版本号：{{ metadata.versionNo }}</span>
                <span>目录路径：{{ metadata.directoryPath }}</span>
                <span>发布文件：{{ metadata.publishedFileStatus }}</span>
                <span>盖章文件：{{ metadata.stampedFileStatus }}</span>
                <span>{{ metadata.currentVersionSource }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isDccBrowserColumnVisible('fileNumber')"
            label="文件编号"
            prop="fileNumber"
            :min-width="getDccBrowserColumnMinWidthString('fileNumber', 220)"
            v-bind="sortColumnAttrs('fileNumber')"
          >
            <template #default="{ row }">
              <div class="browser-file-number-wrapper">
                <div
                  v-if="getSelectedVersion(row).fileNumber"
                  class="browser-file-number-cell"
                >
                  <span class="browser-file-number">
                    {{ getSelectedVersion(row).fileNumber }}
                  </span>
                  <el-tooltip content="复制文件编号" placement="top">
                    <el-button
                      class="browser-file-number-copy"
                      data-testid="dcc-browser-file-number-copy"
                      link
                      type="primary"
                      @click.stop="copyFileNumber(getSelectedVersion(row).fileNumber)"
                    >
                      <Icon icon="ep:copy-document" />
                    </el-button>
                  </el-tooltip>
                </div>
                <span v-else class="browser-file-number">-</span>
                <div
                  v-for="metadata in [getBrowserCurrentActiveRowSummary(row)]"
                  :key="`file-number-${metadata.versionNo}-${metadata.directoryPath}`"
                  class="browser-current-active-row-summary browser-current-active-row-summary--file-number"
                  data-testid="dcc-browser-file-number-current-active-summary"
                >
                  <el-tag size="small" :type="metadata.versionKindTagType" effect="dark">{{ metadata.versionKindText }}</el-tag>
                  <span>版本号：{{ metadata.versionNo }}</span>
                  <span>目录路径：{{ metadata.directoryPath }}</span>
                  <span>发布文件：{{ metadata.publishedFileStatus }}</span>
                  <span>盖章文件：{{ metadata.stampedFileStatus }}</span>
                  <span>{{ metadata.currentVersionSource }}</span>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isDccBrowserColumnVisible('directory')"
            label="所在目录"
            prop="directory"
            :min-width="getDccBrowserColumnMinWidthString('directory', 220)"
            show-overflow-tooltip
            v-bind="sortColumnAttrs('directory')"
          >
            <template #default="{ row }">
              {{ getBrowserDirectoryPath(row.directoryId) }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isDccBrowserColumnVisible('productName')"
            label="产品名称"
            prop="productName"
            :min-width="getDccBrowserColumnMinWidthString('productName', 150)"
            show-overflow-tooltip
            v-bind="sortColumnAttrs('productName')"
          >
            <template #default="{ row }">
              {{ row.productName || '-' }}
            </template>
          </el-table-column>
          <el-table-column v-if="isDccBrowserColumnVisible('category')" label="类别" prop="category" :min-width="getDccBrowserColumnMinWidthString('category', 160)" v-bind="sortColumnAttrs('category')">
            <template #default="{ row }">
              {{ categoryNameMap.get(row.categoryId) || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="版本摘要" v-if="isDccBrowserColumnVisible('versionSummary')" prop="versionSummary" :min-width="getDccBrowserColumnMinWidthString('versionSummary', 340)" v-bind="sortColumnAttrs('versionSummary')">
            <template #default="{ row }">
              <div
                v-for="summary in [
                  getBrowserVersionSummary(
                    getSelectedVersion(row),
                    isSelectedVersionModifying(row),
                    row.currentActiveVersionNo
                  )
                ]"
                :key="`${summary.versionText}-${summary.statusLabel}`"
                class="browser-version-summary"
                data-testid="dcc-browser-version-summary"
              >
                <div class="browser-version-summary__main">
                  <el-select
                    v-model="row.selectedVersionId"
                    class="browser-version-summary__select"
                    placeholder="选择版本"
                    @change="handleVersionChange(row)"
                  >
                    <el-option
                      v-for="item in getVersionOptions(row)"
                      :key="item.id"
                      :label="getBrowserVersionOptionLabel(item)"
                      :value="item.id"
                    />
                  </el-select>
                  <div class="browser-version-summary__tags">
                    <el-tag :type="summary.statusTagType">{{ summary.statusLabel }}</el-tag>
                    <el-tag :type="summary.versionKindTagType">
                      {{ summary.versionKindText }}
                    </el-tag>
                    <el-tag v-if="summary.isCurrentActiveVersion" type="success" effect="dark">
                      当前执行受控版本 / ACTIVE / {{ summary.versionText }}
                    </el-tag>
                    <el-tag v-if="summary.modifying" type="warning">修改中</el-tag>
                  </div>
                </div>
                <div class="browser-version-summary__dates">
                  <span>{{ summary.effectiveText }}</span>
                  <span>{{ summary.publishedText }}</span>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="备注" v-if="isDccBrowserColumnVisible('remark')" prop="remark" :min-width="getDccBrowserColumnMinWidthString('remark', 220)" show-overflow-tooltip v-bind="sortColumnAttrs('remark')">
            <template #default="{ row }">
              {{ getSelectedVersion(row).remark || '-' }}
            </template>
          </el-table-column>
          <el-table-column v-if="isDccBrowserColumnVisible('operation')" label="操作" prop="operation" align="center" :min-width="getDccBrowserColumnMinWidthString('operation', 240)">
            <template #default="{ row }">
              <div class="browser-row-actions">
                <template v-if="isRejectedUpload(getSelectedVersion(row))">
                  <el-button v-if="canRestartRejectedUpload(getSelectedVersion(row))"
                    link type="primary" :loading="applicationRestartLoadingId === getSelectedVersion(row).id"
                    @click="restartRejectedUpload(getSelectedVersion(row))">重新发起本次申请</el-button>
                  <span v-else>仅申请人可重新发起本次申请</span>
                </template>
                <template v-else>
                <el-tag
                  v-if="getSelectedVersion(row).checkedOutBy"
                  type="warning"
                  data-testid="dcc-controlled-browser-checked-out-by"
                >
                  {{ getCheckoutDisplayName(getSelectedVersion(row)) }}
                  · 检出时间：{{ getSelectedVersion(row).checkedOutTime == null ? '未记录' : formatControlledFileDateTime(getSelectedVersion(row).checkedOutTime) }}
                </el-tag>
                <el-button
                  v-if="isValidBrowserOptionId(getSelectedVersion(row).id) && canCheckoutVersion(getSelectedVersion(row)) && !isCheckedOutByCurrentUser(getSelectedVersion(row))"
                  data-testid="dcc-controlled-browser-checkout"
                  link
                  :type="isCheckedOutByOtherUser(getSelectedVersion(row)) ? 'danger' : 'primary'"
                  :class="{ 'browser-row-actions__checkout-locked': isCheckedOutByOtherUser(getSelectedVersion(row)) }"
                  :disabled="isCheckedOutByOtherUser(getSelectedVersion(row))"
                  :title="isCheckedOutByOtherUser(getSelectedVersion(row)) ? '文件已由其他用户检出，暂时无法检出' : ''"
                  :loading="checkoutLoadingId === getSelectedVersion(row).id"
                  @click="handleCheckout(getSelectedVersion(row))"
                >
                  检出
                </el-button>
                <el-button
                  v-if="isValidBrowserOptionId(getSelectedVersion(row).id) && (getSelectedVersion(row).checkedOutBy || getSelectedVersion(row).checkedOut) && isCheckedOutByCurrentUser(getSelectedVersion(row))"
                  data-testid="dcc-controlled-browser-checkin"
                  link
                  type="primary"
                  :loading="checkoutLoadingId === getSelectedVersion(row).id"
                  @click="handleCheckin(getSelectedVersion(row))"
                >
                  检入
                </el-button>
                <el-button
                  v-if="isValidBrowserOptionId(getSelectedVersion(row).id) && (getSelectedVersion(row).checkedOutBy || getSelectedVersion(row).checkedOut) && isCheckedOutByCurrentUser(getSelectedVersion(row))"
                  data-testid="dcc-controlled-browser-cancel-checkout"
                  link
                  @click="handleCancelCheckout(getSelectedVersion(row))"
                >
                  撤销检出
                </el-button>
                <el-button v-if="canOpenCheckoutMaintenance(row)"
                  data-testid="dcc-checkout-maintenance" link type="primary"
                  @click="openCheckoutMaintenance(row)">维护详情</el-button>
                <el-button
                  v-if="getBrowserRowActionState(getSelectedVersion(row)).canPreview"
                  link
                  type="primary"
                  @click="openPreview(getSelectedVersion(row))"
                >
                  浏览
                </el-button>
                <el-button v-if="showRevisionActions(getSelectedVersion(row))"
                  data-testid="dcc-browser-partial-revision"
                  link type="primary" @click="openRevision(getSelectedVersion(row), 'PARTIAL')">局部变更</el-button>
                <el-button v-if="showRevisionActions(getSelectedVersion(row))"
                  data-testid="dcc-browser-replacement-revision" link type="primary"
                  @click="openRevision(getSelectedVersion(row), 'REPLACEMENT')">换版变更</el-button>
                <el-button v-if="getBrowserRowActionState(getSelectedVersion(row)).showObsolete"
                  data-testid="dcc-controlled-browser-obsolete" link type="danger"
                  @click="handleObsolete(getSelectedVersion(row))">作废</el-button>
                <span
                  v-if="!hasBrowserRowActions(row)"
                  class="browser-row-actions__empty"
                  :title="getBrowserRowActionBlockReason(row)"
                >
                  {{ getBrowserRowActionBlockReason(row) || '暂无可用操作' }}
                </span>
                </template>
              </div>
            </template>
          </el-table-column>
        </el-table>
          </template>
        </UnifiedListTemplate>
      </ContentWrap>
    </el-col>
  </el-row>

  <el-dialog
    v-model="metadataImportVisible"
    title="导入文件名/文件编号"
    width="980px"
    destroy-on-close
  >
    <div class="metadata-import-toolbar">
      <el-upload
        v-model:file-list="metadataImportFileList"
        accept=".xlsx,.xls"
        :auto-upload="false"
        :limit="1"
        :on-change="handleMetadataImportFileChange"
        :on-remove="handleMetadataImportFileRemove"
      >
        <el-button>
          <Icon icon="ep:folder-opened" class="mr-5px" />
          选择文件
        </el-button>
      </el-upload>
      <el-button :loading="metadataTemplateDownloading" @click="handleMetadataTemplateDownload">
        <Icon icon="ep:document" class="mr-5px" />
        模板
      </el-button>
      <el-button
        type="primary"
        :loading="metadataImportPreviewLoading"
        @click="handleMetadataImportPreview"
      >
        <Icon icon="ep:view" class="mr-5px" />
        预览
      </el-button>
      <el-button
        type="success"
        :disabled="!metadataImportPreview || metadataImportPreview.failureCount > 0"
        :loading="metadataImportConfirmLoading"
        @click="handleMetadataImportConfirm"
      >
        <Icon icon="ep:circle-check" class="mr-5px" />
        确认导入
      </el-button>
    </div>

    <div v-if="metadataImportPreview" class="metadata-import-summary">
      <el-tag>总数 {{ metadataImportPreview.totalCount }}</el-tag>
      <el-tag type="warning">更新 {{ metadataImportPreview.updateCount }}</el-tag>
      <el-tag>不变 {{ metadataImportPreview.unchangedCount }}</el-tag>
      <el-tag :type="metadataImportPreview.failureCount > 0 ? 'danger' : 'success'">
        失败 {{ metadataImportPreview.failureCount }}
      </el-tag>
    </div>

    <el-table
      v-if="metadataImportPreview"
      :data="metadataImportRows"
      :show-overflow-tooltip="true"
      height="420"
    >
      <el-table-column label="行号" prop="rowNo" width="80" />
      <el-table-column label="受控文件ID" prop="controlledFileId" width="120" />
      <el-table-column label="动作" prop="importAction" width="110">
        <template #default="{ row }">
          <el-tag :type="metadataImportActionTagType(row.importAction)">
            {{ formatMetadataImportAction(row.importAction) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="文件名称" prop="fileName" min-width="220" />
      <el-table-column label="文件编号" prop="fileNumber" min-width="180" />
      <el-table-column label="失败原因" prop="failureReason" min-width="260">
        <template #default="{ row }">{{ row.failureReason ? toChineseErrorMessage(row.failureReason) : '-' }}</template>
      </el-table-column>
    </el-table>
  </el-dialog>

  <el-dialog
    v-model="recognitionMigrationImportVisible"
    title="导入识别迁移包"
    width="1180px"
    destroy-on-close
  >
    <div class="metadata-import-toolbar">
      <el-upload
        v-model:file-list="recognitionMigrationImportFileList"
        accept=".xlsx,.xls"
        :auto-upload="false"
        :limit="1"
        :on-change="handleRecognitionMigrationImportFileChange"
        :on-remove="handleRecognitionMigrationImportFileRemove"
      >
        <el-button>
          <Icon icon="ep:folder-opened" class="mr-5px" />
          选择迁移包
        </el-button>
      </el-upload>
      <el-button
        type="primary"
        data-testid="dcc-browser-recognition-migration-preview"
        :loading="recognitionMigrationImportPreviewLoading"
        @click="handleRecognitionMigrationImportPreview"
      >
        <Icon icon="ep:view" class="mr-5px" />
        预览
      </el-button>
      <el-button
        type="success"
        data-testid="dcc-browser-recognition-migration-confirm"
        :disabled="!recognitionMigrationImportPreview || recognitionMigrationImportPreview.applicableCount <= 0"
        :loading="recognitionMigrationImportConfirmLoading"
        @click="handleRecognitionMigrationImportConfirm"
      >
        <Icon icon="ep:circle-check" class="mr-5px" />
        确认导入
      </el-button>
    </div>

    <div v-if="recognitionMigrationImportPreview" class="metadata-import-summary">
      <el-tag>总数 {{ recognitionMigrationImportPreview.totalCount }}</el-tag>
      <el-tag type="success">可应用 {{ recognitionMigrationImportPreview.applicableCount }}</el-tag>
      <el-tag :type="recognitionMigrationImportPreview.blockedCount > 0 ? 'danger' : 'success'">
        不可应用 {{ recognitionMigrationImportPreview.blockedCount }}
      </el-tag>
      <el-tag :type="recognitionMigrationImportPreview.failedRecognitionCount > 0 ? 'danger' : 'success'">
        识别失败 {{ recognitionMigrationImportPreview.failedRecognitionCount }}
      </el-tag>
      <el-tag v-if="recognitionMigrationImportPreview.appliedCount !== undefined" type="success">
        已应用 {{ recognitionMigrationImportPreview.appliedCount || 0 }}
      </el-tag>
    </div>

    <el-table
      v-if="recognitionMigrationImportPreview"
      :data="recognitionMigrationImportRows"
      :show-overflow-tooltip="true"
      height="460"
    >
      <el-table-column label="行号" prop="rowNo" width="70" />
      <el-table-column label="动作" prop="importAction" width="110">
        <template #default="{ row }">
          <el-tag :type="recognitionMigrationImportActionTagType(row.importAction)">
            {{ formatRecognitionMigrationImportAction(row.importAction) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="目录路径" prop="directoryPath" min-width="180" />
      <el-table-column label="文件名称" prop="fileName" min-width="180" />
      <el-table-column label="文件编号" prop="fileNumber" min-width="140" />
      <el-table-column label="正式服文件ID" prop="targetControlledFileId" width="130" />
      <el-table-column label="识别状态" prop="recognitionStatus" width="130">
        <template #default="{ row }">
          {{ formatRecognitionStatus(row.recognitionStatus) }}
        </template>
      </el-table-column>
      <el-table-column label="产品编码" prop="productCode" min-width="150"><template #default="{ row }"><ProductCodeLink :code="row.productCode" /></template></el-table-column>
      <el-table-column label="产品名称" prop="productName" min-width="150" />
      <el-table-column label="项目编码" prop="projectCode" min-width="130" />
      <el-table-column label="项目名称" prop="projectName" min-width="150" />
      <el-table-column label="文件类型" min-width="220">
        <template #default="{ row }">
          {{ formatRecognitionMigrationFileTypes(row) }}
        </template>
      </el-table-column>
      <el-table-column label="失败原因" prop="failureReason" min-width="260">
        <template #default="{ row }">{{ row.failureReason ? toChineseErrorMessage(row.failureReason) : '-' }}</template>
      </el-table-column>
    </el-table>
  </el-dialog>

  <el-dialog
    v-model="batchRecognitionConfirmVisible"
    title="识别当前文件夹及子文件夹"
    width="680px"
    destroy-on-close
  >
    <div class="batch-recognition-dialog">
      <div class="batch-recognition-dialog__section">
        <div class="batch-recognition-dialog__title">执行上下文</div>
        <div class="batch-recognition-dialog__grid">
          <div class="batch-recognition-dialog__item">
            <span class="batch-recognition-dialog__label">范围</span>
            <span class="batch-recognition-dialog__value">{{ batchRecognitionScopeLabel }}</span>
          </div>
          <div
            v-if="isCurrentDirectorySearch"
            class="batch-recognition-dialog__item batch-recognition-dialog__item--full"
          >
            <span class="batch-recognition-dialog__label">当前目录</span>
            <span class="batch-recognition-dialog__value">{{ selectedDirectoryPath || '-' }}</span>
          </div>
          <div class="batch-recognition-dialog__item">
            <span class="batch-recognition-dialog__label">关键字</span>
            <span class="batch-recognition-dialog__value">{{ batchRecognitionKeywordLabel }}</span>
          </div>
          <div class="batch-recognition-dialog__item">
            <span class="batch-recognition-dialog__label">状态</span>
            <span class="batch-recognition-dialog__value">{{ batchRecognitionStatusFilterLabel }}</span>
          </div>
          <div class="batch-recognition-dialog__item">
            <span class="batch-recognition-dialog__label">类别</span>
            <span class="batch-recognition-dialog__value">{{ batchRecognitionCategoryLabel }}</span>
          </div>
          <div class="batch-recognition-dialog__item batch-recognition-dialog__item--full">
            <span class="batch-recognition-dialog__label">文件名/title 同步</span>
            <span class="batch-recognition-dialog__value">
              识别成功后自动同步 fileName/title/productName/productCode/dccProjectCodeId
            </span>
          </div>
        </div>
      </div>

      <div class="batch-recognition-dialog__section">
        <div class="batch-recognition-dialog__title">并发 Codex 数量</div>
        <el-input-number
          v-model="batchRecognitionForm.workerCount"
          data-testid="dcc-browser-batch-recognition-worker-count"
          :min="1"
          :max="20"
          :step="1"
          :precision="0"
          controls-position="right"
        />
      </div>

      <div class="batch-recognition-dialog__section">
        <div class="batch-recognition-dialog__title">覆盖策略</div>
        <el-radio-group
          v-model="batchRecognitionForm.existingRecordPolicy"
          class="batch-recognition-dialog__policy-group"
          data-testid="dcc-browser-batch-recognition-policy"
        >
          <el-radio
            v-for="item in batchRecognitionExistingRecordPolicyOptions"
            :key="item.value"
            :value="item.value"
          >
            {{ item.label }}
          </el-radio>
        </el-radio-group>
        <div class="batch-recognition-dialog__hint">
          {{ batchRecognitionSelectedPolicyHint }}
        </div>
      </div>
    </div>
    <template #footer>
      <el-button @click="batchRecognitionConfirmVisible = false">取消</el-button>
      <el-button
        type="primary"
        data-testid="dcc-browser-batch-recognition-confirm"
        :loading="batchRecognitionCreating"
        @click="confirmBatchRecognition"
      >
        开始识别
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="batchRecognitionProgressVisible"
    title="批量识别进度"
    width="760px"
  >
    <div v-if="batchRecognitionTask" class="batch-recognition-progress">
      <div class="batch-recognition-progress__header">
        <div class="batch-recognition-progress__context">
          <div class="batch-recognition-progress__context-line">
            <span class="batch-recognition-progress__context-label">范围</span>
            <span class="batch-recognition-progress__context-value">
              {{ batchRecognitionTaskScopeLabel }}
            </span>
          </div>
          <div
            v-if="batchRecognitionTask.scope === BATCH_RECOGNITION_SCOPE_CURRENT"
            class="batch-recognition-progress__context-line"
          >
            <span class="batch-recognition-progress__context-label">目录</span>
            <span class="batch-recognition-progress__context-value">
              {{ batchRecognitionTask.directoryPath || '-' }}
            </span>
          </div>
          <div class="batch-recognition-progress__context-line">
            <span class="batch-recognition-progress__context-label">筛选条件</span>
            <span class="batch-recognition-progress__context-value">
              {{ batchRecognitionTaskFilterSummary }}
            </span>
          </div>
          <div class="batch-recognition-progress__context-line">
            <span class="batch-recognition-progress__context-label">覆盖策略</span>
            <span class="batch-recognition-progress__context-value">
              {{ batchRecognitionTaskExistingRecordPolicyText }}
            </span>
          </div>
        </div>
        <el-tag :type="batchRecognitionStatusTagType" effect="light">
          {{ batchRecognitionStatusText }}
        </el-tag>
      </div>

      <el-progress
        class="batch-recognition-progress__bar"
        :percentage="batchRecognitionProgressPercentage"
        :stroke-width="6"
      />

      <div class="batch-recognition-progress__grid">
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">总数</span>
          <strong class="batch-recognition-progress__value">{{ batchRecognitionTask.totalCount }}</strong>
        </div>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">配置 Codex</span>
          <strong class="batch-recognition-progress__value">
            {{ batchRecognitionTask.workerCount || 0 }}
          </strong>
        </div>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">运行 Codex</span>
          <strong class="batch-recognition-progress__value">
            {{ batchRecognitionTask.activeWorkerCount || 0 }}
          </strong>
        </div>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">已记录文件</span>
          <strong class="batch-recognition-progress__value">
            {{ batchRecognitionTask.recordedFileCount || 0 }}
          </strong>
        </div>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">已处理</span>
          <strong class="batch-recognition-progress__value">
            {{ batchRecognitionTask.processedCount }}
          </strong>
        </div>
        <button
          class="batch-recognition-progress__item batch-recognition-progress__item--action"
          type="button"
          data-testid="dcc-browser-batch-recognition-success-records"
          :disabled="!batchRecognitionTask.successCount"
          @click="showBatchRecognitionRecords('SUCCESS')"
        >
          <span class="batch-recognition-progress__label">成功</span>
          <strong class="batch-recognition-progress__value">{{ batchRecognitionTask.successCount }}</strong>
        </button>
        <button
          class="batch-recognition-progress__item batch-recognition-progress__item--action"
          type="button"
          data-testid="dcc-browser-batch-recognition-failed-records"
          :disabled="!batchRecognitionTask.failedCount"
          @click="showBatchRecognitionRecords('FAILED')"
        >
          <span class="batch-recognition-progress__label">失败</span>
          <strong class="batch-recognition-progress__value">{{ batchRecognitionTask.failedCount }}</strong>
        </button>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">成功 + 失败 = 总数</span>
          <strong class="batch-recognition-progress__value">
            {{ batchRecognitionTask.successCount + batchRecognitionTask.failedCount }}
          </strong>
        </div>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">剩余</span>
          <strong class="batch-recognition-progress__value">
            {{ batchRecognitionTask.remainingCount }}
          </strong>
        </div>
        <div class="batch-recognition-progress__item">
          <span class="batch-recognition-progress__label">当前状态</span>
          <strong class="batch-recognition-progress__value">{{ batchRecognitionStatusText }}</strong>
        </div>
        <div class="batch-recognition-progress__item batch-recognition-progress__item--full">
          <span class="batch-recognition-progress__label">最后错误</span>
          <strong class="batch-recognition-progress__value batch-recognition-progress__value--error">
            {{ batchRecognitionTask.lastFailureMessage || '-' }}
          </strong>
        </div>
      </div>
    </div>
    <template #footer>
      <el-button @click="batchRecognitionProgressVisible = false">
        {{ isBatchRecognitionTaskActive(batchRecognitionTask) ? '隐藏进度' : '关闭' }}
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="extensionBlacklistDialogVisible"
    title="文件后缀黑名单"
    width="520px"
    :close-on-click-modal="false"
  >
    <div v-loading="extensionBlacklistLoading" class="browser-extension-blacklist">
      <el-input
        v-model="extensionBlacklistText"
        data-testid="dcc-browser-extension-blacklist-input"
        type="textarea"
        :rows="6"
        placeholder="例如：*.db、*.pyc"
      />
      <div class="browser-extension-blacklist__hint">
        可用换行、逗号或空格分隔；保存后命中后缀的文件不会出现在文件查阅列表。
      </div>
    </div>
    <template #footer>
      <el-button @click="extensionBlacklistDialogVisible = false">取消</el-button>
      <el-button
        type="primary"
        data-testid="dcc-browser-extension-blacklist-save"
        :loading="extensionBlacklistSaving"
        @click="saveExtensionBlacklist"
      >
        保存
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="checkinDialogVisible"
    title="检入新版本"
    width="560px"
    destroy-on-close
    :before-close="beforeCloseCheckin"
    @closed="resetCheckinDialog"
  >
    <el-form label-position="top" :disabled="checkinSubmitting || checkinCleanupLoading">
      <el-form-item label="检入结果">
        <div data-testid="dcc-controlled-browser-checkin-working-only">
          检入仅生成工作小版本；正式局部变更或换版变更须从所选工作正文单独提交审批。
        </div>
      </el-form-item>
      <el-form-item label="培训要求">
        <el-checkbox
          v-model="checkinForm.needTraining"
          data-testid="dcc-controlled-browser-checkin-need-training"
        >
          需要培训
        </el-checkbox>
      </el-form-item>
      <el-form-item label="修改后的源文件（可选）">
        <el-upload
          data-testid="dcc-controlled-browser-checkin-upload"
          v-model:file-list="checkinFileList"
          :limit="1"
          :auto-upload="true"
          :http-request="uploadCheckinSource"
          :before-remove="clearCheckinUpload"
        >
          <el-button :loading="checkinUploadLoading">
            <Icon icon="ep:upload" class="mr-5px" />
            选择文件
          </el-button>
        </el-upload>
        <div v-if="checkinUpload" class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
          已上传：{{ checkinUpload.fileName }}
        </div>
        <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
          修改说明和检入备注均为必填；源文件可按需上传。检入不允许更改源文件名（含扩展名）。
          <span v-if="checkinTarget?.sourceOriginalFileName">原文件名：{{ checkinTarget.sourceOriginalFileName }}</span>
        </div>
      </el-form-item>
      <el-form-item v-if="isDrawingSourceFile(checkinUpload?.fileName)" label="当前图纸配套PDF" required>
        <el-upload
          v-model:file-list="checkinDrawingPdfFileList"
          :limit="1"
          :auto-upload="true"
          accept=".pdf"
          :http-request="uploadCheckinDrawingPdf"
          :before-remove="discardCheckinDrawingPdf"
        >
          <el-button :loading="checkinDrawingPdfLoading">选择配套PDF</el-button>
        </el-upload>
        <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
          请上传与本次修改后图纸一致的PDF，用于审核预览。
        </div>
      </el-form-item>
      <el-form-item label="修改说明" required>
        <el-input
          v-model="checkinForm.changeDescription"
          data-testid="dcc-controlled-browser-checkin-description"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
        />
      </el-form-item>
      <el-form-item label="本次附件（可选）">
        <CheckinAttachmentsPanel
          ref="checkinAttachmentsRef"
          :context="checkinAttachmentContext"
          :context-key="checkinAttachmentContextKey"
          :disabled="checkinSubmitting || checkinCleanupLoading || checkinUploadLoading || checkinDrawingPdfLoading"
          @state="checkinAttachmentState = $event"
        />
        <p v-if="['REJECTED', 'PENDING_APPLICANT_REWORK', 'WITHDRAWN'].includes(String(checkinTarget?.status || ''))">
          原申请的普通附件随本次检入保留，可在新工作版本中核对；历史培训记录须按本次流程重新填写。
        </p>
      </el-form-item>
      <el-form-item label="检入备注" required>
        <el-input
          v-model="checkinForm.remark"
          data-testid="dcc-controlled-browser-checkin-remark"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="请输入本次检入后的文件备注"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :loading="checkinCleanupLoading" @click="cancelCheckin">取消</el-button>
      <el-button
        data-testid="dcc-controlled-browser-checkin-submit"
        type="primary"
        :loading="checkinSubmitting"
        :disabled="!checkinAttachmentState.ready || checkinAttachmentState.uploading || checkinAttachmentState.cleaning"
        @click="submitCheckin"
      >
        检入并生成工作小版本
      </el-button>
    </template>
  </el-dialog>

  <WorkingTypeStorageRecoveryDialog
    v-if="workingTypeStorageRecoveryMounted"
    v-model="workingTypeStorageRecoveryVisible"
    :file-id="workingTypeStorageRecoveryFileId"
    @recovered="getList"
  />
  <ControlledFileMetadataDialog
    v-if="metadataDialogMounted"
    v-model="metadataDialogVisible"
    :file="metadataEditingFile"
    :categories="categories"
    :directories="directories"
    load-directories-on-open
    @saved="handleMetadataSaved"
  />
</template>

<script lang="ts" setup>
import { preloadOfficeScript } from '../view/preload-office'
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import CheckinAttachmentsPanel from './CheckinAttachmentsPanel.vue'
import { formatControlledFileDateTime } from '../detail/presentation'
import {
  ElMessageBox,
  type ElTree,
  type UploadRequestOptions,
  type UploadUserFile
} from 'element-plus'
import { useClipboard } from '@vueuse/core'
import { isDrawingSourceFile, validateDrawingPdfUpload } from '../upload/submitter'
import download from '@/utils/download'
import { getFileCategoryList, type ControlledFileCategoryVO } from '@/api/dcc/controlledFile/fileCategories'
import {
  getDirectory,
  getDirectoryTree,
  searchDirectories,
  type ControlledFileDirectoryVO
} from '@/api/dcc/controlledFile/directories'
import {
  confirmControlledFileMetadataImport,
  confirmControlledFileRecognitionMigrationImport,
  checkoutControlledFile,
  prepareControlledFileApplicationRestart,
  checkinControlledFile,
  cancelCheckoutControlledFile,
  cleanupControlledFileUploadTicket,
  createControlledFileUploadSessionId,
  createControlledFileBatchRecognitionTask,
  exportControlledFileMetadataExcel,
  exportControlledFileRecognitionMigrationExcel,
  exportControlledFileRecognitionRecordExcel,
  getControlledFileMetadataImportTemplate,
  getControlledFileBatchRecognitionTask,
  getControlledFileBrowserExtensionBlacklist,
  getControlledFileBrowserPage,
  getControlledFileWorkingBrowserPage,
  previewControlledFileRecognitionMigrationImport,
  previewControlledFileMetadataImport,
  saveControlledFileBrowserExtensionBlacklist,
  uploadControlledFilePreview,
  type ControlledFileBatchRecognitionCreateReqVO,
  type ControlledFileBatchRecognitionTaskRespVO,
  type ControlledFileMetadataImportPreviewRespVO,
  type ControlledFileMetadataImportRowRespVO,
  type ControlledFilePageReqVO,
  type ControlledFileRecognitionMigrationImportPreviewRespVO,
  type ControlledFileRecognitionMigrationImportRowRespVO,
  type ControlledFileUploadRespVO,
  type ControlledFileVersionHistoryVO,
  type ControlledFileVO
} from '@/api/dcc/controlledFile/workflow'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import { useUserStore } from '@/store/modules/user'

import { resolveControlledFileReadErrorMessage } from '../shared/utils'
import { getDccVersionDisplayText } from '../shared/version-display'
import { requireCheckinTrainingDefault } from './checkin-training'
import {
  isDccControlledFileActionAllowed
} from '../shared/lifecycle'
import { buildControlledFileViewerPath, startPreviewNavigation } from '../view/presentation'
import { schedulePdfPreload } from '../view/preload-pdf'
import { normalizeDccBodyReadContext, serializeDccBodyReadContext, type DccBodyReadContext } from '@/api/dcc/controlledFile/bodyReadContext'
import {
  DCC_BROWSER_STATE_CACHE_SCHEMA_VERSION,
  buildDccBrowserCacheContext,
  clearDccBrowserRememberedState,
  readDccBrowserMetadataCache,
  readDccBrowserRememberedState,
  writeDccBrowserMetadataCache,
  writeDccBrowserRememberedState,
  type BrowserSearchScopeValue,
  type DccBrowserMetadataDirectoryNode,
  type DccBrowserRememberedState
} from './state-cache'
import {
  BROWSER_STATUS_FILTER_OPTIONS,
  getBrowserVersionSummary,
  getBrowserRowActionState,
  getBrowserPublishedFileStatusText,
  getBrowserStampedFileStatusText
} from './presentation'

defineOptions({ name: 'DccControlledFileBrowser' })

const ControlledFileMetadataDialog = defineAsyncComponent(
  () => import('../shared/ControlledFileMetadataDialog.vue')
)
const WorkingTypeStorageRecoveryDialog = defineAsyncComponent(
  () => import('./WorkingTypeStorageRecoveryDialog.vue')
)

import ProjectBrowserPanel from './ProjectBrowserPanel.vue'
import ArchiveBrowserPanel from './ArchiveBrowserPanel.vue'
import { checkPermi } from '@/utils/permission'
import { resolveWorkingBrowserSelection, workingBrowserIdentityQuery } from '../shared/working-browser-navigation'

const route = useRoute()
const browserMode = ref<'project' | 'storage' | 'working' | 'QMS' | 'GENERAL' | 'archive'>(route.query.browserMode === 'QMS' ? 'QMS' : route.query.browserMode === 'GENERAL' ? 'GENERAL' : route.query.browserMode === 'archive' ? 'archive' : route.query.browserMode === 'working' && (route.query.workingFileId !== undefined || route.query.workingMasterId !== undefined)
  ? 'working' : route.query.directoryId || ['storage', 'working'].includes(String(route.query.browserMode)) ? 'storage' : 'project')
const router = useRouter()
const message = useMessage()
const userStore = useUserStore()
const archiveAdmin = computed(() => userStore.getRoles.some(role => ['super_admin', 'tenant_admin'].includes(role)))
const showArchiveTab = computed(() => archiveAdmin.value || userStore.getRoles.includes('doc_control'))
const canAccessArchive = computed(() => archiveAdmin.value ||
  (showArchiveTab.value && checkPermi(['dcc:controlled-file:archive:query'])))
const checkingArchive = ref(false)
const archiveCheckError = ref('')
watch(browserMode, async mode => {
  if (mode !== 'archive' || !showArchiveTab.value || canAccessArchive.value || checkingArchive.value) return
  checkingArchive.value = true
  archiveCheckError.value = ''
  try {
    await userStore.setUserInfoAction()
  } catch {
    archiveCheckError.value = '核对作废归档权限失败，请刷新页面重试。'
  } finally {
    checkingArchive.value = false
  }
}, { immediate: true })
const { copy: copyToClipboard } = useClipboard({ legacy: true })
const DCC_BROWSER_COLUMN_TABLE_KEY = 'dcc.controlledFile.browser.compactActionsV2'
const dccBrowserDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'fileName', label: '文件名称', minWidth: 280 },
  { key: 'fileNumber', label: '文件编号', minWidth: 220 },
  { key: 'directory', label: '所在目录', minWidth: 220, visible: false },
  { key: 'productName', label: '产品名称', minWidth: 150, visible: false },
  { key: 'category', label: '类别', minWidth: 160, visible: false },
  { key: 'versionSummary', label: '版本摘要', minWidth: 340 },
  { key: 'remark', label: '备注', minWidth: 220, visible: false },
  { key: 'operation', label: '操作', minWidth: 240, hideable: false, business: false }
]
const {
  columns: dccBrowserColumns,
  saving: dccBrowserColumnSaving,
  isColumnVisible: isDccBrowserColumnVisible,
  getColumnMinWidthString: getDccBrowserColumnMinWidthString,
  handleHeaderDragend: handleDccBrowserHeaderDragend,
  saveConfig: saveDccBrowserColumnConfig,
  resetConfig: resetDccBrowserColumnConfig
} = useUserTableColumns(DCC_BROWSER_COLUMN_TABLE_KEY, dccBrowserDefaultColumns)

const DOC_CONTROL_ROLE_CODE = 'doc_control'
const hasMetadataEditorRole = (roles: string[]) => roles.includes(DOC_CONTROL_ROLE_CODE)
const BROWSER_SEARCH_SCOPE_CURRENT = 'current'
const BROWSER_SEARCH_SCOPE_GLOBAL = 'global'
const DCC_BROWSER_ROUTE_PATH = '/dcc/controlled-file/browser'
const BATCH_RECOGNITION_SCOPE_CURRENT = 'CURRENT'
const BATCH_RECOGNITION_SCOPE_GLOBAL = 'GLOBAL'
const BATCH_RECOGNITION_STATUS_WAITING = 'WAITING'
const BATCH_RECOGNITION_STATUS_RUNNING = 'RUNNING'
const BATCH_RECOGNITION_STATUS_COMPLETED = 'COMPLETED'
const BATCH_RECOGNITION_STATUS_FAILED = 'FAILED'
const BATCH_RECOGNITION_STATUS_STOPPED = 'STOPPED'
const BATCH_RECOGNITION_POLL_INTERVAL = 2000
const BATCH_RECOGNITION_POLICY_SKIP_ALL_EXISTING = 'SKIP_ALL_EXISTING'
const BATCH_RECOGNITION_POLICY_RETRY_FAILED = 'RETRY_FAILED'
const BATCH_RECOGNITION_POLICY_OVERWRITE_ALL = 'OVERWRITE_ALL'
const FILE_NUMBER_RECOGNITION_TYPE = 'FILE_NUMBER'
const RECOGNITION_STATUS_UNKNOWN_DCC_BASIC_DATA = 'UNKNOWN_DCC_BASIC_DATA'
const RECOGNITION_STATUS_UNRECOGNIZED_PROJECT_NAME = 'UNRECOGNIZED_PROJECT_NAME'
const RECOGNITION_STATUS_LABELS: Record<string, string> = {
  SUCCESS: '成功',
  FAILED: '失败',
  NO_MATCH: '未知基础数据',
  [RECOGNITION_STATUS_UNKNOWN_DCC_BASIC_DATA]: '未知基础数据',
  [RECOGNITION_STATUS_UNRECOGNIZED_PROJECT_NAME]: '未识别项目名称'
}

const formatRecognitionStatus = (status?: string | null) => {
  if (!status) {
    return '-'
  }
  return RECOGNITION_STATUS_LABELS[status] || status
}

const resolveBrowserErrorMessage = (error: unknown, fallback: string) => {
  const responseMessage = (error as { response?: { data?: { msg?: unknown } } })?.response?.data?.msg
  if (typeof responseMessage === 'string' && responseMessage.trim() && responseMessage !== 'error') {
    return toChineseErrorMessage(responseMessage.trim())
  }
  if (error instanceof Error && error.message && error.message !== 'error') {
    return toChineseErrorMessage(error.message)
  }
  if (typeof error === 'string' && error && error !== 'error') {
    return toChineseErrorMessage(error)
  }
  return fallback
}

type BrowserSearchScope = BrowserSearchScopeValue
type BrowserPaginationPayload = {
  page?: number
  limit?: number
}

const browserSearchScopeOptions = [
  { label: '当前目录', value: BROWSER_SEARCH_SCOPE_CURRENT },
  { label: '全域', value: BROWSER_SEARCH_SCOPE_GLOBAL }
]
const batchRecognitionExistingRecordPolicyOptions = [
  {
    label: '跳过已有记录',
    value: BATCH_RECOGNITION_POLICY_SKIP_ALL_EXISTING,
    hint: '按文件、识别范围和识别版本防重复；已有成功或失败记录会计入对应成功/失败数量。'
  },
  {
    label: '跳过成功，重试失败和未识别',
    value: BATCH_RECOGNITION_POLICY_RETRY_FAILED,
    hint: '已经识别成功的文件不会重复调用 Codex；之前失败、未知基础数据、未识别项目名称、未匹配和没有台账的文件会重新识别。'
  },
  {
    label: '覆盖全部已有值',
    value: BATCH_RECOGNITION_POLICY_OVERWRITE_ALL,
    hint: '本次会重新调用 Codex，并重写已有产品名称、产品编号和项目编码。'
  }
]

const directoryLoading = ref(false)
const loading = ref(false)
let listRequestSequence = 0
const total = ref(0)
const browserListErrorMessage = ref<string>('')
const checkinRefreshLoading = ref(false)
const checkinRefreshPending = ref<{ controlledFileId: number | string; versionNo?: string }>()
const directories = ref<ControlledFileDirectoryNode[]>([])
const categories = ref<ControlledFileCategoryVO[]>([])
const checkoutLoadingId = ref<number | string>()
const checkinDialogVisible = ref(false)
const checkinSubmitting = ref(false)
const checkinUploadLoading = ref(false)
const checkinCleanupLoading = ref(false)
const checkinSourceState = ref<'idle' | 'uploading' | 'ready' | 'failed'>('idle')
let checkinSourceRequestSequence = 0
const checkinDrawingPdfLoading = ref(false)
const checkinDrawingPdfUpload = ref<ControlledFileUploadRespVO>()
const checkinDrawingPdfFileList = ref<UploadUserFile[]>([])
let checkinDrawingPdfRequestSequence = 0
const checkinTarget = ref<ControlledFileBrowserVersion>()
const checkinUploadSessionId = ref(createControlledFileUploadSessionId())
const checkinUpload = ref<ControlledFileUploadRespVO>()
const checkinUploadContext = ref<{ fileId: string; clientSessionId: string; scopedSessionId: string; ticket: string }>()
const checkinFileList = ref<UploadUserFile[]>([])
const checkinForm = reactive<{
  changeDescription: string
  needTraining: boolean
  remark: string
}>({
  changeDescription: '', needTraining: false, remark: ''
})
let checkinDialogGeneration = 0
const checkinAttachmentsRef = ref<InstanceType<typeof CheckinAttachmentsPanel>>()
const checkinAttachmentState = ref({ ready: false, uploading: false, cleaning: false, error: '', count: 0 })
const checkinAttachmentContext = computed(() => {
  const file = checkinTarget.value
  const row = findBrowserRowForVersion(file?.id)
  if (!file || !row?.categoryId) return undefined
  return { categoryId: row.categoryId, controlledFileId: file.id,
    uploadContext: 'CHECKIN' as const, sessionId: checkinUploadSessionId.value }
})
const checkinAttachmentContextKey = computed(() => JSON.stringify([
  userStore.getUser.id, getBrowserCacheContext(), route.fullPath, browserMode.value, checkinUploadSessionId.value
]))
const metadataExporting = ref(false)
const recognitionRecordExporting = ref(false)
const recognitionMigrationExporting = ref(false)
const metadataTemplateDownloading = ref(false)
const metadataImportVisible = ref(false)
const metadataImportPreviewLoading = ref(false)
const metadataImportConfirmLoading = ref(false)
const metadataImportFileList = ref<any[]>([])
const metadataImportFile = ref<File | null>(null)
const metadataImportPreview = ref<ControlledFileMetadataImportPreviewRespVO | null>(null)
const recognitionMigrationImportVisible = ref(false)
const recognitionMigrationImportPreviewLoading = ref(false)
const recognitionMigrationImportConfirmLoading = ref(false)
const recognitionMigrationImportFileList = ref<any[]>([])
const recognitionMigrationImportFile = ref<File | null>(null)
const recognitionMigrationImportPreview =
  ref<ControlledFileRecognitionMigrationImportPreviewRespVO | null>(null)
const metadataDialogVisible = ref(false)
const workingTypeStorageRecoveryMounted = ref(false)
const workingTypeStorageRecoveryVisible = ref(false)
const workingTypeStorageRecoveryFileId = ref<string>()
const metadataDialogMounted = ref(false)
const metadataEditingFile = ref<ControlledFileVO>()
const batchRecognitionConfirmVisible = ref(false)
const batchRecognitionProgressVisible = ref(false)
const batchRecognitionCreating = ref(false)
const batchRecognitionPolling = ref(false)
const batchRecognitionTask = ref<ControlledFileBatchRecognitionTaskRespVO>()
const advancedActionsVisible = ref(false)
const extensionBlacklistDialogVisible = ref(false)
const extensionBlacklistLoading = ref(false)
const extensionBlacklistSaving = ref(false)
const extensionBlacklistText = ref('')

type ControlledFileBrowserOptionId = number | string

type ControlledFileBrowserRow = ControlledFileVO & {
  selectedVersionId?: ControlledFileBrowserOptionId
}

type ControlledFileBrowserVersion = ControlledFileVersionHistoryVO &
  Partial<Pick<ControlledFileVO, 'directoryId'>> &
  Pick<
    ControlledFileVO,
    | 'canEditFile'
    | 'actionProjection'
    | 'canPreview'
    | 'canDownload'
    | 'canDownloadReadOnly'
    | 'canDownloadEditable'
    | 'canPrint'
    | 'publishedArtifactAvailable'
    | 'stampedArtifactAvailable'
    | 'currentActiveVersionNo'
    | 'needTraining'
    | 'checkedOut'
    | 'checkedOutBy'
    | 'checkedOutByName'
    | 'checkedOutTime'
  >

type ControlledFileDirectoryNode = ControlledFileDirectoryVO & {
  leaf?: boolean
  children?: ControlledFileDirectoryNode[]
}

const list = ref<ControlledFileBrowserRow[]>([])
const metadataImportRows = computed<ControlledFileMetadataImportRowRespVO[]>(
  () => metadataImportPreview.value?.rows || []
)
const recognitionMigrationImportRows = computed<ControlledFileRecognitionMigrationImportRowRespVO[]>(
  () => recognitionMigrationImportPreview.value?.rows || []
)

const directoryKeyword = ref('')
const selectedDirectoryId = ref<number>()
const selectedDirectory = ref<ControlledFileDirectoryNode>()
const searchScope = ref<BrowserSearchScope>(BROWSER_SEARCH_SCOPE_CURRENT)
const directorySearchLoading = ref(false)
const directorySearchResults = ref<ControlledFileDirectoryNode[]>([])
const directoryTreeRef = ref<InstanceType<typeof ElTree>>()
const directoryPathMap = ref(new Map<number, string>())
const directoryNodeById = ref(new Map<number, ControlledFileDirectoryNode>())
const directoryChildrenCache = ref(new Map<number | 'root', ControlledFileDirectoryNode[]>())
const expandedDirectoryIds = ref<Set<number>>(new Set())
let directorySearchSeq = 0
let directoryLoadSequence = 0
let categoryLoadSequence = 0

const getBrowserCacheContext = () => {
  const userId = userStore.getUser.id
  if (!userId) {
    throw new Error('DCC 受控浏览本地缓存缺少登录用户上下文，无法继续。')
  }
  return buildDccBrowserCacheContext({
    tenantId: getTenantId(),
    visitTenantId: getVisitTenantId(),
    userId,
    schemaVersion: DCC_BROWSER_STATE_CACHE_SCHEMA_VERSION
  })
}

const DCC_BROWSER_DEFAULT_PAGE_SIZE = 20
const DCC_BROWSER_MIN_PAGE_SIZE = 20

const queryParams = reactive({
  pageNo: 1,
  pageSize: DCC_BROWSER_DEFAULT_PAGE_SIZE,
  categoryId: undefined as number | undefined,
  status: undefined as string | undefined,
  keyword: undefined as string | undefined,
  recognitionStatus: undefined as string | undefined,
  batchRecognitionTaskId: undefined as number | undefined,
  listFilters: '',
  quickFilter: undefined as any
})
const batchRecognitionForm = reactive({
  existingRecordPolicy: BATCH_RECOGNITION_POLICY_RETRY_FAILED,
  workerCount: 5
})
let batchRecognitionPollingTimer: number | undefined
let batchRecognitionPollingInFlight = false
let batchRecognitionTerminalHandled = false

const directoryTreeProps = {
  children: 'children',
  label: 'name',
  isLeaf: 'leaf'
}
const isValidBrowserOptionId = (value: unknown): value is ControlledFileBrowserOptionId =>
  (typeof value === 'number' && Number.isSafeInteger(value) && value > 0) ||
  (typeof value === 'string' && /^[1-9]\d*$/.test(value) && BigInt(value) <= 9223372036854775807n)
const categoryOptions = computed(() =>
  categories.value.filter(
    (item): item is ControlledFileCategoryVO & { id: number } =>
      item.active && isValidBrowserOptionId(item.id) && typeof item.id === 'number'
  )
)
const categoryNameMap = computed(
  () => new Map(categories.value.map((item) => [item.id as number, item.name]))
)
const dccBrowserQuickFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'keyword',
    label: '全文关键字',
    type: 'text',
    queryParamKey: 'keyword',
    placeholder: '请输入文件名称/编号'
  },
  { key: 'fileName', label: '文件名称', type: 'text', placeholder: '请输入文件名称' },
  { key: 'fileNumber', label: '文件编号', type: 'text', placeholder: '请输入文件编号' },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    queryParamKey: 'status',
    options: BROWSER_STATUS_FILTER_OPTIONS
  },
  {
    key: 'categoryId',
    label: '类别',
    type: 'select',
    queryParamKey: 'categoryId',
    options: categoryOptions.value.map((item) => ({ label: item.name, value: item.id as number }))
  }
])
const canEditMetadata = computed(() => hasMetadataEditorRole(userStore.getRoles))
const isCurrentDirectorySearch = computed(() => searchScope.value === BROWSER_SEARCH_SCOPE_CURRENT)
const isGlobalSearch = computed(() => searchScope.value === BROWSER_SEARCH_SCOPE_GLOBAL)
const tableEmptyText = computed(() => {
  if (browserListErrorMessage.value) {
    return '列表数据已失效'
  }
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    return '请先选择受控浏览目录'
  }
  return '无权限或无匹配受控文件'
})
const selectedDirectoryPath = computed(
  () => selectedDirectory.value?.directoryPath || selectedDirectory.value?.name || ''
)
const browserDirectoryScopeText = computed(() => {
  if (isGlobalSearch.value) {
    return '全域受控浏览'
  }
  return selectedDirectoryPath.value || '未选择目录'
})
const browserKeywordText = computed(() => normalizeKeyword(queryParams.keyword) || '未设置')
const browserCategoryText = computed(() => {
  if (!queryParams.categoryId) {
    return '全部类别'
  }
  return categoryNameMap.value.get(queryParams.categoryId) || `类别 #${queryParams.categoryId}`
})
const tableEmptyHint = computed(() => {
  if (browserListErrorMessage.value) {
    return `${browserListErrorMessage.value}。已清空上一次结果，避免把旧文件误认为当前筛选结果。`
  }
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    return '请选择左侧目录后再按目录/分类/项目代码定位受控文件。'
  }
  return `当前筛选条件：目录 ${browserDirectoryScopeText.value}；分类 ${browserCategoryText.value}；关键字 ${browserKeywordText.value}。若目标 ACTIVE 受控文件不可见，通常表示当前账号无权限或筛选条件下无匹配受控文件。`
})
const batchRecognitionScopeLabel = computed(() =>
  isCurrentDirectorySearch.value ? '当前目录 + 子目录' : '全域'
)
const batchRecognitionKeywordLabel = computed(() => normalizeKeyword(queryParams.keyword) || '未设置')
const batchRecognitionStatusFilterLabel = computed(
  () =>
    BROWSER_STATUS_FILTER_OPTIONS.find((item) => item.value === queryParams.status)?.label || '全部状态'
)
const batchRecognitionCategoryLabel = computed(() => {
  if (!queryParams.categoryId) {
    return '全部类别'
  }
  return categoryNameMap.value.get(queryParams.categoryId) || `类别 #${queryParams.categoryId}`
})
const handleAdvancedAction = async (action: () => void | Promise<void>) => {
  advancedActionsVisible.value = false
  await action()
}
const parseExtensionBlacklistText = () =>
  extensionBlacklistText.value
    .split(/[\s,，;；]+/)
    .map((item) => item.trim())
    .filter(Boolean)
const openExtensionBlacklistDialog = async () => {
  extensionBlacklistDialogVisible.value = true
  extensionBlacklistLoading.value = true
  try {
    const data = await getControlledFileBrowserExtensionBlacklist()
    extensionBlacklistText.value = (data.extensionPatterns || []).join('\n')
  } finally {
    extensionBlacklistLoading.value = false
  }
}
const saveExtensionBlacklist = async () => {
  extensionBlacklistSaving.value = true
  try {
    await saveControlledFileBrowserExtensionBlacklist({ extensionPatterns: parseExtensionBlacklistText() })
    message.success('黑名单已保存')
    extensionBlacklistDialogVisible.value = false
    await getList()
  } finally {
    extensionBlacklistSaving.value = false
  }
}
const batchRecognitionTaskScopeLabel = computed(() =>
  batchRecognitionTask.value?.scope === BATCH_RECOGNITION_SCOPE_CURRENT ? '当前目录 + 子目录' : '全域'
)
const batchRecognitionTaskFilterSummary = computed(() => {
  const task = batchRecognitionTask.value
  if (!task) {
    return '-'
  }
  const statusLabel =
    BROWSER_STATUS_FILTER_OPTIONS.find((item) => item.value === task.statusFilter)?.label || '全部状态'
  const categoryLabel = task.categoryId
    ? categoryNameMap.value.get(task.categoryId) || `类别 #${task.categoryId}`
    : '全部类别'
  return `关键字：${task.keyword || '未设置'} / 状态：${statusLabel} / 类别：${categoryLabel}`
})
const getBatchRecognitionExistingRecordPolicyOption = (policy?: string | null) =>
  batchRecognitionExistingRecordPolicyOptions.find((item) => item.value === policy)
const batchRecognitionSelectedPolicyHint = computed(() =>
  getBatchRecognitionExistingRecordPolicyOption(batchRecognitionForm.existingRecordPolicy)?.hint || ''
)
const batchRecognitionTaskExistingRecordPolicyText = computed(() =>
  getBatchRecognitionExistingRecordPolicyOption(batchRecognitionTask.value?.existingRecordPolicy)?.label || '-'
)
const batchRecognitionProgressPercentage = computed(() => {
  const task = batchRecognitionTask.value
  if (!task) {
    return 0
  }
  if (task.totalCount <= 0) {
    return task.status === BATCH_RECOGNITION_STATUS_COMPLETED ? 100 : 0
  }
  return Math.min(100, Math.round((task.processedCount / task.totalCount) * 100))
})
const batchRecognitionStatusText = computed(() =>
  getBatchRecognitionStatusText(batchRecognitionTask.value?.status)
)
const batchRecognitionStatusTagType = computed(() =>
  getBatchRecognitionStatusTagType(batchRecognitionTask.value?.status)
)

const buildCurrentVersionOption = (row: ControlledFileVO): ControlledFileBrowserVersion => ({
  id: row.id,
  title: row.title,
  sourceOriginalFileName: row.sourceOriginalFileName,
  fileNumber: row.fileNumber || '',
  versionNo: row.versionNo,
  changeType: row.changeType,
  rejectedUploadApplicationId: row.rejectedUploadApplicationId,
  controlledTime: row.controlledTime,
  revisionBaseActiveControlledFileId: row.revisionBaseActiveControlledFileId,
  status: row.status,
  needTraining: row.needTraining,
  requesterId: row.requesterId,
  publishedArtifactAvailable: row.publishedArtifactAvailable,
  stampedArtifactAvailable: row.stampedArtifactAvailable,
  currentActiveVersionNo: row.currentActiveVersionNo,
  effectiveDate: row.effectiveDate,
  publishedTime: row.publishedTime,
  obsoletedTime: row.obsoletedTime,
  supersededByFileId: row.supersededByFileId,
  remark: row.remark,
  createTime: row.versionHistory?.find((version) => String(version.id) === String(row.id))?.createTime,
  changeDescription: (row.versionHistory?.find((version) => String(version.id) === String(row.id)) ?? row).changeDescription,
  directoryId: row.directoryId,
  canPreview: row.canPreview,
  canDownload: row.canDownload,
  canDownloadReadOnly: row.canDownloadReadOnly,
  canDownloadEditable: row.canDownloadEditable,
  canPrint: row.canPrint,
  modifying: row.modifying,
  canEditFile: row.canEditFile,
  actionProjection: row.actionProjection,
  checkedOut: row.checkedOut,
  checkedOutBy: row.checkedOutBy,
  checkedOutByName: row.checkedOutByName,
  checkedOutTime: row.checkedOutTime
})

const hydrateCurrentBrowserVersionActionState = (
  row: ControlledFileBrowserRow,
  version: ControlledFileBrowserVersion
): ControlledFileBrowserVersion => {
  if (String(version.id) !== String(row.id)) {
    return version
  }
  return {
    ...version,
    changeType: version.changeType,
    controlledTime: version.controlledTime,
    publishedArtifactAvailable:
      version.publishedArtifactAvailable ?? row.publishedArtifactAvailable,
    stampedArtifactAvailable:
      version.stampedArtifactAvailable ?? row.stampedArtifactAvailable,
    currentActiveVersionNo: version.currentActiveVersionNo ?? row.currentActiveVersionNo,
    requesterId: version.requesterId ?? row.requesterId,
    needTraining: version.needTraining ?? row.needTraining,
    canEditFile: version.canEditFile ?? row.canEditFile,
    canPreview: version.canPreview ?? row.canPreview,
    canDownload: version.canDownload ?? row.canDownload,
    canDownloadReadOnly: version.canDownloadReadOnly ?? row.canDownloadReadOnly,
    canDownloadEditable: version.canDownloadEditable ?? row.canDownloadEditable,
    canPrint: version.canPrint ?? row.canPrint,
    actionProjection: version.actionProjection ?? row.actionProjection,
    checkedOut: version.checkedOut ?? row.checkedOut,
    checkedOutBy: version.checkedOutBy ?? row.checkedOutBy,
    checkedOutByName: version.checkedOutByName ?? row.checkedOutByName,
    checkedOutTime: version.checkedOutTime ?? row.checkedOutTime
  }
}

const getVersionOptions = (row: ControlledFileBrowserRow): ControlledFileBrowserVersion[] => {
  const historyOptions = (row.versionHistory || [])
    .filter((item): item is ControlledFileBrowserVersion => isValidBrowserOptionId(item.id))
    .map((version) => hydrateCurrentBrowserVersionActionState(row, version))
  if (!isValidBrowserOptionId(row.id)) {
    return historyOptions
  }
  const currentOption = hydrateCurrentBrowserVersionActionState(row, buildCurrentVersionOption(row))
  if (historyOptions.some((item) => String(item.id) === String(currentOption.id))) {
    return historyOptions
  }
  return [currentOption, ...historyOptions]
}

const resolveInitialSelectedVersionId = (row: ControlledFileVO,
  selectedQuery = browserMode.value === 'working' ? route.query : {}): ControlledFileBrowserOptionId | undefined => {
  const options = getVersionOptions(row as ControlledFileBrowserRow)
  const requested = resolveWorkingBrowserSelection(row, options, selectedQuery)
  if (requested !== undefined) return requested
  const currentActiveVersionNo = String(row.currentActiveVersionNo || '').trim()
  const currentActiveOption = options.find(
    (item) =>
      item.status === 'ACTIVE' &&
      (!currentActiveVersionNo || String(item.versionNo || '').trim() === currentActiveVersionNo)
  )
  if (currentActiveOption) return currentActiveOption.id
  const responseVersion = options.find((item) => String(item.id) === String(row.id))
  if (!responseVersion) throw new Error('文件列表缺少响应版本的精确身份，请重新读取')
  return responseVersion.id
}

const resolveSelectedVersionId = (
  row: ControlledFileBrowserRow,
  previousSelectedVersionId?: ControlledFileBrowserOptionId
): ControlledFileBrowserOptionId | undefined => {
  if (
    isValidBrowserOptionId(previousSelectedVersionId) &&
    getVersionOptions(row).some((item) => String(item.id) === String(previousSelectedVersionId))
  ) {
    return previousSelectedVersionId
  }
  return resolveInitialSelectedVersionId(row)
}

const getBrowserVersionOptionLabel = (version: ControlledFileBrowserVersion) => {
  const label = getDccVersionDisplayText(version.versionNo)
  if (label !== '草稿') return label
  const hasCreateTime = typeof version.createTime === 'number' || Boolean(version.createTime?.trim())
  return [
    label,
    hasCreateTime ? `编制时间：${formatControlledFileDateTime(version.createTime)}` : '编制时间未提供',
    version.changeDescription?.trim() || '说明未提供'
  ].join(' · ')
}

const getSelectedVersion = (row: ControlledFileBrowserRow): ControlledFileBrowserVersion => {
  const selected = getVersionOptions(row).find((item) => String(item.id) === String(row.selectedVersionId))
  if (!selected) throw new Error('所选版本身份已失效，请重新读取文件列表并选择版本')
  return selected
}

const handleVersionChange = (row: ControlledFileBrowserRow) => {
  const selectedVersionId = getSelectedVersion(row).id
  row.selectedVersionId = isValidBrowserOptionId(selectedVersionId)
    ? selectedVersionId
    : resolveInitialSelectedVersionId(row)
}

const getBrowserDirectoryPath = (directoryId?: number | null) => {
  if (!directoryId) {
    return '-'
  }
  if (directoryId === selectedDirectoryId.value && selectedDirectoryPath.value) {
    return selectedDirectoryPath.value
  }
  return directoryPathMap.value.get(directoryId) || '-'
}

const getBrowserFileDisplayName = (row: ControlledFileBrowserRow) => {
  return getSelectedVersion(row).title || row.fileName || '-'
}

const getBrowserFileNameTooltip = (row: ControlledFileBrowserRow) => {
  const displayName = getBrowserFileDisplayName(row)
  const sourceName = String(row.fileName || '').trim()
  if (sourceName && sourceName !== displayName) {
    return `文件名称：${displayName}\n源文件名：${sourceName}`
  }
  return displayName
}

const getBrowserCurrentActiveRowSummary = (row: ControlledFileBrowserRow) => {
  const selectedVersion = getSelectedVersion(row)
  const summary = getBrowserVersionSummary(
    selectedVersion,
    isSelectedVersionModifying(row),
    row.currentActiveVersionNo
  )
  return {
    versionNo: summary.versionText,
    versionKindText: summary.versionKindText,
    versionKindTagType: summary.versionKindTagType,
    directoryPath: getBrowserDirectoryPath(row.directoryId),
    publishedFileStatus: getBrowserPublishedFileStatusText(selectedVersion),
    stampedFileStatus: getBrowserStampedFileStatusText(selectedVersion),
    currentVersionSource: summary.currentVersionSourceText
  }
}

const hasBrowserRowActions = (row: ControlledFileBrowserRow) => {
  const file = getSelectedVersion(row)
  return isValidBrowserOptionId(file.id)
    || getBrowserRowActionState(file).canPreview || getBrowserRowActionState(file).showObsolete
}

const getBrowserRowActionBlockReason = (row: ControlledFileBrowserRow) => {
  if (hasBrowserRowActions(row)) {
    return ''
  }
  return getBrowserRowActionState(getSelectedVersion(row)).actionReadonlyReason
}

const isCheckedOutByCurrentUser = (file: ControlledFileVO | ControlledFileBrowserVersion) =>
  Boolean(file.checkedOutBy && String(file.checkedOutBy) === String(userStore.getUser.id))

const isCheckedOutByOtherUser = (file: ControlledFileVO | ControlledFileBrowserVersion) =>
  Boolean(file.checkedOut || file.checkedOutBy) && !isCheckedOutByCurrentUser(file)

const canOpenCheckoutMaintenance = (row: ControlledFileBrowserRow) =>
  browserMode.value === 'working' && isValidBrowserOptionId(getSelectedVersion(row).id)
  && !['OBSOLETE', 'SUPERSEDED'].includes(getSelectedVersion(row).status)
  && getVersionOptions(row).some(isCheckedOutByCurrentUser)

const openCheckoutMaintenance = (row: ControlledFileBrowserRow) => {
  if (!canOpenCheckoutMaintenance(row)) return
  openManagement(getSelectedVersion(row).id)
}

const canEditVersion = (file: ControlledFileVO | ControlledFileBrowserVersion) =>
  file.canEditFile === true

const canCheckoutVersion = (file: ControlledFileVO | ControlledFileBrowserVersion) =>
  !isRejectedUpload(file) && Boolean(canEditVersion(file) || isDccControlledFileActionAllowed(file, 'MAJOR_REVISION'))

const isRejectedUpload = (file: ControlledFileVO | ControlledFileBrowserVersion) =>
  file.rejectedUploadApplicationId != null || (file.status === 'REJECTED' && file.changeType === 'NEW')

const canRestartRejectedUpload = (file: ControlledFileBrowserVersion) =>
  isRejectedUpload(file) && isValidBrowserOptionId(file.id) && file.canEditFile === true
  && String(file.requesterId) === String(userStore.getUser.id)
  && checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit'])

const applicationRestartLoadingId = ref<number | string>()
const restartRejectedUpload = async (file: ControlledFileBrowserVersion) => {
  if (!canRestartRejectedUpload(file) || applicationRestartLoadingId.value != null) return
  applicationRestartLoadingId.value = file.id
  try {
    if (isCheckedOutByCurrentUser(file)) {
      await ElMessageBox.confirm('此版本此前已由你检出。继续将撤销这次检出，并使用原申请的正文重新发起。', '重新发起本次申请')
      const unlocked = await cancelCheckoutControlledFile(file.id, { reason: '重新发起已驳回的上传申请' })
      applyCheckoutProjection(unlocked)
    }
    const id = await prepareControlledFileApplicationRestart(file.rejectedUploadApplicationId ?? file.id)
    openManagement(id, { restartApplication: '1' })
  } finally { applicationRestartLoadingId.value = undefined }
}




const getCheckoutActionBlockReason = (
  file: ControlledFileBrowserVersion, action: 'CHECKOUT' | 'CHECKIN' | 'CANCEL_CHECKOUT'
) => {
  if (isRejectedUpload(file)) return '上传申请已驳回，只能重新发起本次申请'
  if (!isValidBrowserOptionId(file.id)) return '文件缺少有效编号，请刷新后重试'
  if (!checkPermi(['dcc:controlled-file:edit']) || !canEditVersion(file)) {
    return '当前账号没有本文件编辑权限'
  }
  if (action === 'CHECKOUT') {
    if (file.checkedOutBy || file.checkedOut) return '文件已检出，请先检入或撤销检出'
    return canCheckoutVersion(file) ? '' : '当前文件状态不支持检出'
  }
  if (!file.checkedOutBy && !file.checkedOut) return '文件尚未检出，请先检出'
  if (!isCheckedOutByCurrentUser(file)) return '文件由其他账号检出，仅检出人可以检入或撤销检出'
  return ''
}









const getCheckoutDisplayName = (file: ControlledFileVO | ControlledFileBrowserVersion) =>
  file.checkedOutByName ? `已由${file.checkedOutByName}检出` : (file.checkedOutBy ? '文件已检出，检出人姓名未记录' : '')

const mergeCheckoutProjection = (
  target: ControlledFileBrowserRow | ControlledFileBrowserVersion,
  source: ControlledFileVO
) => {
  target.checkedOut = source.checkedOut
  target.checkedOutBy = source.checkedOutBy
  target.checkedOutByName = source.checkedOutByName
  target.checkedOutTime = source.checkedOutTime
  target.checkedOutReason = source.checkedOutReason
}

const applyCheckoutProjection = (updatedFile: ControlledFileVO) => {
  if (!isValidBrowserOptionId(updatedFile.id)) {
    throw new Error('检入检出接口未返回受控文件编号，页面无法确认当前文件状态。')
  }
  const updatedFileId = String(updatedFile.id)
  const targetRow = list.value.find(
    (row) =>
      String(row.id) === updatedFileId ||
      (row.versionHistory || []).some((version) => String(version.id) === updatedFileId)
  )
  if (!targetRow) {
    throw new Error('检入检出接口返回的文件不在当前受控浏览列表中，页面无法确认当前文件状态。')
  }
  if (String(targetRow.id) === updatedFileId) {
    mergeCheckoutProjection(targetRow, updatedFile)
  }
  targetRow.versionHistory = (targetRow.versionHistory || []).map((version) => {
    if (String(version.id) !== updatedFileId) {
      return version
    }
    const mergedVersion = { ...version } as ControlledFileBrowserVersion
    mergeCheckoutProjection(mergedVersion, updatedFile)
    return mergedVersion
  })
  targetRow.selectedVersionId = resolveSelectedVersionId(targetRow, updatedFile.id)
}

const handleCheckout = async (file: ControlledFileBrowserVersion) => {
  const blockReason = getCheckoutActionBlockReason(file, 'CHECKOUT')
  if (blockReason) {
    message.warning(blockReason)
    return
  }
  const id = file.id
  checkoutLoadingId.value = id
  try {
    const { value: reason } = await ElMessageBox.prompt('请输入本次修改原因', '检出文件', {
      inputPlaceholder: '例如：修订操作步骤',
      inputValidator: (value) => value.trim() ? true : '请输入检出原因',
      confirmButtonText: '检出',
      cancelButtonText: '取消'
    })
    const updatedFile = await checkoutControlledFile(id, { reason: reason.trim() })
    applyCheckoutProjection(updatedFile)
    message.success('文件已检出')
    await getList()
    applyCheckoutProjection(updatedFile)
  } catch (error) {
    message.error(resolveBrowserErrorMessage(error, '文件检出失败，请稍后重试。'))
  } finally {
    if (checkoutLoadingId.value === id) checkoutLoadingId.value = undefined
  }
}

const handleCheckin = (file: ControlledFileBrowserVersion) => {
  const blockReason = getCheckoutActionBlockReason(file, 'CHECKIN')
  if (blockReason) {
    message.warning(blockReason)
    return
  }
  if (checkinSubmitting.value || checkinCleanupLoading.value || checkinUploadLoading.value || checkinDrawingPdfLoading.value
    || checkinAttachmentState.value.uploading || checkinAttachmentState.value.cleaning) {
    message.warning('请先完成当前检入会话。')
    return
  }
  let needTraining: boolean
  try {
    needTraining = requireCheckinTrainingDefault(file)
  } catch (error) {
    message.error(resolveBrowserErrorMessage(error, '无法核对所选版本的培训选择'))
    return
  }
  resetCheckinDialog()
  checkinTarget.value = file
  checkinForm.needTraining = needTraining
  if (['REJECTED', 'PENDING_APPLICANT_REWORK', 'WITHDRAWN'].includes(String(file.status || ''))) {
    checkinForm.changeDescription = file.changeDescription || ''
    checkinForm.remark = file.remark || ''
  }
  checkinDialogVisible.value = true
}

const resetCheckinDialog = () => {
  checkinDialogGeneration++
  checkinSourceRequestSequence += 1
  checkinSourceState.value = 'idle'
  checkinAttachmentState.value = { ready: false, uploading: false, cleaning: false, error: '', count: 0 }
  checkinUploadLoading.value = false
  checkinTarget.value = undefined
  checkinUpload.value = undefined
  checkinUploadContext.value = undefined
  checkinFileList.value = []
  checkinForm.changeDescription = ''
  checkinForm.needTraining = false
  checkinForm.remark = ''
  checkinUploadSessionId.value = createControlledFileUploadSessionId()
  clearCheckinDrawingPdf()
}

const clearCheckinDrawingPdf = () => {
  checkinDrawingPdfRequestSequence += 1
  checkinDrawingPdfLoading.value = false
  checkinDrawingPdfUpload.value = undefined
  checkinDrawingPdfFileList.value = []
}

const cleanupCheckinTicket = async (upload?: ControlledFileUploadRespVO) => {
  if (!upload) return
  if (!upload.uploadTicket || !upload.sessionId) throw new Error('待删除文件缺少票据或所属会话，无法安全清理。')
  const result = await cleanupControlledFileUploadTicket(upload.sessionId, upload.uploadTicket, upload.requestId)
  if (result.cleanupStatus !== 'CLEANED' || result.bindable !== false) {
    throw new Error('临时文件尚未确认清理，请重试。')
  }
}

const clearCheckinUpload = async () => {
  if (checkinSubmitting.value || checkinUploadLoading.value || checkinDrawingPdfLoading.value || checkinCleanupLoading.value) {
    message.warning('请等待当前上传、检入或清理完成。')
    return false
  }
  checkinCleanupLoading.value = true
  try {
    await cleanupCheckinTicket(checkinDrawingPdfUpload.value)
    clearCheckinDrawingPdf()
    await cleanupCheckinTicket(checkinUpload.value)
    checkinSourceRequestSequence += 1
    checkinSourceState.value = 'idle'
    checkinUploadLoading.value = false
    checkinUpload.value = undefined
    checkinUploadContext.value = undefined
    return true
  } catch (error) {
    message.error(resolveBrowserErrorMessage(error, '临时文件清理失败，已保留票据，请重试。'))
    return false
  } finally {
    checkinCleanupLoading.value = false
  }
}

const discardCheckinDrawingPdf = async () => {
  if (checkinSubmitting.value || checkinUploadLoading.value || checkinDrawingPdfLoading.value || checkinCleanupLoading.value) {
    message.warning('请等待当前上传、检入或清理完成。')
    return false
  }
  checkinCleanupLoading.value = true
  try {
    await cleanupCheckinTicket(checkinDrawingPdfUpload.value)
    clearCheckinDrawingPdf()
    return true
  } catch (error) {
    message.error(resolveBrowserErrorMessage(error, '配套PDF清理失败，已保留票据，请重试。'))
    return false
  } finally {
    checkinCleanupLoading.value = false
  }
}

const cancelCheckin = async () => {
  if (!checkinAttachmentsRef.value || !(await checkinAttachmentsRef.value.cleanupAll())) {
    message.warning('请先完成普通附件上传或临时文件清理，再取消检入。')
    return
  }
  if (await clearCheckinUpload()) checkinDialogVisible.value = false
}

const beforeCloseCheckin = async (done: () => void) => {
  if (!checkinAttachmentsRef.value || !(await checkinAttachmentsRef.value.cleanupAll())) {
    message.warning('普通附件尚未完成上传或清理，检入内容已保留。')
    return
  }
  if (await clearCheckinUpload()) done()
}

const findBrowserRowForVersion = (versionId: number | string | undefined) => {
  if (!isValidBrowserOptionId(versionId)) return undefined
  const normalizedId = String(versionId)
  return list.value.find(
    (row) => String(row.id) === normalizedId
      || (row.versionHistory || []).some((version) => String(version.id) === normalizedId)
  )
}

const uploadCheckinSource = async (options: UploadRequestOptions) => {
  const target = checkinTarget.value
  const row = findBrowserRowForVersion(target?.id)
  if (!target || !row?.categoryId) {
    const error = new Error('无法确定检入文件所属类别，请刷新列表后重试。')
    options.onError(error as Parameters<UploadRequestOptions['onError']>[0])
    throw error
  }
  const sessionId = checkinUploadSessionId.value
  const requestSequence = ++checkinSourceRequestSequence
  const isCurrentRequest = () => requestSequence === checkinSourceRequestSequence &&
    sessionId === checkinUploadSessionId.value && target.id === checkinTarget.value?.id
  checkinSourceState.value = 'uploading'
  checkinUpload.value = undefined
  checkinUploadContext.value = undefined
  checkinUploadLoading.value = true
  clearCheckinDrawingPdf()
  try {
    if (target.sourceOriginalFileName && options.file.name !== target.sourceOriginalFileName) {
      throw new Error(`检入不允许更改源文件名（含扩展名），请使用：${target.sourceOriginalFileName}`)
    }
    const uploaded = await uploadControlledFilePreview(options.file, 'SOURCE', {
      categoryId: row.categoryId,
      uploadContext: 'CHECKIN',
      controlledFileId: target.id,
      sessionId
    })
    if (!isCurrentRequest()) {
      options.onError(new Error('检入会话已改变，原上传不能用于当前版本。') as Parameters<UploadRequestOptions['onError']>[0])
      return
    }
    if (!uploaded.uploadTicket?.trim() || !uploaded.sessionId?.trim()) {
      throw new Error('检入文件上传成功但未返回有效 uploadTicket 或所属会话。')
    }
    checkinUpload.value = uploaded
    checkinUploadContext.value = { fileId: String(target.id), clientSessionId: sessionId,
      scopedSessionId: uploaded.sessionId, ticket: uploaded.uploadTicket }
    checkinSourceState.value = 'ready'
    options.onSuccess(uploaded)
  } catch (error) {
    if (isCurrentRequest()) {
      checkinUpload.value = undefined
      checkinUploadContext.value = undefined
      checkinSourceState.value = 'failed'
      message.error(resolveBrowserErrorMessage(error, '检入文件上传失败，请稍后重试。'))
    }
    options.onError(error as Parameters<UploadRequestOptions['onError']>[0])
  } finally {
    if (isCurrentRequest()) checkinUploadLoading.value = false
  }
}

const uploadCheckinDrawingPdf = async (options: UploadRequestOptions) => {
  const target = checkinTarget.value
  const row = findBrowserRowForVersion(target?.id)
  const sourceTicket = checkinUpload.value?.uploadTicket
  const sessionId = checkinUploadSessionId.value
  if (!target || !row?.categoryId || !sourceTicket || !isDrawingSourceFile(checkinUpload.value?.fileName)) {
    const error = new Error('请先上传本次修改后的图纸源文件。')
    options.onError(error as Parameters<UploadRequestOptions['onError']>[0])
    message.warning(error.message)
    return
  }
  const requestSequence = ++checkinDrawingPdfRequestSequence
  const isCurrentRequest = () =>
    requestSequence === checkinDrawingPdfRequestSequence &&
    sessionId === checkinUploadSessionId.value &&
    sourceTicket === checkinUpload.value?.uploadTicket
  checkinDrawingPdfLoading.value = true
  try {
    const uploaded = await uploadControlledFilePreview(options.file, 'DRAWING_PDF', {
      categoryId: row.categoryId,
      uploadContext: 'CHECKIN',
      controlledFileId: target.id,
      sessionId
    })
    if (!isCurrentRequest()) {
      options.onError(new Error('图纸源文件已变更，请重新上传对应的PDF。') as Parameters<UploadRequestOptions['onError']>[0])
      return
    }
    if (!uploaded.uploadTicket) {
      throw new Error('配套PDF上传未返回有效凭据。')
    }
    checkinDrawingPdfUpload.value = uploaded
    options.onSuccess(uploaded)
  } catch (error) {
    options.onError(error as Parameters<UploadRequestOptions['onError']>[0])
    if (isCurrentRequest()) {
      checkinDrawingPdfUpload.value = undefined
      message.error(resolveBrowserErrorMessage(error, '配套PDF上传失败，请重新上传。'))
    }
  } finally {
    if (isCurrentRequest()) checkinDrawingPdfLoading.value = false
  }
}

const submitCheckin = async () => {
  const target = checkinTarget.value
  const uploaded = checkinUpload.value
  const changeDescription = checkinForm.changeDescription.trim()
  const normalizedCheckinRemark = checkinForm.remark.trim()
  if (checkinSubmitting.value || !target || !isValidBrowserOptionId(target.id) || !isCheckedOutByCurrentUser(target)) return
  const sourceRow = findBrowserRowForVersion(target.id)
  if (!sourceRow || !isValidBrowserOptionId(sourceRow.masterId)) {
    message.warning('检入文件与原逻辑文件身份不一致，请刷新后重新选择。')
    return
  }
  if (checkinUploadLoading.value || checkinDrawingPdfLoading.value || checkinCleanupLoading.value) {
    message.warning('请等待文件上传完成。')
    return
  }
  if (checkinSourceState.value === 'failed' || checkinSourceState.value === 'uploading') {
    message.warning('已选择的新文件尚未上传成功，请重试或明确删除该文件后再检入。')
    return
  }
  if (!checkinAttachmentState.value.ready || checkinAttachmentState.value.uploading || checkinAttachmentState.value.cleaning) {
    message.warning(checkinAttachmentState.value.error || '请等待全部普通附件上传和保存完成。')
    return
  }
  let attachmentManifest: ControlledFileUploadRespVO[]
  try {
    if (!checkinAttachmentsRef.value) throw new Error('普通附件清单未加载，不能检入。')
    attachmentManifest = checkinAttachmentsRef.value.readReadyManifest()
  } catch (error) {
    message.warning(resolveBrowserErrorMessage(error, '普通附件未全部就绪，不能检入。'))
    return
  }
  if (!changeDescription) {
    message.warning('请输入修改说明。')
    return
  }
  if (!normalizedCheckinRemark) {
    message.warning('请输入检入备注。')
    return
  }
  const hasCheckinUpload = Boolean(uploaded?.uploadTicket)
  if (hasCheckinUpload && target.sourceOriginalFileName && uploaded?.fileName !== target.sourceOriginalFileName) {
    message.warning(`检入不允许更改源文件名（含扩展名），请使用：${target.sourceOriginalFileName}`)
    return
  }
  const uploadContext = checkinUploadContext.value
  if (hasCheckinUpload && (checkinSourceState.value !== 'ready' || !uploadContext
    || uploadContext.fileId !== String(target.id) || uploadContext.clientSessionId !== checkinUploadSessionId.value
    || uploadContext.scopedSessionId !== uploaded?.sessionId || uploadContext.ticket !== uploaded?.uploadTicket)) {
    message.warning('检入源文件票据与本次文件或会话不一致，请重新上传。')
    return
  }
  const requiresFreshSource = ['REJECTED', 'PENDING_APPLICANT_REWORK'].includes(String(target.status || ''))
  if (requiresFreshSource && !hasCheckinUpload) {
    message.warning('审批驳回或返工后必须重新上传源文件，不能复用旧正文')
    return
  }
  const drawingValidation = validateDrawingPdfUpload(uploaded, checkinDrawingPdfUpload.value)
  if (!drawingValidation.valid) {
    if (!drawingValidation.message) throw new Error('图纸 PDF 校验失败但缺少错误原因')
    message.warning(drawingValidation.message)
    return
  }
  const baseId = target.id
  const masterId = sourceRow.masterId
  const formalVersion = target.versionNo?.split('-')[0]
  const generation = checkinDialogGeneration
  const sessionId = checkinUploadSessionId.value
  const actorId = String(userStore.getUser.id)
  const pageContext = JSON.stringify([route.fullPath, browserMode.value, buildBrowserRouteStateKey(), getBrowserCacheContext()])
  const current = () => generation === checkinDialogGeneration && sessionId === checkinUploadSessionId.value
    && String(checkinTarget.value?.id) === String(baseId)
    && actorId === String(userStore.getUser.id) && pageContext ===
      JSON.stringify([route.fullPath, browserMode.value, buildBrowserRouteStateKey(), getBrowserCacheContext()])
  const payload = {
    versionChangeType: 'MINOR' as const,
    uploadTicket: hasCheckinUpload ? uploaded?.uploadTicket : undefined,
    drawingPdfUploadTicket: isDrawingSourceFile(uploaded?.fileName) ? checkinDrawingPdfUpload.value?.uploadTicket : undefined,
    sessionId: hasCheckinUpload ? uploaded!.sessionId : undefined,
    attachmentUploadTickets: attachmentManifest.map(file => ({ uploadTicket: file.uploadTicket, sessionId: file.sessionId })),
    changeDescription, needTraining: checkinForm.needTraining, remark: normalizedCheckinRemark
  }
  if (hasCheckinUpload && !payload.sessionId?.trim()) {
    message.warning('检入源文件票据缺少所属会话，请重新上传。')
    return
  }
  if (isDrawingSourceFile(uploaded?.fileName) && checkinDrawingPdfUpload.value?.sessionId !== uploaded?.sessionId) {
    message.warning('图纸源文件和配套PDF的所属会话不一致，请重新上传对应PDF。')
    return
  }
  checkinSubmitting.value = true
  checkoutLoadingId.value = baseId
  try {
    const updatedFile = await checkinControlledFile(baseId, payload)
    if (!current()) {
      message.warning('原文件已完成检入，当前检入上下文已变化，请回到原文件核对工作版本。')
      return
    }
    if (!isValidBrowserOptionId(updatedFile.id) || !isValidBrowserOptionId(updatedFile.masterId)
      || String(updatedFile.masterId) !== String(masterId)
      || updatedFile.status !== 'WORKING' || !formalVersion || !updatedFile.versionNo
      || !/^[A-HJ-NP-Z]+\/[0-9]-[1-9]\d*$/.test(updatedFile.versionNo)
      || updatedFile.versionNo.split('-')[0] !== formalVersion || updatedFile.checkedOutBy || updatedFile.checkedOut !== false) {
      throw new Error('检入已返回，但工作版本、逻辑文件或释放检出状态不一致，请核对正式结果。')
    }
    if (attachmentManifest.length) {
      if (!Array.isArray(updatedFile.attachments))
        throw new Error('检入已返回，但未返回本次普通附件保存清单；请核对正式结果，不能继续送审。')
      const savedAttachments = updatedFile.attachments.filter(file => file.attachmentPurpose === 'ATTACHMENT')
      const retainsAttachments = ['REJECTED', 'PENDING_APPLICANT_REWORK', 'WITHDRAWN'].includes(String(target.status || ''))
      if ((retainsAttachments ? savedAttachments.length < attachmentManifest.length : savedAttachments.length !== attachmentManifest.length)
        || savedAttachments.slice(0, attachmentManifest.length).some((file, index) =>
        String(file.controlledFileId) !== String(updatedFile.id) || !isValidBrowserOptionId(file.attachmentId)
        || file.sortNo !== index || file.fileName !== attachmentManifest[index].fileName
        || file.fileSize !== attachmentManifest[index].fileSize || file.contentType !== attachmentManifest[index].contentType))
        throw new Error('检入已返回，但本次普通附件保存身份、数量或顺序不完整；请核对正式结果，不能继续送审。')
    }
    // Tickets are now bound by the successful save; never clean them as abandoned temporary uploads.
    checkinAttachmentsRef.value!.markSaved()
    const previousList = list.value
    const previousTotal = total.value
    let refreshError: unknown
    try {
      await getList()
      if (!current()) {
        message.warning('原文件已完成检入，刷新期间上下文已变化，请回到原文件核对工作版本。')
        return
      }
      mergeCheckinResult(updatedFile, baseId)
      if (browserMode.value === 'working' && workingBrowserIdentityQuery(route.query).workingMasterId === String(masterId)) {
        await withBrowserRouteSyncGuard(() => router.replace({
          path: route.path,
          query: { ...route.query, workingFileId: String(updatedFile.id), workingMasterId: String(masterId) }
        }))
      }
    } catch (error) {
      if (!current()) {
        message.warning('原文件已完成检入，原列表刷新失败，请回到原文件核对工作版本。')
        return
      }
      refreshError = error
      list.value = previousList
      total.value = previousTotal
      try {
        mergeCheckinResult(updatedFile, baseId)
      } catch (mergeError) {
        refreshError = mergeError
      }
    }

    checkinDialogVisible.value = false
    const versionIdentity = getDccVersionDisplayText(updatedFile.versionNo)
    if (refreshError) {
      checkinRefreshPending.value = {
        controlledFileId: updatedFile.id,
        versionNo: updatedFile.versionNo
      }
      message.warning(`文件已成功检入，新版本为 ${versionIdentity}，但刷新列表失败，请重新加载。`)
    } else {
      checkinRefreshPending.value = undefined
      message.success(`文件已检入，新版本为 ${versionIdentity}`)
    }
  } catch (error) {
    if (current()) message.error(resolveBrowserErrorMessage(error, '文件检入失败，请稍后重试。'))
  } finally {
    if (generation === checkinDialogGeneration) checkinSubmitting.value = false
    if (generation === checkinDialogGeneration && checkoutLoadingId.value === baseId) checkoutLoadingId.value = undefined
  }
}

const mergeCheckinResult = (updatedFile: ControlledFileVO, baseId: number | string) => {
  // The new working version belongs to the application, not the effective storage list.
  if (browserMode.value !== 'working') return
  const targetRow = list.value.find(
    (row) => String(row.id) === String(baseId)
      || (row.versionHistory || []).some((version) => String(version.id) === String(baseId))
  )
  if (!targetRow) {
    throw new Error('检入成功但刷新后未找到原逻辑文件，页面无法确认新版本。')
  }
  const existingHistory = targetRow.versionHistory || []
  // A refreshed exact version already includes authoritative permissions and metadata.
  if (existingHistory.some((version) => String(version.id) === String(updatedFile.id))) {
    targetRow.selectedVersionId = updatedFile.id
    return
  }
  const history = [...existingHistory]
  history.push({
    ...updatedFile,
    ...buildCurrentVersionOption(updatedFile),
    id: updatedFile.id,
    title: updatedFile.title,
    fileNumber: updatedFile.fileNumber || targetRow.fileNumber || '',
    versionNo: updatedFile.versionNo,
    status: updatedFile.status,
    canDownloadReadOnly: updatedFile.canDownloadReadOnly,
    canDownloadEditable: updatedFile.canDownloadEditable,
    currentActiveVersionNo: targetRow.currentActiveVersionNo,
    checkedOut: updatedFile.checkedOut,
    checkedOutBy: updatedFile.checkedOutBy,
    checkedOutByName: updatedFile.checkedOutByName,
    checkedOutTime: updatedFile.checkedOutTime,
    checkedOutReason: updatedFile.checkedOutReason
  } as ControlledFileBrowserVersion)
  targetRow.versionHistory = history
  targetRow.selectedVersionId = updatedFile.id
}

const handleCancelCheckout = async (file: ControlledFileBrowserVersion) => {
  const blockReason = getCheckoutActionBlockReason(file, 'CANCEL_CHECKOUT')
  if (blockReason) {
    message.warning(blockReason)
    return
  }
  const id = file.id
  const { value: reason } = await ElMessageBox.prompt('请输入撤销检出的原因', '撤销检出', {
    inputValidator: (value) => value.trim() ? true : '请输入撤销原因',
    confirmButtonText: '撤销检出',
    cancelButtonText: '取消'
  })
  checkoutLoadingId.value = id
  try {
    const updatedFile = await cancelCheckoutControlledFile(id, { reason: reason.trim() })
    await getList()
    applyCheckoutProjection(updatedFile)
    message.success('已撤销检出，未生成新版本')
  } catch (error) {
    message.error(resolveBrowserErrorMessage(error, '撤销检出失败，请稍后重试。'))
  } finally {
    if (checkoutLoadingId.value === id) checkoutLoadingId.value = undefined
  }
}



const isLatestVersionSelected = (row: ControlledFileBrowserRow) => row.selectedVersionId === row.id

const isSelectedVersionModifying = (row: ControlledFileBrowserRow) =>
  isLatestVersionSelected(row) && !!row.modifying

const parsePositiveNumber = (value: unknown) => {
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : undefined
}

const resolveBrowserPageSize = (value: unknown) => {
  const parsedPageSize = parsePositiveNumber(value)
  if (!parsedPageSize) {
    return DCC_BROWSER_DEFAULT_PAGE_SIZE
  }
  return Math.max(parsedPageSize, DCC_BROWSER_MIN_PAGE_SIZE)
}

const parseQueryString = (value: unknown) => {
  const firstValue = Array.isArray(value) ? value[0] : value
  const parsed = typeof firstValue === 'string' ? firstValue.trim() : ''
  return parsed || undefined
}

const normalizeKeyword = (value?: string) => {
  const normalized = String(value || '').trim()
  return normalized || undefined
}

const toDirectoryCacheNode = (
  node: ControlledFileDirectoryNode
): DccBrowserMetadataDirectoryNode => ({
  id: node.id,
  parentId: node.parentId,
  code: node.code,
  name: node.name,
  active: node.active,
  sort: node.sort,
  hasChildren: node.hasChildren,
  directoryPath: node.directoryPath,
  remark: node.remark,
  createTime: node.createTime
})

const buildDirectoryChildrenCacheRecord = () => {
  const cache: Record<string, DccBrowserMetadataDirectoryNode[]> = {}
  directoryChildrenCache.value.forEach((value, key) => {
    cache[String(key)] = value.map(toDirectoryCacheNode)
  })
  return cache
}

const buildExpandedDirectoryIdsCacheRecord = () => Array.from(expandedDirectoryIds.value)

const restoreExpandedDirectoryIdsCacheRecord = (directoryIds?: number[]) => {
  expandedDirectoryIds.value = new Set(directoryIds || [])
}

const syncDirectoryTreeExpandedState = () => {
  const treeStoreNodesMap = directoryTreeRef.value?.store?.nodesMap
  if (!treeStoreNodesMap) {
    return
  }
  Object.values(treeStoreNodesMap).forEach((treeNode: any) => {
    const directoryId = Number(treeNode?.data?.id)
    if (!Number.isFinite(directoryId) || directoryId <= 0 || treeNode.level <= 0) {
      return
    }
    const shouldExpand = expandedDirectoryIds.value.has(directoryId)
    if (shouldExpand && !treeNode.expanded) {
      treeNode.expand()
      return
    }
    if (!shouldExpand && treeNode.expanded) {
      treeNode.collapse()
    }
  })
}

const normalizeDirectoryChildrenCacheRecord = (
  cache: Record<string, DccBrowserMetadataDirectoryNode[]>
) => {
  const normalizedCache = new Map<number | 'root', DccBrowserMetadataDirectoryNode[]>()
  Object.entries(cache).forEach(([key, value]) => {
    if (!Array.isArray(value)) {
      throw new Error(`DCC 受控浏览目录缓存值非法：${key}`)
    }
    if (key === 'root') {
      normalizedCache.set('root', value)
      return
    }
    const normalizedKey = Number(key)
    if (!Number.isFinite(normalizedKey) || normalizedKey <= 0) {
      throw new Error(`DCC 受控浏览目录缓存键非法：${key}`)
    }
    normalizedCache.set(normalizedKey, value)
  })
  return normalizedCache
}

const buildDirectoryTreeFromCacheRecord = (
  cacheRecord: Map<number | 'root', DccBrowserMetadataDirectoryNode[]>
) => {
  const buildNodes = (parentKey: number | 'root'): ControlledFileDirectoryNode[] => {
    const children = cacheRecord.get(parentKey) || []
    return children.map((item) => {
      const childNodes = item.id ? buildNodes(item.id) : []
      return {
        ...item,
        children: childNodes,
        leaf: item.hasChildren === undefined ? !(childNodes.length) : !item.hasChildren
      }
    })
  }
  return buildNodes('root')
}

const rememberExpandedDirectoryId = (directoryId?: number) => {
  if (!directoryId) {
    return false
  }
  const nextExpandedDirectoryIds = new Set(expandedDirectoryIds.value)
  const previousSize = nextExpandedDirectoryIds.size
  nextExpandedDirectoryIds.add(directoryId)
  if (nextExpandedDirectoryIds.size === previousSize) {
    return false
  }
  expandedDirectoryIds.value = nextExpandedDirectoryIds
  return true
}

const forgetExpandedDirectoryId = (directoryId?: number) => {
  if (!directoryId) {
    return false
  }
  const nextExpandedDirectoryIds = new Set(expandedDirectoryIds.value)
  const existed = nextExpandedDirectoryIds.delete(directoryId)
  if (!existed) {
    return false
  }
  expandedDirectoryIds.value = nextExpandedDirectoryIds
  return true
}

const buildBrowserRememberedState = (): DccBrowserRememberedState => ({
  scope: searchScope.value,
  directoryId: selectedDirectoryId.value,
  lastOpenedDirectoryId: selectedDirectoryId.value,
  pageNo: queryParams.pageNo,
  pageSize: queryParams.pageSize,
  categoryId: queryParams.categoryId,
  status: normalizeKeyword(queryParams.status),
  keyword: normalizeKeyword(queryParams.keyword),
  recognitionStatus: normalizeKeyword(queryParams.recognitionStatus),
  batchRecognitionTaskId: queryParams.batchRecognitionTaskId
})

const isDefaultEmptyBrowserRememberedState = (state: DccBrowserRememberedState) => {
  return (
    (state.scope || BROWSER_SEARCH_SCOPE_CURRENT) === BROWSER_SEARCH_SCOPE_CURRENT &&
    !state.directoryId &&
    !state.lastOpenedDirectoryId &&
    (state.pageNo || 1) === 1 &&
    resolveBrowserPageSize(state.pageSize) === DCC_BROWSER_DEFAULT_PAGE_SIZE &&
    !state.categoryId &&
    !normalizeKeyword(state.status) &&
    !normalizeKeyword(state.keyword) &&
    !normalizeKeyword(state.recognitionStatus) &&
    !state.batchRecognitionTaskId
  )
}

const resolveRememberedDirectoryId = (rememberedState?: DccBrowserRememberedState) =>
  rememberedState?.lastOpenedDirectoryId || rememberedState?.directoryId

const buildBrowserRestoredRememberedState = (
  rememberedState: DccBrowserRememberedState
): DccBrowserRememberedState => {
  const rememberedDirectoryId = resolveRememberedDirectoryId(rememberedState)
  return {
    ...rememberedState,
    scope: rememberedDirectoryId ? BROWSER_SEARCH_SCOPE_CURRENT : rememberedState.scope,
    directoryId: rememberedDirectoryId,
    lastOpenedDirectoryId: rememberedDirectoryId
  }
}

const buildBrowserRouteQueryFromRememberedState = (state: DccBrowserRememberedState) => {
  const query: Record<string, string> = {
    browserMode: browserMode.value,
    pageNo: String(state.pageNo || 1),
    pageSize: String(resolveBrowserPageSize(state.pageSize)),
    scope: state.scope || BROWSER_SEARCH_SCOPE_CURRENT
  }
  if (state.directoryId) {
    query.directoryId = String(state.directoryId)
  }
  if (state.categoryId) {
    query.categoryId = String(state.categoryId)
  }
  if (state.status) {
    query.status = state.status
  }
  if (state.recognitionStatus) {
    query.recognitionStatus = state.recognitionStatus
  }
  if (state.batchRecognitionTaskId) {
    query.batchRecognitionTaskId = String(state.batchRecognitionTaskId)
  }
  const keyword = normalizeKeyword(state.keyword)
  if (keyword) {
    query.keyword = keyword
  }
  if (browserMode.value === 'working') Object.assign(query, workingBrowserIdentityQuery(route.query))
  return query
}

const hasBrowserRouteQuery = () => {
  const browserRouteKeys = [
    'directoryId',
    'pageNo',
    'pageSize',
    'categoryId',
    'status',
    'recognitionStatus',
    'batchRecognitionTaskId',
    'keyword',
    'scope'
  ]
  return browserRouteKeys.some((key) => route.query[key] !== undefined)
}

const buildBrowserRememberedStateFromRoute = (): DccBrowserRememberedState => {
  const routeDirectoryId = parsePositiveNumber(route.query.directoryId)
  return {
    scope: parseBrowserSearchScope(route.query.scope),
    directoryId: routeDirectoryId,
    lastOpenedDirectoryId: routeDirectoryId,
    pageNo: parsePositiveNumber(route.query.pageNo) || 1,
    pageSize: resolveBrowserPageSize(route.query.pageSize),
    categoryId: parsePositiveNumber(route.query.categoryId),
    status: parseQueryString(route.query.status),
    keyword: parseQueryString(route.query.keyword),
    recognitionStatus: parseQueryString(route.query.recognitionStatus),
    batchRecognitionTaskId: parsePositiveNumber(route.query.batchRecognitionTaskId)
  }
}

const applyBrowserRememberedState = (state: DccBrowserRememberedState) => {
  selectedDirectoryId.value = state.directoryId
  selectedDirectory.value = undefined
  queryParams.pageNo = state.pageNo || 1
  queryParams.pageSize = resolveBrowserPageSize(state.pageSize)
  queryParams.categoryId = state.categoryId
  queryParams.status = normalizeKeyword(state.status)
  queryParams.keyword = normalizeKeyword(state.keyword)
  queryParams.recognitionStatus = normalizeKeyword(state.recognitionStatus)
  queryParams.batchRecognitionTaskId = state.batchRecognitionTaskId
  searchScope.value = state.scope || BROWSER_SEARCH_SCOPE_CURRENT
}

const raiseBrowserCacheReadError = (error: unknown): never => {
  message.error('DCC 受控浏览本地缓存读取失败，请检查浏览器本地存储权限。')
  throw error instanceof Error ? error : new Error(String(error || 'DCC browser cache read failed'))
}

const raiseBrowserCacheWriteError = (error: unknown): never => {
  message.error('DCC 受控浏览本地缓存写入失败，请检查浏览器本地存储权限。')
  throw error instanceof Error ? error : new Error(String(error || 'DCC browser cache write failed'))
}

const readBrowserRememberedState = () => {
  try {
    return readDccBrowserRememberedState(getBrowserCacheContext())
  } catch (error) {
    raiseBrowserCacheReadError(error)
  }
}

const mergeBrowserRouteStateWithRememberedDirectory = (
  rememberedState?: DccBrowserRememberedState
) => {
  const rememberedDirectoryId = resolveRememberedDirectoryId(rememberedState)
  const routeState = buildBrowserRememberedStateFromRoute()
  const explicitScope = parseQueryString(route.query.scope)
  if (
    !routeState.directoryId &&
    rememberedDirectoryId &&
    explicitScope !== BROWSER_SEARCH_SCOPE_GLOBAL
  ) {
    routeState.scope = BROWSER_SEARCH_SCOPE_CURRENT
    routeState.directoryId = rememberedDirectoryId
    routeState.lastOpenedDirectoryId = rememberedDirectoryId
  }
  return routeState
}

const mergeBrowserRouteQueryWithRememberedDirectory = (
  rememberedState?: DccBrowserRememberedState
) => buildBrowserRouteQueryFromRememberedState(
  mergeBrowserRouteStateWithRememberedDirectory(rememberedState)
)

const restoreBrowserRouteFromRememberedState = async (
  rememberedState = readBrowserRememberedState()
) => {
  try {
    if (!rememberedState) {
      return false
    }
    const restoredState = buildBrowserRestoredRememberedState(rememberedState)
    await withBrowserRouteSyncGuard(() =>
      router.replace({
        path: route.path,
        query: buildBrowserRouteQueryFromRememberedState(restoredState)
      })
    )
    applyBrowserRememberedState(restoredState)
    return true
  } catch (error) {
    raiseBrowserCacheReadError(error)
  }
}

const restoreBrowserInitialRouteState = async () => {
  const rememberedState = readBrowserRememberedState()
  if (hasBrowserRouteQuery()) {
    const mergedRouteState = mergeBrowserRouteStateWithRememberedDirectory(rememberedState)
    const mergedRouteQuery = buildBrowserRouteQueryFromRememberedState(mergedRouteState)
    if (JSON.stringify(mergedRouteQuery) !== JSON.stringify(buildBrowserRouteQueryFromRoute())) {
      await withBrowserRouteSyncGuard(() =>
        router.replace({
          path: route.path,
          query: mergedRouteQuery
        })
      )
    }
    applyBrowserRememberedState(mergedRouteState)
    persistBrowserRememberedState()
    return true
  }
  if (await restoreBrowserRouteFromRememberedState(rememberedState)) {
    persistBrowserRememberedState()
    return true
  }
  syncQueryFromRoute()
  return false
}

const persistBrowserRememberedState = () => {
  try {
    const rememberedState = buildBrowserRememberedState()
    if (isDefaultEmptyBrowserRememberedState(rememberedState)) {
      clearDccBrowserRememberedState(getBrowserCacheContext())
      return
    }
    writeDccBrowserRememberedState(getBrowserCacheContext(), rememberedState)
  } catch (error) {
    raiseBrowserCacheWriteError(error)
  }
}

const restoreBrowserMetadataCache = () => {
  try {
    const metadataCache = readDccBrowserMetadataCache(getBrowserCacheContext())
    if (!metadataCache) {
      return
    }
    if (metadataCache.categories?.length) {
      categories.value = metadataCache.categories
    }
    restoreExpandedDirectoryIdsCacheRecord(metadataCache.expandedDirectoryIds)
    if (metadataCache.directoryChildrenByParentKey) {
      const normalizedCacheRecord = normalizeDirectoryChildrenCacheRecord(
        metadataCache.directoryChildrenByParentKey
      )
      const rootDirectories = buildDirectoryTreeFromCacheRecord(normalizedCacheRecord)
      if (rootDirectories?.length) {
        applyDirectoryTree(rootDirectories)
      }
    }
  } catch (error) {
    raiseBrowserCacheReadError(error)
  }
}

const persistBrowserMetadataCache = () => {
  try {
    writeDccBrowserMetadataCache(getBrowserCacheContext(), {
      categories: categories.value,
      directoryChildrenByParentKey: buildDirectoryChildrenCacheRecord(),
      expandedDirectoryIds: buildExpandedDirectoryIdsCacheRecord()
    })
  } catch (error) {
    raiseBrowserCacheWriteError(error)
  }
}

const getBatchRecognitionStatusText = (status?: string) => {
  switch (status) {
    case BATCH_RECOGNITION_STATUS_WAITING:
      return '等待执行'
    case BATCH_RECOGNITION_STATUS_RUNNING:
      return '识别中'
    case BATCH_RECOGNITION_STATUS_COMPLETED:
      return '已完成'
    case BATCH_RECOGNITION_STATUS_FAILED:
      return '任务失败'
    case BATCH_RECOGNITION_STATUS_STOPPED:
      return '已停止'
    default:
      return '-'
  }
}

const getBatchRecognitionStatusTagType = (status?: string) => {
  switch (status) {
    case BATCH_RECOGNITION_STATUS_WAITING:
      return 'info'
    case BATCH_RECOGNITION_STATUS_RUNNING:
      return 'primary'
    case BATCH_RECOGNITION_STATUS_COMPLETED:
      return 'success'
    case BATCH_RECOGNITION_STATUS_FAILED:
      return 'danger'
    case BATCH_RECOGNITION_STATUS_STOPPED:
      return 'warning'
    default:
      return 'info'
  }
}

const isBatchRecognitionTaskActive = (
  task?: ControlledFileBatchRecognitionTaskRespVO | null
) => {
  return (
    task?.status === BATCH_RECOGNITION_STATUS_WAITING ||
    task?.status === BATCH_RECOGNITION_STATUS_RUNNING
  )
}

const isBatchRecognitionTaskTerminal = (
  task?: ControlledFileBatchRecognitionTaskRespVO | null
) => {
  return (
    task?.status === BATCH_RECOGNITION_STATUS_COMPLETED ||
    task?.status === BATCH_RECOGNITION_STATUS_FAILED ||
    task?.status === BATCH_RECOGNITION_STATUS_STOPPED
  )
}

const toDirectoryNode = (directory: ControlledFileDirectoryVO): ControlledFileDirectoryNode => ({
  ...directory,
  children: directory.children?.map(toDirectoryNode),
  leaf: directory.hasChildren === undefined
    ? !(directory.children?.length)
    : !directory.hasChildren
})

const cacheDirectoryNodes = (nodes: ControlledFileDirectoryNode[]) => {
  nodes.forEach((node) => {
    if (node.id) {
      directoryPathMap.value.set(node.id, node.directoryPath || node.name)
      directoryNodeById.value.set(node.id, node)
    }
    if (node.children?.length) {
      cacheDirectoryNodes(node.children)
    }
  })
}

const cacheDirectoryTreeStructure = (nodes: ControlledFileDirectoryNode[]) => {
  const nextCache = new Map<number | 'root', ControlledFileDirectoryNode[]>()
  nextCache.set('root', nodes)
  const visit = (treeNodes: ControlledFileDirectoryNode[]) => {
    treeNodes.forEach((node) => {
      if (node.id) {
        nextCache.set(node.id, node.children || [])
      }
      if (node.children?.length) {
        visit(node.children)
      }
    })
  }
  visit(nodes)
  directoryChildrenCache.value = nextCache
}

const applyDirectoryTree = (rootDirectories: ControlledFileDirectoryNode[]) => {
  directoryPathMap.value = new Map()
  directoryNodeById.value = new Map()
  cacheDirectoryNodes(rootDirectories)
  cacheDirectoryTreeStructure(rootDirectories)
  directories.value = rootDirectories
}

const findDirectoryNode = (
  nodes: ControlledFileDirectoryNode[],
  directoryId: number
): ControlledFileDirectoryNode | undefined => {
  for (const node of nodes) {
    if (node.id === directoryId) {
      return node
    }
    const child = node.children?.length ? findDirectoryNode(node.children, directoryId) : undefined
    if (child) {
      return child
    }
  }
  return undefined
}

const resolveSelectedDirectory = async () => {
  const directoryId = selectedDirectoryId.value
  const cacheContextKey = JSON.stringify(getBrowserCacheContext())
  if (!selectedDirectoryId.value) {
    return
  }
  const mappedDirectory = directoryNodeById.value.get(selectedDirectoryId.value)
  if (mappedDirectory) {
    selectedDirectory.value = mappedDirectory
    return
  }
  const cachedDirectory = findDirectoryNode(directories.value, selectedDirectoryId.value)
  if (cachedDirectory) {
    selectedDirectory.value = cachedDirectory
    return
  }
  const directory = toDirectoryNode(await getDirectory(directoryId!))
  if (directoryId !== selectedDirectoryId.value ||
      cacheContextKey !== JSON.stringify(getBrowserCacheContext())) return
  cacheDirectoryNodes([directory])
  selectedDirectory.value = directory
}

const openRememberedDirectoryInTree = async () => {
  await resolveSelectedDirectory()
  const expandedChanged = rememberDirectoryAncestorChain(selectedDirectoryId.value)
  await nextTick()
  syncDirectoryTreeExpandedState()
  if (selectedDirectoryId.value) {
    directoryTreeRef.value?.setCurrentKey(selectedDirectoryId.value)
  } else {
    directoryTreeRef.value?.setCurrentKey(undefined)
  }
  return expandedChanged
}

const rememberDirectoryAncestorChain = (directoryId?: number) => {
  let currentDirectoryId = directoryId
  const visitedDirectoryIds = new Set<number>()
  let changed = false
  while (currentDirectoryId) {
    if (visitedDirectoryIds.has(currentDirectoryId)) {
      throw new Error(`DCC 受控浏览目录祖先链存在循环：${currentDirectoryId}`)
    }
    visitedDirectoryIds.add(currentDirectoryId)
    changed = rememberExpandedDirectoryId(currentDirectoryId) || changed
    const currentDirectory = directoryNodeById.value.get(currentDirectoryId)
    currentDirectoryId = currentDirectory?.parentId || undefined
  }
  return changed
}

const clearSelectedDirectory = () => {
  selectedDirectoryId.value = undefined
  selectedDirectory.value = undefined
  list.value = []
  total.value = 0
  browserListErrorMessage.value = ''
  clearBrowserLoadedListState()
}

const parseBrowserSearchScope = (value: unknown): BrowserSearchScope => {
  return parseQueryString(value) === BROWSER_SEARCH_SCOPE_GLOBAL
    ? BROWSER_SEARCH_SCOPE_GLOBAL
    : BROWSER_SEARCH_SCOPE_CURRENT
}

const syncQueryFromRoute = () => {
  clearSelectedDirectory()
  applyBrowserRememberedState(buildBrowserRememberedStateFromRoute())
}

const buildBrowserRouteQuery = () => {
  return buildBrowserRouteQueryFromRememberedState(buildBrowserRememberedState())
}

const buildBrowserRouteQueryFromRoute = () =>
  buildBrowserRouteQueryFromRememberedState(buildBrowserRememberedStateFromRoute())

let browserDirectoriesLoaded = false
let browserLastLoadedRouteStateKey: string | undefined

const buildBrowserRouteStateKey = (query: Record<string, string> = buildBrowserRouteQuery()) =>
  JSON.stringify(query)

const buildBrowserRouteRestoreQuery = () => {
  const rememberedState = readBrowserRememberedState()
  if (hasBrowserRouteQuery()) {
    return mergeBrowserRouteQueryWithRememberedDirectory(rememberedState)
  }
  if (rememberedState) {
    return buildBrowserRouteQueryFromRememberedState(
      buildBrowserRestoredRememberedState(rememberedState)
    )
  }
  return buildBrowserRouteQueryFromRoute()
}

const buildBrowserRouteRestoreStateKey = () =>
  buildBrowserRouteStateKey(buildBrowserRouteRestoreQuery())

const clearBrowserLoadedListState = () => {
  browserLastLoadedRouteStateKey = undefined
}

const markBrowserListLoadedForState = (routeStateKey: string) => {
  browserLastLoadedRouteStateKey = routeStateKey
}

const shouldKeepBrowserLoadedStateOnRouteReturn = (targetRouteStateKey: string) =>
  browserDirectoriesLoaded &&
  browserLastLoadedRouteStateKey === targetRouteStateKey &&
  !directoryLoading.value &&
  !loading.value

let browserRouteSyncing = false
let browserRouteSyncCount = 0

async function withBrowserRouteSyncGuard(action: () => Promise<unknown>) {
  browserRouteSyncCount += 1
  browserRouteSyncing = true
  try {
    return await action()
  } finally {
    browserRouteSyncCount -= 1
    browserRouteSyncing = browserRouteSyncCount > 0
  }
}

const syncRouteFromBrowserState = async () => {
  if (route.path !== '/dcc/controlled-file/browser') return
  const browserRouteQuery = buildBrowserRouteQuery()
  if (JSON.stringify(browserRouteQuery) === JSON.stringify(buildBrowserRouteQueryFromRoute())) {
    return
  }
  await withBrowserRouteSyncGuard(() =>
    router.replace({
      path: route.path,
      query: browserRouteQuery
    })
  )
}

const restoreBrowserDirectoryTreeAndList = async () => {
  const targetRouteStateKey = buildBrowserRouteRestoreStateKey()
  if (shouldKeepBrowserLoadedStateOnRouteReturn(targetRouteStateKey)) {
    return
  }
  const restoredFromQueryOrCache = await restoreBrowserInitialRouteState()
  await loadDirectories()
  await getList()
  if (restoredFromQueryOrCache) {
    persistBrowserRememberedState()
  }
}

const buildBrowserReturnPath = () => {
  const query = new URLSearchParams(buildBrowserRouteQuery())
  const queryString = query.toString()
  return queryString ? `${route.path}?${queryString}` : route.path
}

const getList = async () => {
  const requestRouteStateKey = buildBrowserRouteStateKey()
  const requestSequence = ++listRequestSequence
  const requestParams = buildBrowserRequestParams(true)
  const requestWorkingQuery = browserMode.value === 'working' ? workingBrowserIdentityQuery(route.query) : {}
  const requestedSelection = [route.query.workingFileId, route.query.workingMasterId]
  const contextKey = JSON.stringify([route.fullPath, browserMode.value, getBrowserCacheContext(), requestParams, requestedSelection])
  const isCurrent = () => requestSequence === listRequestSequence && contextKey ===
    JSON.stringify([route.fullPath, browserMode.value, getBrowserCacheContext(), buildBrowserRequestParams(true), [route.query.workingFileId, route.query.workingMasterId]])
  browserListErrorMessage.value = ''
  list.value = []
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    total.value = 0
    loading.value = false
    markBrowserListLoadedForState(requestRouteStateKey)
    return
  }
  loading.value = true
  try {
    const data = await (browserMode.value === 'working'
      ? getControlledFileWorkingBrowserPage(requestParams) : getControlledFileBrowserPage(requestParams))
    if (!isCurrent()) return false
    const loadedRows = data.list.map((item) => ({
      ...item,
      selectedVersionId: resolveInitialSelectedVersionId(item, requestWorkingQuery)
    }))
    if (requestWorkingQuery.workingFileId !== undefined && !loadedRows.some(row =>
      String(row.selectedVersionId) === requestWorkingQuery.workingFileId)) {
      throw new Error('当前授权目录列表未找到所选文件版本，请核对目录、文件权限和列表筛选后重新进入。')
    }
    if (!isCurrent()) return false
    list.value = loadedRows
    total.value = data.total
    markBrowserListLoadedForState(requestRouteStateKey)
  } catch (error) {
    if (!isCurrent()) {
      console.warn('DCC browser request failed after its context was superseded', error)
      return
    }
    list.value = []
    total.value = 0
    clearBrowserLoadedListState()
    browserListErrorMessage.value = resolveControlledFileReadErrorMessage(error, '文件列表加载失败，请重试。')
    throw error
  } finally {
    if (isCurrent()) loading.value = false
  }
}
const reloadBrowserListAndCommitState = async () => {
  await getList()
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
}
const dccBrowserQuickFilter = useTableQuickFilter(
  'dcc.controlledFile.browser.main',
  dccBrowserQuickFilterDefinitions,
  queryParams,
  reloadBrowserListAndCommitState
)

const loadDirectories = async () => {
  const sequence = ++directoryLoadSequence
  const contextKey = JSON.stringify([route.path, getBrowserCacheContext()])
  const isCurrent = () => sequence === directoryLoadSequence &&
    contextKey === JSON.stringify([route.path, getBrowserCacheContext()])
  browserDirectoriesLoaded = false
  directoryLoading.value = true
  try {
    restoreBrowserMetadataCache()
    if (directories.value.length) {
      if (await openRememberedDirectoryInTree() && isCurrent()) {
        persistBrowserMetadataCache()
      }
    }
    if (!isCurrent()) return false
    const rootDirectories = (await getDirectoryTree()).map(toDirectoryNode)
    if (!isCurrent()) return false
    applyDirectoryTree(rootDirectories)
    await openRememberedDirectoryInTree()
    if (!isCurrent()) return false
    persistBrowserMetadataCache()
    browserDirectoriesLoaded = true
  } catch (error) {
    if (!isCurrent()) {
      console.warn('DCC directory load failed after its context was superseded', error)
      return
    }
    throw error
  } finally {
    if (isCurrent()) directoryLoading.value = false
  }
}

const loadCategories = async () => {
  const sequence = ++categoryLoadSequence
  const contextKey = JSON.stringify(getBrowserCacheContext())
  restoreBrowserMetadataCache()
  const loaded = await getFileCategoryList()
  if (sequence !== categoryLoadSequence || contextKey !== JSON.stringify(getBrowserCacheContext())) return
  categories.value = loaded
  persistBrowserMetadataCache()
}

const selectDirectoryAndLoad = async (data: ControlledFileDirectoryVO) => {
  if (!data.id) {
    return
  }
  const directory = directoryNodeById.value.get(data.id) || toDirectoryNode(data)
  cacheDirectoryNodes([directory])
  selectedDirectoryId.value = directory.id
  selectedDirectory.value = directory
  searchScope.value = BROWSER_SEARCH_SCOPE_CURRENT
  queryParams.pageNo = 1
  if (rememberDirectoryAncestorChain(directory.id)) {
    persistBrowserMetadataCache()
  }
  await nextTick()
  syncDirectoryTreeExpandedState()
  directoryTreeRef.value?.setCurrentKey(directory.id)
  await getList()
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
}

const expandCollapsedDirectoryNode = (node: any) => {
  if (!node) {
    throw new Error('目录树节点上下文缺失，无法判断展开状态。')
  }
  if (node.expanded || node.isLeaf) {
    return
  }
  rememberExpandedDirectoryId(node.data?.id)
  node.expand()
}

const handleDirectoryNodeExpand = (data: ControlledFileDirectoryVO) => {
  if (rememberExpandedDirectoryId(data.id)) {
    persistBrowserMetadataCache()
  }
}

const handleDirectoryNodeCollapse = (data: ControlledFileDirectoryVO) => {
  if (forgetExpandedDirectoryId(data.id)) {
    persistBrowserMetadataCache()
  }
}

const isDirectoryExpandIconClick = (event?: MouseEvent) => {
  const target = event?.target
  if (!(target instanceof HTMLElement)) {
    return false
  }
  return Boolean(target.closest('.el-tree-node__expand-icon'))
}

const handleDirectoryClick = async (
  data: ControlledFileDirectoryVO,
  node: any,
  _component?: unknown,
  event?: MouseEvent
) => {
  if (isDirectoryExpandIconClick(event)) {
    return
  }
  expandCollapsedDirectoryNode(node)
  await selectDirectoryAndLoad(data)
}

const handleDirectorySearchSelect = async (data: ControlledFileDirectoryVO) => {
  directoryKeyword.value = ''
  directorySearchResults.value = []
  await selectDirectoryAndLoad(data)
}

watch(directoryKeyword, async (value) => {
  const keyword = normalizeKeyword(value)
  const currentSeq = ++directorySearchSeq
  if (!keyword) {
    directorySearchResults.value = []
    directorySearchLoading.value = false
    return
  }
  directorySearchLoading.value = true
  try {
    const results = (await searchDirectories(keyword, 50)).map(toDirectoryNode)
    cacheDirectoryNodes(results)
    if (currentSeq === directorySearchSeq) {
      directorySearchResults.value = results
    }
  } finally {
    if (currentSeq === directorySearchSeq) {
      directorySearchLoading.value = false
    }
  }
})

watch(
  () => [route.query.browserMode, route.query.directoryId, route.query.workingFileId, route.query.workingMasterId],
  () => {
    if (route.path !== DCC_BROWSER_ROUTE_PATH) return
    if (route.query.browserMode === 'QMS' || route.query.browserMode === 'GENERAL' || route.query.browserMode === 'archive') browserMode.value = route.query.browserMode
    else if (route.query.browserMode === 'working' && (route.query.workingFileId !== undefined || route.query.workingMasterId !== undefined)) browserMode.value = 'working'
    else if (['storage', 'working'].includes(String(route.query.browserMode)) || route.query.directoryId) browserMode.value = 'storage'
    else browserMode.value = 'project'
  },
  { flush: 'sync' }
)

watch(
  () => route.fullPath,
  async (nextFullPath, previousFullPath) => {
    if (!previousFullPath || nextFullPath === previousFullPath || browserRouteSyncing) {
      return
    }
    if (route.path !== DCC_BROWSER_ROUTE_PATH || (browserMode.value !== 'storage' && browserMode.value !== 'working')) {
      return
    }
    await restoreBrowserDirectoryTreeAndList()
  }
)

const handleSearchScopeChange = async () => {
  queryParams.pageNo = 1
  await getList()
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
}

const refreshDirectories = async () => {
  await loadDirectories()
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
}

const refreshList = async () => {
  await Promise.all([loadCategories(), getList()])
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
}

const retryCheckinListRefresh = async () => {
  if (!checkinRefreshPending.value || checkinRefreshLoading.value) {
    return
  }
  checkinRefreshLoading.value = true
  try {
    await getList()
    checkinRefreshPending.value = undefined
    message.success('列表已重新加载')
  } catch (error) {
    message.error(resolveBrowserErrorMessage(error, '列表重新加载失败，请稍后重试。'))
  } finally {
    checkinRefreshLoading.value = false
  }
}

const buildBrowserRequestParams = (includeWorkingScope = false): ControlledFilePageReqVO => {
  const requestParams: ControlledFilePageReqVO = {
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    categoryId: queryParams.categoryId,
    status: queryParams.status,
    keyword: normalizeKeyword(queryParams.keyword),
    recognitionStatus: queryParams.recognitionStatus,
    batchRecognitionTaskId: queryParams.batchRecognitionTaskId,
    quickFilter: queryParams.quickFilter,
    listFilters: queryParams.listFilters,
    latestVersionOnly: true
  }
  if (isCurrentDirectorySearch.value) {
    requestParams.directoryId = selectedDirectoryId.value
    requestParams.includeDescendantDirectories = false
  }
  if (includeWorkingScope && browserMode.value === 'working') {
    const working = workingBrowserIdentityQuery(route.query)
    if (working.workingFileId !== undefined) {
      requestParams.workingFileId = working.workingFileId
      requestParams.workingMasterId = working.workingMasterId
    }
  }
  return requestParams
}

const openMetadataImportDialog = () => {
  metadataImportVisible.value = true
  metadataImportFileList.value = []
  metadataImportFile.value = null
  metadataImportPreview.value = null
}

const handleMetadataImportFileChange = (uploadFile: any) => {
  metadataImportFile.value = uploadFile.raw || null
  metadataImportPreview.value = null
}

const handleMetadataImportFileRemove = () => {
  metadataImportFile.value = null
  metadataImportPreview.value = null
}

const openRecognitionMigrationImportDialog = () => {
  recognitionMigrationImportVisible.value = true
  recognitionMigrationImportFileList.value = []
  recognitionMigrationImportFile.value = null
  recognitionMigrationImportPreview.value = null
}

const handleRecognitionMigrationImportFileChange = (uploadFile: any) => {
  recognitionMigrationImportFile.value = uploadFile.raw || null
  recognitionMigrationImportPreview.value = null
}

const handleRecognitionMigrationImportFileRemove = () => {
  recognitionMigrationImportFile.value = null
  recognitionMigrationImportPreview.value = null
}

const handleMetadataTemplateDownload = async () => {
  metadataTemplateDownloading.value = true
  try {
    const data = await getControlledFileMetadataImportTemplate()
    download.excel(data, '受控文件基础信息导入模板.xlsx')
  } finally {
    metadataTemplateDownloading.value = false
  }
}

const handleMetadataExport = async () => {
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    message.warning('请先选择目录')
    return
  }
  metadataExporting.value = true
  try {
    const data = await exportControlledFileMetadataExcel(buildBrowserRequestParams())
    download.excel(data, '受控文件基础信息.xlsx')
    message.success('文件名/文件编号已导出')
  } finally {
    metadataExporting.value = false
  }
}

const handleRecognitionRecordExport = async () => {
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    message.warning('请先选择目录')
    return
  }
  recognitionRecordExporting.value = true
  try {
    const data = await exportControlledFileRecognitionRecordExcel(buildBrowserRequestParams())
    download.excel(data, '受控文件识别记录.xlsx')
    message.success('识别记录已导出')
  } finally {
    recognitionRecordExporting.value = false
  }
}

const handleRecognitionMigrationExport = async () => {
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    message.warning('请先选择目录')
    return
  }
  recognitionMigrationExporting.value = true
  try {
    const data = await exportControlledFileRecognitionMigrationExcel(buildBrowserRequestParams())
    download.excel(data, '受控文件识别结果迁移包.xlsx')
    message.success('识别迁移包已导出')
  } finally {
    recognitionMigrationExporting.value = false
  }
}

const handleMetadataImportPreview = async () => {
  if (!metadataImportFile.value) {
    message.error('请选择文件名/文件编号导入文件')
    return
  }
  metadataImportPreviewLoading.value = true
  try {
    metadataImportPreview.value = await previewControlledFileMetadataImport(metadataImportFile.value)
  } finally {
    metadataImportPreviewLoading.value = false
  }
}

const handleMetadataImportConfirm = async () => {
  if (!metadataImportFile.value || !metadataImportPreview.value) {
    return
  }
  metadataImportConfirmLoading.value = true
  try {
    metadataImportPreview.value = await confirmControlledFileMetadataImport(metadataImportFile.value)
    message.success('文件名/文件编号导入完成')
    await refreshList()
  } finally {
    metadataImportConfirmLoading.value = false
  }
}

const handleRecognitionMigrationImportPreview = async () => {
  if (!recognitionMigrationImportFile.value) {
    message.error('请选择识别迁移包')
    return
  }
  recognitionMigrationImportPreviewLoading.value = true
  try {
    recognitionMigrationImportPreview.value = await previewControlledFileRecognitionMigrationImport(recognitionMigrationImportFile.value)
  } finally {
    recognitionMigrationImportPreviewLoading.value = false
  }
}

const handleRecognitionMigrationImportConfirm = async () => {
  if (!recognitionMigrationImportFile.value || !recognitionMigrationImportPreview.value) {
    return
  }
  recognitionMigrationImportConfirmLoading.value = true
  try {
    recognitionMigrationImportPreview.value = await confirmControlledFileRecognitionMigrationImport(recognitionMigrationImportFile.value)
    message.success('识别迁移包导入完成')
    await refreshList()
  } finally {
    recognitionMigrationImportConfirmLoading.value = false
  }
}

const buildBatchRecognitionReq = (): ControlledFileBatchRecognitionCreateReqVO => ({
  recognitionType: 'BASIC_INFO',
  scope: isCurrentDirectorySearch.value
    ? BATCH_RECOGNITION_SCOPE_CURRENT
    : BATCH_RECOGNITION_SCOPE_GLOBAL,
  directoryId: isCurrentDirectorySearch.value ? selectedDirectoryId.value : undefined,
  includeDescendantDirectories: isCurrentDirectorySearch.value,
  keyword: normalizeKeyword(queryParams.keyword),
  status: queryParams.status,
  categoryId: queryParams.categoryId,
  overwriteExisting: batchRecognitionForm.existingRecordPolicy === BATCH_RECOGNITION_POLICY_OVERWRITE_ALL,
  existingRecordPolicy: batchRecognitionForm.existingRecordPolicy,
  syncFileNameTitle: true,
  workerCount: batchRecognitionForm.workerCount
})

const buildFileNumberRecognitionReq = (existingRecordPolicy: string): ControlledFileBatchRecognitionCreateReqVO => ({
  recognitionType: FILE_NUMBER_RECOGNITION_TYPE,
  scope: isCurrentDirectorySearch.value
    ? BATCH_RECOGNITION_SCOPE_CURRENT
    : BATCH_RECOGNITION_SCOPE_GLOBAL,
  directoryId: isCurrentDirectorySearch.value ? selectedDirectoryId.value : undefined,
  includeDescendantDirectories: isCurrentDirectorySearch.value,
  keyword: normalizeKeyword(queryParams.keyword),
  status: queryParams.status,
  categoryId: queryParams.categoryId,
  overwriteExisting: existingRecordPolicy === BATCH_RECOGNITION_POLICY_OVERWRITE_ALL,
  existingRecordPolicy,
  syncFileNameTitle: false,
  workerCount: 1
})

const stopBatchRecognitionPolling = () => {
  if (batchRecognitionPollingTimer) {
    window.clearTimeout(batchRecognitionPollingTimer)
    batchRecognitionPollingTimer = undefined
  }
  batchRecognitionPolling.value = false
  batchRecognitionPollingInFlight = false
}

const loadBatchRecognitionTaskSnapshot = async (taskId: number) => {
  const task = await getControlledFileBatchRecognitionTask(taskId)
  batchRecognitionTask.value = task
  return task
}

const scheduleBatchRecognitionPolling = (taskId: number) => {
  batchRecognitionPollingTimer = window.setTimeout(() => {
    void pollBatchRecognitionTask(taskId)
  }, BATCH_RECOGNITION_POLL_INTERVAL)
}

const handleBatchRecognitionTaskTerminal = async (
  task: ControlledFileBatchRecognitionTaskRespVO
) => {
  if (batchRecognitionTerminalHandled) {
    return
  }
  batchRecognitionTerminalHandled = true
  stopBatchRecognitionPolling()
  try {
    await refreshList()
  } catch (error) {
    console.error(error)
    message.error('批量识别已结束，但刷新列表失败，请手动刷新。')
  }
  if (task.status === BATCH_RECOGNITION_STATUS_FAILED) {
    message.error(task.lastFailureMessage || '批量识别任务失败，请查看最后错误。')
    return
  }
  if (task.totalCount === 0) {
    message.success('批量识别完成：当前筛选条件下没有待识别文件。')
    return
  }
  if (task.failedCount > 0) {
    message.warning(
      `批量识别完成：成功 ${task.successCount}，失败 ${task.failedCount}，总数 ${task.totalCount}。`
    )
    return
  }
  message.success(
    `批量识别完成：成功 ${task.successCount}，失败 ${task.failedCount}，总数 ${task.totalCount}。`
  )
}

const syncBatchRecognitionTask = async (taskId: number) => {
  const task = await loadBatchRecognitionTaskSnapshot(taskId)
  if (isBatchRecognitionTaskTerminal(task)) {
    await handleBatchRecognitionTaskTerminal(task)
  }
  return task
}

const pollBatchRecognitionTask = async (taskId: number) => {
  if (!batchRecognitionPolling.value || batchRecognitionPollingInFlight) {
    return
  }
  batchRecognitionPollingInFlight = true
  try {
    const task = await syncBatchRecognitionTask(taskId)
    if (isBatchRecognitionTaskActive(task)) {
      scheduleBatchRecognitionPolling(taskId)
    }
  } catch (error) {
    stopBatchRecognitionPolling()
    console.error(error)
    message.error('批量识别进度同步失败，请稍后点击按钮重试。')
  } finally {
    batchRecognitionPollingInFlight = false
  }
}

const startBatchRecognitionPolling = (taskId: number) => {
  stopBatchRecognitionPolling()
  batchRecognitionTerminalHandled = false
  batchRecognitionPolling.value = true
  void pollBatchRecognitionTask(taskId)
}

const openBatchRecognitionDialog = () => {
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    message.warning('请先选择目录')
    return
  }
  if (isBatchRecognitionTaskActive(batchRecognitionTask.value)) {
    batchRecognitionProgressVisible.value = true
    if (!batchRecognitionPolling.value && batchRecognitionTask.value?.taskId) {
      startBatchRecognitionPolling(batchRecognitionTask.value.taskId)
    }
    return
  }
  batchRecognitionForm.existingRecordPolicy = BATCH_RECOGNITION_POLICY_RETRY_FAILED
  batchRecognitionForm.workerCount = 5
  batchRecognitionConfirmVisible.value = true
}

const openFileNumberRecognitionDialog = async () => {
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    message.warning('请先选择目录')
    return
  }
  if (isBatchRecognitionTaskActive(batchRecognitionTask.value)) {
    batchRecognitionProgressVisible.value = true
    if (!batchRecognitionPolling.value && batchRecognitionTask.value?.taskId) {
      startBatchRecognitionPolling(batchRecognitionTask.value.taskId)
    }
    return
  }
  let existingRecordPolicy = BATCH_RECOGNITION_POLICY_OVERWRITE_ALL
  try {
    await ElMessageBox.confirm(
      '将按当前筛选范围批量识别文件编号：文件名去扩展名并 trim 空格后，包含 DCC 项目代码或项目名称即写入对应项目代码，匹配不到清空文件编号。请选择已有文件编号的处理方式。',
      '批量识别文件编号',
      {
        confirmButtonText: '覆盖已有',
        cancelButtonText: '跳过已有',
        distinguishCancelAndClose: true,
        closeOnClickModal: false,
        closeOnPressEscape: false,
        type: 'warning'
      }
    )
  } catch (error) {
    if (error === 'cancel') {
      existingRecordPolicy = BATCH_RECOGNITION_POLICY_SKIP_ALL_EXISTING
    } else {
      return
    }
  }
  await clearBatchRecognitionRecordFilters()
  batchRecognitionCreating.value = true
  try {
    const task = await createControlledFileBatchRecognitionTask(buildFileNumberRecognitionReq(existingRecordPolicy))
    batchRecognitionTask.value = task
    batchRecognitionTerminalHandled = false
    batchRecognitionProgressVisible.value = true
    if (isBatchRecognitionTaskActive(task)) {
      startBatchRecognitionPolling(task.taskId)
      return
    }
    await handleBatchRecognitionTaskTerminal(task)
  } finally {
    batchRecognitionCreating.value = false
  }
}

const showBatchRecognitionRecords = async (recognitionStatus: 'SUCCESS' | 'FAILED') => {
  const taskId = batchRecognitionTask.value?.taskId
  if (!taskId) {
    return
  }
  queryParams.recognitionStatus = recognitionStatus
  queryParams.batchRecognitionTaskId = taskId
  queryParams.pageNo = 1
  batchRecognitionProgressVisible.value = false
  await getList()
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
  message.success(recognitionStatus === 'SUCCESS' ? '已显示本次识别成功记录' : '已显示本次识别失败记录')
}

const clearBatchRecognitionRecordFilters = async () => {
  if (!queryParams.recognitionStatus && !queryParams.batchRecognitionTaskId) {
    return
  }
  queryParams.recognitionStatus = undefined
  queryParams.batchRecognitionTaskId = undefined
  await syncRouteFromBrowserState()
  persistBrowserRememberedState()
}

const clearBatchRecognitionFiltersForReadonlyUser = async () => {
  if (canEditMetadata.value || (!queryParams.recognitionStatus && !queryParams.batchRecognitionTaskId)) {
    return false
  }
  queryParams.recognitionStatus = undefined
  queryParams.batchRecognitionTaskId = undefined
  await syncRouteFromBrowserState()
  return true
}

const confirmBatchRecognition = async () => {
  if (isCurrentDirectorySearch.value && !selectedDirectoryId.value) {
    message.warning('请先选择目录')
    return
  }
  await clearBatchRecognitionRecordFilters()
  batchRecognitionCreating.value = true
  try {
    const task = await createControlledFileBatchRecognitionTask(buildBatchRecognitionReq())
    batchRecognitionTask.value = task
    batchRecognitionTerminalHandled = false
    batchRecognitionConfirmVisible.value = false
    batchRecognitionProgressVisible.value = true
    if (isBatchRecognitionTaskActive(task)) {
      startBatchRecognitionPolling(task.taskId)
      return
    }
    await handleBatchRecognitionTaskTerminal(task)
  } finally {
    batchRecognitionCreating.value = false
  }
}

const handlePagination = async (payload?: BrowserPaginationPayload) => {
  const previousRouteState = buildBrowserRememberedStateFromRoute()
  const previousPageNo = previousRouteState.pageNo || 1
  const previousPageSize = resolveBrowserPageSize(previousRouteState.pageSize)
  const nextPageNo = parsePositiveNumber(payload?.page) || queryParams.pageNo
  const normalizedPageSize = resolveBrowserPageSize(payload?.limit || queryParams.pageSize)
  queryParams.pageNo = nextPageNo
  queryParams.pageSize = normalizedPageSize
  try {
    await getList()
    await syncRouteFromBrowserState()
    persistBrowserRememberedState()
  } catch (error) {
    queryParams.pageNo = previousPageNo
    queryParams.pageSize = previousPageSize
    message.error('分页跳转失败，已恢复当前页码，请重新登录或刷新后重试。')
    throw error
  }
}

const openPreview = (file: ControlledFileBrowserVersion) => {
  const normalizedId = String(file?.id || '').trim()
  if (!normalizedId) {
    message.error('未关联待预览的文件，无法打开预览。')
    return
  }
  const working = browserMode.value === 'working' ? workingBrowserIdentityQuery(route.query) : {}
  let context: DccBodyReadContext = normalizeDccBodyReadContext(normalizedId)
  // Working-family selection uses each unsent body; BPM rework still needs its exact entry identity.
  const unsentWorkingBody = file.status === 'WORKING' && !file.processInstanceId
  if (working.workingFileId && (unsentWorkingBody
    || (working.workingFileId === normalizedId && ['WORKING', 'REJECTED', 'PENDING_APPLICANT_REWORK'].includes(file.status || '')))) {
    context = normalizeDccBodyReadContext(normalizedId, { intent: 'AUTHORING', controlledFileId: normalizedId,
      expectedVersionNo: file.versionNo, ...(file.processInstanceId ? {
        applicationType: file.changeType === 'NEW' ? 'UPLOAD' : file.changeType === 'REVISION' ? 'REVISION' : undefined,
        bpmRound: file.processInstanceId
      } : {}) })
  }
  startPreviewNavigation(normalizedId)
  return router.push(
    buildControlledFileViewerPath(normalizedId, 'browser', buildBrowserReturnPath(), serializeDccBodyReadContext(normalizedId, context))
  )
}

const handleObsolete = (file: ControlledFileBrowserVersion) => {
  const state = getBrowserRowActionState(file)
  if (state.obsoleteApprovalPending) {
    message.warning('该文件已有作废申请正在审批中，请勿重复提交。')
    return
  }
  if (!state.canObsolete) {
    message.warning('当前文件暂不可发起作废，请刷新后核对权限及文件状态。')
    return
  }
  openManagement(file.id, { operation: 'obsolete' })
}

const openManagement = (id: number | string, operationQuery: Record<string, string> = {}) => {
  const normalizedId = String(id || '').trim()
  if (!normalizedId) {
    message.error('未关联待处理的文件，无法打开管理页。')
    return
  }
  router.push({
    path: `/dcc/controlled-file/detail/${normalizedId}`,
    query: {
      management: '1',
      ...operationQuery,
      from: 'browser',
      returnTo: buildBrowserReturnPath()
    }
  })
}

const hasRevisionBaseline = (file: ControlledFileBrowserVersion) =>
  ['ACTIVE', 'CONTROLLED_PENDING_EFFECTIVE'].includes(file.status || '')
    || (file.status === 'WORKING' && file.revisionBaseActiveControlledFileId != null)

const showRevisionActions = (file: ControlledFileBrowserVersion) =>
  !isRejectedUpload(file) && (file.status === 'WORKING' || getDccVersionDisplayText(file.versionNo) === '草稿' || hasRevisionBaseline(file))

const canStartRevision = (file: ControlledFileBrowserVersion, _intent: 'PARTIAL' | 'REPLACEMENT') => {
  return !isRejectedUpload(file) && hasRevisionBaseline(file) && !file.checkedOutBy && !file.checkedOut
    && checkPermi(['dcc:controlled-file:edit']) && file.canEditFile === true
}
const openRevision = (file: ControlledFileBrowserVersion, intent: 'PARTIAL' | 'REPLACEMENT') => {
  if (!checkPermi(['dcc:controlled-file:edit']) || file.canEditFile !== true) {
    message.warning('当前账号没有本文件编辑权限')
    return
  }
  if (file.checkedOutBy || file.checkedOut) {
    message.warning('文件已检出，请先检入或撤销检出后发起变更')
    return
  }
  if (!canStartRevision(file, intent)) {
    message.warning('当前文件状态不支持发起变更')
    return
  }
  const baselineId = file.status === 'WORKING' ? file.revisionBaseActiveControlledFileId : file.id
  if (baselineId == null) throw new Error('所选正文缺少正式受控来源，无法发起变更')
  openManagement(baselineId, { tab: 'version', revisionIntent: intent,
    ...(file.status === 'WORKING' ? { revisionIterationId: String(file.id) } : {}) })
}

const copyFileNumber = async (fileNumber?: string) => {
  const normalizedFileNumber = String(fileNumber || '').trim()
  if (!normalizedFileNumber) {
    throw new Error('文件编号为空，无法复制。')
  }
  try {
    await copyToClipboard(normalizedFileNumber)
    message.success('文件编号已复制')
  } catch (error) {
    message.error('文件编号复制失败，请检查浏览器剪贴板权限或浏览器限制。')
    throw error
  }
}



const handleMetadataSaved = async () => {
  await getList()
}

const formatMetadataImportAction = (action: string) => {
  const labels: Record<string, string> = {
    UPDATE: '更新',
    UNCHANGED: '不变',
    INVALID: '失败'
  }
  return labels[action] || action
}

const metadataImportActionTagType = (
  action: string
): 'success' | 'warning' | 'info' | 'danger' | undefined => {
  const types: Record<string, 'success' | 'warning' | 'info' | 'danger' | undefined> = {
    UPDATE: 'warning',
    UNCHANGED: undefined,
    INVALID: 'danger'
  }
  return types[action]
}

const formatRecognitionMigrationImportAction = (action: string) => {
  const labels: Record<string, string> = {
    APPLICABLE: '可应用',
    BLOCKED: '不可应用'
  }
  return labels[action] || action
}

const recognitionMigrationImportActionTagType = (
  action: string
): 'success' | 'warning' | 'info' | 'danger' | undefined => {
  const types: Record<string, 'success' | 'warning' | 'info' | 'danger' | undefined> = {
    APPLICABLE: 'success',
    BLOCKED: 'danger'
  }
  return types[action]
}

const formatRecognitionMigrationFileTypes = (
  row: ControlledFileRecognitionMigrationImportRowRespVO
) => {
  return [
    row.fileTypeLevel1,
    row.fileTypeLevel2,
    row.fileTypeLevel3,
    row.fileTypeLevel4,
    row.fileTypeLevel5
  ]
    .filter(Boolean)
    .join(' / ') || '-'
}

let storageBrowserInitialized = false
const initializeStorageBrowser = async () => {
  if (storageBrowserInitialized) return
  const restoredFromQueryOrCache = await restoreBrowserInitialRouteState()
  const clearedReadonlyBatchFilters = await clearBatchRecognitionFiltersForReadonlyUser()
  await Promise.all([loadCategories(), loadDirectories()])
  if (queryParams.batchRecognitionTaskId && canEditMetadata.value) {
    const task = await loadBatchRecognitionTaskSnapshot(queryParams.batchRecognitionTaskId)
    if (isBatchRecognitionTaskActive(task)) {
      startBatchRecognitionPolling(task.taskId)
    }
  }
  await getList()
  if (restoredFromQueryOrCache || clearedReadonlyBatchFilters) {
    persistBrowserRememberedState()
  }
  storageBrowserInitialized = true
}

const handleBrowserModeChange = () => {
  const query = { ...route.query }
  query.browserMode = browserMode.value
  delete query.workingFileId
  delete query.workingMasterId
  return router.replace({ path: route.path, query })
}

watch(browserMode, (mode) => {
  list.value = []
  total.value = 0
  if (mode === 'storage' || mode === 'working') void initializeStorageBrowser()
})
let cancelPdfPreload: (() => void) | undefined
onMounted(() => {
  if (browserMode.value !== 'archive') {
    preloadOfficeScript()
    cancelPdfPreload = schedulePdfPreload()
  }
})
onMounted(() => { if (browserMode.value === 'storage' || browserMode.value === 'working') return initializeStorageBrowser() })

onBeforeUnmount(() => {
  cancelPdfPreload?.()
  checkinDialogGeneration++
  checkinSourceRequestSequence++
  checkinDrawingPdfRequestSequence++
  stopBatchRecognitionPolling()
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'fileName',
    label: '文件名称',
    type: 'text',
    getValue: (row) =>
      [
        getBrowserFileDisplayName(row),
        getBrowserFileDisplayName(row),
        getBrowserCurrentActiveRowSummary(row).versionKindText,
        getBrowserCurrentActiveRowSummary(row).versionNo,
        getBrowserCurrentActiveRowSummary(row).directoryPath,
        getBrowserCurrentActiveRowSummary(row).publishedFileStatus,
        getBrowserCurrentActiveRowSummary(row).stampedFileStatus,
        getBrowserCurrentActiveRowSummary(row).currentVersionSource
      ].join(' ')
  },
  {
    key: 'fileNumber',
    label: '文件编号',
    type: 'text',
    getValue: (row) =>
      [
        getSelectedVersion(row).fileNumber,
        getBrowserCurrentActiveRowSummary(row).versionKindText,
        getBrowserCurrentActiveRowSummary(row).versionNo,
        getBrowserCurrentActiveRowSummary(row).directoryPath,
        getBrowserCurrentActiveRowSummary(row).publishedFileStatus,
        getBrowserCurrentActiveRowSummary(row).stampedFileStatus,
        getBrowserCurrentActiveRowSummary(row).currentVersionSource
      ].join(' ')
  },
  {
    key: 'directory',
    label: '所在目录',
    type: 'text',
    getValue: (row) => [getBrowserDirectoryPath(row.directoryId)].join(' ')
  },
  {
    key: 'category',
    label: '类别',
    type: 'text',
    getValue: (row) => [categoryNameMap.value.get(row.categoryId) || '-'].join(' ')
  },
  {
    key: 'remark',
    label: '备注',
    type: 'text',
    getValue: (row) => [getSelectedVersion(row).remark || '-'].join(' ')
  }
])
</script>

<style lang="scss" scoped>
.browser-mode-switch,
.browser-page-layout {
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
}

.browser-page-layout :deep(.el-card__body) {
  padding: 8px;
}

.browser-page-layout :deep(.el-table) {
  --el-table-header-bg-color: #f5f8f9;
  font-size: 13px;
}

.browser-page-layout :deep(.el-table__cell) {
  padding: 6px 0;
}

.browser-page-layout :deep(.el-pagination) {
  flex-wrap: wrap;
  gap: 8px;
}

.browser-page-layout {
  display: flex;
  height: calc(100vh - var(--top-tool-height) - var(--tags-view-height) - 35px);
  min-height: 520px;
  align-items: stretch;
  overflow: hidden;
}

.browser-page-layout > :deep(.el-col) {
  display: flex;
  min-width: 0;
  height: 100%;
  min-height: 0;
}

.browser-page-layout > :deep(.el-col:first-child) {
  flex: 0 0 25%;
  max-width: 25%;
}

.browser-page-layout > :deep(.el-col:last-child) {
  flex: 0 0 75%;
  max-width: 75%;
}

.browser-directory-wrap {
  width: 100%;
  height: 100%;
  margin-bottom: 0 !important;
  overflow: hidden;

  :deep(.el-card__body) {
    display: flex;
    height: 100%;
    min-height: 0;
    flex-direction: column;
  }
}

.browser-list-wrap {
  width: 100%;
  height: 100%;
  margin-bottom: 0 !important;
  overflow: hidden;

  :deep(.el-card__body) {
    display: flex;
    height: 100%;
    min-height: 0;
    flex-direction: column;
  }
}

.browser-list-template {
  display: flex;
  flex: 1 1 auto;
  height: auto;
  min-height: 0;
  flex-direction: column;
}

.browser-list-template :deep(.unified-list-template__table-shell) {
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}

.browser-list-template :deep(.unified-list-template__query-form),
.browser-list-template :deep(.el-pagination) {
  flex: 0 0 auto;
}

.browser-list-template :deep(.unified-list-template__table-shell .el-table) {
  height: 100%;
}

.browser-permission-empty-state {
  display: grid;
  gap: 8px;
  padding: 42px 24px;
  text-align: center;
}

.browser-permission-empty-state__title {
  color: #172033;
  font-size: 15px;
  font-weight: 600;
  line-height: 22px;
}

.browser-permission-empty-state__description {
  max-width: 620px;
  margin: 0 auto;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 20px;
}

.browser-directory-scroll {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding-right: 2px;
}

.browser-directory-search {
  margin-bottom: 12px;
}

.browser-directory-search__list {
  min-height: 72px;
  padding: 6px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: #fafcff;
}

.browser-directory-search__item {
  display: flex;
  width: 100%;
  min-width: 0;
  padding: 8px;
  border: 0;
  border-radius: 4px;
  margin: 0;
  background: transparent;
  color: inherit;
  cursor: pointer;
  flex-direction: column;
  gap: 2px;
  text-align: left;
}

.browser-directory-search__item:hover {
  background: #edf4ff;
}

.browser-directory-search__name,
.browser-directory-search__path {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.browser-directory-search__name {
  color: #172033;
  font-size: 13px;
  font-weight: 500;
  line-height: 18px;
}

.browser-directory-search__path {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 16px;
}

.browser-directory-node {
  display: flex;
  width: 100%;
  min-width: 0;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-right: 8px;
}

.browser-directory-node__name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.browser-search-input {
  width: 260px;
}

.browser-file-name-wrapper {
  display: inline-flex;
  max-width: 100%;
  min-width: 0;
}

.browser-file-name {
  display: inline-flex;
  max-width: 100%;
  min-width: 0;
  padding: 0;
  align-items: flex-start;
  white-space: normal;
  text-align: left;
  line-height: 18px;
}

.browser-file-name__text {
  line-height: 18px;
  overflow-wrap: anywhere;
}

.browser-current-active-row-summary {
  display: flex;
  max-width: 100%;
  flex-wrap: wrap;
  gap: 4px 8px;
  margin-top: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
}

.browser-current-active-row-summary span {
  min-width: 0;
  white-space: normal;
  overflow-wrap: anywhere;
}

.browser-file-number-cell {
  display: flex;
  max-width: 100%;
  min-width: 0;
  align-items: center;
  gap: 4px;
}

.browser-file-number-wrapper {
  display: flex;
  max-width: 100%;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.browser-file-number {
  display: inline-block;
  max-width: 100%;
  min-width: 0;
  white-space: normal;
  overflow-wrap: anywhere;
  font-variant-numeric: tabular-nums;
}

.browser-file-number--link {
  min-width: 0;
}

.browser-file-number-copy {
  flex: 0 0 auto;
  padding: 0 2px;
}

.browser-current-active-row-summary--file-number {
  margin-top: 0;
}

.browser-version-summary {
  min-width: 0;
}

.browser-version-summary__main {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.browser-version-summary__select {
  width: 100%;
  min-width: 0;
  flex: 1 1 108px;
}

.browser-version-summary__tags {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  flex: 2 1 160px;
  gap: 4px;
}

.browser-version-summary__dates {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  gap: 4px 10px;
  margin-top: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
  overflow-wrap: anywhere;
}

.browser-current-active-row-summary :deep(.el-tag),
.browser-version-summary__tags :deep(.el-tag),
.browser-row-actions :deep(.el-tag) {
  max-width: 100%;
  height: auto;
  min-height: var(--el-tag-height);
  white-space: normal;
  overflow-wrap: anywhere;
}

.browser-current-active-row-summary :deep(.el-tag__content),
.browser-version-summary__tags :deep(.el-tag__content),
.browser-row-actions :deep(.el-tag__content) {
  min-width: 0;
}

.browser-row-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.browser-row-actions__item {
  display: inline-flex;
  min-width: 0;
  max-width: 100%;
  align-items: center;
}

.browser-row-actions :deep(.el-button),
.browser-row-actions :deep(.el-dropdown) {
  max-width: 100%;
  min-width: 0;
  margin-left: 0;
  justify-self: center;
  white-space: normal;
  overflow-wrap: anywhere;
}

.browser-row-actions :deep(.browser-row-actions__checkout-locked.is-disabled),
.browser-row-actions :deep(.browser-row-actions__checkout-locked.is-disabled:hover) {
  color: var(--el-color-danger);
  cursor: not-allowed;
  opacity: 1;
}

.browser-row-actions__empty {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
  line-height: 22px;
}

.browser-advanced-actions {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.browser-advanced-actions :deep(.el-button) {
  width: 100%;
  margin-left: 0;
  justify-content: center;
}

.browser-list-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.metadata-import-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 16px;
}

.metadata-import-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}

.browser-list-title {
  color: #172033;
  font-size: 18px;
  font-weight: 600;
  line-height: 26px;
}

.browser-list-subtitle {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
}

.batch-recognition-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.batch-recognition-dialog__section {
  padding: 16px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #fafcff;
}

.batch-recognition-dialog__title {
  margin-bottom: 12px;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
}

.batch-recognition-dialog__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.batch-recognition-dialog__item {
  display: flex;
  min-width: 0;
  gap: 8px;
}

.batch-recognition-dialog__item--full {
  grid-column: 1 / -1;
}

.batch-recognition-dialog__label {
  color: #4b5563;
  font-size: 12px;
  line-height: 20px;
  flex: 0 0 auto;
}

.batch-recognition-dialog__value {
  min-width: 0;
  color: #172033;
  font-size: 13px;
  line-height: 20px;
  word-break: break-all;
}

.batch-recognition-dialog__hint {
  margin-top: 8px;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.batch-recognition-dialog__policy-group {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}

.batch-recognition-progress {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.batch-recognition-progress__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 16px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #fafcff;
}

.batch-recognition-progress__context {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 6px;
}

.batch-recognition-progress__context-line {
  display: flex;
  min-width: 0;
  gap: 8px;
}

.batch-recognition-progress__context-label,
.batch-recognition-progress__label {
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
  flex: 0 0 auto;
}

.batch-recognition-progress__context-value,
.batch-recognition-progress__value {
  min-width: 0;
  color: #172033;
  font-size: 13px;
  line-height: 18px;
  word-break: break-all;
}

.batch-recognition-progress__bar {
  padding: 0 2px;
}

.batch-recognition-progress__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.batch-recognition-progress__item {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  border: 1px solid #e5ebf3;
  border-radius: 8px;
  background: #fff;
}

.batch-recognition-progress__item--action {
  cursor: pointer;
  text-align: left;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.batch-recognition-progress__item--action:hover:not(:disabled) {
  border-color: var(--el-color-primary);
  box-shadow: 0 6px 18px rgb(40 85 140 / 10%);
}

.batch-recognition-progress__item--action:disabled {
  cursor: not-allowed;
  opacity: 0.72;
}

.batch-recognition-progress__item--full {
  grid-column: 1 / -1;
}

.batch-recognition-progress__value {
  font-variant-numeric: tabular-nums;
}

.batch-recognition-progress__value--error {
  color: #c45656;
}

.browser-extension-blacklist {
  display: grid;
  gap: 10px;
}

.browser-extension-blacklist__hint {
  color: #6b7280;
  font-size: 13px;
  line-height: 1.6;
}

@media (max-width: 768px) {
  .browser-page-layout :deep(.table-multi-filter-field),
  .browser-page-layout :deep(.table-multi-filter-field__range) {
    flex-wrap: wrap;
    min-width: 0;
    max-width: 100%;
  }

  .browser-page-layout :deep(.table-multi-filter-field__value) {
    flex: 1 1 180px;
    width: auto;
    min-width: 0;
    max-width: 100%;
  }

  .browser-page-layout :deep(.table-multi-filter-field__label) {
    white-space: normal;
    overflow-wrap: anywhere;
  }

  .browser-page-layout :deep(.table-multi-filter-field__operator),
  .browser-page-layout :deep(.table-multi-filter__field-select),
  .browser-page-layout :deep(.table-multi-filter-field__number) {
    min-width: 0;
    max-width: 100%;
  }

  .browser-page-layout :deep(.el-pagination) {
    max-width: 100%;
    overflow-x: auto;
  }

  .browser-page-layout {
    height: auto;
    min-height: 0;
    overflow: visible;
    gap: 8px;
  }

  .browser-page-layout > :deep(.el-col:first-child),
  .browser-page-layout > :deep(.el-col:last-child) {
    flex: 0 0 100%;
    max-width: 100%;
    height: auto;
  }

  .browser-directory-wrap {
    height: 280px;
  }

  .browser-list-wrap {
    height: 640px;
  }

  .batch-recognition-dialog__grid,
  .batch-recognition-progress__grid {
    grid-template-columns: 1fr;
  }

  .batch-recognition-progress__header {
    flex-direction: column;
  }
}
</style>
