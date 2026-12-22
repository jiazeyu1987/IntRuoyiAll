<template>
  <ContentWrap class="scheme-d-basic-data-page scheme-d-basic-data-page--dcc-project-code">
    <UnifiedListTemplate
      class="dcc-project-code-list-template"
      table-key="dcc.projectCode.main"
      column-popover-class="dcc-project-code-columns-popover"
      :query-model="queryParams"
      label-width="76px"
      :filter-definitions="projectCodeQuickFilterDefinitions"
      :quick-filter-state="projectCodeQuickFilter.state"
      :selected-filter-definition="projectCodeQuickFilter.selectedDefinition.value"
      :operator-options="projectCodeQuickFilter.operatorOptions.value"
      :columns="projectCodeColumns"
      :column-saving="projectCodeColumnSaving"
      :show-column-reset="false"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:quick-filter-state="projectCodeQuickFilter.updateState"
      @quick-filter-query="projectCodeQuickFilter.applyQuickFilter"
      @column-change="saveProjectCodeColumnConfig"
      @sort-change="handleSortChange"
      @pagination="getList"
      server-filter
      :server-filter-query="getList"
      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <CatalogWorkbookActions import-label="导入产品信息" import-only @success="getList" />
        <el-button
data-testid="dcc-project-request-create-open" v-hasPermi="['dcc:project-code:create']"
          type="primary" plain @click="openProjectRequestEntry('create')">新建项目及产品</el-button>
        <el-button
data-testid="dcc-project-request-records-open" v-hasPermi="['dcc:project-code:query']"
          @click="openProjectRequestEntry('records')">项目申请与审批</el-button>
      </template>
      <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
        <el-alert v-if="governanceStatusError" type="error" :closable="false" show-icon>
          工艺路线及主批记录状态加载失败：{{ governanceStatusError }}
          <el-button link type="primary" @click="loadDccProjectGovernanceStatus(list)">重试</el-button>
        </el-alert>
        <el-alert v-if="qaRegulationStatusError" type="error" :closable="false" show-icon>
          QA规程状态加载失败：{{ qaRegulationStatusError }}
          <el-button link type="primary" @click="loadQaRegulationStatuses(list)">重试</el-button>
        </el-alert>
        <div
          v-if="listUnclassifiedAutoClassifyProgressVisible"
          class="dcc-project-code-batch-ai-category-progress"
          data-testid="dcc-project-code-list-auto-classify-progress"
        >
          <div class="dcc-project-code-batch-ai-category-progress-head">
            <span>按文件名归类未分类进度</span>
            <div class="dcc-project-code-batch-ai-category-progress-head-actions">
              <span>
                已处理项目 {{ listUnclassifiedAutoClassifyProcessedProjects }}/{{
                  listUnclassifiedAutoClassifyTotalProjects
                }}
                ，已归类文件 {{ listUnclassifiedAutoClassifyProcessedFiles }} 份
              </span>
            </div>
          </div>
          <el-progress :percentage="listUnclassifiedAutoClassifyProgressPercent" :stroke-width="6" />
        </div>
        <div
          v-if="batchAiCategoryProgressVisible"
          class="dcc-project-code-batch-ai-category-progress"
          data-testid="dcc-project-code-batch-ai-category-progress"
        >
          <div class="dcc-project-code-batch-ai-category-progress-head">
            <span>批量AI分类进度</span>
            <div class="dcc-project-code-batch-ai-category-progress-head-actions">
              <span>
                已处理 {{ batchAiCategoryProcessed }}/{{ batchAiCategoryTotal }}
                ，状态：{{ batchAiCategoryStatusText }}
                ，失败文件 {{ batchAiCategoryFailedFileCount }}
              </span>
              <el-button
                link
                class="dcc-project-code-batch-ai-category-progress-close scheme-d-btn scheme-d-btn--danger scheme-d-row-action scheme-d-row-action--danger scheme-d-icon-button"
                data-testid="dcc-project-code-batch-ai-category-progress-close"
                aria-label="关闭批量AI分类进度"
                @click="handleCloseBatchAiCategoryProgress"
              >
                <Icon icon="ep:close" />
              </el-button>
            </div>
          </div>
          <el-progress :percentage="batchAiCategoryProgressPercent" :stroke-width="6" />
          <div class="dcc-project-code-batch-ai-category-progress-summary">
            已归类文件 {{ batchAiCategoryMatchedFileCount }} 个，保留未分类
            {{ batchAiCategoryUnclassifiedFileCount }} 个，歧义文件
            {{ batchAiCategoryAmbiguousFileCount }} 个，并发跳过
            {{ batchAiCategoryConflictFileCount }} 个，已有记录
            {{ batchAiCategorySkippedFileCount }} 个
          </div>
          <div
            v-if="batchAiCategoryFailedFileCount > 0"
            class="dcc-project-code-batch-ai-category-progress-actions"
          >
            <el-button
              link
              class="scheme-d-row-action scheme-d-row-action--danger"
              type="danger"
              data-testid="dcc-project-code-batch-ai-category-view-failures"
              @click="handleViewBatchAiCategoryFailures"
            >
              查看失败文件
            </el-button>
            <el-button
              link
              class="scheme-d-row-action scheme-d-row-action--warning"
              type="primary"
              data-testid="dcc-project-code-batch-ai-category-export-failures"
              :loading="batchAiCategoryFailureExporting"
              @click="handleExportBatchAiCategoryFailures"
            >
              导出失败明细
            </el-button>
          </div>
          <div
            v-if="batchAiCategoryFailureSummaries.length > 0"
            class="dcc-project-code-batch-ai-category-failure-summary"
            data-testid="dcc-project-code-batch-ai-category-failure-summary"
          >
            <span class="dcc-project-code-batch-ai-category-failure-summary-label">主要失败原因：</span>
            <span
              v-for="summary in batchAiCategoryFailureSummaries"
              :key="`${summary.stage}-${summary.code}-${summary.reason}`"
              class="dcc-project-code-batch-ai-category-failure-summary-item"
            >
              失败阶段：{{ formatBatchAiCategoryFailureStage(summary.stage) }}
              / {{ summary.code }}，{{ summary.reason }}（{{ summary.count }} 个）
            </span>
          </div>
          <div
            v-if="batchAiCategoryConsistencyMessage"
            class="dcc-project-code-batch-ai-category-progress-consistency"
            data-testid="dcc-project-code-batch-ai-category-consistency"
          >
            统计异常：{{ batchAiCategoryConsistencyMessage }}
          </div>
          <div
            v-if="batchAiCategoryInterruptionMessage"
            class="dcc-project-code-batch-ai-category-progress-interruption"
          >
            最近失败：{{ batchAiCategoryInterruptionMessage }}
          </div>
        </div>
        <el-table
          ref="projectCodeTableRef"
          v-loading="loading"
          data-user-table-column-explicit
          data-user-table-key="dcc.projectCode.main"
          :data="resolveRows(list)"
          border
          :stripe="true"
          :show-overflow-tooltip="true"
          row-key="id"
          @header-dragend="handleProjectCodeHeaderDragend"
          @sort-change="handleTemplateSortChange"
        >
          <el-table-column
            v-if="isProjectCodeColumnVisible('docControlNo')"
            label="文控"
            prop="docControlNo"
            :width="getProjectCodeColumnWidthString('docControlNo')"
            :min-width="getProjectCodeColumnMinWidthString('docControlNo', 130)"
            v-bind="sortColumnAttrs('docControlNo')"
          >
            <template #default="{ row }">{{ row.docControlNo || '-' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('primaryCode')"
            label="主编码"
            prop="primaryCode"
            :width="getProjectCodeColumnWidthString('primaryCode')"
            :min-width="getProjectCodeColumnMinWidthString('primaryCode', 100)"
            v-bind="sortColumnAttrs('primaryCode')"
          >
            <template #default>无</template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('projectName')"
            label="项目名称"
            prop="projectName"
            :width="getProjectCodeColumnWidthString('projectName')"
            :min-width="getProjectCodeColumnMinWidthString('projectName', 220)"
            v-bind="sortColumnAttrs('projectName')"
          >
            <template #default="{ row }">
              <span v-if="isMyProject(row)" class="project-code-owner">
                <span class="project-code-owner__name" :title="row.projectName">{{ row.projectName }}</span>
                <span class="project-code-owner__badge">我负责</span>
              </span>
              <template v-else>{{ row.projectName }}</template>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('projectCode')"
            label="项目代码"
            prop="projectCode"
            :width="getProjectCodeColumnWidthString('projectCode')"
            :min-width="getProjectCodeColumnMinWidthString('projectCode', 120)"
            v-bind="sortColumnAttrs('projectCode')"
          >
            <template #default="{ row }">{{ row.projectCode || '' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('category')"
            label="类别"
            prop="category"
            :width="getProjectCodeColumnWidthString('category')"
            :min-width="getProjectCodeColumnMinWidthString('category', 120)"
            v-bind="sortColumnAttrs('category')"
          >
            <template #default="{ row }">{{ row.category || '-' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('associatedFileCount')"
            label="关联文件数"
            prop="associatedFileCount"
            :width="getProjectCodeColumnWidthString('associatedFileCount', 120)"
            v-bind="sortColumnAttrs('associatedFileCount')"
            align="right"
          >
            <template #default="{ row }">{{ row.associatedFileCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('routeStatus')"
            label="工艺路线"
            prop="routeStatus"
            :width="getProjectCodeColumnWidthString('routeStatus', 120)"
            v-bind="sortColumnAttrs('routeStatus')"
          >
            <template #default="{ row }">
              <div class="dcc-project-code-governance-cell">
                <el-tag
                  class="scheme-d-tag"
                  effect="plain"
                  :type="resolveDccProjectGovernanceTagType(getDccProjectGovernance(row.projectName)?.routeStatus)"
                  :title="getDccProjectGovernance(row.projectName)?.routeCodes?.join('、') || ''"
                >
                  {{ formatDccProjectGovernanceStatus(getDccProjectGovernance(row.projectName)?.routeStatus) }}
                </el-tag>
                <span
                  v-if="formatDccProjectGovernanceVersions(getDccProjectGovernance(row.projectName)?.routeVersionNos)"
                  class="dcc-project-code-governance-version"
                  data-testid="dcc-project-code-governance-version-route"
                >
                  版本 {{ formatDccProjectGovernanceVersions(getDccProjectGovernance(row.projectName)?.routeVersionNos) }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('qaRegulationStatus')"
            label="QA规程"
            prop="qaRegulationStatus"
            :width="getProjectCodeColumnWidthString('qaRegulationStatus', 130)"
            v-bind="sortColumnAttrs('qaRegulationStatus')"
          >
            <template #default="{ row }">
              <el-button
                link
                class="dcc-project-code-qa-regulation-link"
                data-testid="dcc-project-code-qa-regulation-link"
                @click="openQaRegulation(row)"
              >
                <div class="dcc-project-code-governance-cell">
                  <el-tag
                    class="scheme-d-tag"
                    effect="plain"
                    :type="resolveQaRegulationStatusTagType(getQaRegulationProjectStatus(row.id))"
                    :title="formatQaRegulationPublishedVersion(getQaRegulationProjectStatus(row.id))"
                  >
                    {{ formatQaRegulationStatus(getQaRegulationProjectStatus(row.id)) }}
                  </el-tag>
                  <span
                    v-if="formatQaRegulationPublishedVersion(getQaRegulationProjectStatus(row.id))"
                    class="dcc-project-code-governance-version"
                    data-testid="dcc-project-code-governance-version-qa-regulation"
                  >
                    版本 {{ formatQaRegulationPublishedVersion(getQaRegulationProjectStatus(row.id)) }}
                  </span>
                </div>
              </el-button>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProjectCodeColumnVisible('updateTime')"
            label="更新时间"
            prop="updateTime"
            :width="getProjectCodeColumnWidthString('updateTime', 180)"
            :formatter="dateFormatter2"
            v-bind="sortColumnAttrs('updateTime')"
          />
          <el-table-column
            v-if="isProjectCodeColumnVisible('actions')"
            label="关联文档"
            prop="actions"
            fixed="right"
            :width="getProjectCodeColumnWidthString('actions', 420)"
          >
            <template #default="{ row }">
              <el-button
                link
                class="scheme-d-row-action scheme-d-row-action--primary"
                type="primary"
                v-if="!isProjectLeaderRole"
                @click="openForm('update', row)"
                v-hasPermi="['dcc:project-code:update']"
              >
                编辑
              </el-button>
              <el-button
                link
                class="scheme-d-row-action scheme-d-row-action--primary"
                type="primary"
                data-testid="dcc-project-code-access-rules-open"
                v-if="canManageProjectAccessRules(row)"
                @click="openProjectAccessRules(row)"
              >
                权限
              </el-button>
              <el-button
                link
                class="scheme-d-row-action scheme-d-row-action--danger"
                type="danger"
                v-if="!isProjectLeaderRole"
                @click="handleDelete(row)"
                v-hasPermi="['dcc:project-code:delete']"
              >
                删除
              </el-button>
              <el-button
                link
                class="scheme-d-row-action scheme-d-row-action--primary"
                type="primary"
                @click="openProjectCodeDetail(row)"
              >
                详情
              </el-button>
              <el-button
                v-if="row.productMasterId && canOpenLinkedPage('/mes/md/showroom-product', 'mdm:product:query')"
                link
                class="scheme-d-row-action scheme-d-row-action--primary"
                type="primary"
                @click="openLinkedProductManagement(row)"
              >
                产品
              </el-button>
              <el-button
                link
                class="scheme-d-row-action scheme-d-row-action--primary"
                type="primary"
                v-if="canMaintainProjectMetadata(row) && canOpenLinkedPage('/mdm/registration-certificate', 'dcc:registration-certificate:query-current')"
                @click="openLinkedRegistrationCertificateManagement(row)"
              >
                注册证
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>

  <el-dialog
    v-model="recognitionJsonImportVisible"
    class="scheme-d-form-control"
    title="导入批记录识别资料"
    width="520px"
    destroy-on-close
  >
    <el-upload
      accept="application/json,.json"
      :auto-upload="false"
      :limit="1"
      :on-change="handleRecognitionJsonFileChange"
      :on-remove="handleRecognitionJsonFileRemove"
    >
      <el-button class="scheme-d-btn scheme-d-btn--neutral">
        <Icon icon="ep:folder-opened" class="mr-5px" />选择 JSON 文件
      </el-button>
    </el-upload>
    <template #footer>
      <el-button class="scheme-d-btn scheme-d-btn--neutral" @click="recognitionJsonImportVisible = false">取消</el-button>
      <el-button
        class="scheme-d-btn scheme-d-btn--primary"
        type="primary"
        :disabled="!recognitionJsonImportFile"
        :loading="recognitionJsonImporting"
        @click="submitRecognitionJsonImport"
      >导入并同步</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="importVisible"
    class="scheme-d-form-control"
    title="基础数据导入"
    width="1080px"
    data-testid="dcc-project-code-import-dialog"
  >
    <div class="dcc-project-code-import-toolbar">
      <el-upload
        v-model:file-list="importFileList"
        accept=".xlsx,.xls"
        :auto-upload="false"
        :limit="1"
        :on-change="handleImportFileChange"
        :on-remove="handleImportFileRemove"
      >
        <el-button class="scheme-d-btn scheme-d-btn--neutral">
          <Icon icon="ep:folder-opened" class="mr-5px" />
          选择文件
        </el-button>
      </el-upload>
      <el-button class="scheme-d-btn scheme-d-btn--warning" @click="handleDownloadTemplate">
        <Icon icon="ep:document" class="mr-5px" />
        模板
      </el-button>
      <el-button
        class="scheme-d-btn scheme-d-btn--primary"
        type="primary"
        :loading="previewLoading"
        @click="handleImportPreview"
      >
        <Icon icon="ep:view" class="mr-5px" />
        预览
      </el-button>
      <el-button
        class="scheme-d-btn scheme-d-btn--success"
        type="success"
        :disabled="!previewResult || previewResult.failureCount > 0"
        :loading="confirmLoading"
        @click="handleImportConfirm"
      >
        <Icon icon="ep:circle-check" class="mr-5px" />
        确认导入
      </el-button>
    </div>

    <div
      v-if="previewResult"
      class="dcc-project-code-import-summary"
      data-testid="dcc-project-code-import-summary"
    >
      <el-tag class="scheme-d-tag">总数 {{ previewResult.totalCount }}</el-tag>
      <el-tag class="scheme-d-tag" type="success">新增 {{ previewResult.createCount }}</el-tag>
      <el-tag class="scheme-d-tag" type="warning">更新 {{ previewResult.updateCount }}</el-tag>
      <el-tag class="scheme-d-tag" type="info">停用 {{ previewResult.disableCount }}</el-tag>
      <el-tag class="scheme-d-tag">不变 {{ previewResult.unchangedCount }}</el-tag>
      <el-tag class="scheme-d-tag" :type="previewResult.failureCount > 0 ? 'danger' : 'success'">
        失败 {{ previewResult.failureCount }}
      </el-tag>
    </div>

    <el-table
      v-if="previewResult"
      :data="importRows"
      :show-overflow-tooltip="true"
      height="460"
    >
      <el-table-column label="行号" prop="rowNo" width="80" />
      <el-table-column label="动作" prop="importAction" width="110">
        <template #default="{ row }">
          <el-tag class="scheme-d-tag" :type="importActionTagType(row.importAction)">
            {{ formatImportAction(row.importAction) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="项目名称" prop="projectName" min-width="180" />
      <el-table-column label="项目代码" prop="projectCode" min-width="120" />
      <el-table-column label="类别" prop="category" min-width="120" />
      <el-table-column label="存放位置" prop="storageLocation" min-width="120" />
      <el-table-column label="优先级" prop="priority" min-width="100" />
      <el-table-column label="失败原因" prop="failureReason" min-width="240">
        <template #default="{ row }">{{ row.failureReason ? toChineseErrorMessage(row.failureReason) : '-' }}</template>
      </el-table-column>
    </el-table>
  </el-dialog>

  <Dialog v-model="formVisible" class="scheme-d-form-control" title="项目代码维护" width="min(760px, calc(100vw - 24px))">
    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :rules="formRules"
      label-width="110px"
    >
      <el-form-item label="文控" prop="docControlNo">
        <el-input v-model="formData.docControlNo" placeholder="请输入文控" />
      </el-form-item>
      <el-form-item label="项目名称" prop="projectName">
        <el-input v-model="formData.projectName" placeholder="请输入项目名称" />
      </el-form-item>
      <el-form-item label="项目代码" prop="projectCode">
        <el-input v-model="formData.projectCode" placeholder="请输入项目代码" />
      </el-form-item>
      <el-form-item label="关联MDM产品" prop="productMasterId">
        <div class="w-full">
          <div class="flex gap-8px">
            <el-select
              v-model="formData.productMasterId"
              class="flex-1"
              filterable
              clearable
              :value-on-clear="null"
              :loading="bindingProductsLoading"
              :disabled="!canQueryBindingProducts || bindingProductsLoading || bindingProductsFailed"
              placeholder="请选择与当前项目对应的产品"
              no-data-text="暂无产品，请先到产品主数据新增或导入"
            >
              <el-option
                v-if="formData.productMasterId && !bindingProducts.some((product) => product.id === formData.productMasterId)"
                :value="formData.productMasterId"
                :label="`当前关联产品（ID：${formData.productMasterId}）`"
                disabled
              />
              <el-option
                v-for="product in bindingProducts"
                :key="product.id"
                :value="product.id"
                :label="`${product.productCode} / ${product.nameCn}${product.modelSpecification ? ' / ' + product.modelSpecification : ''}${product.status !== MDM_PRODUCT_STATUS_ENABLE ? '（已停用）' : ''}`"
                :disabled="product.status !== MDM_PRODUCT_STATUS_ENABLE"><ProductCodeLink :code="product.productCode" />{{ ` / ${product.nameCn}${product.modelSpecification ? ' / ' + product.modelSpecification : ''}${product.status !== MDM_PRODUCT_STATUS_ENABLE ? '（已停用）' : ''}` }}</el-option>
            </el-select>
            <el-button
              :disabled="!canQueryBindingProducts || bindingProductsLoading"
              @click="loadBindingProducts"
            >刷新</el-button>
            <el-link
              v-if="canQueryBindingProducts"
              :href="router.resolve({ name: 'MdmProduct' }).href"
              target="_blank"
              rel="noopener"
              type="primary"
              :underline="false"
            >产品主数据</el-link>
          </div>
          <div v-if="!canQueryBindingProducts" class="text-12px text-warning mt-4px">
            需要产品主数据查询权限才能选择产品；当前关联保留。
          </div>
          <div v-else-if="bindingProductsFailed" class="text-12px text-danger mt-4px">
            产品列表加载失败，请点击刷新重试。
          </div>
          <div v-else class="text-12px text-secondary mt-4px">
            此关联用于展厅产品展示，可选填。生产与 QA 检验规程按项目代码关联。
          </div>
        </div>
      </el-form-item>
      <el-form-item label="类别" prop="category">
        <el-input v-model="formData.category" placeholder="请输入类别" />
      </el-form-item>
      <el-form-item label="委托生产" prop="commissionedProduction">
        <el-input v-model="formData.commissionedProduction" placeholder="请输入委托生产" />
      </el-form-item>
      <el-form-item label="项目负责人" prop="projectLeader">
        <el-input :model-value="formData.projectLeader" readonly placeholder="尚未配置负责人账号" />
        <el-button v-if="formData.id" link type="primary" @click="projectAttributeDialogRef?.open(formData.id)">修改负责人账号</el-button>
      </el-form-item>
      <el-form-item label="项目工程师" prop="projectEngineer">
        <el-input v-model="formData.projectEngineer" placeholder="请输入项目工程师" />
      </el-form-item>
      <el-form-item label="存放位置" prop="storageLocation">
        <el-input v-model="formData.storageLocation" placeholder="请输入存放位置" />
      </el-form-item>
      <el-form-item label="优先级" prop="priority">
        <el-input v-model="formData.priority" placeholder="请输入优先级" />
      </el-form-item>
      <el-form-item label="启用状态" prop="status">
        <el-radio-group v-model="formData.status">
          <el-radio :value="DCC_PROJECT_CODE_STATUS_ENABLE">启用</el-radio>
          <el-radio :value="DCC_PROJECT_CODE_STATUS_DISABLE">停用</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button
          class="scheme-d-btn scheme-d-btn--success"
          type="primary"
          :disabled="formLoading || bindingProductsLoading || bindingProductsFailed"
          @click="submitForm"
        >
          确定
        </el-button>
        <el-button class="scheme-d-btn scheme-d-btn--neutral" @click="formVisible = false">取消</el-button>
      </div>
    </template>
  </Dialog>

  <Dialog
    v-model="productOnboardingVisible"
    class="scheme-d-form-control"
    title="产品建档申请"
    width="820px"
  >
    <el-alert
      v-if="productOnboardingPendingRequests.length > 0"
      class="mb-12px"
      type="warning"
      :closable="false"
      title="已有待审批建档申请，请先恢复原申请继续审批，重复提交仍会被拦截"
      show-icon
    />
    <el-table
      v-if="productOnboardingPendingRequests.length > 0"
      class="mb-12px"
      data-testid="dcc-product-onboarding-pending-list"
      :data="productOnboardingPendingRequests"
      border
      size="small"
      max-height="220"
    >
      <el-table-column prop="projectName" label="项目名称" min-width="180" show-overflow-tooltip />
      <el-table-column prop="projectCode" label="项目代码" min-width="140" show-overflow-tooltip />
      <el-table-column prop="productNameCn" label="产品中文名" min-width="160" show-overflow-tooltip />
      <el-table-column prop="dccProductCode" label="产品编号" min-width="150" show-overflow-tooltip><template #default="{ row }"><ProductCodeLink :code="row.dccProductCode" /></template></el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            data-testid="dcc-product-onboarding-recover"
            @click="applyPendingProductOnboardingRequest(row)"
            v-hasPermi="['dcc:project-code:create', 'dcc:project-code:update']"
          >
            恢复审批
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-form
      ref="productOnboardingFormRef"
      v-loading="productOnboardingLoading"
      :model="productOnboardingFormData"
      :rules="productOnboardingFormRules"
      :disabled="Boolean(productOnboardingCreatedRequestId)"
      label-width="130px"
    >
      <el-form-item label="关联 MDM 产品" prop="productMasterId">
        <el-select
          v-model="productOnboardingFormData.productMasterId"
          class="!w-full"
          filterable
          clearable
          :loading="productOnboardingProductLoading"
          placeholder="可选择已有 MDM 产品；未选择时填写下方产品信息"
          @change="handleProductOnboardingMdmProductChange"
        >
          <el-option
            v-for="product in productOnboardingProducts"
            :key="product.id"
            :label="`${product.nameCn} / ${product.dccProductCode || product.productCode}`"
            :value="product.id">{{ `${product.nameCn} / ` }}<ProductCodeLink :code="product.dccProductCode || product.productCode" /></el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="产品编码" prop="productCode">
        <el-input v-model="productOnboardingFormData.productCode" placeholder="请输入 MDM 产品编码" /><ProductCodeLink :code="productOnboardingFormData.productCode" />
      </el-form-item>
      <el-form-item label="产品编号" prop="dccProductCode">
        <el-input v-model="productOnboardingFormData.dccProductCode" placeholder="14 位字母或数字" /><ProductCodeLink :code="productOnboardingFormData.dccProductCode" />
      </el-form-item>
      <el-form-item label="产品中文名" prop="productNameCn">
        <el-input v-model="productOnboardingFormData.productNameCn" placeholder="请输入产品中文名" />
      </el-form-item>
      <el-form-item label="产品英文名" prop="productNameEn">
        <el-input v-model="productOnboardingFormData.productNameEn" placeholder="请输入产品英文名" />
      </el-form-item>
      <el-form-item label="型号规格" prop="modelSpecification">
        <el-input v-model="productOnboardingFormData.modelSpecification" placeholder="请输入型号规格" />
      </el-form-item>
      <el-form-item label="产品类别" prop="productCategory">
        <el-input v-model="productOnboardingFormData.productCategory" placeholder="请输入产品类别" />
      </el-form-item>
      <el-form-item label="文控" prop="docControlNo">
        <el-input v-model="productOnboardingFormData.docControlNo" placeholder="请输入文控" />
      </el-form-item>
      <el-form-item label="目标项目名称" prop="projectName">
        <el-input v-model="productOnboardingFormData.projectName" placeholder="审批通过后生成的项目名称" />
      </el-form-item>
      <el-form-item label="目标项目代码" prop="projectCode">
        <el-input v-model="productOnboardingFormData.projectCode" placeholder="审批通过后生成的项目代码" />
      </el-form-item>
      <el-form-item label="类别" prop="category">
        <el-input v-model="productOnboardingFormData.category" placeholder="请输入类别" />
      </el-form-item>
      <el-form-item label="项目组负责人" prop="projectLeader">
        <el-input v-model="productOnboardingFormData.projectLeader" placeholder="请输入项目组负责人" />
      </el-form-item>
      <el-form-item label="项目工程师" prop="projectEngineer">
        <el-input v-model="productOnboardingFormData.projectEngineer" placeholder="请输入项目工程师" />
      </el-form-item>
      <el-form-item label="存放位置" prop="storageLocation">
        <el-input v-model="productOnboardingFormData.storageLocation" placeholder="请输入存放位置" />
      </el-form-item>
      <el-form-item label="优先级" prop="priority">
        <el-input v-model="productOnboardingFormData.priority" placeholder="请输入优先级" />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button class="scheme-d-btn scheme-d-btn--neutral" @click="productOnboardingVisible = false">
          取消
        </el-button>
        <el-button
          class="scheme-d-btn scheme-d-btn--primary"
          type="primary"
          data-testid="dcc-product-onboarding-submit"
          :disabled="Boolean(productOnboardingCreatedRequestId)"
          :loading="productOnboardingSubmitting"
          @click="submitProductOnboardingRequest"
          v-hasPermi="['dcc:project-code:create']"
        >
          提交申请
        </el-button>
        <el-button
          class="scheme-d-btn scheme-d-btn--success"
          type="success"
          data-testid="dcc-product-onboarding-approve"
          :disabled="!productOnboardingCreatedRequestId"
          :loading="productOnboardingApproving"
          @click="approveProductOnboardingCreatedRequest"
          v-hasPermi="['dcc:project-code:update']"
        >
          审批通过
        </el-button>
      </div>
    </template>
  </Dialog>

  <el-drawer
    v-model="detailDrawerVisible"
    class="scheme-d-basic-data-page scheme-d-basic-data-page--dcc-project-code scheme-d-form-control"
    title="基础条目"
    size="96%"
    data-testid="dcc-project-code-detail-drawer"
    @close="closeProjectCodeDetail"
  >
    <div v-loading="detailLoading" class="dcc-project-code-detail">
      <el-descriptions v-if="selectedProjectCode" :column="2" border>
        <el-descriptions-item label="文控">{{ selectedProjectCode.docControlNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag class="scheme-d-tag" :type="selectedProjectCode.status === 'ENABLE' ? 'success' : 'info'">
            {{ formatStatus(selectedProjectCode.status) }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="项目名称">{{ selectedProjectCode.projectName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="项目代码">{{ selectedProjectCode.projectCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="类别">{{ selectedProjectCode.category || '-' }}</el-descriptions-item>
        <el-descriptions-item label="委托生产">
          {{ selectedProjectCode.commissionedProduction || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="存放位置">{{ selectedProjectCode.storageLocation || '-' }}</el-descriptions-item>
        <el-descriptions-item label="优先级">{{ selectedProjectCode.priority || '-' }}</el-descriptions-item>
      </el-descriptions>

      <el-descriptions v-if="selectedProjectCode" :column="2" border class="mt-12px">
        <el-descriptions-item label="项目负责人">{{ selectedProjectCode.projectLeader || '历史未记录' }}</el-descriptions-item>
      </el-descriptions>
      <el-alert v-if="projectDefaultAttributeResult.error" :title="projectDefaultAttributeResult.error" type="error" :closable="false" />
      <el-form label-width="140px" class="mt-12px">
        <ProjectAttributesFields v-if="!projectDefaultAttributeResult.error" :model-value="projectDefaultAttributeResult.attributes || emptyAttributes()" readonly :historical-missing="!selectedProjectCode?.defaultAttributesJson" />
      </el-form>
      <el-button v-if="selectedProjectCode?.id && canMaintainProjectMetadata(selectedProjectCode)" v-hasPermi="['dcc:project-code:update']" type="primary" plain @click="projectAttributeDialogRef?.open(selectedProjectCode.id)">修改项目默认属性与负责人账号</el-button>
      <el-button v-if="canManageProjectAccessRules(selectedProjectCode)" plain :disabled="!selectedProjectCode?.id" @click="selectedProjectCode?.id && folderTemplateSelectorRef?.open(selectedProjectCode.id)">选择文件夹模板</el-button>
      <template v-if="selectedProjectCode?.canReadProjectFiles">
      <ProjectFolderTreePanel v-if="selectedProjectCode?.id" ref="projectFolderPanelRef" :key="String(selectedProjectCode.id)" :project-id="selectedProjectCode.id" :can-edit="canManageProjectAccessRules(selectedProjectCode)" />
      <div class="dcc-project-code-associated-heading">
        <span>项目文件模板</span>
        <div class="dcc-project-code-associated-heading-actions">
          <el-button
            class="scheme-d-btn scheme-d-btn--primary"
            data-testid="dcc-project-code-access-rules-open"
            v-if="canManageProjectAccessRules(selectedProjectCode)"
            size="small"
            type="primary"
            plain
            :disabled="!selectedProjectCode?.id || projectAccessRulesLoading"
            @click="openProjectAccessRules()"
          >
            <Icon icon="ep:user-filled" class="mr-5px" />
            项目编辑/浏览授权
          </el-button>
          <el-button
            class="scheme-d-btn scheme-d-btn--primary"
            data-testid="dcc-project-file-template-edit"
            size="small"
            type="primary"
            plain
            :disabled="!selectedProjectCode?.id || projectFileTemplateLoading"
            @click="openProjectFileTemplateEditor"
            v-hasPermi="['dcc:project-code:update']"
          >
            <Icon icon="ep:edit" class="mr-5px" />
            编辑模板
          </el-button>
          <el-tag class="scheme-d-tag" size="small" type="info">
            共 {{ projectFileTemplateItems.length }} 项
          </el-tag>
        </div>
      </div>
      <div
        v-loading="projectFileTemplateLoading"
        data-testid="dcc-project-file-template-summary"
      >
        <el-alert
          v-if="projectFileTemplateError"
          class="mb-12px"
          type="error"
          :closable="false"
          show-icon
          :title="projectFileTemplateError"
        />
        <el-table
          v-else
          :data="projectFileTemplateItems"
          border
          :show-overflow-tooltip="true"
          empty-text="当前项目尚未配置文件模板"
        >
          <el-table-column label="阶段" prop="stageName" min-width="180" />
          <el-table-column label="文件类型" prop="fileTypeName" min-width="220" />
          <el-table-column label="文件名称" prop="fileName" min-width="280" />
          <el-table-column label="完整分类" prop="taxonomyPath" min-width="360" />
        </el-table>
      </div>

      <div class="dcc-project-code-associated-heading">
        <span>关联文档</span>
        <div class="dcc-project-code-associated-heading-actions">
          <RouteSopLibrary
            v-if="detailDrawerVisible && canQueryAssociatedFiles && selectedProjectCode?.id"
            :key="selectedProjectCode.id"
            :project-id="selectedProjectCode.id"
          />
          <el-checkbox v-model="showHiddenAssociatedFolders" @change="handleHiddenAssociatedFoldersChange">
            显示隐藏目录
          </el-checkbox>
          <span v-if="!showHiddenAssociatedFolders && hiddenAssociatedFileCount" class="text-12px text-gray-500">
            已隐藏 {{ hiddenAssociatedFileCount }} 份注册证材料
          </span>
          <span
            v-if="aiCategoryRunning"
            class="dcc-project-code-ai-category-percent"
            data-testid="dcc-project-code-ai-category-percent"
          >
            AI分类中 {{ aiCategoryProgressPercent }}%
          </span>
          <el-button
            v-if="canRunAiCategory"
            class="scheme-d-btn scheme-d-btn--primary"
            data-testid="dcc-project-code-ai-category"
            size="small"
            type="primary"
            :loading="aiCategoryRunning"
            :disabled="
              !selectedProjectCode?.id ||
              associatedFilesLoading ||
              batchAiCategoryRunning ||
              listUnclassifiedAutoClassifyRunning ||
              unclassifiedAutoClassifyRunning
            "
            @click="handleAiCategoryAssociatedFiles"
          >
            AI分类
          </el-button>
          <el-button
            v-if="canRunAssociatedNameAutoClassify"
            class="scheme-d-btn scheme-d-btn--primary"
            data-testid="dcc-project-code-auto-classify-unclassified"
            size="small"
            type="primary"
            plain
            :loading="unclassifiedAutoClassifyRunning"
            :disabled="
              !selectedProjectCode?.id ||
              associatedFilesLoading ||
              aiCategoryRunning ||
              batchAiCategoryRunning ||
              listUnclassifiedAutoClassifyRunning ||
              associatedUnclassifiedFileCount === 0
            "
            @click="handleAutoClassifyUnclassifiedAssociatedFiles"
          >
            按文件名归类未分类
          </el-button>
          <el-button
            class="scheme-d-btn scheme-d-btn--primary"
            data-testid="dcc-project-code-assignment-open"
            size="small"
            type="primary"
            plain
            :disabled="!selectedProjectCode?.id"
            @click="openAssignmentDialog"
            v-hasPermi="['dcc:project-code-assignment:assign']"
          >
            分配修正
          </el-button>
          <el-button
            class="scheme-d-btn scheme-d-btn--neutral"
            data-testid="dcc-project-code-assignment-records"
            size="small"
            plain
            @click="openAssignmentRecords"
            v-hasPermi="['dcc:project-code-assignment:query']"
          >
            分配记录
          </el-button>
          <el-tag v-if="canQueryAssociatedFiles && !associatedFilesError" class="scheme-d-tag" size="small" type="info">共 {{ associatedFilesTotal }} 份</el-tag>
        </div>
      </div>
      <div
        v-loading="associatedFilesLoading"
        class="dcc-project-code-associated-files"
        data-testid="dcc-project-code-associated-files"
      >
        <el-alert v-if="!canQueryAssociatedFiles" title="当前账号无受控文件查询权限，无法查看关联文档。" type="info" :closable="false" />
        <el-alert v-else-if="associatedFilesError" :title="associatedFilesError" type="error" :closable="false" />
        <template v-else-if="associatedNavigationFiles.length > 0">
          <div class="dcc-project-code-associated-layout">
            <section class="dcc-project-code-associated-panel">
              <div class="dcc-project-code-associated-panel-title">阶段</div>
              <div
                class="dcc-project-code-associated-stage-list"
                data-testid="dcc-project-code-associated-stage-list"
              >
                <button
                  v-for="stage in associatedStageGroups"
                  :key="stage.key"
                  type="button"
                  class="dcc-project-code-associated-list-item"
                  :class="{ 'is-active': selectedAssociatedStageKey === stage.key }"
                  @click="selectAssociatedStage(stage.key)"
                >
                  <span class="dcc-project-code-associated-item-label">{{ stage.label }}</span>
                  <el-tag class="scheme-d-tag" size="small" type="info">{{ stage.count }} 份</el-tag>
                </button>
              </div>
            </section>

            <section class="dcc-project-code-associated-panel">
              <div class="dcc-project-code-associated-panel-title">文件类型</div>
              <div
                v-if="selectedAssociatedStageGroup?.types.length"
                class="dcc-project-code-associated-type-list"
                data-testid="dcc-project-code-associated-type-list"
              >
                <button
                  v-for="typeGroup in selectedAssociatedStageGroup.types"
                  :key="typeGroup.key"
                  type="button"
                  class="dcc-project-code-associated-list-item"
                  :class="{ 'is-active': selectedAssociatedTypeKey === typeGroup.key }"
                  @click="selectAssociatedType(typeGroup.key)"
                >
                  <span class="dcc-project-code-associated-item-label">{{ typeGroup.label }}</span>
                  <el-tag class="scheme-d-tag" size="small" type="info">{{ typeGroup.files.length }} 份</el-tag>
                </button>
              </div>
              <el-empty v-else description="当前阶段暂无文件类型" :image-size="64" />
            </section>

            <section
              class="dcc-project-code-associated-panel dcc-project-code-associated-file-table"
              data-testid="dcc-project-code-associated-file-table"
            >
              <div class="dcc-project-code-associated-panel-title">
                <span>{{ selectedAssociatedTypeGroup?.label || '文件列表' }}</span>
                <el-tag class="scheme-d-tag" size="small" type="info">
                  {{ selectedAssociatedFilesTotal }} 份
                </el-tag>
              </div>
                <el-table
                  :data="selectedAssociatedPagedFiles"
                  :show-overflow-tooltip="true"
                  :row-class-name="resolveAssociatedFileRowClassName"
                  @selection-change="handleAssociatedFileSelectionChange"
                >
                  <el-table-column type="selection" width="48" :selectable="isAssociatedControlledFileSelectable" />
                <el-table-column label="文件名称" prop="fileName" min-width="360">
                  <template #default="{ row }">
                    <el-link v-if="canOpenAssociatedFileDetail(row)" type="primary" @click="openControlledFileDetail(row)">
                      {{ row.fileName || row.title || '-' }}
                    </el-link>
                    <span v-else>{{ row.fileName || row.title || '-' }}</span>
                    <el-tag
                      v-if="isAssociatedRouteFocus(row)"
                      class="ml-6px scheme-d-tag"
                      data-testid="dcc-project-code-associated-route-focus"
                      size="small"
                      type="success"
                    >
                      当前联动
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="文件编号" prop="fileNumber" min-width="280" />
                <el-table-column label="版本" prop="versionNo" width="90" />
                <el-table-column label="状态" prop="status" width="120"><template #default="{ row }">{{ getDccControlledFileStatusLabel(row.status) }}</template></el-table-column>
                <el-table-column label="发布时间" prop="publishedTime" width="180">
                  <template #default="{ row }">
                    {{ formatControlledFileDateTime(row.publishedTime) }}
                  </template>
                </el-table-column>
              </el-table>
              <Pagination
                v-if="selectedAssociatedFilesTotal > 0"
                v-model:limit="associatedFilePage.pageSize"
                v-model:page="associatedFilePage.pageNo"
                :total="selectedAssociatedFilesTotal"
                class="dcc-project-code-associated-file-pagination"
                @pagination="handleAssociatedFilePagination"
              />
            </section>
          </div>
        </template>
        <el-table v-else :data="[]" :show-overflow-tooltip="true">
          <el-table-column label="文件名称" prop="fileName" min-width="360" />
          <el-table-column label="文件编号" prop="fileNumber" min-width="280" />
          <el-table-column label="版本" prop="versionNo" width="90" />
          <el-table-column label="状态" prop="status" width="120"><template #default="{ row }">{{ getDccControlledFileStatusLabel(row.status) }}</template></el-table-column>
          <el-table-column label="发布时间" prop="publishedTime" width="180" />
        </el-table>
      </div>
      </template>
      <el-alert v-else type="info" :closable="false" title="仅可查看该项目基础资料；项目文件仍须单独授权。" />
    </div>
  </el-drawer>

  <ProjectAttributeConfigurationDialog ref="projectAttributeDialogRef" @saved="projectAttributesSaved" />
  <ProjectFolderTemplateSelector ref="folderTemplateSelectorRef" @applied="projectFolderPanelRef?.reload($event)" />
  <ProjectFileTemplateEditor
    ref="projectFileTemplateEditorRef"
    @saved="handleProjectFileTemplateSaved"
  />

  <Dialog v-model="assignmentDialogVisible" class="scheme-d-form-control" title="分配修正任务" width="920px">
    <el-form label-width="96px">
      <el-form-item label="被分配人">
        <UserSelectV2
          v-model="assignmentForm.assigneeUserId"
          class="!w-full"
          :candidate-loading="assignmentUsersLoading"
          placeholder="请选择用户"
          :clearable="false"
          :user-options="assignmentUsers"
        />
      </el-form-item>
      <el-form-item label="分配范围">
        <el-radio-group v-model="assignmentForm.scopeMode">
          <el-radio-button :label="DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_ALL">
            当前关联全部文件
          </el-radio-button>
          <el-radio-button :label="DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_SELECTED">
            当前选中文件
          </el-radio-button>
        </el-radio-group>
        <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
          <template v-if="assignmentForm.scopeMode === DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_SELECTED">
            将按全局候选中勾选的 {{ selectedAssignmentCandidateIds.length }} 份文件生成快照。
          </template>
          <template v-else>
            将为当前项目关联的 {{ associatedFilesTotal }} 份文件生成快照。
          </template>
        </div>
      </el-form-item>
      <el-form-item
        v-if="assignmentForm.scopeMode === DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_SELECTED"
        label="选择文件"
      >
        <div class="w-full" data-testid="dcc-project-code-assignment-global-search">
          <div class="mb-8px flex gap-8px">
            <el-input
              v-model="assignmentCandidateQuery.keyword"
              clearable
              placeholder="全局搜索文件名称或编号"
              @keyup.enter="searchAssignmentCandidates"
            />
            <el-button
              class="scheme-d-btn scheme-d-btn--primary"
              type="primary"
              :loading="assignmentCandidatesLoading"
              @click="searchAssignmentCandidates"
            >
              搜索
            </el-button>
          </div>
          <el-table
            v-loading="assignmentCandidatesLoading"
            :data="assignmentCandidates"
            row-key="id"
            :row-class-name="resolveAssignmentCandidateRowClass"
            @selection-change="handleAssignmentCandidateSelectionChange"
          >
            <el-table-column type="selection" width="48" :selectable="isAssignmentCandidateSelectable" />
            <el-table-column label="文件" min-width="220">
              <template #default="{ row }">{{ row.fileName || row.fileNumber || '-' }}</template>
            </el-table-column>
            <el-table-column label="当前项目" min-width="190">
              <template #default="{ row }">
                {{ row.currentProjectName || '未归属' }}
                <span v-if="row.currentProjectCode"> / {{ row.currentProjectCode }}</span>
              </template>
            </el-table-column>
            <el-table-column label="版本" prop="versionNo" width="80" />
            <el-table-column label="状态" prop="status" width="220">
              <template #default="{ row }">
                <el-tag class="scheme-d-tag" :type="row.selectable === false ? 'warning' : 'success'">
                  {{ row.status }}
                </el-tag>
                <div v-if="row.selectable === false" class="mt-4px text-12px text-[var(--el-color-warning)]">
                  {{
                    row.disabledReason ||
                    '审批中的文件不可创建修正任务，请先撤回或完成审批后处理'
                  }}
                </div>
              </template>
            </el-table-column>
          </el-table>
          <Pagination
            v-if="assignmentCandidatesTotal > 0"
            v-model:limit="assignmentCandidateQuery.pageSize"
            v-model:page="assignmentCandidateQuery.pageNo"
            :total="assignmentCandidatesTotal"
            @pagination="loadAssignmentCandidates"
          />
        </div>
      </el-form-item>
      <el-form-item label="有效期">
        <el-date-picker
          v-model="assignmentForm.expireTime"
          class="!w-full"
          type="datetime"
          value-format="YYYY-MM-DDTHH:mm:ss"
          placeholder="不填表示长期有效"
        />
      </el-form-item>
      <el-form-item label="说明">
        <el-input
          v-model="assignmentForm.assignmentReason"
          clearable
          maxlength="512"
          type="textarea"
          :autosize="{ minRows: 3, maxRows: 5 }"
          placeholder="请输入分配原因"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button class="scheme-d-btn scheme-d-btn--neutral" @click="assignmentDialogVisible = false">
          取消
        </el-button>
        <el-button
          class="scheme-d-btn scheme-d-btn--success"
          type="primary"
          :loading="assignmentSubmitting"
          @click="submitAssignmentDialog"
        >
          创建分配
        </el-button>
      </div>
    </template>
  </Dialog>

  <el-drawer
    v-model="assignmentRecordsVisible"
    class="scheme-d-basic-data-page scheme-d-basic-data-page--dcc-project-code"
    title="分配记录"
    size="920px"
    data-testid="dcc-project-code-assignment-records-drawer"
  >
    <el-table
      v-loading="assignmentRecordsLoading"
      :data="assignmentRecords"
      :show-overflow-tooltip="true"
    >
      <el-table-column label="任务编号" prop="assignmentNo" min-width="180" />
      <el-table-column label="产品名称" prop="projectName" min-width="180">
        <template #default="{ row }">{{ row.projectName || '-' }}</template>
      </el-table-column>
      <el-table-column label="产品编号" prop="projectCode" min-width="140">
        <template #default="{ row }"><ProductCodeLink :code="row.projectCode" empty-text="-" /></template>
      </el-table-column>
      <el-table-column label="被分配人" prop="assigneeNickname" min-width="120">
        <template #default="{ row }">{{ row.assigneeNickname || row.assigneeUserId }}</template>
      </el-table-column>
      <el-table-column label="文件" prop="fileCount" width="80" />
      <el-table-column label="已改文件" prop="changedFileCount" width="90" />
      <el-table-column label="字段" prop="changedFieldCount" width="80" />
      <el-table-column label="状态" prop="status" width="100" />
      <el-table-column label="分配时间" prop="assignedTime" width="180">
        <template #default="{ row }">{{ formatControlledFileDateTime(row.assignedTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">

          <el-button
            link
            class="scheme-d-row-action scheme-d-row-action--danger"
            type="danger"
            :disabled="row.status !== 'ACTIVE'"
            @click="handleRevokeAssignment(row)"
            v-hasPermi="['dcc:project-code-assignment:revoke']"
          >
            撤回
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="assignmentRecordQuery.pageSize"
      v-model:page="assignmentRecordQuery.pageNo"
      :total="assignmentRecordsTotal"
      @pagination="loadAssignmentRecords"
    />
  </el-drawer>

  <Dialog
    v-model="projectAccessRulesVisible"
    class="scheme-d-form-control"
    title="项目编辑/浏览授权"
    width="1080px"
    data-testid="dcc-project-code-access-rules-dialog"
  >
    <div v-loading="projectAccessRulesLoading">
      <el-alert v-if="projectAccessRulesLoadError" type="error" :closable="false" title="权限、人员或部门加载失败，无法保存。请重新加载。" />
      <el-button v-if="projectAccessRulesLoadError" @click="openProjectAccessRules(projectAccessRuleProject || undefined)">重新加载</el-button>
      <el-alert
        class="mb-12px"
        type="warning"
        :closable="false"
        show-icon
        title="每个项目只有一个负责人 OWNER，必须选择启用的用户账号，不设置生效或过期时间；与编辑中的负责人同步。OWNER 已包含编辑和浏览，EDIT 已包含浏览。同一授权主体只能保留一条启用规则。编辑还须具有独立的全局编辑资格及文件类型编辑授权。"
      />
      <div class="mb-12px flex items-center justify-between">
        <span>
          当前项目：{{ projectAccessRuleProject?.projectName || '-' }}
          <template v-if="projectAccessRuleProject?.projectCode">
            / {{ projectAccessRuleProject.projectCode }}
          </template>
        </span>
        <div class="flex gap-8px">
          <el-button v-if="!projectAccessRuleFormRows.some(row => row.accessLevel === 'OWNER')" :disabled="!projectAccessRulesLoaded || projectAccessRulesLoading" @click="addProjectAccessRuleRow('OWNER')">添加负责人</el-button>
          <el-button class="scheme-d-btn scheme-d-btn--neutral" plain :disabled="!projectAccessRulesLoaded || projectAccessRulesLoading || projectAccessRulesSaving" @click="openProjectBatchAuthorization">
            <Icon icon="ep:plus" class="mr-5px" />
            批量授权
          </el-button>
        </div>
      </div>
      <el-table
        :data="projectAccessRuleFormRows"
        :empty-text="projectAccessRulesLoadError ? '加载失败，请重新加载' : '暂无数据'"
        border
        data-testid="dcc-project-code-access-rules-table"
      >
        <el-table-column label="授权主体类型" min-width="140">
          <template #default="{ row }">
            <el-select
              v-model="row.subjectType"
              class="!w-full"
              @change="handleProjectAccessSubjectTypeChange(row)"
            >
              <el-option
                v-for="option in projectAccessSubjectTypeOptions.filter(option => row.accessLevel !== 'OWNER' || option.value === 'USER')"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="授权主体" min-width="220">
          <template #default="{ row }">
            <UserSelectV2
              v-if="row.subjectType === 'USER'"
              v-model="row.subjectId"
              class="!w-full"
              :candidate-loading="projectAccessRuleUsersLoading"
              :clearable="false"
              :user-options="projectAccessRuleUsers"
            />
            <el-tree-select
              v-else-if="row.subjectType === 'DEPT'"
              v-model="row.subjectId"
              class="!w-full"
              :data="projectAccessDepartmentTree"
              :props="defaultProps"
              check-strictly
              filterable
              node-key="id"
              placeholder="请选择部门"
              :render-after-expand="false"
            />
            <el-input-number
              v-else
              v-model="row.subjectId"
              class="!w-full"
              :min="1"
              :precision="0"
              controls-position="right"
            />
          </template>
        </el-table-column>
        <el-table-column label="权限级别" min-width="140">
          <template #default="{ row }">
            <el-select v-model="row.accessLevel" class="!w-full" :disabled="row.accessLevel === 'OWNER'">
              <el-option v-if="row.accessLevel === 'OWNER'" label="正式负责人 OWNER" value="OWNER" />
              <el-option
                v-for="option in projectAccessLevelOptions"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="启用" width="88" align="center">
          <template #default="{ row }">
            <el-switch v-model="row.active" />
          </template>
        </el-table-column>
        <el-table-column label="生效时间" min-width="190">
          <template #default="{ row }">
            <el-date-picker
              v-model="row.validFrom"
              class="!w-full"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ss"
            />
          </template>
        </el-table-column>
        <el-table-column label="过期时间" min-width="190">
          <template #default="{ row }">
            <el-date-picker
              v-model="row.expireTime"
              class="!w-full"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ss"
            />
          </template>
        </el-table-column>
        <el-table-column label="变更原因（选填）" min-width="220">
          <template #default="{ row }">
            <el-input
              v-model="row.changeReason"
              maxlength="512"
              show-word-limit
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              class="scheme-d-row-action scheme-d-row-action--danger"
              type="danger"
              @click="removeProjectAccessRuleRow(row.rowKey)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button class="scheme-d-btn scheme-d-btn--neutral" @click="projectAccessRulesVisible = false">
          取消
        </el-button>
        <el-button
          class="scheme-d-btn scheme-d-btn--success"
          type="primary"
          data-testid="dcc-project-code-access-rules-save"
          :loading="projectAccessRulesSaving"
          :disabled="!projectAccessRulesLoaded || projectAccessRulesLoading"
          @click="submitProjectAccessRules"
        >
          保存正式权限
        </el-button>
      </div>
    </template>
  </Dialog>
  <el-dialog v-model="projectBatchVisible" title="批量项目授权" width="640px" :close-on-click-modal="false" :close-on-press-escape="!projectAccessRulesSaving" :show-close="!projectAccessRulesSaving" append-to-body>
    <el-form label-width="100px" :disabled="projectAccessRulesSaving">
      <el-form-item label="权限" required>
        <el-radio-group v-model="projectBatchAction" @change="resetProjectBatchDepartment">
          <el-radio-button value="EDIT">编辑</el-radio-button>
          <el-radio-button value="VIEW">浏览</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="部门" required>
        <el-tree-select
          v-model="projectBatchDepartmentId"
          :data="projectAccessDepartmentTree"
          :disabled="!projectBatchAction"
          :props="defaultProps"
          check-strictly
          clearable
          filterable
          node-key="id"
          placeholder="先选权限，再选择部门"
          class="w-full"
          :render-after-expand="false"
          @change="projectBatchUserIds = []"
        />
      </el-form-item>
      <el-form-item label="授权范围" required>
        <el-radio-group v-model="projectBatchScope" :disabled="!projectBatchDepartmentId" @change="projectBatchUserIds = []">
          <el-radio value="DEPT">整个部门</el-radio>
          <el-radio value="USER">部门内部分人员</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="projectBatchScope === 'USER'" label="人员" required>
        <UserSelectV2 v-model="projectBatchUserIds" multiple :disabled="!projectBatchDepartmentId" :dept-id="projectBatchDepartmentId" :department-options="projectAccessDepartments" :user-options="projectBatchDepartmentUsers" placeholder="勾选需要授权的人员，可多选" />
      </el-form-item>
      <el-alert type="info" :closable="false" title="整个部门授权包含下级部门，人员调动后随部门归属生效；部分人员只授权给选中的人。重复对象保留较高权限及原有时间设置，负责人不变。保存时会一并保存当前项目中尚未保存的规则。" />
    </el-form>
    <template #footer>
      <el-button :disabled="projectAccessRulesSaving" @click="projectBatchVisible = false">取消</el-button>
      <el-button type="primary" :loading="projectAccessRulesSaving" :disabled="!projectAccessRulesLoaded || projectAccessRulesLoading || !projectBatchAction || !projectBatchDepartmentId || (projectBatchScope === 'USER' && !projectBatchUserIds.length)" @click="saveProjectBatchAuthorization">保存授权</el-button>
    </template>
  </el-dialog>
</template>

<script lang="ts" setup>
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { defaultProps, handleTree } from '@/utils/tree'
import { getDccControlledFileStatusLabel } from '../../shared/lifecycle'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import UserSelectV2 from '@/views/system/user/components/UserSelectV2.vue'
import { departmentIds } from '@/views/system/user/components/userPicker'
import { getSimpleDeptList, type DeptVO } from '@/api/system/dept'
import { onActivated } from 'vue'
import { dateFormatter2 } from '@/utils/formatTime'
import { canOpenBusinessLink, canResolveBusinessLink } from '@/utils/businessLinkAccess'
import { buildControlledFileViewerPath } from '../../view/presentation'
import { checkPermi, checkRole } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import download from '@/utils/download'
import RouteSopLibrary from '@/views/mes/pro/route/components/RouteSopLibrary.vue'
import type { FormRules } from 'element-plus'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import {
  exportControlledFileRecognitionRecordExcel,
  getControlledFileBatchRecognitionTask,
  getLatestControlledFileBatchRecognitionTask,
  updateControlledFileMetadata,
  type ControlledFileBatchRecognitionTaskRespVO,
  type ControlledFileMetadataUpdateReqVO,
  type ControlledFileVO
} from '@/api/dcc/controlledFile/workflow'
import type { DccFileTypeTaxonomyVO } from '@/api/dcc/controlledFile/fileTypeTaxonomies'
import { canOpenProjectLinkedPage } from './project-linked-navigation'
import type {
  DccProjectCodeAssociatedFileAiCategoryRespVO,
  DccProjectAccessRuleRespVO,
  DccProjectAccessRuleSaveReqVO,
  DccProjectCodeImportPreviewRespVO,
  DccProjectCodeImportRowRespVO,
  DccProjectCodePageReqVO,
  DccProjectCodeRespVO,
  DccProjectCodeSaveReqVO,
  DccProjectCodeUpdateReqVO,
  DccProjectFileTemplateItemRespVO,
  DccProjectFileTemplateRespVO,
  DccProductOnboardingCreateReqVO,
  DccProductOnboardingRespVO
} from '@/api/dcc/controlledFile/projectCodes'
import {
  approveProductOnboardingRequest,
  classifyProjectCodeAssociatedFileByAi,
  createProjectCode,
  createProductOnboardingRequest,
  DCC_PROJECT_CODE_STATUS_DISABLE,
  DCC_PROJECT_CODE_STATUS_ENABLE,
  deleteProjectCode,
  getProjectCodeAssociatedFileAiCategoryCandidates,
  getProjectCodeAccessRules,
  getProjectCode,
  getProjectCodeControlledFilesPage,
  getProjectCodeFileTaxonomies,
  getProjectCodeFileTemplate,
  getProjectCodeImportTemplate,
  getPendingProductOnboardingRequests,
  getProjectCodePage,
  importProjectCodeConfirm,
  importProjectCodePreview,
  replaceProjectCodeAccessRules,
  updateProjectCode
} from '@/api/dcc/controlledFile/projectCodes'
import ProjectFileTemplateEditor from './ProjectFileTemplateEditor.vue'
import ProjectAttributeConfigurationDialog from './ProjectAttributeConfigurationDialog.vue'
import ProjectFolderTemplateSelector from './ProjectFolderTemplateSelector.vue'
import CatalogWorkbookActions from './CatalogWorkbookActions.vue'
import ProjectFolderTreePanel from './ProjectFolderTreePanel.vue'
import ProjectAttributesFields from '../../project-attributes/ProjectAttributesFields.vue'
import { emptyAttributes, validateAttributes, type ProjectAttributes } from '../../project-attributes/state'
import {
  getDccProjectGovernanceStatus,
  type DccProjectGovernanceStatusVO
} from '@/api/mes/pro/dccProjectGovernance'
import {
  QcTemplateApi,
  type QaInspectionRegulationProjectStatusVO
} from '@/api/mes/qc/template'
import { formatControlledFileDateTime } from '../../detail/presentation'
import { BatchRecordReportApi } from '@/api/mes/pro/batchrecordreport'
import { openControlledFileViewer } from '../../shared/viewer-navigation'
import {
  DCC_TECHNICAL_DOCUMENT_ROOT_NAME,
  DCC_UNCLASSIFIED_TAXONOMY_STAGE,
  type DccFileTypeTaxonomyStageTypeOption,
  buildDccFileTypeTaxonomyStageNameMap,
  buildDccFileTypeTaxonomyStageTypeNameMap,
  buildDccFileTypeTaxonomyStageTypeOptionsMap,
  getDccFileTypeTaxonomyStageRows,
  getDccRegistrationCertificateTaxonomyIds,
  resolveDccFileTypeTaxonomyStageName,
  resolveDccFileTypeTaxonomyStageTypeName,
  toDccFileTypeTaxonomyStageOptions
} from '../../shared/file-type-taxonomy-stage'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import {
  DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_ALL,
  DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_SELECTED,
  createProjectCodeAssignment,
  getProjectCodeAssignmentCandidatePage,
  getProjectCodeAssignmentPage,
  revokeProjectCodeAssignment,
  type DccProjectCodeAssignmentCandidateRespVO,
  type DccProjectCodeAssignmentCreateReqVO,
  type DccProjectCodeAssignmentRespVO
} from '@/api/dcc/controlledFile/projectCodeAssignments'
import {
  getProductSimpleList,
  MDM_PRODUCT_STATUS_ENABLE,
  type MdmProductSimpleRespVO
} from '@/api/mdm/product'

defineOptions({ name: 'ProjectCodeTabPanel' })

type AssociatedTypeGroup = {
  key: string
  label: string
  taxonomyId?: number
  files: ControlledFileVO[]
}

type AssociatedStageGroup = {
  key: string
  label: string
  count: number
  types: AssociatedTypeGroup[]
}

type AssignmentUserOption = Pick<UserVO, 'id' | 'nickname' | 'username' | 'deptId'> &
  Partial<Pick<UserVO, 'status' | 'disabled'>>

type ProjectAccessRuleFormRow = Omit<DccProjectAccessRuleSaveReqVO, 'subjectId'> & {
  rowKey: string
  subjectId?: number
}

type ProductOnboardingFormData = DccProductOnboardingCreateReqVO

const DCC_PROJECT_CODE_ASSOCIATED_NAVIGATION_PAGE_SIZE = 200

const DCC_PROJECT_CODE_UNCLASSIFIED_TYPE = '未分类文件类型'
const DCC_REGISTRATION_CERTIFICATE_SOURCE_TYPE = 'DCC_REGISTRATION_CERTIFICATE'
const BATCH_AI_CATEGORY_POLL_INTERVAL_MS = 1000
const projectCodeConfigurationFilterOptions = [
  { label: '已配置', value: true },
  { label: '未配置', value: false }
]
const projectAccessSubjectTypeOptions = [
  { label: '用户', value: 'USER' },
  { label: '部门', value: 'DEPT' },
  { label: '角色', value: 'ROLE' },
  { label: '岗位', value: 'POSITION' }
]
const projectAccessLevelOptions = [
  { label: '编辑 EDIT', value: 'EDIT' },
  { label: '浏览 VIEW', value: 'VIEW' }
]

const submitProjectAccessRules = async () => {
  const projectCodeId = projectAccessRuleProject.value?.id
  if (!projectCodeId) {
    message.error('请选择项目代码')
    return
  }
  if (!projectAccessRulesVisible.value || !projectAccessRulesLoaded.value || projectAccessRulesLoading.value || projectAccessRulesSaving.value) {
    message.error('权限数据尚未完整加载，请重试后保存')
    return
  }
  const requestVersion = projectAccessRulesRequestVersion
  const rules = normalizeProjectAccessRulePayload()
  if (!rules) {
    return
  }
  projectAccessRulesSaving.value = true
  try {
    const savedRules = await replaceProjectCodeAccessRules(projectCodeId, { rules })
    if (requestVersion !== projectAccessRulesRequestVersion || !projectAccessRulesVisible.value) return
    projectAccessRules.value = savedRules
    projectAccessRuleFormRows.value = savedRules.map((rule) => buildProjectAccessRuleFormRow(rule))
    await projectAttributesSaved(projectCodeId)
    message.success('项目编辑/浏览授权已保存')
    projectAccessRulesVisible.value = false
    return true
  } finally {
    projectAccessRulesSaving.value = false
  }
}

const projectCodeQuickFilterDefinitions: TableQuickFilterDefinition[] = [
  {
    key: 'productCode',
    label: '产品编码',
    type: 'text',
    queryParamKey: 'productCode',
    operators: ['contains', 'eq'],
    placeholder: '请输入产品编码'
  },
  {
    key: 'projectLeader',
    label: '负责人',
    type: 'text',
    queryParamKey: 'projectLeader',
    operators: ['contains', 'eq'],
    placeholder: '请输入负责人姓名'
  },
  {
    key: 'docControlNo',
    label: '文控',
    type: 'text',
    queryParamKey: 'keyword',
    operators: ['contains'],
    placeholder: '请输入文控'
  },
  {
    key: 'primaryCode',
    label: '主编码',
    type: 'text',
    queryParamKey: 'keyword',
    operators: ['contains'],
    placeholder: '请输入主编码'
  },
  {
    key: 'projectName',
    label: '项目名称',
    type: 'text',
    queryParamKey: 'projectName',
    operators: ['contains'],
    placeholder: '请输入项目名称'
  },
  {
    key: 'projectCode',
    label: '项目代码',
    type: 'text',
    queryParamKey: 'projectCode',
    operators: ['contains'],
    placeholder: '请输入项目代码'
  },
  {
    key: 'category',
    label: '类别',
    type: 'text',
    queryParamKey: 'category',
    operators: ['eq'],
    placeholder: '请输入类别'
  },
  {
    key: 'routeConfigured',
    label: '工艺路线配置',
    type: 'select',
    queryParamKey: 'routeConfigured',
    operators: ['eq'],
    options: projectCodeConfigurationFilterOptions,
    placeholder: '请选择工艺路线配置状态'
  },
  {
    key: 'mainBatchRecordConfigured',
    label: '主批记录配置',
    type: 'select',
    queryParamKey: 'mainBatchRecordConfigured',
    operators: ['eq'],
    options: projectCodeConfigurationFilterOptions,
    placeholder: '请选择主批记录配置状态'
  },
  {
    key: 'qaRegulationConfigured',
    label: 'QA规程配置',
    type: 'select',
    queryParamKey: 'qaRegulationConfigured',
    operators: ['eq'],
    options: projectCodeConfigurationFilterOptions,
    placeholder: '请选择QA规程配置状态'
  }
]

const projectCodeDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'docControlNo', label: '文控', minWidth: 130 },
  { key: 'primaryCode', label: '主编码', minWidth: 100 },
  { key: 'projectName', label: '项目名称', minWidth: 220 },
  { key: 'projectCode', label: '项目代码', minWidth: 120 },
  { key: 'category', label: '类别', minWidth: 120 },
  { key: 'associatedFileCount', label: '关联文件数', width: 120, sortable: 'custom' },
  { key: 'routeStatus', label: '工艺路线', width: 140, sortable: 'custom', sortOrders: ['ascending', 'descending'] },
  { key: 'qaRegulationStatus', label: 'QA规程', width: 130, sortable: 'custom', sortOrders: ['ascending', 'descending'] },
  { key: 'updateTime', label: '更新时间', width: 180 },
  { key: 'actions', label: '关联文档', width: 360, hideable: false, business: false }
]

const {
  columns: projectCodeColumns,
  saving: projectCodeColumnSaving,
  isColumnVisible: isProjectCodeColumnVisible,
  getColumnWidthString: getProjectCodeColumnWidthString,
  getColumnMinWidthString: getProjectCodeColumnMinWidthString,
  handleHeaderDragend: handleProjectCodeHeaderDragend,
  saveConfig: saveProjectCodeColumnConfig
} = useUserTableColumns('dcc.projectCode.main', projectCodeDefaultColumns)

const message = useMessage()
const route = useRoute()
const router = useRouter()
const canOpenLinkedPage = (path: string, permission: string) => canOpenProjectLinkedPage(router, path, permission)
const canQueryAssociatedFiles = computed(() => checkPermi(['dcc:project-code:query']) && checkPermi(['dcc:controlled-file:query']))
const userStore = useUserStore()
const isMyProject = (row: DccProjectCodeRespVO) =>
  row.projectLeaderUserId != null && String(row.projectLeaderUserId) === String(userStore.getUser.id)
const isProjectAdministrator = computed(() => checkRole(['super_admin', 'tenant_admin', 'dcc_project_code_admin']))
const isProjectLeaderRole = computed(() => checkRole(['dcc_project_leader']) && !isProjectAdministrator.value)
const canMaintainProjectMetadata = (row?: DccProjectCodeRespVO | null) => !!row &&
  (!isProjectLeaderRole.value || String(row.projectLeaderUserId) === String(userStore.getUser.id))
const canManageProjectAccessRules = (row?: DccProjectCodeRespVO | null) => !!row &&
  ((isProjectAdministrator.value && checkPermi(['dcc:project-code:update'])) ||
    (isProjectLeaderRole.value && canMaintainProjectMetadata(row)))
const associatedFilesError = ref('')
const openProjectRequestEntry = (mode: 'create' | 'records') => router.push({
  path: '/mdm/product-catalog', query: { requestOpen: mode, from: 'project-code' }
})
const loading = ref(false)

const previewLoading = ref(false)
const confirmLoading = ref(false)
const detailLoading = ref(false)
const associatedFilesLoading = ref(false)
const importVisible = ref(false)
const recognitionJsonImportVisible = ref(false)
const recognitionJsonImporting = ref(false)
const recognitionJsonImportProject = ref<DccProjectCodeRespVO | null>(null)
const recognitionJsonImportFile = ref<File | null>(null)
const detailDrawerVisible = ref(false)
const formVisible = ref(false)
const formLoading = ref(false)
const bindingProducts = ref<MdmProductSimpleRespVO[]>([])
const bindingProductsLoading = ref(false)
const bindingProductsFailed = ref(false)
const canQueryBindingProducts = computed(() => checkPermi(['mdm:product:query']))
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const hasLoaded = ref(false)
const list = ref<DccProjectCodeRespVO[]>([])
const total = ref(0)
const fileTypeTaxonomies = ref<DccFileTypeTaxonomyVO[]>([])
const dccProjectGovernanceByProjectName = ref<Record<string, DccProjectGovernanceStatusVO>>({})
type ProjectStatusLoadState = 'idle' | 'loading' | 'loaded' | 'error'
const governanceStatusLoadState = ref<ProjectStatusLoadState>('idle')
const governanceStatusError = ref('')
const qaRegulationStatusLoadState = ref<ProjectStatusLoadState>('idle')
const qaRegulationStatusError = ref('')
const qaRegulationStatusByDccProjectCodeId = ref<
  Record<number, QaInspectionRegulationProjectStatusVO>
>({})
const qaRegulationStatusPermissionDenied = ref(false)
const selectedProjectCode = ref<DccProjectCodeRespVO | null>(null)
const projectAttributeDialogRef = ref<InstanceType<typeof ProjectAttributeConfigurationDialog>>()
const folderTemplateSelectorRef = ref<InstanceType<typeof ProjectFolderTemplateSelector>>()
const projectFolderPanelRef = ref<InstanceType<typeof ProjectFolderTreePanel>>()
const projectDefaultAttributeResult = computed<{ attributes?: ProjectAttributes; error?: string }>(() => {
  const json = selectedProjectCode.value?.defaultAttributesJson
  if (!json) return {}
  try { return { attributes: validateAttributes(JSON.parse(json)) } }
  catch (cause) { return { error: cause instanceof Error ? cause.message : String(cause) } }
})
const projectAttributesSaved = async (id: number | string) => {
  const refreshed = await getProjectCode(id)
  const previous = list.value.find((row) => String(row.id) === String(id))
  if (previous && !isMyProject(previous) && isMyProject(refreshed)) {
    queryParams.pageNo = 1
  }
  if (String(selectedProjectCode.value?.id) === String(id)) selectedProjectCode.value = refreshed
  if (String(projectAccessRuleProject.value?.id) === String(id)) projectAccessRuleProject.value = refreshed
  if (formVisible.value && String(formData.value.id) === String(id)) formData.value.projectLeader = refreshed.projectLeader || ''
  await getList()
}
const projectFileTemplateEditorRef = ref<InstanceType<typeof ProjectFileTemplateEditor>>()
const projectFileTemplateItems = ref<DccProjectFileTemplateItemRespVO[]>([])
const projectFileTemplateLoading = ref(false)
const projectFileTemplateError = ref('')
const associatedNavigationFiles = ref<ControlledFileVO[]>([])
const showHiddenAssociatedFolders = ref(false)
const associatedFilesTotal = ref(0)
const assignmentDialogVisible = ref(false)
const assignmentUsersLoading = ref(false)
const assignmentSubmitting = ref(false)
const assignmentCandidatesLoading = ref(false)
const assignmentCandidates = ref<DccProjectCodeAssignmentCandidateRespVO[]>([])
const assignmentCandidatesTotal = ref(0)
const selectedAssignmentCandidateIds = ref<Array<number | string>>([])
const assignmentUsers = ref<AssignmentUserOption[]>([])
const assignmentRecordsVisible = ref(false)
const assignmentRecordsLoading = ref(false)
const assignmentRecords = ref<DccProjectCodeAssignmentRespVO[]>([])
const assignmentRecordsTotal = ref(0)
const projectAccessRulesVisible = ref(false)
const projectAccessRulesLoaded = ref(false)
const projectAccessRulesLoadError = ref(false)
let projectAccessRulesRequestVersion = 0
const projectAccessRulesLoading = ref(false)
watch(projectAccessRulesVisible, (visible) => {
  if (!visible) {
    projectAccessRulesRequestVersion++
    projectAccessRulesLoaded.value = false
    projectBatchVisible.value = false
  }
}, { flush: 'sync' })
const projectAccessRulesSaving = ref(false)
const projectAccessRuleUsersLoading = ref(false)
const projectAccessRuleProject = ref<DccProjectCodeRespVO | null>(null)
const projectAccessRules = ref<DccProjectAccessRuleRespVO[]>([])
const projectAccessRuleFormRows = ref<ProjectAccessRuleFormRow[]>([])
const projectAccessRuleUsers = ref<AssignmentUserOption[]>([])
const projectAccessDepartments = ref<DeptVO[]>([])
const projectAccessDepartmentTree = computed(() =>
  handleTree(projectAccessDepartments.value.map((department) => ({ ...department, children: undefined })))
)
const projectBatchVisible = ref(false)
const projectBatchAction = ref<'EDIT' | 'VIEW'>()
const projectBatchDepartmentId = ref<number>()
const projectBatchScope = ref<'DEPT' | 'USER'>('DEPT')
const projectBatchUserIds = ref<Array<number | string>>([])
const projectBatchDepartmentUsers = computed(() => {
  if (!projectBatchDepartmentId.value) return []
  const ids = departmentIds(projectBatchDepartmentId.value, true, projectAccessDepartments.value)
  return projectAccessRuleUsers.value.filter(user => ids.includes(user.deptId))
})
const selectedAssociatedFileIds = ref<Array<number | string>>([])
const selectedAssociatedStageKey = ref('')
const selectedAssociatedTypeKey = ref('')
const focusedAssociatedFileId = ref<number | null>(null)
const aiCategoryRunning = ref(false)
const aiCategoryProcessed = ref(0)
const aiCategoryTotal = ref(0)
const unclassifiedAutoClassifyRunning = ref(false)
const listUnclassifiedAutoClassifyRunning = ref(false)
const listUnclassifiedAutoClassifyTotalProjects = ref(0)
const listUnclassifiedAutoClassifyProcessedProjects = ref(0)
const listUnclassifiedAutoClassifyProcessedFiles = ref(0)
const batchAiCategoryTask = ref<ControlledFileBatchRecognitionTaskRespVO | null>(null)
const batchAiCategoryDismissedTaskId = ref<number | null>(null)
const batchAiCategoryFailureExporting = ref(false)
let detailRequestSequence = 0
let qaRegulationStatusLoadSerial = 0
let batchAiCategoryPollTimer: ReturnType<typeof setTimeout> | null = null
let batchAiCategoryTerminalHandledTaskId: number | null = null
let projectAccessRuleRowSequence = 0
const importFileList = ref<any[]>([])
const importFile = ref<File | null>(null)
const previewResult = ref<DccProjectCodeImportPreviewRespVO | null>(null)
const importRows = computed<DccProjectCodeImportRowRespVO[]>(() => previewResult.value?.rows || [])
const productOnboardingVisible = ref(false)
const productOnboardingLoading = ref(false)
const productOnboardingSubmitting = ref(false)
const productOnboardingApproving = ref(false)
const productOnboardingProductLoading = ref(false)
const productOnboardingCreatedRequestId = ref<number | null>(null)
const productOnboardingFormRef = ref()
const productOnboardingProducts = ref<MdmProductSimpleRespVO[]>([])
const productOnboardingPendingRequests = ref<DccProductOnboardingRespVO[]>([])

const buildProjectAccessRuleFormRow = (
  rule: Partial<DccProjectAccessRuleRespVO> = { subjectType: 'USER', accessLevel: 'EDIT', active: true }
): ProjectAccessRuleFormRow => ({
  rowKey: `project-access-rule-${++projectAccessRuleRowSequence}`,
  subjectType: rule.subjectType || 'USER',
  subjectId: rule.subjectId || undefined,
  accessLevel: rule.accessLevel || 'EDIT',
  active: rule.active ?? true,
  validFrom: rule.validFrom || null,
  expireTime: rule.expireTime || null,
  changeReason: rule.changeReason || ''
})

const createProjectAccessRuleSeedRows = (): ProjectAccessRuleFormRow[] => [
  buildProjectAccessRuleFormRow({ subjectType: 'USER', accessLevel: 'OWNER', active: true })
]

const openProjectAccessRules = async (projectCode?: DccProjectCodeRespVO) => {
  if (projectAccessRulesSaving.value) return
  const targetProject = projectCode || selectedProjectCode.value
  if (!targetProject?.id || !canManageProjectAccessRules(targetProject)) {
    message.error('请选择项目代码')
    return
  }
  const requestVersion = ++projectAccessRulesRequestVersion
  projectAccessRuleProject.value = targetProject
  projectAccessRulesVisible.value = true
  projectAccessRulesLoaded.value = false
  projectAccessRulesLoadError.value = false
  projectAccessRules.value = []
  projectAccessRuleFormRows.value = []
  projectAccessRuleUsers.value = []
  projectAccessDepartments.value = []
  projectBatchVisible.value = false
  projectAccessRulesLoading.value = true
  projectAccessRuleUsersLoading.value = true
  try {
    const [rules, users, departments] = await Promise.all([
      getProjectCodeAccessRules(targetProject.id),
      getSimpleUserList(),
      getSimpleDeptList()
    ])
    if (requestVersion !== projectAccessRulesRequestVersion || !projectAccessRulesVisible.value) return
    projectAccessRuleUsers.value = users.filter(
      (user: AssignmentUserOption) => user.disabled !== true && (typeof user.status === 'undefined' || user.status === 0)
    )
    projectAccessRules.value = rules
    projectAccessDepartments.value = departments
    projectAccessRuleFormRows.value = rules.length > 0
      ? rules.map((rule) => buildProjectAccessRuleFormRow(rule))
      : createProjectAccessRuleSeedRows()
    projectAccessRulesLoaded.value = true
  } catch {
    if (requestVersion !== projectAccessRulesRequestVersion || !projectAccessRulesVisible.value) return
    projectAccessRulesLoadError.value = true
    message.error('项目权限、人员或部门加载失败，请重试')
  } finally {
    if (requestVersion === projectAccessRulesRequestVersion) {
      projectAccessRulesLoading.value = false
      projectAccessRuleUsersLoading.value = false
    }
  }
}

const addProjectAccessRuleRow = (accessLevel: 'OWNER' | 'EDIT' | 'VIEW' = 'EDIT') => {
  const ruleByAccessLevel: Record<'OWNER' | 'EDIT' | 'VIEW', Partial<DccProjectAccessRuleRespVO>> = {
    OWNER: { subjectType: 'USER', accessLevel: 'OWNER', active: true },
    EDIT: { subjectType: 'USER', accessLevel: 'EDIT', active: true },
    VIEW: { subjectType: 'USER', accessLevel: 'VIEW', active: true }
  }
  projectAccessRuleFormRows.value.push(buildProjectAccessRuleFormRow(ruleByAccessLevel[accessLevel]))
}

const resetProjectBatchDepartment = () => {
  projectBatchDepartmentId.value = undefined
  projectBatchUserIds.value = []
}

const openProjectBatchAuthorization = () => {
  projectBatchAction.value = undefined
  resetProjectBatchDepartment()
  projectBatchScope.value = 'DEPT'
  projectBatchVisible.value = true
}

const saveProjectBatchAuthorization = async () => {
  if (projectAccessRulesSaving.value || !projectAccessRulesLoaded.value || projectAccessRulesLoading.value || !projectBatchVisible.value) return
  try {
    const action = projectBatchAction.value
    if (action !== 'EDIT' && action !== 'VIEW') throw new Error('请先选择编辑或浏览权限')
    const departmentId = projectBatchDepartmentId.value
    if (!projectAccessDepartments.value.some(dept => dept.id === departmentId)) throw new Error('请选择有效授权部门')
    const scope = projectBatchScope.value
    if (scope !== 'DEPT' && scope !== 'USER') throw new Error('请选择授权范围')
    const subjectIds = scope === 'DEPT' ? [departmentId!] : [...new Set(projectBatchUserIds.value.map(String))].map(id => {
      const user = projectBatchDepartmentUsers.value.find(user => String(user.id) === id)
      if (!user) throw new Error('已选人员不在当前部门范围内，请重新选择')
      return user.id
    })
    if (!subjectIds.length) throw new Error('请选择部门内需要授权的人员')
    for (const subjectId of subjectIds) {
      const matches = projectAccessRuleFormRows.value.filter(row => row.subjectType === scope && String(row.subjectId) === String(subjectId))
      const existing = matches.find(row => row.accessLevel === 'OWNER') || matches.find(row => row.active) || matches[0]
      if (existing) {
        if (existing.accessLevel !== 'OWNER' && (!existing.active || action === 'EDIT')) existing.accessLevel = action
        existing.active = true
      } else {
        projectAccessRuleFormRows.value.push(buildProjectAccessRuleFormRow({ subjectType: scope, subjectId, accessLevel: action, active: true }))
      }
    }
    if (await submitProjectAccessRules()) projectBatchVisible.value = false
  } catch (error) {
    message.error(toChineseErrorMessage(error instanceof Error ? error.message : '批量项目授权失败'))
  }
}

const removeProjectAccessRuleRow = (rowKey: string) => {
  projectAccessRuleFormRows.value = projectAccessRuleFormRows.value.filter(
    (row) => row.rowKey !== rowKey
  )
}

const handleProjectAccessSubjectTypeChange = (row: ProjectAccessRuleFormRow) => {
  row.subjectId = undefined
}

const normalizeProjectAccessRulePayload = (): DccProjectAccessRuleSaveReqVO[] | null => {
  const rules: DccProjectAccessRuleSaveReqVO[] = []
  const activeSubjects = new Set<string>()
  for (const row of projectAccessRuleFormRows.value) {
    const subjectId = Number(row.subjectId)
    if (!Number.isInteger(subjectId) || subjectId <= 0) {
      message.error('正式权限规则必须填写有效授权主体')
      return null
    }
    const subjectKey = `${row.subjectType}:${subjectId}`
    if (row.active && activeSubjects.has(subjectKey)) {
      message.error(
        '同一授权主体只能保留一条启用的正式权限规则，请选择一个权限级别；OWNER 已包含编辑和浏览，EDIT 已包含浏览'
      )
      return null
    }
    if (row.active) activeSubjects.add(subjectKey)
    const changeReason = row.changeReason?.trim()
    rules.push({
      subjectType: row.subjectType,
      subjectId,
      accessLevel: row.accessLevel,
      active: row.active,
      validFrom: row.validFrom || null,
      expireTime: row.expireTime || null,
      changeReason
    })
  }
  const owners = rules.filter(rule => rule.accessLevel === 'OWNER')
  if (owners.length !== 1 || owners[0].subjectType !== 'USER' || !owners[0].active || owners[0].validFrom || owners[0].expireTime) {
    message.error('每个项目必须且只能配置一个用户账号作为负责人，负责人须启用且不设置生效或过期时间')
    return null
  }
  return rules
}

const productOnboardingFormData = reactive<ProductOnboardingFormData>({
  productMasterId: undefined,
  productCode: '',
  dccProductCode: '',
  productNameCn: '',
  productNameEn: '',
  modelSpecification: '',
  productCategory: '',
  docControlNo: '',
  projectName: '',
  projectCode: '',
  category: '',
  commissionedProduction: '',
  projectLeader: '',
  projectEngineer: '',
  storageLocation: '',
  priority: ''
})
const productOnboardingFormRules = reactive<FormRules>({
  projectName: [{ required: true, message: '目标项目名称不能为空', trigger: 'blur' }],
  projectCode: [{ required: true, message: '目标项目代码不能为空', trigger: 'blur' }]
})
const assignmentForm = reactive<{
  assigneeUserId?: number
  scopeMode: DccProjectCodeAssignmentCreateReqVO['scopeMode']
  expireTime: string
  assignmentReason: string
}>({
  assigneeUserId: undefined as number | undefined,
  scopeMode: DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_ALL,
  expireTime: '',
  assignmentReason: ''
})
const assignmentRecordQuery = reactive({
  pageNo: 1,
  pageSize: 10
})
const assignmentCandidateQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  listFilters: undefined as string | undefined,
  keyword: ''
})
const aiCategoryProgressPercent = computed(() =>
  aiCategoryTotal.value === 0 ? 0 : Math.floor((aiCategoryProcessed.value * 100) / aiCategoryTotal.value)
)
const canRunAiCategory = computed(
  () =>
    checkPermi(['dcc:project-code:update']) &&
    checkPermi(['dcc:controlled-file:update'])
)
const canRunAssociatedNameAutoClassify = computed(() => checkPermi(['dcc:controlled-file:update']))


const canRunBatchAiCategory = computed(
  () => canRunAiCategory.value && checkRole(['doc_control'])
)
const listUnclassifiedAutoClassifyProgressVisible = computed(
  () => listUnclassifiedAutoClassifyRunning.value
)
const listUnclassifiedAutoClassifyProgressPercent = computed(() =>
  listUnclassifiedAutoClassifyTotalProjects.value === 0
    ? 0
    : Math.floor(
        (listUnclassifiedAutoClassifyProcessedProjects.value * 100) /
          listUnclassifiedAutoClassifyTotalProjects.value
      )
)
const batchAiCategoryRunning = computed(() =>
  ['WAITING', 'RUNNING'].includes(batchAiCategoryTask.value?.status || '')
)
const batchAiCategoryProgressVisible = computed(() => {
  const task = batchAiCategoryTask.value
  return Boolean(
    task &&
      task.status !== 'COMPLETED' &&
      batchAiCategoryDismissedTaskId.value !== task.taskId
  )
})
const batchAiCategoryProcessed = computed(() => batchAiCategoryTask.value?.processedCount || 0)
const batchAiCategoryTotal = computed(() => batchAiCategoryTask.value?.totalCount || 0)
const batchAiCategoryMatchedFileCount = computed(() => batchAiCategoryTask.value?.successCount || 0)
const batchAiCategoryUnclassifiedFileCount = computed(
  () => batchAiCategoryTask.value?.unclassifiedCount || 0
)
const batchAiCategoryAmbiguousFileCount = computed(
  () => batchAiCategoryTask.value?.ambiguousCount || 0
)
const batchAiCategoryConflictFileCount = computed(() => batchAiCategoryTask.value?.conflictCount || 0)
const batchAiCategoryFailedFileCount = computed(() => batchAiCategoryTask.value?.failedCount || 0)
const batchAiCategorySkippedFileCount = computed(
  () => batchAiCategoryTask.value?.skippedExistingCount || 0
)
const batchAiCategoryFailureSummaries = computed(
  () => batchAiCategoryTask.value?.failureSummaries || []
)
const batchAiCategoryFailureStageLabels: Record<string, string> = {
  PRECONDITION: '前置校验',
  SOURCE_ACCESS: '源文件读取',
  RULE_MATCHING: '规则匹配',
  AI_CLASSIFICATION: 'AI 分类调用',
  RESULT_VALIDATION: '结果校验',
  PERSISTENCE: '结果保存',
  BATCH_ORCHESTRATION: '批量任务调度',
  UNCLASSIFIED: '历史数据未分类'
}
const formatBatchAiCategoryFailureStage = (stage: string) =>
  batchAiCategoryFailureStageLabels[stage] || stage
const batchAiCategoryOutcomeCount = computed(
  () =>
    batchAiCategoryMatchedFileCount.value +
    batchAiCategoryUnclassifiedFileCount.value +
    batchAiCategoryAmbiguousFileCount.value +
    batchAiCategoryConflictFileCount.value +
    batchAiCategoryFailedFileCount.value +
    batchAiCategorySkippedFileCount.value
)
const batchAiCategoryConsistencyMessage = computed(() => {
  if (!batchAiCategoryTask.value) {
    return ''
  }
  const processed = batchAiCategoryProcessed.value
  const total = batchAiCategoryTotal.value
  const outcomeCount = batchAiCategoryOutcomeCount.value
  if (processed > total) {
    return `已处理 ${processed} 超过总数 ${total}，结果合计 ${outcomeCount} 与已处理 ${processed} 不一致，请重新发起任务`
  }
  if (outcomeCount !== processed) {
    return `结果合计 ${outcomeCount} 与已处理 ${processed} 不一致，请重新发起任务`
  }
  return ''
})
const batchAiCategoryInterruptionMessage = computed(
  () => batchAiCategoryTask.value?.lastFailureMessage || ''
)
const batchAiCategoryStatusText = computed(() => {
  const labels: Record<string, string> = {
    WAITING: '等待执行',
    RUNNING: '执行中',
    COMPLETED: '已完成',
    FAILED: '失败',
    STOPPED: '已停止'
  }
  return labels[batchAiCategoryTask.value?.status || ''] || '未知'
})
const batchAiCategoryProgressPercent = computed(() =>
  batchAiCategoryTotal.value === 0
    ? 0
    : Math.floor((batchAiCategoryProcessed.value * 100) / batchAiCategoryTotal.value)
)
const resolveAiCategoryErrorMessage = (error: unknown) => {
  if (typeof error === 'string') {
    return error
  }
  if (error && typeof error === 'object') {
    const record = error as Record<string, any>
    return (
      record?.response?.data?.msg ||
      record?.response?.data?.message ||
      record?.data?.msg ||
      record?.data?.message ||
      record?.message ||
      '未知后端错误'
    )
  }
  return '未知后端错误'
}
const normalizeAssociatedLevel = (level: unknown) => String(level || '').trim()
const normalizeAutoClassifyText = (value: unknown) =>
  String(value || '')
    .normalize('NFKC')
    .toLowerCase()
    .replace(/\.[a-z0-9]{1,8}$/i, '')
    .replace(/[\s_\-—–/\\()[\]{}【】（）《》<>.,，。:：;；!！?？"'“”‘’]+/g, '')
    .trim()
const splitAutoClassifyTokens = (value: unknown) => {
  const normalized = normalizeAutoClassifyText(value)
  const tokens = new Set<string>()
  const words = normalized.match(/[a-z0-9]+|[\u4e00-\u9fa5]/gi) || []
  for (const word of words) {
    if (word) {
      tokens.add(word)
    }
  }
  for (const gramSize of [2, 3, 4]) {
    for (let index = 0; index <= normalized.length - gramSize; index += 1) {
      tokens.add(normalized.slice(index, index + gramSize))
    }
  }
  return Array.from(tokens)
}
const autoClassifyTextSimilarityScore = (left: string, right: string) => {
  if (!left || !right) {
    return 0
  }
  if (left === right) {
    return 1
  }
  const previous = Array.from({ length: right.length + 1 }, (_, index) => index)
  for (let leftIndex = 1; leftIndex <= left.length; leftIndex += 1) {
    const current = [leftIndex]
    for (let rightIndex = 1; rightIndex <= right.length; rightIndex += 1) {
      const substitutionCost = left[leftIndex - 1] === right[rightIndex - 1] ? 0 : 1
      current[rightIndex] = Math.min(
        current[rightIndex - 1] + 1,
        previous[rightIndex] + 1,
        previous[rightIndex - 1] + substitutionCost
      )
    }
    previous.splice(0, previous.length, ...current)
  }
  return 1 - previous[right.length] / Math.max(left.length, right.length)
}
const autoClassifyTokenOverlapScore = (left: string, right: string) => {
  const leftTokens = new Set(splitAutoClassifyTokens(left))
  const rightTokens = splitAutoClassifyTokens(right)
  if (leftTokens.size === 0 || rightTokens.length === 0) {
    return 0
  }
  const matched = rightTokens.filter((token) => leftTokens.has(token)).length
  return matched / rightTokens.length
}
const autoClassifySubstringScore = (left: string, right: string) => {
  if (!left || !right) {
    return 0
  }
  if (left.includes(right)) {
    return 1
  }
  if (right.includes(left)) {
    return left.length / right.length
  }
  return 0
}
const associatedTaxonomyStageRows = computed(() =>
  getDccFileTypeTaxonomyStageRows(fileTypeTaxonomies.value)
)
const associatedTaxonomyStageOptions = computed(() =>
  toDccFileTypeTaxonomyStageOptions(associatedTaxonomyStageRows.value)
)
const associatedTaxonomyStageNames = computed(
  () => new Set(associatedTaxonomyStageOptions.value.map((option) => option.value))
)
const associatedTaxonomyStageNameMap = computed(() =>
  buildDccFileTypeTaxonomyStageNameMap(fileTypeTaxonomies.value)
)
const associatedTaxonomyStageTypeNameMap = computed(() =>
  buildDccFileTypeTaxonomyStageTypeNameMap(fileTypeTaxonomies.value)
)
const associatedTaxonomyStageTypeOptionsMap = computed(() =>
  buildDccFileTypeTaxonomyStageTypeOptionsMap(fileTypeTaxonomies.value)
)
const hiddenAssociatedTaxonomyIds = computed(() =>
  getDccRegistrationCertificateTaxonomyIds(fileTypeTaxonomies.value)
)
const isAssociatedTaxonomyHidden = (taxonomyId?: number | string | null) =>
  !showHiddenAssociatedFolders.value && hiddenAssociatedTaxonomyIds.value.has(Number(taxonomyId))
const hiddenAssociatedFileCount = computed(() =>
  associatedNavigationFiles.value.filter((file) =>
    hiddenAssociatedTaxonomyIds.value.has(Number(file.fileTypeTaxonomyId))
  ).length
)
const associatedAutoClassifyTargetOptions = computed(() =>
  Array.from(associatedTaxonomyStageTypeOptionsMap.value.values()).flat()
)
const resolveAssociatedStageKey = (file: ControlledFileVO) => {
  const stage = normalizeAssociatedLevel(file.fileTypeLevel2)
  if (stage && associatedTaxonomyStageNames.value.has(stage)) {
    return stage
  }
  return (
    resolveDccFileTypeTaxonomyStageName(file, associatedTaxonomyStageNameMap.value) ||
    DCC_UNCLASSIFIED_TAXONOMY_STAGE
  )
}
const resolveAssociatedTypeName = (file: ControlledFileVO) => {
  const resolvedTaxonomyType = resolveDccFileTypeTaxonomyStageTypeName(
    file,
    associatedTaxonomyStageTypeNameMap.value
  )
  return (
    resolvedTaxonomyType?.typeName ||
    normalizeAssociatedLevel(file.fileTypeLevel3) ||
    DCC_PROJECT_CODE_UNCLASSIFIED_TYPE
  )
}
const isAssociatedFileUnclassified = (file: ControlledFileVO) =>
  resolveAssociatedStageKey(file) === DCC_UNCLASSIFIED_TAXONOMY_STAGE ||
  resolveAssociatedTypeName(file) === DCC_PROJECT_CODE_UNCLASSIFIED_TYPE
const isRegistrationCertificateAssociatedFile = (row: ControlledFileVO) =>
  row.businessSourceType === DCC_REGISTRATION_CERTIFICATE_SOURCE_TYPE
const isAssociatedControlledFileSelectable = (row: ControlledFileVO) =>
  !isRegistrationCertificateAssociatedFile(row)
const associatedUnclassifiedFiles = computed(() =>
  associatedNavigationFiles.value.filter(isAssociatedFileUnclassified)
)
const associatedUnclassifiedFileCount = computed(() => associatedUnclassifiedFiles.value.length)
const calculateAutoClassifySimilarity = (
  file: ControlledFileVO,
  target: DccFileTypeTaxonomyStageTypeOption
) => {
  const fileText = normalizeAutoClassifyText(
    `${file.fileName || ''} ${file.title || ''} ${file.fileNumber || ''}`
  )
  const targetTypeText = normalizeAutoClassifyText(target.label)
  const targetPathText = normalizeAutoClassifyText(`${target.stageName} ${target.label}`)
  return (
    autoClassifySubstringScore(fileText, targetTypeText) * 0.45 +
    autoClassifyTextSimilarityScore(fileText, targetTypeText) * 0.25 +
    autoClassifyTokenOverlapScore(fileText, targetTypeText) * 0.2 +
    autoClassifyTokenOverlapScore(fileText, targetPathText) * 0.1
  )
}
const resolveBestAssociatedAutoClassifyTarget = (
  file: ControlledFileVO,
  targetOptions: DccFileTypeTaxonomyStageTypeOption[]
) => {
  if (targetOptions.length === 0) {
    return undefined
  }
  let bestTarget = targetOptions[0]
  let bestScore = Number.NEGATIVE_INFINITY
  for (const target of targetOptions) {
    const score = calculateAutoClassifySimilarity(file, target)
    if (score > bestScore) {
      bestTarget = target
      bestScore = score
    }
  }
  return bestTarget
}
const buildDccAssociatedFileAutoClassifyPayload = (
  file: ControlledFileVO,
  target: DccFileTypeTaxonomyStageTypeOption,
  projectCode?: DccProjectCodeRespVO | null
): ControlledFileMetadataUpdateReqVO => {
  const fileName = normalizeAssociatedLevel(file.fileName || file.title)
  if (!fileName) {
    throw new Error(`文件 ${file.id} 缺少文件名称，无法自动归类`)
  }
  if (!file.categoryId || !file.directoryId) {
    throw new Error(`文件 ${fileName} 缺少文件类别或目录，无法保存分类`)
  }
  const ownerProjectCode = projectCode || selectedProjectCode.value
  return {
    changeReason: `按文件名相似度自动归类未分类文件：${target.stageName}/${target.label}`,
    productMasterId: null,
    productName: normalizeAssociatedLevel(ownerProjectCode?.projectName || file.productName) || undefined,
    dccProjectCodeId: ownerProjectCode?.id || file.dccProjectCodeId || null,
    needTraining: Boolean(file.needTraining),
    fileTypeTaxonomyId: target.taxonomyId,
    fileTypeLevel1: DCC_TECHNICAL_DOCUMENT_ROOT_NAME,
    fileTypeLevel2: target.stageName,
    fileTypeLevel3: target.label,
    fileTypeLevel4: null,
    fileTypeLevel5: null,
    fileName,
    productCode: normalizeAssociatedLevel(ownerProjectCode?.projectCode || file.productCode) || undefined,
    fileNumber: normalizeAssociatedLevel(file.fileNumber) || null,
    categoryId: file.categoryId,
    directoryId: file.directoryId
  }
}
const createAssociatedStageGroup = (stageKey: string, label = stageKey): AssociatedStageGroup => {
  const associatedStageTypeOptions = associatedTaxonomyStageTypeOptionsMap.value.get(stageKey) || []
  const typeMap = new Map<string, AssociatedTypeGroup>()
  for (const option of associatedStageTypeOptions) {
    if (isAssociatedTaxonomyHidden(option.taxonomyId)) continue
    typeMap.set(option.value, {
      key: option.value,
      label: option.label,
      taxonomyId: option.taxonomyId,
      files: []
    })
  }
  return {
    key: stageKey,
    label,
    count: 0,
    types: Array.from(typeMap.values())
  }
}
const associatedStageGroups = computed<AssociatedStageGroup[]>(() => {
  const stageMap = new Map<string, AssociatedStageGroup>()
  for (const option of associatedTaxonomyStageOptions.value) {
    stageMap.set(option.value, createAssociatedStageGroup(option.value, option.label))
  }

  for (const file of associatedNavigationFiles.value) {
    if (isAssociatedTaxonomyHidden(file.fileTypeTaxonomyId)) continue
    const stageKey = resolveAssociatedStageKey(file)
    let stageGroup = stageMap.get(stageKey)
    if (!stageGroup) {
      stageGroup = createAssociatedStageGroup(stageKey)
      stageMap.set(stageKey, stageGroup)
    }
    const typeName = resolveAssociatedTypeName(file)
    let typeGroup = stageGroup.types.find((item) => item.key === typeName)
    if (!typeGroup) {
      typeGroup = { key: typeName, label: typeName, files: [] }
      stageGroup.types.push(typeGroup)
    }
    typeGroup.files.push(file)
    stageGroup.count += 1
  }

  return Array.from(stageMap.values()).filter(
    (stage) => associatedTaxonomyStageNames.value.has(stage.key) || stage.count > 0
  )
})
const selectedAssociatedStageGroup = computed(() =>
  associatedStageGroups.value.find((stage) => stage.key === selectedAssociatedStageKey.value)
)
const selectedAssociatedTypeGroup = computed(() =>
  selectedAssociatedStageGroup.value?.types.find(
    (typeGroup) => typeGroup.key === selectedAssociatedTypeKey.value
  )
)
const associatedFilePage = reactive({
  pageNo: 1,
  pageSize: 10
})
const selectedAssociatedFilesTotal = computed(() => selectedAssociatedTypeGroup.value?.files.length || 0)
const selectedAssociatedPagedFiles = computed(() => {
  const files = selectedAssociatedTypeGroup.value?.files || []
  const start = (associatedFilePage.pageNo - 1) * associatedFilePage.pageSize
  return files.slice(start, start + associatedFilePage.pageSize)
})
const resetAssociatedFilePage = () => {
  associatedFilePage.pageNo = 1
}
const handleAssociatedFilePagination = () => {
  const maxPage = Math.max(
    1,
    Math.ceil(selectedAssociatedFilesTotal.value / associatedFilePage.pageSize)
  )
  if (associatedFilePage.pageNo > maxPage) {
    associatedFilePage.pageNo = maxPage
  }
}
const resolveAssociatedInitialTypeKey = (stage: AssociatedStageGroup) =>
  stage.types.find((typeGroup) => typeGroup.files.length > 0)?.key || stage.types[0]?.key || ''
const ensureAssociatedSelection = () => {
  const stages = associatedStageGroups.value
  if (stages.length === 0) {
    selectedAssociatedStageKey.value = ''
    selectedAssociatedTypeKey.value = ''
    resetAssociatedFilePage()
    return
  }
  const currentStage = stages.find((stage) => stage.key === selectedAssociatedStageKey.value)
  const nextStage = currentStage || stages.find((stage) => stage.count > 0) || stages[0]
  const previousStageKey = selectedAssociatedStageKey.value
  const previousTypeKey = selectedAssociatedTypeKey.value
  selectedAssociatedStageKey.value = nextStage.key
  const currentType = nextStage.types.find((typeGroup) => typeGroup.key === selectedAssociatedTypeKey.value)
  selectedAssociatedTypeKey.value = currentType?.key || resolveAssociatedInitialTypeKey(nextStage)
  if (
    previousStageKey !== selectedAssociatedStageKey.value ||
    previousTypeKey !== selectedAssociatedTypeKey.value
  ) {
    resetAssociatedFilePage()
  }
  handleAssociatedFilePagination()
}
const selectAssociatedStage = (stageKey: string) => {
  selectedAssociatedStageKey.value = stageKey
  const stage = associatedStageGroups.value.find((item) => item.key === stageKey)
  selectedAssociatedTypeKey.value = stage ? resolveAssociatedInitialTypeKey(stage) : ''
  selectedAssociatedFileIds.value = []
  resetAssociatedFilePage()
}
const handleHiddenAssociatedFoldersChange = () => {
  selectedAssociatedFileIds.value = []
  resetAssociatedFilePage()
  ensureAssociatedSelection()
}
const selectAssociatedType = (typeKey: string) => {
  selectedAssociatedTypeKey.value = typeKey
  selectedAssociatedFileIds.value = []
  resetAssociatedFilePage()
}

const isSameAssociatedFileId = (file: ControlledFileVO, fileId?: number | null) =>
  Boolean(fileId && Number(file.id) === Number(fileId))

const isAssociatedRouteFocus = (row: ControlledFileVO) =>
  isSameAssociatedFileId(row, focusedAssociatedFileId.value)

const resolveAssociatedFileRowClassName = ({ row }: { row: ControlledFileVO }) =>
  isAssociatedRouteFocus(row) ? 'is-associated-route-focus' : ''

const resolveAssociatedRouteFocusFile = () => {
  const associatedFileId = resolveQueryAssociatedFileId()
  if (associatedFileId) {
    return associatedNavigationFiles.value.find((file) => isSameAssociatedFileId(file, associatedFileId))
  }
  const taxonomyId = resolveQueryAssociatedTaxonomyId()
  if (taxonomyId) {
    return associatedNavigationFiles.value.find((file) => Number(file.fileTypeTaxonomyId) === taxonomyId)
  }
  return undefined
}

const applyAssociatedRouteFocus = () => {
  const associatedFocus = route.query.associatedFocus
  const associatedFileId = resolveQueryAssociatedFileId()
  const taxonomyId = resolveQueryAssociatedTaxonomyId()
  if (!associatedFocus && !associatedFileId && !taxonomyId) {
    focusedAssociatedFileId.value = null
    return false
  }
  focusedAssociatedFileId.value = associatedFileId ?? null
  const targetFile = resolveAssociatedRouteFocusFile()
  if (!targetFile) {
    return false
  }
  if (hiddenAssociatedTaxonomyIds.value.has(Number(targetFile.fileTypeTaxonomyId))) {
    showHiddenAssociatedFolders.value = true
  }
  selectedAssociatedStageKey.value = resolveAssociatedStageKey(targetFile)
  selectedAssociatedTypeKey.value = resolveAssociatedTypeName(targetFile)
  resetAssociatedFilePage()
  const files = selectedAssociatedTypeGroup.value?.files || []
  const focusedIndex = files.findIndex((file) => isSameAssociatedFileId(file, associatedFileId))
  if (focusedIndex >= 0) {
    associatedFilePage.pageNo = Math.floor(focusedIndex / associatedFilePage.pageSize) + 1
  }
  handleAssociatedFilePagination()
  return true
}
const formData = ref<DccProjectCodeUpdateReqVO>({
  id: 0,
  productMasterId: undefined,
  docControlNo: '',
  projectName: '',
  projectCode: '',
  category: '',
  commissionedProduction: '',
  projectLeader: '',
  projectEngineer: '',
  storageLocation: '',
  priority: '',
  status: DCC_PROJECT_CODE_STATUS_ENABLE
})

const formRules = reactive<FormRules>({
  projectName: [{ required: true, message: '项目名称不能为空', trigger: 'blur' }],
  status: [{ required: true, message: '启用状态不能为空', trigger: 'change' }]
})

type DccProjectCodePageQuery = DccProjectCodePageReqVO & {
  pageNo: number
  pageSize: number
}

const queryParams = reactive<DccProjectCodePageQuery>({
  pageNo: 1,
  pageSize: 10,
  productMasterId: undefined,
  keyword: undefined,
  projectName: undefined,
  projectCode: undefined,
  category: undefined,
  priority: undefined,
  status: undefined,
  routeConfigured: undefined,
  mainBatchRecordConfigured: undefined,
  qaRegulationConfigured: undefined,
  routeStatusSort: undefined,
  qaRegulationStatusSort: undefined
})

const POSITIVE_INTEGER_TEXT = /^[1-9]\d*$/
const PROJECT_CODE_ROUTE_PATH = '/mdm/project-code'

const isProjectCodeRoute = () =>
  [PROJECT_CODE_ROUTE_PATH, '/mes/md/dcc-project-code'].includes(route.path)

const resolveRouteQueryText = (value: unknown) => {
  const rawValue = Array.isArray(value) ? value[0] : value
  if (rawValue === undefined || rawValue === null) {
    return undefined
  }
  const text = String(rawValue).trim()
  return POSITIVE_INTEGER_TEXT.test(text) ? text : undefined
}

const resolvePositiveRouteQueryText = (value: unknown) => {
  return resolveRouteQueryText(value)
}

const resolveQueryProjectCodeId = () => resolvePositiveRouteQueryText(route.query.projectCodeId)

const syncProjectCodeQueryFromRoute = () => {
  queryParams.productMasterId = resolveRouteQueryText(route.query.productMasterId)
  if (queryParams.productMasterId) {
    queryParams.pageNo = 1
  }
}

const resolveQueryAssociatedFileId = () => {
  const raw = Array.isArray(route.query.associatedFileId)
    ? route.query.associatedFileId[0]
    : route.query.associatedFileId
  const value = Number(raw)
  return Number.isFinite(value) && value > 0 ? value : undefined
}

const resolveQueryAssociatedTaxonomyId = () => {
  const raw = Array.isArray(route.query.fileTypeTaxonomyId)
    ? route.query.fileTypeTaxonomyId[0]
    : route.query.fileTypeTaxonomyId
  const value = Number(raw)
  return Number.isFinite(value) && value > 0 ? value : undefined
}

const resetFormData = () => {
  formData.value = {
    id: 0,
    productMasterId: undefined,
    docControlNo: '',
    projectName: '',
    projectCode: '',
    category: '',
    commissionedProduction: '',
    projectLeader: '',
    projectEngineer: '',
    storageLocation: '',
    priority: '',
    status: DCC_PROJECT_CODE_STATUS_ENABLE
  }
  formRef.value?.resetFields()
}

const getDccProjectGovernance = (projectName?: string) =>
  projectName ? dccProjectGovernanceByProjectName.value[projectName] : undefined

const getQaRegulationProjectStatus = (dccProjectCodeId?: number) =>
  dccProjectCodeId ? qaRegulationStatusByDccProjectCodeId.value[dccProjectCodeId] : undefined

const formatDccProjectGovernanceStatus = (status?: string) => {
  if (governanceStatusLoadState.value === 'error') return '加载失败'
  if (governanceStatusLoadState.value !== 'loaded') return '加载中'
  if (status === 'OK') {
    return '已配置'
  }
  if (status === 'DUPLICATE') {
    return '重复'
  }
  return status === 'MISSING' ? '未配置' : '状态未知'
}

const formatDccProjectGovernanceVersions = (versionNos?: string[] | null) => {
  const normalizedVersionNos = Array.from(
    new Set(
      (versionNos || [])
        .map((versionNo) => String(versionNo || '').trim())
        .filter(Boolean)
    )
  )
  return normalizedVersionNos.join('、')
}

const resolveDccProjectGovernanceTagType = (status?: string) => {
  if (governanceStatusLoadState.value === 'error') return 'danger'
  if (status === 'OK') {
    return 'success'
  }
  if (status === 'DUPLICATE') {
    return 'danger'
  }
  return 'info'
}

let governanceStatusLoadSerial = 0
const loadDccProjectGovernanceStatus = async (rows: DccProjectCodeRespVO[]) => {
  const serial = ++governanceStatusLoadSerial
  governanceStatusLoadState.value = 'loading'
  governanceStatusError.value = ''
  dccProjectGovernanceByProjectName.value = {}
  const projectNames = rows.map((row) => row.projectName).filter(Boolean)
  if (projectNames.length === 0) {
    governanceStatusLoadState.value = 'loaded'
    return
  }
  try {
    const statuses = await getDccProjectGovernanceStatus(projectNames, {
      routeStatusRequired: true,
      mainBatchRecordStatusRequired: true,
      formSlotStatusRequired: false
    })
    if (serial !== governanceStatusLoadSerial) return
    dccProjectGovernanceByProjectName.value = Object.fromEntries(
      statuses.map((item) => [item.projectName, item])
    )
    governanceStatusLoadState.value = 'loaded'
  } catch (error) {
    if (serial !== governanceStatusLoadSerial) return
    governanceStatusLoadState.value = 'error'
    governanceStatusError.value = resolveAiCategoryErrorMessage(error)
  }
}

const loadQaRegulationStatuses = async (rows: DccProjectCodeRespVO[]) => {
  const loadSerial = ++qaRegulationStatusLoadSerial
  qaRegulationStatusLoadState.value = 'loading'
  qaRegulationStatusError.value = ''
  qaRegulationStatusByDccProjectCodeId.value = {}
  qaRegulationStatusPermissionDenied.value = false
  const dccProjectCodeIds = rows
    .map((row) => Number(row.id))
    .filter((id) => Number.isFinite(id) && id > 0)
  if (dccProjectCodeIds.length === 0) {
    if (loadSerial === qaRegulationStatusLoadSerial) {
      qaRegulationStatusPermissionDenied.value = false
      qaRegulationStatusByDccProjectCodeId.value = {}
      qaRegulationStatusLoadState.value = 'loaded'
    }
    return
  }
  if (!checkPermi(['mes:qc-template:query'])) {
    if (loadSerial === qaRegulationStatusLoadSerial) {
      qaRegulationStatusPermissionDenied.value = true
      qaRegulationStatusByDccProjectCodeId.value = {}
      qaRegulationStatusLoadState.value = 'loaded'
    }
    return
  }
  try {
    const statuses = await QcTemplateApi.getQaRegulationProjectStatuses(dccProjectCodeIds)
    if (loadSerial !== qaRegulationStatusLoadSerial) return
    qaRegulationStatusByDccProjectCodeId.value = Object.fromEntries(
      statuses.map((status) => [status.dccProjectCodeId, status])
    )
    qaRegulationStatusLoadState.value = 'loaded'
  } catch (error) {
    if (loadSerial !== qaRegulationStatusLoadSerial) return
    qaRegulationStatusLoadState.value = 'error'
    qaRegulationStatusError.value = resolveAiCategoryErrorMessage(error)
  }
}

const formatQaRegulationStatus = (status?: QaInspectionRegulationProjectStatusVO) => {
  if (qaRegulationStatusPermissionDenied.value) {
    return '无查询权限'
  }
  if (qaRegulationStatusLoadState.value === 'error') return '加载失败'
  if (qaRegulationStatusLoadState.value !== 'loaded') return '加载中'
  if (!status) return '状态未知'
  if (status?.productionReady) {
    return '已发布'
  }
  if (status?.configured) {
    return '草稿'
  }
  return '未配置'
}

const resolveQaRegulationStatusTagType = (status?: QaInspectionRegulationProjectStatusVO) => {
  if (qaRegulationStatusLoadState.value === 'error') return 'danger'
  if (status?.productionReady) {
    return 'success'
  }
  if (status?.configured) {
    return 'warning'
  }
  return 'info'
}

const formatQaRegulationPublishedVersion = (status?: QaInspectionRegulationProjectStatusVO) => {
  if (!status?.productionReady) {
    return ''
  }
  return String(status.publishedVersionNo || '').trim()
}

const openQaRegulation = (row: DccProjectCodeRespVO) => {
  router.push({
    name: 'MesProProcessPoolQaRegulation',
    query: { dccProjectCodeId: String(row.id) }
  })
}

const openLinkedProductManagement = (row: DccProjectCodeRespVO) => {
  if (!canOpenLinkedPage('/mes/md/showroom-product', 'mdm:product:query')) {
    message.error('当前账号未获产品页面查询授权')
    return
  }
  if (!row.productMasterId) {
    return
  }
  router.push({
    path: '/mes/md/showroom-product',
    query: { productMasterId: String(row.productMasterId) }
  })
}

const openLinkedRegistrationCertificateManagement = (row: DccProjectCodeRespVO) => {
  if (!canOpenLinkedPage('/mdm/registration-certificate', 'dcc:registration-certificate:query-current')) {
    message.error('当前账号未获注册证页面查询授权')
    return
  }
  router.push({
    path: '/mdm/registration-certificate',
    query: { projectCodeId: String(row.id) }
  })
}

let projectListRequestGeneration = 0
const getList = async () => {
  const generation = ++projectListRequestGeneration
  loading.value = true
  try {
    const data = await getProjectCodePage({ ...queryParams })
    if (generation !== projectListRequestGeneration) return false
    list.value = data.list
    total.value = data.total
    // Each auxiliary source exposes its own loading/error state; details do not wait for it.
    void loadDccProjectGovernanceStatus(data.list)
    void loadQaRegulationStatuses(data.list)
    return generation === projectListRequestGeneration
  } finally {
    if (generation === projectListRequestGeneration) loading.value = false
  }
}



const projectCodeQuickFilter = useTableQuickFilter(
  'dcc.projectCode.main',
  projectCodeQuickFilterDefinitions,
  queryParams,
  getList
)

const ensureLoaded = async () => {
  if (hasLoaded.value) {
    return
  }
  await getList()
  hasLoaded.value = true
}

const projectCodeTableRef = ref()
const handleSortChange = ({ prop, order }: { prop?: string; order?: string | null }) => {
  // Element Plus emits null when the active arrow is clicked again, even with two sortOrders.
  // Restore that direction in the table as well as the request so both remain consistent.
  const activeStatusSort = prop === 'routeStatus' ? queryParams.routeStatusSort
    : prop === 'qaRegulationStatus' ? queryParams.qaRegulationStatusSort : undefined
  if (!order && activeStatusSort) {
    projectCodeTableRef.value.sort(prop, activeStatusSort === 'asc' ? 'ascending' : 'descending')
    return
  }
  queryParams.pageNo = 1
  const sortOrder = order ? (order === 'ascending' ? 'asc' : 'desc') : undefined
  queryParams.fileCountSort = prop === 'associatedFileCount' ? sortOrder : undefined
  queryParams.routeStatusSort = prop === 'routeStatus' ? sortOrder : undefined
  queryParams.qaRegulationStatusSort = prop === 'qaRegulationStatus' ? sortOrder : undefined
  getList()
}

const handleRecognitionJsonFileChange = (uploadFile: any) => {
  recognitionJsonImportFile.value = uploadFile.raw || null
}

const handleRecognitionJsonFileRemove = () => {
  recognitionJsonImportFile.value = null
}

const submitRecognitionJsonImport = async () => {
  const project = recognitionJsonImportProject.value
  const file = recognitionJsonImportFile.value
  if (!project?.id || !file) {
    return
  }
  recognitionJsonImporting.value = true
  try {
    await BatchRecordReportApi.importTotalRecognitionJson(project.id, file)
    message.success('批记录识别资料已导入，设备参数已同步')
    recognitionJsonImportVisible.value = false
    await getList()
  } finally {
    recognitionJsonImporting.value = false
  }
}

const loadBindingProducts = async () => {
  bindingProductsLoading.value = true
  bindingProductsFailed.value = false
  try {
    bindingProducts.value = await getProductSimpleList()
  } catch (error) {
    bindingProductsFailed.value = true
    throw error
  } finally {
    bindingProductsLoading.value = false
  }
}

const openForm = async (type: 'create' | 'update', row?: DccProjectCodeRespVO) => {
  formVisible.value = true
  formType.value = type
  resetFormData()
  bindingProducts.value = []
  bindingProductsFailed.value = false
  if (type === 'update' && row) {
    formData.value = {
      id: row.id,
      productMasterId: row.productMasterId,
      docControlNo: row.docControlNo || '',
      projectName: row.projectName,
      projectCode: row.projectCode || '',
      category: row.category || '',
      commissionedProduction: row.commissionedProduction || '',
      projectLeader: row.projectLeader || '',
      projectEngineer: row.projectEngineer || '',
      storageLocation: row.storageLocation || '',
      priority: row.priority || '',
      status: row.status
    }
  }
  if (canQueryBindingProducts.value) {
    await loadBindingProducts()
  }
}

const buildSavePayload = (): DccProjectCodeSaveReqVO => ({
  productMasterId: formData.value.productMasterId,
  docControlNo: formData.value.docControlNo,
  projectName: formData.value.projectName,
  projectCode: formData.value.projectCode,
  category: formData.value.category,
  commissionedProduction: formData.value.commissionedProduction,
  projectLeader: formData.value.projectLeader,
  projectEngineer: formData.value.projectEngineer,
  storageLocation: formData.value.storageLocation,
  priority: formData.value.priority,
  status: formData.value.status
})

const submitForm = async () => {
  if (formLoading.value || bindingProductsLoading.value || bindingProductsFailed.value) {
    return
  }
  const valid = await formRef.value?.validate()
  if (!valid) {
    return
  }
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      await createProjectCode(buildSavePayload())
      message.success('新增项目代码成功')
    } else {
      await updateProjectCode({
        ...buildSavePayload(),
        id: formData.value.id
      })
      message.success('编辑项目代码成功')
    }
    formVisible.value = false
    await getList()
  } finally {
    formLoading.value = false
  }
}





const loadPendingProductOnboardingRequests = async () => {
  productOnboardingPendingRequests.value = await getPendingProductOnboardingRequests()
}



const applyPendingProductOnboardingRequest = (request: DccProductOnboardingRespVO) => {
  productOnboardingCreatedRequestId.value = request.id
  Object.assign(productOnboardingFormData, {
    productMasterId: request.productMasterId ?? undefined,
    productCode: request.productCode || '',
    dccProductCode: request.dccProductCode || '',
    productNameCn: request.productNameCn || '',
    productNameEn: request.productNameEn || '',
    modelSpecification: request.modelSpecification || '',
    productCategory: request.productCategory || '',
    docControlNo: request.docControlNo || '',
    projectName: request.projectName,
    projectCode: request.projectCode,
    category: request.category || '',
    commissionedProduction: request.commissionedProduction || '',
    projectLeader: request.projectLeader || '',
    projectEngineer: request.projectEngineer || '',
    storageLocation: request.storageLocation || '',
    priority: request.priority || ''
  })
  productOnboardingFormRef.value?.clearValidate?.()
}

const handleProductOnboardingMdmProductChange = (productId?: number | string) => {
  const selectedProduct = productOnboardingProducts.value.find(
    (product) => Number(product.id) === Number(productId)
  )
  if (!selectedProduct) {
    return
  }
  productOnboardingFormData.productCode = selectedProduct.productCode
  productOnboardingFormData.dccProductCode = selectedProduct.dccProductCode || ''
  productOnboardingFormData.productNameCn = selectedProduct.nameCn
  productOnboardingFormData.productNameEn = selectedProduct.nameEn || ''
  productOnboardingFormData.modelSpecification = selectedProduct.modelSpecification || ''
  productOnboardingFormData.productCategory = selectedProduct.category || ''
  if (!productOnboardingFormData.projectName) {
    productOnboardingFormData.projectName = selectedProduct.nameCn
  }
  if (!productOnboardingFormData.projectCode && selectedProduct.dccProductCode) {
    productOnboardingFormData.projectCode = selectedProduct.dccProductCode
  }
}

const submitProductOnboardingRequest = async () => {
  const valid = await productOnboardingFormRef.value?.validate()
  if (!valid) {
    return
  }
  productOnboardingSubmitting.value = true
  try {
    productOnboardingCreatedRequestId.value = await createProductOnboardingRequest({
      ...productOnboardingFormData,
      productMasterId: productOnboardingFormData.productMasterId || undefined
    })
    await loadPendingProductOnboardingRequests()
    message.success('产品建档申请已提交')
  } finally {
    productOnboardingSubmitting.value = false
  }
}

const approveProductOnboardingCreatedRequest = async () => {
  if (!productOnboardingCreatedRequestId.value) {
    return
  }
  productOnboardingApproving.value = true
  try {
    await approveProductOnboardingRequest(productOnboardingCreatedRequestId.value)
    message.success('产品建档申请已审批通过')
    productOnboardingVisible.value = false
    productOnboardingCreatedRequestId.value = null
    productOnboardingPendingRequests.value = []
    await getList()
  } finally {
    productOnboardingApproving.value = false
  }
}



const handleImportFileChange = (uploadFile: any) => {
  importFile.value = uploadFile.raw || null
  previewResult.value = null
}

const handleImportFileRemove = () => {
  importFile.value = null
  previewResult.value = null
}

const handleDownloadTemplate = async () => {
  const data = await getProjectCodeImportTemplate()
  download.excel(data, '项目代码导入模板.xlsx')
}

const handleImportPreview = async () => {
  if (!importFile.value) {
    message.error('请选择项目代码 Excel 文件')
    return
  }
  previewLoading.value = true
  try {
    previewResult.value = await importProjectCodePreview(importFile.value)
  } finally {
    previewLoading.value = false
  }
}

const handleImportConfirm = async () => {
  if (!previewResult.value || previewResult.value.failureCount > 0) {
    return
  }
  confirmLoading.value = true
  try {
    previewResult.value = await importProjectCodeConfirm(previewResult.value.batchId)
    message.success('导入完成')
    await getList()
  } finally {
    confirmLoading.value = false
  }
}



const handleDelete = async (row: DccProjectCodeRespVO) => {
  try {
    await message.delConfirm(`确认删除项目代码“${row.projectName}”吗？`)
  } catch {
    return
  }
  loading.value = true
  try {
    await deleteProjectCode(row.id)
    message.success('删除项目代码成功')
    await getList()
  } finally {
    loading.value = false
  }
}

const resetAssociatedFilesState = () => {
  associatedFilesError.value = ''
  associatedNavigationFiles.value = []
  showHiddenAssociatedFolders.value = false
  associatedFilesTotal.value = 0
  selectedAssociatedStageKey.value = ''
  selectedAssociatedTypeKey.value = ''
  selectedAssociatedFileIds.value = []
  resetAssociatedFilePage()
}

const resetProjectFileTemplateState = () => {
  projectFileTemplateItems.value = []
  projectFileTemplateError.value = ''
}

const loadProjectFileTemplateForDetail = async (
  projectCodeId: number | string,
  requestToken: number
) => {
  projectFileTemplateLoading.value = true
  projectFileTemplateError.value = ''
  try {
    const template = await getProjectCodeFileTemplate(projectCodeId)
    if (requestToken !== detailRequestSequence) return
    projectFileTemplateItems.value = template.items || []
  } catch (error) {
    if (requestToken !== detailRequestSequence) return
    projectFileTemplateItems.value = []
    projectFileTemplateError.value = `项目文件模板加载失败：${resolveAiCategoryErrorMessage(error)}`
  } finally {
    if (requestToken === detailRequestSequence) {
      projectFileTemplateLoading.value = false
    }
  }
}

const openProjectFileTemplateEditor = () => {
  if (!selectedProjectCode.value?.id) return
  projectFileTemplateEditorRef.value?.open(selectedProjectCode.value)
}

const handleProjectFileTemplateSaved = (template: DccProjectFileTemplateRespVO) => {
  if (template.projectCodeId !== selectedProjectCode.value?.id) return
  projectFileTemplateItems.value = template.items || []
  projectFileTemplateError.value = ''
}

const getAssociatedFiles = async (
  projectCodeIdOverride?: number | string,
  requestToken?: number
) => {
  const canApplyDetailResult = () =>
    typeof requestToken === 'undefined' || requestToken === detailRequestSequence
  const projectCodeId = projectCodeIdOverride ?? selectedProjectCode.value?.id
  if (!projectCodeId || !canQueryAssociatedFiles.value) {
    if (canApplyDetailResult()) {
      resetAssociatedFilesState()
      associatedFilesLoading.value = false
    }
    return
  }
  if (canApplyDetailResult()) {
    associatedFilesLoading.value = true
    associatedFilesError.value = ''
  }
  try {
    const taxonomies = await getProjectCodeFileTaxonomies(projectCodeId)
    if (!canApplyDetailResult()) return
    fileTypeTaxonomies.value = taxonomies
    const navigationFiles: ControlledFileVO[] = []
    const fetchNavigationPage = (pageNo: number) =>
      getProjectCodeControlledFilesPage(
        projectCodeId,
        {
          pageNo,
          pageSize: DCC_PROJECT_CODE_ASSOCIATED_NAVIGATION_PAGE_SIZE,
          keyword: undefined,
          status: undefined
        }
      )
    const firstPage = await fetchNavigationPage(1)
    navigationFiles.push(...firstPage.list)
    const total = firstPage.total
    const pageCount = Math.ceil(total / DCC_PROJECT_CODE_ASSOCIATED_NAVIGATION_PAGE_SIZE)
    for (let pageNo = 2; pageNo <= pageCount; pageNo += 1) {
      const data = await fetchNavigationPage(pageNo)
      navigationFiles.push(...data.list)
    }
    if (!canApplyDetailResult()) {
      return
    }
    associatedNavigationFiles.value = navigationFiles
    associatedFilesTotal.value = total
    resetAssociatedFilePage()
    if (!applyAssociatedRouteFocus()) {
      ensureAssociatedSelection()
    }
  } catch (error) {
    if (canApplyDetailResult()) associatedFilesError.value = `关联文档加载失败：${resolveAiCategoryErrorMessage(error)}`
    throw error
  } finally {
    if (canApplyDetailResult()) {
      associatedFilesLoading.value = false
    }
  }
}



const loadAssociatedFilesForDetail = async (projectCodeId: number | string, requestToken: number) => {
  await getAssociatedFiles(projectCodeId, requestToken)
}

const loadAssignmentUsers = async () => {
  assignmentUsersLoading.value = true
  try {
    assignmentUsers.value = (await getSimpleUserList()).filter(
      (user: AssignmentUserOption) =>
        user.disabled !== true && (typeof user.status === 'undefined' || user.status === 0)
    )
  } finally {
    assignmentUsersLoading.value = false
  }
}

const resetAssignmentForm = () => {
  assignmentForm.assigneeUserId = undefined
  assignmentForm.scopeMode = DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_ALL
  assignmentForm.expireTime = ''
  assignmentForm.assignmentReason = ''
  selectedAssignmentCandidateIds.value = []
  assignmentCandidateQuery.pageNo = 1
  assignmentCandidateQuery.keyword = ''
}

const handleAssociatedFileSelectionChange = (rows: ControlledFileVO[]) => {
  selectedAssociatedFileIds.value = rows
    .filter(isAssociatedControlledFileSelectable)
    .map((row) => row.id as number | string)
    .filter((id): id is number | string => id !== null && typeof id !== 'undefined' && String(id).length > 0)
}

const loadAssignmentCandidates = async () => {
  const projectCodeId = selectedProjectCode.value?.id
  if (!projectCodeId) {
    assignmentCandidates.value = []
    assignmentCandidatesTotal.value = 0
    return
  }
  assignmentCandidatesLoading.value = true
  try {
    const data = await getProjectCodeAssignmentCandidatePage(projectCodeId, assignmentCandidateQuery)
    assignmentCandidates.value = data.list
    assignmentCandidatesTotal.value = data.total
  } finally {
    assignmentCandidatesLoading.value = false
  }
}

const searchAssignmentCandidates = async () => {
  assignmentCandidateQuery.pageNo = 1
  await loadAssignmentCandidates()
}

const handleAssignmentCandidateSelectionChange = (
  rows: DccProjectCodeAssignmentCandidateRespVO[]
) => {
  selectedAssignmentCandidateIds.value = rows.filter((row) => row.selectable !== false).map((row) => row.id)
}

const isAssignmentCandidateSelectable = (row: DccProjectCodeAssignmentCandidateRespVO) =>
  row.selectable !== false

const resolveAssignmentCandidateRowClass = ({ row }: { row: DccProjectCodeAssignmentCandidateRespVO }) =>
  row.selectable === false ? 'is-disabled' : ''

const openAssignmentDialog = async () => {
  if (!selectedProjectCode.value?.id) {
    return
  }
  resetAssignmentForm()
  assignmentDialogVisible.value = true
  await Promise.all([loadAssignmentUsers(), loadAssignmentCandidates()])
}

const submitAssignmentDialog = async () => {
  const projectCodeId = selectedProjectCode.value?.id
  if (!projectCodeId || !assignmentForm.assigneeUserId) {
    message.error('请选择被分配人')
    return
  }
  if (
    assignmentForm.scopeMode === DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_SELECTED &&
    selectedAssignmentCandidateIds.value.length === 0
  ) {
    message.error('请选择需要分配的文件')
    return
  }
  assignmentSubmitting.value = true
  try {
    const payload: DccProjectCodeAssignmentCreateReqVO = {
      assigneeUserId: assignmentForm.assigneeUserId,
      scopeMode: assignmentForm.scopeMode,
      fileIds: selectedAssignmentCandidateIds.value,
      expireTime: assignmentForm.expireTime || null,
      assignmentReason: assignmentForm.assignmentReason.trim() || null
    }
    if (assignmentForm.scopeMode !== DCC_PROJECT_CODE_ASSIGNMENT_SCOPE_SELECTED) {
      delete payload.fileIds
    }
    await createProjectCodeAssignment(projectCodeId, payload)
    message.success('分配修正任务已创建')
    assignmentDialogVisible.value = false
    await loadAssignmentRecords()
  } finally {
    assignmentSubmitting.value = false
  }
}



const loadAssignmentRecords = async () => {
  const projectCodeId = selectedProjectCode.value?.id
  if (!projectCodeId) {
    assignmentRecords.value = []
    assignmentRecordsTotal.value = 0
    return
  }
  assignmentRecordsLoading.value = true
  try {
    const data = await getProjectCodeAssignmentPage(projectCodeId, assignmentRecordQuery)
    assignmentRecords.value = data.list
    assignmentRecordsTotal.value = data.total
  } finally {
    assignmentRecordsLoading.value = false
  }
}

const openAssignmentRecords = async () => {
  assignmentRecordsVisible.value = true
  assignmentRecordQuery.pageNo = 1
  await loadAssignmentRecords()
}

const handleRevokeAssignment = async (row: DccProjectCodeAssignmentRespVO) => {
  try {
    const { value } = await message.prompt('请输入撤回原因', '撤回分配任务')
    const revokeReason = String(value || '').trim()
    if (!revokeReason) {
      message.warning('撤回原因不能为空')
      return
    }
    await revokeProjectCodeAssignment(row.id, revokeReason)
    message.success('分配任务已撤回')
    await loadAssignmentRecords()
  } catch (error) {
    if (isCancelError(error)) {
      return
    }
    throw error
  }
}

const isCancelError = (error: unknown) => error === 'cancel' || error === 'close'

const stopBatchAiCategoryPolling = () => {
  if (batchAiCategoryPollTimer) {
    clearTimeout(batchAiCategoryPollTimer)
    batchAiCategoryPollTimer = null
  }
}

const isBatchAiCategoryTaskActive = (task: ControlledFileBatchRecognitionTaskRespVO) =>
  task.status === 'WAITING' || task.status === 'RUNNING'

const handleBatchAiCategoryTaskTerminal = async (
  task: ControlledFileBatchRecognitionTaskRespVO,
  notify: boolean
) => {
  if (batchAiCategoryTerminalHandledTaskId === task.taskId) {
    return
  }
  batchAiCategoryTerminalHandledTaskId = task.taskId
  if (notify) {
    const summary =
      `已归类 ${task.successCount} 个，保留未分类 ${task.unclassifiedCount} 个，` +
      `歧义 ${task.ambiguousCount} 个，并发跳过 ${task.conflictCount} 个，失败 ${task.failedCount} 个`
    if (task.status === 'FAILED') {
      message.error(`批量AI分类失败：${task.lastFailureMessage || summary}`)
    } else if (task.failedCount > 0 || task.conflictCount > 0) {
      message.warning(`批量AI分类完成：${summary}`)
    } else {
      message.success(`批量AI分类完成：${summary}`)
    }
  }
  await getList()
  if (detailDrawerVisible.value && selectedProjectCode.value?.id) {
    await getAssociatedFiles()
  }
}

const pollBatchAiCategoryTask = async (taskId: number) => {
  try {
    const task = await getControlledFileBatchRecognitionTask(taskId)
    batchAiCategoryTask.value = task
    if (isBatchAiCategoryTaskActive(task)) {
      batchAiCategoryPollTimer = setTimeout(
        () => void pollBatchAiCategoryTask(taskId),
        BATCH_AI_CATEGORY_POLL_INTERVAL_MS
      )
      return
    }
    stopBatchAiCategoryPolling()
    await handleBatchAiCategoryTaskTerminal(task, true)
  } catch (error) {
    stopBatchAiCategoryPolling()
    message.error(`批量AI分类状态查询失败：${resolveAiCategoryErrorMessage(error)}`)
  }
}

const startBatchAiCategoryPolling = (taskId: number) => {
  stopBatchAiCategoryPolling()
  batchAiCategoryPollTimer = setTimeout(
    () => void pollBatchAiCategoryTask(taskId),
    BATCH_AI_CATEGORY_POLL_INTERVAL_MS
  )
}

const handleViewBatchAiCategoryFailures = async () => {
  const taskId = batchAiCategoryTask.value?.taskId
  if (!taskId) {
    return
  }
  await router.push({
    path: '/dcc/controlled-file/browser',
    query: {
      scope: 'GLOBAL',
      pageNo: '1',
      pageSize: '10',
      recognitionStatus: 'FAILED',
      batchRecognitionTaskId: String(taskId)
    }
  })
}

const handleExportBatchAiCategoryFailures = async () => {
  const taskId = batchAiCategoryTask.value?.taskId
  if (!taskId || batchAiCategoryFailureExporting.value) {
    return
  }
  batchAiCategoryFailureExporting.value = true
  try {
    const data = await exportControlledFileRecognitionRecordExcel({
      pageNo: 1,
      pageSize: 100,
      latestVersionOnly: true,
      recognitionStatus: 'FAILED',
      batchRecognitionTaskId: taskId
    })
    download.excel(data, '批量AI分类失败明细.xlsx')
  } catch (error) {
    message.error(`导出批量AI分类失败明细失败：${resolveAiCategoryErrorMessage(error)}`)
    throw error
  } finally {
    batchAiCategoryFailureExporting.value = false
  }
}

const handleCloseBatchAiCategoryProgress = () => {
  const taskId = batchAiCategoryTask.value?.taskId
  if (!taskId) {
    return
  }
  batchAiCategoryDismissedTaskId.value = taskId
}

const restoreLatestBatchAiCategoryTask = async () => {
  if (!canRunBatchAiCategory.value) {
    return
  }
  const task = await getLatestControlledFileBatchRecognitionTask('FILE_CATEGORY')
  if (!task) {
    return
  }
  batchAiCategoryTask.value = task
  if (isBatchAiCategoryTaskActive(task)) {
    batchAiCategoryTerminalHandledTaskId = null
    startBatchAiCategoryPolling(task.taskId)
  } else {
    await handleBatchAiCategoryTaskTerminal(task, false)
  }
}



const handleAiCategoryAssociatedFiles = async () => {
  const projectCodeId = selectedProjectCode.value?.id
  if (
    !projectCodeId ||
    aiCategoryRunning.value ||
    batchAiCategoryRunning.value ||
    listUnclassifiedAutoClassifyRunning.value
  ) {
    return
  }
  aiCategoryRunning.value = true
  aiCategoryProcessed.value = 0
  aiCategoryTotal.value = 0
  try {
    const candidates: DccProjectCodeAssociatedFileAiCategoryRespVO[] =
      await getProjectCodeAssociatedFileAiCategoryCandidates(projectCodeId)
    aiCategoryTotal.value = candidates.length
    if (candidates.length === 0) {
      message.info('没有需要分类的未分类标签')
      return
    }
    let matchedCount = 0
    let unclassifiedCount = 0
    let ambiguousCount = 0
    for (const candidate of candidates) {
      try {
        const result = await classifyProjectCodeAssociatedFileByAi(projectCodeId, candidate.fileId)
        if (result.classificationStatus === 'AMBIGUOUS') {
          ambiguousCount += 1
        } else if (result.matched) {
          matchedCount += 1
        } else {
          unclassifiedCount += 1
        }
        aiCategoryProcessed.value += 1
      } catch (error) {
        const failedFileName = candidate.fileName || `ID ${candidate.fileId}`
        message.error(
          `AI分类失败：已处理 ${aiCategoryProcessed.value}/${aiCategoryTotal.value}，失败文件 ${failedFileName}，后端错误：${resolveAiCategoryErrorMessage(error)}`
        )
        await getAssociatedFiles()
        throw error
      }
    }
    message.success(
      `AI分类完成：已归类 ${matchedCount} 个，保留未分类 ${unclassifiedCount} 个，歧义文件 ${ambiguousCount} 个`
    )
    await getAssociatedFiles()
  } finally {
    aiCategoryRunning.value = false
  }
}







const handleAutoClassifyUnclassifiedAssociatedFiles = async () => {
  const projectCodeId = selectedProjectCode.value?.id
  if (
    !projectCodeId ||
    unclassifiedAutoClassifyRunning.value ||
    aiCategoryRunning.value ||
    batchAiCategoryRunning.value ||
    listUnclassifiedAutoClassifyRunning.value
  ) {
    return
  }
  const filesToClassify = [...associatedUnclassifiedFiles.value]
  if (filesToClassify.length === 0) {
    message.info('当前产品没有未分类或未分类文件类型文件')
    return
  }
  const targetOptions = associatedAutoClassifyTargetOptions.value
  if (targetOptions.length === 0) {
    message.error('没有可用于归类的正式文件类型，请先维护文件分类树')
    return
  }
  try {
    await message.confirm(
      `将按文件名相似度归类 ${filesToClassify.length} 份未分类文件，完成后不会保留在未分类或未分类文件类型中。是否继续？`,
      '按文件名归类未分类'
    )
  } catch {
    return
  }

  let processedCount = 0
  unclassifiedAutoClassifyRunning.value = true
  try {
    for (const file of filesToClassify) {
      const target = resolveBestAssociatedAutoClassifyTarget(file, targetOptions)
      if (!target) {
        throw new Error('没有可用于归类的正式文件类型，请先维护文件分类树')
      }
      const payload = buildDccAssociatedFileAutoClassifyPayload(file, target)
      await updateControlledFileMetadata(file.id, payload)
      processedCount += 1
    }
    await getAssociatedFiles()
    await getList()
    if (associatedUnclassifiedFileCount.value > 0) {
      throw new Error(`自动归类完成后仍有 ${associatedUnclassifiedFileCount.value} 份文件停留在未分类，请检查文件元数据`)
    }
    message.success(`已按文件名归类 ${processedCount} 份未分类文件`)
  } catch (error) {
    message.error(
      `自动归类失败：已处理 ${processedCount}/${filesToClassify.length}，后端错误：${resolveAiCategoryErrorMessage(error)}`
    )
    await getAssociatedFiles()
    throw error
  } finally {
    unclassifiedAutoClassifyRunning.value = false
  }
}

const syncDetailFromRoute = async () => {
  const queryProjectCodeId = resolveQueryProjectCodeId()
  if (!queryProjectCodeId) {
    detailRequestSequence += 1
    detailDrawerVisible.value = false
    selectedProjectCode.value = null
    resetAssociatedFilesState()
    resetProjectFileTemplateState()
    detailLoading.value = false
    associatedFilesLoading.value = false
    projectFileTemplateLoading.value = false
    return
  }
  const id = queryProjectCodeId
  const requestToken = ++detailRequestSequence
  detailDrawerVisible.value = true
  const hasCurrentProjectCode = String(selectedProjectCode.value?.id || '') === id
  if (!hasCurrentProjectCode) {
    selectedProjectCode.value = null
    resetAssociatedFilesState()
    resetProjectFileTemplateState()
    detailLoading.value = true
  }
  try {
    const projectCode = await getProjectCode(id)
    if (requestToken !== detailRequestSequence) {
      return
    }
    selectedProjectCode.value = projectCode
  } finally {
    if (requestToken === detailRequestSequence) {
      detailLoading.value = false
    }
  }
  if (requestToken === detailRequestSequence && selectedProjectCode.value?.canReadProjectFiles) {
    await Promise.all([
      loadAssociatedFilesForDetail(id, requestToken),
      loadProjectFileTemplateForDetail(id, requestToken)
    ])
  }
}

const openProjectCodeDetail = async (projectCode: DccProjectCodeRespVO | number | string) => {
  const projectCodeId =
    typeof projectCode === 'object' && projectCode !== null ? projectCode.id : projectCode
  const id = resolvePositiveRouteQueryText(projectCodeId)
  if (!id) {
    return
  }
  if (typeof projectCode === 'object' && projectCode !== null) {
    selectedProjectCode.value = projectCode
    resetAssociatedFilesState()
    resetProjectFileTemplateState()
    detailLoading.value = false
  }
  detailDrawerVisible.value = true
  if (String(route.query.projectCodeId || '') === id) {
    await syncDetailFromRoute()
    return
  }
  await router.replace({
    path: route.path,
    query: { ...route.query, projectCodeId: id }
  })
}

const closeProjectCodeDetail = async () => {
  if (!isProjectCodeRoute() || !route.query.projectCodeId) return
  const query = { ...route.query }
  delete query.projectCodeId
  delete query.associatedFocus
  delete query.associatedFileId
  delete query.fileTypeTaxonomyId
  await router.replace({ path: route.path, query })
}

const canOpenAssociatedFileDetail = (row: ControlledFileVO) => isRegistrationCertificateAssociatedFile(row)
  ? !!row.registrationCertificateId && canOpenBusinessLink(router, '/mdm/registration-certificate/detail/' + String(row.registrationCertificateId), 'dcc:registration-certificate:query-current')
  : row.canReadDetail === true && canResolveBusinessLink(router, buildControlledFileViewerPath(row.id, 'project-code', route.fullPath))

const openControlledFileDetail = (row: ControlledFileVO) => {
  if (!canOpenAssociatedFileDetail(row)) return
  if (isRegistrationCertificateAssociatedFile(row)) {
    if (!row.registrationCertificateId) {
      message.error('注册证关联文件缺少注册证主档，无法打开详情')
      return
    }
    router.push({
      path: '/mdm/registration-certificate/detail/' + String(row.registrationCertificateId),
      query: row.registrationCertificateBusinessFileId
        ? { businessFileId: String(row.registrationCertificateBusinessFileId) }
        : {}
    })
    return
  }
  openControlledFileViewer(router, route, row.id, 'project-code')
}

const formatStatus = (status: string) => {
  return status === 'ENABLE' ? '启用' : '停用'
}

const formatImportAction = (action: string) => {
  const labels: Record<string, string> = {
    CREATE: '新增',
    UPDATE: '更新',
    DISABLE: '停用',
    UNCHANGED: '不变',
    INVALID: '失败'
  }
  return labels[action] || action
}

const importActionTagType = (action: string) => {
  const types: Record<string, 'success' | 'warning' | 'info' | 'danger' | undefined> = {
    CREATE: 'success',
    UPDATE: 'warning',
    DISABLE: 'info',
    UNCHANGED: undefined,
    INVALID: 'danger'
  }
  return types[action]
}

onMounted(async () => {
  syncProjectCodeQueryFromRoute()
  await ensureLoaded()
  await syncDetailFromRoute()
  await restoreLatestBatchAiCategoryTask()
})

let projectCodeInitialActivationHandled = false

onActivated(async () => {
  if (!isProjectCodeRoute()) {
    return
  }
  if (!projectCodeInitialActivationHandled) {
    projectCodeInitialActivationHandled = true
    return
  }
  syncProjectCodeQueryFromRoute()
  if (hasLoaded.value) {
    await getList()
  }
  await syncDetailFromRoute()
})

onBeforeUnmount(() => {
  stopBatchAiCategoryPolling()
})

watch(
  [() => route.path, () => route.query.productMasterId],
  async () => {
    if (!isProjectCodeRoute()) {
      return
    }
    syncProjectCodeQueryFromRoute()
    if (hasLoaded.value) {
      await getList()
    }
  }
)

watch(
  [() => route.path, () => route.query.projectCodeId],
  async () => {
    if (!isProjectCodeRoute()) {
      return
    }
    await syncDetailFromRoute()
  }
)

watch(
  () => [route.query.associatedFocus, route.query.associatedFileId, route.query.fileTypeTaxonomyId],
  () => {
    if (detailDrawerVisible.value) {
      if (!applyAssociatedRouteFocus()) {
        ensureAssociatedSelection()
      }
    }
  }
)

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  { key: 'primaryCode', label: '主编码', type: 'text', getValue: () => '无' },
  {
    key: 'associatedFileCount',
    label: '关联文件数',
    type: 'text',
    getValue: (row) => [row.associatedFileCount ?? 0].join(' ')
  },
  {
    key: 'routeStatus',
    label: '工艺路线',
    type: 'text',
    getValue: (row) =>
      [
        formatDccProjectGovernanceStatus(getDccProjectGovernance(row.projectName)?.routeStatus),
        formatDccProjectGovernanceVersions(
          getDccProjectGovernance(row.projectName)?.routeVersionNos
        )
      ].join(' ')
  },
  {
    key: 'mainBatchRecordStatus',
    label: '主批记录',
    type: 'text',
    getValue: (row) =>
      [
        formatDccProjectGovernanceStatus(
          getDccProjectGovernance(row.projectName)?.mainBatchRecordStatus
        ),
        formatDccProjectGovernanceVersions(
          getDccProjectGovernance(row.projectName)?.mainBatchRecordVersionNos
        )
      ].join(' ')
  },
  {
    key: 'qaRegulationStatus',
    label: 'QA规程',
    type: 'text',
    getValue: (row) =>
      [
        formatQaRegulationStatus(getQaRegulationProjectStatus(row.id)),
        formatQaRegulationPublishedVersion(getQaRegulationProjectStatus(row.id))
      ].join(' ')
  }
])
</script>

<style scoped>
.scheme-d-basic-data-page--dcc-project-code,
.dcc-project-code-detail {
  --scheme-d-primary: #008f86;
  --scheme-d-primary-soft: #e6f5f2;
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
  font-size: 13px;
}

.dcc-project-code-list-template {
  min-width: 0;
}

.dcc-project-code-list-template :deep(.unified-list-template__query-form) {
  gap: 8px;
  padding: 8px;
}

.scheme-d-basic-data-page--dcc-project-code :deep(.scheme-d-btn--primary.el-button:not(.is-link):not(.is-disabled)) {
  --el-button-hover-bg-color: #4db1aa;
  --el-button-hover-border-color: #4db1aa;
}

.scheme-d-basic-data-page--dcc-project-code :deep(.el-input__wrapper),
.scheme-d-basic-data-page--dcc-project-code :deep(.el-select__wrapper) {
  min-height: 34px;
}

.dcc-project-code-list-template :deep(.unified-list-template__toolbar-actions) {
  flex: 1 1 100%;
  min-width: 0;
  margin-left: 0;
}

.dcc-project-code-list-template :deep(.unified-list-template__toolbar-actions .el-form-item__content) {
  width: 100%;
  min-width: 0;
}

.dcc-project-code-list-template :deep(.unified-list-template__toolbar) {
  width: 100%;
  justify-content: flex-start;
  gap: 8px;
}

.dcc-project-code-list-template :deep(.unified-list-template__toolbar .el-button) {
  height: 32px;
  margin-left: 0;
  padding: 0 10px;
  font-size: 13px;
  border-radius: 5px;
}

.dcc-project-code-list-template :deep(.unified-list-template__column-settings) {
  margin-left: auto;
}

.dcc-project-code-list-template :deep(.unified-list-template__table-shell) {
  min-width: 0;
  border-color: #dbe3e7;
  border-radius: 6px;
}

.scheme-d-basic-data-page--dcc-project-code :deep(.el-table) {
  --el-table-header-bg-color: #f5f8f9;
  font-size: 13px;
}

.scheme-d-basic-data-page--dcc-project-code :deep(.el-table .el-table__cell) {
  height: 36px;
  padding-top: 5px;
  padding-bottom: 5px;
}

.scheme-d-basic-data-page--dcc-project-code :deep(.el-table th.el-table__cell) {
  background: #f5f8f9;
  font-size: 12px;
}

.project-code-owner {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 0 6px;
  color: #176b62;
  background: #edf7f5;
  border-left: 3px solid var(--el-color-primary);
}

.project-code-owner__name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-code-owner__badge {
  flex: none;
  padding: 0 6px;
  font-size: 11px;
  line-height: 16px;
  background: #e0f1ed;
  border: 1px solid #c5e2dc;
  border-radius: 9px;
}

.scheme-d-basic-data-page--dcc-project-code :deep(.el-pagination),
.dcc-project-code-detail :deep(.el-pagination) {
  flex-wrap: wrap;
  gap: 8px;
  white-space: normal;
  max-width: 100%;
}

@media (max-width: 700px) {
  .dcc-project-code-list-template :deep(.table-multi-filter-field),
  .dcc-project-code-list-template :deep(.table-multi-filter-field__range) {
    flex-wrap: wrap;
    min-width: 0;
    max-width: 100%;
  }

  .dcc-project-code-list-template :deep(.table-multi-filter-field__value) {
    flex: 1 1 180px;
    min-width: 0;
    max-width: 100%;
  }

  .dcc-project-code-list-template :deep(.table-multi-filter__tabs-row) {
    flex-wrap: wrap;
  }

  .dcc-project-code-list-template :deep(.unified-list-template__multi-filter) {
    min-width: 0;
    width: 100%;
  }

  .dcc-project-code-list-template :deep(.unified-list-template__column-settings) {
    margin-left: 0;
  }

  .scheme-d-basic-data-page--dcc-project-code :deep(.el-table-fixed-column--right) {
    position: static !important;
  }

  .dcc-project-code-list-template :deep(td.el-table-fixed-column--right .cell) {
    display: flex;
    flex-wrap: wrap;
    gap: 4px 8px;
    max-width: calc(100vw - 80px);
    margin-left: auto;
  }

  .dcc-project-code-list-template :deep(td.el-table-fixed-column--right .el-button) {
    margin-left: 0;
  }

  .dcc-project-code-associated-heading,
  .dcc-project-code-associated-heading-actions {
    flex-wrap: wrap;
  }
}

.dcc-project-code-governance-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  line-height: 1.2;
}

.dcc-project-code-governance-version {
  color: var(--el-text-color-regular);
  font-size: 12px;
  white-space: normal;
}

.dcc-project-code-qa-regulation-link {
  display: inline-flex;
  height: auto;
  min-height: 0;
  padding: 0;
  text-align: left;
}

.dcc-project-code-import-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 16px;
}

.dcc-project-code-import-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}

.dcc-project-code-batch-ai-category-progress {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
  padding: 10px 12px;
  color: #263247;
  font-size: 13px;
  background: #fafcff;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
}

.dcc-project-code-batch-ai-category-progress-head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  align-items: center;
  justify-content: space-between;
  color: #172033;
  font-weight: 600;
}

.dcc-project-code-batch-ai-category-progress-head-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: flex-end;
}

.dcc-project-code-batch-ai-category-progress-close {
  color: #4b5563;
}

.dcc-project-code-batch-ai-category-progress-summary {
  color: #4b5563;
  line-height: 1.5;
}

.dcc-project-code-batch-ai-category-progress-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  align-items: center;
}

.dcc-project-code-batch-ai-category-failure-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  align-items: baseline;
  color: #7f1d1d;
  line-height: 1.5;
}

.dcc-project-code-batch-ai-category-failure-summary-label {
  color: #c00000;
  font-weight: 600;
}

.dcc-project-code-batch-ai-category-failure-summary-item {
  overflow-wrap: anywhere;
}

.dcc-project-code-batch-ai-category-progress-consistency {
  color: #c00000;
  font-weight: 600;
  line-height: 1.5;
}

.dcc-project-code-batch-ai-category-progress-interruption {
  color: #c00000;
  font-weight: 600;
  line-height: 1.5;
}

.dcc-project-code-detail {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  overflow-x: hidden;
}

.dcc-project-code-associated-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
}

.dcc-project-code-associated-heading-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.dcc-project-code-ai-category-percent {
  color: #606266;
  font-size: 13px;
  font-weight: 500;
}

.dcc-project-code-associated-files {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  min-height: 120px;
}

.dcc-project-code-associated-layout {
  display: grid;
  grid-template-columns: minmax(150px, 0.7fr) minmax(180px, 0.8fr) minmax(0, 1.8fr);
  gap: 12px;
  align-items: stretch;
}

.dcc-project-code-associated-panel {
  min-width: 0;
  overflow: hidden;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #ffffff;
}

.dcc-project-code-associated-file-table {
  overflow-x: auto;
}

.dcc-project-code-associated-file-table :deep(.el-table) {
  min-width: 1030px;
}

.dcc-project-code-associated-file-pagination {
  padding: 10px 12px 12px;
  border-top: 1px solid #edf1f6;
}

.dcc-project-code-associated-panel-title {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  min-height: 42px;
  padding: 8px 12px;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  background: #f7f9fc;
  border-bottom: 1px solid #edf1f6;
}

.dcc-project-code-associated-stage-list,
.dcc-project-code-associated-type-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 420px;
  padding: 10px;
  overflow-y: auto;
}

.dcc-project-code-associated-list-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  min-height: 42px;
  gap: 10px;
  padding: 8px 10px;
  color: #263247;
  font-size: 13px;
  line-height: 1.35;
  text-align: left;
  cursor: pointer;
  background: #ffffff;
  border: 1px solid #e5ebf3;
  border-radius: 6px;
  transition:
    color 0.18s ease,
    border-color 0.18s ease,
    background-color 0.18s ease;
}

.dcc-project-code-associated-list-item:hover {
  color: #008f86;
  background: #e6f5f2;
  border-color: #b3ddd9;
}

.dcc-project-code-associated-list-item.is-active {
  color: #008f86;
  background: #e6f5f2;
  border-color: #008f86;
}

.dcc-project-code-associated-file-table :deep(.is-associated-route-focus > td) {
  background: #f0f9eb !important;
}

.dcc-project-code-associated-item-label {
  min-width: 0;
  overflow: hidden;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dcc-project-code-associated-file-table :deep(.el-table__header th) {
  background: #f7f9fc;
}

@media (max-width: 1240px) {
  .dcc-project-code-associated-layout {
    grid-template-columns: minmax(150px, 0.7fr) minmax(180px, 0.8fr) minmax(0, 1.8fr);
  }
}

@media (max-width: 960px) {
  .dcc-project-code-associated-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
