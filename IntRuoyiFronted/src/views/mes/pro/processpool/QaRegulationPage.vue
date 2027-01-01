<template>
  <div class="qa-regulation-page" data-qa-regulation-page>
    <ContentWrap
      v-show="regulationWorkspaceTab === 'qa'"
      class="qa-regulation-page__project-wrap"
      data-qa-regulation-qa-workspace
      data-qa-regulation-dcc-project
    >
      <div class="qa-regulation-page__header">
        <div class="qa-regulation-page__title">QA检验规程</div>
        <el-form label-width="0" class="qa-regulation-page__form qa-regulation-page__project-form">
          <el-form-item class="qa-regulation-page__project-field">
            <div class="qa-regulation-page__project-selector" data-qa-regulation-project-selector>
              <el-select
                v-model="qaRegulationDraft.dccProjectCodeId"
                aria-label="DCC 项目代码"
                clearable
                automatic-dropdown
                default-first-option
                filterable
                remote
                remote-show-suffix
                reserve-keyword
                :loading="dccProjectCodeOptionsLoading"
                :disabled="qaRegulationPublishing || qaRegulationSaving"
                :remote-method="loadDccProjectCodeOptions"
                placeholder="请选择 DCC 项目代码"
                class="qa-regulation-page__project-select !w-100%"
                data-qa-regulation-project-copyable
                data-qa-regulation-project-dropdown
                @change="chooseDccProjectCode"
                @visible-change="handleDccProjectCodeVisibleChange"
              >
                <el-option
                  v-for="project in dccProjectCodeOptions"
                  :key="project.id"
                  :label="formatDccProjectCodeOption(project)"
                  :value="resolveDccProjectId(project.id)"
                  :class="getDccProjectCodeOptionClass(project)"
                >
                  <span
                    class="qa-regulation-page__project-option-label"
                    :class="{ 'is-configured': isDccProjectCodeConfigured(project) }"
                  >
                    {{ formatDccProjectCodeOption(project) }}
                  </span>
                </el-option>
              </el-select>
              <el-button
                plain
                aria-label="复制 DCC 项目代码"
                title="复制 DCC 项目代码"
                class="qa-regulation-page__project-copy-button"
                data-qa-regulation-project-copy
                :disabled="!selectedDccProjectCodeLabel"
                @click="copySelectedDccProjectCode"
              >
                复制
              </el-button>
            </div>
          </el-form-item>
        </el-form>
        <div
          class="qa-regulation-page__published-version"
          data-qa-regulation-current-published-version
          aria-live="polite"
        >
          <span class="qa-regulation-page__published-version-label">当前已发布版本</span>
          <span
            v-if="!selectedDccProjectCode"
            class="qa-regulation-page__published-version-value is-empty"
          >
            请先选择项目
          </span>
          <span
            v-else-if="qaCurrentPublishedVersionLoading"
            class="qa-regulation-page__published-version-value is-loading"
          >
            加载中
          </span>
          <span
            v-else-if="qaCurrentPublishedVersionLoadError"
            class="qa-regulation-page__published-version-value is-error"
            :title="qaCurrentPublishedVersionLoadError"
          >
            {{ qaCurrentPublishedVersionLoadError }}
          </span>
          <strong
            v-else-if="qaCurrentPublishedVersion"
            class="qa-regulation-page__published-version-value"
          >
            {{ qaCurrentPublishedVersion.versionNo }}
          </strong>
          <span v-else class="qa-regulation-page__published-version-value is-empty">
            暂无已发布版本
          </span>
        </div>
        <div class="qa-regulation-page__version-publish" data-qa-regulation-version-publish>
          <label class="qa-regulation-page__header-field">
            <span class="qa-regulation-page__header-field-label">版本</span>
            <el-select
              v-model="selectedQaRegulationVersionId"
              aria-label="规程版本"
              size="small"
              filterable
              :loading="qaRegulationVersionOptionsLoading"
              :disabled="
                !selectedDccProjectCode ||
                qaRegulationVersionOptionsLoading ||
                qaRegulationPublishing ||
                qaRegulationSaving
              "
              placeholder="请选择版本"
              class="qa-regulation-page__version-input"
              data-qa-regulation-version-dropdown
              @change="handleQaRegulationVersionChange"
            >
              <el-option
                v-for="version in qaRegulationVersionOptions"
                :key="version.versionId"
                :label="formatQaRegulationVersionOption(version)"
                :value="version.versionId"
              >
                <span>{{ formatQaRegulationVersionOption(version) }}</span>
              </el-option>
            </el-select>
          </label>
          <label v-if="!selectedQaRegulationVersionId" class="qa-regulation-page__header-field">
            <span class="qa-regulation-page__header-field-label">新版本号</span>
            <el-input
              v-model="qaRegulationDraft.versionNo"
              aria-label="新规程版本号"
              size="small"
              :disabled="qaRegulationSaving || qaRegulationPublishing"
              class="qa-regulation-page__version-input"
            />
          </label>
          <label class="qa-regulation-page__header-field">
            <span class="qa-regulation-page__header-field-label">生效日期</span>
            <el-date-picker
              v-model="qaRegulationDraft.effectiveDate"
              :disabled="qaHistoryReadonly"
              aria-label="生效日期"
              value-format="YYYY-MM-DD"
              type="date"
              size="small"
              class="qa-regulation-page__effective-date"
            />
          </label>
          <el-tag
            data-qa-regulation-configuration-status
            data-qa-regulation-selected-version-status
            :type="resolveQaRegulationLifecycleStatusTagType(selectedQaRegulationVersionStatus)"
            effect="plain"
          >
            {{ qaSelectedVersionStatusText }}
          </el-tag>
          <el-button
            data-qa-regulation-header-save
            :loading="qaRegulationSaving"
            :disabled="
              qaHistoryReadonly ||
              !selectedDccProjectCode ||
              qaCurrentConfigurationLoading ||
              qaRegulationPublishing ||
              qaRegulationResetting || qaEquipmentAutoSaving
            "
            @click="previewQaRegulationDraft"
          >
            保存草稿
          </el-button>
          <el-button
            type="primary"
            :loading="qaRegulationPublishing"
            :disabled="
              qaHistoryReadonly ||
              !selectedDccProjectCode ||
              qaCurrentConfigurationLoading ||
              qaRegulationSaving || qaPublishBlockers.length > 0 ||
              qaRegulationResetting || qaEquipmentAutoSaving
            "
            @click="runQaPublishPrecheck"
          >
            发布规程
          </el-button>
          <el-button
            plain
            data-qa-regulation-word-import
            :loading="qaWordImportSubmitting"
            :disabled="qaRegulationSaving || qaRegulationPublishing || qaRegulationResetting || qaEquipmentAutoSaving"
            @click="openQaWordImportDialog"
          >
            <Icon icon="ep:document" class="mr-4px" />
            解析
          </el-button>
          <el-button
            class="app-test-button"
            v-if="testModeEnabled"
            type="danger"
            plain
            data-qa-regulation-test-reset
            v-hasPermi="['mes:qc-template:update']"
            :loading="qaRegulationResetting"
            :disabled="
              !selectedDccProjectCode ||
              qaCurrentConfigurationLoading ||
              qaRegulationSaving ||
              qaRegulationPublishing ||
              qaWordImportSubmitting
            "
            @click="resetQaRegulationForTesting"
          >
            测试重置
          </el-button>
        </div>
      </div>

      <VersionFileEditor
        v-if="selectedDccProjectCode && !qaCurrentConfigurationLoading && !qaCurrentConfigurationLoadError"
        :key="String(qaRegulationDraft.dccProjectCodeId)"
        v-model="qaRegulationDraft.regulationFile"
        kind="inspection"
        label="规程文件"
        :saved-id="qaRegulationDraft.savedRegulationFileId"
        :version-id="loadedQaVersionId"
        :editable="canEditCommonRegulationBindings && (!selectedQaRegulationVersionId || selectedQaRegulationVersionStatus === 'DRAFT' || selectedQaRegulationVersionStatus === 'PUBLISHED')"
        :disabled="qaRegulationSaving || qaRegulationPublishing || qaEquipmentAutoSaving"
        @uploading="qaRegulationDraft.fileUploading = $event"
      />
      <div
        v-if="dccProjectCodeLoadError"
        class="qa-regulation-page__load-error"
        data-qa-regulation-project-load-error
      >
        <el-alert :title="dccProjectCodeLoadError" type="error" :closable="false" show-icon />
        <el-button type="primary" plain @click="retryLoadDccProjectCodes">重新加载</el-button>
      </div>
    </ContentWrap>

    <ContentWrap
      v-if="commonRegulationActiveTab !== 'published'"
      v-show="regulationWorkspaceTab === 'common'"
      class="qa-regulation-page__project-wrap"
      data-qa-common-layout-header
    >
      <div class="qa-regulation-page__header">
        <div class="qa-regulation-page__title">通用检验规程</div>
        <el-form label-width="0" class="qa-regulation-page__form qa-regulation-page__project-form">
          <el-form-item class="qa-regulation-page__project-field">
            <div class="qa-regulation-page__project-selector" data-qa-common-set-selector>
              <el-select
                v-model="selectedCommonRegulationSetId"
                aria-label="通用规程套"
                clearable
                filterable
                placeholder="请选择通用规程套"
                class="qa-regulation-page__project-select !w-100%"
                data-qa-common-set-switch
                @change="handleCommonRegulationSetSwitch"
              >
                <el-option
                  v-for="set in commonRegulationSets"
                  :key="set.id"
                  :label="`${set.setCode} / ${set.setName}`"
                  :value="set.id"
                />
              </el-select>
              <el-button
                plain
                aria-label="复制通用规程套编号"
                title="复制通用规程套编号"
                class="qa-regulation-page__project-copy-button"
                :disabled="!selectedCommonRegulationSet"
                data-qa-common-set-copy
                @click="copyCommonRegulationSetCode"
              >
                复制
              </el-button>
            </div>
          </el-form-item>
        </el-form>
        <div
          class="qa-regulation-page__published-version"
          data-qa-common-current-published-version
          aria-live="polite"
        >
          <span class="qa-regulation-page__published-version-label">当前已发布版本</span>
          <span
            v-if="commonRegulationVersionOptionsLoading"
            class="qa-regulation-page__published-version-value is-loading"
          >
            加载中
          </span>
          <strong
            v-else-if="commonRegulationCurrentPublishedVersion"
            class="qa-regulation-page__published-version-value"
          >
            {{ commonRegulationCurrentPublishedVersion.versionNo }}
          </strong>
          <span v-else class="qa-regulation-page__published-version-value is-empty">
            暂无已发布版本
          </span>
        </div>
        <div class="qa-regulation-page__version-publish" data-qa-common-version-publish>
          <label class="qa-regulation-page__header-field">
            <span class="qa-regulation-page__header-field-label">版本</span>
            <el-select
              v-model="selectedCommonRegulationSetVersionPreviewId"
              aria-label="通用规程套版本"
              size="small"
              filterable
              :disabled="!selectedCommonRegulationSet"
              placeholder="请选择版本"
              class="qa-regulation-page__version-input"
              data-qa-common-version-dropdown
              @change="handleCommonRegulationVersionChange"
            >
              <el-option
                v-for="version in selectedCommonRegulationSet?.versions || []"
                :key="version.id"
                :label="`${version.versionNo} / ${resolveQaRegulationLifecycleStatusText(version.lifecycleStatus)}`"
                :value="version.id"
              />
            </el-select>
          </label>
          <label class="qa-regulation-page__header-field">
            <span class="qa-regulation-page__header-field-label">生效日期</span>
            <el-date-picker
              :model-value="selectedCommonRegulationSetVersionPreview?.effectiveDate"
              aria-label="通用规程套版本生效日期"
              value-format="YYYY-MM-DD"
              type="date"
              size="small"
              disabled
              class="qa-regulation-page__effective-date"
              data-qa-common-effective-date
            />
          </label>
          <el-tag
            :type="
              resolveQaRegulationLifecycleStatusTagType(
                selectedCommonRegulationSetVersionPreview?.lifecycleStatus
              )
            "
            effect="plain"
            data-qa-common-selected-version-status
          >
            {{ commonRegulationSelectedVersionStatusText }}
          </el-tag>
          <el-button
            data-qa-common-save-draft
            :disabled="!selectedCommonRegulationSet"
            @click="openCommonRegulationDraftDialog"
          >
            保存草稿
          </el-button>
          <el-button
            type="primary"
            data-qa-common-publish
            :disabled="selectedCommonRegulationSetVersionPreview?.lifecycleStatus !== 'DRAFT'"
            @click="openCommonRegulationPublishDialog"
          >
            发布规程
          </el-button>
          <el-button
            plain
            data-qa-regulation-common-word-import
            :loading="qaWordImportSubmitting"
            @click="openCommonQaWordImportDialog"
          >
            <Icon icon="ep:document" class="mr-4px" />
            解析
          </el-button>
          <el-button
            plain
            :disabled="!selectedCommonRegulationSet"
            data-qa-common-set-edit
            @click="openCommonRegulationSetDialog(selectedCommonRegulationSet)"
          >
            编辑规程套
          </el-button>
        </div>
      </div>
      <el-alert
        v-if="commonRegulationVersionOptionsLoadError"
        :title="commonRegulationVersionOptionsLoadError"
        type="error"
        :closable="false"
        show-icon
        class="mt-12px"
        data-qa-common-workspace-load-error
      />
    </ContentWrap>

    <el-dialog
      v-model="qaWordImportDialogVisible"
      :title="qaWordImportDialogTitle"
      width="620px"
      destroy-on-close
      data-qa-regulation-word-import-dialog
      :close-on-click-modal="!qaWordImportSubmitting"
      :close-on-press-escape="!qaWordImportSubmitting"
      :show-close="!qaWordImportSubmitting"
      @closed="resetQaWordImportDialog"
    >
      <el-form label-position="top" class="qa-regulation-page__word-import-form">
        <el-form-item label="QA 模板文件" required>
          <el-upload
            v-model:file-list="qaWordImportFileList"
            action="#"
            accept=".docx"
            drag
            :auto-upload="false"
            :disabled="qaWordImportSubmitting"
            :limit="1"
            :on-change="handleQaWordImportFileChange"
            :on-remove="handleQaWordImportFileRemove"
            :on-exceed="handleQaWordImportFileExceed"
            class="qa-regulation-page__word-import-upload"
            data-qa-regulation-word-import-file
          >
            <Icon icon="ep:upload-filled" class="qa-regulation-page__word-import-upload-icon" />
            <div class="el-upload__text">拖放文件或<em>选择文件</em></div>
            <template #tip>
              <div class="el-upload__tip">仅支持 .docx 文件</div>
            </template>
          </el-upload>
        </el-form-item>
        <el-form-item label="绑定项目" required>
          <el-select
            v-model="qaWordImportDccProjectCodeId"
            aria-label="QA 模板绑定 DCC 项目代码"
            clearable
            automatic-dropdown
            default-first-option
            filterable
            remote
            remote-show-suffix
            reserve-keyword
            :disabled="qaWordImportSubmitting"
            :loading="dccProjectCodeOptionsLoading"
            :remote-method="loadDccProjectCodeOptions"
            placeholder="请选择 DCC 项目代码"
            class="!w-100%"
            data-qa-regulation-word-import-project
            @visible-change="handleQaWordImportProjectVisibleChange"
          >
            <el-option
              v-for="project in dccProjectCodeOptions"
              :key="project.id"
              :label="formatDccProjectCodeOption(project)"
              :value="resolveDccProjectId(project.id)"
            >
              <span
                class="qa-regulation-page__project-option-label"
                :class="{ 'is-configured': isDccProjectCodeConfigured(project) }"
              >
                {{ formatDccProjectCodeOption(project) }}
              </span>
            </el-option>
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="qaWordImportSubmitting" @click="qaWordImportDialogVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="qaWordImportSubmitting"
          data-qa-regulation-word-import-confirm
          @click="submitQaWordImport"
        >
          {{ qaWordImportConfirmText }}
        </el-button>
      </template>
    </el-dialog>

    <template v-if="regulationWorkspaceTab === 'qa' && !selectedDccProjectCode">
      <ContentWrap>
        <el-card shadow="never" data-qa-regulation-qa-empty>
          <template #header>QA检验规程详情</template>
          <el-empty description="请选择 DCC 项目代码后查看 QA 检验规程" />
        </el-card>
      </ContentWrap>
    </template>

    <template v-if="regulationWorkspaceTab === 'common' || selectedDccProjectCode">
      <ContentWrap
        v-if="regulationWorkspaceTab === 'qa' && selectedDccProjectCode"
        class="qa-regulation-page__tabs-wrap"
      >
        <el-tabs
          v-model="qaActiveTab"
          @update:model-value="rememberPreference('config.qaTab', String($event))"
          class="qa-regulation-page__tabs qa-regulation-page__tabs--flat"
          data-qa-regulation-tabs
          data-qa-regulation-qa-detail-tabs
        >
          <el-tab-pane label="总览" name="overview" />
          <el-tab-pane label="检验项目" name="items" />
          <el-tab-pane label="关联" name="association" />
          <el-tab-pane label="检验范围" name="ranges" />
        </el-tabs>
        <details
          v-if="qaMissingFields.length && (qaRegulationDraft.lifecycleStatus === 'DRAFT' || qaContentDirty)"
          class="qa-regulation-page__missing" data-qa-regulation-missing-fields open
        >
          <summary>待补 {{ qaMissingFields.length }} 项。填好工序和项目的编码、名称后可保存草稿；补齐并发布前不能用于生产检验。</summary>
          <ul>
            <li v-for="issue in qaMissingFields" :key="`${issue.rowIndex}:${issue.field}`">
              <button type="button" @click="locateQaMissingField(issue.rowIndex)">{{ issue.detail }}</button>
            </li>
          </ul>
        </details>
      </ContentWrap>

      <ContentWrap v-if="regulationWorkspaceTab === 'common'" class="qa-regulation-page__tabs-wrap">
        <el-tabs
          v-model="commonRegulationActiveTab"
          @update:model-value="rememberPreference('config.commonTab', String($event))"
          class="qa-regulation-page__tabs qa-regulation-page__tabs--flat"
          data-qa-common-detail-tabs
        >
          <el-tab-pane label="已发布规程" name="published" />
          <el-tab-pane label="总览" name="overview" />
          <el-tab-pane label="检验项目" name="items" />
          <el-tab-pane label="版本记录" name="versions" />
        </el-tabs>
      </ContentWrap>

      <CommonRegulationLibrary
        v-if="regulationWorkspaceTab === 'common' && commonRegulationActiveTab === 'published'"
        @manage-sets="commonRegulationActiveTab = 'overview'"
      />

      <ContentWrap
        v-if="commonRegulationActiveTab !== 'published'"
        v-show="regulationWorkspaceTab === 'common'"
        v-loading="commonRegulationVersionOptionsLoading || commonRegulationSetLoading"
        data-qa-regulation-common-workspace
      >
        <div class="qa-regulation-page__common-panel" data-qa-regulation-common-panel>
          <section class="qa-regulation-page__common-set-workbench">
            <div v-show="commonRegulationActiveTab === 'overview'" data-qa-common-overview>
              <div class="qa-regulation-page__overview-stack">
                <el-card
                  shadow="never"
                  class="qa-regulation-page__overview-card"
                  data-qa-common-overview-actions
                >
                  <template #header>
                    <div class="qa-regulation-page__common-binding-head">
                      <div>
                        <strong>通用规程套信息</strong>
                      </div>
                      <el-tag
                        data-qa-common-overview-status
                        :type="
                          selectedCommonRegulationSet?.setStatus === 'ENABLED' ? 'success' : 'info'
                        "
                        effect="plain"
                      >
                        {{
                          selectedCommonRegulationSet
                            ? selectedCommonRegulationSet.setStatus === 'ENABLED'
                              ? '已启用'
                              : '已停用'
                            : '未选择规程套'
                        }}
                      </el-tag>
                    </div>
                  </template>
                  <div class="qa-regulation-page__common-actions !mt-0">
                    <el-button
                      type="primary"
                      plain
                      data-qa-common-set-create
                      @click="openCommonRegulationSetDialog()"
                    >
                      新增套
                    </el-button>
                    <el-button
                      plain
                      data-qa-common-overview-version-create
                      :disabled="!selectedCommonRegulationSet"
                      @click="
                        selectedCommonRegulationSet &&
                        openCommonRegulationSetVersionDialog(selectedCommonRegulationSet)
                      "
                    >
                      新增版本
                    </el-button>
                    <el-button
                      plain
                      data-qa-common-overview-edit
                      :disabled="!selectedCommonRegulationSet"
                      @click="openCommonRegulationSetDialog(selectedCommonRegulationSet)"
                    >
                      编辑规程套
                    </el-button>
                    <el-button
                      type="danger"
                      plain
                      data-qa-common-overview-delete
                      :disabled="!selectedCommonRegulationSet"
                      @click="
                        selectedCommonRegulationSet &&
                        deleteCommonRegulationSet(selectedCommonRegulationSet)
                      "
                    >
                      删除
                    </el-button>
                  </div>
                </el-card>

                <el-card
                  shadow="never"
                  class="qa-regulation-page__overview-card"
                  data-qa-common-overview-info
                >
                  <template #header>规程信息</template>
                  <el-empty
                    v-if="!selectedCommonRegulationSet"
                    description="请选择通用规程套；暂无规程套时，点击上方“新增套”，再新增版本并添加已发布的 Word 规程"
                    :image-size="72"
                  />
                  <el-form
                    v-else
                    class="qa-regulation-page__form qa-regulation-page__basic-form"
                    label-width="88px"
                  >
                    <div class="qa-regulation-page__basic-grid">
                      <el-form-item
                        label="套编号"
                        class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                      >
                        <el-input :model-value="selectedCommonRegulationSet.setCode" disabled />
                      </el-form-item>
                      <el-form-item
                        label="套名称"
                        class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                      >
                        <el-input :model-value="selectedCommonRegulationSet.setName" disabled />
                      </el-form-item>
                      <el-form-item
                        label="当前版本"
                        class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                      >
                        <el-input :model-value="commonRegulationOverviewVersionText" disabled />
                      </el-form-item>
                      <el-form-item
                        label="版本组成"
                        class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                      >
                        <el-input :model-value="commonRegulationOverviewDetailText" disabled />
                      </el-form-item>
                    </div>
                  </el-form>
                </el-card>
              </div>
            </div>

            <div
              v-show="commonRegulationActiveTab === 'versions'"
              class="qa-regulation-page__common-set-detail"
              data-qa-common-set-version-detail
              data-qa-common-versions
            >
              <el-empty
                v-if="!selectedCommonRegulationSet"
                description="请选择一个通用规程套后查看版本记录"
                :image-size="72"
              />
              <template v-else>
                <UnifiedListTemplate
                  table-key="mes.qa.commonRegulation.versions"
                  :rows="selectedCommonRegulationSet.versions || []"
                  class="unified-list-template--contained"
                  data-list-viewport="embedded"
                  :columns="listFilterColumns0"
                  :show-column-settings="false"
                  :column-filter-definitions="[
                    ...listColumnFilterDefinitions0,
                    ...allColumnDisplayFilters0
                  ]"
                >
                  <template #actions>
                    <el-button
                      type="primary"
                      plain
                      data-qa-common-set-version-create
                      @click="openCommonRegulationSetVersionDialog(selectedCommonRegulationSet)"
                    >
                      <Icon class="mr-5px" icon="ep:plus" />
                      新增套版本
                    </el-button>
                  </template>
                  <template #table="{ rows: standardRows }">
                    <el-table
                      :data="standardRows"
                      row-key="id"
                      border
                      stripe
                      highlight-current-row
                      :current-row-key="selectedCommonRegulationSetVersionPreviewId"
                      empty-text="该套暂无版本"
                      data-qa-common-set-version-table
                      @row-click="selectCommonRegulationSetVersion"
                    >
                      <el-table-column label="套版本" prop="versionNo" width="120">
                        <template #default="{ row }">
                          <div class="qa-regulation-page__common-set-version-cell">
                            <strong>{{ row.versionNo }}</strong>
                            <el-tag
                              v-if="
                                Number(row.id) ===
                                Number(selectedCommonRegulationSet.currentVersionId)
                              "
                              size="small"
                              type="success"
                              effect="plain"
                            >
                              当前
                            </el-tag>
                          </div>
                        </template>
                      </el-table-column>
                      <el-table-column label="状态" width="100" align="center">
                        <template #default="{ row }">
                          <el-tag
                            :type="resolveQaRegulationLifecycleStatusTagType(row.lifecycleStatus)"
                            effect="plain"
                          >
                            {{ resolveQaRegulationLifecycleStatusText(row.lifecycleStatus) }}
                          </el-tag>
                        </template>
                      </el-table-column>
                      <el-table-column
                        label="生效日期"
                        prop="effectiveDate"
                        width="130"
                        align="center"
                      />
                      <el-table-column label="成员数" width="100" align="center">
                        <template #default="{ row }">{{ row.members?.length || 0 }}</template>
                      </el-table-column>
                      <el-table-column label="包含规程" min-width="320" show-overflow-tooltip>
                        <template #default="{ row }">
                          {{
                            row.members?.map((member) => member.commonRegulationName).join('、') ||
                            '未配置'
                          }}
                        </template>
                      </el-table-column>
                      <el-table-column
                        label="操作"
                        width="160"
                        :fixed="isCommonRegulationSetWideViewport ? 'right' : false"
                        align="center"
                      >
                        <template #default="{ row }">
                          <el-button
                            link
                            type="primary"
                            :disabled="!canEditCommonSetVersion(row)"
                            @click.stop="
                              openCommonRegulationSetVersionDialog(selectedCommonRegulationSet, row)
                            "
                          >
                            编辑
                          </el-button>
                          <el-button
                            link
                            type="danger"
                            :disabled="!canEditCommonSetVersion(row)"
                            @click.stop="deleteCommonRegulationSetVersion(row)"
                          >
                            删除
                          </el-button>
                        </template>
                      </el-table-column>
                    </el-table>
                  </template>
                </UnifiedListTemplate>
              </template>
            </div>

            <div
              v-if="commonRegulationActiveTab === 'items'"
              class="qa-regulation-page__common-set-detail qa-regulation-page__common-set-detail--items"
              data-qa-common-set-member-detail
              data-qa-common-items
            >
              <el-empty
                v-if="!selectedCommonRegulationSetVersionPreview"
                description="请选择通用规程套和版本后查看检验项目"
                :image-size="72"
              />
              <template v-else>
                <div class="qa-regulation-page__common-items-parameter-block">
                  <div class="qa-regulation-page__card-head">
                    <div class="qa-regulation-page__common-set-detail-title">
                      <strong>工序检验方法与抽样方案</strong>
                      <span class="qa-regulation-page__common-set-summary">
                        {{ commonRegulationItemsSummaryText }}
                      </span>
                    </div>
                    <div class="qa-regulation-page__card-actions">
                      <UserTableColumnSettings
                        :columns="qaItemsColumns"
                        :saving="qaItemsColumnSaving"
                        :show-reset="false"
                        @change="saveQaItemsColumnConfig"
                      />
                      <el-button
                        plain
                        data-qa-common-set-document-maintain
                        :disabled="
                          !selectedCommonRegulationSet ||
                          !canEditCommonSetVersion(selectedCommonRegulationSetVersionPreview)
                        "
                        @click="openSelectedCommonRegulationSetVersionDialog"
                      >
                        维护文档组成
                      </el-button>
                      <el-button
                        type="primary"
                        plain
                        data-qa-common-items-save-version
                        :loading="commonRegulationItemsSaving"
                        :disabled="!selectedCommonRegulationSetVersionPreview"
                        @click="saveCommonRegulationItemsVersion"
                      >
                        保存并升版
                      </el-button>
                    </div>
                  </div>
                  <div
                    class="qa-regulation-page__common-items-parameter-chips"
                    data-qa-common-items-parameters
                  >
                    <el-tag effect="plain">
                      {{ selectedCommonRegulationSetVersionPreview.versionNo }}
                    </el-tag>
                    <el-tag
                      :type="
                        resolveQaRegulationLifecycleStatusTagType(
                          selectedCommonRegulationSetVersionPreview.lifecycleStatus
                        )
                      "
                      effect="plain"
                    >
                      {{
                        resolveQaRegulationLifecycleStatusText(
                          selectedCommonRegulationSetVersionPreview.lifecycleStatus
                        )
                      }}
                    </el-tag>
                    <el-tag effect="plain">
                      {{ selectedCommonRegulationSetVersionDocuments.length }} 份 Word 规程
                    </el-tag>
                    <el-tag effect="plain">{{ commonRegulationItems.length }} 个检验项目</el-tag>
                  </div>
                </div>

                <el-form label-position="top">
                  <el-form-item
                    v-for="member in commonRegulationMembersWithoutFinal"
                    :key="member.commonRegulationVersionId"
                    :label="`${member.commonRegulationName}末检不适用依据`"
                    required
                  >
                    <el-input
                      v-model="commonMemberFinalInspectionReasons[member.commonRegulationVersionId]"
                      type="textarea"
                      :rows="2"
                      :disabled="commonRegulationItemsSaving"
                      placeholder="请填写原规程未设置末检的依据"
                    />
                  </el-form-item>
                </el-form>

                <UnifiedListTemplate
                  single-line-toolbar
                  table-key="mes.qa.common-regulation.items.processMethods.v1"
                  :query-model="commonRegulationItemsQuery"
                  :filter-definitions="qaEmptyFilterDefinitions"
                  :show-quick-filter="false"
                  :quick-filter-state="qaEmptyQuickFilterState"
                  :selected-filter-definition="qaEmptySelectedFilterDefinition"
                  :operator-options="qaEmptyOperatorOptions"
                  :columns="qaItemsColumns"
                  :column-saving="qaItemsColumnSaving"
                  :show-column-settings="false"
                  :show-query-form="true"
                  :total="commonRegulationItems.length"
                  v-model:page="commonRegulationItemsQuery.pageNo"
                  v-model:limit="commonRegulationItemsQuery.pageSize"
                  @column-change="saveQaItemsColumnConfig"
                  @column-reset="resetQaItemsColumnConfig"
                  :filter-rows="commonRegulationItems"
                  :column-filter-definitions="listColumnFilterDefinitions1"
                >
                  <template
                    #table="{
                      resolveRows,
                      sortColumnAttrs,
                      handleSortChange: handleTemplateSortChange
                    }"
                  >
                    <el-table
                      stripe
                      :data="resolveRows(pagedCommonRegulationItems)"
                      row-key="rowKey"
                      border
                      size="small"
                      data-qa-common-items-table
                      data-user-table-column-explicit
                      data-user-table-key="mes.qa.common-regulation.items.processMethods.v1"
                      :empty-text="commonRegulationItemsEmptyText"
                      @header-dragend="handleQaItemsHeaderDragend"
                      @sort-change="handleTemplateSortChange"
                    >
                      <el-table-column
                        v-if="isQaItemsColumnVisible('qaProcessName')"
                        label="工序"
                        prop="qaProcessName"
                        :min-width="getQaItemsColumnMinWidthString('qaProcessName', 170)"
                        v-bind="sortColumnAttrs('qaProcessName')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.processName"
                            class="qa-regulation-page__process-name"
                            :disabled="commonRegulationItemsSaving"
                          />
                          <el-switch
:model-value="row.finalInspectionEnabled" active-text="末检"
                            :aria-label="`${row.processName}需要末检`" :disabled="commonRegulationItemsSaving"
                            @change="setProcessFinalInspection(row, Boolean($event), true)" />
                          <el-input-number
v-if="row.finalInspectionEnabled" :model-value="row.finalInspectionQuantity"
                            :aria-label="`${row.processName}末检数量`" :min="1" :precision="0" placeholder="末检数量"
                            :disabled="commonRegulationItemsSaving" @change="setProcessFinalQuantity(row, $event, true)" />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('qaProcessCode')"
                        label="QA工序编码"
                        prop="qaProcessCode"
                        :min-width="getQaItemsColumnMinWidthString('qaProcessCode', 150)"
                        v-bind="sortColumnAttrs('qaProcessCode')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.processCode"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('itemCode')"
                        label="检验项目编码"
                        prop="itemCode"
                        :width="getQaItemsColumnWidthString('itemCode', 130)"
                        v-bind="sortColumnAttrs('itemCode')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.itemCode"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('itemName')"
                        label="检验项目"
                        prop="itemName"
                        :min-width="getQaItemsColumnMinWidthString('itemName', 170)"
                        v-bind="sortColumnAttrs('itemName')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.itemName"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('applicableTypes')"
                        label="适用检验类型"
                        prop="applicableTypes"
                        :min-width="getQaItemsColumnMinWidthString('applicableTypes', 210)"
                        v-bind="sortColumnAttrs('applicableTypes')"
                      >
                        <template #default="{ row }">
                          <div
                            class="qa-regulation-page__applicable-types"
                            data-qa-common-applicable-types
                          >
                            <el-tag
                              v-for="inspectionType in resolveCommonItemApplicableTypes(row)"
                              :key="inspectionType"
                              size="small"
                              effect="plain"
                            >
                              {{ resolveQaInspectionTypeLabel(inspectionType) }}
                            </el-tag>
                          </div>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('firstInspection')"
                        label="首检"
                        prop="firstInspection"
                        :min-width="getQaItemsColumnMinWidthString('firstInspection', 220)"
                      >
                        <template #default="{ row }">
                          <div
                            class="qa-regulation-page__item-inspection-rule"
                            data-qa-common-first-inspection
                          >
                            <el-switch
                              v-model="row.firstInspectionEnabled"
                              active-text="启用"
                              inactive-text="不启用"
                              :disabled="commonRegulationItemsSaving"
                              @change="handleQaFirstInspectionEnabledChange(row)"
                            />
                            <div
                              v-if="row.firstInspectionEnabled"
                              class="qa-regulation-page__inspection-value"
                            >
                              <el-input-number
                                v-model="row.firstInspectionQuantity"
                                aria-label="首检固定数量"
                                :min="1"
                                :step="1"
                                :precision="0"
                                controls-position="right"
                                :disabled="commonRegulationItemsSaving"
                              />
                              <span>支</span>
                            </div>
                          </div>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('patrolInspection')"
                        label="巡检"
                        prop="patrolInspection"
                        :min-width="getQaItemsColumnMinWidthString('patrolInspection', 240)"
                      >
                        <template #default="{ row }">
                          <div
                            class="qa-regulation-page__item-inspection-rule"
                            data-qa-common-patrol-inspection
                          >
                            <el-switch
                              v-model="row.patrolInspectionEnabled"
                              active-text="启用"
                              inactive-text="不启用"
                              :disabled="commonRegulationItemsSaving"
                              @change="handleQaPatrolInspectionEnabledChange(row)"
                            />
                            <div
                              v-if="row.patrolInspectionEnabled"
                              class="qa-regulation-page__inspection-value"
                            >

                              <SamplingRuleEditor v-model:inspection-level="row.inspectionLevel" v-model:aql="row.aql" :disabled="commonRegulationItemsSaving" />

                            </div>
                          </div>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('standardText')"
                        label="接受标准"
                        prop="standardText"
                        :min-width="getQaItemsColumnMinWidthString('standardText', 280)"
                        v-bind="sortColumnAttrs('standardText')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.standardText"
                            type="textarea"
                            :autosize="{ minRows: 2, maxRows: 4 }"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('inspectionMethod')"
                        label="检验方法"
                        prop="inspectionMethod"
                        :min-width="getQaItemsColumnMinWidthString('inspectionMethod', 240)"
                        v-bind="sortColumnAttrs('inspectionMethod')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.inspectionMethod"
                            type="textarea"
                            :autosize="{ minRows: 2, maxRows: 4 }"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('inspectionTool')"
                        label="检验器具及设备"
                        prop="inspectionTool"
                        :min-width="getQaItemsColumnMinWidthString('inspectionTool', 170)"
                        v-bind="sortColumnAttrs('inspectionTool')"
                      >
                        <template #default="{ row }">
                          <div
                            class="qa-regulation-page__inspection-tool-cell"
                            data-qa-common-item-equipment
                          >
                            <el-input
                              v-model="row.inspectionTool"
                              type="textarea"
                              :autosize="{ minRows: 2, maxRows: 4 }"
                              :disabled="commonRegulationItemsSaving"
                            />
                            <template v-if="needsEquipment(row)">
                              <div
                                v-for="(equipment, equipmentIndex) in row.equipmentOptions"
                                :key="`${row.rowKey}-${equipment.equipmentId || equipmentIndex}`"
                                class="qa-regulation-page__equipment-binding"
                              >
                                <el-select
                                  v-model="equipment.equipmentId"
                                  filterable
                                  :loading="qaMachineryOptionsLoading"
                                  :disabled="
                                    commonRegulationItemsSaving ||
                                    qaMachineryOptionsLoading ||
                                    qaMachineryOptions.length === 0
                                  "
                                  placeholder="选择设备台账"
                                  class="qa-regulation-page__equipment-select"
                                  :aria-label="`${row.itemName || '检验项目'}检验设备`"
                                  @change="
                                    handleCommonRegulationItemEquipmentChange(
                                      row,
                                      equipmentIndex,
                                      $event
                                    )
                                  "
                                >
                                  <el-option
                                    v-for="machinery in getAvailableQaMachinery(row, equipmentIndex)"
                                    :key="machinery.id"
                                    :label="formatQaMachineryLabel(machinery)"
                                    :value="machinery.id"
                                  />
                                </el-select>
                                <span class="qa-regulation-page__equipment-number">
                                  编号：{{ equipment.equipmentNumber || '待选择' }}
                                </span>
                                <el-button
                                  text
                                  type="danger"
                                  :disabled="commonRegulationItemsSaving"
                                  :aria-label="`删除${row.itemName || '检验项目'}的检验设备`"
                                  title="删除检验设备"
                                  @click="removeCommonRegulationItemEquipment(row, equipmentIndex)"
                                >
                                  <Icon icon="ep:delete" />
                                </el-button>
                              </div>
                              <el-button
                                link
                                type="primary"
                                :disabled="
                                  commonRegulationItemsSaving ||
                                  qaMachineryOptionsLoading ||
                                  qaMachineryOptions.length === 0
                                "
                                data-qa-common-item-equipment-add
                                @click="addCommonRegulationItemEquipment(row)"
                              >
                                <Icon icon="ep:plus" class="mr-4px" />
                                新增设备
                              </el-button>
                              <template v-if="!row.equipmentOptions.length && needsEquipment(row)">
                                <el-input
                                  v-model="row.equipmentUnboundReason"
                                  type="textarea"
                                  aria-label="器具未绑定原因"
                                  placeholder="确认器具暂未绑定：请填写具体原因"
                                  :disabled="commonRegulationItemsSaving"
                                />
                                <p>{{ EQUIPMENT_UNBOUND_NOTICE }}</p>
                              </template>
                              <span
                                v-if="qaMachineryOptionsLoadError"
                                class="qa-regulation-page__equipment-error"
                              >
                                {{ qaMachineryOptionsLoadError }}
                              </span>
                            </template>
                          </div>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('samplingPlan')"
                        label="原抽样方案"
                        prop="samplingPlan"
                        :min-width="getQaItemsColumnMinWidthString('samplingPlan', 240)"
                        v-bind="sortColumnAttrs('samplingPlan')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.samplingPlanText"
                            type="textarea"
                            aria-label="原抽样方案"
                            :autosize="{ minRows: 2, maxRows: 6 }"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('resultType')"
                        label="结果类型"
                        prop="resultType"
                        :width="getQaItemsColumnWidthString('resultType', 130)"
                        v-bind="sortColumnAttrs('resultType')"
                      >
                        <template #default="{ row }">
                          <el-select
                            v-model="row.resultType"
                            :disabled="commonRegulationItemsSaving"
                          >
                            <el-option label="合格/不合格" value="BOOLEAN" />
                            <el-option label="数值" value="NUMERIC" />
                            <el-option label="文本" value="TEXT" />
                          </el-select>
                          <template v-if="row.resultType === 'NUMERIC'">
                            <label>
                              <span>单位</span>
                              <el-input
                                v-model="row.standardUnit"
                                aria-label="数值单位"
                                :disabled="commonRegulationItemsSaving"
                              />
                            </label>
                            <label>
                              <span>小数位数</span>
                              <el-input-number
                                v-model="row.standardPrecision"
                                aria-label="数值精度"
                                :min="0"
                                :max="8"
                                :precision="0"
                                :controls="false"
                                :disabled="commonRegulationItemsSaving"
                              />
                            </label>
                          </template>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('sourceOriginalExcerpt')"
                        label="原文依据"
                        prop="sourceOriginalExcerpt"
                        :min-width="getQaItemsColumnMinWidthString('sourceOriginalExcerpt', 420)"
                        v-bind="sortColumnAttrs('sourceOriginalExcerpt')"
                      >
                        <template #default="{ row }">
                          <div class="qa-regulation-page__source" data-qa-common-original-excerpt>
                            <div class="qa-regulation-page__source-meta">
                              <el-tag size="small" type="info" effect="plain">
                                PDF 第 {{ row.sourceOriginalPage || '未记录' }} 页
                              </el-tag>
                              <span>{{ row.sourceOriginalItem || row.sourceDocumentTitle }}</span>
                            </div>
                            <div class="qa-regulation-page__source-label">接受标准原文</div>
                            <div class="qa-regulation-page__source-text">
                              {{ row.sourceOriginalExcerpt || '该通用规程未记录原文摘录。' }}
                            </div>
                            <template v-if="row.sourceOriginalMethod">
                              <div class="qa-regulation-page__source-label">检验方法原文</div>
                              <div class="qa-regulation-page__source-text">
                                {{ row.sourceOriginalMethod }}
                              </div>
                            </template>
                          </div>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('lowerLimit')"
                        label="下限"
                        prop="lowerLimit"
                        :width="getQaItemsColumnWidthString('lowerLimit', 120)"
                        v-bind="sortColumnAttrs('lowerLimit')"
                      >
                        <template #default="{ row }">
                          <el-input-number
                            v-model="row.lowerLimit"
                            :disabled="row.resultType !== 'NUMERIC' || commonRegulationItemsSaving"
                            :controls="false"
                            class="!w-100%"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('upperLimit')"
                        label="上限"
                        prop="upperLimit"
                        :width="getQaItemsColumnWidthString('upperLimit', 120)"
                        v-bind="sortColumnAttrs('upperLimit')"
                      >
                        <template #default="{ row }">
                          <el-input-number
                            v-model="row.upperLimit"
                            :disabled="row.resultType !== 'NUMERIC' || commonRegulationItemsSaving"
                            :controls="false"
                            class="!w-100%"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('critical')"
                        label="关键项"
                        prop="critical"
                        :width="getQaItemsColumnWidthString('critical', 100)"
                        v-bind="sortColumnAttrs('critical')"
                      >
                        <template #default="{ row }">
                          <el-checkbox
                            v-model="row.critical"
                            :disabled="commonRegulationItemsSaving"
                          >
                            关键
                          </el-checkbox>
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('failureRule')"
                        label="失败规则"
                        prop="failureRule"
                        :min-width="getQaItemsColumnMinWidthString('failureRule', 220)"
                        v-bind="sortColumnAttrs('failureRule')"
                      >
                        <template #default="{ row }">
                          <el-input
                            v-model="row.failureRule"
                            :disabled="commonRegulationItemsSaving"
                          />
                        </template>
                      </el-table-column>
                      <el-table-column
                        v-if="isQaItemsColumnVisible('sourceNote')"
                        label="来源说明"
                        prop="sourceNote"
                        :min-width="getQaItemsColumnMinWidthString('sourceNote', 200)"
                        v-bind="sortColumnAttrs('sourceNote')"
                        show-overflow-tooltip
                      />
                      <el-table-column
                        v-if="isQaItemsColumnVisible('actions')"
                        label="操作"
                        prop="actions"
                        :width="getQaItemsColumnWidthString('actions', 90)"
                        fixed="right"
                      >
                        <template #default="{ row }">
                          <el-button
                            link
                            type="danger"
                            :disabled="commonRegulationItemsSaving"
                            @click="removeCommonRegulationItemByRow(row)"
                          >
                            删除
                          </el-button>
                        </template>
                      </el-table-column>
                    </el-table>
                  </template>
                </UnifiedListTemplate>
              </template>
            </div>
          </section>
        </div>
      </ContentWrap>

      <ContentWrap
        v-show="
          regulationWorkspaceTab === 'qa' && selectedDccProjectCode && qaActiveTab === 'association'
        "
        v-loading="qaCurrentConfigurationLoading"
      >
        <el-form class="qa-regulation-page__overview-stack" :disabled="qaHistoryReadonly" @submit.prevent>
          <el-card
            shadow="never"
            class="qa-regulation-page__overview-card qa-regulation-page__common-binding-card"
            data-qa-regulation-common-binding-control
          >
            <el-alert
              v-if="commonRegulationBindingLoadError || commonRegulationVersionOptionsLoadError"
              class="qa-regulation-page__common-alert"
              :title="commonRegulationBindingLoadError || commonRegulationVersionOptionsLoadError"
              type="error"
              :closable="false"
              show-icon
            />
            <el-table
              :data="commonRegulationBindingRows"
              row-key="rowKey"
              border
              empty-text="暂无关联，点击下方新增"
              data-qa-regulation-common-binding-list
            >
              <el-table-column type="index" label="序号" width="65" />
              <el-table-column label="通用规程" min-width="360">
                <template #default="{ row, $index }">
                  <el-select
                    v-model="row.commonRegulationVersionId"
                    class="!w-100%"
                    filterable
                    :loading="commonRegulationVersionOptionsLoading"
                    :disabled="
                      !canEditCommonRegulationBindings ||
                      qaRegulationPublishing ||
                      qaRegulationSaving ||
                      qaCurrentConfigurationLoading ||
                      commonRegulationBindingLoading
                    "
                    placeholder="请选择已发布通用规程"
                    :aria-label="`通用规程 ${$index + 1}`"
                    data-qa-regulation-common-binding-version-select
                    @change="(value) => changeCommonRegulationBindingRow(row, value)"
                  >
                    <el-option
                      v-if="
                        row.commonRegulationVersionId &&
                        !commonRegulationVersionOptions.some(
                          (option) =>
                            option.commonRegulationVersionId === row.commonRegulationVersionId
                        )
                      "
                      :label="
                        [row.commonRegulationName, row.commonRegulationCode, row.versionNo].join(
                          ' / '
                        )
                      "
                      :value="row.commonRegulationVersionId"
                      disabled
                    />
                    <el-option
                      v-for="option in commonRegulationVersionOptions"
                      :key="option.commonRegulationVersionId"
                      :label="formatCommonRegulationVersionOption(option)"
                      :value="option.commonRegulationVersionId"
                      :disabled="
                        commonRegulationBindingRows.some(
                          (other) =>
                            other.rowKey !== row.rowKey &&
                            other.commonRegulationId === option.commonRegulationId
                        )
                      "
                    />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column prop="commonRegulationCode" label="规程编号" min-width="150" />
              <el-table-column prop="versionNo" label="版本" width="90" />
              <el-table-column label="操作" width="90">
                <template #default="{ row }">
                  <el-button
                    link
                    type="danger"
                    :disabled="
                      !canEditCommonRegulationBindings ||
                      qaRegulationPublishing ||
                      qaRegulationSaving ||
                      qaCurrentConfigurationLoading ||
                      commonRegulationBindingLoading
                    "
                    v-hasPermi="['mes:qc-template:update']"
                    data-qa-regulation-common-binding-remove
                    @click="removeCommonRegulationBindingRow(row.rowKey)"
                    >删除</el-button
                  >
                </template>
              </el-table-column>
            </el-table>
            <div class="qa-regulation-page__common-actions">
              <el-button
                type="primary"
                size="large"
                class="qa-regulation-page__common-binding-add"
                :disabled="
                  !canEditCommonRegulationBindings ||
                  qaRegulationPublishing ||
                  qaRegulationSaving ||
                  qaCurrentConfigurationLoading ||
                  commonRegulationBindingLoading ||
                  !!commonRegulationBindingLoadError
                "
                v-hasPermi="['mes:qc-template:update']"
                data-qa-regulation-common-binding-add
                @click="addCommonRegulationBindingRow"
              >
                <Icon icon="ep:plus" class="mr-8px" />
                新增
              </el-button>
            </div>
          </el-card>
        </el-form>
      </ContentWrap>

      <ContentWrap
        v-if="regulationWorkspaceTab === 'qa' && selectedDccProjectCode && qaActiveTab === 'ranges'"
        v-loading="qaCurrentConfigurationLoading || commonRegulationBindingLoading"
      >
        <QaBatchRangeEditor
          v-model="qaRegulationDraft.batchRanges"
          :product-processes="groupQaRegulationItems"
          :common-version-ids="commonRegulationBindingRows.map(row => row.commonRegulationVersionId)"
          :readonly="qaHistoryReadonly || !canEditCommonRegulationBindings || qaRegulationPublishing || qaRegulationSaving"
        />
      </ContentWrap>

      <ContentWrap
        v-show="
          regulationWorkspaceTab === 'qa' && selectedDccProjectCode && qaActiveTab === 'overview'
        "
        v-loading="qaCurrentConfigurationLoading"
      >
        <div class="qa-regulation-page__overview-stack">
          <el-card
            shadow="never"
            class="qa-regulation-page__overview-card"
            data-qa-regulation-scope
          >
            <template #header>规程信息</template>
            <el-form
              :model="qaRegulationDraft"
              :disabled="qaHistoryReadonly"
              label-width="88px"
              class="qa-regulation-page__form qa-regulation-page__basic-form"
              data-qa-regulation-basic-form
            >
              <div class="qa-regulation-page__basic-grid">
                <el-form-item
                  label="规程编号"
                  class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                >
                  <el-input v-model="qaRegulationDraft.regulationCode" />
                </el-form-item>
                <el-form-item
                  label="规程名称"
                  class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                >
                  <el-input v-model="qaRegulationDraft.regulationName" />
                </el-form-item>
                <el-form-item
                  label="DCC 项目"
                  class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                >
                  <el-input :model-value="selectedDccProjectCodeLabel" disabled />
                </el-form-item>
                <el-form-item
                  v-if="!qaRegulationItems.some((item) => item.finalInspectionEnabled)"
                  label="末检不适用依据"
                  required
                  class="qa-regulation-page__basic-field qa-regulation-page__basic-field--full"
                >
                  <el-input
                    v-model="qaRegulationDraft.finalInspectionNotApplicableReason"
                    type="textarea"
                    :rows="2"
                    placeholder="请填写原规程中末检不适用的依据"
                  />
                </el-form-item>
              </div>
            </el-form>
          </el-card>
        </div>
      </ContentWrap>

      <ContentWrap
        v-show="
          regulationWorkspaceTab === 'qa' && selectedDccProjectCode && qaActiveTab === 'items'
        "
        v-loading="qaCurrentConfigurationLoading"
      >
        <el-card shadow="never" data-qa-regulation-items>
          <template #header>
            <div class="qa-regulation-page__card-head">
              <span>工序检验方法与抽样方案</span>
              <div class="qa-regulation-page__card-actions">
                <el-checkbox v-if="qaMissingFields.length || qaRevealRequiredColumns" v-model="qaRevealRequiredColumns">
                  展开必填列
                </el-checkbox>
                <UserTableColumnSettings
                  :columns="qaItemsColumns"
                  :saving="qaItemsColumnSaving"
                  :show-reset="false"
                  @change="saveQaItemsColumnConfig"
                />
                <el-button
                  v-if="selectedQaRegulationVersionStatus === 'DRAFT'"
                  v-hasPermi="['mes:qc-template:update']"
                  :disabled="!canAdjustQaOrder"
                  data-qa-regulation-adjust-order
                  @click="openQaOrderDialog"
                >
                  调整顺序
                </el-button>
                <el-button
                  type="primary"
                  plain
                  :disabled="qaHistoryReadonly || !selectedDccProjectCode"
                  @click="addQaRegulationItem"
                >
                  新增 QA 工序/检验项目
                </el-button>
              </div>
            </div>
          </template>
          <UnifiedListTemplate
            single-line-toolbar
            table-key="mes.qa.regulation.items.processMethods.v3"
            :query-model="qaItemsQuery"
            :filter-definitions="qaEmptyFilterDefinitions"
            :show-quick-filter="false"
            :quick-filter-state="qaEmptyQuickFilterState"
            :selected-filter-definition="qaEmptySelectedFilterDefinition"
            :operator-options="qaEmptyOperatorOptions"
            :columns="qaItemsColumns"
            :column-saving="qaItemsColumnSaving"
            :show-column-settings="false"
            :show-query-form="true"
            :total="qaRegulationItems.length"
            v-model:page="qaItemsQuery.pageNo"
            v-model:limit="qaItemsQuery.pageSize"
            @column-change="saveQaItemsColumnConfig"
            @column-reset="resetQaItemsColumnConfig"
            :filter-rows="qaRegulationItems"
            :column-filter-definitions="listColumnFilterDefinitions2"
          >
            <template
              #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }"
            >
              <el-form :disabled="qaHistoryReadonly" @submit.prevent>
              <el-table
                stripe
                :data="resolveRows(pagedQaRegulationItems)"
                border
                size="small"
                data-user-table-column-explicit
                data-user-table-key="mes.qa.regulation.items.processMethods.v3"
                :empty-text="qaRegulationItemsEmptyText"
                @header-dragend="handleQaItemsHeaderDragend"
                @sort-change="handleTemplateSortChange"
              >
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('qaProcessName')"
                  label="工序"
                  prop="qaProcessName"
                  :min-width="getQaItemsColumnMinWidthString('qaProcessName', 170)"
                  v-bind="sortColumnAttrs('qaProcessName')"
                >
                  <template #default="{ row }">
                    <el-input
                      v-model="row.processName"
                      class="qa-regulation-page__process-name"
                      placeholder="请输入 QA 工序名称"
                    />
                    <el-switch
:model-value="row.finalInspectionEnabled" active-text="末检"
                      :aria-label="`${row.processName}需要末检`"
                      @change="setProcessFinalInspection(row, Boolean($event))" />
                    <el-input-number
v-if="row.finalInspectionEnabled" :model-value="row.finalInspectionQuantity"
                      :aria-label="`${row.processName}末检数量`" :min="1" :precision="0" placeholder="末检数量"
                      @change="setProcessFinalQuantity(row, $event)" />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('qaProcessCode')"
                  label="QA工序编码"
                  prop="qaProcessCode"
                  :min-width="getQaItemsColumnMinWidthString('qaProcessCode', 150)"
                  v-bind="sortColumnAttrs('qaProcessCode')"
                >
                  <template #default="{ row }">
                    <el-input v-model="row.processCode" placeholder="请输入 QA 工序编码" />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('itemCode')"
                  label="检验项目编码"
                  prop="itemCode"
                  :width="getQaItemsColumnWidthString('itemCode', 130)"
                  v-bind="sortColumnAttrs('itemCode')"
                >
                  <template #default="{ row }">
                    <el-input v-model="row.itemCode" />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('itemName')"
                  label="检验项目"
                  prop="itemName"
                  :min-width="getQaItemsColumnMinWidthString('itemName', 170)"
                  v-bind="sortColumnAttrs('itemName')"
                >
                  <template #default="{ row }">
                    <el-input v-model="row.itemName" />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isQaItemsColumnVisible('applicableTypes')"
                  label="适用检验类型"
                  prop="applicableTypes"
                  :min-width="getQaItemsColumnMinWidthString('applicableTypes', 210)"
                  v-bind="sortColumnAttrs('applicableTypes')"
                >
                  <template #default="{ row }">
                    <div
                      class="qa-regulation-page__applicable-types"
                      data-qa-regulation-applicable-types
                    >
                      <el-tag
                        v-for="inspectionType in resolveQaItemApplicableTypes(row)"
                        :key="inspectionType"
                        size="small"
                        effect="plain"
                      >
                        {{ resolveQaInspectionTypeLabel(inspectionType) }}
                      </el-tag>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('firstInspection')"
                  label="首检"
                  prop="firstInspection"
                  :min-width="getQaItemsColumnMinWidthString('firstInspection', 220)"
                >
                  <template #default="{ row }">
                    <div
                      class="qa-regulation-page__item-inspection-rule"
                      data-qa-regulation-first-inspection
                    >
                      <el-switch
                        v-model="row.firstInspectionEnabled"
                        active-text="启用"
                        inactive-text="不启用"
                        @change="handleQaFirstInspectionEnabledChange(row)"
                      />
                      <div
                        v-if="row.firstInspectionEnabled"
                        class="qa-regulation-page__inspection-value"
                      >
                        <el-input-number
                          v-model="row.firstInspectionQuantity"
                          aria-label="首检固定数量"
                          :min="1"
                          :step="1"
                          :precision="0"
                          controls-position="right"
                        />
                        <span>支</span>
                      </div>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('patrolInspection')"
                  label="巡检"
                  prop="patrolInspection"
                  :min-width="getQaItemsColumnMinWidthString('patrolInspection', 240)"
                >
                  <template #default="{ row }">
                    <div
                      class="qa-regulation-page__item-inspection-rule"
                      data-qa-regulation-patrol-inspection
                    >
                      <el-switch
                        v-model="row.patrolInspectionEnabled"
                        active-text="启用"
                        inactive-text="不启用"
                        @change="handleQaPatrolInspectionEnabledChange(row)"
                      />
                      <div
                        v-if="row.patrolInspectionEnabled"
                        class="qa-regulation-page__inspection-value"
                      >

                        <SamplingRuleEditor v-model:inspection-level="row.inspectionLevel" v-model:aql="row.aql" />

                      </div>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('standardText')"
                  label="接受标准"
                  prop="standardText"
                  :min-width="getQaItemsColumnMinWidthString('standardText', 280)"
                  v-bind="sortColumnAttrs('standardText')"
                >
                  <template #default="{ row }">
                    <el-input
                      v-model="row.standardText"
                      type="textarea"
                      :autosize="{ minRows: 2, maxRows: 4 }"
                    />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('inspectionMethod')"
                  label="检验方法"
                  prop="inspectionMethod"
                  :min-width="getQaItemsColumnMinWidthString('inspectionMethod', 240)"
                  v-bind="sortColumnAttrs('inspectionMethod')"
                >
                  <template #default="{ row }">
                    <el-input
                      v-model="row.inspectionMethod"
                      type="textarea"
                      :autosize="{ minRows: 2, maxRows: 4 }"
                    />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('inspectionTool')"
                  label="检验器具及设备"
                  prop="inspectionTool"
                  :min-width="getQaItemsColumnMinWidthString('inspectionTool', 170)"
                  v-bind="sortColumnAttrs('inspectionTool')"
                >
                  <template #default="{ row }">
                    <div class="qa-regulation-page__inspection-tool-cell" data-qa-item-equipment>
                      <el-input
                        v-model="row.inspectionTool"
                        placeholder="检验器具及设备说明"
                        type="textarea"
                        :autosize="{ minRows: 2, maxRows: 4 }"
                      />
                      <template v-if="needsEquipment(row)">
                        <div
                          v-for="(equipment, equipmentIndex) in row.equipmentOptions"
                          :key="`${row.itemCode || row.itemSort}-${equipmentIndex}`"
                          class="qa-regulation-page__equipment-binding"
                        >
                          <el-select
                            :model-value="equipment.equipmentId"
                            filterable
                            :loading="qaMachineryOptionsLoading"
                            :disabled="
                              !canEditCommonRegulationBindings || qaRegulationSaving || qaRegulationPublishing || qaCurrentConfigurationLoading || (selectedQaRegulationVersionStatus !== 'DRAFT' && selectedQaRegulationVersionId !== qaCurrentPublishedVersion?.publishedVersionId) || qaMachineryOptionsLoading ||
                              qaEquipmentAutoSaving ||
                              qaMachineryOptions.length === 0
                            "
                            placeholder="选择设备台账"
                            class="qa-regulation-page__equipment-select"
                            :aria-label="`${row.itemName || '检验项目'}检验设备`"
                            @change="handleQaItemEquipmentChange(row, equipmentIndex, $event)"
                          >
                            <el-option
                              v-for="machinery in getAvailableQaMachinery(row, equipmentIndex)"
                              :key="machinery.id"
                              :label="formatQaMachineryLabel(machinery)"
                              :value="machinery.id"
                            />
                          </el-select>
                          <span class="qa-regulation-page__equipment-number">
                            编号：{{ equipment.equipmentNumber || '待选择' }}
                          </span>
                          <el-button
                            text
                            type="danger"
                            :aria-label="`删除${row.itemName || '检验项目'}的检验设备`"
                            title="删除检验设备"
                            :disabled="qaEquipmentAutoSaving || !canEditCommonRegulationBindings || qaRegulationSaving || qaRegulationPublishing || qaCurrentConfigurationLoading || (selectedQaRegulationVersionStatus !== 'DRAFT' && selectedQaRegulationVersionId !== qaCurrentPublishedVersion?.publishedVersionId)" @click="removeQaItemEquipment(row, equipmentIndex)"
                          >
                            <Icon icon="ep:delete" />
                          </el-button>
                        </div>
                        <el-button
                          link
                          type="primary"
                          :disabled="
                            !canEditCommonRegulationBindings || qaRegulationSaving || qaRegulationPublishing || qaCurrentConfigurationLoading || (selectedQaRegulationVersionStatus !== 'DRAFT' && selectedQaRegulationVersionId !== qaCurrentPublishedVersion?.publishedVersionId) || qaMachineryOptionsLoading ||
                            qaEquipmentAutoSaving ||
                            qaMachineryOptions.length === 0
                          "
                          data-qa-item-equipment-add
                          @click="addQaItemEquipment(row)"
                        >
                          <Icon icon="ep:plus" class="mr-4px" />
                          新增设备
                        </el-button>
                        <el-button
                          link
                          type="primary"
                          :disabled="
                            !qaEquipmentDirtyRows.has(row) || !canEditCommonRegulationBindings ||
                            qaRegulationSaving ||
                            qaRegulationPublishing ||
                            qaCurrentConfigurationLoading ||
                            (selectedQaRegulationVersionStatus !== 'DRAFT' &&
                              selectedQaRegulationVersionId !==
                                qaCurrentPublishedVersion?.publishedVersionId)
                          "
                          :loading="qaEquipmentAutoSaving"
                          @click="saveQaItemEquipment(row)"
                        >
                          {{
                            qaEquipmentDirtyRows.has(row)
                              ? '保存设备配置（未保存）'
                              : '保存设备配置（立即生效）'
                          }}
                        </el-button>
                        <el-button v-if="qaEquipmentDirtyRows.has(row)" link :disabled="qaEquipmentAutoSaving" @click="discardQaItemEquipment(row)">放弃设备修改</el-button>
                        <template
                          v-if="!row.equipmentOptions.length && needsEquipment(row)"
                        >
                          <el-input
                            v-model="row.equipmentUnboundReason"
                            type="textarea"
                            aria-label="器具未绑定原因"
                            placeholder="确认器具暂未绑定：请填写具体原因"
                            :disabled="qaEquipmentAutoSaving"
                          />
                          <p>{{ EQUIPMENT_UNBOUND_NOTICE }}</p>
                        </template>
                        <span
                          v-if="qaMachineryOptionsLoadError"
                          class="qa-regulation-page__equipment-error"
                        >
                          {{ qaMachineryOptionsLoadError }}
                        </span>
                        <span
                          v-if="qaEquipmentBindingLoadError"
                          class="qa-regulation-page__equipment-error"
                        >
                          {{ qaEquipmentBindingLoadError }}
                        </span>
                      </template>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('samplingPlan')"
                  label="原抽样方案"
                  prop="samplingPlan"
                  :min-width="getQaItemsColumnMinWidthString('samplingPlan', 240)"
                  v-bind="sortColumnAttrs('samplingPlan')"
                >
                  <template #default="{ row }">
                    <el-input
                      v-model="row.samplingPlanText"
                      type="textarea"
                      aria-label="原抽样方案"
                      :autosize="{ minRows: 2, maxRows: 6 }"
                    />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('resultType')"
                  label="结果类型"
                  prop="resultType"
                  :width="getQaItemsColumnWidthString('resultType', 130)"
                  v-bind="sortColumnAttrs('resultType')"
                >
                  <template #default="{ row }">
                    <el-select v-model="row.resultType">
                      <el-option label="合格/不合格" value="BOOLEAN" />
                      <el-option label="数值" value="NUMERIC" />
                      <el-option label="文本" value="TEXT" />
                    </el-select>
                    <template v-if="row.resultType === 'NUMERIC'">
                      <label>
                        <span>单位</span>
                        <el-input v-model="row.standardUnit" aria-label="数值单位" />
                      </label>
                      <label>
                        <span>小数位数</span>
                        <el-input-number
                          v-model="row.standardPrecision"
                          aria-label="数值精度"
                          :min="0"
                          :max="8"
                          :precision="0"
                          :controls="false"
                        />
                      </label>
                    </template>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isQaItemsColumnVisible('sourceOriginalExcerpt')"
                  label="原文依据"
                  prop="sourceOriginalExcerpt"
                  :min-width="getQaItemsColumnMinWidthString('sourceOriginalExcerpt', 420)"
                  v-bind="sortColumnAttrs('sourceOriginalExcerpt')"
                >
                  <template #default="{ row }">
                    <div class="qa-regulation-page__source" data-qa-regulation-original-excerpt>
                      <template v-if="canEditLoadedQaDraft">
                        <div class="qa-regulation-page__source-meta">
                          原文项目
                          <span v-if="row.sourceOriginalPage">PDF 第 {{ row.sourceOriginalPage }} 页</span>
                        </div>
                        <el-input
                          v-model="row.sourceOriginalItem"
                          aria-label="原文项目"
                          placeholder="原文工序 / 检验项目"
                        />
                        <div class="qa-regulation-page__source-label">接受标准原文</div>
                        <el-input
                          v-model="row.sourceOriginalExcerpt"
                          aria-label="接受标准原文"
                          placeholder="接受标准原文"
                          type="textarea"
                          :autosize="{ minRows: 2, maxRows: 5 }"
                        />
                        <div class="qa-regulation-page__source-label">检验方法原文</div>
                        <el-input
                          v-model="row.sourceOriginalMethod"
                          aria-label="检验方法原文"
                          placeholder="检验方法原文"
                          type="textarea"
                          :autosize="{ minRows: 2, maxRows: 5 }"
                        />
                        <div class="qa-regulation-page__source-label">请按受控规程填写，修改此项不影响检验要求。</div>
                      </template>
                      <template v-else>
                        <div class="qa-regulation-page__source-meta">
                          <el-tag size="small" type="info" effect="plain">
                            PDF 第 {{ row.sourceOriginalPage || '待补充' }} 页
                          </el-tag>
                          <span>{{ row.sourceOriginalItem || '待补充原文项目' }}</span>
                        </div>
                        <div class="qa-regulation-page__source-label">接受标准原文</div>
                        <div class="qa-regulation-page__source-text">
                          {{
                            row.sourceOriginalExcerpt ||
                            'QA 手工新增项目需补充对应 PDF/规程原文摘录。'
                          }}
                        </div>
                        <template v-if="row.sourceOriginalMethod">
                          <div class="qa-regulation-page__source-label">检验方法原文</div>
                          <div class="qa-regulation-page__source-text">
                            {{ row.sourceOriginalMethod }}
                          </div>
                        </template>
                      </template>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('lowerLimit')"
                  label="下限"
                  prop="lowerLimit"
                  :width="getQaItemsColumnWidthString('lowerLimit', 120)"
                  v-bind="sortColumnAttrs('lowerLimit')"
                >
                  <template #default="{ row }">
                    <el-input-number
                      v-model="row.lowerLimit"
                      :disabled="row.resultType !== 'NUMERIC'"
                      :controls="false"
                      class="!w-100%"
                    />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('upperLimit')"
                  label="上限"
                  prop="upperLimit"
                  :width="getQaItemsColumnWidthString('upperLimit', 120)"
                  v-bind="sortColumnAttrs('upperLimit')"
                >
                  <template #default="{ row }">
                    <el-input-number
                      v-model="row.upperLimit"
                      :disabled="row.resultType !== 'NUMERIC'"
                      :controls="false"
                      class="!w-100%"
                    />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="qaRevealRequiredColumns || isQaItemsColumnVisible('critical')"
                  label="关键项"
                  prop="critical"
                  :width="getQaItemsColumnWidthString('critical', 100)"
                  v-bind="sortColumnAttrs('critical')"
                >
                  <template #default="{ row }">
                    <el-select v-model="row.critical" aria-label="是否关键项" placeholder="请选择">
                      <el-option label="是" :value="true" />
                      <el-option label="否" :value="false" />
                    </el-select>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isQaItemsColumnVisible('failureRule')"
                  label="失败规则"
                  prop="failureRule"
                  :min-width="getQaItemsColumnMinWidthString('failureRule', 220)"
                  v-bind="sortColumnAttrs('failureRule')"
                >
                  <template #default="{ row }">
                    <el-input v-model="row.failureRule" />
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isQaItemsColumnVisible('sourceNote')"
                  label="来源说明"
                  prop="sourceNote"
                  :min-width="getQaItemsColumnMinWidthString('sourceNote', 200)"
                  v-bind="sortColumnAttrs('sourceNote')"
                />
                <el-table-column
                  v-if="isQaItemsColumnVisible('actions')"
                  label="操作"
                  prop="actions"
                  :width="getQaItemsColumnWidthString('actions', 90)"
                  fixed="right"
                >
                  <template #default="{ row }">
                    <el-button link type="danger" :disabled="qaEquipmentAutoSaving" @click="removeQaRegulationItemByRow(row)">
                      删除
                    </el-button>
                  </template>
                </el-table-column>
              </el-table>
              </el-form>
            </template>
          </UnifiedListTemplate>
        </el-card>
      </ContentWrap>
    </template>

    <el-dialog
      v-model="qaOrderVisible"
      title="调整工序和检验项目顺序"
      width="min(760px, 94vw)"
      top="6vh"
      destroy-on-close
      :close-on-click-modal="false"
      @closed="qaOrderGroups = []"
    >
      <p>调整范围包含全部工序，移动工序时会一起移动其检验项目。</p>
      <div class="qa-order-list">
        <section v-for="(group, index) in qaOrderGroups" :key="group.code">
          <div class="qa-order-row qa-order-row--process">
            <strong>{{ index + 1 }}. {{ group.name }}（{{ group.code }}）</strong>
            <el-button
              link type="primary" :disabled="index === 0"
              @click="moveQaOrderEntry(qaOrderGroups, index, -1)"
            >工序上移</el-button>
            <el-button
              link type="primary" :disabled="index === qaOrderGroups.length - 1"
              @click="moveQaOrderEntry(qaOrderGroups, index, 1)"
            >工序下移</el-button>
          </div>
          <div v-for="(item, i) in group.items" :key="i" class="qa-order-row">
            <span>{{ index + 1 }}.{{ i + 1 }} {{ item.itemName }}（{{ item.itemCode }}）</span>
            <el-button
              link type="primary" :disabled="i === 0"
              @click="moveQaOrderEntry(group.items, i, -1)"
            >项目上移</el-button>
            <el-button
              link type="primary" :disabled="i === group.items.length - 1"
              @click="moveQaOrderEntry(group.items, i, 1)"
            >项目下移</el-button>
          </div>
        </section>
      </div>
      <template #footer>
        <el-button @click="qaOrderVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!canAdjustQaOrder" @click="applyQaOrder">
          应用到草稿
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="commonRegulationSetDialogVisible"
      title="通用规程套"
      width="520px"
      destroy-on-close
      data-qa-common-set-dialog
    >
      <el-form label-position="top">
        <el-form-item label="套编号" required>
          <el-input
            v-model="commonRegulationSetForm.setCode"
            placeholder="例如：PKG-A"
            data-qa-common-set-code
          />
        </el-form-item>
        <el-form-item label="套名称" required>
          <el-input
            v-model="commonRegulationSetForm.setName"
            placeholder="例如：包装检验 A 套"
            data-qa-common-set-name
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="commonRegulationSetForm.setStatus" class="!w-100%">
            <el-option label="启用" value="ENABLED" />
            <el-option label="停用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="commonRegulationSetForm.remark" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          :disabled="commonRegulationSetSaving"
          @click="commonRegulationSetDialogVisible = false"
        >
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="commonRegulationSetSaving"
          data-qa-common-set-save
          @click="saveCommonRegulationSet"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="commonRegulationSetVersionDialogVisible"
      title="通用规程套版本 / 文档组成"
      width="860px"
      destroy-on-close
      data-qa-common-set-version-dialog
    >
      <el-form label-position="top">
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="套版本" required>
              <el-input
                v-model="commonRegulationSetVersionForm.versionNo"
                placeholder="例如：A、B、C 或 A/1"
                data-qa-common-set-version-no
              />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="状态">
              <el-select v-model="commonRegulationSetVersionForm.lifecycleStatus" class="!w-100%">
                <el-option label="草稿" value="DRAFT" />
                <el-option label="发布" value="PUBLISHED" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="生效日期">
              <el-date-picker
                v-model="commonRegulationSetVersionForm.effectiveDate"
                value-format="YYYY-MM-DD"
                type="date"
                class="!w-100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="文档组成" required>
          <el-table
            :data="commonRegulationSetVersionForm.members"
            row-key="sort"
            border
            data-qa-common-set-version-members
          >
            <el-table-column label="排序" width="90">
              <template #default="{ row }">
                <el-input-number
                  v-model="row.sort"
                  :min="0"
                  controls-position="right"
                  class="!w-100%"
                />
              </template>
            </el-table-column>
            <el-table-column label="包装阶段" width="150">
              <template #default="{ row }">
                <el-input v-model="row.memberRole" placeholder="初包装/大中包装/美联初包装" />
              </template>
            </el-table-column>
            <el-table-column label="Word 规程版本" min-width="300">
              <template #default="{ row }">
                <el-select
                  v-model="row.commonRegulationVersionId"
                  filterable
                  class="!w-100%"
                  placeholder="选择已导入并发布的 Word 规程版本"
                >
                  <el-option
                    v-for="option in commonRegulationVersionOptions"
                    :key="option.commonRegulationVersionId"
                    :label="formatCommonRegulationVersionOption(option)"
                    :value="option.commonRegulationVersionId"
                  />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="备注" min-width="160">
              <template #default="{ row }">
                <el-input v-model="row.remark" />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80">
              <template #default="{ $index }">
                <el-button
                  link
                  type="danger"
                  @click="removeCommonRegulationSetVersionMember($index)"
                >
                  移除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-form-item>
        <el-button plain @click="addCommonRegulationSetVersionMember">添加 Word 规程</el-button>
      </el-form>
      <template #footer>
        <el-button
          :disabled="commonRegulationSetSaving"
          @click="commonRegulationSetVersionDialogVisible = false"
        >
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="commonRegulationSetSaving"
          data-qa-common-set-version-save
          @click="saveCommonRegulationSetVersion"
        >
          保存套版本
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import VersionFileEditor from '../route/components/VersionFileEditor.vue'

import { preferredOption, readPreference, rememberPreference } from '@/hooks/web/useOperationPreferences'
import { toChineseErrorMessage } from '@/utils/errorMessage'

import { requireExactJavaLong } from '@/utils/exactJavaLong'
import SamplingRuleEditor from '@/views/mes/qc/template/SamplingRuleEditor.vue'
import { hasPermission } from '@/directives/permission/hasPermi'
import QaBatchRangeEditor from './QaBatchRangeEditor.vue'
import CommonRegulationLibrary from './CommonRegulationLibrary.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import { useTestMode } from '@/store/modules/testMode'

import { ElMessage, ElMessageBox } from 'element-plus'
import { EQUIPMENT_UNBOUND_NOTICE, needsEquipment } from '@/views/form-center/parser/simplePqc'
import type { UploadFile, UploadUserFile } from 'element-plus'
import { useClipboard, useMediaQuery } from '@vueuse/core'
import { useRoute, onBeforeRouteLeave } from 'vue-router'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import UserTableColumnSettings from '@/components/UserTableColumnSettings/index.vue'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import {
  type TableQuickFilterDefinition,
  type TableQuickFilterOperator
} from '@/hooks/web/useTableQuickFilter'
import {
  DCC_PROJECT_CODE_STATUS_ENABLE,
  getProjectCode,
  getProjectCodePage,
  type DccProjectCodeRespVO
} from '@/api/dcc/controlledFile/projectCodes'
import { DvMachineryApi, type DvMachineryVO } from '@/api/mes/dv/machinery'
import {
  QcTemplateApi,
  type PqcItemEquipmentConfigVO,
  type QaCommonRegulationBindingVO,
  type QaCommonRegulationSetItemsUpgradeItemReqVO,
  type QaCommonRegulationSetItemsUpgradeProcessReqVO,
  type QaCommonRegulationSetItemsUpgradeReqVO,
  type QaCommonRegulationSetMemberVO,
  type QaCommonRegulationSetSaveReqVO,
  type QaCommonRegulationSetVO,
  type QaCommonRegulationSetVersionOptionVO,
  type QaCommonRegulationSetVersionSaveReqVO,
  type QaCommonRegulationVersionOptionVO,
  type QaInspectionRegulationImportRespVO,
  type QaInspectionRegulationInspectionTypeRuleVO,
  type QaInspectionRegulationItemEquipmentVO,
  type QaInspectionRegulationItemVO,
  type QaInspectionRegulationOwnerModule,
  type QaBatchRange,
  type QaInspectionRegulationProcessVO,
  type QaInspectionRegulationPublishedVersionVO,
  type QaInspectionRegulationProjectStatusVO,
  type QaInspectionRegulationDraftItemVO,
  type QaInspectionRegulationDraftReqVO,
  type QaInspectionRegulationSaveReqVO,
  type QaInspectionRegulationVersionOptionVO
} from '@/api/mes/qc/template'
import {
  createQaItemInspectionState,
  resolveQaItemDisplayInspectionTypes,
  resolveQaItemInspectionPayload,
  type QaItemDisplayInspectionType,
  type QaItemInspectionState
} from './qaRegulationItemInspection'
import { qaRegulationMissingFields } from './qaRegulationMissingFields'

const testModeEnabled = useTestMode()

defineOptions({ name: 'MesProProcessPoolQaRegulation' })

type QaInspectionResultType = 'BOOLEAN' | 'NUMERIC' | 'TEXT'
type RegulationWorkspaceTabName = 'qa' | 'common'
type QaRegulationTabName = 'overview' | 'items' | 'association' | 'ranges'
type CommonRegulationTabName = 'overview' | 'items' | 'versions' | 'published'
type QaInspectionTypeValue = QaItemDisplayInspectionType

interface QaInspectionTypeRule {
  key: QaInspectionTypeValue
  inspectionType: 'FIRST' | 'PATROL' | 'FINAL'
  label: string
  roundLabel: string
  required: boolean
  fixedQuantity?: number
  notApplicableReason?: string
  taskRule: string
  releaseGate: string
}

interface QaRegulationItem extends QaItemInspectionState {
  equipmentUnboundReason?: string
  qaProcessId?: number
  processCode: string
  processName: string
  processSort: number
  itemSort: number
  itemCode: string
  itemName: string
  inspectionMethod: string
  inspectionTool: string
  equipmentRequired?: boolean
  samplingPlanText?: string
  resultType?: QaInspectionResultType
  standardText: string
  standardUnit?: string
  standardPrecision?: number
  lowerLimit?: number
  upperLimit?: number
  critical?: boolean
  failureRule: string
  sourceNote: string
  sourceOriginalPage?: number
  sourceOriginalItem?: string
  sourceOriginalExcerpt?: string
  sourceOriginalMethod?: string
  equipmentOptions: (Omit<QaInspectionRegulationItemEquipmentVO, 'equipmentId'> & {
    equipmentId?: number | string
  })[]
}

interface QaRegulationDraft {
  regulationFile?: import('@/api/mes/versionFile').VersionFile
  savedRegulationFileId?: string
  fileSourceVersionId?: number
  fileUploading?: boolean
  batchRanges: QaBatchRange[]
  draftRevision?: number
  loadedVersionNo?: string
  regulationId?: number
  dccProjectCodeId?: number | string
  regulationCode: string
  regulationName: string
  versionNo: string
  effectiveDate: string
  lifecycleStatus: string
  finalInspectionNotApplicableReason: string
}

interface QaLocalListQuery {
  pageNo: number
  pageSize: number
}

interface CommonRegulationSetDocumentView extends QaCommonRegulationSetMemberVO {
  documentKey: string
  documentIndex: number
  documentTitle: string
  sourceFileName: string
  processCount: number
  itemCount: number
}

interface CommonRegulationItem extends QaRegulationItem {
  resultType: QaInspectionResultType
  rowKey: string
  sourceNoteRaw: string
  sourceDocumentTitle: string
  sourceFileName: string
  memberRole: string
  commonDccProjectCodeId?: number
  commonRegulationId: number
  commonRegulationVersionId: number
  commonRegulationCode: string
  commonRegulationName: string
  commonVersionNo: string
  memberFinalInspectionApplicable: boolean
  memberFinalInspectionNotApplicableReason: string
  memberInspectionTypeRules: QaInspectionTypeRule[]
}

type ProductQaRegulationDraftReqVO = QaInspectionRegulationDraftReqVO & {
  ownerModule: 'MES_QA'
  dccProjectCodeId: number | string
}

const DCC_PROJECT_CODE_PAGE_SIZE = 200

const props = withDefaults(defineProps<{ workspace?: RegulationWorkspaceTabName }>(), {
  workspace: 'qa'
})
const regulationWorkspaceTab = computed(() => props.workspace)
const qaActiveTab = ref<QaRegulationTabName>(preferredOption('config.qaTab', ['overview', 'items', 'association', 'ranges'] as const, 'overview'))
const commonRegulationActiveTab = ref<CommonRegulationTabName>(preferredOption('config.commonTab', ['published', 'overview', 'items', 'versions'] as const, 'published'))
const qaItemsQuery = reactive<QaLocalListQuery>({ pageNo: 1, pageSize: 10 })
const commonRegulationItemsQuery = reactive<QaLocalListQuery>({ pageNo: 1, pageSize: 10 })
type CommonRegulationBindingRow = Partial<QaCommonRegulationVersionOptionVO> & { rowKey: number }
let commonRegulationBindingRowSerial = 0
const commonRegulationBindingRows = ref<CommonRegulationBindingRow[]>([])
const canEditCommonRegulationBindings = computed(() => hasPermission(['mes:qc-template:update']))
const currentCommonRegulationBinding = ref<QaCommonRegulationBindingVO>()
const commonRegulationVersionOptions = ref<QaCommonRegulationVersionOptionVO[]>([])
const commonRegulationSetVersionOptions = ref<QaCommonRegulationSetVersionOptionVO[]>([])
const commonRegulationSets = ref<QaCommonRegulationSetVO[]>([])
const selectedCommonRegulationSetId = ref<number>()
const selectedCommonRegulationSetVersionPreviewId = ref<number>()
const commonRegulationVersionOptionsLoading = ref(false)
const commonRegulationSetLoading = ref(false)
const commonRegulationVersionOptionsLoadError = ref('')
const commonRegulationBindingLoading = ref(false)
const commonRegulationSetSaving = ref(false)
const commonRegulationItemsSaving = ref(false)
const commonRegulationBindingLoadError = ref('')
const commonRegulationSetDialogVisible = ref(false)
const commonRegulationSetVersionDialogVisible = ref(false)
const commonRegulationSetForm = reactive<QaCommonRegulationSetSaveReqVO>({
  setCode: '',
  setName: '',
  setStatus: 'ENABLED',
  remark: ''
})
const commonRegulationSetVersionForm = reactive<QaCommonRegulationSetVersionSaveReqVO>({
  setId: 0,
  versionNo: '',
  lifecycleStatus: 'DRAFT',
  effectiveDate: '',
  remark: '',
  members: []
})
let commonRegulationBindingLoadSerial = 0
const qaEmptyQuickFilterState = reactive({})
const qaEmptyFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [])
const qaEmptySelectedFilterDefinition = computed<TableQuickFilterDefinition | undefined>(
  () => undefined
)
const qaEmptyOperatorOptions = computed<TableQuickFilterOperator[]>(() => [])

function paginateQaRows<T>(rows: readonly T[], query: QaLocalListQuery): T[] {
  const pageSize = Math.max(1, Number(query.pageSize) || 10)
  const pageNo = Math.max(1, Number(query.pageNo) || 1)
  return rows.slice((pageNo - 1) * pageSize, pageNo * pageSize)
}

const keepQaLocalPageInRange = (query: QaLocalListQuery, total: number) => {
  const maxPage = Math.max(1, Math.ceil(total / Math.max(1, Number(query.pageSize) || 10)))
  if (query.pageNo > maxPage) {
    query.pageNo = maxPage
  }
}

const qaItemsDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'qaProcessName', label: '工序', minWidth: 170 },
  { key: 'qaProcessCode', label: 'QA工序编码', minWidth: 150 },
  { key: 'itemName', label: '检验项目', minWidth: 170 },
  { key: 'standardText', label: '接受标准', minWidth: 280 },
  { key: 'inspectionMethod', label: '检验方法', minWidth: 240 },
  { key: 'inspectionTool', label: '检验器具及设备', minWidth: 170 },
  { key: 'samplingPlan', label: '原抽样方案', minWidth: 240, sortable: false },
  { key: 'itemCode', label: '检验项目编码', width: 130, visible: false },
  { key: 'applicableTypes', label: '适用检验类型', minWidth: 210 },
  { key: 'firstInspection', label: '首检', minWidth: 220, sortable: false },
  { key: 'patrolInspection', label: '巡检', minWidth: 240, sortable: false },
  { key: 'resultType', label: '结果类型', width: 130, visible: false },
  { key: 'sourceOriginalExcerpt', label: '原文依据', minWidth: 420, visible: false },
  { key: 'lowerLimit', label: '下限', width: 120, visible: false },
  { key: 'upperLimit', label: '上限', width: 120, visible: false },
  { key: 'critical', label: '关键项', width: 100, visible: false },
  { key: 'failureRule', label: '失败规则', minWidth: 220, visible: false },
  { key: 'sourceNote', label: '来源说明', minWidth: 200, visible: false },
  { key: 'actions', label: '操作', width: 90, hideable: false, business: false }
]

const {
  columns: qaItemsColumns,
  saving: qaItemsColumnSaving,
  isColumnVisible: isQaItemsColumnVisible,
  getColumnWidthString: getQaItemsColumnWidthString,
  getColumnMinWidthString: getQaItemsColumnMinWidthString,
  handleHeaderDragend: handleQaItemsHeaderDragend,
  saveConfig: saveQaItemsColumnConfig,
  resetConfig: resetQaItemsColumnConfig
} = useUserTableColumns('mes.qa.regulation.items.processMethods.v3', qaItemsDefaultColumns)

const createEmptyQaRegulationDraft = (): QaRegulationDraft => ({
  regulationFile: undefined,
  savedRegulationFileId: undefined,
  fileSourceVersionId: undefined,
  fileUploading: false,
  batchRanges: [],
  regulationId: undefined,
  dccProjectCodeId: undefined,
  regulationCode: '',
  regulationName: '',
  versionNo: '',
  effectiveDate: '',
  lifecycleStatus: 'DRAFT',
  finalInspectionNotApplicableReason: ''
})

const createEmptyQaInspectionTypeRules = (): QaInspectionTypeRule[] => [
  {
    key: 'FIRST',
    inspectionType: 'FIRST',
    label: '首检',
    roundLabel: '每个适用订单开始前',
    required: true,
    taskRule: '按发布规程固定数量生成首检任务',
    releaseGate: '缺少适用检验项目时不能发布'
  },
  {
    key: 'PATROL',
    inspectionType: 'PATROL',
    label: '巡检',
    roundLabel: '按实际创建次数编号',
    required: true,
    taskRule: '按订单批量与项目检验水平查询抽样矩阵生成任务',
    releaseGate: '缺少适用检验项目时不能发布'
  },
  {
    key: 'FINAL',
    inspectionType: 'FINAL',
    label: '末检',
    roundLabel: '订单结束前',
    required: false,
    notApplicableReason: '',
    taskRule: '启用末检时生成末检任务',
    releaseGate: '末检适用性必须明确'
  }
]

const qaRegulationDraft = reactive<QaRegulationDraft>(createEmptyQaRegulationDraft())
const qaInspectionTypeRules = reactive<QaInspectionTypeRule[]>(createEmptyQaInspectionTypeRules())
const qaRegulationItems = ref<QaRegulationItem[]>([])
const qaPublishedVersionNo = ref('')
const qaRegulationVersionOptions = ref<QaInspectionRegulationVersionOptionVO[]>([])
const selectedQaRegulationVersionId = ref<number>()
const loadedQaVersionId = ref<number>()
const qaRegulationVersionOptionsLoading = ref(false)
const qaRegulationVersionOptionsLoadError = ref('')
let qaRegulationVersionOptionsLoadSerial = 0
const qaRegulationSaving = ref(false)
const qaRegulationPublishing = ref(false)
const qaCurrentConfigurationLoading = ref(false)
const qaCurrentConfigurationLoadError = ref('')
const qaConfigurationExists = ref(false)
let qaCurrentConfigurationLoadSerial = 0

const qaWordImportDialogVisible = ref(false)
const qaWordImportSubmitting = ref(false)
const qaWordImportDccProjectCodeId = ref<number | string>()
const qaWordImportFile = ref<File>()
const qaWordImportFileList = ref<UploadUserFile[]>([])
const qaWordImportOwnerModule = ref<QaInspectionRegulationOwnerModule>('MES_QA')
const qaRegulationResetting = ref(false)

const dccProjectCodeOptions = ref<DccProjectCodeRespVO[]>([])
const dccProjectCodeOptionsLoading = ref(false)
const dccProjectCodeLoadError = ref('')
const selectedDccProjectCode = ref<DccProjectCodeRespVO>()
const qaMachineryOptions = ref<DvMachineryVO[]>([])
const qaMachineryOptionsLoading = ref(false)
const qaMachineryOptionsLoadError = ref('')
const qaEquipmentBindingLoadError = ref('')
const qaEquipmentAutoSaving = ref(false)
const qaEquipmentBaseline = new Map<QaRegulationItem, { options: QaRegulationItem['equipmentOptions']; reason?: string }>()
const rememberQaEquipmentBaseline = (row: QaRegulationItem) => {
  getQaItemNameGroup(row).forEach((item) => {
    if (!qaEquipmentBaseline.has(item)) qaEquipmentBaseline.set(item, {
      options: item.equipmentOptions.map((option) => ({ ...option })),
      reason: item.equipmentUnboundReason
    })
  })
}
const discardQaItemEquipment = (row: QaRegulationItem) => {
  const items = getQaItemNameGroup(row).filter((item) => qaEquipmentDirtyRows.has(item))
  if (items.some((item) => !qaEquipmentBaseline.has(item))) throw new Error('设备修改基线缺失，无法放弃修改')
  items.forEach((item) => {
    const baseline = qaEquipmentBaseline.get(item)!
    item.equipmentOptions = baseline.options.map((option) => ({ ...option }))
    item.equipmentUnboundReason = baseline.reason
    qaEquipmentDirtyRows.delete(item)
    qaEquipmentBaseline.delete(item)
  })
}
const qaEquipmentDirtyRows = reactive(new Set<QaRegulationItem>())
const qaContentSnapshot = () => JSON.stringify({
  regulationFile: qaRegulationDraft.regulationFile,
  batchRanges: qaRegulationDraft.batchRanges,
  versionNo: qaRegulationDraft.versionNo,
  items: qaRegulationItems.value.map(({ equipmentOptions, ...item }) => item),
  commonVersionIds: commonRegulationBindingRows.value.map((row) => row.commonRegulationVersionId),
  regulationCode: qaRegulationDraft.regulationCode,
  regulationName: qaRegulationDraft.regulationName,
  effectiveDate: qaRegulationDraft.effectiveDate,
  finalInspectionNotApplicableReason: qaRegulationDraft.finalInspectionNotApplicableReason,
  inspectionTypeRules: qaInspectionTypeRules
})
const savedQaContent = ref(qaContentSnapshot())
const qaContentDirty = computed(() => qaContentSnapshot() !== savedQaContent.value)
const confirmDiscardQaContent = () =>
  !qaContentDirty.value || window.confirm('QA 规程草稿尚未保存，确定继续？切换项目或版本会丢弃当前修改。')
const warnBeforeQaEquipmentUnload = (event: BeforeUnloadEvent) => {
  if (!qaEquipmentDirtyRows.size && !qaContentDirty.value) return
  event.preventDefault()
  event.returnValue = ''
}
onMounted(() => window.addEventListener('beforeunload', warnBeforeQaEquipmentUnload))
onActivated(() => window.addEventListener('beforeunload', warnBeforeQaEquipmentUnload))
onDeactivated(() => window.removeEventListener('beforeunload', warnBeforeQaEquipmentUnload))
onBeforeUnmount(() => window.removeEventListener('beforeunload', warnBeforeQaEquipmentUnload))
onBeforeRouteLeave(async () => {
  if (qaEquipmentDirtyRows.size) {
    ElMessage.warning('设备配置尚未保存，请先保存后离开')
    return false
  }
  if (!qaContentDirty.value) return true
  if (!confirmDiscardQaContent()) return false
  // 页面会被 KeepAlive 缓存，允许导航本身不会清除未保存的编辑。
  // 重新读取所选版本，保留独立保存的设备配置及历史版本选择。
  if (loadedQaVersionId.value) {
    await handleQaRegulationVersionChange(loadedQaVersionId.value, true)
  } else {
    await loadCurrentQaRegulation(resolveDccProjectId(qaRegulationDraft.dccProjectCodeId))
    if (qaCurrentConfigurationLoadError.value) {
      throw new Error(qaCurrentConfigurationLoadError.value)
    }
  }
  return true
})
const QA_MACHINERY_PAGE_SIZE = 100
const qaRegulationProjectStatusByDccId = ref(
  new Map<string, QaInspectionRegulationProjectStatusVO>()
)
const qaCurrentPublishedVersion = ref<QaInspectionRegulationPublishedVersionVO>()
const qaCurrentPublishedVersionLoading = ref(false)
const qaCurrentPublishedVersionLoadError = ref('')
let qaCurrentPublishedVersionLoadSerial = 0

const route = useRoute()
const { copy: copyQaProjectSelectionToClipboard } = useClipboard({ legacy: true })
const isCommonRegulationSetWideViewport = useMediaQuery('(min-width: 900px)')

const QA_INSPECTION_TYPE_LABELS: Record<QaInspectionTypeValue, string> = {
  FIRST: '首检',
  PATROL: '巡检',
  FINAL: '末检'
}

const resolveQaInspectionTypeLabel = (inspectionType: QaInspectionTypeValue) =>
  QA_INSPECTION_TYPE_LABELS[inspectionType]

const qaWordImportDialogTitle = computed(() =>
  qaWordImportOwnerModule.value === 'MES_QA_COMMON' ? '导入通用检验规程' : '解析 QA 模板'
)

const qaWordImportConfirmText = computed(() =>
  qaWordImportOwnerModule.value === 'MES_QA_COMMON' ? '导入并发布' : '确定'
)

const resolveQaItemApplicableTypes = (item: QaRegulationItem) =>
  resolveQaItemDisplayInspectionTypes(item, item.finalInspectionEnabled)

const setProcessFinalInspection = (row: QaRegulationItem, enabled: boolean, common = false) => {
  const rows = common ? commonRegulationItems.value : qaRegulationItems.value
  for (const item of rows) {
    if (item.processCode === row.processCode && (!common ||
      (item as CommonRegulationItem).commonRegulationVersionId === (row as CommonRegulationItem).commonRegulationVersionId)) {
      item.finalInspectionEnabled = enabled
    }
  }
}

const setProcessFinalQuantity = (row: QaRegulationItem, quantity: number | undefined, common = false) => {
  const rows = common ? commonRegulationItems.value : qaRegulationItems.value
  for (const item of rows) {
    if (item.processCode === row.processCode && (!common ||
      (item as CommonRegulationItem).commonRegulationVersionId === (row as CommonRegulationItem).commonRegulationVersionId)) {
      item.finalInspectionQuantity = quantity
    }
  }
}

const pagedQaRegulationItems = computed(() => paginateQaRows(qaRegulationItems.value, qaItemsQuery))

const selectedDccProjectCodeLabel = computed(() =>
  selectedDccProjectCode.value ? formatDccProjectCodeOption(selectedDccProjectCode.value) : ''
)

const selectedCommonRegulationSet = computed(() =>
  commonRegulationSets.value.find(
    (set) => Number(set.id) === Number(selectedCommonRegulationSetId.value)
  )
)

const selectedCommonRegulationSetVersionPreview = computed(() =>
  selectedCommonRegulationSet.value?.versions.find(
    (version) => Number(version.id) === Number(selectedCommonRegulationSetVersionPreviewId.value)
  )
)

const commonRegulationCurrentPublishedVersion = computed(() => {
  const set = selectedCommonRegulationSet.value
  if (!set) {
    return undefined
  }
  return (
    set.versions.find((version) => Number(version.id) === Number(set.currentVersionId)) ||
    set.versions.find((version) => version.currentPublished)
  )
})

const commonRegulationSelectedVersionStatusText = computed(() =>
  selectedCommonRegulationSetVersionPreview.value
    ? resolveQaRegulationLifecycleStatusText(
        selectedCommonRegulationSetVersionPreview.value.lifecycleStatus
      )
    : '未选择版本'
)

const sortCommonRegulationSetMembers = (members: QaCommonRegulationSetMemberVO[] = []) =>
  [...members].sort((left, right) => {
    const sortDiff = Number(left.sort ?? 0) - Number(right.sort ?? 0)
    if (sortDiff !== 0) {
      return sortDiff
    }
    return Number(left.id ?? 0) - Number(right.id ?? 0)
  })

const countCommonRegulationSetMemberItems = (member: QaCommonRegulationSetMemberVO) =>
  (member.processes || []).reduce((count, process) => count + (process.items || []).length, 0)

const resolveCommonRegulationSetMemberSourceFileName = (member: QaCommonRegulationSetMemberVO) => {
  for (const process of member.processes || []) {
    for (const item of process.items || []) {
      const sourceNote = item.sourceNote?.trim()
      if (!sourceNote) {
        continue
      }
      const match = sourceNote.match(/导入自\s*QA\s*模板[:：]\s*(.+)$/)
      if (match?.[1]?.trim()) {
        return match[1].trim()
      }
    }
  }
  return ''
}

const selectedCommonRegulationSetVersionDocuments = computed<CommonRegulationSetDocumentView[]>(
  () =>
    sortCommonRegulationSetMembers(
      selectedCommonRegulationSetVersionPreview.value?.members || []
    ).map((member, index) => ({
      ...member,
      documentKey: String(member.id || member.commonRegulationVersionId || index),
      documentIndex: index + 1,
      documentTitle: [member.memberRole, member.commonRegulationCode, member.commonRegulationName]
        .filter(Boolean)
        .join(' / '),
      sourceFileName: resolveCommonRegulationSetMemberSourceFileName(member),
      processCount: member.processes?.length || 0,
      itemCount: countCommonRegulationSetMemberItems(member)
    }))
)

const formatCommonRegulationSetDocumentTitle = (document: CommonRegulationSetDocumentView) =>
  document.documentTitle || document.commonRegulationName || '未命名 Word 规程'

const formatCommonRegulationSetDocumentSource = (document: CommonRegulationSetDocumentView) =>
  document.sourceFileName ||
  `${document.commonRegulationCode || '未编号'} / ${document.versionNo || '未版本'}`

const requireCommonMemberFinalInspectionApplicable = (
  member: QaCommonRegulationSetMemberVO
): boolean => {
  if (member.finalInspectionApplicable !== true && member.finalInspectionApplicable !== false) {
    throw new Error(`${member.commonRegulationName || '通用规程成员'}缺少正式末检适用性`)
  }
  return member.finalInspectionApplicable
}

const resolveCommonMemberInspectionRules = (
  member: QaCommonRegulationSetMemberVO,
  finalInspectionApplicable?: boolean,
  finalInspectionNotApplicableReason?: string
): QaInspectionTypeRule[] => {
  if (!Array.isArray(member.inspectionTypeRules)) {
    throw new Error(`${member.commonRegulationName || '通用规程成员'}缺少正式检验类型规则`)
  }
  const rules = buildQaInspectionTypeRules(member.inspectionTypeRules)
  if (finalInspectionApplicable === undefined) {
    return rules
  }
  const finalRule = rules.find((rule) => rule.key === 'FINAL')
  if (!finalRule) {
    throw new Error(`${member.commonRegulationName || '通用规程成员'}缺少正式末检规则配置`)
  }
  finalRule.required = finalInspectionApplicable
  finalRule.notApplicableReason = finalInspectionApplicable
    ? undefined
    : finalInspectionNotApplicableReason?.trim() || undefined
  return rules
}

const selectedCommonRegulationSetVersionMembers = computed(() =>
  sortCommonRegulationSetMembers(selectedCommonRegulationSetVersionPreview.value?.members || [])
)

const createCommonRegulationItemSourceNote = (
  document: CommonRegulationSetDocumentView,
  item: QaInspectionRegulationItemVO
) =>
  [item.sourceNote?.trim(), `来源：${formatCommonRegulationSetDocumentTitle(document)} / ${formatCommonRegulationSetDocumentSource(document)}`]
    .filter(Boolean).join('；')

const buildCommonRegulationItemsFromDocuments = (): CommonRegulationItem[] =>
  selectedCommonRegulationSetVersionDocuments.value.flatMap((document) =>
    [...(document.processes || [])]
      .sort((left, right) => Number(left.sort ?? 0) - Number(right.sort ?? 0))
      .flatMap((process, processIndex) =>
        [...(process.items || [])]
          .sort((left, right) => Number(left.itemSort ?? 0) - Number(right.itemSort ?? 0))
          .map((item, itemIndex) => ({
            rowKey: [
              document.documentKey,
              process.qaProcessId || process.processCode || process.processName || processIndex,
              item.itemCode || item.itemName || itemIndex
            ].join('-'),
            qaProcessId: process.qaProcessId,
            processCode: process.processCode || '',
            processName: process.processName || '',
            processSort: process.sort ?? processIndex + 1,
            itemSort: item.itemSort ?? itemIndex + 1,
            itemCode: item.itemCode || '',
            itemName: item.itemName || '',
            inspectionMethod: item.inspectionMethod || '',
            inspectionTool: item.inspectionTool || '',
            equipmentRequired: item.equipmentRequired,
            equipmentUnboundReason: item.equipmentUnboundReason,
            samplingPlanText: item.samplingPlanText || '',
            resultType: (item.resultType || 'BOOLEAN') as QaInspectionResultType,
            standardText: item.standardText || '',
            standardUnit: item.standardUnit,
            standardPrecision: item.standardPrecision,
            lowerLimit: item.standardLowerLimit,
            upperLimit: item.standardUpperLimit,
            critical: item.critical === true,
            failureRule: item.failureRule || '',
            sourceNote: createCommonRegulationItemSourceNote(document, item),
            sourceNoteRaw: item.sourceNote || '',
            sourceOriginalPage: item.sourceOriginalPage,
            sourceOriginalItem: item.sourceOriginalItem,
            sourceOriginalExcerpt: item.sourceOriginalExcerpt,
            sourceOriginalMethod: item.sourceOriginalMethod,
            equipmentOptions: (item.equipmentOptions || []).map((equipment) => ({ ...equipment })),
            ...createQaItemInspectionState(item),
            sourceDocumentTitle: formatCommonRegulationSetDocumentTitle(document),
            sourceFileName: document.sourceFileName,
            memberRole: document.memberRole || '',
            commonDccProjectCodeId: document.commonDccProjectCodeId,
            commonRegulationId: document.commonRegulationId,
            commonRegulationVersionId: document.commonRegulationVersionId,
            commonRegulationCode: document.commonRegulationCode,
            commonRegulationName: document.commonRegulationName,
            commonVersionNo: document.versionNo,
            memberFinalInspectionApplicable: requireCommonMemberFinalInspectionApplicable(document),
            memberFinalInspectionNotApplicableReason:
              document.finalInspectionNotApplicableReason || '',
            memberInspectionTypeRules: resolveCommonMemberInspectionRules(document)
          }))
      )
  )

const commonRegulationItems = ref<CommonRegulationItem[]>([])
const commonMemberFinalInspectionReasons = ref<Record<number, string>>({})
const commonRegulationMembersWithoutFinal = computed(() =>
  selectedCommonRegulationSetVersionMembers.value.filter((member) =>
    !commonRegulationItems.value.some((item) =>
      item.commonRegulationVersionId === member.commonRegulationVersionId && item.finalInspectionEnabled
    )
  )
)

const resolveCommonItemApplicableTypes = (item: CommonRegulationItem) =>
  resolveQaItemDisplayInspectionTypes(item, item.finalInspectionEnabled)

const commonRegulationItemsSummaryText = computed(() => {
  const version = selectedCommonRegulationSetVersionPreview.value
  if (!version) {
    return '未选择版本'
  }
  return `${version.versionNo} · ${selectedCommonRegulationSetVersionDocuments.value.length} 份 Word 规程 · ${commonRegulationItems.value.length} 个检验项目`
})

const commonRegulationItemsEmptyText = computed(() =>
  selectedCommonRegulationSetVersionPreview.value
    ? '该套版本暂无检验项目'
    : '请选择通用规程套和版本'
)

const pagedCommonRegulationItems = computed(() =>
  paginateQaRows(commonRegulationItems.value, commonRegulationItemsQuery)
)

const commonRegulationOverviewComposeText = computed(() => {
  const documentCount = selectedCommonRegulationSetVersionDocuments.value.length
  const itemCount = commonRegulationItems.value.length
  return `${documentCount} 份 Word 规程 + ${itemCount} 个检验项目`
})

const commonRegulationOverviewVersionText = computed(() => {
  const version = selectedCommonRegulationSetVersionPreview.value
  if (!version) {
    return '未选择版本'
  }
  return `${version.versionNo} / ${resolveQaRegulationLifecycleStatusText(version.lifecycleStatus)}`
})

const commonRegulationOverviewDetailText = computed(() => {
  const publishedVersion =
    commonRegulationCurrentPublishedVersion.value?.versionNo || '暂无已发布版本'
  const selectedVersion = selectedCommonRegulationSetVersionPreview.value?.versionNo || '未选择版本'
  return `当前发布版本 ${publishedVersion}；所选版本 ${selectedVersion}；${commonRegulationOverviewComposeText.value}`
})

const selectCommonRegulationSet = (set: QaCommonRegulationSetVO) => {
  selectedCommonRegulationSetId.value = set.id
  selectedCommonRegulationSetVersionPreviewId.value = set.currentVersionId || set.versions?.[0]?.id
}

const handleCommonRegulationSetSwitch = (setId?: number) => {
  const set = commonRegulationSets.value.find((candidate) => Number(candidate.id) === Number(setId))
  if (!set) {
    selectedCommonRegulationSetVersionPreviewId.value = undefined
    return
  }
  selectCommonRegulationSet(set)
}

const handleCommonRegulationVersionChange = (versionId?: number) => {
  const version = selectedCommonRegulationSet.value?.versions.find(
    (candidate) => Number(candidate.id) === Number(versionId)
  )
  if (version) {
    selectCommonRegulationSetVersion(version)
  }
}

const copyCommonRegulationSetCode = async () => {
  if (!selectedCommonRegulationSet.value) {
    ElMessage.warning('请先选择通用规程套')
    return
  }
  await copyQaProjectSelectionToClipboard(selectedCommonRegulationSet.value.setCode)
  ElMessage.success('通用规程套编号已复制')
}

const selectCommonRegulationSetVersion = (version: QaCommonRegulationSetVO['versions'][number]) => {
  selectedCommonRegulationSetVersionPreviewId.value = version.id
}

const canEditCommonSetVersion = (version?: QaCommonRegulationSetVO['versions'][number]) =>
  version?.lifecycleStatus === 'DRAFT'

const openSelectedCommonRegulationSetVersionDialog = () => {
  if (!selectedCommonRegulationSet.value || !selectedCommonRegulationSetVersionPreview.value) {
    return
  }
  openCommonRegulationSetVersionDialog(
    selectedCommonRegulationSet.value,
    selectedCommonRegulationSetVersionPreview.value
  )
}

const synchronizeCommonRegulationSetSelection = (sets: QaCommonRegulationSetVO[]) => {
  const selectedSet = sets.find(
    (set) => Number(set.id) === Number(selectedCommonRegulationSetId.value)
  )
  if (!selectedSet) {
    if (sets[0]) {
      selectCommonRegulationSet(sets[0])
    } else {
      selectedCommonRegulationSetId.value = undefined
      selectedCommonRegulationSetVersionPreviewId.value = undefined
    }
    return
  }
  if (
    !selectedSet.versions.some(
      (version) => Number(version.id) === Number(selectedCommonRegulationSetVersionPreviewId.value)
    )
  ) {
    selectedCommonRegulationSetVersionPreviewId.value =
      selectedSet.currentVersionId || selectedSet.versions[0]?.id
  }
}

const QA_REGULATION_LIFECYCLE_STATUS_LABELS: Record<string, string> = {
  PUBLISHED: '已发布',
  RETIRED: '已作废',
  DRAFT: '草稿'
}

const selectedQaRegulationVersionOption = computed(() =>
  qaRegulationVersionOptions.value.find(
    (version) => Number(version.versionId) === Number(selectedQaRegulationVersionId.value)
  )
)

const selectedQaRegulationVersionStatus = computed(
  () =>
    selectedQaRegulationVersionOption.value?.lifecycleStatus || qaRegulationDraft.lifecycleStatus
)
const qaHistoryReadonly = computed(() => selectedQaRegulationVersionStatus.value === 'RETIRED')

const resolveQaRegulationLifecycleStatusText = (status?: string) => {
  if (!status) {
    return '未配置'
  }
  const label = QA_REGULATION_LIFECYCLE_STATUS_LABELS[status]
  if (!label) {
    throw new Error('未知 QA 规程版本状态：' + status)
  }
  return label
}

const resolveQaRegulationLifecycleStatusTagType = (status?: string) => {
  if (status === 'PUBLISHED') {
    return 'success'
  }
  if (status === 'RETIRED') {
    return 'danger'
  }
  if (status === 'DRAFT') {
    return 'warning'
  }
  return 'info'
}

const qaSelectedVersionStatusText = computed(() => {
  if (!selectedDccProjectCode.value) {
    return '未选择项目'
  }
  if (selectedQaRegulationVersionStatus.value) {
    return resolveQaRegulationLifecycleStatusText(selectedQaRegulationVersionStatus.value)
  }
  if (qaCurrentConfigurationLoading.value || qaRegulationVersionOptionsLoading.value) {
    return '加载中'
  }
  if (qaCurrentConfigurationLoadError.value || qaRegulationVersionOptionsLoadError.value) {
    return '加载失败'
  }
  if (!qaConfigurationExists.value) {
    return '未配置'
  }
  return resolveQaRegulationLifecycleStatusText(selectedQaRegulationVersionStatus.value)
})

const qaRegulationItemsEmptyText = computed(() =>
  qaConfigurationExists.value ? '暂无检验项目' : '当前 DCC 项目未配置 QA 规程'
)

const resolveDccProjectCodeErrorMessage = (error: unknown) => {
  if (error instanceof Error && error.message.trim()) {
    return toChineseErrorMessage(error.message.trim())
  }
  return toChineseErrorMessage(String(error))
}

const formatDccProjectCodeOption = (project: DccProjectCodeRespVO) =>
  [project.projectCode, project.projectName, project.docControlNo].filter(Boolean).join(' / ')

const formatQaRegulationVersionOption = (version: QaInspectionRegulationVersionOptionVO) => {
  const suffix = version.currentPublished ? ' / 当前发布' : ''
  return `${version.versionNo} / ${resolveQaRegulationLifecycleStatusText(version.lifecycleStatus)}${suffix}`
}

const formatCommonRegulationVersionOption = (option: QaCommonRegulationVersionOptionVO) =>
  [
    option.commonRegulationName,
    option.commonRegulationCode,
    option.versionNo,
    resolveQaRegulationLifecycleStatusText(option.lifecycleStatus)
  ]
    .filter(Boolean)
    .join(' / ')

const incrementQaRegulationVersionNo = (versionNo: string) => {
  const normalizedVersionNo = versionNo.trim()
  const match = normalizedVersionNo.match(/^(.*?)(\d+)$/)
  if (!match) {
    throw new Error('已发布版本不能原地保存，请先使用带数字结尾的新版本号')
  }
  const prefix = match[1]
  const numericPart = match[2]
  const usedVersionNos = new Set(
    qaRegulationVersionOptions.value.map((version) => version.versionNo.trim()).filter(Boolean)
  )
  let nextNumber = Number(numericPart)
  let nextVersionNo = normalizedVersionNo
  do {
    nextNumber += 1
    if (!Number.isSafeInteger(nextNumber)) {
      throw new Error('无法生成下一个 QA 规程版本号')
    }
    nextVersionNo = prefix + String(nextNumber).padStart(numericPart.length, '0')
  } while (usedVersionNos.has(nextVersionNo))
  return nextVersionNo
}

const resolveQaRegulationDraftVersionNoForSave = () => {
  if (selectedQaRegulationVersionOption.value?.lifecycleStatus !== 'PUBLISHED') {
    return qaRegulationDraft.versionNo
  }
  return incrementQaRegulationVersionNo(qaRegulationDraft.versionNo)
}

const incrementVersionNo = (versionNo: string, usedVersionNos: Set<string>, targetName: string) => {
  const normalizedVersionNo = versionNo.trim()
  const match = normalizedVersionNo.match(/^(.*?)(\d+)$/)
  if (!match) {
    throw new Error(`${targetName}不能自动升版，请使用带数字结尾的版本号`)
  }
  const prefix = match[1]
  const numericPart = match[2]
  let nextNumber = Number(numericPart)
  let nextVersionNo = normalizedVersionNo
  do {
    nextNumber += 1
    if (!Number.isSafeInteger(nextNumber)) {
      throw new Error(`无法生成下一个${targetName}版本号`)
    }
    nextVersionNo = prefix + String(nextNumber).padStart(numericPart.length, '0')
  } while (usedVersionNos.has(nextVersionNo))
  return nextVersionNo
}

const resolveCommonSetNextVersionNo = () => {
  const version = selectedCommonRegulationSetVersionPreview.value
  const set = selectedCommonRegulationSet.value
  if (!version || !set) {
    throw new Error('请先选择通用规程套版本')
  }
  return incrementVersionNo(
    version.versionNo,
    new Set((set.versions || []).map((candidate) => candidate.versionNo.trim()).filter(Boolean)),
    '通用规程套'
  )
}

const resolveCommonMemberNextVersionNo = async (member: QaCommonRegulationSetMemberVO) => {
  const versions = await QcTemplateApi.listCommonRegulationVersions(
    resolvePositiveId(member.commonRegulationId, '通用检验规程 ID')
  )
  const memberVersions = versions.filter(
    (version) => Number(version.regulationId) === Number(member.commonRegulationId)
  )
  if (!memberVersions.length) {
    throw new Error(`${member.commonRegulationName}缺少正式版本记录，无法生成新版本号`)
  }
  return incrementVersionNo(
    member.versionNo,
    new Set(memberVersions.map((version) => version.versionNo.trim()).filter(Boolean)),
    member.commonRegulationName || '通用检验规程'
  )
}

const shouldLoadQaEquipmentBindingsForSelectedVersion = (
  configuration: QaInspectionRegulationPublishedVersionVO
) => {
  const selectedOption = qaRegulationVersionOptions.value.find(
    (version) => Number(version.versionId) === Number(configuration.publishedVersionId)
  )
  return selectedOption?.currentPublished === true || configuration.lifecycleStatus === 'DRAFT'
}

const resolveDccProjectId = (value: unknown) => requireExactJavaLong(value, 'DCC 项目代码 ID')

const resolvePositiveId = (value: unknown, label: string) => {
  const id = Number(value)
  if (!Number.isSafeInteger(id) || id <= 0) {
    throw new Error(label + '不能为空')
  }
  return id
}

const resolveEquipmentId = (value: number | string | undefined, label: string) =>
  typeof value === 'string' ? requireExactJavaLong(value, label) : resolvePositiveId(value, label)

const resolveRequiredText = (value: unknown, label: string) => {
  const text = String(value ?? '').trim()
  if (!text) {
    throw new Error(label + '不能为空')
  }
  return text
}

const buildQaInspectionTypeRules = (
  rules: QaInspectionRegulationInspectionTypeRuleVO[]
): QaInspectionTypeRule[] => {
  const finalRule = rules.find((rule) => rule.key === 'FINAL')
  if (!finalRule || typeof finalRule.required !== 'boolean') {
    throw new Error('检验规程缺少明确的末检适用性配置')
  }
  return rules.map((rule) => ({ ...rule }))
}

const replaceQaInspectionTypeRules = (rules: QaInspectionRegulationInspectionTypeRuleVO[]) => {
  qaInspectionTypeRules.splice(0, qaInspectionTypeRules.length, ...buildQaInspectionTypeRules(rules))
}

const flattenQaRegulationProcesses = (
  processes: QaInspectionRegulationProcessVO[]
): QaRegulationItem[] =>
  [...processes]
    .sort((left, right) => Number(left.sort) - Number(right.sort))
    .flatMap((process) =>
      [...process.items]
        .sort((left, right) => Number(left.itemSort) - Number(right.itemSort))
        .map((item) => ({
          qaProcessId: process.qaProcessId,
          processCode: process.processCode,
          processName: process.processName,
          processSort: process.sort,
          itemSort: item.itemSort,
          itemCode: item.itemCode,
          itemName: item.itemName,
          inspectionMethod: item.inspectionMethod ?? '',
          inspectionTool: item.inspectionTool ?? '',
          equipmentRequired: item.equipmentRequired,
          equipmentUnboundReason: item.equipmentUnboundReason,
          samplingPlanText: item.samplingPlanText,
          resultType: item.resultType as QaInspectionResultType,
          standardText: item.standardText ?? '',
          standardUnit: item.standardUnit,
          standardPrecision: item.standardPrecision,
          lowerLimit: item.standardLowerLimit,
          upperLimit: item.standardUpperLimit,
          critical: item.critical,
          failureRule: item.failureRule || '',
          sourceNote: item.sourceNote || '',
          sourceOriginalPage: item.sourceOriginalPage,
          sourceOriginalItem: item.sourceOriginalItem,
          sourceOriginalExcerpt: item.sourceOriginalExcerpt,
          sourceOriginalMethod: item.sourceOriginalMethod,
          equipmentOptions: (item.equipmentOptions || []).map((equipment) => ({ ...equipment })),
          ...createQaItemInspectionState(item)
        }))
    )

const resetQaRegulationConfiguration = (dccProjectCodeId?: number | string) => {
  loadedQaVersionId.value = undefined
  Object.assign(qaRegulationDraft, createEmptyQaRegulationDraft(), { dccProjectCodeId })
  qaInspectionTypeRules.splice(
    0,
    qaInspectionTypeRules.length,
    ...createEmptyQaInspectionTypeRules()
  )
  qaRegulationItems.value = []
  qaEquipmentBindingLoadError.value = ''
  qaConfigurationExists.value = false
  qaPublishedVersionNo.value = ''
  selectedQaRegulationVersionId.value = undefined
  savedQaContent.value = qaContentSnapshot()
  qaItemsQuery.pageNo = 1
}

const applyQaRegulationConfiguration = (
  configuration: QaInspectionRegulationPublishedVersionVO
) => {
  if (resolveDccProjectId(configuration.dccProjectCodeId) !== resolveDccProjectId(qaRegulationDraft.dccProjectCodeId)) {
    throw new Error('后端 QA 规程与当前 DCC 项目代码不一致')
  }
  Object.assign(qaRegulationDraft, {
    draftRevision: configuration.draftRevision,
    loadedVersionNo: configuration.versionNo,
    regulationId: configuration.regulationId,
    regulationCode: configuration.regulationCode,
    regulationName: configuration.regulationName,
    versionNo: configuration.versionNo,
    effectiveDate: configuration.effectiveDate || '',
    lifecycleStatus: configuration.lifecycleStatus,
    finalInspectionNotApplicableReason: configuration.finalInspectionNotApplicableReason ?? ''
  })
  if (configuration.commonRegulationVersions != null) {
    commonRegulationBindingRows.value = configuration.commonRegulationVersions.map((member) => ({
      ...member,
      rowKey: ++commonRegulationBindingRowSerial
    }))
  }
  replaceQaInspectionTypeRules(
    configuration.inspectionTypeRules.map((rule) =>
      rule.key === 'FINAL'
        ? {
            ...rule,
            required: configuration.finalInspectionApplicable,
            notApplicableReason: configuration.finalInspectionNotApplicableReason
          }
        : rule
    )
  )
  qaRegulationItems.value = flattenQaRegulationProcesses(configuration.processes)
  qaRegulationDraft.batchRanges = (configuration.batchRanges ?? []).map(rule => ({
    ...rule, processKeys: rule.processKeys?.slice()
  }))
  qaConfigurationExists.value = true
  qaPublishedVersionNo.value =
    configuration.lifecycleStatus === 'PUBLISHED' ? configuration.versionNo : ''
  qaRegulationDraft.regulationFile = configuration.regulationFile
  qaRegulationDraft.savedRegulationFileId = configuration.regulationFile?.fileId
  qaRegulationDraft.fileSourceVersionId = configuration.fileSourceVersionId
  selectedQaRegulationVersionId.value = configuration.publishedVersionId
  loadedQaVersionId.value = configuration.publishedVersionId
  savedQaContent.value = qaContentSnapshot()
  qaItemsQuery.pageNo = 1
}

const toQaEquipmentOptions = (
  config: PqcItemEquipmentConfigVO
): QaInspectionRegulationItemEquipmentVO[] =>
  (config.equipmentGroups || [])
    .filter((group) => group.enabled !== false)
    .flatMap((group) =>
      (group.equipmentNumbers || [])
        .filter((number) => number.enabled !== false)
        .map((number, index) => ({
          equipmentId: group.equipmentId,
          equipmentCode: group.equipmentCode || '',
          equipmentName: group.equipmentName || '',
          equipmentNumber: number.equipmentNumber,
          defaultFlag: group.defaultFlag === true && index === 0,
          sort: group.sort ?? index + 1
        }))
    )

const getQaItemNameGroup = (row: QaRegulationItem) => {
  const itemName = row.itemName.trim()
  return qaRegulationItems.value.filter(
    (candidate) => candidate === row || (Boolean(itemName) && candidate.itemName.trim() === itemName && Boolean(candidate.itemCode.trim()))
  )
}

const applyQaEquipmentOptionsToItemNameGroup = (
  row: QaRegulationItem,
  options: QaRegulationItem['equipmentOptions']
) => {
  getQaItemNameGroup(row).forEach((candidate) => {
    candidate.equipmentOptions = options.map((option) => ({ ...option }))
    if (options.length) candidate.equipmentUnboundReason = undefined
  })
}

const loadQaEquipmentBindings = async (dccProjectCodeId: number | string) => {
  const originalRows = [...qaRegulationItems.value]
  const groups = new Map<string, QaRegulationItem[]>()
  qaRegulationItems.value.forEach((row) => {
    const key = row.itemName.trim()
    if (!key || !row.itemCode.trim()) {
      return
    }
    groups.set(key, [...(groups.get(key) || []), row])
  })
  qaEquipmentBindingLoadError.value = ''
  try {
    await Promise.all(
      Array.from(groups.values()).map(async (rows) => {
        const config = await QcTemplateApi.getPqcItemEquipmentConfigBatch(
          dccProjectCodeId,
          rows.map((row) => row.itemCode.trim()),
          resolvePositiveId(loadedQaVersionId.value, '检验规程版本 ID')
        )
        if (!qaRegulationItems.value.includes(rows[0])) return
        const options = toQaEquipmentOptions(config)
        applyQaEquipmentOptionsToItemNameGroup(rows[0], options)
        if (options.length) {
          // Only acknowledge the reason cleared by server hydration; preserve concurrent local edits.
          const baseline = JSON.parse(savedQaContent.value)
          for (const row of rows) {
            const savedItem = baseline.items[originalRows.indexOf(row)]
            if (savedItem) delete savedItem.equipmentUnboundReason
          }
          savedQaContent.value = JSON.stringify(baseline)
        }
      })
    )
  } catch (error) {
    qaEquipmentBindingLoadError.value =
      '检验设备配置加载失败：' + resolveDccProjectCodeErrorMessage(error)
    throw error
  }
}

const createQaRegulationProjectStatusMap = (statuses: QaInspectionRegulationProjectStatusVO[]) => {
  const statusByDccId = new Map<string, QaInspectionRegulationProjectStatusVO>()
  statuses.forEach((status) => {
    const dccProjectCodeId = resolveDccProjectId(status.dccProjectCodeId)
    statusByDccId.set(dccProjectCodeId, status)
  })
  return statusByDccId
}

const isDccProjectCodeConfigured = (project: DccProjectCodeRespVO) =>
  qaRegulationProjectStatusByDccId.value.get(resolveDccProjectId(project.id))?.configured === true

const getDccProjectCodeOptionClass = (project: DccProjectCodeRespVO) => ({
  'qa-regulation-page__project-option': true,
  'qa-regulation-page__project-option--configured': isDccProjectCodeConfigured(project)
})

const sortDccProjectCodeOptionsByQaStatus = (projects: DccProjectCodeRespVO[]) =>
  [...projects].sort((left, right) => {
    const configuredDifference =
      Number(isDccProjectCodeConfigured(right)) - Number(isDccProjectCodeConfigured(left))
    const leftId = resolveDccProjectId(left.id)
    const rightId = resolveDccProjectId(right.id)
    return configuredDifference || leftId.length - rightId.length || leftId.localeCompare(rightId)
  })

const mergeDccProjectCodeOptions = (projects: DccProjectCodeRespVO[]) => {
  const projectById = new Map<string, DccProjectCodeRespVO>()
  projects.forEach((project) => projectById.set(resolveDccProjectId(project.id), project))
  return Array.from(projectById.values())
}

const loadCompleteDccProjectCodeOptions = async (keyword: string) => {
  const options: DccProjectCodeRespVO[] = []
  let pageNo = 1
  while (true) {
    const data = await getProjectCodePage({
      pageNo,
      pageSize: DCC_PROJECT_CODE_PAGE_SIZE,
      status: DCC_PROJECT_CODE_STATUS_ENABLE,
      keyword: keyword || undefined
    })
    options.push(...data.list)
    const total = Number(data.total)
    if (!Number.isFinite(total) || total < 0) {
      throw new Error('DCC 项目代码分页总数缺失')
    }
    if (options.length >= total || data.list.length === 0) {
      return mergeDccProjectCodeOptions(options)
    }
    pageNo += 1
  }
}

const loadDccProjectCodeOptions = async (keyword = '') => {
  dccProjectCodeOptionsLoading.value = true
  dccProjectCodeLoadError.value = ''
  try {
    const options = await loadCompleteDccProjectCodeOptions(keyword.trim())
    const mergedOptions = mergeDccProjectCodeOptions([
      ...options,
      ...(selectedDccProjectCode.value ? [selectedDccProjectCode.value] : [])
    ])
    const projectStatuses = await QcTemplateApi.getQaRegulationProjectStatuses(
      mergedOptions.map((project) => resolveDccProjectId(project.id))
    )
    qaRegulationProjectStatusByDccId.value = createQaRegulationProjectStatusMap(projectStatuses)
    dccProjectCodeOptions.value = sortDccProjectCodeOptionsByQaStatus(mergedOptions)
  } catch (error) {
    dccProjectCodeLoadError.value =
      'DCC 项目代码加载失败：' + resolveDccProjectCodeErrorMessage(error)
    throw error
  } finally {
    dccProjectCodeOptionsLoading.value = false
  }
}

const mergeQaMachineryOptions = (machinery: DvMachineryVO[]) => {
  const machineryById = new Map<string, DvMachineryVO>()
  machinery.forEach((row) => machineryById.set(String(row.id), row))
  return Array.from(machineryById.values())
}

const loadQaMachineryOptions = async () => {
  qaMachineryOptionsLoading.value = true
  qaMachineryOptionsLoadError.value = ''
  try {
    const options: DvMachineryVO[] = []
    let pageNo = 1
    while (true) {
      const page = await DvMachineryApi.getMachineryPage({
        pageNo,
        pageSize: QA_MACHINERY_PAGE_SIZE
      })
      if (!Array.isArray(page?.list)) {
        throw new Error('设备台账分页数据缺失')
      }
      options.push(...page.list)
      const total = Number(page.total)
      if (!Number.isFinite(total) || total < 0) {
        throw new Error('设备台账分页总数缺失')
      }
      if (options.length >= total || page.list.length === 0) {
        qaMachineryOptions.value = mergeQaMachineryOptions(options)
        return
      }
      pageNo += 1
    }
  } catch (error) {
    qaMachineryOptionsLoadError.value =
      '设备台账加载失败：' + resolveDccProjectCodeErrorMessage(error)
    throw error
  } finally {
    qaMachineryOptionsLoading.value = false
  }
}

const formatQaMachineryLabel = (machinery: DvMachineryVO) =>
  [machinery.name, machinery.code].filter(Boolean).join(' / ')

const getAvailableQaMachinery = (row: QaRegulationItem, equipmentIndex: number) => {
  const selectedIds = new Set(
    row.equipmentOptions
      .filter((_equipment, index) => index !== equipmentIndex)
      .map((equipment) => String(equipment.equipmentId))
  )
  const currentId = String(row.equipmentOptions[equipmentIndex]?.equipmentId)
  return qaMachineryOptions.value.filter(
    (machinery) => String(machinery.id) === currentId || !selectedIds.has(String(machinery.id))
  )
}

const addQaItemEquipment = (row: QaRegulationItem) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  rememberQaEquipmentBaseline(row)
  if (qaMachineryOptions.value.length === 0) {
    throw new Error('设备台账为空，不能添加检验设备')
  }
  const selectedIds = new Set(
    row.equipmentOptions.map((equipment) => String(equipment.equipmentId))
  )
  const firstAvailable = qaMachineryOptions.value.find(
    (machinery) => !selectedIds.has(String(machinery.id))
  )
  if (!firstAvailable) {
    ElMessage.warning('该检验项目已绑定全部设备台账设备')
    return
  }
  row.equipmentOptions.push({
    equipmentId: undefined,
    equipmentCode: '',
    equipmentName: '',
    equipmentNumber: '',
    defaultFlag: row.equipmentOptions.length === 0,
    sort: row.equipmentOptions.length + 1
  })
  applyQaEquipmentOptionsToItemNameGroup(row, row.equipmentOptions)
  getQaItemNameGroup(row).forEach((item) => qaEquipmentDirtyRows.add(item))
}

const removeQaItemEquipment = (row: QaRegulationItem, equipmentIndex: number) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  rememberQaEquipmentBaseline(row)
  row.equipmentOptions.splice(equipmentIndex, 1)
  row.equipmentOptions.forEach((equipment, index) => {
    equipment.sort = index + 1
  })

  applyQaEquipmentOptionsToItemNameGroup(row, row.equipmentOptions)
  getQaItemNameGroup(row).forEach((item) => qaEquipmentDirtyRows.add(item))
}

const handleQaItemEquipmentChange = (
  row: QaRegulationItem,
  equipmentIndex: number,
  equipmentId: number | string
) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  rememberQaEquipmentBaseline(row)
  const machinery = qaMachineryOptions.value.find(
    (candidate) => String(candidate.id) === String(equipmentId)
  )
  if (!machinery) {
    throw new Error('所选设备台账记录不存在')
  }
  const equipment = row.equipmentOptions[equipmentIndex]
  if (!equipment) {
    throw new Error('检验项目设备绑定行不存在')
  }
  const duplicate = row.equipmentOptions.some(
    (candidate, index) =>
      index !== equipmentIndex && String(candidate.equipmentId) === String(machinery.id)
  )
  if (duplicate) {
    throw new Error('同一检验项目不能重复绑定同一台设备')
  }
  equipment.equipmentId = machinery.id
  equipment.equipmentCode = machinery.code
  equipment.equipmentName = machinery.name
  equipment.equipmentNumber = machinery.code
  row.equipmentUnboundReason = undefined

  applyQaEquipmentOptionsToItemNameGroup(row, row.equipmentOptions)
  getQaItemNameGroup(row).forEach((item) => qaEquipmentDirtyRows.add(item))
}

const addCommonRegulationItemEquipment = (row: CommonRegulationItem) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  if (qaMachineryOptions.value.length === 0) {
    throw new Error('设备台账为空，不能添加检验设备')
  }
  const selectedIds = new Set(
    row.equipmentOptions.map((equipment) => String(equipment.equipmentId))
  )
  const firstAvailable = qaMachineryOptions.value.find(
    (machinery) => !selectedIds.has(String(machinery.id))
  )
  if (!firstAvailable) {
    ElMessage.warning('该检验项目已绑定全部设备台账设备')
    return
  }
  row.equipmentOptions.push({
    equipmentId: firstAvailable.id,
    equipmentCode: firstAvailable.code,
    equipmentName: firstAvailable.name,
    equipmentNumber: firstAvailable.code,
    defaultFlag: row.equipmentOptions.length === 0,
    sort: row.equipmentOptions.length + 1
  })
  row.equipmentUnboundReason = undefined
}

const removeCommonRegulationItemEquipment = (row: CommonRegulationItem, equipmentIndex: number) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  row.equipmentOptions.splice(equipmentIndex, 1)
  row.equipmentOptions.forEach((equipment, index) => {
    equipment.sort = index + 1
    equipment.defaultFlag = index === 0
  })
}

const handleCommonRegulationItemEquipmentChange = (
  row: CommonRegulationItem,
  equipmentIndex: number,
  equipmentId: number | string
) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  const machinery = qaMachineryOptions.value.find(
    (candidate) => String(candidate.id) === String(equipmentId)
  )
  if (!machinery) {
    throw new Error('所选设备台账记录不存在')
  }
  const duplicate = row.equipmentOptions.some(
    (candidate, index) =>
      index !== equipmentIndex && String(candidate.equipmentId) === String(machinery.id)
  )
  if (duplicate) {
    throw new Error('同一检验项目不能重复绑定同一台设备')
  }
  const equipment = row.equipmentOptions[equipmentIndex]
  if (!equipment) {
    throw new Error('检验项目设备绑定行不存在')
  }
  equipment.equipmentId = machinery.id
  equipment.equipmentCode = machinery.code
  equipment.equipmentName = machinery.name
  equipment.equipmentNumber = machinery.code
  row.equipmentUnboundReason = undefined
  equipment.defaultFlag = equipment.defaultFlag === true || equipmentIndex === 0
  equipment.sort = equipmentIndex + 1
}

const saveQaItemEquipment = async (row: QaRegulationItem) => {
  if (!needsEquipment(row)) throw new Error('该检验项目无需绑定设备')
  if (!qaEquipmentDirtyRows.has(row) || qaCurrentConfigurationLoading.value || (selectedQaRegulationVersionStatus.value !== 'DRAFT' && selectedQaRegulationVersionId.value !== qaCurrentPublishedVersion.value?.publishedVersionId)) return
  if (
    qaEquipmentAutoSaving.value ||
    qaRegulationSaving.value ||
    qaRegulationPublishing.value ||
    !canEditCommonRegulationBindings.value
  )
    return
  qaEquipmentAutoSaving.value = true
  try {
    const dccProjectCodeId = resolveDccProjectId(qaRegulationDraft.dccProjectCodeId)
    const itemRows = getQaItemNameGroup(row)
    const itemCodes = itemRows.map((candidate) => candidate.itemCode.trim())
    if (!itemCodes.length || itemCodes.some((code) => !code)) {
      throw new Error('检验项目编号不能为空')
    }
    const ids = row.equipmentOptions.map((equipment) =>
      resolveEquipmentId(equipment.equipmentId, '检验设备')
    )
    if (new Set(ids.map(String)).size !== ids.length) throw new Error('同一检验项目不能重复绑定同一台设备')
    const saved = await QcTemplateApi.savePqcItemEquipmentConfigBatch({
      dccProjectCodeId,
      regulationVersionId: resolvePositiveId(loadedQaVersionId.value, '检验规程版本 ID'),
      itemCode: itemCodes[0],
      itemCodes,
      itemNameSnapshot: row.itemName.trim(),
      equipmentGroups: row.equipmentOptions.map((equipment, index) => ({
        equipmentId: ids[index],
        enabled: true,
        defaultFlag: equipment.defaultFlag === true || index === 0,
        sort: index + 1,
        equipmentNumbers: [
          {
            equipmentNumber: resolveRequiredText(
              equipment.equipmentNumber,
              row.itemName + '设备编号'
            ),
            enabled: true,
            sort: 1
          }
        ]
      }))
    })
    applyQaEquipmentOptionsToItemNameGroup(row, toQaEquipmentOptions(saved))
    getQaItemNameGroup(row).forEach((item) => { qaEquipmentDirtyRows.delete(item); qaEquipmentBaseline.delete(item) })
    ElMessage.success('检验设备配置已保存，立即用于生产检验')
  } catch (error) {
    ElMessage.error('检验设备配置保存失败：' + resolveDccProjectCodeErrorMessage(error))
    throw error
  } finally {
    qaEquipmentAutoSaving.value = false
  }
}

const loadCurrentPublishedQaRegulationVersion = async (project?: DccProjectCodeRespVO) => {
  const loadSerial = ++qaCurrentPublishedVersionLoadSerial
  qaCurrentPublishedVersion.value = undefined
  qaCurrentPublishedVersionLoadError.value = ''
  qaCurrentPublishedVersionLoading.value = false
  if (!project) {
    return
  }
  const dccProjectCodeId = resolveDccProjectId(project.id)
  const status = qaRegulationProjectStatusByDccId.value.get(dccProjectCodeId)
  if (!status?.productionReady && !status?.currentVersionId) {
    return
  }
  qaCurrentPublishedVersionLoading.value = true
  try {
    const publishedVersion = await QcTemplateApi.getPublishedQaRegulationVersion(dccProjectCodeId)
    if (loadSerial !== qaCurrentPublishedVersionLoadSerial) {
      return
    }
    if (
      resolveDccProjectId(publishedVersion.dccProjectCodeId) !== dccProjectCodeId ||
      publishedVersion.lifecycleStatus !== 'PUBLISHED' || publishedVersion.missingFields?.length
    ) {
      throw new Error('已发布 QA 规程版本与当前 DCC 项目状态不一致')
    }
    qaCurrentPublishedVersion.value = publishedVersion
  } catch (error) {
    if (loadSerial === qaCurrentPublishedVersionLoadSerial) {
      qaCurrentPublishedVersionLoadError.value =
        '已发布版本加载失败：' + resolveDccProjectCodeErrorMessage(error)
    }
    throw error
  } finally {
    if (loadSerial === qaCurrentPublishedVersionLoadSerial) {
      qaCurrentPublishedVersionLoading.value = false
    }
  }
}

const loadQaRegulationVersionOptions = async (dccProjectCodeId: number | string) => {
  const loadSerial = ++qaRegulationVersionOptionsLoadSerial
  qaRegulationVersionOptions.value = []
  qaRegulationVersionOptionsLoadError.value = ''
  qaRegulationVersionOptionsLoading.value = true
  try {
    const versions = await QcTemplateApi.listQaRegulationVersions(dccProjectCodeId)
    if (loadSerial !== qaRegulationVersionOptionsLoadSerial) {
      return
    }
    qaRegulationVersionOptions.value = versions
    if (
      selectedQaRegulationVersionId.value &&
      !versions.some(
        (version) => Number(version.versionId) === Number(selectedQaRegulationVersionId.value)
      )
    ) {
      selectedQaRegulationVersionId.value = undefined
    }
  } catch (error) {
    if (loadSerial === qaRegulationVersionOptionsLoadSerial) {
      qaRegulationVersionOptionsLoadError.value =
        'QA 规程版本列表加载失败：' + resolveDccProjectCodeErrorMessage(error)
      dccProjectCodeLoadError.value = qaRegulationVersionOptionsLoadError.value
    }
    throw error
  } finally {
    if (loadSerial === qaRegulationVersionOptionsLoadSerial) {
      qaRegulationVersionOptionsLoading.value = false
    }
  }
}

const loadCommonRegulationVersionOptions = async () => {
  commonRegulationVersionOptionsLoading.value = true
  commonRegulationVersionOptionsLoadError.value = ''
  try {
    const [versionOptions, setVersionOptions, sets] = await Promise.all([
      QcTemplateApi.listCommonRegulationPublishedVersions(),
      QcTemplateApi.listCommonRegulationPublishedSetVersions(),
      QcTemplateApi.listCommonRegulationSets()
    ])
    commonRegulationVersionOptions.value = versionOptions
    commonRegulationSetVersionOptions.value = setVersionOptions
    commonRegulationSets.value = sets
    synchronizeCommonRegulationSetSelection(sets)
  } catch (error) {
    commonRegulationVersionOptionsLoadError.value =
      '通用检验规程套列表加载失败：' + resolveDccProjectCodeErrorMessage(error)
    throw error
  } finally {
    commonRegulationVersionOptionsLoading.value = false
  }
}

const addCommonRegulationBindingRow = () => {
  commonRegulationBindingRows.value.push({ rowKey: ++commonRegulationBindingRowSerial })
}

const removeCommonRegulationBindingRow = (rowKey: number) => {
  commonRegulationBindingRows.value = commonRegulationBindingRows.value.filter(
    (row) => row.rowKey !== rowKey
  )
}

const changeCommonRegulationBindingRow = (row: CommonRegulationBindingRow, versionId: number) => {
  const option = commonRegulationVersionOptions.value.find(
    (candidate) => candidate.commonRegulationVersionId === versionId
  )
  if (!option) throw new Error('所选通用规程版本不存在，请刷新后重试')
  Object.assign(row, option)
}

const loadCurrentCommonRegulationBinding = async (dccProjectCodeId: number | string) => {
  const loadSerial = ++commonRegulationBindingLoadSerial
  commonRegulationBindingLoading.value = true
  commonRegulationBindingLoadError.value = ''
  currentCommonRegulationBinding.value = undefined
  commonRegulationBindingRows.value = []
  try {
    const binding = await QcTemplateApi.getCurrentCommonRegulationBinding(dccProjectCodeId)
    let members: Partial<QaCommonRegulationVersionOptionVO>[] = []
    if (binding?.commonRegulationSetId) {
      const set = await QcTemplateApi.getCommonRegulationSet(binding.commonRegulationSetId)
      const version = set.versions.find((item) => item.id === binding.commonRegulationSetVersionId)
      if (!version || !version.members.length)
        throw new Error('当前绑定的通用规程套版本或成员不存在')
      members = version.members
    } else if (binding) {
      members = [binding]
    }
    if (loadSerial !== commonRegulationBindingLoadSerial) return
    currentCommonRegulationBinding.value = binding || undefined
    members.forEach((member) =>
      resolvePositiveId(member.commonRegulationVersionId, '通用规程版本 ID')
    )
    commonRegulationBindingRows.value = members.map((member) => ({
      ...member,
      rowKey: ++commonRegulationBindingRowSerial
    }))
  } catch (error) {
    if (loadSerial === commonRegulationBindingLoadSerial) {
      commonRegulationBindingLoadError.value =
        '通用检验规程绑定加载失败：' + resolveDccProjectCodeErrorMessage(error)
    }
    throw error
  } finally {
    if (loadSerial === commonRegulationBindingLoadSerial) {
      commonRegulationBindingLoading.value = false
    }
  }
}

const reloadCommonRegulationSets = async () => {
  commonRegulationSetLoading.value = true
  try {
    const [setVersionOptions, sets] = await Promise.all([
      QcTemplateApi.listCommonRegulationPublishedSetVersions(),
      QcTemplateApi.listCommonRegulationSets()
    ])
    commonRegulationSetVersionOptions.value = setVersionOptions
    commonRegulationSets.value = sets
    synchronizeCommonRegulationSetSelection(sets)
  } catch (error) {
    ElMessage.error('通用规程套加载失败：' + resolveDccProjectCodeErrorMessage(error))
    throw error
  } finally {
    commonRegulationSetLoading.value = false
  }
}

const openCommonRegulationSetDialog = (set?: QaCommonRegulationSetVO) => {
  commonRegulationSetForm.id = set?.id
  commonRegulationSetForm.setCode = set?.setCode || ''
  commonRegulationSetForm.setName = set?.setName || ''
  commonRegulationSetForm.setStatus = set?.setStatus || 'ENABLED'
  commonRegulationSetForm.remark = set?.remark || ''
  commonRegulationSetDialogVisible.value = true
}

const saveCommonRegulationSet = async () => {
  commonRegulationSetSaving.value = true
  try {
    const saved = await QcTemplateApi.saveCommonRegulationSet(commonRegulationSetForm)
    commonRegulationSetDialogVisible.value = false
    await reloadCommonRegulationSets()
    selectedCommonRegulationSetId.value = saved.id
    ElMessage.success('通用规程套已保存')
  } catch (error) {
    ElMessage.error('通用规程套保存失败：' + resolveDccProjectCodeErrorMessage(error))
  } finally {
    commonRegulationSetSaving.value = false
  }
}

const deleteCommonRegulationSet = async (set: QaCommonRegulationSetVO) => {
  if (!set.id) {
    throw new Error('未选择有效的通用规程套')
  }
  await ElMessageBox.confirm('删除套前必须先删除其下全部套版本。是否继续？', '删除通用规程套', {
    type: 'warning'
  })
  await QcTemplateApi.deleteCommonRegulationSet(set.id)
  await reloadCommonRegulationSets()
  ElMessage.success('通用规程套已删除')
}

const openCommonRegulationSetVersionDialog = (
  set: QaCommonRegulationSetVO,
  version?: QaCommonRegulationSetVO['versions'][number]
) => {
  if (!set.id) {
    throw new Error('未选择有效的通用规程套')
  }
  if (version && !canEditCommonSetVersion(version)) {
    ElMessage.warning('已发布通用规程套版本不可原地编辑，请新建草稿版本后发布')
    return
  }
  commonRegulationSetVersionForm.id = version?.id
  commonRegulationSetVersionForm.setId = set.id
  commonRegulationSetVersionForm.versionNo = version?.versionNo || ''
  commonRegulationSetVersionForm.lifecycleStatus =
    version?.lifecycleStatus === 'PUBLISHED' ? 'PUBLISHED' : 'DRAFT'
  commonRegulationSetVersionForm.effectiveDate = version?.effectiveDate || ''
  commonRegulationSetVersionForm.remark = version?.remark || ''
  commonRegulationSetVersionForm.members = version?.members?.length
    ? version.members.map((member, index) => ({
        commonRegulationVersionId: member.commonRegulationVersionId,
        sort: member.sort ?? (index + 1) * 10,
        memberRole: member.memberRole || '',
        remark: member.remark || ''
      }))
    : [{ commonRegulationVersionId: 0, sort: 10, memberRole: '', remark: '' }]
  commonRegulationSetVersionDialogVisible.value = true
}

const openCommonRegulationDraftDialog = () => {
  const set = selectedCommonRegulationSet.value
  if (!set) {
    ElMessage.warning('请先选择通用规程套')
    return
  }
  const selectedVersion = selectedCommonRegulationSetVersionPreview.value
  openCommonRegulationSetVersionDialog(
    set,
    selectedVersion?.lifecycleStatus === 'DRAFT' ? selectedVersion : undefined
  )
  commonRegulationSetVersionForm.lifecycleStatus = 'DRAFT'
}

const openCommonRegulationPublishDialog = () => {
  const set = selectedCommonRegulationSet.value
  const selectedVersion = selectedCommonRegulationSetVersionPreview.value
  if (!set || !selectedVersion || selectedVersion.lifecycleStatus !== 'DRAFT') {
    ElMessage.warning('请选择草稿版本后发布')
    return
  }
  openCommonRegulationSetVersionDialog(set, selectedVersion)
  commonRegulationSetVersionForm.lifecycleStatus = 'PUBLISHED'
}

const addCommonRegulationSetVersionMember = () => {
  commonRegulationSetVersionForm.members.push({
    commonRegulationVersionId: 0,
    sort: (commonRegulationSetVersionForm.members.length + 1) * 10,
    memberRole: '',
    remark: ''
  })
}

const removeCommonRegulationSetVersionMember = (index: number) => {
  commonRegulationSetVersionForm.members.splice(index, 1)
}

const saveCommonRegulationSetVersion = async () => {
  commonRegulationSetSaving.value = true
  try {
    const payload = {
      ...commonRegulationSetVersionForm,
      members: commonRegulationSetVersionForm.members.map((member) => ({
        ...member,
        commonRegulationVersionId: resolvePositiveId(
          member.commonRegulationVersionId,
          '通用检验规程版本'
        )
      }))
    }
    const saved = await QcTemplateApi.saveCommonRegulationSetVersion(payload)
    commonRegulationSetVersionDialogVisible.value = false
    await reloadCommonRegulationSets()
    selectedCommonRegulationSetId.value = saved.setId
    selectedCommonRegulationSetVersionPreviewId.value = saved.id
    ElMessage.success('通用规程套版本已保存')
  } catch (error) {
    ElMessage.error('通用规程套版本保存失败：' + resolveDccProjectCodeErrorMessage(error))
  } finally {
    commonRegulationSetSaving.value = false
  }
}

const saveCommonRegulationItemsVersion = async () => {
  commonRegulationItemsSaving.value = true
  try {
    const payload = await buildCommonRegulationItemsUpgradePayload()
    const saved = await QcTemplateApi.upgradeCommonRegulationSetItems(payload)
    await loadCommonRegulationVersionOptions()
    selectedCommonRegulationSetId.value = saved.setId
    selectedCommonRegulationSetVersionPreviewId.value = saved.id
    ElMessage.success(`通用检验规程套已保存并升版为 ${saved.versionNo}`)
  } catch (error) {
    ElMessage.error('通用检验项目保存升版失败：' + resolveDccProjectCodeErrorMessage(error))
  } finally {
    commonRegulationItemsSaving.value = false
  }
}

const deleteCommonRegulationSetVersion = async (
  version: QaCommonRegulationSetVO['versions'][number]
) => {
  if (!version.id) {
    throw new Error('未选择有效的通用规程套版本')
  }
  if (!canEditCommonSetVersion(version)) {
    ElMessage.warning('非草稿通用规程套版本不可删除')
    return
  }
  await ElMessageBox.confirm('删除套版本后，不能再被产品绑定。是否继续？', '删除通用规程套版本', {
    type: 'warning'
  })
  await QcTemplateApi.deleteCommonRegulationSetVersion(version.id)
  await reloadCommonRegulationSets()
  ElMessage.success('通用规程套版本已删除')
}

const handleQaRegulationVersionChange = async (versionId?: number, discardConfirmed = false) => {
  if (qaEquipmentDirtyRows.size) {
    selectedQaRegulationVersionId.value = loadedQaVersionId.value
    ElMessage.warning('设备配置尚未保存，请先保存后切换版本')
    return
  }
  if (versionId === loadedQaVersionId.value && !discardConfirmed) return
  if (!discardConfirmed && !confirmDiscardQaContent()) {
    selectedQaRegulationVersionId.value = loadedQaVersionId.value
    return
  }
  if (!versionId || !selectedDccProjectCode.value) {
    return
  }
  const dccProjectCodeId = resolveDccProjectId(selectedDccProjectCode.value.id)
  const selectedVersion = qaRegulationVersionOptions.value.find(
    (version) => Number(version.versionId) === Number(versionId)
  )
  if (!selectedVersion) {
    throw new Error('指定的 QA 规程版本不存在')
  }
  qaCurrentConfigurationLoading.value = true
  qaCurrentConfigurationLoadError.value = ''
  try {
    const configuration = await QcTemplateApi.getPublishedQaRegulationVersion(
      dccProjectCodeId,
      versionId
    )
    if (!configuration || Number(configuration.publishedVersionId) !== Number(versionId)) {
      throw new Error('后端返回的 QA 规程版本与所选版本不一致')
    }
    await loadCurrentCommonRegulationBinding(dccProjectCodeId)
    if (
      configuration.lifecycleStatus !== 'DRAFT' &&
      configuration.commonRegulationVersions == null
    ) {
      commonRegulationBindingRows.value = []
      commonRegulationBindingLoadError.value =
        '该历史版本未记录关联快照，无法还原当时的关联；请重新选择项目以编辑当前正式绑定'
    }
    applyQaRegulationConfiguration(configuration)
    if (shouldLoadQaEquipmentBindingsForSelectedVersion(configuration)) {
      await loadQaEquipmentBindings(dccProjectCodeId)
    }
  } catch (error) {
    qaCurrentConfigurationLoadError.value =
      'QA 规程版本加载失败：' + resolveDccProjectCodeErrorMessage(error)
    ElMessage.error(qaCurrentConfigurationLoadError.value)
    throw error
  } finally {
    qaCurrentConfigurationLoading.value = false
  }
}

const loadCurrentQaRegulation = async (dccProjectCodeId: number | string) => {
  const loadSerial = ++qaCurrentConfigurationLoadSerial
  qaCurrentConfigurationLoading.value = true
  qaCurrentConfigurationLoadError.value = ''
  resetQaRegulationConfiguration(dccProjectCodeId)
  try {
    const configuration = await QcTemplateApi.getCurrentQaRegulation(dccProjectCodeId)
    if (loadSerial !== qaCurrentConfigurationLoadSerial) {
      return
    }
    if (configuration) {
      applyQaRegulationConfiguration(configuration)
      await loadQaEquipmentBindings(dccProjectCodeId)
    }
  } catch (error) {
    if (loadSerial === qaCurrentConfigurationLoadSerial) {
      qaCurrentConfigurationLoadError.value =
        'QA 规程加载失败：' + resolveDccProjectCodeErrorMessage(error)
      dccProjectCodeLoadError.value = qaCurrentConfigurationLoadError.value
    }
    throw error
  } finally {
    if (loadSerial === qaCurrentConfigurationLoadSerial) {
      qaCurrentConfigurationLoading.value = false
    }
  }
}

const readLastDccProjectCodeSelectionId = () => {
  const rawId = readPreference('config.project')
  return rawId && rawId !== 'none' ? resolveDccProjectId(rawId) : undefined
}

const copySelectedDccProjectCode = async () => {
  if (!selectedDccProjectCodeLabel.value) {
    ElMessage.warning('请先选择 DCC 项目代码')
    return
  }
  await copyQaProjectSelectionToClipboard(selectedDccProjectCodeLabel.value)
  ElMessage.success('DCC 项目代码已复制')
}

const selectDccProjectCode = async (project?: DccProjectCodeRespVO) => {
  if (qaEquipmentDirtyRows.size) {
    ElMessage.warning('设备配置尚未保存，请先保存后切换项目')
    return
  }
  selectedDccProjectCode.value = project
  if (!project) {
    ++commonRegulationBindingLoadSerial
    commonRegulationBindingLoading.value = false
    resetQaRegulationConfiguration()
    qaCurrentPublishedVersion.value = undefined
    qaRegulationVersionOptions.value = []
    qaRegulationVersionOptionsLoadError.value = ''
    currentCommonRegulationBinding.value = undefined
    commonRegulationBindingRows.value = []
    savedQaContent.value = qaContentSnapshot()
    commonRegulationBindingLoadError.value = ''
    return
  }
  const dccProjectCodeId = resolveDccProjectId(project.id)
  qaRegulationDraft.dccProjectCodeId = dccProjectCodeId
  await Promise.all([
    loadCurrentCommonRegulationBinding(dccProjectCodeId).then(() => {
      if (selectedDccProjectCode.value && resolveDccProjectId(selectedDccProjectCode.value.id) === dccProjectCodeId) {
        return loadCurrentQaRegulation(dccProjectCodeId)
      }
    }),
    loadCurrentPublishedQaRegulationVersion(project),
    loadQaRegulationVersionOptions(dccProjectCodeId)
  ])
}

const handleDccProjectCodeChange = async (projectId?: number | string) => {
  if (qaEquipmentDirtyRows.size) { qaRegulationDraft.dccProjectCodeId = selectedDccProjectCode.value ? resolveDccProjectId(selectedDccProjectCode.value.id) : undefined; ElMessage.warning('请先保存设备配置后切换项目'); return }
  if (!confirmDiscardQaContent()) {
    qaRegulationDraft.dccProjectCodeId = selectedDccProjectCode.value ? resolveDccProjectId(selectedDccProjectCode.value.id) : undefined
    return
  }
  if (!projectId) {
    await selectDccProjectCode()
    return
  }
  const project =
    dccProjectCodeOptions.value.find((option) => resolveDccProjectId(option.id) === resolveDccProjectId(projectId)) ||
    (await getProjectCode(projectId))
  if (!project || project.status !== DCC_PROJECT_CODE_STATUS_ENABLE) {
    throw new Error('指定的 DCC 项目代码不存在或已停用')
  }
  dccProjectCodeOptions.value = mergeDccProjectCodeOptions([
    project,
    ...dccProjectCodeOptions.value
  ])
  await selectDccProjectCode(project)
}

const chooseDccProjectCode = async (id?: number | string) => {
  await handleDccProjectCodeChange(id)
  const current = selectedDccProjectCode.value?.id
  if (id && String(current) === String(id)) rememberPreference('config.project', String(current))
  if (!id && !current) rememberPreference('config.project', 'none')
}

const handleDccProjectCodeVisibleChange = (visible: boolean) => {
  if (visible && dccProjectCodeOptions.value.length === 0) {
    void loadDccProjectCodeOptions()
  }
}

const retryLoadDccProjectCodes = async () => {
  try {
    await loadDccProjectCodeOptions()
  } catch (error) {
    ElMessage.error(resolveDccProjectCodeErrorMessage(error))
  }
}

const resetQaWordImportDialog = () => {
  if (qaWordImportSubmitting.value) {
    return
  }
  qaWordImportFile.value = undefined
  qaWordImportFileList.value = []
  qaWordImportDccProjectCodeId.value = undefined
  qaWordImportOwnerModule.value = 'MES_QA'
}

const openQaWordImportDialog = () => {
  if (qaEquipmentAutoSaving.value) return
  if (qaEquipmentDirtyRows.size) { ElMessage.warning('设备配置尚未保存，请先保存或放弃设备修改'); return }
  qaWordImportFile.value = undefined
  qaWordImportFileList.value = []
  qaWordImportDccProjectCodeId.value = qaRegulationDraft.dccProjectCodeId
  qaWordImportOwnerModule.value = 'MES_QA'
  qaWordImportDialogVisible.value = true
  if (dccProjectCodeOptions.value.length === 0) {
    void loadDccProjectCodeOptions().catch((error) => {
      ElMessage.error('DCC 项目代码加载失败：' + resolveDccProjectCodeErrorMessage(error))
    })
  }
}

const openCommonQaWordImportDialog = () => {
  qaWordImportFile.value = undefined
  qaWordImportFileList.value = []
  qaWordImportDccProjectCodeId.value = undefined
  qaWordImportOwnerModule.value = 'MES_QA_COMMON'
  qaWordImportDialogVisible.value = true
  if (dccProjectCodeOptions.value.length === 0) {
    void loadDccProjectCodeOptions().catch((error) => {
      ElMessage.error('DCC 项目代码加载失败：' + resolveDccProjectCodeErrorMessage(error))
    })
  }
}

const handleQaWordImportFileChange = (uploadFile: UploadFile) => {
  const rawFile = uploadFile.raw
  if (!rawFile || !uploadFile.name.toLowerCase().endsWith('.docx')) {
    qaWordImportFile.value = undefined
    qaWordImportFileList.value = []
    ElMessage.error('仅支持 .docx QA 模板文件')
    return
  }
  qaWordImportFile.value = rawFile
}

const handleQaWordImportFileRemove = () => {
  qaWordImportFile.value = undefined
}

const handleQaWordImportFileExceed = () => {
  ElMessage.warning('每次只能解析一个 QA 模板文件')
}

const handleQaWordImportProjectVisibleChange = (visible: boolean) => {
  if (visible && dccProjectCodeOptions.value.length === 0) {
    void loadDccProjectCodeOptions().catch((error) => {
      ElMessage.error('DCC 项目代码加载失败：' + resolveDccProjectCodeErrorMessage(error))
    })
  }
}

const submitQaWordImport = async () => {
  if (qaWordImportSubmitting.value) return
  if (qaEquipmentAutoSaving.value) {
    ElMessage.warning('设备配置正在保存，请稍后再导入')
    return
  }
  if (qaEquipmentDirtyRows.size) { ElMessage.warning('设备配置尚未保存，请先保存或放弃设备修改'); return }
  let savedResult: QaInspectionRegulationImportRespVO | undefined
  try {
    if (!qaWordImportFile.value) {
      throw new Error('请选择需要解析的 .docx QA 模板文件')
    }
    const dccProjectCodeId = resolveDccProjectId(qaWordImportDccProjectCodeId.value)
    const formData = new FormData()
    formData.append('file', qaWordImportFile.value)
    formData.append('dccProjectCodeId', String(dccProjectCodeId))

    qaWordImportSubmitting.value = true
    const importOwnerModule = qaWordImportOwnerModule.value
    const importCommonRegulation = importOwnerModule === 'MES_QA_COMMON'
    if (!importCommonRegulation && !confirmDiscardQaContent()) return
    savedResult = await QcTemplateApi.importQaRegulationWordDraft(formData, {
      ownerModule: importOwnerModule,
      publishAfterImport: importCommonRegulation
    })
    const project =
      dccProjectCodeOptions.value.find((option) => resolveDccProjectId(option.id) === dccProjectCodeId) ||
      (await getProjectCode(dccProjectCodeId))
    if (!project || project.status !== DCC_PROJECT_CODE_STATUS_ENABLE) {
      throw new Error('导入已保存，但绑定的 DCC 项目已停用或不存在')
    }
    dccProjectCodeOptions.value = mergeDccProjectCodeOptions([
      project,
      ...dccProjectCodeOptions.value
    ])
    if (importCommonRegulation) {
      await loadCommonRegulationVersionOptions()
      qaWordImportDialogVisible.value = false
      const routeText = savedResult.route === 'CREATE' ? '新建' : '升版'
      ElMessage.success(
        `通用检验规程${routeText}并发布完成：${savedResult.versionNo}，` +
          `${savedResult.processCount} 个工序、${savedResult.itemCount} 个检验项目`
      )
      return
    }
    const statusMap = new Map(qaRegulationProjectStatusByDccId.value)
    const currentStatus = statusMap.get(dccProjectCodeId)
    statusMap.set(dccProjectCodeId, {
      dccProjectCodeId,
      configured: true,
      ...currentStatus,
      regulationCount: currentStatus?.regulationCount || 1,
      regulationId: savedResult.regulationId,
      currentVersionId: currentStatus?.currentVersionId,
      regulationCode: savedResult.regulationCode,
      regulationName: savedResult.regulationName,
      lifecycleStatus: currentStatus?.currentVersionId ? 'PUBLISHED' : 'DRAFT'
    })
    qaRegulationProjectStatusByDccId.value = statusMap
    await selectDccProjectCode(project)
    qaActiveTab.value = 'items'
    qaWordImportDialogVisible.value = false
    const routeText = savedResult.route === 'CREATE' ? '新建' : '升版'
    ElMessage.success(
      `QA 模板解析完成，${routeText}草稿 ${savedResult.versionNo} 已保存：` +
        `${savedResult.processCount} 个工序、${savedResult.itemCount} 个检验项目`
    )
  } catch (error) {
    const prefix = savedResult ? 'QA 草稿已保存，但页面刷新失败：' : 'QA 模板解析失败：'
    ElMessage.error(prefix + resolveDccProjectCodeErrorMessage(error))
    if (savedResult) {
      qaWordImportDialogVisible.value = false
    }
  } finally {
    qaWordImportSubmitting.value = false
  }
}

const resetQaRegulationForTesting = async () => {
  if (qaEquipmentAutoSaving.value) return
  if (qaEquipmentDirtyRows.size) { ElMessage.warning('设备配置尚未保存，请先保存或放弃设备修改'); return }
  let resetCompleted = false
  try {
    const dccProjectCodeId = resolveDccProjectId(qaRegulationDraft.dccProjectCodeId)
    const projectLabel = selectedDccProjectCodeLabel.value || String(dccProjectCodeId)
    await ElMessageBox.confirm(
      `将清空“${projectLabel}”当前 QA 规程草稿和已发布版本，仅用于测试阶段重新导入同版本模板。` +
        '如果该规程已被活跃订单或 PQC 检验任务引用，后端会拒绝重置。',
      '重置 QA 规程',
      {
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
        type: 'warning',
        distinguishCancelAndClose: true
      }
    )
    qaRegulationResetting.value = true
    const result = await QcTemplateApi.resetQaRegulationForTesting(dccProjectCodeId)
    resetCompleted = true
    resetQaRegulationConfiguration(dccProjectCodeId)
    qaCurrentPublishedVersion.value = undefined
    qaCurrentPublishedVersionLoadError.value = ''
    qaCurrentPublishedVersionLoading.value = false
    qaActiveTab.value = 'overview'
    const statusMap = new Map(qaRegulationProjectStatusByDccId.value)
    statusMap.set(dccProjectCodeId, {
      dccProjectCodeId,
      configured: false,
      regulationCount: 0,
      lifecycleStatus: undefined
    })
    qaRegulationProjectStatusByDccId.value = statusMap
    if (selectedDccProjectCode.value) {
      await selectDccProjectCode(selectedDccProjectCode.value)
    }
    ElMessage.success(
      `测试重置完成：已清理 ${result.versionCount} 个版本、` +
        `${result.processCount} 个工序、${result.itemCount} 条检验项目`
    )
  } catch (error) {
    if (error === 'cancel' || error === 'close') {
      return
    }
    const prefix = resetCompleted ? 'QA 规程已重置，但页面刷新失败：' : 'QA 规程重置失败：'
    await ElMessageBox.alert(prefix + resolveDccProjectCodeErrorMessage(error),
      resetCompleted ? '重置已完成，页面刷新失败' : '测试重置未执行', {
        type: 'error',
        confirmButtonText: '知道了',
        closeOnClickModal: false,
        closeOnPressEscape: false,
        showClose: false
      })
  } finally {
    qaRegulationResetting.value = false
  }
}

const resolveInitialDccProjectCodeId = () => {
  const queryValue = Array.isArray(route.query.dccProjectCodeId)
    ? route.query.dccProjectCodeId[0]
    : route.query.dccProjectCodeId
  return queryValue
    ? resolveDccProjectId(queryValue)
    : readLastDccProjectCodeSelectionId()
}

const initializeQaRegulationPage = async () => {
  await Promise.all([loadDccProjectCodeOptions(), loadQaMachineryOptions()])
  const projectId = resolveInitialDccProjectCodeId()
  if (projectId && !route.query.dccProjectCodeId) {
    const rememberedProject = dccProjectCodeOptions.value.find(
      (project) => resolveDccProjectId(project.id) === projectId
    )
    if (!rememberedProject) {
      await selectDccProjectCode()
      ElMessage.warning('上次选择的 DCC 项目已停用或不在当前访问范围内，请重新选择项目')
      return
    }
  }
  if (projectId) {
    await handleDccProjectCodeChange(projectId)
  }
}

const initializeCommonRegulationWorkspace = async () => {
  if (props.workspace === 'common' && route.query.view === 'published') {
    commonRegulationActiveTab.value = 'published'
  }
  await loadCommonRegulationVersionOptions()
  if (props.workspace === 'common' && route.query.commonRegulationSetId) {
    const setId = resolvePositiveId(route.query.commonRegulationSetId, '通用规程套 ID')
    if (!commonRegulationSets.value.some((set) => set.id === setId)) {
      throw new Error('指定的通用规程套不存在或无权查看')
    }
    handleCommonRegulationSetSwitch(setId)
    commonRegulationActiveTab.value = 'overview'
  }
}

watch(
  () => [route.path, route.query.dccProjectCodeId],
  () => {
    if (
      props.workspace !== 'qa' ||
      route.path !== '/mes/pro/process-pool/qa-regulation' ||
      !route.query.dccProjectCodeId
    ) {
      return
    }
    void handleDccProjectCodeChange(resolveInitialDccProjectCodeId()).catch((error) => {
      dccProjectCodeLoadError.value = resolveDccProjectCodeErrorMessage(error)
      ElMessage.error(dccProjectCodeLoadError.value)
    })
  }
)

watch(
  () => [route.path, route.query.commonRegulationSetId, route.query.view],
  () => {
    if (props.workspace !== 'common' || route.path !== '/mes/pro/process-pool/common-regulation') {
      return
    }
    void initializeCommonRegulationWorkspace().catch((error) => {
      ElMessage.error(resolveDccProjectCodeErrorMessage(error))
    })
  }
)

onMounted(() => {
  if (props.workspace === 'qa') {
    void initializeQaRegulationPage().catch((error) => {
      const message = resolveDccProjectCodeErrorMessage(error)
      dccProjectCodeLoadError.value = message
      ElMessage.error(message)
    })
  }
  void initializeCommonRegulationWorkspace().catch((error) => {
    ElMessage.error(resolveDccProjectCodeErrorMessage(error))
  })
})

const formatQaItemSamplingPlan = (item: QaRegulationItem) =>
  item.samplingPlanText?.trim() || '未填写抽样方案'

const handleQaFirstInspectionEnabledChange = (item: QaRegulationItem) => {
  if (!item.firstInspectionEnabled) {
    item.firstInspectionQuantity = undefined
  }
}

const handleQaPatrolInspectionEnabledChange = (item: QaRegulationItem) => {
  if (!item.patrolInspectionEnabled) {
    item.inspectionLevel = undefined
  }
}

const addQaRegulationItem = () => {
  if (qaEquipmentAutoSaving.value) return
  const nextSort = qaRegulationItems.value.length + 1
  qaRegulationItems.value.push({
    processCode: '',
    processName: '',
    processSort: nextSort,
    itemSort: 1,
    itemCode: '',
    itemName: '',
    inspectionMethod: '',
    inspectionTool: '',
    samplingPlanText: '',
    finalInspectionEnabled: false,
    firstInspectionEnabled: false,
    firstInspectionQuantity: undefined,
    patrolInspectionEnabled: false,
    inspectionLevel: undefined,
    standardText: '',
    failureRule: '',
    sourceNote: '',
    equipmentOptions: []
  })
  qaItemsQuery.pageNo = Math.ceil(qaRegulationItems.value.length / qaItemsQuery.pageSize)
}

const removeQaRegulationItemByRow = (row: QaRegulationItem) => {
  if (qaEquipmentAutoSaving.value) return
  const index = qaRegulationItems.value.indexOf(row)
  if (index >= 0) {
    qaEquipmentDirtyRows.delete(row)
    qaEquipmentBaseline.delete(row)
    qaRegulationItems.value.splice(index, 1)
    keepQaLocalPageInRange(qaItemsQuery, qaRegulationItems.value.length)
  }
}

const removeCommonRegulationItemByRow = (row: CommonRegulationItem) => {
  const index = commonRegulationItems.value.indexOf(row)
  if (index >= 0) {
    commonRegulationItems.value.splice(index, 1)
    keepQaLocalPageInRange(commonRegulationItemsQuery, commonRegulationItems.value.length)
  }
}

const buildQaRegulationSaveItem = (
  item: QaRegulationItem,
  itemSort: number,
  draftOnly = false
): QaInspectionRegulationDraftItemVO => {
  const itemName = resolveRequiredText(item.itemName, '检验项目名称')
  const inspectionConfiguration = resolveQaItemInspectionPayload(
    item,
    item.finalInspectionEnabled,
    itemName,
    draftOnly
  )
  const content = (value: string | undefined, label: string) => draftOnly
    ? value?.trim() || undefined
    : resolveRequiredText(value, itemName + label)
  if (!draftOnly && !item.resultType) throw new Error(itemName + '请选择结果类型')
  return {
    itemSort,
    itemCode: resolveRequiredText(item.itemCode, itemName + '编码'),
    itemName,
    inspectionMethod: content(item.inspectionMethod, '检验方法'),
    inspectionTool: content(item.inspectionTool, '检验器具及设备'),
    equipmentRequired: item.equipmentRequired,
    equipmentUnboundReason: item.equipmentUnboundReason?.trim() || undefined,
    samplingPlanText: content(item.samplingPlanText, '抽样方案'),
    standardText: content(item.standardText, '接受标准'),
    standardLowerLimit: item.resultType === 'NUMERIC' ? item.lowerLimit : undefined,
    standardUpperLimit: item.resultType === 'NUMERIC' ? item.upperLimit : undefined,
    standardUnit: item.standardUnit,
    standardPrecision: item.standardPrecision,
    resultType: item.resultType,
    applicableInspectionTypes: inspectionConfiguration.applicableInspectionTypes,
    firstInspectionQuantity: inspectionConfiguration.firstInspectionQuantity,
    finalInspectionQuantity: inspectionConfiguration.finalInspectionQuantity,
    inspectionLevel: inspectionConfiguration.inspectionLevel,
    aql: inspectionConfiguration.aql,
    critical: item.critical,
    failureRule: item.failureRule.trim() || undefined,
    sourceNote: item.sourceNote.trim() || undefined,
    sourceOriginalPage: item.sourceOriginalPage,
    sourceOriginalItem: item.sourceOriginalItem?.trim() || undefined,
    sourceOriginalExcerpt: item.sourceOriginalExcerpt?.trim() || undefined,
    sourceOriginalMethod: item.sourceOriginalMethod?.trim() || undefined
  }
}

// 排序和保存共用分组规则。只新建分组数组，保留原行对象及其设备编辑状态。
const groupQaRegulationItems = () => {
  const groups = new Map<
    string,
    { code: string; name: string; sort: number; items: QaRegulationItem[] }
  >()
  qaRegulationItems.value.forEach((item, index) => {
    const code = resolveRequiredText(item.processCode, '第 ' + (index + 1) + ' 行 QA 工序编码')
    const name = resolveRequiredText(item.processName, '第 ' + (index + 1) + ' 行 QA 工序名称')
    const existing = groups.get(code)
    if (existing && existing.name !== name) {
      throw new Error('QA 工序编码 ' + code + ' 对应了多个工序名称')
    }
    const group = existing || {
      code,
      name,
      sort: item.processSort || groups.size + 1,
      items: []
    }
    group.items.push(item)
    groups.set(code, group)
  })
  if (groups.size === 0) {
    throw new Error('至少需要一个 QA 工序和检验项目')
  }
  return Array.from(groups.values()).sort((left, right) => left.sort - right.sort)
}

const buildQaRegulationProcesses = (draftOnly = false): QaInspectionRegulationDraftReqVO['processes'] =>
  groupQaRegulationItems().map((group, processIndex) => ({
    processCode: group.code,
    processName: group.name,
    sort: processIndex + 1,
    items: group.items.map((item, itemIndex) => buildQaRegulationSaveItem(item, itemIndex + 1, draftOnly))
  }))

const qaOrderVisible = ref(false)
const qaOrderGroups = ref<ReturnType<typeof groupQaRegulationItems>>([])
const canEditLoadedQaDraft = computed(() =>
  Boolean(selectedDccProjectCode.value) &&
  hasPermission(['mes:qc-template:update']) &&
  qaRegulationDraft.lifecycleStatus === 'DRAFT' &&
  selectedQaRegulationVersionStatus.value === 'DRAFT' &&
  loadedQaVersionId.value != null && selectedQaRegulationVersionId.value === loadedQaVersionId.value &&
  !qaCurrentConfigurationLoading.value && !qaCurrentConfigurationLoadError.value &&
  !qaRegulationVersionOptionsLoading.value && !qaRegulationVersionOptionsLoadError.value &&
  !qaRegulationSaving.value && !qaRegulationPublishing.value &&
  !qaRegulationResetting.value && !qaEquipmentAutoSaving.value
)
const canAdjustQaOrder = computed(
  () => canEditLoadedQaDraft.value && qaRegulationItems.value.length > 1
)
watch([qaRegulationItems, canAdjustQaOrder], () => {
  qaOrderVisible.value = false
})

const openQaOrderDialog = () => {
  if (!canAdjustQaOrder.value) return
  try {
    qaOrderGroups.value = groupQaRegulationItems()
    qaOrderVisible.value = true
  } catch (error) {
    ElMessage.warning(resolveDccProjectCodeErrorMessage(error))
  }
}

const moveQaOrderEntry = (entries: unknown[], index: number, offset: -1 | 1) => {
  const target = index + offset
  if (index < 0 || index >= entries.length || target < 0 || target >= entries.length) return
  const [entry] = entries.splice(index, 1)
  entries.splice(target, 0, entry)
}

const applyQaOrder = () => {
  if (!qaOrderVisible.value || !canAdjustQaOrder.value) return
  qaRegulationItems.value = qaOrderGroups.value.flatMap((group, processIndex) =>
    group.items.map((item, itemIndex) => {
      item.processSort = processIndex + 1
      item.itemSort = itemIndex + 1
      return item
    })
  )
  qaItemsQuery.pageNo = 1
  qaOrderVisible.value = false
  ElMessage.info('顺序已调整，请点击“保存草稿”保留修改。')
}

const buildCommonRegulationItemEquipmentOptions = (
  item: QaRegulationItem,
  itemName: string
): QaInspectionRegulationItemEquipmentVO[] =>
  item.equipmentOptions.map((equipment, index) => ({
    equipmentId: resolveEquipmentId(equipment.equipmentId, itemName + '检验设备'),
    equipmentCode: equipment.equipmentCode?.trim() || '',
    equipmentName: equipment.equipmentName?.trim() || '',
    equipmentNumber: resolveRequiredText(equipment.equipmentNumber, itemName + '设备编号'),
    defaultFlag: equipment.defaultFlag === true || index === 0,
    sort: index + 1
  }))

const buildCommonRegulationSaveItem = (
  item: CommonRegulationItem,
  itemSort: number,
  finalInspectionApplicable = item.finalInspectionEnabled
): QaCommonRegulationSetItemsUpgradeItemReqVO => {
  const itemName = resolveRequiredText(item.itemName, '检验项目名称')
  const inspectionConfiguration = resolveQaItemInspectionPayload(
    item,
    finalInspectionApplicable,
    itemName
  )
  return {
    itemSort,
    itemCode: resolveRequiredText(item.itemCode, itemName + '编码'),
    itemName,
    inspectionMethod: resolveRequiredText(item.inspectionMethod, itemName + '检验方法'),
    inspectionTool: resolveRequiredText(item.inspectionTool, itemName + '检验器具及设备'),
    equipmentRequired: item.equipmentRequired,
    equipmentUnboundReason: item.equipmentUnboundReason?.trim() || undefined,
    samplingPlanText: resolveRequiredText(item.samplingPlanText, itemName + '抽样方案'),
    standardText: resolveRequiredText(item.standardText, itemName + '接受标准'),
    standardLowerLimit: item.resultType === 'NUMERIC' ? item.lowerLimit : undefined,
    standardUpperLimit: item.resultType === 'NUMERIC' ? item.upperLimit : undefined,
    standardUnit: item.standardUnit,
    standardPrecision: item.standardPrecision,
    resultType: item.resultType,
    applicableInspectionTypes: inspectionConfiguration.applicableInspectionTypes,
    firstInspectionQuantity: inspectionConfiguration.firstInspectionQuantity,
    finalInspectionQuantity: inspectionConfiguration.finalInspectionQuantity,
    inspectionLevel: inspectionConfiguration.inspectionLevel,
    aql: inspectionConfiguration.aql,
    critical: item.critical,
    failureRule: item.failureRule.trim() || undefined,
    sourceNote: item.sourceNoteRaw.trim() || undefined,
    sourceOriginalPage: item.sourceOriginalPage,
    sourceOriginalItem: item.sourceOriginalItem?.trim() || undefined,
    sourceOriginalExcerpt: item.sourceOriginalExcerpt?.trim() || undefined,
    sourceOriginalMethod: item.sourceOriginalMethod?.trim() || undefined,
    equipmentOptions: buildCommonRegulationItemEquipmentOptions(item, itemName)
  }
}

const buildCommonRegulationSaveProcesses = (
  member: QaCommonRegulationSetMemberVO,
  items: CommonRegulationItem[]
): QaCommonRegulationSetItemsUpgradeProcessReqVO[] => {
  const groups = new Map<
    string,
    { code: string; name: string; sort: number; items: CommonRegulationItem[] }
  >()
  items.forEach((item, index) => {
    const code = resolveRequiredText(
      item.processCode,
      `${member.commonRegulationName} 第 ${index + 1} 行 QA 工序编码`
    )
    const name = resolveRequiredText(
      item.processName,
      `${member.commonRegulationName} 第 ${index + 1} 行 QA 工序名称`
    )
    const existing = groups.get(code)
    if (existing && existing.name !== name) {
      throw new Error(
        `通用规程 ${member.commonRegulationName} 的 QA 工序编码 ${code} 对应了多个工序名称`
      )
    }
    const group = existing || {
      code,
      name,
      sort: item.processSort || groups.size + 1,
      items: []
    }
    group.items.push(item)
    groups.set(code, group)
  })
  if (groups.size === 0) {
    throw new Error(`通用规程 ${member.commonRegulationName} 至少需要一个 QA 工序和检验项目`)
  }
  return Array.from(groups.values())
    .sort((left, right) => left.sort - right.sort)
    .map((group, processIndex) => ({
      processCode: group.code,
      processName: group.name,
      sort: processIndex + 1,
      items: group.items.map((item, itemIndex) =>
        buildCommonRegulationSaveItem(item, itemIndex + 1, item.finalInspectionEnabled)
      )
    }))
}

const buildCommonRegulationItemsUpgradePayload = async (): Promise<QaCommonRegulationSetItemsUpgradeReqVO> => {
  const set = selectedCommonRegulationSet.value
  const sourceVersion = selectedCommonRegulationSetVersionPreview.value
  if (!set?.id || !sourceVersion?.id) {
    throw new Error('请先选择通用规程套和版本')
  }
  const rowsByMemberVersionId = new Map<number, CommonRegulationItem[]>()
  commonRegulationItems.value.forEach((item) => {
    const memberVersionId = resolvePositiveId(
      item.commonRegulationVersionId,
      `${item.commonRegulationName}版本`
    )
    rowsByMemberVersionId.set(memberVersionId, [
      ...(rowsByMemberVersionId.get(memberVersionId) || []),
      item
    ])
  })
  return {
    setId: set.id,
    sourceSetVersionId: sourceVersion.id,
    versionNo: resolveCommonSetNextVersionNo(),
    effectiveDate: sourceVersion.effectiveDate || undefined,
    remark: `检验项目编辑升版自 ${sourceVersion.versionNo}`,
    members: await Promise.all(selectedCommonRegulationSetVersionMembers.value.map(async (member, index) => {
      const memberVersionId = resolvePositiveId(
        member.commonRegulationVersionId,
        `${member.commonRegulationName}版本`
      )
      const memberRows = rowsByMemberVersionId.get(memberVersionId) || []
      const finalInspectionApplicable = memberRows.some((item) => item.finalInspectionEnabled)
      const finalInspectionNotApplicableReason = finalInspectionApplicable ? undefined
        : resolveRequiredText(commonMemberFinalInspectionReasons.value[memberVersionId], `${member.commonRegulationName}末检不适用依据`)
      return {
        commonRegulationId: resolvePositiveId(member.commonRegulationId, '通用检验规程 ID'),
        sourceCommonRegulationVersionId: memberVersionId,
        commonRegulationCode: resolveRequiredText(member.commonRegulationCode, '通用规程编号'),
        commonRegulationName: resolveRequiredText(member.commonRegulationName, '通用规程名称'),
        versionNo: await resolveCommonMemberNextVersionNo(member),
        sort: member.sort ?? (index + 1) * 10,
        memberRole: member.memberRole || undefined,
        remark: member.remark || undefined,
        finalInspectionApplicable,
        finalInspectionNotApplicableReason,
        inspectionTypeRules: resolveCommonMemberInspectionRules(
          member,
          finalInspectionApplicable,
          finalInspectionNotApplicableReason
        ),
        processes: buildCommonRegulationSaveProcesses(member, memberRows)
      }
    }))
  }
}

const buildQaRegulationSavePayload = (draftOnly = false): ProductQaRegulationDraftReqVO => {
  if (qaRegulationDraft.fileUploading) throw new Error('规程文件正在上传，请稍后保存')
  if (
    qaCurrentConfigurationLoading.value || qaCurrentConfigurationLoadError.value ||
    commonRegulationBindingLoading.value || commonRegulationBindingLoadError.value ||
    commonRegulationVersionOptionsLoading.value || commonRegulationVersionOptionsLoadError.value
  ) {
    throw new Error(
      qaCurrentConfigurationLoadError.value || commonRegulationBindingLoadError.value ||
      commonRegulationVersionOptionsLoadError.value || '规程或关联正在加载，请稍后保存或发布'
    )
  }
  const finalInspectionApplicable = qaRegulationItems.value.some((item) => item.finalInspectionEnabled)
  const finalInspectionNotApplicableReason = finalInspectionApplicable
    ? undefined
    : draftOnly
      ? qaRegulationDraft.finalInspectionNotApplicableReason.trim() || undefined
      : resolveRequiredText(qaRegulationDraft.finalInspectionNotApplicableReason, '末检不适用依据')
  return {
    regulationFile: qaRegulationDraft.regulationFile,
    fileSourceVersionId: qaRegulationDraft.fileSourceVersionId,
    regulationId: qaRegulationDraft.regulationId,
    dccProjectCodeId: resolveDccProjectId(qaRegulationDraft.dccProjectCodeId),
    expectedDraftRevision:
      resolveQaRegulationDraftVersionNoForSave() === qaRegulationDraft.loadedVersionNo &&
      qaRegulationDraft.lifecycleStatus === 'DRAFT'
        ? qaRegulationDraft.draftRevision!
        : 0,
    ownerModule: 'MES_QA',
    batchRanges: qaRegulationDraft.batchRanges?.map(rule => ({ ...rule, name: rule.name.trim() })),
    commonRegulationVersionIds: commonRegulationBindingRows.value.map((row) =>
      resolvePositiveId(row.commonRegulationVersionId, '通用规程版本 ID，请选择规程或删除空白行')
    ),
    regulationCode: resolveRequiredText(qaRegulationDraft.regulationCode, '规程编号'),
    regulationName: resolveRequiredText(qaRegulationDraft.regulationName, '规程名称'),
    versionNo: resolveRequiredText(resolveQaRegulationDraftVersionNoForSave(), '规程版本'),
    effectiveDate: qaRegulationDraft.effectiveDate || undefined,
    finalInspectionApplicable,
    finalInspectionNotApplicableReason,
    inspectionTypeRules: qaInspectionTypeRules.map((rule) => rule.key === 'FINAL'
      ? { ...rule, required: finalInspectionApplicable, notApplicableReason: finalInspectionNotApplicableReason }
      : { ...rule }),
    processes: buildQaRegulationProcesses(draftOnly)
  }
}

const qaMissingFields = computed(() => qaRegulationItems.value.length
  ? qaRegulationMissingFields(qaRegulationItems.value, qaRegulationDraft.finalInspectionNotApplicableReason,
    qaInspectionTypeRules.map(rule => rule.key === 'FINAL'
      ? { ...rule, required: qaRegulationItems.value.some(item => item.finalInspectionEnabled) }
      : rule))
  : [])

const qaRevealRequiredColumns = ref(false)
const locateQaMissingField = (rowIndex?: number) => {
  qaActiveTab.value = rowIndex == null ? 'overview' : 'items'
  if (rowIndex != null) {
    qaRevealRequiredColumns.value = true
    qaItemsQuery.pageNo = Math.floor(rowIndex / qaItemsQuery.pageSize) + 1
  }
}

const qaRegulationPublishChecks = computed(() => [
  {
    label: 'DCC 项目代码',
    passed: Boolean(qaRegulationDraft.dccProjectCodeId),
    detail: qaRegulationDraft.dccProjectCodeId ? '已选择正式 DCC 项目代码' : '请选择 DCC 项目代码'
  },
  {
    label: '规程基本信息',
    passed: Boolean(
      qaRegulationDraft.regulationCode.trim() &&
        qaRegulationDraft.regulationName.trim() &&
        qaRegulationDraft.versionNo.trim()
    ),
    detail: '规程编号、名称和版本必须完整'
  },
  {
    label: 'QA 工序与检验项目',
    passed: qaRegulationItems.value.length > 0,
    detail: '至少需要一个 QA 工序和检验项目'
  },
  {
    label: '检验内容',
    passed: qaMissingFields.value.length === 0,
    detail: [`还有 ${qaMissingFields.value.length} 项待补，请查看页面上方的清单`,
      ...qaMissingFields.value.filter(issue => issue.field.startsWith('inspectionTypeCoverage.'))
        .map(issue => issue.detail)].join('；')
  }
])

const qaPublishBlockers = computed(() =>
  qaRegulationPublishChecks.value.filter((check) => !check.passed)
)

watch(
  () => qaRegulationItems.value.length,
  (total) => keepQaLocalPageInRange(qaItemsQuery, total)
)
watch(
  selectedCommonRegulationSetVersionDocuments,
  () => {
    commonRegulationItems.value = buildCommonRegulationItemsFromDocuments()
    commonMemberFinalInspectionReasons.value = Object.fromEntries(
      selectedCommonRegulationSetVersionMembers.value.map((member) => [
        member.commonRegulationVersionId, member.finalInspectionNotApplicableReason ?? ''
      ])
    )
    commonRegulationItemsQuery.pageNo = 1
  },
  { immediate: true }
)
watch(
  () => commonRegulationItems.value.length,
  (total) => keepQaLocalPageInRange(commonRegulationItemsQuery, total)
)
const previewQaRegulationDraft = async () => {
  if (qaEquipmentAutoSaving.value) return

  let payload: ProductQaRegulationDraftReqVO
  try {
    payload = buildQaRegulationSavePayload(true)
  } catch (error) {
    ElMessage.warning(resolveDccProjectCodeErrorMessage(error))
    return
  }
  qaRegulationSaving.value = true
  try {
    const submittedContent = JSON.parse(qaContentSnapshot())
    const result = await QcTemplateApi.saveQaRegulationDraft(payload)
    qaRegulationDraft.savedRegulationFileId = payload.regulationFile?.fileId
    qaRegulationDraft.loadedVersionNo = result.versionNo
    qaRegulationDraft.draftRevision = result.draftRevision
    qaRegulationDraft.regulationId = result.regulationId
    qaRegulationDraft.versionNo = result.versionNo
    qaRegulationDraft.lifecycleStatus = result.lifecycleStatus
    savedQaContent.value = JSON.stringify({ ...submittedContent, versionNo: result.versionNo })
    qaConfigurationExists.value = true
    selectedQaRegulationVersionId.value = result.draftVersionId
    loadedQaVersionId.value = result.draftVersionId
    const statusMap = new Map(qaRegulationProjectStatusByDccId.value)
    const currentStatus = statusMap.get(resolveDccProjectId(payload.dccProjectCodeId))
    statusMap.set(resolveDccProjectId(payload.dccProjectCodeId), {
      dccProjectCodeId: payload.dccProjectCodeId,
      configured: true,
      ...currentStatus,
      regulationCount: currentStatus?.regulationCount || 1,
      regulationId: result.regulationId,
      currentVersionId: currentStatus?.currentVersionId,
      regulationCode: payload.regulationCode,
      regulationName: payload.regulationName,
      lifecycleStatus: result.lifecycleStatus
    })
    qaRegulationProjectStatusByDccId.value = statusMap
    await loadQaRegulationVersionOptions(payload.dccProjectCodeId)
    if (qaEquipmentDirtyRows.size) ElMessage.warning('草稿已保存，设备配置仍未保存，请继续点击保存设备配置')
    const pending = result.missingFields.length + qaMissingFields.value
      .filter(issue => issue.field.startsWith('inspectionTypeCoverage.')).length
    const nextStep = pending ? `还有 ${pending} 项待补，暂不能发布` : '关联修改仍需发布后生效'
    ElMessage.success(`QA 规程草稿已保存：${result.versionNo}；${nextStep}`)
  } catch (error) {
    ElMessage.error('QA 规程草稿保存失败：' + resolveDccProjectCodeErrorMessage(error))
  } finally {
    qaRegulationSaving.value = false
  }
}

const runQaPublishPrecheck = async () => {
  if (qaEquipmentAutoSaving.value) return
  if (qaRegulationPublishing.value) return
  if (qaEquipmentDirtyRows.size) {
    ElMessage.warning('请先保存未保存的设备配置，再发布规程')
    return
  }
  if (qaPublishBlockers.value.length > 0) {
    ElMessage.warning(qaPublishBlockers.value.map((check) => check.detail).join('；'))
    return
  }
  let payload: QaInspectionRegulationSaveReqVO & ProductQaRegulationDraftReqVO
  try {
    // Only the strict builder runs here, after the field-by-field check above.
    payload = buildQaRegulationSavePayload() as typeof payload
  } catch (error) {
    ElMessage.warning(resolveDccProjectCodeErrorMessage(error))
    return
  }
  let commonAssociationPreview: string
  qaRegulationPublishing.value = true
  try {
    commonAssociationPreview = (await Promise.all(payload.commonRegulationVersionIds!.map(async (versionId) => {
      const snapshot = await QcTemplateApi.getCommonRegulationPublishedVersion(versionId)
      if (String(snapshot.publishedVersionId) !== String(versionId))
        throw new Error('关联通用规程版本详情与指定版本不一致，请重新加载')
      return `${resolveRequiredText(snapshot.regulationCode, '关联通用规程编号')} ${resolveRequiredText(snapshot.regulationName, '关联通用规程名称')} ${resolveRequiredText(snapshot.versionNo, '关联通用规程版本')}`
    }))).join('、') || '无'
  } catch (error) {
    qaRegulationPublishing.value = false
    ElMessage.warning(resolveDccProjectCodeErrorMessage(error))
    return
  }
  try {
    await ElMessageBox.confirm(
      `项目：${selectedDccProjectCodeLabel.value}；规程：${payload.regulationCode} / ${payload.regulationName}；源版本：${qaRegulationDraft.loadedVersionNo || '新建'}；目标版本：${payload.versionNo}；工序：${new Set(qaRegulationItems.value.map((item) => item.processCode)).size}；检验项目：${qaRegulationItems.value.length}；检验范围：${payload.batchRanges?.map(rule => rule.name).join('、') || '不分段'}；通用规程关联：${commonAssociationPreview}。确认后将生成不可变正式版本。`,
      '发布确认预览',
      {
        confirmButtonText: '确认发布',
        cancelButtonText: '返回修改',
        type: 'warning',
        distinguishCancelAndClose: true
      }
    )
  } catch (action) {
    qaRegulationPublishing.value = false
    if (action === 'cancel' || action === 'close') return
    throw action
  }
  qaRegulationPublishing.value = true
  let publicationCommitted = false
  try {
    const publishedVersion = await QcTemplateApi.publishQaRegulation(payload)
    publicationCommitted = true
    applyQaRegulationConfiguration(publishedVersion)
    qaCurrentPublishedVersion.value = publishedVersion
    const statusMap = new Map(qaRegulationProjectStatusByDccId.value)
    statusMap.set(resolveDccProjectId(payload.dccProjectCodeId), {
      dccProjectCodeId: payload.dccProjectCodeId,
      configured: true,
      regulationCount: statusMap.get(resolveDccProjectId(payload.dccProjectCodeId))?.regulationCount || 1,
      regulationId: publishedVersion.regulationId,
      currentVersionId: publishedVersion.publishedVersionId,
      productionReady: true,
      publishedVersionNo: publishedVersion.versionNo,
      regulationCode: publishedVersion.regulationCode,
      regulationName: publishedVersion.regulationName,
      lifecycleStatus: 'PUBLISHED'
    })
    qaRegulationProjectStatusByDccId.value = statusMap
    await loadCurrentCommonRegulationBinding(payload.dccProjectCodeId)
    await loadQaRegulationVersionOptions(payload.dccProjectCodeId)
    ElMessage.success('QA 规程已发布为不可变版本：' + publishedVersion.versionNo)
  } catch (error) {
    ElMessage.error(
      (publicationCommitted ? 'QA 规程已发布，但页面刷新失败：' : 'QA 规程发布失败：') +
        resolveDccProjectCodeErrorMessage(error)
    )
  } finally {
    qaRegulationPublishing.value = false
  }
}

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'lifecycleStatus',
    label: '状态',
    type: 'text',
    getValue: (row) => [resolveQaRegulationLifecycleStatusText(row.lifecycleStatus)].join(' ')
  },
  {
    key: 'members',
    label: '成员数',
    type: 'text',
    getValue: (row) => [row.members?.length || 0].join(' ')
  },
  {
    key: 'members',
    label: '包含规程',
    type: 'text',
    getValue: (row) =>
      [row.members?.map((member) => member.commonRegulationName).join('、') || '未配置'].join(' ')
  }
])

const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'samplingPlan',
    label: '原抽样方案',
    type: 'text',
    getValue: (row) => [formatQaItemSamplingPlan(row)].join(' ')
  },
  {
    key: 'sourceOriginalExcerpt',
    label: '原文依据',
    type: 'text',
    getValue: (row) =>
      [
        row.sourceOriginalPage || '未记录',
        row.sourceOriginalItem || row.sourceDocumentTitle,
        row.sourceOriginalExcerpt || '该通用规程未记录原文摘录。',
        row.sourceOriginalMethod
      ].join(' ')
  }
])

const listColumnFilterDefinitions2 = computed<ListColumnFilterDefinition[]>(() => [
  { key: 'qaProcessName', label: '工序', type: 'text', getValue: (row) => row.processName },
  { key: 'qaProcessCode', label: '工序编码', type: 'text', getValue: (row) => row.processCode },
  {
    key: 'applicableTypes',
    label: '适用检验类型',
    type: 'text',
    getValue: (row) => resolveQaItemApplicableTypes(row).map(resolveQaInspectionTypeLabel).join(' ')
  },
  {
    key: 'samplingPlan',
    label: '原抽样方案',
    type: 'text',
    getValue: (row) => [formatQaItemSamplingPlan(row)].join(' ')
  },
  {
    key: 'sourceOriginalExcerpt',
    label: '原文依据',
    type: 'text',
    getValue: (row) =>
      [
        row.sourceOriginalPage || '待补充',
        row.sourceOriginalItem || '待补充原文项目',
        row.sourceOriginalExcerpt || 'QA 手工新增项目需补充对应 PDF/规程原文摘录。',
        row.sourceOriginalMethod
      ].join(' ')
  }
])

const listFilterColumns0 = [
  {
    key: 'versionNo',
    label: '套版本',
    visible: true
  },
  {
    key: 'lifecycleStatus',
    label: '状态',
    visible: true
  },
  {
    key: 'effectiveDate',
    label: '生效日期',
    visible: true
  },
  {
    key: 'members',
    label: '成员数',
    visible: true
  },
  {
    key: 'displayColumn4',
    label: '包含规程',
    visible: true
  }
]

const allColumnDisplayFilters0: ListColumnFilterDefinition[] = [
  { key: 'versionNo', label: '套版本', type: 'text', getValue: (row) => [row.versionNo].join(' ') },
  {
    key: 'lifecycleStatus',
    label: '状态',
    type: 'text',
    getValue: (row) => [resolveQaRegulationLifecycleStatusText(row.lifecycleStatus)].join(' ')
  },
  {
    key: 'members',
    label: '成员数',
    type: 'text',
    getValue: (row) => [row.members?.length || 0].join(' ')
  },
  {
    key: 'displayColumn4',
    label: '包含规程',
    type: 'text',
    getValue: (row) =>
      [row.members?.map((member) => member.commonRegulationName).join('、') || '未配置'].join(' ')
  }
]
</script>

<style scoped>
.qa-regulation-page {
  display: grid;
  gap: 0;
}

.qa-regulation-page__header {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 0;
}

.qa-regulation-page__title {
  flex-shrink: 0;
  color: #172033;
  font-size: 20px;
  font-weight: 700;
}

.qa-regulation-page__hint {
  margin-top: 4px;
  color: #667085;
  font-size: 13px;
  line-height: 1.5;
}

.qa-regulation-page__form :deep(.el-form-item:last-child) {
  margin-bottom: 0;
}

.qa-regulation-page__basic-form {
  margin: 0;
}

.qa-regulation-page__basic-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.qa-regulation-page__basic-field {
  margin-bottom: 0;
}

.qa-regulation-page__basic-field--full {
  grid-column: 1 / -1;
}

.qa-regulation-page__project-wrap,
.qa-regulation-page__tabs-wrap {
  margin-bottom: 0 !important;
}

.qa-regulation-page__project-form {
  flex: 0 1 720px;
  min-width: 280px;
  margin: 0;
}

.qa-regulation-page__project-field {
  margin-bottom: 0;
}

.qa-regulation-page__project-selector {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.qa-regulation-page__project-select {
  flex: 1 1 auto;
  min-width: 0;
}

.qa-regulation-page__project-select :deep(.el-select__selected-item) {
  user-select: text;
}

.qa-regulation-page__project-select :deep(.el-select__placeholder) {
  user-select: text;
}

.qa-regulation-page__project-option-label {
  display: block;
  overflow: hidden;
  color: #344054;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qa-regulation-page__project-option-label.is-configured {
  color: #00a896;
  font-weight: 700;
}

.qa-regulation-page__project-copy-button {
  flex-shrink: 0;
}

.qa-regulation-page__published-version {
  display: inline-flex;
  flex: 0 1 220px;
  align-items: center;
  gap: 8px;
  min-width: 180px;
  color: #344054;
  font-size: 13px;
  white-space: nowrap;
}

.qa-regulation-page__published-version-label {
  flex-shrink: 0;
  color: #606a7b;
  font-weight: 600;
}

.qa-regulation-page__published-version-value {
  min-width: 0;
  overflow: hidden;
  color: #172033;
  font-weight: 700;
  text-overflow: ellipsis;
}

.qa-regulation-page__published-version-value.is-empty,
.qa-regulation-page__published-version-value.is-loading {
  color: #8a94a6;
  font-weight: 500;
}

.qa-regulation-page__published-version-value.is-error {
  color: #d92d20;
  font-weight: 600;
}

.qa-regulation-page__version-publish {
  display: flex;
  flex: 1 1 620px;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-left: auto;
  min-width: 0;
}

.qa-regulation-page__version-publish :deep([data-qa-regulation-word-import]) {
  flex-shrink: 0;
}

.qa-regulation-page__version-publish :deep([data-qa-regulation-test-reset]) {
  flex-shrink: 0;
}

.qa-regulation-page__header :deep(.el-tag) {
  flex-shrink: 0;
  margin-left: 0;
}

.qa-regulation-page__header-field {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.qa-regulation-page__header-field-label {
  flex-shrink: 0;
  color: #606a7b;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

.qa-regulation-page__version-input {
  width: 92px;
}

.qa-regulation-page__effective-date {
  width: 142px;
}

.qa-regulation-page__version-publish :deep(.el-tag) {
  flex-shrink: 0;
  margin-left: 0;
}

.qa-regulation-page__missing {
  margin: 8px 0 12px;
  padding: 8px 12px;
  background: var(--el-color-warning-light-9);
  border-left: 3px solid var(--el-color-warning);
  font-size: 14px;
}
.qa-regulation-page__missing summary { cursor: pointer; }
.qa-regulation-page__missing ul {
  max-height: 150px;
  overflow: auto;
  margin: 6px 0 0;
  padding: 0;
  list-style: none;
}
.qa-regulation-page__missing button {
  background: none;
  border: 0;
  cursor: pointer;
  text-align: left;
  padding: 4px 0;
  color: var(--el-color-primary);
}
.qa-regulation-page__missing button:hover { text-decoration: underline; }

.qa-regulation-page__tabs-wrap :deep(.el-card__body) {
  padding-top: 12px !important;
  padding-bottom: 0 !important;
}

.qa-regulation-page__tabs-wrap :deep(.el-tabs__header) {
  margin-bottom: 0;
}

.qa-regulation-page__tabs--flat :deep(.el-tabs__header) {
  margin: 0;
}

.qa-regulation-page__tabs--flat :deep(.el-tabs__item) {
  color: #172033;
  font-weight: 600;
}

.qa-regulation-page__tabs--flat :deep(.el-tabs__item.is-active) {
  color: #00a896;
}

.qa-regulation-page__tabs--flat :deep(.el-tabs__active-bar) {
  background-color: #00a896;
}

.qa-regulation-page__tabs-wrap :deep(.el-tabs__content) {
  display: none;
}

.qa-regulation-page__overview-stack {
  display: grid;
  gap: 12px;
  min-width: 0;
}

.qa-regulation-page__overview-card {
  min-width: 0;
}

.qa-regulation-page__overview-card :deep(.el-card__body) {
  min-width: 0;
}

.qa-regulation-page__load-error {
  display: grid;
  gap: 10px;
  margin-top: 12px;
}

.qa-regulation-page__load-error .el-button {
  justify-self: flex-start;
}

.qa-regulation-page__route-scope {
  display: grid;
  gap: 12px;
  margin-top: 14px;
}

.qa-regulation-page__manual-route-bind {
  padding: 12px;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  background: #fff;
}

.qa-regulation-page__manual-route-bind .qa-regulation-page__form {
  margin: 0;
}

.qa-regulation-page__manual-route-button {
  width: 100%;
}

.qa-regulation-page__scope-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.qa-regulation-page__scope-row {
  display: grid;
  gap: 4px;
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  background: #fbfcfe;
}

.qa-regulation-page__scope-label {
  color: #667085;
  font-size: 12px;
}

.qa-regulation-page__scope-value {
  overflow: hidden;
  color: #172033;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qa-regulation-page__common-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 12px;
}

.qa-regulation-page__common-binding-control {
  padding: 16px;
  border: 1px solid #d0d5dd;
  border-radius: 12px;
  background: #f8fafc;
}

.qa-regulation-page__common-binding-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.qa-regulation-page__common-binding-title {
  margin: 0;
  color: #172033;
  font-size: 16px;
  font-weight: 700;
}

.qa-regulation-page__common-set-workbench {
  display: grid;
  gap: 18px;
  min-width: 0;
}

.qa-regulation-page__common-set-detail-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.qa-regulation-page__common-set-summary {
  display: inline-block;
  margin-top: 4px;
  color: #667085;
  font-size: 13px;
}

.qa-regulation-page__common-set-list {
  min-width: 0;
}

.qa-regulation-page__common-set-list :deep(.unified-list-template__toolbar-actions) {
  min-width: 0;
}

.qa-regulation-page__common-set-list :deep(.unified-list-template__toolbar) {
  min-width: 0;
  max-width: 100%;
  flex-wrap: wrap;
}

.qa-regulation-page__common-set-list :deep(.el-table__row),
.qa-regulation-page__common-set-detail :deep(.el-table__row) {
  cursor: pointer;
}

.qa-regulation-page__common-set-empty-value {
  color: #98a2b3;
}

.qa-regulation-page__common-set-detail {
  display: grid;
  gap: 10px;
  min-width: 0;
  padding-top: 4px;
}

.qa-regulation-page__common-set-detail--documents {
  gap: 14px;
}

.qa-regulation-page__common-set-detail--items {
  gap: 14px;
}

.qa-regulation-page__common-items-parameter-block {
  display: grid;
  gap: 10px;
  min-width: 0;
  padding-bottom: 14px;
  border-bottom: 1px solid #e4e7ed;
}

.qa-regulation-page__common-items-parameter-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.qa-regulation-page__common-set-detail + .qa-regulation-page__common-set-detail {
  padding-top: 16px;
  border-top: 1px solid #e4e7ed;
}

.qa-regulation-page__common-set-detail-title,
.qa-regulation-page__common-set-version-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.qa-regulation-page__common-set-detail-title > span:not(.qa-regulation-page__common-set-summary) {
  color: #475467;
}

.qa-regulation-page__common-set-document-title {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.qa-regulation-page__common-set-document-title strong,
.qa-regulation-page__common-set-document-title span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qa-regulation-page__common-set-document-title span {
  color: #667085;
  font-size: 12px;
}

.qa-regulation-page__common-set-document-tabs {
  min-width: 0;
}

.qa-regulation-page__common-set-document-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 12px;
  min-width: 0;
}

.qa-regulation-page__common-set-document-card {
  min-width: 0;
}

.qa-regulation-page__common-set-document-card :deep(.el-card__body) {
  display: grid;
  gap: 10px;
}

.qa-regulation-page__common-set-document-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
}

.qa-regulation-page__common-set-process {
  display: grid;
  grid-template-columns: minmax(110px, 0.32fr) minmax(0, 1fr);
  gap: 10px;
  line-height: 1.6;
}

.qa-regulation-page__common-set-process + .qa-regulation-page__common-set-process {
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px solid #ebeef5;
}

.qa-regulation-page__common-set-process span {
  min-width: 0;
  overflow-wrap: anywhere;
  color: #475467;
}

.qa-regulation-page__common-set-process-items {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}

.qa-regulation-page__common-set-item-chip {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  padding: 2px 8px;
  border: 1px solid #d0d5dd;
  border-radius: 999px;
  background: #f8fafc;
  color: #344054;
  font-size: 12px;
  line-height: 1.6;
}

.qa-regulation-page__common-field {
  display: grid;
  gap: 6px;
  min-width: 0;
  padding: 14px 16px;
  border: 1px solid #e4e7ed;
  border-radius: 10px;
  background: #fbfcfe;
}

.qa-regulation-page__common-field--control {
  align-content: start;
}

.qa-regulation-page__common-label {
  color: #667085;
  font-size: 12px;
}

.qa-regulation-page__common-value {
  overflow: hidden;
  color: #172033;
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qa-regulation-page__common-alert {
  margin-top: 14px;
}

.qa-regulation-page__common-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 14px;
}

.qa-regulation-page__common-binding-add {
  width: 100%;
  min-width: 120px;
  height: 44px;
  font-size: 16px;
}

.qa-order-list {
  max-height: 55vh;
  overflow-y: auto;
  border: 1px solid var(--el-border-color-lighter);
}

.qa-order-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto auto;
  align-items: center;
  padding: 8px 12px 8px 28px;
  overflow-wrap: anywhere;
}

.qa-order-row--process {
  padding-left: 12px;
  background: var(--el-fill-color-light);
}

.qa-regulation-page__card-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-weight: 700;
}

.qa-regulation-page__card-actions {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-left: auto;
}

.qa-regulation-page__final-inspection-switch {
  display: grid;
  grid-template-columns: auto auto minmax(180px, 260px);
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 6px 10px;
  border: 1px solid #d0d5dd;
  border-radius: 999px;
  background: #f8fafc;
}

.qa-regulation-page__final-inspection-label {
  color: #172033;
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
}

.qa-regulation-page__final-inspection-reason {
  width: 100%;
  min-width: 0;
}

.qa-regulation-page__process-name {
  color: #172033;
  font-weight: 700;
}

.qa-regulation-page__applicable-types {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}

.qa-regulation-page__item-inspection-rule {
  display: grid;
  gap: 8px;
  min-width: 0;
}

.qa-regulation-page__inspection-value {
  display: grid;
  grid-template-columns: auto minmax(108px, 1fr) auto;
  gap: 6px;
  align-items: center;
  min-width: 0;
  color: #344054;
  font-size: 12px;
}

.qa-regulation-page__inspection-value :deep(.el-input-number) {
  width: 100%;
}

.qa-regulation-page__sampling-plan {
  color: #172033;
  font-size: 12px;
  line-height: 1.55;
  white-space: normal;
}

.qa-regulation-page__inspection-tool-cell {
  display: grid;
  gap: 8px;
}

.qa-regulation-page__equipment-binding {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 6px;
}

.qa-regulation-page__equipment-binding--readonly {
  grid-template-columns: minmax(0, 1fr) auto;
}

.qa-regulation-page__equipment-binding--readonly > span:first-child {
  min-width: 0;
  overflow: hidden;
  color: #344054;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qa-regulation-page__equipment-select {
  grid-column: 1 / -1;
  min-width: 0;
}

.qa-regulation-page__equipment-number {
  min-width: 0;
  color: #667085;
  font-size: 12px;
  overflow-wrap: anywhere;
  white-space: normal;
}

.qa-regulation-page__equipment-error {
  color: var(--el-color-danger);
  font-size: 12px;
}

.qa-regulation-page__source {
  display: grid;
  gap: 6px;
  padding: 8px;
  border: 1px solid #dbeafe;
  border-radius: 8px;
  background: #f8fbff;
}

.qa-regulation-page__source-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  color: #172033;
  font-size: 12px;
  font-weight: 700;
}

.qa-regulation-page__source-label {
  color: #64748b;
  font-size: 11px;
  font-weight: 700;
}

.qa-regulation-page__source-text {
  color: #172033;
  font-size: 12px;
  line-height: 1.55;
  white-space: normal;
}

.qa-regulation-page__check-list {
  display: grid;
  gap: 10px;
}

.qa-regulation-page__check {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  gap: 10px;
  align-items: flex-start;
  padding: 10px;
  border: 1px solid #f2c6c6;
  border-radius: 8px;
  background: #fff7f7;
}

.qa-regulation-page__check.is-passed {
  border-color: #b7e1c0;
  background: #f5fff7;
}

@media (max-width: 1500px) {
  .qa-regulation-page__header {
    flex-wrap: wrap;
  }

  .qa-regulation-page__project-form {
    order: 3;
    flex: 1 0 100%;
    min-width: 0;
  }

  .qa-regulation-page__version-publish {
    margin-left: auto;
  }

  .qa-regulation-page__published-version {
    margin-left: auto;
  }
}

@media (max-width: 1180px) {
  .qa-regulation-page__header {
    flex-wrap: wrap;
  }

  .qa-regulation-page__project-form {
    order: 3;
    flex: 1 0 100%;
    min-width: 0;
  }

  .qa-regulation-page__scope-grid {
    grid-template-columns: 1fr;
  }

  .qa-regulation-page__basic-grid {
    grid-template-columns: 1fr;
  }

  .qa-regulation-page__basic-field--full {
    grid-column: auto;
  }
}

@media (max-width: 720px) {
  .qa-regulation-page__common-panel :deep(.el-card__body) {
    padding: 12px;
  }

  .qa-regulation-page__common-set-list :deep(.unified-list-template__toolbar-actions) {
    width: 100%;
    margin-left: 0;
  }

  .qa-regulation-page__common-set-list :deep(.unified-list-template__toolbar) {
    width: 100%;
    justify-content: flex-start;
  }

  .qa-regulation-page__common-set-process {
    grid-template-columns: 1fr;
    gap: 2px;
  }

  .qa-regulation-page__common-set-document-grid {
    grid-template-columns: 1fr;
  }

  .qa-regulation-page__common-set-document-card-head {
    flex-direction: column;
  }

  .qa-regulation-page__common-set-detail-head > .el-button {
    width: 100%;
  }

  .qa-regulation-page__final-inspection-switch {
    grid-template-columns: 1fr;
    justify-items: start;
    width: 100%;
    border-radius: 12px;
  }

  .qa-regulation-page__version-publish {
    flex: 1 0 100%;
    flex-wrap: wrap;
    margin-left: 0;
  }

  .qa-regulation-page__published-version {
    flex: 1 0 100%;
    margin-left: 0;
  }

  .qa-regulation-page__header-field {
    flex: 1 1 180px;
  }

  .qa-regulation-page__version-input,
  .qa-regulation-page__effective-date {
    flex: 1;
    width: auto;
    min-width: 0;
  }
}
</style>
