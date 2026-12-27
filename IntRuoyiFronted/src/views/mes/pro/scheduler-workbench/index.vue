<template>
  <div class="scheduler-workbench" v-loading="loading">
    <el-alert v-if="summaryError" title="工作台汇总加载失败" :description="summaryError" type="error" :closable="false" show-icon />
    <el-button v-if="summaryError || processWipErrorMessage" @click="reloadWorkbench">重新加载工作台</el-button>
    <Dialog
      v-model="schedulerSettingsDialogVisible"
      title="排产设置"
      width="min(1120px, calc(100vw - 32px))"
    >
      <el-alert v-if="settingsDirty && !schedulerSettingsSaveError" title="未保存：关闭会保留草稿，再次打开可继续编辑。" type="warning" :closable="false" />
      <el-button v-if="settingsDirty" :disabled="schedulerSettingsSaving" @click="discardSettingsDraft">放弃草稿，恢复已加载设置</el-button>
      <el-alert
        v-if="schedulerSettingsError || schedulerSettingsSaveError"
        :title="schedulerSettingsError ? '设置加载失败，暂不可保存：' + schedulerSettingsError : schedulerSettingsSaveError"
        type="error"
        :closable="false"
        show-icon
      />
      <el-button v-if="schedulerSettingsError" @click="ensureSchedulerSettingsLoaded">
        重新加载
      </el-button>
      <div
        class="scheduler-workbench__settings-dialog"
        v-loading="schedulerSettingsLoading || schedulerSettingsSaving"
      >
        <el-tabs v-model="activeSchedulerSettingsTab" class="scheduler-workbench__settings-tabs">
          <el-tab-pane label="班次设置" name="shifts">
            <div class="scheduler-workbench__settings-grid">
              <el-form
                ref="shiftHoursFormRef"
                :model="shiftHoursForm"
                :rules="shiftHoursRules"
                label-position="top"
                class="scheduler-workbench__settings-block scheduler-workbench__shift-form"
              >
                <div class="scheduler-workbench__settings-section-title">班次</div>
                <el-form-item
                  label="每班时长"
                  prop="shiftHours"
                  class="scheduler-workbench__settings-field"
                >
                  <div class="scheduler-workbench__input-with-unit">
                    <el-input-number
                      v-model="shiftHoursForm.shiftHours"
                      :min="0.01"
                      :precision="2"
                      controls-position="right"
                      class="scheduler-workbench__settings-control"
                      :disabled="
                        !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                      "
                    />
                    <span class="scheduler-workbench__shift-unit">时</span>
                  </div>
                </el-form-item>
              </el-form>
              <el-form
                label-position="top"
                class="scheduler-workbench__settings-block scheduler-workbench__schedule-rules-form"
                v-loading="scheduleRulesLoading"
              >
                <div class="scheduler-workbench__settings-section-title">休息日</div>
                <div class="scheduler-workbench__settings-row">
                  <el-form-item label="跳过法定节假日" class="scheduler-workbench__settings-field">
                    <div
                      class="scheduler-workbench__settings-control scheduler-workbench__switch-control"
                    >
                      <el-switch
                        v-model="scheduleRulesForm.skipStatutoryHolidays"
                        :disabled="
                          !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                        "
                      />
                    </div>
                  </el-form-item>
                  <el-form-item label="周末模式" class="scheduler-workbench__settings-field">
                    <el-select
                      v-model="scheduleRulesForm.weekendRestMode"
                      class="scheduler-workbench__settings-control"
                      :disabled="
                        !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                      "
                    >
                      <el-option label="双休" value="DOUBLE" />
                      <el-option label="单休" value="SINGLE" />
                      <el-option label="周末全上班" value="NONE" />
                    </el-select>
                  </el-form-item>
                </div>
              </el-form>
            </div>
          </el-tab-pane>
          <el-tab-pane label="排产策略" name="policy">
            <el-form
              ref="policySettingsFormRef"
              :model="policySettingsForm"
              :rules="policySettingsRules"
              label-position="top"
              class="scheduler-workbench__policy-form scheduler-workbench__settings-block"
            >
              <div class="scheduler-workbench__settings-section-title">自动排产</div>
              <el-form-item
                label="自动重排时间"
                prop="nightlyReplanTime"
                class="scheduler-workbench__policy-item"
              >
                <el-input
                  v-model="policySettingsForm.nightlyReplanTime"
                  placeholder="HH:mm"
                  class="scheduler-workbench__settings-control"
                  :disabled="
                    !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                  "
                />
              </el-form-item>
              <div class="scheduler-workbench__settings-section-title">手动重排</div>
              <el-form-item
                label="优先级"
                prop="priorityRule"
                class="scheduler-workbench__policy-item scheduler-workbench__policy-item--priority"
              >
                <el-select
                  v-model="policySettingsForm.priorityRule"
                  class="scheduler-workbench__settings-control"
                  :disabled="
                    !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                  "
                >
                  <el-option label="交期优先" value="PROMISE_DATE" />
                  <el-option label="订单优先" value="ORDER_PRIORITY" />
                  <el-option label="创建优先" value="CREATED_TIME" />
                </el-select>
              </el-form-item>
              <el-form-item
                label="开排延后天数"
                prop="manualReplanStartOffsetDays"
                class="scheduler-workbench__policy-item"
              >
                <div class="scheduler-workbench__offset-field">
                  <el-input-number
                    v-model="policySettingsForm.manualReplanStartOffsetDays"
                    :min="0"
                    :max="2147483647"
                    :precision="0"
                    :disabled="
                      !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                    "
                  />
                  <span>天后（0 今天，1 明天）；对应日期：{{ manualReplanStartDatePreview }}</span>
                </div>
              </el-form-item>
              <el-form-item
                label="产能口径"
                prop="manualReplanRuntimeCapacityBasis"
                class="scheduler-workbench__policy-item"
              >
                <el-select
                  v-model="policySettingsForm.manualReplanRuntimeCapacityBasis"
                  :disabled="
                    !canUpdateSettings || !schedulerSettingsLoaded || schedulerSettingsSaving
                  "
                >
                  <el-option label="计划产能" value="PLANNED" />
                  <el-option label="实际产能" value="ACTUAL" />
                </el-select>
              </el-form-item>
            </el-form>
          </el-tab-pane>
        </el-tabs>
      </div>
      <template #footer>
        <div class="scheduler-workbench__settings-footer">
          <el-button
            v-if="canUpdateSettings"
            type="primary"
            :disabled="!schedulerSettingsLoaded || schedulerSettingsLoading"
            :loading="schedulerSettingsSaving"
            @click="saveSchedulerSettings"
          >
            保存
          </el-button>
        </div>
      </template>
    </Dialog>
    <div class="scheduler-workbench__side-panels">
      <section class="scheduler-workbench__panel scheduler-workbench__wip-tabs-panel">
        <el-tabs v-model="activeWipTab" class="scheduler-workbench__wip-tabs">
          <el-tab-pane label="工序列表" name="process-list">
            <el-alert
              v-if="processWipErrorMessage"
              title="加载工序在制统计失败"
              :description="processWipErrorMessage"
              type="error"
              show-icon
              :closable="false"
            />
            <ProcessWipTable
              :filter-rows="sortedProcessWipStatistics"
              v-loading="processWipLoading"
              :query-model="processWipQuickFilterParams"
              :filter-definitions="schedulerWorkbenchProcessWipQuickFilterDefinitions"
              :quick-filter-state="processWipQuickFilter.state"
              :selected-filter-definition="processWipQuickFilter.selectedDefinition.value"
              :operator-options="processWipQuickFilter.operatorOptions.value"
              :columns="schedulerWorkbenchProcessWipColumns"
              :column-saving="processWipColumnSaving"
              :total="processWipTotal"
              v-model:sort-state="processWipSortState"
              @update:page="processWipQuickFilterParams.pageNo = $event"
              @update:limit="processWipQuickFilterParams.pageSize = $event"
              @update:quick-filter-state="processWipQuickFilter.updateState"
              @quick-filter-query="processWipQuickFilter.applyQuickFilter"
              @column-change="saveProcessWipColumnConfig"
              @column-reset="resetProcessWipColumnConfig"
              @sort-change="handleProcessWipSortChange"
              @pagination="handleProcessWipPagination"
              :column-filter-definitions="wipListColumnFilters"
            >
              <template #actions>
                <el-button type="primary" @click="openSchedulerSettingsDialog">
                  排产设置
                </el-button>
              </template>
              <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
                <el-table
                  v-if="pagedProcessWipStatistics.length"
                  data-user-table-column-explicit
                  data-user-table-key="mes.pro.schedulerWorkbench.processWip"
                  :data="resolveRows(pagedProcessWipStatistics)"
                  class="scheduler-workbench__process-wip-table"
                  border
                  :row-key="getProcessWipRowKey"
                  @row-click="openProcessWipOrders"
                  @header-dragend="handleProcessWipHeaderDragend"
                  @sort-change="handleTemplateSortChange"
                >
                  <el-table-column
                    v-if="isProcessWipColumnVisible('routeCode')"
                    label="工艺路线编码"
                    prop="routeCode"
                    :width="getProcessWipColumnLayoutWidthString('routeCode', 150)"
                    :min-width="getProcessWipColumnMinWidthString('routeCode', 136)"
                    show-overflow-tooltip
                    v-bind="sortColumnAttrs('routeCode')"
                  >
                    <template #default="{ row }"><RouteCodeLink :code="row.routeCode" empty-text="无路线编码" :route-id="row.routeId" />
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('routeName')"
                    label="工艺路线名称"
                    prop="routeName"
                    :width="getProcessWipColumnLayoutWidthString('routeName', 180)"
                    :min-width="getProcessWipColumnMinWidthString('routeName', 160)"
                    show-overflow-tooltip
                    v-bind="sortColumnAttrs('routeName')"
                  >
                    <template #default="{ row }">
                      {{ row.routeName || row.routeCode || '未命名工艺路线' }}
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('processCode')"
                    label="工序编号"
                    prop="processCode"
                    :width="getProcessWipColumnLayoutWidthString('processCode', 130)"
                    :min-width="getProcessWipColumnMinWidthString('processCode', 120)"
                    show-overflow-tooltip
                    v-bind="sortColumnAttrs('processCode')"
                  >
                    <template #default="{ row }">
                      <span class="scheduler-workbench__table-link"><ProcessCodeLink :code="row.processCode" empty-text="无工序编码" :process-id="row.processId" />
                      </span>
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('processName')"
                    label="工序名称"
                    prop="processName"
                    :width="getProcessWipColumnLayoutWidthString('processName', 160)"
                    :min-width="getProcessWipColumnMinWidthString('processName', 140)"
                    show-overflow-tooltip
                    v-bind="sortColumnAttrs('processName')"
                  >
                    <template #default="{ row }">
                      {{ row.processName || row.processCode || '未命名工序' }}
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('wipOrderCount')"
                    label="在制单数"
                    prop="wipOrderCount"
                    :width="getProcessWipColumnLayoutWidthString('wipOrderCount', 148)"
                    :min-width="getProcessWipColumnMinWidthString('wipOrderCount', 132)"
                    align="right"
                    v-bind="sortColumnAttrs('wipOrderCount')"
                  >
                    <template #default="{ row }">
                      {{ formatIntegerNumber(row.wipOrderCount) }} 个订单在做
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('unfinishedDemandQuantity')"
                    label="未完需求"
                    prop="unfinishedDemandQuantity"
                    :width="getProcessWipColumnLayoutWidthString('unfinishedDemandQuantity', 140)"
                    :min-width="getProcessWipColumnMinWidthString('unfinishedDemandQuantity', 128)"
                    align="right"
                    v-bind="sortColumnAttrs('unfinishedDemandQuantity')"
                  >
                    <template #default="{ row }">
                      {{ formatNumber(row.unfinishedDemandQuantity) }}
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('estimatedStartTime')"
                    label="计划开始"
                    prop="estimatedStartTime"
                    :width="getProcessWipColumnLayoutWidthString('estimatedStartTime', 168)"
                    :min-width="getProcessWipColumnMinWidthString('estimatedStartTime', 156)"
                    show-overflow-tooltip
                    v-bind="sortColumnAttrs('estimatedStartTime')"
                  >
                    <template #default="{ row }">
                      {{ formatEstimatedTime(row.estimatedStartTime) }}
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('estimatedCompletionTime')"
                    label="计划完工"
                    prop="estimatedCompletionTime"
                    :width="getProcessWipColumnLayoutWidthString('estimatedCompletionTime', 168)"
                    :min-width="getProcessWipColumnMinWidthString('estimatedCompletionTime', 156)"
                    show-overflow-tooltip
                    v-bind="sortColumnAttrs('estimatedCompletionTime')"
                  >
                    <template #default="{ row }">
                      {{ formatEstimatedTime(row.estimatedCompletionTime) }}
                    </template>
                  </el-table-column>
                    <el-table-column
                    v-if="isProcessWipColumnVisible('shiftCapacityTotal')"
                    label="班次产能"
                    prop="shiftCapacityTotal"
                    :width="getProcessWipColumnLayoutWidthString('shiftCapacityTotal', 160)"
                    :min-width="getProcessWipColumnMinWidthString('shiftCapacityTotal', 148)"
                    align="right"
                    v-bind="sortColumnAttrs('shiftCapacityTotal')"
                  >
                    <template #default="{ row }">
                      <div class="scheduler-workbench__shift-capacity">
                        <div class="scheduler-workbench__inline-control" @click.stop>
                          <el-input-number
                            v-model="processWipShiftCapacityDrafts[getProcessWipRowKey(row)]"
                            :min="1"
                            :precision="0"
                            :controls="false"
                            :title="canEditProcessWipSettings ? formatProcessWipShiftCapacity(row.shiftCapacityTotal) : '没有排产工单修改权限，班次产能只读'"
                            :disabled="!canEditProcessWipSettings || processWipSettingsSavingId === getProcessWipRowKey(row)"
                            class="scheduler-workbench__shift-capacity-input"
                            @change="handleProcessWipShiftCapacityChange(row, $event)"
                          />
                          <small>最小值 1，低于 1 自动调整为 1</small>
                        </div>
                        <el-tag
                          v-if="isProcessWipDoubleShift(row)"
                          size="small"
                          type="success"
                          class="scheduler-workbench__shift-capacity-multiplier"
                        >
                          X2
                        </el-tag>
                        <el-tag
                          v-if="isProcessWipResourceMissing(row)"
                          size="small"
                          type="warning"
                          class="scheduler-workbench__resource-status"
                        >
                          {{ row.resourceStatusReason || '资源缺失' }}
                        </el-tag>
                      </div>
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('shiftStatus')"
                    label="班次状态"
                    prop="shiftStatus"
                    :width="getProcessWipColumnLayoutWidthString('shiftStatus', 104)"
                    :min-width="getProcessWipColumnMinWidthString('shiftStatus', 96)"
                    align="center"
                    v-bind="sortColumnAttrs('shiftStatus')"
                  >
                    <template #default="{ row }">
                      <el-tag size="small" :type="getProcessWipShiftStatusTagType()">
                        {{ getProcessWipShiftStatusText(row) }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('nightShiftEnabled')"
                    label="夜班"
                    prop="nightShiftEnabled"
                    :width="getProcessWipColumnLayoutWidthString('nightShiftEnabled', 116)"
                    :min-width="getProcessWipColumnMinWidthString('nightShiftEnabled', 108)"
                    align="center"
                    v-bind="sortColumnAttrs('nightShiftEnabled')"
                  >
                    <template #default="{ row }">
                      <div class="scheduler-workbench__inline-control" @click.stop>
                        <el-switch
                          :model-value="Boolean(row.nightShiftEnabled)"
                          :disabled="processWipSettingsSavingId === getProcessWipRowKey(row)"
                          inline-prompt
                          active-text="开"
                          inactive-text="关"
                          @change="handleProcessWipNightShiftChange(row, Boolean($event))"
                        />
                      </div>
                    </template>
                  </el-table-column>
                  <el-table-column
                    v-if="isProcessWipColumnVisible('plannedStartDate')"
                    label="开排日期"
                    prop="plannedStartDate"
                    :width="getProcessWipColumnLayoutWidthString('plannedStartDate', 164)"
                    :min-width="getProcessWipColumnMinWidthString('plannedStartDate', 150)"
                    align="center"
                    v-bind="sortColumnAttrs('plannedStartDate')"
                  >
                    <template #default="{ row }">
                      <div class="scheduler-workbench__inline-control" @click.stop>
                        <el-date-picker
                          v-model="processWipPlannedStartDateDrafts[getProcessWipRowKey(row)]"
                          type="date"
                          value-format="YYYY-MM-DD"
                          placeholder="未设置"
                          :disabled="processWipSettingsSavingId === getProcessWipRowKey(row)"
                          class="scheduler-workbench__process-wip-date"
                          @change="handleProcessWipPlannedStartDateChange(row, $event)"
                        />
                        <el-tag v-if="row.plannedStartDateMixed" size="small" type="warning">混合</el-tag>
                      </div>
                    </template>
                  </el-table-column>

                  <el-table-column
                    v-if="isProcessWipColumnVisible('todayFeedbackQuantity')"
                    label="今日报工"
                    prop="todayFeedbackQuantity"
                    :width="getProcessWipColumnLayoutWidthString('todayFeedbackQuantity', 148)"
                    :min-width="getProcessWipColumnMinWidthString('todayFeedbackQuantity', 132)"
                    align="right"
                    v-bind="sortColumnAttrs('todayFeedbackQuantity')"
                  >
                    <template #default="{ row }">
                      {{ formatNumber(row.todayFeedbackQuantity) }}
                    </template>
                  </el-table-column>
                </el-table>
                <el-empty
                  v-else-if="!processWipLoading"
                  description="暂无工序在制订单"
                  :image-size="48"
                />
              </template>
            </ProcessWipTable>
          </el-tab-pane>

          <el-tab-pane label="工艺路线在制订单" name="route-active">
            <div class="scheduler-workbench__tab-head">
              <span>工艺路线在制订单</span>
              <small>按工艺路线统计几个订单在做</small>
            </div>
            <UnifiedListTemplate
              ref="routeActiveOrdersListRef"
              table-key="mes.pro.schedulerWorkbench.routeActiveOrders"
              :query-model="standardListQueryModel"
              :filter-definitions="standardListFilterDefinitions"
              :quick-filter-state="standardListQuickFilterState"
              :operator-options="standardListOperatorOptions"
              :columns="routeActiveOrderColumns"
              :show-query-form="true"
              :show-column-settings="false"
              :total="0"
              :page="1"
              :limit="20"
              :filter-rows="summaryError || loading ? [] : summary.routeActiveOrders || []"
              :column-filter-definitions="listColumnFilterDefinitions0"
            >
              <template #table="{ resolveRows }">
                <el-button v-if="!loading && !summaryError && (summary.routeActiveOrders || []).length && !resolveRows(summary.routeActiveOrders || []).length" @click="routeActiveOrdersListRef?.resetColumnFilters()">清除筛选</el-button>
                <el-table
                  :data="resolveRows(summaryError || loading ? [] : summary.routeActiveOrders || [])"
                  data-user-table-column-explicit
                  data-user-table-key="mes.pro.schedulerWorkbench.routeActiveOrders"
                  border
                  size="small"
                  :empty-text="loading ? '正在加载' : summaryError ? '汇总加载失败，请重试' : (summary.routeActiveOrders || []).length ? '没有符合当前条件的工艺路线' : '暂无工艺路线在制订单'"
                  @header-dragend="handleRouteActiveOrderHeaderDragend"
                >
                  <el-table-column
                    label="工艺路线"
                    prop="routeName"
                    :width="getRouteActiveOrderColumnWidthString('routeName', 220)"
                    :min-width="getRouteActiveOrderColumnMinWidthString('routeName', 180)"
                    show-overflow-tooltip
                  >
                    <template #default="{ row }">
                      {{ row.routeName || row.routeCode || '未命名工艺路线' }}
                    </template>
                  </el-table-column>
                  <el-table-column
                    label="在制订单"
                    prop="wipOrderCount"
                    :width="getRouteActiveOrderColumnWidthString('wipOrderCount', 116)"
                    :min-width="getRouteActiveOrderColumnMinWidthString('wipOrderCount', 104)"
                    align="right"
                  >
                    <template #default="{ row }">{{ row.wipOrderCount }} 个</template>
                  </el-table-column>
                  <el-table-column
                    label="路线编码"
                    prop="routeCode"
                    :width="getRouteActiveOrderColumnWidthString('routeCode', 160)"
                    :min-width="getRouteActiveOrderColumnMinWidthString('routeCode', 136)"
                    show-overflow-tooltip
                  >
                    <template #default="{ row }"><RouteCodeLink :code="row.routeCode" empty-text="无路线编码" :route-id="row.routeId" /></template>
                  </el-table-column>
                  <el-table-column
                    label="关联产品"
                    prop="products"
                    :min-width="getRouteActiveOrderColumnMinWidthString('products', 280)"
                    show-overflow-tooltip
                  >
                    <template #default="{ row }"><span v-if="!row.products?.length">未关联产品</span><template v-for="(product, index) in row.products" :key="product.productCode || index"><span v-if="index">；</span><span v-if="product.productName">{{ product.productName }}</span><ProductCodeLink v-else :code="product.productCode" empty-text="未命名产品" /> {{ product.wipOrderCount || 0 }} 单</template></template>
                  </el-table-column>
                </el-table>
              </template>
            </UnifiedListTemplate>
          </el-tab-pane>

          <el-tab-pane label="排产逻辑" name="algorithm-guide">
            <div
              v-loading="replanExplanationLoading"
              class="scheduler-workbench__algorithm-guide"
            >
              <el-alert
                v-if="replanExplanationError"
                title="加载重排说明失败"
                :description="replanExplanationError"
                type="error"
                show-icon
                :closable="false"
              />
              <el-empty
                v-else-if="!replanExplanationLoading && !replanExplanation?.hasData"
                description="暂无已应用的重排记录"
                :image-size="64"
              />
              <template v-else-if="replanExplanation?.hasData">
                <div class="scheduler-workbench__algorithm-intro">
                  <div>
                    <strong>最近一次成功重排</strong>
                    <span>
                      {{ formatReplanTrigger(replanExplanation.triggerSource) }} ·
                      {{ formatExplanationDateTime(replanExplanation.appliedAt) }}
                    </span>
                  </div>
                  <div class="scheduler-workbench__algorithm-meta">
                    <el-tag size="small" type="primary">
                      {{ formatCapacityMode(replanExplanation.capacityMode) }}
                    </el-tag>
                    <span>操作人：{{ replanExplanation.operatorName || '—' }}</span>
                    <span>开始：{{ formatExplanationDateTime(replanExplanation.requestStartTime) }}</span>
                    <span>原因：{{ replanExplanation.reason || '未填写' }}</span>
                  </div>
                </div>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">1</span>
                    <div>
                      <strong>检查数据</strong>
                      <small>先确认订单、路线、工序和问题。</small>
                    </div>
                  </div>
                  <div class="scheduler-workbench__algorithm-metrics">
                    <div><span>排产订单</span><strong>{{ replanExplanation.summary?.scheduleOrderCount || 0 }}</strong></div>
                    <div><span>生产订单</span><strong>{{ replanExplanation.summary?.workOrderCount || 0 }}</strong></div>
                    <div><span>工艺路线</span><strong>{{ replanExplanation.summary?.routeCount || 0 }}</strong></div>
                    <div><span>工序</span><strong>{{ replanExplanation.summary?.processCount || 0 }}</strong></div>
                    <div><span>阻断问题</span><strong class="is-danger">{{ replanExplanation.summary?.blockingIssueCount || 0 }}</strong></div>
                    <div><span>提醒问题</span><strong class="is-warning">{{ replanExplanation.summary?.warningIssueCount || 0 }}</strong></div>
                  </div>
                </section>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">2</span>
                    <div>
                      <strong>订单顺序</strong>
                      <small>交期早、优先级数字小的排在前面。</small>
                    </div>
                  </div>
                  <UnifiedListTemplate
                    table-key="mes.pro.schedulerWorkbench.replan.orders"
                    :query-model="standardListQueryModel"
                    :filter-definitions="standardListFilterDefinitions"
                    :quick-filter-state="standardListQuickFilterState"
                    :operator-options="standardListOperatorOptions"
                    :columns="replanOrderColumns"
                    :show-query-form="true"
                    :show-column-settings="false"
                    :total="0"
                    :page="1"
                    :limit="20"
                    :filter-rows="replanExplanation.orders || []"
                    :column-filter-definitions="listColumnFilterDefinitions1"
                  >
                    <template #table="{ resolveRows }">
                      <el-table
                        :data="resolveRows(replanExplanation.orders || [])"
                        data-user-table-column-explicit
                        data-user-table-key="mes.pro.schedulerWorkbench.replan.orders"
                        border
                        size="small"
                        empty-text="暂无订单顺序"
                        @header-dragend="handleReplanOrderHeaderDragend"
                      >
                        <el-table-column label="顺序" prop="rank" :width="getReplanOrderColumnWidthString('rank', 68)" :min-width="getReplanOrderColumnMinWidthString('rank', 60)" align="center" />
                        <el-table-column label="排产订单" prop="scheduleOrderCode" :width="getReplanOrderColumnWidthString('scheduleOrderCode', 150)" :min-width="getReplanOrderColumnMinWidthString('scheduleOrderCode', 132)" show-overflow-tooltip />
                        <el-table-column label="生产订单" prop="workOrderCode" :width="getReplanOrderColumnWidthString('workOrderCode', 150)" :min-width="getReplanOrderColumnMinWidthString('workOrderCode', 132)" show-overflow-tooltip ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
                        <el-table-column label="产品" :width="getReplanOrderColumnWidthString('product', 190)" :min-width="getReplanOrderColumnMinWidthString('product', 170)" show-overflow-tooltip>
                          <template #default="{ row }"><span v-if="row.productName">{{ row.productName }}</span><ProductCodeLink v-else :code="row.productCode" empty-text="—" /></template>
                        </el-table-column>
                        <el-table-column label="数量" prop="quantity" :width="getReplanOrderColumnWidthString('quantity', 110)" :min-width="getReplanOrderColumnMinWidthString('quantity', 96)" align="right">
                          <template #default="{ row }">{{ formatExplanationNumber(row.quantity) }}</template>
                        </el-table-column>
                        <el-table-column label="交期" prop="promiseDate" :width="getReplanOrderColumnWidthString('promiseDate', 112)" :min-width="getReplanOrderColumnMinWidthString('promiseDate', 100)" />
                        <el-table-column label="优先级" prop="priorityNo" :width="getReplanOrderColumnWidthString('priorityNo', 88)" :min-width="getReplanOrderColumnMinWidthString('priorityNo', 78)" align="center" />
                        <el-table-column label="工序数" prop="processCount" :width="getReplanOrderColumnWidthString('processCount', 88)" :min-width="getReplanOrderColumnMinWidthString('processCount', 78)" align="right" />
                      </el-table>
                    </template>
                  </UnifiedListTemplate>
                </section>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">3</span>
                    <div>
                      <strong>拆分工序</strong>
                      <small>按工艺路线拆分工序，并按前后依赖安排开工。</small>
                    </div>
                  </div>
                  <UnifiedListTemplate
                    table-key="mes.pro.schedulerWorkbench.replan.workOrders"
                    :query-model="standardListQueryModel"
                    :filter-definitions="standardListFilterDefinitions"
                    :quick-filter-state="standardListQuickFilterState"
                    :operator-options="standardListOperatorOptions"
                    :columns="replanWorkOrderColumns"
                    :show-query-form="true"
                    :show-column-settings="false"
                    :total="0"
                    :page="1"
                    :limit="20"
                    :filter-rows="replanExplanation.workOrders || []"
                    :column-filter-definitions="listColumnFilterDefinitions2"
                  >
                    <template #table="{ resolveRows }">
                      <el-table
                        :data="resolveRows(replanExplanation.workOrders || [])"
                        data-user-table-column-explicit
                        data-user-table-key="mes.pro.schedulerWorkbench.replan.workOrders"
                        border
                        size="small"
                        empty-text="暂无工单拆分"
                        @header-dragend="handleReplanWorkOrderHeaderDragend"
                      >
                        <el-table-column label="生产订单" prop="workOrderCode" :width="getReplanWorkOrderColumnWidthString('workOrderCode', 160)" :min-width="getReplanWorkOrderColumnMinWidthString('workOrderCode', 140)" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
                        <el-table-column label="工艺路线" :width="getReplanWorkOrderColumnWidthString('route', 180)" :min-width="getReplanWorkOrderColumnMinWidthString('route', 160)" show-overflow-tooltip>
                          <template #default="{ row }">{{ row.routeName || row.routeCode || '—' }}</template>
                        </el-table-column>
                        <el-table-column label="工序数" :width="getReplanWorkOrderColumnWidthString('processCount', 88)" :min-width="getReplanWorkOrderColumnMinWidthString('processCount', 78)" align="right">
                          <template #default="{ row }">{{ row.processes?.length || 0 }}</template>
                        </el-table-column>
                        <el-table-column label="工序顺序" :min-width="getReplanWorkOrderColumnMinWidthString('processSequence', 280)">
                          <template #default="{ row }">
                            {{ (row.processes || []).map((process) => process.processName).join(' → ') || '—' }}
                          </template>
                        </el-table-column>
                      </el-table>
                    </template>
                  </UnifiedListTemplate>
                </section>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">4</span>
                    <div>
                      <strong>计算产能</strong>
                      <small>按班次、工作站、设备和人员计算每道工序需要的时间。</small>
                    </div>
                  </div>
                  <el-collapse class="scheduler-workbench__algorithm-collapse">
                    <el-collapse-item
                      v-for="workOrder in replanExplanation.workOrders || []"
                      :key="workOrder.workOrderId || workOrder.workOrderCode"
                      :name="workOrder.workOrderId || workOrder.workOrderCode"
                    >
                      <template #title>
                        <div class="scheduler-workbench__algorithm-collapse-title">
                          <strong><WorkOrderCodeLink :code="workOrder.workOrderCode" :work-order-id="workOrder.workOrderId" /></strong>
                          <span>{{ workOrder.routeName || workOrder.routeCode || '未命名路线' }}</span>
                          <el-tag v-if="workOrder.bottleneckProcessName" size="small" type="warning">
                            瓶颈：{{ workOrder.bottleneckProcessName }}
                          </el-tag>
                        </div>
                      </template>
                      <UnifiedListTemplate
                        table-key="mes.pro.schedulerWorkbench.replan.processes"
                        :query-model="standardListQueryModel"
                        :filter-definitions="standardListFilterDefinitions"
                        :quick-filter-state="standardListQuickFilterState"
                        :operator-options="standardListOperatorOptions"
                        :columns="replanProcessColumns"
                        :show-query-form="true"
                        :show-column-settings="false"
                        :total="0"
                        :page="1"
                        :limit="20"
                        :filter-rows="workOrder.processes || []"
                        :column-filter-definitions="listColumnFilterDefinitions3"
                      >
                        <template #table="{ resolveRows }">
                          <el-table
                            :data="resolveRows(workOrder.processes || [])"
                            data-user-table-column-explicit
                            data-user-table-key="mes.pro.schedulerWorkbench.replan.processes"
                            border
                            size="small"
                            empty-text="暂无工序产能"
                            @header-dragend="handleReplanProcessHeaderDragend"
                          >
                            <el-table-column label="序号" prop="processSort" :width="getReplanProcessColumnWidthString('processSort', 68)" :min-width="getReplanProcessColumnMinWidthString('processSort', 60)" align="center" />
                            <el-table-column label="工序" prop="processName" :width="getReplanProcessColumnWidthString('processName', 140)" :min-width="getReplanProcessColumnMinWidthString('processName', 120)" show-overflow-tooltip />
                            <el-table-column label="数量" prop="scheduledQuantity" :width="getReplanProcessColumnWidthString('scheduledQuantity', 96)" :min-width="getReplanProcessColumnMinWidthString('scheduledQuantity', 86)" align="right">
                              <template #default="{ row }">{{ formatExplanationNumber(row.scheduledQuantity) }}</template>
                            </el-table-column>
                            <el-table-column label="班次" :width="getReplanProcessColumnWidthString('shiftNames', 120)" :min-width="getReplanProcessColumnMinWidthString('shiftNames', 110)">
                              <template #default="{ row }">{{ (row.shiftNames || []).join('、') || '—' }}</template>
                            </el-table-column>
                            <el-table-column label="工作站" :width="getReplanProcessColumnWidthString('workstationNames', 170)" :min-width="getReplanProcessColumnMinWidthString('workstationNames', 150)" show-overflow-tooltip>
                              <template #default="{ row }">{{ (row.workstationNames || []).join('、') || '—' }}</template>
                            </el-table-column>
                            <el-table-column label="设备" prop="machineCount" :width="getReplanProcessColumnWidthString('machineCount', 76)" :min-width="getReplanProcessColumnMinWidthString('machineCount', 68)" align="right" />
                            <el-table-column label="人员" :width="getReplanProcessColumnWidthString('workers', 112)" :min-width="getReplanProcessColumnMinWidthString('workers', 96)" align="right">
                              <template #default="{ row }">
                                {{ row.currentWorkerCount || 0 }}/{{ row.configuredWorkerCount || 0 }}
                              </template>
                            </el-table-column>
                            <el-table-column label="班次产能" prop="effectiveHourlyCapacity" :width="getReplanProcessColumnWidthString('effectiveHourlyCapacity', 112)" :min-width="getReplanProcessColumnMinWidthString('effectiveHourlyCapacity', 100)" align="right">
                              <template #default="{ row }">{{ formatExplanationNumber(row.effectiveHourlyCapacity) }}/时</template>
                            </el-table-column>
                            <el-table-column label="预计时长" prop="plannedDurationMinutes" :width="getReplanProcessColumnWidthString('plannedDurationMinutes', 104)" :min-width="getReplanProcessColumnMinWidthString('plannedDurationMinutes', 96)" align="right">
                              <template #default="{ row }">{{ formatExplanationDuration(row.plannedDurationMinutes) }}</template>
                            </el-table-column>
                            <el-table-column label="时间" :min-width="getReplanProcessColumnMinWidthString('time', 220)">
                              <template #default="{ row }">
                                {{ formatExplanationDateTime(row.startTime) }} 至
                                {{ formatExplanationDateTime(row.endTime) }}
                              </template>
                            </el-table-column>
                            <el-table-column label="结果" :width="getReplanProcessColumnWidthString('result', 82)" :min-width="getReplanProcessColumnMinWidthString('result', 72)" align="center">
                              <template #default="{ row }">
                                <el-tag v-if="row.bottleneck" size="small" type="warning">瓶颈</el-tag>
                                <span v-else>正常</span>
                              </template>
                            </el-table-column>
                          </el-table>
                        </template>
                      </UnifiedListTemplate>
                    </el-collapse-item>
                  </el-collapse>
                </section>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">5</span>
                    <div>
                      <strong>受保护任务</strong>
                      <small>现场已经发生的任务不会被移动。</small>
                    </div>
                  </div>
                  <div class="scheduler-workbench__algorithm-metrics">
                    <div><span>合计</span><strong>{{ replanExplanation.protectionSummary?.totalCount || 0 }}</strong></div>
                    <div><span>已报工</span><strong>{{ replanExplanation.protectionSummary?.feedbackCount || 0 }}</strong></div>
                    <div><span>生产中</span><strong>{{ replanExplanation.protectionSummary?.inProgressCount || 0 }}</strong></div>
                    <div><span>已完成</span><strong>{{ replanExplanation.protectionSummary?.finishedCount || 0 }}</strong></div>
                    <div><span>已锁定</span><strong>{{ replanExplanation.protectionSummary?.lockedCount || 0 }}</strong></div>
                    <div><span>人工安排</span><strong>{{ replanExplanation.protectionSummary?.manualCount || 0 }}</strong></div>
                  </div>
                  <UnifiedListTemplate
                    table-key="mes.pro.schedulerWorkbench.replan.protectedTasks"
                    :query-model="standardListQueryModel"
                    :filter-definitions="standardListFilterDefinitions"
                    :quick-filter-state="standardListQuickFilterState"
                    :operator-options="standardListOperatorOptions"
                    :columns="protectedTaskColumns"
                    :show-query-form="true"
                    :show-column-settings="false"
                    :total="0"
                    :page="1"
                    :limit="20"
                    :filter-rows="replanExplanation.protectedTasks || []"
                    :column-filter-definitions="listColumnFilterDefinitions4"
                  >
                    <template #table="{ resolveRows }">
                      <el-table
                        :data="resolveRows(replanExplanation.protectedTasks || [])"
                        data-user-table-column-explicit
                        data-user-table-key="mes.pro.schedulerWorkbench.replan.protectedTasks"
                        border
                        size="small"
                        empty-text="暂无受保护任务"
                        @header-dragend="handleProtectedTaskHeaderDragend"
                      >
                        <el-table-column label="任务" prop="taskCode" :width="getProtectedTaskColumnWidthString('taskCode', 150)" :min-width="getProtectedTaskColumnMinWidthString('taskCode', 130)" />
                        <el-table-column label="工单" prop="workOrderCode" :width="getProtectedTaskColumnWidthString('workOrderCode', 150)" :min-width="getProtectedTaskColumnMinWidthString('workOrderCode', 130)" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
                        <el-table-column label="工序" prop="processName" :width="getProtectedTaskColumnWidthString('processName', 130)" :min-width="getProtectedTaskColumnMinWidthString('processName', 110)" />
                        <el-table-column label="工作站" prop="workstationName" :width="getProtectedTaskColumnWidthString('workstationName', 140)" :min-width="getProtectedTaskColumnMinWidthString('workstationName', 120)" />
                        <el-table-column label="保护原因" :width="getProtectedTaskColumnWidthString('protectionReason', 104)" :min-width="getProtectedTaskColumnMinWidthString('protectionReason', 96)">
                          <template #default="{ row }">{{ formatProtectionReason(row.protectionReason) }}</template>
                        </el-table-column>
                      </el-table>
                    </template>
                  </UnifiedListTemplate>
                </section>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">6</span>
                    <div>
                      <strong>物料需求与其他问题</strong>
                      <small>需要多少、现在有多少、还缺多少。</small>
                    </div>
                  </div>
                  <UnifiedListTemplate
                    table-key="mes.pro.schedulerWorkbench.replan.materials"
                    :query-model="standardListQueryModel"
                    :filter-definitions="standardListFilterDefinitions"
                    :quick-filter-state="standardListQuickFilterState"
                    :operator-options="standardListOperatorOptions"
                    :columns="materialColumns"
                    :show-query-form="true"
                    :show-column-settings="false"
                    :total="0"
                    :page="1"
                    :limit="20"
                    :filter-rows="replanExplanation.materials || []"
                    :column-filter-definitions="listColumnFilterDefinitions5"
                  >
                    <template #table="{ resolveRows }">
                      <el-table
                        :data="resolveRows(replanExplanation.materials || [])"
                        data-user-table-column-explicit
                        data-user-table-key="mes.pro.schedulerWorkbench.replan.materials"
                        border
                        size="small"
                        row-key="materialId"
                        empty-text="暂无物料需求"
                        @header-dragend="handleMaterialHeaderDragend"
                      >
                        <el-table-column type="expand" :width="getMaterialColumnWidthString('expand', 48)">
                          <template #default="{ row }">
                            <UnifiedListTemplate
                              table-key="mes.pro.schedulerWorkbench.replan.materialContributions"
                              :query-model="standardListQueryModel"
                              :filter-definitions="standardListFilterDefinitions"
                              :quick-filter-state="standardListQuickFilterState"
                              :operator-options="standardListOperatorOptions"
                              :columns="materialContributionColumns"
                              :show-query-form="true"
                              :show-column-settings="false"
                              :total="0"
                              :page="1"
                              :limit="20"
                              :filter-rows="row.orderContributions || []"
                            >
                              <template #table="{ resolveRows }">
                                <el-table
                                  :data="resolveRows(row.orderContributions || [])"
                                  data-user-table-column-explicit
                                  data-user-table-key="mes.pro.schedulerWorkbench.replan.materialContributions"
                                  size="small"
                                  empty-text="暂无订单需求拆分"
                                  @header-dragend="handleMaterialContributionHeaderDragend"
                                >
                                  <el-table-column label="排产订单" prop="scheduleOrderCode" :width="getMaterialContributionColumnWidthString('scheduleOrderCode', 160)" :min-width="getMaterialContributionColumnMinWidthString('scheduleOrderCode', 140)" />
                                  <el-table-column label="生产订单" prop="workOrderCode" :width="getMaterialContributionColumnWidthString('workOrderCode', 160)" :min-width="getMaterialContributionColumnMinWidthString('workOrderCode', 140)" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
                                  <el-table-column label="该订单需要" prop="requiredQty" :width="getMaterialContributionColumnWidthString('requiredQty', 140)" :min-width="getMaterialContributionColumnMinWidthString('requiredQty', 120)" align="right">
                                    <template #default="{ row: contribution }">
                                      {{ formatExplanationNumber(contribution.requiredQty) }}
                                    </template>
                                  </el-table-column>
                                </el-table>
                              </template>
                            </UnifiedListTemplate>
                          </template>
                        </el-table-column>
                        <el-table-column label="物料编码" prop="materialCode" :width="getMaterialColumnWidthString('materialCode', 150)" :min-width="getMaterialColumnMinWidthString('materialCode', 130)" ><template #default="{ row }"><MaterialCodeLink :code="row.materialCode" /></template></el-table-column>
                        <el-table-column label="物料名称" prop="materialName" :width="getMaterialColumnWidthString('materialName', 180)" :min-width="getMaterialColumnMinWidthString('materialName', 160)" />
                        <el-table-column label="需要数量" prop="requiredQty" :width="getMaterialColumnWidthString('requiredQty', 120)" :min-width="getMaterialColumnMinWidthString('requiredQty', 108)" align="right">
                          <template #default="{ row }">{{ formatExplanationNumber(row.requiredQty) }}</template>
                        </el-table-column>
                        <el-table-column label="可用数量" prop="availableQty" :width="getMaterialColumnWidthString('availableQty', 120)" :min-width="getMaterialColumnMinWidthString('availableQty', 108)" align="right">
                          <template #default="{ row }">{{ formatExplanationNumber(row.availableQty) }}</template>
                        </el-table-column>
                        <el-table-column label="缺少数量" prop="shortageQty" :width="getMaterialColumnWidthString('shortageQty', 120)" :min-width="getMaterialColumnMinWidthString('shortageQty', 108)" align="right">
                          <template #default="{ row }">
                            <strong :class="{ 'is-danger': Number(row.shortageQty || 0) > 0 }">
                              {{ formatExplanationNumber(row.shortageQty) }}
                            </strong>
                          </template>
                        </el-table-column>
                      </el-table>
                    </template>
                  </UnifiedListTemplate>
                  <UnifiedListTemplate
                    class="scheduler-workbench__algorithm-issues"
                    table-key="mes.pro.schedulerWorkbench.replan.issues"
                    :query-model="standardListQueryModel"
                    :filter-definitions="standardListFilterDefinitions"
                    :quick-filter-state="standardListQuickFilterState"
                    :operator-options="standardListOperatorOptions"
                    :columns="issueColumns"
                    :show-query-form="true"
                    :show-column-settings="false"
                    :total="0"
                    :page="1"
                    :limit="20"
                    :filter-rows="nonMaterialReplanIssues"
                    :column-filter-definitions="listColumnFilterDefinitions7"
                  >
                    <template #table="{ resolveRows }">
                      <el-table
                        :data="resolveRows(nonMaterialReplanIssues)"
                        data-user-table-column-explicit
                        data-user-table-key="mes.pro.schedulerWorkbench.replan.issues"
                        border
                        size="small"
                        empty-text="暂无其他问题"
                        @header-dragend="handleIssueHeaderDragend"
                      >
                        <el-table-column label="级别" :width="getIssueColumnWidthString('severity', 86)" :min-width="getIssueColumnMinWidthString('severity', 76)">
                          <template #default="{ row }">
                            <el-tag size="small" :type="row.severity === 'BLOCKING' ? 'danger' : 'warning'">
                              {{ row.severity === 'BLOCKING' ? '阻断' : '提醒' }}
                            </el-tag>
                          </template>
                        </el-table-column>
                        <el-table-column label="工单" prop="workOrderCode" :width="getIssueColumnWidthString('workOrderCode', 140)" :min-width="getIssueColumnMinWidthString('workOrderCode', 120)" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
                        <el-table-column label="工序" prop="processName" :width="getIssueColumnWidthString('processName', 130)" :min-width="getIssueColumnMinWidthString('processName', 110)" />
                        <el-table-column label="问题" prop="message" :min-width="getIssueColumnMinWidthString('message', 260)" show-overflow-tooltip />
                      </el-table>
                    </template>
                  </UnifiedListTemplate>
                </section>

                <section class="scheduler-workbench__algorithm-section">
                  <div class="scheduler-workbench__algorithm-section-head">
                    <span class="scheduler-workbench__algorithm-step-no">7</span>
                    <div>
                      <strong>生成结果</strong>
                      <small>成功应用后，才成为正式排产任务。</small>
                    </div>
                  </div>
                  <div class="scheduler-workbench__algorithm-result">
                    <div><span>新增任务</span><strong>{{ replanExplanation.summary?.generatedTaskCount || 0 }}</strong></div>
                    <div><span>删除旧任务</span><strong>{{ replanExplanation.summary?.deletedTaskCount || 0 }}</strong></div>
                    <div><span>保留任务</span><strong>{{ replanExplanation.summary?.preservedTaskCount || 0 }}</strong></div>
                    <div>
                      <span>排产时间</span>
                      <strong>
                        {{ formatExplanationDateTime(replanExplanation.summary?.startTime) }} 至
                        {{ formatExplanationDateTime(replanExplanation.summary?.endTime) }}
                      </strong>
                    </div>
                  </div>
                </section>
              </template>
            </div>
          </el-tab-pane>
        </el-tabs>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'

import ProcessCodeLink from '@/components/ProcessCodeLink.vue'
import RouteCodeLink from '@/components/RouteCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import MaterialCodeLink from '@/components/MaterialCodeLink.vue'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import dayjs from 'dayjs'
import { ElMessage } from 'element-plus'
import { formatDateTimeValue } from '@/utils/formatTime'
import {
  SchedulerWorkbenchApi,
  type SchedulerWorkbenchPolicySettingsVO,
  type SchedulerWorkbenchRouteActiveOrderVO,
  type SchedulerWorkbenchShiftHoursVO,
  type SchedulerWorkbenchSummaryVO
} from '@/api/mes/pro/schedulerWorkbench'
import {
  ProScheduleCalendarApi,
  type ProScheduleCalendarRulesRespVO,
  type ProScheduleCalendarRulesUpdateReqVO
} from '@/api/mes/pro/scheduleCalendar'
import {
  MesProScheduleOrderApi,
  type MesProScheduleOrderProcessWipSettingsReqVO,
  type MesProScheduleOrderProcessWipVO
} from '@/api/mes/pro/scheduleorder'
import {
  ProTaskAutoScheduleApi,
  type ProTaskAutoScheduleIssueVO,
  type ProTaskReplanExplanationRespVO
} from '@/api/mes/pro/task/autoSchedule'
import { checkPermi } from '@/utils/permission'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import ProcessWipTable from './components/ProcessWipTable.vue'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition,
  type TableQuickFilterValue
} from '@/hooks/web/useTableQuickFilter'

defineOptions({ name: 'MesProSchedulerWorkbench' })

type SchedulerWorkbenchMetricSummary = Pick<
  SchedulerWorkbenchSummaryVO,
  | 'date'
  | 'sourceApplyLogId'
  | 'pendingScheduleOrderCount'
  | 'todayScheduledTaskCount'
  | 'todayPlannedCapacity'
  | 'todayFeedbackCount'
  | 'todayFeedbackQuantity'
  | 'pendingApprovalFeedbackCount'
  | 'repairingMachineryCount'
  | 'resourceUnconfiguredCount'
  | 'blockingIssueCount'
  | 'materialShortageCount'
  | 'bottlenecks'
  | 'routeActiveOrders'
  | 'currentScheduleScopeText'
>

const loading = ref(false)
const processWipLoading = ref(false)
const processWipErrorMessage = ref('')
const summaryError = ref('')
const schedulerSettingsError = ref('')
const schedulerSettingsSaveError = ref('')
let summaryRequestSerial = 0
let processWipRequestSerial = 0
const scheduleRulesLoading = ref(false)
const schedulerSettingsSaving = ref(false)
const schedulerSettingsLoading = ref(false)
const schedulerSettingsLoaded = ref(false)
const schedulerSettingsDialogVisible = ref(false)
const activeSchedulerSettingsTab = ref('shifts')
const selectedDate = ref(dayjs().format('YYYY-MM-DD'))
const router = useRouter()
const DEFAULT_SHIFT_HOURS = 10.5
const shiftHoursFormRef = ref()
const policySettingsFormRef = ref()
const processWipStatistics = ref<MesProScheduleOrderProcessWipVO[]>([])
const processWipPlannedStartDateDrafts = reactive<Record<string, string | undefined>>({})
const processWipShiftCapacityDrafts = reactive<Record<string, number | undefined>>({})
const canEditProcessWipSettings = computed(() => checkPermi(['mes:pro-schedule-order:update']))
const processWipSettingsSavingId = ref<string>()
const activeWipTab = ref('process-list')
const replanExplanationLoading = ref(false)
const replanExplanationError = ref('')
const replanExplanation = ref<ProTaskReplanExplanationRespVO | null>(null)
let replanExplanationRequest: Promise<void> | null = null
let schedulerWorkbenchRequestSerial = 0

const isStaleSchedulerWorkbenchRequest = (requestSerial: number) =>
  requestSerial !== schedulerWorkbenchRequestSerial

const resolveSchedulerWorkbenchErrorMessage = (error: unknown, defaultMessage: string) => {
  if (error instanceof Error && error.message) {
    return toChineseErrorMessage(error.message)
  }
  if (typeof error === 'string' && error.trim()) {
    return toChineseErrorMessage(error.trim())
  }
  return defaultMessage
}

const nonMaterialReplanIssues = computed<ProTaskAutoScheduleIssueVO[]>(() =>
  (replanExplanation.value?.issues || []).filter(
    (issue) => !['MATERIAL', 'MATERIAL_DEMAND'].includes(issue.issueType)
  )
)
const schedulerWorkbenchProcessWipDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'routeCode', label: '工艺路线编码', width: 150, minWidth: 136, sortable: true },
  { key: 'routeName', label: '工艺路线名称', width: 180, minWidth: 160, sortable: true },
  { key: 'processCode', label: '工序编号', width: 130, minWidth: 120, sortable: true },
  { key: 'processName', label: '工序名称', width: 160, minWidth: 140, sortable: true },
  { key: 'wipOrderCount', label: '在制单数', width: 148, minWidth: 132, sortable: true },
  { key: 'unfinishedDemandQuantity', label: '未完需求', width: 140, minWidth: 128, sortable: true },
  { key: 'estimatedStartTime', label: '计划开始', width: 168, minWidth: 156, sortable: true },
  { key: 'estimatedCompletionTime', label: '计划完工', width: 168, minWidth: 156, sortable: true },
  { key: 'shiftCapacityTotal', label: '班次产能', width: 160, minWidth: 148, sortable: true },
  { key: 'shiftStatus', label: '班次状态', width: 104, minWidth: 96, sortable: true },
  { key: 'nightShiftEnabled', label: '夜班', width: 116, minWidth: 108, sortable: true },
  { key: 'plannedStartDate', label: '开排日期', width: 164, minWidth: 150, sortable: true },
  { key: 'todayFeedbackQuantity', label: '今日报工', width: 148, minWidth: 132, sortable: true }
]
const {
  columns: schedulerWorkbenchProcessWipColumns,
  saving: processWipColumnSaving,
  isColumnVisible: isProcessWipColumnVisible,
  getColumnWidthString: getProcessWipColumnWidthString,
  getColumnMinWidthString: getProcessWipColumnMinWidthString,
  handleHeaderDragend: handleProcessWipHeaderDragend,
  saveConfig: saveProcessWipColumnConfig,
  resetConfig: resetProcessWipColumnConfig
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.processWip',
  schedulerWorkbenchProcessWipDefaultColumns
)
const processWipFlexibleColumnKey = computed(() => {
  const preferredKeys = ['processName', 'estimatedCompletionTime', 'todayFeedbackQuantity']
  const visibleKeys = schedulerWorkbenchProcessWipColumns.value
    .filter((column) => column.visible)
    .map((column) => column.key)
  return preferredKeys.find((key) => visibleKeys.includes(key)) || visibleKeys.at(-1)
})
const getProcessWipColumnLayoutWidthString = (key: string, fallback?: number) => {
  if (key === processWipFlexibleColumnKey.value) {
    return undefined
  }
  return getProcessWipColumnWidthString(key, fallback)
}
const standardListQueryModel = {}
const standardListFilterDefinitions: TableQuickFilterDefinition[] = []
const standardListQuickFilterState = {}
const standardListOperatorOptions = []

const schedulerWorkbenchRouteActiveOrderDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'routeName', label: '工艺路线', width: 220, minWidth: 180 },
  { key: 'wipOrderCount', label: '在制订单', width: 116, minWidth: 104 },
  { key: 'routeCode', label: '路线编码', width: 160, minWidth: 136 },
  { key: 'products', label: '关联产品', minWidth: 280 }
]
const {
  columns: routeActiveOrderColumns,
  getColumnWidthString: getRouteActiveOrderColumnWidthString,
  getColumnMinWidthString: getRouteActiveOrderColumnMinWidthString,
  handleHeaderDragend: handleRouteActiveOrderHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.routeActiveOrders',
  schedulerWorkbenchRouteActiveOrderDefaultColumns
)

const schedulerWorkbenchReplanOrderDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'rank', label: '顺序', width: 68, minWidth: 60 },
  { key: 'scheduleOrderCode', label: '排产订单', width: 150, minWidth: 132 },
  { key: 'workOrderCode', label: '生产订单', width: 150, minWidth: 132 },
  { key: 'product', label: '产品', width: 190, minWidth: 170 },
  { key: 'quantity', label: '数量', width: 110, minWidth: 96 },
  { key: 'promiseDate', label: '交期', width: 112, minWidth: 100 },
  { key: 'priorityNo', label: '优先级', width: 88, minWidth: 78 },
  { key: 'processCount', label: '工序数', width: 88, minWidth: 78 }
]
const {
  columns: replanOrderColumns,
  getColumnWidthString: getReplanOrderColumnWidthString,
  getColumnMinWidthString: getReplanOrderColumnMinWidthString,
  handleHeaderDragend: handleReplanOrderHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.orders',
  schedulerWorkbenchReplanOrderDefaultColumns
)

const schedulerWorkbenchReplanWorkOrderDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'workOrderCode', label: '生产订单', width: 160, minWidth: 140 },
  { key: 'route', label: '工艺路线', width: 180, minWidth: 160 },
  { key: 'processCount', label: '工序数', width: 88, minWidth: 78 },
  { key: 'processSequence', label: '工序顺序', minWidth: 280 }
]
const {
  columns: replanWorkOrderColumns,
  getColumnWidthString: getReplanWorkOrderColumnWidthString,
  getColumnMinWidthString: getReplanWorkOrderColumnMinWidthString,
  handleHeaderDragend: handleReplanWorkOrderHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.workOrders',
  schedulerWorkbenchReplanWorkOrderDefaultColumns
)

const schedulerWorkbenchReplanProcessDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'processSort', label: '序号', width: 68, minWidth: 60 },
  { key: 'processName', label: '工序', width: 140, minWidth: 120 },
  { key: 'scheduledQuantity', label: '数量', width: 96, minWidth: 86 },
  { key: 'shiftNames', label: '班次', width: 120, minWidth: 110 },
  { key: 'workstationNames', label: '工作站', width: 170, minWidth: 150 },
  { key: 'machineCount', label: '设备', width: 76, minWidth: 68 },
  { key: 'workers', label: '人员', width: 112, minWidth: 96 },
  { key: 'effectiveHourlyCapacity', label: '班次产能', width: 112, minWidth: 100 },
  { key: 'plannedDurationMinutes', label: '预计时长', width: 104, minWidth: 96 },
  { key: 'time', label: '时间', minWidth: 220 },
  { key: 'result', label: '结果', width: 82, minWidth: 72 }
]
const {
  columns: replanProcessColumns,
  getColumnWidthString: getReplanProcessColumnWidthString,
  getColumnMinWidthString: getReplanProcessColumnMinWidthString,
  handleHeaderDragend: handleReplanProcessHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.processes',
  schedulerWorkbenchReplanProcessDefaultColumns
)

const schedulerWorkbenchProtectedTaskDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'taskCode', label: '任务', width: 150, minWidth: 130 },
  { key: 'workOrderCode', label: '工单', width: 150, minWidth: 130 },
  { key: 'processName', label: '工序', width: 130, minWidth: 110 },
  { key: 'workstationName', label: '工作站', width: 140, minWidth: 120 },
  { key: 'protectionReason', label: '保护原因', width: 104, minWidth: 96 }
]
const {
  columns: protectedTaskColumns,
  getColumnWidthString: getProtectedTaskColumnWidthString,
  getColumnMinWidthString: getProtectedTaskColumnMinWidthString,
  handleHeaderDragend: handleProtectedTaskHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.protectedTasks',
  schedulerWorkbenchProtectedTaskDefaultColumns
)

const schedulerWorkbenchMaterialDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'expand', label: '展开', width: 48, minWidth: 44, hideable: false, business: false },
  { key: 'materialCode', label: '物料编码', width: 150, minWidth: 130 },
  { key: 'materialName', label: '物料名称', width: 180, minWidth: 160 },
  { key: 'requiredQty', label: '需要数量', width: 120, minWidth: 108 },
  { key: 'availableQty', label: '可用数量', width: 120, minWidth: 108 },
  { key: 'shortageQty', label: '缺少数量', width: 120, minWidth: 108 }
]
const {
  columns: materialColumns,
  getColumnWidthString: getMaterialColumnWidthString,
  getColumnMinWidthString: getMaterialColumnMinWidthString,
  handleHeaderDragend: handleMaterialHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.materials',
  schedulerWorkbenchMaterialDefaultColumns
)

const schedulerWorkbenchMaterialContributionDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'scheduleOrderCode', label: '排产订单', width: 160, minWidth: 140 },
  { key: 'workOrderCode', label: '生产订单', width: 160, minWidth: 140 },
  { key: 'requiredQty', label: '该订单需要', width: 140, minWidth: 120 }
]
const {
  columns: materialContributionColumns,
  getColumnWidthString: getMaterialContributionColumnWidthString,
  getColumnMinWidthString: getMaterialContributionColumnMinWidthString,
  handleHeaderDragend: handleMaterialContributionHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.materialContributions',
  schedulerWorkbenchMaterialContributionDefaultColumns
)

const schedulerWorkbenchIssueDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'severity', label: '级别', width: 86, minWidth: 76 },
  { key: 'workOrderCode', label: '工单', width: 140, minWidth: 120 },
  { key: 'processName', label: '工序', width: 130, minWidth: 110 },
  { key: 'message', label: '问题', minWidth: 260 }
]
const {
  columns: issueColumns,
  getColumnWidthString: getIssueColumnWidthString,
  getColumnMinWidthString: getIssueColumnMinWidthString,
  handleHeaderDragend: handleIssueHeaderDragend
} = useUserTableColumns(
  'mes.pro.schedulerWorkbench.replan.issues',
  schedulerWorkbenchIssueDefaultColumns
)

const processWipQuickFilterParams = reactive<{
  pageNo: number
  pageSize: number
  quickFilter?: TableQuickFilterValue
}>({
  pageNo: 1,
  pageSize: 10,
  quickFilter: undefined
})
const processWipSortState = ref<{
  key?: string
  prop?: string
  order?: 'ascending' | 'descending' | null
}>({})
const schedulerWorkbenchProcessWipQuickFilterDefinitions: TableQuickFilterDefinition[] = [
  { key: 'routeCode', label: '工艺路线编码', type: 'text', placeholder: '请输入工艺路线编码' },
  { key: 'routeName', label: '工艺路线名称', type: 'text', placeholder: '请输入工艺路线名称' },
  { key: 'processCode', label: '工序编号', type: 'text', placeholder: '请输入工序编号' },
  { key: 'processName', label: '工序名称', type: 'text', placeholder: '请输入工序名称' },
  {
    key: 'shiftStatus',
    label: '班次状态',
    type: 'select',
    options: [
      { label: '白班', value: '白班' },
      { label: '白夜班', value: '白夜班' },
      { label: '夜班', value: '夜班' }
    ]
  },
  {
    key: 'nightShiftEnabled',
    label: '夜班',
    type: 'select',
    options: [
      { label: '开启', value: 'true' },
      { label: '关闭', value: 'false' }
    ]
  },
  { key: 'plannedStartDate', label: '开排日期', type: 'dateRange' },
  { key: 'estimatedStartTime', label: '计划开始', type: 'dateRange' },
  { key: 'estimatedCompletionTime', label: '计划完工', type: 'dateRange' }
]
const shiftHoursForm = reactive({
  shiftHours: DEFAULT_SHIFT_HOURS
})
const shiftHoursSetting = ref<SchedulerWorkbenchShiftHoursVO>({
  shiftHours: DEFAULT_SHIFT_HOURS,
  workstationCount: 0,
  configuredWorkstationCount: 0,
  missingWorkstationCount: 0,
  distinctShiftHoursCount: 0,
  updatedWorkstationCount: 0
})
const shiftHoursRequiredRule = (
  _rule: unknown,
  value: number | undefined,
  callback: (error?: Error) => void
) => {
  if (value === undefined || value === null || Number(value) <= 0) {
    callback(new Error('班次小时必须大于 0'))
    return
  }
  callback()
}
const shiftHoursRules = {
  shiftHours: [{ validator: shiftHoursRequiredRule, trigger: 'blur' }]
}
const defaultScheduleRules = (): ProScheduleCalendarRulesRespVO => ({
  skipStatutoryHolidays: false,
  weekendRestMode: 'DOUBLE',
  dateShiftModeByDate: {},
  simulationCurrentDate: ''
})
const scheduleRulesForm = reactive(defaultScheduleRules())
const policySettingsForm = reactive<SchedulerWorkbenchPolicySettingsVO>({
  manualReplanStartOffsetDays: 1,
  manualReplanRuntimeCapacityBasis: 'PLANNED',
  manualReplanPreserveManualTasks: true,
  manualReplanReason: '',
  erpWorkOrderSyncTime: '02:00',
  nightlyReplanTime: '02:30',
  priorityRule: 'PROMISE_DATE',
  protectReportedTasks: true,
  protectCompletedTasks: true,
  protectLockedTasks: true,
  defaultScheduleUseEnabled: true,
  defaultScheduleCapacityMode: 'MANUAL_OVERRIDE',
  defaultFiniteHourlyCapacity: 30,
  defaultInfiniteDurationQuantityFactorHours: undefined,
  defaultInfiniteDurationBaseHours: undefined,
  defaultNightShiftEnabled: true,
  defaultWorkerQuantity: 5,
  defaultWorkerSingleHourlyCapacity: 30,
  workerCapacityApplicabilityText: ''
})
// 与排产工单手动重排提交使用同一客户端日期口径；模拟日期不参与此起点。
const manualReplanStartDatePreview = computed(() => {
  const date = dayjs().add(policySettingsForm.manualReplanStartOffsetDays, 'day').startOf('day')
  return date.isValid() && date.year() <= 9999 ? date.format('YYYY-MM-DD') : '超出有效日期范围'
})
const loadedSettingsSnapshot = ref('')
const schedulerSyncRetryNeeded = ref(false)
const serializeSettings = () => JSON.stringify({
  shifts: shiftHoursForm,
  policy: policySettingsForm,
  rules: scheduleRulesForm
})
const settingsDirty = computed(() =>
  schedulerSettingsLoaded.value && !!loadedSettingsSnapshot.value &&
  serializeSettings() !== loadedSettingsSnapshot.value
)
watch(() => schedulerSettingsLoaded.value, (loaded) => {
  if (loaded) loadedSettingsSnapshot.value = serializeSettings()
})
watch(() => schedulerSettingsSaving.value, (saving) => {
  if (!saving && !schedulerSettingsSaveError.value && !schedulerSettingsDialogVisible.value) {
    loadedSettingsSnapshot.value = serializeSettings()
  }
})
const discardSettingsDraft = async () => {
  const saved = JSON.parse(loadedSettingsSnapshot.value)
  Object.assign(shiftHoursForm, saved.shifts)
  Object.assign(policySettingsForm, saved.policy)
  Object.assign(scheduleRulesForm, saved.rules)
  schedulerSettingsSaveError.value = ''
  await nextTick()
  shiftHoursFormRef.value?.clearValidate()
  policySettingsFormRef.value?.clearValidate()
  ElMessage.success('已恢复已加载设置')
}
const routeActiveOrdersListRef = ref<InstanceType<typeof UnifiedListTemplate>>()
const timeRule = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(value || '')) {
    callback(new Error('请输入 00:00 至 23:59 的时间（HH:mm）'))
    return
  }
  callback()
}
const policySettingsRules = {
  manualReplanStartOffsetDays: [{ validator: (_rule: unknown, value: number, callback: (error?: Error) => void) => {
    callback(Number.isInteger(value) && value >= 0 ? undefined : new Error('开始天数必须是非负整数'))
  }, trigger: 'change' }],
  manualReplanRuntimeCapacityBasis: [{ required: true, message: '请选择产能口径', trigger: 'change' }],
  nightlyReplanTime: [{ validator: timeRule, trigger: 'blur' }],
  priorityRule: [{ required: true, message: '排产优先级规则不能为空', trigger: 'change' }]
}
const summary = ref<SchedulerWorkbenchMetricSummary>({
  date: selectedDate.value,
  pendingScheduleOrderCount: 0,
  todayScheduledTaskCount: 0,
  todayPlannedCapacity: 0,
  todayFeedbackCount: 0,
  todayFeedbackQuantity: 0,
  pendingApprovalFeedbackCount: 0,
  repairingMachineryCount: 0,
  resourceUnconfiguredCount: 0,
  blockingIssueCount: 0,
  materialShortageCount: 0,
  bottlenecks: [],
  routeActiveOrders: [],
  currentScheduleScopeText: ''
})
const canUpdateSettings = computed(() =>
  checkPermi(['mes:pro-scheduler-workbench:update']) && checkPermi(['mes:pro-task:create'])
)

const loadSummary = async (requestSerial?: number) => {
  const serial = ++summaryRequestSerial
  summaryError.value = ''
  loading.value = true
  try {
    const nextSummary = await SchedulerWorkbenchApi.getSummary(selectedDate.value)
    if (requestSerial !== undefined && isStaleSchedulerWorkbenchRequest(requestSerial)) return
    if (serial === summaryRequestSerial) summary.value = nextSummary
  } catch (error) {
    if (serial === summaryRequestSerial && (requestSerial === undefined || !isStaleSchedulerWorkbenchRequest(requestSerial))) {
      summaryError.value = resolveSchedulerWorkbenchErrorMessage(error, '汇总数据不可用，请重试')
    }
    throw error
  } finally {
    if (serial === summaryRequestSerial && (requestSerial === undefined || !isStaleSchedulerWorkbenchRequest(requestSerial))) {
      loading.value = false
    }
  }
}

const syncProcessWipPlannedStartDateDrafts = (rows: MesProScheduleOrderProcessWipVO[]) => {
  const activeRowKeys = new Set<string>()
  rows.forEach((row) => {
    const rowKey = getProcessWipRowKey(row)
    activeRowKeys.add(rowKey)
    processWipPlannedStartDateDrafts[rowKey] = row.plannedStartDate || undefined
  })
  Object.keys(processWipPlannedStartDateDrafts).forEach((rowKey) => {
    if (!activeRowKeys.has(rowKey)) {
      delete processWipPlannedStartDateDrafts[rowKey]
    }
  })
}

const syncProcessWipShiftCapacityDrafts = (rows: MesProScheduleOrderProcessWipVO[]) => {
  const activeRowKeys = new Set<string>()
  rows.forEach((row) => {
    const rowKey = getProcessWipRowKey(row)
    activeRowKeys.add(rowKey)
    const capacity = Number(row.shiftCapacityTotal)
    processWipShiftCapacityDrafts[rowKey] = Number.isFinite(capacity) ? capacity : undefined
  })
  Object.keys(processWipShiftCapacityDrafts).forEach((rowKey) => {
    if (!activeRowKeys.has(rowKey)) {
      delete processWipShiftCapacityDrafts[rowKey]
    }
  })
}

const getProcessWipRowKey = (row: MesProScheduleOrderProcessWipVO) => {
  // Element Plus renders scoped table slots once with an empty row while it
  // registers the column. That placeholder is not a business row and must
  // not be reported as a malformed persisted WIP record.
  if (!row || Object.keys(row).length === 0) return '__process_wip_column_preview__'
  if (row.routeVersionId == null || row.routeProcessId == null) {
    console.error(`工序在制数据缺少路线工序标识，processId=${row.processId ?? '未知'}`)
    throw new Error('工序在制数据未关联有效的路线工序，无法显示，请刷新后核对。')
  }
  return `${row.routeVersionId}:${row.routeProcessId}`
}

const loadProcessWipStatistics = async (requestSerial?: number) => {
  const serial = ++processWipRequestSerial
  processWipLoading.value = true
  processWipErrorMessage.value = ''
  try {
    const scopeId = summary.value.sourceApplyLogId
    const rows = await MesProScheduleOrderApi.getProcessWipStatistics(scopeId)
    if (rows.some((row) => row.sourceApplyLogId !== scopeId)) throw new Error("排产范围已变化，请重新加载工作台")
    if (serial !== processWipRequestSerial || (requestSerial !== undefined && isStaleSchedulerWorkbenchRequest(requestSerial))) return
    rows.forEach(getProcessWipRowKey)
    if (serial !== processWipRequestSerial || (requestSerial !== undefined && isStaleSchedulerWorkbenchRequest(requestSerial))) return
    syncProcessWipPlannedStartDateDrafts(rows)
    syncProcessWipShiftCapacityDrafts(rows)
    processWipStatistics.value = rows
  } catch (error) {
    if (serial !== processWipRequestSerial || (requestSerial !== undefined && isStaleSchedulerWorkbenchRequest(requestSerial))) return
    const message = resolveSchedulerWorkbenchErrorMessage(
      error,
      '工序在制数据缺少路线工序标识'
    )
    processWipStatistics.value = []
    processWipErrorMessage.value = message
    ElMessage.error(message)
    throw error
  } finally {
    if (serial === processWipRequestSerial && (requestSerial === undefined || !isStaleSchedulerWorkbenchRequest(requestSerial))) {
      processWipLoading.value = false
    }
  }
}

const normalizeQuickFilterText = (value: unknown) => String(value ?? '').trim().toLowerCase()

const isProcessWipDoubleShift = (row: MesProScheduleOrderProcessWipVO) =>
  Boolean(row.nightShiftEnabled)

const isProcessWipResourceMissing = (row: MesProScheduleOrderProcessWipVO) =>
  row.resourceStatus === 'CAPACITY_MISSING'

const getProcessWipShiftStatusText = (row: MesProScheduleOrderProcessWipVO) => {
  if (isProcessWipDoubleShift(row)) return '白夜班'
  return row.shiftStatus || '白班'
}

const getProcessWipShiftStatusTagType = () => 'success'

const applyProcessWipQuickFilter = async () => {
  processWipQuickFilterParams.pageNo = 1
}

const handleProcessWipPagination = () => {
  processWipQuickFilterParams.pageNo = processWipQuickFilterParams.pageNo || 1
}

const processWipQuickFilter = useTableQuickFilter(
  'mes.pro.schedulerWorkbench.processWip',
  schedulerWorkbenchProcessWipQuickFilterDefinitions,
  processWipQuickFilterParams,
  applyProcessWipQuickFilter
)

const filteredProcessWipStatistics = computed(() => {
  const quickFilter = processWipQuickFilterParams.quickFilter
  if (!quickFilter) return processWipStatistics.value
  return processWipStatistics.value.filter((item) => {
    if (
      quickFilter.fieldKey === 'estimatedStartTime' ||
      quickFilter.fieldKey === 'estimatedCompletionTime' ||
      quickFilter.fieldKey === 'plannedStartDate'
    ) {
      const value =
        quickFilter.fieldKey === 'estimatedStartTime'
          ? item.estimatedStartTime
          : quickFilter.fieldKey === 'estimatedCompletionTime'
            ? item.estimatedCompletionTime
            : item.plannedStartDate
      if (!value || !quickFilter.value || !quickFilter.valueEnd) return false
      const timestamp = dayjs(value).valueOf()
      const start = dayjs(String(quickFilter.value)).startOf('day').valueOf()
      const end = dayjs(String(quickFilter.valueEnd)).endOf('day').valueOf()
      return timestamp >= start && timestamp <= end
    }
    if (quickFilter.fieldKey === 'shiftStatus') {
      const actual = normalizeQuickFilterText(getProcessWipShiftStatusText(item))
      const expected = normalizeQuickFilterText(quickFilter.value)
      if (!expected) return true
      if (quickFilter.operator === 'eq') return actual === expected
      return actual.includes(expected)
    }
    if (quickFilter.fieldKey === 'nightShiftEnabled') {
      const expected = normalizeQuickFilterText(quickFilter.value)
      if (!expected) return true
      return String(Boolean(item.nightShiftEnabled)) === expected
    }
    const actual = normalizeQuickFilterText(
      item[quickFilter.fieldKey as keyof MesProScheduleOrderProcessWipVO]
    )
    const expected = normalizeQuickFilterText(quickFilter.value)
    if (!expected) return true
    if (quickFilter.operator === 'eq') return actual === expected
    return actual.includes(expected)
  })
})

const processWipTotal = computed(() => filteredProcessWipStatistics.value.length)

const processWipSortableKeys = new Set(schedulerWorkbenchProcessWipDefaultColumns.map((column) => column.key))
const processWipNumericSortKeys = new Set([
  'wipOrderCount',
  'shiftCapacityTotal',
  'unfinishedDemandQuantity',
  'todayFeedbackQuantity'
])
const processWipDateSortKeys = new Set([
  'plannedStartDate',
  'estimatedStartTime',
  'estimatedCompletionTime'
])

const normalizeProcessWipSortKey = (value?: string) => {
  if (!value) return undefined
  if (!processWipSortableKeys.has(value)) {
    throw new Error(`未知工序列表排序字段：${value}`)
  }
  return value
}

const getProcessWipSortValue = (row: MesProScheduleOrderProcessWipVO, sortKey: string) => {
  if (sortKey === 'shiftStatus') return getProcessWipShiftStatusText(row)
  if (sortKey === 'nightShiftEnabled') return Number(Boolean(row.nightShiftEnabled))
  if (processWipNumericSortKeys.has(sortKey)) {
    const value = row[sortKey as keyof MesProScheduleOrderProcessWipVO]
    return typeof value === 'number' && Number.isFinite(value) ? value : undefined
  }
  if (processWipDateSortKeys.has(sortKey)) {
    const value = row[sortKey as keyof MesProScheduleOrderProcessWipVO]
    const timestamp = value ? dayjs(String(value)).valueOf() : Number.NaN
    return Number.isFinite(timestamp) ? timestamp : undefined
  }
  return row[sortKey as keyof MesProScheduleOrderProcessWipVO]
}

const compareProcessWipSortValue = (left: unknown, right: unknown) => {
  const leftEmpty = left === undefined || left === null || left === ''
  const rightEmpty = right === undefined || right === null || right === ''
  if (leftEmpty && rightEmpty) return 0
  if (leftEmpty) return 1
  if (rightEmpty) return -1
  if (typeof left === 'number' && typeof right === 'number') {
    return left - right
  }
  return String(left).localeCompare(String(right), 'zh-CN', { numeric: true })
}

const sortedProcessWipStatistics = computed(() => {
  const sortKey = normalizeProcessWipSortKey(
    processWipSortState.value.prop || processWipSortState.value.key
  )
  const sortOrder = processWipSortState.value.order
  if (!sortKey || !sortOrder) return filteredProcessWipStatistics.value
  const direction = sortOrder === 'ascending' ? 1 : -1
  return [...filteredProcessWipStatistics.value].sort((left, right) => {
    return (
      compareProcessWipSortValue(
        getProcessWipSortValue(left, sortKey),
        getProcessWipSortValue(right, sortKey)
      ) * direction
    )
  })
})

const pagedProcessWipStatistics = computed(() => {
  const pageNo = processWipQuickFilterParams.pageNo || 1
  const pageSize = processWipQuickFilterParams.pageSize || 10
  const start = (pageNo - 1) * pageSize
  return sortedProcessWipStatistics.value.slice(start, start + pageSize)
})

const handleProcessWipSortChange = () => {
  processWipQuickFilterParams.pageNo = 1
}

const loadShiftHoursSetting = async () => {
  const loadedSetting = await SchedulerWorkbenchApi.getShiftHoursSetting()
  shiftHoursSetting.value = {
    ...loadedSetting,
    shiftHours: loadedSetting.shiftHours ?? DEFAULT_SHIFT_HOURS
  }
  shiftHoursForm.shiftHours = shiftHoursSetting.value.shiftHours ?? DEFAULT_SHIFT_HOURS
}

const loadScheduleRules = async () => {
  scheduleRulesLoading.value = true
  try {
    const rules = await ProScheduleCalendarApi.getRules()
    Object.assign(scheduleRulesForm, defaultScheduleRules(), rules)
  } catch (error) {
    schedulerSettingsLoaded.value = false
    schedulerSettingsError.value = resolveSchedulerWorkbenchErrorMessage(error, '排程规则加载失败，请重新加载设置')
    throw error
  } finally {
    scheduleRulesLoading.value = false
  }
}

const loadPolicySettings = async () => {
  Object.assign(policySettingsForm, await SchedulerWorkbenchApi.getPolicySettings())
}

const buildScheduleRulesPayload = (): ProScheduleCalendarRulesUpdateReqVO => ({
  skipStatutoryHolidays: scheduleRulesForm.skipStatutoryHolidays,
  weekendRestMode: scheduleRulesForm.weekendRestMode,
  dateShiftModeByDate: { ...(scheduleRulesForm.dateShiftModeByDate || {}) }
})

const saveSchedulerSettings = async () => {
  if (schedulerSettingsSaving.value) return
  if (!schedulerSettingsLoaded.value) throw new Error('排产设置尚未成功加载，禁止保存')
  schedulerSettingsSaveError.value = ''
  schedulerSettingsSaving.value = true
  let stage = '校验设置'
  try {
    for (const [tab, form] of [
      ['shifts', shiftHoursFormRef.value],
      ['policy', policySettingsFormRef.value]
    ] as const) {
      try {
        await form.validate()
      } catch (error) {
        activeSchedulerSettingsTab.value = tab
        throw error
      }
    }
    const shiftHours = shiftHoursForm.shiftHours
    if (!Number.isFinite(shiftHours) || shiftHours <= 0) {
      activeSchedulerSettingsTab.value = 'shifts'
      throw new Error('班次小时必须大于 0')
    }
    const rulesPayload = buildScheduleRulesPayload()
    const policyPayload = {
      ...policySettingsForm,
      manualReplanReason: '',
      manualReplanPreserveManualTasks: true,
      defaultScheduleUseEnabled: true,
      defaultNightShiftEnabled: true,
      defaultScheduleCapacityMode: 'MANUAL_OVERRIDE' as const
    }
    stage = '保存排产设置'
    const saved = await SchedulerWorkbenchApi.saveSettings({
      shiftHours: { shiftHours },
      rules: rulesPayload,
      policy: policyPayload,
      retrySchedulerSync: schedulerSyncRetryNeeded.value
    })
    shiftHoursSetting.value = saved.shiftHours
    Object.assign(scheduleRulesForm, saved.rules)
    Object.assign(policySettingsForm, saved.policy)
    loadedSettingsSnapshot.value = serializeSettings()
    schedulerSyncRetryNeeded.value = !!saved.schedulerSyncError
    if (saved.schedulerSyncError) {
      stage = '同步定时调度'
      throw new Error(saved.schedulerSyncError)
    }
    stage = '刷新工作台'
    await loadSummary()
    await loadProcessWipStatistics()
    schedulerSettingsDialogVisible.value = false
    ElMessage.success('排产设置已保存')
  } catch (error) {
    schedulerSettingsSaveError.value = (stage === '刷新工作台' || stage === '同步定时调度'
      ? '排产设置已保存，但' + stage + '失败：' : stage + '失败：')
      + resolveSchedulerWorkbenchErrorMessage(error, '请检查设置后重试')
    throw error
  } finally {
    schedulerSettingsSaving.value = false
  }
}

let schedulerSettingsRequest: Promise<void> | null = null
const ensureSchedulerSettingsLoaded = async () => {
  if (schedulerSettingsLoaded.value) {
    return
  }
  if (!schedulerSettingsRequest) {
    schedulerSettingsRequest = (async () => {
      schedulerSettingsLoading.value = true
      try {
        schedulerSettingsError.value = ''
        const results = await Promise.allSettled([
          loadShiftHoursSetting(),
          loadPolicySettings(),
          loadScheduleRules()
        ])
        const failures = results.filter((result): result is PromiseRejectedResult => result.status === 'rejected')
        if (failures.length) throw failures[0].reason
        schedulerSettingsLoaded.value = true
      } catch (error) {
        schedulerSettingsLoaded.value = false
        schedulerSettingsError.value = resolveSchedulerWorkbenchErrorMessage(error, '请重新加载设置')
      } finally {
        schedulerSettingsLoading.value = false
        schedulerSettingsRequest = null
      }
    })()
  }
  await schedulerSettingsRequest
}

const openSchedulerSettingsDialog = async () => {
  schedulerSettingsSaveError.value = ''
  schedulerSettingsDialogVisible.value = true
  await ensureSchedulerSettingsLoaded()
}

const openProcessWipOrders = (item: MesProScheduleOrderProcessWipVO) => {
  const processId = String(item.processId ?? '')
  if (!/^[1-9]\d*$/.test(processId)) throw new Error('工序在制订单缺少有效工序编号')
  if (!item.sourceApplyLogId || !item.scheduleOrderIds?.length) throw new Error("来源统计范围不完整，请刷新工作台")
  router.push({ name: 'MesProScheduleOrder', query: {
    currentProcessId: processId, currentProcessName: item.processName || undefined, source: 'scheduler-workbench',
    sourceApplyLogId: String(item.sourceApplyLogId), sourceRouteId: String(item.routeId),
    sourceRouteVersionId: String(item.routeVersionId), sourceRouteProcessId: String(item.routeProcessId),
    sourceScheduleOrderIds: item.scheduleOrderIds.map(String)
  } })
}

const hasProcessWipSettingOverride = <K extends keyof MesProScheduleOrderProcessWipVO>(
  overrides: Partial<MesProScheduleOrderProcessWipVO>,
  key: K
) => Object.prototype.hasOwnProperty.call(overrides, key)

const buildProcessWipSettingsPayload = (
  row: MesProScheduleOrderProcessWipVO,
  overrides: Partial<MesProScheduleOrderProcessWipVO>
) => {
  const payload = {
    routeVersionId: row.routeVersionId,
    routeProcessId: row.routeProcessId,
    reason: '排产员工作台工序在制列表维护'
  } as MesProScheduleOrderProcessWipSettingsReqVO
  if (hasProcessWipSettingOverride(overrides, 'nightShiftEnabled')) {
    payload.nightShiftEnabled = Boolean(overrides.nightShiftEnabled)
  }
  if (hasProcessWipSettingOverride(overrides, 'plannedStartDate')) {
    payload.plannedStartDate = overrides.plannedStartDate || undefined
  }
  if (overrides.shiftCapacityTotal !== undefined) {
    payload.shiftCapacityTotal = overrides.shiftCapacityTotal
  }
  return payload
}

const saveProcessWipSettings = async (
  row: MesProScheduleOrderProcessWipVO,
  overrides: Partial<MesProScheduleOrderProcessWipVO>
) => {
  processWipSettingsSavingId.value = getProcessWipRowKey(row)
  try {
    await MesProScheduleOrderApi.saveProcessWipSettings(
      buildProcessWipSettingsPayload(row, overrides)
    )
    await loadProcessWipStatistics()
    if (overrides.shiftCapacityTotal !== undefined) {
      const saved = processWipStatistics.value.find((item) => getProcessWipRowKey(item) === getProcessWipRowKey(row))
      if (!saved || Number(saved.shiftCapacityTotal) !== overrides.shiftCapacityTotal) {
        throw new Error('保存后的班次产能与输入不一致，请核对当前排产范围；本次修改未确认保存')
      }
    }
    ElMessage.success(overrides.shiftCapacityTotal !== undefined
      ? `班次产能已保存为 ${overrides.shiftCapacityTotal}（最小值 1）`
      : '工序在制设置已保存')
  } catch (error) {
    ElMessage.error(resolveSchedulerWorkbenchErrorMessage(error, '工序设置未确认保存，请刷新核对后重试'))
    throw error
  } finally {
    processWipSettingsSavingId.value = undefined
  }
}

const handleProcessWipNightShiftChange = async (
  row: MesProScheduleOrderProcessWipVO,
  nightShiftEnabled: boolean
) => {
  await saveProcessWipSettings(row, { nightShiftEnabled })
}

const handleProcessWipPlannedStartDateChange = async (
  row: MesProScheduleOrderProcessWipVO,
  plannedStartDate: string | undefined
) => {
  if (!plannedStartDate) {
    ElMessage.warning('当前不支持撤销已保存的开排日期，原日期保持不变；本次未保存')
    await loadProcessWipStatistics()
    return
  }
  await saveProcessWipSettings(row, { plannedStartDate })
}

const handleProcessWipShiftCapacityChange = async (
  row: MesProScheduleOrderProcessWipVO,
  shiftCapacityTotal: number | undefined
) => {
  if (!Number.isFinite(Number(shiftCapacityTotal)) || Number(shiftCapacityTotal) <= 0) {
    processWipShiftCapacityDrafts[getProcessWipRowKey(row)] = row.shiftCapacityTotal
    ElMessage.error('班次产能必须大于 0')
    return
  }
  await saveProcessWipSettings(row, { shiftCapacityTotal: Number(shiftCapacityTotal) })
}

const routeActiveProductsText = (item: SchedulerWorkbenchRouteActiveOrderVO) => {
  const products = item.products || []
  if (products.length === 0) {
    return '未关联产品'
  }
  return products
    .map((product) => {
      const name = product.productName || product.productCode || '未命名产品'
      return `${name} ${product.wipOrderCount || 0} 单`
    })
    .join('；')
}

const formatNumber = (value?: number) => {
  if (value === undefined || value === null) {
    return '0'
  }
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

const formatIntegerNumber = (value?: number) => {
  if (value === undefined || value === null) {
    return '0'
  }
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
}

const formatProcessWipShiftCapacity = (value?: number) => {
  if (value === undefined || value === null) {
    return '0'
  }
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
}

const formatEstimatedTime = (value?: string | number | Date) => {
  return formatDateTimeValue(value, '尚无完整工序计划')
}

const formatExplanationNumber = (value?: number) => {
  if (value === undefined || value === null) {
    return '—'
  }
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

const formatExplanationDateTime = (value?: string | number | Date) => {
  return formatDateTimeValue(value, '—')
}

const formatExplanationDuration = (minutes?: number) => {
  if (minutes === undefined || minutes === null) {
    return '—'
  }
  if (minutes < 60) {
    return `${minutes} 分钟`
  }
  const hours = Math.floor(minutes / 60)
  const remainingMinutes = minutes % 60
  return remainingMinutes ? `${hours} 小时 ${remainingMinutes} 分` : `${hours} 小时`
}

const formatReplanTrigger = (triggerSource?: string) =>
  triggerSource === 'NIGHTLY' ? '夜间自动重排' : '人工重排'

const formatCapacityMode = (capacityMode?: string) =>
  capacityMode === 'ACTUAL' ? '实际产能' : '计划产能'

const formatProtectionReason = (reason?: string) => {
  const textMap: Record<string, string> = {
    FEEDBACK: '已报工',
    IN_PROGRESS: '生产中',
    FINISHED: '已完成',
    LOCKED: '已锁定',
    MANUAL: '人工安排'
  }
  return reason ? textMap[reason] || reason : '—'
}

const loadLatestReplanExplanation = async () => {
  if (replanExplanationRequest) {
    return replanExplanationRequest
  }
  replanExplanationRequest = (async () => {
    replanExplanationLoading.value = true
    replanExplanationError.value = ''
    replanExplanation.value = null
    try {
      replanExplanation.value = await ProTaskAutoScheduleApi.getLatestReplanExplanation()
    } catch (error) {
      replanExplanationError.value =
        error instanceof Error && error.message ? error.message : '请检查网络或联系管理员。'
    } finally {
      replanExplanationLoading.value = false
      replanExplanationRequest = null
    }
  })()
  return replanExplanationRequest
}

watch(activeWipTab, (tab) => {
  if (tab === 'algorithm-guide') {
    void loadLatestReplanExplanation()
  }
})

const handleReplanExplanationWindowFocus = () => {
  if (activeWipTab.value === 'algorithm-guide') {
    void loadLatestReplanExplanation()
  }
}

const loadSchedulerWorkbenchSecondaryData = async (requestSerial: number) => {
  try {
    await loadProcessWipStatistics(requestSerial)
  } catch (error) {
    if (isStaleSchedulerWorkbenchRequest(requestSerial)) return
    processWipErrorMessage.value = resolveSchedulerWorkbenchErrorMessage(
      error,
      '请检查工序、路线和排产工单数据。'
    )
  }
}

const reloadWorkbench = async () => {
  const requestSerial = ++schedulerWorkbenchRequestSerial
  try {
    await loadSummary(requestSerial)
    if (isStaleSchedulerWorkbenchRequest(requestSerial)) return
    await loadSchedulerWorkbenchSecondaryData(requestSerial)
  } catch {
    if (!isStaleSchedulerWorkbenchRequest(requestSerial)) processWipStatistics.value = []
  }
}

// KeepAlive 首次挂载由 onMounted 加载，之后每次切回重新读取正式批次。
let workbenchWasDeactivated = false
onDeactivated(() => { workbenchWasDeactivated = true })
onActivated(async () => {
  if (!workbenchWasDeactivated) return
  workbenchWasDeactivated = false
  await reloadWorkbench()
  if (activeWipTab.value === 'algorithm-guide') await loadLatestReplanExplanation()
})

onMounted(async () => {
  window.addEventListener('focus', handleReplanExplanationWindowFocus)
  await reloadWorkbench()
})

onBeforeUnmount(() => {
  schedulerWorkbenchRequestSerial += 1
  window.removeEventListener('focus', handleReplanExplanationWindowFocus)
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'products',
    label: '关联产品',
    type: 'text',
    getValue: (row) => [routeActiveProductsText(row)].join(' ')
  }
])

const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'quantity',
    label: '数量',
    type: 'text',
    getValue: (row) => [formatExplanationNumber(row.quantity)].join(' ')
  }
])

const listColumnFilterDefinitions2 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'processes',
    label: '工序数',
    type: 'text',
    getValue: (row) => [row.processes?.length || 0].join(' ')
  },
  {
    key: 'processes',
    label: '工序顺序',
    type: 'text',
    getValue: (row) =>
      [(row.processes || []).map((process) => process.processName).join(' → ') || '—'].join(' ')
  }
])

const listColumnFilterDefinitions3 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'result',
    label: '结果',
    type: 'text',
    getValue: (row) => (row.bottleneck ? '瓶颈' : '正常')
  },
  {
    key: 'scheduledQuantity',
    label: '数量',
    type: 'text',
    getValue: (row) => [formatExplanationNumber(row.scheduledQuantity)].join(' ')
  },
  {
    key: 'shiftNames',
    label: '班次',
    type: 'text',
    getValue: (row) => [(row.shiftNames || []).join('、') || '—'].join(' ')
  },
  {
    key: 'workstationNames',
    label: '工作站',
    type: 'text',
    getValue: (row) => [(row.workstationNames || []).join('、') || '—'].join(' ')
  },
  {
    key: 'currentWorkerCount',
    label: '人员',
    type: 'text',
    getValue: (row) => [row.currentWorkerCount || 0, row.configuredWorkerCount || 0].join(' ')
  },
  {
    key: 'effectiveHourlyCapacity',
    label: '班次产能',
    type: 'text',
    getValue: (row) => [formatExplanationNumber(row.effectiveHourlyCapacity)].join(' ')
  },
  {
    key: 'plannedDurationMinutes',
    label: '预计时长',
    type: 'text',
    getValue: (row) => [formatExplanationDuration(row.plannedDurationMinutes)].join(' ')
  }
])

const listColumnFilterDefinitions4 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'protectionReason',
    label: '保护原因',
    type: 'text',
    getValue: (row) => [formatProtectionReason(row.protectionReason)].join(' ')
  }
])

const listColumnFilterDefinitions5 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'requiredQty',
    label: '需要数量',
    type: 'text',
    getValue: (row) => [formatExplanationNumber(row.requiredQty)].join(' ')
  },
  {
    key: 'availableQty',
    label: '可用数量',
    type: 'text',
    getValue: (row) => [formatExplanationNumber(row.availableQty)].join(' ')
  },
  {
    key: 'shortageQty',
    label: '缺少数量',
    type: 'text',
    getValue: (row) => [formatExplanationNumber(row.shortageQty)].join(' ')
  }
])

const listColumnFilterDefinitions7 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'severity',
    label: '级别',
    type: 'text',
    getValue: (row) => [row.severity === 'BLOCKING' ? '阻断' : '提醒'].join(' ')
  }
])

const wipListColumnFilters: ListColumnFilterDefinition[] = [
  {
    key: 'routeCode',
    label: '工艺路线编码',
    type: 'text',
    getValue: (row) => [row.routeCode || '无路线编码'].join(' ')
  },
  {
    key: 'routeName',
    label: '工艺路线名称',
    type: 'text',
    getValue: (row) => [row.routeName || row.routeCode || '未命名工艺路线'].join(' ')
  },
  {
    key: 'processCode',
    label: '工序编号',
    type: 'text',
    getValue: (row) => [row.processCode || '无工序编码'].join(' ')
  },
  {
    key: 'processName',
    label: '工序名称',
    type: 'text',
    getValue: (row) => [row.processName || row.processCode || '未命名工序'].join(' ')
  },
  {
    key: 'wipOrderCount',
    label: '在制单数',
    type: 'text',
    getValue: (row) => [formatIntegerNumber(row.wipOrderCount)].join(' ')
  },
  {
    key: 'shiftCapacityTotal',
    label: '班次产能',
    type: 'text',
    getValue: (row) => [row.resourceStatusReason || '资源缺失'].join(' ')
  },
  {
    key: 'shiftStatus',
    label: '班次状态',
    type: 'text',
    getValue: (row) => [getProcessWipShiftStatusText(row)].join(' ')
  },
  {
    key: 'unfinishedDemandQuantity',
    label: '未完需求',
    type: 'text',
    getValue: (row) => [formatNumber(row.unfinishedDemandQuantity)].join(' ')
  },
  {
    key: 'todayFeedbackQuantity',
    label: '今日报工',
    type: 'text',
    getValue: (row) => [formatNumber(row.todayFeedbackQuantity)].join(' ')
  }
]
</script>

<style scoped>
.scheduler-workbench {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.scheduler-workbench__panel {
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  background: var(--el-bg-color);
  padding: 16px;
}

.scheduler-workbench__panel-head small {
  color: #4b5563;
  font-size: 12px;
  font-weight: 400;
}

.scheduler-workbench__settings-dialog {
  max-height: 70vh;
  overflow-y: auto;
  padding: 4px 12px 8px 4px;
}

.scheduler-workbench__settings-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 20px 24px;
}

.scheduler-workbench__settings-block {
  min-width: 0;
}

.scheduler-workbench__settings-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.scheduler-workbench__policy-form {
  display: grid;
  grid-column: 1 / -1;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px 24px;
}


.scheduler-workbench__settings-grid .scheduler-workbench__settings-section-title {
  margin-bottom: 16px;
}

.scheduler-workbench__settings-section-title {
  grid-column: 1 / -1;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
}

.scheduler-workbench__settings-dialog :deep(.el-form-item) {
  min-width: 0;
  margin-bottom: 0;
}

.scheduler-workbench__settings-dialog :deep(.el-form-item__label) {
  height: auto;
  padding: 0;
  margin-bottom: 8px;
  line-height: 20px;
  color: var(--el-text-color-regular);
}

.scheduler-workbench__settings-dialog :deep(.el-form-item__content) {
  min-width: 0;
  margin-left: 0 !important;
}

.scheduler-workbench__settings-dialog :deep(.el-input-number),
.scheduler-workbench__settings-dialog :deep(.el-select),
.scheduler-workbench__settings-control {
  width: 100%;
}

.scheduler-workbench__input-with-unit {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 8px;
}

.scheduler-workbench__shift-unit {
  flex-shrink: 0;
  color: var(--el-text-color-secondary);
}

.scheduler-workbench__offset-field {
  display: flex;
  flex-direction: column;
  width: 100%;
  min-width: 0;
  align-items: flex-start;
  gap: 8px;
}

.scheduler-workbench__offset-field :deep(.el-input-number) {
  width: 120px;
  flex-shrink: 0;
}

.scheduler-workbench__offset-field span {
  max-width: 100%;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  white-space: normal;
  overflow-wrap: anywhere;
}

.scheduler-workbench__settings-footer {
  display: flex;
  justify-content: flex-end;
}

.scheduler-workbench__side-panels {
  display: grid;
  grid-template-columns: minmax(320px, 0.95fr) minmax(420px, 1.35fr);
  gap: 12px;
  align-items: start;
}

.scheduler-workbench__side-panels > .scheduler-workbench__panel {
  height: 100%;
}

.scheduler-workbench__wip-tabs-panel {
  grid-column: 1 / -1;
}

.scheduler-workbench__wip-tabs :deep(.el-tabs__header) {
  margin-bottom: 10px;
  border-bottom: 1px solid #dbe3ef;
}

.scheduler-workbench__wip-tabs :deep(.el-tabs__nav-wrap::after) {
  height: 0;
}

.scheduler-workbench__wip-tabs :deep(.el-tabs__item) {
  height: 36px;
  color: #4b5563;
  font-size: 14px;
  font-weight: 600;
}

.scheduler-workbench__wip-tabs :deep(.el-tabs__item.is-active) {
  color: #1677ff;
}

.scheduler-workbench__tab-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  color: #263247;
  font-size: 14px;
  font-weight: 600;
}

.scheduler-workbench__tab-head small {
  color: #4b5563;
  font-size: 12px;
  font-weight: 400;
}

.scheduler-workbench__process-wip-table {
  width: 100%;
  font-size: 0.9rem;
}

.scheduler-workbench__process-wip-table :deep(.el-table__inner-wrapper),
.scheduler-workbench__process-wip-table :deep(.el-table__header-wrapper),
.scheduler-workbench__process-wip-table :deep(.el-table__body-wrapper),
.scheduler-workbench__process-wip-table :deep(.el-table__header),
.scheduler-workbench__process-wip-table :deep(.el-table__body) {
  width: 100% !important;
}

.scheduler-workbench__process-wip-table :deep(.el-table__header th) {
  height: 46px;
  background: #f7f9fc;
  color: #263247;
  font-weight: 600;
}

.scheduler-workbench__process-wip-table :deep(.el-table__row) {
  height: 52px;
  cursor: pointer;
}

.scheduler-workbench__process-wip-table :deep(.el-table__cell) {
  padding: 7px 10px;
  border-bottom-color: #edf1f6;
}

.scheduler-workbench__process-wip-table :deep(.cell) {
  font-variant-numeric: tabular-nums;
}

.scheduler-workbench__shift-capacity {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  width: 100%;
}

.scheduler-workbench__shift-capacity-input {
  width: 76px;
}

.scheduler-workbench__shift-capacity .scheduler-workbench__inline-control {
  flex-direction: column;
}

.scheduler-workbench__shift-capacity small {
  white-space: normal;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}

.scheduler-workbench__shift-capacity-input :deep(.el-input__inner) {
  text-align: right;
}

.scheduler-workbench__shift-capacity-multiplier {
  font-weight: 600;
}

.scheduler-workbench__resource-status {
  max-width: 96px;
}

.scheduler-workbench__resource-status :deep(.el-tag__content) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scheduler-workbench__inline-control {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 100%;
}

.scheduler-workbench__process-wip-date {
  width: 132px;
}

.scheduler-workbench__table-link {
  color: #1677ff;
  font-weight: 600;
}

.scheduler-workbench__route-active-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.scheduler-workbench__route-active-item {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
  padding: 10px 12px;
}

.scheduler-workbench__route-active-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 4px 12px;
  align-items: center;
}

.scheduler-workbench__route-active-name {
  overflow: hidden;
  color: #263247;
  font-size: 14px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scheduler-workbench__route-active-main strong {
  color: #1677ff;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  text-align: right;
  white-space: nowrap;
}

.scheduler-workbench__route-active-main small,
.scheduler-workbench__route-active-products {
  grid-column: 1 / -1;
  overflow: hidden;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scheduler-workbench__algorithm-guide {
  display: grid;
  gap: 12px;
  min-height: 180px;
}

.scheduler-workbench__algorithm-intro {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #f7f9fc;
  padding: 10px 12px;
}

.scheduler-workbench__algorithm-intro > div:first-child,
.scheduler-workbench__algorithm-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.scheduler-workbench__algorithm-intro strong {
  color: #263247;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
}

.scheduler-workbench__algorithm-intro span,
.scheduler-workbench__algorithm-meta {
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.scheduler-workbench__algorithm-meta {
  flex-wrap: wrap;
  justify-content: flex-end;
}

.scheduler-workbench__algorithm-section {
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #ffffff;
  padding: 12px;
}

.scheduler-workbench__algorithm-step-no {
  display: inline-flex;
  min-width: 24px;
  height: 24px;
  align-items: center;
  justify-content: center;
  border-radius: 6px;
  background: #1677ff;
  color: #ffffff;
  font-size: 13px;
  font-weight: 600;
  line-height: 1;
  padding: 0 6px;
}

.scheduler-workbench__algorithm-section-head {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 10px;
}

.scheduler-workbench__algorithm-section-head > div {
  display: grid;
  gap: 2px;
}

.scheduler-workbench__algorithm-section-head strong {
  color: #263247;
  font-size: 13px;
  font-weight: 600;
  line-height: 18px;
}

.scheduler-workbench__algorithm-section-head small {
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.scheduler-workbench__algorithm-metrics,
.scheduler-workbench__algorithm-result {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(120px, 1fr));
  gap: 8px;
}

.scheduler-workbench__algorithm-metrics > div,
.scheduler-workbench__algorithm-result > div {
  display: grid;
  gap: 4px;
  min-width: 0;
  border: 1px solid #edf1f6;
  border-radius: 6px;
  background: #fafcff;
  padding: 8px 10px;
}

.scheduler-workbench__algorithm-metrics span,
.scheduler-workbench__algorithm-result span {
  color: #4b5563;
  font-size: 12px;
}

.scheduler-workbench__algorithm-metrics strong,
.scheduler-workbench__algorithm-result strong {
  color: #263247;
  font-size: 16px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.scheduler-workbench__algorithm-result > div:last-child {
  grid-column: span 2;
}

.scheduler-workbench__algorithm-result > div:last-child strong {
  font-size: 13px;
}

.scheduler-workbench__algorithm-collapse {
  border-top: 0;
  border-bottom: 0;
}

.scheduler-workbench__algorithm-collapse-title {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.scheduler-workbench__algorithm-collapse-title span {
  overflow: hidden;
  color: #4b5563;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scheduler-workbench__algorithm-issues {
  margin-top: 10px;
}

.is-danger {
  color: #c00000 !important;
}

.is-warning {
  color: #d97706 !important;
}

.scheduler-workbench__panel {
  min-width: 0;
}

.scheduler-workbench__panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  color: #263247;
  font-size: 14px;
  font-weight: 600;
}

@media (max-width: 1024px) {
  .scheduler-workbench__policy-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .scheduler-workbench__settings-grid,
  .scheduler-workbench__settings-row,
  .scheduler-workbench__policy-form {
    grid-template-columns: 1fr;
  }


  .scheduler-workbench__side-panels {
    grid-template-columns: 1fr;
  }

  .scheduler-workbench__shift-form {
    grid-template-columns: 1fr;
  }

  .scheduler-workbench__algorithm-intro,
  .scheduler-workbench__algorithm-meta {
    grid-template-columns: 1fr;
  }

  .scheduler-workbench__algorithm-intro {
    align-items: flex-start;
    flex-direction: column;
  }

  .scheduler-workbench__algorithm-intro span {
    text-align: left;
  }

  .scheduler-workbench__algorithm-intro > div:first-child,
  .scheduler-workbench__algorithm-meta,
  .scheduler-workbench__algorithm-collapse-title {
    align-items: flex-start;
    flex-direction: column;
  }

  .scheduler-workbench__algorithm-result > div:last-child {
    grid-column: auto;
  }

}
</style>
