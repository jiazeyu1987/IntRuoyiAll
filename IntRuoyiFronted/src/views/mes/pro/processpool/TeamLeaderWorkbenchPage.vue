<template>
  <ContentWrap v-if="handoffReadOnly">
    <el-button class="mt-12px" @click="router.push({ path: route.path })">返回正常工作台</el-button>
  </ContentWrap>
  <ContentWrap v-if="!showPqcModuleTabs && !showProductionModuleTabs">
    <div class="team-leader-workbench__header">
      <div>
        <div class="team-leader-workbench__title">{{ pageTitle }}</div>
        <div class="team-leader-workbench__subtitle">
          {{ pageSubtitle }}
        </div>
      </div>
    </div>

    <el-tabs
      v-if="showLeaderTypeTabs && !handoffReadOnly"
      v-model="activeLeaderTab"
      data-team-leader-type-tabs
      @tab-change="handleLeaderTypeChange"
    >
      <el-tab-pane label="生产班长" name="PRODUCTION" />
      <el-tab-pane label="PQC 组长" name="PQC" />
    </el-tabs>
  </ContentWrap>

  <ContentWrap v-if="loadError">
    <el-alert :title="loadError" type="error" :closable="false" show-icon />
  </ContentWrap>

  <ContentWrap
    v-if="showProductionPersonnelModule && !handoffReadOnly"
    :class="{ 'team-leader-workbench__production-module-card': showProductionModuleTabs }"
    data-team-leader-production-personnel-tab
  >
    <el-tabs
      v-if="showProductionModuleTabs && !handoffReadOnly"
      v-model="activeProductionModuleTab"
      @update:model-value="rememberLeaderTab('productionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-production-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-production-leader-module-tab-personnel />
      <el-tab-pane label="报工管理" name="report" data-production-leader-module-tab-report />
      <el-tab-pane
        label="报工历史"
        name="reportHistory"
        data-production-leader-module-tab-report-history
      />
      <el-tab-pane
        v-if="internalReporting"
        label="内部计件报工"
        name="internalReports"
        data-production-leader-module-tab-internal-reports
      />
      <el-tab-pane
        label="活跃订单池"
        name="activeOrder"
        data-production-leader-module-tab-active-order
      />
    </el-tabs>
    <el-tabs
      v-model="productionPersonnelActiveTab"
      :class="[
        'team-leader-workbench__personnel-tabs',
        { 'team-leader-workbench__personnel-tabs--embedded': showProductionModuleTabs }
      ]"
    >
      <el-tab-pane label="生产人员档案" name="productionPersonnel">
        <UnifiedListTemplate
          single-line-toolbar
          class="team-leader-workbench__production-personnel-list"
          table-key="mes.processPool.teamLeader.productionPersonnel"
          :query-model="productionPersonnelQuery"
          :filter-definitions="productionPersonnelFilterDefinitions"
          :quick-filter-state="productionPersonnelQuickFilterState"
          :operator-options="productionPersonnelOperatorOptions"
          :columns="productionPersonnelColumns"
          :show-quick-filter="false"
          :show-column-settings="false"
          :total="productionPersonnelTotal"
          :page="productionPersonnelQuery.pageNo"
          :limit="productionPersonnelQuery.pageSize"
          @update:page="handleProductionPersonnelPageChange"
          @update:limit="handleProductionPersonnelPageSizeChange"
          @pagination="refreshProductionPersonnel"
          :filter-rows="visibleProductionPersonnelRows"
          :column-filter-definitions="listColumnFilterDefinitions0"
        >
          <template #actions>
            <el-button
              type="primary"
              data-team-leader-open-personnel-dialog
              @click="productionPersonnelAddDialogVisible = true"
            >
              <Icon icon="ep:plus" class="mr-5px" />
              新增人员
            </el-button>
            <el-button v-hasPermi="['mes:pro-process-pool-team-leader:maintain']" @click="teamRosterImportRef?.open('members')">
              <Icon icon="ep:upload" class="mr-5px" />导入人员名单
            </el-button>
            <TeamRosterImportDialog ref="teamRosterImportRef" @success="refreshProductionPersonnel" />
            <el-button
              :loading="productionPersonnelLoading"
              @click="refreshProductionPersonnel"
            >
              <Icon v-if="!productionPersonnelLoading" icon="ep:refresh" class="mr-5px" />
              刷新
            </el-button>
          </template>
          <template #table="{ resolveRows }">
            <el-table
              v-loading="productionPersonnelLoading"
              :data="resolveRows(pagedProductionPersonnelRows)"
              border
              stripe
              data-team-leader-production-personnel-list
            >
              <el-table-column label="显示名" min-width="140">
                <template #default="{ row }">
                  <span
                    class="team-leader-workbench__personnel-name"
                    :class="{ 'is-disabled': row.enabled === false }"
                  >
                    {{ row.displayName || row.employeeName || '--' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="来源" width="110">
                <template #default="{ row }">
                  <el-tag
                    :type="row.employeeType === 'TEMPORARY' ? 'warning' : 'success'"
                    effect="plain"
                  >
                    {{ formatEmployeeType(row.employeeType) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="100">
                <template #default="{ row }">
                  <el-tag :type="row.enabled === false ? 'danger' : 'success'" effect="plain">
                    {{ row.enabled === false ? '已禁用' : '可选择' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="470" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="updateEmployeeDisplayName(row)">
                    修改名称
                  </el-button>
                  <el-button
                    link
                    :type="row.enabled === false ? 'success' : 'warning'"
                    @click="updateEmployeeStatus(row, row.enabled === false)"
                  >
                    {{ row.enabled === false ? '启用人员' : '禁用人员' }}
                  </el-button>
                  <el-button
                    v-if="row.employeeType === 'TEMPORARY'"
                    v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
                    link
                    type="primary"
                    @click="resetTemporarySignaturePassword(row)"
                  >
                    重置密码
                  </el-button>
                  <el-button
                    v-if="row.employeeType === 'TEMPORARY'"
                    v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
                    link
                    type="primary"
                    @click="resetTemporarySignaturePin(row)"
                  >
                    重置 PIN 码
                  </el-button>
                  <el-button link type="info" @click="foldProductionPersonnel(row)">
                    折叠
                  </el-button>
                  <el-button
                    link
                    type="danger"
                    :disabled="productionPersonnelDeletingId !== undefined"
                    :loading="productionPersonnelDeletingId === row.id"
                    data-team-leader-delete-personnel
                    @click="deleteProductionPersonnel(row)"
                  >
                    删除
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </UnifiedListTemplate>

        <el-collapse v-if="foldedProductionPersonnelRows.length" class="mt-16px">
          <el-collapse-item name="folded-personnel">
            <template #title>
              已折叠人员
            </template>

            <UnifiedListTemplate
              table-key="mes.teamLeader.foldedPersonnel"
              :rows="foldedProductionPersonnelRows"
              class="unified-list-template--contained"
              data-list-viewport="embedded"
              :columns="listFilterColumns1"
              :show-column-settings="false"
              :column-filter-definitions="[...listColumnFilterDefinitions1, ...allColumnDisplayFilters1]"
            >
              <template #actions>
                <el-button class="mb-12px" @click="restoreAllProductionPersonnel">全部恢复显示</el-button>
              </template>
              <template #table="{ rows: standardRows }">
                <el-table :data="standardRows" row-key="id" border stripe>
                  <el-table-column label="显示名" min-width="140">
                    <template #default="{ row }">
                      <span
                        class="team-leader-workbench__personnel-name"
                        :class="{ 'is-disabled': row.enabled === false }"
                      >
                        {{ row.displayName || row.employeeName || '--' }}
                      </span>
                    </template>
                  </el-table-column>
                  <el-table-column label="来源" width="110">
                    <template #default="{ row }">{{ formatEmployeeType(row.employeeType) }}</template>
                  </el-table-column>
                  <el-table-column label="状态" width="100">
                    <template #default="{ row }">
                      <el-tag :type="row.enabled === false ? 'danger' : 'success'" effect="plain">
                        {{ row.enabled === false ? '已禁用' : '可选择' }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="操作" width="190" fixed="right">
                    <template #default="{ row }">
                      <el-button link type="primary" @click="restoreProductionPersonnel(row)">
                        恢复显示
                      </el-button>
                      <el-button
                        link
                        type="danger"
                        :disabled="productionPersonnelDeletingId !== undefined"
                        :loading="productionPersonnelDeletingId === row.id"
                        @click="deleteProductionPersonnel(row)"
                      >
                        删除
                      </el-button>
                    </template>
                  </el-table-column>
                </el-table>
              </template>
            </UnifiedListTemplate>

          </el-collapse-item>
        </el-collapse>

        <el-dialog
          data-team-leader-personnel-add-dialog
          v-model="productionPersonnelAddDialogVisible"
          width="960px"
          class="team-leader-workbench__personnel-dialog"
          :close-on-click-modal="!productionPersonnelSubmitting"
          @closed="clearProductionPersonnelDialogError"
        >
          <template #header>
            <div class="team-leader-workbench__personnel-dialog-header">
              <span class="team-leader-workbench__personnel-dialog-title">新增人员</span>
              <Transition name="team-leader-workbench__personnel-dialog-error">
                <div
                  v-if="productionPersonnelDialogError"
                  class="team-leader-workbench__personnel-dialog-error"
                  data-team-leader-personnel-dialog-error
                  role="alert"
                  aria-live="assertive"
                >
                  <span class="team-leader-workbench__personnel-dialog-error-text">
                    {{ productionPersonnelDialogError }}
                  </span>
                  <button
                    type="button"
                    class="team-leader-workbench__personnel-dialog-error-close"
                    data-team-leader-personnel-dialog-error-close
                    aria-label="关闭错误提示"
                    @click="clearProductionPersonnelDialogError"
                  >
                    <Icon icon="ep:close" />
                  </button>
                </div>
              </Transition>
            </div>
          </template>
          <div
            class="team-leader-workbench__personnel-actions team-leader-workbench__personnel-actions--dialog"
          >
            <el-card shadow="never">
              <template #header>搜索选择正式工</template>
              <el-form :model="formalEmployeeForm" label-width="108px">
                <el-form-item label="正式工姓名">
                  <el-select
                    v-model="formalEmployeeForm.systemUserId"
                    filterable
                    remote
                    clearable
                    reserve-keyword
                    placeholder="输入姓名搜索"
                    :remote-method="searchFormalEmployeeCandidatesForSelect"
                    :loading="formalCandidateLoading"
                    class="team-leader-workbench__full-control"
                    data-team-leader-formal-employee-select
                  >
                    <!-- static contract anchor: remote-method="searchFormalEmployeeCandidatesForSelect" -->
                    <el-option
                      v-for="candidate in formalEmployeeCandidateOptions"
                      :key="candidate.systemUserId"
                      :label="candidate.displayName"
                      :value="candidate.systemUserId"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="显示名">
                  <el-input
                    v-model="formalEmployeeForm.displayName"
                    clearable
                    placeholder="可选；重名时请加后缀"
                  />
                </el-form-item>
                <el-form-item class="team-leader-workbench__form-actions">
                  <el-button
                    type="primary"
                    :loading="productionPersonnelSubmitting"
                    @click="submitLinkFormalEmployee"
                  >
                    关联正式工
                  </el-button>
                </el-form-item>
              </el-form>
            </el-card>

            <el-card shadow="never">
              <template #header>手动录入临时工</template>
              <el-form
                :model="temporaryEmployeeForm"
                label-width="108px"
                data-team-leader-temporary-employee-form
              >
                <el-form-item label="显示名">
                  <el-input
                    v-model="temporaryEmployeeForm.displayName"
                    clearable
                    placeholder="同组长有效员工不能重名，重名请加后缀"
                    @input="clearProductionPersonnelDialogError"
                  />
                </el-form-item>
                <el-form-item label="初始签名密码">
                  <el-input
                    v-model="temporaryEmployeeForm.signaturePassword"
                    show-password
                    clearable
                    placeholder="用于密码签名方式，沿用现有密码规则"
                  />
                </el-form-item>
                <el-form-item class="team-leader-workbench__form-actions">
                  <el-button
                    type="primary"
                    :loading="productionPersonnelSubmitting"
                    @click="submitCreateTemporaryEmployee"
                  >
                    新增临时工
                  </el-button>
                </el-form-item>
              </el-form>
            </el-card>
          </div>
        </el-dialog>
      </el-tab-pane>
    </el-tabs>
  </ContentWrap>

  <ContentWrap
    v-if="showPqcPersonnelModule && !handoffReadOnly"
    :class="{ 'team-leader-workbench__pqc-module-card': showPqcModuleTabs }"
    data-pqc-leader-personnel-tab
  >
    <el-tabs
      v-if="showPqcModuleTabs && !handoffReadOnly"
      v-model="activePqcModuleTab"
      @update:model-value="rememberLeaderTab('inspectionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-pqc-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-pqc-leader-module-tab-personnel />
      <el-tab-pane label="PQC管理" name="management" data-pqc-leader-module-tab-management />
      <el-tab-pane label="详情" name="detail" data-pqc-leader-module-tab-detail />
      <el-tab-pane label="历史表单" name="history" data-pqc-leader-module-tab-history />
    </el-tabs>

    <UnifiedListTemplate
      single-line-toolbar
      table-key="mes.processPool.teamLeader.pqcPersonnel"
      :query-model="pqcPersonnelQuery"
      :filter-definitions="pqcPersonnelFilterDefinitions"
      :quick-filter-state="pqcPersonnelQuickFilterState"
      :operator-options="pqcPersonnelOperatorOptions"
      :columns="pqcPersonnelColumns"
      :show-quick-filter="false"
      :show-column-settings="false"
      :total="pqcPersonnelTotal"
      :page="pqcPersonnelQuery.pageNo"
      :limit="pqcPersonnelQuery.pageSize"
      @update:page="handlePqcPersonnelPageChange"
      @update:limit="handlePqcPersonnelPageSizeChange"
      @pagination="refreshPqcPersonnel"
      :filter-rows="pqcPersonnelRows"
      :column-filter-definitions="listColumnFilterDefinitions2"
    >
      <template #actions>
        <el-button
          type="primary"
          data-pqc-personnel-add-button
          @click="pqcPersonnelAddDialogVisible = true"
        >
          <Icon icon="ep:plus" class="mr-5px" />
          新增
        </el-button>
        <el-button
          v-if="currentUser.getRoles.some(role => ['pqc_leader_permission', 'pqc_packaging_leader_permission'].includes(role))"
          v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
          data-pqc-project-notifications
          @click="pqcProjectNotificationsVisible = true"
        >
          <Icon icon="ep:bell" class="mr-5px" />
          项目通知设置
        </el-button>
        <el-button :loading="pqcPersonnelLoading" @click="refreshPqcPersonnel">
          <Icon v-if="!pqcPersonnelLoading" icon="ep:refresh" class="mr-5px" />
          刷新
        </el-button>
      </template>
      <template #table="{ resolveRows }">
        <el-table
          v-loading="pqcPersonnelLoading"
          :data="resolveRows(pagedPqcPersonnelRows)"
          border
          stripe
          data-pqc-leader-personnel-list
        >
          <el-table-column label="PQC检验员" min-width="180">
            <template #default="{ row }">
              <span
                class="team-leader-workbench__pqc-personnel-name"
                :class="{ 'is-disabled': row.enabled === false }"
              >
                {{ row.displayName || row.username || '--' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="账号" min-width="160">
            <template #default="{ row }">{{ row.username }}</template>
          </el-table-column>
          <el-table-column label="状态" width="120">
            <template #default="{ row }">
              <el-tag :type="row.enabled === false ? 'danger' : 'success'" effect="plain">
                {{ row.enabled === false ? '已禁用' : '已启用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                :type="row.enabled === false ? 'success' : 'warning'"
                @click="updatePqcInspectorStatus(row, row.enabled === false)"
              >
                {{ row.enabled === false ? '启用' : '禁用' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>

    <PqcProjectNotificationsDialog
      v-if="pqcProjectNotificationsVisible"
      @closed="pqcProjectNotificationsVisible = false"
    />
    <el-dialog
      v-model="pqcPersonnelAddDialogVisible"
      data-pqc-personnel-add-dialog
      title="新增 PQC 检验员"
      width="520px"
      :close-on-click-modal="!pqcPersonnelSubmitting"
    >
      <el-form :model="pqcPersonnelForm" label-width="110px">
        <el-form-item label="PQC检验员" required>
          <el-select
            v-model="pqcPersonnelForm.systemUserId"
            filterable
            remote
            clearable
            reserve-keyword
            automatic-dropdown
            remote-show-suffix
            placeholder="点击或输入姓名、账号搜索"
            :remote-method="searchPqcFormalEmployeeCandidatesForSelect"
            :loading="pqcCandidateLoading"
            class="team-leader-workbench__full-control"
            @focus="loadPqcFormalEmployeeCandidatesForSelect"
            @visible-change="handlePqcCandidateDropdownVisibleChange"
          >
            <el-option
              v-for="candidate in pqcCandidateOptions"
              :key="candidate.systemUserId"
              :label="candidate.displayName"
              :value="candidate.systemUserId"
              :disabled="candidate.disabled"
              :class="{
                'team-leader-workbench__pqc-candidate-option--occupied':
                  candidate.occupiedByOtherPqcLeader
              }"
            >
              <div class="team-leader-workbench__pqc-candidate-option">
                <span>{{ candidate.displayName }}</span>
                <span
                  v-if="candidate.occupiedByOtherPqcLeader"
                  class="team-leader-workbench__pqc-candidate-disabled-reason"
                >
                  {{ candidate.disabledReason || '已被其他PQC组长选择' }}
                </span>
              </div>
            </el-option>
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="pqcPersonnelSubmitting" @click="pqcPersonnelAddDialogVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="pqcPersonnelSubmitting"
          :disabled="!pqcPersonnelForm.systemUserId"
          @click="submitLinkPqcFormalEmployee"
        >
          确认关联
        </el-button>
      </template>
    </el-dialog>
  </ContentWrap>

  <ContentWrap
    v-if="showPqcManagementModule || showInternalReports"
    v-show="!showPqcDetailModule"
    :class="{
      'team-leader-workbench__pqc-module-card': showPqcModuleTabs,
      'team-leader-workbench__production-module-card': showProductionModuleTabs
    }"
    data-team-leader-report-workbench
  >
    <el-tabs
      v-if="showProductionModuleTabs && !handoffReadOnly"
      v-model="activeProductionModuleTab"
      @update:model-value="rememberLeaderTab('productionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-production-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-production-leader-module-tab-personnel />
      <el-tab-pane label="报工管理" name="report" data-production-leader-module-tab-report />
      <el-tab-pane
        label="报工历史"
        name="reportHistory"
        data-production-leader-module-tab-report-history
      />
      <el-tab-pane
        v-if="internalReporting"
        label="内部计件报工"
        name="internalReports"
        data-production-leader-module-tab-internal-reports
      />
      <el-tab-pane
        label="活跃订单池"
        name="activeOrder"
        data-production-leader-module-tab-active-order
      />
    </el-tabs>
    <el-tabs
      v-if="showPqcModuleTabs && !handoffReadOnly && !showPqcDetailModule"
      v-model="activePqcModuleTab"
      @update:model-value="rememberLeaderTab('inspectionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-pqc-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-pqc-leader-module-tab-personnel />
      <el-tab-pane label="PQC管理" name="management" data-pqc-leader-module-tab-management />
      <el-tab-pane label="详情" name="detail" data-pqc-leader-module-tab-detail />
      <el-tab-pane label="历史表单" name="history" data-pqc-leader-module-tab-history />
    </el-tabs>
    <div
      v-if="!showPqcModuleTabs && !showProductionModuleTabs"
      class="team-leader-workbench__section-head"
    >
      <div>
        <div class="team-leader-workbench__section-title">报工确认工作台</div>
      </div>
    </div>
    <InternalSubmissionList v-if="showInternalReports" :error-message="resolveErrorMessage" />
    <UnifiedListTemplate
      v-else
      :key="isPqcFormHistoryTab ? 'pqc-history' : 'submissions'"
      table-key="mes.processPool.teamLeader.submissions"
      :query-model="queryParams"
      label-width="88px"
      :filter-definitions="submissionQuickFilterDefinitions"
      :show-quick-filter="false"
      single-line-toolbar
      :quick-filter-state="submissionQuickFilterState"
      :operator-options="submissionOperatorOptions"
      :show-multi-filter="true"
      :multi-filter-definitions="submissionMultiFilterDefinitions"
      :multi-filter-state="submissionMultiFilterState"
      :columns="submissionColumns"
      :column-saving="submissionColumnSaving"
      :total="submissionTotal"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:multi-filter-state="updateSubmissionMultiFilterState"
      @multi-filter-query="applySubmissionMultiFilter"
      @multi-filter-reset="resetSubmissionMultiFilter"
      @multi-filter-remove="removeSubmissionMultiFilterCondition"
      @column-change="saveSubmissionColumnConfig"
      @column-reset="resetSubmissionColumnConfig"
      @pagination="refreshSubmissionList"
      server-filter
      :server-filter-query="getSubmissionList"
      :server-filter-query-version="() => submissionReadGeneration"
      :consume-displayed-filter-error="consumeDisplayedSubmissionError"
      :column-filter-definitions="listColumnFilterDefinitions3"
    >
      <template #after-column-settings>
        <el-select v-if="showBatchApproval && pqcApprovalRanges.length" v-model="pqcApprovalRange"
          aria-label="本页检验范围" style="width: 260px" filterable
          :disabled="loading || batchApprovalVisible" @change="clearApprovalSelection">
          <el-option label="全部" :value="ALL_PQC_RANGES" />
          <el-option v-for="option in pqcApprovalRanges" :key="option.key" :label="option.label" :value="option.key" />
        </el-select>
        <el-button
          v-if="showBatchApproval"
          v-hasPermi="['mes:pro-process-pool-team-leader:review']"
          type="success"
          :disabled="loading || !selectedApprovalRows.length"
          data-team-leader-batch-approve
          @click="openBatchReview('APPROVED')"
        >批量批准</el-button>
        <el-button
          v-if="showBatchApproval && activeLeaderTab === 'PQC'"
          v-hasPermi="['mes:pro-process-pool-team-leader:review']"
          type="danger"
          :disabled="loading || !selectedApprovalRows.length"
          data-team-leader-batch-reject
          @click="openBatchReview('REJECTED')"
        >批量驳回</el-button>
        <el-button
          v-if="showBatchWithdrawal"
          type="danger"
          plain
          :disabled="loading || !selectedApprovalRows.length"
          data-production-report-batch-withdraw
          @click="openBatchReview('WITHDRAWAL')"
        >批量撤回批准</el-button>
        <el-button
          v-if="showProductionReportModule || showProductionReportHistoryModule || activeLeaderTab === 'PQC'"
          :loading="loading"
          @click="refreshSubmissionList"
        >
          <Icon v-if="!loading" icon="ep:refresh" class="mr-5px" />
          刷新
        </el-button>
      </template>
      <template #table="{ resolveRows }">
        <el-table
          v-loading="loading"
          data-user-table-column-explicit
          ref="approvalTable"
          data-user-table-key="mes.processPool.teamLeader.submissions"
          class="team-leader-workbench__submission-table"
          :class="{
            'team-leader-workbench__submission-table--single-line': activeLeaderTab === 'PQC',
            'edhr-viewport-table': showPqcModuleTabs
          }"
          :data="resolveRows(submissionTableRows)"
          :row-key="submissionTableRowKey"
          :span-method="submissionCellSpan"
          border
          stripe
          :show-overflow-tooltip="true"
          @header-dragend="handleSubmissionHeaderDragend"
          @selection-change="selectedApprovalRows = $event.filter(canBatchApproveSubmission).map(submissionEvent)"
        >
          <el-table-column
            v-if="showBatchApproval || showBatchWithdrawal"
            type="selection"
            width="48"
            :selectable="canBatchApproveSubmission"
          />
          <el-table-column v-if="isProductionLeader" type="expand" width="52">
            <template #default="{ row }">
              <div
                class="team-leader-workbench__submission-detail"
                data-team-leader-submission-expand-detail
              >
                <section
                  class="team-leader-workbench__submission-detail-section"
                  data-team-leader-submission-material-detail
                >
                  <div class="team-leader-workbench__submission-detail-title">物料明细</div>
                  <div
                    class="team-leader-workbench__submission-material-cards"
                    data-team-leader-submission-material-card
                  >
                    <div
                      v-for="material in resolveSubmissionMaterialDetailRows(row)"
                      :key="material.key"
                      class="team-leader-workbench__submission-material-card"
                    >
                      <div class="team-leader-workbench__submission-material-head">
                        <strong>{{ material.materialText }}</strong>
                        <span>完成 {{ material.outputQuantityText }}</span>
                        <span>损耗 {{ material.lossQuantityText }}</span>
                        <span>{{ material.lossDetailText }}</span>
                      </div>
                      <el-table stripe
                        :data="material.devices"
                        border
                        size="small"
                        class="team-leader-workbench__submission-detail-table"
                        data-team-leader-submission-material-device-row
                      >
                        <el-table-column label="设备名称" prop="deviceNameText" min-width="180" />
                        <el-table-column label="设备编号" prop="deviceCodeText" min-width="160" />
                        <el-table-column label="计量状态" prop="meteringValidityText" min-width="130" />
                        <el-table-column label="设备参数" prop="parameterText" min-width="520">
                          <template #default="{ row: device }">
                            <span
                              class="team-leader-workbench__submission-device-parameter-inline"
                              :class="{ 'is-out-of-range': device.hasAbnormalParameter }"
                              :data-parameter-status="
                                device.hasAbnormalParameter ? 'ABNORMAL' : 'NORMAL'
                              "
                              data-team-leader-submission-device-parameter-detail
                            >
                              {{ device.parameterText }}
                            </span>
                          </template>
                        </el-table-column>
                      </el-table>
                      <div
                        v-if="!material.devices.length"
                        class="team-leader-workbench__submission-material-empty"
                      >
                        当前物料没有设备快照
                      </div>
                    </div>
                  </div>
                </section>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('submittedAt')"
            label="提交签名"
            prop="submittedAt"
            :width="getSubmissionColumnWidthString('submittedAt')"
            :min-width="getSubmissionColumnMinWidthString('submittedAt', 188)"
          >
            <template #default="{ row }">
              <div v-for="signature in row.submissionSignatures" :key="signature.signatureId">
                <SignatureTimeLink :signature-id="signature.signatureId" :signer="signature.signerName"
                  :signed-at="signature.signedAt" :completed-at="signature.completedAt" show-signer />
              </div>
              <span v-if="!row.submissionSignatures?.length">--</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('process')"
            label="工序"
            prop="process"
            :width="getSubmissionColumnWidthString('process')"
            :min-width="getSubmissionColumnMinWidthString('process', 150)"
          >
            <template #default="{ row }">{{ row.processName || row.processCode || '--' }}</template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('inspectionItems')"
            label="检验项目"
            prop="inspectionItems"
            :width="getSubmissionColumnWidthString('inspectionItems')"
            :min-width="getSubmissionColumnMinWidthString('inspectionItems', 190)"
          >
            <template #default="{ row }">
              <span
                data-pqc-leader-inspection-items
                :data-pqc-inspection-item-code="row.pqcLine?.item?.itemCode"
              >{{ row.pqcLine?.item ? row.pqcLine.item.displayItemName : '缺少检验项目明细' }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('inspectionTask')"
            label="检验类型/轮次"
            prop="inspectionTask"
            :width="getSubmissionColumnWidthString('inspectionTask')"
            :min-width="getSubmissionColumnMinWidthString('inspectionTask', 150)"
          >
            <template #default="{ row }">
              <span data-pqc-leader-submission-task>
                <el-tag
                  :type="row.inspectionType === 'FIRST' ? 'primary' : row.inspectionType === 'PATROL' ? 'warning' : row.inspectionType === 'FINAL' ? 'success' : 'info'"
                  effect="light"
                >{{ resolvePqcInspectionTypeText(row.inspectionType) || '未标明' }}</el-tag>
                第 {{ row.roundNo || '--' }} 轮
              </span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('reportQuantity')"
            label="报工数量"
            prop="reportQuantity"
            align="center"
            :width="getSubmissionColumnWidthString('reportQuantity')"
            :min-width="getSubmissionColumnMinWidthString('reportQuantity', 110)"
          >
            <template #default="{ row }">{{ resolveSubmissionCompletionQuantity(row) }}</template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('workOrderQuantity')"
            label="订单总量"
            prop="workOrderQuantity"
            align="center"
            :width="getSubmissionColumnWidthString('workOrderQuantity')"
            :min-width="getSubmissionColumnMinWidthString('workOrderQuantity', 110)"
          >
            <template #default="{ row }">{{ formatSubmissionQuantity(row.workOrderQuantity) }}</template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('processReportedQuantity')"
            label="工单历次累计报工"
            prop="processReportedQuantity"
            align="center"
            :width="getSubmissionColumnWidthString('processReportedQuantity')"
            :min-width="getSubmissionColumnMinWidthString('processReportedQuantity', 160)"
          >
            <template #default="{ row }">{{ formatSubmissionQuantity(row.processReportedQuantity) }}</template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('reportLossQuantity')"
            label="损耗量"
            prop="reportLossQuantity"
            align="center"
            :width="getSubmissionColumnWidthString('reportLossQuantity')"
            :min-width="getSubmissionColumnMinWidthString('reportLossQuantity', 110)"
          >
            <template #default="{ row }">{{ resolveSubmissionLossQuantity(row) }}</template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('clearanceWorkplace')"
            label="清场"
            prop="clearanceWorkplace"
            align="center"
            :width="getSubmissionColumnWidthString('clearanceWorkplace')"
            :min-width="getSubmissionColumnMinWidthString('clearanceWorkplace', 90)"
          >
            <template #default="{ row }">
              {{ resolveProductionClearanceConfirmationText(row, 'workplace') }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('clearanceMaterial')"
            label="物料"
            prop="clearanceMaterial"
            align="center"
            :width="getSubmissionColumnWidthString('clearanceMaterial')"
            :min-width="getSubmissionColumnMinWidthString('clearanceMaterial', 90)"
          >
            <template #default="{ row }">
              {{ resolveProductionClearanceConfirmationText(row, 'material') }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('clearanceCleaning')"
            label="清洁"
            prop="clearanceCleaning"
            align="center"
            :width="getSubmissionColumnWidthString('clearanceCleaning')"
            :min-width="getSubmissionColumnMinWidthString('clearanceCleaning', 90)"
          >
            <template #default="{ row }">
              {{ resolveProductionClearanceConfirmationText(row, 'cleaning') }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('workOrder')"
            label="生产订单"
            prop="workOrder"
            :width="getSubmissionColumnWidthString('workOrder')"
            :min-width="getSubmissionColumnMinWidthString('workOrder', 160)"
          >
            <template #default="{ row }">
              <span
                data-team-leader-submission-work-order-code
                :data-pqc-leader-work-order="activeLeaderTab === 'PQC' ? '' : undefined"
                :class="{ 'team-leader-workbench__frozen-work-order-code': isSubmissionOrderFrozen(row) }"
                :title="isSubmissionOrderFrozen(row) ? (row.nonconformanceReviewPending ? '该订单正在不合格评审中' : '该订单已冻结') : undefined"
              >
                <WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" v-if="row.workOrderCode" /><span v-else>{{ row.workOrderName || '--' }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab !== 'PRODUCTION' && isSubmissionColumnVisible('completionQuantity')"
            :label="completionQuantityColumnLabel"
            prop="completionQuantity"
            :width="getSubmissionColumnWidthString('completionQuantity')"
            :min-width="getSubmissionColumnMinWidthString('completionQuantity', 130)"
          >
            <template #default="{ row }">
              <span
                data-team-leader-completion-quantity
                :data-pqc-inspection-quantity-code="row.pqcLine?.item?.itemCode"
              >{{ resolveSubmissionCompletionQuantity(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab !== 'PRODUCTION' && isSubmissionColumnVisible('lossQuantity')"
            label="损耗数量"
            prop="lossQuantity"
            :width="getSubmissionColumnWidthString('lossQuantity')"
            :min-width="getSubmissionColumnMinWidthString('lossQuantity', 120)"
          >
            <template #default="{ row }">
              <span data-team-leader-loss-quantity>
                {{ row.pqcLine ? formatSubmissionQuantity(row.pqcLine.lossQuantity) : resolveSubmissionLossQuantity(row) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('pqcResult')"
            label="检验结果"
            prop="pqcResult"
            :width="getSubmissionColumnWidthString('pqcResult')"
            :min-width="getSubmissionColumnMinWidthString('pqcResult', 160)"
          >
            <template #default="{ row }">
              <el-tag
                :type="resolvePqcTagType(resolvePqcListJudgement(row))"
                size="small"
                effect="plain"
                data-pqc-leader-result
              >
                {{ formatPqcJudgement(resolvePqcListJudgement(row)) }}
              </el-tag>
              {{ resolvePqcSampleSummary(row) }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="
              activeLeaderTab !== 'PRODUCTION' &&
              isProductionLeader &&
              isSubmissionColumnVisible('submissionMaterialSummary')
            "
            label="物料明细"
            prop="submissionMaterialSummary"
            :width="getSubmissionColumnWidthString('submissionMaterialSummary')"
            :min-width="getSubmissionColumnMinWidthString('submissionMaterialSummary', 180)"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__structured-list"
                data-team-leader-submission-material-summary
              >
                <span
                  v-for="item in resolveSubmissionMaterialSummaryItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="
              activeLeaderTab !== 'PRODUCTION' &&
              isProductionLeader &&
              isSubmissionColumnVisible('submissionDeviceSummary')
            "
            label="选用设备"
            prop="submissionDeviceSummary"
            :width="getSubmissionColumnWidthString('submissionDeviceSummary')"
            :min-width="getSubmissionColumnMinWidthString('submissionDeviceSummary', 180)"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__structured-list"
                data-team-leader-submission-device-summary
              >
                <span
                  v-for="item in resolveSubmissionDeviceSummaryItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="
              activeLeaderTab !== 'PRODUCTION' &&
              isProductionLeader &&
              isSubmissionColumnVisible('submissionParameterSummary')
            "
            label="设备参数"
            prop="submissionParameterSummary"
            :width="getSubmissionColumnWidthString('submissionParameterSummary')"
            :min-width="getSubmissionColumnMinWidthString('submissionParameterSummary', 180)"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__structured-list"
                data-team-leader-submission-parameter-summary
              >
                <span
                  v-for="item in resolveSubmissionParameterSummaryItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab !== 'PRODUCTION' && isSubmissionColumnVisible('lossBreakdown')"
            label="损耗明细"
            prop="lossBreakdown"
            :width="getSubmissionColumnWidthString('lossBreakdown')"
            :min-width="getSubmissionColumnMinWidthString('lossBreakdown', 210)"
          >
            <template #default="{ row }">
              <div class="team-leader-workbench__structured-list" data-team-leader-loss-breakdown>
                <span
                  v-for="item in resolveSubmissionLossBreakdownItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.label }}：{{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('product')"
            label="产品"
            prop="product"
            :width="getSubmissionColumnWidthString('product')"
            :min-width="getSubmissionColumnMinWidthString('product', 180)"
          >
            <template #default="{ row }">
              <span data-pqc-leader-submission-product>
                <ProductCodeLink v-if="row.productCode" :code="row.productCode" /><span v-else>{{ row.productName || '--' }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isSubmissionColumnVisible('equipmentSnapshot')"
            label="设备"
            prop="equipmentSnapshot"
            :width="getSubmissionColumnWidthString('equipmentSnapshot')"
            :min-width="getSubmissionColumnMinWidthString('equipmentSnapshot', 220)"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__structured-list"
                data-team-leader-equipment-snapshot
              >
                <span
                  v-for="item in resolveSubmissionEquipmentItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab !== 'PRODUCTION' && isSubmissionColumnVisible('selectedDevice')"
            label="选用设备"
            prop="selectedDevice"
            :width="getSubmissionColumnWidthString('selectedDevice')"
            :min-width="getSubmissionColumnMinWidthString('selectedDevice', 220)"
          >
            <template #default="{ row }">
              <div class="team-leader-workbench__structured-list" data-team-leader-selected-device>
                <span
                  v-for="item in resolveSubmissionEquipmentItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('equipmentNumber')"
            label="设备编号"
            prop="equipmentNumber"
            :width="getSubmissionColumnWidthString('equipmentNumber')"
            :min-width="getSubmissionColumnMinWidthString('equipmentNumber', 150)"
          >
            <template #default="{ row }">
              <div class="team-leader-workbench__structured-list" data-pqc-leader-equipment-number>
                <span
                  v-for="item in resolvePqcEquipmentNumberItems(row)"
                  :key="item.key"
                  :data-pqc-inspection-item-code="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.label }}：{{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('acceptanceStandard')"
            label="接收标准"
            prop="acceptanceStandard"
            :width="getSubmissionColumnWidthString('acceptanceStandard')"
            :min-width="getSubmissionColumnMinWidthString('acceptanceStandard', 220)"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__structured-list"
                data-pqc-leader-acceptance-standard
              >
                <span
                  v-for="item in resolvePqcAcceptanceStandardItems(row)"
                  :key="item.key"
                  :data-pqc-inspection-item-code="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.label }}：{{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('inspectionMethod')"
            label="检验方法"
            prop="inspectionMethod"
            :width="getSubmissionColumnWidthString('inspectionMethod')"
            :min-width="getSubmissionColumnMinWidthString('inspectionMethod', 180)"
          >
            <template #default="{ row }">
              <div class="team-leader-workbench__structured-list" data-pqc-leader-inspection-method>
                <span
                  v-for="item in resolvePqcInspectionMethodItems(row)"
                  :key="item.key"
                  :data-pqc-inspection-item-code="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.label }}：{{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab === 'PQC' && isSubmissionColumnVisible('inspectionJudgement')"
            label="检验判定"
            prop="inspectionJudgement"
            :width="getSubmissionColumnWidthString('inspectionJudgement')"
            :min-width="getSubmissionColumnMinWidthString('inspectionJudgement', 150)"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__structured-list"
                data-pqc-leader-inspection-judgement
              >
                <span
                  v-for="item in resolvePqcInspectionJudgementItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__structured-pill"
                >
                  {{ item.label }}：{{ item.valueText }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeLeaderTab !== 'PRODUCTION' && isSubmissionColumnVisible('parameterSnapshot')"
            label="参数明细"
            prop="parameterSnapshot"
            :width="getSubmissionColumnWidthString('parameterSnapshot')"
            :min-width="getSubmissionColumnMinWidthString('parameterSnapshot', 280)"
            :show-overflow-tooltip="false"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__parameter-list"
                data-team-leader-parameter-snapshot
              >
                <div
                  v-for="item in resolveSubmissionParameterItems(row)"
                  :key="item.key"
                  :data-pqc-inspection-item-code="activeLeaderTab === 'PQC' ? item.key : undefined"
                  class="team-leader-workbench__parameter-item"
                >
                  <span class="team-leader-workbench__parameter-label">{{ item.label }}</span>
                  <span
                    class="team-leader-workbench__parameter-value"
                    :class="{
                      'is-parameter-out-of-range': item.outOfRange,
                      'is-out-of-range': item.outOfRange
                    }"
                    :data-parameter-status="
                      item.parameterStatus || (item.outOfRange ? 'ABNORMAL' : 'NORMAL')
                    "
                    :aria-label="
                      item.outOfRange ? `参数异常：${item.label} ${item.valueText}` : item.label
                    "
                  >
                    {{ item.valueText }}
                  </span>
                  <span v-if="item.metaText" class="team-leader-workbench__parameter-meta">
                    {{ item.metaText }}
                  </span>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="
              activeLeaderTab !== 'PRODUCTION' &&
              isSubmissionColumnVisible('deviceParameterReadings')
            "
            label="设备参数"
            prop="deviceParameterReadings"
            :width="getSubmissionColumnWidthString('deviceParameterReadings')"
            :min-width="getSubmissionColumnMinWidthString('deviceParameterReadings', 280)"
            :show-overflow-tooltip="false"
          >
            <template #default="{ row }">
              <div
                class="team-leader-workbench__parameter-list"
                data-team-leader-device-parameter-readings
              >
                <div
                  v-for="item in resolveSubmissionParameterItems(row)"
                  :key="item.key"
                  class="team-leader-workbench__parameter-item"
                >
                  <span class="team-leader-workbench__parameter-label">{{ item.label }}</span>
                  <span
                    class="team-leader-workbench__parameter-value"
                    :class="{
                      'is-parameter-out-of-range': item.outOfRange,
                      'is-out-of-range': item.outOfRange
                    }"
                    :data-parameter-status="
                      item.parameterStatus || (item.outOfRange ? 'ABNORMAL' : 'NORMAL')
                    "
                    :aria-label="
                      item.outOfRange ? `参数异常：${item.label} ${item.valueText}` : item.label
                    "
                  >
                    {{ item.valueText }}
                  </span>
                  <span v-if="item.metaText" class="team-leader-workbench__parameter-meta">
                    {{ item.metaText }}
                  </span>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProductionReportHistoryTab && isSubmissionColumnVisible('approvedAt')"
            label="审核签名"
            prop="approvedAt"
            :width="getSubmissionColumnWidthString('approvedAt')"
            :min-width="getSubmissionColumnMinWidthString('approvedAt', 188)"
          >
            <template #default="{ row }">
              <div v-for="signature in row.reviewSignatures" :key="signature.signatureId">
                <SignatureTimeLink :signature-id="signature.signatureId" :signer="signature.signerName"
                  :signed-at="signature.signedAt" :completed-at="signature.completedAt" show-signer />
              </div>
              <span v-if="!row.reviewSignatures?.length">--</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProductionReportHistoryTab && isSubmissionColumnVisible('reviewStatus')"
            label="处理结果"
            prop="reviewStatus"
            :width="getSubmissionColumnWidthString('reviewStatus')"
            :min-width="getSubmissionColumnMinWidthString('reviewStatus', 120)"
          >
            <template #default="{ row }">
              <el-tag :type="resolveSubmissionReviewTagType(row.submissionReviewStatus)" effect="plain">
                {{ resolveSubmissionReviewStatusText(row.submissionReviewStatus) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProductionReportHistoryTab && isSubmissionColumnVisible('reviewRemark')"
            label="处理说明"
            prop="reviewRemark"
            :width="getSubmissionColumnWidthString('reviewRemark')"
            :min-width="getSubmissionColumnMinWidthString('reviewRemark', 220)"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.submissionReviewRemark || '--' }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isPqcFormHistoryTab && isSubmissionColumnVisible('approvedAt')"
            label="审核签名"
            prop="approvedAt"
            :width="getSubmissionColumnWidthString('approvedAt')"
            :min-width="getSubmissionColumnMinWidthString('approvedAt', 188)"
          >
            <template #default="{ row }">
              <div v-for="signature in row.reviewSignatures" :key="signature.signatureId">
                <SignatureTimeLink :signature-id="signature.signatureId" :signer="signature.signerName"
                  :signed-at="signature.signedAt" :completed-at="signature.completedAt" show-signer />
              </div>
              <span v-if="!row.reviewSignatures?.length">--</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isProductionReportHistoryTab && resolveRows(submissionList).some(row => canWithdrawProductionApproval(row) || canCloseWrongEmployeeReturn(row))"
            label="操作"
            prop="operation"
            width="138"
            fixed="right"
            align="center"
          >
            <template #default="{ row }">
              <el-button
                v-if="canWithdrawProductionApproval(row)"
                link
                type="danger"
                :disabled="loading || reviewSubmitting"
                :data-production-report-withdraw-event-id="String(row.id)"
                @click="openProductionReject(row, 'WITHDRAWAL')"
              >撤回批准</el-button>
              <el-button
                v-else-if="canCloseWrongEmployeeReturn(row)"
                link
                type="danger"
                :disabled="loading || reviewSubmitting"
                @click="openProductionReject(row, 'CLOSE_WRONG_EMPLOYEE')"
              >结束误报整改</el-button>
            </template>
          </el-table-column>
          <el-table-column
            v-if="!isProductionReportHistoryTab && isSubmissionColumnVisible('operation') && resolveRows(submissionList).some(hasSubmissionOperation)"
            label="操作"
            prop="operation"
            :width="
              activeLeaderTab === 'PRODUCTION' ? '190' : getSubmissionColumnWidthString('operation')
            "
            :align="showProductionReportModule ? 'center' : undefined"
            :header-align="showProductionReportModule ? 'center' : undefined"
            fixed="right"
          >
            <template #default="{ row }">
              <div
                :class="{ 'team-leader-workbench__submission-actions': showProductionReportModule }"
              >
                <el-button
                  v-if="!isProductionLeader"
                  link
                  type="primary"
                  :data-team-leader-detail-event-id="String(row.id)"
                  @click="openDetail(submissionEvent(row))"
                >
                  {{ showPqcModuleTabs ? '工序详情' : '详情' }}
                </el-button>
                <el-tag v-if="!isProductionLeader && row.nonconformanceReviewPending" type="warning" size="small">
                  不合格评审中
                </el-tag>
                <el-button
                  v-if="!isProductionLeader && canReviewSubmission(row)"
                  link
                  type="success"
                  :data-team-leader-review-event-id="String(row.id)"
                  :data-pqc-leader-pqc-task-id="activeLeaderTab === 'PQC' ? String(row.pqcTaskId || '') : undefined"
                  :data-pqc-leader-submitted-event-ids="activeLeaderTab === 'PQC' ? formatSubmissionSourceEventIds(row) : undefined"
                  @click="openReview(submissionEvent(row))"
                >
                  复核
                </el-button>
                <el-button
                  v-if="activeLeaderTab !== 'PQC' && canCorrectSubmission(row)"
                  link
                  type="warning"
                  :data-team-leader-correction-event-id="String(row.id)"
                  @click="openCorrection(row)"
                >
                  修改
                </el-button>
                <el-button
                  v-if="canDeleteOrphanSubmission(row)"
                  v-hasPermi="['mes:pro-process-pool-team-leader:review']"
                  link
                  type="danger"
                  :disabled="deletingSubmissionId !== undefined"
                  :loading="deletingSubmissionId === row.id"
                  :data-team-leader-delete-event-id="String(row.id)"
                  @click="deleteOrphanSubmission(row)"
                >删除</el-button>
                <el-button
                  v-if="canOpenPqcSubmissionNonconformanceReview(row)"
                  v-hasPermi="['mes:pro-edhr-nonconformance-review:create']"
                  link
                  type="danger"
                  :data-pqc-submission-nonconformance-review-event-id="String(row.id)"
                  @click="openPqcSubmissionNonconformanceReview(submissionEvent(row))"
                >
                  不合格审查
                </el-button>
                <el-button
                  v-if="canApproveProductionSubmission(row)"
                  v-hasPermi="['mes:pro-process-pool-team-leader:review']"
                  link
                  type="success"
                  :data-production-report-approve-event-id="String(row.id)"
                  @click="openProductionApproval(row)"
                >
                  批准
                </el-button>
                <el-button
                  v-if="canRejectProductionSubmission(row)"
                  link
                  type="danger"
                  :data-production-report-reject-event-id="String(row.id)"
                  @click="openProductionReject(row)"
                >
                  驳回
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>

  <ContentWrap
    v-if="showPqcDetailModule"
    class="team-leader-workbench__pqc-module-card"
    data-pqc-leader-detail-tab
  >
    <el-tabs
      v-model="activePqcModuleTab"
      @update:model-value="rememberLeaderTab('inspectionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-pqc-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-pqc-leader-module-tab-personnel />
      <el-tab-pane label="PQC管理" name="management" data-pqc-leader-module-tab-management />
      <el-tab-pane label="详情" name="detail" data-pqc-leader-module-tab-detail />
      <el-tab-pane label="历史表单" name="history" data-pqc-leader-module-tab-history />
    </el-tabs>

    <div class="team-leader-workbench__pqc-detail">
      <aside class="team-leader-workbench__pqc-summary" aria-label="订单与工序信息">
        <el-button @click="backToPqcManagement">
          <Icon icon="ep:arrow-left" class="mr-5px" />
          返回PQC管理
        </el-button>
        <template v-if="detail">
          <PqcReviewOrderContext v-if="detail.pqcOrderContext" :order="detail.pqcOrderContext" />
          <el-descriptions :column="1" border data-team-leader-structured-detail>
            <el-descriptions-item label="工序">
              {{ detail.processName || detail.processCode || '--' }}
            </el-descriptions-item>
            <el-descriptions-item label="生产订单">
              <WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" />
            </el-descriptions-item>
            <el-descriptions-item
              v-if="isPqcSubmissionRow(detail)"
              label="生产数量"
              data-pqc-leader-detail-production-quantity
            >
              {{ pqcDetailProductionQuantity }}
            </el-descriptions-item>
            <el-descriptions-item
              v-if="isPqcSubmissionRow(detail) && !multiplePqcSubmissions"
              label="损耗数量"
              data-pqc-leader-detail-loss-quantity
            >
              {{ resolveSubmissionLossQuantity(detail) }}
            </el-descriptions-item>

            <el-descriptions-item v-if="multiplePqcSubmissions" label="本工序检验记录">
              {{ pqcDetailTasks.length }} 条，逐条复核状态见明细
            </el-descriptions-item>
            <el-descriptions-item v-else-if="detail.pqcResult || detail.pqcSummary" label="本条记录的检验结论">
              <el-tag :type="resolvePqcTagType(detail.pqcResult)" effect="plain">
                {{ formatPqcJudgement(detail.pqcSummary || detail.pqcResult) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item v-if="isPqcSubmissionRow(detail)" label="检验文件">
              <PqcInspectionFileLinks
                :files="detail.inspectionFiles"
                @preview="inspectionViewer?.openLeaderRegulation(String(detail.id), isPqcFormHistoryTab || handoffReadOnly, $event)"
              />
            </el-descriptions-item>
          </el-descriptions>
          <RouteSopPreviewDialog :key="String(detail.id)" ref="inspectionViewer" />
        </template>
      </aside>

      <section
        v-loading="detailLoading"
        class="team-leader-workbench__pqc-inspections"
        aria-label="生产全况与检验明细"
      >
        <el-empty v-if="!detail && !detailLoading" description="请先在 PQC管理 列表点击工序详情" />
        <template v-else-if="detail">
          <el-collapse v-if="detail.pqcOrderContext" :key="String(detail.id)" data-pqc-review-production>
            <el-collapse-item name="production" :title="`生产全况 · ${detail.pqcOrderContext.processes.length} 道工序及生产参数`">
              <PqcReviewProductionOverview :detail="detail.pqcOrderContext" />
            </el-collapse-item>
          </el-collapse>
          <PqcInspectionReviewTable
            :detail="detail"
            v-if="isPqcSubmissionRow(detail)"
            :readonly="isPqcFormHistoryTab || handoffReadOnly || detail.nonconformanceReviewPending === true"
            :disabled="reviewSubmitting"
            @reviewed="pqcDetailFullyReviewed = $event"
          >
            <template #signature="{ record }">
              <el-button
                v-if="canReviewSubmission(record)"
                v-hasPermi="['mes:pro-process-pool-team-leader:review']"
                type="primary"
                size="small"
                :disabled="reviewSubmitting"
                @click="openReview(record)"
              >电子签名</el-button>
            </template>
          </PqcInspectionReviewTable>
        </template>
      </section>
    </div>
  </ContentWrap>

  <ContentWrap
    v-if="showProductionActiveOrderModule"
    :class="{ 'team-leader-workbench__production-module-card': showProductionModuleTabs }"
    data-team-leader-active-order-config
    data-team-leader-active-order-pool-tab
  >
    <el-tabs
      v-if="showProductionModuleTabs && !handoffReadOnly"
      v-model="activeProductionModuleTab"
      @update:model-value="rememberLeaderTab('productionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-production-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-production-leader-module-tab-personnel />
      <el-tab-pane label="报工管理" name="report" data-production-leader-module-tab-report />
      <el-tab-pane
        label="报工历史"
        name="reportHistory"
        data-production-leader-module-tab-report-history
      />
      <el-tab-pane
        v-if="internalReporting"
        label="内部计件报工"
        name="internalReports"
        data-production-leader-module-tab-internal-reports
      />
      <el-tab-pane
        label="活跃订单池"
        name="activeOrder"
        data-production-leader-module-tab-active-order
      />
    </el-tabs>

    <el-alert
      v-if="activeOrderTestResetReceipt"
      :type="activeOrderTestResetReceipt.state === 'success' ? 'success' : 'warning'"
      :closable="false"
      :title="activeOrderTestResetReceipt.message"
      data-team-leader-test-reset-result
      :data-result-state="activeOrderTestResetReceipt.state"
    />
    <el-alert
      v-if="activeOrderTestDataReceipt"
      :type="activeOrderTestDataReceipt.warning ? 'warning' : activeOrderTestDataReceipt.success ? 'success' : 'error'"
      :closable="false"
      :title="activeOrderTestDataReceipt.message"
      data-team-leader-test-data-result
    />
    <el-alert
      v-if="releaseApplicationErrorMessage"
      class="mb-12px"
      :title="releaseApplicationErrorMessage"
      type="warning"
      :closable="true"
      show-icon
      data-team-leader-active-order-release-error
      @close="releaseApplicationErrorMessage = ''"
    >
      <span v-if="releaseApplicationErrorOrder">订单号：{{ releaseApplicationErrorOrder.workOrderCode }}</span>
    </el-alert>
    <UnifiedListTemplate
      table-key="mes.processPool.teamLeader.activeOrders"
      :query-model="activeOrderQuery"
      :filter-definitions="activeOrderFilterDefinitions"
      :quick-filter-state="activeOrderQuickFilterState"
      :operator-options="activeOrderOperatorOptions"
      :columns="activeOrderColumnControl.columns.value"
      :column-saving="activeOrderColumnControl.saving.value || activeOrderColumnControl.loading.value"
      reorderable-columns
      @column-change="activeOrderColumnControl.saveConfig"
      :show-quick-filter="false"
      single-line-toolbar
      :total="activeOrderTotal"
      v-model:page="activeOrderQuery.pageNo"
      v-model:limit="activeOrderQuery.pageSize"
      :list-rows="activeOrderOptions"
      :load-filter-rows="loadActiveOrderFilterRows"
      @column-filter-reset="handleRefreshActiveOrders"
      @pagination="handleRefreshActiveOrders"
      :column-filter-definitions="listColumnFilterDefinitions5"
    >
      <template #actions v-if="!handoffReadOnly">
        <el-button class="app-test-button"
          v-if="testModeEnabled"
          v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
          type="warning"
          :loading="activeOrderTestResetSubmitting && !activeOrderTestDataSubmitting"
          :disabled="activeOrderTestResetBlocked"
          title="清理指定测试订单的本轮测试数据，按芋道源码重建领料单、补料单和生产用料清单，再重新加入活跃订单"
          data-team-leader-reset-fixed-active-order
          @click="handleResetFixedSimulationActiveOrder"
        >
          <Icon icon="ep:refresh-right" class="mr-5px" />
          重置测试订单
        </el-button>
        <el-button class="app-test-button"
          v-if="testModeEnabled"
          v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
          type="warning"
          :loading="activeOrderTestDataSubmitting && activeOrderTestDataSet === 1"
          :disabled="activeOrderTestResetBlocked"
          title="补齐第一套订单及本套生产用料清单，领补料关联本套清单；已投产旧关联保留并提示；移除旧工具复制的模拟补料"
          data-team-leader-prepare-fixed-test-data
          @click="handlePrepareFixedTestOrderData(1)"
        >
          <Icon icon="ep:document-add" class="mr-5px" />
          数据
        </el-button>
        <el-button class="app-test-button"
          v-if="testModeEnabled"
          v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
          type="warning"
          :loading="activeOrderTestDataSubmitting && activeOrderTestDataSet === 2"
          :disabled="activeOrderTestResetBlocked"
          title="补齐第二套独立订单及本套生产用料清单，与第一套清单不同；已投产旧关联保留并提示"
          data-team-leader-prepare-second-test-data
          @click="handlePrepareFixedTestOrderData(2)"
        >
          <Icon icon="ep:document-add" class="mr-5px" />
          数据2
        </el-button>
        <el-button
          v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
          type="primary"
          :disabled="activeOrderTestResetSubmitting"
          data-team-leader-open-active-order-dialog
          @click="openActiveOrderDialog"
        >
          <Icon icon="ep:plus" class="mr-5px" />
          新增
        </el-button>
        <el-button class="app-test-button"
          v-if="testModeEnabled && (isProductionLeader)"
          v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
          type="danger"
          plain
          :loading="teamLeaderDataCleanupSubmitting"
          :disabled="maintenanceSubmitting || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined"
          data-team-leader-data-cleanup
          @click="handleTeamLeaderDataCleanup"
        >
          一键清理生产数据
        </el-button>
        <el-button
          :loading="activeOrderLoading"
          data-team-leader-refresh-active-orders
          @click="handleRefreshActiveOrders"
        >
          <Icon icon="ep:refresh" class="mr-5px" />
          刷新
        </el-button>
      </template>
      <template #table="{ resolveRows }">
        <el-table
          v-loading="activeOrderLoading"
          :data="resolveRows(activeOrderOptions)"
          :default-sort="activeOrderSort"
          @sort-change="changeActiveOrderSort"
          row-key="id"
          border
          stripe
          :show-overflow-tooltip="true"
          @header-dragend="activeOrderColumnControl.handleHeaderDragend"
          data-user-table-column-explicit
          data-team-leader-active-order-list
          data-user-table-key="mes.pro.processPool.teamLeader.activeOrders"
        >
          <el-table-column type="expand" width="52">
            <template #default="{ row }">
              <ActiveOrderProcessProgress :order="row" />
            </template>
          </el-table-column>
          <template v-for="column in activeOrderColumnControl.visibleColumns.value" :key="column.key">
            <el-table-column v-if="column.key === 'workOrderCode'" :width="column.width" label="生产订单号" prop="workOrderCode" sortable="custom" min-width="200">
              <template #default="{ row }">
                <div class="team-leader-workbench__active-order-code-cell">
                  <span
                    data-team-leader-active-order-work-order-code
                    :title="[row.workOrderCode, isActiveOrderFrozen(row) ? '该订单已冻结' : undefined, row.abnormal ? row.abnormalReason : undefined].filter(Boolean).join('\n')"
                    :class="{ 'team-leader-workbench__abnormal-work-order-id': row.abnormal || isActiveOrderFrozen(row) }"
                  >
                    <el-link v-if="checkPermi(['mes:pro-process-pool-team-leader:query'])" type="primary" :style="row.abnormal || isActiveOrderFrozen(row) ? { color: 'inherit' } : undefined" @click.stop="activeOrderWorkOrderDialogRef?.open(row.id)">{{ row.workOrderCode }}</el-link><span v-else>{{ row.workOrderCode }}</span>
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'batchCode'" :width="column.width" label="批次号" prop="batchCode" sortable="custom" min-width="180">
              <template #default="{ row }">
                <ProductionBatchCodeLink v-if="row.batchCode?.trim()" :code="row.batchCode" />
                <el-text v-else type="danger">{{ missingProductionBatchHint }}</el-text>
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'productName'" :width="column.width" label="产品名称" prop="productName" sortable="custom" min-width="200" />
            <el-table-column v-if="column.key === 'routeName'" :width="column.width" label="路线名称" prop="routeName" sortable="custom" min-width="200" />
            <el-table-column v-if="column.key === 'erpFixedQuantitySnapshot'" prop="erpFixedQuantitySnapshot" :width="column.width" label="订单数量" min-width="130">
              <template #default="{ row }">
                {{ formatActiveOrderErpQuantity(row.erpFixedQuantitySnapshot, true) }}
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'productionProgressPercent'" :width="column.width" label="生产进度" prop="productionProgressPercent" min-width="200">
              <template #default="{ row }">
                <span data-team-leader-active-order-production-progress>
                  {{ formatAvailableActiveOrderProgressPercent(row.productionProgressPercent) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'inspectionProgressPercent'" :width="column.width" label="检验进度" prop="inspectionProgressPercent" min-width="120">
              <template #default="{ row }">
                <span data-team-leader-active-order-inspection-progress>
                  {{ formatAvailableActiveOrderProgressPercent(row.inspectionProgressPercent) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'releaseApplicationStatus'" :width="column.width" label="放行申请" prop="releaseApplicationStatus" min-width="150">
              <template #default="{ row }">
                <el-tag
                  :type="formatActiveOrderReleaseStatusTag(row.releaseApplicationStatus, row.pendingNonconformanceReviews)"
                  effect="plain"
                  :title="row.releaseSourceSnapshotHash || undefined"
                  data-team-leader-active-order-release-status
                >
                  {{ formatActiveOrderReleaseStatus(row.releaseApplicationStatus, row.pendingNonconformanceReviews) }}
                </el-tag>
                <el-button v-if="!handoffReadOnly && row.releaseCorrectionReceivable && row.releaseApplicationId" link type="primary"
                  v-hasPermi="['mes:pro-process-pool-team-leader:maintain']" :disabled="row.readBlocked || receivingPqcCorrection"
                  data-pqc-correction-receive @click="receivePqcCorrection(row.releaseApplicationId)">接收补正任务</el-button>
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'pendingNonconformanceReviews'" :width="column.width" label="不合格评审责任人" prop="pendingNonconformanceReviews" min-width="240">
              <template #default="{ row }">
                <span v-if="row.readBlocked">未知</span>
                <template v-else-if="row.pendingNonconformanceReviews?.length">
                  <div v-for="review in row.pendingNonconformanceReviews" :key="review.reviewId" data-active-order-ncr-responsibility>
                    {{ review.reviewCode }} · {{ review.qaReviewerUserId == null ? '未指派' : review.qaReviewerName }}
                  </div>
                </template>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column v-if="column.key === 'joinedAt'" prop="joinedAt" :width="column.width" label="加入时间" min-width="170">
              <template #default="{ row }">{{ formatDateTime(row.joinedAt) }}</template>
            </el-table-column>
          </template>
          <el-table-column label="操作" width="280" fixed="right">
            <template #default="{ row }">
              <div v-if="row.readBlocked" data-active-order-read-error>
                订单数据异常<span v-if="row.readBlockReason">：{{ row.readBlockReason }}</span>
              </div>
              <el-button
                link
                type="primary"
                :disabled="row.readBlocked"
                data-team-leader-active-order-detail
                @click="openActiveOrderSubmissionDetail(row)"
              >
                详情
              </el-button>
              <el-button
                v-if="!handoffReadOnly"
                v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
                link
                type="primary"
                :disabled="!!updateBlockedReason(row)"
                :title="updateBlockedReason(row)"
                data-team-leader-active-order-update
                @click="updateTarget = row"
              >
                更新
              </el-button>
              <el-button
                v-if="canDisposeAbnormal(row)"
                link
                type="warning"
                data-team-leader-close-active-order-abnormal
                :disabled="abnormalSubmitting || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined"
                @click="openAbnormalDisposition(row)"
              >
                处置异常
              </el-button>
              <el-button
                v-else-if="!handoffReadOnly"
                link
                type="warning"
                :disabled="isActiveOrderNcrClosed(row) || row.abnormal || row.readBlocked || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined"
                :loading="abnormalSubmitting && abnormalForm.activeOrderId === row.id"
                :title="
                  isActiveOrderNcrClosed(row) ? '该生产周期已由QA处置结束，仅可查看' : row.abnormal ? row.abnormalReason || '该订单已报异常' : '针对该活跃订单报异常'
                "
                data-team-leader-report-active-order-abnormal
                @click="openAbnormalDialog(row)"
              >
                异常
              </el-button>
              <el-button
                v-if="canWithdrawActiveOrderRelease(row)"
                v-hasPermi="['mes:pro-process-pool-team-leader:release-apply']"
                link
                type="warning"
                :disabled="isActiveOrderReleaseApplicationLocked(row.id) || releaseApplicationSubmittingId !== undefined
                  || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined"
                :loading="releaseApplicationSubmittingId === row.id"
                data-team-leader-active-order-release-withdraw
                @click="withdrawActiveOrderRelease(row)"
              >
                撤销完工
              </el-button>
              <el-button
                link
                type="primary"
                :disabled="
                  !canApplyActiveOrderRelease(row) || isActiveOrderReleaseApplicationLocked(row.id)
                    || releaseApplicationSubmittingId !== undefined
                    || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined
                "
                :loading="releaseApplicationSubmittingId === row.id"
                :title="resolveActiveOrderReleaseApplyDisabledReason(row)"
                v-else-if="!handoffReadOnly"
                v-hasPermi="['mes:pro-process-pool-team-leader:release-apply']"
                data-team-leader-active-order-release-apply
                @click="submitActiveOrderReleaseApplication(row)"
              >
                完工
              </el-button>
              <el-dropdown
                trigger="click"
                v-if="!handoffReadOnly"
                class="team-leader-workbench__active-order-test-menu"
              >
                <el-button
                  link
                  type="primary"
                  :loading="activeOrderSimulationSubmittingId === row.id || releaseApplicationSubmittingId === row.id"
                  :disabled="isActiveOrderNcrClosed(row) || maintenanceSubmitting || activeOrderRebuildSubmittingId !== undefined || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined"
                  aria-label="更多操作"
                  title="更多操作"
                  data-team-leader-active-order-test-menu
                >
                  <Icon icon="ep:more-filled" />
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item
                      v-if="activeLeaderTab === 'PRODUCTION' && checkPermi(['mes:pro-process-pool-team-leader:deviation-create'])"
                      :disabled="!isOwnedActiveOrder(row) || maintenanceSubmitting || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined || activeOrderRebuildSubmittingId !== undefined"
                      :title="ownerOnlyActionReason(row)"
                      data-team-leader-active-order-deviation
                      @click="activeOrderDeviationTarget = row"
                    >
                      偏差
                    </el-dropdown-item>
                    <el-dropdown-item
                      v-if="activeLeaderTab === 'PRODUCTION' && checkPermi(['mes:pro-process-pool-team-leader:maintain'])"
                      :disabled="
                        !isOwnedActiveOrder(row) || row.businessStatus !== 'ACTIVE' || row.temporaryFrozen ||
                        maintenanceSubmitting || activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderVersionUpgradeSubmittingId !== undefined || activeOrderTestResetSubmitting ||
                        activeOrderSimulationSubmittingId !== undefined
                      "
                      :title="ownerOnlyActionReason(row)"
                      data-team-leader-recalculate-output-rules
                      @click="handleRecalculateOutputRules(row)"
                    >
                      重算产出进度
                    </el-dropdown-item>
                    <el-dropdown-item
                      :disabled="
                        !isOwnedActiveOrder(row) ||
                        maintenanceSubmitting ||
                        activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined
                      "
                      :title="ownerOnlyActionReason(row)"
                      data-team-leader-remove-active-order
                      @click="handleRemoveActiveOrder(row)"
                    >
                      <Icon v-if="maintenanceSubmitting" icon="ep:loading" class="is-loading" />
                      移除
                    </el-dropdown-item>
                    <el-dropdown-item class="app-test-button"
          v-if="testModeEnabled"
                      :disabled="
                        !isOwnedActiveOrder(row) ||
                        maintenanceSubmitting ||
                        activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined
                      "
                      :title="ownerOnlyActionReason(row)"
                      data-team-leader-copy-latest-simulation-order
                      @click="handleCopyLatestSimulationActiveOrder(row)"
                    >
                      <Icon icon="ep:document-copy" />
                      复制测试单
                    </el-dropdown-item>
                    <el-dropdown-item class="app-test-button"
                      v-if="testModeEnabled && (row.simulated && row.simulationStage === 'LATEST_VERSION_COPY')"
                      :disabled="
                        !isOwnedActiveOrder(row) ||
                        maintenanceSubmitting ||
                        activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined
                      "
                      :title="ownerOnlyActionReason(row)"
                      data-team-leader-cleanup-latest-simulation-order
                      @click="handleCleanupLatestSimulationActiveOrder(row)"
                    >
                      清理测试单
                    </el-dropdown-item>
                    <el-dropdown-item class="app-test-button"
          v-if="testModeEnabled"
                      :disabled="
                        maintenanceSubmitting ||
                        activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined
                      "
                      data-team-leader-simulate-active-order-stage1-p1
                      @click="handleSimulateStage1(row)"
                    >
                      <Icon icon="ep:refresh" />
                      P1双100
                    </el-dropdown-item>
                    <el-dropdown-item class="app-test-button"
          v-if="testModeEnabled"
                      :disabled="
                        maintenanceSubmitting ||
                        activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined ||
                        !canGenerateStage1Forms(row)
                      "
                      :title="resolveStage1GenerateFormDisabledReason(row)"
                      data-team-leader-generate-active-order-stage1-p2
                      @click="handleGenerateStage1Forms(row)"
                    >
                      <Icon icon="ep:document" />
                      P2生成
                    </el-dropdown-item>
                    <el-dropdown-item class="app-test-button"
                      v-if="testModeEnabled && checkPermi(['mes:pro-process-pool-team-leader:release-apply'])"
                      :disabled="maintenanceSubmitting || activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined || releaseApplicationSubmittingId !== undefined || !canApplyActiveOrderRelease(row)"
                      title="将P2生成的记录推送给PQC生产放行"
                      data-team-leader-push-pqc-stage3
                      @click="handlePushGeneratedPqcRelease(row)"
                    >
                      <Icon icon="ep:promotion" />
                      P3推送放行
                    </el-dropdown-item>
                    <el-dropdown-item class="app-test-button"
          v-if="testModeEnabled"
                      :disabled="
                        maintenanceSubmitting ||
                        activeOrderRebuildSubmittingId !== undefined ||
                        activeOrderTestResetSubmitting || activeOrderSimulationSubmittingId !== undefined
                      "
                      data-team-leader-simulate-active-order-stage2-5
                      title="模拟完工并打开真实批次执行详情"
                      @click="handleSimulateStage2_5(row)"
                    >
                      <Icon icon="ep:finished" />
                      模拟完工
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
    <el-alert
      v-if="releaseApplicationUncertainMessage"
      class="mt-12px"
      :title="releaseApplicationUncertainMessage"
      type="error"
      :closable="false"
      show-icon
      data-team-leader-active-order-release-uncertain
    />

    <el-dialog
      v-model="activeOrderAddDialogVisible"
      data-team-leader-active-order-add-dialog
      title="新增活跃订单"
      width="560px"
      :close-on-click-modal="!maintenanceSubmitting && !activeOrderErpSyncing"
      :close-on-press-escape="!maintenanceSubmitting && !activeOrderErpSyncing"
      :show-close="!maintenanceSubmitting && !activeOrderErpSyncing"
      @closed="resetActiveOrderForm"
    >
      <el-form :model="activeOrderForm" label-width="110px">
        <el-form-item label="订单号/产品" data-team-leader-active-order-work-order-code>
          <el-select
            v-model="activeOrderForm.workOrderId"
            filterable
            remote
            clearable
            reserve-keyword
            data-team-leader-active-order-candidate-select
            :teleported="false"
            :remote-method="searchActiveOrderCandidates"
            :loading="activeOrderCandidateLoading"
            :disabled="activeOrderErpSyncing || maintenanceSubmitting"
            placeholder="请输入订单号、产品编码或产品名称"
            class="team-leader-workbench__full-control"
            popper-class="team-leader-workbench__active-order-candidate-popper"
            :popper-options="{
              strategy: 'fixed',
              modifiers: [{ name: 'preventOverflow', options: { padding: 16, tether: false } }]
            }"
            @change="handleActiveOrderCandidateChange"
            @clear="handleActiveOrderCandidateClear"
          >
            <el-option
              v-for="candidate in activeOrderCandidateOptions"
              :key="candidate.workOrderId"
              :label="candidate.workOrderCode"
              :value="candidate.workOrderId"
              :disabled="!candidate.eligible"
            >
              <div
                class="team-leader-workbench__active-order-candidate"
                :class="{ 'is-eligible': candidate.eligible, 'is-blocked': !candidate.eligible }"
                data-team-leader-active-order-candidate-option
                :data-team-leader-active-order-candidate-code="candidate.workOrderCode"
                :data-team-leader-active-order-candidate-state="candidate.candidateState"
              >
                <span class="team-leader-workbench__active-order-candidate-code">
                  {{ candidate.workOrderCode }}
                </span>
                <span
                  class="team-leader-workbench__active-order-candidate-project"
                  :title="candidate.projectCode"
                >
                  {{ candidate.projectCode || '未提供项目代码' }}
                </span>
                <span
                  class="team-leader-workbench__active-order-candidate-product"
                  :title="candidate.productName"
                >
                  {{ candidate.productName || '未提供产品名称' }}
                </span>
                <span
                  v-if="candidate.candidateState === 'REUSABLE'"
                  class="team-leader-workbench__active-order-candidate-badge"
                >
                  可复用
                </span>
                <span
                  v-else-if="candidate.candidateState === 'RECOVERABLE'"
                  class="team-leader-workbench__active-order-candidate-badge"
                >
                  可恢复
                </span>
                <span
                  v-else-if="candidate.eligible"
                  class="team-leader-workbench__active-order-candidate-badge"
                >
                  符合要求
                </span>
                <el-tooltip
                  v-else
                  :content="candidate.ineligibleReason || '暂不符合'"
                  placement="top"
                  :show-after="200"
                >
                  <span
                    tabindex="0"
                    :aria-label="candidate.ineligibleReason || '暂不符合'"
                    data-team-leader-active-order-blocked-reason
                    class="team-leader-workbench__active-order-candidate-reason"
                  >
                    {{ candidate.ineligibleReason || '暂不符合' }}
                  </span>
                </el-tooltip>
              </div>
            </el-option>
          </el-select>
          <div
            v-if="activeOrderCandidateError"
            class="team-leader-workbench__form-error"
            data-team-leader-active-order-candidate-error
          >
            {{ activeOrderCandidateError }}
          </div>
        </el-form-item>
        <el-form-item
          v-for="group in activeOrderSelectedCandidate?.materialChoices"
          :key="group.key"
          label="任选物料"
          required
        >
          <span>{{ group.label }}</span>
          <el-select
            v-model="activeOrderMaterialSelections[group.key]"
            :aria-label="group.label"
            placeholder="请选择一种物料，加入后锁定"
            :disabled="maintenanceSubmitting"
          >
            <el-option v-for="(label, id) in group.options" :key="id" :label="label" :value="String(id)" />
          </el-select>
        </el-form-item>
        <el-form-item label="生产订单号">
          <el-input
            v-model="activeOrderErpCode"
            data-team-leader-active-order-erp-code
            placeholder="本地未找到时，请输入完整生产订单号"
            maxlength="100"
            :disabled="activeOrderErpSyncing || maintenanceSubmitting"
            @keyup.enter="syncActiveOrderFromErp"
          />
          <el-button
            v-hasPermi="['mes:pro-process-pool-team-leader:maintain']"
            class="mt-2"
            data-team-leader-active-order-erp-sync
            :loading="activeOrderErpSyncing"
            :disabled="maintenanceSubmitting || !activeOrderErpCode.trim()"
            @click="syncActiveOrderFromErp"
          >
            获取订单
          </el-button>
          <Tooltip message="获取后，请在生产订单列表核对工艺路线，再从上方下拉框选择订单并加入活跃订单。" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="maintenanceSubmitting || activeOrderErpSyncing" @click="activeOrderAddDialogVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="maintenanceSubmitting"
          :disabled="activeOrderErpSyncing || activeOrderCandidateLoading || !activeOrderSelectedCandidate"
          data-team-leader-active-order-add-submit
          @click="submitAddActiveOrder"
        >
          {{ activeOrderSubmitLabel }}
        </el-button>
      </template>
    </el-dialog>

    <ElectronicSignatureDialog
      :model-value="!!disposition"
      title="处置工单异常"
      width="540px"
      :close-on-click-modal="false"
      :close-on-press-escape="!abnormalSubmitting"
      :show-close="!abnormalSubmitting"
      @close="resetDisposition"
      v-model:credential="closeCredential"
      :signature="closeFields"
      :confirm-action="submitDisposition"
      :loading="abnormalSubmitting"
      :blocked="!closeRemark.trim() || !closeCredential.trim()"
    >
      <template v-if="disposition">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="生产订单">{{ disposition.workOrderCode }}</el-descriptions-item>
          <el-descriptions-item label="批次号">{{ disposition.batchCode }}</el-descriptions-item>
          <el-descriptions-item label="异常编号">{{ disposition.abnormalId }}</el-descriptions-item>
          <el-descriptions-item label="上报时间">{{ formatDateTime(disposition.reportedAt) }}</el-descriptions-item>
          <el-descriptions-item label="异常原因">{{ disposition.abnormalDescription }}</el-descriptions-item>
        </el-descriptions>
        <el-alert type="warning" :closable="false" title="签名后仅解除本条工单异常。检验、复核及放行条件仍须满足。" />
        <el-form label-position="top">
          <el-form-item label="处置结论" required>
            <el-input v-model="closeRemark" type="textarea" :rows="3" maxlength="1000" show-word-limit :disabled="abnormalSubmitting" />
          </el-form-item>
        </el-form>
      </template>
      <template #footer="{ confirm }">
        <el-button :disabled="abnormalSubmitting" @click="resetDisposition">取消</el-button>
        <el-button type="warning" :disabled="!closeRemark.trim() || !closeCredential.trim()" :loading="abnormalSubmitting" @click="confirm">
          签名并解除异常
        </el-button>
      </template>
    </ElectronicSignatureDialog>

    <el-dialog
      v-model="abnormalDialogVisible"
      data-team-leader-abnormal-report-dialog
      title="报异常"
      width="520px"
      :close-on-click-modal="!abnormalSubmitting"
      @closed="resetAbnormalForm"
    >
      <el-form
        ref="abnormalFormRef"
        :model="abnormalForm"
        :rules="abnormalRules"
        label-width="100px"
      >
        <el-form-item label="订单号">
          <span>{{ abnormalForm.workOrderCode }}</span>
        </el-form-item>
        <el-form-item v-if="abnormalForm.batchCode" label="批次号">
          <span>{{ abnormalForm.batchCode }}</span>
        </el-form-item>
        <el-form-item label="异常原因" prop="abnormalDescription">
          <el-input
            v-model="abnormalForm.abnormalDescription"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请输入异常原因"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="abnormalSubmitting" @click="abnormalDialogVisible = false">
          取消
        </el-button>
        <el-button type="warning" :loading="abnormalSubmitting" @click="submitAbnormal">
          确认报异常
        </el-button>
      </template>
    </el-dialog>
  </ContentWrap>

  <ContentWrap
    v-if="showLegacyDailyCloseDashboardModule && !handoffReadOnly"
    :class="{
      'team-leader-workbench__pqc-module-card': showPqcModuleTabs,
      'team-leader-workbench__production-module-card': showProductionModuleTabs
    }"
    data-role-matrix-daily-close
  >
    <el-tabs
      v-if="showProductionModuleTabs && !handoffReadOnly"
      v-model="activeProductionModuleTab"
      @update:model-value="rememberLeaderTab('productionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-production-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-production-leader-module-tab-personnel />
      <el-tab-pane label="报工管理" name="report" data-production-leader-module-tab-report />
      <el-tab-pane
        label="报工历史"
        name="reportHistory"
        data-production-leader-module-tab-report-history
      />
      <el-tab-pane
        v-if="internalReporting"
        label="内部计件报工"
        name="internalReports"
        data-production-leader-module-tab-internal-reports
      />
      <el-tab-pane
        label="活跃订单池"
        name="activeOrder"
        data-production-leader-module-tab-active-order
      />
    </el-tabs>
    <el-tabs
      v-if="showPqcModuleTabs && !handoffReadOnly"
      v-model="activePqcModuleTab"
      @update:model-value="rememberLeaderTab('inspectionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-pqc-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-pqc-leader-module-tab-personnel />
      <el-tab-pane label="PQC管理" name="management" data-pqc-leader-module-tab-management />
      <el-tab-pane label="详情" name="detail" data-pqc-leader-module-tab-detail />
      <el-tab-pane label="历史表单" name="history" data-pqc-leader-module-tab-history />
    </el-tabs>
    <div v-if="!showPqcModuleTabs" class="team-leader-workbench__section-head">
      <div>
        <div class="team-leader-workbench__section-title">日结待处理看板</div>
      </div>
      <el-tag :type="dailyCloseStatusType" effect="dark" data-role-matrix-daily-close-status>
        {{ dailyCloseStatusText }}
      </el-tag>
    </div>
    <div class="team-leader-workbench__daily-close-grid" data-role-matrix-daily-close-summary>
      <el-card
        v-for="item in dailyCloseSummaryCards"
        :key="item.key"
        shadow="never"
        class="team-leader-workbench__daily-close-card"
        :data-role-matrix-daily-close-card="item.key"
      >
        <div class="team-leader-workbench__daily-close-label">{{ item.label }}</div>
        <div class="team-leader-workbench__daily-close-value">{{ item.value }}</div>
        <div class="team-leader-workbench__daily-close-hint">{{ item.hint }}</div>
      </el-card>
    </div>
    <el-alert
      v-if="loadError"
      :title="`日结阻塞：${loadError}`"
      type="error"
      :closable="false"
      show-icon
    />
    <el-alert
      v-else-if="dailyCloseOpenItemCount > 0"
      :title="`日结前仍有 ${dailyCloseOpenItemCount} 项待处理，请先完成复核或异常闭环。`"
      type="warning"
      :closable="false"
      show-icon
    />
    <el-alert
      v-else
      title="当前筛选范围没有未关闭项，可进入后续日结核对。"
      type="success"
      :closable="false"
      show-icon
    />
  </ContentWrap>

  <ContentWrap
    v-if="showProductionProcessConfigModule && !handoffReadOnly"
    :class="{ 'team-leader-workbench__production-module-card': showProductionModuleTabs }"
    data-team-leader-process-config-tab
  >
    <el-tabs
      v-if="showProductionModuleTabs && !handoffReadOnly"
      v-model="activeProductionModuleTab"
      @update:model-value="rememberLeaderTab('productionTab', $event)"
      class="team-leader-workbench__module-tabs team-leader-workbench__module-tabs--flat"
      data-production-leader-module-tabs
    >
      <el-tab-pane label="人员管理" name="personnel" data-production-leader-module-tab-personnel />
      <el-tab-pane label="报工管理" name="report" data-production-leader-module-tab-report />
      <el-tab-pane
        label="报工历史"
        name="reportHistory"
        data-production-leader-module-tab-report-history
      />
      <el-tab-pane
        v-if="internalReporting"
        label="内部计件报工"
        name="internalReports"
        data-production-leader-module-tab-internal-reports
      />
      <el-tab-pane
        label="活跃订单池"
        name="activeOrder"
        data-production-leader-module-tab-active-order
      />
    </el-tabs>
    <div
      class="team-leader-workbench__section-head team-leader-workbench__process-config-filter-head"
    >
      <TableMultiFilter
        class="team-leader-workbench__process-config-filter"
        table-key="mes.processPool.teamLeader.processConfig"
        :filter-definitions="processConfigFilterDefinitions"
        :state="processConfigFilterState"
        :show-operators="false"
        @update:state="updateProcessConfigFilterState"
        @query="applyProcessConfigFilter"
        @reset="resetProcessConfigFilter"
        @remove="removeProcessConfigFilterCondition"
      />
      <el-button
        type="primary"
        :loading="processConfigLoading"
        data-team-leader-process-config-create-entry
        @click="openCreateProcessConfigDataDialog"
      >
        新增
      </el-button>
    </div>
    <el-table
      v-loading="processConfigLoading"
      :data="processConfigDisplayRows"
      :row-key="(row) => String(row.routeProcessId)"
      border
      stripe
      data-team-leader-process-config-table
    >
      <el-table-column label="工艺路线" min-width="180">
        <template #default="{ row }">
          {{ row.routeName || row.routeCode || row.routeId || '--' }}
        </template>
      </el-table-column>
      <el-table-column label="工序" min-width="180">
        <template #default="{ row }">
          <span data-team-leader-process-config-row-key>
            {{ formatProcessConfigProcess(row) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="允许超量比例" width="180">
        <template #default="{ row }">
          <div class="team-leader-workbench__overage-limit" data-team-leader-process-config-overage-limit>
            <el-input-number
              v-model="row.overagePercent"
              :min="0"
              :max="100"
              :precision="2"
              :step="1"
              controls-position="right"
              @change="saveProcessConfigOverageLimit(row)"
            />
            <span>%</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="损耗原因" min-width="260">
        <template #default="{ row }">
          <div
            class="team-leader-workbench__loss-reasons"
            data-team-leader-process-config-loss-reasons
          >
            <el-tag
              v-for="reason in row.lossReasons"
              :key="reason.id"
              :type="reason.enabled ? 'success' : 'info'"
              effect="plain"
            >
              {{ reason.reasonName }}{{ reason.enabled ? '' : '（停用）' }}
            </el-tag>
            <span v-if="!row.lossReasons?.length" class="team-leader-workbench__hint"
              >暂无损耗原因</span
            >
          </div>
        </template>
      </el-table-column>
      <el-table-column label="映射设备" min-width="280">
        <template #default="{ row }">
          <div
            class="team-leader-workbench__process-config-devices"
            data-team-leader-process-config-devices
          >
            <el-tag
              v-for="device in row.devices"
              :key="device.deviceId"
              type="success"
              effect="plain"
            >
              {{ formatProcessConfigDevice(device) }}
            </el-tag>
            <span v-if="!row.devices?.length" class="team-leader-workbench__hint">未映射设备</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="设备参数标准" min-width="360">
        <template #default="{ row }">
          <div
            class="team-leader-workbench__process-config-parameters"
            data-team-leader-process-config-parameters
          >
            <template v-for="device in row.devices" :key="`params-${device.deviceId}`">
              <div
                v-for="parameter in device.parameters"
                :key="`${device.deviceId}-${parameter.parameterCode}`"
                class="team-leader-workbench__process-config-parameter"
              >
                <span class="team-leader-workbench__process-config-parameter-name">
                  {{ parameter.parameterName || parameter.parameterCode }}
                </span>
                <span data-team-leader-process-config-standard-text>
                  {{ parameter.standardText }}
                </span>
                <template v-if="isProcessConfigNumericParameter(parameter)">
                  <span>平均 {{ formatProcessConfigAverage(parameter) }}</span>
                  <span>样本 {{ parameter.sampleCount ?? 0 }}</span>
                  <span>{{ formatProcessConfigStatisticsWindow(parameter) }}</span>
                </template>
                <template v-else-if="parameter.valueType === 'SELECT'">
                  <span>默认 {{ parameter.defaultText || '--' }}</span>
                  <span>选项 {{ formatProcessConfigOptionValues(parameter) }}</span>
                </template>
                <template v-else-if="parameter.valueType === 'BOOLEAN'">
                  <span>默认 {{ formatProcessConfigBooleanDefault(parameter) }}</span>
                </template>
              </div>
            </template>
            <span v-if="!hasProcessConfigParameters(row)" class="team-leader-workbench__hint">
              暂无参数标准
            </span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作面板" width="360" fixed="right">
        <template #default="{ row }">
          <div class="team-leader-workbench__process-config-actions">
            <el-button
              link
              type="primary"
              data-team-leader-process-config-manage-loss
              :data-route-process-id="row.routeProcessId"
              @click="openLossReasonMaintenanceDialog(row)"
            >
              损耗
            </el-button>
            <el-button
              link
              type="primary"
              data-team-leader-process-config-bind-device
              @click="openProcessConfigDeviceDialog(row)"
            >
              映射设备
            </el-button>
            <el-button
              v-for="device in row.devices"
              :key="`parameter-${device.deviceId}`"
              link
              type="primary"
              data-team-leader-process-config-edit-parameter
              @click="openProcessConfigParameterMaintenance(row, device)"
            >
              {{ resolveCleaningWashProcessConfig(row, device)?.buttonLabel || '参数标准' }}
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="processConfigCreateDialogVisible"
      title="新增工序配置数据"
      width="560px"
      destroy-on-close
      data-team-leader-process-config-create-dialog
    >
      <el-form :model="processConfigCreateForm" label-width="108px">
        <el-form-item label="路线工序" required>
          <el-select
            v-model="processConfigCreateForm.routeProcessId"
            filterable
            placeholder="请选择路线工序"
            data-team-leader-process-config-create-process
            @change="handleProcessConfigCreateRouteChange"
          >
            <el-option
              v-for="row in processConfigRows"
              :key="row.routeProcessId"
              :label="formatProcessConfigCreateProcessOption(row)"
              :value="row.routeProcessId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="新增类型" required>
          <el-radio-group
            v-model="processConfigCreateForm.createType"
            data-team-leader-process-config-create-type
            @change="handleProcessConfigCreateTypeChange"
          >
            <el-radio-button label="DEVICE_BINDING">设备映射</el-radio-button>
            <el-radio-button label="PARAMETER_RULE">设备参数标准</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item
          v-if="processConfigCreateForm.createType === 'PARAMETER_RULE'"
          label="设备"
          required
        >
          <el-select
            v-model="processConfigCreateForm.deviceId"
            filterable
            placeholder="请选择当前工序已映射设备"
            data-team-leader-process-config-create-device
          >
            <el-option
              v-for="device in processConfigCreateDeviceOptions"
              :key="device.deviceId"
              :label="formatProcessConfigDevice(device)"
              :value="device.deviceId"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="processConfigCreateDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmCreateProcessConfigData"> 下一步 </el-button>
      </template>
    </el-dialog>
  </ContentWrap>
  <ContentWrap
    v-if="showProductionConfigModule && !handoffReadOnly"
    data-team-leader-config-center
  >
    <div class="team-leader-workbench__section-head">
      <div>
        <div class="team-leader-workbench__section-title">
          班组配置中心
          <Tooltip message="关联设备台账时，请使用相同的设备编号。启用设备后，可在工艺流程中选择。" />
        </div>
      </div>
    </div>
    <div class="team-leader-workbench__maintenance-grid">
      <el-card shadow="never" data-team-leader-device-config>
        <template #header>设备档案与状态</template>
        <el-form :model="teamDeviceForm" label-width="98px">
          <el-form-item label="设备编号">
            <el-input v-model="teamDeviceForm.deviceCode" />
          </el-form-item>
          <el-form-item label="设备名称">
            <el-input v-model="teamDeviceForm.deviceName" />
          </el-form-item>
          <el-form-item label="设备状态">
            <el-select v-model="teamDeviceForm.deviceStatus">
              <el-option label="启用" value="ENABLED" />
              <el-option label="报修" value="REPAIRING" />
              <el-option label="禁用" value="DISABLED" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="maintenanceSubmitting" @click="submitTeamDevice">
              新增设备
            </el-button>
          </el-form-item>
        </el-form>
        <el-divider />
        <el-form :model="teamDeviceStatusForm" label-width="98px">
          <el-form-item label="设备ID">
            <el-input-number v-model="teamDeviceStatusForm.deviceId" :min="1" :controls="false" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="teamDeviceStatusForm.deviceStatus">
              <el-option label="启用" value="ENABLED" />
              <el-option label="报修" value="REPAIRING" />
              <el-option label="禁用" value="DISABLED" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button
              type="warning"
              :loading="maintenanceSubmitting"
              @click="submitTeamDeviceStatus"
            >
              更新状态
            </el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <el-card v-if="!showProductionModuleTabs" shadow="never" data-team-leader-process-relation-config>
        <template #header>工序异常关系</template>
        <el-form :model="defectReasonForm" label-width="108px">
          <el-form-item label="工序ID">
            <el-input-number v-model="defectReasonForm.processId" :min="1" :controls="false" />
          </el-form-item>
          <el-form-item label="原因类型">
            <el-select v-model="defectReasonForm.reasonType" data-team-leader-defect-reason-select>
              <el-option label="不合格" value="UNQUALIFIED" />
              <el-option label="PQC 失败" value="PQC_FAILURE" />
            </el-select>
          </el-form-item>
          <el-form-item label="原因编码">
            <el-input v-model="defectReasonForm.reasonCode" />
          </el-form-item>
          <el-form-item label="原因名称">
            <el-input v-model="defectReasonForm.reasonName" />
          </el-form-item>
          <el-form-item>
            <el-button
              type="primary"
              :loading="maintenanceSubmitting"
              @click="submitProcessDefectReason"
            >
              保存工序异常原因
            </el-button>
          </el-form-item>
        </el-form>
      </el-card>
    </div>
  </ContentWrap>

  <el-drawer
    v-if="!showPqcDetailAsTab"
    v-model="detailVisible"
    :title="detailDrawerTitle"
    size="1240px"
    destroy-on-close
    data-team-leader-submission-detail-drawer
  >
    <div v-loading="detailLoading" class="team-leader-workbench__detail-tab-body">
      <el-empty v-if="!detail && !detailLoading" description="未加载到提交详情" />
      <template v-else-if="detail">
        <el-descriptions
          :column="1"
          border
          class="team-leader-workbench__detail-descriptions"
          label-width="400px"
          data-team-leader-structured-detail
        >
          <el-descriptions-item label="提交签名">
            <div v-for="signature in detail.submissionSignatures" :key="signature.signatureId">
              <SignatureTimeLink :signature-id="signature.signatureId" :signer="signature.signerName"
                :signed-at="signature.signedAt" :completed-at="signature.completedAt" show-signer />
            </div>
            <span v-if="!detail.submissionSignatures?.length">--</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="完成数量">{{ resolveSubmissionCompletionQuantity(detail) }}</el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="损耗数量">{{ resolveSubmissionLossQuantity(detail) }}</el-descriptions-item>
          <el-descriptions-item label="复核结果">{{ resolveSubmissionReviewStatusText(detail.submissionReviewStatus) }}</el-descriptions-item>
          <el-descriptions-item label="复核说明">{{ detail.submissionReviewRemark }}</el-descriptions-item>
          <el-descriptions-item label="修改记录">{{ detail.modificationHistorySummary }}</el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="设备">
            <div v-for="item in resolveSubmissionEquipmentItems(detail)" :key="item.key">
              {{ item.label }}：{{ item.valueText }}
            </div>
          </el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="提交参数">
            <div v-for="item in resolveSubmissionParameterItems(detail)" :key="item.key">
              {{ item.label }}：{{ item.valueText }}
            </div>
          </el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="损耗明细">
            <div v-for="item in resolveSubmissionLossBreakdownItems(detail)" :key="item.key">
              {{ item.label }}：{{ item.valueText }}
            </div>
          </el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="清场确认">{{ resolveProductionClearanceConfirmationText(detail, 'workplace') === '--' ? '未记录' : resolveProductionClearanceConfirmationText(detail, 'workplace') }}</el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="物料确认">{{ resolveProductionClearanceConfirmationText(detail, 'material') === '--' ? '未记录' : resolveProductionClearanceConfirmationText(detail, 'material') }}</el-descriptions-item>
          <el-descriptions-item v-if="!isPqcSubmissionRow(detail)" label="清洁确认">{{ resolveProductionClearanceConfirmationText(detail, 'cleaning') === '--' ? '未记录' : resolveProductionClearanceConfirmationText(detail, 'cleaning') }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.reviewSignatures?.length" label="复核签名记录">
            <div v-for="signature in detail.reviewSignatures" :key="signature.signatureId">
              <SignatureTimeLink :signature-id="signature.signatureId" :signer="signature.signerName"
                :signed-at="signature.signedAt" :completed-at="signature.completedAt" show-signer />
            </div>
          </el-descriptions-item>
          <el-descriptions-item label="工序">
            {{ detail.processName || detail.processCode || '--' }}
          </el-descriptions-item>
          <el-descriptions-item label="生产订单">
            <WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" />
          </el-descriptions-item>
          <el-descriptions-item
            v-if="isPqcSubmissionRow(detail)"
            label="生产数量"
            data-pqc-leader-detail-production-quantity
          >
            {{ pqcDetailProductionQuantity }}
          </el-descriptions-item>
          <el-descriptions-item
            v-if="isPqcSubmissionRow(detail)"
            label="损耗数量"
            data-pqc-leader-detail-loss-quantity
          >
            {{ resolveSubmissionLossQuantity(detail) }}
          </el-descriptions-item>

          <el-descriptions-item v-if="detail.pqcResult || detail.pqcSummary" label="本条记录的检验结论">
            <el-tag :type="resolvePqcTagType(detail.pqcResult)" effect="plain">
              {{ formatPqcJudgement(detail.pqcSummary || detail.pqcResult) }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>

        <div v-if="isPqcSubmissionRow(detail)" class="team-leader-workbench__detail-standard-list">
          <div class="team-leader-workbench__submission-log-title">PQC项目明细</div>
          <UnifiedListTemplate
            single-line-toolbar
            table-key="mes.processPool.teamLeader.pqcSubmissionDetailItems"
            :query-model="pqcDetailQuery"
            :filter-definitions="pqcDetailFilterDefinitions"
            :quick-filter-state="pqcDetailQuickFilterState"
            :operator-options="pqcDetailOperatorOptions"
            :columns="pqcDetailColumns"
            :show-query-form="true"
            :show-column-settings="false"
            :total="pqcDetailTotal"
            v-model:page="pqcDetailQuery.pageNo"
            v-model:limit="pqcDetailQuery.pageSize"
            :filter-rows="pqcDetailRows"
          >
            <template #table="{ resolveRows }">
              <el-table stripe
                :data="resolveRows(pagedPqcDetailRows)"
                border
                size="small"
                data-pqc-leader-item-snapshot-table
                empty-text="PQC提交内容缺少正式项目明细"
              >
                <el-table-column label="检验项目" min-width="120">
                  <template #default="{ row }">{{ row.displayItemName }}</template>
                </el-table-column>
                <el-table-column label="检验类型/轮次" min-width="120">
                  <template #default="{ row }">
                    {{ resolvePqcInspectionTypeText(row.inspectionType) }} / 第 {{ row.roundNo || '--' }} 轮
                  </template>
                </el-table-column>
                <el-table-column label="检验设备" min-width="140">
                  <template #default="{ row }">
                    {{ row.selectedEquipmentName || row.selectedEquipmentCode || '--' }}
                  </template>
                </el-table-column>
                <el-table-column label="设备编号" prop="selectedEquipmentNumber" min-width="130" />
                <el-table-column label="检验数量" min-width="100">
                  <template #default="{ row }">{{ formatPqcItemQuantity(row) }}</template>
                </el-table-column>
                <el-table-column label="损耗数量" min-width="100">
                  <template #default="{ row }">
                    <span data-pqc-leader-detail-item-loss-quantity>
                      {{ formatPqcItemLossQuantity(row) }}
                    </span>
                  </template>
                </el-table-column>
                <el-table-column label="接收标准" min-width="180">
                  <template #default="{ row }">{{ formatPqcSnapshotStandard(row) }}</template>
                </el-table-column>
                <el-table-column label="检验方法" prop="inspectionMethod" min-width="180" />
                <el-table-column label="样本值" min-width="180">
                  <template #default="{ row }">
                    <span data-pqc-leader-detail-sample-values>
                      {{ formatPqcSnapshotSampleValues(row) }}
                    </span>
                  </template>
                </el-table-column>
                <el-table-column label="判定" min-width="100">
                  <template #default="{ row }">{{
                    formatPqcJudgement(row.judgement || row.itemResult)
                  }}</template>
                </el-table-column>
              </el-table>
            </template>
          </UnifiedListTemplate>
        </div>
      </template>
    </div>

    <template #footer>
      <el-button
        v-if="detail && isProductionLeader && canRejectProductionSubmission(detail)"
        type="danger"
        :data-production-detail-reject-event-id="String(detail.id)"
        @click="openProductionReject(detail)"
      >
        驳回
      </el-button>
      <el-button @click="detailVisible = false">关闭</el-button>
    </template>
  </el-drawer>

  <el-dialog
    v-model="lossReasonMaintenanceDialogVisible"
    title="维护损耗"
    width="min(760px, calc(100vw - 32px))"
    destroy-on-close
    :close-on-click-modal="!lossReasonSubmitting"
    :close-on-press-escape="!lossReasonSubmitting"
    :show-close="!lossReasonSubmitting"
    data-loss-reason-maintenance-dialog
    @closed="resetLossReasonMaintenance"
  >
    <div class="team-leader-workbench__loss-maintenance-context">
      <span>
        <strong>工艺路线：</strong>
        {{ lossReasonMaintenanceRow?.routeName || lossReasonMaintenanceRow?.routeCode || '--' }}
      </span>
      <span>
        <strong>工序：</strong>
        {{ lossReasonMaintenanceRow ? formatProcessConfigProcess(lossReasonMaintenanceRow) : '--' }}
      </span>
    </div>
    <el-table
      :data="lossReasonMaintenanceReasons"
      row-key="id"
      border
      size="small"
      empty-text="当前工序暂无损耗原因"
      data-loss-reason-maintenance-table
    >
      <el-table-column label="损耗描述" min-width="310">
        <template #default="{ row }">
          <div
            v-if="isLossReasonEditing(row)"
            class="team-leader-workbench__loss-maintenance-editor"
          >
            <el-input
              v-model="lossReasonForm.reasonName"
              maxlength="255"
              aria-label="损耗描述"
              placeholder="请输入损耗描述"
              data-loss-reason-inline-name
            />
            <el-input
              v-model="lossReasonForm.remark"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              aria-label="维护说明"
              placeholder="请输入维护说明"
              data-loss-reason-inline-remark
            />
          </div>
          <span v-else>{{ row.reasonName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="启用状态" width="120" align="center">
        <template #default="{ row }">
          <el-switch
            v-if="isLossReasonEditing(row)"
            v-model="lossReasonForm.enabled"
            active-text="启用"
            inactive-text="停用"
            aria-label="启用状态"
            data-loss-reason-inline-enabled
          />
          <el-tag v-else :type="row.enabled ? 'success' : 'info'" effect="plain">
            {{ row.enabled ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <div class="team-leader-workbench__loss-maintenance-actions">
            <template v-if="isLossReasonEditing(row)">
              <el-button
                link
                type="primary"
                :loading="lossReasonSubmitting"
                data-loss-reason-inline-save-edit
                @click="submitLossReason"
              >
                保存
              </el-button>
              <el-button
                link
                :disabled="lossReasonSubmitting"
                data-loss-reason-inline-cancel-edit
                @click="cancelLossReasonEditor"
              >
                取消
              </el-button>
            </template>
            <template v-else>
              <el-button
                link
                type="warning"
                :disabled="lossReasonEditorActive || lossReasonSubmitting"
                data-loss-reason-inline-edit
                @click="startEditLossReason(row)"
              >
                修改
              </el-button>
              <el-button
                link
                type="danger"
                :disabled="lossReasonEditorActive || lossReasonSubmitting"
                data-loss-reason-inline-delete
                @click="handleDeleteLossReason(row)"
              >
                删除
              </el-button>
            </template>
          </div>
        </template>
      </el-table-column>
      <template #append>
        <div
          v-if="lossReasonDialogMode === 'create'"
          class="team-leader-workbench__loss-maintenance-create-row"
          data-loss-reason-inline-create-row
        >
          <el-input
            v-model="lossReasonForm.reasonName"
            maxlength="255"
            aria-label="新增损耗描述"
            placeholder="请输入损耗描述"
            data-loss-reason-inline-create-name
          />
          <el-tag type="success" effect="plain">启用</el-tag>
          <div class="team-leader-workbench__loss-maintenance-actions">
            <el-button
              link
              type="primary"
              :loading="lossReasonSubmitting"
              data-loss-reason-inline-save-create
              @click="submitLossReason"
            >
              保存
            </el-button>
            <el-button
              link
              :disabled="lossReasonSubmitting"
              data-loss-reason-inline-cancel-create
              @click="cancelLossReasonEditor"
            >
              取消
            </el-button>
          </div>
        </div>
      </template>
    </el-table>
    <div class="team-leader-workbench__loss-maintenance-toolbar">
      <el-button
        type="primary"
        :disabled="lossReasonEditorActive || lossReasonSubmitting"
        data-loss-reason-inline-add
        @click="startCreateLossReason"
      >
        <Icon icon="ep:plus" class="mr-5px" />
        新增
      </el-button>
    </div>
    <template #footer>
      <el-button
        :disabled="lossReasonSubmitting"
        @click="lossReasonMaintenanceDialogVisible = false"
      >
        关闭
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="processConfigDeviceDialogVisible"
    title="映射工序设备"
    width="520px"
    destroy-on-close
    data-team-leader-process-config-device-dialog
  >
    <el-form :model="processConfigDeviceForm" label-width="108px">
      <el-form-item label="工艺路线">
        <span>{{
          processConfigSelectedRow?.routeName || processConfigSelectedRow?.routeCode || '--'
        }}</span>
      </el-form-item>
      <el-form-item label="工序">
        <span>{{
          processConfigSelectedRow ? formatProcessConfigProcess(processConfigSelectedRow) : '--'
        }}</span>
      </el-form-item>
      <el-form-item label="设备" required>
        <el-select
          v-model="processConfigDeviceForm.deviceId"
          filterable
          placeholder="请选择当前组长设备"
          data-team-leader-process-config-device-select
        >
          <el-option
            v-for="device in processConfigDeviceOptions"
            :key="device.deviceId"
            :label="formatProcessConfigDevice(device)"
            :value="device.deviceId"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="processConfigDeviceDialogVisible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="processConfigSubmitting"
        @click="submitProcessConfigDeviceBinding"
      >
        保存设备映射
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="roughWashParameterDialogVisible"
    :title="activeCleaningWashProcessConfig?.dialogTitle || '清洗参数配置'"
    width="min(780px, calc(100vw - 32px))"
    top="16px"
    class="team-leader-workbench__rough-wash-dialog"
    :close-on-click-modal="!processConfigSubmitting"
    destroy-on-close
    data-team-leader-rough-wash-config-dialog
    data-team-leader-cleaning-wash-config-dialog
    :data-cleaning-wash-kind="activeCleaningWashProcessConfig?.kind"
  >
    <div class="team-leader-workbench__rough-wash-context">
      <span>
        <b>工艺路线</b>
        {{ processConfigSelectedRow?.routeName || processConfigSelectedRow?.routeCode || '--' }}
      </span>
      <span>
        <b>工序</b>
        {{ processConfigSelectedRow ? formatProcessConfigProcess(processConfigSelectedRow) : '--' }}
      </span>
      <span>
        <b>设备</b>
        {{
          processConfigSelectedDevice
            ? formatProcessConfigDevice(processConfigSelectedDevice)
            : '--'
        }}
      </span>
    </div>

    <section
      class="team-leader-workbench__rough-wash-section"
      aria-labelledby="rough-wash-config-title"
    >
      <h3 id="rough-wash-config-title">参数配置</h3>
      <div class="team-leader-workbench__rough-wash-config">
        <div class="team-leader-workbench__rough-wash-row">
          <div class="team-leader-workbench__rough-wash-label">
            <strong>清洗次数</strong>
            <span>整数 · 无上下限</span>
          </div>
          <div class="team-leader-workbench__rough-wash-control">
            <el-input-number
              v-model="roughWashParameterForm.cleaningCount"
              :precision="0"
              :step="1"
              aria-label="清洗次数默认"
              data-rough-wash-cleaning-count
            />
            <span class="team-leader-workbench__rough-wash-unit">次</span>
          </div>
        </div>

        <div class="team-leader-workbench__rough-wash-row">
          <div class="team-leader-workbench__rough-wash-label">
            <strong>清洗介质</strong>
            <span>默认选项</span>
          </div>
          <div class="team-leader-workbench__rough-wash-control">
            <el-select
              v-model="roughWashParameterForm.cleaningMedium"
              aria-label="清洗介质默认选项"
              data-rough-wash-cleaning-medium
            >
              <el-option label="自来水" value="自来水" />
              <el-option label="纯化水" value="纯化水" />
            </el-select>
          </div>
        </div>

        <div class="team-leader-workbench__rough-wash-row">
          <div class="team-leader-workbench__rough-wash-label">
            <strong>清洗功率</strong>
            <span>整数范围</span>
          </div>
          <div
            class="team-leader-workbench__rough-wash-range team-leader-workbench__rough-wash-range--three"
          >
            <label>
              <span>下限</span>
              <el-input-number
                v-model="roughWashParameterForm.powerLower"
                :controls="false"
                :precision="0"
                aria-label="清洗功率下限"
                data-rough-wash-power-lower
              />
            </label>
            <label>
              <span>默认</span>
              <el-input-number
                v-model="roughWashParameterForm.powerDefault"
                :controls="false"
                :precision="0"
                aria-label="清洗功率默认"
                data-rough-wash-power-default
              />
            </label>
            <label>
              <span>上限</span>
              <el-input-number
                v-model="roughWashParameterForm.powerUpper"
                :controls="false"
                :precision="0"
                aria-label="清洗功率上限"
                data-rough-wash-power-upper
              />
            </label>
            <span class="team-leader-workbench__rough-wash-unit">%</span>
          </div>
        </div>

        <div class="team-leader-workbench__rough-wash-row">
          <div class="team-leader-workbench__rough-wash-label">
            <strong>室温</strong>
            <span>保留 1 位小数</span>
          </div>
          <div
            class="team-leader-workbench__rough-wash-range team-leader-workbench__rough-wash-range--three"
          >
            <label>
              <span>下限</span>
              <el-input-number
                v-model="roughWashParameterForm.roomTemperatureLower"
                :controls="false"
                :precision="1"
                :step="0.1"
                aria-label="室温下限"
                data-rough-wash-room-temperature-lower
              />
            </label>
            <label>
              <span>默认</span>
              <el-input-number
                v-model="roughWashParameterForm.roomTemperatureDefault"
                :controls="false"
                :precision="1"
                :step="0.1"
                aria-label="室温默认"
                data-rough-wash-room-temperature-default
              />
            </label>
            <label>
              <span>上限</span>
              <el-input-number
                v-model="roughWashParameterForm.roomTemperatureUpper"
                :controls="false"
                :precision="1"
                :step="0.1"
                aria-label="室温上限"
                data-rough-wash-room-temperature-upper
              />
            </label>
            <span class="team-leader-workbench__rough-wash-unit">℃</span>
          </div>
        </div>

        <div class="team-leader-workbench__rough-wash-row">
          <div class="team-leader-workbench__rough-wash-label">
            <strong>清洗时间</strong>
            <span>整数 · 无上下限</span>
          </div>
          <div class="team-leader-workbench__rough-wash-control">
            <el-input-number
              v-model="roughWashParameterForm.cleaningTime"
              :precision="0"
              :step="1"
              aria-label="清洗时间默认"
              data-rough-wash-cleaning-time
            />
            <span class="team-leader-workbench__rough-wash-unit">min</span>
          </div>
        </div>
      </div>
    </section>

    <section
      class="team-leader-workbench__rough-wash-section team-leader-workbench__rough-wash-preview"
      aria-labelledby="rough-wash-preview-title"
      data-team-leader-rough-wash-frontline-preview
    >
      <h3 id="rough-wash-preview-title">一线填设备预览</h3>
      <div class="team-leader-workbench__rough-wash-preview-grid">
        <label>
          <span>清洗次数</span>
          <el-input-number
            :model-value="roughWashParameterForm.cleaningCount"
            :precision="0"
            disabled
            aria-label="预览清洗次数"
          />
        </label>
        <label>
          <span>清洗介质</span>
          <el-select
            :model-value="roughWashParameterForm.cleaningMedium"
            disabled
            aria-label="预览清洗介质"
          >
            <el-option label="自来水" value="自来水" />
            <el-option label="纯化水" value="纯化水" />
          </el-select>
        </label>
        <label>
          <span>清洗功率</span>
          <el-input-number
            :model-value="roughWashParameterForm.powerDefault"
            :controls="false"
            :precision="0"
            disabled
            aria-label="预览清洗功率"
          />
        </label>
        <label>
          <span>室温</span>
          <el-input-number
            :model-value="roughWashParameterForm.roomTemperatureDefault"
            :controls="false"
            :precision="1"
            disabled
            aria-label="预览室温"
          />
        </label>
        <label>
          <span>清洗时间</span>
          <el-input-number
            :model-value="roughWashParameterForm.cleaningTime"
            :precision="0"
            disabled
            aria-label="预览清洗时间"
          />
        </label>
      </div>
    </section>

    <template #footer>
      <el-button
        :disabled="processConfigSubmitting"
        @click="roughWashParameterDialogVisible = false"
      >
        取消
      </el-button>
      <el-button
        type="primary"
        :loading="processConfigSubmitting"
        data-team-leader-rough-wash-save
        @click="submitRoughWashParameterConfig"
      >
        保存配置
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="processConfigParameterDialogVisible"
    title="维护设备参数标准"
    width="620px"
    destroy-on-close
    data-team-leader-process-config-parameter-dialog
  >
    <el-form :model="processConfigParameterForm" label-width="108px">
      <el-form-item label="工艺路线">
        <span>{{
          processConfigSelectedRow?.routeName || processConfigSelectedRow?.routeCode || '--'
        }}</span>
      </el-form-item>
      <el-form-item label="工序">
        <span>{{
          processConfigSelectedRow ? formatProcessConfigProcess(processConfigSelectedRow) : '--'
        }}</span>
      </el-form-item>
      <el-form-item label="设备">
        <span>{{
          processConfigSelectedDevice
            ? formatProcessConfigDevice(processConfigSelectedDevice)
            : '--'
        }}</span>
      </el-form-item>
      <el-form-item label="参数编码" required>
        <el-input
          v-model="processConfigParameterForm.parameterCode"
          maxlength="64"
          placeholder="请输入参数编码"
          data-team-leader-process-config-parameter-code
        />
      </el-form-item>
      <el-form-item label="参数名称">
        <el-input v-model="processConfigParameterForm.parameterName" maxlength="128" />
      </el-form-item>
      <el-form-item label="单位">
        <el-input v-model="processConfigParameterForm.unit" maxlength="32" />
      </el-form-item>
      <el-form-item label="值类型" required>
        <el-select v-model="processConfigParameterForm.valueType">
          <el-option label="数值" value="DECIMAL" />
          <el-option label="整数" value="INTEGER" />
          <el-option label="下拉框" value="SELECT" />
          <el-option label="勾选" value="BOOLEAN" />
          <el-option label="文本标准" value="TEXT_STANDARD" />
        </el-select>
      </el-form-item>
      <el-form-item label="原文标准" required>
        <el-input
          v-model="processConfigParameterForm.standardText"
          type="textarea"
          :rows="2"
          maxlength="1000"
          show-word-limit
          data-team-leader-process-config-standard-text-input
        />
      </el-form-item>
      <el-form-item
        v-if="processConfigParameterForm.valueType === 'SELECT'"
        label="下拉选项"
        required
      >
        <el-select
          v-model="processConfigParameterForm.optionValues"
          multiple
          filterable
          allow-create
          default-first-option
          placeholder="请输入或选择选项"
          data-team-leader-process-config-option-values
        >
          <el-option
            v-for="option in processConfigParameterForm.optionValues"
            :key="option"
            :label="option"
            :value="option"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="processConfigParameterForm.valueType === 'SELECT'" label="默认文本">
        <el-select
          v-model="processConfigParameterForm.defaultText"
          clearable
          filterable
          allow-create
          default-first-option
          placeholder="请选择默认文本"
          data-team-leader-process-config-default-text
        >
          <el-option
            v-for="option in processConfigParameterForm.optionValues"
            :key="option"
            :label="option"
            :value="option"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="processConfigParameterForm.valueType === 'BOOLEAN'" label="默认状态">
        <el-checkbox
          v-model="processConfigParameterForm.booleanDefault"
          data-team-leader-process-config-boolean-default
        >
          默认勾选
        </el-checkbox>
      </el-form-item>
      <el-form-item
        v-if="isProcessConfigNumericValueType(processConfigParameterForm.valueType)"
        label="下限"
      >
        <el-input-number
          v-model="processConfigParameterForm.lowerLimit"
          :controls="false"
          data-team-leader-process-config-lower-limit
        />
      </el-form-item>
      <el-form-item
        v-if="isProcessConfigNumericValueType(processConfigParameterForm.valueType)"
        label="目标值"
      >
        <el-input-number
          v-model="processConfigParameterForm.targetValue"
          :controls="false"
          data-team-leader-process-config-target-value
        />
      </el-form-item>
      <el-form-item
        v-if="isProcessConfigNumericValueType(processConfigParameterForm.valueType)"
        label="上限"
      >
        <el-input-number
          v-model="processConfigParameterForm.upperLimit"
          :controls="false"
          data-team-leader-process-config-upper-limit
        />
      </el-form-item>
      <el-form-item v-if="processConfigParameterForm.valueType === 'DECIMAL'" label="小数位数">
        <el-input-number
          v-model="processConfigParameterForm.decimalScale"
          :min="0"
          :max="6"
          :precision="0"
          data-team-leader-process-config-decimal-scale
        />
      </el-form-item>
      <el-form-item
        v-if="isProcessConfigNumericValueType(processConfigParameterForm.valueType)"
        label="实际平均值"
      >
        <span data-team-leader-process-config-average-readonly>
          {{
            processConfigEditingParameter
              ? formatProcessConfigAverage(processConfigEditingParameter)
              : '暂无样本'
          }}
        </span>
      </el-form-item>
      <el-form-item
        v-if="isProcessConfigNumericValueType(processConfigParameterForm.valueType)"
        label="样本数"
      >
        <span>{{ processConfigEditingParameter?.sampleCount ?? 0 }}</span>
      </el-form-item>
      <el-form-item
        v-if="isProcessConfigNumericValueType(processConfigParameterForm.valueType)"
        label="统计周期"
      >
        <span>
          {{
            processConfigEditingParameter
              ? formatProcessConfigStatisticsWindow(processConfigEditingParameter)
              : '--'
          }}
        </span>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="processConfigParameterDialogVisible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="processConfigSubmitting"
        @click="submitProcessConfigParameterRule"
      >
        保存参数标准
      </el-button>
    </template>
  </el-dialog>

  <BatchSubmissionApprovalDialog
    v-model="batchApprovalVisible"
    :all-pqc-ranges="pqcApprovalRange === ALL_PQC_RANGES"
    :review-status="batchReviewStatus"
    :rows="selectedApprovalRows"
    :leader-type="activeLeaderTab"
    :format-quantity="row => activeLeaderTab === 'PQC' ? formatPqcQuantitySummary(row) : formatSubmissionQuantity(row.outputQuantity)"
    :format-loss-quantity="resolveSubmissionLossQuantity"
    @approved="refreshBatchApprovedSubmissions"
    @withdrawn="refreshBatchApprovedSubmissions"
    @rejected="refreshSubmissionList"
  />

  <ElectronicSignatureDialog
    v-model="reviewVisible"
    :title="reviewDialogTitle"
    width="min(760px, calc(100vw - 32px))"
    class="team-leader-workbench__review-dialog"
    data-team-leader-review-dialog
    v-model:credential="reviewForm.reviewSignaturePassword"
    :signature="reviewFields"
    :confirm-action="submitReview"
    :loading="reviewSubmitting"
    :blocked="reviewBlocked"
    :input-attrs="{ 'data-team-leader-review-signature-password': true }"
    :input-disabled="reviewSubmitting || reviewBlocked"
  >
    <el-alert
      v-if="reviewForm.problem"
      type="error"
      :closable="false"
      show-icon
      class="mb-12px"
      data-team-leader-review-problem
      :title="reviewForm.problem.message"
    />
    <template v-if="(reviewDialogMode === 'WITHDRAWAL' || reviewDialogMode === 'CLOSE_WRONG_EMPLOYEE') && reviewEvent">
      <el-descriptions :column="2" border class="mb-12px">
        <el-descriptions-item label="生产订单">{{ reviewEvent.workOrderCode }}</el-descriptions-item>
        <el-descriptions-item label="工序">{{ reviewEvent.processName || reviewEvent.processCode }}</el-descriptions-item>
        <el-descriptions-item label="员工">{{ reviewEvent.actualEmployeeUserName }}</el-descriptions-item>
        <el-descriptions-item label="报工数量">{{ resolveSubmissionCompletionQuantity(reviewEvent) }}</el-descriptions-item>
      </el-descriptions>
      <el-alert
        v-if="reviewDialogMode === 'CLOSE_WRONG_EMPLOYEE'"
        type="warning"
        show-icon
        :closable="false"
        class="mb-16px"
        title="仅在选错员工时使用。签名后将结束这笔整改，原报工保留驳回记录，不计产量。实际员工已报工的，请勿重复提交。"
      />
      <el-alert
        v-else
        type="warning"
        show-icon
        :closable="false"
        class="mb-16px"
        title="仅撤回这条报工的批准。系统将扣回这条报工计入的生产进度，保留原批准记录。一线生产修改并签名重提后，需要你重新审批。"
      />
    </template>
    <p v-if="activeLeaderTab === 'PQC' && reviewEvent">已逐项核对本次签名组全部检验项目。本次电子签名处理 {{ reviewEvent.expectedReviews?.length }} 条检验提交。</p>
    <el-form :model="reviewForm" label-width="92px" :disabled="reviewSubmitting || reviewForm.problem?.blocked">
      <el-form-item v-if="reviewDialogMode === 'REVIEW'" label="判定结果">
        <el-select v-model="reviewForm.reviewStatus" data-team-leader-review-status>
          <el-option label="正确" value="APPROVED" />
          <el-option label="不正确" value="REJECTED" />
        </el-select>
      </el-form-item>
      <el-alert
        v-if="reviewDialogMode === 'REJECTION'"
        title="驳回后这笔报工不计产量，生产作业页不会提示更正。请线下联系实际员工，确认后重新报工。"
        type="info"
        :closable="false"
      />
      <el-form-item
        v-if="reviewDialogMode !== 'APPROVAL' && reviewDialogMode !== 'CLOSE_WRONG_EMPLOYEE'"
        :label="
          reviewDialogMode === 'WITHDRAWAL' ? '撤回原因' : reviewDialogMode === 'REJECTION' ? '驳回原因' : '复核说明'
        "
        :required="reviewForm.reviewStatus === 'REJECTED'"
      >
        <el-input
          v-model="reviewForm.reviewRemark"
          type="textarea"
          :rows="4"
          :maxlength="1000"
          show-word-limit
        />
      </el-form-item>
    </el-form>
    <div
      v-if="isProductionLeader && reviewDialogMode === 'APPROVAL'"
      class="team-leader-workbench__review-order-context"
      data-team-leader-submitted-order-context
    >
      <span>报工订单</span>
      <strong>
        <WorkOrderCodeLink
          v-if="reviewEvent?.workOrderCode"
          :code="reviewEvent.workOrderCode"
          :work-order-id="reviewEvent.workOrderId"
        />
        <span v-else>{{ reviewEvent?.workOrderName || '--' }}</span>
      </strong>
      <span>本次报工数量</span>
      <strong>{{ formatSubmissionQuantity(reviewEvent?.outputQuantity) }}</strong>
    </div>
    <InternalReviewItems
      v-if="isProductionLeader && reviewDialogMode === 'APPROVAL' && reviewEvent"
      :rows="[reviewEvent]"
    />
    <template #footer="{ confirm, pending }">
      <el-checkbox
        v-if="reviewDialogMode === 'APPROVAL'"
        v-model="reviewForm.clearanceConfirmed"
        class="float-left"
        :disabled="reviewSubmitting || reviewForm.problem?.blocked"
        data-team-leader-clearance-confirmed
      >已确认清场</el-checkbox>
      <el-button :disabled="pending" @click="reviewVisible = false">取消</el-button>
      <el-button type="primary" :loading="reviewSubmitting" :disabled="reviewBlocked" data-team-leader-review-submit @click="confirm">{{
        reviewDialogSubmitText
      }}</el-button>
    </template>
  </ElectronicSignatureDialog>

  <ElectronicSignatureDialog
    v-model="correctionVisible"
    :title="correctionForm.correctionMode === 'PQC' ? '修改PQC表单' : '修改报工内容'"
    width="min(760px, calc(100vw - 24px))"
    class="team-leader-workbench__correction-dialog"
    data-production-report-correction-dialog
    data-pqc-inspection-correction-dialog
    v-model:credential="correctionForm.signaturePassword"
    :signature="correctionFields"
    :confirm-action="submitCorrection"
    :loading="correctionSubmitting"
    :input-attrs="{ 'data-production-report-correction-signature-password': true, credentialType: correctionCredentialType }"
    :credential-label="correctionEvent && requiresOwnProductionReturnCorrection(correctionEvent) ? '原员工电子签名' : '电子签名'"
  >
    <section
      class="team-leader-workbench__correction-section"
      aria-labelledby="correction-context-title"
    >
      <h3 id="correction-context-title" class="team-leader-workbench__correction-title"
        >报工信息</h3
      >
      <div class="team-leader-workbench__correction-context">
        <div>
          <span>生产订单</span>
          <strong><WorkOrderCodeLink :code="correctionEvent.workOrderCode" :work-order-id="correctionEvent.workOrderId" v-if="correctionEvent?.workOrderCode" /><span v-else>{{ correctionEvent?.workOrderName || '--' }}</span></strong>
        </div>
        <div>
          <span>工序</span>
          <strong>{{
            correctionEvent?.processName || correctionEvent?.processCode || '--'
          }}</strong>
        </div>
        <div>
          <span>报工人</span>
          <strong>{{ correctionEvent?.actualEmployeeUserName || '--' }}</strong>
        </div>
        <div>
          <span>提交时间</span>
          <strong>{{ formatDateTimeValue(correctionEvent?.submittedAt, '--') }}</strong>
        </div>
      </div>
    </section>

    <el-form
      ref="correctionFormRef"
      class="team-leader-workbench__correction-form"
      :model="correctionForm"
      :rules="correctionFormRules"
      label-position="top"
    >
      <el-alert
        v-if="correctionQuantityReduced"
        title="调小报工数量后，系统会按修正数量回算原生产订单进度。"
        type="warning"
        :closable="false"
        show-icon
      />
      <section
        v-if="
          correctionForm.correctionMode === 'PRODUCTION' &&
          !correctionForm.materialDetails.length
        "
        class="team-leader-workbench__correction-section"
      >
        <h3 class="team-leader-workbench__correction-title">生产数量</h3>
        <div class="team-leader-workbench__correction-quantity-grid">
          <el-form-item label="完成数量" prop="outputQuantity">
            <el-input-number
              v-model="correctionForm.outputQuantity"
              :min="isReturnedLossOnly(correctionEvent) ? 0 : 1"
              :precision="0"
              :controls="false"
              class="team-leader-workbench__full-control"
              data-production-report-correction-output
            />
          </el-form-item>
          <el-form-item label="损耗合计">
            <el-input-number
              :model-value="correctionLossQuantity"
              :precision="0"
              :controls="false"
              disabled
              class="team-leader-workbench__full-control"
            />
          </el-form-item>
        </div>
      </section>

      <section v-if="correctionForm.correctionMode === 'PRODUCTION' && correctionForm.lossDetails.length"
        class="team-leader-workbench__correction-section">
        <h3 class="team-leader-workbench__correction-title">{{ correctionForm.materialDetails.length ? '未分到物料的损耗' : '损耗明细' }}</h3>
        <el-form-item v-for="detail in correctionForm.lossDetails" :key="detail.reasonId" :label="detail.reasonName">
          <el-input-number v-model="detail.quantity" :min="0" :precision="0" :controls="false"
            :aria-label="detail.reasonName + '损耗数量'" />
        </el-form-item>
      </section>

      <section
        v-if="correctionForm.correctionMode === 'PRODUCTION' && correctionForm.materialDetails.length"
        class="team-leader-workbench__correction-section"
        data-production-report-correction-materials
      >
        <h3 class="team-leader-workbench__correction-title">物料明细</h3>
        <el-tabs
          v-model="correctionActiveMaterialKey"
          class="team-leader-workbench__correction-material-tabs"
          data-production-report-correction-material-tabs
        >
          <el-tab-pane
            v-for="materialRow in correctionForm.materialDetails"
            :key="resolveCorrectionMaterialKey(materialRow)"
            :label="formatCorrectionMaterialTabLabel(materialRow)"
            :name="resolveCorrectionMaterialKey(materialRow)"
          >
            <div class="team-leader-workbench__correction-material-card">
              <div class="team-leader-workbench__correction-material-title">
                <strong>{{ materialRow.materialName || materialRow.materialCode }}</strong>
                <small v-if="materialRow.materialCode"><MaterialCodeLink :code="materialRow.materialCode" /></small>
              </div>
              <div class="team-leader-workbench__correction-material-summary">
                <div class="team-leader-workbench__correction-field-row">
                  <span class="team-leader-workbench__correction-field-label">完成数量</span>
                  <div class="team-leader-workbench__correction-field-control">
                    <el-input-number
                      v-model="materialRow.outputQuantity"
                      :min="0"
                      v-decimal-display
                      :precision="3"
                      :controls="false"
                      class="team-leader-workbench__full-control"
                      @change="syncCorrectionOutputFromMaterials"
                    />
                  </div>
                </div>
                <div class="team-leader-workbench__correction-field-row">
                  <span class="team-leader-workbench__correction-field-label">损耗合计</span>
                  <div class="team-leader-workbench__correction-field-control">
                    <el-input-number
                      :model-value="resolveCorrectionMaterialLossTotal(materialRow)"
                      v-decimal-display
                      :precision="3"
                      :controls="false"
                      disabled
                      class="team-leader-workbench__full-control"
                    />
                  </div>
                </div>
                <div class="team-leader-workbench__correction-field-row">
                  <span class="team-leader-workbench__correction-field-label">总数量</span>
                  <div class="team-leader-workbench__correction-field-control">
                    <el-input-number
                      :model-value="resolveCorrectionMaterialTotalQuantity(materialRow)"
                      v-decimal-display
                      :precision="3"
                      :controls="false"
                      disabled
                      class="team-leader-workbench__full-control"
                    />
                  </div>
                </div>
              </div>
              <div class="team-leader-workbench__material-detail-list">
                <strong>损耗原因</strong>
                <div
                  v-for="detailRow in materialRow.lossDetails"
                  :key="`${materialRow.materialId}:${detailRow.reasonId}`"
                  class="team-leader-workbench__correction-field-row"
                >
                  <span class="team-leader-workbench__correction-field-label">{{ detailRow.reasonName }}</span>
                  <div class="team-leader-workbench__correction-field-control">
                    <el-input-number
                      v-model="detailRow.quantity"
                      :min="0"
                      v-decimal-display
                      :precision="3"
                      :controls="false"
                      aria-label="物料损耗数量"
                      class="team-leader-workbench__full-control"
                      @change="syncCorrectionMaterialLossQuantity(materialRow)"
                    />
                  </div>
                </div>
                <span v-if="!materialRow.lossDetails.length" class="team-leader-workbench__correction-empty">
                  当前物料未配置损耗原因
                </span>
              </div>
              <div
                class="team-leader-workbench__material-detail-list"
                data-production-report-correction-devices
              >
                <strong>使用的设备</strong>
                <el-tabs
                  v-if="resolveCorrectionMaterialDevices(materialRow).length"
                  v-model="correctionActiveDeviceKeys[resolveCorrectionMaterialKey(materialRow)]"
                  class="team-leader-workbench__correction-device-tabs"
                >
                  <el-tab-pane
                    v-for="deviceRow in resolveCorrectionMaterialDevices(materialRow)"
                    :key="resolveCorrectionDeviceKey(deviceRow)"
                    :label="formatCorrectionDeviceTabLabel(deviceRow)"
                    :name="resolveCorrectionDeviceKey(deviceRow)"
                  >
                    <div
                      class="team-leader-workbench__material-detail-list"
                      data-production-report-correction-parameters
                    >
                      <strong>设备参数</strong>
                      <small v-if="correctionForm.materialDetails.length > 1">同一报工中，多种物料共用的设备参数会同步修改。</small>
                      <div
                        v-for="parameterRow in resolveCorrectionDeviceParameters(materialRow, deviceRow)"
                        :key="`${materialRow.materialId}:${parameterRow.deviceId}:${parameterRow.parameterCode}`"
                        class="team-leader-workbench__correction-field-row"
                      >
                        <span class="team-leader-workbench__correction-field-label">{{ parameterRow.parameterName || parameterRow.parameterCode }}<small v-if="parameterRow.unit">（{{ parameterRow.unit }}）</small></span>
                        <div class="team-leader-workbench__correction-field-control">
                          <CorrectionParameterInput
                            :value="parameterRow.value"
                            :value-type="parameterRow.valueType"
                            :range-description="formatParameterRanges(parameterRow)"
                            :outside-ranges="!!parameterRow.ranges && !inParameterRanges(parameterRow.ranges, Number(parameterRow.value))"
                            :lower-limit="parameterRow.lowerLimit"
                            :upper-limit="parameterRow.upperLimit"
                            :standard-text="parameterRow.standardText"
                            :unit="parameterRow.unit"
                            :options="resolveCorrectionParameterOptions(parameterRow)"
                            :aria-label="parameterRow.parameterName || parameterRow.parameterCode"
                            class="team-leader-workbench__full-control"
                            @change="setCorrectionParameterValue(parameterRow, $event)"
                          />
                        </div>
                      </div>
                      <span
                        v-if="!resolveCorrectionDeviceParameters(materialRow, deviceRow).length"
                        class="team-leader-workbench__correction-empty"
                      >
                        当前设备没有参数快照
                      </span>
                    </div>
                  </el-tab-pane>
                </el-tabs>
                <span v-else class="team-leader-workbench__correction-empty">当前物料没有设备快照</span>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </section>

      <section v-if="correctionForm.correctionMode === 'PRODUCTION' && correctionForm.deviceParameterReadings.length"
        class="team-leader-workbench__correction-section">
        <h3 class="team-leader-workbench__correction-title">报工设备参数</h3>
        <el-form-item v-for="parameterRow in correctionForm.deviceParameterReadings"
          :key="resolveCorrectionParameterSnapshotKey(parameterRow)"
          :label="[parameterRow.deviceName || parameterRow.deviceCode || parameterRow.deviceId,
            parameterRow.parameterName || parameterRow.parameterCode, parameterRow.unit].filter(Boolean).join(' · ')">
          <CorrectionParameterInput
            :value="parameterRow.value"
            :value-type="parameterRow.valueType"
            :range-description="formatParameterRanges(parameterRow)"
            :outside-ranges="!!parameterRow.ranges && !inParameterRanges(parameterRow.ranges, Number(parameterRow.value))"
            :lower-limit="parameterRow.lowerLimit"
            :upper-limit="parameterRow.upperLimit"
            :standard-text="parameterRow.standardText"
            :unit="parameterRow.unit"
            :options="resolveCorrectionParameterOptions(parameterRow)"
            :aria-label="parameterRow.parameterName || parameterRow.parameterCode"
            class="team-leader-workbench__full-control"
            @change="setCorrectionParameterValue(parameterRow, $event)"
          />
        </el-form-item>
      </section>

      <section
        v-if="correctionForm.correctionMode === 'PQC'"
        class="team-leader-workbench__correction-section"
        data-pqc-inspection-correction-form
      >
        <h3 class="team-leader-workbench__correction-title">PQC表单数据</h3>
        <div class="team-leader-workbench__correction-quantity-grid">
          <el-form-item label="检验数量">
            <el-input-number
              :model-value="getPqcCorrectionActualQuantity()"
              disabled
              :min="1"
              :precision="0"
              step-strictly
              :controls="false"
              class="team-leader-workbench__full-control"
              data-pqc-inspection-correction-quantity
            />
          </el-form-item>
          <el-form-item label="损耗数量">
            <el-input-number
              v-model="correctionForm.pqcScrapQuantity"
              :min="0"
              :max="correctionForm.pqcActualInspectionQuantity"
              :precision="0"
              step-strictly
              :controls="false"
              class="team-leader-workbench__full-control"
              data-pqc-inspection-correction-scrap
            />
          </el-form-item>
        </div>
        <div class="team-leader-workbench__correction-rows">
          <div
            v-for="itemRow in correctionForm.pqcItemResults"
            :key="itemRow.itemCode"
            class="team-leader-workbench__correction-row team-leader-workbench__correction-row--stacked"
          >
            <span>{{ itemRow.itemName || itemRow.itemCode }}</span>
            <el-input
              v-model="itemRow.selectedEquipmentNumber"
              placeholder="设备编号"
              data-pqc-inspection-correction-equipment-number
            />
            <el-input
              v-model="itemRow.sampleValuesText"
              type="textarea"
              :rows="3"
              placeholder="逐支样本值，每行或逗号分隔"
              data-pqc-inspection-correction-samples
            />
          </div>
        </div>
      </section>

      <section
        class="team-leader-workbench__correction-section team-leader-workbench__correction-confirm"
      >
        <el-form-item label="修改原因" prop="changeReason">
          <el-input
            v-model="correctionForm.changeReason"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="请说明本次修改原因"
          />
        </el-form-item>
        <el-alert
          v-if="correctionEvent && requiresOwnProductionReturnCorrection(correctionEvent)"
          :title="`请原签名员工 ${correctionEvent.actualEmployeeUserName || ''} 确认下方修改差异，并验证本人签名。当前登录人仅负责整改操作。`"
          type="info"
          :closable="false"
          show-icon
        />
        <el-table v-if="correctionEvent && requiresOwnProductionReturnCorrection(correctionEvent)" :data="correctionChangePreview" aria-label="本次整改修改差异">
          <el-table-column prop="label" label="修改项目" />
          <el-table-column prop="beforeValue" label="修改前" />
          <el-table-column prop="afterValue" label="修改后" />
        </el-table>
      </section>
    </el-form>
    <template #footer="{ confirm, pending }">
      <el-button :disabled="pending" @click="correctionVisible = false">取消</el-button>
      <el-button type="primary" :loading="correctionSubmitting" @click="confirm">
        确认修改
      </el-button>
    </template>
  </ElectronicSignatureDialog>

  <ActiveOrderUpdateDialog
    v-if="updateTarget && !handoffReadOnly"
    :order="updateTarget"
    :error-message="resolveErrorMessage"
    @close="updateTarget = undefined"
    @updated="handleOrderUpdated"
  />
  <el-dialog v-model="activeOrderVersionUpgradeDialogVisible" title="版本升级重启" width="760px">
    <div v-if="activeOrderVersionUpgradePreview" class="active-order-version-upgrade">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="本流程将按全部最新正式版本提交审批；不提供逐项版本选择；审批通过后整单从头执行。"
      />
      <div class="upgrade-summary">
        <div>来源工单：<WorkOrderCodeLink :code="activeOrderVersionUpgradePreview.workOrderCode" :work-order-id="activeOrderVersionUpgradePreview.workOrderId" /></div>
        <div>活跃订单：{{ activeOrderVersionUpgradePreview.activeOrderId }}</div>
        <div>目标策略：全部最新正式版本</div>
      </div>
      <el-table :data="activeOrderVersionUpgradePreview.targetVersions" size="small" border>
        <el-table-column prop="objectName" label="受控对象" min-width="180" />
        <el-table-column prop="currentVersionNo" label="当前锁定版本" width="140" />
        <el-table-column prop="targetVersionNo" label="最新正式版本" width="140" />
        <el-table-column label="是否变化" width="100">
          <template #default="{ row }">
            <el-tag :type="row.changed ? 'warning' : 'info'">
              {{ row.changed ? '变化' : '不变' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-alert
        v-if="activeOrderVersionUpgradePreview.blockers?.length"
        type="error"
        :closable="false"
        class="mt-12px"
        :title="activeOrderVersionUpgradePreview.blockers.join('；')"
      />
      <el-form label-width="96px" class="mt-12px">
        <el-form-item label="升级原因" required>
          <el-input
            v-model="activeOrderVersionUpgradeReason"
            type="textarea"
            :rows="3"
            placeholder="请说明为什么需要按最新版本重启执行"
          />
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="activeOrderVersionUpgradeConfirmRestart">
            我确认审批通过后旧执行停止，新订单按全部最新正式版本整单从头执行
          </el-checkbox>
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="activeOrderVersionUpgradeDialogVisible = false">取消</el-button>
      <el-button
        type="warning"
        :loading="activeOrderVersionUpgradeSubmittingId !== undefined"
        :disabled="
          !activeOrderVersionUpgradePreview?.submittable ||
          !activeOrderVersionUpgradeReason.trim() ||
          !activeOrderVersionUpgradeConfirmRestart
        "
        @click="submitActiveOrderVersionUpgrade"
      >
        提交升级审批
      </el-button>
    </template>
  </el-dialog>
  <ActiveOrderWorkOrderDialog ref="activeOrderWorkOrderDialogRef" :readonly="handoffReadOnly" @saved="loadActiveOrders" />
  <ActiveOrderDeviationDialog
    v-if="activeOrderDeviationTarget && !handoffReadOnly"
    :active-order-id="activeOrderDeviationTarget.id"
    :order-code="activeOrderDeviationTarget.workOrderCode"
    @close="activeOrderDeviationTarget = undefined"
  />
</template>

<script setup lang="ts">
import { Tooltip } from '@/components/Tooltip'
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import { displayDecimal } from '@/utils/decimalDisplay'
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { readPreference, preferredOption, rememberPreference } from '@/hooks/web/useOperationPreferences'
import { ALL_PQC_RANGES } from './qaBatchRanges'

import { requireExactJavaLong } from '@/utils/exactJavaLong'
import { useEmitt } from '@/hooks/web/useEmitt'
import { MES_OUTPUT_RULES_RECALCULATED } from '../shared/scheduleEvents'
import { parseExactIntegerJson } from '@/utils/exactIntegerJson'
import { isSystemPasswordStrong, SYSTEM_PASSWORD_MESSAGE } from '@/views/system/user/systemPasswordPolicy'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import ProductionBatchCodeLink from '@/components/ProductionBatchCodeLink.vue'
import MaterialCodeLink from '@/components/MaterialCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import ActiveOrderWorkOrderDialog from './components/ActiveOrderWorkOrderDialog.vue'
import { useInternalReporting } from '@/hooks/web/useInternalReporting'
import InternalSubmissionList from './components/InternalSubmissionList.vue'
const activeOrderWorkOrderDialogRef = ref<InstanceType<typeof ActiveOrderWorkOrderDialog>>()
const currentUser = useUserStore()
const isOwnedActiveOrder = (row: TeamLeaderActiveOrderRespVO) =>
  currentUser.getUser.id > 0 &&
  row.leaderUserId != null &&
  String(row.leaderUserId) === String(currentUser.getUser.id)
const ownerOnlyActionReason = (row: TeamLeaderActiveOrderRespVO) =>
  isOwnedActiveOrder(row) ? undefined : '此操作仅限订单所属生产组长办理'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import BatchSubmissionApprovalDialog from './components/BatchSubmissionApprovalDialog.vue'
import InternalReviewItems from './components/InternalReviewItems.vue'
import { internalReviewProblem } from './components/internalReview'
import PqcReviewOrderContext from './components/PqcReviewOrderContext.vue'
import PqcProjectNotificationsDialog from './components/PqcProjectNotificationsDialog.vue'
import PqcReviewProductionOverview from './components/PqcReviewProductionOverview.vue'
import PqcInspectionReviewTable from './components/PqcInspectionReviewTable.vue'
import PqcInspectionFileLinks from './components/PqcInspectionFileLinks.vue'
import RouteSopPreviewDialog from '../route/components/RouteSopPreviewDialog.vue'
import { pqcReviewContextKey, formatPqcReviewStandard, formatPqcReviewJudgement } from './components/pqcInspectionReview'
import { submissionListProblem, submissionReviewProblem, type ReviewProblem } from './components/submissionReviewProblem'
import ActiveOrderUpdateDialog from './components/ActiveOrderUpdateDialog.vue'
import ActiveOrderDeviationDialog from './components/ActiveOrderDeviationDialog.vue'
import ActiveOrderCompletionExceptions from './components/ActiveOrderCompletionExceptions.vue'
import ActiveOrderProcessProgress from './components/ActiveOrderProcessProgress.vue'
import {useWorkflowInteractionLog} from './workflowInteractionLog'
useWorkflowInteractionLog('TEAM_LEADER')
import TeamRosterImportDialog from '@/components/TeamRosterImportDialog.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import { useTestMode } from '@/store/modules/testMode'

import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard } from '@/store/modules/approvalCenterInvalidationState'
const approvalInvalidation = useApprovalCenterInvalidationStore()
import { h, nextTick, watch, toRaw } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { receivePqcReleaseCorrection } from '@/api/mes/pro/productionRelease/correction'
import { handoffNavigationContext } from '@/api/mes/pro/handoff'
import { isClosedHandoffCompletion, resolveActiveOrderHandoffTarget } from '@/utils/activeOrderHandoffNavigation'
import { ElMessage, ElMessageBox } from 'element-plus'
import TableMultiFilter from '@/components/TableMultiFilter/index.vue'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useTableMultiFilter,
  type ListMultiFilterDefinition
} from '@/hooks/web/useTableMultiFilter'
import {
  useUserTableColumns,
  type UserTableColumnDefinition,
  type UserTableColumnState
} from '@/hooks/web/useUserTableColumns'
import {
  addTeamLeaderActiveOrder,
  applyTeamLeaderActiveOrderRelease,
  withdrawTeamLeaderActiveOrderRelease,
  pushGeneratedTeamLeaderActiveOrderRelease,
  approveTeamLeaderProductionReport,
  createTemporaryTeamEmployee,
  createTeamDevice,
  createTeamLeaderLossReason,
  deleteTeamLeaderLossReason,
  deleteTeamLeaderOrphanSubmission,
  getPqcPersonnelList,
  getTeamDeviceList,
  getTeamLeaderProcessConfigList,
  saveTeamLeaderProcessOverageLimit,
  getTeamLeaderResponsibleRouteList,
  getProductionPersonnelList,
  deleteTeamProductionEmployee,
  getTeamLeaderActiveOrderCompletionExceptions,
  getTeamLeaderActiveOrderDetail,
  getTeamLeaderActiveOrderList,
  getTeamLeaderActiveOrderPage,
  getTeamLeaderActiveOrderRelease,
  getTeamLeaderSubmissionDetail,
  getTeamLeaderPqcProcessDetail,
  getTeamLeaderSubmissionPage,
  linkPqcFormalEmployee,
  linkFormalTeamEmployee,
  markAndReportWorkOrderAbnormal,
  getWorkOrderAbnormalDisposition,
  closeWorkOrderAbnormal,
  type WorkOrderAbnormalDisposition,
  previewTeamLeaderActiveOrderRebuild,
  rebuildTeamLeaderActiveOrder,
  submitTeamLeaderActiveOrderVersionUpgrade,
  copyLatestTeamLeaderSimulationActiveOrder,
  cleanupLatestTeamLeaderSimulationActiveOrder,
  resetFixedSimulationActiveOrder,
  prepareFixedTestOrderData,
  prepareSecondFixedTestOrderData,
  previewTeamLeaderDataCleanup,
  executeTeamLeaderDataCleanup,
  simulateStage1ActiveOrderCompletion,
  simulateStage2_5BackfillBatchExecution,
  simulateTeamLeaderActiveOrderCompletion,
  recalculateTeamLeaderOutputRules,
  removeTeamLeaderActiveOrder,
  resetTemporaryTeamEmployeeSignaturePassword,
  resetTemporaryTeamEmployeeSignaturePin,
  reviewTeamLeaderSubmission,
  closeWrongEmployeeReturn,
  saveTeamProcessDefectReason,
  saveTeamProcessConfigDeviceBinding,
  saveTeamProcessConfigDeviceParameterRule,
  searchPqcFormalEmployeeCandidates,
  searchTeamLeaderActiveOrderCandidates,
  syncTeamLeaderProductionOrder,
  searchTeamFormalEmployeeCandidates,
  updateTeamLeaderLossReason,
  updateTeamDeviceStatus,
  updateTeamEmployeeDisplayName as updateTeamEmployeeDisplayNameRequest,
  updateTeamEmployeeStatus as updateTeamEmployeeStatusRequest,
  updatePqcPersonnelStatus,
  type TeamFormalEmployeeCandidateRespVO,
  type Stage1ActiveOrderCompleteSimulationRespVO,
  type SubmissionReviewStatus,
  type TeamLeaderActiveOrderCandidateRespVO,
  type TeamLeaderActiveOrderCommitAction,
  type TeamLeaderActiveOrderCompletionExceptionsRespVO,
  type TeamLeaderActiveOrderReleaseApplyRespVO,
  type TeamLeaderActiveOrderReleaseApplicationStatus,
  type TeamLeaderActiveOrderReleaseFailureRespVO,
  type TeamLeaderActiveOrderRespVO,
  type TeamLeaderActiveOrderSimulationCopyRespVO,
  type TeamLeaderActiveOrderVersionUpgradePreviewRespVO,
  type TeamLeaderLossReasonVO,
  type TeamDeviceParameterRuleSaveReqVO,
  type TeamLeaderProcessConfigDeviceVO,
  type TeamLeaderProcessConfigListReqVO,
  type TeamLeaderProcessConfigParameterVO,
  type TeamLeaderProcessConfigRowRespVO,
  type TeamLeaderResponsibleRouteRespVO,
  type TeamLeaderSubmissionPageReqVO,
  type TeamLeaderType,
  type TeamLeaderProductionReportApproveReqVO,
  type TeamPqcPersonnelRespVO,
  type TeamDeviceRespVO,
  type DeviceParameterValueType,
  type TeamProductionEmployeeRespVO
} from '@/api/mes/pro/processpool/teamLeader'
import type {
  ProcessPoolTimelineDetailVO,
  ProcessPoolTimelineEventVO,
  ProcessPoolTimelineSelectedDeviceVO
} from '@/api/mes/pro/processpool'
import {
  correctProcessPoolPqcInspection,
  correctProcessPoolProductionReport,
  getProductionReportCorrectionSignatureSettings
} from '@/api/mes/pro/processpool/eventRevision'
import { formatParameterRanges, inParameterRanges, parameterReadingError } from '../shared/parameterRanges'
import type { DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'
import CorrectionParameterInput from './CorrectionParameterInput.vue'
import { MdItemApi } from '@/api/mes/md/item'
import { formatDateTimeValue, formatDate } from '@/utils/formatTime'
import { parsePositiveRouteQueryId } from '@/utils/routeQueryId'
import { createSecureUuid } from '@/utils/uuid'
const closeFields = createSignature()
const reviewFields = createSignature()
const correctionFields = createSignature()

const testModeEnabled = useTestMode()

defineOptions({ name: 'MesProProcessPoolTeamLeaderWorkbench' })

type ProcessConfigDeviceParameterTemplate = {
  parameterCode: string
  parameterName: string
  unit?: string
  standardText: string
  valueType: DeviceParameterValueType
  targetValue?: number
  lowerLimit?: number
  upperLimit?: number
  optionValues?: string[]
  defaultText?: string
  decimalScale?: number
}

type CleaningWashProcessKind = 'ROUGH_WASH' | 'FINE_WASH' | 'CLEANING'
type CleaningWashMedium = '自来水' | '纯化水'

type CleaningWashProcessConfig = {
  kind: CleaningWashProcessKind
  processKeyword: string
  parameterCodePrefix: string
  defaultCleaningMedium: CleaningWashMedium
  cleaningMediumOptions: readonly CleaningWashMedium[]
  buttonLabel: string
  dialogTitle: string
}

const CLEANING_WASH_PROCESS_CONFIGS: CleaningWashProcessConfig[] = [
  {
    kind: 'ROUGH_WASH',
    processKeyword: '粗洗',
    parameterCodePrefix: 'ROUGH_WASH',
    defaultCleaningMedium: '自来水',
    cleaningMediumOptions: ['自来水', '纯化水'],
    buttonLabel: '粗洗参数',
    dialogTitle: '粗洗参数配置'
  },
  {
    kind: 'FINE_WASH',
    processKeyword: '精洗',
    parameterCodePrefix: 'FINE_WASH',
    defaultCleaningMedium: '纯化水',
    cleaningMediumOptions: ['自来水', '纯化水'],
    buttonLabel: '精洗参数',
    dialogTitle: '精洗参数配置'
  },
  {
    kind: 'CLEANING',
    processKeyword: '清洗',
    parameterCodePrefix: 'CLEANING',
    defaultCleaningMedium: '纯化水',
    cleaningMediumOptions: ['纯化水', '自来水'],
    buttonLabel: '清洗参数',
    dialogTitle: '清洗参数配置'
  }
]

const CLEANING_PROCESS_TEMPERATURE_LABEL_DEVICE_CODES = new Set(['B04091', 'B09353'])

const resolveCleaningWashRoomTemperatureParameterName = (
  config: CleaningWashProcessConfig,
  device: TeamLeaderProcessConfigDeviceVO
) =>
  config.kind === 'CLEANING' &&
  CLEANING_PROCESS_TEMPERATURE_LABEL_DEVICE_CODES.has(device.deviceCode?.trim() || '')
    ? '清洗温度'
    : '室温'

const requireCleaningWashProcessConfig = (kind: CleaningWashProcessKind) => {
  const config = CLEANING_WASH_PROCESS_CONFIGS.find((item) => item.kind === kind)
  if (!config) {
    throw new Error(`缺少固定清洗工序配置：${kind}`)
  }
  return config
}

const createCleaningWashDeviceParameterTemplates = (
  config: CleaningWashProcessConfig
): ProcessConfigDeviceParameterTemplate[] => {
  const { parameterCodePrefix, defaultCleaningMedium, cleaningMediumOptions } = config
  return [
    {
      parameterCode: parameterCodePrefix + '_COUNT',
      parameterName: '清洗次数',
      unit: '次',
      standardText: '清洗次数默认 2 次',
      valueType: 'INTEGER',
      targetValue: 2,
      lowerLimit: undefined,
      upperLimit: undefined
    },
    {
      parameterCode: parameterCodePrefix + '_MEDIUM',
      parameterName: '清洗介质',
      standardText: `清洗介质可选${cleaningMediumOptions.join('或')}，默认${defaultCleaningMedium}`,
      valueType: 'SELECT',
      optionValues: [...cleaningMediumOptions],
      defaultText: defaultCleaningMedium
    },
    {
      parameterCode: parameterCodePrefix + '_POWER',
      parameterName: '清洗功率',
      unit: '%',
      standardText: '清洗功率 20-30%',
      valueType: 'INTEGER',
      lowerLimit: 20,
      targetValue: 25,
      upperLimit: 30
    },
    {
      parameterCode: parameterCodePrefix + '_ROOM_TEMPERATURE',
      parameterName: '室温',
      unit: '℃',
      standardText: '室温 20.0-30.0℃',
      valueType: 'DECIMAL',
      lowerLimit: 20,
      targetValue: 26,
      upperLimit: 30,
      decimalScale: 1
    },
    {
      parameterCode: parameterCodePrefix + '_TIME',
      parameterName: '清洗时间',
      unit: 'min',
      standardText: '清洗时间默认 30 min',
      valueType: 'INTEGER',
      targetValue: 30,
      lowerLimit: undefined,
      upperLimit: undefined
    }
  ]
}

const ROUGH_WASH_DEVICE_PARAMETER_TEMPLATES = createCleaningWashDeviceParameterTemplates(
  requireCleaningWashProcessConfig('ROUGH_WASH')
)
const FINE_WASH_DEVICE_PARAMETER_TEMPLATES = createCleaningWashDeviceParameterTemplates(
  requireCleaningWashProcessConfig('FINE_WASH')
)
const CLEANING_DEVICE_PARAMETER_TEMPLATES = createCleaningWashDeviceParameterTemplates(
  requireCleaningWashProcessConfig('CLEANING')
)
const CLEANING_WASH_DEVICE_PARAMETER_TEMPLATES_BY_KIND: Record<
  CleaningWashProcessKind,
  ProcessConfigDeviceParameterTemplate[]
> = {
  ROUGH_WASH: ROUGH_WASH_DEVICE_PARAMETER_TEMPLATES,
  FINE_WASH: FINE_WASH_DEVICE_PARAMETER_TEMPLATES,
  CLEANING: CLEANING_DEVICE_PARAMETER_TEMPLATES
}

type WorkbenchLeaderTab = TeamLeaderType
type ProcessConfigCreateType = 'DEVICE_BINDING' | 'PARAMETER_RULE'
type ProductionClearanceConfirmationColumnKey = 'workplace' | 'material' | 'cleaning'
type ActiveOrderReleaseApplicationLockState =
  | 'CONFIRMED'
  | 'CONFIRMED_REFRESH_FAILED'
  | 'RECOVERED'
  | 'UNCERTAIN'

interface ProductionReportCorrectionLossDetailRow {
  reasonId: number | string
  reasonCode?: string
  reasonName: string
  quantity: number
  originalQuantity?: number
}

interface ProductionReportCorrectionMaterialRow {
  materialId: string
  materialCode?: string
  materialName?: string
  outputQuantity: number
  lossQuantity: number
  lossDetails: ProductionReportCorrectionLossDetailRow[]
  selectedDevice?: ProcessPoolTimelineSelectedDeviceVO
  selectedDevices: ProcessPoolTimelineSelectedDeviceVO[]
  deviceParameterReadings: ProductionReportCorrectionParameterRow[]
}

interface ProductionReportCorrectionParameterRow extends DeviceParameterRanges {
  decimalScale?: number
  deviceId: string
  deviceCode?: string
  deviceName?: string
  parameterCode: string
  parameterName?: string
  standardText?: string
  unit?: string
  value?: number | string
  originalValue?: number | string
  textValue?: string
  valueType?: string
  optionValues?: string[]
  displayConfig?: Record<string, unknown>
  lowerLimit?: number | string
  upperLimit?: number | string
  parameterStatus?: 'NORMAL' | 'BELOW_LOWER' | 'ABOVE_UPPER' | 'OUT_OF_RANGE'
}

interface PqcInspectionCorrectionItemRow {
  itemCode: string
  itemName?: string
  selectedEquipmentId?: number
  selectedEquipmentNumber?: string
  standardLowerLimit?: number | string
  standardUpperLimit?: number | string
  standardPrecision?: number
  resultType?: string
  sampleValuesText: string
  sampleQuantity: number
}

interface ProductionReportCorrectionPreviewItem {
  key: string
  label: string
  beforeValue: string
  afterValue: string
}

const props = withDefaults(
  defineProps<{
    leaderType?: TeamLeaderType
    showLeaderTypeTabs?: boolean
    showPqcModuleTabs?: boolean
    showProductionModuleTabs?: boolean
    title?: string
    subtitle?: string
  }>(),
  {
    leaderType: 'PRODUCTION',
    showLeaderTypeTabs: false,
    showPqcModuleTabs: false,
    showProductionModuleTabs: false,
    title: '工序池班组长工作台',
    subtitle: '负责生产报工确认、生产订单执行跟进、异常上报和班组配置中心维护'
  }
)

const abnormalFormRef = ref()
const activeLeaderTab = ref<WorkbenchLeaderTab>(props.leaderType)
const router = useRouter()
const receivingPqcCorrection = ref(false)
const receivePqcCorrection = async (applicationId: number | string) => {
  if (!requireWritableHandoff()) return
  if (receivingPqcCorrection.value) return
  receivingPqcCorrection.value = true
  try {
    const taskId = await receivePqcReleaseCorrection(String(applicationId))
    await router.push({ path: '/user/profile', query: { tab: 'workbench', releaseCorrectionTaskId: taskId } })
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : String(error))
  } finally { receivingPqcCorrection.value = false }
}
const route = useRoute()
const handoffReadOnly = computed(() => route.query.handoffReadOnly === '1')
const requireWritableHandoff = () => {
  if (handoffReadOnly.value) {
    ElMessage.warning('当前为原轮次只读查看，请返回正常工作台办理。')
    return false
  }
  return true
}
const activePqcModuleTab = ref<'personnel' | 'management' | 'equipment' | 'detail' | 'history'>(
  props.showPqcModuleTabs && !Object.keys(route.query).length
    ? preferredOption('leader.inspectionTab', ['personnel', 'management', 'history'] as const, 'management')
    : 'management'
)
const activeProductionModuleTab = ref<
  'personnel' | 'report' | 'reportHistory' | 'internalReports' | 'activeOrder'
>('report')

const getDefaultSubmissionDate = () => formatDate(new Date(), 'YYYY-MM-DD')
const getInitialSubmissionDate = (_leaderType: TeamLeaderType) => undefined
const loading = ref(false)
const detailLoading = ref(false)
const reviewSubmitting = ref(false)
const abnormalSubmitting = ref(false)
const maintenanceSubmitting = ref(false)
const activeOrderLoading = ref(false)
const activeOrderRebuildSubmittingId = ref<number | string>()
const activeOrderVersionUpgradeSubmittingId = ref<number | string>()
const activeOrderSimulationSubmittingId = ref<number | string>()
const activeOrderTestResetSubmitting = ref(false)
const activeOrderTestDataSubmitting = ref(false)
const activeOrderTestDataSet = ref<1 | 2>(1)
const activeOrderTestDataReceipt = ref<{ success: boolean; warning?: boolean; message: string }>()
const activeOrderTestResetReceipt = ref<{ state: 'success' | 'rejected' | 'unknown'; message: string }>()
const activeOrderTestResetBlocked = computed(() =>
  !testModeEnabled.value ||
  activeOrderTestResetSubmitting.value ||
  maintenanceSubmitting.value ||
  activeOrderSimulationSubmittingId.value !== undefined ||
  teamLeaderDataCleanupSubmitting.value ||
  activeOrderRebuildSubmittingId.value !== undefined ||
  activeOrderVersionUpgradeSubmittingId.value !== undefined ||
  releaseApplicationSubmittingId.value !== undefined ||
  abnormalSubmitting.value
)
const teamLeaderDataCleanupSubmitting = ref(false)
const correctionSubmitting = ref(false)
const detailVisible = ref(false)
const reviewVisible = ref(false)
const correctionVisible = ref(false)
const activeOrderDeviationTarget = ref<TeamLeaderActiveOrderRespVO>()
const activeOrderAddDialogVisible = ref(false)
const abnormalDialogVisible = ref(false)
const loadError = ref('')
const submissionTotal = ref(0)
const submissionList = ref<ProcessPoolTimelineEventVO[]>([])
const submissionMaterialNameCache = ref<Record<string, string>>({})
const detail = ref<ProcessPoolTimelineDetailVO>()
const inspectionViewer = ref<InstanceType<typeof RouteSopPreviewDialog>>()
const reviewEvent = ref<ProcessPoolTimelineEventVO>()
const correctionEvent = ref<ProcessPoolTimelineEventVO>()
const isReturnedLossOnly = (event?: ProcessPoolTimelineEventVO) =>
  event?.submissionReviewStatus === 'REJECTED' && event.outputQuantity === 0 && Number(event.lossQuantity) > 0
const correctionCredentialType = ref<'PIN' | 'PASSWORD'>()
const correctionGuard = createFormalActionGuard(() => JSON.stringify([
  approvalInvalidation.syncSession().key, route.fullPath
]))
const resetCorrectionContext = () => {
  correctionGuard.invalidate()
  correctionSubmitting.value = false
  correctionForm.signaturePassword = ''
}
watch(correctionVisible, (visible) => {
  if (!visible) resetCorrectionContext()
}, { flush: 'sync' })
watch(() => route.fullPath, () => {
  resetCorrectionContext()
  correctionVisible.value = false
}, { flush: 'sync' })
watch(() => approvalInvalidation.syncSession().key, () => {
  resetCorrectionContext()
  correctionVisible.value = false
}, { flush: 'sync' })
onBeforeUnmount(resetCorrectionContext)
onDeactivated(resetCorrectionContext)
const activeOrderOptions = ref<TeamLeaderActiveOrderRespVO[]>([])
const activeOrderTotal = ref(0)
const activeOrderVersionUpgradeDialogVisible = ref(false)
const activeOrderVersionUpgradePreview = ref<TeamLeaderActiveOrderVersionUpgradePreviewRespVO>()
const activeOrderVersionUpgradeReason = ref('')
const activeOrderVersionUpgradeConfirmRestart = ref(false)
const activeOrderCandidateOptions = ref<TeamLeaderActiveOrderCandidateRespVO[]>([])
const activeOrderSelectedCandidate = ref<TeamLeaderActiveOrderCandidateRespVO>()
const activeOrderMaterialSelections = ref<Record<string, string>>({})
watch(activeOrderSelectedCandidate, () => { activeOrderMaterialSelections.value = {} }, { flush: 'sync' })
const activeOrderCandidateKeyword = ref('')
const activeOrderCandidateLoading = ref(false)
const activeOrderCandidateError = ref('')
const activeOrderErpCode = ref('')
const activeOrderErpSyncing = ref(false)
const activeOrderSyncedCandidates = ref<TeamLeaderActiveOrderCandidateRespVO[]>([])
let activeOrderCandidateRequest = 0
const releaseApplicationSubmittingId = ref<number | string>()
const releaseApplicationErrorMessage = ref('')
const releaseApplicationErrorOrder = ref<TeamLeaderActiveOrderRespVO>()
const releaseApplicationIdempotencyKeys = new Map<number | string, string>()
const releaseApplicationLocks = reactive(new Map<number | string, ActiveOrderReleaseApplicationLockState>())
const releaseApplicationUncertainMessage = ref('')
const processConfigRows = ref<TeamLeaderProcessConfigRowRespVO[]>([])
const processConfigDisplayRows = ref<TeamLeaderProcessConfigRowRespVO[]>([])
const responsibleRouteRows = ref<TeamLeaderResponsibleRouteRespVO[]>([])
const teamDeviceOptions = ref<TeamDeviceRespVO[]>([])
const processConfigLoading = ref(false)
const processConfigSubmitting = ref(false)
const processConfigCreateDialogVisible = ref(false)
const processConfigDeviceDialogVisible = ref(false)
const processConfigParameterDialogVisible = ref(false)
const roughWashParameterDialogVisible = ref(false)
const activeCleaningWashProcessConfig = ref<CleaningWashProcessConfig>()
const processConfigSelectedRow = ref<TeamLeaderProcessConfigRowRespVO>()
const processConfigSelectedDevice = ref<TeamLeaderProcessConfigDeviceVO>()
const processConfigEditingParameter = ref<TeamLeaderProcessConfigParameterVO>()
const PROCESS_CONFIG_TABLE_KEY = 'mes.processPool.teamLeader.processConfig'
const processConfigQuery = reactive<TeamLeaderProcessConfigListReqVO & { pageNo?: number }>({
  pageNo: 1
})
const processConfigFilterDefinitions: ListMultiFilterDefinition[] = [
  {
    key: 'route',
    label: '工艺路线',
    type: 'text',
    queryParamKey: 'routeKeyword',
    operators: ['contains'],
    placeholder: '请输入路线编码或名称'
  },
  {
    key: 'process',
    label: '工序',
    type: 'text',
    queryParamKey: 'processKeyword',
    operators: ['contains'],
    placeholder: '请输入工序编码或名称'
  },
  {
    key: 'lossReason',
    label: '损耗原因',
    type: 'text',
    queryParamKey: 'lossReasonKeyword',
    operators: ['contains'],
    placeholder: '请输入损耗原因描述'
  },
  {
    key: 'device',
    label: '映射设备',
    type: 'text',
    queryParamKey: 'deviceKeyword',
    operators: ['contains'],
    placeholder: '请输入设备编码或名称'
  },
  {
    key: 'parameter',
    label: '设备参数标准',
    type: 'text',
    queryParamKey: 'parameterKeyword',
    operators: ['contains'],
    placeholder: '请输入参数编码或名称'
  }
]
const lossReasonSubmitting = ref(false)
const lossReasonMaintenanceDialogVisible = ref(false)
const lossReasonDialogMode = ref<'idle' | 'create' | 'edit'>('idle')
const lossReasonMaintenanceRouteProcessId = ref<number>()
const lossReasonEditingReasonId = ref<number>()
const productionReportApproveIdempotencyState = ref<{ requestIdentity: string; key: string }>()
const reviewDialogMode = ref<'REVIEW' | 'REJECTION' | 'APPROVAL' | 'WITHDRAWAL' | 'CLOSE_WRONG_EMPLOYEE'>('REVIEW')
const configuredDefectReasonOptions = ref<
  Array<{ reasonType: string; reasonCode: string; reasonName: string }>
>([])
const productionPersonnelActiveTab = ref('productionPersonnel')
const teamRosterImportRef = ref<InstanceType<typeof TeamRosterImportDialog>>()
const productionPersonnelAddDialogVisible = ref(false)
const productionPersonnelDialogError = ref('')
const PRODUCTION_PERSONNEL_DIALOG_ERROR_DURATION = 6000
let productionPersonnelDialogErrorTimer: ReturnType<typeof setTimeout> | undefined
const productionPersonnelLoading = ref(false)
const productionPersonnelSubmitting = ref(false)
const formalCandidateLoading = ref(false)
const productionPersonnelRows = ref<TeamProductionEmployeeRespVO[]>([])
const foldedProductionPersonnelIds = ref(new Set<string>())
const formalEmployeeCandidateOptions = ref<TeamFormalEmployeeCandidateRespVO[]>([])
const pqcPersonnelAddDialogVisible = ref(false)
const pqcProjectNotificationsVisible = ref(false)
const pqcPersonnelLoading = ref(false)
const pqcPersonnelSubmitting = ref(false)
const pqcCandidateLoading = ref(false)
const pqcPersonnelRows = ref<TeamPqcPersonnelRespVO[]>([])
const pqcCandidateOptions = ref<TeamFormalEmployeeCandidateRespVO[]>([])

const productionPersonnelQuery = reactive({
  pageNo: 1,
  pageSize: 10
})
const productionPersonnelFilterDefinitions: any[] = []
const productionPersonnelQuickFilterState = reactive({})
const productionPersonnelOperatorOptions: any[] = []
const productionPersonnelColumns: any[] = [
  { key: 'displayName', label: '显示名', visible: true },
  { key: 'employeeType', label: '来源', visible: true },
  { key: 'enabled', label: '状态', visible: true }
]
const activeOrderQuery = reactive({
  pageNo: 1,
  pageSize: 20
})
const activeOrderFilterDefinitions: any[] = []
const activeOrderQuickFilterState = reactive({})
const activeOrderOperatorOptions: any[] = []
const activeOrderColumnDefaults: UserTableColumnDefinition[] = [
  { key: 'workOrderCode', label: '生产订单号', visible: true },
  { key: 'batchCode', label: '批次号', visible: true },
  { key: 'productName', label: '产品名称', visible: true },
  { key: 'routeName', label: '路线名称', visible: true },
  { key: 'erpFixedQuantitySnapshot', label: '订单数量', visible: true },
  { key: 'productionProgressPercent', label: '生产进度', visible: true },
  { key: 'inspectionProgressPercent', label: '检验进度', visible: true },
  { key: 'releaseApplicationStatus', label: '放行申请', visible: true },
  { key: 'pendingNonconformanceReviews', label: '不合格评审责任人', visible: true },
  { key: 'joinedAt', label: '加入时间', visible: true }
]
const activeOrderColumnControl = useUserTableColumns('mes.processPool.teamLeader.activeOrders', activeOrderColumnDefaults, { reorderable: true })
const pqcPersonnelQuery = reactive({
  pageNo: 1,
  pageSize: 10
})
const pqcPersonnelFilterDefinitions: any[] = []
const pqcPersonnelQuickFilterState = reactive({})
const pqcPersonnelOperatorOptions: any[] = []
const pqcPersonnelColumns: any[] = [
  { key: 'displayName', label: 'PQC检验员', visible: true },
  { key: 'username', label: '账号', visible: true },
  { key: 'enabled', label: '状态', visible: true }
]
const pqcDetailQuery = reactive({
  pageNo: 1,
  pageSize: 10
})
const pqcDetailFilterDefinitions: any[] = []
const pqcDetailQuickFilterState = reactive({})
const pqcDetailOperatorOptions: any[] = []
const pqcDetailColumns: any[] = [
  { key: 'itemName', label: '检验项目', visible: true },
  { key: 'inspectionTask', label: '检验类型/轮次', visible: true },
  { key: 'selectedEquipmentName', label: '检验设备', visible: true },
  { key: 'selectedEquipmentNumber', label: '设备编号', visible: true },
  { key: 'inspectionQuantity', label: '检验数量', visible: true },
  { key: 'lossQuantity', label: '损耗数量', visible: true },
  { key: 'standardText', label: '接收标准', visible: true },
  { key: 'inspectionMethod', label: '检验方法', visible: true },
  { key: 'sampleValues', label: '样本值', visible: true },
  { key: 'judgement', label: '判定', visible: true }
]
const SUBMISSION_TABLE_KEY = 'mes.processPool.teamLeader.submissions'
const PRODUCTION_SUBMISSION_TABLE_KEY = `${SUBMISSION_TABLE_KEY}.production.clearance-columns-v2`
const PRODUCTION_REPORT_HISTORY_TABLE_KEY = `${SUBMISSION_TABLE_KEY}.productionHistory.reject-v1`
const PQC_SUBMISSION_TABLE_KEY = `${SUBMISSION_TABLE_KEY}.pqc`
const PQC_FORM_HISTORY_TABLE_KEY = `${PQC_SUBMISSION_TABLE_KEY}.history`
const submissionQuickFilterDefinitions: any[] = []
const submissionQuickFilterState = reactive({})
const submissionOperatorOptions: any[] = []
const productionSubmissionDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'submittedAt', label: '提交签名', minWidth: 188 },
  { key: 'process', label: '工序', minWidth: 150 },
  { key: 'reportQuantity', label: '报工数量', minWidth: 110 },
  { key: 'workOrderQuantity', label: '订单总量', minWidth: 110 },
  { key: 'processReportedQuantity', label: '工单历次累计报工', minWidth: 160 },
  { key: 'reportLossQuantity', label: '损耗量', minWidth: 110 },
  { key: 'workOrder', label: '生产订单', minWidth: 160 },
  { key: 'operation', label: '操作', width: 190, hideable: false, business: false }
]
const productionReportHistoryDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'submittedAt', label: '提交签名', minWidth: 188 },
  { key: 'process', label: '工序', minWidth: 150 },
  { key: 'reportQuantity', label: '报工数量', minWidth: 110 },
  { key: 'workOrderQuantity', label: '订单总量', minWidth: 110 },
  { key: 'processReportedQuantity', label: '工单历次累计报工', minWidth: 160 },
  { key: 'reportLossQuantity', label: '损耗量', minWidth: 110 },
  { key: 'workOrder', label: '生产订单', minWidth: 160 },
  { key: 'approvedAt', label: '审核签名', minWidth: 188 },
  { key: 'reviewStatus', label: '处理结果', minWidth: 120 },
  { key: 'reviewRemark', label: '处理说明', minWidth: 220 },
  { key: 'operation', label: '操作', width: 110, hideable: false, business: false }
]
const pqcSubmissionDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'submittedAt', label: '提交签名', minWidth: 188 },
  { key: 'process', label: '工序', minWidth: 150 },
  { key: 'inspectionItems', label: '检验项目', minWidth: 190 },
  { key: 'inspectionTask', label: '检验类型/轮次', minWidth: 150, hideable: false },
  { key: 'workOrder', label: '生产订单', minWidth: 160 },
  { key: 'completionQuantity', label: '检验数量', minWidth: 130 },
  { key: 'lossQuantity', label: '损耗数量', minWidth: 120 },
  { key: 'pqcResult', label: '检验结果', minWidth: 160 },
  { key: 'product', label: '产品', minWidth: 180 },
  { key: 'operation', label: '操作', width: 360, hideable: false, business: false }
]
const pqcFormHistoryDefaultColumns: UserTableColumnDefinition[] = [
  ...pqcSubmissionDefaultColumns.filter(
    (column) => column.key !== 'operation' && column.key !== 'inspectionItems'
  ),
  { key: 'approvedAt', label: '审核签名', minWidth: 188 },
  { key: 'operation', label: '操作', width: 110, hideable: false, business: false }
]
const productionSubmissionColumnControl = useUserTableColumns(
  PRODUCTION_SUBMISSION_TABLE_KEY,
  productionSubmissionDefaultColumns
)
const productionReportHistoryColumnControl = useUserTableColumns(
  PRODUCTION_REPORT_HISTORY_TABLE_KEY,
  productionReportHistoryDefaultColumns
)
const pqcSubmissionColumnControl = useUserTableColumns(
  PQC_SUBMISSION_TABLE_KEY,
  pqcSubmissionDefaultColumns
)
const pqcFormHistoryColumnControl = useUserTableColumns(
  PQC_FORM_HISTORY_TABLE_KEY,
  pqcFormHistoryDefaultColumns
)
const pqcDetailSourceTab = ref<'management' | 'history'>()
const isPqcFormHistoryTab = computed(
  () => activeLeaderTab.value === 'PQC' &&
    (activePqcModuleTab.value === 'history' ||
      (activePqcModuleTab.value === 'detail' && pqcDetailSourceTab.value === 'history'))
)
const activeSubmissionColumnControl = computed(() =>
  activeLeaderTab.value === 'PQC'
    ? isPqcFormHistoryTab.value
      ? pqcFormHistoryColumnControl
      : pqcSubmissionColumnControl
    : activeProductionModuleTab.value === 'reportHistory'
      ? productionReportHistoryColumnControl
      : productionSubmissionColumnControl
)
const submissionColumnSaving = computed(() => activeSubmissionColumnControl.value.saving.value)
const submissionColumns = computed<UserTableColumnState[]>(
  () => activeSubmissionColumnControl.value.columns.value
)
const isSubmissionColumnVisible = (key: string) =>
  submissionColumns.value.some((column) => column.key === key) &&
  activeSubmissionColumnControl.value.isColumnVisible(key)
const getSubmissionColumnWidthString = (key: string, fallback?: number) =>
  activeSubmissionColumnControl.value.getColumnWidthString(key, fallback)
const getSubmissionColumnMinWidthString = (key: string, fallback?: number) =>
  activeSubmissionColumnControl.value.getColumnMinWidthString(key, fallback)
const handleSubmissionHeaderDragend = async (newWidth: number, oldWidth: number, column: any) => {
  await activeSubmissionColumnControl.value.handleHeaderDragend(newWidth, oldWidth, column)
}
const saveSubmissionColumnConfig = async () => {
  await activeSubmissionColumnControl.value.saveConfig()
}
const resetSubmissionColumnConfig = async () => {
  await activeSubmissionColumnControl.value.resetConfig()
}

const showLeaderTypeTabs = computed(() => props.showLeaderTypeTabs)
const showPqcModuleTabs = computed(() => props.showPqcModuleTabs && activeLeaderTab.value === 'PQC')
const showPqcDetailAsTab = computed(
  () => activeLeaderTab.value === 'PQC' && showPqcModuleTabs.value
)
const showProductionModuleTabs = computed(
  () => props.showProductionModuleTabs && activeLeaderTab.value === 'PRODUCTION'
)
const pageTitle = computed(() => props.title)
const pageSubtitle = computed(() => props.subtitle)
const isProductionLeader = computed(() => activeLeaderTab.value === 'PRODUCTION')
const showProductionPersonnelModule = computed(
  () =>
    isProductionLeader.value &&
    (!showProductionModuleTabs.value || activeProductionModuleTab.value === 'personnel')
)
const showProductionReportModule = computed(
  () =>
    isProductionLeader.value &&
    (!showProductionModuleTabs.value || activeProductionModuleTab.value === 'report')
)
const showProductionReportHistoryModule = computed(
  () =>
    isProductionLeader.value &&
    showProductionModuleTabs.value &&
    activeProductionModuleTab.value === 'reportHistory'
)
const internalReporting = useInternalReporting(() => showProductionModuleTabs.value)
const showInternalReports = computed(
  () =>
    internalReporting.value === true &&
    showProductionModuleTabs.value &&
    !handoffReadOnly.value &&
    activeProductionModuleTab.value === 'internalReports'
)
const isProductionReportHistoryTab = computed(
  () => isProductionLeader.value && activeProductionModuleTab.value === 'reportHistory'
)
const showProductionActiveOrderModule = computed(
  () =>
    isProductionLeader.value &&
    (!showProductionModuleTabs.value || activeProductionModuleTab.value === 'activeOrder')
)
const showProductionProcessConfigModule = computed(
  () => false
)
const showProductionConfigModule = computed(
  () => isProductionLeader.value && !showProductionModuleTabs.value
)
const showPqcPersonnelModule = computed(
  () =>
    activeLeaderTab.value === 'PQC' &&
    (!showPqcModuleTabs.value || activePqcModuleTab.value === 'personnel')
)
const showPqcFormHistoryModule = computed(
  () =>
    activeLeaderTab.value === 'PQC' &&
    showPqcModuleTabs.value &&
    activePqcModuleTab.value === 'history'
)
const showPqcManagementModule = computed(
  () =>
    showProductionReportModule.value ||
    showProductionReportHistoryModule.value ||
    showPqcFormHistoryModule.value ||
    (activeLeaderTab.value === 'PQC' &&
      (!showPqcModuleTabs.value ||
        activePqcModuleTab.value === 'management' ||
        pqcDetailSourceTab.value !== undefined))
)
const showLegacyDailyCloseDashboardModule = computed(
  () => isProductionLeader.value && !showProductionModuleTabs.value
)
const showPqcDetailModule = computed(
  () => showPqcDetailAsTab.value && activePqcModuleTab.value === 'detail'
)
const employeeColumnLabel = computed(() => (activeLeaderTab.value === 'PQC' ? 'PQC检验员' : '员工'))
const completionQuantityColumnLabel = computed(() =>
  activeLeaderTab.value === 'PQC' ? '检验数量' : '完成数量'
)
const detailDrawerTitle = computed(() =>
  activeLeaderTab.value === 'PQC' ? 'PQC检验员提交详情' : '员工提交详情'
)
const dailyClosePendingReviewCount = computed(
  () =>
    submissionList.value.filter(
      (row) => !row.submissionReviewStatus || row.submissionReviewStatus === 'PENDING'
    ).length
)
const dailyCloseRejectedCount = computed(
  () => submissionList.value.filter((row) =>
    row.submissionReviewStatus === 'REJECTED' && row.productionReportLocked !== true
  ).length
)
const dailyCloseOpenItemCount = computed(
  () =>
    dailyClosePendingReviewCount.value + dailyCloseRejectedCount.value + (loadError.value ? 1 : 0)
)
const dailyCloseStatusType = computed(() =>
  loadError.value || dailyCloseOpenItemCount.value > 0 ? 'warning' : 'success'
)
const dailyCloseStatusText = computed(() => {
  if (loadError.value) return '加载阻塞'
  return dailyCloseOpenItemCount.value > 0 ? '待处理' : '可日结'
})
const dailyCloseSummaryCards = computed(() => [
  {
    key: 'pending-review',
    label: '待复核提交',
    value: dailyClosePendingReviewCount.value,
    hint: '来自当前筛选提交列表，未判定记录不得日结'
  },
  {
    key: 'rejected-review',
    label: '复核不正确',
    value: dailyCloseRejectedCount.value,
    hint: '仅统计仍可办理的退回记录，普通驳回请线下核对'
  },
  {
    key: 'active-orders',
    label: '活跃订单',
    value: activeOrderTotal.value,
    hint: '来自活跃订单池，日结前需确认订单完成和异常状态'
  },
  {
    key: 'load-blocker',
    label: '加载阻塞',
    value: loadError.value ? 1 : 0,
    hint: loadError.value || '当前看板数据已加载'
  }
])
const visibleProductionPersonnelRows = computed(() =>
  productionPersonnelRows.value.filter(row => !foldedProductionPersonnelIds.value.has(String(row.id)))
)
const foldedProductionPersonnelRows = computed(() =>
  productionPersonnelRows.value.filter(row => foldedProductionPersonnelIds.value.has(String(row.id)))
)
const productionPersonnelTotal = computed(() => visibleProductionPersonnelRows.value.length)
const pagedProductionPersonnelRows = computed(() => {
  const pageNo = Math.max(1, Number(productionPersonnelQuery.pageNo) || 1)
  const pageSize = Math.max(1, Number(productionPersonnelQuery.pageSize) || 10)
  const start = (pageNo - 1) * pageSize
  return visibleProductionPersonnelRows.value.slice(start, start + pageSize)
})
const foldProductionPersonnel = (row: TeamProductionEmployeeRespVO) => {
  foldedProductionPersonnelIds.value.add(String(row.id))
  const maxPage = Math.max(1, Math.ceil(productionPersonnelTotal.value / productionPersonnelQuery.pageSize))
  productionPersonnelQuery.pageNo = Math.min(productionPersonnelQuery.pageNo, maxPage)
}
const restoreProductionPersonnel = (row: TeamProductionEmployeeRespVO) => {
  foldedProductionPersonnelIds.value.delete(String(row.id))
  const index = visibleProductionPersonnelRows.value.findIndex(item => String(item.id) === String(row.id))
  productionPersonnelQuery.pageNo = Math.floor(index / productionPersonnelQuery.pageSize) + 1
}
const restoreAllProductionPersonnel = () => {
  foldedProductionPersonnelIds.value.clear()
  productionPersonnelQuery.pageNo = 1
}
const handoffActiveOrderAnchor = ref<string>()
const pqcPersonnelTotal = computed(() => pqcPersonnelRows.value.length)
const pagedPqcPersonnelRows = computed(() => {
  const pageNo = Math.max(1, Number(pqcPersonnelQuery.pageNo) || 1)
  const pageSize = Math.max(1, Number(pqcPersonnelQuery.pageSize) || 10)
  const start = (pageNo - 1) * pageSize
  return pqcPersonnelRows.value.slice(start, start + pageSize)
})

const canReviewSubmission = (row: ProcessPoolTimelineEventVO) =>
  route.query.handoffReadOnly !== '1' &&
  !(isProductionReportHistoryTab.value || isPqcFormHistoryTab.value) &&
  !isProductionLeader.value &&
  !row.released &&
  !row.nonconformanceReviewPending &&
  row.submissionReviewStatus !== 'APPROVED' &&
  row.processInspectionAggregationStatus !== 'AGGREGATED' &&
  Boolean(row.id)

const canOpenPqcSubmissionNonconformanceReview = (row: ProcessPoolTimelineEventVO) =>
  canReviewSubmission(row) && Boolean(row.activeOrderId)

const isSubmissionOrderFrozen = (row: ProcessPoolTimelineEventVO) =>
  row.nonconformanceReviewPending === true || (isProductionLeader.value && row.temporaryFrozen === true)

const isActiveOrderFrozen = (row: TeamLeaderActiveOrderRespVO) =>
  row.temporaryFrozen === true || Boolean(row.pendingNonconformanceReviews?.length)

const requiresOwnProductionReturnCorrection = (row: ProcessPoolTimelineEventVO) => {
  if (!isProductionLeader.value || row.submissionReviewStatus !== 'REJECTED') return false
  const payload = parsePqcOriginalPayload(row.originalPayloadJson)
  const raw = payload && isRecord(payload.rawPayload) ? payload.rawPayload : payload
  return raw?.signatureIdentityDomain === 'SYSTEM_USER'
}

const loadProductionCorrectionCredentialType = async (event: ProcessPoolTimelineEventVO) => {
  if (!requiresOwnProductionReturnCorrection(event)) return undefined
  const settings = await getProductionReportCorrectionSignatureSettings(event.id)
  if (settings.credentialType !== 'PIN' && settings.credentialType !== 'PASSWORD') {
    throw new Error('原员工电子签名方式无效，请重新打开整改记录')
  }
  return settings.credentialType
}

// 完工只读与最终放行是不同状态；生产报工只有明确未锁定时才允许操作。
const isProductionReportOpen = (row: ProcessPoolTimelineEventVO) =>
  row.productionReportLocked === false

const canCorrectSubmission = (row: ProcessPoolTimelineEventVO) =>
  checkPermi(['mes:pro-process-pool:event-revision:update']) &&
  route.query.handoffReadOnly !== '1' &&
  !isPqcFormHistoryTab.value &&
  !row.released &&
  !(row.reportAllocations || []).some((allocation) => allocation.released) &&
  (!isProductionLeader.value || isProductionReportOpen(row)) &&
  Boolean(row.id)

const canManageProductionReport = (row: ProcessPoolTimelineEventVO) =>
  route.query.handoffReadOnly !== '1' && isProductionLeader.value &&
  !isProductionReportHistoryTab.value && isProductionReportOpen(row) &&
  !row.released && !(row.reportAllocations || []).some((allocation) => allocation.released) &&
  Boolean(row.id)

const canDeleteOrphanSubmission = (row: ProcessPoolTimelineEventVO) =>
  activeProductionModuleTab.value === 'report' && canManageProductionReport(row)

const canApproveProductionSubmission = (row: ProcessPoolTimelineEventVO) =>
  canManageProductionReport(row) &&
  row.submissionReviewStatus !== 'APPROVED' && row.submissionReviewStatus !== 'REJECTED'

const batchApprovalVisible = ref(false)
type BatchReviewAction = SubmissionReviewStatus | 'WITHDRAWAL'
const batchReviewStatus = ref<BatchReviewAction>('APPROVED')
const openBatchReview = (status: BatchReviewAction) => {
  const selected = selectedApprovalRows.value
  if (status === 'WITHDRAWAL') {
    if (!selected.length || !selected.every(canWithdrawProductionApproval)) {
      ElMessage.warning('所选报工已不可撤回，请刷新后重新选择')
      return
    }
  } else if (isProductionLeader.value && !selected.every(canApproveProductionSubmission)) {
    ElMessage.warning('所选报工已不可批准，请刷新后重新选择')
    return
  } else if (!isProductionLeader.value && !selected.every(canReviewSubmission)) {
    ElMessage.warning('所选检验记录已不可复核，请刷新后重新选择')
    return
  } else if (!selected.length || !selected.every(inApprovalRange)) {
    ElMessage.warning('请重新勾选当前检验范围内的提交')
    return
  }
  batchReviewStatus.value = status
  batchApprovalVisible.value = true
}
const selectedApprovalRows = ref<ProcessPoolTimelineEventVO[]>([])
const showBatchWithdrawal = computed(() => showProductionReportHistoryModule.value &&
  !handoffReadOnly.value && checkPermi(['mes:pro-process-pool-team-leader:review']))
const showBatchApproval = computed(() => !handoffReadOnly.value &&
  !isProductionReportHistoryTab.value && !isPqcFormHistoryTab.value &&
  (showProductionReportModule.value || (activeLeaderTab.value === 'PQC' && showPqcManagementModule.value)))
const approvalTable = ref<{ clearSelection: () => void }>()
const pqcApprovalRange = ref<string | typeof ALL_PQC_RANGES>(ALL_PQC_RANGES)
const approvalRangeKey = (row: ProcessPoolTimelineEventVO) => JSON.stringify([row.activeOrderId, row.batchRangeName])
const pqcApprovalRanges = computed(() => {
  if (activeLeaderTab.value !== 'PQC' || !submissionList.value.some(row => row.batchRangeName)) return []
  const options = new Map<string, string>()
  for (const row of submissionList.value) {
    options.set(approvalRangeKey(row), `${row.workOrderCode} · ${row.batchRangeName || '不分段'}（订单 ${row.activeOrderId}）`)
  }
  return Array.from(options, ([key, label]) => ({ key, label }))
})
const inApprovalRange = (row: ProcessPoolTimelineEventVO) =>
  pqcApprovalRange.value === ALL_PQC_RANGES || approvalRangeKey(row) === pqcApprovalRange.value
const clearApprovalSelection = () => {
  selectedApprovalRows.value = []
  approvalTable.value?.clearSelection()
}
const canBatchApproveSubmission = (row: ProcessPoolTimelineEventVO) => {
  if (isProductionLeader.value) {
    return isProductionReportHistoryTab.value ? canWithdrawProductionApproval(row) : canApproveProductionSubmission(row)
  }
  return inApprovalRange(row) && isSubmissionHead(row) && canReviewSubmission(row)
}
const refreshBatchApprovedSubmissions = async () => {
  await Promise.all([refreshSubmissionList(), ...(isProductionLeader.value ? [handleRefreshActiveOrders()] : [])])
}
const resetBatchApproval = () => {
  pqcApprovalRange.value = ALL_PQC_RANGES
  selectedApprovalRows.value = []
  batchApprovalVisible.value = false
}
watch([activeLeaderTab, activeProductionModuleTab], resetBatchApproval)

const canRejectProductionSubmission = (row: ProcessPoolTimelineEventVO) =>
  canManageProductionReport(row) && row.submissionReviewStatus !== 'REJECTED'

// 历史可见范围大于本人复核范围。只有原批准人可以签名撤回，历史页不开放普通驳回或修改。
const canWithdrawProductionApproval = (row: ProcessPoolTimelineEventVO) =>
  isProductionReportHistoryTab.value && !handoffReadOnly.value &&
  checkPermi(['mes:pro-process-pool-team-leader:review']) &&
  currentUser.getUser.id > 0 && String(row.submissionReviewLeaderUserId) === String(currentUser.getUser.id) &&
  Boolean(row.id) && row.submissionReviewStatus === 'APPROVED' &&
  isProductionReportOpen(row) && !isSubmissionOrderFrozen(row) &&
  !row.released && !row.reportAllocations?.some(line => line.released)

const canCloseWrongEmployeeReturn = (row: ProcessPoolTimelineEventVO) =>
  isProductionReportHistoryTab.value && !handoffReadOnly.value &&
  checkPermi(['mes:pro-process-pool-team-leader:review']) &&
  currentUser.getUser.id > 0 && String(row.submissionReviewLeaderUserId) === String(currentUser.getUser.id) &&
  Boolean(row.id) && row.submissionReviewStatus === 'REJECTED' &&
  row.expectedReviews?.some(review => String(review.eventId) === String(row.id) &&
    review.reviewStatus === 'REJECTED' && review.reviewRound === 0) === true &&
  isProductionReportOpen(row) && !isSubmissionOrderFrozen(row) && !row.released && !row.reportAllocations?.length

const hasSubmissionOperation = (row: ProcessPoolTimelineEventVO) =>
  // 非生产报工保留详情入口；生产报工显示批准或驳回操作。
  !isProductionLeader.value ||
  canCorrectSubmission(row) ||
  canApproveProductionSubmission(row) ||
  canRejectProductionSubmission(row)

const formatSubmissionSourceEventIds = (row: ProcessPoolTimelineEventVO) => {
  const ids = [
    row.submittedEventId,
    ...(Array.isArray(row.submittedEventIds) ? row.submittedEventIds : []),
    ...(Array.isArray(row.groupedEventIds) ? row.groupedEventIds : [])
  ]
  return Array.from(new Set(ids
    .map((id) => Number(id))
    .filter((id) => Number.isFinite(id) && id > 0)
    .map((id) => String(id))))
    .join(' ')
}

const reviewDialogTitle = computed(() => {
  if (reviewDialogMode.value === 'CLOSE_WRONG_EMPLOYEE') return '员工选错，结束误报整改'
  if (reviewDialogMode.value === 'WITHDRAWAL') return '撤回生产报工批准'
  if (reviewDialogMode.value === 'APPROVAL') return '批准生产报工'
  if (reviewDialogMode.value === 'REJECTION') return '驳回生产报工'
  return '复核员工提交'
})
const reviewDialogSubmitText = computed(() => {
  if (reviewDialogMode.value === 'CLOSE_WRONG_EMPLOYEE') return '签名并结束整改'
  if (reviewDialogMode.value === 'WITHDRAWAL') return '签名并撤回批准'
  if (reviewDialogMode.value === 'APPROVAL') return '签名并批准'
  if (reviewDialogMode.value === 'REJECTION') return '确认驳回'
  return '提交复核'
})

const queryParams = reactive<TeamLeaderSubmissionPageReqVO & { pageNo: number; pageSize: number }>({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  leaderType: activeLeaderTab.value,
  submitDate: getInitialSubmissionDate(activeLeaderTab.value),
  employeeUserId: undefined,
  processId: undefined,
  deviceId: undefined,
  templateType: undefined,
  workOrderId: undefined,
  workOrderCode: undefined,
  productId: undefined,
  productKeyword: undefined,
  inspectionType: undefined,
  roundNo: undefined,
  submissionReviewStatus: undefined
})

const submissionMultiFilterDefinitions = computed<ListMultiFilterDefinition[]>(() => {
  const baseDefinitions: ListMultiFilterDefinition[] = [
    {
      key: 'submitDate',
      label: '提交日期',
      type: 'date',
      queryParamKey: 'submitDate',
      placeholder: '请选择提交日期'
    },
    ...(activeLeaderTab.value === 'PQC'
      ? [
          {
            key: 'employeeUserId',
            label: 'PQC检验员',
            type: 'text' as const,
            queryParamKey: 'employeeUserId',
            operators: ['eq' as const],
            placeholder: '员工编号'
          }
        ]
      : [
          {
            key: 'employeeUserId',
            label: '员工',
            type: 'text' as const,
            queryParamKey: 'employeeUserId',
            operators: ['eq' as const],
            placeholder: '员工编号'
          }
        ]),
    {
      key: 'processId',
      label: '工序',
      type: 'text',
      queryParamKey: 'processId',
      operators: ['eq'],
      placeholder: '工序编号'
    },
    {
      key: 'templateType',
      label: '模板类型',
      type: 'select',
      queryParamKey: 'templateType',
      options: [
        { label: '生产简化模板', value: 'PRODUCTION_SIMPLIFIED' },
        { label: 'PQC 简化模板', value: 'PQC_SIMPLIFIED' }
      ],
      placeholder: '请选择模板'
    },
    {
      key: 'workOrderCode',
      label: '生产订单',
      type: 'text',
      queryParamKey: 'workOrderCode',
      placeholder: '工单编码'
    }
  ]

  if (activeLeaderTab.value !== 'PQC') {
    return baseDefinitions
  }

  return [
    ...baseDefinitions,
    {
      key: 'productKeyword',
      label: '产品',
      type: 'text',
      queryParamKey: 'productKeyword',
      placeholder: '产品编码/名称'
    },
    {
      key: 'pqcResult',
      label: '检验结果',
      type: 'select',
      options: [
        { label: '合格', value: 'SUCCESS' },
        { label: '不合格', value: 'FAILURE' }
      ]
    },
    {
      key: 'inspectionType',
      label: '检验类型',
      type: 'select',
      queryParamKey: 'inspectionType',
      options: [
        { label: '首检', value: 'FIRST' },
        { label: '巡检', value: 'PATROL' },
        { label: '末检', value: 'FINAL' }
      ],
      placeholder: '检验类型'
    },
    {
      key: 'roundNo',
      label: '轮次',
      type: 'text',
      queryParamKey: 'roundNo',
      operators: ['eq'],
      placeholder: '轮次'
    },
    ...(activeLeaderTab.value === 'PQC' || showProductionReportModule.value ? [] : [{
      key: 'submissionReviewStatus',
      label: '复核状态',
      type: 'select',
      queryParamKey: 'submissionReviewStatus',
      options: [
        { label: '待判定', value: 'PENDING' },
        { label: '正确', value: 'APPROVED' },
        { label: '不正确', value: 'REJECTED' }
      ],
      placeholder: '复核状态'
    } as ListMultiFilterDefinition])
  ]
})

const reviewForm = reactive({
  reviewStatus: 'APPROVED' as 'APPROVED' | 'REJECTED',
  reviewRemark: '',
  problem: undefined as ReviewProblem | undefined,
  clearanceConfirmed: true,
  reviewSignaturePassword: ''
})
const pqcDetailFullyReviewed = ref(false)
watch(detail, () => { pqcDetailFullyReviewed.value = false }, { flush: 'sync' })
watch(() => route.fullPath, () => { pqcDetailFullyReviewed.value = false }, { flush: 'sync' })
const reviewBlocked = computed(() => !!reviewForm.problem?.blocked ||
  (activeLeaderTab.value === 'PQC' && (!pqcDetailFullyReviewed.value || !detail.value ||
    String(detail.value.id) !== String(reviewEvent.value?.id) ||
    pqcReviewContextKey(detail.value.expectedReviews) !== pqcReviewContextKey(reviewEvent.value?.expectedReviews))) ||
  (reviewDialogMode.value === 'APPROVAL' && !reviewForm.clearanceConfirmed))

const correctionForm = reactive({
  correctionMode: 'PRODUCTION' as 'PRODUCTION' | 'PQC',
  eventId: undefined as number | undefined,
  outputQuantity: undefined as number | undefined,
  materialDetails: [] as ProductionReportCorrectionMaterialRow[],
  lossDetails: [] as ProductionReportCorrectionLossDetailRow[],
  deviceParameterReadings: [] as ProductionReportCorrectionParameterRow[],
  pqcActualInspectionQuantity: undefined as number | undefined,
  pqcScrapQuantity: 0,
  pqcItemResults: [] as PqcInspectionCorrectionItemRow[],
  changeReason: '',
  signaturePassword: ''
})

const correctionFormRef = ref()
const correctionQuantityReduced = computed(() =>
  correctionForm.correctionMode === 'PRODUCTION' &&
  Number(correctionForm.outputQuantity) < Number(correctionEvent.value?.outputQuantity)
)
const correctionActiveMaterialKey = ref('')
const correctionActiveDeviceKeys = reactive<Record<string, string>>({})
const correctionFormRules = {
  changeReason: [{ required: true, message: '请输入修改原因', trigger: 'blur' }],
  signaturePassword: [{ required: true, message: '请输入所选签名方式的六位 PIN 码或密码', trigger: 'blur' }]
}

const correctionLossQuantity = computed(() =>
  correctionForm.lossDetails.reduce((total, item) => total + Number(item.quantity || 0), 0)
)

const syncCorrectionOutputFromMaterials = () => {
  if (!correctionForm.materialDetails.length) return
  const total = correctionForm.materialDetails.reduce((sum, item) => {
    const outputQuantity = Number(item.outputQuantity)
    return Number.isFinite(outputQuantity) ? sum + outputQuantity : sum
  }, 0)
  correctionForm.outputQuantity = Number(total.toFixed(3))
}

const resolveCorrectionMaterialKey = (materialRow: ProductionReportCorrectionMaterialRow) =>
  String(materialRow.materialId)

const formatCorrectionMaterialTabLabel = (materialRow: ProductionReportCorrectionMaterialRow) =>
  materialRow.materialName || materialRow.materialCode || `物料 ${materialRow.materialId}`

const resolveCorrectionMaterialLossTotal = (
  materialRow: ProductionReportCorrectionMaterialRow
) => {
  const detailTotal = materialRow.lossDetails.reduce((sum, item) => {
    const quantity = Number(item.quantity)
    return Number.isFinite(quantity) ? sum + quantity : sum
  }, 0)
  const lossQuantity = materialRow.lossDetails.length ? detailTotal : Number(materialRow.lossQuantity)
  return Number((Number.isFinite(lossQuantity) ? lossQuantity : 0).toFixed(3))
}

const resolveCorrectionMaterialTotalQuantity = (
  materialRow: ProductionReportCorrectionMaterialRow
) => {
  const outputQuantity = Number(materialRow.outputQuantity)
  const total =
    (Number.isFinite(outputQuantity) ? outputQuantity : 0) +
    resolveCorrectionMaterialLossTotal(materialRow)
  return Number(total.toFixed(3))
}

const syncCorrectionMaterialLossQuantity = (
  materialRow: ProductionReportCorrectionMaterialRow
) => {
  materialRow.lossQuantity = resolveCorrectionMaterialLossTotal(materialRow)
}

const resolveCorrectionDeviceKey = (deviceRow: ProcessPoolTimelineSelectedDeviceVO) =>
  String(deviceRow.deviceId || deviceRow.deviceCode || deviceRow.deviceName || 'device')

const formatCorrectionDeviceTabLabel = (deviceRow: ProcessPoolTimelineSelectedDeviceVO) =>
  deviceRow.deviceCode || deviceRow.deviceName || `设备 ${deviceRow.deviceId || '--'}`

const normalizeCorrectionOptionValues = (value: unknown): string[] => {
  if (Array.isArray(value)) {
    return value.map((item) => String(item).trim()).filter(Boolean)
  }
  if (typeof value === 'string') {
    const trimmed = value.trim()
    if (!trimmed) return []
    if (trimmed.startsWith('[')) {
      const parsed = JSON.parse(trimmed)
      if (!Array.isArray(parsed)) {
        throw new Error('设备参数选项快照必须是数组')
      }
      return parsed.map((item) => String(item).trim()).filter(Boolean)
    }
    return trimmed
      .split(/[,\n，、]/)
      .map((item) => item.trim())
      .filter(Boolean)
  }
  return []
}

const correctionParameterRows = () => [
  ...correctionForm.materialDetails.flatMap((material) => material.deviceParameterReadings),
  ...correctionForm.deviceParameterReadings
]

const setCorrectionParameterValue = (
  parameter: ProductionReportCorrectionParameterRow, value: number | string | undefined
) => {
  // Each device/code pair is one reading in the signed report, even across material tabs.
  const key = resolveCorrectionParameterSnapshotKey(parameter)
  for (const row of correctionParameterRows()) {
    if (resolveCorrectionParameterSnapshotKey(row) === key) row.value = value
  }
}

const resolveCorrectionParameterOptions = (
  parameterRow: ProductionReportCorrectionParameterRow
) => {
  const displayOptions = isRecord(parameterRow.displayConfig)
    ? parameterRow.displayConfig.optionValues ?? parameterRow.displayConfig.options
    : undefined
  const options = normalizeCorrectionOptionValues(
    parameterRow.optionValues?.length ? parameterRow.optionValues : displayOptions
  )
  const currentValue = String(parameterRow.value ?? '').trim()
  if (currentValue && !options.includes(currentValue)) {
    return [...options, currentValue]
  }
  return options
}

const normalizeCorrectionParameterSubmitValue = (
  parameterRow: ProductionReportCorrectionParameterRow
) => {
  if (parameterRow.originalValue != null && parameterRow.originalValue !== '' && (parameterRow.value == null || parameterRow.value === '' ||
      (typeof parameterRow.value === 'string' && !parameterRow.value.trim()))) {
    throw new Error(`设备参数“${parameterRow.parameterName || parameterRow.parameterCode}”不能为空`)
  }
  if (parameterRow.valueType === 'SELECT' || parameterRow.valueType === 'TEXT_STANDARD') {
    const value = String(parameterRow.value ?? '').trim()
    return value ? { textValue: value } : undefined
  }
  const value = optionalCorrectionNumber(parameterRow.value)
  if (value !== undefined && parameterRow.ranges) {
    const issue = parameterReadingError(parameterRow, value)
    if (issue) throw new Error(`设备参数“${parameterRow.parameterName || parameterRow.parameterCode}”：${issue}`)
  }
  return value === undefined ? undefined : { value }
}

const resolveCorrectionMaterialDevices = (
  materialRow: ProductionReportCorrectionMaterialRow
) => {
  const devices = materialRow.selectedDevices.length
    ? materialRow.selectedDevices
    : materialRow.selectedDevice
      ? [materialRow.selectedDevice]
      : materialRow.deviceParameterReadings.map((item) => ({
          deviceId: item.deviceId,
          deviceCode: item.deviceCode,
          deviceName: item.deviceName
        }))
  const seen = new Set<string>()
  return devices.filter((item) => {
    const key = resolveCorrectionDeviceKey(item)
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
}

const resolveCorrectionDeviceParameters = (
  materialRow: ProductionReportCorrectionMaterialRow,
  deviceRow: ProcessPoolTimelineSelectedDeviceVO
) => {
  const deviceId = Number(deviceRow.deviceId)
  const deviceCode = String(deviceRow.deviceCode || '').trim()
  return materialRow.deviceParameterReadings.filter((item) => {
    if (Number.isFinite(deviceId) && deviceId > 0) {
      return Number(item.deviceId) === deviceId
    }
    return deviceCode ? String(item.deviceCode || '').trim() === deviceCode : false
  })
}

const initializeCorrectionMaterialDeviceTabs = (
  materialRows: ProductionReportCorrectionMaterialRow[]
) => {
  correctionActiveMaterialKey.value = materialRows.length
    ? resolveCorrectionMaterialKey(materialRows[0])
    : ''
  Object.keys(correctionActiveDeviceKeys).forEach((key) => {
    delete correctionActiveDeviceKeys[key]
  })
  materialRows.forEach((materialRow) => {
    const devices = resolveCorrectionMaterialDevices(materialRow)
    if (devices.length) {
      correctionActiveDeviceKeys[resolveCorrectionMaterialKey(materialRow)] =
        resolveCorrectionDeviceKey(devices[0])
    }
  })
}

const correctionValueText = (value: unknown, unit?: string) => {
  const number = Number(value)
  if (!Number.isFinite(number)) return '--'
  const normalized = displayDecimal(number)
  return unit ? `${normalized} ${unit}` : normalized
}

const optionalCorrectionNumber = (value: unknown): number | undefined => {
  if (value === null || value === undefined || value === '') return undefined
  const number = Number(value)
  return Number.isFinite(number) ? number : undefined
}

const normalizePqcSampleText = (values: string[]) => values.join('\n')

const parsePqcSampleText = (value: string) =>
  value
    .split(/[\n,，]+/)
    .map((item) => item.trim())
    .filter(Boolean)

const correctionChangePreview = computed<ProductionReportCorrectionPreviewItem[]>(() => {
  const event = correctionEvent.value
  if (!event) return []
  if (correctionForm.correctionMode === 'PQC') {
    const { rootPayload } = resolvePqcPayloadPair(event)
    const changes: ProductionReportCorrectionPreviewItem[] = []
    const beforeInspectionQuantity = Number(
      readSubmissionPayloadValue(rootPayload, ['inspectionQuantity', 'actualInspectionQuantity'])
    )
    const afterInspectionQuantity = Number(correctionForm.pqcActualInspectionQuantity)
    if (
      Number.isFinite(beforeInspectionQuantity) &&
      Number.isFinite(afterInspectionQuantity) &&
      beforeInspectionQuantity !== afterInspectionQuantity
    ) {
      changes.push({
        key: 'PQC_ACTUAL_INSPECTION_QUANTITY',
        label: 'PQC检验数量',
        beforeValue: correctionValueText(beforeInspectionQuantity),
        afterValue: correctionValueText(afterInspectionQuantity)
      })
    }
    const beforeScrap = Number(
      readSubmissionPayloadValue(rootPayload, ['scrapQuantity', 'lossQuantity'])
    )
    const afterScrap = Number(correctionForm.pqcScrapQuantity)
    if (Number.isFinite(beforeScrap) && Number.isFinite(afterScrap) && beforeScrap !== afterScrap) {
      changes.push({
        key: 'PQC_SCRAP_QUANTITY',
        label: 'PQC损耗数量',
        beforeValue: correctionValueText(beforeScrap),
        afterValue: correctionValueText(afterScrap)
      })
    }
    const beforeItems = new Map(
      resolvePqcItemSnapshotDetails(event).map((item) => [
        item.itemCode || item.itemName || '',
        (item.sampleValues || []).join(',')
      ])
    )
    correctionForm.pqcItemResults.forEach((item) => {
      const before = beforeItems.get(item.itemCode) || ''
      const after = parsePqcSampleText(item.sampleValuesText).join(',')
      if (before !== after) {
        changes.push({
          key: `PQC_ITEM:${item.itemCode}`,
          label: item.itemName || item.itemCode,
          beforeValue: before || '--',
          afterValue: after || '--'
        })
      }
    })
    return changes
  }
  const changes: ProductionReportCorrectionPreviewItem[] = []
  const beforeOutput = Number(event.outputQuantity)
  const afterOutput = Number(correctionForm.outputQuantity)
  if (
    Number.isFinite(beforeOutput) &&
    Number.isFinite(afterOutput) &&
    beforeOutput !== afterOutput
  ) {
    changes.push({
      key: 'OUTPUT_QUANTITY',
      label: '完成数量',
      beforeValue: correctionValueText(beforeOutput),
      afterValue: correctionValueText(afterOutput)
    })
  }

  const addLossChanges = (rows: ProductionReportCorrectionLossDetailRow[], scope: string) => {
    for (const row of rows) {
      if (row.originalQuantity !== row.quantity) {
        changes.push({ key: `${scope}:${row.reasonId}`, label: row.reasonName,
          beforeValue: correctionValueText(row.originalQuantity), afterValue: correctionValueText(row.quantity) })
      }
    }
  }
  addLossChanges(correctionForm.lossDetails, 'LOSS')
  const originalMaterialMap = new Map(
    resolveProductionMaterialRows(event).map((item) => [item.materialId, item])
  )
  correctionForm.materialDetails.forEach((item) => {
    addLossChanges(item.lossDetails, `MATERIAL_LOSS_REASON:${item.materialId}`)
    const before = originalMaterialMap.get(item.materialId)
    if (!before) return
    if (before.outputQuantity !== item.outputQuantity) {
      changes.push({
        key: `MATERIAL_OUTPUT:${item.materialId}`,
        label: `${item.materialName || item.materialCode || item.materialId} 完成数量`,
        beforeValue: correctionValueText(before.outputQuantity),
        afterValue: correctionValueText(item.outputQuantity)
      })
    }
    if (before.lossQuantity !== item.lossQuantity) {
      changes.push({
        key: `MATERIAL_LOSS:${item.materialId}`,
        label: `${item.materialName || item.materialCode || item.materialId} 损耗数量`,
        beforeValue: correctionValueText(before.lossQuantity),
        afterValue: correctionValueText(item.lossQuantity)
      })
    }
  })

  for (const row of correctionParameterRows()) {
    const value = typeof row.value === 'string' ? row.value.trim() : row.value
    if (row.originalValue === value) continue
    changes.push({
      key: resolveCorrectionParameterSnapshotKey(row),
      label: row.parameterName || row.parameterCode,
      beforeValue: String(row.originalValue ?? '--'),
      afterValue: String(row.value ?? '--')
    })
  }
  if (changes.length === 0 && requiresOwnProductionReturnCorrection(event)) {
    changes.push({
      key: 'PRODUCTION_RETURN_RECONFIRMATION',
      label: '原生产数据核对',
      beforeValue: '已退回，原数据保持不变',
      afterValue: '由原员工确认签名后重提'
    })
  }
  return changes
})

const abnormalForm = reactive({
  activeOrderId: 0,
  workOrderCode: '',
  batchCode: '',
  abnormalDescription: ''
})

const activeOrderForm = reactive({
  workOrderId: undefined as number | string | undefined
})

const formalEmployeeForm = reactive({
  systemUserId: undefined as number | undefined,
  displayName: ''
})

const pqcPersonnelForm = reactive({
  systemUserId: undefined as number | undefined
})

const temporaryEmployeeForm = reactive({
  displayName: '',
  signaturePassword: ''
})

const teamDeviceForm = reactive({
  deviceCode: '',
  deviceName: '',
  deviceStatus: 'ENABLED' as 'ENABLED' | 'REPAIRING' | 'DISABLED'
})

const teamDeviceStatusForm = reactive({
  deviceId: undefined as number | undefined,
  deviceStatus: 'REPAIRING' as 'ENABLED' | 'REPAIRING' | 'DISABLED'
})

const defectReasonForm = reactive({
  processId: undefined as number | undefined,
  reasonType: 'UNQUALIFIED',
  reasonCode: '',
  reasonName: ''
})

const lossReasonForm = reactive({
  reasonCode: '',
  reasonName: '',
  enabled: true,
  remark: ''
})

const processConfigCreateForm = reactive({
  routeProcessId: undefined as number | undefined,
  createType: 'DEVICE_BINDING' as ProcessConfigCreateType,
  deviceId: undefined as number | undefined
})

const processConfigDeviceForm = reactive({
  deviceId: undefined as number | undefined
})

const processConfigParameterForm = reactive({
  deviceId: undefined as number | undefined,
  parameterCode: '',
  parameterName: '',
  unit: '',
  standardText: '',
  lowerLimit: undefined as number | undefined,
  targetValue: undefined as number | undefined,
  upperLimit: undefined as number | undefined,
  valueType: 'DECIMAL' as DeviceParameterValueType,
  optionValues: [] as string[],
  defaultText: '',
  booleanDefault: false,
  decimalScale: undefined as number | undefined
})

const roughWashParameterForm = reactive({
  cleaningCount: 2,
  cleaningMedium: '自来水',
  powerLower: 20,
  powerDefault: 25,
  powerUpper: 30,
  roomTemperatureLower: 20,
  roomTemperatureDefault: 26,
  roomTemperatureUpper: 30,
  cleaningTime: 30
})

const abnormalRules = {
  abnormalDescription: [{ required: true, message: '异常原因不能为空', trigger: 'blur' }]
}

const resolveErrorMessage = (error: unknown, fallback: string) => {
  const responseMessage =
    (error as any)?.response?.data?.msg || (error as any)?.response?.data?.message
  if (typeof responseMessage === 'string' && responseMessage.trim()) return toChineseErrorMessage(responseMessage)
  if (error instanceof Error && error.message.trim()) return toChineseErrorMessage(error.message)
  return fallback
}

const normalizePositiveNumber = (value?: unknown) => {
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : undefined
}

const requirePositiveNumber = (value: unknown, message: string) => {
  const parsed = Number(value)
  if (!Number.isFinite(parsed) || parsed <= 0) {
    throw new Error(message)
  }
  return parsed
}

const requireLossReasonId = (value: unknown, message: string): string => {
  const id = String(value ?? '')
  if (id === '-1') return id // 系统内置“其他损耗”
  if (!/^[1-9]\d*$/.test(id) || BigInt(id) > 9223372036854775807n) throw new Error(message)
  return id
}

const resolveCurrentLeaderType = (): TeamLeaderType => {
  const leaderType = activeLeaderTab.value
  if (leaderType !== 'PRODUCTION' && leaderType !== 'PQC') {
    throw new Error('班组长类型不能为空')
  }
  return leaderType
}

const requirePositiveInteger = (value: unknown, message: string) => {
  const parsed = Number(value)
  if (!Number.isFinite(parsed) || parsed <= 0 || !Number.isInteger(parsed)) {
    throw new Error(message)
  }
  return parsed
}

const normalizeAllocationSubmitQuantity = (value: unknown, message: string) => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return 0
  }
  const parsed = Number(value)
  if (!Number.isFinite(parsed) || parsed < 0 || !Number.isInteger(parsed)) {
    throw new Error(message)
  }
  return parsed
}

const formatActiveOrderCode = (order: TeamLeaderActiveOrderRespVO) =>
  order.workOrderCode?.trim() || '未返回订单编号'

const formatActiveOrderProduct = (order: TeamLeaderActiveOrderRespVO) => {
  const productParts = [order.productName, order.productCode]
    .map((value) => String(value || '').trim())
    .filter(Boolean)
  return productParts.length > 0 ? productParts.join(' / ') : '未返回产品'
}

const formatActiveOrderQuantity = (order: TeamLeaderActiveOrderRespVO) => {
  const value = order.quantity
  if (value === undefined || value === null || String(value).trim() === '') {
    return '未返回数量'
  }
  const parsed = Number(value)
  if (!Number.isFinite(parsed)) return String(value).trim()
  return displayDecimal(value)
}

const formatActiveOrderOption = (order: TeamLeaderActiveOrderRespVO) => {
  return `编码 ${formatActiveOrderCode(order)} / 产品 ${formatActiveOrderProduct(order)} / 数量 ${formatActiveOrderQuantity(order)}`
}

const formatActiveOrderProgressPercent = (value: number | string | null | undefined) => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return '未返回进度'
  }
  const parsed = Number(value)
  if (!Number.isFinite(parsed)) return String(value).trim()
  const displayed = parsed < 100 ? Math.min(Number(parsed.toFixed(1)), 99.9) : parsed
  return `${displayed.toFixed(1).replace(/\.0$/, '')}%`
}

const isActiveOrderProgressComplete = (value: number | string | null | undefined) => {
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed >= 100
}

const formatAvailableActiveOrderProgressPercent = (value: number | string | null | undefined) =>
  value === undefined || value === null
    ? '未知'
    : formatActiveOrderProgressPercent(value)

const assertStage1SimulationDouble100 = (result: Stage1ActiveOrderCompleteSimulationRespVO) => {
  const productionComplete =
    result.productionProgress100 && isActiveOrderProgressComplete(result.productionProgressPercent)
  const inspectionComplete =
    result.inspectionProgress100 && isActiveOrderProgressComplete(result.inspectionProgressPercent)
  if (!productionComplete || !inspectionComplete) {
    throw new Error(
      `P1 未完成双100：生产进度 ${formatActiveOrderProgressPercent(result.productionProgressPercent)}，检验进度 ${formatActiveOrderProgressPercent(result.inspectionProgressPercent)}。请重置后重跑P1。`
    )
  }
}

const formatActiveOrderReleaseStatus = (
  status?: string,
  pendingReviews?: TeamLeaderActiveOrderRespVO['pendingNonconformanceReviews']
) => {
  if (pendingReviews?.length) return '不合格评审'
  if (!status) return '未申请'
  if (status === 'NONCONFORMANCE_VOID') return 'QA已作废'
  if (status === 'NONCONFORMANCE_REWORK') return '已结束并转入返工'
  if (status === 'PQC_RELEASE_PENDING') return '待PQC放行'
  if (status === 'PQC_RELEASE_REJECTED') return 'PQC已拒绝'
  if (status === 'REPORT_UPLOAD_PENDING') return '待上传放行报告'
  if (status === 'MANAGER_RELEASE_PENDING') return '待管理者代表放行'
  if (status === 'MARKET_RELEASE_WITHDRAWN') return '上市放行已撤回'
  if (status === 'MARKET_RELEASE_REJECTED') return '上市放行已驳回'
  if (status === 'RELEASED') return '已放行'
  return `未知放行状态：${status}`
}

const formatActiveOrderReleaseStatusTag = (
  status?: string,
  pendingReviews?: TeamLeaderActiveOrderRespVO['pendingNonconformanceReviews']
) => {
  if (pendingReviews?.length) return 'danger'
  if (!status) return 'info'
  if (status === 'NONCONFORMANCE_VOID') return 'danger'
  if (status === 'NONCONFORMANCE_REWORK') return 'warning'
  if (status === 'PQC_RELEASE_PENDING') return 'warning'
  if (status === 'PQC_RELEASE_REJECTED') return 'danger'
  if (status === 'REPORT_UPLOAD_PENDING') return 'primary'
  if (status === 'MANAGER_RELEASE_PENDING') return 'primary'
  if (status === 'MARKET_RELEASE_WITHDRAWN') return 'warning'
  if (status === 'MARKET_RELEASE_REJECTED') return 'danger'
  if (status === 'RELEASED') return 'success'
  return 'danger'
}

const isActiveOrderNcrClosed = (row: TeamLeaderActiveOrderRespVO) =>
  row.releaseApplicationStatus === 'NONCONFORMANCE_VOID' ||
  row.releaseApplicationStatus === 'NONCONFORMANCE_REWORK'

const isActiveOrderReleaseApplicationLocked = (activeOrderId: number | string) =>
  releaseApplicationLocks.has(activeOrderId)

const missingProductionBatchHint = '缺少正式生产批号，请到「业务数据 → 生产订单」补录批号后刷新。'

const canWithdrawActiveOrderRelease = (row: TeamLeaderActiveOrderRespVO) => {
  const percent = row.inspectionProgressPercent
  return !handoffReadOnly.value && !row.readBlocked && !row.temporaryFrozen &&
    !row.pendingNonconformanceReviews?.length && row.completionWithdrawable === true &&
    row.releaseApplicationStatus === 'PQC_RELEASE_PENDING' &&
    percent != null && String(percent).trim() !== '' && Number(percent) >= 0 && Number(percent) < 100
}

const canApplyActiveOrderRelease = (row: TeamLeaderActiveOrderRespVO) => {
  if (handoffReadOnly.value || row.readBlocked || row.abnormal) return false
  if (row.releaseApplicationStatus) return false
  return Boolean(row.batchCode?.trim()) && !row.releaseApplyBlockReason
}

const resolveActiveOrderReleaseApplyDisabledReason = (row: TeamLeaderActiveOrderRespVO) => {
  if (handoffReadOnly.value) return '当前为原轮次只读查看'
  if (row.readBlocked) return row.readBlockReason || '订单数据异常，暂不可申请放行'
  if (releaseApplicationLocks.get(row.id) === 'UNCERTAIN') {
    return '申请结果未确认，请人工核对后刷新页面'
  }
  if (releaseApplicationLocks.has(row.id)) return '本次申请已提交，请先刷新列表'
  if (row.abnormal) return row.abnormalReason || '异常订单不能申请放行'
  if (row.releaseApplicationStatus) {
    return `已进入${formatActiveOrderReleaseStatus(row.releaseApplicationStatus)}`
  }
  if (!row.batchCode?.trim()) return missingProductionBatchHint
  if (row.releaseApplyBlockReason) return row.releaseApplyBlockReason
  return '确认完工并提交生产放行申请'
}

const canGenerateStage1Forms = (row: TeamLeaderActiveOrderRespVO) =>
  !handoffReadOnly.value && Boolean(row.simulated) &&
  row.simulationStage === 'STAGE1' &&
  isActiveOrderProgressComplete(row.productionProgressPercent) &&
  isActiveOrderProgressComplete(row.inspectionProgressPercent)

const resolveStage1GenerateFormDisabledReason = (row: TeamLeaderActiveOrderRespVO) => {
  if (!row.simulated || row.simulationStage !== 'STAGE1') return '请先点击P1生成Stage1模拟数据'
  if (!isActiveOrderProgressComplete(row.productionProgressPercent)) return '生产进度未达到100%'
  if (!isActiveOrderProgressComplete(row.inspectionProgressPercent)) return '检验进度未达到100%'
  return '生成批记录和过程检验记录'
}

const formatActiveOrderErpQuantity = (value: number | string | undefined, showUnit = false) => {
  if (value === undefined || value === null || value === '') return '-'
  const parsed = Number(value)
  if (!Number.isFinite(parsed)) return String(value)
  return showUnit ? `${parsed.toFixed(0)} 支` : parsed.toFixed(0)
}

const formatTraceQuantity = (value: number | string | undefined) => {
  if (value === undefined || value === null || value === '') return '-'
  const parsed = Number(value)
  return Number.isFinite(parsed) ? displayDecimal(value) : String(value)
}

const navigateActiveOrderSubmissionDetail = (
  activeOrderId: string,
  sourceWorkOrderCode?: string
) => {
  router.push({
    name: 'MesProcessPoolActiveOrderSubmissionDetail',
    params: { activeOrderId },
    query: {
      ...(sourceWorkOrderCode ? { sourceWorkOrderCode } : {}),
      ...(handoffReadOnly.value ? { handoffReadOnly: '1' } : {})
    }
  })
}

const openActiveOrderSubmissionDetail = (row: TeamLeaderActiveOrderRespVO) => {
  const sourceActiveOrderId = parsePositiveRouteQueryId(row.id)
  if (!sourceActiveOrderId) {
    throw new Error('活跃订单关联信息缺失或无效')
  }
  navigateActiveOrderSubmissionDetail(sourceActiveOrderId)
}
const formatEmployeeType = (employeeType?: string) => {
  if (employeeType === 'TEMPORARY') return '临时工'
  if (employeeType === 'FORMAL') return '正式工'
  return employeeType || '--'
}

const refreshPqcPersonnel = async () => {
  pqcPersonnelLoading.value = true
  try {
    pqcPersonnelRows.value = await getPqcPersonnelList()
    const maxPage = Math.max(
      1,
      Math.ceil(pqcPersonnelRows.value.length / pqcPersonnelQuery.pageSize)
    )
    if (pqcPersonnelQuery.pageNo > maxPage) {
      pqcPersonnelQuery.pageNo = maxPage
    }
  } catch (error) {
    pqcPersonnelRows.value = []
    ElMessage.error(resolveErrorMessage(error, 'PQC 检验员列表加载失败'))
  } finally {
    pqcPersonnelLoading.value = false
  }
}

const handlePqcPersonnelPageChange = (page: number) => {
  pqcPersonnelQuery.pageNo = page
}

const handlePqcPersonnelPageSizeChange = (limit: number) => {
  pqcPersonnelQuery.pageSize = limit
  pqcPersonnelQuery.pageNo = 1
}

const searchPqcFormalEmployeeCandidatesForSelect = async (keyword: string) => {
  const searchText = keyword.trim()
  pqcCandidateLoading.value = true
  try {
    pqcCandidateOptions.value = await searchPqcFormalEmployeeCandidates(searchText)
  } catch (error) {
    pqcCandidateOptions.value = []
    ElMessage.error(resolveErrorMessage(error, 'PQC 检验员候选搜索失败'))
  } finally {
    pqcCandidateLoading.value = false
  }
}

const loadPqcFormalEmployeeCandidatesForSelect = async () => {
  await searchPqcFormalEmployeeCandidatesForSelect('')
}

const handlePqcCandidateDropdownVisibleChange = (visible: boolean) => {
  if (!visible) return
  void loadPqcFormalEmployeeCandidatesForSelect()
}

const submitLinkPqcFormalEmployee = async () => {
  pqcPersonnelSubmitting.value = true
  try {
    const systemUserId = requirePositiveNumber(pqcPersonnelForm.systemUserId, '请选择 PQC 检验员')
    const selectedCandidate = pqcCandidateOptions.value.find(
      (candidate) => candidate.systemUserId === systemUserId
    )
    if (selectedCandidate?.disabled) {
      throw new Error(selectedCandidate.disabledReason || '该 PQC 检验员当前不可选择')
    }
    await linkPqcFormalEmployee({
      systemUserId
    })
    pqcPersonnelForm.systemUserId = undefined
    pqcCandidateOptions.value = []
    pqcPersonnelAddDialogVisible.value = false
    ElMessage.success('PQC 检验员已关联当前组长')
    await refreshPqcPersonnel()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, 'PQC 检验员关联失败'))
  } finally {
    pqcPersonnelSubmitting.value = false
  }
}

const updatePqcInspectorStatus = async (row: TeamPqcPersonnelRespVO, enabled: boolean) => {
  try {
    await ElMessageBox.confirm(
      enabled
        ? '启用后，该检验员重新进入当前 PQC 组长的负责范围。'
        : '禁用后，该检验员不再进入当前 PQC 组长的负责范围。',
      enabled ? '启用 PQC 检验员' : '禁用 PQC 检验员',
      {
        type: enabled ? 'success' : 'warning',
        confirmButtonText: enabled ? '启用' : '禁用',
        cancelButtonText: '取消'
      }
    )
    await updatePqcPersonnelStatus({
      scopeId: requirePositiveNumber(row.scopeId, '未关联有效的 PQC 人员'),
      enabled
    })
    ElMessage.success(enabled ? 'PQC 检验员已启用' : 'PQC 检验员已禁用')
    await refreshPqcPersonnel()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, 'PQC 检验员状态更新失败'))
  }
}

const refreshProductionPersonnel = async () => {
  productionPersonnelLoading.value = true
  try {
    productionPersonnelRows.value = await getProductionPersonnelList()
    const maxPage = Math.max(
      1,
      Math.ceil(productionPersonnelTotal.value / productionPersonnelQuery.pageSize)
    )
    if (productionPersonnelQuery.pageNo > maxPage) {
      productionPersonnelQuery.pageNo = maxPage
    }
  } catch (error) {
    productionPersonnelRows.value = []
    ElMessage.error(resolveErrorMessage(error, '生产人员档案加载失败'))
  } finally {
    productionPersonnelLoading.value = false
  }
}

const productionPersonnelDeletingId = ref<number>()
const deleteProductionPersonnel = async (row: TeamProductionEmployeeRespVO) => {
  if (productionPersonnelDeletingId.value !== undefined) return
  productionPersonnelDeletingId.value = row.id
  try {
    await ElMessageBox.confirm(
      `确认删除人员“${row.displayName || row.employeeName}”？删除后将移出当前班组并解除责任关联，历史报工和签名记录保留，系统账号不受影响。`,
      '删除人员',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
    await deleteTeamProductionEmployee(requirePositiveNumber(row.id, '未关联有效的生产人员档案'))
    foldedProductionPersonnelIds.value.delete(String(row.id))
    ElMessage.success('人员已删除')
    await refreshProductionPersonnel()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '删除人员失败'))
  } finally {
    productionPersonnelDeletingId.value = undefined
  }
}

const handleProductionPersonnelPageChange = (page: number) => {
  productionPersonnelQuery.pageNo = page
}

const handleProductionPersonnelPageSizeChange = (limit: number) => {
  productionPersonnelQuery.pageSize = limit
  productionPersonnelQuery.pageNo = 1
}

const clearProductionPersonnelDialogError = () => {
  if (productionPersonnelDialogErrorTimer !== undefined) {
    clearTimeout(productionPersonnelDialogErrorTimer)
    productionPersonnelDialogErrorTimer = undefined
  }
  productionPersonnelDialogError.value = ''
}

const showProductionPersonnelDialogError = (message: string) => {
  clearProductionPersonnelDialogError()
  productionPersonnelDialogError.value = message
  productionPersonnelDialogErrorTimer = setTimeout(
    clearProductionPersonnelDialogError,
    PRODUCTION_PERSONNEL_DIALOG_ERROR_DURATION
  )
}

const searchFormalEmployeeCandidatesForSelect = async (keyword: string) => {
  const searchText = keyword.trim()
  if (!searchText) {
    formalEmployeeCandidateOptions.value = []
    return
  }
  formalCandidateLoading.value = true
  try {
    formalEmployeeCandidateOptions.value = await searchTeamFormalEmployeeCandidates(searchText)
  } catch (error) {
    formalEmployeeCandidateOptions.value = []
    ElMessage.error(resolveErrorMessage(error, '正式工候选搜索失败'))
  } finally {
    formalCandidateLoading.value = false
  }
}

const submitLinkFormalEmployee = async () => {
  productionPersonnelSubmitting.value = true
  try {
    await linkFormalTeamEmployee({
      systemUserId: requirePositiveNumber(formalEmployeeForm.systemUserId, '请选择正式工'),
      displayName: formalEmployeeForm.displayName.trim() || undefined
    })
    formalEmployeeForm.systemUserId = undefined
    formalEmployeeForm.displayName = ''
    formalEmployeeCandidateOptions.value = []
    ElMessage.success('正式工已关联当前生产组长')
    await refreshProductionPersonnel()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '正式工关联失败，请确认是否重名并按提示加后缀'))
  } finally {
    productionPersonnelSubmitting.value = false
  }
}

const submitCreateTemporaryEmployee = async () => {
  clearProductionPersonnelDialogError()
  productionPersonnelSubmitting.value = true
  try {
    await createTemporaryTeamEmployee({
      displayName: temporaryEmployeeForm.displayName.trim(),
      signaturePassword: temporaryEmployeeForm.signaturePassword
    })
    temporaryEmployeeForm.displayName = ''
    temporaryEmployeeForm.signaturePassword = ''
    ElMessage.success('临时工已新增并关联当前生产组长')
    await refreshProductionPersonnel()
  } catch (error) {
    showProductionPersonnelDialogError(
      resolveErrorMessage(error, '临时工新增失败，请确认是否重名并按提示加后缀')
    )
  } finally {
    productionPersonnelSubmitting.value = false
  }
}

const updateEmployeeDisplayName = async (row: TeamProductionEmployeeRespVO) => {
  try {
    const result = await ElMessageBox.prompt('请输入新的显示名；重名时请加后缀区分', '修改名称', {
      inputValue: row.displayName || row.employeeName || '',
      inputPattern: /\S+/,
      inputErrorMessage: '显示名不能为空',
      confirmButtonText: '保存',
      cancelButtonText: '取消'
    })
    const displayName = String(result.value || '').trim()
    await updateTeamEmployeeDisplayNameRequest({
      employeeProfileId: requirePositiveNumber(row.id, '未关联有效的生产人员档案'),
      displayName
    })
    ElMessage.success('显示名已修改')
    await refreshProductionPersonnel()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '显示名修改失败，请确认是否重名并按提示加后缀'))
  }
}

const updateEmployeeStatus = async (row: TeamProductionEmployeeRespVO, enabled: boolean) => {
  try {
    await ElMessageBox.confirm(
      enabled
        ? '启用后该员工可重新进入新报工选择。'
        : '禁用后该员工不再进入新报工选择，历史报工和签名继续保留姓名快照。',
      enabled ? '启用生产人员' : '禁用生产人员',
      {
        type: enabled ? 'success' : 'warning',
        confirmButtonText: enabled ? '启用' : '禁用',
        cancelButtonText: '取消'
      }
    )
    await updateTeamEmployeeStatusRequest({
      employeeProfileId: requirePositiveNumber(row.id, '未关联有效的生产人员档案'),
      enabled
    })
    ElMessage.success(enabled ? '员工已启用' : '员工已禁用')
    await refreshProductionPersonnel()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, enabled ? '员工启用失败' : '员工禁用失败'))
  }
}

const resetTemporarySignaturePassword = async (row: TeamProductionEmployeeRespVO) => {
  try {
    const result = await ElMessageBox.prompt('请输入新的临时工签名密码', '重置密码', {
      inputType: 'password',
      inputValidator: (value: string) => isSystemPasswordStrong(value) || SYSTEM_PASSWORD_MESSAGE,
      confirmButtonText: '重置',
      cancelButtonText: '取消'
    })
    await resetTemporaryTeamEmployeeSignaturePassword({
      employeeProfileId: requirePositiveNumber(row.id, '未关联有效的生产人员档案'),
      signaturePassword: String(result.value || '')
    })
    ElMessage.success('临时凭据已设置，员工首次使用须更换')
    await refreshProductionPersonnel()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '临时工签名密码重置失败'))
  }
}

const resetTemporarySignaturePin = async (row: TeamProductionEmployeeRespVO) => {
  try {
    const result = await ElMessageBox.prompt(`请输入${row.displayName || row.employeeName}的新 PIN 码（六位数字）`, '重置 PIN 码', {
      inputType: 'password',
      inputPattern: /^[0-9]{6}$/,
      inputErrorMessage: 'PIN 码必须为六位数字',
      confirmButtonText: '重置',
      cancelButtonText: '取消'
    })
    await resetTemporaryTeamEmployeeSignaturePin({
      employeeProfileId: requirePositiveNumber(row.id, '未关联有效的生产人员档案'),
      signaturePin: result.value
    })
    ElMessage.success('PIN 码已重置，使用 PIN 签名时请使用新码')
    await refreshProductionPersonnel()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '临时工签名 PIN 码重置失败'))
  }
}

const resetReviewReportState = () => {
  productionReportApproveIdempotencyState.value = undefined
}

const activeOrderSortFields = ['workOrderCode', 'batchCode', 'productName', 'routeName'] as const
type ActiveOrderSort = { prop: typeof activeOrderSortFields[number]; order: 'ascending' | 'descending' }
const initialActiveOrderSort = (() => {
  const saved = readPreference('list.sort.activeOrders')
  if (!saved || route.query.handoffTaskId !== undefined) return undefined
  const [field, order] = saved.split(':')
  const prop = activeOrderSortFields.find(key => key === field)
  if (prop && (order === 'ascending' || order === 'descending')) return { prop, order } as ActiveOrderSort
})()
const activeOrderSort = ref(initialActiveOrderSort)
const changeActiveOrderSort = ({ prop, order }: ActiveOrderSort) => {
  activeOrderSort.value = order && activeOrderSortFields.includes(prop) ? { prop, order } : undefined
  activeOrderQuery.pageNo = 1
  if (!handoffActiveOrderAnchor.value) rememberPreference('list.sort.activeOrders', order ? `${prop}:${order}` : 'none')
  void handleRefreshActiveOrders()
}
const activeOrderReadScope = () => JSON.stringify([
  activeOrderSort.value,
  approvalInvalidation.syncSession().key, route.fullPath, activeLeaderTab.value, handoffActiveOrderAnchor.value
])

// Filtering uses the displayed values across all pages; do not load the full set on tab entry.
const loadActiveOrderFilterRows = async () => {
  if (handoffActiveOrderAnchor.value) return activeOrderOptions.value
  const scope = activeOrderReadScope()
  const isCurrent = () => scope === activeOrderReadScope()
  const rows = await getTeamLeaderActiveOrderList({ ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
  if (!isCurrent()) throw new Error('活跃订单查询上下文已变化，请重新筛选')
  if (activeOrderSort.value) {
    const { prop, order } = activeOrderSort.value
    const collator = new Intl.Collator('zh-CN', { numeric: true })
    rows.sort((a, b) => collator.compare(a[prop] ?? '', b[prop] ?? '') * (order === 'ascending' ? 1 : -1))
  }
  return rows
}

const findCurrentActiveOrder = async (id: number | string) => {
  const activeOrderId = String(id)
  const scope = activeOrderReadScope()
  const isCurrent = () => scope === activeOrderReadScope()
  const page = await getTeamLeaderActiveOrderPage({ pageNo: 1, pageSize: 1, activeOrderId },
    { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
  if (!isCurrent()) throw new Error('活跃订单查询上下文已变化，请刷新')
  return page.list.find(row => String(row.id) === activeOrderId)
}

let activeOrderReadGeneration = 0
const loadActiveOrders = async () => {
  const generation = ++activeOrderReadGeneration
  const scope = activeOrderReadScope()
  const isCurrent = () => generation === activeOrderReadGeneration && scope === activeOrderReadScope()
  activeOrderLoading.value = true
  try {
    // The shared pagination component restores the user's page size on mount.
    await nextTick()
    if (!isCurrent()) return
    if (activeOrderSort.value && !handoffActiveOrderAnchor.value) {
      const rows = await loadActiveOrderFilterRows()
      if (!isCurrent()) return
      const size = activeOrderQuery.pageSize
      activeOrderQuery.pageNo = Math.min(activeOrderQuery.pageNo, Math.max(1, Math.ceil(rows.length / size)))
      const start = (activeOrderQuery.pageNo - 1) * size
      activeOrderTotal.value = rows.length
      activeOrderOptions.value = rows.slice(start, start + size)
      return
    }
    const page = await getTeamLeaderActiveOrderPage({
      pageNo: activeOrderQuery.pageNo,
      pageSize: activeOrderQuery.pageSize,
      activeOrderId: handoffActiveOrderAnchor.value
    }, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return
    activeOrderOptions.value = page.list
    activeOrderTotal.value = page.total
    const maxPage = Math.max(1, Math.ceil(page.total / activeOrderQuery.pageSize))
    if (activeOrderQuery.pageNo > maxPage) activeOrderQuery.pageNo = maxPage
  } catch (error) {
    if (!isCurrent()) return
    activeOrderOptions.value = []
    activeOrderTotal.value = 0
    throw error
  } finally {
    if (isCurrent()) activeOrderLoading.value = false
  }
}

const handleRefreshActiveOrders = async () => {
  try {
    await loadActiveOrders()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '活跃订单刷新失败'))
  }
}

const buildProcessConfigQuery = (): TeamLeaderProcessConfigListReqVO => ({
  routeKeyword: processConfigQuery.routeKeyword?.trim() || undefined,
  processKeyword: processConfigQuery.processKeyword?.trim() || undefined,
  lossReasonKeyword: processConfigQuery.lossReasonKeyword?.trim() || undefined,
  deviceKeyword: processConfigQuery.deviceKeyword?.trim() || undefined,
  parameterKeyword: processConfigQuery.parameterKeyword?.trim() || undefined
})

const hasProcessConfigFilter = () => Object.values(buildProcessConfigQuery()).some(Boolean)

async function queryProcessConfigRows() {
  if (!isProductionLeader.value) {
    processConfigDisplayRows.value = []
    return
  }
  processConfigLoading.value = true
  try {
    const rows = await getTeamLeaderProcessConfigList(buildProcessConfigQuery())
    processConfigDisplayRows.value = rows
    if (!hasProcessConfigFilter()) {
      processConfigRows.value = rows
    }
  } catch (error) {
    processConfigDisplayRows.value = []
    ElMessage.error(resolveErrorMessage(error, '工序配置筛选查询失败'))
  } finally {
    processConfigLoading.value = false
  }
}

const saveProcessConfigOverageLimit = async (row: TeamLeaderProcessConfigRowRespVO) => {
  const overagePercent = Number(row.overagePercent)
  if (!Number.isFinite(overagePercent) || overagePercent < 0 || overagePercent > 100) {
    ElMessage.error('允许超量比例必须在 0% 到 100% 之间')
    return
  }
  processConfigSubmitting.value = true
  try {
    await saveTeamLeaderProcessOverageLimit({
      routeProcessId: row.routeProcessId,
      processId: row.processId,
      overagePercent
    })
    ElMessage.success('允许超量比例已保存')
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '允许超量比例保存失败'))
    await loadProcessConfigRows()
  } finally {
    processConfigSubmitting.value = false
  }
}

const {
  state: processConfigFilterState,
  applyMultiFilter: applyProcessConfigFilter,
  resetMultiFilter: resetProcessConfigFilter,
  updateState: updateProcessConfigFilterState,
  removeCondition: removeProcessConfigFilterCondition
} = useTableMultiFilter(
  PROCESS_CONFIG_TABLE_KEY,
  processConfigFilterDefinitions,
  processConfigQuery,
  queryProcessConfigRows
)

const loadProcessConfigRows = async () => {
  if (!isProductionLeader.value) {
    processConfigRows.value = []
    processConfigDisplayRows.value = []
    return
  }
  processConfigLoading.value = true
  let baselineLoaded = false
  try {
    const baselineRows = await getTeamLeaderProcessConfigList()
    processConfigRows.value = baselineRows
    baselineLoaded = true
    processConfigDisplayRows.value = hasProcessConfigFilter()
      ? await getTeamLeaderProcessConfigList(buildProcessConfigQuery())
      : baselineRows
  } catch (error) {
    if (!baselineLoaded) {
      processConfigRows.value = []
    }
    processConfigDisplayRows.value = []
    throw error
  } finally {
    processConfigLoading.value = false
  }
}

const processConfigDeviceOptions = computed(() => teamDeviceOptions.value)

const loadTeamDeviceOptions = async () => {
  teamDeviceOptions.value = await getTeamDeviceList(true)
}


const processConfigCreateSelectedRow = computed(() =>
  processConfigRows.value.find(
    (row) => row.routeProcessId === processConfigCreateForm.routeProcessId
  )
)

const lossReasonMaintenanceRow = computed(() =>
  processConfigRows.value.find(
    (row) => row.routeProcessId === lossReasonMaintenanceRouteProcessId.value
  )
)

const lossReasonMaintenanceReasons = computed(
  () => lossReasonMaintenanceRow.value?.lossReasons ?? []
)

const lossReasonEditorActive = computed(() => lossReasonDialogMode.value !== 'idle')

const processConfigCreateDeviceOptions = computed(
  () => processConfigCreateSelectedRow.value?.devices ?? []
)

const formatProcessConfigProcess = (row: TeamLeaderProcessConfigRowRespVO) => {
  const sortText = Number.isFinite(Number(row.sort)) ? `${row.sort} - ` : ''
  const processText = row.processName || row.processCode || row.processId || '--'
  return `${sortText}${processText}`
}

const formatProcessConfigCreateProcessOption = (row: TeamLeaderProcessConfigRowRespVO) => {
  const routeText = row.routeName || row.routeCode || row.routeId || '--'
  return `${routeText} / ${formatProcessConfigProcess(row)}`
}

const formatProcessConfigDevice = (
  device: Pick<TeamLeaderProcessConfigDeviceVO, 'deviceId' | 'deviceCode' | 'deviceName'>
) => {
  const code = device.deviceCode ? `${device.deviceCode} / ` : ''
  const name = device.deviceName || device.deviceId || '--'
  return `${code}${name}`
}

const hasProcessConfigParameters = (row: TeamLeaderProcessConfigRowRespVO) =>
  row.devices?.some((device) => device.parameters?.length) ?? false

const isProcessConfigNumericValueType = (valueType?: DeviceParameterValueType | string) =>
  valueType === 'INTEGER' || valueType === 'DECIMAL'

const isProcessConfigNumericParameter = (parameter: TeamLeaderProcessConfigParameterVO) =>
  isProcessConfigNumericValueType(parameter.valueType)

const normalizeProcessConfigOptionValues = (values: string[]) =>
  Array.from(new Set(values.map((value) => value.trim()).filter(Boolean)))

const formatProcessConfigOptionValues = (parameter: TeamLeaderProcessConfigParameterVO) =>
  parameter.optionValues?.length ? parameter.optionValues.join('、') : '--'

const resolveProcessConfigBooleanDefault = (parameter: TeamLeaderProcessConfigParameterVO) => {
  const targetValue = toOptionalProcessConfigNumber(parameter.targetValue)
  if (targetValue !== 0 && targetValue !== 1) {
    throw new Error(`BOOLEAN 设备参数缺少 0/1 目标值：${parameter.parameterCode}`)
  }
  return targetValue === 1
}

const formatProcessConfigBooleanDefault = (parameter: TeamLeaderProcessConfigParameterVO) =>
  resolveProcessConfigBooleanDefault(parameter) ? '已选' : '未选'

const formatProcessConfigAverage = (parameter: TeamLeaderProcessConfigParameterVO) => {
  if (parameter.actualAverage === null || parameter.actualAverage === undefined) {
    return '暂无样本'
  }
  const unit = parameter.unit ? ` ${parameter.unit}` : ''
  return `${parameter.actualAverage}${unit}`
}

const formatProcessConfigStatisticsWindow = (parameter: TeamLeaderProcessConfigParameterVO) => {
  const start = formatDateTimeValue(parameter.statisticsStartTime, '--')
  const end = formatDateTimeValue(parameter.statisticsEndTime, '--')
  return `${start} ~ ${end}（${parameter.statisticsWindowDays || 30}天）`
}

const resolveCleaningWashProcessConfig = (
  row: TeamLeaderProcessConfigRowRespVO,
  device: TeamLeaderProcessConfigDeviceVO
) => {
  const processText = [row.processName, row.processCode].filter(Boolean).join(' ')
  const deviceText = [device.deviceName, device.deviceCode].filter(Boolean).join(' ')
  if (!deviceText.includes('超声波清洗机')) return undefined
  return CLEANING_WASH_PROCESS_CONFIGS.find((config) => processText.includes(config.processKeyword))
}

const syncProcessConfigCreateDevice = () => {
  processConfigCreateForm.deviceId = processConfigCreateDeviceOptions.value[0]?.deviceId
}

const resetProcessConfigCreateForm = () => {
  processConfigCreateForm.routeProcessId = processConfigRows.value[0]?.routeProcessId
  processConfigCreateForm.createType = 'DEVICE_BINDING'
  syncProcessConfigCreateDevice()
}

const handleProcessConfigCreateRouteChange = () => {
  syncProcessConfigCreateDevice()
}

const handleProcessConfigCreateTypeChange = () => {
  if (processConfigCreateForm.createType === 'PARAMETER_RULE') {
    syncProcessConfigCreateDevice()
  }
}

const ensureProcessConfigRowsLoadedForCreate = async () => {
  if (processConfigRows.value.length === 0) {
    await loadProcessConfigRows()
  }
  if (processConfigRows.value.length === 0) {
    ElMessage.error('当前账号没有可新增的路线工序，请先在工艺路线的工序开始配置中授权生产组长')
    return false
  }
  return true
}

const openCreateProcessConfigDataDialog = async () => {
  if (!(await ensureProcessConfigRowsLoadedForCreate())) return
  resetProcessConfigCreateForm()
  processConfigCreateDialogVisible.value = true
}

const confirmCreateProcessConfigData = () => {
  const row = processConfigCreateSelectedRow.value
  if (!row) {
    ElMessage.error('请先选择路线工序')
    return
  }
  if (processConfigCreateForm.createType === 'DEVICE_BINDING') {
    processConfigCreateDialogVisible.value = false
    openProcessConfigDeviceDialog(row)
    return
  }
  const deviceId = Number(processConfigCreateForm.deviceId)
  if (!Number.isFinite(deviceId) || deviceId <= 0) {
    ElMessage.error('请选择设备')
    return
  }
  const device = row.devices?.find((item) => item.deviceId === deviceId)
  if (!device) {
    ElMessage.error('请选择当前工序已映射设备；新增参数标准前需先完成设备映射')
    return
  }
  processConfigCreateDialogVisible.value = false
  openProcessConfigParameterMaintenance(row, device, { create: true })
}

const resetLossReasonForm = () => {
  lossReasonForm.reasonCode = ''
  lossReasonForm.reasonName = ''
  lossReasonForm.enabled = true
  lossReasonForm.remark = ''
}

const cancelLossReasonEditor = () => {
  lossReasonDialogMode.value = 'idle'
  lossReasonEditingReasonId.value = undefined
  resetLossReasonForm()
}

const resetLossReasonMaintenance = () => {
  cancelLossReasonEditor()
  lossReasonMaintenanceRouteProcessId.value = undefined
}

const openLossReasonMaintenanceDialog = (row: TeamLeaderProcessConfigRowRespVO) => {
  lossReasonMaintenanceRouteProcessId.value = row.routeProcessId
  cancelLossReasonEditor()
  lossReasonMaintenanceDialogVisible.value = true
}

const startCreateLossReason = () => {
  if (lossReasonSubmitting.value || lossReasonEditorActive.value) return
  lossReasonDialogMode.value = 'create'
  lossReasonEditingReasonId.value = undefined
  resetLossReasonForm()
}

const startEditLossReason = (reason: TeamLeaderLossReasonVO) => {
  if (lossReasonSubmitting.value || lossReasonEditorActive.value) return
  lossReasonDialogMode.value = 'edit'
  lossReasonEditingReasonId.value = reason.id
  lossReasonForm.reasonCode = reason.reasonCode
  lossReasonForm.reasonName = reason.reasonName
  lossReasonForm.enabled = reason.enabled
  lossReasonForm.remark = ''
}

const isLossReasonEditing = (reason: TeamLeaderLossReasonVO) =>
  lossReasonDialogMode.value === 'edit' && lossReasonEditingReasonId.value === reason.id

const submitLossReason = async () => {
  const row = lossReasonMaintenanceRow.value
  if (!row) {
    ElMessage.error('请先选择工序')
    return
  }
  if (!lossReasonEditorActive.value) {
    ElMessage.error('请先新增或选择要修改的损耗原因')
    return
  }
  const reasonName = lossReasonForm.reasonName.trim()
  if (!reasonName) {
    ElMessage.error('请输入损耗原因名称')
    return
  }
  lossReasonSubmitting.value = true
  try {
    if (lossReasonDialogMode.value === 'create') {
      await createTeamLeaderLossReason({
        routeProcessId: row.routeProcessId,
        reasonName
      })
    } else {
      const reasonId = requirePositiveNumber(
        lossReasonEditingReasonId.value,
        '损耗原因编号不能为空'
      )
      await updateTeamLeaderLossReason(reasonId, {
        reasonName,
        enabled: lossReasonForm.enabled,
        remark: lossReasonForm.remark.trim() || undefined
      })
    }
    cancelLossReasonEditor()
    try {
      await loadProcessConfigRows()
    } catch (error) {
      ElMessage.error(
        `损耗原因已保存，但列表刷新失败：${resolveErrorMessage(error, '列表刷新失败')}`
      )
      return
    }
    ElMessage.success('损耗原因已保存')
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '损耗原因保存失败'))
  } finally {
    lossReasonSubmitting.value = false
  }
}

const handleDeleteLossReason = async (reason: TeamLeaderLossReasonVO) => {
  if (lossReasonEditorActive.value || lossReasonSubmitting.value) {
    ElMessage.warning('请先保存或取消当前编辑')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除损耗原因「${reason.reasonCode} / ${reason.reasonName}」？删除后不能用于新报工，历史报工快照不受影响。`,
      '删除损耗原因',
      { type: 'warning' }
    )
    lossReasonSubmitting.value = true
    await deleteTeamLeaderLossReason(reason.id)
    try {
      await loadProcessConfigRows()
    } catch (error) {
      ElMessage.error(
        `损耗原因已删除，但列表刷新失败：${resolveErrorMessage(error, '列表刷新失败')}`
      )
      return
    }
    ElMessage.success('损耗原因已删除')
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(resolveErrorMessage(error, '损耗原因删除失败'))
    }
  } finally {
    lossReasonSubmitting.value = false
  }
}

const toOptionalProcessConfigNumber = (value: unknown) => {
  if (value === undefined || value === null || value === '') return undefined
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : undefined
}

const resetProcessConfigParameterForm = () => {
  processConfigParameterForm.deviceId = processConfigSelectedDevice.value?.deviceId
  processConfigParameterForm.parameterCode = ''
  processConfigParameterForm.parameterName = ''
  processConfigParameterForm.unit = ''
  processConfigParameterForm.standardText = ''
  processConfigParameterForm.lowerLimit = undefined
  processConfigParameterForm.targetValue = undefined
  processConfigParameterForm.upperLimit = undefined
  processConfigParameterForm.valueType = 'DECIMAL'
  processConfigParameterForm.optionValues = []
  processConfigParameterForm.defaultText = ''
  processConfigParameterForm.booleanDefault = false
  processConfigParameterForm.decimalScale = undefined
}

const openProcessConfigDeviceDialog = (row: TeamLeaderProcessConfigRowRespVO) => {
  processConfigSelectedRow.value = row
  processConfigSelectedDevice.value = undefined
  processConfigEditingParameter.value = undefined
  const mappedDeviceIds = new Set((row.devices ?? []).map((device) => device.deviceId))
  processConfigDeviceForm.deviceId =
    processConfigDeviceOptions.value.find((device) => !mappedDeviceIds.has(device.deviceId))
      ?.deviceId ?? processConfigDeviceOptions.value[0]?.deviceId
  processConfigDeviceDialogVisible.value = true
}

const openProcessConfigParameterDialog = (
  row: TeamLeaderProcessConfigRowRespVO,
  device: TeamLeaderProcessConfigDeviceVO,
  parameter?: TeamLeaderProcessConfigParameterVO,
  options: { create?: boolean } = {}
) => {
  processConfigSelectedRow.value = row
  processConfigSelectedDevice.value = device
  processConfigEditingParameter.value = options.create
    ? undefined
    : (parameter ?? device.parameters?.[0])
  resetProcessConfigParameterForm()
  if (processConfigEditingParameter.value) {
    processConfigParameterForm.parameterCode = processConfigEditingParameter.value.parameterCode
    processConfigParameterForm.parameterName =
      processConfigEditingParameter.value.parameterName || ''
    processConfigParameterForm.unit = processConfigEditingParameter.value.unit || ''
    processConfigParameterForm.standardText = processConfigEditingParameter.value.standardText || ''
    processConfigParameterForm.lowerLimit = toOptionalProcessConfigNumber(
      processConfigEditingParameter.value.lowerLimit
    )
    processConfigParameterForm.targetValue = toOptionalProcessConfigNumber(
      processConfigEditingParameter.value.targetValue
    )
    processConfigParameterForm.upperLimit = toOptionalProcessConfigNumber(
      processConfigEditingParameter.value.upperLimit
    )
    processConfigParameterForm.valueType =
      processConfigEditingParameter.value.valueType || 'DECIMAL'
    processConfigParameterForm.booleanDefault =
      processConfigParameterForm.valueType === 'BOOLEAN'
        ? resolveProcessConfigBooleanDefault(processConfigEditingParameter.value)
        : false
    processConfigParameterForm.optionValues = [
      ...(processConfigEditingParameter.value.optionValues || [])
    ]
    processConfigParameterForm.defaultText = processConfigEditingParameter.value.defaultText || ''
    processConfigParameterForm.decimalScale = toOptionalProcessConfigNumber(
      processConfigEditingParameter.value.decimalScale
    )
  }
  processConfigParameterDialogVisible.value = true
}

const resetRoughWashParameterForm = (config: CleaningWashProcessConfig) => {
  roughWashParameterForm.cleaningCount = 2
  roughWashParameterForm.cleaningMedium = config.defaultCleaningMedium
  roughWashParameterForm.powerLower = 20
  roughWashParameterForm.powerDefault = 25
  roughWashParameterForm.powerUpper = 30
  roughWashParameterForm.roomTemperatureLower = 20
  roughWashParameterForm.roomTemperatureDefault = 26
  roughWashParameterForm.roomTemperatureUpper = 30
  roughWashParameterForm.cleaningTime = 30
}

const findRoughWashParameter = (device: TeamLeaderProcessConfigDeviceVO, parameterCode: string) =>
  device.parameters?.find((parameter) => parameter.parameterCode === parameterCode)

const getCleaningWashDeviceParameterTemplates = (config: CleaningWashProcessConfig) =>
  CLEANING_WASH_DEVICE_PARAMETER_TEMPLATES_BY_KIND[config.kind]

const cleaningWashParameterCode = (config: CleaningWashProcessConfig, suffix: string) =>
  config.parameterCodePrefix + '_' + suffix

const applyExistingRoughWashParameterValues = (
  device: TeamLeaderProcessConfigDeviceVO,
  config: CleaningWashProcessConfig
) => {
  const cleaningCount = findRoughWashParameter(device, cleaningWashParameterCode(config, 'COUNT'))
  const cleaningMedium = findRoughWashParameter(device, cleaningWashParameterCode(config, 'MEDIUM'))
  const cleaningPower = findRoughWashParameter(device, cleaningWashParameterCode(config, 'POWER'))
  const roomTemperature = findRoughWashParameter(
    device,
    cleaningWashParameterCode(config, 'ROOM_TEMPERATURE')
  )
  const cleaningTime = findRoughWashParameter(device, cleaningWashParameterCode(config, 'TIME'))

  roughWashParameterForm.cleaningCount =
    toOptionalProcessConfigNumber(cleaningCount?.targetValue) ??
    roughWashParameterForm.cleaningCount
  roughWashParameterForm.cleaningMedium =
    cleaningMedium?.defaultText ?? roughWashParameterForm.cleaningMedium
  roughWashParameterForm.powerLower =
    toOptionalProcessConfigNumber(cleaningPower?.lowerLimit) ?? roughWashParameterForm.powerLower
  roughWashParameterForm.powerDefault =
    toOptionalProcessConfigNumber(cleaningPower?.targetValue) ?? roughWashParameterForm.powerDefault
  roughWashParameterForm.powerUpper =
    toOptionalProcessConfigNumber(cleaningPower?.upperLimit) ?? roughWashParameterForm.powerUpper
  roughWashParameterForm.roomTemperatureLower =
    toOptionalProcessConfigNumber(roomTemperature?.lowerLimit) ??
    roughWashParameterForm.roomTemperatureLower
  roughWashParameterForm.roomTemperatureDefault =
    toOptionalProcessConfigNumber(roomTemperature?.targetValue) ??
    roughWashParameterForm.roomTemperatureDefault
  roughWashParameterForm.roomTemperatureUpper =
    toOptionalProcessConfigNumber(roomTemperature?.upperLimit) ??
    roughWashParameterForm.roomTemperatureUpper
  roughWashParameterForm.cleaningTime =
    toOptionalProcessConfigNumber(cleaningTime?.targetValue) ?? roughWashParameterForm.cleaningTime
}

const openRoughWashParameterConfigDialog = (
  row: TeamLeaderProcessConfigRowRespVO,
  device: TeamLeaderProcessConfigDeviceVO,
  config: CleaningWashProcessConfig
) => {
  processConfigSelectedRow.value = row
  processConfigSelectedDevice.value = device
  activeCleaningWashProcessConfig.value = config
  processConfigEditingParameter.value = undefined
  resetRoughWashParameterForm(config)
  applyExistingRoughWashParameterValues(device, config)
  roughWashParameterDialogVisible.value = true
}

const openProcessConfigParameterMaintenance = (
  row: TeamLeaderProcessConfigRowRespVO,
  device: TeamLeaderProcessConfigDeviceVO,
  options: { create?: boolean } = {}
) => {
  const cleaningWashConfig = resolveCleaningWashProcessConfig(row, device)
  if (cleaningWashConfig) {
    openRoughWashParameterConfigDialog(row, device, cleaningWashConfig)
    return
  }
  openProcessConfigParameterDialog(row, device, undefined, options)
}

const requireRoughWashNumber = (value: unknown, label: string) => {
  const parsed = toOptionalProcessConfigNumber(value)
  if (parsed === undefined) {
    throw new Error(`${label}不能为空`)
  }
  return parsed
}

const requireRoughWashInteger = (value: unknown, label: string) => {
  const parsed = requireRoughWashNumber(value, label)
  if (!Number.isInteger(parsed)) {
    throw new Error(`${label}必须是整数`)
  }
  return parsed
}

const requireRoughWashSingleDecimal = (value: unknown, label: string) => {
  const parsed = requireRoughWashNumber(value, label)
  if (Math.abs(parsed * 10 - Math.round(parsed * 10)) > Number.EPSILON * 10) {
    throw new Error(`${label}最多保留 1 位小数`)
  }
  return parsed
}

const buildRoughWashParameterSavePayloads = (
  row: TeamLeaderProcessConfigRowRespVO,
  device: TeamLeaderProcessConfigDeviceVO
): TeamDeviceParameterRuleSaveReqVO[] => {
  const cleaningWashConfig =
    activeCleaningWashProcessConfig.value ?? resolveCleaningWashProcessConfig(row, device)
  if (!cleaningWashConfig) {
    throw new Error('当前工序设备不支持固定清洗参数配置')
  }
  const routeProcessId = requirePositiveNumber(row.routeProcessId, '路线工序不能为空')
  const deviceId = requirePositiveNumber(device.deviceId, '设备不能为空')
  const cleaningCount = requireRoughWashInteger(roughWashParameterForm.cleaningCount, '清洗次数')
  const cleaningTime = requireRoughWashInteger(roughWashParameterForm.cleaningTime, '清洗时间')
  const powerLower = requireRoughWashInteger(roughWashParameterForm.powerLower, '清洗功率下限')
  const powerDefault = requireRoughWashInteger(roughWashParameterForm.powerDefault, '清洗功率默认')
  const powerUpper = requireRoughWashInteger(roughWashParameterForm.powerUpper, '清洗功率上限')
  const roomTemperatureLower = requireRoughWashSingleDecimal(
    roughWashParameterForm.roomTemperatureLower,
    '室温下限'
  )
  const roomTemperatureDefault = requireRoughWashSingleDecimal(
    roughWashParameterForm.roomTemperatureDefault,
    '室温默认'
  )
  const roomTemperatureUpper = requireRoughWashSingleDecimal(
    roughWashParameterForm.roomTemperatureUpper,
    '室温上限'
  )
  if (powerLower > powerDefault || powerDefault > powerUpper) {
    throw new Error('清洗功率必须满足下限不大于默认且默认不大于上限')
  }
  if (
    roomTemperatureLower > roomTemperatureDefault ||
    roomTemperatureDefault > roomTemperatureUpper
  ) {
    throw new Error('室温必须满足下限不大于默认且默认不大于上限')
  }
  if (!['自来水', '纯化水'].includes(roughWashParameterForm.cleaningMedium)) {
    throw new Error('清洗介质必须选择自来水或纯化水')
  }

  return getCleaningWashDeviceParameterTemplates(cleaningWashConfig).map((template) => {
    const common = {
      routeProcessId,
      deviceId,
      parameterCode: template.parameterCode,
      parameterName: template.parameterName,
      unit: template.unit,
      valueType: template.valueType,
      optionValues: template.optionValues ? [...template.optionValues] : undefined,
      defaultText: template.defaultText,
      decimalScale: template.decimalScale,
      lowerLimit: template.lowerLimit,
      targetValue: template.targetValue,
      upperLimit: template.upperLimit,
      standardText: template.standardText
    }
    switch (template.parameterCode) {
      case 'ROUGH_WASH_COUNT':
      case 'FINE_WASH_COUNT':
      case 'CLEANING_COUNT':
        return {
          ...common,
          lowerLimit: undefined,
          targetValue: cleaningCount,
          upperLimit: undefined,
          standardText: `清洗次数默认 ${cleaningCount} 次`
        }
      case 'ROUGH_WASH_MEDIUM':
      case 'FINE_WASH_MEDIUM':
      case 'CLEANING_MEDIUM':
        return {
          ...common,
          optionValues: template.optionValues ? [...template.optionValues] : undefined,
          defaultText: roughWashParameterForm.cleaningMedium,
          standardText: `清洗介质可选${template.optionValues?.join('或')}，默认${roughWashParameterForm.cleaningMedium}`
        }
      case 'ROUGH_WASH_POWER':
      case 'FINE_WASH_POWER':
      case 'CLEANING_POWER':
        return {
          ...common,
          lowerLimit: powerLower,
          targetValue: powerDefault,
          upperLimit: powerUpper,
          standardText: `清洗功率 ${powerLower}-${powerUpper}%，默认 ${powerDefault}%`
        }
      case 'ROUGH_WASH_ROOM_TEMPERATURE':
      case 'FINE_WASH_ROOM_TEMPERATURE':
      case 'CLEANING_ROOM_TEMPERATURE': {
        const roomTemperatureParameterName = resolveCleaningWashRoomTemperatureParameterName(
          cleaningWashConfig,
          device
        )
        return {
          ...common,
          parameterName: roomTemperatureParameterName,
          lowerLimit: roomTemperatureLower,
          targetValue: roomTemperatureDefault,
          upperLimit: roomTemperatureUpper,
          decimalScale: 1,
          standardText: `${roomTemperatureParameterName} ${roomTemperatureLower.toFixed(1)}-${roomTemperatureUpper.toFixed(1)}℃，默认 ${roomTemperatureDefault.toFixed(1)}℃`
        }
      }
      case 'ROUGH_WASH_TIME':
      case 'FINE_WASH_TIME':
      case 'CLEANING_TIME':
        return {
          ...common,
          lowerLimit: undefined,
          targetValue: cleaningTime,
          upperLimit: undefined,
          standardText: `清洗时间默认 ${cleaningTime} min`
        }
      default:
        throw new Error(`清洗参数“${template.parameterName}”尚未支持，请核对参数配置`)
    }
  })
}

const submitRoughWashParameterConfig = async () => {
  const row = processConfigSelectedRow.value
  const device = processConfigSelectedDevice.value
  const cleaningWashConfig =
    activeCleaningWashProcessConfig.value ??
    (row && device ? resolveCleaningWashProcessConfig(row, device) : undefined)
  const cleaningWashLabel = cleaningWashConfig?.buttonLabel || '清洗参数'
  if (!row || !device) {
    ElMessage.error('请先选择清洗工序和超声波清洗机')
    return
  }
  let payloads: TeamDeviceParameterRuleSaveReqVO[]
  try {
    payloads = buildRoughWashParameterSavePayloads(row, device)
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, `${cleaningWashLabel}配置校验失败`))
    return
  }

  processConfigSubmitting.value = true
  try {
    try {
      await Promise.all(
        payloads.map((payload) => saveTeamProcessConfigDeviceParameterRule(payload))
      )
    } catch (error) {
      ElMessage.error(
        `${cleaningWashLabel}未全部保存，请重新保存：${resolveErrorMessage(error, '参数保存失败')}`
      )
      return
    }
    try {
      await loadProcessConfigRows()
    } catch (error) {
      ElMessage.error(
        `${cleaningWashLabel}已保存，但列表刷新失败：${resolveErrorMessage(error, '列表刷新失败')}`
      )
      return
    }
    roughWashParameterDialogVisible.value = false
    ElMessage.success(`${cleaningWashLabel}配置已保存`)
  } finally {
    processConfigSubmitting.value = false
  }
}

const submitProcessConfigDeviceBinding = async () => {
  const row = processConfigSelectedRow.value
  if (!row) {
    ElMessage.error('请先选择路线工序')
    return
  }
  processConfigSubmitting.value = true
  try {
    await saveTeamProcessConfigDeviceBinding({
      routeProcessId: requirePositiveNumber(row.routeProcessId, '路线工序不能为空'),
      deviceId: requirePositiveNumber(processConfigDeviceForm.deviceId, '设备不能为空')
    })
    ElMessage.success('设备映射已保存')
    processConfigDeviceDialogVisible.value = false
    await loadProcessConfigRows()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '设备映射保存失败'))
  } finally {
    processConfigSubmitting.value = false
  }
}

const submitProcessConfigParameterRule = async () => {
  const row = processConfigSelectedRow.value
  const device = processConfigSelectedDevice.value
  if (!row || !device) {
    ElMessage.error('请先选择路线工序和设备')
    return
  }
  const parameterCode = processConfigParameterForm.parameterCode.trim()
  if (!parameterCode) {
    ElMessage.error('参数编码不能为空')
    return
  }
  const standardText = processConfigParameterForm.standardText
  if (!standardText.trim()) {
    ElMessage.error('参数原文标准不能为空')
    return
  }
  const valueType = processConfigParameterForm.valueType
  const selectStandard = valueType === 'SELECT'
  const booleanStandard = valueType === 'BOOLEAN'
  const numericStandard = isProcessConfigNumericValueType(valueType)
  const optionValues = selectStandard
    ? normalizeProcessConfigOptionValues(processConfigParameterForm.optionValues)
    : undefined
  const defaultText = selectStandard ? processConfigParameterForm.defaultText.trim() : undefined
  if (selectStandard && !optionValues?.length) {
    ElMessage.error('下拉参数至少需要配置一个选项')
    return
  }
  if (selectStandard && defaultText && !optionValues?.includes(defaultText)) {
    ElMessage.error('下拉参数默认文本必须来自下拉选项')
    return
  }
  const lowerLimit = numericStandard
    ? toOptionalProcessConfigNumber(processConfigParameterForm.lowerLimit)
    : undefined
  const targetValue = booleanStandard
    ? processConfigParameterForm.booleanDefault
      ? 1
      : 0
    : numericStandard
      ? toOptionalProcessConfigNumber(processConfigParameterForm.targetValue)
      : undefined
  const upperLimit = numericStandard
    ? toOptionalProcessConfigNumber(processConfigParameterForm.upperLimit)
    : undefined
  const decimalScale =
    valueType === 'DECIMAL'
      ? toOptionalProcessConfigNumber(processConfigParameterForm.decimalScale)
      : undefined
  if (valueType === 'INTEGER') {
    const integerValues = [lowerLimit, targetValue, upperLimit].filter(
      (value): value is number => value !== undefined
    )
    if (integerValues.some((value) => !Number.isInteger(value))) {
      ElMessage.error('整数参数的上下限和目标值必须为整数')
      return
    }
  }
  if (valueType === 'DECIMAL' && decimalScale !== undefined) {
    if (!Number.isInteger(decimalScale) || decimalScale < 0 || decimalScale > 6) {
      ElMessage.error('小数位数必须是 0 到 6 的整数')
      return
    }
  }
  if (lowerLimit !== undefined && upperLimit !== undefined && lowerLimit > upperLimit) {
    ElMessage.error('参数区间必须满足下限 <= 上限')
    return
  }
  if (targetValue !== undefined && lowerLimit !== undefined && lowerLimit > targetValue) {
    ElMessage.error('参数区间必须满足下限 <= 目标值')
    return
  }
  if (targetValue !== undefined && upperLimit !== undefined && targetValue > upperLimit) {
    ElMessage.error('参数区间必须满足目标值 <= 上限')
    return
  }
  processConfigSubmitting.value = true
  try {
    await saveTeamProcessConfigDeviceParameterRule({
      routeProcessId: requirePositiveNumber(row.routeProcessId, '路线工序不能为空'),
      deviceId: requirePositiveNumber(device.deviceId, '设备不能为空'),
      parameterCode,
      parameterName: processConfigParameterForm.parameterName.trim() || undefined,
      unit: processConfigParameterForm.unit.trim() || undefined,
      standardText,
      lowerLimit,
      targetValue,
      upperLimit,
      valueType,
      optionValues,
      defaultText: defaultText || undefined,
      decimalScale
    })
    ElMessage.success('设备参数标准已保存')
    processConfigParameterDialogVisible.value = false
    await loadProcessConfigRows()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '设备参数标准保存失败'))
  } finally {
    processConfigSubmitting.value = false
  }
}

type ProductionApprovalIdentity = Pick<
  TeamLeaderProductionReportApproveReqVO,
  'eventId' | 'leaderType' | 'expectedVersion' | 'expectedReview' | 'reviewRemark'
>
const productionReportApproveRequestIdentity = (request: ProductionApprovalIdentity) => JSON.stringify(request)

const getOrCreateProductionReportApproveIdempotencyKey = (request: ProductionApprovalIdentity) => {
  const requestIdentity = productionReportApproveRequestIdentity(request)
  if (productionReportApproveIdempotencyState.value?.requestIdentity !== requestIdentity) {
    productionReportApproveIdempotencyState.value = {
      requestIdentity,
      key: createSecureUuid()
    }
  }
  return productionReportApproveIdempotencyState.value.key
}

const buildReviewSignaturePayload = () => {
  const signaturePassword = reviewForm.reviewSignaturePassword
  if (!signaturePassword.trim()) {
    throw new Error('请输入所选签名方式的六位 PIN 码或密码')
  }
  return { ...reviewFields.capture(), signaturePassword }
}

type PqcSubmissionPayloadRecord = Record<string, unknown>

interface PqcItemSnapshotDetail {
  itemCode?: string
  itemName?: string
  lossQuantity?: number | string
  selectedEquipmentId?: number
  selectedEquipmentCode?: string
  selectedEquipmentName?: string
  selectedEquipmentNumber?: string
  standardText?: string
  standardLowerLimit?: number | string
  standardUpperLimit?: number | string
  standardUnit?: string
  standardPrecision?: number
  inspectionMethod?: string
  resultType?: string
  sampleValues?: string[]
  submittedSampleCount?: number
  itemResult?: string
  judgement?: string
}

interface SubmissionStructuredItem {
  key: string
  label: string
  valueText: string
  metaText?: string
  outOfRange?: boolean
  parameterStatus?: string
}

interface SubmissionMaterialDetailRow {
  key: string
  materialText: string
  outputQuantityText: string
  lossQuantityText: string
  lossDetailText: string
  devices: SubmissionMaterialDeviceRow[]
}

interface SubmissionMaterialDeviceRow {
  key: string
  deviceNameText: string
  deviceCodeText: string
  meteringValidityText: string
  parameterText: string
  hasAbnormalParameter: boolean
}

interface ProductionParameterRuleSnapshot {
  parameterCode?: string
  parameterName?: string
  standardText?: string
  unit?: string
  lowerLimit?: number | string
  upperLimit?: number | string
}

const isRecord = (value: unknown): value is PqcSubmissionPayloadRecord =>
  Boolean(value) && typeof value === 'object' && !Array.isArray(value)

const parsePqcOriginalPayload = (payloadJson?: string) => {
  const text = payloadJson?.trim()
  if (!text) {
    return undefined
  }
  try {
    const parsed = parseExactIntegerJson(text)
    return isRecord(parsed) ? parsed : undefined
  } catch (error) {
    console.warn('PQC提交原始payload解析失败', error)
    return undefined
  }
}

const isPqcSubmissionRow = (row: ProcessPoolTimelineEventVO) =>
  String(row.templateType || '').includes('PQC') || activeLeaderTab.value === 'PQC'

const normalizePqcSubmittedValues = (value: unknown): string[] => {
  if (Array.isArray(value)) {
    return value.map((item) => String(item ?? '').trim()).filter(Boolean)
  }
  if (isRecord(value)) {
    for (const nestedKey of ['values', 'pieceValues', 'results', 'value']) {
      const nestedValues = normalizePqcSubmittedValues(value[nestedKey])
      if (nestedValues.length) {
        return nestedValues
      }
    }
    return []
  }
  if (value === undefined || value === null) {
    return []
  }
  const text = String(value).trim()
  return text ? [text] : []
}

const normalizePqcItemLossQuantity = (value: unknown): number | string => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return 0
  }
  const numericValue = Number(value)
  return Number.isFinite(numericValue) ? numericValue : String(value).trim()
}

const resolvePqcPayloadScrapQuantity = (payload?: PqcSubmissionPayloadRecord) => {
  const fieldValues = isRecord(payload?.fieldValues) ? payload.fieldValues : undefined
  const pqcDraft = isRecord(payload?.pqcDraft) ? payload.pqcDraft : undefined
  return [payload?.scrapQuantity, fieldValues?.scrapQuantity, pqcDraft?.scrapQuantity].find(
    (value) => value !== undefined && value !== null && String(value).trim() !== ''
  )
}

const toPqcItemSnapshotDetail = (
  value: unknown,
  lossQuantity: number | string = 0
): PqcItemSnapshotDetail | undefined => {
  if (!isRecord(value)) {
    return undefined
  }
  const detail: PqcItemSnapshotDetail = {
    itemCode: String(value.itemCode ?? '').trim() || undefined,
    itemName: String(value.itemName ?? '').trim() || undefined,
    lossQuantity,
    selectedEquipmentId: Number(value.selectedEquipmentId) || undefined,
    selectedEquipmentCode: String(value.selectedEquipmentCode ?? '').trim() || undefined,
    selectedEquipmentName: String(value.selectedEquipmentName ?? '').trim() || undefined,
    selectedEquipmentNumber: String(value.selectedEquipmentNumber ?? '').trim() || undefined,
    standardText: String(value.standardText ?? '').trim() || undefined,
    standardLowerLimit: value.standardLowerLimit as number | string | undefined,
    standardUpperLimit: value.standardUpperLimit as number | string | undefined,
    standardUnit: String(value.standardUnit ?? '').trim() || undefined,
    standardPrecision: Number(value.standardPrecision) || undefined,
    inspectionMethod: String(value.inspectionMethod ?? '').trim() || undefined,
    resultType: String(value.resultType ?? '').trim() || undefined,
    // 数量只取正式样本数组，不能把更正表单中的单个测量值当作一次抽样。
    submittedSampleCount: Array.isArray(value.sampleValues) ? value.sampleValues.length : undefined,
    sampleValues: normalizePqcSubmittedValues(
      value.sampleValues ?? value.samples ?? value.values ?? value.measuredValue
    ),
    itemResult: String(value.itemResult ?? '').trim() || undefined,
    judgement: String(value.judgement ?? '').trim() || undefined
  }
  return detail.itemCode || detail.itemName ? detail : undefined
}

const normalizePqcItemSnapshotDetails = (
  value: unknown,
  lossQuantity: number | string = 0
): PqcItemSnapshotDetail[] => {
  const sourceItems = Array.isArray(value) ? value : isRecord(value) ? Object.values(value) : []
  return sourceItems
    .map((item) => toPqcItemSnapshotDetail(item, lossQuantity))
    .filter((item): item is PqcItemSnapshotDetail => Boolean(item))
}

const resolvePqcPayloadPair = (row: Pick<ProcessPoolTimelineEventVO, 'originalPayloadJson'>) => {
  const payload = parsePqcOriginalPayload(row.originalPayloadJson)
  const rootPayload = payload && isRecord(payload.rawPayload) ? payload.rawPayload : payload
  return { payload, rootPayload }
}

const normalizeProductionParameterStatus = (
  value: unknown
): ProductionReportCorrectionParameterRow['parameterStatus'] => {
  return value === 'BELOW_LOWER' || value === 'ABOVE_UPPER' || value === 'OUT_OF_RANGE' ? value : 'NORMAL'
}

const requireCorrectionDeviceId = (value: unknown): string => requireExactJavaLong(value, '设备编号')

const toCorrectionParameterRow = (
  reading: unknown
): ProductionReportCorrectionParameterRow | undefined => {
  if (!isRecord(reading)) {
    return undefined
  }
  const deviceId = requireCorrectionDeviceId(reading.deviceId)
  const parameterCode = String(reading.parameterCode ?? '').trim()
  if (!deviceId || !parameterCode) {
    return undefined
  }
  const valueType = String(reading.valueType ?? '').trim() || undefined
  return {
    deviceId,
    deviceCode: String(reading.deviceCode ?? '').trim() || undefined,
    deviceName: String(reading.deviceName ?? '').trim() || undefined,
    parameterCode,
    parameterName: String(reading.parameterName ?? '').trim() || undefined,
    unit: String(reading.unit ?? '').trim() || undefined,
    value:
      (valueType === 'SELECT' || valueType === 'TEXT_STANDARD' || (!valueType && reading.textValue != null))
        ? String(reading.textValue ?? reading.value ?? '').trim()
        : optionalCorrectionNumber(reading.value),
    textValue: String(reading.textValue ?? '').trim() || undefined,
    valueType,
    optionValues: normalizeCorrectionOptionValues(reading.optionValues ?? reading.optionValuesJson),
    displayConfig: isRecord(reading.displayConfig) ? reading.displayConfig : undefined,
    validationMode: reading.validationMode as DeviceParameterRanges['validationMode'],
    ranges: reading.ranges as DeviceParameterRanges['ranges'],
    decimalScale: reading.decimalScale as number | undefined,
    lowerLimit: reading.lowerLimit as number | string | undefined,
    upperLimit: reading.upperLimit as number | string | undefined,
    parameterStatus: normalizeProductionParameterStatus(reading.parameterStatus)
  }
}

const resolveCorrectionParameterSnapshotKey = (
  parameterRow: Pick<ProductionReportCorrectionParameterRow, 'deviceId' | 'parameterCode'>
) => `${parameterRow.deviceId}:${parameterRow.parameterCode}`

const buildCorrectionParameterSnapshotMap = (event: ProcessPoolTimelineEventVO) => {
  const { rootPayload } = resolvePqcPayloadPair(event)
  const snapshotRows = [
    ...(event.deviceParameterReadings || []),
    ...normalizeSubmissionArray(rootPayload?.deviceParameterReadings)
  ]
  const snapshotMap = new Map<string, ProductionReportCorrectionParameterRow>()
  snapshotRows
    .map(toCorrectionParameterRow)
    .filter((item): item is ProductionReportCorrectionParameterRow => Boolean(item))
    .forEach((item) => {
      const key = resolveCorrectionParameterSnapshotKey(item)
      if (!snapshotMap.has(key)) {
        snapshotMap.set(key, item)
      }
    })
  return snapshotMap
}

const resolveCorrectionParameterRule = (
  event: ProcessPoolTimelineEventVO,
  parameterRow: ProductionReportCorrectionParameterRow
) => {
  const routeProcessId = Number(event.routeProcessId)
  if (!Number.isFinite(routeProcessId) || routeProcessId <= 0) {
    return undefined
  }
  const processConfig = processConfigRows.value.find(
    (row) => row.routeProcessId === routeProcessId
  )
  return processConfig?.devices
    .find((device) => requireCorrectionDeviceId(device.deviceId) === parameterRow.deviceId)
    ?.parameters.find((parameter) => parameter.parameterCode === parameterRow.parameterCode)
}

const mergeCorrectionParameterSnapshot = (
  event: ProcessPoolTimelineEventVO,
  parameterRow: ProductionReportCorrectionParameterRow,
  snapshotMap: Map<string, ProductionReportCorrectionParameterRow>
) => {
  const rule = resolveCorrectionParameterRule(event, parameterRow)
  const snapshot = snapshotMap.get(resolveCorrectionParameterSnapshotKey(parameterRow))
  const snapshotTextValue = String(snapshot?.textValue ?? '').trim()
  const snapshotValue = String(snapshot?.value ?? '').trim()
  const valueType = parameterRow.valueType || snapshot?.valueType || rule?.valueType ||
    (parameterRow.textValue || snapshotTextValue ? 'TEXT_STANDARD' : undefined)
  const optionValues = parameterRow.optionValues?.length
    ? parameterRow.optionValues
    : snapshot?.optionValues?.length
      ? snapshot.optionValues
      : rule?.optionValues || []
  const deviceCode = parameterRow.deviceCode || snapshot?.deviceCode
  const frozenRule = deviceCode
    ? resolveProductionParameterRule(resolvePqcPayloadPair(event).rootPayload, deviceCode, parameterRow.parameterCode)
    : undefined
  const hasBounds = (row?: { lowerLimit?: number | string; upperLimit?: number | string }) =>
    [row?.lowerLimit, row?.upperLimit].some(value => value != null && String(value).trim() !== '')
  const range = hasBounds(parameterRow) ? parameterRow : hasBounds(snapshot) ? snapshot : frozenRule ?? rule
  const enriched: ProductionReportCorrectionParameterRow = {
    ...parameterRow,
    standardText: frozenRule?.standardText ?? rule?.standardText,
    parameterName: parameterRow.parameterName || snapshot?.parameterName || rule?.parameterName,
    unit: parameterRow.unit || snapshot?.unit || rule?.unit,
    valueType,
    optionValues,
    value:
      valueType === 'SELECT' || valueType === 'TEXT_STANDARD'
        ? String(parameterRow.textValue ?? parameterRow.value ?? (snapshotTextValue || snapshotValue)).trim()
        : parameterRow.value ?? snapshot?.value,
    textValue: parameterRow.textValue || snapshot?.textValue,
    displayConfig: parameterRow.displayConfig || snapshot?.displayConfig,
    lowerLimit: parameterRow.ranges ? undefined : range?.lowerLimit ?? undefined,
    upperLimit: parameterRow.ranges ? undefined : range?.upperLimit ?? undefined,
    parameterStatus: parameterRow.parameterStatus || snapshot?.parameterStatus || 'NORMAL'
  }
  enriched.originalValue = enriched.value
  return enriched
}

const enrichCorrectionMaterialParameterRows = (
  event: ProcessPoolTimelineEventVO,
  materialRows: ProductionReportCorrectionMaterialRow[],
  snapshotMap: Map<string, ProductionReportCorrectionParameterRow>
) => {
  return materialRows.map((materialRow) => ({
    ...materialRow,
    deviceParameterReadings: materialRow.deviceParameterReadings.map((parameterRow) =>
      mergeCorrectionParameterSnapshot(event, parameterRow, snapshotMap)
    )
  }))
}

const isPlaceholderMaterialName = (value?: string) => {
  const text = String(value ?? '').trim()
  return text === '物料名称未记录' || /^物料\s*\d+$/.test(text)
}

const resolveSubmittedMaterialName = (value: PqcSubmissionPayloadRecord) => {
  const material = isRecord(value.material) ? value.material : undefined
  const candidates = [
    value.materialName,
    value.itemName,
    value.productName,
    value.outputMaterialName,
    material?.materialName,
    material?.name
  ]
  return candidates
    .map((candidate) => String(candidate ?? '').trim())
    .find((candidate) => candidate && !isPlaceholderMaterialName(candidate))
}

const toProductionMaterialRow = (value: unknown): ProductionReportCorrectionMaterialRow | undefined => {
  if (!isRecord(value)) {
    return undefined
  }
  const materialId = requireExactJavaLong(value.materialId, '物料编号')
  const outputQuantity = optionalCorrectionNumber(value.outputQuantity)
  const lossQuantity = optionalCorrectionNumber(value.lossQuantity) ?? 0
  if (outputQuantity === undefined) {
    return undefined
  }
  return {
    materialId,
    materialCode: String(value.materialCode ?? '').trim() || undefined,
    materialName: resolveSubmittedMaterialName(value),
    outputQuantity,
    lossQuantity,
    lossDetails: normalizeSubmissionArray(value.lossDetails)
      .filter((detail): detail is Record<string, unknown> => isRecord(detail))
      .map((detail) => ({
        reasonId: requireLossReasonId(detail.reasonId, '物料损耗原因编号无效'),
        reasonCode: String(detail.reasonCode ?? '').trim() || undefined,
        reasonName:
          String(detail.reasonName ?? detail.reasonCode ?? '').trim() ||
          `损耗原因 ${detail.reasonId}`,
        quantity: optionalCorrectionNumber(detail.quantity) ?? 0
      })),
    selectedDevice: isRecord(value.selectedDevice)
      ? {
          deviceId: requireCorrectionDeviceId(value.selectedDevice.deviceId),
          deviceCode: String(value.selectedDevice.deviceCode ?? '').trim() || undefined,
          deviceName: String(value.selectedDevice.deviceName ?? '').trim() || undefined
        }
      : undefined,
    selectedDevices: normalizeSubmissionArray(value.selectedDevices)
      .filter((device): device is Record<string, unknown> => isRecord(device))
      .map((device) => ({
        deviceId: requireCorrectionDeviceId(device.deviceId),
        deviceCode: String(device.deviceCode ?? '').trim() || undefined,
        deviceName: String(device.deviceName ?? '').trim() || undefined
      })),
    deviceParameterReadings: normalizeSubmissionArray(value.deviceParameterReadings)
      .map(toCorrectionParameterRow)
      .filter((reading): reading is ProductionReportCorrectionParameterRow => Boolean(reading))
  }
}

const mergeSubmittedMaterialIdentity = (
  item: ProductionReportCorrectionMaterialRow,
  snapshot?: ProductionReportCorrectionMaterialRow
): ProductionReportCorrectionMaterialRow => {
  if (!snapshot) {
    return item
  }
  return {
    ...item,
    materialCode: item.materialCode || snapshot.materialCode,
    materialName:
      item.materialName && !isPlaceholderMaterialName(item.materialName)
        ? item.materialName
        : snapshot.materialName
  }
}

const resolveProductionMaterialRows = (row: ProcessPoolTimelineEventVO) => {
  const { rootPayload } = resolvePqcPayloadPair(row)
  const rootPayloadMaterialRows = normalizeSubmissionArray(rootPayload?.materialDetails)
    .map(toProductionMaterialRow)
    .filter((item): item is ProductionReportCorrectionMaterialRow => Boolean(item))
  const rootPayloadMaterialById = new Map(
    rootPayloadMaterialRows.map((item) => [item.materialId, item])
  )
  const source =
    row.materialDetails?.length
      ? row.materialDetails
      : normalizeSubmissionArray(rootPayload?.materialDetails)
  const materialRows: ProductionReportCorrectionMaterialRow[] = source
    .map(toProductionMaterialRow)
    .filter((item): item is ProductionReportCorrectionMaterialRow => Boolean(item))
    .map((item) => mergeSubmittedMaterialIdentity(item, rootPayloadMaterialById.get(item.materialId)))
    .map((item) => ({
      materialId: item.materialId,
      materialCode: item.materialCode,
      materialName: item.materialName,
      outputQuantity: item.outputQuantity,
      lossQuantity: item.lossQuantity,
      lossDetails: item.lossDetails,
      selectedDevice: item.selectedDevice,
      selectedDevices: item.selectedDevices,
      deviceParameterReadings: item.deviceParameterReadings
    }))
  return materialRows
}

const resolveSubmissionMaterialTitle = (item: ProductionReportCorrectionMaterialRow) =>
  formatSubmissionText(
    item.materialName && !isPlaceholderMaterialName(item.materialName)
      ? item.materialName
      : submissionMaterialNameCache.value[String(item.materialId)],
    '物料名称未记录'
  )

const resolveCorrectionMaterialNames = async (
  materialRows: ProductionReportCorrectionMaterialRow[]
) => {
  return await Promise.all(
    materialRows.map(async (item) => {
      const hasRealName = item.materialName && !isPlaceholderMaterialName(item.materialName)
      if (hasRealName) {
        return item
      }
      const material = await MdItemApi.getItem(item.materialId)
      const materialName = String(material?.name || '').trim()
      if (!materialName || isPlaceholderMaterialName(materialName)) {
        throw new Error('所选物料缺少真实名称，不能修改，请核对物料主数据')
      }
      return { ...item, materialName }
    })
  )
}

const enrichSubmissionMaterialNames = async (rows: ProcessPoolTimelineEventVO[]) => {
  const missingMaterialRows = rows
    .flatMap((row) => resolveProductionMaterialRows(row))
    .filter(
      (item) =>
        (!item.materialName || isPlaceholderMaterialName(item.materialName)) &&
        !submissionMaterialNameCache.value[String(item.materialId)]
    )
  const uniqueMaterialRows = [
    ...new Map(missingMaterialRows.map((item) => [item.materialId, item])).values()
  ]
  if (!uniqueMaterialRows.length) {
    return
  }
  const materialNames = await MdItemApi.getItemNames(
    uniqueMaterialRows.map((item) => item.materialId)
  )
  const resolvedEntries = uniqueMaterialRows.map((item) => {
    const materialName = String(materialNames[String(item.materialId)] || '').trim()
    if (!materialName || isPlaceholderMaterialName(materialName)) {
      throw new Error('报工物料缺少真实名称，不能展示明细，请核对物料主数据')
    }
    return [String(item.materialId), materialName] as const
  })
  submissionMaterialNameCache.value = {
    ...submissionMaterialNameCache.value,
    ...Object.fromEntries(resolvedEntries)
  }
}

const resolvePqcItemSnapshotDetails = (row: ProcessPoolTimelineEventVO) => {
  const payloadJsons = row.groupedOriginalPayloadJsons?.length
    ? [...row.groupedOriginalPayloadJsons, row.originalPayloadJson].filter(Boolean)
    : [row.originalPayloadJson].filter(Boolean)
  const detailByKey = new Map<string, PqcItemSnapshotDetail>()
  payloadJsons.forEach((payloadJson) => {
    const { details } = resolvePqcEventItems(payloadJson)
    details.forEach((detail, index) => {
      const key = detail.itemCode || detail.itemName || `${payloadJson}-${index}`
      if (!detailByKey.has(key)) {
        detailByKey.set(key, detail)
      }
    })
  })
  return [...detailByKey.values()]
}

const resolvePqcEventItems = (originalPayloadJson?: string) => {
  const { payload, rootPayload } = resolvePqcPayloadPair({ originalPayloadJson })
  const lossQuantity = normalizePqcItemLossQuantity(resolvePqcPayloadScrapQuantity(rootPayload))
  const sources = [
    rootPayload?.pqcItemDetails,
    payload?.pqcItemDetails,
    rootPayload?.itemResults,
    payload?.itemResults
  ]
  for (const source of sources) {
    const details = normalizePqcItemSnapshotDetails(source, lossQuantity)
    if (details.length) return { details, rootPayload }
  }
  return { details: [], rootPayload }
}

// 规程决定展示名称和顺序，只有实际提交的项目才能产生明细行。
const matchPqcInspectionItems = (details: PqcItemSnapshotDetail[], process: unknown) => {
  // 无填报工序的记录（如模拟完工）只有正式项目明细。
  if (process === undefined) {
    return details.map((detail) => ({
      ...detail,
      displayItemName: detail.itemName || '未配置检验项目名称'
    }))
  }
  const items = isRecord(process) && Array.isArray(process.inspectionItems)
    ? process.inspectionItems.filter(isRecord)
    : []
  const byCode = new Map(items.map((item, index) => [item.itemCode, { item, index }] as const))
  return details
    .map((detail) => {
      const match = detail.itemCode && byCode.get(detail.itemCode)
      return {
        ...detail,
        displayItemName: match
          ? String(match.item.itemName ?? '').trim() || '未配置检验项目名称'
          : '检验项目与填报记录不匹配',
        order: match ? match.index : items.length
      }
    })
    .sort((left, right) => left.order - right.order)
}

// 分组提交只读取各成员的原始快照，不重复展示合并快照，也不跨任务按编码去重。
const resolvePqcInspectionTasks = (row: Pick<ProcessPoolTimelineEventVO,
  'id' | 'submittedAt' | 'initialSubmittedAt' | 'actualEmployeeUserName' | 'submissionReviewStatus' | 'inspectionType' |
  'roundNo' | 'originalPayloadJson' | 'groupedOriginalPayloadJsons'>) => {
  const members = row.groupedOriginalPayloadJsons
  const snapshots = members?.length ? members : [row.originalPayloadJson]
  return snapshots.map((snapshot) => {
    const { details, rootPayload } = resolvePqcEventItems(snapshot)
    return {
      items: matchPqcInspectionItems(details, rootPayload?.selectedProcess),
      eventId: row.id,
      submittedAt: row.submittedAt,
      initialSubmittedAt: row.initialSubmittedAt,
      actualEmployeeUserName: row.actualEmployeeUserName,
      submissionReviewStatus: row.submissionReviewStatus,
      inspectionType: members?.length ? String(rootPayload?.inspectionType ?? '') : row.inspectionType,
      roundNo: members?.length ? rootPayload?.roundNo as number | undefined : row.roundNo,
      inspectionTotal: rootPayload?.inspectionTotal,
      lossQuantity: resolvePqcPayloadScrapQuantity(rootPayload)
    }
  })
}

const flattenPqcInspectionItems = (tasks: ReturnType<typeof resolvePqcInspectionTasks>) =>
  tasks.flatMap(({ items, inspectionType, roundNo, submittedAt, initialSubmittedAt, actualEmployeeUserName, submissionReviewStatus, inspectionTotal }) =>
    items.map((item) => ({
      ...item, inspectionType, roundNo, submittedAt, initialSubmittedAt, actualEmployeeUserName, submissionReviewStatus, inspectionTotal
    }))
  )

const resolvePqcInspectionItemItems = (row: ProcessPoolTimelineEventVO) =>
  flattenPqcInspectionItems(resolvePqcInspectionTasks(row))

type SubmissionTableRow = ProcessPoolTimelineEventVO & {
  pqcLine?: {
    submission: ProcessPoolTimelineEventVO
    item?: PqcItemSnapshotDetail & { displayItemName: string }
    index: number
    submissionSpan: number
    taskSpan: number
    lossQuantity: unknown
  }
}

// 展示按项目，复核仍按原提交。空快照保留一行明确提示，不用任务总量替代样本数。
const buildPqcItemRows = (submission: ProcessPoolTimelineEventVO): SubmissionTableRow[] => {
  const tasks = resolvePqcInspectionTasks(submission)
  const count = tasks.reduce((sum, task) => sum + Math.max(1, task.items.length), 0)
  const rows: SubmissionTableRow[] = []
  for (const task of tasks) {
    const items = task.items.length ? task.items : [undefined]
    items.forEach((item, index) => {
      rows.push({
        ...submission,
        inspectionType: task.inspectionType,
        roundNo: task.roundNo,
        pqcLine: {
          submission,
          item,
          index: rows.length,
          submissionSpan: rows.length === 0 ? count : 0,
          taskSpan: index === 0 ? items.length : 0,
          lossQuantity: task.lossQuantity
        }
      })
    })
  }
  return rows
}

const submissionTableRowKey = (row: SubmissionTableRow) =>
  row.pqcLine ? `${row.id}:${row.pqcLine.index}` : String(row.id)
const submissionEvent = (row: SubmissionTableRow) => row.pqcLine ? row.pqcLine.submission : row
const isSubmissionHead = (row: SubmissionTableRow) => row.pqcLine?.submissionSpan !== 0
const submissionCellSpan = ({ row, column }: { row: SubmissionTableRow; column: { property: string } }) => {
  if (!row.pqcLine || ['inspectionItems', 'completionQuantity', 'pqcResult'].includes(column.property)) {
    return { rowspan: 1, colspan: 1 }
  }
  // 损耗和检验方式由任务共享，勾选和操作由整次提交共享。
  const rowspan = ['lossQuantity', 'inspectionTask'].includes(column.property)
    ? row.pqcLine.taskSpan
    : row.pqcLine.submissionSpan
  return { rowspan, colspan: rowspan ? 1 : 0 }
}

const resolvePqcListJudgement = (row: SubmissionTableRow) => {
  if (!row.pqcLine) return row.pqcResult
  const item = row.pqcLine.item
  return item?.judgement || item?.itemResult
}

// 与检验填报已签名行一致：每个项目按实际样本数以支为单位显示，任务总量不是单项数量。
const formatPqcItemQuantity = (item: PqcItemSnapshotDetail) =>
  item.submittedSampleCount ? formatSubmissionQuantity(item.submittedSampleCount) : '未取得样本'

const formatPqcQuantitySummary = (row: ProcessPoolTimelineEventVO) => {
  const items = resolvePqcInspectionItemItems(row)
  if (!items.length) return '缺少检验项目明细'
  if (items.length === 1) return formatPqcItemQuantity(items[0])
  return items.map((item) => {
    const type = row.groupedOriginalPayloadJsons?.length ? `${resolvePqcInspectionTypeText(item.inspectionType)} ` : ''
    return `${type}${item.displayItemName}：${formatPqcItemQuantity(item)}`
  }).join('；')
}

// 结论取正式检验记录；样本只补充一线填报的数量信息，不重新判定。
const resolvePqcSampleSummary = (row: SubmissionTableRow) => {
  if (row.pqcLine && !row.pqcLine.item?.submittedSampleCount) return ''
  const items = row.pqcLine?.item ? [row.pqcLine.item] : resolvePqcInspectionItemItems(row)
  return items
    .map(({ displayItemName, resultType, sampleValues }) => {
      if (!sampleValues?.length) return ''
      const prefix = items.length > 1 ? `${displayItemName}：` : ''
      if (resultType === 'NUMERIC') return `${prefix}${sampleValues.length} 个数据`
      if (resultType !== 'BOOLEAN') return ''
      const failed = sampleValues.filter((value) => value === '不合格').length
      if (!failed) return ''
      if (items.length > 1) return `${prefix}不合格 ${failed}/${sampleValues.length} 支`
      return failed < sampleValues.length ? `（${failed}/${sampleValues.length} 支）` : ''
    })
    .filter(Boolean)
    .join('；')
}

const showPqcItemRows = computed(() => activeLeaderTab.value === 'PQC' && !isPqcFormHistoryTab.value)
const submissionTableRows = computed<SubmissionTableRow[]>(() =>
  showPqcItemRows.value ? submissionList.value.flatMap(buildPqcItemRows) : submissionList.value
)

const pqcDetailTasks = computed(() => {
  const currentDetail = detail.value
  if (!currentDetail || !isPqcSubmissionRow(currentDetail as ProcessPoolTimelineEventVO)) {
    return []
  }
  if (currentDetail.pqcProcessSubmissions) {
    return currentDetail.pqcProcessSubmissions.flatMap(resolvePqcInspectionTasks)
  }
  return resolvePqcInspectionTasks(currentDetail)
})
const multiplePqcSubmissions = computed(() => pqcDetailTasks.value.length > 1)
const missingPqcSubmissions = computed(() =>
  pqcDetailTasks.value.filter(task => !task.items.length).map(task => task.eventId)
)
const pqcDetailRows = computed(() => flattenPqcInspectionItems(pqcDetailTasks.value))
const pqcDetailTotal = computed(() => pqcDetailRows.value.length)
const pagedPqcDetailRows = computed(() => {
  const pageNo = Math.max(1, Number(pqcDetailQuery.pageNo) || 1)
  const pageSize = Math.max(1, Number(pqcDetailQuery.pageSize) || 10)
  const start = (pageNo - 1) * pageSize
  return pqcDetailRows.value.slice(start, start + pageSize)
})

const formatSubmissionQuantity = (value: unknown) => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return '--'
  }
  return `${displayDecimal(String(value).trim())} 支`
}

// 抽样依据是各任务提交时的生产数量，合并展示时不能把各轮产量相加。
const formatPqcProductionQuantity = (tasks: ReturnType<typeof resolvePqcInspectionTasks>) => {
  const quantities = tasks.map(task => formatSubmissionQuantity(task.inspectionTotal))
  if (new Set(quantities).size <= 1) return quantities[0] ?? '--'
  return tasks.map(({ inspectionType, roundNo }, index) =>
    `${resolvePqcInspectionTypeText(inspectionType)} / 第 ${roundNo ?? '--'} 轮：${quantities[index]}`
  ).join('；')
}

const pqcDetailProductionQuantity = computed(() => {
  const tasks = pqcDetailTasks.value
  if (detail.value?.pqcProcessSubmissions) {
    const quantities = new Set(tasks.map(task => formatSubmissionQuantity(task.inspectionTotal)))
    return [...quantities].join('、')
  }
  return formatPqcProductionQuantity(tasks)
})

const formatPqcItemLossQuantity = (detail: PqcItemSnapshotDetail) =>
  formatSubmissionQuantity(detail.lossQuantity ?? 0)

const formatSubmissionText = (value: unknown, emptyText = '--') => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return emptyText
  }
  return String(value).trim()
}

const readSubmissionNestedRecord = (
  payload: PqcSubmissionPayloadRecord | undefined,
  key: string
) => {
  const value = payload?.[key]
  return isRecord(value) ? value : undefined
}

const readSubmissionPayloadValue = (
  payload: PqcSubmissionPayloadRecord | undefined,
  keys: string[]
) => {
  const fieldValues = readSubmissionNestedRecord(payload, 'fieldValues')
  const pqcDraft = readSubmissionNestedRecord(payload, 'pqcDraft')
  for (const key of keys) {
    const directValue = payload?.[key]
    if (directValue !== undefined && directValue !== null && String(directValue).trim() !== '') {
      return directValue
    }
    const fieldValue = fieldValues?.[key]
    if (fieldValue !== undefined && fieldValue !== null && String(fieldValue).trim() !== '') {
      return fieldValue
    }
    const draftValue = pqcDraft?.[key]
    if (draftValue !== undefined && draftValue !== null && String(draftValue).trim() !== '') {
      return draftValue
    }
  }
  return undefined
}

const resolveSubmissionCompletionQuantity = (row: SubmissionTableRow) => {
  if (row.pqcLine) return row.pqcLine.item ? formatPqcItemQuantity(row.pqcLine.item) : '缺少检验项目明细'
  const { rootPayload } = resolvePqcPayloadPair(row)
  const value = isPqcSubmissionRow(row)
    ? readSubmissionPayloadValue(rootPayload, ['inspectionQuantity', 'actualInspectionQuantity'])
    : readSubmissionPayloadValue(rootPayload, ['outputQuantity', 'OUTPUT_QUANTITY'])
  return formatSubmissionQuantity(value)
}

const resolveSubmissionLossQuantityValue = (row: ProcessPoolTimelineEventVO) => {
  const { rootPayload } = resolvePqcPayloadPair(row)
  return isPqcSubmissionRow(row)
    ? readSubmissionPayloadValue(rootPayload, ['scrapQuantity', 'lossQuantity', 'SCRAP_QUANTITY'])
    : readSubmissionPayloadValue(rootPayload, ['lossQuantity', 'SCRAP_QUANTITY'])
}

// 配件与成品分别计量，同一配件的多个原因不重复计算数量。
const submissionInputLossItems = (payload?: PqcSubmissionPayloadRecord): SubmissionStructuredItem[] => {
  if (!Array.isArray(payload?.inputLosses)) return []
  return payload.inputLosses.filter(isRecord).map((loss, index) => {
    const unit = String(loss.unitName ?? '').trim() || '支'
    return {
      key: `input-loss-${index}`,
      label: String(loss.materialName || loss.materialCode || '配件'),
      valueText: loss.quantity == null ? '--' : `${loss.quantity} ${unit}`
    }
  })
}

const resolveSubmissionLossQuantity = (row: ProcessPoolTimelineEventVO) => {
  const quantity = formatSubmissionQuantity(resolveSubmissionLossQuantityValue(row))
  if (isPqcSubmissionRow(row)) return quantity
  const inputs = submissionInputLossItems(resolvePqcPayloadPair(row).rootPayload)
  if (!inputs.length) return quantity
  return [`成品 ${quantity}`, ...inputs.map(item => `${item.label} ${item.valueText}`)].join('，')
}

const normalizeSubmissionArray = (value: unknown) => (Array.isArray(value) ? value : [])

const resolveProductionClearanceConfirmationText = (
  row: ProcessPoolTimelineEventVO,
  key: ProductionClearanceConfirmationColumnKey
) => {
  const { rootPayload } = resolvePqcPayloadPair(row)
  const confirmation = normalizeSubmissionArray(rootPayload?.clearanceConfirmations).find(
    (item) => isRecord(item) && item.key === key
  )
  if (!isRecord(confirmation)) {
    return '--'
  }
  if (confirmation.confirmed === true) {
    return '已选'
  }
  if (confirmation.confirmed === false) {
    return '未选'
  }
  return '--'
}

const resolveSubmissionLossBreakdownItems = (
  row: ProcessPoolTimelineEventVO
): SubmissionStructuredItem[] => {
  const { rootPayload } = resolvePqcPayloadPair(row)
  const lossQuantity = resolveSubmissionLossQuantityValue(row)
  if (isPqcSubmissionRow(row)) {
    return [
      {
        key: 'pqc-loss',
        label: '损耗数量',
        valueText: formatSubmissionQuantity(lossQuantity)
      }
    ]
  }
  const structuredLossDetails = row.lossDetails?.length
    ? row.lossDetails
    : normalizeSubmissionArray(rootPayload?.lossDetails || rootPayload?.lossReasonDetails)
  const details = structuredLossDetails
    .map((item, index): SubmissionStructuredItem | undefined => {
      if (!isRecord(item)) {
        return undefined
      }
      const quantity = item.quantity ?? item.lossQuantity
      return {
        key: String(item.reasonId ?? item.reasonCode ?? index),
        label: formatSubmissionText(item.reasonName ?? item.reasonCode, '损耗原因'),
        valueText: formatSubmissionQuantity(quantity)
      }
    })
    .filter((item): item is SubmissionStructuredItem => Boolean(item))
  const inputs = submissionInputLossItems(rootPayload)
  if (details.length) return [...details, ...inputs]
  const reasonName = readSubmissionPayloadValue(rootPayload, [
    'lossReasonNameSnapshot',
    'lossReasonCodeSnapshot'
  ])
  return [
    {
      key: 'production-loss',
      label: formatSubmissionText(reasonName, '损耗原因'),
      valueText: formatSubmissionQuantity(lossQuantity)
    },
    ...inputs
  ]
}

const resolveSubmissionEquipmentItems = (
  row: ProcessPoolTimelineEventVO
): SubmissionStructuredItem[] => {
  if (isPqcSubmissionRow(row)) {
    const seen = new Set<string>()
    const items = resolvePqcItemSnapshotDetails(row)
      .map((detail, index): SubmissionStructuredItem | undefined => {
        const equipment = detail.selectedEquipmentName || detail.selectedEquipmentCode
        if (!equipment) {
          return undefined
        }
        const key = String(detail.selectedEquipmentId || detail.selectedEquipmentCode || index)
        if (seen.has(key)) {
          return undefined
        }
        seen.add(key)
        return {
          key,
          label: detail.itemName || detail.itemCode || '检验项目',
          valueText: equipment
        }
      })
      .filter((item): item is SubmissionStructuredItem => Boolean(item))
    return items.length ? items : [{ key: 'empty-equipment', label: '设备', valueText: '--' }]
  }
  const { rootPayload } = resolvePqcPayloadPair(row)
  const parameterDeviceMap = new Map<string, SubmissionStructuredItem>()
  const parameterReadings = row.deviceParameterReadings?.length
    ? row.deviceParameterReadings
    : normalizeSubmissionArray(rootPayload?.deviceParameterReadings)
  parameterReadings.forEach((reading, index) => {
    if (!isRecord(reading)) {
      return
    }
    const deviceText = formatSubmissionText(reading.deviceName || reading.deviceCode, '')
    if (!deviceText) {
      return
    }
    const key = String(reading.deviceId || reading.deviceCode || `${deviceText}-${index}`)
    if (!parameterDeviceMap.has(key)) {
      parameterDeviceMap.set(key, {
        key,
        label: '设备',
        valueText: deviceText
      })
    }
  })
  if (parameterDeviceMap.size) {
    return [...parameterDeviceMap.values()]
  }
  if (row.selectedDevice) {
    const deviceText = [
      row.selectedDevice.deviceName || row.selectedDevice.deviceCode,
      row.selectedDevice.deviceId ? `#${row.selectedDevice.deviceId}` : ''
    ]
      .filter(Boolean)
      .join(' / ')
    return [
      {
        key: String(
          row.selectedDevice.deviceId || row.selectedDevice.deviceCode || 'selected-device'
        ),
        label: '选用设备',
        valueText: deviceText || '--'
      }
    ]
  }
  const rawSelectedDevice = isRecord(rootPayload?.selectedDevice)
    ? rootPayload.selectedDevice
    : undefined
  if (rawSelectedDevice) {
    const deviceText = [
      rawSelectedDevice.deviceName || rawSelectedDevice.deviceCode,
      rawSelectedDevice.deviceId ? `#${rawSelectedDevice.deviceId}` : ''
    ]
      .filter(Boolean)
      .join(' / ')
    return [
      {
        key: String(
          rawSelectedDevice.deviceId || rawSelectedDevice.deviceCode || 'selected-device'
        ),
        label: '选用设备',
        valueText: deviceText || '--'
      }
    ]
  }
  const equipmentParameters = readSubmissionNestedRecord(rootPayload, 'equipmentParameters')
  const deviceText = readSubmissionPayloadValue(rootPayload, ['DEVICE'])
  const deviceLabels = equipmentParameters
    ? Object.keys(equipmentParameters)
    : String(deviceText || '')
        .split('、')
        .map((item) => item.trim())
        .filter(Boolean)
  return deviceLabels.length
    ? deviceLabels.map((label) => ({ key: label, label: '设备', valueText: label }))
    : [{ key: 'empty-equipment', label: '设备', valueText: '--' }]
}

const toFiniteDisplayNumber = (value: unknown) => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return undefined
  }
  const normalized = String(value).replace(/,/g, '').trim()
  const numericValue = Number(normalized)
  return Number.isFinite(numericValue) ? numericValue : undefined
}

const isValueOutOfRange = (value: unknown, lower?: unknown, upper?: unknown) => {
  const numericValue = toFiniteDisplayNumber(value)
  if (numericValue === undefined) {
    return false
  }
  const lowerValue = toFiniteDisplayNumber(lower)
  const upperValue = toFiniteDisplayNumber(upper)
  return (
    (lowerValue !== undefined && numericValue < lowerValue) ||
    (upperValue !== undefined && numericValue > upperValue)
  )
}

const isPqcSampleOutOfRange = (detail: PqcItemSnapshotDetail) => {
  const lower = detail.standardLowerLimit
  const upper = detail.standardUpperLimit
  return (detail.sampleValues || []).some((value) => isValueOutOfRange(value, lower, upper))
}

const formatParameterRangeText = (lower?: unknown, upper?: unknown, unit = '') => {
  if (
    (lower === undefined || lower === null || lower === '') &&
    (upper === undefined || upper === null || upper === '')
  ) {
    return ''
  }
  return `范围 ${displayDecimal(lower ?? '--')} ~ ${displayDecimal(upper ?? '--')}${unit}`
}

const formatSubmissionParameterValueText = (item: PqcSubmissionPayloadRecord) =>
  formatSubmissionText(item.textValue ?? displayDecimal(item.value))

const formatSubmissionDeviceMeteringValidityText = (value?: boolean) => {
  if (value === true) {
    return '计量有效'
  }
  if (value === false) {
    return '计量超期'
  }
  return '计量状态未记录'
}

const resolveSubmissionDeviceInlineMeteringValidity = (
  device: ProcessPoolTimelineSelectedDeviceVO | ProductionReportCorrectionParameterRow
) => ('inMeteringValidityPeriod' in device ? device.inMeteringValidityPeriod : undefined)

const resolveSubmissionDeviceMeteringValidityMap = (
  row: ProcessPoolTimelineEventVO
): Map<string, boolean> => {
  const { rootPayload } = resolvePqcPayloadPair(row)
  const rows = normalizeSubmissionArray(rootPayload?.deviceMeteringValidity)
  const result = new Map<string, boolean>()
  rows.forEach((item) => {
    if (!isRecord(item) || typeof item.inMeteringValidityPeriod !== 'boolean') {
      return
    }
    const keys = [item.deviceId, item.deviceCode]
      .map((value) => String(value ?? '').trim())
      .filter(Boolean)
    keys.forEach((key) => result.set(key, item.inMeteringValidityPeriod as boolean))
  })
  return result
}

const resolvePqcDetailStructuredItems = (
  row: ProcessPoolTimelineEventVO,
  resolveValueText: (detail: PqcItemSnapshotDetail) => string
): SubmissionStructuredItem[] => {
  const details = resolvePqcItemSnapshotDetails(row)
  if (!details.length) {
    return [{ key: 'missing-pqc-detail', label: 'PQC明细', valueText: '--' }]
  }
  return details.map((detail, index) => ({
    key: detail.itemCode || `${detail.itemName || 'pqc-item'}-${index}`,
    label: detail.itemName || detail.itemCode || '检验项',
    valueText: resolveValueText(detail)
  }))
}

const resolvePqcEquipmentNumberItems = (row: ProcessPoolTimelineEventVO) =>
  resolvePqcDetailStructuredItems(row, (detail) =>
    formatSubmissionText(detail.selectedEquipmentNumber, '--')
  )

const resolvePqcAcceptanceStandardItems = (row: ProcessPoolTimelineEventVO) =>
  resolvePqcDetailStructuredItems(row, (detail) => formatPqcSnapshotStandard(detail))

const resolvePqcInspectionMethodItems = (row: ProcessPoolTimelineEventVO) =>
  resolvePqcDetailStructuredItems(row, (detail) =>
    formatSubmissionText(detail.inspectionMethod, '--')
  )

const resolvePqcInspectionJudgementItems = (row: ProcessPoolTimelineEventVO) =>
  resolvePqcDetailStructuredItems(row, (detail) =>
    formatSubmissionText(detail.judgement || detail.itemResult || detail.resultType, '--')
  )

const normalizeProductionParameterRules = (value: unknown): ProductionParameterRuleSnapshot[] => {
  if (Array.isArray(value)) {
    return value.filter(isRecord).map((item) => ({
      parameterCode: formatSubmissionText(item.parameterCode, ''),
      parameterName: formatSubmissionText(item.parameterName, ''),
      standardText: formatSubmissionText(item.standardText, ''),
      unit: formatSubmissionText(item.unit, ''),
      lowerLimit: item.lowerLimit as number | string | undefined,
      upperLimit: item.upperLimit as number | string | undefined
    }))
  }
  if (isRecord(value)) {
    return Object.entries(value).map(([parameterCode, item]) => {
      const record = isRecord(item) ? item : {}
      return {
        parameterCode,
        parameterName: formatSubmissionText(record.parameterName, ''),
        standardText: formatSubmissionText(record.standardText, ''),
        unit: formatSubmissionText(record.unit, ''),
        lowerLimit: record.lowerLimit as number | string | undefined,
        upperLimit: record.upperLimit as number | string | undefined
      }
    })
  }
  return []
}

const resolveProductionParameterRule = (
  payload: PqcSubmissionPayloadRecord | undefined,
  deviceLabel: string,
  parameterCode: string
) => {
  const ruleRoot = readSubmissionNestedRecord(payload, 'equipmentParameterRules')
  const rules = normalizeProductionParameterRules(ruleRoot?.[deviceLabel])
  return rules.find((rule) => rule.parameterCode === parameterCode)
}

const resolveProductionParameterItems = (
  payload: PqcSubmissionPayloadRecord | undefined,
  deviceParameterReadings?: unknown[]
): SubmissionStructuredItem[] => {
  if (deviceParameterReadings?.length) {
    const items = deviceParameterReadings
      .map((item, index): SubmissionStructuredItem | undefined => {
        if (!isRecord(item)) {
          return undefined
        }
        const parameterStatus = formatSubmissionText(item.parameterStatus, 'NORMAL')
        const unit = formatSubmissionText(item.unit, '')
        const abnormal =
          parameterStatus === 'OUT_OF_RANGE' ||
          parameterStatus === 'ABOVE_UPPER' ||
          parameterStatus === 'BELOW_LOWER' ||
          isValueOutOfRange(item.value, item.lowerLimit, item.upperLimit)
        return {
          key: String(item.parameterCode || index),
          label: [
            formatSubmissionText(item.deviceName || item.deviceCode, ''),
            formatSubmissionText(item.parameterName || item.parameterCode, '参数')
          ]
            .filter(Boolean)
            .join(' · '),
          valueText: `${formatSubmissionParameterValueText(item)}${unit}`,
          metaText: item.ranges ? `${formatParameterRanges(item as DeviceParameterRanges)} ${unit}`.trim()
            : formatParameterRangeText(item.lowerLimit, item.upperLimit, unit),
          outOfRange: abnormal,
          parameterStatus
        }
      })
      .filter((item): item is SubmissionStructuredItem => Boolean(item))
    if (items.length) {
      return items
    }
  }
  const equipmentParameters = readSubmissionNestedRecord(payload, 'equipmentParameters')
  if (!equipmentParameters) {
    return [{ key: 'empty-parameter', label: '参数', valueText: '--' }]
  }
  const items: SubmissionStructuredItem[] = []
  Object.entries(equipmentParameters).forEach(([deviceLabel, parameterValues]) => {
    if (!isRecord(parameterValues)) {
      items.push({
        key: deviceLabel,
        label: deviceLabel,
        valueText: formatSubmissionText(displayDecimal(parameterValues))
      })
      return
    }
    Object.entries(parameterValues).forEach(([parameterCode, value]) => {
      const rule = resolveProductionParameterRule(payload, deviceLabel, parameterCode)
      const unit = rule?.unit || ''
      items.push({
        key: `${deviceLabel}-${parameterCode}`,
        label: [deviceLabel, rule?.parameterName || parameterCode].filter(Boolean).join(' · '),
        valueText: `${formatSubmissionText(displayDecimal(value))}${unit}`,
        metaText: formatParameterRangeText(rule?.lowerLimit, rule?.upperLimit, unit),
        outOfRange: isValueOutOfRange(value, rule?.lowerLimit, rule?.upperLimit),
        parameterStatus: isValueOutOfRange(value, rule?.lowerLimit, rule?.upperLimit)
          ? 'ABNORMAL'
          : 'NORMAL'
      })
    })
  })
  return items.length ? items : [{ key: 'empty-parameter', label: '参数', valueText: '--' }]
}

const resolvePqcParameterItems = (row: ProcessPoolTimelineEventVO): SubmissionStructuredItem[] => {
  const details = resolvePqcItemSnapshotDetails(row)
  const items = details.map((detail, detailIndex) => {
    const equipmentText = detail.selectedEquipmentName || detail.selectedEquipmentCode
    const judgementText = detail.judgement || detail.itemResult || detail.resultType
    const outOfRange = isPqcSampleOutOfRange(detail)
    return {
      key: detail.itemCode || `${detail.itemName || 'pqc-parameter'}-${detailIndex}`,
      label: detail.itemName || detail.itemCode || '检验项目',
      valueText: formatPqcSnapshotSampleValues(detail),
      metaText: [
        `标准：${formatPqcSnapshotStandard(detail)}`,
        equipmentText ? `设备：${equipmentText}` : '',
        detail.selectedEquipmentNumber ? `设备编号：${detail.selectedEquipmentNumber}` : '',
        detail.inspectionMethod ? `方法：${detail.inspectionMethod}` : '',
        judgementText ? `判定：${judgementText}` : ''
      ]
        .filter(Boolean)
        .join('；'),
      outOfRange,
      parameterStatus: outOfRange ? 'ABNORMAL' : 'NORMAL'
    }
  })
  return items.length ? items : [{ key: 'empty-parameter', label: '参数', valueText: '--' }]
}

const resolveSubmissionParameterItems = (
  row: ProcessPoolTimelineEventVO
): SubmissionStructuredItem[] => {
  const { rootPayload } = resolvePqcPayloadPair(row)
  return isPqcSubmissionRow(row)
    ? resolvePqcParameterItems(row)
    : resolveProductionParameterItems(
        rootPayload,
        row.deviceParameterReadings?.length
          ? row.deviceParameterReadings
          : normalizeSubmissionArray(rootPayload?.deviceParameterReadings)
      )
}

const isMeaningfulSubmissionText = (value?: string) => {
  const text = String(value ?? '').trim()
  return Boolean(text) && text !== '--'
}

const formatSubmissionDeviceParameterText = (items: SubmissionStructuredItem[]) => {
  const text = items
    .filter((item) => isMeaningfulSubmissionText(item.valueText))
    .map((item) => {
      const statusText = item.outOfRange ? '异常' : ''
      const metaText = [statusText, item.metaText].filter(Boolean).join('，')
      return `${item.label}：${item.valueText}${metaText ? `（${metaText}）` : ''}`
    })
    .join('；')
  return text || '无参数'
}

const toSubmissionMaterialDeviceRow = (
  device: ProcessPoolTimelineSelectedDeviceVO | ProductionReportCorrectionParameterRow,
  key: string,
  parameterItems: SubmissionStructuredItem[],
  inMeteringValidityPeriod?: boolean
): SubmissionMaterialDeviceRow => ({
  key,
  deviceNameText: formatSubmissionText(device.deviceName, '未命名设备'),
  deviceCodeText: formatSubmissionText(
    device.deviceCode || (device.deviceId ? `#${device.deviceId}` : '')
  ),
  meteringValidityText: formatSubmissionDeviceMeteringValidityText(
    inMeteringValidityPeriod ?? resolveSubmissionDeviceInlineMeteringValidity(device)
  ),
  parameterText: formatSubmissionDeviceParameterText(parameterItems),
  hasAbnormalParameter: parameterItems.some((item) => item.outOfRange)
})

const resolveSubmissionMaterialDeviceRows = (
  materialRow: ProductionReportCorrectionMaterialRow,
  materialIndex: number,
  meteringValidityMap: Map<string, boolean>
): SubmissionMaterialDeviceRow[] => {
  const deviceMap = new Map<
    string,
    ProcessPoolTimelineSelectedDeviceVO | ProductionReportCorrectionParameterRow
  >()
  const parameterMap = new Map<string, SubmissionStructuredItem[]>()
  const resolveDeviceKey = (
    device: ProcessPoolTimelineSelectedDeviceVO | ProductionReportCorrectionParameterRow,
    deviceIndex: number
  ) => String(device.deviceId || device.deviceCode || `${materialIndex}-${deviceIndex}`)
  const ensureDevice = (
    device: ProcessPoolTimelineSelectedDeviceVO | ProductionReportCorrectionParameterRow,
    deviceIndex: number
  ) => {
    const key = resolveDeviceKey(device, deviceIndex)
    if (!deviceMap.has(key)) {
      deviceMap.set(key, device)
    }
    return key
  }
  const selectedDevices = [
    ...(materialRow.selectedDevices || []),
    ...(materialRow.selectedDevice ? [materialRow.selectedDevice] : [])
  ]
  selectedDevices
    .filter((device) => device.deviceId || device.deviceCode || device.deviceName)
    .forEach((device, deviceIndex) => ensureDevice(device, deviceIndex))
  materialRow.deviceParameterReadings.forEach((reading, parameterIndex) => {
    const deviceKey = ensureDevice(reading, parameterIndex)
    const parameterItem = resolveProductionParameterItems(undefined, [reading])[0]
    if (!parameterItem || !isMeaningfulSubmissionText(parameterItem.valueText)) {
      return
    }
    const parameterItems = parameterMap.get(deviceKey) || []
    parameterItems.push({
      ...parameterItem,
      key: `${deviceKey}-${parameterItem.key}-${parameterIndex}`,
      label: formatSubmissionText(reading.parameterName || reading.parameterCode, '参数')
    })
    parameterMap.set(deviceKey, parameterItems)
  })
  return [...deviceMap.entries()].map(([key, device]) => {
    const inMeteringValidityPeriod =
      resolveSubmissionDeviceInlineMeteringValidity(device) ??
      meteringValidityMap.get(String(device.deviceId || '')) ??
      meteringValidityMap.get(String(device.deviceCode || ''))
    return toSubmissionMaterialDeviceRow(
      device,
      key,
      parameterMap.get(key) || [],
      inMeteringValidityPeriod
    )
  })
}

const resolveSubmissionMaterialDetailRows = (
  row: ProcessPoolTimelineEventVO
): SubmissionMaterialDetailRow[] => {
  const materialRows = resolveProductionMaterialRows(row)
  const meteringValidityMap = resolveSubmissionDeviceMeteringValidityMap(row)
  if (!materialRows.length) {
    const parameterItems = resolveSubmissionParameterItems(row).filter((item) =>
      isMeaningfulSubmissionText(item.valueText)
    )
    return [
      {
        key: `submission-${row.id}`,
        materialText: formatSubmissionText(row.productName || row.productCode, '提交物料'),
        outputQuantityText: resolveSubmissionCompletionQuantity(row),
        lossQuantityText: resolveSubmissionLossQuantity(row),
        lossDetailText: resolveSubmissionLossBreakdownItems(row)
          .map((item) => `${item.label}：${item.valueText}`)
          .join('；'),
        devices: resolveSubmissionEquipmentItems(row)
          .filter((item) => isMeaningfulSubmissionText(item.valueText))
          .map((item) =>
            toSubmissionMaterialDeviceRow(
              { deviceName: item.valueText },
              item.key,
              parameterItems,
              meteringValidityMap.get(item.key)
            )
          )
      }
    ]
  }
  return materialRows.map((item, index) => {
    return {
      key: String(item.materialId || index),
      materialText: resolveSubmissionMaterialTitle(item),
      outputQuantityText: formatSubmissionQuantity(item.outputQuantity),
      lossQuantityText: formatSubmissionQuantity(item.lossQuantity),
      lossDetailText:
        item.lossDetails
          .map((detail) => `${detail.reasonName}：${formatSubmissionQuantity(detail.quantity)}`)
          .join('；') || '--',
      devices: resolveSubmissionMaterialDeviceRows(item, index, meteringValidityMap)
    }
  })
}

const resolveSubmissionMaterialSummaryItems = (
  row: ProcessPoolTimelineEventVO
): SubmissionStructuredItem[] => {
  const materialRows = resolveProductionMaterialRows(row)
  const materialCount = materialRows.length || 1
  const lossReasonCount = resolveSubmissionLossBreakdownItems(row).filter((item) =>
    isMeaningfulSubmissionText(item.valueText)
  ).length
  return [
    {
      key: 'material-count',
      label: '物料',
      valueText: `${materialCount} 个物料`
    },
    {
      key: 'loss-summary',
      label: '损耗',
      valueText: `损耗 ${resolveSubmissionLossQuantity(row)}${lossReasonCount ? ` / ${lossReasonCount} 类` : ''}`
    }
  ]
}

const resolveSubmissionDeviceSummaryItems = (
  row: ProcessPoolTimelineEventVO
): SubmissionStructuredItem[] => {
  const devices = resolveSubmissionEquipmentItems(row)
    .map((item) => item.valueText)
    .filter(isMeaningfulSubmissionText)
  if (!devices.length) {
    return [{ key: 'empty-device-summary', label: '设备', valueText: '--' }]
  }
  const uniqueDevices = [...new Set(devices)]
  return [
    {
      key: 'device-summary',
      label: '设备',
      valueText:
        uniqueDevices.length === 1
          ? uniqueDevices[0]
          : `${uniqueDevices.length} 台：${uniqueDevices.slice(0, 2).join('、')}${
              uniqueDevices.length > 2 ? '等' : ''
            }`
    }
  ]
}

const resolveSubmissionParameterSummaryItems = (
  row: ProcessPoolTimelineEventVO
): SubmissionStructuredItem[] => {
  const parameters = resolveSubmissionParameterItems(row).filter((item) =>
    isMeaningfulSubmissionText(item.valueText)
  )
  if (!parameters.length) {
    return [{ key: 'empty-parameter-summary', label: '参数', valueText: '--' }]
  }
  const abnormalCount = parameters.filter((item) => item.outOfRange).length
  return [
    {
      key: 'parameter-summary',
      label: '参数',
      valueText: `${parameters.length} 项${abnormalCount ? ` / 异常 ${abnormalCount} 项` : ''}`
    }
  ]
}

const formatPqcSnapshotSampleValues = (detail: PqcItemSnapshotDetail) =>
  detail.sampleValues?.length ? detail.sampleValues.map(displayDecimal).join('、') : '未填写'

const formatPqcSnapshotStandard = formatPqcReviewStandard

const resolvePqcInspectionTypeText = (value: unknown) => {
  if (value === 'FIRST') return '首检'
  if (value === 'PATROL') return '巡检'
  if (value === 'FINAL') return '末检'
  return String(value ?? '').trim()
}

const resolveSubmissionReviewStatusText = (status?: string) => {
  if (status === 'APPROVED') return '正确'
  if (status === 'REJECTED') return '不正确'
  return '待判定'
}

const resolveSubmissionReviewTagType = (status?: string) => {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'danger'
  return 'info'
}

const buildSubmissionParams = (): TeamLeaderSubmissionPageReqVO => {
  return {
    listFilters: queryParams.listFilters,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    leaderType: resolveCurrentLeaderType(),
    submitDate:
      typeof queryParams.submitDate === 'string'
        ? queryParams.submitDate.trim() || undefined
        : undefined,
    employeeUserId: normalizePositiveNumber(queryParams.employeeUserId),
    processId: normalizePositiveNumber(queryParams.processId),
    deviceId: normalizePositiveNumber(queryParams.deviceId),
    templateType: queryParams.templateType || undefined,
    workOrderId: normalizePositiveNumber(queryParams.workOrderId),
    workOrderCode: queryParams.workOrderCode?.trim() || undefined,
    productId: normalizePositiveNumber(queryParams.productId),
    productKeyword: queryParams.productKeyword?.trim() || undefined,
    inspectionType: queryParams.inspectionType || undefined,
    roundNo: normalizePositiveNumber(queryParams.roundNo),
    submissionReviewStatus: isPqcFormHistoryTab.value
      ? 'APPROVED'
      : activeLeaderTab.value === 'PQC' || showProductionReportModule.value
        ? 'PENDING'
        : queryParams.submissionReviewStatus || undefined,
    pqcFormView: isPqcFormHistoryTab.value
      ? 'HISTORY'
      : activeLeaderTab.value === 'PQC'
        ? 'CURRENT'
        : undefined,
    allocationView: isProductionLeader.value
      ? isProductionReportHistoryTab.value
        ? 'HISTORY'
        : 'WORKBENCH'
      : undefined
  }
}

const deletingSubmissionId = ref<number>()
const deleteOrphanSubmission = async (row: ProcessPoolTimelineEventVO) => {
  if (!canDeleteOrphanSubmission(row)) return
  try {
    await ElMessageBox.confirm('确认删除这条报工记录？仅用于清理孤儿数据；活跃订单中存在对应生产订单时不能删除。', '删除报工记录', { type: 'warning' })
  } catch (action) {
    if (action === 'cancel' || action === 'close') return
    throw action
  }
  deletingSubmissionId.value = row.id
  try {
    await deleteTeamLeaderOrphanSubmission(row.id)
    ElMessage.success('报工记录已删除')
    await refreshSubmissionList()
  } finally {
    deletingSubmissionId.value = undefined
  }
}

let submissionReadGeneration = 0
// 依赖方需要原始失败信号来回滚筛选。仅在交互入口接住已由本列表展示的那一次读取异常。
const displayedSubmissionFailures = new WeakSet<Error>()
function consumeDisplayedSubmissionError(error: unknown) {
  return error instanceof Error && displayedSubmissionFailures.delete(error)
}
function handleDisplayedSubmissionFailure(error: unknown) {
  if (!consumeDisplayedSubmissionError(error)) throw error
  return false
}
function refreshSubmissionList() {
  return getSubmissionList().catch(handleDisplayedSubmissionFailure)
}

async function getSubmissionList() {
  clearApprovalSelection()
  const generation = ++submissionReadGeneration
  // 切换到报工/检验列表时，分页组件挂载后才会回填每页条数。用最终分页参数发起查询。
  const context = () => JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  const initialContext = context()
  await nextTick()
  if (generation !== submissionReadGeneration) return false
  if (initialContext !== context()) {
    loading.value = false
    return false
  }
  const diagnosticId = `pqc-submission-${Date.now()}-${generation}`
  const startedAt = Date.now()
  const params = buildSubmissionParams()
  const listName = params.leaderType === 'PQC'
    ? params.pqcFormView === 'HISTORY' ? 'PQC 检验历史' : 'PQC 检验管理'
    : params.allocationView === 'HISTORY' ? '生产报工历史' : '生产报工管理'
  const scope = JSON.stringify(params)
  const isCurrent = () => generation === submissionReadGeneration && initialContext === context() && scope === JSON.stringify(buildSubmissionParams())
  loading.value = true
  console.info('[PQC_LIST] start', { requestId: diagnosticId, generation, leaderType: activeLeaderTab.value, pageNo: queryParams.pageNo, pageSize: queryParams.pageSize })
  const slowTimer = window.setTimeout(() => {
    console.warn('[PQC_LIST] still_pending', { requestId: diagnosticId, generation, elapsedMs: Date.now() - startedAt })
  }, 30000)
  loadError.value = ''
  let readCompleted = false
  try {
    const data = await getTeamLeaderSubmissionPage(params)
    if (!isCurrent()) {
      console.warn('[PQC_LIST] stale_response', { requestId: diagnosticId, generation, elapsedMs: Date.now() - startedAt })
      return false
    }
    const list = data.list || []
    await enrichSubmissionMaterialNames(list)
    readCompleted = true
    if (!isCurrent()) return false
    submissionList.value = list
    if (activeLeaderTab.value === 'PQC' && pqcApprovalRange.value !== ALL_PQC_RANGES &&
        !pqcApprovalRanges.value.some(option => option.key === pqcApprovalRange.value)) {
      pqcApprovalRange.value = ALL_PQC_RANGES
    }
    submissionTotal.value = data.total || 0
    console.info('[PQC_LIST] success', { requestId: diagnosticId, generation, elapsedMs: Date.now() - startedAt, rowCount: list.length, total: data.total || 0 })
    return true
  } catch (error) {
    if (readCompleted) throw error
    console.error('[PQC_LIST] error', { requestId: diagnosticId, generation, elapsedMs: Date.now() - startedAt, stale: !isCurrent() })
    if (!isCurrent()) return false
    submissionList.value = []
    submissionTotal.value = 0
    loadError.value = submissionListProblem(error, listName)
    if (error instanceof Error) displayedSubmissionFailures.add(error)
    throw error
  } finally {
    window.clearTimeout(slowTimer)
    console.info('[PQC_LIST] finish', { requestId: diagnosticId, generation, elapsedMs: Date.now() - startedAt, current: isCurrent() })
    if (generation === submissionReadGeneration) loading.value = false
  }
}

const {
  state: submissionMultiFilterState,
  applyMultiFilter: applySubmissionMultiFilterState,
  updateState: updateSubmissionMultiFilterState,
  removeCondition: removeSubmissionMultiFilterCondition,
  clearMultiFilterParams: clearSubmissionMultiFilterParams
} = useTableMultiFilter(
  'mes.processPool.teamLeader.submissions',
  submissionMultiFilterDefinitions,
  queryParams,
  getSubmissionList
)

const clearSubmissionFilterParams = () => {
  queryParams.employeeUserId = undefined
  queryParams.processId = undefined
  queryParams.deviceId = undefined
  queryParams.templateType = undefined
  queryParams.workOrderId = undefined
  queryParams.workOrderCode = undefined
  queryParams.productId = undefined
  queryParams.productKeyword = undefined
  queryParams.inspectionType = undefined
  queryParams.roundNo = undefined
  if (isPqcFormHistoryTab.value) {
    queryParams.submissionReviewStatus = 'APPROVED'
    return
  }
  if (isProductionReportHistoryTab.value) {
    queryParams.submissionReviewStatus = undefined
    return
  }
  queryParams.submissionReviewStatus = undefined
}

const resetSubmissionQueryParams = (leaderType: TeamLeaderType) => {
  queryParams.pageNo = 1
  queryParams.pageSize = 10
  queryParams.leaderType = leaderType
  queryParams.submitDate = getInitialSubmissionDate(leaderType)
}

const clearSubmissionVisibleFilterState = () => {
  updateSubmissionMultiFilterState({
    conditions: [],
    appliedConditions: [],
    activeConditionId: undefined
  })
}

const isInitialDefaultSubmitDateCondition = (condition: {
  id?: string
  key?: string
  operator?: string
  value?: unknown
}) => {
  const conditionIdentity = condition.id || condition.key
  const conditionValue = typeof condition.value === 'string' ? condition.value.trim() : ''
  return (
    conditionIdentity === 'submitDate' &&
    condition.key === 'submitDate' &&
    (condition.operator || 'eq') === 'eq' &&
    conditionValue === (queryParams.submitDate || getDefaultSubmissionDate())
  )
}

const clearInitialSubmissionVisibleDefaultFilter = () => {
  if (submissionMultiFilterState.appliedConditions.length > 0) return
  const isDefaultSubmitDateOnly =
    submissionMultiFilterState.conditions.length === 1 &&
    isInitialDefaultSubmitDateCondition(submissionMultiFilterState.conditions[0])
  if (!isDefaultSubmitDateOnly) return
  clearSubmissionVisibleFilterState()
}

const applySubmissionMultiFilter = async () => {
  await applySubmissionMultiFilterState().catch(handleDisplayedSubmissionFailure)
}

const resetSubmissionMultiFilter = async () => {
  const leaderType = activeLeaderTab.value
  clearSubmissionVisibleFilterState()
  clearSubmissionMultiFilterParams()
  clearSubmissionFilterParams()
  resetSubmissionQueryParams(leaderType)
  submissionList.value = []
  submissionTotal.value = 0
  loadError.value = ''
  await getSubmissionList().catch(handleDisplayedSubmissionFailure)
}

watch(() => route.query.workbenchTab, (tab) => {
  if (props.leaderType !== 'PRODUCTION' || route.query.handoffTaskId !== undefined) return
  if (tab === 'activeOrder' || tab === 'report') activeProductionModuleTab.value = tab
})

let submissionDetailReadGeneration = 0
watch(activePqcModuleTab, async (tab, previousTab) => {
  if (previousTab === 'detail') {
    // 快速返回后再打开下一条，上一条迟到的响应不能覆盖新详情。
    submissionDetailReadGeneration++
    detailLoading.value = false
    detail.value = undefined
    pqcDetailFullyReviewed.value = false
  }
  // 详情页隐藏来源表格，返回同一列表时保留筛选条件、页码和表格内容。
  const resumeSource = tab === pqcDetailSourceTab.value
  pqcDetailSourceTab.value =
    tab === 'detail' && (previousTab === 'management' || previousTab === 'history') &&
    route.query.handoffTaskId === undefined ? previousTab : undefined
  if (pqcDetailSourceTab.value || resumeSource) return

  resetBatchApproval()
  if (tab === 'personnel' && activeLeaderTab.value === 'PQC') {
    await refreshPqcPersonnel()
  }
  if ((tab === 'management' || tab === 'history') && activeLeaderTab.value === 'PQC') {
    // 切换列表会重建筛选栏，同时清除上一列表的服务端条件和旧行。
    queryParams.listFilters = undefined
    submissionList.value = []
    submissionTotal.value = 0
    queryParams.leaderType = 'PQC'
    queryParams.pageNo = 1
    queryParams.submissionReviewStatus = tab === 'history' ? 'APPROVED' : undefined
    clearInitialSubmissionVisibleDefaultFilter()
    await getSubmissionList().catch(handleDisplayedSubmissionFailure)
  }
})

watch(activeProductionModuleTab, async (tab) => {
  if ((tab === 'report' || tab === 'reportHistory') && activeLeaderTab.value === 'PRODUCTION') {
    queryParams.leaderType = 'PRODUCTION'
    queryParams.pageNo = 1
    queryParams.submissionReviewStatus = undefined
    clearInitialSubmissionVisibleDefaultFilter()
    await getSubmissionList().catch(handleDisplayedSubmissionFailure)
  }
  if (tab === 'personnel' && activeLeaderTab.value === 'PRODUCTION') {
    await refreshProductionPersonnel()
  }
  if (tab === 'activeOrder' && activeLeaderTab.value === 'PRODUCTION') {
    await loadActiveOrders().catch((error) => {
      ElMessage.error(resolveErrorMessage(error, '活跃订单加载失败'))
    })
  }
})

const loadLegacyProductionWorkbenchData = () => {
  refreshProductionPersonnel()
  loadTeamDeviceOptions().catch((error) => {
    ElMessage.error(resolveErrorMessage(error, '班组设备列表加载失败'))
  })
  loadActiveOrders().catch((error) => {
    ElMessage.error(resolveErrorMessage(error, '活跃订单加载失败'))
  })
}

const handleLeaderTypeChange = async (value: string | number) => {
  const selectedTab = String(value) as WorkbenchLeaderTab
  const leaderType = selectedTab as TeamLeaderType
  activeLeaderTab.value = leaderType
  if (leaderType === 'PRODUCTION') {
    if (!showProductionModuleTabs.value) {
      loadLegacyProductionWorkbenchData()
    }
  } else {
    if (!showPqcModuleTabs.value || activePqcModuleTab.value === 'personnel') {
      refreshPqcPersonnel()
    }
  }
  await resetSubmissionMultiFilter()
}

const loadSubmissionDetail = async (
  eventId: number,
  pqc?: { history: boolean; row: ProcessPoolTimelineEventVO }
) => {
  const generation = ++submissionDetailReadGeneration
  detailLoading.value = true
  detail.value = undefined
  pqcDetailQuery.pageNo = 1
  try {
    const result = pqc
      ? await getTeamLeaderPqcProcessDetail(eventId, pqc.history)
      : await getTeamLeaderSubmissionDetail(eventId, resolveCurrentLeaderType())
    if (generation === submissionDetailReadGeneration) {
      if (pqc && !pqc.history &&
          (pqc.row.activeOrderId == null || pqc.row.workOrderId == null ||
           String(result.activeOrderId) !== String(pqc.row.activeOrderId) ||
           String(result.workOrderId) !== String(pqc.row.workOrderId))) {
        throw new Error('检验详情与所选记录的订单信息不一致，请刷新列表后重试')
      }
      detail.value = result
    }
  } catch (error) {
    const message = resolveErrorMessage(error, '员工提交详情加载失败')
    if (generation !== submissionDetailReadGeneration) {
      console.error('已离开的提交详情加载失败', eventId, message)
      return
    }
    ElMessage.error(message)
  } finally {
    if (generation === submissionDetailReadGeneration) detailLoading.value = false
  }
}

const backToPqcManagement = () => {
  activePqcModuleTab.value = 'management'
  rememberLeaderTab('inspectionTab', 'management')
}

const openDetail = async (event: ProcessPoolTimelineEventVO) => {
  const eventId = requirePositiveNumber(event.id, '工序池提交事件编号不能为空')
  if (activeLeaderTab.value === 'PQC' && showPqcModuleTabs.value) {
    const history = isPqcFormHistoryTab.value
    detailVisible.value = false
    activePqcModuleTab.value = 'detail'
    await loadSubmissionDetail(eventId, { history, row: event })
    return
  }
  detailVisible.value = true
  await loadSubmissionDetail(eventId)
}

const leaderReviewGuard = createFormalActionGuard(() => JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath, reviewEvent.value?.id, reviewDialogMode.value]))
const resetLeaderReviewContext = () => {
  leaderReviewGuard.invalidate()
  reviewSubmitting.value = false
  reviewForm.problem = undefined
  reviewForm.reviewSignaturePassword = ''
  reviewForm.clearanceConfirmed = true
}
watch(reviewVisible, resetLeaderReviewContext, { flush: 'sync' })
watch(() => route.fullPath, () => { resetLeaderReviewContext(); reviewVisible.value = false }, { flush: 'sync' })
onBeforeUnmount(resetLeaderReviewContext)
onDeactivated(resetLeaderReviewContext)
watch(() => approvalInvalidation.syncSession().key, () => { resetLeaderReviewContext(); reviewVisible.value = false }, { flush: 'sync' })

const openReview = async (event: ProcessPoolTimelineEventVO) => {
  resetLeaderReviewContext()
  requirePositiveNumber(event.id, '工序池提交事件编号不能为空')
  if (!isProductionLeader.value && (!detail.value || String(detail.value.id) !== String(event.id) ||
      !pqcDetailFullyReviewed.value || pqcReviewContextKey(detail.value.expectedReviews) !== pqcReviewContextKey(event.expectedReviews))) {
    await openDetail(event)
    ElMessage.info('请逐项核对检验记录，完成全部复核后再电子签名')
    return
  }
  if (route.query.handoffReadOnly === '1' || !canReviewSubmission(event)) {
    ElMessage.error('已完成复核的提交不能重复复核')
    return
  }
  if (!isProductionLeader.value && (!event.expectedReviews?.length ||
      event.expectedReviews.some((member) => !member.payloadHash || member.reviewId == null ||
        member.reviewRound == null || member.revisionId == null))) {
    ElMessage.error('PQC记录缺少审核上下文，请刷新后重新复核')
    return
  }
  reviewDialogMode.value = 'REVIEW'
  reviewEvent.value = structuredClone(toRaw(event))
  reviewForm.reviewStatus = 'APPROVED'
  resetReviewReportState()
  reviewForm.reviewRemark = ''
  reviewForm.reviewSignaturePassword = ''
  reviewVisible.value = true
  const isCurrent = leaderReviewGuard.capture()
  if (isProductionLeader.value) {
    try {
      await loadActiveOrders()
    } catch (error) {
    if (!isCurrent()) return
      ElMessage.error(resolveErrorMessage(error, '活跃订单加载失败'))
    }
  }
}

const openPqcSubmissionNonconformanceReview = (row: ProcessPoolTimelineEventVO) => {
  requirePositiveNumber(row.id, '工序池提交事件编号不能为空')
  if (!canOpenPqcSubmissionNonconformanceReview(row)) {
    ElMessage.error('当前PQC提交记录不能发起不合格审查')
    return
  }
  const query: Record<string, string> = {
    activeOrderId: String(row.activeOrderId),
    autoCreate: '1',
    sourceType: 'PQC_SUBMISSION',
    sourceId: String(row.id)
  }
  router.push({
    name: 'MesProFeedbackEdhrNonconformanceReview',
    query
  })
}

const openProductionReject = (event: ProcessPoolTimelineEventVO, mode: 'REJECTION' | 'WITHDRAWAL' | 'CLOSE_WRONG_EMPLOYEE' = 'REJECTION') => {
  if (!requireWritableHandoff()) return
  requirePositiveNumber(event.id, '工序池提交事件编号不能为空')
  const withdrawing = mode === 'WITHDRAWAL'
  if (mode === 'CLOSE_WRONG_EMPLOYEE') {
    if (!canCloseWrongEmployeeReturn(event)) {
      ElMessage.error('该报工无法结束整改，请刷新后核对')
      return
    }
  } else if (withdrawing ? !canWithdrawProductionApproval(event) : !canRejectProductionSubmission(event)) {
    ElMessage.error(withdrawing ? '当前报工不能撤回批准，请刷新后核对' : '已放行或已处理的生产报工不能驳回')
    return
  }
  resetLeaderReviewContext()
  reviewDialogMode.value = mode
  reviewEvent.value = structuredClone(toRaw(event))
  reviewForm.reviewStatus = 'REJECTED'
  reviewForm.reviewRemark = ''
  reviewForm.reviewSignaturePassword = ''
  resetReviewReportState()
  reviewVisible.value = true
}

const openProductionApproval = (event: ProcessPoolTimelineEventVO) => {
  if (!requireWritableHandoff()) return
  reviewVisible.value = false
  resetLeaderReviewContext()
  if (!canApproveProductionSubmission(event)) {
    ElMessage.error('当前生产报工不能批准，请刷新后核对处理状态')
    return
  }
  reviewDialogMode.value = 'APPROVAL'
  reviewEvent.value = structuredClone(toRaw(event))
  reviewForm.reviewStatus = 'APPROVED'
  reviewForm.reviewRemark = ''
  reviewForm.reviewSignaturePassword = ''
  resetReviewReportState()
  try {
    requireProductionDisplayedReview()
    reviewVisible.value = true
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '批准信息加载失败'))
  }
}

const requireProductionDisplayedReview = () => {
  const context = reviewEvent.value?.expectedReviews?.[0]
  if (!context || reviewEvent.value?.expectedReviews?.length !== 1 ||
      context.eventId !== reviewEvent.value?.id || !context.payloadHash ||
      context.revisionId == null || context.reviewId == null || context.reviewRound == null ||
      !context.reviewStatus || context.allocationVersion == null) {
    throw new Error('生产记录缺少复核信息，请刷新后重新复核')
  }
  if (reviewDialogMode.value === 'APPROVAL') {
    const problem = internalReviewProblem(reviewEvent.value)
    if (problem) throw new Error(problem)
  }
  return structuredClone(toRaw(context))
}

const submitReview = async () => {
  if (!requireWritableHandoff()) return
  if (reviewSubmitting.value || reviewForm.problem?.blocked) return
  if (activeLeaderTab.value === 'PQC' && reviewBlocked.value) {
    ElMessage.error('请先完成本次签名组的全部项目复核')
    return
  }
  reviewForm.problem = undefined
  let isCurrent = leaderReviewGuard.capture()
  const mode = reviewDialogMode.value
  if (mode === 'APPROVAL' && !reviewForm.clearanceConfirmed) {
    ElMessage.error('请先确认清场后再签名批准')
    return
  }
  const status = reviewForm.reviewStatus
  const productionLeader = isProductionLeader.value
  const withdrawing = mode === 'WITHDRAWAL'
  if (withdrawing && (!reviewEvent.value || !canWithdrawProductionApproval(reviewEvent.value))) {
    ElMessage.error('当前报工不能撤回批准，请刷新后核对')
    return
  }
  const eventId = requirePositiveNumber(reviewEvent.value?.id, '原记录信息不完整，请刷新后重新选择')
  const approvalEvent = approvalInvalidation.captureHandoffSourceSuccess('PROCESS_POOL_EVENT', eventId)
  if (mode !== 'CLOSE_WRONG_EMPLOYEE' && status === 'REJECTED' && !reviewForm.reviewRemark.trim()) {
    ElMessage.error(withdrawing ? '请填写撤回原因，说明需要修改的内容' : '退回复核必须填写复核说明')
    return
  }
  reviewSubmitting.value = true
  let writeCompleted = false
  let awaitingReceipt = false
  // 仅在签名前置校验已通过、写请求已发起后才可能丢失回执。
  const waitForReceipt = <T,>(request: Promise<T>) => {
    awaitingReceipt = true
    return request
  }
  try {
    const leaderType = resolveCurrentLeaderType()
    const reviewRemark = reviewForm.reviewRemark.trim() || undefined
    if (mode === 'APPROVAL') {
      const expectedReview = requireProductionDisplayedReview()
      await waitForReceipt(approveTeamLeaderProductionReport({
        eventId,
        leaderType: 'PRODUCTION',
        expectedReview,
        expectedVersion: expectedReview.allocationVersion,
        idempotencyKey: getOrCreateProductionReportApproveIdempotencyKey({
          eventId,
          leaderType: 'PRODUCTION',
          expectedVersion: expectedReview.allocationVersion,
          expectedReview,
          reviewRemark
        }),
        reviewRemark,
        ...buildReviewSignaturePayload()
      }))
    } else if (mode === 'CLOSE_WRONG_EMPLOYEE') {
      const expectedReview = requireProductionDisplayedReview()
      if (!reviewEvent.value || !canCloseWrongEmployeeReturn(reviewEvent.value) ||
          expectedReview.reviewStatus !== 'REJECTED' || !(expectedReview.reviewId > 0)) {
        throw new Error('原驳回记录已变化，请刷新后核对')
      }
      const closed = await waitForReceipt(closeWrongEmployeeReturn({ eventId, expectedReview, ...buildReviewSignaturePayload() }))
      if (closed !== true) throw new Error('未确认整改已结束，请刷新核对')
    } else if (mode === 'REJECTION' || withdrawing) {
      // 撤回追加一轮签名退回，保留原批准和本次查看的版本，避免撤回已变化的报工。
      const expectedReview = requireProductionDisplayedReview()
      if (withdrawing && (expectedReview.reviewStatus !== 'APPROVED' || !(expectedReview.reviewId > 0))) {
        throw new Error('原批准记录已变化，请刷新后核对')
      }
      const reviewSignaturePayload = buildReviewSignaturePayload()
      await waitForReceipt(reviewTeamLeaderSubmission({
        leaderType: 'PRODUCTION',
        eventId,
        reviewStatus: 'REJECTED',
        expectedReview,
        reviewRemark,
        ...reviewSignaturePayload
      }, { ignoreErrorMessage: true }))
    } else {
      const reviewSignaturePayload = buildReviewSignaturePayload()
      await waitForReceipt(reviewTeamLeaderSubmission({
        leaderType,
        eventId,
        reviewStatus: status,
        expectedReviews: reviewEvent.value?.expectedReviews,
        reviewRemark,
        ...reviewSignaturePayload
      }, { ignoreErrorMessage: true }))
    }
    awaitingReceipt = false
    writeCompleted = true
    approvalInvalidation.publishEdhrSuccess(approvalEvent)
    if (!isCurrent()) return
    const successMessage = {
      APPROVAL: '生产报工已批准',
      WITHDRAWAL: '已撤回批准，报工已退回一线生产修改',
      CLOSE_WRONG_EMPLOYEE: '误报整改已结束，原报工仍为驳回状态',
      REJECTION: '生产报工已驳回，请线下联系实际员工核对',
      REVIEW: leaderType === 'PQC' && status === 'APPROVED' ? '检验记录已批准' : '复核已提交'
    }
    ElMessage.success(successMessage[mode])
    reviewVisible.value = false
    isCurrent = leaderReviewGuard.capture()
    if (
      productionLeader &&
      (status === 'APPROVED' || mode === 'REJECTION' || withdrawing)
    ) {
      await Promise.all([getSubmissionList(), loadActiveOrders()])
    } else {
      if (leaderType === 'PQC') {
        ++submissionDetailReadGeneration
        detail.value = undefined
        reviewEvent.value = undefined
        if (activePqcModuleTab.value === 'detail') backToPqcManagement()
      }
      await getSubmissionList()
    }
  } catch (error) {
    if (!isCurrent()) return
    if (awaitingReceipt) {
      reviewForm.reviewSignaturePassword = ''
      reviewForm.problem = submissionReviewProblem(error, {
        action: withdrawing ? '撤回' : mode === 'CLOSE_WRONG_EMPLOYEE' ? '结束整改' : status === 'REJECTED' ? '驳回' : '批准',
        production: productionLeader,
        canReplayApproval: mode === 'APPROVAL',
        record: reviewEvent.value
      })
    } else if (writeCompleted) {
      // 列表读取失败已在页内常驻提示。只有其他更新失败需另行提醒。
      const listFailureShown = error instanceof Error && displayedSubmissionFailures.delete(error)
      reviewVisible.value = false
      if (!listFailureShown) ElMessage.error('本次操作已生效，但列表更新失败。请刷新核对，勿重复提交。')
    } else {
      ElMessage.error(resolveErrorMessage(error, '未能核对原记录，尚未提交，请刷新后核对'))
    }
  } finally {
    if (isCurrent()) reviewSubmitting.value = false
  }
}

const resetCorrectionFormForEvent = (
  event: ProcessPoolTimelineEventVO,
  eventId: number,
  correctionMode: 'PRODUCTION' | 'PQC'
) => {
  correctionForm.correctionMode = correctionMode
  correctionForm.eventId = eventId
  correctionForm.outputQuantity = undefined
  correctionForm.materialDetails = []
  correctionForm.lossDetails = []
  correctionForm.deviceParameterReadings = []
  correctionForm.pqcActualInspectionQuantity = undefined
  correctionForm.pqcScrapQuantity = 0
  correctionForm.pqcItemResults = []
  correctionForm.changeReason = ''
  correctionForm.signaturePassword = ''
  initializeCorrectionMaterialDeviceTabs([])
  correctionEvent.value = event
}

const openProductionCorrection = async (
  event: ProcessPoolTimelineEventVO,
  eventId: number,
  isCurrent: () => boolean
) => {
  const outputQuantity = Number(event.outputQuantity)
  if (!Number.isFinite(outputQuantity) || outputQuantity < 0 || (outputQuantity === 0 && !isReturnedLossOnly(event))) {
    throw new Error('报工记录缺少有效的完成数量，不能修改')
  }
  const routeProcessId = requirePositiveNumber(event.routeProcessId, '报工记录缺少路线工序快照')
  const configuredReasons =
    processConfigRows.value.find((row) => row.routeProcessId === routeProcessId)?.lossReasons || []
  const lossRowMap = new Map<string, ProductionReportCorrectionLossDetailRow>()
  ;(event.lossDetails || []).forEach((item) => {
    const reasonId = requireLossReasonId(item.reasonId, '报工损耗明细缺少原因编号')
    const quantity = Number(item.quantity)
    if (!Number.isFinite(quantity) || quantity < 0) {
      throw new Error('报工损耗明细数量无效，不能修改')
    }
    lossRowMap.set(reasonId, {
      reasonId,
      reasonCode: item.reasonCode,
      reasonName: item.reasonName || item.reasonCode || `损耗原因 ${reasonId}`,
      quantity: Number(((lossRowMap.get(reasonId)?.quantity ?? 0) + quantity).toFixed(3))
    })
  })
  configuredReasons
    .filter((item) => item.enabled)
    .forEach((item) => {
      if (!lossRowMap.has(String(item.id))) {
        lossRowMap.set(String(item.id), {
          reasonId: item.id,
          reasonCode: item.reasonCode,
          reasonName: item.reasonName,
          quantity: 0
        })
      }
    })

  if (!lossRowMap.has('-1')) {
    lossRowMap.set('-1', {
      reasonId: '-1', reasonCode: 'SYSTEM_OTHER_LOSS', reasonName: '其他损耗', quantity: 0
    })
  }

  const snapshotMap = buildCorrectionParameterSnapshotMap(event)
  const materialDetails = enrichCorrectionMaterialParameterRows(
    event,
    await resolveCorrectionMaterialNames(resolveProductionMaterialRows(event)),
    snapshotMap
  )
  const materialKeys = new Set(materialDetails.flatMap(material =>
    material.deviceParameterReadings.map(resolveCorrectionParameterSnapshotKey)))
  const parameterRows = [...snapshotMap.entries()]
    .filter(([key]) => !materialKeys.has(key))
    .map(([, row]) => mergeCorrectionParameterSnapshot(event, row, snapshotMap))
  if (!isCurrent()) return
  // The report totals include material losses. Only the remainder belongs to the report itself.
  const reportLossRows = new Map([...lossRowMap].map(([key, value]) => [key, { ...value }]))
  for (const material of materialDetails) {
    const existing = new Set(material.lossDetails.map(row => String(row.reasonId)))
    for (const detail of material.lossDetails) {
      const report = reportLossRows.get(String(detail.reasonId))
      if (report) report.quantity = Number((report.quantity - detail.quantity).toFixed(3))
    }
    for (const [key, reason] of lossRowMap) {
      if (!existing.has(key) && (key === '-1' || configuredReasons.some(r => r.enabled && String(r.id) === key))) {
        material.lossDetails.push({ ...reason, quantity: 0 })
      }
    }
    material.lossDetails = material.lossDetails.map(row => ({ ...row, originalQuantity: row.quantity }))
  }
  resetCorrectionFormForEvent(event, eventId, 'PRODUCTION')
  correctionForm.outputQuantity = outputQuantity
  correctionForm.materialDetails = materialDetails
  initializeCorrectionMaterialDeviceTabs(correctionForm.materialDetails)
  correctionForm.lossDetails = [...reportLossRows.values()]
    .filter(row => !materialDetails.length || row.quantity > 0)
    .map(row => ({ ...row, originalQuantity: row.quantity }))
  correctionForm.deviceParameterReadings = parameterRows
  correctionVisible.value = true
}

const openPqcCorrection = (event: ProcessPoolTimelineEventVO, eventId: number) => {
  const { rootPayload } = resolvePqcPayloadPair(event)
  const actualInspectionQuantity = Number(
    readSubmissionPayloadValue(rootPayload, ['inspectionQuantity', 'actualInspectionQuantity'])
  )
  if (!Number.isInteger(actualInspectionQuantity) || actualInspectionQuantity <= 0) {
    throw new Error('PQC表单缺少有效的检验数量，不能修改')
  }
  const scrapQuantityValue = readSubmissionPayloadValue(rootPayload, [
    'scrapQuantity',
    'lossQuantity',
    'SCRAP_QUANTITY'
  ])
  const scrapQuantity = scrapQuantityValue === undefined ? 0 : Number(scrapQuantityValue)
  if (!Number.isInteger(scrapQuantity) || scrapQuantity < 0) {
    throw new Error('PQC表单损耗数量无效，不能修改')
  }
  const pqcItems = resolvePqcItemSnapshotDetails(event)
  if (!pqcItems.length) {
    throw new Error('PQC表单缺少检验项目明细，不能修改')
  }

  resetCorrectionFormForEvent(event, eventId, 'PQC')
  correctionForm.pqcActualInspectionQuantity = actualInspectionQuantity
  correctionForm.pqcScrapQuantity = scrapQuantity
  correctionForm.pqcItemResults = pqcItems.map((item) => {
    const itemCode = String(item.itemCode || '').trim()
    if (!itemCode) {
      throw new Error('PQC表单检验项目缺少项目编码，不能修改')
    }
    const sampleValues = item.sampleValues || []
    if (!sampleValues.length) {
      throw new Error(`PQC项目 ${item.itemName || itemCode} 缺少样本值，不能修改`)
    }
    return {
      itemCode,
      itemName: item.itemName,
      selectedEquipmentId: item.selectedEquipmentId,
      selectedEquipmentNumber: item.selectedEquipmentNumber,
      standardLowerLimit: item.standardLowerLimit,
      standardUpperLimit: item.standardUpperLimit,
      standardPrecision: item.standardPrecision,
      resultType: item.resultType,
      sampleValuesText: normalizePqcSampleText(sampleValues),
      sampleQuantity: requirePositiveNumber(
        readSubmissionPayloadValue(rootPayload, ['inspectionItemPlan'])?.[itemCode],
        `PQC项目 ${item.itemName || itemCode} 缺少冻结抽样计划，不能修改`)
    }
  })
  correctionVisible.value = true
}

const openCorrection = async (event: ProcessPoolTimelineEventVO) => {
  if (!requireWritableHandoff()) return
  if (correctionSubmitting.value) return
  correctionVisible.value = false
  correctionCredentialType.value = undefined
  correctionGuard.invalidate()
  const isCurrent = correctionGuard.capture()
  try {
    const eventId = requirePositiveNumber(event.id, '工序池提交事件编号不能为空')
    if (isPqcSubmissionRow(event) && event.released) {
      ElMessage.error('已放行的PQC表单只能在历史中查看')
      return
    }
    if (!canCorrectSubmission(event)) {
      ElMessage.error(isPqcSubmissionRow(event) ? 'PQC历史表单不能修改' : '当前报工不能修改')
      return
    }
    if (isPqcSubmissionRow(event)) {
      const current = await getTeamLeaderSubmissionDetail(eventId, resolveCurrentLeaderType())
      if (!isCurrent()) return
      if (Number(current.id) !== eventId || current.released || !canCorrectSubmission(current)) {
        throw new Error('当前PQC记录已变化或已放行，请刷新后核对')
      }
      openPqcCorrection(current, eventId)
      return
    }
    const current = await getTeamLeaderSubmissionDetail(eventId, resolveCurrentLeaderType())
    if (!isCurrent()) return
    if (Number(current.id) !== eventId || !canCorrectSubmission(current)) throw new Error('记录已变化，请刷新后核对')
    const credentialType = await loadProductionCorrectionCredentialType(current)
    if (!isCurrent()) return
    correctionCredentialType.value = credentialType
    await openProductionCorrection(current, eventId, isCurrent)
  } catch (error) {
    if (!isCurrent()) return
    ElMessage.error(resolveErrorMessage(error, '修改入口打开失败'))
  }
}

const requireCorrectionAuditFields = () => {
  const expectedRevisionId = Number(correctionEvent.value?.displayedRevisionId)
  const expectedPayloadHash = correctionEvent.value?.displayedPayloadHash
  if (!Number.isSafeInteger(expectedRevisionId) || expectedRevisionId < 0 || !expectedPayloadHash) {
    throw new Error('缺少记录版本，请重新打开补正页面')
  }
  const changeReason = correctionForm.changeReason.trim()
  if (!changeReason) {
    throw new Error('修改原因不能为空')
  }
  if (!correctionForm.signaturePassword) {
    throw new Error('签名凭据不能为空')
  }
  if (correctionChangePreview.value.length === 0) {
    throw new Error('没有可提交的变更')
  }
  return {
    changeReason,
    expectedRevisionId,
    expectedPayloadHash,
    ...correctionFields.capture(), signaturePassword: correctionForm.signaturePassword
  }
}

const buildProductionCorrectionRequest = () => {
  let expectedRejectedReviewId: string | undefined
  if (correctionEvent.value?.submissionReviewStatus === 'REJECTED') {
    const reviews = correctionEvent.value.expectedReviews?.filter(item =>
      String(item.eventId) === String(correctionEvent.value?.id) && item.reviewStatus === 'REJECTED') || []
    if (reviews.length !== 1) throw new Error('缺少唯一原退回轮次，请刷新后重新打开整改记录')
    expectedRejectedReviewId = requireExactJavaLong(reviews[0].reviewId, '原退回轮次')
  }
  const outputQuantity = Number(correctionForm.outputQuantity)
  if (!Number.isFinite(outputQuantity) || outputQuantity < 0 ||
      (outputQuantity === 0 && !isReturnedLossOnly(correctionEvent.value))) {
    throw new Error('完成数量必须大于 0')
  }
  const auditFields = requireCorrectionAuditFields()
  const lossByReason = new Map<string, number>()
  for (const row of [...correctionForm.lossDetails, ...correctionForm.materialDetails.flatMap(m => m.lossDetails)]) {
    const reason = requireLossReasonId(row.reasonId, '损耗原因不能为空')
    if (!Number.isFinite(row.quantity) || row.quantity < 0) throw new Error(`${row.reasonName}的损耗数量不能留空或小于 0`)
    if (row.quantity > 0) lossByReason.set(reason, Number(((lossByReason.get(reason) ?? 0) + row.quantity).toFixed(3)))
  }
  if (outputQuantity === 0 && (!lossByReason.size || !correctionForm.materialDetails.length ||
      correctionForm.materialDetails.some(item => Number(item.outputQuantity) !== 0))) {
    throw new Error('请核对单独报损的产量和损耗数量')
  }
  return {
    eventId: requirePositiveNumber(correctionForm.eventId, '工序池提交事件编号不能为空'),
    expectedRejectedReviewId,
    outputQuantity,
    materialDetails: correctionForm.materialDetails.map((item) => {
      const materialOutputQuantity = optionalCorrectionNumber(item.outputQuantity)
      const materialLossQuantity = optionalCorrectionNumber(item.lossQuantity)
      if (materialOutputQuantity === undefined || materialOutputQuantity < 0) {
        throw new Error('物料完成数量不能小于 0')
      }
      if (materialLossQuantity === undefined || materialLossQuantity < 0) {
        throw new Error('物料损耗数量不能小于 0')
      }
      return {
        materialId: requireExactJavaLong(item.materialId, '物料编号'),
        outputQuantity: materialOutputQuantity,
        lossQuantity: materialLossQuantity,
        lossDetails: item.lossDetails
          .filter((detail) => Number(detail.quantity) > 0)
          .map((detail) => ({
            reasonId: requireLossReasonId(detail.reasonId, '物料损耗原因不能为空'),
            quantity: Number(detail.quantity)
          })),
        selectedDevice: item.selectedDevice
          ? { deviceId: requireCorrectionDeviceId(item.selectedDevice.deviceId) }
          : undefined,
        selectedDevices: resolveCorrectionMaterialDevices(item).map((device) => ({
          deviceId: requireCorrectionDeviceId(device.deviceId)
        })),
        deviceParameterReadings: item.deviceParameterReadings.flatMap((parameter) => {
          const submittedValue = normalizeCorrectionParameterSubmitValue(parameter)
          if (submittedValue === undefined) return []
          return {
            deviceId: requireCorrectionDeviceId(parameter.deviceId),
            parameterCode: parameter.parameterCode,
            ...submittedValue
          }
        })
      }
    }),
    lossDetails: Array.from(lossByReason, ([reasonId, quantity]) => ({ reasonId, quantity })),
    deviceParameterReadings: correctionParameterRows().flatMap((item) => {
      const submittedValue = normalizeCorrectionParameterSubmitValue(item)
      if (submittedValue === undefined) return []
      return {
        deviceId: requireCorrectionDeviceId(item.deviceId),
        parameterCode: item.parameterCode,
        ...submittedValue
      }
    }),
    ...auditFields
  }
}

const getPqcCorrectionActualQuantity = () => Math.max(0, ...correctionForm.pqcItemResults.map(item =>
  parsePqcSampleText(item.sampleValuesText).length))

const buildPqcCorrectionRequest = () => {
  const actualInspectionQuantity = getPqcCorrectionActualQuantity()
  if (!Number.isInteger(actualInspectionQuantity) || actualInspectionQuantity <= 0) {
    throw new Error('PQC检验数量必须为正整数')
  }
  const scrapQuantity = Number(correctionForm.pqcScrapQuantity)
  if (!Number.isInteger(scrapQuantity) || scrapQuantity < 0) {
    throw new Error('PQC损耗数量必须为0或正整数')
  }
  if (scrapQuantity > actualInspectionQuantity) {
    throw new Error('PQC损耗数量不能大于检验数量')
  }
  const auditFields = requireCorrectionAuditFields()
  const itemResults = correctionForm.pqcItemResults.map((item) => {
    const itemCode = item.itemCode.trim()
    if (!itemCode) {
      throw new Error('PQC检验项目编码不能为空')
    }
    const sampleValues = parsePqcSampleText(item.sampleValuesText)
    if (sampleValues.length < item.sampleQuantity) {
      throw new Error(`PQC项目 ${item.itemName || itemCode} 的样本数量不能少于规程要求的${item.sampleQuantity}支`)
    }
    return {
      itemCode,
      selectedEquipmentId: normalizePositiveNumber(item.selectedEquipmentId),
      selectedEquipmentNumber: item.selectedEquipmentNumber?.trim() || undefined,
      sampleValues
    }
  })
  if (!itemResults.length) {
    throw new Error('PQC检验项目不能为空')
  }
  return {
    eventId: requirePositiveNumber(correctionForm.eventId, '工序池提交事件编号不能为空'),
    actualInspectionQuantity,
    scrapQuantity,
    itemResults,
    ...auditFields
  }
}

const submitCorrection = async () => {
  if (!requireWritableHandoff()) return
  if (!correctionVisible.value || correctionSubmitting.value) return
  let isCurrent = correctionGuard.capture()
  const eventId = requirePositiveNumber(correctionEvent.value?.id, '工序池提交事件编号不能为空')
  const approvalEvent = ['APPROVED', 'REJECTED'].includes(correctionEvent.value?.submissionReviewStatus || '')
    ? approvalInvalidation.captureHandoffSourceSuccess('PROCESS_POOL_EVENT', eventId) : undefined
  const valid = await correctionFormRef.value?.validate?.().catch(() => false)
  if (!isCurrent() || valid === false || correctionSubmitting.value) return
  correctionSubmitting.value = true
  let writeSucceeded = false
  try {
    const isPqcCorrection = correctionForm.correctionMode === 'PQC'
    if (isPqcCorrection) {
      await correctProcessPoolPqcInspection(buildPqcCorrectionRequest())
    } else {
      await correctProcessPoolProductionReport(buildProductionCorrectionRequest())
    }
    if (approvalEvent) approvalInvalidation.publishEdhrSuccess(approvalEvent)
    writeSucceeded = true
    if (!isCurrent()) return
    if (approvalEvent && !approvalInvalidation.isCurrent(approvalEvent.session.key)) return
    ElMessage.success(
      isPqcCorrection ? 'PQC表单修改已提交，修改日志已记录'
        : correctionQuantityReduced.value ? '数量已修改，请点击批准，确认订单和数量后重新审核'
        : '修改已提交，请重新批准或驳回此项修改'
    )
    correctionVisible.value = false
    isCurrent = correctionGuard.capture()
    await getSubmissionList()
  } catch (error) {
    if (!isCurrent()) return
    ElMessage.error(
      resolveErrorMessage(
        error,
        writeSucceeded ? '更正已成功，但列表刷新失败' : correctionForm.correctionMode === 'PQC' ? 'PQC表单修改失败' : '报工修改失败'
      )
    )
  } finally {
    if (isCurrent()) correctionSubmitting.value = false
  }
}

const disposition = ref<WorkOrderAbnormalDisposition>()
const closeRemark = ref('')
const closeCredential = ref('')
let dispositionScope = ''

const resetDisposition = () => {
  disposition.value = undefined
  closeRemark.value = ''
  closeCredential.value = ''
  dispositionScope = ''
}

const canDisposeAbnormal = (row: TeamLeaderActiveOrderRespVO) =>
  isProductionLeader.value && !handoffReadOnly.value && row.abnormal && !row.readBlocked &&
  isOwnedActiveOrder(row) && !isActiveOrderFrozen(row) && !isActiveOrderNcrClosed(row) &&
  row.activeStatus === 'ACTIVE' && row.businessStatus === 'ACTIVE' && !row.releaseApplicationStatus &&
  checkPermi(['mes:pro-process-pool-team-leader:abnormal']) &&
  checkPermi(['mes:pro-process-pool-team-leader:review'])

const openAbnormalDisposition = async (row: TeamLeaderActiveOrderRespVO) => {
  if (abnormalSubmitting.value || !canDisposeAbnormal(row)) return
  const scope = activeOrderReadScope()
  abnormalSubmitting.value = true
  try {
    // 旧汇总没有异常编号。仅使用当前所属订单现场读取的处置版本。
    const detail = await getWorkOrderAbnormalDisposition(String(row.id))
    if (scope !== activeOrderReadScope() || !canDisposeAbnormal(row)) return
    if (detail.activeOrderId !== String(row.id) || detail.workOrderCode !== row.workOrderCode ||
        detail.batchCode !== row.batchCode || !detail.abnormalId || !detail.expectedVersion) {
      throw new Error('订单或异常信息已变更，请刷新列表')
    }
    dispositionScope = scope
    disposition.value = detail
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '读取工单异常失败'))
  } finally {
    abnormalSubmitting.value = false
  }
}

const submitDisposition = async () => {
  const detail = disposition.value
  if (abnormalSubmitting.value || !detail || !closeRemark.value.trim() || !closeCredential.value.trim()) return
  if (dispositionScope !== activeOrderReadScope() || !requireWritableHandoff()) {
    resetDisposition()
    return
  }
  abnormalSubmitting.value = true
  try {
    const closed = await closeWorkOrderAbnormal({
      activeOrderId: detail.activeOrderId,
      abnormalId: detail.abnormalId,
      expectedVersion: detail.expectedVersion,
      closeRemark: closeRemark.value.trim(),
      ...closeFields.capture(), signaturePassword: closeCredential.value
    })
    if (closed !== true) throw new Error('未收到异常解除回执，请刷新核对')
    if (dispositionScope !== activeOrderReadScope()) return
    resetDisposition()
    ElMessage.success('本条工单异常已解除')
    await handleRefreshActiveOrders()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '解除工单异常失败，请刷新核对'))
  } finally {
    closeCredential.value = ''
    abnormalSubmitting.value = false
  }
}

const resetAbnormalForm = () => {
  abnormalForm.activeOrderId = 0
  abnormalForm.workOrderCode = ''
  abnormalForm.batchCode = ''
  abnormalForm.abnormalDescription = ''
  abnormalFormRef.value?.clearValidate?.()
}

const openAbnormalDialog = (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  if (isActiveOrderNcrClosed(row)) {
    ElMessage.warning('该生产周期已由QA处置结束，仅可查看')
    return
  }
  if (row.abnormal) {
    ElMessage.warning(row.abnormalReason || '该订单已报异常')
    return
  }
  resetAbnormalForm()
  abnormalForm.activeOrderId = requirePositiveNumber(row.id, '未关联有效的活跃订单')
  abnormalForm.workOrderCode = row.workOrderCode?.trim() || '未记录订单号'
  abnormalForm.batchCode = row.batchCode?.trim() || ''
  abnormalDialogVisible.value = true
}

const submitAbnormal = async () => {
  if (!requireWritableHandoff()) return
  const valid = await abnormalFormRef.value?.validate?.()
  if (valid === false) return
  if (activeOrderTestResetSubmitting.value) return
  const activeOrderId = requirePositiveNumber(abnormalForm.activeOrderId, '未关联有效的活跃订单')
  abnormalSubmitting.value = true
  try {
    const currentActiveOrder = await findCurrentActiveOrder(activeOrderId)
    if (!currentActiveOrder) {
      throw new Error('当前活跃订单已不在实时活跃列表中，请刷新后重试')
    }
    if (currentActiveOrder.readBlocked) {
      throw new Error(currentActiveOrder.readBlockReason || '当前活跃订单数据异常，请刷新后重试')
    }
    if (isActiveOrderNcrClosed(currentActiveOrder)) {
      throw new Error('该生产周期已由QA处置结束，仅可查看，不能上报异常')
    }
    if (!requireWritableHandoff()) return
    await markAndReportWorkOrderAbnormal({
      activeOrderId,
      abnormalDescription: abnormalForm.abnormalDescription.trim()
    })
    await loadActiveOrders()
    abnormalDialogVisible.value = false
    ElMessage.success('异常已上报')
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '异常上报失败'))
  } finally {
    abnormalSubmitting.value = false
  }
}

const resetActiveOrderForm = () => {
  activeOrderCandidateRequest++
  activeOrderErpCode.value = ''
  activeOrderSyncedCandidates.value = []
  activeOrderForm.workOrderId = undefined
  activeOrderSelectedCandidate.value = undefined
  activeOrderCandidateKeyword.value = ''
  activeOrderCandidateOptions.value = []
  activeOrderCandidateError.value = ''
  activeOrderCandidateLoading.value = false
}

const openActiveOrderDialog = () => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  resetActiveOrderForm()
  activeOrderAddDialogVisible.value = true
}

const findActiveOrderCandidateById = (workOrderId: number | string) =>
  activeOrderCandidateOptions.value.find(
    (candidate) => parsePositiveRouteQueryId(candidate.workOrderId) === parsePositiveRouteQueryId(workOrderId)
  )

const findActiveOrderCandidateByCode = (workOrderCode: string) =>
  activeOrderCandidateOptions.value.find(
    (candidate) => candidate.workOrderCode.trim() === workOrderCode.trim()
  )

const activeOrderSubmitLabel = computed(() => {
  if (activeOrderSelectedCandidate.value?.candidateState === 'REUSABLE') return '确认复用'
  if (activeOrderSelectedCandidate.value?.candidateState === 'RECOVERABLE') return '恢复活跃订单'
  return '加入活跃订单'
})

const handleActiveOrderCandidateClear = () => {
  activeOrderForm.workOrderId = undefined
  activeOrderSelectedCandidate.value = undefined
  activeOrderCandidateKeyword.value = ''
  activeOrderCandidateError.value = ''
}

const handleActiveOrderCandidateChange = (value?: number | string) => {
  const workOrderId = parsePositiveRouteQueryId(value)
  if (!workOrderId) {
    handleActiveOrderCandidateClear()
    return
  }
  const selectedCandidate = findActiveOrderCandidateById(workOrderId)
  if (!selectedCandidate) {
    activeOrderForm.workOrderId = undefined
    activeOrderSelectedCandidate.value = undefined
    activeOrderCandidateError.value = '请选择订单号/产品候选'
    return
  }
  activeOrderForm.workOrderId = selectedCandidate.workOrderId
  activeOrderSelectedCandidate.value = selectedCandidate
  activeOrderCandidateKeyword.value = selectedCandidate.workOrderCode
  activeOrderCandidateError.value = ''
}

const searchActiveOrderCandidates = async (keyword: string) => {
  if (activeOrderErpSyncing.value) return
  const requestId = ++activeOrderCandidateRequest
  const searchText = keyword.trim()
  activeOrderCandidateKeyword.value = searchText
  activeOrderCandidateError.value = ''
  if (!searchText) {
    activeOrderCandidateLoading.value = false
    // 打开空白远程下拉框时，展示本次已同步的候选，保留手动选择步骤。
    activeOrderCandidateOptions.value = activeOrderSyncedCandidates.value
    handleActiveOrderCandidateClear()
    return
  }
  if (
    activeOrderSelectedCandidate.value &&
    activeOrderSelectedCandidate.value.workOrderCode !== searchText
  ) {
    activeOrderForm.workOrderId = undefined
    activeOrderSelectedCandidate.value = undefined
  }
  activeOrderCandidateLoading.value = true
  try {
    const candidates = await searchTeamLeaderActiveOrderCandidates(searchText)
    if (requestId !== activeOrderCandidateRequest) return
    activeOrderCandidateOptions.value = candidates
    const workOrderId = parsePositiveRouteQueryId(activeOrderForm.workOrderId)
    if (workOrderId && !findActiveOrderCandidateById(workOrderId)) {
      activeOrderForm.workOrderId = undefined
      activeOrderSelectedCandidate.value = undefined
    }
  } catch (error) {
    if (requestId !== activeOrderCandidateRequest) return
    activeOrderCandidateOptions.value = []
    activeOrderForm.workOrderId = undefined
    activeOrderSelectedCandidate.value = undefined
    activeOrderCandidateError.value = resolveErrorMessage(error, '订单号/产品候选搜索失败')
    ElMessage.error(activeOrderCandidateError.value)
  } finally {
    if (requestId === activeOrderCandidateRequest) activeOrderCandidateLoading.value = false
  }
}

const syncActiveOrderFromErp = async () => {
  if (!requireWritableHandoff()) return
  if (activeOrderErpSyncing.value || maintenanceSubmitting.value) return
  const code = activeOrderErpCode.value.trim()
  if (!code) return
  activeOrderErpSyncing.value = true
  activeOrderCandidateRequest++
  activeOrderCandidateLoading.value = false
  let synced = false
  let resultMessage = ''
  try {
    if (!requireWritableHandoff()) return
    const result = await syncTeamLeaderProductionOrder(code)
    synced = true
    // 同步与加入分开：刷新本地候选，但必须由用户重新选择并确认路线。
    handleActiveOrderCandidateClear()
    activeOrderCandidateOptions.value = []
    activeOrderSyncedCandidates.value = []
    activeOrderCandidateKeyword.value = result.code
    activeOrderCandidateOptions.value = await searchTeamLeaderActiveOrderCandidates(result.code)
    activeOrderSyncedCandidates.value = activeOrderCandidateOptions.value
    if (activeOrderCandidateOptions.value.length === 0) {
      resultMessage = `订单 ${result.code} 已加入生产订单列表，但不在当前账号负责的产品范围内。请联系工艺路线维护人检查该产品的路线绑定、路线是否已生效，以及路线中的生产组长配置；完成后重新搜索订单号。`
      activeOrderCandidateError.value = resultMessage
    } else {
      resultMessage = `订单 ${result.code} 已加入生产订单列表。请确认工艺路线正确，再从上方下拉框选择并加入活跃订单。`
    }
  } catch (error) {
    const reason = resolveErrorMessage(error, '请求失败，请检查服务状态后重试')
    resultMessage = synced
      ? `订单 ${code} 已加入生产订单列表，但下拉候选刷新失败：${reason}。请重新搜索该订单。`
      : `订单 ${code} 获取失败：${reason}`
    if (synced) activeOrderCandidateError.value = resultMessage
  } finally {
    activeOrderErpSyncing.value = false
  }
  await ElMessageBox.alert(resultMessage, synced ? '订单获取结果' : '订单获取失败', {
    type: synced && !activeOrderCandidateError.value ? 'success' : 'warning',
    confirmButtonText: '知道了',
    showClose: false,
    closeOnClickModal: false,
    closeOnPressEscape: false
  })
}

const resolveActiveOrderCandidateByKeyword = async () => {
  const keyword = activeOrderCandidateKeyword.value.trim()
  if (!keyword) {
    return undefined
  }
  const localCandidate = findActiveOrderCandidateByCode(keyword)
  if (localCandidate) {
    return localCandidate
  }
  activeOrderCandidateLoading.value = true
  try {
    activeOrderCandidateOptions.value = await searchTeamLeaderActiveOrderCandidates(keyword)
    return findActiveOrderCandidateByCode(keyword)
  } catch (error) {
    activeOrderCandidateOptions.value = []
    activeOrderCandidateError.value = resolveErrorMessage(error, '订单号/产品候选搜索失败')
    ElMessage.error(activeOrderCandidateError.value)
    return undefined
  } finally {
    activeOrderCandidateLoading.value = false
  }
}

const requireSelectedActiveOrderCandidateWorkOrderId = async () => {
  const workOrderId = parsePositiveRouteQueryId(activeOrderForm.workOrderId)
  let selectedCandidate = activeOrderSelectedCandidate.value
  if (
    workOrderId &&
    selectedCandidate &&
    parsePositiveRouteQueryId(selectedCandidate.workOrderId) === workOrderId &&
    findActiveOrderCandidateById(workOrderId)
  ) {
    if (!selectedCandidate.eligible) {
      throw new Error(selectedCandidate.ineligibleReason || '当前订单不可加入活跃订单池')
    }
    return workOrderId
  }
  selectedCandidate = await resolveActiveOrderCandidateByKeyword()
  if (!selectedCandidate) {
    throw new Error('请选择订单号/产品候选')
  }
  if (!selectedCandidate.eligible) {
    throw new Error(selectedCandidate.ineligibleReason || '当前订单不可加入活跃订单池')
  }
  activeOrderForm.workOrderId = selectedCandidate.workOrderId
  activeOrderSelectedCandidate.value = selectedCandidate
  activeOrderCandidateKeyword.value = selectedCandidate.workOrderCode
  activeOrderCandidateError.value = ''
  const selectedId = parsePositiveRouteQueryId(selectedCandidate.workOrderId)
  if (!selectedId) throw new Error('请选择订单号/产品候选')
  return selectedId
}

const activeOrderCommitSuccessMessage = (action: TeamLeaderActiveOrderCommitAction) => {
  if (action === 'ADD') return '活跃订单已加入'
  if (action === 'REUSE') return '活跃订单已存在'
  if (action === 'RECOVER') return '活跃订单已恢复'
  throw new Error(`活跃订单提交回执动作无效：${String(action)}`)
}

const submitAddActiveOrder = async () => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value || activeOrderErpSyncing.value) return
  if (!activeOrderSelectedCandidate.value) {
    ElMessage.warning('请先从下拉框选择订单，并确认工艺路线正确')
    return
  }
  maintenanceSubmitting.value = true
  let writeCompleted = false
  try {
    const workOrderId = await requireSelectedActiveOrderCandidateWorkOrderId()
    const approvalEvent = approvalInvalidation.captureHandoffSourceSuccess('WORK_ORDER', workOrderId)
    if (!requireWritableHandoff()) return
    const materialSelections: Record<string, string> = {}
    for (const choice of activeOrderSelectedCandidate.value.materialChoices ?? []) {
      const id = activeOrderMaterialSelections.value[choice.key]
      if (!id || !Object.prototype.hasOwnProperty.call(choice.options, id)) {
        throw new Error(`${choice.label}请选择一种物料`)
      }
      materialSelections[choice.key] = id
    }
    const receipt = await addTeamLeaderActiveOrder(
      { workOrderId, materialSelections }, { ignoreErrorMessage: true }
    )
    writeCompleted = true
    if (receipt.action === 'ADD') approvalInvalidation.publishEdhrSuccess(approvalEvent)
    requirePositiveNumber(receipt.activeOrderId, '活跃订单提交回执未关联订单')
    const successMessage = activeOrderCommitSuccessMessage(receipt.action)
    ElMessage.success(successMessage)
    activeOrderAddDialogVisible.value = false
    resetActiveOrderForm()
    activeOrderQuery.pageNo = 1
    await loadActiveOrders()
  } catch (error) {
    ElMessage.error(
      resolveErrorMessage(
        error,
        writeCompleted ? '活跃订单已提交，但结果反馈或列表刷新失败' : '活跃订单加入失败'
      )
    )
  } finally {
    maintenanceSubmitting.value = false
  }
}

const getOrCreateActiveOrderReleaseIdempotencyKey = (row: TeamLeaderActiveOrderRespVO) => {
  const existingKey = releaseApplicationIdempotencyKeys.get(row.id)
  if (existingKey) return existingKey
  const idempotencyKey = `team-leader-active-order-release-${row.id}-${createSecureUuid()}`
  releaseApplicationIdempotencyKeys.set(row.id, idempotencyKey)
  return idempotencyKey
}

const ACTIVE_ORDER_RELEASE_STATUSES = new Set<TeamLeaderActiveOrderReleaseApplicationStatus>([
  'PQC_RELEASE_PENDING',
  'PQC_RELEASE_REJECTED',
  'REPORT_UPLOAD_PENDING',
  'MANAGER_RELEASE_PENDING',
  'RELEASED'
])

const isActiveOrderReleaseStatus = (
  value: unknown
): value is TeamLeaderActiveOrderReleaseApplicationStatus =>
  typeof value === 'string' &&
  ACTIVE_ORDER_RELEASE_STATUSES.has(value as TeamLeaderActiveOrderReleaseApplicationStatus)

const resolveActiveOrderReleaseFailure = (
  error: unknown
): TeamLeaderActiveOrderReleaseFailureRespVO | undefined => {
  const candidate = (error as any)?.details ?? (error as any)?.response?.data?.data
  if (!candidate || typeof candidate !== 'object' || Array.isArray(candidate)) return undefined
  if (!Array.isArray(candidate.blockers) || candidate.blockers.length === 0) return undefined
  const blockersAreComplete = candidate.blockers.every((blocker: unknown) => {
    if (!blocker || typeof blocker !== 'object' || Array.isArray(blocker)) return false
    const record = blocker as Record<string, unknown>
    return (
      typeof record.blockerType === 'string' &&
      record.blockerType.trim().length > 0 &&
      typeof record.objectType === 'string' &&
      record.objectType.trim().length > 0 &&
      typeof record.reason === 'string' &&
      record.reason.trim().length > 0 &&
      typeof record.suggestion === 'string' &&
      record.suggestion.trim().length > 0
    )
  })
  return blockersAreComplete ? (candidate as TeamLeaderActiveOrderReleaseFailureRespVO) : undefined
}

const isActiveOrderReleaseTransportTimeout = (error: unknown) => {
  if (!error || typeof error !== 'object') return false
  const candidate = error as { isAxiosError?: unknown; code?: unknown; response?: unknown; request?: unknown }
  return candidate.isAxiosError === true && candidate.response == null && candidate.request != null &&
    (candidate.code === 'ECONNABORTED' || candidate.code === 'ETIMEDOUT')
}

const requireActiveOrderReleaseIdentity = (value: unknown, message: string): string => {
  if (typeof value === 'string' && /^[1-9]\d*$/.test(value)) return value
  if (typeof value === 'number' && Number.isSafeInteger(value) && value > 0) return String(value)
  throw new Error(message)
}

const freezeActiveOrderReleaseRequest = (row: TeamLeaderActiveOrderRespVO) => {
  const session = approvalInvalidation.syncSession()
  const activeOrderId = requireActiveOrderReleaseIdentity(row.id, '活跃订单记录ID缺失或不精确')
  return Object.freeze({
    rowId: row.id,
    activeOrderId,
    workOrderId: requireActiveOrderReleaseIdentity(row.workOrderId, '正式工单ID缺失或不精确'),
    routeId: requireActiveOrderReleaseIdentity(row.routeId, '正式路线ID缺失或不精确'),
    routeVersionId: requireActiveOrderReleaseIdentity(row.routeVersionId, '正式路线版本ID缺失或不精确'),
    idempotencyKey: getOrCreateActiveOrderReleaseIdempotencyKey(row),
    session,
    approvalEvent: approvalInvalidation.captureHandoffReceiptSuccess(session, 'ACTIVE_ORDER', activeOrderId)
  })
}

const applyActiveOrderReleaseReceiptToRow = (
  row: TeamLeaderActiveOrderRespVO,
  result: TeamLeaderActiveOrderReleaseApplyRespVO
) => {
  row.releaseApplicationId = result.applicationId
  row.pqcReleaseWorkTaskId = result.pqcReleaseWorkTaskId
  row.releaseApplicationStatus = result.status
  row.releaseSourceSnapshotHash = result.sourceSnapshotHash
  row.releaseApplicationVersion = result.version
}

const confirmActiveOrderReleaseApplicationReceipt = async (
  request: ReturnType<typeof freezeActiveOrderReleaseRequest>,
  isCurrent: () => boolean
): Promise<TeamLeaderActiveOrderReleaseApplyRespVO> => {
  const receipt = await getTeamLeaderActiveOrderRelease(request.activeOrderId, { isRequestContextCurrent: isCurrent })
  assertActiveOrderReleaseApplicationReceipt(receipt, request.activeOrderId)
  if (!receipt.requestIdempotencyKey || receipt.requestIdempotencyKey !== request.idempotencyKey) {
    throw new Error('正式回执的请求幂等键与本次申请不一致或缺失')
  }
  for (const field of ['workOrderId', 'routeId', 'routeVersionId'] as const) {
    if (requireActiveOrderReleaseIdentity(receipt[field], '正式回执来源ID缺失或不精确') !== request[field]) {
      throw new Error('正式回执的工单或路线版本与本次申请不一致')
    }
  }
  return receipt
}

const recoverUncertainActiveOrderReleaseApplication = async (
  request: ReturnType<typeof freezeActiveOrderReleaseRequest>,
  writeError: unknown,
  isCurrent: () => boolean
): Promise<TeamLeaderActiveOrderReleaseApplyRespVO | undefined> => {
  let receipt: TeamLeaderActiveOrderReleaseApplyRespVO
  try {
    receipt = await confirmActiveOrderReleaseApplicationReceipt(request, isCurrent)
  } catch (confirmationError) {
    if (!isCurrent()) return
    releaseApplicationLocks.set(request.rowId, 'UNCERTAIN')
    releaseApplicationUncertainMessage.value =
      `申请响应不确定，回执未能确认本次请求：${resolveErrorMessage(confirmationError, '回执确认失败')}；写入错误：${resolveErrorMessage(writeError, '响应异常')}`
    ElMessage.error(releaseApplicationUncertainMessage.value)
    return
  }
  // The formal write belongs to the frozen session/source even if the UI has moved on.
  approvalInvalidation.publishEdhrSuccess(request.approvalEvent)
  return receipt
}

const leaderReleaseGuard = createFormalActionGuard(() => JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath]))
watch(() => route.fullPath, () => { leaderReleaseGuard.invalidate(); releaseApplicationSubmittingId.value = undefined }, { flush: 'sync' })
onBeforeUnmount(() => leaderReleaseGuard.invalidate())
onDeactivated(() => { leaderReleaseGuard.invalidate(); releaseApplicationSubmittingId.value = undefined })
watch(() => approvalInvalidation.syncSession().key, () => { leaderReleaseGuard.invalidate(); releaseApplicationSubmittingId.value = undefined }, { flush: 'sync' })

const assertActiveOrderReleaseApplicationReceipt = (
  result: TeamLeaderActiveOrderReleaseApplyRespVO,
  activeOrderId: number | string,
  requireInitialStatus = false
) => {
  if (!result || requireActiveOrderReleaseIdentity(result.activeOrderId, '放行申请回执缺少订单信息') !== requireActiveOrderReleaseIdentity(activeOrderId, '原订单信息不完整，请刷新核对')) {
    throw new Error('放行申请回执的活跃订单与当前订单不一致')
  }
  requireActiveOrderReleaseIdentity(result.applicationId, '放行申请回执缺少申请记录ID')
  requireActiveOrderReleaseIdentity(result.workOrderId, '放行申请回执缺少生产订单ID')
  requireActiveOrderReleaseIdentity(result.routeId, '放行申请回执缺少工艺路线ID')
  requireActiveOrderReleaseIdentity(result.routeVersionId, '放行申请回执缺少工艺路线版本ID')
  requireActiveOrderReleaseIdentity(result.batchExecutionId, '放行申请回执缺少P2批次执行ID')
  requireActiveOrderReleaseIdentity(result.pqcReleaseWorkTaskId, '放行申请回执缺少PQC放行待办ID')
  if (!isActiveOrderReleaseStatus(result.status)) {
    throw new Error(`不支持的放行申请状态：${String(result.status)}`)
  }
  if (requireInitialStatus && result.status !== 'PQC_RELEASE_PENDING') {
    throw new Error(`首次申请回执状态必须为待PQC放行，实际为：${result.status}`)
  }
  if (!result.sourceSnapshotHash?.trim()) {
    throw new Error('放行申请回执缺少正式来源快照哈希')
  }
  if (!Number.isSafeInteger(result.version) || result.version <= 0) {
    throw new Error('放行申请回执缺少精确正式版本号')
  }
  if (!result.appliedAt) throw new Error('放行申请回执缺少申请时间')
}

const withdrawActiveOrderRelease = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff() || releaseApplicationSubmittingId.value !== undefined) return
  const available = () => canWithdrawActiveOrderRelease(row) && !isActiveOrderReleaseApplicationLocked(row.id) &&
    !activeOrderTestResetSubmitting.value && activeOrderSimulationSubmittingId.value === undefined
  if (!available()) return
  leaderReleaseGuard.invalidate()
  const isCurrent = leaderReleaseGuard.capture()
  const session = approvalInvalidation.syncSession()
  const { id, releaseApplicationId, releaseApplicationVersion } = row
  const readGeneration = activeOrderReadGeneration
  releaseApplicationSubmittingId.value = id
  let submitted = false
  let withdrawn = false
  try {
    const activeOrderId = requireActiveOrderReleaseIdentity(id, '活跃订单编号不完整，请刷新')
    const applicationId = requireActiveOrderReleaseIdentity(releaseApplicationId, '放行申请编号不完整，请刷新')
    if (releaseApplicationVersion == null || releaseApplicationVersion < 1 || !Number.isSafeInteger(releaseApplicationVersion)) {
      throw new Error('放行申请版本不完整，请刷新')
    }
    const event = approvalInvalidation.captureHandoffReceiptSuccess(session, 'ACTIVE_ORDER', activeOrderId)
    await ElMessageBox.confirm(
      `订单 ${row.workOrderCode}（批次 ${row.batchCode}）检验进度为 ${formatActiveOrderProgressPercent(row.inspectionProgressPercent)}。` +
      '撤销后将收回 PQC 放行待办，保留已报工和已检验的记录。补检后请重新点击「完工」。',
      '撤销完工',
      {
        type: 'warning',
        confirmButtonText: '确认撤销完工',
        cancelButtonText: '取消'
      }
    )
    if (!isCurrent()) return
    if (!available() || row.id !== id || row.releaseApplicationId !== releaseApplicationId ||
      row.releaseApplicationVersion !== releaseApplicationVersion || readGeneration !== activeOrderReadGeneration) {
      ElMessage.warning('订单已变化，请刷新后重新确认')
      return
    }
    submitted = true
    const result = await withdrawTeamLeaderActiveOrderRelease({
      activeOrderId, applicationId, expectedVersion: releaseApplicationVersion
    }, { isRequestContextCurrent: isCurrent, isSuccessReceiptContextCurrent: () => approvalInvalidation.isCurrent(session.key) })
    if (result !== true) throw new Error('未收到撤销成功回执，请刷新核对')
    withdrawn = true
    approvalInvalidation.publishEdhrSuccess(event)
    if (!isCurrent()) return
    releaseApplicationIdempotencyKeys.delete(id)
    ElMessage.success('已撤销完工，可继续检验')
    await loadActiveOrders()
  } catch (error) {
    if (!isCurrent() || (!submitted && (error === 'cancel' || error === 'close'))) return
    const message = resolveErrorMessage(error, '请刷新订单核对')
    ElMessage.error(withdrawn ? `已撤销完工，列表刷新失败：${message}` : message)
  } finally {
    if (isCurrent()) releaseApplicationSubmittingId.value = undefined
  }
}

const submitActiveOrderReleaseApplication = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value || releaseApplicationSubmittingId.value !== undefined) return
  leaderReleaseGuard.invalidate()
  const guardIsCurrent = leaderReleaseGuard.capture()
  let frozenSourceKey = ''
  const rowSourceKey = () => JSON.stringify([String(row.id), String(row.workOrderId), String(row.routeId), String(row.routeVersionId), row.version, row.batchCode, row.productionProgressPercent, row.inspectionProgressPercent])
  const isCurrent = () => guardIsCurrent() && (!frozenSourceKey || frozenSourceKey === rowSourceKey())
  if (!canApplyActiveOrderRelease(row) || isActiveOrderReleaseApplicationLocked(row.id)) {
    ElMessage.warning(resolveActiveOrderReleaseApplyDisabledReason(row))
    return
  }
  const incompleteProgress = !isActiveOrderProgressComplete(row.productionProgressPercent) ||
    !isActiveOrderProgressComplete(row.inspectionProgressPercent)
  let confirmIncompleteProgress = incompleteProgress
  const canContinue = () => isCurrent() && !activeOrderTestResetSubmitting.value &&
    canApplyActiveOrderRelease(row) && !isActiveOrderReleaseApplicationLocked(row.id)
  let request: ReturnType<typeof freezeActiveOrderReleaseRequest>
  let preview: TeamLeaderActiveOrderCompletionExceptionsRespVO | undefined
  let confirmed = false
  releaseApplicationSubmittingId.value = row.id
  try {
    request = freezeActiveOrderReleaseRequest(row)
    frozenSourceKey = rowSourceKey()
    preview = await getTeamLeaderActiveOrderCompletionExceptions(request.activeOrderId, {
      isRequestContextCurrent: isCurrent
    })
    if (!canContinue()) return
    if (preview.productionBlockers?.length || preview.lossBlockers?.length) {
      await ElMessageBox.alert(
        h(ActiveOrderCompletionExceptions, { result: preview }),
        preview.productionBlockers?.length ? '暂不能完工' : '请先核实损耗来源',
        { type: 'warning', customClass: 'active-order-completion-confirm', confirmButtonText: '返回核实' }
      )
      return
    }
    const hasZeroRecord = preview.orderExceptions.some(item => item.code === 'PRODUCTION_ZERO_CONFIRMED')
    confirmIncompleteProgress = incompleteProgress || hasZeroRecord
    const action = confirmIncompleteProgress ? '确认完工' : '申请放行'
    await ElMessageBox.confirm(
      h('div', { class: 'active-order-completion' }, [
        h('div', { class: 'active-order-completion__order' }, [
          h('span', '订单号'),
          h('strong', { 'data-team-leader-release-confirm-work-order': '' }, row.workOrderCode)
        ]),
        h('div', { class: 'active-order-completion__order' }, [
          h('span', '批次号'),
          h('strong', { 'data-team-leader-release-confirm-batch': '' }, row.batchCode)
        ]),
        h('div', { class: 'active-order-completion__progress' }, [
          { label: '生产进度（已批准）', value: row.productionProgressPercent },
          { label: '检验进度', value: row.inspectionProgressPercent }
        ].map(({ label, value }) => h('div', {
          class: ['active-order-completion__metric', isActiveOrderProgressComplete(value) ? 'is-complete' : 'is-incomplete']
        }, [
          h('div', { class: 'active-order-completion__label' }, label),
          h('strong', { class: 'active-order-completion__value' }, formatActiveOrderProgressPercent(value)),
          h('div', { class: 'active-order-completion__track', 'aria-hidden': 'true' }, [
            ...(Number.isFinite(Number(value)) && value !== undefined && value !== null && String(value).trim() !== '' ? [h('span', {
              class: 'active-order-completion__fill',
              style: { width: `${Math.max(0, Math.min(100, Number(value)))}%` }
            })] : [])
          ])
        ]))),
        ...(confirmIncompleteProgress ? [h('div', { class: 'active-order-completion__warning', 'data-team-leader-incomplete-progress-confirm': '' }, [
          h('span', { class: 'active-order-completion__warning-icon', 'aria-hidden': 'true' }, '!'),
          h('div', [
            h('strong', incompleteProgress ? '生产或检验尚未全部完成' : '部分工序的确认产量为零'),
            h('div', hasZeroRecord
              ? '系统会保留原记录并标记为待核实，不会补填产量。确认提交生产放行审核吗？'
              : '确认按实际完成数量申请完工吗？系统会先检查报工和复核记录，通过后提交生产放行审核。')
          ])
        ])] : []),
        ...(preview.simulationLossReviewKey
          ? [h('strong', '请确认模拟报工没有损耗后再提交。模拟记录仅用于测试，不替代正式生产签名。')]
          : [])
      ]),
      confirmIncompleteProgress ? '确认完工' : '提交生产放行申请',
      {
        type: 'warning',
        customClass: 'active-order-completion-confirm',
        confirmButtonText: preview.simulationLossReviewKey ? '确认模拟零损耗并提交' : action,
        cancelButtonText: '取消'
      }
    )
    if (!canContinue()) return
    confirmed = true
  } catch (error) {
    if (!isCurrent()) return
    if (!preview) {
      ElMessage.error(`完工异常预览失败，未提交申请：${resolveErrorMessage(error, '请重试')}`)
    } else if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(resolveErrorMessage(error, '申请确认弹窗打开失败'))
    }
    return
  } finally {
    if (!confirmed && guardIsCurrent()) releaseApplicationSubmittingId.value = undefined
  }
  releaseApplicationLocks.set(request.rowId, 'UNCERTAIN')
  releaseApplicationErrorMessage.value = ''
  releaseApplicationErrorOrder.value = undefined
  releaseApplicationUncertainMessage.value = ''
  let result: TeamLeaderActiveOrderReleaseApplyRespVO | undefined
  let recovered = false
  try {
    result = await applyTeamLeaderActiveOrderRelease({
      activeOrderId: request.activeOrderId,
      idempotencyKey: request.idempotencyKey,
      confirmIncompleteProgress,
      ...(preview.simulationLossReviewKey ? { simulationLossReviewKey: preview.simulationLossReviewKey } : {}),
      applyRemark: confirmIncompleteProgress ? '生产组长确认按当前实际进度完工并提交生产放行申请' : '生产组长提交生产放行申请'
    }, { isRequestContextCurrent: isCurrent , isSuccessReceiptContextCurrent: (() => { const receiptSessionKey = approvalInvalidation.syncSession().key; return () => approvalInvalidation.isCurrent(receiptSessionKey) })()})
    if (!result) {
      if (!isCurrent()) return
      releaseApplicationLocks.delete(request.rowId)
      releaseApplicationSubmittingId.value = undefined
      return
    }
    approvalInvalidation.publishEdhrSuccess(request.approvalEvent)
    if (!isCurrent()) return
  } catch (writeError) {
    if (isActiveOrderReleaseTransportTimeout(writeError)) {
      // A stale UI must not suppress read-only confirmation or its original cache event.
      recovered = true
      result = await recoverUncertainActiveOrderReleaseApplication(request, writeError, isCurrent)
      if (!isCurrent()) return
      if (!result) {
        releaseApplicationSubmittingId.value = undefined
        return
      }
    } else {
      if (!isCurrent()) return
      const failure = resolveActiveOrderReleaseFailure(writeError)
      releaseApplicationErrorOrder.value = { ...row }
      if (failure) {
        // 先补报工，再处理复核和数量问题。同类问题按工序顺序只显示一项。
        const blocker = failure.blockers.find(item => item.fieldCode === 'PRODUCTION_REPORT_REQUIRED')
          ?? failure.blockers[0]
        const isReportIssue = blocker.fieldCode === 'PRODUCTION_REPORT_REQUIRED' ||
          blocker.fieldCode === 'PRODUCTION_COMPLETION' ||
          blocker.fieldCode === 'PRODUCTION_COMPLETION_SOURCE_ALLOCATIONS'
        releaseApplicationErrorMessage.value = isReportIssue
          ? blocker.suggestion
          : `${blocker.reason}；${blocker.suggestion}`
      } else {
        releaseApplicationErrorMessage.value = resolveErrorMessage(writeError, '生产完工或放行申请失败')
        ElMessage.error(releaseApplicationErrorMessage.value)
      }
      releaseApplicationLocks.delete(request.rowId)
      releaseApplicationUncertainMessage.value = ''
      releaseApplicationSubmittingId.value = undefined
      return
    }
  }

  try {
    assertActiveOrderReleaseApplicationReceipt(result, request.activeOrderId, !recovered)
  } catch (receiptError) {
    releaseApplicationLocks.set(row.id, 'UNCERTAIN')
    releaseApplicationUncertainMessage.value =
      `申请接口已返回，但正式回执不完整，请人工核对后刷新页面：` +
      resolveErrorMessage(receiptError, '放行申请回执校验失败')
    ElMessage.error(releaseApplicationUncertainMessage.value)
    releaseApplicationSubmittingId.value = undefined
    return
  }

  releaseApplicationIdempotencyKeys.delete(row.id)
  applyActiveOrderReleaseReceiptToRow(row, result)
  releaseApplicationLocks.set(row.id, 'CONFIRMED')
  releaseApplicationUncertainMessage.value = ''
  ElMessage.success('订单已完工，活跃工单明细已保存并提交至PQC生产放行')
  try {
    await loadActiveOrders()
    if (!isCurrent()) return
    const refreshedReceipt = activeOrderOptions.value.find((candidate) => String(candidate.id) === request.activeOrderId)
    // 只补充提交前同一版本的旧汇总。撤销会递增订单版本，不能用旧回执盖掉撤销或审批结果。
    if (refreshedReceipt && row.version != null && refreshedReceipt.version === row.version &&
      !refreshedReceipt.releaseApplicationId && !refreshedReceipt.releaseApplicationStatus) {
      applyActiveOrderReleaseReceiptToRow(refreshedReceipt, result)
    }
    releaseApplicationLocks.delete(row.id)
    releaseApplicationUncertainMessage.value = ''
  } catch (refreshError) {
    if (!isCurrent()) return
    releaseApplicationLocks.set(row.id, 'CONFIRMED_REFRESH_FAILED')
    releaseApplicationUncertainMessage.value = `申请已提交，但列表刷新失败：${resolveErrorMessage(refreshError, '列表刷新失败')}`
    ElMessage.error(releaseApplicationUncertainMessage.value)
  } finally {
    if (isCurrent()) releaseApplicationSubmittingId.value = undefined
  }
}

const submitActiveOrderVersionUpgrade = async () => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  const preview = activeOrderVersionUpgradePreview.value
  if (!preview) {
    ElMessage.error('缺少活跃订单版本升级预览结果')
    return
  }
  activeOrderVersionUpgradeSubmittingId.value = preview.activeOrderId
  try {
    if (!requireWritableHandoff()) return
    const result = await submitTeamLeaderActiveOrderVersionUpgrade({
      activeOrderId: requirePositiveNumber(preview.activeOrderId, '未关联有效的活跃订单'),
      idempotencyKey: `active-order-version-upgrade-${preview.activeOrderId}-${createSecureUuid()}`,
      upgradeReason: activeOrderVersionUpgradeReason.value.trim(),
      confirmRestartFromBeginning: activeOrderVersionUpgradeConfirmRestart.value
    })
    ElMessage.success(`版本升级审批已提交：${result.requestCode || result.approvalStatus || '待审批'}`)
    activeOrderVersionUpgradeDialogVisible.value = false
    await loadActiveOrders()
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '提交版本升级审批失败'))
  } finally {
    activeOrderVersionUpgradeSubmittingId.value = undefined
  }
}

const createSimulationCopyRunId = () => `SIMCOPY-${Date.now()}-${createSecureUuid()}`

const handleCopyLatestSimulationActiveOrder = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  activeOrderSimulationSubmittingId.value = row.id
  let result: TeamLeaderActiveOrderSimulationCopyRespVO | undefined
  try {
    await ElMessageBox.confirm(
      '系统将创建一张仅供测试、可清理的新工单，复制产品、数量、客户等基础信息及生产用料清单，并重新绑定最新生效工艺路线和最新正式发布 QA 规程。不复制原订单的报工、进度、PQC 结果、批记录、领料、异常或放行历史。',
      '确认复制测试单',
      { type: 'warning', confirmButtonText: '确认复制', cancelButtonText: '取消' }
    )
    result = await copyLatestTeamLeaderSimulationActiveOrder({
      sourceActiveOrderId: requirePositiveNumber(row.id, '未找到有效的来源活跃订单'),
      simulationRunId: createSimulationCopyRunId()
    })
    ElMessage.success(
      `测试单 ${result.workOrderCode} 已创建，路线 ${result.routeVersionNo}，QA版本 ${result.qaRegulationVersionId}`
    )
    try {
      await loadActiveOrders()
    } catch (refreshError) {
      ElMessage.error(
        `测试单 ${result.workOrderCode} 已创建，但列表刷新失败：${resolveErrorMessage(refreshError, '列表刷新失败')}`
      )
    }
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '复制测试单失败'))
  } finally {
    activeOrderSimulationSubmittingId.value = undefined
  }
}

const handleCleanupLatestSimulationActiveOrder = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  activeOrderSimulationSubmittingId.value = row.id
  let writeCompleted = false
  try {
    await ElMessageBox.confirm(
      `确认清理测试模拟订单 ${row.workOrderCode || row.id}？系统只允许清理当前账号创建且带完整模拟标识的副本。`,
      '清理测试单',
      { type: 'warning', confirmButtonText: '确认清理', cancelButtonText: '取消' }
    )
    if (!requireWritableHandoff()) return
    await cleanupLatestTeamLeaderSimulationActiveOrder(
      requirePositiveNumber(row.id, '未找到有效的测试活跃订单')
    )
    writeCompleted = true
    ElMessage.success('测试模拟订单已清理')
    try {
      await loadActiveOrders()
    } catch (refreshError) {
      ElMessage.error(
        `测试模拟订单已清理，但列表刷新失败：${resolveErrorMessage(refreshError, '列表刷新失败')}`
      )
    }
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(
      resolveErrorMessage(error, writeCompleted ? '测试单已清理，但列表刷新失败' : '清理测试单失败')
    )
  } finally {
    activeOrderSimulationSubmittingId.value = undefined
  }
}

// 独立 P2 和“模拟完工”也由操作人确认，不在服务端自动代签或重新运行 P1。
const confirmSimulationCompletion = async (row: TeamLeaderActiveOrderRespVO, title: string, text: string, action: string) => {
  const isCurrent = leaderReleaseGuard.capture()
  const preview = await getTeamLeaderActiveOrderCompletionExceptions(row.id, { isRequestContextCurrent: isCurrent })
  if (!isCurrent() || !requireWritableHandoff() || activeOrderTestResetSubmitting.value) return null
  if (preview.productionBlockers?.length || preview.lossBlockers?.length) {
    await ElMessageBox.alert(h(ActiveOrderCompletionExceptions, { result: preview }),
      preview.productionBlockers?.length ? '暂不能完工' : '请先核实损耗来源',
      { type: 'warning', customClass: 'active-order-completion-confirm', confirmButtonText: '返回核实' })
    return null
  }
  const key = preview.simulationLossReviewKey
  await ElMessageBox.confirm(text, title, {
    type: 'warning', customClass: 'active-order-completion-confirm',
    confirmButtonText: key ? '确认模拟零损耗并继续' : action, cancelButtonText: '取消'
  })
  if (!isCurrent() || !requireWritableHandoff() || activeOrderTestResetSubmitting.value) return null
  return key ? { simulationLossReviewKey: key } : {}
}

const handleSimulateStage1 = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  activeOrderSimulationSubmittingId.value = row.id
  let writeCompleted = false
  try {
    await ElMessageBox.confirm(
      '本次仅生成测试用的生产和 PQC 模拟记录，目标为双 100%。重复操作沿用原模拟批次。指定固定测试工单会先重建领料单、补料单和生产用料清单。不会打开或生成批记录表单、完工、上传资料或放行。',
      '确认P1双100',
      { type: 'warning', confirmButtonText: '开始模拟', cancelButtonText: '取消' }
    )
    const activeOrderId = requirePositiveNumber(row.id, '未关联有效的活跃订单')
    if (!requireWritableHandoff()) return
    const simulationRunId = row.simulationStage === 'STAGE1' ? row.simulationRunId : `STAGE1-${Date.now()}`
    if (!simulationRunId?.trim()) throw new Error('本单缺少原 P1 模拟批次，请核对后再操作')
    const result = await simulateStage1ActiveOrderCompletion({
      simulationRunId,
      activeOrderId
    })
    assertStage1SimulationDouble100(result)
    writeCompleted = true
    ElMessage.success(
      `P1 已完成：当前活跃订单 ${result.activeOrderId}，生产进度 ${formatActiveOrderProgressPercent(result.productionProgressPercent)}，检验进度 ${formatActiveOrderProgressPercent(result.inspectionProgressPercent)}。`
    )
    await loadActiveOrders()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(
      resolveErrorMessage(error, writeCompleted ? 'P1 已完成，但列表刷新失败' : 'P1 模拟失败')
    )
  } finally {
    activeOrderSimulationSubmittingId.value = undefined
  }
}

const handleGenerateStage1Forms = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  if (!canGenerateStage1Forms(row)) {
    ElMessage.warning(resolveStage1GenerateFormDisabledReason(row))
    return
  }
  if (!row.version && row.version !== 0) {
    ElMessage.error('活跃订单版本缺失，无法安全执行P2生成')
    return
  }
  const activeOrderId = requirePositiveNumber(row.id, '未关联有效的活跃订单')
  activeOrderSimulationSubmittingId.value = row.id
  let writeCompleted = false
  try {
    const review = await confirmSimulationCompletion(row, '确认P2生成',
      '本次将基于P1已形成的生产、PQC提交，以及正式物料单据和工单，回填批记录和过程检验记录。不会重新模拟生产或PQC数据。', '开始生成')
    if (!review) return
    await simulateStage2_5BackfillBatchExecution({
      ...review,
      simulationRunId: 'STAGE2_5-' + Date.now(),
      activeOrderId,
      expectedVersion: row.version
    })
    writeCompleted = true
    ElMessage.success('P2 生成完成')
    await loadActiveOrders()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, writeCompleted ? 'P2 已生成，但列表刷新失败' : 'P2 生成失败'))
  } finally {
    activeOrderSimulationSubmittingId.value = undefined
  }
}

const handleSimulateStage2_5 = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  if (!row.version && row.version !== 0) {
    ElMessage.error('活跃订单版本缺失，无法安全执行模拟完工')
    return
  }
  activeOrderSimulationSubmittingId.value = row.id
  try {
    const review = await confirmSimulationCompletion(row, '确认模拟完工',
      '本次将复用真实活跃订单完工逻辑，统一回填批记录、过程检验记录和必要的损耗单，随后创建或打开真实批次执行并进入详情页。不会上传来料检、灭菌或成品检文件，也不会最终放行。', '开始模拟')
    if (!review) return
    const result = await simulateStage2_5BackfillBatchExecution({
      ...review,
      simulationRunId: 'STAGE2_5-' + Date.now(),
      activeOrderId: row.id,
      expectedVersion: row.version
    })
    ElMessage.success('模拟完工已完成，正在打开真实批次执行详情')
    await router.push(result.detailPath)
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '模拟完工失败'))
  } finally {
    activeOrderSimulationSubmittingId.value = undefined
  }
}

const handlePushGeneratedPqcRelease = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  if (!canApplyActiveOrderRelease(row)) {
    ElMessage.warning(resolveActiveOrderReleaseApplyDisabledReason(row))
    return
  }
  releaseApplicationSubmittingId.value = row.id
  let writeCompleted = false
  try {
    await ElMessageBox.confirm(
      '将P2已生成的批记录和过程检验记录提交至PQC生产放行。',
      '确认P3推送',
      { type: 'warning', confirmButtonText: '推送PQC', cancelButtonText: '取消' }
    )
    if (!requireWritableHandoff()) return
    const result = await pushGeneratedTeamLeaderActiveOrderRelease({
      activeOrderId: requirePositiveNumber(row.id, '未关联有效的活跃订单'),
      idempotencyKey: getOrCreateActiveOrderReleaseIdempotencyKey(row),
      applyRemark: 'P3推送P2生成记录至PQC生产放行'
    })
    writeCompleted = true
    assertActiveOrderReleaseApplicationReceipt(result, row.id, true)
    releaseApplicationLocks.set(row.id, 'CONFIRMED')
    ElMessage.success('P3已推送，待PQC生产放行')
    await loadActiveOrders()
    releaseApplicationIdempotencyKeys.delete(row.id)
    releaseApplicationLocks.delete(row.id)
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, writeCompleted ? 'P3已推送，但回执或列表刷新失败' : 'P3推送失败'))
  } finally {
    releaseApplicationSubmittingId.value = undefined
  }
}

const updateTarget = ref<TeamLeaderActiveOrderRespVO>()
const updateBlockedReason = (row: TeamLeaderActiveOrderRespVO) => {
  if (!isOwnedActiveOrder(row)) return ownerOnlyActionReason(row)
  if (row.readBlocked || row.simulated || row.businessStatus !== 'ACTIVE' || row.releaseApplicationId) {
    return '仅可更新未完工、未申请放行的正式在制订单'
  }
  if (isActiveOrderFrozen(row)) return '请先处理冻结或不合格评审'
  if (maintenanceSubmitting.value || activeOrderTestResetSubmitting.value ||
    activeOrderSimulationSubmittingId.value != null || releaseApplicationSubmittingId.value != null) return '正在处理订单'
  return undefined
}

const handleOrderUpdated = async () => {
  updateTarget.value = undefined
  try {
    await loadActiveOrders()
    ElMessage.success('订单已更新，可继续生产和检验')
  } catch (error) {
    ElMessage.error(`订单已更新，列表刷新失败：${resolveErrorMessage(error, '请手动刷新')}`)
  }
}

const { emitter: outputRuleEvents } = useEmitt()
const handleRecalculateOutputRules = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff() || !isOwnedActiveOrder(row) || maintenanceSubmitting.value) return
  maintenanceSubmitting.value = true
  let applied = false
  try {
    const id = requireExactJavaLong(row.id, '活跃订单编号')
    const version = row.version
    if (version == null) throw new Error('未取得订单版本，请刷新列表')
    await ElMessageBox.confirm(
      `将按已发布的“报工任选一种”“按用料清单选一种”或“按订单用料清单”产出分组规则重算订单 ${row.workOrderCode} 的产出进度。只调整产出判定并重算已批准完成量，保留原报工、审批记录和其他工序配置。未选规格的原报工数量必须为 0。重算后，本窗口该订单的生产作业将重新加载，请先确认没有未提交的内容。`,
      '重算产出进度',
      { type: 'warning', confirmButtonText: '确认重算', cancelButtonText: '取消' }
    )
    if (!requireWritableHandoff()) return
    const count = await recalculateTeamLeaderOutputRules(id, version)
    applied = true
    if (count > 0) outputRuleEvents.emit(MES_OUTPUT_RULES_RECALCULATED, id)
    await loadActiveOrders()
    if (count === 0) ElMessage.info('订单已采用当前产出判定规则，无需更新')
    else ElMessage.success(`已更新 ${count} 道工序的产出判定方式`)
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, applied ? '已重算，但列表刷新失败' : '重算产出进度失败'))
  } finally {
    maintenanceSubmitting.value = false
  }
}

const handleRemoveActiveOrder = async (row: TeamLeaderActiveOrderRespVO) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  maintenanceSubmitting.value = true
  let writeCompleted = false
  try {
    if (!requireWritableHandoff()) return
    await removeTeamLeaderActiveOrder({
      activeOrderId: requirePositiveNumber(row.id, '未关联有效的活跃订单')
    })
    writeCompleted = true
    ElMessage.success('活跃订单已移出')
    await loadActiveOrders()
  } catch (error) {
    ElMessage.error(
      resolveErrorMessage(
        error,
        writeCompleted ? '活跃订单已移出，但列表刷新失败' : '活跃订单移出失败'
      )
    )
  } finally {
    maintenanceSubmitting.value = false
  }
}

const handlePrepareFixedTestOrderData = async (dataSet: 1 | 2) => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetBlocked.value) return
  activeOrderTestDataSet.value = dataSet
  activeOrderTestDataSubmitting.value = true
  // Share the existing mutation lock with reset and all active-order actions.
  activeOrderTestResetSubmitting.value = true
  activeOrderTestDataReceipt.value = undefined
  try {
    const result = await (dataSet === 2 ? prepareSecondFixedTestOrderData() : prepareFixedTestOrderData())
    if (!result?.workOrderCode?.trim() || !result.productionMaterialListNo?.trim() || result.documents?.length !== 4 ||
      result.documents.some(row => !row.name || !Number.isInteger(row.createdCount) || row.createdCount < 0 ||
        !Number.isInteger(row.deletedCount) || row.deletedCount < 0 || !Number.isInteger(row.skippedCount) || row.skippedCount < 0 ||
        !Number.isInteger(row.repairedCount) || row.repairedCount < 0 ||
        !Number.isInteger(row.preservedReferenceCount) || row.preservedReferenceCount < 0)) {
      throw new Error('数据回执不完整，请核对单据后再操作')
    }
    const label = dataSet === 2 ? '数据2' : '数据'
    const warning = result.documents.some(row => row.preservedReferenceCount > 0)
    const message = `${label}${warning ? '处理完成，旧关联未修复' : '补齐完成'}；本套生产用料清单：${result.productionMaterialListNo}：` + result.documents
      .map(row => `${row.name}新增${row.createdCount}条、跳过已有${row.skippedCount}条、修复关联${row.repairedCount}条、移除旧模拟数据${row.deletedCount}条、已投产保留旧关联${row.preservedReferenceCount}条`).join('；')
    activeOrderTestDataReceipt.value = { success: !warning, warning, message }
    if (warning) {
      ElMessage.warning(`${label}已投产，旧关联保留、未修复；生产记录保持不变`)
    } else {
      ElMessage.success(result.documents.some(row => row.repairedCount > 0)
        ? `${label}补齐完成，错误用料单关联已修复` : `${label}补齐完成，已有数据已跳过`)
    }
  } catch (error) {
    const message = resolveErrorMessage(error, '数据补齐失败，请核对单据')
    activeOrderTestDataReceipt.value = { success: false, message }
    ElMessage.error(message)
  } finally {
    activeOrderTestResetSubmitting.value = false
    activeOrderTestDataSubmitting.value = false
  }
}

const handleResetFixedSimulationActiveOrder = async () => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetBlocked.value) return
  activeOrderTestResetSubmitting.value = true
  let writeStarted = false
  let writeCompleted = false
  try {
    await ElMessageBox.confirm(
      '将清理固定测试工单的生产、PQC及下游放行数据，并重新加入活跃订单。此操作不可恢复，是否继续？',
      '重置固定测试订单',
      { type: 'warning', confirmButtonText: '确认重置', cancelButtonText: '取消' }
    )
    activeOrderTestResetReceipt.value = undefined
    writeStarted = true
    if (!requireWritableHandoff()) return
    const result = await resetFixedSimulationActiveOrder()
    if (!result?.workOrderCode?.trim() || !/^[1-9]\d*$/.test(String(result.activeOrderId))) {
      throw new Error('重置回执缺少正式工单号或活跃订单身份，请刷新核对后再操作')
    }
    writeCompleted = true
    activeOrderQuery.pageNo = 1
    await loadActiveOrders()
    const resetOrder = await findCurrentActiveOrder(result.activeOrderId)
    if (resetOrder?.workOrderCode !== result.workOrderCode) {
      throw new Error('刷新后未找到重置回执对应的活跃订单，请核对列表')
    }
    activeOrderTestResetReceipt.value = { state: 'success', message: '重置完成：' + result.workOrderCode }
    ElMessage.success(
      `本轮测试数据已清理，原工单已重新加入：${result.workOrderCode}`
    )
  } catch (error) {
    if (!writeStarted) {
      if (error !== 'cancel' && error !== 'close') {
        ElMessage.error(resolveErrorMessage(error, '无法确认重置，请重新打开确认窗口'))
      }
      return
    }
    const reason = resolveErrorMessage(error, '请稍后刷新核对')
    // Known prerequisite failures roll back; transport failures remain uncertain.
    const errorCode = Number((error as { code?: number | string })?.code)
    if (!writeCompleted && [1040760394, 1040502000, 1040506111, 1040760324, 1040760414, 1076041001].includes(errorCode)) {
      const guidance = errorCode === 1076041001 && reason.includes('生产接手缺少正式人员责任配置')
        ? `${reason}。当前登录账号尚未配置正式生产人员，请使用已配置班组的生产组长账号重置，或先在人员管理中完成正式员工及系统账号绑定`
        : reason
      const rejectedMessage = `测试订单重置已拒绝，本次未完成重置：${guidance}`
      activeOrderTestResetReceipt.value = { state: 'rejected', message: rejectedMessage }
      ElMessage.error(rejectedMessage)
      return
    }
    activeOrderTestResetReceipt.value = {
      state: 'unknown',
      message: `重置结果需要核对：${reason}；请刷新列表核对，不要再次重置`
    }
    ElMessage.error(
      writeCompleted
        ? `测试订单已重置，但列表刷新失败：${reason}；请刷新列表，不要再次重置`
        : `测试订单重置结果未确认：${reason}；请核对结果，不要再次重置`
    )
  } finally {
    activeOrderTestResetSubmitting.value = false
  }
}

const handleTeamLeaderDataCleanup = async () => {
  if (!requireWritableHandoff()) return
  if (activeOrderTestResetSubmitting.value) return
  teamLeaderDataCleanupSubmitting.value = true
  try {
    const preview = await previewTeamLeaderDataCleanup()
    if (
      !preview.activeOrderCount &&
      !preview.reportEventCount &&
      !preview.batchExecutionCount &&
      !preview.releaseApplicationCount &&
      !preview.releaseTransactionCount
    ) {
      ElMessage.info('当前生产组长范围内没有可清理的数据')
      return
    }
    await ElMessageBox.confirm(
      `将清理当前生产组长范围内的全部数据：活跃订单 ${preview.activeOrderCount} 条、生产放行申请 ${preview.releaseApplicationCount} 条、生产放行事务 ${preview.releaseTransactionCount} 条、报工管理/历史 ${preview.reportEventCount} 条、批次执行 ${preview.batchExecutionCount} 条。系统会自动解析全部目标订单，不需要逐单上传订单号。此操作不可恢复，是否继续？`,
      '一键清理生产数据',
      { type: 'warning', confirmButtonText: '确认清理', cancelButtonText: '取消' }
    )
    if (!requireWritableHandoff()) return
    const result = await executeTeamLeaderDataCleanup({
      orderIds: preview.orderIds.map((id) => Number(id)),
      orderVersions: preview.orderVersions,
      confirm: true
    })
    ElMessage.success(
      `清理完成：活跃订单 ${result.activeOrderCount} 条，生产放行 ${result.releaseApplicationCount} 条，报工 ${result.reportEventCount} 条，批次执行 ${result.batchExecutionCount} 条`
    )
    await Promise.all([getSubmissionList(), loadActiveOrders()])
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(resolveErrorMessage(error, '一键清理生产数据失败'))
  } finally {
    teamLeaderDataCleanupSubmitting.value = false
  }
}

const submitTeamDevice = async () => {
  maintenanceSubmitting.value = true
  try {
    await createTeamDevice({
      deviceCode: teamDeviceForm.deviceCode.trim(),
      deviceName: teamDeviceForm.deviceName.trim(),
      deviceStatus: teamDeviceForm.deviceStatus
    })
    await loadTeamDeviceOptions()
    ElMessage.success('设备已新增')
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '设备新增失败'))
  } finally {
    maintenanceSubmitting.value = false
  }
}

const submitTeamDeviceStatus = async () => {
  maintenanceSubmitting.value = true
  try {
    await updateTeamDeviceStatus({
      deviceId: requirePositiveNumber(teamDeviceStatusForm.deviceId, '未选择有效的设备'),
      deviceStatus: teamDeviceStatusForm.deviceStatus
    })
    ElMessage.success('设备状态已更新')
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '设备状态更新失败'))
  } finally {
    maintenanceSubmitting.value = false
  }
}

const submitProcessDefectReason = async () => {
  maintenanceSubmitting.value = true
  try {
    await saveTeamProcessDefectReason({
      processId: requirePositiveNumber(defectReasonForm.processId, '未选择有效的工序'),
      reasonType: defectReasonForm.reasonType,
      reasonCode: defectReasonForm.reasonCode.trim(),
      reasonName: defectReasonForm.reasonName.trim()
    })
    const nextReason = {
      reasonType: defectReasonForm.reasonType,
      reasonCode: defectReasonForm.reasonCode.trim(),
      reasonName: defectReasonForm.reasonName.trim()
    }
    configuredDefectReasonOptions.value = [
      ...configuredDefectReasonOptions.value.filter(
        (reason) => reason.reasonCode !== nextReason.reasonCode
      ),
      nextReason
    ]
    ElMessage.success('工序异常原因已保存')
  } catch (error) {
    ElMessage.error(resolveErrorMessage(error, '工序异常原因保存失败'))
  } finally {
    maintenanceSubmitting.value = false
  }
}

const formatDateTime = (value?: string | number | Date) => formatDateTimeValue(value, '--')



const formatPqcJudgement = formatPqcReviewJudgement

const resolvePqcTagType = (pqcResult?: string) => {
  const judgement = formatPqcJudgement(pqcResult)
  if (judgement === '合格') return 'success'
  if (judgement === '不合格') return 'danger'
  return 'info'
}

onBeforeUnmount(clearProductionPersonnelDialogError)

let productionEventNavigationRequestId = 0
const parseProductionEventQuery = (value: unknown): number | undefined => {
  if (value === undefined) return undefined
  if (typeof value !== 'string' || !/^[1-9]\d*$/.test(value)) {
    throw new Error('生产提交事件编号必须是唯一的正整数')
  }
  const eventId = Number(value)
  if (!Number.isSafeInteger(eventId)) {
    throw new Error('生产提交事件编号超出可精确读取范围')
  }
  return eventId
}

const navigateToProductionEvent = async (value: unknown) => {
  const requestId = ++productionEventNavigationRequestId
  if (!showProductionModuleTabs.value || !isProductionLeader.value) return
  detailVisible.value = false
  detail.value = undefined
  detailLoading.value = false
  try {
    const eventId = parseProductionEventQuery(value)
    if (eventId === undefined) return
    detailLoading.value = true
    const selected = await getTeamLeaderSubmissionDetail(eventId, 'PRODUCTION')
    if (requestId !== productionEventNavigationRequestId) return
    if (selected.id !== eventId) {
      throw new Error('生产提交详情与指定事件编号不一致')
    }
    activeProductionModuleTab.value = ['APPROVED', 'REJECTED'].includes(
      selected.submissionReviewStatus || ''
    )
      ? 'reportHistory'
      : 'report'
    pqcDetailQuery.pageNo = 1
    detail.value = selected
    detailVisible.value = true
  } catch (error) {
    if (requestId === productionEventNavigationRequestId) {
      ElMessage.error(resolveErrorMessage(error, '指定生产提交详情加载失败'))
    }
  } finally {
    if (requestId === productionEventNavigationRequestId) detailLoading.value = false
  }
}

const requireProductionHandoffDetail = (
  selected: ProcessPoolTimelineDetailVO,
  context: Awaited<ReturnType<typeof handoffNavigationContext>>
) => {
  const task = context.task
  const positiveIdentity = (value: unknown): boolean =>
    (typeof value === 'number' && Number.isSafeInteger(value) && value > 0) ||
    (typeof value === 'string' && /^[1-9][0-9]*$/.test(value))
  const sameIdentity = (value: unknown, expected: unknown): boolean =>
    positiveIdentity(value) && positiveIdentity(expected) && String(value) === String(expected)
  const isRecord = (value: unknown): value is Record<string, unknown> =>
    value !== null && typeof value === 'object' && !Array.isArray(value)

  // Production remains tied to the order selected at submission; its top-level cycle is a PQC-only projection.
  if (typeof selected.originalPayloadJson !== 'string' || !selected.originalPayloadJson.trim()) {
    throw new Error('生产正式提交载荷缺失，禁止推断原周期')
  }
  const payload: unknown = JSON.parse(selected.originalPayloadJson)
  if (!isRecord(payload) || !isRecord(payload.activeOrderProcess)) {
    throw new Error('生产正式提交载荷缺少原周期工序身份')
  }
  const source = payload.activeOrderProcess
  if (!sameIdentity(payload.activeOrderId, task.activeOrderId) ||
    !sameIdentity(source.activeOrderId, task.activeOrderId) ||
    !sameIdentity(payload.workOrderId, task.workOrderId) ||
    !sameIdentity(selected.workOrderId, task.workOrderId) ||
    !sameIdentity(payload.routeProcessId, task.routeProcessId) ||
    !sameIdentity(source.routeProcessId, task.routeProcessId) ||
    !sameIdentity(selected.routeProcessId, task.routeProcessId) ||
    !sameIdentity(payload.processId, selected.processId) ||
    !sameIdentity(source.processId, selected.processId) ||
    !sameIdentity(payload.routeId, selected.routeId) ||
    (selected.activeOrderId != null && !sameIdentity(selected.activeOrderId, task.activeOrderId))) {
    throw new Error('生产正式提交载荷与原周期、原工序、原工单不一致')
  }
  if (!Array.isArray(selected.reportAllocations)) throw new Error('生产正式订单关联缺失')
  const allocationIds = new Set<string>()
  const originalAllocations = selected.reportAllocations.filter(allocation => {
    if (!isRecord(allocation) || !positiveIdentity(allocation.allocationId) ||
      !positiveIdentity(allocation.activeOrderId) || !positiveIdentity(allocation.workOrderId) ||
      allocationIds.has(String(allocation.allocationId))) throw new Error('生产正式分配关联身份无效或重复')
    allocationIds.add(String(allocation.allocationId))
    if (!sameIdentity(allocation.activeOrderId, task.activeOrderId)) return false
    if (!sameIdentity(allocation.workOrderId, task.workOrderId)) throw new Error('原周期生产分配与原工单不一致')
    return true
  })
  if (originalAllocations.length > 1) throw new Error('原周期生产分配关联不唯一')
  // A signed correction after rejection returns to review with the same submitted order.
  const awaitingSameOrderReview = context.current && context.processable && task.status === 'TODO' && (
    (task.sourceType === 'PROCESS_POOL_EVENT_REJECTED_REVIEW' && context.profileLeaderCorrection &&
      selected.submissionReviewStatus === 'REJECTED') ||
    (task.sourceType === 'PROCESS_POOL_EVENT_SIGNED_REVISION' && !context.profileLeaderCorrection &&
      selected.submissionReviewStatus === 'PENDING')
  )
  const completedRejection = !context.processable && task.status === 'DONE' &&
    route.query.handoffReadOnly === '1' && selected.submissionReviewStatus === 'REJECTED' &&
    positiveIdentity(task.completedBy) && positiveIdentity(task.completionSourceId) &&
    task.completedAt != null && Number.isFinite(new Date(task.completedAt).getTime())
  if (!originalAllocations.length && !awaitingSameOrderReview && !completedRejection) throw new Error('原周期生产订单关联不存在')
}

watch(() => route.fullPath, () => {
  updateTarget.value = undefined
  activeOrderAddDialogVisible.value = false
  abnormalDialogVisible.value = false
  resetDisposition()
  activeOrderVersionUpgradeDialogVisible.value = false
  activeOrderDeviationTarget.value = undefined
  reviewVisible.value = false
  correctionVisible.value = false
}, { flush: 'sync' })

const leaderHandoffRoutePath = route.path
let handoffNavigationEpoch = 0
const navigateToLeaderHandoff = async () => {
  const epoch = ++handoffNavigationEpoch
  // Cached workbenches still observe the global route when another role's page is active.
  if (route.path !== leaderHandoffRoutePath) return
  handoffActiveOrderAnchor.value = undefined
  if (route.query.handoffTaskId === undefined) return
  detailVisible.value = false; detail.value = undefined
  try {
    const id = route.query.handoffTaskId
    if (typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id)) throw new Error('交接任务编号无效')
    const context = await handoffNavigationContext(id)
    if (epoch !== handoffNavigationEpoch || route.path !== leaderHandoffRoutePath) return
    const target = resolveActiveOrderHandoffTarget({ actionUrl: context.task.actionUrl, handoffTaskId: context.task.id, handoffType: context.task.taskType, activeOrderId: context.task.activeOrderId })
    if (!target || Object.entries(target.query).some(([key, value]) => route.query[key] !== value)
      || Object.keys(route.query).some(key => !(key in target.query) && key !== 'handoffReadOnly')) throw new Error('页面参数与原交接任务不一致')
    const closedDone = isClosedHandoffCompletion(context)
    if ((!context.current && !closedDone) || context.task.status === 'CANCELED') throw new Error('旧周期交接已失效，禁止办理新周期')
    if (route.query.handoffReadOnly !== undefined && route.query.handoffReadOnly !== '1') throw new Error('交接只读参数无效')
    if (context.processable && route.query.handoffReadOnly === '1') throw new Error('待处理交接不能冒充完成历史')
    if (!context.processable && route.query.handoffReadOnly !== '1') throw new Error('该交接已完成，仅允许查看原结果')
    if (!context.processable && !isClosedHandoffCompletion({ ...context, current: false })) throw new Error('交接完成事实缺失，禁止推断历史结果')
    if (context.task.taskType === 'QA_DECISION_HANDOFF') {
      if (!isProductionLeader.value) throw new Error('该交接仅供原生产组长接手')
      handoffActiveOrderAnchor.value = String(context.task.activeOrderId)
      activeOrderQuery.pageNo = 1
      await loadActiveOrders()
      if (epoch !== handoffNavigationEpoch || route.path !== leaderHandoffRoutePath) return
      if (!activeOrderOptions.value.some(order => String(order.id) === String(context.task.activeOrderId))) throw new Error('原周期活跃订单不可办理')
      activeProductionModuleTab.value = 'activeOrder'
      return
    }
    const leader = context.task.taskType === 'PRODUCTION_REVIEW' ? 'PRODUCTION' : context.task.taskType === 'PQC_REVIEW' ? 'PQC' : undefined
    if (!leader || resolveCurrentLeaderType() !== leader) throw new Error('交接类型与当前岗位页面不一致')
    const originalReview = context.task.sourceType === 'PROCESS_POOL_EVENT' &&
      String(context.task.roundId) === String(context.task.sourceId) && !context.profileLeaderCorrection
    const signedReview = context.task.sourceType === 'PROCESS_POOL_EVENT_SIGNED_REVISION' &&
      !context.profileLeaderCorrection
    const profileReturn = leader === 'PRODUCTION' &&
      context.task.sourceType === 'PROCESS_POOL_EVENT_REJECTED_REVIEW' && context.profileLeaderCorrection
    if ((!originalReview && !signedReview && !profileReturn) ||
      String(context.task.sourceId) !== target.query.eventId ||
      String(context.task.roundId) !== target.query.roundId) throw new Error('交接任务与原提交事件、原轮次不一致')
    const eventId = parseProductionEventQuery(target.query.eventId)!
    const selected = leader === 'PQC'
      ? await getTeamLeaderPqcProcessDetail(eventId, !context.processable)
      : await getTeamLeaderSubmissionDetail(eventId, leader)
    if (epoch !== handoffNavigationEpoch || route.path !== leaderHandoffRoutePath) return
    if (String(selected.id) !== target.query.eventId) throw new Error('正式提交详情与原事件不一致')
    if (signedReview && context.processable && selected.submissionReviewStatus !== 'PENDING') {
      throw new Error('签名补正交接不是当前待复核轮次')
    }
    if (profileReturn && context.processable && selected.submissionReviewStatus !== 'REJECTED') {
      throw new Error('临时人员补正交接不是当前拒绝轮次')
    }
    if (leader === 'PRODUCTION') requireProductionHandoffDetail(selected, context)
    else if (String(selected.activeOrderId) !== target.query.activeOrderId) throw new Error('正式提交详情与原周期、原事件不一致')
    detail.value = selected; pqcDetailQuery.pageNo = 1
    if (leader === 'PQC') {
      activePqcModuleTab.value = 'detail'
      if (context.processable) ElMessage.info('请逐项核对本次签名组的检验记录，完成复核后电子签名')
    }
    else {
      const correctingProfile = context.profileLeaderCorrection && context.processable && route.query.handoffReadOnly !== '1'
      activeProductionModuleTab.value = correctingProfile ? 'report' : ['APPROVED', 'REJECTED'].includes(selected.submissionReviewStatus || '') ? 'reportHistory' : 'report'
      detailVisible.value = true
      if (correctingProfile) await openCorrection(selected)
    }
  } catch (error) { if (epoch === handoffNavigationEpoch && route.path === leaderHandoffRoutePath) { loadError.value = resolveErrorMessage(error, '原周期交接加载失败'); ElMessage.error(loadError.value) } }
}
watch(() => [route.path, route.query.handoffTaskId, route.query.activeOrderId, route.query.eventId, route.query.roundId, route.query.handoffType, route.query.handoffReadOnly], () => { void navigateToLeaderHandoff() }, { immediate: true })
watch(
  () => route.query.eventId,
  (value) => { if (route.query.handoffTaskId === undefined) void navigateToProductionEvent(value) },
  { immediate: true }
)

const rememberLeaderTab = (key: 'inspectionTab' | 'productionTab', name: string | number) => {
  if (route.query.handoffTaskId === undefined && route.query.eventId === undefined && name !== 'detail') {
    rememberPreference(`leader.${key}`, String(name))
  }
}
if (showProductionModuleTabs.value && route.query.handoffTaskId === undefined && route.query.eventId === undefined) {
  const tab = route.query.workbenchTab ?? readPreference('leader.productionTab')
  if (tab === 'personnel' || tab === 'report' || tab === 'reportHistory' || tab === 'activeOrder') {
    activeProductionModuleTab.value = tab
  } else if (tab === 'internalReports') {
    watch(internalReporting, (enabled) => {
      if (enabled && activeProductionModuleTab.value === 'report') activeProductionModuleTab.value = tab
    }, { once: true })
  }
}
watch(internalReporting, (enabled) => {
  if (!enabled && activeProductionModuleTab.value === 'internalReports') activeProductionModuleTab.value = 'report'
})

onMounted(() => {
  if (isProductionLeader.value) {
    if (!showProductionModuleTabs.value) {
      loadLegacyProductionWorkbenchData()
    }
    // 其他页签由 activeProductionModuleTab 的监听加载，首次只请求当前页签。
    if (!showProductionModuleTabs.value || activeProductionModuleTab.value === 'report') {
      queryParams.leaderType = 'PRODUCTION'
      queryParams.submissionReviewStatus = undefined
      clearInitialSubmissionVisibleDefaultFilter()
      void getSubmissionList().catch(handleDisplayedSubmissionFailure)
    }
  } else {
    if (!showPqcModuleTabs.value || activePqcModuleTab.value === 'personnel') {
      refreshPqcPersonnel()
    }
    if (
      !showPqcModuleTabs.value ||
      activePqcModuleTab.value === 'management' ||
      activePqcModuleTab.value === 'history'
    ) {
      clearInitialSubmissionVisibleDefaultFilter()
      void getSubmissionList().catch(handleDisplayedSubmissionFailure)
    }
  }
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'employeeType',
    label: '来源',
    type: 'text',
    getValue: (row) => [formatEmployeeType(row.employeeType)].join(' ')
  },
  {
    key: 'enabled',
    label: '状态',
    type: 'text',
    getValue: (row) => [row.enabled === false ? '已禁用' : '可选择'].join(' ')
  }
])

const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'employeeType',
    label: '来源',
    type: 'text',
    getValue: (row) => [formatEmployeeType(row.employeeType)].join(' ')
  },
  {
    key: 'enabled',
    label: '状态',
    type: 'text',
    getValue: (row) => [row.enabled === false ? '已禁用' : '可选择'].join(' ')
  }
])

const listColumnFilterDefinitions2 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'enabled',
    label: '状态',
    type: 'text',
    getValue: (row) => [row.enabled === false ? '已禁用' : '已启用'].join(' ')
  }
])


const listColumnFilterDefinitions3 = computed<ListColumnFilterDefinition[]>(() => [
  ...(showProductionReportModule.value || showProductionReportHistoryModule.value
    ? ([
        {
          key: 'reportQuantity',
          label: '报工数量',
          type: 'numberRange',
          getValue: (row) => row.outputQuantity
        },
        {
          key: 'workOrderQuantity',
          label: '订单总量',
          type: 'numberRange',
          getValue: (row) => row.workOrderQuantity
        },
        {
          key: 'processReportedQuantity',
          label: '工单历次累计报工',
          type: 'numberRange',
          getValue: (row) => row.processReportedQuantity
        },
        {
          key: 'reportLossQuantity',
          label: '损耗量',
          type: 'numberRange',
          getValue: (row) => row.lossQuantity
        }
      ] satisfies ListColumnFilterDefinition[])
    : []),
  {
    key: 'employeeUser',
    label: employeeColumnLabel.value,
    type: 'text',
    getValue: (row) => row.actualEmployeeUserName
  },
  {
    key: 'completionQuantity',
    label: completionQuantityColumnLabel.value,
    type: 'text',
    getValue: (row) => resolveSubmissionCompletionQuantity(row)
  },
  {
    key: 'process',
    label: '工序',
    type: 'text',
    getValue: (row) => [row.processName || row.processCode || '--'].join(' ')
  },
  {
    key: 'clearanceWorkplace',
    label: '清场',
    type: 'text',
    getValue: (row) => [resolveProductionClearanceConfirmationText(row, 'workplace')].join(' ')
  },
  {
    key: 'clearanceMaterial',
    label: '物料',
    type: 'text',
    getValue: (row) => [resolveProductionClearanceConfirmationText(row, 'material')].join(' ')
  },
  {
    key: 'clearanceCleaning',
    label: '清洁',
    type: 'text',
    getValue: (row) => [resolveProductionClearanceConfirmationText(row, 'cleaning')].join(' ')
  },
  {
    key: 'workOrder',
    label: '生产订单',
    type: 'text',
    getValue: (row) => [row.workOrderCode || row.workOrderName || '--'].join(' ')
  },
  {
    key: 'lossQuantity',
    label: '损耗数量',
    type: 'text',
    getValue: (row) => [resolveSubmissionLossQuantity(row)].join(' ')
  },
  {
    key: 'product',
    label: '产品',
    type: 'text',
    getValue: (row) => [row.productCode || row.productName || '--'].join(' ')
  },
  {
    key: 'inspectionTask',
    label: '检验类型/轮次',
    type: 'text',
    getValue: (row) =>
      [
        resolvePqcInspectionTypeText(row.inspectionType),
        row.roundNo || '--',
        formatSubmissionSourceEventIds(row).split(' ').join('、')
      ].join(' ')
  },
  {
    key: 'approvedBy',
    label: '处理人',
    type: 'text',
    getValue: (row) =>
      [row.submissionReviewLeaderUserName || row.submissionReviewLeaderUserId || '--'].join(' ')
  },
  {
    key: 'reviewStatus',
    label: '处理结果',
    type: 'text',
    getValue: (row) => [resolveSubmissionReviewStatusText(row.submissionReviewStatus)].join(' ')
  },
  {
    key: 'reviewRemark',
    label: '处理说明',
    type: 'text',
    getValue: (row) => [row.submissionReviewRemark || '--'].join(' ')
  },
  {
    key: 'approvedBy',
    label: '审核通过人',
    type: 'text',
    getValue: (row) =>
      [row.submissionReviewLeaderUserName || row.submissionReviewLeaderUserId || '--'].join(' ')
  }
])

const listColumnFilterDefinitions5 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'erpFixedQuantitySnapshot',
    label: '订单数量',
    type: 'text',
    getValue: (row) => [formatActiveOrderErpQuantity(row.erpFixedQuantitySnapshot)].join(' ')
  },
  {
    key: 'productionProgressPercent',
    label: '生产进度',
    type: 'text',
    getValue: (row) =>
      [
        formatAvailableActiveOrderProgressPercent(row.productionProgressPercent)
      ].join(' ')
  },
  {
    key: 'inspectionProgressPercent',
    label: '检验进度',
    type: 'text',
    getValue: (row) =>
      [
        formatAvailableActiveOrderProgressPercent(row.inspectionProgressPercent)
      ].join(' ')
  },
  {
    key: 'releaseApplicationStatus',
    label: '放行申请',
    type: 'text',
    getValue: (row) => [formatActiveOrderReleaseStatus(row.releaseApplicationStatus, row.pendingNonconformanceReviews)].join(' ')
  }
])

const listFilterColumns1 = [
  {
    key: 'displayName',
    label: '显示名',
    visible: true
  },
  {
    key: 'employeeType',
    label: '来源',
    visible: true
  },
  {
    key: 'enabled',
    label: '状态',
    visible: true
  }
]

const allColumnDisplayFilters1: ListColumnFilterDefinition[] = [
  {
    key: 'displayName',
    label: '显示名',
    type: 'text',
    getValue: (row) => [row.displayName || row.employeeName || '--'].join(' ')
  },
  {
    key: 'employeeType',
    label: '来源',
    type: 'text',
    getValue: (row) => [formatEmployeeType(row.employeeType)].join(' ')
  },
  {
    key: 'enabled',
    label: '状态',
    type: 'text',
    getValue: (row) => [row.enabled === false ? '已禁用' : '可选择'].join(' ')
  }
]
</script>

<style scoped>
.team-leader-workbench__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.team-leader-workbench__title {
  color: #172033;
  font-size: 16px;
  font-weight: 700;
}

.team-leader-workbench__subtitle {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
}

.team-leader-workbench__embedded-header {
  margin-bottom: 14px;
}

.team-leader-workbench__pqc-module-card :deep(.el-card__body),
.team-leader-workbench__production-module-card :deep(.el-card__body) {
  position: relative;
  padding-top: 12px;
}

.team-leader-workbench__personnel-tabs--embedded :deep(.el-tabs__header) {
  display: none;
}

.team-leader-workbench__module-tabs--flat :deep(.el-tabs__header) {
  margin: 0 0 12px;
}

.team-leader-workbench__module-tabs :deep(.el-tabs__nav-wrap) {
  min-width: 0;
}

.team-leader-workbench__module-tabs :deep(.el-tabs__item) {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__module-tabs--flat :deep(.el-tabs__item) {
  color: #172033;
  font-weight: 600;
}

.team-leader-workbench__module-tabs--flat :deep(.el-tabs__item.is-active) {
  color: #00a896;
}

.team-leader-workbench__module-tabs--flat :deep(.el-tabs__active-bar) {
  background-color: #00a896;
}

.team-leader-workbench__production-module-card
  .team-leader-workbench__module-tabs--flat
  :deep(.el-tabs__header) {
  padding-right: min(560px, 42vw);
}


.team-leader-workbench__responsible-routes-label {
  flex: 0 0 auto;
  color: #64748b;
  font-size: 12px;
  font-weight: 600;
}

.team-leader-workbench__responsible-route-tag {
  max-width: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.team-leader-workbench__responsible-route-tag :deep(.el-tag__content) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__responsible-routes-empty {
  color: #94a3b8;
  font-size: 12px;
}

@media (max-width: 1180px) {
  .team-leader-workbench__production-module-card
    .team-leader-workbench__module-tabs--flat
    :deep(.el-tabs__header) {
    padding-right: 0;
  }


}
.team-leader-workbench__query {
  margin-bottom: -15px;
}

.team-leader-workbench__form {
  max-width: 760px;
}

.team-leader-workbench__abnormal-work-order-id {
  color: var(--el-color-danger);
  font-weight: 600;
}

.team-leader-workbench__frozen-work-order-code {
  color: var(--el-color-danger);
}

.team-leader-workbench__frozen-work-order-code :deep(.work-order-code-link) {
  color: inherit;
}

.team-leader-workbench__personnel-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.team-leader-workbench__personnel-actions--dialog {
  margin-bottom: 0;
}

.team-leader-workbench__personnel-name.is-disabled {
  color: #f56c6c;
}

.team-leader-workbench__production-personnel-list :deep(.unified-list-template__query-form) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: start;
}

.team-leader-workbench__production-personnel-list :deep(.unified-list-template__multi-filter) {
  min-width: 0;
}

.team-leader-workbench__production-personnel-list :deep(.unified-list-template__toolbar) {
  flex-wrap: nowrap;
  white-space: nowrap;
}

.team-leader-workbench__pqc-personnel-name.is-disabled {
  color: #f56c6c;
}

:deep(.team-leader-workbench__pqc-candidate-option--occupied) {
  color: #f56c6c;
}

.team-leader-workbench__pqc-candidate-option {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.team-leader-workbench__pqc-candidate-disabled-reason {
  color: #f56c6c;
  font-size: 12px;
  font-weight: 600;
}

.team-leader-workbench__active-order-candidate {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 0.8fr) minmax(0, 1.5fr) auto;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  color: #64748b;
}

.team-leader-workbench__active-order-candidate.is-eligible {
  color: #16a34a;
  font-weight: 700;
}

.team-leader-workbench__active-order-candidate.is-blocked {
  row-gap: 4px;
}

.team-leader-workbench__active-order-candidate-code,
.team-leader-workbench__active-order-candidate-project,
.team-leader-workbench__active-order-candidate-product {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__active-order-candidate-badge {
  flex: 0 0 auto;
  border-radius: 999px;
  background: #dcfce7;
  color: #16a34a;
  padding: 1px 7px;
  font-size: 12px;
  font-weight: 700;
}

.team-leader-workbench__active-order-candidate-reason {
  grid-column: 1 / -1;
  display: block;
  width: 100%;
  color: #94a3b8;
  font-size: 12px;
  line-height: 1.45;
  overflow-wrap: anywhere;
  white-space: normal;
}

:global(.team-leader-workbench__active-order-candidate-popper) {
  width: min(720px, calc(100vw - 32px)) !important;
  max-width: calc(100vw - 32px);
}

:global(.team-leader-workbench__active-order-candidate-popper .el-select-dropdown__item) {
  height: auto;
  min-height: 48px;
  padding: 8px 12px;
  line-height: normal;
  white-space: normal;
}

.team-leader-workbench__active-order-option {
  display: grid;
  min-width: 220px;
  padding: 6px 0;
  gap: 4px;
  line-height: 1.25;
}

.team-leader-workbench__active-order-option > div {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr);
  gap: 8px;
  align-items: baseline;
}

.team-leader-workbench__active-order-option span {
  color: #64748b;
  font-size: 12px;
  font-weight: 700;
}

.team-leader-workbench__active-order-option strong {
  min-width: 0;
  overflow: hidden;
  color: #1f2937;
  font-size: 13px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__personnel-dialog-header {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: center;
  gap: 24px;
  padding-right: 36px;
}

.team-leader-workbench__personnel-dialog-title {
  color: #172033;
  font-size: 18px;
  font-weight: 500;
  white-space: nowrap;
}

.team-leader-workbench__personnel-dialog-error {
  display: flex;
  min-width: 0;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #f56c6c;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
}

.team-leader-workbench__personnel-dialog-error-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__personnel-dialog-error-close {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  padding: 2px;
  border: 0;
  background: transparent;
  color: inherit;
  cursor: pointer;
}

.team-leader-workbench__personnel-dialog-error-enter-active,
.team-leader-workbench__personnel-dialog-error-leave-active {
  transition:
    opacity 160ms ease,
    transform 160ms ease;
}

.team-leader-workbench__personnel-dialog-error-enter-from,
.team-leader-workbench__personnel-dialog-error-leave-to {
  opacity: 0;
  transform: translateY(-3px);
}

.team-leader-workbench__full-control {
  width: 100%;
}

.team-leader-workbench__form-actions {
  margin-top: 14px;
}

.team-leader-workbench__section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.team-leader-workbench__process-config-filter {
  flex: 1 1 auto;
  min-width: 0;
}

.team-leader-workbench__process-config-filter-head > .el-button {
  flex: 0 0 auto;
}

.team-leader-workbench__section-title {
  color: #172033;
  font-size: 15px;
  font-weight: 700;
}

.team-leader-workbench__hint {
  color: #64748b;
  font-size: 12px;
  line-height: 1.5;
}

.team-leader-workbench__rough-wash-context {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px 20px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  color: var(--el-text-color-regular);
  font-size: 13px;
}

:global(.team-leader-workbench__rough-wash-dialog) {
  display: flex;
  max-height: calc(100vh - 32px);
  flex-direction: column;
  margin-bottom: 16px;
}

:global(.team-leader-workbench__rough-wash-dialog .el-dialog__body) {
  min-height: 0;
  overflow-y: auto;
}

:global(.team-leader-workbench__rough-wash-dialog .el-dialog__footer) {
  flex: 0 0 auto;
  padding-top: 14px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.team-leader-workbench__rough-wash-context span {
  display: grid;
  min-width: 0;
  gap: 4px;
}

.team-leader-workbench__rough-wash-context b {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-weight: 600;
}

.team-leader-workbench__rough-wash-section {
  padding-top: 18px;
}

.team-leader-workbench__rough-wash-section h3 {
  margin: 0 0 12px;
  color: var(--el-text-color-primary);
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0;
}

.team-leader-workbench__rough-wash-config {
  border-top: 1px solid var(--el-border-color-lighter);
}

.team-leader-workbench__rough-wash-row {
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr);
  min-height: 66px;
  align-items: center;
  gap: 20px;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.team-leader-workbench__rough-wash-label {
  display: grid;
  gap: 3px;
}

.team-leader-workbench__rough-wash-label strong {
  color: var(--el-text-color-primary);
  font-size: 14px;
}

.team-leader-workbench__rough-wash-label span,
.team-leader-workbench__rough-wash-range label > span {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__rough-wash-control {
  display: flex;
  width: min(280px, 100%);
  align-items: center;
  gap: 10px;
}

.team-leader-workbench__rough-wash-control :deep(.el-input-number),
.team-leader-workbench__rough-wash-control :deep(.el-select) {
  width: 220px;
}

.team-leader-workbench__rough-wash-range {
  display: grid;
  grid-template-columns: minmax(120px, 1fr) auto minmax(120px, 1fr) auto;
  align-items: end;
  gap: 10px;
}

.team-leader-workbench__rough-wash-range--three {
  grid-template-columns: repeat(3, minmax(110px, 1fr)) auto;
}

.team-leader-workbench__rough-wash-range label {
  display: grid;
  min-width: 0;
  gap: 5px;
}

.team-leader-workbench__rough-wash-range :deep(.el-input-number) {
  width: 100%;
}

.team-leader-workbench__rough-wash-separator,
.team-leader-workbench__rough-wash-unit {
  padding-bottom: 8px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  white-space: nowrap;
}

.team-leader-workbench__rough-wash-control .team-leader-workbench__rough-wash-unit {
  padding-bottom: 0;
}

.team-leader-workbench__rough-wash-preview {
  margin-top: 18px;
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-fill-color-extra-light);
}

.team-leader-workbench__rough-wash-preview-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 16px;
}

.team-leader-workbench__rough-wash-preview-grid label {
  display: grid;
  min-width: 0;
  gap: 6px;
  color: var(--el-text-color-regular);
  font-size: 12px;
  font-weight: 600;
}

.team-leader-workbench__rough-wash-preview-grid :deep(.el-input-number),
.team-leader-workbench__rough-wash-preview-grid :deep(.el-select) {
  width: 100%;
}

@media (max-width: 720px) {
  .team-leader-workbench__rough-wash-context,
  .team-leader-workbench__rough-wash-preview-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .team-leader-workbench__rough-wash-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;
  }

  .team-leader-workbench__rough-wash-range,
  .team-leader-workbench__rough-wash-range--three {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }

  .team-leader-workbench__rough-wash-range--three label:last-of-type {
    grid-column: 1 / -1;
  }

  .team-leader-workbench__rough-wash-separator {
    display: none;
  }
}

.team-leader-workbench__qa-layout {
  display: grid;
  grid-template-columns: minmax(0, 0.92fr) minmax(0, 1.08fr);
  gap: 16px;
  margin-top: 16px;
}

.team-leader-workbench__qa-card {
  margin-top: 16px;
}

.team-leader-workbench__qa-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-weight: 700;
}

.team-leader-workbench__qa-rule-name {
  color: #172033;
  font-weight: 700;
}

.team-leader-workbench__qa-source {
  display: grid;
  gap: 6px;
  padding: 8px;
  border: 1px solid #dbeafe;
  border-radius: 8px;
  background: #f8fbff;
}

.team-leader-workbench__qa-source-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  color: #172033;
  font-size: 12px;
  font-weight: 700;
}

.team-leader-workbench__qa-source-label {
  color: #64748b;
  font-size: 11px;
  font-weight: 700;
}

.team-leader-workbench__qa-source-text {
  color: #172033;
  font-size: 12px;
  line-height: 1.55;
  white-space: normal;
}

.team-leader-workbench__qa-check-list {
  display: grid;
  gap: 10px;
}

.team-leader-workbench__qa-check {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  gap: 10px;
  align-items: flex-start;
  padding: 10px;
  border: 1px solid #f2c6c6;
  border-radius: 8px;
  background: #fff7f7;
}

.team-leader-workbench__qa-check.is-passed {
  border-color: #b7e1c0;
  background: #f5fff7;
}

.team-leader-workbench__qa-check-title {
  color: #172033;
  font-weight: 700;
}

.team-leader-workbench__qa-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 14px;
}

.team-leader-workbench__maintenance-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.team-leader-workbench__daily-close-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.team-leader-workbench__daily-close-card {
  border-color: #d9e2f1;
}

.team-leader-workbench__daily-close-label {
  color: #64748b;
  font-size: 12px;
  font-weight: 600;
}

.team-leader-workbench__daily-close-value {
  margin-top: 6px;
  color: #172033;
  font-size: 26px;
  font-weight: 700;
  line-height: 1;
}

.team-leader-workbench__daily-close-hint {
  margin-top: 8px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.5;
}

.team-leader-workbench__active-order-detail {
  display: grid;
  gap: 16px;
  min-height: 180px;
  max-height: calc(100vh - 180px);
  overflow-y: auto;
}

.team-leader-workbench__active-order-detail-summary {
  display: grid;
  grid-template-columns: minmax(180px, 0.9fr) minmax(280px, 1.5fr) 90px;
  gap: 1px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  background: var(--el-border-color-light);
}

.team-leader-workbench__active-order-detail-summary > div {
  display: grid;
  gap: 5px;
  min-width: 0;
  padding: 12px 14px;
  background: var(--el-bg-color);
}

.team-leader-workbench__active-order-detail-summary span,
.team-leader-workbench__active-order-process-metrics span {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__active-order-detail-summary strong {
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__active-order-process-detail {
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
}

.team-leader-workbench__active-order-test-menu {
  margin-left: 12px;
  vertical-align: middle;
}

.team-leader-workbench__active-order-code-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
}

.team-leader-workbench__active-order-code-cell > span:first-child {
  width: 100%;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__active-order-code-cell :deep(.el-tag) {
  flex-shrink: 0;
  max-width: 100%;
  height: auto;
  min-height: 24px;
  white-space: normal;
}

.team-leader-workbench__active-order-code-cell :deep(.el-tag__content) {
  white-space: normal;
  overflow-wrap: anywhere;
}

.team-leader-workbench__active-order-process-header {
  display: flex;
  align-items: stretch;
  justify-content: space-between;
  gap: 20px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--el-border-color-light);
  background: var(--el-fill-color-lighter);
}

.team-leader-workbench__active-order-process-title {
  display: flex;
  flex: 1 1 auto;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.team-leader-workbench__active-order-process-title strong {
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__active-order-process-title span {
  flex: 0 0 auto;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__active-order-process-metrics {
  display: grid;
  flex: 0 0 360px;
  grid-template-columns: repeat(3, minmax(100px, 1fr));
  gap: 18px;
}

.team-leader-workbench__active-order-process-metrics > div {
  display: grid;
  gap: 3px;
}

.team-leader-workbench__active-order-process-metrics strong {
  color: var(--el-text-color-primary);
  font-size: 14px;
}

.team-leader-workbench__active-order-submission-table {
  width: 100%;
}

.team-leader-workbench__active-order-detail-section-title {
  padding: 12px 14px 8px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
}

.team-leader-workbench__active-order-pqc-card {
  display: grid;
  gap: 8px;
  padding-bottom: 10px;
}

.team-leader-workbench__active-order-pqc-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 0 14px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__active-order-pqc-title strong {
  color: var(--el-text-color-primary);
  font-size: 13px;
}

.team-leader-workbench__active-order-submission-table .is-pending {
  color: var(--el-color-warning);
}

@media (max-width: 760px) {
  .team-leader-workbench__active-order-detail-summary {
    grid-template-columns: 1fr;
  }

  .team-leader-workbench__active-order-process-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .team-leader-workbench__active-order-process-metrics {
    width: 100%;
    flex-basis: auto;
  }
}

.team-leader-workbench__loss-reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.team-leader-workbench__loss-maintenance-context {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 20px;
  margin-bottom: 14px;
  color: var(--el-text-color-regular);
}

.team-leader-workbench__loss-maintenance-editor {
  display: grid;
  gap: 8px;
  min-width: 0;
}

.team-leader-workbench__loss-maintenance-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.team-leader-workbench__loss-maintenance-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.team-leader-workbench__loss-maintenance-create-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 120px 190px;
  align-items: center;
  gap: 0;
  padding: 10px 12px;
  border-top: 1px solid var(--el-table-border-color);
}

.team-leader-workbench__loss-maintenance-create-row > :nth-child(2) {
  justify-self: center;
}

.team-leader-workbench__loss-maintenance-toolbar {
  display: flex;
  justify-content: flex-start;
  margin-top: 12px;
}

.team-leader-workbench__parameter-value.is-parameter-out-of-range {
  color: #dc2626;
  font-weight: 700;
}

.team-leader-workbench__review-log {
  display: grid;
  gap: 4px;
  color: #334155;
  font-size: 12px;
  line-height: 1.5;
}

.team-leader-workbench__review-text,
.team-leader-workbench__review-meta {
  word-break: break-word;
}

.team-leader-workbench__review-meta {
  color: #64748b;
}

.team-leader-workbench__pqc-detail {
  display: grid;
  grid-template-areas: "inspections summary";
  grid-template-columns: minmax(0, 1fr) clamp(288px, 19%, 360px);
  align-items: start;
  gap: 12px;
}

.team-leader-workbench__pqc-inspections,
.team-leader-workbench__pqc-summary {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  align-content: start;
  gap: 12px;
  min-width: 0;
}

.team-leader-workbench__pqc-inspections {
  grid-area: inspections;
  min-height: 120px;
}

.team-leader-workbench__pqc-summary {
  grid-area: summary;
}

.team-leader-workbench__pqc-summary :deep(.el-descriptions__table) {
  table-layout: fixed;
  overflow-wrap: anywhere;
}

.team-leader-workbench__pqc-summary :deep(.el-descriptions__table.is-bordered .el-descriptions__cell) {
  padding-inline: 8px;
}

.team-leader-workbench__pqc-summary :deep(.el-descriptions__label) {
  width: 118px;
  text-wrap: balance;
}

@media (max-width: 900px) {
  .team-leader-workbench__pqc-detail {
    grid-template-areas: "summary" "inspections";
    grid-template-columns: minmax(0, 1fr);
  }
}

.team-leader-workbench__detail-tab-body,
.team-leader-workbench__detail-standard-list {
  display: grid;
  gap: 16px;
}

.team-leader-workbench__detail-standard-list {
  min-width: 0;
  margin-top: 16px;
}

.team-leader-workbench__detail-descriptions:deep(.el-descriptions__label) {
  width: 400px !important;
  min-width: 400px;
  white-space: nowrap;
}

.team-leader-workbench__submission-log {
  display: grid;
  gap: 12px;
  margin-top: 16px;
}

.team-leader-workbench__submission-log-title {
  color: #172033;
  font-size: 14px;
  font-weight: 700;
}

.team-leader-workbench__correction-form {
  display: grid;
  gap: 0;
}

:global(.team-leader-workbench__correction-dialog) {
  display: flex;
  flex-direction: column;
  max-height: calc(100vh - 24px);
  margin: 12px auto;
}

:global(.team-leader-workbench__correction-dialog .el-dialog__header),
:global(.team-leader-workbench__correction-dialog .el-dialog__footer) {
  flex: 0 0 auto;
}

:global(.team-leader-workbench__correction-dialog .el-dialog__body) {
  flex: 1 1 auto;
  min-height: 0;
  padding: 0 24px;
  overflow-y: auto;
}

.team-leader-workbench__correction-section {
  padding: 18px 0;
  border-bottom: 1px solid #e5e7eb;
}

.team-leader-workbench__correction-section:last-child {
  border-bottom: 0;
}

.team-leader-workbench__correction-title {
  margin: 0 0 12px;
  color: #18212f;
  font-size: 14px;
  font-weight: 700;
  line-height: 1.4;
}

.team-leader-workbench__correction-context {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 24px;
}

.team-leader-workbench__correction-context > div {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  gap: 10px;
  align-items: baseline;
  min-width: 0;
}

.team-leader-workbench__correction-context span,
.team-leader-workbench__correction-empty {
  color: #667085;
}

.team-leader-workbench__correction-context strong {
  min-width: 0;
  overflow-wrap: anywhere;
  color: #1f2937;
  font-weight: 600;
}

.team-leader-workbench__correction-quantity-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.team-leader-workbench__correction-quantity-grid :deep(.el-form-item) {
  margin-bottom: 0;
}

.team-leader-workbench__correction-material-tabs,
.team-leader-workbench__correction-device-tabs {
  min-width: 0;
}

.team-leader-workbench__correction-material-card {
  display: grid;
  gap: 14px;
  min-width: 0;
}

.team-leader-workbench__correction-material-title {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.team-leader-workbench__correction-material-title > strong,
.team-leader-workbench__correction-material-title > small {
  min-width: 0;
  overflow-wrap: anywhere;
}

.team-leader-workbench__correction-material-title > strong {
  color: #18212f;
  font-size: 14px;
}

.team-leader-workbench__correction-material-title > small {
  color: #667085;
}

.team-leader-workbench__correction-material-summary {
  display: grid;
  gap: 8px;
}

.team-leader-workbench__correction-material-card :deep(.el-form-item),
.team-leader-workbench__correction-device-tabs :deep(.el-form-item) {
  margin-bottom: 0;
}

.team-leader-workbench__material-detail-list {
  display: grid;
  gap: 8px;
  min-width: 0;
}

.team-leader-workbench__material-detail-list > strong {
  color: #344054;
  font-size: 13px;
  font-weight: 700;
}

.team-leader-workbench__correction-field-row {
  display: grid;
  grid-template-columns: 128px minmax(180px, 220px);
  gap: 12px;
  align-items: center;
  min-width: 0;
}

.team-leader-workbench__correction-field-label {
  min-width: 0;
  overflow-wrap: anywhere;
  color: #667085;
  font-size: 13px;
  font-weight: 600;
  line-height: 18px;
}

.team-leader-workbench__correction-field-label small {
  margin-left: 4px;
  color: #7b8494;
  font-size: 12px;
  font-weight: 500;
}

.team-leader-workbench__correction-field-control {
  min-width: 0;
}

.team-leader-workbench__correction-field-control :deep(.el-input-number),
.team-leader-workbench__correction-field-control :deep(.el-select),
.team-leader-workbench__correction-field-control :deep(.el-input) {
  width: 100%;
}

.team-leader-workbench__correction-rows {
  display: grid;
  gap: 8px;
}

.team-leader-workbench__correction-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 180px;
  gap: 16px;
  align-items: center;
  min-height: 40px;
}

.team-leader-workbench__correction-row--stacked {
  grid-template-columns: minmax(120px, 0.8fr) minmax(140px, 1fr) minmax(220px, 2fr);
  align-items: start;
}

.team-leader-workbench__correction-row--stacked > span {
  padding-top: 8px;
}

.team-leader-workbench__correction-row > span {
  min-width: 0;
  overflow-wrap: anywhere;
  color: #344054;
}

.team-leader-workbench__correction-row small {
  margin-left: 6px;
  color: #7b8494;
  font-size: 12px;
}

.team-leader-workbench__correction-row :deep(.el-input-number) {
  width: 100%;
}

.team-leader-workbench__correction-empty {
  min-height: 40px;
  padding: 10px 12px;
  border-left: 3px solid #cbd5e1;
  background: #f7f8fa;
  font-size: 13px;
  line-height: 20px;
}

.team-leader-workbench__correction-preview {
  display: grid;
  gap: 1px;
  overflow: hidden;
  border: 1px solid #dfe3e8;
  border-radius: 4px;
  background: #dfe3e8;
}

.team-leader-workbench__correction-preview > div {
  display: grid;
  grid-template-columns: minmax(120px, 1fr) minmax(100px, 1fr) 20px minmax(100px, 1fr);
  gap: 10px;
  align-items: center;
  min-height: 42px;
  padding: 8px 12px;
  background: #fff;
}

.team-leader-workbench__correction-preview > div > span:first-child {
  color: #344054;
  font-weight: 600;
}

.team-leader-workbench__correction-preview svg {
  color: #87909e;
}

.team-leader-workbench__correction-before {
  color: #8a4b3a;
  text-decoration: line-through;
}

.team-leader-workbench__correction-preview strong {
  color: #176b4d;
  font-weight: 700;
}

.team-leader-workbench__correction-confirm :deep(.el-form-item:last-child) {
  margin-bottom: 0;
}

@media (max-width: 640px) {
  :global(.team-leader-workbench__correction-dialog .el-dialog__body) {
    padding: 0 16px;
  }

  .team-leader-workbench__correction-context,
  .team-leader-workbench__correction-quantity-grid,
  .team-leader-workbench__correction-material-summary {
    grid-template-columns: minmax(0, 1fr);
  }

  .team-leader-workbench__correction-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 6px;
  }

  .team-leader-workbench__correction-preview > div {
    grid-template-columns: minmax(90px, 1fr) minmax(72px, 1fr) 16px minmax(72px, 1fr);
    gap: 6px;
    padding: 8px;
    font-size: 12px;
  }
}

.team-leader-workbench__number {
  width: 100%;
}

.team-leader-workbench__pqc-content {
  display: grid;
  gap: 4px;
  color: #334155;
  font-size: 12px;
  line-height: 1.5;
}

.team-leader-workbench__pqc-content-item {
  display: grid;
  grid-template-columns: 58px minmax(0, 1fr);
  gap: 8px;
}

.team-leader-workbench__pqc-content-label {
  color: #0f172a;
  font-weight: 600;
}

.team-leader-workbench__pqc-content-value {
  word-break: break-word;
}

.team-leader-workbench__structured-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.team-leader-workbench__submission-detail {
  display: grid;
  gap: 12px;
  padding: 10px 12px 12px;
  background: #fbfcfd;
}

.team-leader-workbench__submission-detail-section {
  display: grid;
  gap: 10px;
  min-width: 0;
}

.team-leader-workbench__submission-detail-title {
  color: #172033;
  font-size: 14px;
  font-weight: 700;
}

.team-leader-workbench__submission-material-cards {
  display: grid;
  gap: 12px;
  min-width: 0;
}

.team-leader-workbench__submission-material-card {
  display: grid;
  gap: 8px;
  min-width: 0;
}

.team-leader-workbench__submission-material-head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 14px;
  align-items: center;
  min-width: 0;
  color: #475467;
  font-size: 12px;
}

.team-leader-workbench__submission-material-head > strong {
  color: #18212f;
  font-size: 13px;
}

.team-leader-workbench__submission-detail-table :deep(.el-table__cell) {
  vertical-align: top;
}

.team-leader-workbench__submission-device-parameter-inline {
  display: block;
  color: #1f2937;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.team-leader-workbench__submission-device-parameter-inline.is-out-of-range {
  color: #c00000;
}

.team-leader-workbench__submission-material-empty {
  color: #64748b;
  font-size: 12px;
}

.team-leader-workbench__submission-table--single-line:deep(.el-table__body .el-table__cell .cell) {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.team-leader-workbench__submission-table :deep(.el-table__body .el-checkbox.is-disabled:not(.is-checked) .el-checkbox__inner) {
  border: 2px solid #667085;
  background-color: #e4e7ec;
}

.team-leader-workbench__submission-table :deep(.el-table__body .el-checkbox.is-disabled.is-checked .el-checkbox__inner) {
  border-color: #667085;
  background-color: #667085;
}

.team-leader-workbench__submission-table :deep(.el-table__body .el-checkbox.is-disabled.is-checked .el-checkbox__inner::after) {
  border-color: #fff;
}

.team-leader-workbench__submission-table--single-line .team-leader-workbench__structured-list {
  flex-wrap: nowrap;
  overflow: hidden;
  min-width: 0;
}

.team-leader-workbench__submission-table--single-line .team-leader-workbench__structured-pill {
  flex: 0 0 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  word-break: keep-all;
}

.team-leader-workbench__submission-table--single-line .team-leader-workbench__parameter-list {
  display: flex;
  flex-wrap: nowrap;
  overflow: hidden;
  min-width: 0;
}

.team-leader-workbench__submission-table--single-line .team-leader-workbench__parameter-item {
  flex: 0 0 auto;
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.team-leader-workbench__context-block {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  min-width: 0;
}

.team-leader-workbench__context-block > strong {
  flex: 0 0 64px;
  color: #18212f;
  font-size: 13px;
}

.team-leader-workbench__submission-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  white-space: nowrap;
}

.team-leader-workbench__submission-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.team-leader-workbench__structured-pill {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  border: 1px solid #d7eadf;
  border-radius: 999px;
  background: #f4fbf7;
  color: #264237;
  padding: 2px 8px;
  font-size: 12px;
  line-height: 1.5;
  word-break: break-word;
}

.team-leader-workbench__pqc-fill-form {
  display: grid;
  gap: 8px;
  min-width: 0;
  color: #263c35;
  font-size: 12px;
  line-height: 1.5;
}

.team-leader-workbench__pqc-fill-form-item {
  display: grid;
  gap: 6px;
  border: 1px solid #d7eadf;
  border-radius: 10px;
  background: #f8fcfa;
  padding: 8px;
}

.team-leader-workbench__pqc-fill-form-title {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  color: #0f172a;
}

.team-leader-workbench__pqc-fill-form-title span {
  border-radius: 999px;
  background: #e6f4ec;
  color: #2d5a46;
  padding: 1px 7px;
  font-weight: 600;
}

.team-leader-workbench__pqc-fill-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 4px 10px;
  word-break: break-word;
}

.team-leader-workbench__pqc-fill-form-samples {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.team-leader-workbench__pqc-fill-form-samples .team-leader-workbench__parameter-value {
  border: 1px solid #d7eadf;
  border-radius: 999px;
  background: #fff;
  padding: 1px 7px;
}
.team-leader-workbench__parameter-list {
  display: grid;
  min-width: 0;
  gap: 6px;
  font-size: 12px;
  line-height: 1.5;
  overflow-wrap: anywhere;
  white-space: normal;
}

.team-leader-workbench__parameter-item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto minmax(72px, auto);
  gap: 6px 8px;
  align-items: start;
}

.team-leader-workbench__parameter-item > * {
  min-width: 0;
}

.team-leader-workbench__parameter-label {
  color: #0f172a;
  font-weight: 600;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.team-leader-workbench__parameter-value {
  color: #1f2937;
  font-weight: 700;
}

.team-leader-workbench__parameter-value.is-out-of-range {
  color: #c00000;
}

.team-leader-workbench__parameter-meta {
  color: #64748b;
  word-break: break-word;
}

@media (max-width: 1180px) {
  .team-leader-workbench__qa-layout,
  .team-leader-workbench__maintenance-grid,
  .team-leader-workbench__daily-close-grid,
  .team-leader-workbench__personnel-actions--dialog {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 760px) {
  .team-leader-workbench__loss-maintenance-context,
  .team-leader-workbench__loss-maintenance-create-row {
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .team-leader-workbench__loss-maintenance-create-row > :nth-child(2) {
    justify-self: start;
  }

  .team-leader-workbench__personnel-dialog-header {
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .team-leader-workbench__personnel-dialog-error {
    justify-content: flex-start;
  }

  .team-leader-workbench__personnel-dialog-error-text {
    white-space: normal;
  }
}
</style>
