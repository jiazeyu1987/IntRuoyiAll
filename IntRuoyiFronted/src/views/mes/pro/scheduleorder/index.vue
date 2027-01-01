<!-- MES 排产工单池 -->
<template>
  <div class="schedule-order-pool">
    <ContentWrap
      class="schedule-order-pool__content"
      :body-style="{ height: '100%', padding: '10px', display: 'flex', flexDirection: 'column' }"
    >
      <el-tabs
        v-model="scheduleOrderActiveTab"
        @update:model-value="rememberPreference('production.scheduleTab', String($event))"
        class="schedule-order-pool__tabs"
        @tab-change="handleScheduleOrderTabChange"
      >
        <el-tab-pane label="排产工单" name="scheduleOrders">
          <el-alert v-if="sourceRouteError" :title="sourceRouteError" type="error" :closable="false" />
          <el-button v-if="scheduleOrderQueryParams.sourceApplyLogId" @click="showAllProcessOrders">查看该工序全部订单</el-button>
          <el-alert v-if="replanError" :title="replanError" type="error" :closable="false" show-icon class="mb-12px" />
          <el-alert v-if="pendingReplanApply && !replanApplyLoading" title="上次应用结果尚未确认。重试只发送原日期、原范围和原参数；请勿刷新页面。" type="warning" :closable="false" show-icon class="mb-12px" />
          <ScheduleOrderMainList
            :server-filter-query="getScheduleOrderList"
            :query-model="scheduleOrderQueryParams"
            :filter-definitions="scheduleOrderQuickFilterDefinitions"
            :quick-filter-state="scheduleOrderQuickFilter.state"
            :selected-filter-definition="scheduleOrderQuickFilter.selectedDefinition.value"
            :operator-options="scheduleOrderQuickFilter.operatorOptions.value"
            :show-multi-filter="true"
            :multi-filter-definitions="scheduleOrderMultiFilterDefinitions"
            :multi-filter-state="scheduleOrderMultiFilter.state"
            :show-multi-filter-operators="false"
            :columns="scheduleOrderColumns"
            :column-saving="scheduleOrderColumnSaving"
            v-model:sort-state="scheduleOrderSortState"
            :total="scheduleOrderTotal"
            @update:page="scheduleOrderQueryParams.pageNo = $event"
            @update:limit="scheduleOrderQueryParams.pageSize = $event"
            @update:quick-filter-state="scheduleOrderQuickFilter.updateState"
            @quick-filter-query="scheduleOrderQuickFilter.applyQuickFilter"
            @update:multi-filter-state="scheduleOrderMultiFilter.updateState"
            @multi-filter-query="scheduleOrderMultiFilter.applyMultiFilter"
            @multi-filter-reset="scheduleOrderMultiFilter.resetMultiFilter"
            @multi-filter-remove="scheduleOrderMultiFilter.removeConditionAndApply"
            @column-change="saveScheduleOrderColumnConfig"
            @column-reset="resetScheduleOrderColumnConfig"
            @sort-change="handleScheduleOrderSortChange"
            @pagination="getScheduleOrderList"
            :column-filter-definitions="mainListColumnFilters"
          >
            <template #actions>
              <div class="schedule-order-pool__tab-actions">
                <div
                  class="schedule-order-pool__last-success-time"
                  :class="{
                    'schedule-order-pool__last-success-time--error':
                      latestSuccessfulScheduleApplyError
                  }"
                  :title="latestSuccessfulScheduleApplyTooltip"
                >
                  <Icon icon="ep:clock" class="mr-5px" />
                  <span>最近一次成功排产时间</span>
                  <strong>{{ latestSuccessfulScheduleApplyTimeText }}</strong>
                </div>
                <div
                  class="schedule-order-pool__toolbar-group schedule-order-pool__toolbar-group--primary"
                >
                  <el-switch
                    v-model="showRemovedScheduleOrders"
                    active-text="查看已删除工单"
                    @change="handleRemovedScheduleOrdersChange"
                  />
                  <el-button
                    v-hasPermi="['mes:pro-schedule-order:export']"
                    :loading="scheduleOrderExporting"
                    plain
                    @click="openScheduleOrderExportDialog"
                  >
                    <Icon icon="ep:download" class="mr-5px" /> 导出
                  </el-button>
                  <el-tooltip
                    :disabled="selectedScheduleOrders.length > 0"
                    content="请先勾选排产工单"
                    placement="top"
                  >
                    <span class="schedule-order-pool__toolbar-inline">
                      <el-button
                        v-hasPermi="['mes:pro-auto-schedule:replan']"
                        type="warning"
                        :loading="replanApplyLoading"
                        :disabled="replanApplyLoading || (!pendingReplanApply && !selectedScheduleOrders.length)"
                        @click="applyReplan"
                      >
                        <Icon icon="ep:refresh" class="mr-5px" /> {{ pendingReplanApply ? '重试原请求' : '手动重排' }}
                      </el-button>
                    </span>
                  </el-tooltip>
                </div>
                <UserTableColumnSettings
                  class="schedule-order-pool__tab-column-settings"
                  :columns="scheduleOrderColumns"
                  :saving="scheduleOrderColumnSaving"
                  :show-reset="false"
                  @change="saveScheduleOrderColumnConfig"
                  @reset="resetScheduleOrderColumnConfig"
                />
              </div>
            </template>
            <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
              <el-table
                ref="scheduleOrderTableRef"
                :default-sort="initialScheduleSort"
                v-loading="scheduleOrderLoading"
                data-user-table-column-explicit
                data-user-table-key="mes.pro.scheduleOrder.main"
                :data="resolveRows(scheduleOrderList)"
                :height="scheduleOrderTableHeight"
                border
                :stripe="true"
                :show-overflow-tooltip="true"
                :cell-class-name="getMainTableCellClassName"
                :header-cell-class-name="getScheduleOrderHeaderCellClassName"
                :row-class-name="getScheduleOrderRowClassName"
                row-key="id"
                @selection-change="handleScheduleOrderSelectionChange"
                @header-dragend="handleScheduleOrderHeaderDragend"
                @sort-change="handleTemplateSortChange"
              >
                <el-table-column
                  type="selection"
                  width="48"
                  fixed="left"
                  :selectable="isScheduleOrderSelectable"
                />
                <el-table-column label="重排状态" width="104" fixed="left" align="center">
                  <template #default="{ row }">
                    <span
                      v-if="!isScheduleOrderReplanable(row)"
                      class="schedule-order-pool__replan-block-reason"
                      role="status"
                      :aria-label="`不可重排：${getScheduleOrderReplanBlockReason(row)}`"
                    >
                      <Icon icon="ep:warning-filled" :size="13" aria-hidden="true" />
                      <span>不可重排</span>
                      <small>{{ getScheduleOrderReplanBlockReason(row) }}</small>
                    </span>
                    <span
                      v-else
                      class="schedule-order-pool__replan-available"
                      role="status"
                      aria-label="可重排"
                    >
                      <Icon icon="ep:circle-check-filled" :size="13" aria-hidden="true" />
                      可重排
                    </span>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('code')"
                  label="排产工单号"
                  prop="code"
                  :width="getScheduleOrderColumnWidthString('code', 180)"
                  v-bind="sortColumnAttrs('code')"
                >
                  <template #default="{ row }">
                    <span class="schedule-order-pool__main-table-text">{{ row.code || '--' }}</span>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('erpWorkOrderCode')"
                  label="来源生产订单号"
                  prop="erpWorkOrderCode"
                  :width="getScheduleOrderColumnWidthString('erpWorkOrderCode', 180)"
                  v-bind="sortColumnAttrs('erpWorkOrderCode')"
                >
                  <template #default="{ row }">
                    <div class="schedule-order-pool__work-order-ref">
                      <el-button
                        v-if="row.erpWorkOrderCode && checkPermi(['mes:pro-work-order:query'])"
                        link
                        type="primary"
                        class="schedule-order-pool__inline-link"
                        @click="openWorkOrder(row)"
                      >
                        {{ getScheduleOrderSourceCodeText(row) }}
                      </el-button>
                      <span v-else>{{ row.erpWorkOrderCode ? getScheduleOrderSourceCodeText(row) : '--' }}</span>
                      <el-tooltip
                        v-if="Number(row.blockingIssueCount || 0) > 0"
                        effect="dark"
                        placement="top"
                        :content="businessDisplayText(row.latestBlockingIssueMessage || '存在阻断问题')"
                      >
                        <span class="schedule-order-pool__blocking-reason">
                          阻断：{{ businessDisplayText(row.latestBlockingIssueMessage || '存在阻断问题') }}
                        </span>
                      </el-tooltip>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('productCode')"
                  label="产品编号"
                  prop="productCode"
                  :min-width="getScheduleOrderColumnMinWidthString('productCode', 120)"
                  v-bind="sortColumnAttrs('productCode')"
                >
                  <template #default="{ row }">
                    <span
                      :class="[
                        getScheduleOrderProductCodeClass(row),
                        'schedule-order-pool__main-table-text'
                      ]"
                    >
                      <ProductCodeLink :code="row.productCode" empty-text="--" />
                    </span>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('productName')"
                  label="产品名称"
                  prop="productName"
                  :min-width="getScheduleOrderColumnMinWidthString('productName', 150)"
                  v-bind="sortColumnAttrs('productName')"
                />
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('productSpecification')"
                  label="规格型号"
                  prop="productSpecification"
                  :min-width="getScheduleOrderColumnMinWidthString('productSpecification', 130)"
                  v-bind="sortColumnAttrs('productSpecification')"
                />
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('progressPercent')"
                  label="数量/进度"
                  prop="progressPercent"
                  :width="getScheduleOrderColumnWidthString('progressPercent', 170)"
                  v-bind="sortColumnAttrs('progressPercent')"
                >
                  <template #default="{ row }">
                    <div class="schedule-order-pool__quantity-progress">
                      <div class="schedule-order-pool__quantity-main">
                        <span>产品数量 {{ formatQuantity(row.quantity) }}</span>
                        <el-tooltip content="进度按工序累计量计算；本列按进度排序" placement="top">
                          <strong tabindex="0">{{ formatPercent(row.progressPercent) }}%</strong>
                        </el-tooltip>
                      </div>
                      <div>工序累计量 {{ formatQuantity(row.totalQuantity) }}</div>
                      <div>
                        <span v-if="row.manualFinished">已手工结束 · </span>实际已完成 {{ formatQuantity(row.completedQuantity) }} ·
                        未完成 {{ formatQuantity(row.uncompletedQuantity) }}
                      </div>
                      <el-progress
                        :percentage="normalizePercent(row.progressPercent)"
                        :show-text="false"
                        :stroke-width="6"
                      />
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('promiseDate')"
                  label="承诺交期"
                  prop="promiseDate"
                  :width="getScheduleOrderColumnWidthString('promiseDate', 130)"
                  align="center"
                  v-bind="sortColumnAttrs('promiseDate')"
                />
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('latestStartTime')"
                  label="最晚开工"
                  prop="latestStartTime"
                  :width="getScheduleOrderColumnWidthString('latestStartTime', 160)"
                  align="center"
                  v-bind="sortColumnAttrs('latestStartTime')"
                >
                  <template #default="{ row }">{{ formatDateTime(row.latestStartTime) }}</template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('plannedStartTime')"
                  label="计划开工"
                  prop="plannedStartTime"
                  :width="getScheduleOrderColumnWidthString('plannedStartTime', 160)"
                  align="center"
                  v-bind="sortColumnAttrs('plannedStartTime')"
                >
                  <template #default="{ row }">
                    <div class="schedule-order-pool__risk-cell">
                      <span :class="{ 'schedule-order-pool__risk-text': isStartRisk(row) }">
                        {{ formatDateTime(row.plannedStartTime) }}
                      </span>
                      <span
                        v-if="getStartRiskText(row)"
                        class="schedule-order-pool__risk-indicator schedule-order-pool__risk-indicator--critical"
                        role="status"
                        :aria-label="getStartRiskText(row)"
                      >
                        <Icon icon="ep:warning-filled" :size="13" aria-hidden="true" />
                        {{ getStartRiskText(row) }}
                      </span>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('plannedEndTime')"
                  label="计划完成"
                  prop="plannedEndTime"
                  :width="getScheduleOrderColumnWidthString('plannedEndTime', 160)"
                  align="center"
                  v-bind="sortColumnAttrs('plannedEndTime')"
                >
                  <template #default="{ row }">
                    <div class="schedule-order-pool__risk-cell">
                      <span :class="{ 'schedule-order-pool__warning-text': isDeliveryRisk(row) }">
                        {{ formatDateTime(row.plannedEndTime) }}
                      </span>
                      <span
                        v-if="getDeliveryRiskText(row)"
                        class="schedule-order-pool__risk-indicator"
                        role="status"
                        :aria-label="getDeliveryRiskText(row)"
                      >
                        <Icon icon="ep:warning-filled" :size="13" aria-hidden="true" />
                        {{ getDeliveryRiskText(row) }}
                      </span>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('priorityNo')"
                  label="优先级"
                  prop="priorityNo"
                  :width="getScheduleOrderColumnWidthString('priorityNo', 100)"
                  align="center"
                  v-bind="sortColumnAttrs({ key: 'priorityNo', sortable: 'custom' })"
                />
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('productionMaterialList')"
                  label="生产用料清单"
                  prop="productionMaterialList"
                  :min-width="getScheduleOrderColumnMinWidthString('productionMaterialList', 190)"
                  align="center"
                  v-bind="sortColumnAttrs('productionMaterialList')"
                >
                  <template #default="{ row }">
                    <el-link
                      v-if="row.productionMaterialListCount > 0 && checkPermi(['erp:production-material-list:query'])"
                      type="primary"
                      @click="handleOpenProductionMaterialList(row)"
                    >
                      {{
                        row.productionMaterialListSummary ||
                        `共 ${row.productionMaterialListCount} 张`
                      }}
                    </el-link>
                    <span v-else-if="row.productionMaterialListCount > 0">{{ row.productionMaterialListSummary || `共 ${row.productionMaterialListCount} 张` }}</span>
                    <el-tooltip
                      v-else
                      :content="MISSING_MATERIAL_LIST_HINT"
                      effect="dark"
                      placement="top"
                      popper-class="schedule-order-pool__missing-value-popper"
                    >
                      <span
                        class="schedule-order-pool__missing-value-hint schedule-order-pool__material-missing"
                        tabindex="0"
                        :aria-label="MISSING_MATERIAL_LIST_HINT"
                      >
                        <span>缺失</span>
                        <Icon icon="ep:question-filled" :size="14" aria-hidden="true" />
                      </span>
                    </el-tooltip>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('currentProcessName')"
                  label="当前工序"
                  prop="currentProcessName"
                  :min-width="getScheduleOrderColumnMinWidthString('currentProcessName', 170)"
                  v-bind="sortColumnAttrs('currentProcessName')"
                >
                  <template #default="{ row }">
                    <div v-if="row.currentProcessId" class="schedule-order-pool__current-process">
                      <el-button
                        v-if="row.routeId && row.currentRouteProcessId && canOpenBusinessLink(router, { name: 'MesProRouteEdit', params: { id: row.routeId } }, 'mes:pro-route:query')"
                        link
                        type="primary"
                        class="schedule-order-pool__inline-link"
                        @click="openCurrentProcessRouteDetail(row)"
                      >
                        {{
                          row.currentProcessName || row.currentProcessCode || row.currentProcessId
                        }}
                      </el-button>
                      <span v-else>{{
                        row.currentProcessName || row.currentProcessCode || row.currentProcessId
                      }}</span>
                      <span>{{ formatPercent(row.currentProcessProgressPercent) }}%</span>
                    </div>
                    <el-tooltip
                      v-else
                      :content="MISSING_CURRENT_PROCESS_HINT"
                      effect="dark"
                      placement="top"
                      popper-class="schedule-order-pool__missing-value-popper"
                    >
                      <span
                        class="schedule-order-pool__missing-value-hint schedule-order-pool__current-process-missing"
                        tabindex="0"
                        :aria-label="MISSING_CURRENT_PROCESS_HINT"
                      >
                        <span>-</span>
                        <Icon icon="ep:question-filled" :size="14" aria-hidden="true" />
                      </span>
                    </el-tooltip>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isScheduleOrderColumnVisible('createTime')"
                  label="创建时间"
                  prop="createTime"
                  :formatter="dateFormatter"
                  :width="getScheduleOrderColumnWidthString('createTime', 170)"
                  align="center"
                  v-bind="sortColumnAttrs('createTime')"
                />
                <el-table-column v-if="showRemovedScheduleOrders" label="删除信息" min-width="240">
                  <template #default="{ row }">
                    <div class="schedule-order-pool__removed-info">
                      <span>{{ formatDateTime(row.removedFromScheduleTime) }}</span>
                      <span>{{ row.removedFromScheduleReason || '-' }}</span>
                      <el-tag v-if="row.reentryBlocked" type="warning" effect="light">
                        已有生产记录，不可直接重新入池
                      </el-tag>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column label="操作" width="190" align="center" fixed="right">
                  <template #default="{ row }">
                    <div class="schedule-order-pool__row-actions">
                      <el-button link type="primary" @click="openProcessDialog(row)"
                        >查看</el-button
                      >
                      <el-button
                        v-if="!row.removedFromSchedule && row.frozen"
                        v-hasPermi="['mes:pro-schedule-order:update']"
                        link
                        type="primary"
                        @click="openUnfreezeDialog(row)"
                      >
                        解冻
                      </el-button>
                      <el-button
                        v-if="!row.removedFromSchedule && !row.frozen"
                        v-hasPermi="['mes:pro-schedule-order:update']"
                        link
                        type="primary"
                        @click="openPriorityDialog(row)"
                      >
                        调整
                      </el-button>
                      <el-button
                        v-if="!row.removedFromSchedule && !row.frozen"
                        v-hasPermi="['mes:pro-schedule-order:update']"
                        link
                        type="primary"
                        @click="openPromiseDateDialog(row)"
                      >
                        交期
                      </el-button>
                      <el-button
                        v-if="!row.removedFromSchedule && !row.frozen"
                        v-hasPermi="['mes:pro-schedule-order:update']"
                        link
                        type="warning"
                        @click="openFreezeDialog(row)"
                      >
                        冻结
                      </el-button>
                      <el-button
                        v-if="
                          !row.removedFromSchedule &&
                          !row.frozen &&
                          !row.manualFinished &&
                          row.status !== SCHEDULE_ORDER_STATUS_FINISHED
                        "
                        v-hasPermi="['mes:pro-schedule-order:manual-finish']"
                        link
                        type="success"
                        @click="openManualFinishDialog(row)"
                      >
                        完成
                      </el-button>
                      <el-button
                        v-if="!row.removedFromSchedule && !row.frozen && row.manualFinished"
                        v-hasPermi="['mes:pro-schedule-order:revoke-complete']"
                        link
                        type="danger"
                        :title="buildManualFinishTooltip(row)"
                        @click="openRevokeManualFinishDialog(row)"
                      >
                        撤销完成
                      </el-button>
                      <el-button
                        v-if="!row.removedFromSchedule"
                        v-hasPermi="['mes:pro-schedule-order:delete']"
                        data-testid="schedule-order-row-delete"
                        link
                        type="danger"
                        @click="openDeleteDialog(row)"
                      >
                        删除
                      </el-button>
                    </div>
                  </template>
                </el-table-column>
              </el-table>
            </template>
          </ScheduleOrderMainList>
        </el-tab-pane>
        <el-tab-pane label="来源工单" name="workOrderAdmission">
          <div class="schedule-order-pool__admission-tab">
            <UnifiedListTemplate
              class="schedule-order-pool__admission-template"
              table-key="mes.pro.scheduleOrder.admissionDiff"
              :query-model="workOrderAdmissionQueryParams"
              label-width="88px"
              :filter-definitions="[]"
              :show-quick-filter="false"
              :quick-filter-state="{}"
              :operator-options="[]"
              :show-multi-filter="true"
              :multi-filter-definitions="workOrderAdmissionMultiFilterDefinitions"
              :multi-filter-state="workOrderAdmissionMultiFilter.state"
              :show-multi-filter-operators="false"
              :columns="workOrderAdmissionColumns"
              :column-saving="workOrderAdmissionColumnSaving"
              :show-column-settings="false"
              :show-column-reset="false"
              :total="workOrderAdmissionTotal"
              :query-loading="workOrderAdmissionLoading"
              :pagination-layout="workOrderAdmissionLoading ? 'prev, pager, next' : 'total, sizes, prev, pager, next, jumper'"
              v-model:page="workOrderAdmissionQueryParams.pageNo"
              v-model:limit="workOrderAdmissionQueryParams.pageSize"
              @update:multi-filter-state="workOrderAdmissionMultiFilter.updateState"
              @multi-filter-query="workOrderAdmissionMultiFilter.applyMultiFilter"
              @multi-filter-reset="workOrderAdmissionMultiFilter.resetMultiFilter"
              @multi-filter-remove="workOrderAdmissionMultiFilter.removeCondition"
              @column-change="saveWorkOrderAdmissionColumnConfig"
              @column-reset="resetWorkOrderAdmissionColumnConfig"
              @pagination="getWorkOrderAdmissionList"
              server-filter
              :server-filter-query="getWorkOrderAdmissionList"
              :column-filter-definitions="listColumnFilterDefinitions0"
            >
              <template #actions>
                <div
                  class="schedule-order-pool__admission-actions schedule-order-pool__admission-bar"
                >
                  <el-button
                    type="primary"
                    :loading="workOrderAdmissionSaving"
                    :disabled="selectedWorkOrderDeleting"
                    @click="submitWorkOrderAdmission"
                  >
                    <Icon icon="ep:check" class="mr-5px" /> 加入
                  </el-button>
                  <el-button
                    v-if="hasErpWorkOrderCleanupPermission"
                    type="danger"
                    plain
                    :loading="selectedWorkOrderDeleting"
                    :disabled="selectedWorkOrders.length === 0 || workOrderAdmissionSaving || erpWorkOrderCleanupDeleting"
                    @click="deleteSelectedWorkOrders"
                  >
                    <Icon icon="ep:delete" class="mr-5px" /> 删除
                  </el-button>
                  <el-button
                    v-if="hasErpWorkOrderCleanupPermission"
                    type="danger"
                    plain
                    :disabled="erpWorkOrderCleanupDeleting || selectedWorkOrderDeleting"
                    @click="openErpCleanupPreview"
                  >
                    <Icon icon="ep:delete" class="mr-5px" /> 清理
                  </el-button>
                  <UserTableColumnSettings
                    class="schedule-order-pool__tab-column-settings"
                    :columns="workOrderAdmissionColumns"
                    :saving="workOrderAdmissionColumnSaving"
                    :show-reset="false"
                    @change="saveWorkOrderAdmissionColumnConfig"
                    @reset="resetWorkOrderAdmissionColumnConfig"
                  />
                </div>
              </template>

              <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
                <div class="schedule-order-pool__admission-table-shell">
                  <el-alert v-if="workOrderAdmissionLoadError" :title="workOrderAdmissionLoadError" type="error" :closable="false" show-icon />
                  <el-table
                    v-loading="workOrderAdmissionLoading"
                    data-user-table-column-explicit
                    data-user-table-key="mes.pro.scheduleOrder.admissionDiff"
                    class="schedule-order-pool__admission-table"
                    :data="resolveRows(workOrderAdmissionList)"
                    border
                    :stripe="true"
                    :show-overflow-tooltip="true"
                    row-key="workOrderId"
                    :height="scheduleOrderTableHeight"
                    style="width: 100%"
                    @selection-change="handleWorkOrderAdmissionSelectionChange"
                    @header-dragend="handleWorkOrderAdmissionHeaderDragend"
                    @sort-change="handleTemplateSortChange"
                  >
                    <el-table-column
                      type="selection"
                      width="48"
                      :selectable="(row) => hasErpWorkOrderCleanupPermission || isAdmissionRowSelectable(row)"
                    />
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('workOrderCode')"
                      fixed="left"
                      label="工单编码"
                      prop="workOrderCode"
                      :width="getWorkOrderAdmissionColumnWidthString('workOrderCode')"
                      :min-width="getWorkOrderAdmissionColumnMinWidthString('workOrderCode', 160)"
                      v-bind="sortColumnAttrs('workOrderCode')"
                    >
                      <template #default="{ row }">
                        <span
                          :class="[
                            getAdmissionWorkOrderCodeClass(row),
                            'schedule-order-pool__admission-cell-text'
                          ]"
                        >
                          <WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" empty-text="--" style="color: inherit" />
                        </span>
                      </template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('quantity')"
                      label="总数量（文本包含）"
                      prop="quantity"
                      :width="getWorkOrderAdmissionColumnWidthString('quantity', 110)"
                      align="right"
                      v-bind="sortColumnAttrs('quantity')"
                    >
                      <template #default="{ row }">{{ formatQuantity(row.quantity) }}</template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('requestDate')"
                      label="需求日期"
                      prop="requestDate"
                      :width="getWorkOrderAdmissionColumnWidthString('requestDate', 160)"
                      align="center"
                      v-bind="sortColumnAttrs('requestDate')"
                    >
                      <template #default="{ row }">{{ formatDateTime(row.requestDate) }}</template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('admissionStatus')"
                      label="入池状态"
                      prop="admissionStatus"
                      :width="getWorkOrderAdmissionColumnWidthString('admissionStatus', 120)"
                      align="center"
                      v-bind="sortColumnAttrs('admissionStatus')"
                    >
                      <template #default="{ row }">
                        <el-tag
                          :type="getAdmissionStatusTag(row.admissionStatus, row.severity)"
                          effect="light"
                        >
                          {{ getAdmissionStatusText(row.admissionStatus) }}
                        </el-tag>
                      </template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('productCode')"
                      label="产品编号"
                      prop="productCode"
                      :width="getWorkOrderAdmissionColumnWidthString('productCode')"
                      :min-width="getWorkOrderAdmissionColumnMinWidthString('productCode', 130)"
                      v-bind="sortColumnAttrs('productCode')"
                    >
                      <template #default="{ row }">
                        <span
                          :class="[
                            getAdmissionProductCodeClass(row),
                            'schedule-order-pool__admission-cell-text'
                          ]"
                        >
                          <ProductCodeLink :code="row.productCode" empty-text="--" />
                        </span>
                      </template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('productName')"
                      label="产品名称"
                      prop="productName"
                      :width="getWorkOrderAdmissionColumnWidthString('productName')"
                      :min-width="getWorkOrderAdmissionColumnMinWidthString('productName', 150)"
                      v-bind="sortColumnAttrs('productName')"
                    >
                      <template #default="{ row }">
                        <span class="schedule-order-pool__admission-cell-text">{{
                          row.productName || '--'
                        }}</span>
                      </template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('productSpecification')"
                      label="规格型号"
                      prop="productSpecification"
                      :width="getWorkOrderAdmissionColumnWidthString('productSpecification')"
                      :min-width="
                        getWorkOrderAdmissionColumnMinWidthString('productSpecification', 140)
                      "
                      v-bind="sortColumnAttrs('productSpecification')"
                    >
                      <template #default="{ row }">
                        <span class="schedule-order-pool__admission-cell-text">
                          {{ row.productSpecification || '--' }}
                        </span>
                      </template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('analysis')"
                      label="分析"
                      prop="analysis"
                      :width="getWorkOrderAdmissionColumnWidthString('analysis', 220)"
                      :min-width="getWorkOrderAdmissionColumnMinWidthString('analysis', 180)"
                      align="center"
                      v-bind="sortColumnAttrs('analysis')"
                    >
                      <template #default="{ row }">
                        <span
                          :class="[
                            'schedule-order-pool__admission-analysis',
                            row.selectable
                              ? 'schedule-order-pool__admission-analysis--ready'
                              : 'schedule-order-pool__admission-analysis--blocked'
                          ]"
                          role="status"
                          :aria-label="
                            row.selectable
                              ? '可加入'
                              : `不能加入：${businessDisplayText(row.message || getReasonCodeText(row.reasonCode))}`
                          "
                        >
                          <Icon
                            :icon="row.selectable ? 'ep:circle-check-filled' : 'ep:warning-filled'"
                            :size="14"
                            aria-hidden="true"
                          />
                          <span>{{
                            row.selectable
                              ? '可加入'
                              : businessDisplayText(row.message || getReasonCodeText(row.reasonCode))
                          }}</span>
                        </span>
                        <el-button
                          v-if="isMissingRouteRow(row)"
                          link
                          type="primary"
                          size="small"
                          class="schedule-order-pool__route-binding-button"
                          :loading="routeBindingSavingWorkOrderId === row.workOrderId"
                          @click.stop="openRouteBindingDialog(row)"
                        >
                          <Icon icon="ep:link" class="mr-2px" /> 绑定路线
                        </el-button>
                      </template>
                    </el-table-column>

                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('message')"
                      label="不可排原因"
                      prop="message"
                      :min-width="getWorkOrderAdmissionColumnMinWidthString('message', 240)"
                      v-bind="sortColumnAttrs('message')"
                    >
                      <template #default="{ row }">
                        <div
                          class="schedule-order-pool__reason-cell schedule-order-pool__admission-message-cell"
                        >
                          <el-tag
                            v-if="row.reasonCode"
                            :type="getAdmissionStatusTag(row.admissionStatus, row.severity)"
                            effect="plain"
                            size="small"
                          >
                            {{ getReasonCodeText(row.reasonCode) }}
                          </el-tag>
                          <span
                            :class="[
                              'schedule-order-pool__admission-cell-text',
                              { 'schedule-order-pool__risk-text': row.severity === 'BLOCKED' }
                            ]"
                          >
                            {{ businessDisplayText(row.message || getReasonCodeText(row.reasonCode)) }}
                          </span>
                        </div>
                      </template>
                    </el-table-column>
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('ownerRole')"
                      label="建议处理"
                      prop="ownerRole"
                      :width="getWorkOrderAdmissionColumnWidthString('ownerRole', 120)"
                      v-bind="sortColumnAttrs('ownerRole')"
                    />
                    <el-table-column
                      v-if="isWorkOrderAdmissionColumnVisible('operation')"
                      label="操作"
                      prop="operation"
                      :width="getWorkOrderAdmissionColumnWidthString('operation', 190)"
                      align="center"
                    >
                      <template #default="{ row }">
                        <template v-if="row.actions?.length">
                          <template v-for="action in row.actions" :key="action.actionLabel">
                            <el-button
                              v-if="canOpenIssueAction(action)"
                              link
                              type="primary"
                              @click="openIssueAction(action)"
                            >
                              {{ action.actionLabel }}
                            </el-button>
                            <el-tag v-else type="info" effect="light"
                              >缺失权限 {{ action.requiredPermission }}</el-tag
                            >
                          </template>
                        </template>
                        <span v-else>-</span>
                      </template>
                    </el-table-column>
                  </el-table>
                </div>
              </template>
            </UnifiedListTemplate>
          </div>
        </el-tab-pane>
      </el-tabs>

      <Dialog v-model="scheduleOrderExportVisible" title="导出排产工单" width="520px">
        <div class="schedule-order-pool__export-dialog">
          <div class="schedule-order-pool__export-hint">
            默认导出当前列表可见业务列，可按需取消不需要的列。
          </div>
          <el-checkbox-group
            v-model="scheduleOrderExportColumns"
            class="schedule-order-pool__export-columns"
          >
            <el-checkbox
              v-for="column in scheduleOrderExportColumnOptions"
              :key="column.key"
              :label="column.key"
            >
              {{ column.label }}
            </el-checkbox>
          </el-checkbox-group>
        </div>
        <template #footer>
          <el-button @click="scheduleOrderExportVisible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="scheduleOrderExporting"
            @click="submitScheduleOrderExport"
          >
            导出
          </el-button>
        </template>
      </Dialog>
    </ContentWrap>

    <Dialog v-model="routeBindingDialogVisible" title="为产品绑定工艺路线" width="620px">
      <el-form label-width="96px">
        <el-form-item label="产品编号">
          <span><ProductCodeLink v-if="routeBindingTarget?.productCode" :code="routeBindingTarget.productCode" /><span v-else>{{ routeBindingTarget?.productId || '--' }}</span></span>
        </el-form-item>
        <el-form-item label="产品名称">
          <span>{{ routeBindingTarget?.productName || '--' }}</span>
        </el-form-item>
        <el-form-item label="工艺路线" required>
          <el-select
            v-model="routeBindingRouteId"
            class="!w-full"
            filterable
            clearable
            :loading="routeBindingOptionsLoading"
            :disabled="routeBindingOptionsLoading || routeBindingSaving"
            placeholder="请选择工艺路线"
          >
            <el-option
              v-for="routeOption in routeBindingRouteOptions"
              :key="routeOption.id"
              :label="formatRouteBindingOptionLabel(routeOption)"
              :value="routeOption.id"
            />
          </el-select>
          <el-alert
            v-if="routeBindingOptionsError"
            class="mt-8px"
            type="error"
            :closable="false"
            :title="routeBindingOptionsError"
          />
          <el-empty
            v-else-if="!routeBindingOptionsLoading && routeBindingRouteOptions.length === 0"
            description="暂无可选择的工艺路线"
            :image-size="60"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="routeBindingSaving" @click="routeBindingDialogVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="routeBindingSaving"
          :disabled="routeBindingOptionsLoading || !routeBindingRouteId"
          @click="submitRouteBinding"
        >
          保存并刷新
        </el-button>
      </template>
    </Dialog>

    <Dialog v-model="priorityDialogVisible" title="调整排产工单" width="500px">
      <el-form label-width="88px">
        <el-form-item label="排产工单号">
          <span>{{ priorityTarget?.code || '-' }}</span>
        </el-form-item>
        <el-form-item label="来源生产订单号">
          <WorkOrderCodeLink :code="priorityTarget?.erpWorkOrderCode" empty-text="-" />
        </el-form-item>
        <el-form-item label="当前优先级">
          <span>{{ priorityTarget?.priorityNo || 1 }}</span>
        </el-form-item>
        <el-form-item label="当前交期">
          <span>{{ priorityTarget?.promiseDate || '-' }}</span>
        </el-form-item>
        <el-form-item label="当前开工">
          <span>{{ formatDateTime(priorityTarget?.plannedStartTime) }}</span>
        </el-form-item>
        <el-form-item label="新优先级">
          <el-input-number
            v-model="priorityForm.priorityNo"
            :min="1"
            :max="2147483647"
            :step="1"
            :precision="0"
            aria-label="新优先级"
            controls-position="right"
            class="!w-180px"
          />
          <span class="ml-8px">范围 1 至 2147483647，数字越小越优先；超出范围会自动修正到边界值。</span>
        </el-form-item>
        <el-form-item label="承诺交期">
          <el-date-picker
            v-model="priorityForm.promiseDate"
            placeholder="可选，留空保持原值"
            value-format="YYYY-MM-DD"
            type="date"
            class="!w-220px"
          />
        </el-form-item>
        <el-form-item label="计划开工">
          <el-date-picker
            v-model="priorityForm.plannedStartTime"
            placeholder="可选，留空保持原值"
            value-format="YYYY-MM-DD HH:mm:ss"
            type="datetime"
            class="!w-220px"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="priorityDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="prioritySaving" @click="submitPriorityAdjust">
          保存
        </el-button>
      </template>
    </Dialog>

    <Dialog v-model="promiseDateDialogVisible" title="设置承诺交期" width="460px">
      <el-form label-width="88px">
        <el-form-item label="排产工单号">
          <span>{{ promiseDateTarget?.code || '-' }}</span>
        </el-form-item>
        <el-form-item label="来源生产订单号">
          <WorkOrderCodeLink :code="promiseDateTarget?.erpWorkOrderCode" empty-text="-" />
        </el-form-item>
        <el-form-item label="当前交期">
          <span>{{ promiseDateTarget?.promiseDate || '-' }}</span>
        </el-form-item>
        <el-form-item label="承诺交期">
          <el-date-picker
            v-model="promiseDateForm.promiseDate"
            value-format="YYYY-MM-DD"
            type="date"
            class="!w-220px"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="promiseDateDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="promiseDateSaving" @click="submitPromiseDateReset">
          保存
        </el-button>
      </template>
    </Dialog>

    <Dialog v-model="freezeDialogVisible" title="冻结排产工单" width="460px">
      <el-form label-width="88px">
        <el-form-item label="排产工单号">
          <span>{{ batchActionRows.map((item) => item.code).join('，') || '-' }}</span>
        </el-form-item>
        <el-form-item label="冻结原因">
          <el-input v-model="batchActionReason" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="freezeDialogVisible = false">取消</el-button>
        <el-button type="warning" :loading="batchActionSaving" @click="submitScheduleOrderFreeze">
          冻结
        </el-button>
      </template>
    </Dialog>

    <Dialog v-model="unfreezeDialogVisible" title="解冻排产工单" width="460px">
      <el-form label-width="88px">
        <el-form-item label="排产工单号">
          <span>{{ batchActionRows.map((item) => item.code).join('，') || '-' }}</span>
        </el-form-item>
        <el-form-item label="解冻原因">
          <el-input v-model="batchActionReason" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="unfreezeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchActionSaving" @click="submitScheduleOrderUnfreeze">
          解冻
        </el-button>
      </template>
    </Dialog>

    <Dialog v-model="deleteDialogVisible" title="删除排产工单" width="520px">
      <el-form v-loading="deleteImpactLoading" label-width="104px">
        <el-form-item label="排产工单号">
          <span>{{ batchActionRows.map((item) => item.code).join('，') || '-' }}</span>
        </el-form-item>
        <el-form-item label="当前状态">
          <span>{{ getScheduleOrderStatusText(deleteImpact?.status) }}</span>
        </el-form-item>
        <el-form-item label="生产进度">
          <span>{{ formatPercent(deleteImpact?.progressPercent) }}%</span>
        </el-form-item>
        <el-form-item label="影响范围">
          <span>
            待取消任务 {{ deleteImpact?.pendingTaskCount ?? 0 }} 个，生产中任务
            {{ deleteImpact?.inProgressTaskCount ?? 0 }} 个，已完成任务
            {{ deleteImpact?.finishedTaskCount ?? 0 }} 个，正式报工
            {{ deleteImpact?.feedbackCount ?? 0 }} 条，活跃订单
            {{ deleteImpact?.activeOrderCount ?? 0 }} 个
          </span>
        </el-form-item>
        <el-alert
          class="mb-12px"
          type="warning"
          :closable="false"
          show-icon
          :title="`未开始的排产任务将被取消（${deleteImpact?.pendingTaskCount ?? 0} 个）`"
        />
        <el-form-item label="删除原因">
          <el-input v-model="batchActionReason" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deleteDialogVisible = false">取消</el-button>
        <el-button
          type="danger"
          :loading="batchActionSaving"
          :disabled="deleteImpactLoading || !deleteImpact?.updateTime"
          @click="submitScheduleOrderDelete"
        >
          删除
        </el-button>
      </template>
    </Dialog>

    <Dialog
      v-model="manualFinishDialogVisible"
      :title="manualFinishDialogMode === 'MANUAL_FINISH' ? '排产工单完成' : '撤销排产工单完成'"
      width="460px"
    >
      <el-alert
        v-if="manualFinishDialogMode === 'MANUAL_FINISH'"
        class="mb-16px"
        type="warning"
        :closable="false"
        show-icon
        title="手工结束只关闭工单，实际报工数量和生产进度保持真实记录，可撤销结束。"
      />
      <el-alert
        v-else
        class="mb-16px"
        type="info"
        :closable="false"
        show-icon
        title="撤销后将根据真实工序进度恢复汇总状态。"
      />
      <el-form label-width="128px">
        <el-form-item label="排产工单号">
          <span>{{ manualFinishTarget?.code || '-' }}</span>
        </el-form-item>
        <el-form-item label="来源生产订单号">
          <WorkOrderCodeLink :code="manualFinishTarget?.erpWorkOrderCode" empty-text="-" />
        </el-form-item>
        <el-form-item
          :label="manualFinishDialogMode === 'MANUAL_FINISH' ? '完成原因' : '撤销完成原因'"
        >
          <el-input
            v-model="manualFinishReason"
            type="textarea"
            :rows="3"
            maxlength="500"
            :placeholder="
              manualFinishDialogMode === 'MANUAL_FINISH' ? '请填写完成原因' : '请填写撤销完成原因'
            "
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="manualFinishDialogVisible = false">取消</el-button>
        <el-button
          :type="manualFinishDialogMode === 'MANUAL_FINISH' ? 'success' : 'danger'"
          :loading="manualFinishSaving"
          @click="submitManualFinishAction"
        >
          {{ manualFinishDialogMode === 'MANUAL_FINISH' ? '完成' : '撤销完成' }}
        </el-button>
      </template>
    </Dialog>

    <ScheduleOrderProcessDetail v-model="processDialogVisible">
      <el-alert v-if="processError" :title="processError" type="error" :closable="false" show-icon />
      <el-button v-if="processError && currentScheduleOrder" class="my-12px" @click="openProcessDialog(currentScheduleOrder)">重新加载工序</el-button>
      <div v-if="currentScheduleOrder" class="schedule-order-pool__dialog-actions">
        <el-button @click="openDailyCompareDialog(currentScheduleOrder)">报工对比</el-button>

      </div>
      <el-alert
        v-if="currentScheduleOrder?.manualFinished"
        class="mb-12px"
        type="warning"
        :closable="false"
        show-icon
        title="该工单已手工结束；汇总和工序均展示真实生产进度，可撤销结束。"
      />
      <UnifiedListTemplate
        :reset-filters="processRouteQuickFilter.resetQuickFilter"
        table-key="mes.pro.scheduleOrder.processRoute"
        :query-model="processRouteQuickFilterParams"
        :filter-definitions="processRouteQuickFilterDefinitions"
        :show-quick-filter-label="false"
        :quick-filter-state="processRouteQuickFilter.state"
        :selected-filter-definition="processRouteQuickFilter.selectedDefinition.value"
        :operator-options="processRouteQuickFilter.operatorOptions.value"
        :columns="processRouteColumns"
        :column-saving="processRouteColumnSaving"
        :total="processRouteFilteredTotal"
        v-model:page="processRouteQuickFilterParams.pageNo"
        v-model:limit="processRouteQuickFilterParams.pageSize"
        @update:quick-filter-state="processRouteQuickFilter.updateState"
        @quick-filter-query="processRouteQuickFilter.applyQuickFilter"
        @column-change="saveProcessRouteColumnConfig"
        @pagination="handleProcessRoutePagination"
        :filter-rows="processRouteMatchedList"
        :column-filter-definitions="listColumnFilterDefinitions3"
      >
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
          <div class="schedule-order-pool__process-dialog-table">
            <el-table
              class="schedule-order-pool__process-summary-table"
              data-user-table-column-explicit
              data-user-table-key="mes.pro.scheduleOrder.processRoute"
              v-loading="processLoading"
              :data="resolveRows(processRouteFilteredList)"
              :empty-text="processLoading ? '正在加载工序' : processError ? '加载失败，无法确认工序数据' : '该工单暂无工序'"
              max-height="calc(100vh - 292px)"
              :stripe="true"
              :show-overflow-tooltip="true"
              :row-class-name="getProcessProgressRowClass"
              row-key="id"
              @header-dragend="handleProcessRouteHeaderDragend"
              @sort-change="handleTemplateSortChange"
            >
              <el-table-column
                v-if="isProcessRouteColumnVisible('expand')"
                type="expand"
                column-key="expand"
                :width="getProcessRouteColumnWidthString('expand', 44)"
              >
                <template #default="{ row }">
                  <div class="schedule-order-pool__capacity-snapshot">
                    <div class="schedule-order-pool__capacity-snapshot-title">
                      产能快照
                      <span>{{ getProcessCapacityModeText(row.capacityMode) }}</span>
                    </div>
                    <div class="schedule-order-pool__capacity-snapshot-grid">
                      <span>路线版本编号</span>
                      <strong>{{ row.routeVersionId ?? '未提供' }}</strong>
                      <span>生产系数</span>
                      <strong>{{ row.productionQuantityFactor ?? '未提供' }}</strong>
                      <span>策略</span>
                      <strong>{{ getProcessCapacityModeText(row.capacityMode) }}</strong>
                      <span>来源</span>
                      <strong>{{ getCapacitySourceText(row.capacitySource) }}</strong>
                      <span>小时产能</span>
                      <strong>{{ formatCapacityIntegerNumber(row.hourlyCapacityTotal) }}</strong>
                      <span>班次产能</span>
                      <strong>{{ formatCapacityIntegerNumber(row.shiftCapacityTotal) }}</strong>
                    </div>
                    <div
                      v-if="getProcessResourceRows(row).length > 0"
                      class="schedule-order-pool__capacity-snapshot-resources"
                    >
                      <el-tag
                        v-for="(resource, index) in getProcessResourceRows(row)"
                        :key="
                          resource.workstationId ||
                          resource.workstationCode ||
                          resource.workstationName ||
                          index
                        "
                        effect="light"
                        size="small"
                      >
                        {{
                          resource.workstationName ||
                          resource.workstationCode ||
                          resource.workstationId
                        }}
                        · {{ getCapacitySourceText(resource.resourceType) }} ·
                        {{ formatCapacityIntegerNumber(resource.hourlyCapacity) }}/h
                      </el-tag>
                    </div>
                  </div>
                  <div class="schedule-order-pool__feedback-history">
                    <div class="schedule-order-pool__feedback-history-title">
                      历史报工明细
                      <span>共 {{ row.feedbackCount || 0 }} 次</span>
                    </div>
                    <UnifiedListTemplate
                      class="schedule-order-pool__feedback-history-list"
                      table-key="mes.pro.scheduleOrder.feedbackHistory"
                      :query-model="feedbackHistoryTemplateQueryModel"
                      :filter-definitions="feedbackHistoryQuickFilterDefinitions"
                      :quick-filter-state="feedbackHistoryQuickFilterState"
                      :operator-options="feedbackHistoryOperatorOptions"
                      :columns="feedbackHistoryColumns"
                      :show-query-form="true"
                      :show-column-settings="false"
                      :total="0"
                      :page="1"
                      :limit="20"
                      :filter-rows="row.feedbackHistoryList || []"
                    >
                      <template #table="{ resolveRows }">
                        <el-table
                          :data="resolveRows(row.feedbackHistoryList || [])"
                          data-user-table-column-explicit
                          data-user-table-key="mes.pro.scheduleOrder.feedbackHistory"
                          border
                          :stripe="true"
                          :show-overflow-tooltip="true"
                          size="small"
                          row-key="id"
                          empty-text="暂无报工记录"
                          @header-dragend="handleFeedbackHistoryHeaderDragend"
                        >
                          <el-table-column
                            label="报工单号"
                            prop="code"
                            :width="getFeedbackHistoryColumnWidthString('code', 160)"
                            :min-width="getFeedbackHistoryColumnMinWidthString('code', 140)"
                          >
                            <template #default="{ row: feedback }">{{
                              feedback.code || '-'
                            }}</template>
                          </el-table-column>
                          <el-table-column
                            label="报工时间"
                            prop="feedbackTime"
                            :width="getFeedbackHistoryColumnWidthString('feedbackTime', 170)"
                            :min-width="getFeedbackHistoryColumnMinWidthString('feedbackTime', 150)"
                            align="center"
                          >
                            <template #default="{ row: feedback }">
                              {{ formatDateTime(feedback.feedbackTime) }}
                            </template>
                          </el-table-column>
                          <el-table-column
                            label="本次数量"
                            prop="feedbackQuantity"
                            :width="getFeedbackHistoryColumnWidthString('feedbackQuantity', 110)"
                            :min-width="
                              getFeedbackHistoryColumnMinWidthString('feedbackQuantity', 96)
                            "
                            align="right"
                          >
                            <template #default="{ row: feedback }">
                              {{ formatQuantity(feedback.feedbackQuantity) }}
                            </template>
                          </el-table-column>
                          <el-table-column
                            label="合格数"
                            prop="qualifiedQuantity"
                            :width="getFeedbackHistoryColumnWidthString('qualifiedQuantity', 100)"
                            :min-width="
                              getFeedbackHistoryColumnMinWidthString('qualifiedQuantity', 88)
                            "
                            align="right"
                          >
                            <template #default="{ row: feedback }">
                              {{ formatQuantity(feedback.qualifiedQuantity) }}
                            </template>
                          </el-table-column>
                          <el-table-column
                            label="报工人"
                            prop="feedbackUserNickname"
                            :width="
                              getFeedbackHistoryColumnWidthString('feedbackUserNickname', 120)
                            "
                            :min-width="
                              getFeedbackHistoryColumnMinWidthString('feedbackUserNickname', 104)
                            "
                          >
                            <template #default="{ row: feedback }">
                              {{ feedback.feedbackUserNickname || feedback.feedbackUserId || '-' }}
                            </template>
                          </el-table-column>
                        </el-table>
                      </template>
                    </UnifiedListTemplate>
                  </div>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('processCode')"
                label="工序编号"
                prop="processCode"
                :width="getProcessRouteColumnWidthString('processCode', 112)"
                :min-width="getProcessRouteColumnMinWidthString('processCode', 104)"
                v-bind="sortColumnAttrs('processCode')"
              ><template #default="{ row }"><ProcessCodeLink :code="row.processCode" /></template></el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('processName')"
                label="工序名称"
                prop="processName"
                :width="getProcessRouteColumnWidthString('processName', 152)"
                :min-width="getProcessRouteColumnMinWidthString('processName', 136)"
                v-bind="sortColumnAttrs('processName')"
              />
              <el-table-column
                v-if="isProcessRouteColumnVisible('capacityMode')"
                label="排产策略"
                prop="capacityMode"
                :width="getProcessRouteColumnWidthString('capacityMode', 112)"
                :min-width="getProcessRouteColumnMinWidthString('capacityMode', 104)"
                align="center"
                v-bind="sortColumnAttrs('capacityMode')"
              >
                <template #default="{ row }">
                  <el-tag effect="light" size="small">
                    {{ getProcessCapacityModeText(row.capacityMode) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('hourlyCapacityTotal')"
                label="小时产能"
                prop="hourlyCapacityTotal"
                :width="getProcessRouteColumnWidthString('hourlyCapacityTotal', 104)"
                :min-width="getProcessRouteColumnMinWidthString('hourlyCapacityTotal', 96)"
                align="right"
                v-bind="sortColumnAttrs('hourlyCapacityTotal')"
              >
                <template #default="{ row }">{{
                  formatCapacityIntegerNumber(row.hourlyCapacityTotal)
                }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('capacitySource')"
                label="产能来源"
                prop="capacitySource"
                :width="getProcessRouteColumnWidthString('capacitySource', 104)"
                :min-width="getProcessRouteColumnMinWidthString('capacitySource', 96)"
                align="center"
                v-bind="sortColumnAttrs('capacitySource')"
              >
                <template #default="{ row }">{{
                  getCapacitySourceText(row.capacitySource)
                }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('shiftCapacityTotal')"
                label="班次产能"
                prop="shiftCapacityTotal"
                :width="getProcessRouteColumnWidthString('shiftCapacityTotal', 104)"
                :min-width="getProcessRouteColumnMinWidthString('shiftCapacityTotal', 96)"
                align="right"
                v-bind="sortColumnAttrs('shiftCapacityTotal')"
              >
                <template #default="{ row }">{{
                  formatCapacityIntegerNumber(row.shiftCapacityTotal)
                }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('plannedQuantity')"
                label="需要多少个"
                prop="plannedQuantity"
                :width="getProcessRouteColumnWidthString('plannedQuantity', 104)"
                :min-width="getProcessRouteColumnMinWidthString('plannedQuantity', 96)"
                align="right"
                v-bind="sortColumnAttrs('plannedQuantity')"
              >
                <template #default="{ row }">
                  <div>{{ formatQuantity(row.plannedQuantity) }}</div>
                  <div v-if="wholePieceScheduleHint(row.remainingQuantity)" class="text-xs text-secondary">
                    {{ wholePieceScheduleHint(row.remainingQuantity) }}
                  </div>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('effectiveCompletedQuantity')"
                label="做了多少个"
                prop="effectiveCompletedQuantity"
                :width="getProcessRouteColumnWidthString('effectiveCompletedQuantity', 104)"
                :min-width="getProcessRouteColumnMinWidthString('effectiveCompletedQuantity', 96)"
                align="right"
                v-bind="sortColumnAttrs('effectiveCompletedQuantity')"
              >
                <template #default="{ row }">{{
                  formatQuantity(row.effectiveCompletedQuantity)
                }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('status')"
                label="状态"
                prop="status"
                :width="getProcessRouteColumnWidthString('status', 96)"
                :min-width="getProcessRouteColumnMinWidthString('status', 88)"
                align="center"
                v-bind="sortColumnAttrs('status')"
              >
                <template #default="{ row }">
                  <el-tag :type="getProcessProgressStatusTag(row)" effect="light">
                    {{ getProcessProgressStatusText(row) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('shiftStatus')"
                label="班次状态"
                prop="shiftStatus"
                :width="getProcessRouteColumnWidthString('shiftStatus', 104)"
                :min-width="getProcessRouteColumnMinWidthString('shiftStatus', 96)"
                align="center"
                v-bind="sortColumnAttrs('shiftStatus')"
              >
                <template #default="{ row }">
                  <el-tag
                    size="small"
                    :type="getProcessRouteShiftStatusText(row) === '夜班' ? 'warning' : 'success'"
                  >
                    {{ getProcessRouteShiftStatusText(row) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('feedbackCount')"
                label="报工次数"
                prop="feedbackCount"
                :width="getProcessRouteColumnWidthString('feedbackCount', 88)"
                :min-width="getProcessRouteColumnMinWidthString('feedbackCount', 80)"
                align="right"
                v-bind="sortColumnAttrs('feedbackCount')"
              >
                <template #default="{ row }">{{ row.feedbackCount || 0 }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('latestFeedbackTime')"
                label="最近报工时间"
                prop="latestFeedbackTime"
                :width="getProcessRouteColumnWidthString('latestFeedbackTime', 146)"
                :min-width="getProcessRouteColumnMinWidthString('latestFeedbackTime', 136)"
                align="center"
                v-bind="sortColumnAttrs('latestFeedbackTime')"
              >
                <template #default="{ row }">{{ formatDateTime(row.latestFeedbackTime) }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProcessRouteColumnVisible('estimatedCompletionTime')"
                label="预计结束"
                prop="estimatedCompletionTime"
                :width="getProcessRouteColumnWidthString('estimatedCompletionTime', 156)"
                :min-width="getProcessRouteColumnMinWidthString('estimatedCompletionTime', 146)"
                align="center"
                v-bind="sortColumnAttrs('estimatedCompletionTime')"
              >
                <template #default="{ row }">{{
                  getProcessRouteEstimatedCompletionTime(row)
                }}</template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </UnifiedListTemplate>
    </ScheduleOrderProcessDetail>

    <Dialog v-model="dailyCompareDialogVisible" title="报工计划对比" width="920px">
      <div class="schedule-order-pool__compare-toolbar">
        <el-input v-model="dailyCompareStartDate" type="date" aria-label="开始日期" class="!w-160px" />
        <span>至</span>
        <el-input v-model="dailyCompareEndDate" type="date" aria-label="结束日期" class="!w-160px" />
        <el-button type="primary" @click="loadDailyCompare">
          <Icon icon="ep:search" class="mr-5px" /> 查询
        </el-button>
      </div>
      <UnifiedListTemplate
        table-key="mes.pro.scheduleOrder.dailyCompare"
        :query-model="scheduleOrderViewListQueryModel"
        :filter-definitions="scheduleOrderViewListFilterDefinitions"
        :quick-filter-state="scheduleOrderViewListQuickFilterState"
        :operator-options="scheduleOrderViewListOperatorOptions"
        :columns="dailyCompareColumns"
        :show-query-form="true"
        :show-column-settings="false"
        :total="0"
        :page="1"
        :limit="20"
        :filter-rows="dailyCompareList"
        :column-filter-definitions="listColumnFilterDefinitions5"
      >
        <template #table="{ resolveRows }">
          <el-table
            v-loading="dailyCompareLoading"
            :data="resolveRows(dailyCompareList)"
            data-user-table-column-explicit
            data-user-table-key="mes.pro.scheduleOrder.dailyCompare"
            border
            :stripe="true"
            :show-overflow-tooltip="true"
            :row-key="getDailyCompareRowKey"
            empty-text="暂无报工计划对比"
            @header-dragend="handleDailyCompareHeaderDragend"
          >
            <el-table-column label="排产工单号" min-width="170">
              <template #default>{{ currentScheduleOrder?.code }}</template>
            </el-table-column>
            <el-table-column label="工序" min-width="200">
              <template #default="{ row }">{{ getDailyCompareProcessText(row) }}</template>
            </el-table-column>
            <el-table-column
              v-if="isDailyCompareColumnVisible('planDate')"
              label="日期"
              prop="planDate"
              :width="getDailyCompareColumnWidthString('planDate', 130)"
              :min-width="getDailyCompareColumnMinWidthString('planDate', 118)"
              align="center"
            />
            <el-table-column
              v-if="isDailyCompareColumnVisible('plannedQuantity')"
              label="计划数量"
              prop="plannedQuantity"
              :width="getDailyCompareColumnWidthString('plannedQuantity', 130)"
              :min-width="getDailyCompareColumnMinWidthString('plannedQuantity', 112)"
              align="right"
            >
              <template #default="{ row }">{{ formatQuantity(row.plannedQuantity) }}</template>
            </el-table-column>
            <el-table-column
              v-if="isDailyCompareColumnVisible('actualQuantity')"
              label="实际报工"
              prop="actualQuantity"
              :width="getDailyCompareColumnWidthString('actualQuantity', 130)"
              :min-width="getDailyCompareColumnMinWidthString('actualQuantity', 112)"
              align="right"
            >
              <template #default="{ row }">{{ formatQuantity(row.actualQuantity) }}</template>
            </el-table-column>
            <el-table-column
              v-if="isDailyCompareColumnVisible('diffQuantity')"
              label="差异"
              prop="diffQuantity"
              :width="getDailyCompareColumnWidthString('diffQuantity', 130)"
              :min-width="getDailyCompareColumnMinWidthString('diffQuantity', 112)"
              align="right"
            >
              <template #default="{ row }">
                <span :class="getDailyCompareDiffClass(row.diffQuantity)">
                  {{ formatQuantity(row.diffQuantity) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isDailyCompareColumnVisible('status')"
              label="状态"
              prop="status"
              :width="getDailyCompareColumnWidthString('status', 120)"
              :min-width="getDailyCompareColumnMinWidthString('status', 104)"
              align="center"
            >
              <template #default="{ row }">
                <el-tag :type="isFutureDailyPlan(row) ? 'info' : getDailyCompareStatusTag(row.status)" effect="light">
                  {{ getDailyCompareDisplayStatus(row) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isDailyCompareColumnVisible('remark')"
              label="偏差说明"
              prop="remark"
              :width="getDailyCompareColumnWidthString('remark')"
              :min-width="getDailyCompareColumnMinWidthString('remark', 220)"
            />
          </el-table>
        </template>
      </UnifiedListTemplate>
    </Dialog>

    <el-dialog
      v-model="erpWorkOrderCleanupDialogVisible"
      title="来源工单全量清理预检结果"
      width="900px"
      :close-on-click-modal="false"
      :close-on-press-escape="!erpWorkOrderCleanupDeleting"
      :show-close="!erpWorkOrderCleanupDeleting"
    >
      <el-alert v-if="erpWorkOrderCleanupAnalyzing" title="正在核对全部工单与数据来源，可能需要数分钟，请等待；尚未执行删除。" type="info" :closable="false" show-icon />
      <el-alert v-if="erpWorkOrderCleanupError && !erpWorkOrderCleanupPreview" :title="erpWorkOrderCleanupError" type="error" :closable="false" show-icon />
      <template v-if="erpWorkOrderCleanupPreview">
        <el-alert
          :title="`已核对 ${erpWorkOrderCleanupPreview.analyzedCount} 个来源工单，发现 ${erpWorkOrderCleanupPreview.missingWorkOrders.length} 个在当前来源系统中不存在；其中 ${erpWorkOrderCleanupDeletableItems.length} 个可删除。`"
          type="warning"
          :closable="false"
          show-icon
        />
        <p>
          确认后将删除可清理的系统生产订单、BOM 和来源关联。已进入排产或生产流程的工单保留。
        </p>
        <p v-if="erpWorkOrderCleanupPreview.unverifiableCount > 0">
          另有 {{ erpWorkOrderCleanupPreview.unverifiableCount }} 个工单缺少完整来源
          关联，无法核对，保留不删除。
        </p>
        <el-table
          :data="erpWorkOrderCleanupPreview.missingWorkOrders"
          row-key="workOrderId"
          max-height="420"
          border
        >
          <el-table-column label="工单编码" prop="workOrderCode" min-width="170" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
          <el-table-column label="来源订单编号" prop="sourceBillNo" min-width="170" />
          <el-table-column label="处理结果" width="100">
            <template #default="{ row }">
              <el-tag :type="row.deletable ? 'danger' : 'info'">{{
                row.deletable ? '待删除' : '保留'
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="说明" min-width="260">
            <template #default="{ row }">{{
              row.deletable ? '来源系统中不存在，且无排产或生产记录' : businessDisplayText(row.retainReason || '')
            }}</template>
          </el-table-column>
        </el-table>
      </template>
      <template #footer>
        <el-button :disabled="erpWorkOrderCleanupAnalyzing || erpWorkOrderCleanupDeleting" @click="analyzeErpMissingWorkOrders">重新预检</el-button>
        <el-button
          :disabled="erpWorkOrderCleanupDeleting"
          @click="erpWorkOrderCleanupDialogVisible = false"
          >取消</el-button
        >
        <el-button
          type="danger"
          :loading="erpWorkOrderCleanupDeleting"
          :disabled="erpWorkOrderCleanupAnalyzing || !erpWorkOrderCleanupPreview || erpWorkOrderCleanupDeletableItems.length === 0 || !!erpWorkOrderCleanupError"
          @click="confirmDeleteErpMissingWorkOrders"
        >
          确认删除 {{ erpWorkOrderCleanupDeletableItems.length }} 个工单
        </el-button>
      </template>
    </el-dialog>

  </div>
</template>

<script setup lang="ts">
import { preferredOption, rememberPreference } from '@/hooks/web/useOperationPreferences'
import { businessDisplayText } from '@/utils/errorMessage'
import { canOpenBusinessLink } from '@/utils/businessLinkAccess'
import { h } from 'vue'
import ReplanWarnings from './ReplanWarnings.vue'
import ProcessCodeLink from '@/components/ProcessCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import dayjs from 'dayjs'
import { ElMessageBox } from 'element-plus'
import download from '@/utils/download'
import { generateUUID } from '@/utils'
import { dateFormatter, formatDateTimeValue } from '@/utils/formatTime'
import {
  MesProScheduleOrderApi,
  type MesProScheduleOrderAdmissionDiffRowVO,
  type MesProWorkOrderErpCleanupPreview,
  type MesProScheduleOrderDailyCompareVO,
  type MesProScheduleOrderIssueActionVO,
  type MesProScheduleOrderPreflightIssueVO,
  type MesProScheduleOrderPreflightRespVO,

  type MesProScheduleOrderProcessVO,
  type MesProScheduleOrderDeleteImpactVO,
  type MesProScheduleOrderVO
} from '@/api/mes/pro/scheduleorder'
import { ProRouteApi, type ProRouteVO } from '@/api/mes/pro/route'
import { ProRouteProductApi } from '@/api/mes/pro/route/product'
import {
  ProTaskAutoScheduleApi,
  type ProTaskAutoScheduleIssueVO,
  type ProTaskAutoSchedulePreviewReqVO,
  type ProTaskAutoScheduleApplyRespVO,
  type ProTaskAutoScheduleReplanApplyReqVO,
  type ProTaskLatestScheduleApplyRespVO,
  type ProTaskAutoScheduleReplanPreviewRespVO
} from '@/api/mes/pro/task/autoSchedule'
import { MesProWorkOrderStatusEnum } from '@/views/mes/utils/constants'
import { CommonStatusEnum } from '@/utils/constants'
import { checkPermi } from '@/utils/permission'
import { useEmitt } from '@/hooks/web/useEmitt'
import {
  MES_PRO_TASK_GANTT_REFRESH_EVENT,
  MES_SCHEDULE_ORDER_REFRESH_EVENT,
  type MesScheduleOrderRefreshPayload
} from '../shared/scheduleEvents'
import UserTableColumnSettings from '@/components/UserTableColumnSettings/index.vue'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition,
  type TableQuickFilterValue
} from '@/hooks/web/useTableQuickFilter'
import {
  useTableMultiFilter,
  type ListMultiFilterDefinition
} from '@/hooks/web/useTableMultiFilter'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import BaseScheduleOrderMainList from './components/ScheduleOrderMainList.vue'
import ScheduleOrderProcessDetail from './components/ScheduleOrderProcessDetail.vue'
import { formatQuantity, wholePieceScheduleHint } from './scheduleQuantity'
import { SchedulerWorkbenchApi } from '@/api/mes/pro/schedulerWorkbench'

defineOptions({ name: 'MesProScheduleOrder' })

type ScheduleOrderTemplateSortOrder = 'ascending' | 'descending' | null

type ScheduleOrderTemplateSortState = {
  key?: string
  prop?: string
  order?: ScheduleOrderTemplateSortOrder
}

type ScheduleOrderTemplateSortableColumn = {
  key: string
  prop: string
  sortable?: boolean | 'custom'
  sortOrders?: ScheduleOrderTemplateSortOrder[]
}

type ScheduleOrderTemplateSortColumnAttrs = (
  columnKeyOrConfig:
    | string
    | {
        key: string
        prop?: string
        sortable?: boolean | 'custom'
        sortOrders?: ScheduleOrderTemplateSortOrder[]
      }
) => {
  sortable: boolean | 'custom'
  sortOrders: ScheduleOrderTemplateSortOrder[]
}

type ScheduleOrderTemplateSortChangeHandler = (payload?: {
  prop?: string
  order?: string | null
  column?: any
}) => void

type ScheduleOrderMainListSlotProps = {
  resolveRows: <T>(rows: T[]) => T[]
  sortState: ScheduleOrderTemplateSortState
  sortableColumns: ScheduleOrderTemplateSortableColumn[]
  sortableColumnMap: Map<string, ScheduleOrderTemplateSortableColumn>
  sortColumnAttrs: ScheduleOrderTemplateSortColumnAttrs
  handleSortChange: ScheduleOrderTemplateSortChangeHandler
}

const ScheduleOrderMainList = BaseScheduleOrderMainList as typeof BaseScheduleOrderMainList & {
  new (): {
    $slots: {
      actions?: () => any
      table?: (props: ScheduleOrderMainListSlotProps) => any
    }
  }
}

const SCHEDULE_ORDER_STATUS_FINISHED = 3
const SCHEDULE_ORDER_STATUS_CANCELED = 4
const MISSING_MATERIAL_LIST_HINT =
  '未查询到生产用料清单。仍可调整优先级、承诺交期、计划开工和冻结/解冻；入池与手动重排以正式排产检查结果为准。'
const MISSING_CURRENT_PROCESS_HINT =
  '当前列表未解析出可显示的未完成工序，该展示值不作为统一禁用判据。仍可调整优先级、承诺交期、计划开工和冻结/解冻；入池与手动重排以正式排产检查结果为准。'
const { emitter } = useEmitt()

const scheduleOrderTableHeight = '100%'
const scheduleOrderDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'code', label: '排产工单号', width: 180 },
  { key: 'erpWorkOrderCode', label: '来源生产订单号', width: 180 },
  { key: 'productCode', label: '产品编号', minWidth: 120 },
  { key: 'productName', label: '产品名称', minWidth: 150 },
  { key: 'productSpecification', label: '规格型号', minWidth: 130 },
  { key: 'progressPercent', label: '数量/进度', width: 170 },
  { key: 'promiseDate', label: '承诺交期', width: 130 },
  { key: 'latestStartTime', label: '最晚开工', width: 160 },
  { key: 'plannedStartTime', label: '计划开工', width: 160 },
  { key: 'plannedEndTime', label: '计划完成', width: 160 },
  { key: 'priorityNo', label: '优先级', width: 100 },
  { key: 'productionMaterialList', label: '生产用料清单', minWidth: 190 },
  { key: 'currentProcessName', label: '当前工序', minWidth: 170 },
  { key: 'createTime', label: '创建时间', width: 170 },
  { key: 'operation', label: '操作', width: 140, hideable: false, business: false }
]
const {
  columns: scheduleOrderColumns,
  saving: scheduleOrderColumnSaving,
  isColumnVisible: isScheduleOrderColumnVisible,
  getColumnWidthString: getScheduleOrderColumnWidthString,
  getColumnMinWidthString: getScheduleOrderColumnMinWidthString,
  handleHeaderDragend: handleScheduleOrderHeaderDragend,
  saveConfig: saveScheduleOrderColumnConfig,
  resetConfig: resetScheduleOrderColumnConfig
} = useUserTableColumns('mes.pro.scheduleOrder.main', scheduleOrderDefaultColumns)

const workOrderAdmissionDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'workOrderCode', label: '工单编码', minWidth: 160 },
  { key: 'quantity', label: '总数量', width: 110 },
  { key: 'requestDate', label: '需求日期', width: 160 },
  { key: 'admissionStatus', label: '入池状态', width: 120 },
  { key: 'productCode', label: '产品编号', minWidth: 130 },
  { key: 'productName', label: '产品名称', minWidth: 150 },
  { key: 'productSpecification', label: '规格型号', minWidth: 140 },
  { key: 'analysis', label: '分析', width: 220 },
  { key: 'message', label: '不可排原因', minWidth: 240 },
  { key: 'ownerRole', label: '建议处理', width: 120 },
  { key: 'operation', label: '操作', width: 190, hideable: false, business: false }
]
const {
  columns: workOrderAdmissionColumns,
  saving: workOrderAdmissionColumnSaving,
  isColumnVisible: isWorkOrderAdmissionColumnVisible,
  getColumnWidthString: getWorkOrderAdmissionColumnWidthString,
  getColumnMinWidthString: getWorkOrderAdmissionColumnMinWidthString,
  handleHeaderDragend: handleWorkOrderAdmissionHeaderDragend,
  saveConfig: saveWorkOrderAdmissionColumnConfig,
  resetConfig: resetWorkOrderAdmissionColumnConfig
} = useUserTableColumns('mes.pro.scheduleOrder.admissionDiff', workOrderAdmissionDefaultColumns)

const processRouteDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'expand', label: '展开', width: 44, hideable: false, business: false },
  { key: 'processCode', label: '工序编号', width: 112, minWidth: 104 },
  { key: 'processName', label: '工序名称', width: 152, minWidth: 136 },
  { key: 'capacityMode', label: '排产策略', width: 112, minWidth: 104 },
  { key: 'hourlyCapacityTotal', label: '小时产能', width: 104, minWidth: 96 },
  { key: 'capacitySource', label: '产能来源', width: 104, minWidth: 96 },
  { key: 'shiftCapacityTotal', label: '班次产能', width: 104, minWidth: 96 },
  { key: 'plannedQuantity', label: '需要多少个', width: 104, minWidth: 96 },
  { key: 'effectiveCompletedQuantity', label: '做了多少个', width: 104, minWidth: 96 },
  { key: 'status', label: '状态', width: 96, minWidth: 88 },
  { key: 'shiftStatus', label: '班次状态', width: 104, minWidth: 96 },
  { key: 'feedbackCount', label: '报工次数', width: 88, minWidth: 80 },
  { key: 'latestFeedbackTime', label: '最近报工时间', width: 146, minWidth: 136 },
  { key: 'estimatedCompletionTime', label: '预计结束', width: 156, minWidth: 146 }
]
const {
  columns: processRouteColumns,
  saving: processRouteColumnSaving,
  isColumnVisible: isProcessRouteColumnVisible,
  getColumnWidthString: getProcessRouteColumnWidthString,
  getColumnMinWidthString: getProcessRouteColumnMinWidthString,
  handleHeaderDragend: handleProcessRouteHeaderDragend,
  saveConfig: saveProcessRouteColumnConfig
} = useUserTableColumns('mes.pro.scheduleOrder.processRoute', processRouteDefaultColumns)

const feedbackHistoryDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'code', label: '报工单号', width: 160, minWidth: 140 },
  { key: 'feedbackTime', label: '报工时间', width: 170, minWidth: 150 },
  { key: 'feedbackQuantity', label: '本次数量', width: 110, minWidth: 96 },
  { key: 'qualifiedQuantity', label: '合格数', width: 100, minWidth: 88 },
  { key: 'feedbackUserNickname', label: '报工人', width: 120, minWidth: 104 }
]
const {
  columns: feedbackHistoryColumns,
  getColumnWidthString: getFeedbackHistoryColumnWidthString,
  getColumnMinWidthString: getFeedbackHistoryColumnMinWidthString,
  handleHeaderDragend: handleFeedbackHistoryHeaderDragend
} = useUserTableColumns('mes.pro.scheduleOrder.feedbackHistory', feedbackHistoryDefaultColumns)
const feedbackHistoryTemplateQueryModel = {}
const feedbackHistoryQuickFilterDefinitions: TableQuickFilterDefinition[] = []
const feedbackHistoryQuickFilterState = {}
const feedbackHistoryOperatorOptions = []
const scheduleOrderViewListQueryModel = {}
const scheduleOrderViewListFilterDefinitions: TableQuickFilterDefinition[] = []
const scheduleOrderViewListQuickFilterState = {}
const scheduleOrderViewListOperatorOptions = []

const dailyCompareDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'planDate', label: '日期', width: 130, minWidth: 118 },
  { key: 'plannedQuantity', label: '计划数量', width: 130, minWidth: 112 },
  { key: 'actualQuantity', label: '实际报工', width: 130, minWidth: 112 },
  { key: 'diffQuantity', label: '差异', width: 130, minWidth: 112 },
  { key: 'status', label: '状态', width: 120, minWidth: 104 },
  { key: 'remark', label: '偏差说明', minWidth: 220 }
]
const {
  columns: dailyCompareColumns,
  isColumnVisible: isDailyCompareColumnVisible,
  getColumnWidthString: getDailyCompareColumnWidthString,
  getColumnMinWidthString: getDailyCompareColumnMinWidthString,
  handleHeaderDragend: handleDailyCompareHeaderDragend
} = useUserTableColumns('mes.pro.scheduleOrder.dailyCompare', dailyCompareDefaultColumns)



const message = useMessage()
const router = useRouter()
const route = useRoute()
const scheduleOrderLoading = ref(false)
const sourceRouteError = ref('')
const scheduleOrderTableRef = ref<{ clearSelection?: () => void }>()
const scheduleOrderList = ref<MesProScheduleOrderVO[]>([])
const selectedScheduleOrders = ref<MesProScheduleOrderVO[]>([])
const scheduleOrderTotal = ref(0)
const scheduleOrderExportVisible = ref(false)
const scheduleOrderExporting = ref(false)
const scheduleOrderExportColumnOptions = [
  { key: 'code', label: '排产工单号' },
  { key: 'erpWorkOrderCode', label: '来源生产订单号' },
  { key: 'productCode', label: '产品编号' },
  { key: 'productName', label: '产品名称' },
  { key: 'productSpecification', label: '规格型号' },
  { key: 'quantity', label: '产品数量（产品单位）' },
  { key: 'totalQuantity', label: '工序累计量（工序单位累计）' },
  { key: 'completedQuantity', label: '实际已完成（工序单位累计）' },
  { key: 'uncompletedQuantity', label: '未完成（工序单位累计）' },
  { key: 'progressPercent', label: '进度（%，按工序累计量）' },
  { key: 'promiseDate', label: '承诺交期' },
  { key: 'latestStartTime', label: '最晚开工' },
  { key: 'plannedStartTime', label: '计划开工' },
  { key: 'plannedEndTime', label: '计划完成' },
  { key: 'priorityNo', label: '优先级' },
  { key: 'productionMaterialListSummary', label: '生产用料清单' },
  { key: 'currentProcessName', label: '当前工序' },
  { key: 'createTime', label: '创建时间' }
]
const scheduleOrderExportTableKeys: Record<string, string> = {
  quantity: 'progressPercent',
  totalQuantity: 'progressPercent',
  completedQuantity: 'progressPercent',
  uncompletedQuantity: 'progressPercent',
  productionMaterialListSummary: 'productionMaterialList'
}
const scheduleOrderExportColumns = ref<string[]>([])
const scheduleOrderQueryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  code: undefined as string | undefined,
  erpWorkOrderCode: undefined as string | undefined,
  productCode: undefined as string | undefined,
  productName: undefined as string | undefined,
  currentProcessId: undefined as string | undefined,
  sourceApplyLogId: undefined as string | undefined,
  sourceRouteId: undefined as string | undefined,
  sourceRouteVersionId: undefined as string | undefined,
  sourceRouteProcessId: undefined as string | undefined,
  sourceScheduleOrderIds: undefined as string[] | undefined,
  currentProcessKeyword: undefined as string | undefined,
  status: undefined as number | undefined,
  removedFromSchedule: false,
  completionFilter: undefined as 'INCOMPLETE' | 'ALL' | 'COMPLETED' | undefined,
  promiseDate: undefined as string[] | undefined,
  sortField: undefined as string | undefined,
  sortOrder: undefined as 'asc' | 'desc' | undefined,
  quickFilter: undefined as any
})
const showRemovedScheduleOrders = ref(false)
const initialPrioritySort = preferredOption('list.sort.scheduleOrder', ['ascending', 'descending', 'none'] as const, 'none')
const initialScheduleSort = initialPrioritySort === 'none' ? undefined : { prop: 'priorityNo', order: initialPrioritySort }
const scheduleOrderSortState = ref<{
  key?: string
  prop?: string
  order?: 'ascending' | 'descending' | null
}>(initialScheduleSort ?? {})
if (initialScheduleSort) {
  scheduleOrderQueryParams.sortField = 'priorityNo'
  scheduleOrderQueryParams.sortOrder = initialScheduleSort.order === 'ascending' ? 'asc' : 'desc'
}
const scheduleOrderCompletionFilterOptions = [
  { label: '未完成', value: 'INCOMPLETE' },
  { label: '全部', value: 'ALL' },
  { label: '已完成', value: 'COMPLETED' }
]
const scheduleOrderStatusOptions = [
  { label: '待排产', value: 0 },
  { label: '已排产', value: 1 },
  { label: '生产中', value: 2 },
  { label: '已完成', value: 3 },
  { label: '已取消', value: 4 }
]
const scheduleOrderQuickFilterDefinitions: TableQuickFilterDefinition[] = [
  { key: 'code', label: '排产工单号', type: 'text', placeholder: '请输入排产工单号' },
  {
    key: 'completionFilter',
    label: '完成状态',
    type: 'select',
    queryParamKey: 'completionFilter',
    options: scheduleOrderCompletionFilterOptions
  },
  {
    key: 'erpWorkOrderCode',
    label: '来源生产订单号',
    type: 'text',
    placeholder: '请输入来源生产订单号'
  },
  { key: 'productCode', label: '物料编码', type: 'text', placeholder: '请输入物料编码' },
  { key: 'productName', label: '物料名称', type: 'text', placeholder: '请输入物料名称' },
  {
    key: 'currentProcessKeyword',
    label: '当前工序',
    type: 'text',
    placeholder: '请输入工序编码或名称'
  },
  {
    key: 'status',
    label: '订单状态',
    type: 'select',
    queryParamKey: 'status',
    options: scheduleOrderStatusOptions
  },
  { key: 'productSpecification', label: '规格型号', type: 'text', placeholder: '请输入规格型号' },
  { key: 'promiseDate', label: '承诺交期', type: 'dateRange' }
]
const scheduleOrderMultiFilterDefinitions: ListMultiFilterDefinition[] = [
  {
    key: 'code',
    label: '排产工单号',
    type: 'text',
    queryParamKey: 'code',
    placeholder: '请输入排产工单号'
  },
  {
    key: 'erpWorkOrderCode',
    label: '来源生产订单号',
    type: 'text',
    queryParamKey: 'erpWorkOrderCode',
    placeholder: '请输入来源生产订单号'
  },
  {
    key: 'productCode',
    label: '物料编码',
    type: 'text',
    queryParamKey: 'productCode',
    placeholder: '请输入物料编码'
  },
  {
    key: 'productName',
    label: '物料名称',
    type: 'text',
    queryParamKey: 'productName',
    placeholder: '请输入物料名称'
  },
  {
    key: 'currentProcessKeyword',
    label: '当前工序',
    type: 'text',
    queryParamKey: 'currentProcessKeyword',
    placeholder: '请输入工序编码或名称'
  },
  {
    key: 'status',
    label: '订单状态',
    type: 'select',
    queryParamKey: 'status',
    options: scheduleOrderStatusOptions
  },
  {
    key: 'completionFilter',
    label: '完成状态',
    type: 'select',
    queryParamKey: 'completionFilter',
    options: scheduleOrderCompletionFilterOptions
  },
  {
    key: 'promiseDate',
    label: '承诺交期',
    type: 'dateRange',
    queryParamKey: 'promiseDate'
  }
]

const processDialogVisible = ref(false)
const processLoading = ref(false)
const processError = ref('')
let processRequestSerial = 0
watch(processDialogVisible, (visible) => {
  if (!visible) {
    processRequestSerial += 1
    processList.value = []
    processLoading.value = false
  }
})
const processList = ref<MesProScheduleOrderProcessVO[]>([])
const processRouteQuickFilterParams = reactive<{
  pageNo: number
  pageSize: number
  quickFilter?: TableQuickFilterValue
}>({
  pageNo: 1,
  pageSize: 10,
  quickFilter: undefined
})
const processRouteQuickFilterDefinitions: TableQuickFilterDefinition[] = [
  { key: 'processCode', label: '工序编号', type: 'text', placeholder: '请输入工序编号' },
  { key: 'processName', label: '工序名称', type: 'text', placeholder: '请输入工序名称' },
  {
    key: 'shiftStatus',
    label: '班次状态',
    type: 'select',
    options: [
      { label: '白班', value: '白班' },
      { label: '夜班', value: '夜班' }
    ]
  },
  { key: 'estimatedCompletionTime', label: '预计完成时间', type: 'dateRange' }
]
const dailyCompareDialogVisible = ref(false)
const dailyCompareLoading = ref(false)
const dailyCompareList = ref<MesProScheduleOrderDailyCompareVO[]>([])
const dailyCompareStartDate = ref('')
const dailyCompareEndDate = ref('')
const currentScheduleOrder = ref<MesProScheduleOrderVO>()
const priorityDialogVisible = ref(false)
const prioritySaving = ref(false)
const priorityTarget = ref<MesProScheduleOrderVO>()
const priorityForm = reactive({
  id: undefined as number | undefined,
  priorityNo: 1,
  promiseDate: '',
  plannedStartTime: '',
  remark: ''
})
const promiseDateDialogVisible = ref(false)
const promiseDateSaving = ref(false)
const promiseDateTarget = ref<MesProScheduleOrderVO>()
const promiseDateForm = reactive({
  id: undefined as number | undefined,
  promiseDate: '',
  priorityNo: 1,
  remark: ''
})
const freezeDialogVisible = ref(false)
const unfreezeDialogVisible = ref(false)
const deleteDialogVisible = ref(false)
const deleteImpactLoading = ref(false)
const deleteImpact = ref<MesProScheduleOrderDeleteImpactVO>()
const batchActionSaving = ref(false)
const batchActionRows = ref<MesProScheduleOrderVO[]>([])
const batchActionReason = ref('')
const manualFinishDialogVisible = ref(false)
const manualFinishSaving = ref(false)
const manualFinishTarget = ref<MesProScheduleOrderVO>()
const manualFinishReason = ref('')
const manualFinishDialogMode = ref<'MANUAL_FINISH' | 'REVOKE_MANUAL_FINISH'>('MANUAL_FINISH')
const latestSuccessfulScheduleApply = ref<ProTaskLatestScheduleApplyRespVO | null>(null)
const latestSuccessfulScheduleApplyLoading = ref(false)
const latestSuccessfulScheduleApplyError = ref('')


const scheduleOrderActiveTab = ref(Object.keys(route.query).length ? 'scheduleOrders' as const :
  preferredOption('production.scheduleTab', ['scheduleOrders', 'workOrderAdmission'] as const, 'scheduleOrders'))
const workOrderAdmissionLoading = ref(false)
const workOrderAdmissionLoadError = ref('')
const workOrderAdmissionSaving = ref(false)
const selectedWorkOrderDeleting = ref(false)
const workOrderAdmissionList = ref<MesProScheduleOrderAdmissionDiffRowVO[]>([])
const selectedWorkOrders = ref<MesProScheduleOrderAdmissionDiffRowVO[]>([])
const workOrderAdmissionTotal = ref(0)
const erpWorkOrderCleanupAnalyzing = ref(false)
const erpWorkOrderCleanupDeleting = ref(false)
const erpWorkOrderCleanupDialogVisible = ref(false)
const erpWorkOrderCleanupPreview = ref<MesProWorkOrderErpCleanupPreview>()
const erpWorkOrderCleanupError = ref('')
const hasErpWorkOrderCleanupPermission = computed(
  () =>
    checkPermi(['mes:pro-schedule-order:admission-diff']) &&
    checkPermi(['mes:pro-work-order:delete'])
)
const erpWorkOrderCleanupDeletableItems = computed(
  () => erpWorkOrderCleanupPreview.value?.missingWorkOrders.filter((item) => item.deletable) || []
)
const routeBindingDialogVisible = ref(false)
const routeBindingOptionsLoading = ref(false)
const routeBindingOptionsError = ref('')
const routeBindingSaving = ref(false)
const routeBindingSavingWorkOrderId = ref<number>()
const routeBindingTarget = ref<MesProScheduleOrderAdmissionDiffRowVO>()
const routeBindingRouteOptions = ref<ProRouteVO[]>([])
const routeBindingRouteId = ref<number>()
let workOrderAdmissionRequestSerial = 0
const workOrderAdmissionQueryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  workOrderCode: undefined as string | undefined,
  productCode: undefined as string | undefined,
  productName: undefined as string | undefined,
  productSpecification: undefined as string | undefined,
  quantity: undefined as number[] | undefined,
  admissionStatus: undefined as string | undefined,
  reasonCode: undefined as string | undefined,
  ownerRole: undefined as string | undefined,
  requestDate: undefined as string[] | undefined
})
const admissionStatusOptions = [
  { label: '可入池', value: 'READY_TO_ADMIT' },
  { label: '已入池', value: 'ALREADY_ADMITTED' },
  { label: '阻断', value: 'BLOCKED' },
  { label: '警告', value: 'WARN' }
]

const workOrderAdmissionMultiFilterDefinitions: ListMultiFilterDefinition[] = [
  {
    key: 'workOrderCode',
    label: '工单编码',
    type: 'text',
    queryParamKey: 'workOrderCode',
    placeholder: '请输入工单编码'
  },
  {
    key: 'productCode',
    label: '产品编号',
    type: 'text',
    queryParamKey: 'productCode',
    placeholder: '请输入产品编号'
  },
  {
    key: 'productName',
    label: '产品名称',
    type: 'text',
    queryParamKey: 'productName',
    placeholder: '请输入产品名称'
  },
  {
    key: 'productSpecification',
    label: '规格型号',
    type: 'text',
    queryParamKey: 'productSpecification',
    placeholder: '请输入规格型号'
  },
  {
    key: 'quantity',
    label: '总数量',
    type: 'numberRange',
    queryParamKey: 'quantity'
  },
  {
    key: 'admissionStatus',
    label: '入池状态',
    type: 'select',
    queryParamKey: 'admissionStatus',
    options: admissionStatusOptions
  },
  {
    key: 'reasonCode',
    label: '不可排原因',
    type: 'select',
    queryParamKey: 'reasonCode',
    options: [
      { label: '可入池', value: 'READY_TO_ADMIT' },
      { label: '已入池', value: 'ALREADY_ADMITTED' },
      { label: '生产订单冻结', value: 'BLOCKED_WORK_ORDER_FROZEN' },
      { label: '工单状态异常', value: 'BLOCKED_WORK_ORDER_STATUS' },
      { label: '缺路线', value: 'BLOCKED_MISSING_ROUTE' },
      { label: '路线多重绑定', value: 'BLOCKED_ROUTE_PRODUCT_AMBIGUOUS' },
      { label: '路线未启用', value: 'BLOCKED_ROUTE_DISABLED' },
      { label: '缺路线版本', value: 'BLOCKED_ROUTE_VERSION_MISSING' },
      { label: '缺路线工序', value: 'BLOCKED_ROUTE_PROCESS_MISSING' },
      { label: '缺智能排产配置', value: 'BLOCKED_ROUTE_PROCESS_SCHEDULE_USE_MISSING' },
      { label: '工序排产关闭', value: 'BLOCKED_ROUTE_PROCESS_DISABLED_FOR_SCHEDULE' },
      { label: '缺排产策略', value: 'BLOCKED_ROUTE_SCHEDULE_CONFIG_MISSING' },
      { label: '默认排产策略', value: 'WARN_DEFAULT_ROUTE_SCHEDULE_CONFIG' },
      { label: '缺人员数量', value: 'BLOCKED_WORKER_QUANTITY_REQUIRED' },
      { label: '缺资源产能', value: 'BLOCKED_RESOURCE_CAPACITY_MISSING' }
    ]
  },
  {
    key: 'ownerRole',
    label: '建议处理',
    type: 'select',
    queryParamKey: 'ownerRole',
    options: [
      { label: '排产员', value: '排产员' },
      { label: '工艺维护', value: '工艺维护' },
      { label: '生产计划', value: '生产计划' }
    ]
  },
  {
    key: 'requestDate',
    label: '需求日期',
    type: 'dateRange',
    queryParamKey: 'requestDate'
  }
]
const replanApplyLoading = ref(false)
const replanError = ref('')
const preflightResult = ref<MesProScheduleOrderPreflightRespVO | null>(null)
const lastReplanParticipatingScheduleOrderIds = ref<number[]>([])

const hasErpSourceWarning = (preflight: MesProScheduleOrderPreflightRespVO) =>
  preflight.issues?.some((issue) => issue.reasonCode === 'WARN_ERP_SYNC_RECORD_MISSING')

const isPreflightIssueAttributableToWorkOrder = (issue: MesProScheduleOrderPreflightIssueVO) => {
  if (
    issue.workOrderId ||
    issue.scheduleOrderId ||
    issue.workOrderCode ||
    issue.scheduleOrderCode
  ) {
    return true
  }
  return (
    Boolean(issue.objectId) &&
    ['WORK_ORDER', 'SCHEDULE_ORDER'].includes(String(issue.objectType || '').toUpperCase())
  )
}

const preflightHasGlobalBlockedIssue = computed(() => {
  return Boolean(
    preflightResult.value?.issues?.some(
      (issue: MesProScheduleOrderPreflightIssueVO) =>
        issue.severity === 'BLOCKED' && !isPreflightIssueAttributableToWorkOrder(issue)
    )
  )
})

const isAutoScheduleIssueAttributableToWorkOrder = (issue: ProTaskAutoScheduleIssueVO) => {
  return Boolean(issue.workOrderId || issue.workOrderCode)
}

const hasGlobalReplanBlockingIssue = (
  preview: ProTaskAutoScheduleReplanPreviewRespVO | null | undefined
) => {
  const blockingIssues = (preview?.issues || []).filter((issue) => issue.severity === 'BLOCKING')
  if ((preview?.summary?.blockingIssueCount ?? 0) > 0 && !blockingIssues.length) {
    return true
  }
  return blockingIssues.some((issue) => !isAutoScheduleIssueAttributableToWorkOrder(issue))
}

const hasReplanPermission = computed(() => checkPermi(['mes:pro-auto-schedule:replan']))
const latestSuccessfulScheduleApplyTimeText = computed(() => {
  if (latestSuccessfulScheduleApplyLoading.value) {
    return '加载中'
  }
  if (latestSuccessfulScheduleApplyError.value) {
    return '加载失败'
  }
  if (
    latestSuccessfulScheduleApply.value?.hasData &&
    latestSuccessfulScheduleApply.value?.appliedAt
  ) {
    return formatDateTime(latestSuccessfulScheduleApply.value.appliedAt)
  }
  return '暂无成功排产'
})
const latestSuccessfulScheduleApplyTooltip = computed(() => {
  if (latestSuccessfulScheduleApplyError.value) {
    return latestSuccessfulScheduleApplyError.value
  }
  if (
    latestSuccessfulScheduleApply.value?.hasData &&
    latestSuccessfulScheduleApply.value?.appliedAt
  ) {
    const operationTypeText =
      latestSuccessfulScheduleApply.value.operationType === 'AUTO_APPLY' ? '自动排产' : '手动重排'
    const operator = latestSuccessfulScheduleApply.value.operatorName
      ? `，操作人：${latestSuccessfulScheduleApply.value.operatorName}`
      : ''
    return `来自最近一次${operationTypeText}成功事件${operator}`
  }
  return '暂无成功排产记录'
})


let getScheduleOrderListRequestSequence = 0
const getScheduleOrderList = async (ignoreErrorMessage = false) => {
  if (sourceRouteError.value) return false
  const requestId = ++getScheduleOrderListRequestSequence
  scheduleOrderLoading.value = true
  try {
    const data = await MesProScheduleOrderApi.getScheduleOrderPage(scheduleOrderQueryParams, ignoreErrorMessage)
    if (requestId !== getScheduleOrderListRequestSequence) return false
    const rows = data.list || []
    scheduleOrderList.value =
      scheduleOrderQueryParams.sortField && scheduleOrderQueryParams.sortOrder
        ? rows
        : sortScheduleOrderListForDisplay(rows)
    scheduleOrderTotal.value = data.total
    void syncScheduleOrderPriorityAriaSort()
    return true
  } catch (error) {
    if (requestId !== getScheduleOrderListRequestSequence) return false
    throw error
  } finally {
    if (requestId === getScheduleOrderListRequestSequence) scheduleOrderLoading.value = false
  }
}

async function loadLatestSuccessfulScheduleApplyTime(ignoreErrorMessage = false) {
  latestSuccessfulScheduleApplyLoading.value = true
  latestSuccessfulScheduleApplyError.value = ''
  try {
    latestSuccessfulScheduleApply.value =
      await ProTaskAutoScheduleApi.getLatestSuccessfulScheduleApply(ignoreErrorMessage)
  } catch (error) {
    latestSuccessfulScheduleApply.value = null
    latestSuccessfulScheduleApplyError.value = `加载最近成功排产时间失败：${error instanceof Error ? error.message : String(error)}`
    console.error('[MES] 加载最近成功排产时间失败', error)
    if (ignoreErrorMessage) throw error
    message.error(latestSuccessfulScheduleApplyError.value)
  } finally {
    latestSuccessfulScheduleApplyLoading.value = false
  }
}
const scheduleOrderQuickFilter = useTableQuickFilter(
  'mes.pro.scheduleOrder.main',
  scheduleOrderQuickFilterDefinitions,
  scheduleOrderQueryParams,
  getScheduleOrderList
)
const scheduleOrderMultiFilter = useTableMultiFilter(
  'mes.pro.scheduleOrder.main',
  scheduleOrderMultiFilterDefinitions,
  scheduleOrderQueryParams,
  getScheduleOrderList
)

const applyProcessRouteQuickFilter = async () => {
  processRouteQuickFilterParams.pageNo = 1
}

const handleProcessRoutePagination = () => {
  processRouteQuickFilterParams.pageNo = processRouteQuickFilterParams.pageNo || 1
}

const processRouteQuickFilter = useTableQuickFilter(
  'mes.pro.scheduleOrder.processRoute',
  processRouteQuickFilterDefinitions,
  processRouteQuickFilterParams,
  applyProcessRouteQuickFilter
)

const normalizeProcessRouteFilterText = (value: unknown) =>
  String(value ?? '')
    .trim()
    .toLowerCase()

const processCapacityModeTextMap: Record<string, string> = {
  RESOURCE_CALCULATED: '资源计算',
  MANUAL_OVERRIDE: '产能覆盖',
  FINITE_HOURLY: '小时产能',
  INFINITE_FORMULA: '无限公式'
}

const capacitySourceTextMap: Record<string, string> = {
  MACHINE: '设备',
  WORKER: '人工',
  MANUAL_OVERRIDE: '产能覆盖',
  INFINITE_FORMULA: '无限公式',
  UNCONFIGURED: '未配置'
}

type ProcessResourceSnapshot = {
  capacitySource?: string
  hourlyCapacityTotal?: number
  shiftCapacityTotal?: number
  workstationRows?: Array<Record<string, any>>
  resources?: Array<Record<string, any>>
}

const getProcessCapacityModeText = (mode?: string) =>
  mode ? processCapacityModeTextMap[mode] || mode : '-'

const getCapacitySourceText = (source?: string) =>
  source ? capacitySourceTextMap[source] || source : '-'

const parseProcessResourceSnapshot = (row: MesProScheduleOrderProcessVO) => {
  if (!row.resourceSnapshotJson) return null
  const snapshot = JSON.parse(row.resourceSnapshotJson)
  return snapshot && typeof snapshot === 'object' ? (snapshot as ProcessResourceSnapshot) : null
}

const getProcessResourceRows = (row: MesProScheduleOrderProcessVO) => {
  const snapshot = parseProcessResourceSnapshot(row)
  if (!snapshot) return []
  if (Array.isArray(snapshot.workstationRows)) return snapshot.workstationRows
  if (Array.isArray(snapshot.resources)) return snapshot.resources
  return []
}

const getProcessRouteShiftStatusText = (row: MesProScheduleOrderProcessVO) => {
  if (row.nightShiftEnabled === true) return '夜班'
  if (row.nightShiftEnabled === false) return '白班'
  return '-'
}

const getProcessRouteEstimatedCompletionTime = (row: MesProScheduleOrderProcessVO) =>
  formatDateTime(row.plannedEndTime)

const processRouteMatchedList = computed(() => {
  const quickFilter = processRouteQuickFilterParams.quickFilter
  if (!quickFilter) return processList.value
  return processList.value.filter((item) => {
    if (quickFilter.fieldKey === 'estimatedCompletionTime') {
      if (!item.plannedEndTime || !quickFilter.value || !quickFilter.valueEnd) return false
      const timestamp = dayjs(item.plannedEndTime).valueOf()
      const start = dayjs(String(quickFilter.value)).startOf('day').valueOf()
      const end = dayjs(String(quickFilter.valueEnd)).endOf('day').valueOf()
      return timestamp >= start && timestamp <= end
    }
    if (quickFilter.fieldKey === 'shiftStatus') {
      return getProcessRouteShiftStatusText(item) === String(quickFilter.value)
    }
    const actual = normalizeProcessRouteFilterText(
      item[quickFilter.fieldKey as keyof MesProScheduleOrderProcessVO]
    )
    const expected = normalizeProcessRouteFilterText(quickFilter.value)
    if (!expected) return true
    if (quickFilter.operator === 'eq') return actual === expected
    return actual.includes(expected)
  })
})

const processRouteFilteredTotal = computed(() => processRouteMatchedList.value.length)

const processRouteFilteredList = computed(() => {
  const pageNo = Math.max(1, Number(processRouteQuickFilterParams.pageNo || 1))
  const pageSize = Math.max(1, Number(processRouteQuickFilterParams.pageSize || 10))
  const start = (pageNo - 1) * pageSize
  return processRouteMatchedList.value.slice(start, start + pageSize)
})

const getScheduleOrderDisplaySortWeight = (row: MesProScheduleOrderVO) => {
  if (row.manualFinished || row.status === SCHEDULE_ORDER_STATUS_FINISHED) {
    return 3
  }
  if (row.frozen) {
    return 2
  }
  return row.plannedStartTime || row.plannedEndTime ? 1 : 0
}

const sortScheduleOrderListForDisplay = (rows: MesProScheduleOrderVO[]) => {
  return [...rows].sort((left, right) => {
    const weightDiff =
      getScheduleOrderDisplaySortWeight(left) - getScheduleOrderDisplaySortWeight(right)
    if (weightDiff !== 0) {
      return weightDiff
    }
    const leftPriority = Number(left.priorityNo || 0)
    const rightPriority = Number(right.priorityNo || 0)
    if (leftPriority !== rightPriority) {
      return leftPriority - rightPriority
    }
    return String(left.code || left.erpWorkOrderCode || '').localeCompare(
      String(right.code || right.erpWorkOrderCode || '')
    )
  })
}

const getScheduleOrderHeaderCellClassName = ({ column }: { column?: { property?: string } }) => {
  return column?.property === 'priorityNo' ? 'schedule-order-pool__priority-sort-header' : ''
}

const getScheduleOrderPriorityAriaSortValue = () => {
  const activeSortProp = scheduleOrderSortState.value.prop || scheduleOrderSortState.value.key
  if (activeSortProp !== 'priorityNo') return 'none'
  if (scheduleOrderSortState.value.order === 'ascending') return 'ascending'
  if (scheduleOrderSortState.value.order === 'descending') return 'descending'
  return 'none'
}

const syncScheduleOrderPriorityAriaSort = async () => {
  await nextTick()
  const ariaSort = getScheduleOrderPriorityAriaSortValue()
  const priorityHeaders = Array.from(
    document.querySelectorAll<HTMLElement>(
      '[data-user-table-key="mes.pro.scheduleOrder.main"] .schedule-order-pool__priority-sort-header'
    )
  )
  priorityHeaders.forEach((header) => {
    header.setAttribute('aria-sort', ariaSort)
  })
}

const handleScheduleOrderSortChange = async ({
  prop,
  order
}: {
  prop?: string
  order?: string | null
}) => {
  scheduleOrderQueryParams.pageNo = 1
  if (prop !== 'priorityNo' || (order !== 'ascending' && order !== 'descending')) {
    rememberPreference('list.sort.scheduleOrder', 'none')
    scheduleOrderQueryParams.sortField = undefined
    scheduleOrderQueryParams.sortOrder = undefined
    await getScheduleOrderList()
    return
  }
  rememberPreference('list.sort.scheduleOrder', order)
  scheduleOrderQueryParams.sortField = prop === 'priorityNo' ? 'priorityNo' : undefined
  scheduleOrderQueryParams.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  await getScheduleOrderList()
}

const openScheduleOrderExportDialog = () => {
  const visibleBusinessKeys = new Set(
    scheduleOrderColumns.value
      .filter((column) => column.visible && column.business !== false)
      .map((column) => column.key)
  )
  scheduleOrderExportColumns.value = scheduleOrderExportColumnOptions
    .filter((column) => visibleBusinessKeys.has(scheduleOrderExportTableKeys[column.key] ?? column.key))
    .map((column) => column.key)
  if (!scheduleOrderExportColumns.value.length) {
    message.warning('当前没有可导出的可见业务列，请先在列设置中显示需要导出的列')
    return
  }
  scheduleOrderExportVisible.value = true
}

const submitScheduleOrderExport = async () => {
  if (!scheduleOrderExportColumns.value.length) {
    message.warning('请至少选择一个导出列')
    return
  }
  scheduleOrderExporting.value = true
  try {
    const data = await MesProScheduleOrderApi.exportScheduleOrderExcel({
      ...scheduleOrderQueryParams,
      exportColumns: scheduleOrderExportColumns.value
    })
    download.excel(data, '排产工单.xlsx')
    scheduleOrderExportVisible.value = false
  } finally {
    scheduleOrderExporting.value = false
  }
}

const handleScheduleOrderSelectionChange = (rows: MesProScheduleOrderVO[]) => {
  selectedScheduleOrders.value = rows.filter((item) => isScheduleOrderReplanable(item))
  preflightResult.value = null
}

const clearScheduleOrderSelection = () => {
  selectedScheduleOrders.value = []
  scheduleOrderTableRef.value?.clearSelection?.()
}

const openProcessDialog = async (row: MesProScheduleOrderVO) => {
  const requestSerial = ++processRequestSerial
  currentScheduleOrder.value = row
  processDialogVisible.value = true
  processList.value = []
  processError.value = ''
  processRouteQuickFilterParams.pageNo = 1
  delete processRouteQuickFilterParams.quickFilter
  processLoading.value = true
  try {
    const rows = await MesProScheduleOrderApi.getProcessList(row.id)
    if (requestSerial !== processRequestSerial) return
    if (!Array.isArray(rows)) throw new Error('工序列表响应格式错误')
    processList.value = rows
  } catch (error) {
    if (requestSerial !== processRequestSerial) return
    processError.value = `工单 ${row.erpWorkOrderCode || row.code} 工序加载失败：${error instanceof Error ? error.message : String(error)}`
  } finally {
    if (requestSerial === processRequestSerial) processLoading.value = false
  }
}

const openPriorityDialog = (row: MesProScheduleOrderVO) => {
  if (row.frozen) {
    message.warning('排产工单已冻结，不能调整排产工单')
    return
  }
  priorityTarget.value = row
  priorityForm.id = row.id
  priorityForm.priorityNo = Number(row.priorityNo || 1)
  priorityForm.promiseDate = row.promiseDate || ''
  priorityForm.plannedStartTime = row.plannedStartTime || ''
  priorityForm.remark = row.remark || ''
  priorityDialogVisible.value = true
}

const submitPriorityAdjust = async () => {
  if (!priorityForm.id) {
    message.warning('排产工单编号不能为空')
    return
  }
  if (!Number.isInteger(priorityForm.priorityNo) || priorityForm.priorityNo < 1 || priorityForm.priorityNo > 2147483647) {
    message.warning('优先级必须为 1 到 2147483647 之间的整数')
    return
  }
  prioritySaving.value = true
  try {
    await MesProScheduleOrderApi.updateScheduleOrder({
      id: priorityForm.id,
      promiseDate: priorityForm.promiseDate || undefined,
      plannedStartTime: priorityForm.plannedStartTime || undefined,
      priorityNo: priorityForm.priorityNo,
      remark: priorityForm.remark
    })
    message.success('排产工单已调整')
    priorityDialogVisible.value = false
    await getScheduleOrderList()
  } finally {
    prioritySaving.value = false
  }
}

const openPromiseDateDialog = (row: MesProScheduleOrderVO) => {
  if (row.frozen) {
    message.warning('排产工单已冻结，不能设置承诺交期')
    return
  }
  promiseDateTarget.value = row
  promiseDateForm.id = row.id
  promiseDateForm.promiseDate = row.promiseDate || ''
  promiseDateForm.priorityNo = Number(row.priorityNo || 1)
  promiseDateForm.remark = row.remark || ''
  promiseDateDialogVisible.value = true
}

const submitPromiseDateReset = async () => {
  if (!promiseDateForm.id) {
    message.warning('排产工单编号不能为空')
    return
  }
  if (!promiseDateForm.promiseDate) {
    message.warning('承诺交期不能为空')
    return
  }
  if (!Number.isInteger(promiseDateForm.priorityNo) || promiseDateForm.priorityNo < 1 || promiseDateForm.priorityNo > 2147483647) {
    message.warning('优先级必须为 1 到 2147483647 之间的整数')
    return
  }
  promiseDateSaving.value = true
  try {
    await MesProScheduleOrderApi.updateScheduleOrder({
      id: promiseDateForm.id,
      promiseDate: promiseDateForm.promiseDate,
      priorityNo: promiseDateForm.priorityNo,
      remark: promiseDateForm.remark
    })
    message.success('承诺交期已更新')
    promiseDateDialogVisible.value = false
    await getScheduleOrderList()
  } finally {
    promiseDateSaving.value = false
  }
}

const openFreezeDialog = (row: MesProScheduleOrderVO) => {
  openFreezeRows([row])
}

const openFreezeRows = (rows: MesProScheduleOrderVO[]) => {
  const availableRows = rows.filter((item) => !item.frozen)
  if (!availableRows.length) {
    message.warning('请选择未冻结的排产工单')
    return
  }
  batchActionRows.value = availableRows
  batchActionReason.value = ''
  freezeDialogVisible.value = true
}

const submitScheduleOrderFreeze = async () => {
  if (!batchActionRows.value.length) {
    message.warning('排产工单不能为空')
    return
  }
  if (!batchActionReason.value.trim()) {
    message.warning('冻结原因不能为空')
    return
  }
  batchActionSaving.value = true
  try {
    await MesProScheduleOrderApi.freezeScheduleOrders({
      ids: batchActionRows.value.map((item) => item.id),
      reason: batchActionReason.value
    })
    message.success('排产工单已冻结')
    freezeDialogVisible.value = false
    await getScheduleOrderList()
  } finally {
    batchActionSaving.value = false
  }
}

const openUnfreezeDialog = (row: MesProScheduleOrderVO) => {
  openUnfreezeRows([row])
}

const openUnfreezeRows = (rows: MesProScheduleOrderVO[]) => {
  const availableRows = rows.filter((item) => item.frozen)
  if (!availableRows.length) {
    message.warning('请选择已冻结的排产工单')
    return
  }
  batchActionRows.value = availableRows
  batchActionReason.value = ''
  unfreezeDialogVisible.value = true
}

const submitScheduleOrderUnfreeze = async () => {
  if (!batchActionRows.value.length) {
    message.warning('排产工单不能为空')
    return
  }
  if (!batchActionReason.value.trim()) {
    message.warning('解冻原因不能为空')
    return
  }
  batchActionSaving.value = true
  try {
    await MesProScheduleOrderApi.unfreezeScheduleOrders({
      ids: batchActionRows.value.map((item) => item.id),
      reason: batchActionReason.value
    })
    message.success('排产工单已解冻')
    unfreezeDialogVisible.value = false
    await getScheduleOrderList()
  } finally {
    batchActionSaving.value = false
  }
}

const submitScheduleOrderDelete = async () => {
  if (!batchActionRows.value.length) {
    message.warning('排产工单不能为空')
    return
  }
  if (!batchActionReason.value.trim()) {
    message.warning('删除原因不能为空')
    return
  }
  if (!deleteImpact.value?.updateTime) {
    message.error('排产工单缺少最后更新时间，请刷新后重试')
    return
  }
  batchActionSaving.value = true
  try {
    await MesProScheduleOrderApi.deleteScheduleOrders({
      items: batchActionRows.value.map((item) => ({
        id: item.id,
        expectedUpdateTime: deleteImpact.value!.updateTime
      })),
      reason: batchActionReason.value
    })
    message.success('排产工单已删除')
    deleteDialogVisible.value = false
    await getScheduleOrderList()
  } finally {
    batchActionSaving.value = false
  }
}

const openDeleteDialog = async (row: MesProScheduleOrderVO) => {
  batchActionRows.value = [row]
  batchActionReason.value = ''
  deleteImpact.value = undefined
  deleteDialogVisible.value = true
  deleteImpactLoading.value = true
  try {
    deleteImpact.value = await MesProScheduleOrderApi.getDeleteImpact(row.id)
  } finally {
    deleteImpactLoading.value = false
  }
}

const openManualFinishDialog = (row: MesProScheduleOrderVO) => {
  manualFinishTarget.value = row
  manualFinishReason.value = ''
  manualFinishDialogMode.value = 'MANUAL_FINISH'
  manualFinishDialogVisible.value = true
}

const openRevokeManualFinishDialog = (row: MesProScheduleOrderVO) => {
  manualFinishTarget.value = row
  manualFinishReason.value = ''
  manualFinishDialogMode.value = 'REVOKE_MANUAL_FINISH'
  manualFinishDialogVisible.value = true
}

const submitManualFinishAction = async () => {
  if (!manualFinishTarget.value?.id) {
    message.warning('排产工单编号不能为空')
    return
  }
  if (!manualFinishReason.value.trim()) {
    message.warning(
      manualFinishDialogMode.value === 'MANUAL_FINISH' ? '完成原因不能为空' : '撤销完成原因不能为空'
    )
    return
  }
  const confirmText =
    manualFinishDialogMode.value === 'MANUAL_FINISH'
      ? '确认手工结束该排产工单吗？这只关闭工单，实际报工数量和生产进度保持真实记录，可撤销结束。'
      : '确认撤销该排产工单的完成状态吗？撤销后将根据真实工序进度恢复汇总状态。'
  await message.confirm(confirmText)
  manualFinishSaving.value = true
  try {
    if (manualFinishDialogMode.value === 'MANUAL_FINISH') {
      await MesProScheduleOrderApi.manualFinishScheduleOrder({
        id: manualFinishTarget.value.id,
        reason: manualFinishReason.value
      })
      message.success('排产工单已完成')
    } else {
      await MesProScheduleOrderApi.revokeManualFinishScheduleOrder({
        id: manualFinishTarget.value.id,
        reason: manualFinishReason.value
      })
      message.success('排产工单已撤销完成')
    }
    manualFinishDialogVisible.value = false
    await getScheduleOrderList()
  } finally {
    manualFinishSaving.value = false
  }
}









const handleScheduleOrderTabChange = async (tabName: string | number) => {
  if (tabName !== 'workOrderAdmission') {
    return
  }
  selectedWorkOrders.value = []
  await getWorkOrderAdmissionList()
}

const getWorkOrderAdmissionList = async () => {
  const requestSerial = ++workOrderAdmissionRequestSerial
  const requestStartedAt = performance.now()
  const listFilters = workOrderAdmissionQueryParams.listFilters
  let filterCount: number | undefined
  if (typeof listFilters === 'string') {
    try {
      const parsedFilters = JSON.parse(listFilters)
      filterCount = Array.isArray(parsedFilters) ? parsedFilters.length : undefined
    } catch (error) {
      console.warn('[MES-ADMISSION-QUERY] 无法统计筛选条件数量', error)
    }
  }
  console.info('[MES-ADMISSION-QUERY] stage=start', {
    requestSerial,
    pageNo: workOrderAdmissionQueryParams.pageNo,
    pageSize: workOrderAdmissionQueryParams.pageSize,
    filterCount
  })
  workOrderAdmissionLoading.value = true
  workOrderAdmissionLoadError.value = ''
  // 新条件开始查询即移除旧结果，失败时不能把旧行误当作本次结果。
  workOrderAdmissionList.value = []
  // 加载期间保留总数，避免分页器将目标页收缩到第一页并重复查询。
  selectedWorkOrders.value = []
  try {
    const data = await MesProScheduleOrderApi.getAdmissionDiff(workOrderAdmissionQueryParams)
    if (requestSerial !== workOrderAdmissionRequestSerial) {
      console.info('[MES-ADMISSION-QUERY] stage=superseded', {
        requestSerial,
        elapsedMs: Math.round(performance.now() - requestStartedAt)
      })
      return false
    }
    workOrderAdmissionList.value = data.list || []
    workOrderAdmissionTotal.value = data.total || 0
    console.info('[MES-ADMISSION-QUERY] stage=complete', {
      requestSerial,
      elapsedMs: Math.round(performance.now() - requestStartedAt),
      total: workOrderAdmissionTotal.value,
      pageRows: workOrderAdmissionList.value.length
    })
    return true
  } catch (error) {
    if (requestSerial === workOrderAdmissionRequestSerial) {
      workOrderAdmissionTotal.value = 0
      workOrderAdmissionLoadError.value = `本次查询未成功，未显示查询结果：${error instanceof Error ? error.message : String(error)}`
      console.error('[MES] 加载来源工单列表失败', error)
      console.error('[MES-ADMISSION-QUERY] stage=failed', {
        requestSerial,
        elapsedMs: Math.round(performance.now() - requestStartedAt),
        error
      })
      message.error(
        `加载来源工单列表失败：${error instanceof Error ? error.message : String(error)}`
      )
    }
    throw error
  } finally {
    if (requestSerial === workOrderAdmissionRequestSerial) {
      workOrderAdmissionLoading.value = false
    }
  }
}

const workOrderAdmissionMultiFilter = useTableMultiFilter(
  'mes.pro.scheduleOrder.admissionDiff',
  workOrderAdmissionMultiFilterDefinitions,
  workOrderAdmissionQueryParams,
  getWorkOrderAdmissionList
)

const handleWorkOrderAdmissionSelectionChange = (rows: MesProScheduleOrderAdmissionDiffRowVO[]) => {
  selectedWorkOrders.value = rows
}

const getMainTableCellClassName = ({ column }: { column: { property?: string } }) => {
  const wrapColumns = new Set(['erpWorkOrderCode', 'productCode'])
  return wrapColumns.has(column.property || '') ? 'schedule-order-pool__main-table__cell--wrap' : ''
}

const getScheduleOrderRowClassName = ({ row }: { row: MesProScheduleOrderVO }) => {
  const classes: string[] = []
  if (row.frozen) {
    classes.push('schedule-order-pool__row--frozen')
  }
  if (Number(row.blockingIssueCount || 0) > 0) {
    classes.push('schedule-order-pool__row--blocked')
  }
  return classes.join(' ')
}

const getScheduleOrderReplanBlockReason = (row: MesProScheduleOrderVO) => {
  if (row.removedFromSchedule) return '排产工单已删除'
  if (row.frozen) return '已冻结'
  const sourceWorkOrderStatus = Number(row.sourceWorkOrderStatus)
  if (sourceWorkOrderStatus === MesProWorkOrderStatusEnum.FINISHED) return '生产订单已完成'
  if (sourceWorkOrderStatus === MesProWorkOrderStatusEnum.CANCELED) return '生产订单已取消'
  if (Number(row.status) === SCHEDULE_ORDER_STATUS_FINISHED) return '已完成'
  if (Number(row.status) === SCHEDULE_ORDER_STATUS_CANCELED) return '已取消'
  return '不满足重排条件'
}

const handleRemovedScheduleOrdersChange = async (value: string | number | boolean) => {
  scheduleOrderQueryParams.removedFromSchedule = Boolean(value)
  scheduleOrderQueryParams.pageNo = 1
  selectedScheduleOrders.value = []
  await getScheduleOrderList()
}

const isScheduleOrderReplanable = (row: MesProScheduleOrderVO) => {
  const status = Number(row.status)
  const sourceWorkOrderStatus = Number(row.sourceWorkOrderStatus)
  return (
    !row.removedFromSchedule &&
    !row.frozen &&
    status !== SCHEDULE_ORDER_STATUS_FINISHED &&
    status !== SCHEDULE_ORDER_STATUS_CANCELED &&
    sourceWorkOrderStatus !== MesProWorkOrderStatusEnum.FINISHED &&
    sourceWorkOrderStatus !== MesProWorkOrderStatusEnum.CANCELED
  )
}

const getLastReplanParticipatingScheduleOrderIdSet = () => {
  return new Set(
    lastReplanParticipatingScheduleOrderIds.value
      .map((id) => Number(id))
      .filter((id) => Number.isFinite(id) && id > 0)
  )
}

const normalizePositiveId = (value: unknown) => {
  const id = Number(value)
  return Number.isFinite(id) && id > 0 ? id : undefined
}

const resolveReplanTaskWorkOrderId = (task: any) => {
  const directWorkOrderId = normalizePositiveId(task?.workOrderId)
  if (directWorkOrderId) {
    return directWorkOrderId
  }
  const parent = String(task?.parent || '')
  if (!parent.startsWith('301_')) {
    return undefined
  }
  return normalizePositiveId(parent.replace('301_', ''))
}

const resolveReplanParticipatingScheduleOrderIds = (
  preview: ProTaskAutoScheduleReplanPreviewRespVO,
  candidateRows: MesProScheduleOrderVO[]
) => {
  const workOrderIds = new Set<number>()
  const scheduleOrderIds = new Set<number>()

  const previewTasks = preview.tasks || []
  const workOrderAnalyses = preview.workOrderAnalyses || []
  const protectedTasks = preview.protectedTasks || []

  previewTasks.forEach((task: any) => {
    const workOrderId = resolveReplanTaskWorkOrderId(task)
    if (workOrderId) {
      workOrderIds.add(workOrderId)
    }
  })
  workOrderAnalyses.forEach((analysis) => {
    const workOrderId = normalizePositiveId(analysis.workOrderId)
    if (workOrderId) {
      workOrderIds.add(workOrderId)
    }
  })
  protectedTasks.forEach((task) => {
    const scheduleOrderId = normalizePositiveId(task.scheduleOrderId)
    if (scheduleOrderId) {
      scheduleOrderIds.add(scheduleOrderId)
    }
  })

  candidateRows.forEach((row) => {
    const scheduleOrderId = normalizePositiveId(row.id)
    if (!scheduleOrderId) {
      return
    }
    const workOrderId = normalizePositiveId(row.workOrderId)
    if (scheduleOrderIds.has(scheduleOrderId) || (workOrderId && workOrderIds.has(workOrderId))) {
      scheduleOrderIds.add(scheduleOrderId)
    }
  })

  return Array.from(scheduleOrderIds)
}

const isScheduleOrderParticipatingInLastReplan = (row: MesProScheduleOrderVO) => {
  const scheduleOrderId = normalizePositiveId(row.id)
  return Boolean(
    scheduleOrderId && getLastReplanParticipatingScheduleOrderIdSet().has(scheduleOrderId)
  )
}

const getScheduleOrderSourceCodeText = (row: MesProScheduleOrderVO) => {
  const completedSuffix =
    row.manualFinished ? '(已手工结束)' : Number(row.status) === SCHEDULE_ORDER_STATUS_FINISHED ? '(已完成)' : ''
  return `${row.erpWorkOrderCode}${completedSuffix}`
}

const getScheduleOrderProductCodeClass = (row: MesProScheduleOrderVO) => {
  return isScheduleOrderParticipatingInLastReplan(row)
    ? 'schedule-order-pool__product-code schedule-order-pool__product-code--scheduled'
    : 'schedule-order-pool__product-code schedule-order-pool__product-code--unscheduled'
}

const isScheduleOrderSelectable = (row: MesProScheduleOrderVO) => {
  return isScheduleOrderReplanable(row)
}

const isAdmissionRowSelectable = (row: MesProScheduleOrderAdmissionDiffRowVO) => {
  return Boolean(row.selectable && row.admissionStatus === 'READY_TO_ADMIT')
}

const isAdmissionRowAdmitted = (row: MesProScheduleOrderAdmissionDiffRowVO) => {
  return Boolean(row.scheduleOrderId || row.admissionStatus === 'ALREADY_ADMITTED')
}

const isMissingRouteRow = (row: MesProScheduleOrderAdmissionDiffRowVO) => {
  return row.reasonCode === 'BLOCKED_MISSING_ROUTE' && Number(row.productId) > 0
}

const formatRouteBindingOptionLabel = (route: ProRouteVO) => {
  const code = route.code ? `${route.code} / ` : ''
  const status = route.status === CommonStatusEnum.ENABLE ? '（已启用，可新增产品）' : ''
  return `${code}${route.name || route.id}${status}`
}

const openRouteBindingDialog = async (row: MesProScheduleOrderAdmissionDiffRowVO) => {
  if (!isMissingRouteRow(row)) {
    return
  }
  routeBindingTarget.value = row
  routeBindingRouteId.value = undefined
  routeBindingRouteOptions.value = []
  routeBindingOptionsError.value = ''
  routeBindingDialogVisible.value = true
  routeBindingOptionsLoading.value = true
  try {
    routeBindingRouteOptions.value = await ProRouteApi.getRouteItemBindingList()
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    routeBindingOptionsError.value = `加载工艺路线失败：${errorMessage}`
  } finally {
    routeBindingOptionsLoading.value = false
  }
}

const submitRouteBinding = async () => {
  const target = routeBindingTarget.value
  const routeId = routeBindingRouteId.value
  if (!target || !isMissingRouteRow(target)) {
    message.error('当前工单缺少有效的产品物料身份，不能绑定工艺路线')
    return
  }
  if (!routeId) {
    message.warning('请选择工艺路线')
    return
  }
  const route = routeBindingRouteOptions.value.find((item) => item.id === routeId)
  if (!route) {
    message.error('所选工艺路线不可用于产品绑定，请重新选择')
    return
  }
  routeBindingSaving.value = true
  routeBindingSavingWorkOrderId.value = target.workOrderId
  try {
    await ProRouteProductApi.saveRouteProductByItem({
      itemId: target.productId!,
      routeId
    })
    message.success('工艺路线绑定成功，正在刷新来源工单分析')
    routeBindingDialogVisible.value = false
    await getWorkOrderAdmissionList()
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`工艺路线绑定失败：${errorMessage}`)
  } finally {
    routeBindingSaving.value = false
    routeBindingSavingWorkOrderId.value = undefined
  }
}

const openErpCleanupPreview = () => {
  erpWorkOrderCleanupDialogVisible.value = true
  if (!erpWorkOrderCleanupAnalyzing.value && !erpWorkOrderCleanupPreview.value && !erpWorkOrderCleanupError.value) {
    void analyzeErpMissingWorkOrders()
  }
}

const analyzeErpMissingWorkOrders = async () => {
  if (erpWorkOrderCleanupAnalyzing.value || erpWorkOrderCleanupDeleting.value) return
  erpWorkOrderCleanupDialogVisible.value = true
  erpWorkOrderCleanupAnalyzing.value = true
  erpWorkOrderCleanupPreview.value = undefined
  erpWorkOrderCleanupError.value = ''
  try {
    const preview = await MesProScheduleOrderApi.analyzeErpMissingWorkOrders()
    erpWorkOrderCleanupPreview.value = preview
  } catch (error) {
    erpWorkOrderCleanupError.value = `全量预检失败，未执行删除：${error instanceof Error ? error.message : String(error)}。请重新预检，不能依据本次失败执行清理。`
  } finally {
    erpWorkOrderCleanupAnalyzing.value = false
  }
}

const confirmDeleteErpMissingWorkOrders = async () => {
  const preview = erpWorkOrderCleanupPreview.value
  if (
    !preview ||
    erpWorkOrderCleanupAnalyzing.value ||
    erpWorkOrderCleanupDeletableItems.value.length === 0 ||
    erpWorkOrderCleanupDeleting.value ||
    erpWorkOrderCleanupError.value
  )
    return
  erpWorkOrderCleanupDeleting.value = true
  try {
    const deletedCount = await MesProScheduleOrderApi.deleteErpMissingWorkOrders({
      environmentKey: preview.environmentKey,
      items: erpWorkOrderCleanupDeletableItems.value.map((item) => ({
        workOrderId: item.workOrderId,
        syncRecordId: item.syncRecordId,
        sourceFid: item.sourceFid,
        sourceBillNo: item.sourceBillNo,
        sourceMaterialNumber: item.sourceMaterialNumber
      }))
    })
    erpWorkOrderCleanupDialogVisible.value = false
    message.success(`已删除 ${deletedCount} 个来源系统中不存在的工单`)
    selectedWorkOrders.value = []
    workOrderAdmissionQueryParams.pageNo = 1
    await getWorkOrderAdmissionList()
  } catch (error) {
    erpWorkOrderCleanupError.value = `清理失败：${error instanceof Error ? error.message : String(error)}。请关闭弹框后重新分析。`
    message.error(erpWorkOrderCleanupError.value)
  } finally {
    erpWorkOrderCleanupDeleting.value = false
  }
}

const deleteSelectedWorkOrders = async () => {
  const ids = selectedWorkOrders.value.map((row) => row.workOrderId)
  if (!ids.length || selectedWorkOrderDeleting.value) return
  try {
    await message.confirm(
      `确认删除选中的 ${ids.length} 个来源工单？已进入排产、生产或有下游记录的工单将保留，并显示原因。仅删除本系统工单及来源关联，不删除原单；后续数据更新可能重新导入。`
    )
  } catch (action) {
    if (action === 'cancel' || action === 'close') return
    throw action
  }
  selectedWorkOrderDeleting.value = true
  try {
    const result = await MesProScheduleOrderApi.deleteSelectedWorkOrders(ids)
    selectedWorkOrders.value = []
    erpWorkOrderCleanupPreview.value = undefined
    workOrderAdmissionQueryParams.pageNo = 1
    await ElMessageBox.alert(
      h('div', { style: { whiteSpace: 'pre-wrap', maxHeight: '60vh', overflowY: 'auto' } },
        `已删除 ${result.deletedCount} 个工单，保留 ${result.retainedItems.length} 个。` +
        result.retainedItems.map((item) => `\n${item.workOrderCode}：${businessDisplayText(item.reason || '')}`).join('')),
      '工单删除结果',
      { type: result.retainedItems.length ? 'warning' : 'success', confirmButtonText: '知道了',
        closeOnClickModal: false, closeOnPressEscape: false, showClose: false }
    )
    await getWorkOrderAdmissionList()
  } finally {
    selectedWorkOrderDeleting.value = false
  }
}

const submitWorkOrderAdmission = async () => {
  const rows = selectedWorkOrders.value.filter(isAdmissionRowSelectable)
  if (rows.length === 0) {
    message.warning('请先选择需要加入排产工单池的生产订单')
    return
  }
  workOrderAdmissionSaving.value = true
  try {
    await MesProScheduleOrderApi.createFromWorkOrders({
      workOrderIds: rows.map((workOrder) => workOrder.workOrderId)
    })
    message.success(`已将 ${rows.length} 个生产订单加入排产工单池`)
    selectedWorkOrders.value = []
    await getWorkOrderAdmissionList()
    await getScheduleOrderList()
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    await ElMessageBox.alert(
      h('div', {
        style: {
          whiteSpace: 'pre-wrap',
          overflowWrap: 'anywhere',
          maxHeight: '60vh',
          overflowY: 'auto'
        }
      }, errorMessage),
      '暂时无法加入排产工单池',
      {
        type: 'warning',
        customStyle: { width: '640px', maxWidth: 'calc(100vw - 32px)' },
        confirmButtonText: '知道了',
        closeOnClickModal: false,
        closeOnPressEscape: false,
        showClose: false
      }
    )
  } finally {
    workOrderAdmissionSaving.value = false
  }
}

const showAllProcessOrders = () => {
  const query = { ...route.query }
  for (const key of ['sourceApplyLogId', 'sourceRouteId', 'sourceRouteVersionId', 'sourceRouteProcessId', 'sourceScheduleOrderIds']) delete query[key]
  query.source = 'process-all-orders'
  window.location.assign(router.resolve({ name: 'MesProScheduleOrder', query }).href)
}
const applyRouteProcessFilter = () => {
  for (const key of ['currentProcessId', 'sourceApplyLogId', 'sourceRouteId', 'sourceRouteVersionId', 'sourceRouteProcessId', 'sourceScheduleOrderIds'] as const) scheduleOrderQueryParams[key] = undefined
  const currentProcessId = Array.isArray(route.query.currentProcessId)
    ? route.query.currentProcessId[0]
    : route.query.currentProcessId
  if (!currentProcessId) {
    if (route.query.source === 'scheduler-workbench' || Object.keys(route.query).some((key) => key.startsWith('sourceApply') || key.startsWith('sourceRoute') || key === 'sourceScheduleOrderIds')) throw new Error('来源统计范围缺少工序，请返回工作台刷新')
    return
  }
  const processId = String(currentProcessId)
  if (!/^[1-9]\d*$/.test(processId)) {
    throw new Error(`当前工序筛选参数不是有效编号: ${currentProcessId}`)
  }
  const sourceFields = ['sourceApplyLogId', 'sourceRouteId', 'sourceRouteVersionId', 'sourceRouteProcessId'] as const
  for (const key of sourceFields) {
    const value = route.query[key]
    if (value != null && (Array.isArray(value) || !/^[1-9]\d*$/.test(String(value)))) throw new Error('来源统计范围参数无效，请返回工作台刷新')
    scheduleOrderQueryParams[key] = value == null ? undefined : String(value)
  }
  const ids = route.query.sourceScheduleOrderIds
  scheduleOrderQueryParams.sourceScheduleOrderIds = ids == null ? undefined : (Array.isArray(ids) ? ids : [ids]).map(String)
  if (scheduleOrderQueryParams.sourceScheduleOrderIds?.some((id) => !/^[1-9]\d*$/.test(id))) throw new Error('来源订单编号无效')
  if (route.query.source === 'scheduler-workbench' && (!scheduleOrderQueryParams.sourceApplyLogId || !scheduleOrderQueryParams.sourceScheduleOrderIds?.length)) throw new Error('来源统计范围已失效，请返回工作台刷新')
  if (route.query.source === 'scheduler-workbench' || sourceFields.some((key) => route.query[key] != null) || ids != null) {
    if (sourceFields.some((key) => !scheduleOrderQueryParams[key]) || !scheduleOrderQueryParams.sourceScheduleOrderIds?.length) throw new Error('来源统计范围不完整，请返回工作台刷新')
  }
  scheduleOrderQueryParams.currentProcessId = processId
  scheduleOrderQueryParams.pageNo = 1
}

watch(
  () => scheduleOrderSortState.value.order,
  () => {
    void syncScheduleOrderPriorityAriaSort()
  }
)

watch(
  () => scheduleOrderSortState.value.prop,
  () => {
    void syncScheduleOrderPriorityAriaSort()
  }
)

const normalizeScheduleOrderRefreshCode = (value: unknown) => String(value ?? '').trim()

const shouldRefreshScheduleOrderList = (payload?: MesScheduleOrderRefreshPayload) => {
  const scheduleOrderCodes = new Set(
    (payload?.scheduleOrderCodes || []).map(normalizeScheduleOrderRefreshCode).filter(Boolean)
  )
  const workOrderCodes = new Set(
    (payload?.workOrderCodes || []).map(normalizeScheduleOrderRefreshCode).filter(Boolean)
  )
  if (!scheduleOrderCodes.size && !workOrderCodes.size) {
    return true
  }
  return scheduleOrderList.value.some((row) => {
    const scheduleOrderCode = normalizeScheduleOrderRefreshCode(row.code)
    const workOrderCode = normalizeScheduleOrderRefreshCode(row.erpWorkOrderCode)
    return (
      (scheduleOrderCode && scheduleOrderCodes.has(scheduleOrderCode)) ||
      (workOrderCode && workOrderCodes.has(workOrderCode))
    )
  })
}

const handleScheduleOrderRefresh = async (payload?: MesScheduleOrderRefreshPayload) => {
  if (!shouldRefreshScheduleOrderList(payload)) {
    return
  }
  await getScheduleOrderList()
  await loadLatestSuccessfulScheduleApplyTime()
}

useEmitt({
  name: MES_SCHEDULE_ORDER_REFRESH_EVENT,
  callback: handleScheduleOrderRefresh
})

// 已发送但未收到成功结果时，保留原始请求，不能刷新 token 后换 key 重发。
const pendingReplanApply = ref<{
  payload: ProTaskAutoScheduleReplanApplyReqVO
  participatingScheduleOrderIds: number[]
} | null>(null)

const buildReplanApplyIdempotencyKey = () => `MES-SCHEDULE-REPLAN-${generateUUID()}`

// 这两个明确的业务拒绝发生在正式应用之前，可重新预览获取日历 token。
const REPLAN_UNAPPLIED_CALENDAR_ERROR_CODES = new Set(['1040250011', '1040250012'])

const buildReplanApplySuccessMessage = (result: ProTaskAutoScheduleApplyRespVO) => {
  const createdCount = result.createdTaskIds?.length ?? 0
  const deletedCount = result.deletedTaskIds?.length ?? 0
  const preservedCount = result.preservedTaskIds?.length ?? 0
  const appliedWorkOrderCount = result.summary?.appliedWorkOrderCount
  const blockedWorkOrderCount = result.summary?.blockedWorkOrderCount
  const skippedWorkOrderCount = result.summary?.skippedWorkOrderCount
  const workOrderSummary = [
    appliedWorkOrderCount !== undefined ? `应用工单 ${appliedWorkOrderCount} 个` : '',
    blockedWorkOrderCount !== undefined ? `标记阻断 ${blockedWorkOrderCount} 个` : '',
    skippedWorkOrderCount !== undefined ? `跳过 ${skippedWorkOrderCount} 个` : ''
  ]
    .filter(Boolean)
    .join('，')
  return `应用重排成功：${workOrderSummary ? `${workOrderSummary}，` : ''}正式排程已更新，新增任务 ${createdCount} 个，删除任务 ${deletedCount} 个，保留任务 ${preservedCount} 个。`
}

const applyReplan = async () => {
  if (replanApplyLoading.value) return
  replanApplyLoading.value = true
  replanError.value = ''
  let applicationResult: ProTaskAutoScheduleApplyRespVO | undefined
  try {
    if (!hasReplanPermission.value) throw new Error('当前账号没有手动重排权限')
    let pending = pendingReplanApply.value
    if (!pending) {
      // 在第一个异步调用前固定本次范围，执行时的勾选变化不影响请求。
      const scopeRows = selectedScheduleOrders.value.map((row) => ({ ...row }))
      if (!scopeRows.length) throw new Error('请先勾选需要重排的排产工单')
      const blockedRows = scopeRows.filter((row) => !isScheduleOrderReplanable(row))
      if (blockedRows.length) {
        throw new Error(
          `排产工单不可重排：${blockedRows.map((row) => `${row.code || row.id}（${getScheduleOrderReplanBlockReason(row)}）`).join('，')}`
        )
      }
      const settings = await SchedulerWorkbenchApi.getPolicySettings(true)
      if (
        !Number.isInteger(settings.manualReplanStartOffsetDays) ||
        settings.manualReplanStartOffsetDays < 0 ||
        !['PLANNED', 'ACTUAL'].includes(settings.manualReplanRuntimeCapacityBasis)
      ) {
        throw new Error('工作台手动重排设置无效，请在排产员工作台检查并保存设置')
      }
      const startDate = dayjs().add(settings.manualReplanStartOffsetDays, 'day').startOf('day')
      if (!startDate.isValid() || startDate.year() > 9999)
        throw new Error('工作台重排开始天数超出有效日期范围')
      const applyRequest: ProTaskAutoSchedulePreviewReqVO = {
        scheduleOrderIds: scopeRows.map((row) => row.id),
        startTime: startDate.format('YYYY-MM-DD HH:mm:ss'),
        runtimeCapacityBasis: settings.manualReplanRuntimeCapacityBasis,
        preserveManualLockedTasks: true
      }
      preflightResult.value = await MesProScheduleOrderApi.preflightScheduleOrders(
        {
          scopeType: 'SELECTED',
          scheduleOrderIds: applyRequest.scheduleOrderIds,
          includeAdmissionDiff: false,
          startTime: applyRequest.startTime,
          capacityMode: applyRequest.runtimeCapacityBasis
        },
        true
      )
      if (preflightHasGlobalBlockedIssue.value) {
        throw new Error(
          '排产前检查存在无法归因到工单的阻断问题：' +
            (preflightResult.value.issues || [])
              .filter(
                (issue) =>
                  issue.severity === 'BLOCKED' && !isPreflightIssueAttributableToWorkOrder(issue)
              )
              .map((issue) => businessDisplayText(issue.message || ''))
              .join('；')
        )
      }
      if (hasErpSourceWarning(preflightResult.value)) {
        throw new Error(
          '工单缺少正式来源记录，已停止重排。请先处理来源问题：' +
            (preflightResult.value.issues || [])
              .filter((issue) => issue.reasonCode === 'WARN_ERP_SYNC_RECORD_MISSING')
              .map((issue) => businessDisplayText(issue.message || ''))
              .join('；')
        )
      }
      const freshPreview = await ProTaskAutoScheduleApi.replanPreview(applyRequest, true)
      if (!freshPreview?.calendarContextToken)
        throw new Error('重排预览缺少日历上下文，不能应用重排')
      if (hasGlobalReplanBlockingIssue(freshPreview)) {
        throw new Error(
          '重排预览存在无法归因到工单的阻断问题，不能应用重排：' +
            (freshPreview.issues || [])
              .filter((issue) => issue.severity === 'BLOCKING')
              .map((issue) => businessDisplayText(issue.message || ''))
              .join('；')
        )
      }
      try {
        const warnings = (freshPreview.issues || []).filter((issue) => issue.severity === 'WARNING')
        await ElMessageBox.confirm(h('div', [
          h('p', '将重排所选 ' + scopeRows.length + ' 个工单：' + scopeRows.map((row) => row.code).join('、')),
          ...scopeRows.map((row) => h('p', `${row.code}：产品数量 ${formatQuantity(row.quantity)}，工序累计量 ${formatQuantity(row.totalQuantity)}，工序未完成 ${formatQuantity(row.uncompletedQuantity)}`)),
          h('p', '开始日期：' + applyRequest.startTime + '。更新所选工单的可重排任务，保留执行中、已有报工及受保护任务。'),
          h('p', `预览新增任务 ${freshPreview.summary.generatedTaskCount} 个，保留任务 ${freshPreview.summary.preservedTaskCount} 个，阻断问题 ${freshPreview.summary.blockingIssueCount} 条。`),
          ...(freshPreview.issues || []).filter((issue) => issue.severity === 'BLOCKING')
            .map((issue) => h('p', `${issue.workOrderCode || '工单阻断'}：${businessDisplayText(issue.message || '')}`)),
          warnings.length ? h(ReplanWarnings, { issues: warnings }) : h('p', '本次预览没有告警。')
        ]), '确认重排范围', {
          confirmButtonText: '确认重排', cancelButtonText: '取消', type: 'warning',
          customClass: 'schedule-replan-result-box'
        })
      } catch (error) {
        if (error === 'cancel' || error === 'close') return
        throw error
      }
      pending = {
        payload: {
          ...applyRequest,
          calendarContextToken: freshPreview.calendarContextToken,
          idempotencyKey: buildReplanApplyIdempotencyKey()
        },
        participatingScheduleOrderIds: resolveReplanParticipatingScheduleOrderIds(
          freshPreview,
          scopeRows
        )
      }
      pendingReplanApply.value = pending
    }
    applicationResult = await ProTaskAutoScheduleApi.replanApply(pending.payload, true)
    pendingReplanApply.value = null
    lastReplanParticipatingScheduleOrderIds.value = applicationResult.applied
      ? pending.participatingScheduleOrderIds
      : []
    clearScheduleOrderSelection()
    // 无论后续列表读取是否成功，都通知甘特图正式应用结果。
    emitter.emit(MES_PRO_TASK_GANTT_REFRESH_EVENT, {
      source: 'REPLAN_APPLY',
      scheduleOrderIds: lastReplanParticipatingScheduleOrderIds.value
    })
    await getScheduleOrderList(true)
    await loadLatestSuccessfulScheduleApplyTime(true)
  } catch (error) {
    if (
      error instanceof Error &&
      REPLAN_UNAPPLIED_CALENDAR_ERROR_CODES.has(String((error as Error & { code?: unknown }).code))
    ) {
      pendingReplanApply.value = null
    }
    console.error('[MES] 应用重排失败', error)
    replanError.value = applicationResult
      ? `${applicationResult.applied ? '重排已应用成功' : '本次未应用排产'}，但页面刷新失败，请刷新列表核对结果。${error instanceof Error ? error.message : String(error)}`
      : error instanceof Error
        ? error.message
        : String(error)
  } finally {
    replanApplyLoading.value = false
  }
  if (applicationResult) {
    const warnings = (applicationResult.issues || []).filter((issue) => issue.severity === 'WARNING')
    await ElMessageBox.alert(
      h(
        'div',
        { style: { whiteSpace: 'pre-wrap', maxHeight: '60vh', overflowY: 'auto', overflowWrap: 'anywhere' } },
        [h('p', (applicationResult.applied
          ? buildReplanApplySuccessMessage(applicationResult)
          : '本次未应用排产，请检查阻断或跳过原因。') +
          (applicationResult.applied
            ? ''
            : `应用工单 ${applicationResult.summary?.appliedWorkOrderCount ?? 0} 个，阻断 ${applicationResult.summary?.blockedWorkOrderCount ?? 0} 个，跳过 ${applicationResult.summary?.skippedWorkOrderCount ?? 0} 个。`) +
          (replanError.value ? `\n${replanError.value}` : '')),
          ...(warnings.length ? [h(ReplanWarnings, { issues: warnings })] : [])]
      ),
      applicationResult.applied ? '排产完成' : '本次未应用排产',
      {
        type:
          !applicationResult.applied ||
          applicationResult.summary?.blockingIssueCount > 0 ||
          warnings.length > 0 ||
          replanError.value
            ? 'warning'
            : 'success',
        confirmButtonText: '知道了',
        customClass: 'schedule-replan-result-box',
        closeOnClickModal: false,
        closeOnPressEscape: false,
        showClose: false
      }
    )
  }
}

const openDailyCompareDialog = async (row: MesProScheduleOrderVO) => {
  currentScheduleOrder.value = row
  dailyCompareDialogVisible.value = true
  dailyCompareStartDate.value = ''
  dailyCompareEndDate.value = ''
  await loadDailyCompare()
}

const loadDailyCompare = async () => {
  if (!currentScheduleOrder.value) return
  if (dailyCompareStartDate.value && dailyCompareEndDate.value
      && dailyCompareStartDate.value > dailyCompareEndDate.value) {
    message.error('开始日期不能晚于结束日期')
    return
  }
  dailyCompareLoading.value = true
  try {
    dailyCompareList.value = await MesProScheduleOrderApi.getDailyCompare({
      scheduleOrderId: currentScheduleOrder.value.id,
      startDate: dailyCompareStartDate.value || undefined,
      endDate: dailyCompareEndDate.value || undefined
    })
  } finally {
    dailyCompareLoading.value = false
  }
}

const openRouteDetail = (row: MesProScheduleOrderVO) => {
  router.push({
    name: 'MesProRouteEdit',
    params: {
      id: row.routeId
    },
    query: {
      tab: 'flow',
      routeProcessId: row.currentRouteProcessId ? String(row.currentRouteProcessId) : undefined
    }
  })
}

const openCurrentProcessRouteDetail = (row: MesProScheduleOrderVO) => {
  if (!row.routeId || !row.currentRouteProcessId) {
    message.warning('当前工序缺少路线节点，无法直达')
    return
  }
  openRouteDetail(row)
}

const openWorkOrder = (row: MesProScheduleOrderVO) => {
  if (!checkPermi(['mes:pro-work-order:query'])) return
  if (!row.erpWorkOrderCode) {
    return
  }
  router.push({
    path: '/mes/pro/work-order',
    query: { code: row.erpWorkOrderCode }
  })
}

const handleOpenProductionMaterialList = (row: MesProScheduleOrderVO) => {
  if (!checkPermi(['erp:production-material-list:query'])) return
  router.push({
    path: '/mes/business-data/material-list',
    query: { productionOrderNo: row.erpWorkOrderCode || row.code }
  })
}

const canOpenIssueAction = (action?: MesProScheduleOrderIssueActionVO) => {
  if (!action?.targetRouteName) {
    return false
  }
  return !action.requiredPermission || checkPermi([action.requiredPermission])
}

const openIssueAction = (action?: MesProScheduleOrderIssueActionVO) => {
  if (!action?.targetRouteName) {
    message.warning('入口未配置')
    return
  }
  if (!canOpenIssueAction(action)) {
    message.warning(`缺失权限 ${action.requiredPermission}`)
    return
  }
  const targetQuery = { ...(action.targetQuery || {}) }
  const routeId = targetQuery.routeId
  if (action.targetRouteName === 'MesProRouteEdit') {
    if (!routeId) {
      message.warning('入口缺少路线编号')
      return
    }
    delete targetQuery.routeId
    router.push({
      name: action.targetRouteName,
      params: { id: routeId },
      query: targetQuery
    })
    return
  }
  router.push({
    name: action.targetRouteName,
    query: targetQuery
  })
}

const normalizePercent = (value?: number) => {
  const percent = Number(value || 0)
  return Math.max(0, Math.min(100, Number(percent.toFixed(2))))
}

const formatPercent = (value?: number) => normalizePercent(value).toFixed(2)

const formatCapacityIntegerNumber = (value?: number) => {
  const capacity = Number(value || 0)
  return Number.isFinite(capacity)
    ? capacity.toLocaleString('zh-CN', { maximumFractionDigits: 0 })
    : '0'
}

const getProcessProgressStatus = (row: MesProScheduleOrderProcessVO) => {
  const plannedQuantity = Number(row.plannedQuantity || 0)
  const effectiveCompletedQuantity = Number(row.effectiveCompletedQuantity || 0)
  if (plannedQuantity > 0 && effectiveCompletedQuantity >= plannedQuantity) {
    return 'finished'
  }
  if (effectiveCompletedQuantity <= 0) {
    return row.plannedEndTime ? 'scheduled-not-started' : 'unscheduled'
  }
  return 'in-progress'
}

const getProcessProgressStatusText = (row: MesProScheduleOrderProcessVO) => {
  return (
    {
      finished: '已完成',
      'scheduled-not-started': '已排产未开始',
      unscheduled: '未排产',
      'in-progress': '进行中'
    }[getProcessProgressStatus(row)] || '未知'
  )
}

const getProcessProgressStatusTag = (row: MesProScheduleOrderProcessVO) => {
  return (
    {
      finished: 'success',
      'scheduled-not-started': 'primary',
      unscheduled: 'danger',
      'in-progress': 'warning'
    }[getProcessProgressStatus(row)] || 'info'
  )
}

const getProcessProgressRowClass = ({ row }: { row: MesProScheduleOrderProcessVO }) => {
  return `schedule-order-pool__process-row--${getProcessProgressStatus(row)}`
}

const formatDateTime = (value?: string | number | Date) => {
  return formatDateTimeValue(value, '-')
}

const getStartRiskText = (row: MesProScheduleOrderVO) => {
  if (!row.plannedStartTime || !row.latestStartTime) return ''
  const plannedStart = dayjs(row.plannedStartTime)
  const latestStart = dayjs(row.latestStartTime)
  if (!plannedStart.isValid() || !latestStart.isValid() || !plannedStart.isAfter(latestStart)) {
    return ''
  }

  const overdueMinutes = Math.max(1, Math.ceil(plannedStart.diff(latestStart, 'minute', true)))
  if (overdueMinutes < 60) return `晚于最晚开工 ${overdueMinutes} 分钟`
  if (overdueMinutes < 24 * 60) return `晚于最晚开工 ${Math.ceil(overdueMinutes / 60)} 小时`
  return `晚于最晚开工 ${Math.ceil(overdueMinutes / (24 * 60))} 天`
}

const isStartRisk = (row: MesProScheduleOrderVO) => Boolean(getStartRiskText(row))

const getDeliveryRiskText = (row: MesProScheduleOrderVO) => {
  if (!row.plannedEndTime || !row.promiseDate) return ''
  const plannedEndDate = dayjs(row.plannedEndTime).startOf('day')
  const promiseDate = dayjs(row.promiseDate).startOf('day')
  if (!plannedEndDate.isValid() || !promiseDate.isValid()) return ''

  const overdueDays = plannedEndDate.diff(promiseDate, 'day')
  return overdueDays > 0 ? `逾承诺交期 ${overdueDays} 天` : ''
}

const isDeliveryRisk = (row: MesProScheduleOrderVO) => Boolean(getDeliveryRiskText(row))

const buildManualFinishTooltip = (row: MesProScheduleOrderVO) => {
  return [
    row.manualFinishedTime ? `完成时间：${formatDateTime(row.manualFinishedTime)}` : '',
    row.manualFinishedReason ? `完成原因：${row.manualFinishedReason}` : ''
  ]
    .filter(Boolean)
    .join('\n')
}

const getAdmissionStatusText = (status: string) => {
  return (
    {
      READY_TO_ADMIT: '可入池',
      ALREADY_ADMITTED: '已入池',
      BLOCKED: '阻断',
      WARN: '警告'
    }[status] || '未知'
  )
}

const getScheduleOrderStatusText = (status?: number) => {
  return scheduleOrderStatusOptions.find((item) => item.value === Number(status))?.label || '-'
}

const getAdmissionStatusTag = (status: string, severity?: string) => {
  if (severity === 'BLOCKED') return 'danger'
  if (severity === 'WARN') return 'warning'
  return (
    {
      READY_TO_ADMIT: 'success',
      ALREADY_ADMITTED: 'info',
      BLOCKED: 'danger',
      WARN: 'warning'
    }[status] || 'info'
  )
}

const getAdmissionWorkOrderCodeClass = (row: MesProScheduleOrderAdmissionDiffRowVO) => {
  if (row.workOrderStatus === MesProWorkOrderStatusEnum.FINISHED) {
    return 'schedule-order-pool__work-order-code schedule-order-pool__work-order-code--finished'
  }
  return isAdmissionRowAdmitted(row)
    ? 'schedule-order-pool__work-order-code schedule-order-pool__work-order-code--scheduled'
    : 'schedule-order-pool__work-order-code schedule-order-pool__work-order-code--unscheduled'
}

const getAdmissionProductCodeClass = (row: MesProScheduleOrderAdmissionDiffRowVO) => {
  return isAdmissionRowAdmitted(row)
    ? 'schedule-order-pool__product-code schedule-order-pool__product-code--scheduled'
    : 'schedule-order-pool__product-code schedule-order-pool__product-code--unscheduled'
}

const getReasonCodeText = (reasonCode?: string) => {
  return (
    {
      READY_TO_ADMIT: '可入池',
      ALREADY_ADMITTED: '已入池',
      BLOCKED_WORK_ORDER_FROZEN: '工单已冻结',
      BLOCKED_WORK_ORDER_STATUS: '工单未确认',
      BLOCKED_MISSING_ROUTE: '缺路线',
      BLOCKED_ROUTE_DISABLED: '路线未启用',
      BLOCKED_ROUTE_VERSION_MISSING: '缺路线版本',
      BLOCKED_ROUTE_PROCESS_MISSING: '缺路线工序',
      BLOCKED_ROUTE_PROCESS_SCHEDULE_USE_MISSING: '缺智能排产用途',
      BLOCKED_ROUTE_PROCESS_DISABLED_FOR_SCHEDULE: '智能排产已关闭',
      BLOCKED_ROUTE_SCHEDULE_CONFIG_MISSING: '缺排产策略',
      WARN_DEFAULT_ROUTE_SCHEDULE_CONFIG: '默认排产策略',
      BLOCKED_WORKER_QUANTITY_REQUIRED: '缺人员数量',
      BLOCKED_RESOURCE_CAPACITY_MISSING: '缺资源产能',
      BLOCKED_SHIFT_HOURS_REQUIRED: '缺班次小时',
      BLOCKED_INVALID_FINITE_CAPACITY: '缺产能',
      BLOCKED_INVALID_INFINITE_FORMULA: '缺无限产能公式',
      BLOCKED_CALENDAR_RULE_MISSING: '缺日历',
      WARN_ERP_SYNC_RECORD_MISSING: '缺来源关联证据'
    }[reasonCode || ''] || '未知原因'
  )
}

const getDailyCompareStatusText = (status: number) => {
  return (
    {
      0: '正常',
      1: '提前',
      2: '滞后',
      3: '无计划有报工',
      4: '有计划无报工'
    }[status] || '未知'
  )
}

const isFutureDailyPlan = (row: MesProScheduleOrderDailyCompareVO) =>
  row.plannedQuantity > 0 && row.actualQuantity === 0 &&
  dayjs(row.planDate).isAfter(dayjs(), 'day')

const getDailyCompareDisplayStatus = (row: MesProScheduleOrderDailyCompareVO) =>
  isFutureDailyPlan(row) ? '未到执行日' : row.statusLabel || getDailyCompareStatusText(row.status)

const getDailyCompareProcessText = (row: MesProScheduleOrderDailyCompareVO) => {
  const process = processList.value.find((item) => item.id === row.scheduleOrderProcessId)
  return process
    ? `${process.processCode} / ${process.processName}`
    : `工序记录 ${row.scheduleOrderProcessId}（工序 ID ${row.processId}）`
}

const getDailyCompareStatusTag = (status: number) => {
  return (
    {
      0: 'success',
      1: 'primary',
      2: 'warning',
      3: 'info',
      4: 'danger'
    }[status] || 'info'
  )
}

const getDailyCompareDiffClass = (value?: number) => {
  const diff = Number(value || 0)
  if (diff > 0) return 'schedule-order-pool__ahead-text'
  if (diff < 0) return 'schedule-order-pool__warning-text'
  return ''
}

const getDailyCompareRowKey = (row: MesProScheduleOrderDailyCompareVO) => {
  return `${row.planDate}-${row.scheduleOrderProcessId}`
}


const syncScheduleOrderRoute = async () => {
  if (route.query.source || route.query.currentProcessId) scheduleOrderActiveTab.value = 'scheduleOrders'
  ++getScheduleOrderListRequestSequence
  scheduleOrderLoading.value = false
  if (route.name !== 'MesProScheduleOrder') return
  sourceRouteError.value = ''
  scheduleOrderList.value = []
  scheduleOrderTotal.value = 0
  scheduleOrderQueryParams.pageNo = 1
  try {
    applyRouteProcessFilter()
  } catch (error) {
    sourceRouteError.value = error instanceof Error ? error.message : String(error)
    return
  }
  await getScheduleOrderList()
}

onMounted(async () => {
  await syncScheduleOrderRoute()
  await handleScheduleOrderTabChange(scheduleOrderActiveTab.value)
  await loadLatestSuccessfulScheduleApplyTime()
})
watch(() => [route.name, route.fullPath], () => { void syncScheduleOrderRoute() })


const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'analysis',
    label: '分析',
    type: 'text',
    getValue: (row) =>
      [row.selectable ? '可加入' : businessDisplayText(row.message || getReasonCodeText(row.reasonCode))].join(' ')
  },
  {
    key: 'quantity',
    label: '总数量（文本包含，如 10 匹配 100）',
    type: 'text',
    getValue: (row) => [formatQuantity(row.quantity)].join(' ')
  },
  {
    key: 'admissionStatus',
    label: '入池状态',
    type: 'select',
    // 列筛选接口按中文显示值匹配，正式 admissionStatus 参数仍使用状态编码。
    options: admissionStatusOptions.map(({ label }) => ({ label, value: label })),
    getValue: (row) => [getAdmissionStatusText(row.admissionStatus)].join(' ')
  },
  {
    key: 'message',
    label: '不可排原因',
    type: 'text',
    getValue: (row) =>
      [getReasonCodeText(row.reasonCode), businessDisplayText(row.message || getReasonCodeText(row.reasonCode))].join(
        ' '
      )
  }
])

const listColumnFilterDefinitions3 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'capacityMode',
    label: '排产策略',
    type: 'text',
    getValue: (row) => [getProcessCapacityModeText(row.capacityMode)].join(' ')
  },
  {
    key: 'hourlyCapacityTotal',
    label: '小时产能',
    type: 'text',
    getValue: (row) => [formatCapacityIntegerNumber(row.hourlyCapacityTotal)].join(' ')
  },
  {
    key: 'capacitySource',
    label: '产能来源',
    type: 'text',
    getValue: (row) => [getCapacitySourceText(row.capacitySource)].join(' ')
  },
  {
    key: 'shiftCapacityTotal',
    label: '班次产能',
    type: 'text',
    getValue: (row) => [formatCapacityIntegerNumber(row.shiftCapacityTotal)].join(' ')
  },
  {
    key: 'plannedQuantity',
    label: '需要多少个',
    type: 'text',
    getValue: (row) => [formatQuantity(row.plannedQuantity)].join(' ')
  },
  {
    key: 'effectiveCompletedQuantity',
    label: '做了多少个',
    type: 'text',
    getValue: (row) => [formatQuantity(row.effectiveCompletedQuantity)].join(' ')
  },
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) => [getProcessProgressStatusText(row)].join(' ')
  },
  {
    key: 'shiftStatus',
    label: '班次状态',
    type: 'text',
    getValue: (row) => [getProcessRouteShiftStatusText(row)].join(' ')
  }
])

const listColumnFilterDefinitions5 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'plannedQuantity',
    label: '计划数量',
    type: 'text',
    getValue: (row) => [formatQuantity(row.plannedQuantity)].join(' ')
  },
  {
    key: 'actualQuantity',
    label: '实际报工',
    type: 'text',
    getValue: (row) => [formatQuantity(row.actualQuantity)].join(' ')
  },
  {
    key: 'diffQuantity',
    label: '差异',
    type: 'text',
    getValue: (row) => [formatQuantity(row.diffQuantity)].join(' ')
  },
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) => getDailyCompareDisplayStatus(row)
  }
])

const mainListColumnFilters: ListColumnFilterDefinition[] = [
  {
    key: 'displayColumn1',
    label: '重排状态',
    type: 'text',
    getValue: (row) => [getScheduleOrderReplanBlockReason(row)].join(' ')
  },
  {
    key: 'code',
    label: '排产工单号',
    type: 'text',
    getValue: (row) => [row.code || '--'].join(' ')
  },
  {
    key: 'erpWorkOrderCode',
    label: '来源生产订单号',
    type: 'text',
    getValue: (row) =>
      [getScheduleOrderSourceCodeText(row), businessDisplayText(row.latestBlockingIssueMessage || '存在阻断问题')].join(
        ' '
      )
  },
  {
    key: 'productCode',
    label: '产品编号',
    type: 'text',
    getValue: (row) => [row.productCode || '--'].join(' ')
  },
  {
    key: 'progressPercent',
    label: '数量/进度',
    type: 'text',
    getValue: (row) =>
      [
        `产品数量 ${formatQuantity(row.quantity)}`,
        `工序累计量 ${formatQuantity(row.totalQuantity)}`,
        `工序已完成 ${formatQuantity(row.completedQuantity)}`,
        `工序未完成 ${formatQuantity(row.uncompletedQuantity)}`,
        `进度 ${formatPercent(row.progressPercent)}%`
      ].join(' ')
  },
  {
    key: 'productionMaterialList',
    label: '生产用料清单',
    type: 'text',
    getValue: (row) =>
      [row.productionMaterialListSummary || `共 ${row.productionMaterialListCount} 张`].join(' ')
  },
  {
    key: 'currentProcessName',
    label: '当前工序',
    type: 'text',
    getValue: (row) =>
      [
        row.currentProcessName || row.currentProcessCode || row.currentProcessId,
        row.currentProcessName || row.currentProcessCode || row.currentProcessId,
        formatPercent(row.currentProcessProgressPercent)
      ].join(' ')
  },
  {
    key: 'displayColumn16',
    label: '删除信息',
    type: 'text',
    getValue: (row) =>
      [formatDateTime(row.removedFromScheduleTime), row.removedFromScheduleReason || '-'].join(' ')
  }
]
</script>

<style scoped>
.schedule-order-pool {
  height: calc(100vh - var(--top-tool-height) - var(--tags-view-height) - 32px);
  min-height: 0;
}

.schedule-order-pool__content {
  height: 100%;
  margin-bottom: 0 !important;
}

.schedule-order-pool__content :deep(.el-card__body) {
  min-height: 0;
  overflow: hidden;
}

.schedule-order-pool :deep(.el-table th.el-table__cell) {
  background: #f7f9fc;
}

.schedule-order-pool :deep(.el-table .cell) {
  line-height: 22px;
}

.schedule-order-pool :deep(.el-card__header > .flex) {
  width: 100%;
  min-width: 0;
}

.schedule-order-pool :deep(.el-card__header > .flex > .flex-grow) {
  min-width: 0;
}

.schedule-order-pool__header-main {
  display: grid;
  width: 100%;
  min-width: 0;
  grid-template-columns: minmax(620px, 1fr) auto;
  align-items: center;
  gap: 12px;
}

.schedule-order-pool__header-filter {
  width: 100%;
  min-width: 0;
  max-width: 780px;
  justify-self: start;
}

.schedule-order-pool__header-filter :deep(.table-quick-filter) {
  display: grid;
  width: 100%;
  min-width: 0;
  grid-template-columns: 150px 96px minmax(180px, 1fr) auto;
  align-items: center;
  gap: 8px;
}

.schedule-order-pool__header-filter :deep(.table-quick-filter__value) {
  width: 100%;
  min-width: 0;
}

.schedule-order-pool__header-filter :deep(.el-button) {
  min-height: 36px;
  padding-inline: 16px;
}

.schedule-order-pool__header-actions {
  display: flex;
  min-width: 0;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  justify-self: end;
}

.schedule-order-pool__toolbar-group {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 10px;
}

.schedule-order-pool__toolbar-group--batch {
  margin-left: 0;
}

.schedule-order-pool__toolbar-inline {
  display: inline-flex;
}

.schedule-order-pool__tabs {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  flex-direction: column;
}

.schedule-order-pool__tabs :deep(.el-tabs__header) {
  flex: 0 0 auto;
}

.schedule-order-pool__tabs :deep(.el-tabs__content) {
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}

.schedule-order-pool__tabs :deep(.el-tab-pane) {
  height: 100%;
  min-height: 0;
}

.schedule-order-pool__schedule-template,
.schedule-order-pool__admission-tab,
.schedule-order-pool__admission-template {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
  flex-direction: column;
}

.schedule-order-pool__schedule-template :deep(.unified-list-template__query-form) {
  flex-wrap: nowrap;
  align-items: center;
}

.schedule-order-pool__schedule-template :deep(.unified-list-template__table-shell),
.schedule-order-pool__admission-template :deep(.unified-list-template__table-shell) {
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}

.schedule-order-pool__tab-actions {
  display: flex;
  width: 100%;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.schedule-order-pool__tab-column-settings {
  white-space: nowrap;
}

.schedule-order-pool__last-success-time {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  min-width: 274px;
  margin-right: auto;
  padding: 0 12px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
  color: #4b5563;
  font-size: 13px;
  line-height: 1;
  white-space: nowrap;
}

.schedule-order-pool__last-success-time strong {
  margin-left: 4px;
  color: #172033;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.schedule-order-pool__last-success-time--error {
  border-color: #f5c2c7;
  background: #fff5f5;
  color: #c00000;
}

.schedule-order-pool__last-success-time--error strong {
  color: #c00000;
}

.schedule-order-pool__toolbar-group :deep(.el-button) {
  min-height: 36px;
  padding-inline: 16px;
}

.schedule-order-pool__export-dialog {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.schedule-order-pool__export-hint {
  color: #606266;
  line-height: 22px;
}

.schedule-order-pool__export-columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

:global(.schedule-order-pool__skipped-notice ul) {
  margin: 8px 0;
  padding-left: 18px;
}

:global(.schedule-order-pool__skipped-notice li) {
  margin: 6px 0;
  line-height: 1.5;
}

@media (max-width: 1360px) {
  .schedule-order-pool__header-main {
    grid-template-columns: minmax(0, 1fr);
  }

  .schedule-order-pool__header-filter {
    width: 100%;
    max-width: none;
  }

  .schedule-order-pool__header-filter :deep(.table-quick-filter) {
    grid-template-columns: 150px 96px minmax(180px, 1fr) auto;
  }

  .schedule-order-pool__header-actions {
    width: 100%;
    flex-wrap: wrap;
    justify-content: flex-start;
    justify-self: start;
  }

  .schedule-order-pool__toolbar-group {
    flex-wrap: wrap;
  }
}

@media (max-width: 760px) {
  .schedule-order-pool__header-filter :deep(.table-quick-filter) {
    grid-template-columns: minmax(0, 1fr);
  }
}

.schedule-order-pool__row-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 4px 8px;
  width: 124px;
  max-height: 52px;
  margin: 0 auto;
  min-width: 0;
  white-space: nowrap;
}

.schedule-order-pool__row-actions :deep(.el-button) {
  width: 34px;
  justify-content: center;
  margin-left: 0;
  padding: 0;
}

.schedule-order-pool__removed-info {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  line-height: 1.4;
  white-space: normal;
}

.schedule-order-pool__main-table-text {
  display: inline-block;
  min-width: 0;
  white-space: normal;
  word-break: break-all;
  overflow-wrap: anywhere;
  line-height: 18px;
}

.schedule-order-pool__replan-block-reason {
  display: inline-flex;
  max-width: 100%;
  flex-direction: column;
  align-items: center;
  gap: 1px;
  color: #b42318;
  font-size: 12px;
  font-weight: 600;
  line-height: 16px;
  white-space: normal;
  word-break: break-word;
}

.schedule-order-pool__replan-block-reason small {
  font-size: 11px;
  font-weight: 500;
}

.schedule-order-pool__replan-available {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: #237804;
  font-size: 12px;
  font-weight: 600;
  line-height: 16px;
  white-space: nowrap;
}

.schedule-order-pool :deep(.schedule-order-pool__main-table__cell--wrap .cell) {
  white-space: normal;
  word-break: break-all;
  overflow-wrap: anywhere;
  text-overflow: clip;
  line-height: 18px;
}

.schedule-order-pool :deep(.schedule-order-pool__row--frozen td.el-table__cell) {
  background: #fff7e6 !important;
}

.schedule-order-pool :deep(.schedule-order-pool__row--frozen .cell) {
  color: #5f3b00;
  font-weight: 600;
}

.schedule-order-pool :deep(.schedule-order-pool__row--blocked td.el-table__cell) {
  background: #fff1f0 !important;
}

.schedule-order-pool :deep(.schedule-order-pool__row--blocked .cell) {
  color: #8a1f11;
  font-weight: 600;
}

.schedule-order-pool__work-order-ref {
  display: inline-flex;
  max-width: 100%;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
}

.schedule-order-pool__blocking-reason {
  display: inline-block;
  max-width: 100%;
  color: #cf1322;
  font-size: 12px;
  line-height: 16px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.schedule-order-pool__freeze-badge {
  display: inline-flex;
  min-width: 72px;
  align-items: center;
  justify-content: center;
  gap: 4px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #f7f9fc;
  color: #667085;
  font-size: 12px;
  font-weight: 500;
  line-height: 22px;
}

.schedule-order-pool__freeze-badge--active {
  border-color: #fa8c16;
  background: #fa8c16;
  box-shadow: 0 0 0 2px #fff1d6;
  color: #ffffff;
  font-weight: 700;
}

.schedule-order-pool__freeze-icon {
  font-size: 14px;
}

.schedule-order-pool__process-dialog-table {
  width: 100%;
  overflow-x: auto;
}

.schedule-order-pool__process-dialog-table :deep(.schedule-order-pool__process-summary-table) {
  min-width: 1120px;
}

.schedule-order-pool__feedback-history {
  padding: 12px 18px 14px;
  background: #fafcff;
  border: 1px solid #e5ebf3;
  border-radius: 6px;
}

.schedule-order-pool__feedback-history-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  color: #172033;
  font-size: 13px;
  font-weight: 700;
}

.schedule-order-pool__feedback-history-title span {
  color: #4b5563;
  font-weight: 500;
}

.schedule-order-pool__feedback-history-list :deep(.unified-list-template__table-shell) {
  overflow: hidden;
  border-color: #dbe3ef;
  border-radius: 6px;
}

.schedule-order-pool__feedback-history-list :deep(.el-table) {
  font-size: 13px;
}

.schedule-order-pool__capacity-snapshot {
  margin-bottom: 10px;
  padding: 12px 18px 14px;
  background: #fffdfa;
  border: 1px solid #f0dfbf;
  border-radius: 6px;
}

.schedule-order-pool__capacity-snapshot-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  color: #172033;
  font-size: 13px;
  font-weight: 700;
}

.schedule-order-pool__capacity-snapshot-title span {
  color: #8a5a12;
  font-weight: 600;
}

.schedule-order-pool__capacity-snapshot-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(72px, auto));
  gap: 8px 12px;
  align-items: center;
  color: #4b5563;
  font-size: 13px;
}

.schedule-order-pool__capacity-snapshot-grid strong {
  color: #172033;
  font-weight: 600;
}

.schedule-order-pool__capacity-snapshot-resources {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.schedule-order-pool__work-order-code {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.schedule-order-pool__work-order-code--scheduled {
  color: #d46b08;
}

.schedule-order-pool__work-order-code--unscheduled {
  color: #172033;
}

.schedule-order-pool__work-order-code--finished {
  color: #389e0d;
}

.schedule-order-pool__product-code {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.schedule-order-pool__product-code--scheduled {
  color: #d46b08;
}

.schedule-order-pool__product-code--unscheduled {
  color: #172033;
}

.schedule-order-pool__quantity-progress {
  display: flex;
  min-width: 190px;
  flex-direction: column;
  gap: 6px;
}

.schedule-order-pool__quantity-main {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.schedule-order-pool__quantity-main span {
  color: #263247;
  font-size: 13px;
}

.schedule-order-pool__quantity-main strong {
  color: #1677ff;
  font-variant-numeric: tabular-nums;
}

.schedule-order-pool__quantity-progress :deep(.el-progress) {
  flex: 1;
}

.schedule-order-pool__progress {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 120px;
}

.schedule-order-pool__progress span {
  width: 42px;
  color: #263247;
  font-variant-numeric: tabular-nums;
  text-align: right;
}

.schedule-order-pool__progress :deep(.el-progress) {
  flex: 1;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--finished td.el-table__cell) {
  background: #f0f9eb;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--finished .cell) {
  color: #237804;
}

.schedule-order-pool
  :deep(.schedule-order-pool__process-row--scheduled-not-started td.el-table__cell) {
  background: #e6f4ff;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--scheduled-not-started .cell) {
  color: #0958d9;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--unscheduled td.el-table__cell) {
  background: #fff1f0;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--unscheduled .cell) {
  color: #cf1322;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--in-progress td.el-table__cell) {
  background: #fff7e6;
}

.schedule-order-pool :deep(.schedule-order-pool__process-row--in-progress .cell) {
  color: #d46b08;
}

.schedule-order-pool__issue-product {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.schedule-order-pool__issue-product span,
.schedule-order-pool__issue-product small {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.schedule-order-pool__issue-product span {
  color: #263247;
}

.schedule-order-pool__issue-product small {
  color: #6b7280;
  font-variant-numeric: tabular-nums;
}

.schedule-order-pool__issue-remark {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
  color: #4b5563;
}

.schedule-order-pool__issue-remark span {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.schedule-order-pool__current-process {
  display: flex;
  flex-direction: column;
  gap: 2px;
  line-height: 18px;
}

.schedule-order-pool__inline-link {
  justify-content: flex-start;
  padding: 0;
}

.schedule-order-pool__warning-text {
  color: #d46b08;
  font-weight: 600;
}

.schedule-order-pool__risk-text {
  color: #cf1322;
  font-weight: 600;
}

.schedule-order-pool__risk-cell {
  display: flex;
  min-width: 0;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.schedule-order-pool__risk-indicator {
  display: inline-flex;
  max-width: 100%;
  align-items: center;
  justify-content: center;
  gap: 3px;
  color: #ad4e00;
  font-size: 12px;
  font-weight: 600;
  line-height: 16px;
  text-align: center;
  white-space: normal;
  word-break: break-word;
}

.schedule-order-pool__risk-indicator--critical {
  color: #b42318;
}

.schedule-order-pool__material-missing {
  color: #cf1322;
  font-weight: 600;
}

.schedule-order-pool__missing-value-hint {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  gap: 4px;
  line-height: 20px;
  white-space: nowrap;
  cursor: help;
}

.schedule-order-pool__missing-value-hint:focus-visible {
  border-radius: 2px;
  outline: 2px solid var(--el-color-primary);
  outline-offset: 2px;
}

.schedule-order-pool__missing-value-hint .icon {
  flex: 0 0 auto;
}

:global(.schedule-order-pool__missing-value-popper) {
  max-width: 360px;
  line-height: 20px;
  white-space: normal;
  word-break: break-word;
}

.schedule-order-pool__current-process-missing {
  color: var(--el-text-color-secondary);
}

.schedule-order-pool__reason-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.schedule-order-pool__reason-cell span:last-child {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.schedule-order-pool__admission-message-cell {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.schedule-order-pool__admission-message-cell :deep(.el-tag) {
  margin-right: 6px;
}

.schedule-order-pool__trace-dialog {
  min-height: 180px;
}

.schedule-order-pool__trace-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 14px;
}

.schedule-order-pool__trace-summary-item {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 6px;
  padding: 12px 14px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #fafcff;
}

.schedule-order-pool__trace-summary-item span {
  color: #6b7280;
  font-size: 12px;
}

.schedule-order-pool__trace-summary-item strong {
  min-width: 0;
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.schedule-order-pool__trace-empty {
  padding: 24px 0 18px;
  border: 1px dashed #dbe3ef;
  border-radius: 8px;
  background: #fafcff;
}

.schedule-order-pool__trace-timeline {
  display: flex;
  max-height: min(620px, calc(100vh - 300px));
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
  padding-right: 4px;
}

.schedule-order-pool__trace-card {
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #ffffff;
}

.schedule-order-pool__trace-card-line {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr);
  gap: 10px;
  padding: 14px;
}

.schedule-order-pool__trace-dot {
  width: 10px;
  height: 10px;
  margin-top: 7px;
  border: 2px solid #ffffff;
  border-radius: 50%;
  background: #1677ff;
  box-shadow: 0 0 0 2px #d6e8ff;
}

.schedule-order-pool__trace-card-main {
  min-width: 0;
}

.schedule-order-pool__trace-card-head,
.schedule-order-pool__trace-card-head > div,
.schedule-order-pool__trace-card-meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.schedule-order-pool__trace-card-head {
  justify-content: space-between;
  color: #172033;
}

.schedule-order-pool__trace-card-head strong {
  color: #263247;
}

.schedule-order-pool__trace-card-head time,
.schedule-order-pool__trace-card-meta {
  color: #6b7280;
  font-size: 12px;
}

.schedule-order-pool__trace-card-meta {
  flex-wrap: wrap;
  margin-top: 8px;
}

.schedule-order-pool__trace-card-reason {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  gap: 10px;
  margin-top: 10px;
  padding: 10px 12px;
  border: 1px solid #edf1f6;
  border-radius: 6px;
  background: #f7f9fc;
}

.schedule-order-pool__trace-card-reason span {
  color: #6b7280;
  font-size: 12px;
}

.schedule-order-pool__trace-card-reason p {
  margin: 0;
  color: #263247;
  line-height: 20px;
  overflow-wrap: anywhere;
}

.schedule-order-pool__trace-diff {
  margin-top: 12px;
}

.schedule-order-pool__trace-diff-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  color: #172033;
  font-size: 13px;
  font-weight: 700;
}

.schedule-order-pool__trace-diff-head small {
  color: #6b7280;
  font-size: 12px;
  font-weight: 400;
}

.schedule-order-pool__trace-value {
  display: block;
  min-height: 28px;
  padding: 5px 8px;
  border-radius: 6px;
  background: #f7f9fc;
  color: #263247;
  font-family: var(--app-font-family);
  font-size: 12px;
  line-height: 18px;
  white-space: pre-wrap;
  word-break: break-word;
  overflow-wrap: anywhere;
}

@media (max-width: 960px) {
  .schedule-order-pool__trace-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .schedule-order-pool__trace-summary {
    grid-template-columns: 1fr;
  }

  .schedule-order-pool__trace-card-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .schedule-order-pool__trace-card-reason {
    grid-template-columns: 1fr;
  }
}

.schedule-order-pool__admission-cell-text {
  display: inline;
  min-width: 0;
  white-space: nowrap;
  line-height: 18px;
}

.schedule-order-pool__admission-analysis {
  display: inline;
  line-height: 18px;
  text-align: left;
  white-space: nowrap;
}

.schedule-order-pool__admission-analysis :deep(.el-icon) {
  margin-right: 4px;
  vertical-align: middle;
}

.schedule-order-pool__admission-analysis--ready {
  color: #008f7a;
  font-weight: 600;
}

.schedule-order-pool__admission-analysis--blocked {
  color: #cf1322;
  font-weight: 600;
}

.schedule-order-pool__route-binding-button {
  flex: 0 0 auto;
  margin-left: 4px;
  white-space: nowrap;
}

.schedule-order-pool__admission-template :deep(.unified-list-template__query-form) {
  flex-wrap: nowrap;
  align-items: center;
}

.schedule-order-pool__admission-actions {
  display: flex;
  width: 100%;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.schedule-order-pool__admission-table :deep(.cell) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  line-height: 18px;
}

.schedule-order-pool__admission-table-shell {
  height: 100%;
  max-width: 100%;
  overflow-x: auto;
}

.schedule-order-pool__admission-table {
  min-width: 1568px;
}

.schedule-order-pool__ahead-text {
  color: #1677ff;
  font-weight: 600;
}

.schedule-order-pool__missing-route {
  color: #722ed1;
  font-weight: 600;
}

.schedule-order-pool__compare-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.schedule-order-pool__admission-bar {
  display: flex;
  align-items: center;
  gap: 10px;
}

</style>

<style>
.schedule-replan-result-box { width: min(1100px, 96vw); max-width: 96vw; }
</style>
