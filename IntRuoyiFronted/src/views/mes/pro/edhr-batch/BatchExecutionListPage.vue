<template>
  <ContentWrap class="edhr-record-viewport">
    <div class="edhr-batch-page">
      <UnifiedListTemplate
        single-line-toolbar
        class="edhr-batch-page__list-template"
        table-key="mes.pro.edhrBatch.execution.main"
        :query-model="queryParams"
        :filter-definitions="edhrBatchQuickFilterDefinitions"
        :show-quick-filter-label="false"
        :quick-filter-state="edhrBatchQuickFilter.state"
        :selected-filter-definition="edhrBatchQuickFilter.selectedDefinition.value"
        :operator-options="edhrBatchQuickFilter.operatorOptions.value"
        :columns="edhrBatchExecutionColumns"
        :column-saving="edhrBatchExecutionColumnSaving"
        :show-column-settings="false"
        :show-column-reset="false"
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @update:quick-filter-state="edhrBatchQuickFilter.updateState"
        @quick-filter-query="edhrBatchQuickFilter.applyQuickFilter"
        @column-change="saveEdhrBatchExecutionColumnConfig"
        @column-reset="resetEdhrBatchExecutionColumnConfig"
        @pagination="getList"
        server-filter
        :server-filter-query="getList"
        :column-filter-definitions="listColumnFilterDefinitions0"
      >
        <template #actions>
          <UserTableColumnSettings
            class="edhr-batch-page__column-settings"
            :columns="edhrBatchExecutionColumns"
            :saving="edhrBatchExecutionColumnSaving"
            :show-reset="false"
            @change="saveEdhrBatchExecutionColumnConfig"
            @reset="resetEdhrBatchExecutionColumnConfig"
          />
        </template>

        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
          <el-alert
            v-if="loadError"
            :title="loadError"
            type="error"
            :closable="false"
            show-icon
            class="edhr-batch-page__list-alert"
          />
          <el-table
            height="100%"
            v-loading="loading"
            data-user-table-column-explicit
            data-user-table-key="mes.pro.edhrBatch.execution.main"
            :data="resolveRows(list)"
            row-key="id"
            :row-class-name="({ row }) => row.marketReleaseAccess?.writable === false ? 'market-release-readonly-row' : ''"
            stripe
            border
            :show-overflow-tooltip="true"
            @header-dragend="handleEdhrBatchExecutionHeaderDragend"
            @sort-change="handleTemplateSortChange"
          >
            <el-table-column
              v-if="isEdhrBatchExecutionColumnVisible('batchExecutionCode')"
              label="批次执行编码"
              prop="batchExecutionCode"
              :min-width="getEdhrBatchExecutionColumnMinWidthString('batchExecutionCode', 190)"
              v-bind="sortColumnAttrs('batchExecutionCode')"
            >
              <template #default="{ row }">
                <el-button v-if="!row.releaseRehearsal && canOpenBusinessLink(router, { path: '/mes/pro/feedback/edhr-batch-execution/detail' }, 'mes:pro-edhr-batch-execution:query')" link type="primary" :disabled="row.marketReleaseAccess?.writable === false" @click="openDetail(row)">{{ row.batchExecutionCode || row.id }}</el-button><span v-else>{{ row.batchExecutionCode || row.id }}</span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isEdhrBatchExecutionColumnVisible('workOrderCode')"
              label="工单"
              prop="workOrderCode"
              :min-width="getEdhrBatchExecutionColumnMinWidthString('workOrderCode', 150)"
              v-bind="sortColumnAttrs('workOrderCode')"
            >
              <template #default="{ row }">
                <el-button v-if="!row.releaseRehearsal && row.workOrderCode && canOpenBusinessLink(router, { path: '/mes/pro/feedback/edhr-batch-execution/detail' }, 'mes:pro-edhr-batch-execution:query')" link type="primary" :disabled="row.marketReleaseAccess?.writable === false" @click="openDetail(row)">
                  {{ row.workOrderCode }}
                </el-button>
                <span v-else>{{ row.workOrderCode || '--' }}</span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isEdhrBatchExecutionColumnVisible('product')"
              label="产品"
              prop="product"
              :min-width="getEdhrBatchExecutionColumnMinWidthString('product', 170)"
              v-bind="sortColumnAttrs('product')"
            >
              <template #default="{ row }"><span v-if="row.productName">{{ row.productName }}</span><ProductCodeLink v-else :code="row.productCode" empty-text="--" /></template>
            </el-table-column>
            <el-table-column
              v-if="isEdhrBatchExecutionColumnVisible('route')"
              label="路线"
              prop="route"
              :min-width="getEdhrBatchExecutionColumnMinWidthString('route', 170)"
              v-bind="sortColumnAttrs('route')"
            >
              <template #default="{ row }">
                <el-button v-if="!row.releaseRehearsal && (row.routeName || row.routeCode) && canOpenBusinessLink(router, { path: '/mes/pro/feedback/edhr-batch-execution/detail' }, 'mes:pro-edhr-batch-execution:query')" link type="primary" :disabled="row.marketReleaseAccess?.writable === false" @click="openDetail(row)">
                  {{ row.routeName || row.routeCode }}
                </el-button>
                <span v-else>{{ row.routeName || row.routeCode || '--' }}</span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isEdhrBatchExecutionColumnVisible('status')"
              label="状态"
              prop="status"
              :width="getEdhrBatchExecutionColumnWidthString('status', 110)"
              align="center"
              v-bind="sortColumnAttrs('status')"
            >
              <template #default="{ row }">
                <div class="edhr-batch-page__stage-cell">
                  <el-tag :type="resolveBatchStatusType(row.status)">{{ resolveBatchStatusLabel(row.status) }}</el-tag>
                  <el-tag v-if="isPendingVoidBatch(row)" type="warning">作废申请中</el-tag>
                  <div class="edhr-batch-page__muted">{{ row.mainStageLabel || resolveBatchMainStageLabel(row) }}</div>
                </div>
              </template>
            </el-table-column>
            <el-table-column v-if="isEdhrBatchExecutionColumnVisible('blockedCount')" label="阻塞数" prop="blockedCount" :width="getEdhrBatchExecutionColumnWidthString('blockedCount', 90)" align="center" v-bind="sortColumnAttrs('blockedCount')" />
            <el-table-column v-if="isEdhrBatchExecutionColumnVisible('updateTime')" label="最后更新时间" prop="updateTime" :width="getEdhrBatchExecutionColumnWidthString('updateTime', 180)" :formatter="edhrDateTimeFormatter" v-bind="sortColumnAttrs('updateTime')" />
            <el-table-column v-if="isEdhrBatchExecutionColumnVisible('operation')" label="操作" prop="operation" :width="getEdhrBatchExecutionColumnWidthString('operation', 240)" fixed="right">
              <template #default="{ row }">
                <div class="edhr-batch-page__operation-grid">
                  <fieldset class="market-release-actions" :disabled="row.marketReleaseAccess?.writable === false && !uploadOnly">
                  <div v-if="row.releaseRehearsal" class="edhr-batch-page__actions">
                    <el-button
                      v-hasPermi="['mes:pro-edhr-release:approve']"
                      link
                      type="primary"
                      data-edhr-batch-action="release"
                      :disabled="!!row.releaseRehearsal.marketSignatureId"
                      @click="openReleaseDialog(row)"
                    >
                      放行
                    </el-button>
                  </div>
                  <div v-else-if="uploadOnly" class="edhr-batch-page__actions">
                    <el-button link type="primary" data-edhr-batch-action="upload"
                      v-hasPermi="['mes:pro-edhr-batch-execution:upload']"
                      @click="openActiveOrderOtherUploadTab(row)">上传</el-button>
                  </div>
                  <div
                    v-else-if="resolveBatchVoidOperationState(row) === 'pending-withdrawable'"
                    class="edhr-batch-page__actions"
                  >
                    <el-button
                      link
                      type="primary"
                      data-edhr-batch-active-order-detail
                      @click="openActiveOrderDetail(row)"
                    >
                      详情
                    </el-button>
                    <el-button
                      v-hasPermi="['mes:pro-edhr-change:void']"
                      link
                      type="warning"
                      @click="handleWithdrawVoidRequest(row)"
                    >
                      撤回作废申请
                    </el-button>
                  </div>
                  <div
                    v-else-if="resolveBatchVoidOperationState(row) === 'pending-readonly'"
                    class="edhr-batch-page__actions"
                  >
                    <el-button
                      link
                      type="primary"
                      data-edhr-batch-active-order-detail
                      @click="openActiveOrderDetail(row)"
                    >
                      详情
                    </el-button>
                    <span class="edhr-batch-page__muted">作废申请中</span>
                  </div>
                  <div
                    v-else-if="resolveBatchVoidOperationState(row) === 'voided'"
                    class="edhr-batch-page__actions"
                  >
                    <el-button
                      link
                      type="primary"
                      data-edhr-batch-active-order-detail
                      @click="openActiveOrderDetail(row)"
                    >
                      详情
                    </el-button>
                  </div>
                  <div
                    v-else-if="resolveBatchVoidOperationState(row) === 'release-locked'"
                    class="edhr-batch-page__actions"
                  >
                    <el-button
                      link
                      type="primary"
                      data-edhr-batch-active-order-detail
                      @click="openActiveOrderDetail(row)"
                    >
                      详情
                    </el-button>
                    <el-button
                      v-hasPermi="['mes:pro-production-release:pqc-reject', 'mes:pro-edhr-release:approve']"
                      link
                      type="warning"
                      data-edhr-batch-action="reject"
                      @click="handleRejectClick(row)"
                    >
                      不合格
                    </el-button>
                    <el-button
                      v-hasPermi="[
                        'mes:pro-process-pool-team-leader:maintain',
                        'mes:pro-production-release:pqc-approve',
                        'mes:pro-edhr-batch-execution:upload'
                      ]"
                      link
                      type="primary"
                      data-edhr-batch-action="upload"
                      @click="openActiveOrderOtherUploadTab(row)"
                    >
                      上传
                    </el-button>
                    <el-button
                      v-hasPermi="['mes:pro-edhr-release:approve']"
                      link
                      type="primary"
                      data-edhr-batch-action="release"
                      @click="openReleaseDialog(row)"
                    >
                      放行
                    </el-button>
                  </div>
                  <div v-else class="edhr-batch-page__actions">
                    <el-button
                      link
                      type="primary"
                      data-edhr-batch-active-order-detail
                      @click="openActiveOrderDetail(row)"
                    >
                      详情
                    </el-button>
                    <el-button
                      v-hasPermi="['mes:pro-production-release:pqc-reject', 'mes:pro-edhr-release:approve']"
                      link
                      type="warning"
                      data-edhr-batch-action="reject"
                      @click="handleRejectClick(row)"
                    >
                      不合格
                    </el-button>
                    <el-button
                      v-hasPermi="[
                        'mes:pro-process-pool-team-leader:maintain',
                        'mes:pro-production-release:pqc-approve',
                        'mes:pro-edhr-batch-execution:upload'
                      ]"
                      link
                      type="primary"
                      data-edhr-batch-action="upload"
                      @click="openActiveOrderOtherUploadTab(row)"
                    >
                      上传
                    </el-button>
                    <el-button
                      v-hasPermi="['mes:pro-edhr-release:approve']"
                      link
                      type="primary"
                      data-edhr-batch-action="release"
                      @click="openReleaseDialog(row)"
                    >
                      放行
                    </el-button>
                  </div>
                  </fieldset>
                </div>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty :description="loadError ? '加载失败，请查看错误提示' : '当前筛选条件和可见范围内暂无待处理批记录；已上市放行及追溯记录请在历史追溯中查看。'" />
            </template>
          </el-table>
        </template>
      </UnifiedListTemplate>
    </div>

    <ElectronicSignatureDialog class="edhr-detail-surface" title="上市放行确认" v-model="releaseDialogVisible" width="560px" :fullscreen="false" :before-close="beforeMarketReleaseDialogClose"
      v-model:credential="releaseForm.password"
      :signature="releaseFields"
      :confirm-action="submitRelease"
      :loading="releaseLoading"
      :blocked="releaseNegativeBusy || releaseNegativeUncertain || releaseContextLoading || !releaseTarget || releaseResultUncertain || !!releaseAccessError"
      :signing="!!releaseTarget && !releaseContextLoading && !(releaseCompletedReadOnly && releaseContext)"
      :context-key="marketRehearsal?.productionSignatureId || releasePreview?.prepareId"
    >
      <template #header><div class="edhr-detail-heading"><h2>上市放行确认</h2></div></template>
      <dl v-if="releaseTarget" class="edhr-detail-summary" aria-label="上市放行对象">
        <div><dt>订单号</dt><dd>{{ releaseTarget.workOrderCode }}</dd></div>
        <div><dt>批次号</dt><dd>{{ releaseTarget.batchCode }}</dd></div>
      </dl>
      <el-alert v-if="releaseNegativeUncertain" title="负向决定结果尚未核验，请刷新正式待办核对，勿重复签署。" type="warning" :closable="false" />
      <MarketReleaseNegativeDecision
        v-if="releaseContext && !releaseLoading && !releaseResultUncertain && !releaseCompletedReadOnly"
        :active="releaseDialogVisible"
        :scope-uncertain="releaseNegativeUncertain"
        :release-transaction-id="releaseContext.releaseTransactionId"
        :batch-execution-id="releaseContext.batchExecutionId"
        :work-task-id="releaseContext.releaseApprovalWorkTaskId"
        :expected-version="releaseContext.version"
        :pending="releaseContext.releaseStatus === 'PENDING_APPROVAL'"
        @busy="releaseNegativeBusy = $event"
        @uncertain="releaseNegativeUncertainScopes.add($event)"
        @verified="releaseNegativeUncertainScopes.delete($event)"
        @changed="(status) => { if (status) message.success(`已核对正式状态：${status}`); releaseDialogVisible = false; getList() }"
      />
      <el-alert
        v-if="releaseTransactionMissing"
        title="正式上市放行事务尚未生成。"
        :description="
          selectedReleaseBatch?.activeOrderId
            ? '让步处置只关闭不合格评审，不会生成正式放行事务。请在“PQC生产放行”的“待放行”列表中完成该工单的正式放行签字；事务生成后再返回本页。'
            : '请先在批次详情页完成放行预检及正式前置审批，生成事务后再返回本页。'
        "
        type="warning"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <el-alert
        v-if="releaseAccessError || releaseError"
        :title="releaseAccessError || releaseError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <el-button
        v-if="releaseTransactionMissing && selectedReleaseBatch?.activeOrderId && selectedReleaseBatch?.workOrderCode"
        link
        type="primary"
        data-edhr-batch-action="pqc-release-prerequisite"
        @click="openPqcReleasePending"
      >
        查看对应 PQC 待放行申请
      </el-button>
      <el-alert
        v-if="releaseContextLoading"
        title="正在加载该批次的放行事务..."
        type="info"
        :closable="false"
        show-icon
        class="mt-12px"
      />
      <template v-else-if="releaseCompletedReadOnly && releaseContext">
        <el-alert
          title="该正式任务已完成上市放行。"
          description="当前为已完成信息，无需重复签批。"
          type="success"
          :closable="false"
          show-icon
          class="mt-12px"
        />
        <div class="mt-12px">
          <section class="edhr-detail-section">
            <h3>放行结果</h3>
            <dl class="edhr-detail-fields">
              <div>
                <dt>正式放行事务</dt>
                <dd>
                  {{ releaseContext.releaseCode || releaseContext.releaseTransactionId }}
                </dd>
              </div>
              <div v-if="releaseContext.approvedAt">
                <dt>完成时间</dt>
                <dd>
                  {{ formatEdhrDateTime(releaseContext.approvedAt) }}
                </dd>
              </div>
              <div v-if="releaseContext.approvalOpinion">
                <dt>放行意见</dt>
                <dd>
                  {{ releaseContext.approvalOpinion }}
                </dd>
              </div>
              <template v-if="confirmedMarketReceipt">
                <div><dt>电子签名</dt><dd>
                  <SignatureTimeLink show-signer :signer="confirmedMarketReceipt.signerName" :signature-id="confirmedMarketReceipt.signatureId"
                    :signed-at="confirmedMarketReceipt.signedAt" :completed-at="confirmedMarketReceipt.completedAt" />
                </dd></div>
              </template>
            </dl>
          </section>
        </div>
      </template>
      <el-form
        v-else-if="releaseTarget"
        :key="marketRehearsal?.productionSignatureId || releasePreview?.prepareId"
        label-width="120px"
        class="mt-12px"
      >
        <el-form-item label="放行意见">
          <el-input v-model="releaseForm.reason" type="textarea" :rows="3" maxlength="4000" placeholder="请输入放行意见" />
        </el-form-item>
      </el-form>
      <template #footer="{ confirm }">
        <el-button :disabled="releaseLoading || releaseNegativeBusy" @click="releaseDialogVisible = false">取 消</el-button>
        <MarketReleaseReceipt
          v-if="releaseResultUncertain && releaseContext?.releaseTransactionId"
          :release-transaction-id="releaseContext.releaseTransactionId"
          :idempotency-key="releaseForm.idempotencyKey"
          :source-task-id="String(releaseContext.releaseApprovalWorkTaskId)"
          :prepare-id="uncertainPrepareId"
          @confirmed="confirmMarketReceipt"
          @retryable="allowVerifiedMarketReleaseRetry"
        />
        <el-button
          v-if="releaseCompletedReadOnly"
          type="primary"
          data-edhr-batch-action="completed-release-history"
          @click="openCompletedReleaseHistory"
        >
          查看历史批记录
        </el-button>
        <el-button
          v-else-if="marketRehearsal || releaseContext?.releaseTransactionId"
          type="primary"
          :loading="releaseLoading"
          :disabled="releaseNegativeBusy || releaseNegativeUncertain || releaseContextLoading || !releaseTarget || releaseResultUncertain || !!releaseAccessError"
          @click="confirm"
        >
          {{ marketRehearsal ? '确认流程签名' : '确认上市放行' }}
        </el-button>
      </template>
    </ElectronicSignatureDialog>

    <ElectronicSignatureDialog class="edhr-detail-surface" title="发起不合格评审" v-model="rejectDialogVisible" width="760px" :fullscreen="false"
      v-model:credential="rejectForm.signaturePassword"
      :signature="rejectFields"
      :confirm-action="submitRejectBatchExecution"
      :loading="rejectLoading"
    >
      <template #header><div class="edhr-detail-heading"><h2>发起不合格评审</h2><p>核对批次信息并填写不合格原因</p></div></template>
      <el-alert
        title="提交后将冻结该批次及对应工单，暂停相关生产、检验和放行，并交由所选 QA 责任人评审。后续由 QA 决定让步放行、返工或作废。"
        type="warning"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <el-alert
        v-if="rejectError"
        :title="rejectError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <div v-if="selectedRejectBatch">
        <dl class="edhr-detail-summary">
          <div>
            <dt>批次执行编码</dt>
            <dd>
              {{ selectedRejectBatch.batchExecutionCode || selectedRejectBatch.id }}
            </dd>
          </div>
          <div>
            <dt>当前状态</dt>
            <dd>
              {{ resolveBatchStatusLabel(selectedRejectBatch.status) }}
            </dd>
          </div>
        </dl>
        <section class="edhr-detail-section">
          <h3>批次信息</h3>
          <dl class="edhr-detail-fields">
            <div>
              <dt>工单号</dt>
              <dd>
                <WorkOrderCodeLink :code="selectedRejectBatch.workOrderCode" :work-order-id="selectedRejectBatch.workOrderId" />
              </dd>
            </div>
            <div>
              <dt>批次号</dt>
              <dd>
                {{ selectedRejectBatch.batchCode || "--" }}
              </dd>
            </div>
          </dl>
        </section>
      </div>
      <el-form label-width="120px" class="mt-12px">
        <el-form-item label="QA评审责任人" required><QaReviewerSelect v-model="rejectForm.qaReviewerUserId" placeholder="请选择具备QA处置权限的责任人" /></el-form-item>
        <el-form-item label="不合格原因" required>
          <el-input
            v-model="rejectForm.nonconformanceReason"
            type="textarea"
            :rows="3"
            placeholder="请输入发起不合格评审的原因"
          />
        </el-form-item>
      </el-form>
      <template #footer="{ confirm, pending }">
        <el-button :disabled="pending" @click="rejectDialogVisible = false">取 消</el-button>
        <el-button type="danger" :loading="rejectLoading" @click="confirm">
          确认发起并冻结
        </el-button>
      </template>
    </ElectronicSignatureDialog>

    <ElectronicSignatureDialog class="edhr-detail-surface" title="作废批次执行" v-model="voidDialogVisible" width="760px" :fullscreen="false"
      v-model:credential="voidForm.password"
      :signature="voidFields"
      :confirm-action="submitVoidBatchExecution"
      :loading="voidLoading"
    >
      <template #header><div class="edhr-detail-heading"><h2>作废批次执行</h2><p>核对批次信息并提交作废申请</p></div></template>
      <el-alert
        v-if="voidError"
        :title="voidError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <div v-if="selectedVoidBatch" class="edhr-batch-page__void-summary">
        <dl class="edhr-detail-summary">
          <div>
            <dt>批次执行编码</dt>
            <dd>
              {{ selectedVoidBatchCode }}
            </dd>
          </div>
          <div>
            <dt>当前状态</dt>
            <dd>
              {{ resolveBatchStatusLabel(selectedVoidBatch.status) }}
            </dd>
          </div>
        </dl>
        <section class="edhr-detail-section">
          <h3>批次信息</h3>
          <dl class="edhr-detail-fields">
            <div>
              <dt>工单号</dt>
              <dd>
                <WorkOrderCodeLink :code="selectedVoidWorkOrderCode" :work-order-id="selectedVoidBatch.workOrderId" />
              </dd>
            </div>
            <div>
              <dt>批次号</dt>
              <dd>
                {{ selectedVoidBatch.batchCode || "--" }}
              </dd>
            </div>
          </dl>
        </section>
      </div>
      <el-form label-width="104px" class="edhr-batch-page__void-form">
        <el-form-item label="原因分类" required>
          <el-select v-model="voidForm.reasonCategory" placeholder="请选择作废原因分类" style="width: 100%">
            <el-option label="订单取消" value="ORDER_CANCELLED" />
            <el-option label="数据错误" value="DATA_ERROR" />
            <el-option label="流程偏差" value="PROCESS_DEVIATION" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="原因说明" required>
          <el-input v-model="voidForm.reasonText" type="textarea" :rows="3" placeholder="请填写作废原因" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="voidForm.comment" type="textarea" :rows="2" placeholder="可填写补充说明" />
        </el-form-item>
        <el-form-item
          v-for="task in voidStartUserSelectTasks"
          :key="task.id"
          :label="`${task.name}审批人`"
        >
          <UserSelectV2
            v-model="voidStartUserSelectAssignees[task.id]"
            multiple
            :placeholder="`请选择${task.name}审批人`"
          />
        </el-form-item>
      </el-form>
      <template #footer="{ confirm, pending }">
        <el-button :disabled="pending" @click="voidDialogVisible = false">取 消</el-button>
        <el-button type="danger" :loading="voidLoading" @click="confirm">提交作废流程</el-button>
      </template>
    </ElectronicSignatureDialog>

    <Dialog title="eDHR 演练预检" v-model="readinessDialogVisible" width="980px">
      <el-alert
        v-if="readinessError"
        :title="readinessError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <el-form :inline="true" :model="readinessForm" class="edhr-batch-page__readiness-form">
        <el-form-item label="路线ID" required>
          <el-input v-model="readinessForm.routeId" placeholder="如 900022" class="!w-130px" />
        </el-form-item>
        <el-form-item label="执行人" required>
          <el-select
            v-model="readinessForm.executorUserId"
            :filterable="true"
            clearable
            :loading="readinessUserLoading"
            placeholder="选择执行人"
            class="!w-190px"
          >
            <el-option
              v-for="user in readinessUserOptions"
              :key="user.id"
              :label="resolveReadinessUserLabel(user)"
              :value="String(user.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="审批人" required>
          <el-select
            v-model="readinessForm.approverUserId"
            :filterable="true"
            clearable
            :loading="readinessUserLoading"
            placeholder="选择审批人"
            class="!w-190px"
          >
            <el-option
              v-for="user in readinessUserOptions"
              :key="user.id"
              :label="resolveReadinessUserLabel(user)"
              :value="String(user.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="归档员" required>
          <el-select
            v-model="readinessForm.archiverUserId"
            :filterable="true"
            clearable
            :loading="readinessUserLoading"
            placeholder="选择归档员"
            class="!w-190px"
          >
            <el-option
              v-for="user in readinessUserOptions"
              :key="user.id"
              :label="resolveReadinessUserLabel(user)"
              :value="String(user.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="readinessLoading" @click="submitReadinessCheck">
            开始预检
          </el-button>
        </el-form-item>
      </el-form>

      <div v-if="readinessResult" class="edhr-batch-page__readiness-summary">
        <div class="edhr-batch-page__readiness-status">
          <span class="edhr-batch-page__readiness-label">预检状态</span>
          <el-tag :type="readinessResult.overallStatus === 'PASS' ? 'success' : 'danger'">
            {{ readinessResult.overallStatus || '--' }}
          </el-tag>
        </div>
        <div class="edhr-batch-page__readiness-counts">
          <span>通过 {{ readinessPassCount }}</span>
          <span>阻塞 {{ readinessBlockerCount }}</span>
        </div>
      </div>

      <el-table
        v-if="readinessResult"
        :data="readinessResult.items || []"
        class="edhr-batch-page__readiness-table"
        empty-text="暂无预检项"
        :show-overflow-tooltip="true"
      >
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PASS' ? 'success' : 'danger'">{{ row.status || '--' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="代码" prop="code" min-width="210" />
        <el-table-column label="责任" width="110">
          <template #default="{ row }">{{ resolveReadinessRoleLabel(row.roleKey) }}</template>
        </el-table-column>
        <el-table-column label="对象" prop="subjectId" width="120" />
        <el-table-column label="业务动作" min-width="210">
          <template #default="{ row }">
            <div class="edhr-batch-page__business-action">
              <el-tag size="small" type="warning">{{ resolveReadinessBusinessGroup(row) }}</el-tag>
              <span>{{ resolveReadinessBusinessAction(row) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="说明" prop="message" min-width="260" />
        <el-table-column label="下一步" min-width="320">
          <template #default="{ row }">
            <div class="edhr-batch-page__next-step">
              <div>{{ resolveReadinessBusinessNextStep(row) }}</div>
              <div v-if="row.suggestion" class="edhr-batch-page__next-step-detail">
                {{ row.suggestion }}
              </div>
            </div>
          </template>
        </el-table-column>
      </el-table>


      <template #footer>
        <el-button @click="readinessDialogVisible = false">关 闭</el-button>
      </template>
    </Dialog>

    <Dialog class="edhr-detail-surface" title="批次最终归档" v-model="archiveDialogVisible" width="760px" :fullscreen="false">
      <template #title><div class="edhr-detail-heading"><h2>批次最终归档</h2><p>查看归档文件、生成时间与校验信息</p></div></template>
      <el-alert
        v-if="archiveError"
        :title="archiveError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <div v-if="archivePreview">
        <dl class="edhr-detail-summary">
          <div>
            <dt>归档版本</dt>
            <dd>V{{ archivePreview.archiveVersion || "--" }}</dd>
          </div>
          <div>
            <dt>归档状态</dt>
            <dd>{{ archivePreview.archiveStatus || "--" }}</dd>
          </div>
          <div>
            <dt>生成时间</dt>
            <dd>{{ formatEdhrDateTime(archivePreview.generatedAt) }}</dd>
          </div>
        </dl>
        <section class="edhr-detail-section">
          <h3>归档文件</h3>
          <dl class="edhr-detail-fields edhr-detail-fields--soft">
            <div>
              <dt>归档类型</dt>
              <dd>{{ archivePreview.artifactType || "--" }}</dd>
            </div>
            <div>
              <dt>文件名</dt>
              <dd>{{ archivePreview.fileName || "--" }}</dd>
            </div>
            <div>
              <dt>文件大小</dt>
              <dd>{{ archivePreview.fileSize || "--" }}</dd>
            </div>
          </dl>
        </section>
        <details class="edhr-detail-proof">
          <summary>文件校验<span>展开查看</span></summary>
          <dl class="edhr-detail-fields">
            <div>
              <dt>哈希</dt>
              <dd>{{ archivePreview.contentHash || "--" }}</dd>
            </div>
          </dl>
        </details>
      </div>
      <template #footer>
        <el-button @click="archiveDialogVisible = false">关 闭</el-button>
      </template>
    </Dialog>

    <Dialog title="批次流程追踪" v-model="batchFlowTraceDialogVisible" width="820px">
      <el-alert
        v-if="batchFlowTraceError"
        :title="batchFlowTraceError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <div v-loading="batchFlowTraceLoading" class="edhr-batch-page__trace-panel">
        <div class="edhr-batch-page__trace-title">
          {{ selectedTraceBatch?.batchExecutionCode || selectedTraceBatch?.batchCode || '当前批次' }}
        </div>
        <el-timeline>
          <el-timeline-item
            v-for="item in batchFlowTraceItems"
            :key="item.key"
            :type="item.type"
            :timestamp="item.time"
          >
            <div class="edhr-batch-page__trace-item">
              <strong>{{ item.label }}</strong>
              <SignatureTimeLink v-if="item.signature" :signature-id="item.signature.signatureId"
                :signer="item.signature.actorName" :signed-at="item.signature.signedAt"
                :completed-at="item.signature.businessOccurredAt ?? item.signature.signedAt" />
              <span>{{ item.description }}</span>
            </div>
          </el-timeline-item>
        </el-timeline>
      </div>
    </Dialog>

    <Dialog title="批次操作轨迹 / 历史记录" v-model="operationHistoryDialogVisible" width="980px">
      <el-alert
        v-if="batchFlowTraceError"
        :title="batchFlowTraceError"
        type="error"
        :closable="false"
        show-icon
        class="edhr-batch-page__dialog-alert"
      />
      <el-table
        v-loading="batchFlowTraceLoading"
        :data="operationHistoryRows"
        empty-text="暂无操作轨迹"
        :show-overflow-tooltip="true"
      >
        <el-table-column label="类型" prop="type" width="120" />
        <el-table-column label="对象" prop="subject" min-width="180" />
        <el-table-column label="状态/动作" prop="action" min-width="180" />
        <el-table-column label="实际完成时间 / 发生时间" width="205">
          <template #default="{ row }">
            <SignatureTimeLink v-if="row.signature" v-bind="row.signature" />
            <span v-else>{{ row.time }}</span>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="260">
          <template #default="{ row }">
            <span>{{ row.description }}</span>
            <details v-if="row.checksum"><summary>查看完整性校验码</summary><span style="overflow-wrap: anywhere">{{ row.checksum }}</span></details>
          </template>
        </el-table-column>
      </el-table>
    </Dialog>

    <Dialog title="批次追溯" v-model="traceActionDialogVisible" width="680px">
      <div class="edhr-batch-page__trace-action-head">
        <div class="edhr-batch-page__trace-title">
          {{ selectedTraceBatch?.batchExecutionCode || selectedTraceBatch?.batchCode || '当前批次' }}
        </div>
      </div>
      <div class="edhr-batch-page__trace-actions">
        <el-button type="primary" plain @click="selectedTraceBatch && openFlowTraceDialog(selectedTraceBatch)">
          流程追踪
        </el-button>
        <el-button type="primary" plain @click="selectedTraceBatch && openOperationHistoryDialog(selectedTraceBatch)">
          操作轨迹
        </el-button>
        <el-button type="primary" plain @click="selectedTraceBatch && handleViewArchive(selectedTraceBatch)">
          查看归档
        </el-button>
      </div>
    </Dialog>

  </ContentWrap>
</template>

<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { toChineseErrorMessage } from '@/utils/errorMessage'

import { canOpenBusinessLink } from '@/utils/businessLinkAccess'
import { createSecureUuid } from '@/utils/uuid'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { currentMarketRehearsal, signRehearsal, type RehearsalItem } from '@/api/mes/pro/productionRelease/rehearsal'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import {useWorkflowInteractionLog} from '@/views/mes/pro/processpool/workflowInteractionLog'
const workflowLog=useWorkflowInteractionLog('MARKET_RELEASE')
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import '@/views/mes/pro/edhr/shared/detail-surface.scss'
import '@/views/mes/pro/edhr-batch/record-viewport.css'
import {
  EDHR_BATCH_STATUS_ARCHIVED,
  EDHR_BATCH_STATUS_CLOSED,
  EDHR_BATCH_STATUS_CREATED,
  EDHR_BATCH_STATUS_FROZEN,
  EDHR_BATCH_STATUS_IN_PROGRESS,
  EDHR_BATCH_STATUS_READY_TO_CLOSE,
  EDHR_BATCH_STATUS_REWORK_REQUIRED,
  EDHR_BATCH_STATUS_REJECTED,
  EDHR_BATCH_STATUS_VOIDED,
  getEdhrRehearsalReadiness,
  getEdhrBatchReviewTimeline,
  getLatestEdhrBatchArchive,
  getEdhrBatchExecution,
  getEdhrBatchExecutionPage,
  type EdhrBatchExecutionArchiveRespVO,
  type EdhrBatchExecutionRespVO,
  type EdhrBatchReviewTimelineRespVO,
  type EdhrRehearsalReadinessItem,
  type EdhrRehearsalReadinessResult
} from '@/api/mes/pro/edhr/batchExecution'
import { getApprovalReviewPreview, reviewApprovalTask, type ApprovalReviewPreview, type ApprovalDecisionReceipt } from '@/api/approval-center'
import MarketReleaseReceipt from './components/MarketReleaseReceipt.vue'
import MarketReleaseNegativeDecision from '@/views/mes/pro/production-release/components/MarketReleaseNegativeDecision.vue'
import { getMarketReleaseAccess } from '@/api/mes/pro/edhr/marketReleaseHandover'
import {
  getEdhrRelease,
  getEdhrReleasePage,
  type EdhrReleasePageReqVO,
  type EdhrReleaseRowVO
} from '@/api/mes/pro/edhr/release'
import { rejectEdhrBatchExecutionToNonconformanceReview } from '@/api/mes/pro/edhr/nonconformanceReview'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard } from '@/store/modules/approvalCenterInvalidationState'
const approvalInvalidation = useApprovalCenterInvalidationStore()
import * as UserApi from '@/api/system/user'

import * as ProcessInstanceApi from '@/api/bpm/processInstance'
import { requestVoidBatchExecution } from '@/api/mes/pro/edhr/change'

import UserSelectV2 from '@/views/system/user/components/UserSelectV2.vue'
import QaReviewerSelect from '@/views/mes/pro/edhr-nonconformance/QaReviewerSelect.vue'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import UserTableColumnSettings from '@/components/UserTableColumnSettings/index.vue'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'

import { useUserStore } from '@/store/modules/user'
import { edhrDateTimeFormatter, formatEdhrDateTime } from '@/views/mes/pro/edhr/shared/dateTime'
const releaseFields = createSignature()
const rejectFields = createSignature()
const voidFields = createSignature()

defineOptions({ name: 'MesProEdhrBatchExecutionListPage' })

const router = useRouter()
const route = useRoute()
const message = useMessage()
const userStore = useUserStore()
const uploadOnly = computed(() => userStore.roles.some(role => /^BATCH_ATTACHMENT_(INCOMING_INSPECTION_REPORT|STERILIZATION_REPORT|FINISHED_PRODUCT_INSPECTION_REPORT|FINISHED_PRODUCT_INSPECTION_RECORD)_UPLOAD_1$/.test(role)) &&
  !['*:*:*', 'mes:pro-process-pool-team-leader:maintain', 'mes:pro-production-release:pqc-approve',
    'mes:pro-production-release:pqc-reject', 'mes:pro-edhr-release:approve', 'mes:pro-edhr-change:void']
    .some(permission => userStore.permissions.has(permission)))
const GOLDEN_FINGER_PERMISSION = 'mes:pro-batch-record-execution:golden-finger'
const hasGoldenFingerPermission = computed(() => userStore.permissions.has(GOLDEN_FINGER_PERMISSION))
const hasGoldenFingerActionBypass = computed(() => hasGoldenFingerPermission.value)
const EDHR_BATCH_EXECUTION_TRACE_ONLY_STATUSES = [
  EDHR_BATCH_STATUS_ARCHIVED,
  EDHR_BATCH_STATUS_REJECTED
] as const
type BatchVoidOperationState =
  | 'normal'
  | 'pending-withdrawable'
  | 'pending-readonly'
  | 'voided'
  | 'release-locked'
const edhrBatchExecutionDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'batchExecutionCode', label: '批次执行编码', minWidth: 190 },
  { key: 'workOrderCode', label: '工单', minWidth: 150 },
  { key: 'product', label: '产品', minWidth: 170 },
  { key: 'route', label: '路线', minWidth: 170 },
  { key: 'status', label: '状态', width: 110 },
  { key: 'blockedCount', label: '阻塞数', width: 90 },
  { key: 'updateTime', label: '最后更新时间', width: 180 },
  { key: 'operation', label: '操作', width: 180, hideable: false, business: false }
]
const {
  columns: edhrBatchExecutionColumns,
  saving: edhrBatchExecutionColumnSaving,
  isColumnVisible: isEdhrBatchExecutionColumnVisible,
  getColumnWidthString: getEdhrBatchExecutionColumnWidthString,
  getColumnMinWidthString: getEdhrBatchExecutionColumnMinWidthString,
  handleHeaderDragend: handleEdhrBatchExecutionHeaderDragend,
  saveConfig: saveEdhrBatchExecutionColumnConfig,
  resetConfig: resetEdhrBatchExecutionColumnConfig
} = useUserTableColumns('mes.pro.edhrBatch.execution.main', edhrBatchExecutionDefaultColumns)

const loading = ref(false)
const voidLoading = ref(false)
const releaseNegativeBusy = ref(false)
const releaseNegativeUncertainScopes = reactive(new Set<string>())
const releaseNegativeUncertain = computed(() => releaseContext.value != null && releaseNegativeUncertainScopes.has(JSON.stringify([
  String(releaseContext.value.releaseTransactionId), String(releaseContext.value.releaseApprovalWorkTaskId), releaseContext.value.version
])))
const releaseLoading = ref(false)
const rejectLoading = ref(false)
const releaseContextLoading = ref(false)
const readinessLoading = ref(false)
const readinessUserLoading = ref(false)
const loadError = ref('')
const voidError = ref('')
const releaseError = ref('')
const releaseAccessError = ref('')
watch(releaseError,value=>{if(value)workflowLog.blocked()})
const rejectError = ref('')
const readinessError = ref('')
const list = ref<EdhrBatchExecutionRespVO[]>([])
const readinessUserOptions = ref<UserApi.UserVO[]>([])
const total = ref(0)
const voidDialogVisible = ref(false)
const releaseDialogVisible = ref(false)
const rejectDialogVisible = ref(false)
const readinessDialogVisible = ref(false)
const archiveDialogVisible = ref(false)
const traceActionDialogVisible = ref(false)
const batchFlowTraceDialogVisible = ref(false)
const operationHistoryDialogVisible = ref(false)
const batchFlowTraceLoading = ref(false)
const archiveError = ref('')
const batchFlowTraceError = ref('')
const archivePreview = ref<EdhrBatchExecutionArchiveRespVO>()
const selectedTraceBatch = ref<EdhrBatchExecutionRespVO>()
const selectedVoidBatch = ref<EdhrBatchExecutionRespVO>()
const selectedReleaseBatch = ref<EdhrBatchExecutionRespVO>()
const selectedRejectBatch = ref<EdhrBatchExecutionRespVO>()
const releaseContext = ref<EdhrReleaseRowVO>()
const releasePreview = ref<ApprovalReviewPreview & { target: MarketReleaseTarget }>()
const marketRehearsal = ref<RehearsalItem>()
const releaseTarget = computed(() => marketRehearsal.value || releasePreview.value?.target)
const releaseCompletedReadOnly = ref(false)
const releaseTransactionMissing = ref(false)
const batchFlowTraceTimeline = ref<EdhrBatchReviewTimelineRespVO>()
const readinessResult = ref<EdhrRehearsalReadinessResult>()
const queryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  batchExecutionCode: '',
  workOrderCode: '',
  batchCode: '',
  productCode: '',
  routeCode: '',
  status: undefined as number | undefined,
  createTime: undefined as string[] | undefined,
  quickFilter: undefined as any
})
const edhrBatchQuickFilterDefinitions: TableQuickFilterDefinition[] = [
  { key: 'batchExecutionCode', label: '批次执行编码', type: 'text', placeholder: '请输入批次执行编码' },
  { key: 'workOrderCode', label: '工单号', type: 'text', placeholder: '请输入工单号' },
  { key: 'batchCode', label: '批次号', type: 'text', placeholder: '请输入批次号' },
  { key: 'product', label: '产品', type: 'text', placeholder: '请输入产品编码或名称' },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: [
      { label: '已创建', value: EDHR_BATCH_STATUS_CREATED },
      { label: '执行中', value: EDHR_BATCH_STATUS_IN_PROGRESS },
      { label: '冻结中', value: EDHR_BATCH_STATUS_FROZEN },
      { label: '待关闭', value: EDHR_BATCH_STATUS_READY_TO_CLOSE },
      { label: '需返工', value: EDHR_BATCH_STATUS_REWORK_REQUIRED },
      { label: '已关闭', value: EDHR_BATCH_STATUS_CLOSED }
    ]
  },
  { key: 'createTime', label: '创建时间', type: 'dateRange' }
]
const readinessForm = reactive({
  routeId: '',
  executorUserId: '',
  approverUserId: '',
  archiverUserId: ''
})
const voidForm = reactive({
  reasonCategory: '',
  reasonText: '',
  password: '',
  comment: '',
  idempotencyKey: ''
})
const rejectForm = reactive({
  qaReviewerUserId: undefined as string | number | undefined,
  nonconformanceReason: '',
  signaturePassword: ''
})

const voidStartUserSelectTasks = ref<ProcessInstanceApi.ApprovalNodeInfo[]>([])
const voidStartUserSelectAssignees = reactive<Record<string, number[]>>({})

const resolveErrorMessage = (error: unknown, fallback: string) => {
  const responseMessage = (error as any)?.response?.data?.msg || (error as any)?.response?.data?.message
  if (typeof responseMessage === 'string' && responseMessage.trim()) return toChineseErrorMessage(responseMessage)
  if (error instanceof Error && error.message.trim()) return toChineseErrorMessage(error.message)
  return fallback
}





const requireVoidStartUserSelectAssignees = () => {
  for (const task of voidStartUserSelectTasks.value) {
    const assignees = voidStartUserSelectAssignees[task.id]
    if (!Array.isArray(assignees) || assignees.length === 0) {
      voidError.value = `请选择${task.name}审批人。`
      return false
    }
  }
  return true
}

const parseOptionalPositiveNumber = (value: string, label: string) => {
  if (!value.trim()) return undefined
  if (!/^\d+$/.test(value.trim()) || Number(value) <= 0) {
    throw new Error(`${label}必须为正整数。`)
  }
  return Number(value)
}

const parseRequiredPositiveNumber = (value: string, label: string) => {
  const parsed = parseOptionalPositiveNumber(value, label)
  if (parsed == null) throw new Error(`${label}不能为空。`)
  return parsed
}

const readinessBlockerCount = computed(
  () => readinessResult.value?.items?.filter((item) => item.status === 'BLOCKER').length || 0
)
const readinessPassCount = computed(
  () => readinessResult.value?.items?.filter((item) => item.status === 'PASS').length || 0
)
const formatTraceTime = (value?: string | number | null) => {
  return formatEdhrDateTime(value)
}

const batchFlowTraceItems = computed(() => {
  const timeline = batchFlowTraceTimeline.value
  const batch = selectedTraceBatch.value
  const executionCount = timeline?.executionReviews?.length || 0
  const approvalCount = timeline?.approvalRecords?.length || 0
  const archiveCount = timeline?.archiveVersions?.length || 0
  const latestArchive = timeline?.archiveVersions?.[0]
  const blockedTask = timeline?.taskEvents?.find((event) => event.blockerCode || event.blockerMessage)
  return [
    {
      key: 'execution',
      label: '执行',
      description: executionCount
        ? `责任人：执行任务签名人；状态：已产生 ${executionCount} 条执行/返工记录。`
        : '责任人：执行任务签名人；状态：暂无执行记录。',
      time: formatTraceTime(batch?.createTime),
      type: executionCount ? 'success' : 'info'
    },
    {
      key: 'approval',
      label: '审批',
      description: approvalCount
        ? `责任人：审批记录中的审批人；状态：已记录 ${approvalCount} 条审批动作。`
        : '责任人：审批记录中的审批人；状态：暂无审批记录。',
      signature: timeline?.approvalRecords?.[0],
      type: approvalCount ? 'success' : 'warning'
    },
    {
      key: 'close',
      label: '关闭',
      description: batch?.closedAt
        ? '责任人：关闭批次操作人；状态：批次已关闭，可进入归档阶段。'
        : `责任人：关闭批次操作人；卡点：${blockedTask?.blockerMessage || '批次尚未关闭或未返回关闭时间。'}`,
      time: formatTraceTime(batch?.closedAt),
      type: batch?.closedAt ? 'success' : 'warning'
    },
    {
      key: 'archive',
      label: '归档',
      description: archiveCount
        ? `责任人：归档待办派发人；状态：已有 ${archiveCount} 个归档版本。`
        : '责任人：归档待办派发人；状态：暂无最终归档版本。',
      time: formatTraceTime(latestArchive?.generatedAt),
      type: archiveCount ? 'success' : 'info'
    }
  ]
})

const operationHistoryRows = computed(() => {
  const timeline = batchFlowTraceTimeline.value
  return [
    ...(timeline?.batchEvents || []).map((event) => ({
      type: '批次',
      subject: event.batchExecutionCode || selectedTraceBatch.value?.batchExecutionCode || '--',
      action: resolveBatchStatusLabel(event.status),
      time: formatTraceTime(event.closedAt || event.createTime),
      description: '批次状态事件',
      checksum: event.aggregateHash
    })),
    ...(timeline?.taskEvents || []).map((event) => ({
      type: '任务',
      subject: [event.processCode, event.processName].filter(Boolean).join(' ') || `任务 ${event.taskId || '--'}`,
      action: event.batchRecordReportName || event.batchRecordReportId || '--',
      time: formatTraceTime(event.approvedAt || event.submittedAt || event.openedAt),
      description: event.blockerMessage || `工序序号 ${event.routeProcessSort || '--'}`
    })),
    ...(timeline?.signatureRecords || []).map((record) => ({
      type: '签名',
      subject: record.actorName || (record.actorId ? `用户 ${record.actorId}` : '--'),
      action: record.actionType || '--',
      signature: { signatureId: record.id, signer: record.actorName, signedAt: record.signedAt,
        completedAt: record.businessOccurredAt ?? record.signedAt },
      description: record.comment || '签名记录'
    })),
    ...(timeline?.approvalRecords || []).map((record) => ({
      type: '审批',
      subject: record.actorName || '--',
      action: record.approvalResult || record.bpmTaskName || '--',
      signature: { signatureId: record.signatureId, signer: record.actorName, signedAt: record.signedAt,
        completedAt: record.businessOccurredAt ?? record.signedAt },
      description: record.comment || '审批记录'
    })),
    ...(timeline?.archiveVersions || []).map((archive) => ({
      type: '归档',
      subject: archive.fileName || `归档 ${archive.id}`,
      action: archive.archiveStatus || archive.artifactType || '--',
      time: formatTraceTime(archive.generatedAt),
      description: '最终归档版本',
      checksum: archive.contentHash
    }))
  ]
})
const selectedVoidBatchCode = computed(() => {
  if (!selectedVoidBatch.value) return '--'
  return selectedVoidBatch.value.batchExecutionCode || selectedVoidBatch.value.id
})
const selectedVoidWorkOrderCode = computed(() => {
  if (!selectedVoidBatch.value) return '--'
  return selectedVoidBatch.value.workOrderCode || '--'
})

const loadBatchFlowTrace = async (row: EdhrBatchExecutionRespVO) => {
  batchFlowTraceLoading.value = true
  batchFlowTraceError.value = ''
  selectedTraceBatch.value = row
  batchFlowTraceTimeline.value = undefined
  try {
    if (!row.id) throw new Error('当前批次未关联批次执行记录，无法加载流程追踪。')
    batchFlowTraceTimeline.value = await getEdhrBatchReviewTimeline(row.id)
  } catch (error) {
    batchFlowTraceError.value = resolveErrorMessage(error, '批次流程追踪加载失败。')
  } finally {
    batchFlowTraceLoading.value = false
  }
}

const openFlowTraceDialog = async (row: EdhrBatchExecutionRespVO) => {
  traceActionDialogVisible.value = false
  batchFlowTraceDialogVisible.value = true
  await loadBatchFlowTrace(row)
}

const openOperationHistoryDialog = async (row: EdhrBatchExecutionRespVO) => {
  traceActionDialogVisible.value = false
  operationHistoryDialogVisible.value = true
  await loadBatchFlowTrace(row)
}

const READINESS_BUSINESS_ACTIONS: Record<string, { group: string; action: string; nextStep: string }> = {
  BPM_DEFINITION_MISSING: {
    group: '流程配置',
    action: '启用 eDHR 审批流程',
    nextStep: '请流程管理员发布并启用 mes-edhr-approval-v1，再重新预检。'
  },
  BPM_DEFINITION_INFO_MISSING: {
    group: '流程配置',
    action: '补齐流程扩展信息',
    nextStep: '请流程管理员补齐 BPM 流程定义扩展信息，确认只有一条有效记录。'
  },
  BPM_DEFINITION_INFO_MISMATCH: {
    group: '流程配置',
    action: '清理重复流程扩展信息',
    nextStep: '请流程管理员清理重复的 BPM 流程定义信息后再预检。'
  },
  BPM_START_USER_DENIED: {
    group: '流程配置',
    action: '补齐流程发起人范围',
    nextStep: '请流程管理员把执行人加入 eDHR 流程发起范围，或确认流程允许全员发起。'
  },
  BPM_NOTIFY_TEMPLATE_MISSING: {
    group: '流程配置',
    action: '补齐站内信模板',
    nextStep: '请系统管理员补齐 eDHR BPM 待办、通过、驳回、超时站内信模板。'
  },
  BPM_NOTIFY_TEMPLATE_DISABLED: {
    group: '流程配置',
    action: '启用站内信模板',
    nextStep: '请系统管理员启用 eDHR BPM 站内信模板后再演练。'
  },
  TEMPLATE_REPORT_MISSING: {
    group: '模板规则',
    action: '恢复或绑定批记录模板',
    nextStep: '请模板管理员确认路线批记录绑定和报表元数据存在。'
  },
  TEMPLATE_JSON_MISSING: {
    group: '模板规则',
    action: '恢复模板 JSON',
    nextStep: '请模板管理员恢复报表 JSON 后再预检。'
  },
  TEMPLATE_CELL_RULE_UNREVIEWED: {
    group: '模板规则',
    action: '确认填写规则',
    nextStep: '请模板管理员到批记录规则确认页面完成填写单元格规则确认。'
  },
  SIGNATURE_AUTH_MISSING: {
    group: '电子签名',
    action: '启用签名授权',
    nextStep: '请电子签名管理员为对应用户启用授权，并记录授权依据。'
  },
  MENU_PARENT_MISSING: {
    group: '权限矩阵',
    action: '补齐 eDHR 菜单入口',
    nextStep: '请权限管理员绑定 eDHR 批记录父菜单并刷新权限缓存。'
  },
  MENU_MISSING: {
    group: '权限矩阵',
    action: '补齐角色菜单权限',
    nextStep: '请权限管理员按角色模板补齐菜单权限，确认登录权限响应包含目标路由。'
  },
  PERMISSION_SCOPE_MISSING: {
    group: '权限矩阵',
    action: '绑定对象权限范围',
    nextStep: '请权限管理员为路线批记录绑定有效 permissionScopeId，并补齐对象规则。'
  },
  PERMISSION_RULE_MISSING: {
    group: '权限矩阵',
    action: '补齐对象 ALLOW 规则',
    nextStep: '请权限管理员在 eDHR 权限矩阵页面补齐 VIEW、FILL、SIGN 或 APPROVE 等 ALLOW 规则。'
  }
}

const resolveReadinessBusinessAction = (row: EdhrRehearsalReadinessItem) =>
  READINESS_BUSINESS_ACTIONS[row.code || '']?.action || '按预检建议处理'

const resolveReadinessBusinessGroup = (row: EdhrRehearsalReadinessItem) =>
  READINESS_BUSINESS_ACTIONS[row.code || '']?.group || resolveReadinessRoleLabel(row.roleKey)

const resolveReadinessBusinessNextStep = (row: EdhrRehearsalReadinessItem) =>
  READINESS_BUSINESS_ACTIONS[row.code || '']?.nextStep || '请根据说明和建议补齐前置条件后重新预检。'

const normalizeBatchStatusValue = (status: unknown) => {
  if (typeof status === 'number') return status
  const trimmed = String(status).trim()
  if (!trimmed || trimmed === 'undefined' || trimmed === 'null') return undefined
  if (/^-?\d+$/.test(trimmed)) return Number(trimmed)
  if (trimmed.toUpperCase() === 'VOIDED') return EDHR_BATCH_STATUS_VOIDED
  return undefined
}

const isVoidedBatchExecutionStatus = (status: unknown) =>
  normalizeBatchStatusValue(status) === EDHR_BATCH_STATUS_VOIDED

const isTraceOnlyBatchExecutionStatus = (status: unknown) => {
  const normalizedStatus = normalizeBatchStatusValue(status)
  return normalizedStatus != null && EDHR_BATCH_EXECUTION_TRACE_ONLY_STATUSES.includes(normalizedStatus as any)
}

const isVisibleBatchExecutionRow = (row: EdhrBatchExecutionRespVO) =>
  !isVoidedBatchExecutionStatus(row.status) && !isTraceOnlyBatchExecutionStatus(row.status)

const normalizeBatchExecutionQuery = () => {
  if (queryParams.status === EDHR_BATCH_STATUS_VOIDED || isTraceOnlyBatchExecutionStatus(queryParams.status)) {
    queryParams.status = undefined
  }
  if (
    queryParams.quickFilter?.fieldKey === 'status' &&
    (Number(queryParams.quickFilter.value) === EDHR_BATCH_STATUS_VOIDED ||
      isTraceOnlyBatchExecutionStatus(queryParams.quickFilter.value))
  ) {
    queryParams.quickFilter = undefined
  }
}

const buildQuery = () => {
  normalizeBatchExecutionQuery()
  return {
    listFilters: queryParams.listFilters,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    batchExecutionCode: queryParams.batchExecutionCode.trim() || undefined,
    workOrderCode: queryParams.workOrderCode.trim() || undefined,
    batchCode: queryParams.batchCode.trim() || undefined,
    productCode: queryParams.productCode.trim() || undefined,
    routeCode: queryParams.routeCode.trim() || undefined,
    status: queryParams.status,
    excludeStatuses: [...EDHR_BATCH_EXECUTION_TRACE_ONLY_STATUSES],
    excludeReleased: true,
    includeReleaseRehearsals: !uploadOnly.value && (userStore.permissions.has('mes:pro-edhr-release:approve') || userStore.permissions.has('*:*:*')),
    createTime: queryParams.createTime,
    quickFilter: queryParams.quickFilter
  }
}

const resolveBatchStatusLabel = (status?: number | string | null) => {
  const normalizedStatus = normalizeBatchStatusValue(status)
  const labels: Record<number, string> = {
    [EDHR_BATCH_STATUS_CREATED]: '已创建',
    [EDHR_BATCH_STATUS_IN_PROGRESS]: '执行中',
    [EDHR_BATCH_STATUS_FROZEN]: '冻结中',
    [EDHR_BATCH_STATUS_READY_TO_CLOSE]: '待关闭',
    [EDHR_BATCH_STATUS_REWORK_REQUIRED]: '需返工',
    [EDHR_BATCH_STATUS_CLOSED]: '已关闭',
    [EDHR_BATCH_STATUS_ARCHIVED]: '已放行',
    [EDHR_BATCH_STATUS_REJECTED]: '已返工',
    [EDHR_BATCH_STATUS_VOIDED]: '已作废'
  }
  return normalizedStatus == null ? '--' : labels[normalizedStatus] || String(normalizedStatus)
}

const resolveBatchVoidOperationState = (row: EdhrBatchExecutionRespVO): BatchVoidOperationState => {
  if (isVoidedBatchExecutionStatus(row.status)) return 'voided'
  if (row.pendingVoidChangeEventId) {
    if (row.canWithdrawVoidRequest === true) return 'pending-withdrawable'
    return 'pending-readonly'
  }
  if (row.releaseActionLocked === true && !hasGoldenFingerActionBypass.value) return 'release-locked'
  return 'normal'
}

const isPendingVoidBatch = (row: EdhrBatchExecutionRespVO) =>
  resolveBatchVoidOperationState(row).startsWith('pending-')

const resolveBatchMainStageLabel = (row: EdhrBatchExecutionRespVO) => {
  if (row.releaseRehearsal) return row.mainStageLabel
  if (isPendingVoidBatch(row)) return '作废申请中'
  const status = normalizeBatchStatusValue(row.status)
  if (status === EDHR_BATCH_STATUS_ARCHIVED) return '已放行'
  if (status === EDHR_BATCH_STATUS_VOIDED) return '已作废'
  if (status === EDHR_BATCH_STATUS_FROZEN) return '不合格评审'
  if (status === EDHR_BATCH_STATUS_CLOSED) return '待放行'
  if (status === EDHR_BATCH_STATUS_READY_TO_CLOSE) return '待关闭'
  if (status === EDHR_BATCH_STATUS_REWORK_REQUIRED) return '待返工'
  if (status === EDHR_BATCH_STATUS_IN_PROGRESS) {
    return row.blockedCount && row.blockedCount > 0 ? '填写中/有阻塞' : '填写中'
  }
  if (status === EDHR_BATCH_STATUS_REJECTED) return '已返工'
  if (status === EDHR_BATCH_STATUS_CREATED) return '待开始'
  return '--'
}

const resolveBatchStatusType = (status?: number | string | null) => {
  const normalizedStatus = normalizeBatchStatusValue(status)
  if (normalizedStatus === EDHR_BATCH_STATUS_ARCHIVED || normalizedStatus === EDHR_BATCH_STATUS_CLOSED) return 'success'
  if (normalizedStatus === EDHR_BATCH_STATUS_VOIDED) return 'danger'
  if (normalizedStatus === EDHR_BATCH_STATUS_REJECTED) return 'danger'
  if (normalizedStatus === EDHR_BATCH_STATUS_FROZEN) return 'warning'
  if (normalizedStatus === EDHR_BATCH_STATUS_READY_TO_CLOSE || normalizedStatus === EDHR_BATCH_STATUS_REWORK_REQUIRED) return 'warning'
  if (normalizedStatus === EDHR_BATCH_STATUS_IN_PROGRESS) return 'primary'
  return 'info'
}

let batchListReadGeneration = 0
let batchListRequestsInFlight = 0
const loadBatchList = async (isActionCurrent: () => boolean, quiet = false) => {
  if (!isActionCurrent() || (quiet && batchListRequestsInFlight > 0)) return false
  const generation = ++batchListReadGeneration
  const query = buildQuery()
  const scope = JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath, query])
  const isCurrent = () => isActionCurrent() && generation === batchListReadGeneration && scope === JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath, buildQuery()])
  batchListRequestsInFlight++
  if (!quiet) loading.value = true
  loadError.value = ''
  try {
    const data = await getEdhrBatchExecutionPage({ ...query, summaryOnly: true }, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return false
    list.value = (data.list || []).filter(isVisibleBatchExecutionRow)
    total.value = data.total || 0
  } catch (error) {
    if (!isCurrent()) return false
    list.value = []
    total.value = 0
    loadError.value = resolveErrorMessage(error, 'eDHR 批次执行列表加载失败。')
    if (quiet) return false
    throw error
  } finally {
    batchListRequestsInFlight--
    if (isCurrent()) loading.value = false
  }
  return isCurrent()
}
const getList = async () => loadBatchList(() => true)
let handoverRefreshTimer: ReturnType<typeof setInterval> | undefined
let handoverRefreshActive = false
let handoverRefreshGeneration = 0
let handoverRefreshInFlight = false
const stopHandoverRefresh = () => {
  handoverRefreshActive = false
  handoverRefreshGeneration++
  clearInterval(handoverRefreshTimer)
}
const startHandoverRefresh = () => {
  stopHandoverRefresh()
  handoverRefreshActive = true
  const generation = handoverRefreshGeneration
  const isActive = () => handoverRefreshActive && generation === handoverRefreshGeneration
  handoverRefreshTimer = setInterval(() => { void refreshHandover(isActive) }, 5000)
}
const refreshHandover = async (isActive: () => boolean) => {
  if (!isActive() || document.hidden || handoverRefreshInFlight || batchListRequestsInFlight > 0 || releaseLoading.value) return
  handoverRefreshInFlight = true
  const generation = marketReleaseRouteGeneration
  const sessionKey = approvalInvalidation.syncSession().key
  const routeKey = route.fullPath
  const selected = selectedReleaseBatch.value
  const isCurrent = () => isActive() && generation === marketReleaseRouteGeneration &&
    approvalInvalidation.isCurrent(sessionKey) && routeKey === route.fullPath &&
    releaseDialogVisible.value && !releaseLoading.value && String(selectedReleaseBatch.value?.id) === String(selected?.id)
  try {
    if (!releaseDialogVisible.value) {
      await loadBatchList(isActive, true)
      return
    }
    if (!selected?.id || releaseCompletedReadOnly.value) return
    if (selected.releaseRehearsal) {
      if (releaseContextLoading.value || !marketRehearsal.value) return
      await currentMarketRehearsal(marketRehearsal.value, isCurrent)
      if (isCurrent()) releaseAccessError.value = ''
      return
    }
    // A page of list results cannot establish authorization for a selected batch.
    const access = await getMarketReleaseAccess({ batchExecutionId: selected.id }, { isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return
    if (!access || typeof access.writable !== 'boolean' || typeof access.visible !== 'boolean') {
      throw new Error('上市放行授权查询返回无效结果，请重新核查。')
    }
    releaseAccessError.value = access.visible && access.writable
      ? '' : '该单当前不可办理，已保留放行意见，请核查办理授权后重试。'
    if (releaseAccessError.value) releaseForm.password = ''
  } catch (error) {
    if (isCurrent()) {
      if (selected?.releaseRehearsal) releaseForm.password = ''
      releaseAccessError.value = resolveErrorMessage(error, '上市放行授权核查失败，暂不可确认，请等待核查恢复。')
    }
  } finally {
    handoverRefreshInFlight = false
  }
}
let refreshListOnReturn = false
onMounted(startHandoverRefresh)
onActivated(() => {
  startHandoverRefresh()
  if (!refreshListOnReturn) return
  refreshListOnReturn = false
  // 从 PQC 放行返回时，先更新原筛选结果，避免用缓存行中的旧任务打开签署。
  return getList()
})
onDeactivated(() => {
  refreshListOnReturn = true
  stopHandoverRefresh()
})
onBeforeUnmount(stopHandoverRefresh)

const edhrBatchQuickFilter = useTableQuickFilter(
  'mes.pro.edhrBatch.execution.main',
  edhrBatchQuickFilterDefinitions,
  queryParams,
  getList
)

const normalizeRouteQueryText = (value: unknown) => {
  const rawValue = Array.isArray(value) ? value[0] : value
  return typeof rawValue === 'string' ? rawValue.trim() : ''
}

const applyRouteQueryFilters = () => {
  const batchExecutionCode = normalizeRouteQueryText(route.query.batchExecutionCode)
  const workOrderCode = normalizeRouteQueryText(route.query.workOrderCode)
  const batchCode = normalizeRouteQueryText(route.query.batchCode)
  if (batchExecutionCode) queryParams.batchExecutionCode = batchExecutionCode
  if (workOrderCode) queryParams.workOrderCode = workOrderCode
  if (batchCode) queryParams.batchCode = batchCode
}

const submitReadinessCheck = async () => {
  readinessLoading.value = true
  readinessError.value = ''
  readinessResult.value = undefined
  try {
    readinessResult.value = await getEdhrRehearsalReadiness({
      routeId: parseRequiredPositiveNumber(readinessForm.routeId, '路线ID'),
      executorUserId: parseRequiredPositiveNumber(readinessForm.executorUserId, '执行人ID'),
      approverUserId: parseRequiredPositiveNumber(readinessForm.approverUserId, '审批人ID'),
      archiverUserId: parseRequiredPositiveNumber(readinessForm.archiverUserId, '归档员ID')
    })
  } catch (error) {
    readinessError.value = resolveErrorMessage(error, 'eDHR 演练预检失败。')
  } finally {
    readinessLoading.value = false
  }
}

const resolveReadinessRoleLabel = (roleKey?: EdhrRehearsalReadinessItem['roleKey']) => {
  const labels: Record<string, string> = {
    executor: '执行人',
    approver: '审批人',
    archiver: '归档员',
    route: '路线',
    template: '模板'
  }
  return roleKey ? labels[roleKey] || roleKey : '--'
}

const resolveReadinessUserLabel = (user: UserApi.UserVO) => {
  return [user.username, user.nickname, `ID ${user.id}`].filter(Boolean).join(' / ')
}

const openDetail = async (row: EdhrBatchExecutionRespVO) => {
  const query: Record<string, string> = { id: String(row.id) }
  await router.push({ path: '/mes/pro/feedback/edhr-batch-execution/detail', query })
}

const resetRejectForm = () => {
  rejectForm.qaReviewerUserId = undefined
  rejectForm.nonconformanceReason = ''
  rejectForm.signaturePassword = ''
}

const rejectContextGuard = createFormalActionGuard(() => JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath, selectedRejectBatch.value?.id]))
const resetRejectContext = () => { rejectContextGuard.invalidate(); rejectLoading.value = false; rejectForm.signaturePassword = '' }
watch(rejectDialogVisible, resetRejectContext, { flush: 'sync' })
watch(() => approvalInvalidation.syncSession().key, () => { resetRejectContext(); rejectDialogVisible.value = false }, { flush: 'sync' })
watch(() => route.fullPath, () => { resetRejectContext(); rejectDialogVisible.value = false }, { flush: 'sync' })
watch(() => [route.fullPath, approvalInvalidation.syncSession().key], () => { batchListReadGeneration++; loading.value = false }, { flush: 'sync' })
onDeactivated(resetRejectContext)
onBeforeUnmount(resetRejectContext)

const openRejectDialog = (row: EdhrBatchExecutionRespVO) => {
  resetRejectContext()
  if (!row.id) {
    message.error('当前批次未关联批次执行记录，无法发起不合格评审。')
    return
  }
  selectedRejectBatch.value = row
  rejectError.value = ''
  resetRejectForm()
  rejectDialogVisible.value = true
}

const handleRejectClick = async (row: EdhrBatchExecutionRespVO) => {
  const isCurrent = rejectContextGuard.capture()
  try {
    await message.confirm(`确认为批次 ${row.batchExecutionCode || row.id} 发起不合格评审吗？提交后将冻结该批次及对应工单，暂停相关生产、检验和放行，并交由所选 QA 责任人评审。后续由 QA 决定让步放行、返工或作废。`)
    if (isCurrent()) openRejectDialog(row)
  } catch (error) {
    if (!isCurrent()) return
    if (error === 'cancel' || error === 'close') return
    message.error(resolveErrorMessage(error, '发起不合格评审确认失败。'))
  }
}

const submitRejectBatchExecution = async () => {
  if (rejectLoading.value) return
  const batch = selectedRejectBatch.value ? { ...selectedRejectBatch.value } : null
  const reason = rejectForm.nonconformanceReason.trim()
  const password = rejectForm.signaturePassword
  if (!batch?.id) {
    rejectError.value = '当前批次未关联批次执行记录，无法发起不合格评审。'
    return
  }
  if (!rejectForm.qaReviewerUserId) {
    rejectError.value = '请选择QA评审责任人。'
    return
  }
  if (!reason || !password.trim()) {
    rejectError.value = '不合格原因和电子签名凭据均不能为空。'
    return
  }
  rejectLoading.value = true
  rejectError.value = ''
  const event = approvalInvalidation.captureHandoffSourceSuccess('BATCH_EXECUTION', batch.id)
  const isRequestCurrent = rejectContextGuard.capture()
  let isCurrent = isRequestCurrent
  let writeSucceeded = false
  try {
    const review = await rejectEdhrBatchExecutionToNonconformanceReview({
      batchExecutionId: batch.id,
      qaReviewerUserId: rejectForm.qaReviewerUserId,
      nonconformanceReason: reason,
      ...rejectFields.capture(), signaturePassword: password
    }, {
      ignoreErrorMessage: true,
      isRequestContextCurrent: isRequestCurrent,
      isSuccessReceiptContextCurrent: () => approvalInvalidation.isCurrent(event.session.key)
    })
    writeSucceeded = true
    approvalInvalidation.publishEdhrSuccess(event)
    if (!isCurrent()) return
    rejectDialogVisible.value = false
    isCurrent = rejectContextGuard.capture()
    message.success(`已发起不合格评审并冻结批次和工单${review.reviewCode ? `：${review.reviewCode}` : ''}`)
    if (!(await loadBatchList(isCurrent))) return
    if (isCurrent() && loadError.value) throw new Error(loadError.value)
  } catch (error) {
    if (!isCurrent()) return
    rejectError.value = writeSucceeded ? `发起不合格评审已成功，刷新失败：${resolveErrorMessage(error, '请刷新核对。')}` : resolveErrorMessage(error, '发起不合格评审失败，请查看后端错误信息。')
    message.error(rejectError.value)
  } finally {
    if (isCurrent()) rejectLoading.value = false
  }
}

const releaseForm = reactive({
  password: '',
  reason: '',
  idempotencyKey: ''
})

type MarketReleaseRouteContext = {
  batchExecutionId: string
  releaseTransactionId: string
  workTaskId: string
}

type MarketReleaseTarget = MarketReleaseRouteContext & {
  workOrderId: string
  workOrderCode: string
  batchCode: string
  version: string
}

// 签名绑定的是审批预览中的正式事务快照，不是当前列表或待办标题。
const readMarketReleaseTarget = (preview: ApprovalReviewPreview): MarketReleaseTarget => {
  let data
  try {
    data = JSON.parse(preview.content.canonicalBusinessContentJson)
  } catch (cause) {
    throw new Error('上市放行签署资料无法解析，请重新打开后核对。', { cause })
  }
  const release = data?.release
  const batch = release?.batch
  const task = data?.workTask
  if (typeof batch?.workOrderCode !== 'string' || !batch.workOrderCode.trim() ||
      typeof batch.batchCode !== 'string' || !batch.batchCode.trim()) {
    throw new Error('上市放行签署资料缺少订单号或批次号，无法签署。')
  }
  if (data.scopeCode !== 'EDHR_RELEASE' || release.releaseStatus !== 'PENDING_APPROVAL' ||
      ![task?.id, release.id, batch.id, batch.workOrderId].every(id => typeof id === 'string' && /^[1-9]\d*$/.test(id)) ||
      data.identity?.sourceTaskId !== task.id || data.identity?.domainSubjectId !== release.id ||
      task.businessScopeId !== release.id || task.batchExecutionId !== batch.id ||
      task.workOrderId !== batch.workOrderId) {
    throw new Error('上市放行签署资料中的任务、事务或批次不一致，无法签署。')
  }
  return Object.freeze({
    workTaskId: task.id, releaseTransactionId: release.id, version: release.version,
    batchExecutionId: batch.id, workOrderId: batch.workOrderId,
    workOrderCode: batch.workOrderCode, batchCode: batch.batchCode
  })
}

const matchesMarketReleaseTarget = (
  target: MarketReleaseTarget, batch: EdhrBatchExecutionRespVO, context: EdhrReleaseRowVO
) => context.releaseStatus === 'PENDING_APPROVAL' && target.version === String(context.version) &&
  target.workTaskId === String(context.releaseApprovalWorkTaskId) &&
  target.releaseTransactionId === String(context.releaseTransactionId) &&
  target.releaseTransactionId === String(batch.releaseTransactionId) &&
  target.batchExecutionId === String(context.batchExecutionId) && target.batchExecutionId === String(batch.id) &&
  target.workOrderId === String(context.workOrderId) && target.workOrderId === String(batch.workOrderId) &&
  target.workOrderCode === context.workOrderCode && target.workOrderCode === batch.workOrderCode &&
  target.batchCode === context.batchCode && target.batchCode === batch.batchCode

const loadMarketReleasePreview = async (
  batch: EdhrBatchExecutionRespVO,
  context: EdhrReleaseRowVO,
  isCurrent: () => boolean
) => {
  const preview = await getApprovalReviewPreview({
    moduleCode: 'EDHR', sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: String(context.releaseApprovalWorkTaskId)
  }, { timeout: 180000 })
  if (!isCurrent()) return undefined
  if (!preview.prepareId || !preview.content.canonicalBusinessContentJson || !preview.content.allowedActions.includes('APPROVE')) {
    throw new Error('放行资料预览不完整，请重新打开后核对。')
  }
  const target = readMarketReleaseTarget(preview)
  if (!matchesMarketReleaseTarget(target, batch, context)) {
    throw new Error('签署资料与当前订单、批次号或放行任务不一致，请刷新后重新核对。')
  }
  return { ...preview, target }
}

let marketReleaseRouteGeneration = 0
const marketReleaseWrites = new Map<string, { status: 'WRITING' | 'CONFIRMED' | 'UNCERTAIN'; idempotencyKey: string; prepareId: string }>()
const releaseResultUncertain = ref(false)
const uncertainPrepareId = ref<string>()
const confirmedMarketReceipt = ref<ApprovalDecisionReceipt>()

const marketReleaseWriteScope = (context: EdhrReleaseRowVO) => JSON.stringify([
  approvalInvalidation.syncSession().key, context.releaseTransactionId, context.releaseApprovalWorkTaskId
])

const isDefinitiveMarketReleaseFailure = (error: unknown) => {
  if (!error || typeof error !== 'object') return false
  const candidate = error as { code?: unknown }
  // Only explicit application validation/authorization failures prove that this request was rejected.
  // A gateway response or server error can arrive after the decision has committed.
  return typeof candidate.code === 'number' && ([400, 401, 403, 404, 422].includes(candidate.code) || candidate.code >= 1_000_000_000)
}

const resetMarketReleaseDialog = () => {
  marketReleaseRouteGeneration++
  marketRehearsal.value = undefined
  selectedReleaseBatch.value = undefined
  releaseContext.value = undefined
  releasePreview.value = undefined
  releaseCompletedReadOnly.value = false
  releaseTransactionMissing.value = false
  releaseContextLoading.value = false
  releaseLoading.value = false
  releaseError.value = ''
  releaseAccessError.value = ''
  releaseResultUncertain.value = false
  uncertainPrepareId.value = undefined
  confirmedMarketReceipt.value = undefined
  releaseForm.password = ''
  releaseForm.reason = ''
  releaseForm.idempotencyKey = ''
}

const readMarketReleaseRouteContext = (): MarketReleaseRouteContext | undefined => {
  if (route.query.action === undefined) return undefined
  if (route.query.action !== 'marketRelease') throw new Error('上市放行入口动作不正确。')
  const result = {} as MarketReleaseRouteContext
  for (const key of ['batchExecutionId', 'releaseTransactionId', 'workTaskId'] as const) {
    const value = route.query[key]
    if (typeof value !== 'string' || !/^[1-9]\d*$/.test(value)) {
      throw new Error('上市放行入口缺少精确批次、事务或工作任务编号。')
    }
    result[key] = value
  }
  return result
}

const openMarketReleaseFromRoute = async () => {
  releaseDialogVisible.value = false
  resetMarketReleaseDialog()
  const generation = marketReleaseRouteGeneration
  const sessionKey = approvalInvalidation.syncSession().key
  const routeKey = route.fullPath
  const isCurrent = () => generation === marketReleaseRouteGeneration &&
    approvalInvalidation.isCurrent(sessionKey) && route.fullPath === routeKey
  try {
    const context = readMarketReleaseRouteContext()
    if (!context) return
    if (!userStore.permissions.has('mes:pro-edhr-release:approve') && !userStore.permissions.has('*:*:*')) {
      throw new Error('当前账号没有上市放行权限。')
    }
    const batch = await getEdhrBatchExecution(context.batchExecutionId, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return
    if (String(batch.id) !== context.batchExecutionId || batch.pendingVoidChangeEventId || isVoidedBatchExecutionStatus(batch.status)) {
      throw new Error('上市放行入口批次身份或当前作废状态不符合正式任务。')
    }
    await openReleaseDialog(batch, context)
  } catch (error) {
    if (!isCurrent()) return
    releaseContext.value = undefined
    loadError.value = resolveErrorMessage(error, '上市放行待办加载失败。')
  }
}

const openReleaseDialog = async (
  sourceRow: EdhrBatchExecutionRespVO,
  taskContext?: MarketReleaseRouteContext
) => {
  resetMarketReleaseDialog()
  const row = { ...sourceRow }
  const generation = marketReleaseRouteGeneration
  const sessionKey = approvalInvalidation.syncSession().key
  const routeKey = route.fullPath
  const isCurrent = () => generation === marketReleaseRouteGeneration &&
    approvalInvalidation.isCurrent(sessionKey) && route.fullPath === routeKey &&
    releaseDialogVisible.value && String(selectedReleaseBatch.value?.id) === String(row.id)
  if (!row.id) {
    message.error('当前批次缺少批次执行编号，无法发起上市放行。')
    return
  }
  selectedReleaseBatch.value = row
  releaseContext.value = undefined
  releaseTransactionMissing.value = false
  releaseError.value = ''
  releaseForm.password = ''
  if (!taskContext) {
    releaseForm.idempotencyKey = createSecureUuid()
  }
  releaseDialogVisible.value = true
  releaseContextLoading.value = true
  try {
    if (row.releaseRehearsal) {
      const item = row.releaseRehearsal
      if (taskContext || row.releaseTransactionId || item.marketSignatureId || item.batchExecutionId !== String(row.id) ||
        item.workOrderCode !== row.workOrderCode || item.batchCode !== row.batchCode) {
        throw new Error('批次与当前签名申请不一致，请刷新。')
      }
      const current = await currentMarketRehearsal(item, isCurrent)
      if (isCurrent()) marketRehearsal.value = current
      return
    }
    let context: EdhrReleaseRowVO | undefined
    if (taskContext) {
      context = await getEdhrRelease(taskContext.releaseTransactionId, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
      if (!isCurrent()) return
      if (String(row.id) !== taskContext.batchExecutionId ||
        String(context.batchExecutionId) !== taskContext.batchExecutionId ||
        String(context.releaseTransactionId) !== taskContext.releaseTransactionId ||
        String(context.releaseApprovalWorkTaskId) !== taskContext.workTaskId) {
        throw new Error('上市放行事务、批次或工作任务与通知中的正式身份不一致。')
      }
      if (context.releaseStatus === 'RELEASED') {
        releaseCompletedReadOnly.value = true
      } else if (context.releaseStatus === 'PENDING_APPROVAL') {
        releaseForm.idempotencyKey = createSecureUuid()
      } else {
        throw new Error('通知对应的正式上市放行状态不支持签批或已完成查询。')
      }
    } else {
      const params: EdhrReleasePageReqVO = {
        pageNo: 1,
        pageSize: 20,
        batchExecutionCode: row.batchExecutionCode
      }
      const result = await getEdhrReleasePage(params, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
      if (!isCurrent()) return
      context = (result.list || []).find(
        (item) => String(item.batchExecutionId) === String(row.id)
      )
      // The page locates the transaction; only its detail carries completion exceptions.
      if (context?.releaseTransactionId) {
        const detail = await getEdhrRelease(String(context.releaseTransactionId), {
          ignoreErrorMessage: true, isRequestContextCurrent: isCurrent
        })
        if (!isCurrent()) return
        if (String(detail.releaseTransactionId) !== String(context.releaseTransactionId) ||
          String(detail.batchExecutionId) !== String(row.id) ||
          String(detail.releaseApprovalWorkTaskId) !== String(context.releaseApprovalWorkTaskId)) {
          throw new Error('上市放行事务、批次或工作任务与列表不一致，请刷新后重新核对。')
        }
        context = detail
      }
    }
    if (!context) {
      throw new Error('未查询到此批次的放行状态，请刷新列表后重试。')
    }
    releaseContext.value = context
    if (!context.releaseTransactionId) {
      releaseTransactionMissing.value = true
      return
    }
    if (context.releaseStatus === 'RELEASED') releaseCompletedReadOnly.value = true
    const priorWrite = marketReleaseWrites.get(marketReleaseWriteScope(context))
    if (priorWrite && priorWrite.status !== 'CONFIRMED') {
      releaseResultUncertain.value = true
      releaseForm.idempotencyKey = priorWrite.idempotencyKey
      uncertainPrepareId.value = priorWrite.prepareId
      releaseError.value = '原签署结果尚待核验，请核验原回执，勿重复签署。'
      return
    }
    if (!releaseCompletedReadOnly.value) {
      if (!context.releaseApprovalWorkTaskId) throw new Error('缺少正式上市放行任务，无法预览签署资料。')
      // This preview reads the complete production, inspection and dossier evidence.
      const preview = await loadMarketReleasePreview(row, context, isCurrent)
      if (isCurrent() && preview) releasePreview.value = preview
    }
  } catch (error) {
    if (!isCurrent()) return
    releaseError.value = resolveErrorMessage(error, '上市放行事务加载失败。')
  } finally {
    if (isCurrent()) releaseContextLoading.value = false
  }
}

const openCompletedReleaseHistory = async () => {
  const batch = selectedReleaseBatch.value
  const context = releaseContext.value
  if (!releaseCompletedReadOnly.value || context?.releaseStatus !== 'RELEASED' ||
    !batch?.id || String(context.batchExecutionId) !== String(batch.id)) {
    releaseError.value = '当前入口缺少已完成的精确上市放行信息。'
    return
  }
  await router.push({
    path: '/mes/pro/feedback/edhr-batch-execution/active-order-detail',
    query: { batchExecutionId: String(batch.id), releaseTransactionId: context.releaseTransactionId, from: '/mes/pro/feedback/edhr-batch-history' }
  })
}

const openPqcReleasePending = async () => {
  const batch = selectedReleaseBatch.value
  const workOrderCode = batch?.workOrderCode?.trim()
  if (!batch?.activeOrderId || !workOrderCode) {
    releaseError.value = '缺少活跃订单或工单信息，无法定位 PQC 待放行申请。'
    return
  }
  try {
    await router.push({
      name: 'MesPqcProductionRelease',
      query: { workOrderCode }
    })
  } catch (error) {
    releaseError.value = resolveErrorMessage(error, '无法打开对应的 PQC 待放行申请。')
  }
}

const beforeMarketReleaseDialogClose = (done: () => void) => {
  if (!releaseLoading.value && !releaseNegativeBusy.value) done()
}

const confirmMarketReceipt = (receipt: ApprovalDecisionReceipt) => {
  const context = releaseContext.value
  if (!context || receipt.idempotencyKey !== releaseForm.idempotencyKey || receipt.prepareId !== uncertainPrepareId.value ||
      receipt.resultCode !== 'APPROVE' || receipt.resultingStatus !== 'RELEASED') return
  const state = marketReleaseWrites.get(marketReleaseWriteScope(context))
  if (!state || state.idempotencyKey !== receipt.idempotencyKey || state.prepareId !== receipt.prepareId) return
  state.status = 'CONFIRMED'
  context.releaseStatus = 'RELEASED'
  releaseCompletedReadOnly.value = true
  confirmedMarketReceipt.value = receipt
  releaseResultUncertain.value = false
  releaseError.value = ''
  releaseForm.password = ''
  approvalInvalidation.publishEdhrSuccess(approvalInvalidation.captureEdhrSuccess({
    sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: String(context.releaseApprovalWorkTaskId)
  }))
}

const allowVerifiedMarketReleaseRetry = async () => {
  const context = releaseContext.value
  const state = context && marketReleaseWrites.get(marketReleaseWriteScope(context))
  if (!context || !state || state.status !== 'UNCERTAIN' || state.idempotencyKey !== releaseForm.idempotencyKey ||
      state.prepareId !== uncertainPrepareId.value || context.releaseStatus === 'RELEASED') return
  const batch = selectedReleaseBatch.value
  if (!batch?.id || !context.releaseApprovalWorkTaskId) return
  const generation = marketReleaseRouteGeneration
  const sessionKey = approvalInvalidation.syncSession().key
  const isCurrent = () => generation === marketReleaseRouteGeneration && releaseDialogVisible.value &&
    approvalInvalidation.isCurrent(sessionKey) && releaseContext.value === context &&
    marketReleaseWrites.get(marketReleaseWriteScope(context)) === state
  releaseContextLoading.value = true
  let recovered = false
  try {
    const preview = await loadMarketReleasePreview(batch, context, isCurrent)
    if (!isCurrent() || !preview) return
    // Recovery was explicitly requested and serialized against commits. Keep the original
    // idempotency key, but use a fresh preview so an expired prepare cannot strand the page.
    releaseForm.idempotencyKey = state.idempotencyKey
    releasePreview.value = preview
    releaseResultUncertain.value = false
    uncertainPrepareId.value = undefined
    releaseError.value = ''
    recovered = true
  } catch (error) {
    if (isCurrent()) releaseError.value = resolveErrorMessage(error, '上市放行事务加载失败。')
  } finally {
    if (isCurrent()) {
      releaseContextLoading.value = false
      if (recovered) marketReleaseWrites.delete(marketReleaseWriteScope(context))
    }
  }
}

const submitRelease = async () => {
  if (!releaseDialogVisible.value || releaseNegativeBusy.value || releaseNegativeUncertain.value || releaseLoading.value || releaseContextLoading.value) return
  if (releaseAccessError.value) return
  if (releaseResultUncertain.value) return
  if (releaseCompletedReadOnly.value || releaseContext.value?.releaseStatus === 'RELEASED') {
    releaseError.value = '该正式任务已完成上市放行，请查看历史批记录。'
    return
  }
  const preview = releasePreview.value
  const rehearsal = marketRehearsal.value
  if (!preview && !rehearsal) {
    releaseError.value = '请先读取完整放行资料。'
    return
  }
  if (!releaseForm.password.trim()) {
    releaseError.value = '请输入所选签名方式的六位 PIN 码或密码。'
    return
  }
  if (rehearsal) {
    const generation = marketReleaseRouteGeneration
    const session = approvalInvalidation.syncSession().key
    const isCurrent = () => generation === marketReleaseRouteGeneration && releaseDialogVisible.value &&
      approvalInvalidation.isCurrent(session) && marketRehearsal.value === rehearsal
    releaseLoading.value = true
    releaseError.value = ''
    try {
      await signRehearsal('market', rehearsal, releaseForm.password, releaseForm.reason.trim(), isCurrent, releaseFields.capture())
    } catch (error) {
      if (isCurrent()) {
        releaseForm.password = ''
        releaseLoading.value = false
        releaseResultUncertain.value = true
        releaseError.value = resolveErrorMessage(error, '未确认上市签名。') + ' 请刷新列表核对后再操作。'
      }
      return
    }
    if (!isCurrent()) return
    releaseForm.password = ''
    releaseLoading.value = false
    releaseDialogVisible.value = false
    message.success('上市放行流程结束')
    try {
      const failure = await router.push({ path: '/mes/pro/feedback/edhr-batch-history',
        query: { batchExecutionId: rehearsal.batchExecutionId, workOrderCode: rehearsal.workOrderCode, batchCode: rehearsal.batchCode } })
      if (failure) message.warning('历史追溯页面打开失败，请按工单号查询。')
    } catch (error) {
      if (approvalInvalidation.isCurrent(session)) message.warning(resolveErrorMessage(error, '请刷新查看历史追溯。'))
    }
    return
  }
  if (!preview) return
  const batch = selectedReleaseBatch.value
  const context = releaseContext.value
  if (!batch?.id || !context?.releaseTransactionId) {
    releaseError.value = '当前批次缺少正式放行事务，无法确认上市放行。'
    return
  }
  if (!matchesMarketReleaseTarget(preview.target, batch, context)) {
    releasePreview.value = undefined
    releaseForm.password = ''
    releaseError.value = '上市放行对象已变化，请重新打开后核对订单号和批次号。'
    return
  }
  const scopeKey = marketReleaseWriteScope(context)
  if (marketReleaseWrites.has(scopeKey)) {
    releaseError.value = '本次正式事务已提交或结果尚未确认，请只读核对正式回执；禁止重复提交。'
    return
  }
  const writeState = { status: 'WRITING' as 'WRITING' | 'CONFIRMED' | 'UNCERTAIN', idempotencyKey: releaseForm.idempotencyKey, prepareId: preview.prepareId }
  marketReleaseWrites.set(scopeKey, writeState)
  const generation = marketReleaseRouteGeneration
  const routeKey = route.fullPath
  const isCurrent = () => generation === marketReleaseRouteGeneration && releaseDialogVisible.value &&
    routeKey === route.fullPath && releaseContext.value != null && scopeKey === marketReleaseWriteScope(releaseContext.value) &&
    String(selectedReleaseBatch.value?.id) === String(batch.id) &&
    String(releaseContext.value?.releaseTransactionId) === String(context.releaseTransactionId) &&
    String(releaseContext.value?.releaseApprovalWorkTaskId) === String(context.releaseApprovalWorkTaskId)
  releaseLoading.value = true
  releaseError.value = ''
  let writeSucceeded = false
  try {
    const event = approvalInvalidation.captureEdhrSuccess({
      sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: preview.target.workTaskId
    })
    const receipt = await reviewApprovalTask({
      moduleCode: 'EDHR',
      sourceTaskType: 'EDHR_WORK_TASK',
      sourceTaskId: preview.target.workTaskId,
      result: 'APPROVE',
      reason: releaseForm.reason.trim(),
      idempotencyKey: releaseForm.idempotencyKey,
      ...releaseFields.capture(), signaturePassword: releaseForm.password,
      prepareId: preview.prepareId,
      expectedSubjectVersion: preview.content.subjectVersion,
      expectedContentHash: preview.content.contentHash,
      contentPolicyVersion: preview.content.contentPolicyVersion
    }, { timeout: 180000, ignoreErrorMessage: true, isRequestContextCurrent: isCurrent , isSuccessReceiptContextCurrent: (() => { const receiptSessionKey = approvalInvalidation.syncSession().key; return () => approvalInvalidation.isCurrent(receiptSessionKey) })()})
    if (!receipt || typeof receipt !== 'object' || receipt.idempotencyKey !== writeState.idempotencyKey ||
      receipt.prepareId !== preview.prepareId || !receipt.receiptId || !receipt.signatureId) {
      throw new Error('放行回执未确认成功，请保留当前请求并核对正式结果。')
    }
    writeState.status = 'CONFIRMED'
    approvalInvalidation.publishEdhrSuccess(event)
    writeSucceeded = true
    if (!isCurrent() || !approvalInvalidation.isCurrent(event.session.key)) return
    releaseForm.password = ''
    releaseDialogVisible.value = false
    message.success('上市放行成功')
    try {
      await router.push({ path: '/mes/pro/feedback/edhr-batch-history', query: { batchExecutionId: String(batch.id) } })
    } catch (error) {
      if (approvalInvalidation.isCurrent(event.session.key) && routeKey === route.fullPath) message.warning(`上市放行已成功，历史页面打开失败：${resolveErrorMessage(error, '请刷新查看。')}`)
    }
  } catch (error) {
    if (!writeSucceeded) {
      if (isDefinitiveMarketReleaseFailure(error)) {
        if (marketReleaseWrites.get(scopeKey) === writeState) marketReleaseWrites.delete(scopeKey)
      } else {
        writeState.status = 'UNCERTAIN'
        if (isCurrent()) {
          releaseResultUncertain.value = true
          uncertainPrepareId.value = preview.prepareId
        }
      }
    }
    if (!isCurrent()) return
    releaseForm.password = ''
    if (/审批资料已变化|审批预览已过期/.test(resolveErrorMessage(error, ''))) {
      releasePreview.value = undefined
    }
    releaseError.value = writeSucceeded
      ? `上市放行已成功，页面刷新失败：${resolveErrorMessage(error, '请刷新查看历史批记录。')}`
      : isDefinitiveMarketReleaseFailure(error)
        ? resolveErrorMessage(error, '上市放行失败，请查看后端错误后重试。')
        : `上市放行结果无法确认，请只读核对正式回执；禁止重复提交：${resolveErrorMessage(error, '响应异常')}`
  } finally {
    if (isCurrent() && (!marketReleaseWrites.has(scopeKey) || marketReleaseWrites.get(scopeKey) === writeState)) releaseLoading.value = false
  }
}

const openActiveOrderOtherUploadTab = async (row: EdhrBatchExecutionRespVO) => {
  if (!row.id) {
    message.error('当前批次缺少批次执行编号，无法进入其他上传。')
    return
  }
  await router.push({
    path: '/mes/pro/feedback/edhr-batch-execution/active-order-detail',
    query: {
      batchExecutionId: String(row.id),
      from: 'execution',
      tab: uploadOnly.value ? 'releaseUpload' : 'otherUpload'
    }
  })
}

const openActiveOrderDetail = async (row: EdhrBatchExecutionRespVO) => {
  if (!row.id) {
    message.error('当前批次缺少批次执行编号，无法查看详情批记录。')
    return
  }
  await router.push({
    path: '/mes/pro/feedback/edhr-batch-execution/active-order-detail',
    query: { batchExecutionId: String(row.id), releaseTransactionId: row.releaseTransactionId, from: 'execution' }
  })
}





const handleWithdrawVoidRequest = async (row: EdhrBatchExecutionRespVO) => {
  if (!row.pendingVoidChangeEventId) {
    message.error('当前批次没有可撤回的作废申请。')
    return
  }
  if (row.canWithdrawVoidRequest !== true) {
    message.error('当前用户不是作废申请发起人，不能撤回该申请。')
    return
  }
  try {
    await message.confirm('确认撤回当前批次执行作废申请吗？')
    const processInstanceId = row.pendingVoidProcessInstanceId
    if (!processInstanceId) {
      throw new Error('当前批次缺少可撤回的表单中心 BPM 作废流程编号，请刷新列表后重试。')
    }
    await ProcessInstanceApi.cancelProcessInstanceByStartUser(processInstanceId, '申请人撤回作废申请')
    message.success('作废申请已撤回')
    await getList()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    message.error(resolveErrorMessage(error, '撤回作废申请失败，请查看后端错误信息。'))
  }
}

const submitVoidBatchExecution = async () => {
  if (!selectedVoidBatch.value?.id) {
    voidError.value = '当前批次未关联批次执行记录，无法发起作废流程。'
    return
  }
  if (!voidForm.reasonCategory || !voidForm.reasonText.trim() || !voidForm.password.trim()) {
    voidError.value = '请填写原因分类、原因说明和电子签名凭据。'
    return
  }
  voidLoading.value = true
  voidError.value = ''
  try {
    if (!requireVoidStartUserSelectAssignees()) {
      return
    }
    const startUserSelectAssignees = voidStartUserSelectTasks.value.length
      ? { ...voidStartUserSelectAssignees }
      : undefined
    await requestVoidBatchExecution({
      batchExecutionId: selectedVoidBatch.value.id,
      reasonCategory: voidForm.reasonCategory,
      reasonText: voidForm.reasonText.trim(),
      ...voidFields.capture(), password: voidForm.password,
      comment: voidForm.comment.trim() || undefined,
      startUserSelectAssignees
    })
    voidDialogVisible.value = false
    message.success('已提交批次执行作废申请，等待审批通过后生效')
    await getList()
  } catch (error) {
    voidError.value = resolveErrorMessage(error, '批次执行作废流程提交失败，请查看后端错误信息。')
  } finally {
    voidLoading.value = false
  }
}

const handleViewArchive = async (row: EdhrBatchExecutionRespVO) => {
  traceActionDialogVisible.value = false
  archiveDialogVisible.value = true
  archiveError.value = ''
  archivePreview.value = undefined
  try {
    archivePreview.value = await getLatestEdhrBatchArchive(row.id)
  } catch (error) {
    archiveError.value = resolveErrorMessage(error, '批次最终归档加载失败。')
  }
}

onMounted(() => {
  applyRouteQueryFilters()
  getList()
  void openMarketReleaseFromRoute()
})

watch(
  () => [route.fullPath, approvalInvalidation.syncSession().key],
  () => { void openMarketReleaseFromRoute() },
  { flush: 'sync' }
)

watch(releaseDialogVisible, (visible) => {
  if (!visible) resetMarketReleaseDialog()
}, { flush: 'sync' })
onBeforeUnmount(() => { resetMarketReleaseDialog() })
onDeactivated(() => { releaseDialogVisible.value = false; resetMarketReleaseDialog() })

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'product',
    label: '产品',
    type: 'text',
    getValue: (row) => [row.productName || row.productCode || '--'].join(' ')
  },
  {
    key: 'route',
    label: '路线',
    type: 'text',
    getValue: (row) => [row.routeName || row.routeCode].join(' ')
  },
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) =>
      [
        resolveBatchStatusLabel(row.status),
        row.mainStageLabel || resolveBatchMainStageLabel(row)
      ].join(' ')
  }
])
</script>

<style scoped>
.edhr-record-viewport {
  border: 0;
  border-radius: 0;
}

.edhr-batch-page {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.edhr-batch-page__list-template {
  background: #ffffff;
  padding: 16px;
}

.edhr-batch-page__list-alert {
  margin-bottom: 12px;
}

.edhr-batch-page__stage-cell {
  display: grid;
  justify-items: center;
  gap: 6px;
}

.edhr-batch-page__operation-grid {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  white-space: nowrap;
}

.edhr-batch-page__operation-grid :deep(.el-button) {
  margin: 0;
}

.edhr-batch-page__actions {
  display: contents;
}

.edhr-batch-page__dialog-alert {
  margin-bottom: 12px;
}

.edhr-batch-page__void-summary {
  margin-bottom: 14px;
}

.edhr-batch-page__void-form {
  padding-top: 2px;
}

.edhr-batch-page__trace-action-head {
  display: grid;
  gap: 6px;
  margin-bottom: 14px;
}

.edhr-batch-page__trace-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.edhr-batch-page__create-readiness {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
  margin-top: 6px;
}

.edhr-batch-page__readiness-form {
  padding: 12px 12px 0;
  border: 1px solid #dbe3ef;
  border-radius: 8px 8px 0 0;
  background: #ffffff;
}

.edhr-batch-page__readiness-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border-right: 1px solid #dbe3ef;
  border-left: 1px solid #dbe3ef;
  background: #fafcff;
}

.edhr-batch-page__readiness-status,
.edhr-batch-page__readiness-counts {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #263247;
  font-size: 13px;
}

.edhr-batch-page__readiness-label {
  color: #4b5563;
}

.edhr-batch-page__readiness-table {
  border: 1px solid #dbe3ef;
}

.edhr-batch-page__business-action,
.edhr-batch-page__next-step {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: #263247;
}

.edhr-batch-page__next-step-detail {
  color: #6b7280;
  font-size: 12px;
  line-height: 1.45;
}

.edhr-batch-page__field-hint {
  margin-top: 6px;
  color: #6b7280;
  font-size: 12px;
  line-height: 18px;
}

.edhr-batch-page__muted {
  color: #6b7280;
  font-size: 12px;
  line-height: 18px;
}
</style>

<style scoped>
.market-release-actions { display:flex; align-items:center; gap:12px; border:0; margin:0; padding:0; min-width:0; }
.market-release-actions:disabled { opacity:0.45; }
:deep(.market-release-readonly-row > td) { background: #f5f7fa; color: #909399; }
.market-release-actions:disabled :deep(button) { cursor:not-allowed; }
</style>
