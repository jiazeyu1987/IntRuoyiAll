<template>
  <el-alert v-if="deviceState.selectedActiveOrder?.reworkReviewId" type="info" :closable="false" data-frontline-rework-context>
    不合格评审已结束，当前订单进入返工阶段。
    {{ isPqcMode ? '请按当前检验任务完成复检并正式提交。' : '请按当前生产工序完成返工并正式提交。' }}
    返工和复检仍需完成，原生产和检验记录已保留。
    <el-button v-hasPermi="['mes:pro-edhr-nonconformance-review:query']" link type="primary"
      @click="router.push({ path: '/mes/pro/feedback/edhr-nonconformance-review', query: { reviewId: String(deviceState.selectedActiveOrder.reworkReviewId) } })">查看不合格评审</el-button>
  </el-alert>
  <el-alert v-if="quantityDraftId && !isPqcMode" type="warning" :closable="false" :title="quantityDraftMessage" data-production-quantity-blocked />
  <section
    ref="frontlinePanelRef"
    class="frontline-operator-panel"
    data-pqc-fullscreen-root
    :class="{
      'is-pqc-fullscreen': isPqcFullscreen,
      'is-pqc-mode': isPqcMode,
      'is-production-mode': !isPqcMode,
      'is-production-fullscreen': isProductionFullscreen
    }"
  >
    <div
      class="frontline-production-viewport"
      :style="productionKeyboardPanelStyle"
      v-loading="activeOrderSelectionLoading"
      element-loading-text="正在加载订单和表格数据"
      :aria-busy="activeOrderSelectionLoading"
    >
    <FrontlineReturnCorrectionPanel v-if="!isPqcMode" ref="returnCorrectionPanel" :mode="props.mode"
      :context="returnCorrectionHeaderContext"
      :resolve-progress="resolveReturnedMaterialProgress"
      @corrected="handleOwnReturnCorrected"
      :key="currentOwnReturn?.returnTaskId"
    />
    <p v-if="hasReturnNotification" role="status" data-own-return-only-entry>
      当前通知仅用于原退回任务更正，请在本人退回更正面板核对原记录。
    </p>
    <div
      v-if="isPqcMode && !hasReturnNotification"
      class="frontline-pqc-stage"
      data-frontline-pqc-stage
      :inert="pqcSamplingPreviewPending || undefined"
      :aria-busy="isPqcInteractionPending"
    >
    <div
      class="frontline-operator-screen is-pqc"
      data-frontline-pqc-operator
    >
      <div
        class="frontline-pqc-workspace"
        :inert="isPqcWorkspaceLocked || undefined"
        :aria-busy="isPqcInteractionPending"
      >
      <header class="frontline-pqc-page-toolbar" data-pqc-page-toolbar>
        <el-form inline class="frontline-pqc-context-form">
          <el-form-item label="生产订单">
            <el-button type="primary" plain data-pqc-order-summary-card :class="{ 'with-production-notice': pqcProductionNotice }" :disabled="isPqcNavigationUnavailable"
              @click="openPicker('order')">
              <span>
                <span data-pqc-order-code>{{ productionOrderLabel }}</span>
                <template v-if="selectedActiveOrder"> / <span data-pqc-batch-code>{{ activeOrderBatchCodeLabel }}</span></template>
                <small v-if="pqcProductionNotice" class="pqc-production-notice">{{ pqcProductionNotice }}</small>
              </span>
            </el-button>
          </el-form-item>
          <el-form-item label="生产数量">
            <span data-pqc-production-order-quantity>{{ selectedProductionOrderQuantityLabel ? `${selectedProductionOrderQuantityLabel} 支` : '—' }}</span>
          </el-form-item>
          <template v-if="selectedActiveOrder">
            <el-form-item label="项目代码">
              <span class="pqc-order-value" data-pqc-project-code :title="selectedActiveOrder.dccProjectCode ?? undefined">
                {{ selectedActiveOrder.dccProjectCode === undefined ? '未返回' : selectedActiveOrder.dccProjectCode ?? '未绑定' }}
              </span>
            </el-form-item>
            <el-form-item v-if="selectedActiveOrder.productSpecification?.trim()" label="型号规格">
              <span class="pqc-order-value" data-pqc-product-specification :title="selectedActiveOrder.productSpecification.trim()">
                {{ selectedActiveOrder.productSpecification.trim() }}
              </span>
            </el-form-item>
          </template>
        </el-form>
        <el-button type="primary" plain data-pqc-sampling-standard aria-haspopup="dialog"
          @click="samplingStandardDialog?.open()"
        >抽样标准</el-button>
        <div class="frontline-pqc-batch-signature-actions" data-pqc-batch-signature-actions>
          <template v-if="pqcRangeNames.length || pqcRangePreferenceError">
            <span>检验范围</span>
            <el-select v-model="selectedPqcRange" aria-label="检验范围"
              style="width: 200px" :disabled="isPqcProcessNavigationBlocked || pqcBatchSignatureValidating"
              @change="rememberPqcRangePreference">
              <el-option label="全部" :value="ALL_PQC_RANGES" />
              <el-option v-for="name in pqcRangeNames" :key="name" :label="name" :value="name" />
            </el-select>
            <span v-if="pqcRangePreferenceError" role="alert" data-pqc-range-preference-error>{{ pqcRangePreferenceError }}</span>
          </template>
          <el-button
            type="success"
            plain
            data-pqc-batch-pass
            :disabled="!hasPqcBatchPassChoices || isPqcNavigationUnavailable || payloadLoading || pqcBatchSignatureValidating || hasReturnNotification || isInitialHandoffBlocked"
            title="仅将勾选工序中待填的选择类检验结果设为合格；已填写结果保留，数值类检验项目跳过"
            @click="handlePqcBatchPass"
          >批量合格</el-button>
          <template v-if="pqcBatchSelectionMode">
            <span v-if="pqcBatchSelectedTaskIds.length" class="frontline-pqc-batch-signature-count" data-pqc-batch-selection-count>
              已选 {{ pqcBatchSelectedProcessCount }} 道工序，涉及 {{ pqcBatchSelectedTaskIds.length }} 个检验任务
            </span>
            <el-button
              type="primary"
              data-pqc-batch-signature-submit
              :disabled="!pqcBatchSelectedTaskIds.length || isPqcNavigationUnavailable || pqcSubmitResultUncertain || payloadLoading || pqcBatchSignatureValidating || hasReturnNotification || isInitialHandoffBlocked"
              :loading="pqcBatchSignatureValidating"
              @click="handlePqcBatchSignatureAction(pqcBatchSelectedTaskIds)"
            >签名所选（{{ pqcBatchSelectedProcessCount }}）</el-button>
            <el-button
              data-pqc-batch-signature-cancel
              :disabled="payloadLoading || pqcBatchSignatureValidating"
              @click="cancelPqcBatchSelection"
            >取消</el-button>
          </template>
          <el-button
            v-else
            type="primary"
            plain
            data-pqc-batch-signature-start
            :disabled="!hasPqcBatchSelectableRows || isPqcNavigationUnavailable || pqcSubmitResultUncertain || payloadLoading || hasReturnNotification || isInitialHandoffBlocked"
            @click="startPqcBatchSelection"
          >批量签名</el-button>
          <el-button
            type="primary"
            plain
            circle
            data-pqc-page-refresh
            :disabled="payloadLoading || pqcBatchSignatureValidating"
            title="刷新检验填报页面"
            aria-label="刷新检验填报页面"
            @click="refreshCurrentPage"
          ><Icon icon="ep:refresh-right" /></el-button>
        </div>
      </header>
      <PqcDailyInspectionDialog v-if="selectedActiveOrder" :key="selectedActiveOrder.activeOrderId"
        ref="dailyInspectionDialog" :save="saveDailyInspection" />
      <FrontlinePqcSamplingDialog ref="samplingStandardDialog" :quantity="selectedActiveOrder?.quantity" />

      <div
        v-if="activePqcFactsItem"
        class="frontline-pqc-fact-dialog"
        data-pqc-facts-dialog
        role="dialog"
        aria-modal="true"
        aria-labelledby="pqc-facts-dialog-title"
        @click.self="closePqcFactsDialog"
      >
        <section class="frontline-pqc-fact-dialog__panel" data-pqc-facts-dialog-panel>
          <header class="frontline-pqc-fact-dialog__header has-regulation">
            <div>
              <el-button-group v-if="activePqcFactsPair" aria-label="查看检验方式详情">
                <el-button
                  v-for="entry in [activePqcFactsPair.first, activePqcFactsPair.patrol]"
                  :key="entry.rowKey"
                  :type="entry.rowKey === activePqcFacts?.rowKey ? 'primary' : 'default'"
                  :aria-pressed="entry.rowKey === activePqcFacts?.rowKey"
                  @click="openPqcInspectionRowFacts(entry)"
                >{{ PQC_INSPECTION_RULE_LABELS[entry.ruleKey] }}</el-button>
              </el-button-group>
              <span v-else class="frontline-pqc-fact-dialog__eyebrow">方法和标准</span>
              <h3 id="pqc-facts-dialog-title">{{ activePqcFactsItem.label }}</h3>
            </div>
            <div class="frontline-pqc-fact-dialog__regulation">
              <span>检验规程编号</span>
              <strong>{{ activePqcFacts?.regulationCode || '缺少规程编号' }}</strong>
            </div>
            <button
              type="button"
              class="frontline-pqc-fact-dialog__close"
              aria-label="关闭方法和标准弹框"
              @click="closePqcFactsDialog"
            >
              ×
            </button>
          </header>
          <div class="frontline-pqc-fact-dialog__body is-combined">
            <article class="frontline-pqc-fact-dialog__detail" data-pqc-standard-detail-text>
              <span>接收标准</span>
              <p>{{ activePqcFactsItem.standardText || '未配置接收标准说明' }}</p>
            </article>
            <article class="frontline-pqc-fact-dialog__detail" data-pqc-method-detail-text>
              <span>检验方法</span>
              <p>{{ formatPqcMethodSummary(activePqcFactsItem) }}</p>
            </article>
            <article class="frontline-pqc-fact-dialog__detail" data-pqc-sampling-plan-text>
              <span>抽样方案</span>
              <p>规程抽样方案：{{ activePqcFactsItem.samplingPlanText }}</p>
              <p v-if="activePqcFactsItem.samplingEvidence">
                批量 {{ displayDecimal(activePqcFactsItem.samplingEvidence.totalQuantity) }} 支；
                检验水平 {{ activePqcFactsItem.samplingEvidence.inspectionLevel }}；
                字码 {{ activePqcFactsItem.samplingEvidence.sampleCode ?? '不适用（1支全检）' }}；
                <template v-if="activePqcFactsItem.samplingEvidence.sampleCode">
                  AQL {{ activePqcFactsItem.samplingEvidence.aql }}，名义 {{ activePqcFactsItem.samplingEvidence.nominalSampleSize }} 支
                  → 调整 {{ activePqcFactsItem.samplingEvidence.adjustedSampleCode }}/{{ activePqcFactsItem.samplingEvidence.adjustedSampleSize }} 支；
                </template>
                <strong>本轮应检 {{ displayDecimal(activePqcFactsItem.samplingEvidence.inspectionQuantity) }} 支</strong>
                {{ activePqcFactsItem.samplingEvidence.fullInspection ? '（全检）' : '' }}
              </p>
              <p v-if="activePqcFactsItem.samplingEvidence">规程抽样方案为原始说明；本轮应检数来自当前任务的抽样计算，请按本轮应检数核对。首检、巡检标签中的进度分母不是抽样数量。</p>
            </article>
            <article class="frontline-pqc-fact-dialog__detail is-equipment" data-pqc-method-equipment-text>
              <span>检验器具及设备</span>
              <p>{{ activePqcFactsItem.inspectionTool }}</p>
            </article>
          </div>
          <footer class="frontline-pqc-fact-dialog__footer">
            <button type="button" @click="closePqcFactsDialog">关闭</button>
          </footer>
        </section>
      </div>

      <div
        v-if="activePqcResultDetail"
        class="frontline-pqc-result-detail-dialog"
        data-pqc-result-detail-dialog
        role="dialog"
        aria-modal="true"
        aria-labelledby="pqc-result-detail-title"
        @click.self="closePqcInspectionRowResultDetail"
      >
        <section class="frontline-pqc-result-detail__panel" data-pqc-result-detail-panel>
          <header class="frontline-pqc-result-detail__header">
            <div>
              <span class="frontline-pqc-result-detail__eyebrow">检验结果详情</span>
              <h3 id="pqc-result-detail-title">
                {{ activePqcResultDetail.process.qaProcessName }} / {{ activePqcResultDetail.item.itemName || activePqcResultDetail.item.label }}
              </h3>
              <p class="frontline-pqc-result-detail__context">
                {{ PQC_INSPECTION_RULE_LABELS[activePqcResultDetail.ruleKey] }}，共 {{ activePqcResultDetailSamples.length }} 支
              </p>
            </div>
            <button
              type="button"
              class="frontline-pqc-result-detail__close"
              aria-label="关闭检验结果详情"
              @click="closePqcInspectionRowResultDetail"
            >×</button>
          </header>
          <div class="frontline-pqc-result-detail__samples" data-pqc-result-detail-samples>
            <FrontlinePqcSampleResults v-if="!activePqcResultDetailEditable"
              :values="activePqcResultDetailSamples.map(sample => sample.value)"
              :choice="activePqcResultDetail.item.type === 'choice'" :unit="activePqcResultDetail.item.unit"
              :lower-limit="activePqcResultDetail.item.standardLowerLimit" :upper-limit="activePqcResultDetail.item.standardUpperLimit" />
            <div v-else class="frontline-pqc-result-detail__grid" role="list" aria-label="逐支检验结果" data-pqc-result-detail-table>
              <div
                v-for="sample in activePqcResultDetailSamples"
                :key="sample.sampleNo"
                class="frontline-pqc-result-detail__sample"
                role="listitem"
              >
                <span class="frontline-pqc-result-detail__sample-label">第 {{ sample.sampleNo }} 支</span>
                <el-switch
                  v-if="activePqcResultDetailEditable && activePqcResultDetail.item.type === 'choice'"
                  inline-prompt
                  active-text="合格"
                  inactive-text="不合格"
                  :model-value="sample.value !== '不合格'"
                  data-pqc-result-detail-input
                  :aria-label="'第 ' + sample.sampleNo + ' 支检验结果'"
                  @update:model-value="updatePqcResultDetailChoice(sample.sampleNo, $event)"
                />
                <input
                  v-else-if="activePqcResultDetailEditable && activePqcResultDetail.item.type === 'number'"
                  class="frontline-pqc-table-input frontline-pqc-result-detail__input"
                  type="number"
                  :step="activePqcResultDetail.item.step"
                  v-decimal-display
                  :value="sample.value"
                  data-pqc-result-detail-input
                  :aria-label="'第 ' + sample.sampleNo + ' 支测量值'"
                  @input="updatePqcResultDetailSample(sample.sampleNo, $event)"
                />
                <el-tag
                  v-else-if="activePqcResultDetail.item.type === 'choice'"
                  :type="sample.value === '合格' ? 'success' : sample.value === '不合格' ? 'danger' : 'info'"
                  :data-pqc-result-detail-value="sample.value || '待判定'"
                >{{ sample.value || '待判定' }}</el-tag>
                <strong v-else :data-pqc-result-detail-value="sample.value || '待判定'">
                  {{ displayDecimal(sample.value) || '待判定' }}<template v-if="sample.value"> {{ activePqcResultDetail.item.unit }}</template>
                </strong>
              </div>
              <p v-if="!activePqcResultDetailSamples.length" class="frontline-pqc-result-detail__empty">
                当前没有检验数量或结果记录。
              </p>
            </div>
          </div>
          <div
            v-if="activePqcResultDetailEditable && activePqcResultDetail.item.type === 'choice' && activePqcResultDetailSamples.length"
            class="frontline-pqc-result-detail__bulk-actions"
            data-pqc-result-detail-bulk-actions
          >
            <el-button size="small" type="success" plain @click="setAllPqcResultDetailChoices('合格')">全部合格</el-button>
            <el-button size="small" type="danger" plain @click="setAllPqcResultDetailChoices('不合格')">全部不合格</el-button>
          </div>
          <footer class="frontline-pqc-result-detail__footer">
            <template v-if="activePqcResultDetailEditable">
              <el-button size="small" @click="closePqcInspectionRowResultDetail">取消</el-button>
              <el-button size="small" type="primary" data-pqc-result-detail-save @click="savePqcInspectionRowResultDetail">保存</el-button>
            </template>
            <el-button v-else size="small" @click="closePqcInspectionRowResultDetail">关闭</el-button>
          </footer>
        </section>
      </div>

      <main class="frontline-operator-main is-pqc frontline-pqc-admin-layout">

        <section
          class="frontline-work-panel frontline-pqc-entry-panel"
          data-frontline-pqc-inspection-content
          data-pqc-inspection-tabs
        >
          <el-alert
            v-if="activePqcTaskOption?.returnedSubmission"
            title="检验记录已退回"
            type="warning"
            show-icon
            :closable="false"
            data-pqc-return-warning
          >
            退回原因：{{ activePqcTaskOption.returnedSubmission.row.rejectionReason }}；请修改后重新提交。
          </el-alert>
          <el-alert
            v-if="frontlineErrorMessage"
            :title="frontlineErrorMessage"
            type="error"
            show-icon
            closable
            data-frontline-error-slot
            @close="clearFrontlineError"
          />
          <el-alert
            v-if="pqcPostSubmitSyncError"
            :title="pqcPostSubmitSyncError"
            type="warning"
            show-icon
            :closable="false"
            data-pqc-background-sync-error
          />

          <el-table
            ref="pqcInspectionTableRef"
            @row-click="rememberInspectionPosition"
            v-if="pqcRouteInspectionRows.length && !pqcRangePreferenceError"
            :data="pqcRouteInspectionRows"
            border
            stripe
            row-key="rowKey"
            :span-method="pqcInspectionCellSpanMethod"
            data-pqc-inspection-item-table
            aria-label="工艺路线全部工序检验项目"
            @selection-change="handlePqcBatchSelectionChange"
          >
            <el-table-column
              type="selection"
              width="52"
              :selectable="isPqcBatchRowSelectable"
              data-pqc-batch-row-selection
            />
            <el-table-column type="index" label="序号" width="60" align="center" />
            <el-table-column label="工序" column-key="pqc-process" min-width="140">
              <template #default="{ row }">
                <div
                  class="frontline-pqc-process-item-cell"
                  :data-inspection-position="inspectionPosition(row)"
                  :data-inspection-day="inspectionPosition(row) + ':' + row.inspectionDay"
                >
                  <strong>{{ row.process.qaProcessSort }}. {{ row.process.qaProcessName }}</strong>
                  <small v-if="row.inspectionDay === 'FINAL'">整单末检</small>
                  <template v-if="row.dailySource">
                    <small v-if="row.inspectionDay">
                      {{ row.inspectionDay }}<br />
                      <template v-if="row.dailySource.taskStatus !== 'PENDING' || row.dailySource.returnedSubmission">{{ row.dailySource.dailyProductionQuantity }} 支</template>
                      <template v-else-if="row.dailySource.reportedDailyQuantity != null">{{ row.dailySource.reportedDailyQuantity }} 支</template>
                      <template v-else>{{ row.process.productionProblem || '暂无有效报工' }}</template>
                    </small>
                    <div v-if="!isPqcSpecificTaskEntry && !row.outsideBatchRange">
                      <el-button
                        link type="primary" size="small"
                        :disabled="isPqcProcessNavigationBlocked || pqcBatchSelectionMode || hasReturnNotification"
                        @click.stop="dailyInspectionDialog?.open(row.process, row.dailySource, true)"
                      >＋增加一天</el-button>
                      <el-button
                        v-if="canEditInspectionDay(row)"
                        link type="primary" size="small"
                        :disabled="isPqcProcessNavigationBlocked || pqcBatchSelectionMode || hasReturnNotification"
                        @click.stop="dailyInspectionDialog?.open(row.process, row.dailySource, false)"
                      >{{ row.inspectionDay ? '修改日期' : '选日期' }}</el-button>
                    </div>
                  </template>
                  <div v-if="row.process.batchRangeName">
                    <el-tag size="small" :type="row.outsideBatchRange ? 'info' : 'primary'">{{ row.process.batchRangeName }}</el-tag>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="检验项目" column-key="pqc-item" min-width="144">
              <template #default="{ row }">
                <strong>{{ row.item.itemName || row.item.label }}</strong>
              </template>
            </el-table-column>
            <el-table-column label="检验方法 / 标准" column-key="pqc-method" min-width="180">
              <template #default="{ row }">
                <button
                  type="button"
                  class="frontline-pqc-method-cell"
                  data-pqc-method-single-line
                  data-pqc-facts-button
                  :disabled="!row.taskOption || isPqcNavigationUnavailable"
                  @click="openPqcInspectionRowFacts(row)"
                >
                  <span>{{ formatPqcMethodSummary(row.item) }}；{{ row.item.standardText || '未配置接收标准说明' }}</span>
                </button>
              </template>
            </el-table-column>
            <el-table-column label="检验方式" width="100" align="center">
              <template #default="{ row }">
                <div class="frontline-pqc-process-item-cell frontline-pqc-inspection-mode-cell">
                  <span>{{ PQC_INSPECTION_RULE_LABELS[row.ruleKey] }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="检验数量（支）" width="125" align="center">
              <template #default="{ row }">
                <div
                  class="frontline-pqc-quantity-cell"
                  :class="{ 'frontline-pqc-validation-cell--missing': isPqcValidationCellMissing(row, 'quantity') }"
                  :data-pqc-validation-cell="getPqcValidationCellKey(row, 'quantity')"
                >
                  <template v-if="row.ruleKey === 'FIRST' || !row.taskOption || ['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(row.taskOption.taskStatus)">
                    {{ getPqcInspectionRowQuantity(row) }}
                  </template>
                  <input
                    v-else
                    class="frontline-pqc-table-input frontline-pqc-quantity-input"
                    type="number"
                    min="1"
                    step="1"
                    :value="pqcPatrolQuantityInputs.get(getPqcInspectionRowQuantityKey(row)) ?? getPqcInspectionRowQuantity(row)"
                    :disabled="(row.ruleKey === 'PATROL' ? isPqcPatrolQuantitySaving(row) : !isPqcActiveInspectionRow(row) || pqcSelectedTaskReadonly) || pqcSubmitResultUncertain"
                    :aria-busy="row.ruleKey === 'PATROL' && isPqcPatrolQuantitySaving(row)"
                    :title="row.ruleKey === 'PATROL' ? (isPqcPatrolQuantitySaving(row) ? '巡检数量保存中' : '修改后自动保存') : undefined"
                    :aria-label="PQC_INSPECTION_RULE_LABELS[row.ruleKey] + '检验数量'"
                    data-pqc-row-inspection-quantity
                    :aria-invalid="pqcEmptyInspectionQuantities.has(getPqcInspectionRowQuantityKey(row))"
                    @input="trackPqcPatrolQuantityInput(row, $event)"
                    @change="updatePqcRouteRowInspectionQuantity(row, $event)"
                    @blur="finishPqcPatrolQuantityInput(row)"
                  />
                  <small
                    v-if="row.ruleKey === 'PATROL' && row.taskOption?.taskStatus === 'PENDING'"
                    class="frontline-pqc-minimum"
                    :class="{ 'is-invalid': pqcEmptyInspectionQuantities.has(getPqcInspectionRowQuantityKey(row)) }"
                  >
                    {{ pqcEmptyInspectionQuantities.has(getPqcInspectionRowQuantityKey(row)) ? '请重填，' : '' }}最少检验 {{ getPqcPlannedQuantityForItem(row.taskOption, row.item.key) }} 支
                  </small>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="损耗数量（支）" width="125" align="center">
              <template #default="{ row }">
                <input
                  v-if="row.taskOption?.taskStatus === 'PENDING'"
                  class="frontline-pqc-table-input frontline-pqc-quantity-input"
                  type="number"
                  required
                  min="0"
                  :max="getPqcInspectionQuantityForTask(row.taskOption)"
                  step="1"
                  :value="getPqcTaskDraft(row.taskOption).scrapQuantity"
                  :disabled="isPqcProcessNavigationBlocked || pqcBatchSignatureValidating"
                  :aria-label="row.item.label + PQC_INSPECTION_RULE_LABELS[row.ruleKey] + '损耗数量'"
                  data-pqc-row-scrap-quantity
                  @input="updatePqcRouteRowScrapQuantity(row, $event)"
                />
                <span v-else-if="isPqcReceiptAwaitingDetail(row)">待同步</span>
                <template v-else-if="isPqcInspectionRowSigned(row)">
                  {{ displayDecimal(row.taskOption.submittedInspection?.scrapQuantity) }}
                </template>
              </template>
            </el-table-column>
            <el-table-column label="检验结果" min-width="234">
              <template #default="{ row }">
                <div
                  class="frontline-pqc-result-cell"
                  :class="{ 'frontline-pqc-validation-cell--missing': isPqcValidationCellMissing(row, 'result') }"
                  :data-pqc-validation-cell="getPqcValidationCellKey(row, 'result')"
                  :data-pqc-inspection-entry="row.rowKey"
                >
                  <span
                    v-if="getPqcInspectionRowResultSummary(row)"
                    data-pqc-item-result-summary
                  >{{ getPqcInspectionRowResultSummary(row) }}</span>
                  <template v-if="isPqcInspectionRowEditable(row)">
                    <div v-if="getPqcInspectionRowResultSummary(row) && !isPqcChoiceResultEditing(row)" class="frontline-pqc-row-actions">
                      <el-button
                        link
                        type="primary"
                        data-pqc-choice-edit
                        :disabled="pqcSubmitResultUncertain"
                        @click="beginPqcChoiceResultEdit(row)"
                      >修改</el-button>
                    </div>
                    <div v-else class="frontline-pqc-row-actions">
                      <el-button
                        size="small"
                        type="success"
                        plain
                        data-pqc-bulk-pass
                        :disabled="isPqcNavigationUnavailable || pqcSubmitResultUncertain"
                        :class="{ active: isPqcBulkChoiceActive(row.item.key, '合格', row.taskOption) }"
                        @click="selectPqcInspectionRowResult(row, '合格')"
                      >合格</el-button>
                      <el-button
                        size="small"
                        type="danger"
                        plain
                        data-pqc-bulk-fail
                        :disabled="isPqcNavigationUnavailable || pqcSubmitResultUncertain"
                        :class="{ active: isPqcBulkChoiceActive(row.item.key, '不合格', row.taskOption) }"
                        @click="selectPqcInspectionRowResult(row, '不合格')"
                      >不合格</el-button>
                      <el-button
                        link
                        type="primary"
                        data-pqc-row-result-detail
                        @click="openPqcInspectionRowResultDetail(row)"
                      >详情</el-button>
                      <el-button
                        v-if="isPqcChoiceResultEditing(row)"
                        size="small"
                        plain
                        data-pqc-choice-cancel
                        @click="cancelPqcChoiceResultEdit(row)"
                      >取消</el-button>
                    </div>
                  </template>
                  <template v-else-if="isPqcActiveInspectionRow(row) && row.item.type === 'number'">
                    <template v-if="!pqcSelectedTaskReadonly && isPqcNumericEntryEditing(row)">
                      <div class="frontline-pqc-inline-numeric-entry">
                        <FrontlinePqcNumericEntry
                          :model-value="getPqcNumericDraftValues(row.item.key, row.taskOption)"
                          :quantity="getPqcItemQuantity(row.item.key, row.taskOption)"
                          :unit="row.item.unit"
                          :standard-text="row.item.standardText"
                          :lower-limit="row.item.standardLowerLimit"
                          :upper-limit="row.item.standardUpperLimit"
                          :precision="row.item.standardPrecision"
                          initial-mode="table"
                          :autofocus="false"
                          @update:model-value="updatePqcNumericDraftValues(row.item.key, $event, row.taskOption)"
                        />
                        <div class="frontline-pqc-row-actions frontline-pqc-numeric-actions">
                          <el-button
                            size="small"
                            type="primary"
                            data-pqc-numeric-confirm
                            :disabled="!canConfirmPqcNumericEntry(row.item.key, row.taskOption)"
                            @click="confirmPqcNumericEntry(row.item.key, row.taskOption)"
                          >确认</el-button>
                          <el-button size="small" plain data-pqc-numeric-cancel @click="cancelPqcNumericEntry(row.item.key, row.taskOption)">取消</el-button>
                        </div>
                      </div>
                    </template>
                    <el-button
                      v-else-if="!pqcSelectedTaskReadonly && isPqcNumericEntryConfirmed(row.item.key, row.taskOption)"
                      link
                      type="primary"
                      data-pqc-numeric-edit
                      @click="beginPqcNumericEntry(row.item.key, row.taskOption)"
                    >修改</el-button>
                    <el-button
                      v-else-if="!pqcSelectedTaskReadonly"
                      link
                      type="primary"
                      data-pqc-numeric-open
                      @click="beginPqcNumericEntry(row.item.key, row.taskOption)"
                    >数据</el-button>
                  </template>
                  <el-button
                    v-if="row.taskOption && row.isApplicable && !isPqcInspectionRowEditable(row) && row.taskOption.taskStatus !== 'CANCELLED'"
                    :disabled="isPqcReceiptAwaitingDetail(row)"
                    link
                    type="primary"
                    data-pqc-row-result-detail
                    @click="openPqcInspectionRowResultDetail(row)"
                  >详情</el-button>
                </div>

              </template>
            </el-table-column>
            <el-table-column label="检验设备" column-key="pqc-equipment" min-width="165">
              <template #default="{ row }">
                <div
                  v-if="hasPqcEquipmentOptions(row.item) || getPqcSubmittedEquipmentNumber(row.item, row.taskOption)"
                  class="frontline-pqc-equipment-cell"
                  :class="{ 'frontline-pqc-validation-cell--missing': isPqcValidationCellMissing(row, 'equipment') }"
                  :data-pqc-validation-cell="getPqcValidationCellKey(row, 'equipment')"
                >
                  <span v-if="isPqcEquipmentSelectionReadonly(row)" data-pqc-equipment-label>
                    {{ getPqcRowEquipmentLabel(row) }}
                  </span>
                  <template v-else-if="isPqcCustomEquipmentSelection(row.item.key, row.taskOption)">
                    <input
                      class="frontline-pqc-table-input"
                      :value="getPqcCustomEquipmentText(row.item.key, row.taskOption)"
                      maxlength="64"
                      data-pqc-custom-equipment-input
                      :disabled="isPqcEquipmentSelectionReadonly(row) || pqcSubmitResultUncertain"
                      aria-label="手动输入检验设备"
                      placeholder="请输入检验设备"
                      @input="editPqcEquipmentCell(row, 'input', $event)"
                    />
                    <el-button
                      link
                      type="primary"
                      data-pqc-custom-equipment-return
                      :disabled="isPqcEquipmentSelectionReadonly(row) || pqcSubmitResultUncertain"
                      @click="editPqcEquipmentCell(row, 'reset', $event)"
                    >选择设备</el-button>
                  </template>
                  <select
                    v-else
                    class="frontline-pqc-table-select"
                    :value="getPqcItemSelection(row.item.key, row.taskOption).selectedEquipmentNumber === FRONTLINE_VISUAL_INSPECTION_LABEL ? FRONTLINE_VISUAL_INSPECTION_VALUE : (getPqcItemSelection(row.item.key, row.taskOption).selectedEquipmentId ?? '')"
                    data-pqc-equipment-select
                    :disabled="isPqcEquipmentSelectionReadonly(row) || pqcSubmitResultUncertain"
                    aria-label="选择检验设备"
                    @change="editPqcEquipmentCell(row, 'select', $event)"
                  >
                    <option value="">选择设备</option>
                    <option
                      v-for="option in getUniquePqcEquipmentOptions(row.item)"
                      :key="option.equipmentId"
                      :value="option.equipmentId"
                    >{{ formatPqcEquipmentLabel(option) }}</option>
                    <option :value="FRONTLINE_VISUAL_INSPECTION_VALUE">{{ FRONTLINE_VISUAL_INSPECTION_LABEL }}</option>
                    <option v-if="!row.taskOption?.returnedSubmission" :value="FRONTLINE_OTHER_OPTION_VALUE">{{ FRONTLINE_OTHER_OPTION_LABEL }}</option>
                  </select>
                  <small v-if="getPqcSelectedEquipmentParameters(row.item, row.taskOption).length && isPqcEquipmentCellActive(row)" data-pqc-equipment-parameter-summary>
                    设备参数：{{ formatPqcSelectedEquipmentParameters(row.item, row.taskOption) }}
                  </small>
                </div>
                <span v-else data-pqc-no-equipment>{{ getPqcUnconfiguredEquipmentLabel(row) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="判定" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="getPqcInspectionRowJudgement(row) === '合格' ? 'success' : getPqcInspectionRowJudgement(row) === '不合格' ? 'danger' : 'info'" data-pqc-item-judgement>
                  {{ getPqcInspectionRowJudgement(row) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="检验员 / 日期" column-key="pqc-signature" min-width="164" align="center">
              <template #default="{ row }">
                <small v-if="pqcSignatureGroups.get(row.rowKey)?.invalidSignature" class="text-red-500">
                  检验员或签名时间缺失，请刷新核对
                </small>
                <div v-for="[id, signer] in pqcSignatureGroups.get(row.rowKey)?.signers" :key="id">
                  <SignatureTimeLink :signer="signer.name" :signed-at="signer.signedAt" :completed-at="signer.businessOccurredAt">
                    <span data-pqc-row-signed :class="{ 'pqc-time-warning': signer.timeWarning }">{{ signer.name }}</span>
                    <small class="frontline-pqc-table-subtext">{{ signatureRecordSignedAt(signer.businessOccurredAt, false) }}</small>
                  </SignatureTimeLink>
                </div>
                <el-button
                  v-if="pqcSignatureGroups.get(row.rowKey)?.pendingTasks.size"
                  link
                  :type="pqcSignatureGroups.get(row.rowKey)?.pendingTimeWarning ? 'danger' : 'primary'"
                  data-pqc-row-signature
                  :disabled="isPqcNavigationUnavailable || pqcSubmitResultUncertain || payloadLoading || pqcBatchSelectionMode || pqcBatchSignatureValidating || hasReturnNotification || isInitialHandoffBlocked"
                  @click="signPqcInspectionRow(row)"
                >签名</el-button>
              </template>
            </el-table-column>
            <el-table-column label="批准人" min-width="208" align="center">
              <template #default="{ row }">
                <template v-if="row.approval">
                  <el-tag :type="row.approval.type" data-pqc-row-review-status>{{ row.approval.label }}</el-tag>
                  <small
                    v-if="row.approval.rejectionReason"
                    class="frontline-pqc-table-subtext frontline-pqc-rejection-reason"
                    data-pqc-row-rejection-reason
                  >驳回原因：{{ row.approval.rejectionReason }}</small>
                  <small v-if="row.approval.error" class="frontline-pqc-table-subtext" role="alert">
                    {{ row.approval.error }}
                  </small>
                  <small
                    v-if="row.approval.signature"
                    class="frontline-pqc-table-subtext"
                    data-pqc-row-review-signature
                    title="组长电子签名"
                  >
                    <SignatureTimeLink :signer="row.approval.signature.reviewSignatureName"
                      :signed-at="row.approval.signature.reviewSignedAt"
                      :completed-at="row.approval.signature.reviewBusinessOccurredAt ?? row.approval.signature.reviewSignedAt">
                      {{ row.approval.previous }}{{ row.approval.signature.reviewSignatureName }}
                      <span class="block">{{ signatureRecordSignedAt(row.approval.signature.reviewBusinessOccurredAt ?? row.approval.signature.reviewSignedAt, false) }}</span>
                    </SignatureTimeLink>
                  </small>
                </template>
              </template>
            </el-table-column>
          </el-table>
          <el-empty
            v-else
            :description="pqcRangePreferenceError || (selectedActiveOrder ? '当前没有可显示的检验任务，请核对订单的检验任务和规程。' : '请选择生产订单')"
          />

        </section>
      </main>
      </div>

      <ElectronicSignatureDialog
        v-if="pqcSignatureDialogVisible" :model-value="true" title="PQC电子签名"
        data-pqc-signature-dialog :append-to-body="!isPqcFullscreen"
        v-model:credential="pqcSignaturePassword" :signature="pqcFields"
        :confirm-action="handleConfirmPqcSubmit" :loading="payloadLoading"
        :field-error="frontlineErrorMessage"
        :blocked="pqcSubmitResultUncertain || isPqcInteractionPending" auto-confirm-pin
        :input-attrs="{ id: 'frontlinePqcSignaturePassword', autofocus: true, 'data-pqc-signature-password': true }"
        @update:model-value="closePqcSignatureDialog()"
      >
          <p
            v-if="pqcActionInProgress && pqcBatchSignatureTaskIds.length"
            class="frontline-pqc-signature-progress"
            role="status"
          >
            <span>已签 {{ pqcBatchSignedCount }} / {{ pqcBatchSignatureTaskIds.length }} 个检验任务</span>
            <progress
              aria-label="签名进度"
              :value="pqcBatchSignedCount"
              :max="pqcBatchSignatureTaskIds.length"
            ></progress>
          </p>
          <p v-else-if="pqcBatchSignatureTaskIds.length" data-pqc-batch-signature-confirm-summary>
            <span v-if="pqcBatchSelectionMode && pqcRangeNames.length">检验范围：{{ selectedPqcRange === ALL_PQC_RANGES ? '全部' : selectedPqcRange }}。</span>
            本次签名将提交{{ pqcBatchSelectionMode ? '所选工序' : '本工序' }}的 {{ pqcBatchSignatureTaskIds.length }} 个待签检验任务。
          </p>
          <p v-else>确认后将生成本次PQC正式提交签名。</p>
          <div v-if="pqcSignatureDialogVisible && !pqcActionInProgress" class="frontline-pqc-signature-quantities">
            <strong>本次检验数量</strong>
            <div v-for="row in pqcSignatureQuantityRows" :key="row.rowKey">
              {{ row.processName }} · {{ row.taskLabel }}（任务检验 {{ row.taskQuantity }} 支）· {{ row.itemName }} {{ row.quantity }} 支
            </div>
          </div>
        <template #footer="{ confirm, pending }">
          <el-button :disabled="pending" @click="closePqcSignatureDialog">取消</el-button>
          <el-button type="primary" :loading="pending" :disabled="pqcSubmitResultUncertain || isPqcInteractionPending" data-pqc-submit-confirm-accept @click="confirm">
            {{ pqcBatchSelectionMode ? '确认批量签名并提交' : '确认签名并提交' }}
          </el-button>
        </template>
      </ElectronicSignatureDialog>

      <section
        v-if="pqcSubmitResultUncertain"
        class="frontline-pqc-submit-uncertain"
        data-pqc-submit-uncertain
      >
        检验提交结果待核实，状态确认失败。请刷新页面或联系组长核对后再操作，当前页面已锁定重复提交。
      </section>

    </div>
    </div>

    <div
      v-else-if="!hasReturnNotification"
      class="frontline-production-stage"
      data-frontline-production-stage
      :style="productionStageStyle"
    >
      <div
        class="frontline-operator-screen screen"
        data-frontline-production-operator
      >
        <header
          class="frontline-operator-top top is-production"
          data-frontline-production-selection-grid
        >
          <button
            class="frontline-top-card top-box frontline-production-selection-card"
            type="button"
            data-frontline-production-selection-card
            data-frontline-production-active-order-card
            :disabled="isProductionSelectionSwitchLocked"
            @click="openPicker('order')"
          >
            <div class="frontline-production-order-summary" :aria-label="productionActiveOrderSummaryLabel">
              <span class="frontline-production-order-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" focusable="false">
                  <path d="M8 4.5h8a2 2 0 0 1 2 2V21H6V6.5a2 2 0 0 1 2-2Z" />
                  <path d="M9 3h6v3H9zM9 10h6M9 14h6M9 18h4" />
                </svg>
              </span>
              <div class="frontline-production-order-summary__value" data-frontline-production-order-code data-frontline-production-active-order-summary>
                <div class="frontline-production-order-summary__code" :title="productionActiveOrderSummaryLabel">
                  <span>{{ productionOrderLabel }}</span>
                  <template v-if="selectedActiveOrder">
                    <span class="frontline-production-order-summary__separator" aria-hidden="true"> · </span>
                    <span data-frontline-production-batch-code>{{ activeOrderBatchCodeLabel }}</span>
                  </template>
                </div>
                <div v-if="selectedActiveOrder" class="frontline-production-order-summary__product">
                  <span class="frontline-production-order-summary__text" :title="productionProductNameLabel">{{ productionProductNameLabel }}</span>
                  <template v-if="selectedActiveOrder.dccProjectCode">
                    <span class="frontline-production-order-summary__separator" aria-hidden="true">·</span>
                    <span class="frontline-production-order-summary__text" :title="selectedActiveOrder.dccProjectCode">{{ selectedActiveOrder.dccProjectCode }}</span>
                  </template>
                  <span class="frontline-production-order-summary__separator" aria-hidden="true">·</span>
                  <span class="frontline-production-order-quantity" data-frontline-production-order-quantity>{{ selectedProductionOrderQuantityLabel }} 支</span>
                </div>
              </div>
            </div>
          </button>
          <span class="frontline-production-header-divider" aria-hidden="true"></span>
          <div
            class="frontline-top-card top-box frontline-production-selection-card frontline-production-process-nav-card"
            data-frontline-production-selection-card
            data-frontline-production-process-nav-card
          >
            <button
              class="frontline-production-process-nav-button"
              type="button"
              data-frontline-process-previous
              aria-label="前一个工序"
              :disabled="isProductionProcessPreviousDisabled"
              @click.stop="handleNavigateProductionProcess(-1)"
            >
              <span class="frontline-production-process-nav-icon is-previous" aria-hidden="true"></span>
            </button>
            <button
              class="frontline-production-process-current"
              :data-production-quantity-status="selectedProductionQuantityStatus"
              type="button"
              data-frontline-production-process-current
              :disabled="isProductionProcessNavigationBlocked"
              @click="openPicker('process')"
            >
              <div class="top-value">{{ productionHeaderProcessLabel }}</div>
              <div
                v-if="selectedProductionProcessSubmittedQuantityLabel"
                class="frontline-production-process-submitted"
              >
                <span>工序完成量</span>
                <strong data-frontline-production-process-submitted-quantity>
                  {{ selectedProductionProcessSubmittedQuantityLabel }} 支
                </strong>
              </div>
            </button>
            <button
              class="frontline-production-process-nav-button"
              type="button"
              data-frontline-process-next
              aria-label="后一个工序"
              :disabled="isProductionProcessNextDisabled"
              @click.stop="handleNavigateProductionProcess(1)"
            >
              <span class="frontline-production-process-nav-icon is-next" aria-hidden="true"></span>
            </button>
          </div>
          <span class="frontline-production-header-divider" aria-hidden="true"></span>
          <button
            class="frontline-top-card top-box frontline-production-selection-card frontline-production-employee-card"
            type="button"
            data-frontline-production-selection-card
            data-frontline-production-employee-card
            :disabled="isProductionEmployeeSwitchLocked"
            @click="openPicker('employee')"
          >
            <span class="top-value">{{ productionProcessLoading ? '加载中…' : selectedEmployeeLabel }}</span>
          </button>
          <span class="frontline-production-header-divider" aria-hidden="true"></span>
          <div class="frontline-return-actions frontline-production-top-actions">
            <EmployeeSignaturePasswordDialog
              v-if="employeeSignaturePasswordScope"
              v-hasPermi="['mes:pro-feedback:query']"
              :scope="employeeSignaturePasswordScope"
              :employee-name="selectedEmployeeLabel"
              :disabled="isProductionEmployeeSwitchLocked || productionProcessLoading || productionReceiptUncertain"
              :append-to-body="!isProductionFullscreen"
            />
            <button
              class="frontline-home-button frontline-production-sop-button"
              type="button"
              data-production-sop-button
              :class="{ 'is-unbound': productionSopButtonMuted }"
              :disabled="productionSopLoading"
              :aria-busy="productionSopLoading"
              aria-label="查看当前工序SOP"
              :title="productionSopButtonTitle"
              @click="openProductionSop"
            >
              <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
                <path d="M3 5.5A2.5 2.5 0 0 1 5.5 3H11v16H5.5A2.5 2.5 0 0 0 3 21.5zM21 5.5A2.5 2.5 0 0 0 18.5 3H13v16h5.5a2.5 2.5 0 0 1 2.5 2.5z" />
              </svg>
              SOP
            </button>
            <button
              class="frontline-home-button home-btn frontline-production-fullscreen-toggle"
              type="button"
              data-production-fullscreen-toggle
              :aria-label="productionFullscreenActionText"
              :aria-pressed="isProductionFullscreen"
              @click="handleProductionFullscreenToggle"
            >
              <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
                <path d="M8 3H3v5M16 3h5v5M21 16v5h-5M3 16v5h5" />
              </svg>
              {{ productionFullscreenActionText }}
            </button>
          </div>
        </header>

        <section
          v-if="activePicker === 'employee'"
          class="frontline-picker picker"
          aria-label="选择员工"
          @click.self="closePicker"
        >
          <div class="frontline-picker__card picker-card">
            <div class="frontline-picker__heading">
              <h3 class="frontline-picker__title picker-title">
                选择员工
              </h3>
            </div>
            <div class="frontline-picker__options picker-options">
              <p
                v-if="pickerStatusText"
                class="frontline-picker__empty"
                role="status"
                aria-live="polite"
              >
                {{ pickerStatusText }}
              </p>
              <button
                v-for="option in pickerOptions"
                :key="option.key"
                class="frontline-picker__option picker-option"
                type="button"
                :class="{ active: option.active }"
                :aria-label="option.label"
                :data-frontline-production-employee-option="option.key"
                @click="option.onClick"
              >
                <span>{{ option.label }}</span>

              </button>
            </div>
            <button class="frontline-picker__close picker-close" type="button" @click="closePicker">
              返回
            </button>
          </div>
        </section>

        <section v-if="showReturnReadNotice" class="production-return-notice" role="status">
          <span>{{ returnReadPending ? '正在核对报工记录和工序数量…' : returnReadError }}</span>
          <button v-if="returnReadError" type="button" @click="loadLeaderReturns('refresh')">重新加载</button>
        </section>
        <section v-else-if="showProductionOrderPoolNotice" class="production-return-notice" role="status">
          <span>{{ productionOrderPoolNotice }}</span>
          <button type="button" :disabled="returnReadPending || deviceState.loadingActiveOrders" @click="loadLeaderReturns('refresh')">刷新订单</button>
        </section>
        <section v-else-if="currentOwnReturn" class="production-return-notice" role="status">
          <h2>上次报工已撤回批准，请修改后提交</h2>
          <span>撤回原因：{{ currentOwnReturn.rejectionReason }}</span>
          <button type="button" @click="openCurrentOwnReturn">继续修改</button>
        </section>
        <FrontlineRejectedProduction
          v-else-if="selectedLeaderReturn && leaderReturnScope"
          :key="String(selectedLeaderReturn.task.id)"
          :record="selectedLeaderReturn"
          :resolve-progress="resolveReturnedMaterialProgress"
          :material-factors="productionMaterialFactors"
          :scope="selectedLeaderReturn.scope"
          :reasons="configuredDefectReasons"
          :product="productionProductNameLabel"
          :quantity="selectedProductionOrderQuantityLabel"
          @corrected="handleLeaderReturnCorrected"
          @lock="returnDialogLocked = $event"
        />
        <main
          v-else
          class="frontline-operator-main frontline-production-main frontline-production-layout main"
          :class="{ 'internal-reporting': internalReporting, 'has-no-devices': internalReporting && !visibleDeviceCards.length }"
          :inert="productionProcessLoading || undefined"
          :aria-busy="productionProcessLoading"
        >
          <section
            class="frontline-work-panel panel quantity-panel frontline-production-quantity-panel"
            aria-label="产品报工"
          >
            <header class="frontline-production-panel-heading">
              <h2>
                <Icon class="frontline-production-product-icon" icon="lucide:package" :size="34" aria-hidden="true" />
                <span>产品报工</span>
              </h2>
              <div
                v-if="!internalReporting"
                class="frontline-production-panel-total"
                :aria-label="configuredProductionMaterials.length > 0 ? '按输出物料折算的工序进度' : '本次报工数量'"
              >
                <span>{{ configuredProductionMaterials.length > 0 ? '折算工序进度' : '本次报工' }}</span>
                <strong>{{ displayDecimal(displayedProductionProgressQuantity ?? '—') }}</strong>
                <span>支</span>
              </div>
              <div
                v-else-if="showProductionConvertedQuantity"
                class="frontline-production-panel-total"
                aria-label="本次报工折算数量"
              >
                <span>本次折算量</span>
                <strong>{{ displayDecimal(displayedProductionProgressQuantity ?? '—') }}</strong>
                <span>支</span>
              </div>
            </header>
            <label v-if="internalProcessNames" class="frontline-internal-process">
              内部工序
              <select
                v-model="internalProcessSequence"
                aria-label="内部工序"
                :disabled="productionActionInProgress || productionSubmitReadPending || productionReceiptUncertain"
              >
                <option :value="undefined" disabled>
                  {{ internalProcessNames.length ? '请选择内部工序' : '未配置内部计件工序' }}
                </option>
                <option v-for="(name, index) in internalProcessNames" :key="index" :value="index + 1">
                  {{ index + 1 }}. {{ name }}
                </option>
              </select>
            </label>
            <div class="frontline-production-material-list" aria-label="报工数量明细" role="group">
              <div v-if="reportAnyOutput" class="frontline-production-output-choice">
                {{ internalReporting ? '每次限报一种物料，任一物料累计达标即可。更换前请清空数量。' : '每次只填一种，任一种累计达标即可。换填请先清空数量。' }}
              </div>
              <div class="frontline-production-material-heading">
                <span>{{ configuredProductionMaterials.length ? '物料名称' : '报工项目' }}</span>
                <span>累计 / 目标</span>
                <span title="上次报工数量（支）">上次</span>
                <span>本次报工（支）</span>
              </div>
              <div v-if="directProductionProgress" class="frontline-production-material-row is-current">
                <label for="frontlineSubmittedProductionQuantity">
                  <strong>生产数量</strong>
                  <span data-production-process-progress>{{ directProductionProgress.cumulative }}</span>
                  <span data-production-last-submitted-quantity>{{ directProductionProgress.last }}</span>
                </label>
                <div class="frontline-production-product-stepper">
                  <button
                    type="button"
                    aria-label="本次报工生产数量减少"
                    :disabled="payloadLoading || submittedProductionQuantity === undefined || submittedProductionQuantity <= 0"
                    @click="adjustSubmittedProductionQuantity(-1)"
                  >−</button>
                  <input
                    id="frontlineSubmittedProductionQuantity"
                    v-model.number="submittedProductionQuantity"
                    class="value-box"
                    type="number"
                    min="0"
                    step="1"
                    autocomplete="off"
                    inputmode="numeric"
                    placeholder="0"
                    aria-label="本次报工生产数量"
                    data-submitted-production-quantity
                    :disabled="payloadLoading"
                  />
                  <button
                    type="button"
                    aria-label="本次报工生产数量增加"
                    :disabled="payloadLoading"
                    @click="adjustSubmittedProductionQuantity(1)"
                  >+</button>
                </div>
              </div>
              <div
                v-for="material in configuredProductionMaterials"
                :key="material.key"
                class="frontline-production-material-row"
                :class="{ 'is-current': material.key === selectedProductionMaterialKey }"
                :data-material-key="material.key"
              >
                <label :for="`frontlineProductionOutputQuantity-${material.key}`">
                  <strong data-production-material-name>{{ formatProductionMaterialName(material) }}</strong>
                  <span data-production-output-submitted-quantity>{{ productionOutputSubmittedQuantity(material).replace('/', ' / ') }}</span>
                  <span data-production-last-output-quantity>{{ productionLastOutputQuantity(material) }}</span>
                </label>
                <div class="frontline-production-product-stepper">
                  <button
                    type="button"
                    :aria-label="`${formatProductionMaterialName(material)}产出数量减少`"
                    :disabled="payloadLoading || isOtherOutputSelected(material.key)"
                    @click="adjustProductionOutputQuantity(material.key, -1)"
                  >−</button>
                  <input
                    :id="`frontlineProductionOutputQuantity-${material.key}`"
                    :name="`productionOutputQuantity-${material.key}`"
                    class="value-box"
                    type="number"
                    min="0"
                    step="1"
                    autocomplete="off"
                    inputmode="numeric"
                    data-production-output-quantity
                    placeholder="0"
                    :aria-label="`${formatProductionMaterialName(material)}产出数量`"
                    :value="productionMaterialDrafts[material.key].outputQuantity ?? ''"
                    :disabled="payloadLoading || isOtherOutputSelected(material.key)"
                    @input="updateProductionOutputQuantity(material.key, $event)"
                  />
                  <button
                    type="button"
                    :aria-label="`${formatProductionMaterialName(material)}产出数量增加`"
                    :disabled="payloadLoading || isOtherOutputSelected(material.key)"
                    @click="adjustProductionOutputQuantity(material.key, 1)"
                  >+</button>
                </div>
              </div>
            </div>
          </section>
          <section
            class="frontline-work-panel panel frontline-production-loss-panel"
            aria-label="损耗登记"
          >
            <header class="frontline-production-panel-heading">
              <h2>
                <Icon class="frontline-production-loss-icon" icon="ep:warning-filled" :size="34" aria-hidden="true" />
                <span>损耗登记</span>
              </h2>
              <span v-if="!internalReporting && editingInputs">输入损耗 {{ inputLossRows.length }} 项</span>
              <div v-if="!editingInputs" class="frontline-production-loss-total">
                <label for="frontlineProductionScrapQuantity">合计</label>
                <input
                  class="value-box"
                  id="frontlineProductionScrapQuantity"
                  data-production-scrap-quantity
                  :value="productionScrapQuantity"
                  inputmode="numeric"
                  aria-label="本次提交损耗"
                  :title="internalReporting ? '报工获批并生效后计入生产损耗。补料数量单独记录。' : '本次提交数量经正式批准且当前生效后计入正式生产损耗；补料数量单独记录。'"
                  readonly
                />
                <span>支</span>
              </div>
            </header>
            <div class="frontline-production-operation-area">
              <div v-if="lossInputs?.length" class="flex gap-2">
                <el-button :type="editingInputs ? 'primary' : 'default'" @click="showOutputLoss = false">配件损耗</el-button>
                <el-button :type="showOutputLoss ? 'primary' : 'default'" @click="showOutputLoss = true">成品损耗</el-button>
              </div>
              <InputLossEditor v-if="lossInputs?.length" v-show="editingInputs" ref="inputLossEditor" :internal-reporting="internalReporting"
                :key="deviceState.runtimeConfig?.frontlineSessionSnapshotId" :materials="lossInputs"
                v-model:rows="inputLossRows" v-model:reason-ids="inputLossReasonIds" :reasons="configuredDefectReasons" />
              <label v-if="!editingInputs && configuredProductionMaterials.length" class="frontline-production-material-scope">
                <span>损耗及设备所属物料</span>
                <select
                  aria-label="损耗及设备所属物料"
                  :value="productionMaterialScopeConfirmed ? selectedProductionMaterialKey : ''"
                  :disabled="payloadLoading"
                  @change="switchProductionMaterial(($event.target as HTMLSelectElement).value)"
                >
                  <option disabled value="">请选择所属物料</option>
                  <option v-for="material in configuredProductionMaterials" :key="material.key" :value="material.key">
                    {{ formatProductionMaterialName(material) }} / {{ material.materialSpecification }}
                  </option>
                </select>
                <span v-if="!internalReporting">以下损耗和设备参数保存到所选物料。填写产出数量不会改变归属。</span>
                <span v-else-if="configuredProductionMaterials.length > 1">填写报工数量不改变损耗和设备参数的归属。</span>
              </label>
              <div v-if="!editingInputs" class="frontline-production-operation-fields">
                <section class="frontline-production-defect-section defect-section" aria-label="损耗原因明细">
                  <div class="frontline-production-defect-table-heading" aria-hidden="true">
                    <span>损耗原因</span>
                    <span>损耗数量（支）</span>
                  </div>
                  <div class="frontline-production-defect-grid defect-grid">
                    <div
                      v-for="defect in configuredDefectReasons"
                      :key="defect.key"
                      class="frontline-production-defect-card defect-card"
                      :class="{ active: getProductionDefectQuantity(defect.key) > 0 }"
                      :data-defect-key="defect.key"
                    >
                      <span class="frontline-production-defect-name defect-name">{{ defect.label }}</span>
                      <button
                        type="button"
                        class="frontline-production-defect-step defect-step"
                        :aria-label="`${defect.label}减少`"
                        :disabled="payloadLoading || !productionMaterialScopeConfirmed && configuredProductionMaterials.length > 1"
                        @click="adjustProductionDefectQuantity(defect.key, -1)"
                      >
                        -
                      </button>
                      <input
                        class="frontline-production-defect-qty defect-qty"
                        :value="getProductionDefectQuantity(defect.key)"
                        inputmode="numeric"
                        :aria-label="`${defect.label}数量`"
                        :disabled="payloadLoading || !productionMaterialScopeConfirmed && configuredProductionMaterials.length > 1"
                        @input="updateProductionDefectQuantity(defect.key, $event)"
                      />
                      <button
                        type="button"
                        class="frontline-production-defect-step defect-step"
                        :aria-label="`${defect.label}增加`"
                        :disabled="payloadLoading || !productionMaterialScopeConfirmed && configuredProductionMaterials.length > 1"
                        @click="adjustProductionDefectQuantity(defect.key, 1)"
                      >
                        +
                      </button>
                      <span class="frontline-production-defect-unit defect-unit">支</span>
                    </div>
                  </div>
                </section>
              </div>
            </div>
          </section>
          <section
            v-if="!internalReporting || visibleDeviceCards.length"
            class="frontline-work-panel panel device-panel frontline-production-device-panel"
            aria-label="设备选择与工艺参数"
          >
            <section
              class="frontline-production-device-picker"
              aria-label="设备选择"
              :inert="!productionMaterialScopeConfirmed && configuredProductionMaterials.length > 1 || undefined"
            >
              <header class="frontline-production-device-heading">
                <div class="frontline-production-device-title">
                  <Icon class="frontline-production-device-icon" icon="ep:monitor" :size="30" aria-hidden="true" />
                  <h2>设备选择</h2>
                </div>
                <select
                  v-if="selectedProductionDeviceCards.length > 1"
                  class="frontline-production-parameter-device"
                  aria-label="切换工艺参数设备"
                  :value="selectedProductionDeviceKey"
                  :disabled="payloadLoading"
                  @change="showProductionDeviceParameters(($event.target as HTMLSelectElement).value)"
                >
                  <option v-for="device in selectedProductionDeviceCards" :key="device.key" :value="device.key">
                    参数 · {{ device.label }}
                  </option>
                </select>
                <p v-if="!internalReporting || selectedProductionDeviceKeys.length">已选 <strong>{{ selectedProductionDeviceKeys.length }}</strong> 台</p>
              </header>
              <div
                v-if="visibleDeviceCards.length > 0"
                class="frontline-production-device-tabs device-tabs"
                :style="{ '--frontline-device-tab-count': visibleDeviceCards.length }"
                role="group"
                aria-label="设备选取"
              >
                <div
                  v-for="device in visibleDeviceCards"
                  :key="device.key"
                  class="frontline-production-device-card device-tab-card"
                  :class="{ active: selectedProductionDeviceKeys.includes(device.key) }"
                  @click="toggleProductionDeviceSelection(device)"
                >
                  <div class="frontline-production-device-header">
                    <div class="device-tab">
                      <span class="device-tab-code">{{ device.label }}</span>
                    </div>
                    <button
                      class="device-tab-selection"
                      type="button"
                      role="checkbox"
                      :aria-label="`${device.label}设备选取`"
                      :aria-checked="selectedProductionDeviceKeys.includes(device.key)"
                      :disabled="payloadLoading"
                    ></button>
                  </div>
                  <div class="frontline-production-device-metering-validity">
                    <label @click.stop>
                      <input
                        type="checkbox"
                        :checked="isProductionDeviceMeteringValid(device.key)"
                        :disabled="payloadLoading"
                        :aria-label="device.label + '在计量效期内'"
                        data-frontline-device-metering-validity
                        @change="updateProductionDeviceMeteringValidity(device.key, $event)"
                      />
                      <span aria-hidden="true">✓</span>
                    </label>
                    <em>在计量效期内</em>
                  </div>
                </div>
              </div>
              <div
                v-else
                class="frontline-production-device-empty device-empty"
                data-frontline-production-no-device-empty
              >
                无设备
              </div>
            </section>
            <div
              v-if="activeProductionDevice && visibleDeviceCards.length > 0"
              class="frontline-production-device-current device-current"
              :inert="!productionMaterialScopeConfirmed && configuredProductionMaterials.length > 1 || undefined"
            >
              <article
                v-if="activeProductionSelfCheckNarrative"
                class="frontline-production-self-check"
                data-frontline-production-self-check
                aria-label="生产自检"
              >
                <h3>{{ activeProductionSelfCheckNarrative.title }}</h3>
                <section>
                  <strong>合格标准：</strong>
                  <p>{{ activeProductionSelfCheckNarrative.standard }}</p>
                </section>
                <section>
                  <strong>检验方法：</strong>
                  <p
                    v-for="method in activeProductionSelfCheckNarrative.inspectionMethods"
                    :key="method"
                  >
                    {{ method }}
                  </p>
                </section>
              </article>
              <template v-else>
                <div class="frontline-production-parameter-heading">
                  <Icon class="frontline-production-parameter-icon" icon="ep:operation" :size="30" aria-hidden="true" />
                  <span>工艺参数</span>
                </div>
                <div
                  v-for="parameter in getProductionDeviceDetailParameters(activeProductionDevice)"
                  :key="parameter.parameterCode"
                  class="frontline-production-device-param device-param"
                >
                <label
                  class="device-param-label"
                  :for="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                >
                  <span class="device-param-name">
                    {{ parameter.parameterName || parameter.parameterCode }}
                  </span>
                  <small
                    v-if="!isTextStandardParameter(parameter) && formatProductionParameterTargetRange(parameter)"
                    class="device-param-range"
                    data-frontline-device-parameter-range
                  >
                    {{ formatProductionParameterTargetRange(parameter) }}
                    <strong v-if="parameter.ranges && resolveProductionParameterStatus(
                      getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode), parameter
                    ) === 'OUT_OF_RANGE'" role="alert">
                      {{ parameter.validationMode === 'REQUIRED' ? '越界，不能提交' : '超出参考范围，请核对' }}
                    </strong>
                  </small>
                </label>
                <input
                  v-if="isTextStandardParameter(parameter)"
                  class="device-value frontline-production-device-text"
                  :inputmode="isRoomTemperatureWashParameter(parameter) ? 'decimal' : 'text'"
                  :id="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                  :value="getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode)"
                  :aria-label="parameter.parameterName || parameter.parameterCode"
                  :disabled="payloadLoading"
                  data-frontline-text-parameter-input
                  @input="updateProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode, $event)"
                />
                <button
                  v-else-if="isNumericProductionParameter(parameter)"
                  class="device-num"
                  type="button"
                  :aria-label="`${parameter.parameterName || parameter.parameterCode}减少`"
                  :disabled="payloadLoading"
                  @click="adjustProductionDeviceParameter(activeProductionDevice.key, parameter, -1)"
                >
                  -
                </button>
                <el-select
                  v-else-if="isSelectParameter(parameter) && !isProductionSelectParameterCustom(activeProductionDevice.key, parameter)"
                  class="device-value device-select frontline-production-device-param-select"
                  :id="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                  :model-value="getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode)"
                  :aria-label="parameter.parameterName || parameter.parameterCode"
                  :disabled="payloadLoading"
                  filterable
                  allow-create
                  default-first-option
                  data-frontline-select-parameter
                  placeholder="请选择"
                  @update:model-value="updateProductionDeviceSelectParameter(activeProductionDevice.key, parameter.parameterCode, $event)"
                >
                  <el-option label="请选择" value="" />
                  <el-option
                    v-for="option in parameter.optionValues || []"
                    :key="option"
                    :value="option"
                    :label="option"
                  />
                  <el-option
                    :label="FRONTLINE_OTHER_OPTION_LABEL"
                    :value="FRONTLINE_OTHER_OPTION_VALUE"
                  />
                </el-select>
                <div
                  v-else-if="isSelectParameter(parameter)"
                  class="frontline-production-device-select-custom"
                  data-frontline-production-select-custom
                >
                  <input
                    class="device-value frontline-production-device-select-custom-input"
                    :id="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                    :value="getProductionDeviceCustomParameterValue(activeProductionDevice.key, parameter.parameterCode)"
                    :aria-label="`手动输入${parameter.parameterName || parameter.parameterCode}`"
                    :disabled="payloadLoading"
                    maxlength="128"
                    placeholder="请输入"
                    data-frontline-production-select-custom-input
                    @input="updateProductionDeviceCustomParameter(activeProductionDevice.key, parameter.parameterCode, $event)"
                  />
                  <button
                    type="button"
                    :disabled="payloadLoading"
                    data-frontline-production-select-custom-return
                    @click="returnToProductionSelectOptions(activeProductionDevice.key, parameter.parameterCode)"
                  >
                    选项
                  </button>
                </div>
                <label
                  v-else-if="isBooleanParameter(parameter)"
                  class="frontline-production-device-boolean"
                  :for="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                >
                  <input
                    :id="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                    type="checkbox"
                    :checked="getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode) === true"
                    :disabled="payloadLoading"
                    :aria-label="parameter.parameterName || parameter.parameterCode"
                    data-frontline-boolean-parameter
                    @change="updateProductionDeviceBooleanParameter(activeProductionDevice.key, parameter.parameterCode, $event)"
                  />
                  <span aria-hidden="true">✓</span>
                  <em>
                    {{ getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode) === true ? '已选' : '未选' }}
                  </em>
                </label>
                <input
                  v-if="isNumericProductionParameter(parameter)"
                  v-decimal-display
                  class="device-value"
                  :class="{
                    'is-parameter-out-of-range': resolveProductionParameterStatus(
                      getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode),
                      parameter
                    ) !== 'NORMAL'
                  }"
                  :id="`frontlineProductionDeviceParameter-${parameter.parameterCode}`"
                  :value="getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode)"
                  :data-parameter-status="resolveProductionParameterStatus(
                    getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode),
                    parameter
                  )"
                  :aria-label="[
                    parameter.parameterName || parameter.parameterCode,
                    resolveProductionParameterStatus(
                      getProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode),
                      parameter
                    ) === 'NORMAL' ? '' : '参数异常'
                  ].filter(Boolean).join('，')"
                  inputmode="decimal"
                  :disabled="payloadLoading"
                  @input="updateProductionDeviceParameter(activeProductionDevice.key, parameter.parameterCode, $event)"
                />
                <button
                  v-if="isNumericProductionParameter(parameter)"
                  class="device-num"
                  type="button"
                  :aria-label="`${parameter.parameterName || parameter.parameterCode}增加`"
                  :disabled="payloadLoading"
                  @click="adjustProductionDeviceParameter(activeProductionDevice.key, parameter, 1)"
                >
                  +
                </button>
                <span v-if="isRoomTemperatureWashParameter(parameter)" class="device-unit">°</span>
                <span v-else-if="isNumericProductionParameter(parameter)" class="device-unit">
                  {{ parameter.unit || '' }}
                </span>
                </div>
              </template>
            </div>
          </section>
          <section class="frontline-production-submit-panel" aria-label="提交前确认">
            <div class="frontline-production-confirmation-card">
              <div
                class="frontline-production-clearance-confirmations"
                data-production-clearance-confirmations
                aria-label="清场确认"
              >
                <div
                  v-for="confirmation in FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS"
                  :key="confirmation.key"
                  class="frontline-production-clearance-confirmation"
                >
                  <button
                    type="button"
                    class="frontline-production-clearance-label"
                    data-production-clearance-detail-trigger
                    aria-haspopup="dialog"
                    :aria-label="`${confirmation.label}完整说明`"
                    @click="openProductionClearanceConfirmationDetail(confirmation.key)"
                  >
                    {{ confirmation.label }}
                  </button>
                  <label class="frontline-production-clearance-checkbox">
                    <input
                      v-model="productionClearanceConfirmationDraft[confirmation.key]"
                      type="checkbox"
                      data-production-clearance-checkbox
                      :disabled="payloadLoading"
                      :aria-label="`${confirmation.label}是否确认`"
                    />
                    <span aria-hidden="true">{{ productionClearanceConfirmationDraft[confirmation.key] ? '✓' : '—' }}</span>
                    <em v-if="!internalReporting">{{ productionClearanceConfirmationDraft[confirmation.key] ? '已选' : '未选' }}</em>
                  </label>
                </div>
              </div>
            </div>
            <div
              class="frontline-inline-error-slot"
              data-frontline-error-slot
              :class="{ 'is-visible': Boolean(frontlineErrorMessage) }"
              role="alert"
              aria-live="assertive"
              aria-atomic="true"
            >
              <template v-if="frontlineErrorMessage">
                <Icon icon="ep:warning-filled" :size="28" aria-hidden="true" />
                <span data-frontline-error-message>{{ frontlineErrorMessage }}</span>
                <button
                  type="button"
                  data-frontline-error-dismiss
                  aria-label="关闭错误提示"
                  @click="clearFrontlineError"
                >
                  <Icon icon="ep:close" :size="24" aria-hidden="true" />
                </button>
              </template>
            </div>
            <footer class="frontline-production-submit-bar bottom">
              <span v-if="productionReceiptState.error" role="alert">{{ productionReceiptState.error }}</span>
              <button
                v-if="productionReceiptUncertain && !payloadLoading"
                class="frontline-production-submit-button submit-btn"
                type="button"
                @click="checkProductionReceipt"
              >核对原报工</button>
              <button
                v-else-if="productionSubmitReadPending && !payloadLoading"
                class="frontline-production-submit-button submit-btn"
                type="button"
                @click="retryProductionSubmitRead"
              >
                <span class="frontline-production-action-icon" aria-hidden="true">
                  <svg viewBox="0 0 24 24" focusable="false">
                    <path d="M20 11a8 8 0 0 0-14-5L4 8" />
                    <path d="M4 4v4h4M4 13a8 8 0 0 0 14 5l2-2" />
                  </svg>
                </span>
                <span>刷新结果</span>
              </button>
              <button
                v-else
                class="frontline-production-submit-button submit-btn"
                type="button"
                data-production-submit-open-confirmation
                :aria-label="payloadLoading ? '提交中' : submitConfirmationOpen ? '等待确认' : '正式提交'"
                :disabled="isSubmitBlocked"
                :aria-busy="productionProcessLoading || returnReadPending"
                @click="handleValidate()"
              >
                <span class="frontline-production-action-icon" aria-hidden="true">
                  <svg viewBox="0 0 24 24" focusable="false">
                    <path d="m5 12 4.5 4.5L19 7" />
                  </svg>
                </span>
              </button>
            </footer>
          </section>
        </main>
      </div>
    </div>

    <div
      v-if="productionSopDialogOpen && !isPqcMode"
      class="frontline-production-sop-modal"
      @click.self="closeProductionSop"
      @keydown.esc.stop="closeProductionSop"
    >
      <section
        class="frontline-production-sop-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="frontlineProductionSopTitle"
      >
        <header>
          <h3 id="frontlineProductionSopTitle">{{ selectedProcessLabel }} · SOP</h3>
          <button ref="productionSopCloseButtonRef" type="button" @click="closeProductionSop">关闭</button>
        </header>
        <div class="frontline-production-sop-body">
          <div v-if="productionSopLoadError" role="alert">
            <p>SOP读取失败，当前无法查看该工序的SOP。请重试；如仍失败，请联系工艺负责人核查SOP配置。</p>
            <details>
              <summary>技术错误详情</summary>
              <p>{{ productionSopLoadError }}</p>
            </details>
            <button type="button" :disabled="productionSopLoading" @click="productionSopRefreshKey += 1">重试</button>
          </div>
          <p v-else-if="productionSopLoading || productionSopPreviewLoading" role="status">正在读取SOP文件…</p>
          <p v-else-if="!productionSopFileUrl" role="status">{{ deviceState.selectedProcess ? '当前工序没有上传SOP文件' : '请先选择工序' }}</p>
          <div v-else-if="productionSopPreviewError" role="alert">
            <p>SOP文件加载失败，当前无法预览文件。请重试或联系工艺负责人检查文件。</p>
            <details><summary>技术错误详情</summary><p>{{ productionSopPreviewError }}</p></details>
          </div>
          <SopReader
            v-else-if="productionOffice" :title="selectedProcessLabel + ' SOP'"
            :preview-kind="productionOffice.previewKind" :onlyoffice-base-url="productionOffice.onlyofficeBaseUrl"
            :onlyoffice-document-url="productionOffice.onlyofficeDocumentUrl" :watermark="productionOffice.watermark" />
          <img
            v-else-if="productionSopIsImage && productionSopPreviewUrl"
            :src="productionSopPreviewUrl"
            :alt="`${selectedProcessLabel} SOP`"
            @error="productionSopPreviewError = '图片内容无法显示，请检查文件或重新上传'"
          />
          <iframe
            v-else-if="productionSopPreviewUrl"
            :src="productionSopPreviewUrl"
            :title="`${selectedProcessLabel} SOP文件`"
            @error="productionSopPreviewError = 'PDF内容无法显示，请检查文件或重新上传'"
          ></iframe>
        </div>
      </section>
    </div>

    <ElectronicSignatureDialog
      v-if="submitConfirmationOpen && !isPqcMode" :model-value="true" :title="internalReporting ? '报工确认' : '确认正式提交'"
      :width="internalReporting ? 'min(580px, 94vw)' : undefined"
      data-production-submit-confirmation-dialog :append-to-body="!isProductionFullscreen"
      v-model:credential="productionSignaturePassword" :signature="productionFields"
      :confirm-action="confirmProductionFormalSubmitConfirmation" :loading="payloadLoading"
      :input-attrs="{ id: 'frontlineProductionSignaturePassword', collapseCompletionTime: true, autofocus: true, disableAutofill: true, employeeScope: employeeSignaturePasswordScope, frontlineScope: productionSignatureScope, 'data-production-submit-signature-password': true }"
      auto-confirm-pin @update:model-value="cancelProductionFormalSubmitConfirmation()"
    >
        <p class="frontline-production-submit-confirmation-employee" :class="{ 'internal-reporting': internalReporting }">{{ selectedEmployeeLabel }}</p>
        <div v-if="manualPickMaterials.length" class="frontline-manual-pick">
          <label v-for="m in manualPickMaterials" :key="m.materialId">{{ m.materialName }} · 手工领料批号
            <el-select v-model="manualPickLots[String(m.materialId)]" multiple :teleported="false" placeholder="选择本次使用的批号">
              <el-option v-for="lot in m.batchCodes" :key="lot" :value="lot" :label="lot" />
            </el-select>
          </label>
        </div>
        <p data-production-submit-confirmation-message :class="{ 'internal-reporting': internalReporting }">
          {{ productionFormalSubmitConfirmationText }}
        </p>
      <template #footer="{ confirm, pending }">
        <el-button data-production-submit-confirm-cancel :disabled="pending" @click="cancelProductionFormalSubmitConfirmation">取消</el-button>
        <el-button type="primary" data-production-submit-confirm-accept :loading="pending" @click="confirm">确认提交</el-button>
      </template>
    </ElectronicSignatureDialog>

    <Teleport to="body" :disabled="isProductionFullscreen">
    <div
      v-if="productionSubmitSuccessOpen && !isPqcMode"
      class="frontline-production-submit-success-modal"
      data-production-submit-success-dialog
      role="dialog"
      aria-modal="true"
      aria-labelledby="frontlineProductionSubmitSuccessTitle"
    >
      <section class="frontline-production-submit-success-dialog">
        <Icon
          icon="ep:circle-check-filled"
          :size="96"
          class="frontline-production-submit-success-icon"
          aria-hidden="true"
        />
        <div class="frontline-production-submit-success-copy">
          <h3 id="frontlineProductionSubmitSuccessTitle">提交成功</h3>
          <p data-production-submit-success-message>{{ productionSubmitSuccessText }}</p>
        </div>
        <button
          type="button"
          data-production-submit-success-continue
          @click="closeProductionSubmitSuccessDialog"
        >
          <Icon icon="ep:right" :size="32" aria-hidden="true" />
          {{ productionSubmitReadPending ? '关闭回执，查看数量核验状态' : '继续报工' }}
        </button>
      </section>
    </div>

    </Teleport>

    <div
      v-if="activeProductionClearanceConfirmation && !isPqcMode"
      class="frontline-production-clearance-confirmation-modal"
      data-production-clearance-confirmation-dialog
      role="dialog"
      aria-modal="true"
      aria-labelledby="frontlineProductionClearanceConfirmationTitle"
      @click.self="closeProductionClearanceConfirmationDetail"
    >
      <section class="frontline-production-clearance-confirmation-dialog">
        <header class="frontline-production-clearance-confirmation-header">
          <span>清场确认</span>
          <h3 id="frontlineProductionClearanceConfirmationTitle">
            {{ activeProductionClearanceConfirmation.label }}
          </h3>
        </header>
        <p data-production-clearance-confirmation-description>
          {{ activeProductionClearanceConfirmation.description }}
        </p>
        <button
          type="button"
          data-production-clearance-confirmation-close
          @click="closeProductionClearanceConfirmationDetail"
        >
          知道了
        </button>
      </section>
    </div>

    <div
      v-if="activePicker && (isPqcMode || activePicker !== 'employee')"
      class="frontline-picker picker"
      :data-pqc-process-picker="isPqcMode ? '' : undefined"
      :aria-label="activePicker === 'order' ? '选择活跃订单' : undefined"
      :class="{
        'frontline-picker--production-order': activePicker === 'order' || activePicker === 'process'
      }"
      @click.self="closePicker"
    >
      <section class="frontline-picker__card picker-card">
        <div class="frontline-picker__heading">
          <h3 class="frontline-picker__title picker-title">
            {{ activePicker === 'order' ? '选择订单' : activePicker === 'process' ? '选择工序' : '选择员工' }}
          </h3>
          <input
            v-if="activePicker === 'order'"
            ref="activeOrderSearchInputRef"
            v-model="activeOrderKeyword"
            class="frontline-picker__order-search"
            type="search"
            :data-frontline-production-order-search-input="!isPqcMode ? '' : undefined"
            :data-pqc-order-search-input="isPqcMode ? '' : undefined"
            aria-label="输入生产订单号或批次号筛选活跃订单"
            placeholder="输入生产订单号或批次号"
            autocomplete="off"
            spellcheck="false"
            @keydown.enter="handleActiveOrderSearchEnter"
          />
          <el-button
            v-if="activePicker === 'order' && isPqcMode"
            :loading="deviceState.loadingActiveOrders"
            @click="refreshPqcOrderPicker"
          >刷新待检订单</el-button>
          <button
            class="frontline-picker__close picker-close"
            type="button"
            @click="closePicker"
          >
            返回
          </button>
        </div>
        <UnifiedListTemplate
          v-if="activePicker === 'order'"
          class="frontline-picker__order-list unified-list-template--contained"
          :table-key="isPqcMode ? 'mes.pro.feedback.pqc-order-picker' : 'mes.pro.feedback.production-order-picker'"
          :rows="pickerOptions"
          :show-query-form="false"
          :show-column-settings="false"
        >
          <template #table="{ rows }">
            <el-table
              v-loading="deviceState.loadingActiveOrders"
              scrollbar-always-on
              :data="rows"
              row-key="key"
              height="100%"
              border
              stripe
              highlight-current-row
              :current-row-key="pickerOptions.find((option) => option.active)?.key"
            >
              <template #empty>
                <span :data-pqc-order-empty-state="isPqcMode ? '' : undefined" aria-live="polite">{{ activeOrderPickerEmptyText }}</span>
              </template>
              <el-table-column label="生产订单号" prop="activeOrder.workOrderCode" min-width="260">
                <template #default="{ row }">
                  <span
                    class="frontline-picker__order-cell"
                    :data-frontline-production-order-option-code="!isPqcMode ? '' : undefined"
                    :data-pqc-order-option-code="isPqcMode ? '' : undefined"
                  >{{ row.activeOrder.workOrderCode || `订单ID：${row.activeOrder.workOrderId}` }}</span>
                </template>
              </el-table-column>
              <el-table-column label="批次号" prop="activeOrder.batchCode" min-width="240">
                <template #default="{ row }">
                  <span
                    class="frontline-picker__order-cell"
                    :data-frontline-production-order-option-batch="!isPqcMode ? '' : undefined"
                    :data-pqc-order-option-batch="isPqcMode ? '' : undefined"
                  >{{ row.activeOrder.batchCode || '批次号缺失' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="项目代码" prop="activeOrder.dccProjectCode" min-width="160">
                <template #default="{ row }">
                  <span
                    class="frontline-picker__order-cell"
                    :data-frontline-production-order-option-project-code="!isPqcMode ? '' : undefined"
                    :data-pqc-order-option-project-code="isPqcMode ? '' : undefined"
                  >{{ row.activeOrder.dccProjectCode === undefined ? '接口未返回项目代码' : row.activeOrder.dccProjectCode === null ? '未绑定项目代码' : row.activeOrder.dccProjectCode }}</span>
                </template>
              </el-table-column>
              <el-table-column label="产品" prop="activeOrder.productName" min-width="220">
                <template #default="{ row }">
                  <span class="frontline-picker__order-cell" :data-pqc-order-option-product="isPqcMode ? '' : undefined">{{ row.activeOrder.productName }}</span>
                </template>
              </el-table-column>
              <el-table-column label="数量（支）" prop="activeOrder.quantity" width="120" align="right">
                <template #default="{ row }">
                  <span :data-pqc-order-option-quantity="isPqcMode ? '' : undefined">{{ row.activeOrder.readBlocked && row.activeOrder.quantity == null ? '未知' : formatProductionQuantity(row.activeOrder.quantity) }}</span>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isPqcMode"
                label="生产进度"
                prop="activeOrder.productionProgressPercent"
                width="154"
                fixed="right"
              >
                <template #default="{ row }">
                  <PqcProductionProgress
                    :key="row.activeOrder.activeOrderId"
                    :order="row.activeOrder"
                    :percent-label="formatOrderPickerProgress(null, null, row.activeOrder.productionProgressPercent)"
                  />
                </template>
              </el-table-column>
              <el-table-column
                :label="isPqcMode ? '检验进度' : '生产进度'"
                :prop="isPqcMode ? 'activeOrder.inspectionProgressPercent' : 'activeOrder.productionProgressPercent'"
                :fixed="isPqcMode ? 'right' : false"
                width="130"
                align="right"
                :formatter="formatOrderPickerProgress"
              />
              <el-table-column label="操作" :width="isPqcMode ? 108 : 220" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button
                    type="primary"
                    link
                    :data-frontline-production-order-option="!isPqcMode ? 'true' : undefined"
                    :data-pqc-order-option="isPqcMode ? 'true' : undefined"
                    :disabled="row.activeOrder.readBlocked"
                    :title="row.activeOrder.readBlockReason"
                    :aria-label="`选择生产订单 ${row.activeOrder.workOrderCode}，批次号 ${row.activeOrder.batchCode || '批次号缺失'}`"
                    @click="row.onClick()"
                  >选择</el-button>
                  <p v-if="row.activeOrder.readBlocked" class="frontline-picker__order-blocked-reason" role="status">暂不可填写：{{ row.activeOrder.readBlockReason }}</p>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </UnifiedListTemplate>
        <UnifiedListTemplate
          v-else-if="activePicker === 'process'"
          class="frontline-picker__order-list unified-list-template--contained"
          :table-key="isPqcMode ? 'mes.pro.feedback.pqc-process-picker' : 'mes.pro.feedback.production-process-picker'"
          :rows="pickerOptions"
          :show-query-form="false"
          :show-column-settings="false"
        >
          <template #table="{ rows }">
            <el-table
              v-loading="deviceState.loadingProcesses"
              class="frontline-picker__process-table"
              scrollbar-always-on
              :data="rows"
              row-key="key"
              height="100%"
              border
              stripe
              highlight-current-row
              :current-row-key="pickerOptions.find((option) => option.active)?.key"
            >
              <template #empty><span role="status" aria-live="polite">{{ pickerStatusText }}</span></template>
              <el-table-column label="订单号" min-width="110">
                <template #default><span class="frontline-picker__order-cell">{{ selectedActiveOrder?.workOrderCode }}</span></template>
              </el-table-column>
              <el-table-column label="批号" min-width="94">
                <template #default><span class="frontline-picker__order-cell">{{ selectedActiveOrder?.batchCode || '批次号缺失' }}</span></template>
              </el-table-column>
              <el-table-column label="工序名称" prop="label" min-width="96" />
              <el-table-column label="已完成（支）" prop="processSummary.completed" min-width="106" align="right">
                <template #default="{ row }">
                  <span :style="{ color: getProcessCompletedColor(row.processSummary) }">{{ displayDecimal(row.processSummary.completed) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="总损耗（支）" prop="processSummary.loss" :formatter="decimalColumn" min-width="106" align="right" />
              <el-table-column label="总量（支）" prop="processSummary.total" :formatter="decimalColumn" min-width="94" align="right" />
              <el-table-column :label="isPqcMode ? '检验进度' : '生产进度'" prop="processSummary.progress" min-width="72" align="right" />
              <el-table-column label="操作" width="68" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button
                    type="primary"
                    link
                    :data-frontline-production-process-option="!isPqcMode ? row.key : undefined"
                    :data-pqc-process-option="isPqcMode ? row.key : undefined"
                    :data-pqc-fill-status="row.pqcFillStatus"
                    :data-production-quantity-status="row.productionQuantityStatus"
                    :aria-label="row.label"
                    @click="row.onClick()"
                  >选择</el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </UnifiedListTemplate>

      </section>
    </div>
    </div>
    <ElectronicSignatureDialog
      v-model="pqcRoundVisible"
      v-model:credential="pqcRoundCredential"
      :title="pqcRoundTitle"
      :append-to-body="!isPqcFullscreen"
      :signature="pqcRoundFields"
      :signing="pqcRoundOperation.mode === 'SUBMITTED'"
      :context-key="pqcRoundContext"
      :input-disabled="pqcRoundOperation.mode === 'SUBMITTED' && !pqcRoundOperation.targetTaskId"
      :confirm-action="executePqcRoundOperation"
      :confirm-label="pqcRoundOperation.mode === 'SUBMITTED' ? '签名并更正' : '确认调整'"
      :loading="pqcPatrolRoundCreating"
      auto-confirm-pin
      data-pqc-round-operation
    >
      <div class="pqc-round-operation-dialog">
        <p v-if="pqcRoundOperation.mode === 'CANCEL'">仅可撤销整轮均未提交的巡检。撤销后可恢复，当前页面草稿保留，后续轮次不改号。</p>
        <p v-else-if="pqcRoundOperation.mode === 'RESTORE'">恢复后可继续填写本轮工序，保留原轮号和创建时间，其他轮次不变。</p>
        <template v-else>
          <label v-if="pqcRoundOperation.mode === 'SUBMITTED'">源工序（第 {{ pqcRoundOperation.roundNo }} 轮）
            <select
              v-model="pqcRoundOperation.sourceTaskId" aria-label="更正源工序" :disabled="pqcPatrolRoundCreating"
              @change="pqcRoundOperation.targetTaskId = undefined">
              <option :value="undefined">请选择工序</option>
              <option v-for="{ task, process } in pqcRoundCorrectionSources" :key="task.pqcTaskId" :value="task.pqcTaskId">{{ process.qaProcessName }} · {{ task.taskStatus === 'CONFIRMED' ? '已确认' : '已提交' }}</option>
            </select>
          </label>
          <p v-if="pqcRoundOperationSource">{{ pqcRoundOperationSource.process.qaProcessName }} · 第 {{ pqcRoundOperationSource.task.roundNo }} 轮</p>
          <label>目标轮次
            <select v-model="pqcRoundOperation.targetTaskId" aria-label="目标巡检轮次" :disabled="pqcPatrolRoundCreating">
              <option :value="undefined">请选择空白待检轮次</option>
              <option v-for="{ task } in pqcRoundOperationTargets" :key="task.pqcTaskId" :disabled="pqcTouchedTaskIds.has(task.pqcTaskId)" :value="task.pqcTaskId">第 {{ task.roundNo }} 轮{{ pqcTouchedTaskIds.has(task.pqcTaskId) ? '（已有草稿，不能覆盖）' : '' }}</option>
            </select>
          </label>
          <p>仅调整这道工序，其他工序保持原轮次。目标已有内容时禁止覆盖。</p>
          <p v-if="pqcRoundOperation.mode === 'SUBMITTED'">实际完成时间可选，仅用于本次更正。原巡检内容和提交时间保持不变。已复核或他人的记录须由有权限的 PQC 组长更正。</p>
        </template>
        <p v-if="pqcRoundOperation.error" role="alert" class="pqc-round-operation-error">{{ pqcRoundOperation.error }}</p>
      </div>
    </ElectronicSignatureDialog>
  </section>
</template>

<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { ElMessage } from 'element-plus'
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import FrontlinePqcSampleResults from './FrontlinePqcSampleResults.vue'
import { decimalColumn, displayDecimal } from '@/utils/decimalDisplay'
import { createSecureUuid } from '@/utils/uuid'
import {
  batchInterruption, beginProductionWrite, finishProductionWrite, isUncertainWrite,
  readResultDraft, writeResultDraft, receiptQuery, type ProductionReceiptQuery, type ResultDraft
} from './frontlineRecovery'
import { useTagsView } from '@/hooks/web/useTagsView'
import { useTagsViewStore } from '@/store/modules/tagsView'
import { formatParameterRanges, inParameterRanges, parameterReadingError } from '../shared/parameterRanges'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { signatureRecordSignedAt } from '@/views/signature-governance/components/signatureRecordEvidence'
import { createSignature, type SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
import { useWorkflowInteractionLog } from '@/views/mes/pro/processpool/workflowInteractionLog'
import { ALL_PQC_RANGES } from '@/views/mes/pro/processpool/qaBatchRanges'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard, createFormalWriteReceiptState } from '@/store/modules/approvalCenterInvalidationState'
import { cloneDeep, isEqual } from 'lodash-es'
const approvalInvalidation = useApprovalCenterInvalidationStore()
import InputLossEditor from './InputLossEditor.vue'
import { captureInputLosses, OTHER_INPUT_LOSS, type InputLossDraft } from './inputLoss'
import FrontlineReturnCorrectionPanel from './FrontlineReturnCorrectionPanel.vue'
import { useEmitt } from '@/hooks/web/useEmitt'
import { MES_OUTPUT_RULES_RECALCULATED } from '../shared/scheduleEvents'
import EmployeeSignaturePasswordDialog from './EmployeeSignaturePasswordDialog.vue'
import { listOwnReturns } from '@/api/mes/pro/processpool/frontlineReturnCorrection'
import { submitReturnedPqcInspection } from '@/api/mes/pro/feedback/pqcReturnedSubmission'
import { useInternalReporting } from '@/hooks/web/useInternalReporting'
import type { InternalProcessMapping } from '@/api/mes/pro/route'
import { getPqcProcessFillStatus, getPqcProcessProgress } from './frontlinePqcProgress'
import { getProductionQuantityStatus, type ProductionQuantityStatus } from './frontlineProductionProgress'
import type { PqcProcessFillStatus } from './frontlinePqcProgress'
import { getPqcRowApproval, getPqcReviewLabel, getPqcReviewCounts } from './frontlinePqcReviewDisplay'
import FrontlinePqcInspectionTypeSelector from './FrontlinePqcInspectionTypeSelector.vue'
import FrontlinePqcNumericEntry from './FrontlinePqcNumericEntry.vue'
import FrontlinePqcSamplingDialog from './FrontlinePqcSamplingDialog.vue'
import { isPqcNumericValue } from './pqcNumericEntry'
import { fillMissingPqcChoiceValues } from './frontlinePqcBatchPass'
import PqcProductionProgress from './PqcProductionProgress.vue'
import PqcDailyInspectionDialog from './PqcDailyInspectionDialog.vue'
import type { PqcDailyInspectionRequest } from '@/api/mes/pro/feedback'
import { toDateTimeValue } from '@/utils/formatTime'
import { shallowRef } from 'vue'
import { checkPermi } from '@/utils/permission'
import { getTeamLeaderSubmissionDetail } from '@/api/mes/pro/processpool/teamLeader'
import FrontlineRejectedProduction from './FrontlineRejectedProduction.vue'
import { createReturnDraft, firstProductionReturn, isProductionReturnTask, matchProductionReturn, type PendingProductionReturn, type ProductionReturn, type ProductionReturnScope, type ReturnedMaterialProgress } from './productionRejectedReport'
const returnCorrectionPanel = ref<InstanceType<typeof FrontlineReturnCorrectionPanel>>()
import axios from 'axios'
import sopRequest from '@/config/axios'
import SopReader from '@/views/dcc/controlled-file/view/index.vue'
import { parseControlledFilePreviewMetadata, type ControlledFilePreviewMetadataVO } from '@/api/dcc/controlledFile/workflow'
import { localizeRequestError, toChineseErrorMessage } from '@/utils/errorMessage'
import { onBeforeRouteLeave, onBeforeRouteUpdate, type RouteLocationNormalizedLoaded } from 'vue-router'
import {
  FRONTLINE_FIELD_CODES,
  FRONTLINE_PQC_RESULTS,
  FRONTLINE_TEMPLATE_CODES,
  FrontlineTemplateApi,
  type FrontlineTemplateCode,
  type FrontlineTemplateDefinitionVO,
  type FrontlineTemplatePayloadReqVO,
  type FrontlineTemplatePayloadVO
} from '@/api/mes/pro/feedbackFrontlineTemplate'
import {
  ProFeedbackApi,
  type FrontlineActiveOrderVO,
  type FrontlineDeviceRouteProcessVO,
  type FrontlineEmployeeCandidateVO,
  type FrontlinePqcEquipmentOptionVO,
  type FrontlinePqcInspectionItemVO,
  type FrontlinePqcProcessVO,
  type FrontlinePqcItemResultSubmitReqVO,
  type FrontlinePqcInspectionSubmitReqVO,
  type FrontlinePqcInspectionSubmitRespVO,
  type FrontlinePqcInspectionRuleKey,
  type FrontlinePqcResultType,
  type FrontlinePqcTaskStatus,
  type FrontlinePqcTaskOptionVO,
  type FrontlineRuntimeDeviceVO,
  type FrontlineRuntimeDeviceParameterVO,
  type FrontlineRuntimeMaterialVO,
  type ProFrontlineDeviceParameterReadingReqVO,
  type ProFrontlineFeedbackSubmitRespVO,
  type ProFrontlineFeedbackSubmitReqVO,
  type ProFrontlineFeedbackMaterialReqVO,
  type ProFrontlineLossDetailReqVO,
  type ProFrontlineParameterStatus,
  type ProFrontlineSelectedDeviceReqVO
} from '@/api/mes/pro/feedback'
import { useUserStore } from '@/store/modules/user'
import { useAppStore } from '@/store/modules/app'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { preferencesEnabled, readPreference, rememberPreference } from '@/hooks/web/useOperationPreferences'
import { handoffNavigationContext, myHandoffs, type HandoffTask } from '@/api/mes/pro/handoff'
import { resolveActiveOrderHandoffTarget } from '@/utils/activeOrderHandoffNavigation'
import {
  buildFrontlineTemplatePayload,
  createFrontlineDefaultValues,
  resetFrontlineTemplateDraftForContext,
  resolveFrontlineContextKey,
  type FrontlineTemplateContext,
  type FrontlineTemplateDraft
} from './frontlineTemplate'
import {
  isExecutableFrontlinePqcTaskOption,
  resolveFrontlinePqcTaskInvalidFields,
  resolveFrontlinePqcTaskAvailabilityIssue
} from './frontlinePqcTaskAvailability'
import {
  FRONTLINE_PQC_NO_PENDING_ORDER_TEXT,
  FrontlinePqcStaleActiveOrderSelectionError,
  FrontlineProductionStaleActiveOrderSelectionError,
  applyFrontlineProductionActiveOrders,
  buildFrontlineActiveOrderPickerKey,
  clearFrontlinePqcSelectionIfUnavailable,
  createFrontlineDeviceEmployeeState,
  ensureFrontlineRuntimeConfig,
  invalidateFrontlinePqcProcessCacheForActiveOrder,
  isSameFrontlineActiveOrder,
  loadFrontlineProductionActiveOrders,
  loadFrontlinePqcActiveOrders,
  preloadFrontlineProductionRuntimeCache,
  preloadFrontlinePqcSwitchingCache,
  selectFrontlineProductionActiveOrder,
  selectFrontlineProcess,
  selectFrontlinePqcActiveOrder,
  selectFrontlinePqcProcess,
  switchFrontlineActualEmployee,
  switchFrontlinePqcActualEmployee
} from './frontlineDeviceEmployeeContext'

const pqcFields = createSignature()
const pqcRoundFields = createSignature()
const productionFields = createSignature()

type PickerType = 'order' | 'process' | 'employee'
type InspectionType = 'FIRST' | 'PATROL' | 'FINAL'
type PqcInspectionItemKey = string
type PqcChoiceResult = '合格' | '不合格'
type PqcQuantityField = 'inspectionQuantity' | 'scrapQuantity'
type ProductionDefectKey = string
type ProductionDeviceParameterKey = string
type ProductionDeviceParameterDraft = Record<ProductionDeviceParameterKey, number | string | boolean | undefined>
type ProductionDeviceMeteringValidityDraft = Record<string, boolean | undefined>
type ProductionClearanceConfirmationKey = 'workplace' | 'material' | 'cleaning'
type ProductionMaterialDraftState = {
  outputQuantity?: number
  defectQuantities: Record<ProductionDefectKey, number>
  selectedDeviceKey?: string
  selectedDeviceKeys: string[]
  deviceParameters: Record<string, ProductionDeviceParameterDraft>
  deviceMeteringValidity: ProductionDeviceMeteringValidityDraft
}
type ProductionMaterialDeviceDraftState = Pick<ProductionMaterialDraftState, 'selectedDeviceKey' | 'selectedDeviceKeys' | 'deviceParameters' | 'deviceMeteringValidity'>
type ProductionDeviceParameterValidationScope = Pick<
  ProFrontlineFeedbackMaterialReqVO,
  'materialName' | 'selectedDevices' | 'deviceParameterReadings'
>
type FrontlineEmployeeSwitchResult = {
  actualEmployeeId: number
  template?: {
    templateNo?: string
    templateType?: string
  }
}

const PQC_INSPECTION_TYPE_LABELS: Record<InspectionType, string> = {
  FIRST: '首检',
  PATROL: '巡检',
  FINAL: '末检'
}

const PQC_INSPECTION_RULE_ORDER: readonly FrontlinePqcInspectionRuleKey[] = [
  'FIRST',
  'PATROL',
  'FINAL'
]

const PQC_INSPECTION_RULE_TYPES: Record<FrontlinePqcInspectionRuleKey, InspectionType> = {
  FIRST: 'FIRST',
  PATROL: 'PATROL',
  FINAL: 'FINAL'
}

const PQC_INSPECTION_RULE_LABELS: Record<FrontlinePqcInspectionRuleKey, string> = {
  FIRST: PQC_INSPECTION_TYPE_LABELS.FIRST,
  PATROL: '巡检',
  FINAL: PQC_INSPECTION_TYPE_LABELS.FINAL
}

const FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS: readonly ProductionClearanceConfirmationItem[] = [
  {
    key: 'workplace',
    label: '清场',
    description:
      '工作场所无上批遗留的产品、文件或与本批产品生产无关的物料、工具；墙面、地面、天花板、灯具等环境清洁应符合《INT/PD/6.4工作环境控制程序》。具体清场标准及内容依据《INT/GL/7.5.8-03清场管理制度》执行。'
  },
  {
    key: 'material',
    label: '物料',
    description: '所有的物料转移到指定的区域存放并标识。'
  },
  {
    key: 'cleaning',
    label: '清洁',
    description:
      '按《INT/GL/7.5.8-03清场管理制度》、《INT/PD/6.4工作环境控制程序》规程执行清洁设备、工器具及环境。'
  }
]

const createDefaultProductionClearanceConfirmations = () =>
  Object.fromEntries(
    FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS.map((confirmation) => [confirmation.key, true])
  ) as Record<ProductionClearanceConfirmationKey, boolean>

interface FrontlinePickerOption {
  key: string
  label: string
  active: boolean
  pqcFillStatus?: PqcProcessFillStatus
  productionQuantityStatus?: ProductionQuantityStatus
  activeOrder?: FrontlineActiveOrderVO
  processSummary?: { completed: string; loss: string; total: string; progress: string }
  onClick: () => void | Promise<void>
}

interface ProductionDefectOption {
  key: ProductionDefectKey
  reasonId: number | string
  reasonCode: string
  label: string
}

interface ProductionMaterialOption extends FrontlineRuntimeMaterialVO {
  key: string
}

interface ProductionDeviceCard {
  key: string
  deviceId: number | string
  deviceCode?: string
  deviceName?: string
  label: string
  deviceGroupKey: string
  selectionMode: 'SINGLE' | 'MULTIPLE'
  parameters: FrontlineRuntimeDeviceParameterVO[]
}

interface ProductionSelfCheckNarrative {
  title: string
  standard: string
  inspectionMethods: readonly string[]
}

const PRESSURE_PUMP_DETECTION_DEVICE_CODE = 'G01143'
const PRESSURE_PUMP_DETECTION_PROCESS_KEYWORD = '检测'
const PRODUCTION_DEVICE_METERING_VALIDITY_PARAMETER_CODES = new Set([
  'METERING_VALID',
  'METERING_VALIDITY_WITHIN_PERIOD'
])
const PRESSURE_PUMP_DETECTION_SELF_CHECK_NARRATIVE: ProductionSelfCheckNarrative = {
  title: '生产自检',
  standard: '压力泵整体外观无黑点、杂质、花纹、划痕等外观缺陷；气密性检测合格。',
  inspectionMethods: [
    '外观检测方法：对组装完成的球囊扩张压力泵产品进行外观检测，目测压力泵内无异物，仔细检测。',
    '气密性检测方法：',
    '1、低压检验：将整体组装检测合格的压力泵装在气密性检测工装上，通过长脚接头接上8atm气源，打开气源，观察压力表指针，应可以匀速指示到测试压力值，不应有升压缓慢或直接从低压跳到8atm现象，撤掉气源后，压力表应可以迅速回零；',
    '高压检测：将低压检测合格的压力泵装到气密性检测工装上，通用长脚接头接上30atm气源，打开气源，观察压力表应能匀速上升到指定压力，到达最大压力后10s内压力表指针应无跳压、降压的现象，撤掉气源后，压力表应可以迅速回零'
  ]
}

interface ProductionClearanceConfirmationItem {
  key: ProductionClearanceConfirmationKey
  label: string
  description: string
}

interface PqcInspectionItem {
  key: PqcInspectionItemKey
  itemName: string
  label: string
  type: 'number' | 'choice'
  inspectionMethod: string
  standardText: string
  inspectionTool: string | null
  samplingPlanText: string | null
  plannedInspectionQuantity?: number
  firstInspectionQuantity?: number
  finalInspectionQuantity?: number
  samplingEvidence?: FrontlinePqcInspectionItemVO['samplingEvidence']
  resultType: FrontlinePqcResultType
  standardLowerLimit?: number | string
  standardUpperLimit?: number | string
  standardUnit: string
  standardPrecision?: number
  equipmentRequired: boolean
  equipmentOptions: FrontlinePqcEquipmentOptionVO[]
  lastSelectedEquipmentId?: number
  lastSelectedEquipmentNumber?: string
  unit: string
  step: number
}

interface PqcItemSelection {
  equipmentSelectionExplicit?: boolean
  selectedEquipmentId?: number
  selectedEquipmentNumber?: string
}

interface PqcRouteInspectionRow {
  inspectionDay?: string
  dailySource?: PqcTaskOptionSnapshot
  outsideBatchRange: boolean
  approval: ReturnType<typeof getPqcRowApproval>
  rowKey: string
  ruleKey: FrontlinePqcInspectionRuleKey
  process: FrontlinePqcProcessVO
  item: PqcInspectionItem
  taskOption?: PqcTaskOptionSnapshot
  isApplicable: boolean
}

interface PqcResolvedEquipmentSelection {
  selection: PqcItemSelection
  selectedOption?: FrontlinePqcEquipmentOptionVO
  customEquipmentText?: string
}

type PqcTaskDraftKey = string

interface PqcTaskDraftState {
  inspectionQuantity?: number
  scrapQuantity?: number
  itemQuantities?: Record<string, number>
}

type PqcTaskOptionSnapshot = FrontlinePqcTaskOptionVO & {
  inspectionType: InspectionType
  inspectionItems: NonNullable<FrontlinePqcTaskOptionVO['inspectionItems']>
}

const props = withDefaults(defineProps<{ mode?: 'production' | 'pqc' }>(), {
  mode: 'production'
})
// Immediate watchers below read the mode during setup, before the panel is mounted.
const isPqcMode = computed(() => props.mode === 'pqc')

const message = useMessage()
// 有正式回执后的提醒不属于校验拦截，仍保留原警告样式。
const showSubmittedWarning = (content: string) =>
  ElMessage.warning({ message: content, customClass: 'workflow-submitted-warning' })
const workflowLog = useWorkflowInteractionLog(() => props.mode === 'pqc' ? 'PQC' : 'PRODUCTION')

const FRONTLINE_OTHER_OPTION_VALUE = '__FRONTLINE_OTHER__'
const FRONTLINE_OTHER_OPTION_LABEL = '其他'
const FRONTLINE_VISUAL_INSPECTION_VALUE = '__FRONTLINE_VISUAL_INSPECTION__'
const FRONTLINE_VISUAL_INSPECTION_LABEL = '目测'

const PARAMETER_AUDIT_REASON_TEXT = {
  DEVICE_ID_MISSING: '参数读数缺少设备',
  PARAMETER_CODE_MISSING: '参数读数缺少参数编码',
  SELECTED_DEVICE_ID_MISSING: '本次报工未确定所选设备',
  DEVICE_MISMATCH: '参数读数设备与所选设备不一致',
  DUPLICATE_PARAMETER: '同一设备参数存在重复读数',
  RULE_NOT_FOUND: '冻结标准中找不到对应参数',
  CONTEXT_MISMATCH: '参数快照与本次报工上下文不一致',
  SNAPSHOT_MISSING_LEGACY: '历史订单缺少参数冻结快照',
  SNAPSHOT_HASH_MISMATCH: '参数冻结快照完整性校验失败'
} as const

const showParameterAuditWarning = (submitResult: ProFrontlineFeedbackSubmitRespVO) => {
  const unresolvedItems = submitResult.auditItems.filter(
    (item) => item.resolutionStatus === 'UNRESOLVED'
  )
  if (!unresolvedItems.length) {
    return
  }
  const warnings = unresolvedItems.map((item) => {
    const reasonCode = item.reasonCode
    if (!reasonCode || !(reasonCode in PARAMETER_AUDIT_REASON_TEXT)) {
      throw new Error(`未知设备参数审计原因：${reasonCode || 'EMPTY'}`)
    }
    const reason = PARAMETER_AUDIT_REASON_TEXT[reasonCode as keyof typeof PARAMETER_AUDIT_REASON_TEXT]
    return item.materialName ? `${item.materialName}：${reason}` : reason
  })
  showSubmittedWarning(`报工已成功，设备参数需复核：${[...new Set(warnings)].join('；')}`)
}
const route = useRoute()
const router = useRouter()
const tagsView = useTagsView()
const tagsViewStore = useTagsViewStore()
const refreshCurrentPage = async () => {
  if (!isPqcMode.value) return tagsView.refreshPage(route)
  const epoch = initialHandoffEpoch
  try {
    await refreshPqcActiveOrdersAndEnsureSelection()
  } catch (error) {
    if (epoch === initialHandoffEpoch && route.path === frontlinePagePath) showFrontlineError(error)
  }
}
const frontlinePagePath = route.path
const pqcRouteContextFullPath = ref(route.fullPath)
let deactivatedPqcRouteFullPath: string | undefined
watch(() => route.fullPath, (fullPath) => {
  if (route.path === frontlinePagePath) pqcRouteContextFullPath.value = fullPath
}, { flush: 'sync' })
watch(
  [() => returnCorrectionPanel.value, () => JSON.stringify(route.query)],
  async ([panel]) => {
    if (route.path === frontlinePagePath && !isPqcMode.value && panel && route.query.returnTaskId !== undefined) {
      await (panel as InstanceType<typeof FrontlineReturnCorrectionPanel>).openTask(route.query)
    }
  },
  { immediate: true, flush: 'post' }
)
const userStore = useUserStore()
const appStore = useAppStore()
const hasReturnNotification = computed(() => !isPqcMode.value && route.query.returnTaskId !== undefined)
// Initial handoffs and own-return tasks have separate formal navigation contracts.
const initialHandoffTask = ref<HandoffTask>()
const initialHandoffPqcRound = ref<{ inspectionType: string; roundNo: number }>()
const initialHandoffLoading = ref(false)
const initialHandoffInvalid = ref(false)
let initialHandoffEpoch = 0
let initialHandoffPageMounted = false
const hasInitialHandoffQuery = computed(() => route.query.handoffTaskId !== undefined && route.query.returnTaskId === undefined)
const isPqcSpecificTaskEntry = computed(() => hasInitialHandoffQuery.value || route.query.returnTaskId !== undefined)
const isInitialHandoffBlocked = computed(() => hasInitialHandoffQuery.value && (
  initialHandoffLoading.value || initialHandoffInvalid.value || !initialHandoffTask.value ||
  String(deviceState.selectedActiveOrder?.activeOrderId) !== String(initialHandoffTask.value.activeOrderId) ||
  (isPqcMode.value && (!initialHandoffPqcRound.value || !deviceState.selectedProcess ||
    !getPqcTaskOptions(deviceState.selectedProcess as FrontlinePqcProcessVO).some(option =>
      String(option.pqcTaskId) === String(activePqcTaskOptionId.value) &&
      option.inspectionType === initialHandoffPqcRound.value?.inspectionType &&
      option.roundNo === initialHandoffPqcRound.value?.roundNo)))
))

const catalog = ref<FrontlineTemplateDefinitionVO[]>([])
const frontlineInitializing = ref(true)
const payloadLoading = ref(false)
const payloadPreview = ref<FrontlineTemplatePayloadVO>()
const submitConfirmationOpen = ref(false)
const productionSubmitSuccessOpen = ref(false)
const frontlineErrorMessage = ref('')
const ProductionQuantityInputError = class extends Error {}
const isProductionQuantityInputError = ref(false)
const GENERIC_FRONTLINE_ERROR_MESSAGES = new Set([
  '系统异常',
  '操作失败,系统异常!',
  '操作失败，系统异常！'
])
const isGenericFrontlineErrorMessage = (message: string) =>
  GENERIC_FRONTLINE_ERROR_MESSAGES.has(message.trim())
const resolveFrontlineErrorMessageCandidate = (value: unknown): string | undefined => {
  if (typeof value === 'string') {
    return value.trim() || undefined
  }
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    return undefined
  }
  const record = value as Record<string, unknown>
  return [
    record.msg,
    record.message,
    record.errorMessage,
    record.detail,
    record.reason,
    record.data
  ].map(resolveFrontlineErrorMessageCandidate)
    .find((candidate): candidate is string => Boolean(candidate))
}
const resolveErrorMessage = (error: unknown, failureLabel = '提交失败', systemErrorHint?: string) => {
  const record = error as {
    details?: unknown
    msg?: unknown
    message?: unknown
    response?: { data?: unknown }
  }
  const candidates = [
    resolveFrontlineErrorMessageCandidate(record?.details),
    resolveFrontlineErrorMessageCandidate(record?.response?.data),
    resolveFrontlineErrorMessageCandidate(record?.msg),
    resolveFrontlineErrorMessageCandidate(record?.message),
    resolveFrontlineErrorMessageCandidate(error)
  ].filter((candidate): candidate is string => Boolean(candidate))
  const specificMessage = candidates.find((candidate) => !isGenericFrontlineErrorMessage(candidate))
  if (specificMessage) {
    if (/\.selectedEquipment\b/.test(specificMessage)) {
      return '检验器具与当前规程不一致，请刷新后核对检验设备。若页面只显示目测，请联系组长核对规程。'
    }
    if (/检验结果不符合正式合同/.test(specificMessage)) {
      return '检验结果与当前规程不一致，请核对检验项目、数量和逐支明细。'
    }
    if (specificMessage.includes('检验任务身份与提交上下文不一致')) {
      return '本次填写与当前检验任务不一致，请刷新并重新选择订单和检验项目。'
    }
    if (specificMessage.includes('设备账号上下文不完整或不一致')) {
      return '设备账号信息不完整或不一致，请核对当前登录账号和设备。'
    }
    if (specificMessage.includes('一线提交身份上下文缺少必填字段')) {
      return '提交信息不完整，请重新选择订单、工序和员工后再签名。'
    }
    return toChineseErrorMessage(specificMessage)
  }
  const genericMessage = candidates.find((candidate) => isGenericFrontlineErrorMessage(candidate))
  if (genericMessage) {
    if (systemErrorHint) return systemErrorHint
    return `${failureLabel}：系统未返回具体原因，请联系组长核对订单和工序。`
  }
  return failureLabel
}
const productionReceiptErrorMessage = (error: unknown, readError: unknown) => {
  const reason = resolveErrorMessage(error, '报工未收到确认', '系统处理报工时出现异常').replace(/。$/, '')
  const receipt = resolveErrorMessage(readError, '未能读取报工记录', '系统查询报工记录时出现异常').replace(/。$/, '')
  return `报工结果待核实，已禁止重复提交。${reason}。核对结果：${receipt}。请点击“核对原报工”。若仍无法确认，请组长按订单、工序和提交时间核对记录，并联系管理员排查。`
}
let frontlineQuantityErrorKey: string | undefined
const showFrontlineError = (error: unknown, quantityKey?: string) => {
  frontlineQuantityErrorKey = quantityKey
  isProductionQuantityInputError.value = error instanceof ProductionQuantityInputError
  frontlineErrorMessage.value = resolveErrorMessage(error)
  workflowLog.blocked(frontlineErrorMessage.value)
}
const clearFrontlineError = () => {
  frontlineQuantityErrorKey = undefined
  frontlineErrorMessage.value = ''
  isProductionQuantityInputError.value = false
}
const productionFormalSubmitConfirmationText = ref('')
const productionSignaturePassword = ref('')
const createProductionSubmitDraftKey = () =>
  `draft-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
const FRONTLINE_PRODUCTION_IDEMPOTENCY_KEY_MAX_LENGTH = 128
const productionSubmitDraftKey = ref(createProductionSubmitDraftKey())
const quantityDraftId = ref<number>()
const quantityDraftMessage = ref('')
let productionFormalSubmitConfirmationResolver: ((fields: SignatureFields | false) => void) | undefined
const activePicker = ref<PickerType>()
const activeOrderSelectionLoading = ref(false)
const activeOrderKeyword = ref('')
const activeOrderSearchInputRef = ref<HTMLInputElement>()
const deviceState = reactive(createFrontlineDeviceEmployeeState())
const employeeTemplateCode = ref<FrontlineTemplateCode>()
const frontlinePanelRef = ref<HTMLElement>()
const isPqcFullscreen = ref(false)
const samplingStandardDialog = ref<InstanceType<typeof FrontlinePqcSamplingDialog>>()
const isProductionFullscreen = ref(false)
const productionFullscreenActionText = computed(() =>
  isProductionFullscreen.value ? '退出全屏' : '全屏'
)

const expectedTemplateCode = computed<FrontlineTemplateCode>(() =>
  props.mode === 'pqc'
    ? FRONTLINE_TEMPLATE_CODES.PQC_SIMPLIFIED
    : FRONTLINE_TEMPLATE_CODES.PRODUCTION_SIMPLIFIED
)

const context = reactive<FrontlineTemplateContext>({
  templateCode: expectedTemplateCode.value
})

const draft = reactive<FrontlineTemplateDraft>({
  fieldValues: createFrontlineDefaultValues(context.templateCode)
})

const submittedProductionQuantity = ref<number | undefined>()
const productionDefectDraft = reactive<Record<ProductionDefectKey, number>>({})

const productionMaterialDrafts = reactive<Record<string, ProductionMaterialDraftState>>({})
const productionMaterialScopeConfirmed = ref(false)
const productionMaterialLastDeviceDrafts = reactive<Record<string, ProductionMaterialDeviceDraftState>>({})
const PRODUCTION_MATERIAL_DEVICE_MEMORY_STORAGE_PREFIX = 'mes.frontline.production-device-memory.v1'
const selectedProductionMaterialKey = ref<string>()
const selectedProductionDeviceKey = ref<string>()
const selectedProductionDeviceKeys = ref<string[]>([])
const deviceParameterDraft = reactive<Record<string, ProductionDeviceParameterDraft>>({})
const deviceMeteringValidityDraft = reactive<ProductionDeviceMeteringValidityDraft>({})
const productionClearanceConfirmationDraft = reactive<Record<ProductionClearanceConfirmationKey, boolean>>(
  createDefaultProductionClearanceConfirmations()
)
const activeProductionClearanceConfirmationKey = ref<ProductionClearanceConfirmationKey>()

const pqcDraft = reactive({
  inspectionType: undefined as InspectionType | undefined,
  patrolRound: undefined as number | undefined,
  inspectionQuantity: undefined as number | undefined,
  scrapQuantity: undefined as number | undefined
})

const pqcTaskDrafts = reactive<Record<PqcTaskDraftKey, PqcTaskDraftState>>({})
const activePqcFacts = shallowRef<{ item: PqcInspectionItem; regulationCode?: string; rowKey: string }>()
const selectedPqcInspectionKey = ref<PqcInspectionItemKey>()
const selectedPqcInspectionRuleKey = ref<FrontlinePqcInspectionRuleKey>()
const selectedPqcPatrolRound = ref<number>()
// 任务日期取自订单已生成的任务，浏览和刷新都不使用系统日期建单。
const selectedPqcBusinessDate = ref('')
const selectedPqcDailyProcessIds = ref<Set<number>>(new Set())
const pqcSetupExpandedPanels = ref<string[]>([])
const pqcPatrolRoundCreating = ref(false)
// Lock interactions during sampling without toggling every button's disabled appearance.
const pqcSamplingPreviewPending = ref(false)
const pqcTouchedTaskIds = reactive(new Set<number>())
const pqcRoundVisible = ref(false)
const pqcRoundCredential = ref('')
const pqcRoundOperation = reactive({ mode: 'DRAFT' as 'DRAFT' | 'SUBMITTED' | 'CANCEL' | 'RESTORE',
  roundNo: 0, sourceTaskId: undefined as number | undefined, targetTaskId: undefined as number | undefined,
  businessDate: '', error: '' })
const markPqcTaskTouched = (taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  if (taskOption?.pqcTaskId) pqcTouchedTaskIds.add(taskOption.pqcTaskId)
}

const activePqcTaskOptionId = ref<number>()
const pqcRowSignatureTaskId = ref<number>()
const pqcBatchSignatureTaskIds = ref<number[]>([])
const pqcBatchSignedCount = ref(0)
const pqcBatchSelectionMode = ref(false)
const pqcBatchSelectedTaskIds = ref<number[]>([])
const pqcBatchSelectedProcessCount = ref(0)
const pqcBatchSignatureValidating = ref(false)
const pqcInspectionTableRef = ref<{
  $el: HTMLElement
  clearSelection: () => void
  toggleRowSelection: (row: PqcRouteInspectionRow, selected: boolean) => void
}>()
const pqcEmptyInspectionQuantities = reactive(new Set<string>())
// 切换签名任务会重绘表格。键入值只用于显示，签署和样本计算仍取保存成功的数量。
const pqcPatrolQuantityInputs = reactive(new Map<string, string>())
const pqcPatrolQuantitySavingKeys = reactive(new Set<string>())
const pqcMissingInspectionCell = ref<{
  taskId: number
  itemKey: PqcInspectionItemKey
  itemName: string
  field: 'quantity' | 'result' | 'equipment'
}>()
const activePqcResultDetail = ref<PqcRouteInspectionRow>()
const pqcResultDetailValues = ref<string[]>([])
const pqcPieceValues = reactive<Record<string, string[]>>({})
const pqcNumericDraftValues = reactive<Record<string, string[]>>({})
const pqcNumericEntryConfirmed = reactive<Record<string, boolean>>({})
const pqcChoiceEditingStateKeys = reactive<Record<string, boolean>>({})
const pqcExpandedNumericItemKey = ref<PqcInspectionItemKey>()
const pqcItemSelections = reactive<Record<string, PqcItemSelection>>({})
const pqcSignatureDialogVisible = ref(false)
const pqcSignaturePassword = ref('')
const pqcSubmitResultUncertain = ref(false)
const pqcCheckingProcess = ref<number>()
let pqcLockReadVersion = 0
let pqcLockTimer: number | undefined
let pqcLockPollRunning = false

// 本地数量校验只拦截本次提交，签名、写入和回执错误仍需确认。
const isProductionSubmitErrorAcknowledgementPending = computed(() =>
  !isPqcMode.value && Boolean(frontlineErrorMessage.value) && !isProductionQuantityInputError.value
)
const returnDialogLocked = ref(false)
const isProductionEmployeeSwitchLocked = computed(() =>
  returnDialogLocked.value ||
  payloadLoading.value ||
  activeOrderSelectionLoading.value ||
  submitConfirmationOpen.value ||
  productionSubmitSuccessOpen.value ||
  isProductionSubmitErrorAcknowledgementPending.value
)
const productionProcessLoading = computed(() => deviceState.loadingEmployees || deviceState.loadingTemplate)
// 背景核对只限制正式提交，不拦截录入或继续切换工序。
const showingProductionReturn = computed(() =>
  Boolean(selectedLeaderReturn.value || currentOwnReturn.value || showReturnReadNotice.value)
)
const isProductionSelectionSwitchLocked = computed(() =>
  isProductionEmployeeSwitchLocked.value || returnReadMode.value === 'blocking'
)
const PRODUCTION_CANVAS_WIDTH = 1920
const PRODUCTION_CANVAS_HEIGHT = 1080
const productionViewportScale = ref(1)
const productionKeyboardViewport = ref<{
  panelHeight: number
  windowWidth: number
}>()
const productionKeyboardPanelStyle = computed(() =>
  (isProductionFullscreen.value || isPqcFullscreen.value) && productionKeyboardViewport.value
    ? { height: `${productionKeyboardViewport.value.panelHeight}px` }
    : undefined
)
const productionCanvasHeight = ref(PRODUCTION_CANVAS_HEIGHT)
let productionViewportScaleFrame: number | undefined
let productionViewportResizeObserver: ResizeObserver | undefined
let processSelectionRequestId = 0
let activeOrderSelectionRequestId = 0
let productionEmployeeSelectionRequestId = 0
let pqcActiveOrderRefreshPromise: Promise<void> | undefined
let pqcAutomaticOrderSelectionAttempted = false
const productionStageStyle = computed(() => {
  const scale = productionViewportScale.value
  return {
    '--frontline-production-scale': String(scale),
    '--frontline-production-canvas-height': `${productionCanvasHeight.value}px`,
    '--frontline-production-top-action-font-size': `${42 / scale}px`,
    '--frontline-production-return-action-font-size': `${18 / scale}px`,
    '--frontline-production-home-font-size': `${22 / scale}px`,
    '--frontline-production-submit-font-size': `${36 / scale}px`,
    width: `${PRODUCTION_CANVAS_WIDTH * scale}px`,
    height: `${productionCanvasHeight.value * scale}px`
  }
})
const currentLoginUserId = computed(() => Number(userStore.getUser?.id || 0))
const readLastSelectedOrderId = (key: 'production.order' | 'inspection.order', userId: number) => {
  if (!Number.isSafeInteger(userId) || userId < 1) return undefined
  const stored = readPreference(key)
  if (stored === undefined) return undefined
  const id = Number(stored)
  if (!Number.isSafeInteger(id) || id < 1) throw new Error('上次选择的生产订单记录无效，请手动选择生产订单。')
  return id
}
const readLastSelectedPqcActiveOrderId = (userId: number) => readLastSelectedOrderId('inspection.order', userId)
const readLastSelectedProductionActiveOrderId = (userId: number) => readLastSelectedOrderId('production.order', userId)
const rememberSelectedOrder = (key: 'production.order' | 'inspection.order', userId: number, orderId: number) => {
  if (hasInitialHandoffQuery.value || hasReturnNotification.value) return
  if (userId !== currentLoginUserId.value || !Number.isSafeInteger(userId) || userId < 1 ||
      !Number.isSafeInteger(orderId) || orderId < 1) {
    throw new Error('当前账号或生产订单编号无效，无法记住上次选择的生产订单。')
  }
  rememberPreference(key, String(orderId))
}
const rememberSelectedPqcActiveOrder = (userId: number, orderId: number) => rememberSelectedOrder('inspection.order', userId, orderId)
const rememberSelectedProductionActiveOrder = (userId: number, orderId: number) => rememberSelectedOrder('production.order', userId, orderId)
const currentLoginEmployeeCandidate = computed<FrontlineEmployeeCandidateVO | undefined>(() => {
  const userId = currentLoginUserId.value
  if (!userId) {
    return undefined
  }
  const username = userStore.getUser?.username?.trim()
  const nickname = userStore.getUser?.nickname?.trim()
  const displayName = nickname
  return {
    userId: currentLoginUserId.value,
    username,
    nickname: displayName,
    systemUserId: currentLoginUserId.value,
    employeeName: displayName,
    displayName,
    employeeType: 'FORMAL'
  }
})
const selectedActiveOrder = computed(() => deviceState.selectedActiveOrder)
const employeeSignaturePasswordScope = computed(() => {
  const employee = deviceState.selectedEmployee
  const activeOrderId = deviceState.selectedActiveOrder?.activeOrderId
  const submitContext = deviceState.runtimeConfig?.productionSubmitContext
  if (!employee || employee.systemUserId || !employee.employeeProfileId
      || !activeOrderId || !submitContext?.routeId || !submitContext.routeProcessId || !submitContext.processId) return undefined
  return {
    activeOrderId, routeId: submitContext.routeId,
    routeProcessId: submitContext.routeProcessId, processId: submitContext.processId,
    employeeProfileId: employee.employeeProfileId, identityDomain: 'MES_EMPLOYEE_PROFILE' as const
  }
})
const productionSignatureScope = computed(() => {
  const employee = deviceState.selectedEmployee
  const activeOrderId = deviceState.selectedActiveOrder?.activeOrderId
  const submitContext = deviceState.runtimeConfig?.productionSubmitContext
  if (!employee || !activeOrderId || !submitContext?.routeId || !submitContext.routeProcessId || !submitContext.processId) {
    throw new Error('所选员工的签名上下文不完整，请重新选择订单、工序和员工。')
  }
  return {
    activeOrderId, routeId: submitContext.routeId,
    routeProcessId: submitContext.routeProcessId, processId: submitContext.processId,
    actualEmployeeId: employee.userId,
    identityDomain: employee.systemUserId ? 'SYSTEM_USER' as const : 'MES_EMPLOYEE_PROFILE' as const
  }
})

const productionOrderLabel = computed(() => {
  const selectedOrder = selectedActiveOrder.value
  if (!selectedOrder) {
    return '未选择'
  }
  const workOrderCode = selectedOrder.workOrderCode?.trim()
  if (!workOrderCode) {
    console.error(`一线活跃订单缺少正式订单号：workOrderId=${selectedOrder.workOrderId}`)
    throw new Error('当前活跃订单缺少正式订单号，请联系生产组长核对订单资料。')
  }
  return Array.from(workOrderCode).slice(-12).join('')
})

const activeOrderBatchCodeLabel = computed(() => {
  const batchCode = selectedActiveOrder.value?.batchCode
  return batchCode ? batchCode : '批次号缺失'
})

const productionProductNameLabel = computed(() => {
  const selectedOrder = selectedActiveOrder.value
  if (!selectedOrder) {
    return '未选择'
  }
  const productName = selectedOrder.productName?.trim()
  if (!productName) {
    console.error(`一线活跃订单缺少正式产品名：workOrderId=${selectedOrder.workOrderId}`)
    throw new Error('当前活跃订单缺少正式产品名称，请联系生产组长核对产品资料。')
  }
  return productName
})

const productionActiveOrderSummaryLabel = computed(() => {
  const selectedOrder = selectedActiveOrder.value
  if (!selectedOrder) {
    return '未选择'
  }
  const workOrderCode = selectedOrder.workOrderCode?.trim()
  if (!workOrderCode) {
    console.error(`一线活跃订单缺少正式订单号：workOrderId=${selectedOrder.workOrderId}`)
    throw new Error('当前活跃订单缺少正式订单号，请联系生产组长核对订单资料。')
  }
  const productName = selectedOrder.productName?.trim()
  if (!productName) {
    console.error(`一线活跃订单缺少正式产品名：workOrderId=${selectedOrder.workOrderId}`)
    throw new Error('当前活跃订单缺少正式产品名称，请联系生产组长核对产品资料。')
  }
  const quantityText = formatProductionQuantity(selectedOrder.quantity)
  const productInfo = [productName, selectedOrder.dccProjectCode, quantityText].filter(Boolean).join(' · ')
  return `${workOrderCode} · ${activeOrderBatchCodeLabel.value}，${productInfo}`
})

const formatProductionQuantity = (quantity: number) => {
  if (!Number.isFinite(quantity) || quantity <= 0) {
    throw new Error(`PQC 活跃订单生产数量无效：${quantity}`)
  }
  return displayDecimal(quantity)
}

const selectedProductionOrderQuantityLabel = computed(() =>
  selectedActiveOrder.value
    ? formatProductionQuantity(selectedActiveOrder.value.quantity)
    : ''
)

const formatProductionSubmittedQuantity = (quantity: number) => {
  if (!Number.isFinite(quantity) || quantity < 0) {
    throw new Error(`生产作业工序已提交数量无效：${quantity}`)
  }
  return displayDecimal(quantity)
}

const directProductionProgress = computed(() => {
  const process = deviceState.selectedProcess
  if (!deviceState.runtimeConfig || !isFrontlineProductionProcess(process) || configuredProductionMaterials.value.length) {
    return undefined
  }
  const { submittedQuantity, targetQuantity, lastSubmittedQuantity } = process
  if (targetQuantity == null || !Number.isFinite(targetQuantity) || targetQuantity <= 0) {
    throw new Error('工序目标数量无效，请刷新订单')
  }
  if (submittedQuantity > 0 && lastSubmittedQuantity == null) {
    throw new Error('上次报工数据缺失，请刷新订单')
  }
  return {
    cumulative: `${formatProductionSubmittedQuantity(submittedQuantity)} / ${displayDecimal(targetQuantity)}`,
    last: lastSubmittedQuantity == null ? '—' : formatProductionSubmittedQuantity(lastSubmittedQuantity)
  }
})

const productionOutputSubmittedQuantity = (material: ProductionMaterialOption) => {
  const process = deviceState.selectedProcess
  if (!process || !isFrontlineProductionProcess(process)) throw new Error('缺少正式生产工序')
  const quantity = process.outputSubmittedQuantities?.[String(material.materialId)]
  if (quantity === undefined) throw new Error('累计提交量缺失，请刷新订单')
  const targetQuantity = material.plannedQuantity
  if (targetQuantity === undefined || !Number.isFinite(targetQuantity) || targetQuantity <= 0) {
    throw new Error('工序所需总数无效，请刷新订单')
  }
  return `${formatProductionSubmittedQuantity(quantity)}/${displayDecimal(targetQuantity)}`
}

const productionLastOutputQuantity = (material: ProductionMaterialOption) => {
  const process = deviceState.selectedProcess
  if (!isFrontlineProductionProcess(process)) throw new Error('缺少正式生产工序')
  if (!process.lastOutputQuantities) throw new Error('上次报工数据缺失，请刷新订单')
  const quantity = process.lastOutputQuantities[String(material.materialId)]
  return quantity === undefined ? '—' : formatProductionSubmittedQuantity(quantity)
}

const returnReadMode = ref<'background' | 'blocking'>()
const returnReadPending = computed(() => returnReadMode.value !== undefined)
const returnReadError = ref('')
const showReturnReadNotice = computed(() => returnReadMode.value === 'blocking' || Boolean(returnReadError.value))
const selectedProductionProcessSubmittedQuantityLabel = computed(() => {
  if (showReturnReadNotice.value) return ''
  const selectedProcess = deviceState.selectedProcess
  if (!selectedProcess || !('routeProcessId' in selectedProcess)) {
    return ''
  }
  return formatProductionSubmittedQuantity(selectedProcess.submittedQuantity)
})

const selectedProcessLabel = computed(() => formatProcessLabel(deviceState.selectedProcess))
const productionHeaderProcessLabel = computed(() => {
  const process = deviceState.selectedProcess
  if (!process) {
    return '未选择'
  }
  const isPqcProcess = isFrontlinePqcProcess(process)
  const sort = isPqcProcess ? process.qaProcessSort : process.sort
  const name = isPqcProcess
    ? process.qaProcessName || process.qaProcessCode || String(process.qaProcessId)
    : process.processName || process.processCode || String(process.processId)
  return sort === undefined || sort === null || String(sort) === ''
    ? name
    : `${String(sort).padStart(2, '0')} ${name}`
})

const pqcCurrentSelectionLabel = computed(() => {
  const ruleKey = selectedPqcInspectionRuleKey.value
  const inspectionLabel = ruleKey === 'PATROL' && selectedPqcPatrolRound.value !== undefined
    ? `巡检第${selectedPqcPatrolRound.value}轮`
    : ruleKey ? PQC_INSPECTION_RULE_LABELS[ruleKey] : '未选择检验类型'
  const scopeLabel = ruleKey === 'FINAL' ? '整单' : selectedPqcBusinessDate.value
  return `${scopeLabel} · ${inspectionLabel} · ${selectedProcessLabel.value}`
})

const selectedProductionQuantityStatus = computed(() => {
  if (showReturnReadNotice.value) return undefined
  const order = selectedActiveOrder.value
  const process = deviceState.selectedProcess
  return order && isFrontlineProductionProcess(process)
    ? getProductionQuantityStatus(process.submittedQuantity, order.quantity)
    : undefined
})

const productionSopFileUrl = ref('')
const productionOffice = ref<ControlledFilePreviewMetadataVO>()
const productionSopLoading = ref(false)
const productionSopLoadError = ref('')
// 切换时只保留按钮颜色，旧工序的文件地址仍立即清空。
const productionSopButtonMuted = computed<boolean>((previous = true) =>
  productionSopLoading.value ? previous : !productionSopLoadError.value && !productionSopFileUrl.value
)
const productionSopButtonTitle = computed(() => {
  if (productionSopLoading.value) return '正在读取当前工序SOP'
  if (productionSopLoadError.value) return 'SOP读取失败，点击查看原因'
  return productionSopFileUrl.value ? '查看当前工序SOP' : '当前工序没有上传SOP文件'
})
const productionSopPreviewError = ref('')
const productionSopPreviewLoading = ref(false)
const productionSopPreviewUrl = ref('')
let productionSopPreviewRequestId = 0
const productionSopDialogOpen = ref(false)
const productionSopRefreshKey = ref(0)
const productionSopCloseButtonRef = ref<HTMLButtonElement>()
const productionSopIsImage = computed(() =>
  /\.(?:png|jpe?g|webp)(?:\?|$)/i.test(productionSopFileUrl.value)
)

const releaseProductionSopPreview = () => {
  productionSopPreviewRequestId += 1
  productionOffice.value = undefined
  if (productionSopPreviewUrl.value) URL.revokeObjectURL(productionSopPreviewUrl.value)
  productionSopPreviewUrl.value = ''
  productionSopPreviewLoading.value = false
  productionSopPreviewError.value = ''
}

const openProductionSop = async () => {
  releaseProductionSopPreview()
  productionSopDialogOpen.value = true
  await nextTick()
  productionSopCloseButtonRef.value?.focus()
  if (!productionSopDialogOpen.value || !productionSopFileUrl.value || productionSopLoadError.value) return
  const requestId = ++productionSopPreviewRequestId
  const fileUrl = productionSopFileUrl.value
  productionSopPreviewLoading.value = true
  try {
    if (/\.docx?(?:\?|$)/i.test(fileUrl)) {
      const order = selectedActiveOrder.value
      const process = deviceState.selectedProcess
      if (!order || !process || !('routeProcessId' in process)) throw new Error('请重新选择订单和工序')
      const metadata = parseControlledFilePreviewMetadata(await sopRequest.get({
        url: '/mes/pro/feedback/frontline/device-account/process-sop/office',
        headers: { 'X-DCC-Request-Id': 'SOP-PREVIEW-' + createSecureUuid() },
        params: { activeOrderId: order.activeOrderId, routeId: process.routeId,
          routeProcessId: process.routeProcessId, processId: process.processId }
      }))
      if (requestId !== productionSopPreviewRequestId) return
      if (metadata.previewUnavailableReason) throw new Error(metadata.previewUnavailableReason)
      if (metadata.previewKind !== 'OFFICE' || !metadata.onlyofficeBaseUrl || !metadata.onlyofficeDocumentUrl) {
        throw new Error('Word 在线阅读服务未配置完整')
      }
      productionOffice.value = metadata
      return
    }
    // 文件下载接口返回 attachment，读取为 Blob 后才能在页面内预览。
    const response = await axios.get<Blob>(fileUrl, { responseType: 'blob' })
      .catch((error) => { throw localizeRequestError(error) })
    if (requestId !== productionSopPreviewRequestId) return
    if (response.data.type.includes('json')) {
      const error = JSON.parse(await response.data.text())
      throw new Error(error.msg || '文件服务未返回SOP文件内容')
    }
    if (!response.data.size) throw new Error('SOP文件内容为空')
    const extension = new URL(fileUrl, window.location.origin).pathname.split('.').pop()?.toLowerCase()
    const contentTypes: Record<string, string> = {
      pdf: 'application/pdf', png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', webp: 'image/webp'
    }
    if (!extension || !contentTypes[extension]) throw new Error('当前SOP文件格式不支持在线预览')
    const contentType = contentTypes[extension]
    productionSopPreviewUrl.value = URL.createObjectURL(new Blob([response.data], { type: contentType }))
  } catch (error) {
    if (requestId === productionSopPreviewRequestId) productionSopPreviewError.value = resolveErrorMessage(error)
  } finally {
    if (requestId === productionSopPreviewRequestId) productionSopPreviewLoading.value = false
  }
}

const closeProductionSop = () => {
  productionSopDialogOpen.value = false
  releaseProductionSopPreview()
}

watch(
  () => {
    const order = selectedActiveOrder.value
    const process = deviceState.selectedProcess
    return !isPqcMode.value && order && process && 'routeProcessId' in process
      ? [order.activeOrderId, process.routeId, process.routeProcessId, process.processId, productionSopRefreshKey.value] as const
      : undefined
  },
  async (context, previousContext, onCleanup) => {
    let stale = false
    onCleanup(() => { stale = true })
    const isRetry = context && previousContext && context.slice(0, 4).every((id, index) => id === previousContext[index])
    if (!isRetry) productionSopDialogOpen.value = false
    productionSopFileUrl.value = ''
    productionSopLoadError.value = ''
    releaseProductionSopPreview()
    productionSopLoading.value = Boolean(context)
    if (!context) return
    const [activeOrderId, routeId, routeProcessId, processId] = context
    try {
      const result = await ProFeedbackApi.getFrontlineProductionProcessSop({ activeOrderId, routeId, routeProcessId, processId })
      if (stale) return
      if (result.processId !== processId) throw new Error('SOP文件与当前工序不一致')
      productionSopFileUrl.value = result.fileUrl?.trim() ?? ''
      if (productionSopDialogOpen.value) await openProductionSop()
    } catch (error) {
      if (stale) return
      productionSopLoadError.value = resolveErrorMessage(error)
    } finally {
      if (!stale) productionSopLoading.value = false
    }
  },
  { immediate: true }
)

const returnCorrectionHeaderContext = computed(() => ({
  activeOrderId: selectedActiveOrder.value?.activeOrderId,
  routeProcessId: deviceState.selectedProcess && 'routeProcessId' in deviceState.selectedProcess ? deviceState.selectedProcess.routeProcessId : undefined,
  employeeId: deviceState.selectedEmployee?.systemUserId,
  workOrderCode: selectedActiveOrder.value?.workOrderCode,
  batchCode: selectedActiveOrder.value?.batchCode,
  productName: selectedActiveOrder.value?.productName,
  orderQuantity: selectedProductionOrderQuantityLabel.value || undefined,
  processName: deviceState.selectedProcess ? productionHeaderProcessLabel.value : undefined,
  processSubmittedQuantity: selectedProductionProcessSubmittedQuantityLabel.value || undefined,
  employeeName: deviceState.selectedEmployee ? selectedEmployeeLabel.value : undefined
}))

const selectedEmployeeLabel = computed(() =>
  isPqcMode.value
    ? formatPqcLoginEmployeeLabel(deviceState.selectedEmployee || currentLoginEmployeeCandidate.value)
    : formatEmployeeLabel(deviceState.selectedEmployee)
)
// 班长整改与本人退回沿用各自的签名权限，但同一工序一次只处理最早一笔。
const leaderReturnScope = computed<ProductionReturnScope | undefined>(() => {
  const employee = deviceState.selectedEmployee
  const order = selectedActiveOrder.value
  const process = deviceState.selectedProcess
  if (isPqcMode.value || route.path !== frontlinePagePath || hasReturnNotification.value ||
      isInitialHandoffBlocked.value || route.query.handoffReadOnly === '1' || frontlineInitializing.value ||
      !employee || !order || !isFrontlineProductionProcess(process) || !currentLoginUserId.value) return
  return {
    actualEmployeeId: employee.userId,
    identityDomain: employee.systemUserId ? 'SYSTEM_USER' : 'MES_EMPLOYEE_PROFILE',
    leaderId: currentLoginUserId.value, workOrderId: order.workOrderId, activeOrderId: order.activeOrderId,
    routeId: process.routeId, routeProcessId: process.routeProcessId, processId: process.processId
  }
})
const pendingProductionReturn = shallowRef<PendingProductionReturn>()
const selectedLeaderReturn = computed(() => {
  const record = pendingProductionReturn.value
  return record && 'leader' in record ? record.leader : undefined
})
const currentOwnReturn = computed(() => {
  const record = pendingProductionReturn.value
  return record && 'own' in record ? record.own : undefined
})
const openCurrentOwnReturn = async () => {
  const row = currentOwnReturn.value
  if (row) await returnCorrectionPanel.value?.openSelected(row)
}
watch(() => currentOwnReturn.value?.returnTaskId, openCurrentOwnReturn, { flush: 'post' })
let returnReadVersion = 0
const loadLeaderReturns = async (reason: 'selection' | 'refresh' | 'corrected' = 'selection') => {
  const scope = leaderReturnScope.value
  const version = ++returnReadVersion
  // 普通驳回不会生成待办。切换员工后也要核对累计量，避免沿用驳回前的工序进度。
  const refreshQuantity = (Boolean(scope) || reason !== 'selection') &&
    isFrontlineProductionProcess(deviceState.selectedProcess)
  const stillSelected = productionSubmitGuard.capture()
  const isCurrent = () => version === returnReadVersion && scope === leaderReturnScope.value && stillSelected()
  // 普通进入和切回页面时原位核对；整改重提或失败重试时不能展示尚未核实的旧数据。
  const blocking = reason === 'corrected' || (reason === 'refresh' && Boolean(returnReadError.value))
  returnReadError.value = ''
  const refreshEmptyPool = reason === 'refresh' && !deviceState.selectedActiveOrder && !isPqcMode.value &&
    !hasInitialHandoffQuery.value && !hasReturnNotification.value
  if (!scope && !refreshQuantity && !refreshEmptyPool) {
    returnReadMode.value = undefined
    return
  }
  returnReadMode.value = blocking ? 'blocking' : 'background'
  try {
    if (refreshEmptyPool) {
      await refreshProductionOrderPool(isCurrent)
      return
    }
    const canReadLeader = scope && checkPermi(['mes:pro-process-pool-team-leader:query']) &&
      checkPermi(['mes:pro-process-pool:event-revision:update'])
    const readOwn = scope?.identityDomain === 'SYSTEM_USER' && scope.actualEmployeeId === currentLoginUserId.value
    const [tasks, rows] = await Promise.all([
      canReadLeader ? myHandoffs() : [],
      readOwn ? listOwnReturns('PRODUCTION', { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent }) : []
    ])
    if (!isCurrent()) return
    const records: ProductionReturn[] = []
    for (const task of tasks) {
      // 生产作业只自动打开撤回批准的单据。历史普通驳回即使还有待办，也不读取原单明细。
      if (!scope || !task.approvalWithdrawn || !isProductionReturnTask(task, scope)) continue
      const eventId = Number(task.sourceId)
      if (!Number.isSafeInteger(eventId) || eventId < 1) throw new Error('待整改报工编号无效。')
      const event = await getTeamLeaderSubmissionDetail(eventId, 'PRODUCTION')
      if (!isCurrent()) return
      const record = matchProductionReturn(task, event, scope)
      if (!record) continue
      // 在进入更正界面前核实交接仍可办理，避免拿已关闭的驳回记录覆盖新报工。
      const context = await handoffNavigationContext(task.id)
      if (!isCurrent()) return
      if (!context.current || !context.processable || !context.profileLeaderCorrection ||
          String(context.task.id) !== String(task.id) || !matchProductionReturn(context.task, event, scope)) {
        throw new Error('整改待办已经变更，请重新核对。')
      }
      createReturnDraft(record, configuredDefectReasons.value)
      records.push(record)
    }
    // 驳回已撤销原分配；重提后待办可能为空，仍须读回工序及各物料的累计量。
    const first = scope && firstProductionReturn(scope, records, rows.filter(row => row.approvalWithdrawn))
    if (refreshQuantity) {
      if (!(await refreshProductionSelectedProcessSubmittedQuantity(isCurrent, 'sync')) || !isCurrent()) return
    }
    pendingProductionReturn.value = first
  } catch (error) {
    if (!isCurrent()) return
    const prefix = reason === 'corrected' ? '整改已重新提交，请勿重复提交。' : ''
    const subject = refreshEmptyPool ? '活跃订单' : '报工记录或工序数量'
    returnReadError.value = `${prefix}${subject}刷新失败：${resolveErrorMessage(error)}`
  } finally {
    if (version === returnReadVersion) returnReadMode.value = undefined
  }
}
const resetLeaderReturns = (reason: 'selection' | 'corrected' = 'selection') => {
  pendingProductionReturn.value = undefined
  void loadLeaderReturns(reason)
}
const handleLeaderReturnCorrected = () => {
  message.success('修改成功，已提交组长审核。')
  resetLeaderReturns('corrected')
}
const handleOwnReturnCorrected = async () => {
  if (!hasReturnNotification.value) {
    handleLeaderReturnCorrected()
    return
  }
  message.success('修改成功，已提交组长审核。')
  try {
    const failure = await router.replace({ path: frontlinePagePath, query: {} })
    if (failure) throw failure
  } catch (error) {
    showFrontlineError(`修改已提交，请勿重复提交。返回报工页面失败：${resolveErrorMessage(error)}`)
  }
}
// 切换员工时，在新员工的表头渲染之前清掉原驳回表单，并使旧请求失效。
watch(leaderReturnScope, () => resetLeaderReturns())
const refreshProductionReturnsOnFocus = () => {
  if (route.path !== frontlinePagePath || isPqcMode.value || hasReturnNotification.value ||
      isInitialHandoffBlocked.value || document.visibilityState !== 'visible' || frontlineInitializing.value ||
      showingProductionReturn.value ||
      isProductionSelectionSwitchLocked.value || returnReadPending.value || productionProcessLoading.value ||
      activePicker.value || productionSubmitReadPending.value) return
  void loadLeaderReturns('refresh')
}

const productionSubmitSuccessText = ref('')

const productionScrapQuantity = computed(() =>
  configuredDefectReasons.value.reduce(
    (total, defect) => total + (productionDefectDraft[defect.key] || 0),
    0
  )
)

const pqcInspectionQuantity = computed(() =>
  normalizePqcQuantity(pqcDraft.inspectionQuantity)
)


const normalizePqcInspectionItemName = (itemName?: string) =>
  itemName?.trim() || ''

const isFrontlinePqcProcess = (
  process?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
): process is FrontlinePqcProcessVO => Boolean(process && 'qaProcessId' in process)

const isFrontlineProductionProcess = (
  process?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
): process is FrontlineDeviceRouteProcessVO => Boolean(process && 'routeProcessId' in process)

const hasPqcTaskOptionSnapshot = (
  option?: FrontlinePqcTaskOptionVO
): option is PqcTaskOptionSnapshot => Boolean(
  option &&
  option.taskStatus === 'PENDING' &&
  isExecutableFrontlinePqcTaskOption(option)
)

const getPqcTaskOptions = (process?: FrontlinePqcProcessVO) =>
  (process?.pqcTaskOptions || []).filter(option =>
    option.inspectionRuleKey === 'FINAL' || option.businessDate === selectedPqcBusinessDate.value
  ).filter(hasPqcTaskOptionSnapshot)

const getBrowsablePqcTaskOptions = (process?: FrontlinePqcProcessVO, allDays = false): PqcTaskOptionSnapshot[] =>
  (process?.pqcTaskOptions || []).filter((option): option is PqcTaskOptionSnapshot =>
    (allDays || option.inspectionRuleKey === 'FINAL' || option.businessDate === selectedPqcBusinessDate.value) &&
    ['PENDING', 'SUBMITTED', 'CONFIRMED'].includes(option.taskStatus) &&
    resolveFrontlinePqcTaskInvalidFields(option).length === 0)

const mapPqcInspectionItem = (item: FrontlinePqcInspectionItemVO): PqcInspectionItem => ({
    key: item.itemCode,
    itemName: normalizePqcInspectionItemName(item.itemName),
    label: normalizePqcInspectionItemName(item.itemName) || '未配置检验项目名称',
    type: isPqcNumericResultType(item.resultType) ? 'number' : 'choice',
    inspectionMethod: item.inspectionMethod || '',
    standardText: item.standardText || '',
    inspectionTool: item.inspectionTool,
    samplingPlanText: item.samplingPlanText,
    plannedInspectionQuantity: item.plannedInspectionQuantity,
    firstInspectionQuantity: item.firstInspectionQuantity,
    finalInspectionQuantity: item.finalInspectionQuantity,
    samplingEvidence: item.samplingEvidence,
    resultType: item.resultType,
    standardLowerLimit: item.standardLowerLimit,
    standardUpperLimit: item.standardUpperLimit,
    standardUnit: item.standardUnit || '',
    standardPrecision: item.standardPrecision,
    equipmentRequired: item.equipmentRequired === true,
    equipmentOptions: item.equipmentOptions || [],
    lastSelectedEquipmentId: item.lastSelectedEquipmentId,
    lastSelectedEquipmentNumber: item.lastSelectedEquipmentNumber,
    unit: item.standardUnit || '',
    step: resolvePqcNumericStep(item.standardPrecision, item.resultType)
})

const normalizePqcTaskOptionItemKey = (option?: PqcTaskOptionSnapshot) =>
  option?.qaItemCode?.trim() ||
  (option?.inspectionItems.length === 1 ? option.inspectionItems[0]?.itemCode : undefined)

const pqcTaskOptionIncludesItem = (
  option: PqcTaskOptionSnapshot,
  itemKey?: PqcInspectionItemKey
) => !itemKey ||
  option.qaItemCode?.trim() === itemKey ||
  option.inspectionItems.some((item) => item.itemCode === itemKey)

const resolvePqcProcessItemKey = (
  process: FrontlinePqcProcessVO,
  itemKey?: PqcInspectionItemKey
) => process.inspectionItems.some((item) => item.itemCode === itemKey)
  ? itemKey
  : undefined

const resolveSelectedPqcInspectionItemKey = (process: FrontlinePqcProcessVO) => {
  const selectedKey = resolvePqcProcessItemKey(process, selectedPqcInspectionKey.value)
  if (selectedKey) {
    return selectedKey
  }
  const selectedTask = activePqcTaskOptionId.value
    ? getBrowsablePqcTaskOptions(process).find((option) => option.pqcTaskId === activePqcTaskOptionId.value)
    : undefined
  const taskItemKey = resolvePqcProcessItemKey(process, normalizePqcTaskOptionItemKey(selectedTask))
  return taskItemKey || process.inspectionItems[0]?.itemCode
}

const getPqcTaskOptionsForInspectionItem = (
  process: FrontlinePqcProcessVO,
  itemKey?: PqcInspectionItemKey
) => getBrowsablePqcTaskOptions(process).filter((option) => pqcTaskOptionIncludesItem(option, itemKey))

const getPqcTaskOptionsByRule = (
  process: FrontlinePqcProcessVO,
  ruleKey: FrontlinePqcInspectionRuleKey,
  itemKey?: PqcInspectionItemKey
) => getPqcTaskOptionsForInspectionItem(process, itemKey)
  .sort((left, right) => right.businessDate.localeCompare(left.businessDate) || right.roundNo - left.roundNo)
  .filter((option) => option.inspectionRuleKey === ruleKey &&
    (ruleKey !== 'PATROL' || selectedPqcPatrolRound.value === undefined ||
      option.roundNo === selectedPqcPatrolRound.value))

const getPqcTaskOptionForRule = (
  process: FrontlinePqcProcessVO,
  ruleKey: FrontlinePqcInspectionRuleKey,
  itemKey?: PqcInspectionItemKey
) => getPqcTaskOptionsByRule(process, ruleKey, itemKey)[0] ||
  getPqcTaskOptionsByRule(process, ruleKey)[0]

const hasBrowsablePqcTaskForRule = (
  process: FrontlinePqcProcessVO,
  ruleKey: FrontlinePqcInspectionRuleKey
) => getPqcTaskOptionsByRule(process, ruleKey).length > 0

const findFirstPqcInspectionRuleKey = (processes: FrontlinePqcProcessVO[]) =>
  PQC_INSPECTION_RULE_ORDER.find((ruleKey) =>
    processes.some((process) => hasBrowsablePqcTaskForRule(process, ruleKey))
  )

const findFirstPqcProcessForInspectionRule = (
  processes: FrontlinePqcProcessVO[],
  ruleKey: FrontlinePqcInspectionRuleKey
) => processes.find((process) => hasBrowsablePqcTaskForRule(process, ruleKey))

const preferPqcTaskOption = (
  options: PqcTaskOptionSnapshot[],
  preferredInspectionType?: InspectionType,
  preferredInspectionRuleKey?: FrontlinePqcInspectionRuleKey
) => {
  const preferredRuleOption = preferredInspectionRuleKey
    ? options.find((candidate) => candidate.inspectionRuleKey === preferredInspectionRuleKey)
    : undefined
  if (preferredRuleOption) {
    return preferredRuleOption
  }
  const orderedRuleKeys = preferredInspectionType
    ? [
      ...PQC_INSPECTION_RULE_ORDER.filter(
        (ruleKey) => PQC_INSPECTION_RULE_TYPES[ruleKey] === preferredInspectionType
      ),
      ...PQC_INSPECTION_RULE_ORDER.filter(
        (ruleKey) => PQC_INSPECTION_RULE_TYPES[ruleKey] !== preferredInspectionType
      )
    ]
    : PQC_INSPECTION_RULE_ORDER
  for (const ruleKey of orderedRuleKeys) {
    const option = options.find((candidate) => candidate.inspectionRuleKey === ruleKey)
    if (option) {
      return option
    }
  }
  return options[0]
}

const getDefaultPqcTaskOption = (process: FrontlinePqcProcessVO) => {
  const selectedItemKey = resolveSelectedPqcInspectionItemKey(process)
  const selectedRuleKey = selectedPqcInspectionRuleKey.value
  if (selectedRuleKey) {
    return getPqcTaskOptionForRule(process, selectedRuleKey, selectedItemKey) ||
      getPqcTaskOptionForRule(process, selectedRuleKey)
  }
  const selectedItemOptions = getPqcTaskOptionsForInspectionItem(process, selectedItemKey)
  return preferPqcTaskOption(
    selectedItemOptions.length > 0 ? selectedItemOptions : getBrowsablePqcTaskOptions(process)
  )
}

const getSelectedPqcTaskOption = (process: FrontlinePqcProcessVO) => {
  const selectedItemKey = resolveSelectedPqcInspectionItemKey(process)
  const selectedRuleKey = selectedPqcInspectionRuleKey.value
  const selectedTaskId = activePqcTaskOptionId.value
  const selectedTask = selectedTaskId
    ? getBrowsablePqcTaskOptions(process).find((option) =>
      option.pqcTaskId === selectedTaskId &&
      (!selectedRuleKey || option.inspectionRuleKey === selectedRuleKey) &&
      (selectedRuleKey !== 'PATROL' || selectedPqcPatrolRound.value === undefined ||
        option.roundNo === selectedPqcPatrolRound.value) &&
      pqcTaskOptionIncludesItem(option, selectedItemKey)
    )
    : undefined
  if (selectedRuleKey) {
    return selectedTask ||
      getPqcTaskOptionForRule(process, selectedRuleKey, selectedItemKey) ||
      getPqcTaskOptionForRule(process, selectedRuleKey)
  }
  return selectedTask || getDefaultPqcTaskOption(process)
}

const pqcInspectionTypeTabs = computed(() => PQC_INSPECTION_RULE_ORDER
  .filter((ruleKey) => {
    const processes = ruleKey === 'FINAL' ? pqcFinalEligibleProcesses.value : selectedPqcDailyProcesses.value
    if (ruleKey === 'FINAL') return processes.length > 0
    return processes.some((process) => ruleKey === 'PATROL'
      ? process.pqcTaskOptions.some(task => task.inspectionRuleKey === 'PATROL') ||
        (process.pqcTaskOptions.some(task => task.inspectionRuleKey === 'FIRST') &&
          process.inspectionTypeRules.some(rule => rule.key === 'PATROL') &&
          process.inspectionItems.some(item => item.applicableInspectionTypes.includes('PATROL')))
      : hasBrowsablePqcTaskForRule(process, ruleKey))
  })
  .map((ruleKey) => {
    const processes = ruleKey === 'FINAL' ? pqcFinalEligibleProcesses.value : selectedPqcDailyProcesses.value
    return {
      ruleKey,
      type: PQC_INSPECTION_RULE_TYPES[ruleKey],
      label: PQC_INSPECTION_RULE_LABELS[ruleKey],
      ...getPqcProcessProgress(processes, ruleKey, selectedPqcPatrolRound.value)
    }
  }))


const activePqcTaskOption = computed<PqcTaskOptionSnapshot | undefined>(() => {
  const process = deviceState.selectedProcess
  if (!isFrontlinePqcProcess(process)) {
    return undefined
  }
  return getSelectedPqcTaskOption(process)
})

watch(
  () => activePqcTaskOption.value?.pqcTaskId,
  (pqcTaskId) => {
    pqcSetupExpandedPanels.value = pqcTaskId === undefined ? ['setup'] : []
  },
  { immediate: true }
)

const pqcSelectedStageSubmitted = computed(() => {
  const process = deviceState.selectedProcess
  if (!isFrontlinePqcProcess(process) || !selectedPqcInspectionRuleKey.value) return false
  const tasks = process.pqcTaskOptions.filter((task) =>
    (selectedPqcInspectionRuleKey.value === 'FINAL' || task.businessDate === selectedPqcBusinessDate.value) &&
    task.inspectionRuleKey === selectedPqcInspectionRuleKey.value &&
    (task.inspectionType !== 'PATROL' || task.roundNo === selectedPqcPatrolRound.value))
  return tasks.length > 0 && tasks.every((task) =>
    task.taskStatus === 'SUBMITTED' || task.taskStatus === 'CONFIRMED')
})

const pqcTaskAvailabilityIssue = computed(() =>
  isFrontlinePqcProcess(deviceState.selectedProcess)
    ? resolveFrontlinePqcTaskAvailabilityIssue(deviceState.selectedProcess)
    : undefined
)

const pqcSelectedTaskReadonly = computed(() =>
  ['SUBMITTED', 'CONFIRMED'].includes(activePqcTaskOption.value?.taskStatus || ''))
const pqcReviewLabel = computed(() => getPqcReviewLabel(activePqcTaskOption.value))
const pqcReviewCounts = computed(() => getPqcReviewCounts(
  allSwitchablePqcProcessOptions.value.flatMap(process => process.pqcTaskOptions)))
const pqcSubmittedItem = computed(() => activePqcTaskOption.value?.submittedInspection?.items
  .find(item => item.itemCode === activePqcTabKey.value))
const isPqcSubmittedChoiceActive = (result: PqcChoiceResult) => {
  const values = pqcSubmittedItem.value?.sampleValues
  return Boolean(values?.length && values.every(value => value === result))
}
const pqcDisplayedScrapQuantity = computed(() => pqcSelectedTaskReadonly.value
  ? activePqcTaskOption.value?.submittedInspection?.scrapQuantity : pqcDraft.scrapQuantity)

const pqcInspectionItems = computed<PqcInspectionItem[]>(() =>
  isFrontlinePqcProcess(deviceState.selectedProcess)
    ? deviceState.selectedProcess.inspectionItems.map(mapPqcInspectionItem)
    : []
)

const pqcTaskInspectionItems = computed<PqcInspectionItem[]>(() =>
  (activePqcTaskOption.value?.inspectionItems || []).map(mapPqcInspectionItem)
)

const pqcTaskInspectionItemMap = computed<Record<PqcInspectionItemKey, PqcInspectionItem>>(() =>
  pqcTaskInspectionItems.value.reduce<Record<PqcInspectionItemKey, PqcInspectionItem>>((items, item) => {
    items[item.key] = item
    return items
  }, {})
)

const pqcInspectionItemKeys = computed<PqcInspectionItemKey[]>(() =>
  pqcTaskInspectionItems.value.map((item) => item.key)
)

const activePqcTabKey = computed(() => {
  const selectedKey = selectedPqcInspectionKey.value
  if (selectedKey && pqcTaskInspectionItemMap.value[selectedKey]) {
    return selectedKey
  }
  const process = deviceState.selectedProcess
  if (isFrontlinePqcProcess(process)) {
    const taskItemKey = resolvePqcProcessItemKey(
      process,
      normalizePqcTaskOptionItemKey(activePqcTaskOption.value)
    )
    if (taskItemKey) {
      return taskItemKey
    }
  }
  return pqcTaskInspectionItems.value[0]?.key
})

const activePqcTabItem = computed(() =>
  activePqcTabKey.value
    ? pqcTaskInspectionItemMap.value[activePqcTabKey.value]
    : undefined
)

const activePqcFactsItem = computed(() => activePqcFacts.value?.item)

const templateModeMismatch = computed(() =>
  Boolean(employeeTemplateCode.value && employeeTemplateCode.value !== expectedTemplateCode.value)
)

const templateBindingMissing = computed(() =>
  Boolean(deviceState.selectedEmployee && !employeeTemplateCode.value)
)

const internalReporting = useInternalReporting(
  () => !isPqcMode.value,
  () => deviceState.latestInternalReportingSetting
)
const internalProcessSequence = ref<number>()
watch(internalReporting, () => { internalProcessSequence.value = undefined }, { flush: 'sync' })
const internalProcessNames = computed(() => {
  const json = deviceState.runtimeConfig?.productionSubmitContext?.productionConfigSnapshotJson
  if (!internalReporting.value || isPqcMode.value || !json) return
  const { internalProcessMapping }: { internalProcessMapping?: InternalProcessMapping } = JSON.parse(json)
  if (internalProcessMapping?.mode === 'PIECE') return internalProcessMapping.names
})
watch(
  () => [
    deviceState.selectedActiveOrder?.activeOrderId,
    deviceState.runtimeConfig?.productionSubmitContext?.activeOrderProcessSnapshotId,
    deviceState.runtimeConfig?.productionSubmitContext?.productionConfigSnapshotSha256
  ] as const,
  (next, previous) => {
    if (next.some((value, index) => value !== previous[index])) internalProcessSequence.value = undefined
  },
  { flush: 'sync' }
)

const productionSubmitContextKey = () => JSON.stringify([
  approvalInvalidation.syncSession().key,
  deviceState.selectedActiveOrder?.activeOrderId,
  isFrontlineProductionProcess(deviceState.selectedProcess) ? deviceState.selectedProcess.routeProcessId : undefined,
  isFrontlineProductionProcess(deviceState.selectedProcess) ? deviceState.selectedProcess.processId : undefined,
  deviceState.selectedEmployee?.userId, Boolean(deviceState.selectedEmployee?.systemUserId)
])
const productionActionContextKey = () =>
  internalReporting.value
    ? JSON.stringify([productionSubmitContextKey(), true, internalProcessSequence.value, route.fullPath])
    : JSON.stringify([productionSubmitContextKey(), route.fullPath])
const productionSubmitGuard = createFormalActionGuard(productionActionContextKey)
const productionActionInProgress = ref(false)
const productionSubmitReceipts = createFormalWriteReceiptState<{ finish: () => void }>()
const productionSubmitReceiptRevision = ref(0)
const recoveryOwner = () => {
  const tenant = getTenantId()
  const login = userStore.getUser?.id
  const employee = deviceState.selectedEmployee
  if (!tenant || !login || !employee?.userId) throw new Error('缺少租户、登录账号或操作人员，无法核对本机记录。')
  return [tenant, getVisitTenantId() ?? tenant, login, employee.systemUserId ? 'SYSTEM_USER' : 'MES_EMPLOYEE_PROFILE',
    employee.userId, employee.employeeProfileId]
}
const productionReceiptKey = () => {
  const process = deviceState.selectedProcess
  if (!isFrontlineProductionProcess(process) || !deviceState.selectedActiveOrder?.activeOrderId) {
    throw new Error('缺少报工订单或工序，无法核对原报工。')
  }
  return 'mes:production:pending:' + JSON.stringify([...recoveryOwner(), deviceState.selectedActiveOrder.activeOrderId,
    process.routeProcessId, process.processId])
}
const productionReceiptState = computed(() => {
  void productionSubmitReceiptRevision.value
  if (isPqcMode.value || !deviceState.selectedEmployee || !deviceState.selectedActiveOrder ||
      !isFrontlineProductionProcess(deviceState.selectedProcess)) return { pending: false, error: '' }
  try { return { pending: localStorage.getItem(productionReceiptKey()) !== null, error: '' } }
  catch (error) {
    return { pending: true, error: '无法读取本机报工记录，已阻止提交：' + resolveErrorMessage(error) }
  }
})
const productionReceiptUncertain = computed(() => productionReceiptState.value.pending)
const productionSubmitReadPending = computed(() => {
  void productionSubmitReceiptRevision.value
  return productionSubmitReceipts.has(productionSubmitContextKey())
})
const productionSubmitWritePending = computed(() => {
  void productionSubmitReceiptRevision.value
  return productionSubmitReceipts.isWriting(productionSubmitContextKey())
})
watch(productionActionContextKey, () => {
  if (isProductionQuantityInputError.value) clearFrontlineError()
  productionSubmitGuard.invalidate()
  if (productionActionInProgress.value) payloadLoading.value = false
  productionActionInProgress.value = false
  if (submitConfirmationOpen.value) resolveProductionFormalSubmitConfirmation(false)
  productionSubmitSuccessOpen.value = false
  productionSignaturePassword.value = ''
}, { flush: 'sync' })
onBeforeUnmount(() => productionSubmitGuard.invalidate())
onDeactivated(() => { productionSubmitGuard.invalidate(); if (productionActionInProgress.value) payloadLoading.value = false; productionActionInProgress.value = false; if (submitConfirmationOpen.value) resolveProductionFormalSubmitConfirmation(false) })

const pqcSubmitContextKey = () => {
  const process = deviceState.selectedProcess
  return JSON.stringify([
    approvalInvalidation.syncSession().key, pqcRouteContextFullPath.value, isPqcMode.value,
    deviceState.selectedActiveOrder?.activeOrderId, deviceState.selectedActiveOrder?.workOrderId,
    context.workOrderId, context.routeId, context.routeProcessId, context.processId, context.actualEmployeeId,
    deviceState.selectedEmployee?.userId, deviceState.selectedEmployee?.systemUserId,
    deviceState.selectedEmployee?.employeeProfileId,
    activePqcTaskOptionId.value, selectedPqcInspectionRuleKey.value,
    isFrontlinePqcProcess(process) ? [process.activeOrderId, process.routeId, process.qaProcessId,
      process.pqcTaskOptions.map((option) => [option.pqcTaskId, option.regulationVersionId,
        option.qaProcessId, option.taskStatus, option.inspectionRuleKey, option.inspectionType, option.businessDate,
        option.shiftCode, option.roundNo, option.inspectionTotal, option.quantitySourceEventId, option.productionEvidence, option.returnedSubmission?.row.rejectedReviewId, option.returnedSubmission?.row.expectedRevisionId, option.plannedInspectionQuantity, option.inspectionTypeRule,
        option.inspectionItems])] : undefined
  ])
}
const pqcSubmitGuard = createFormalActionGuard(pqcSubmitContextKey)
const pqcActionInProgress = ref(false)
const pqcPostSubmitSyncError = ref('')
const pqcSuccessfulReturnCleanup = ref(false)
let pqcPostSubmitSyncVersion = 0
const pqcMethodWrites = new Set<string>()
type PqcSubmissionReceipt = {
  pqcTaskId: number
  pqcEventId: number
  submittedById?: number
  serverSubmitTime?: string | number
  businessOccurredAt?: string
}
const pqcMethodReceipts = new Map<string, Omit<PqcSubmissionReceipt, 'pqcTaskId'>>()
const pqcUncertainMethods = new Set<string>()
const pqcMethodKey = (sessionKey: string, payload: FrontlinePqcInspectionSubmitReqVO) =>
  JSON.stringify([sessionKey, payload.activeOrderId, payload.pqcTaskId,
    isFrontlinePqcProcess(deviceState.selectedProcess)
      ? deviceState.selectedProcess.pqcTaskOptions.find(task => task.pqcTaskId === payload.pqcTaskId)?.returnedSubmission?.row.rejectedReviewId
      : undefined])
const invalidatePqcSubmitContext = (preservePageSelection = false) => {
  pqcSubmitGuard.invalidate()
  if (pqcActionInProgress.value) payloadLoading.value = false
  pqcActionInProgress.value = false
  pqcSignaturePassword.value = ''
  pqcSignatureDialogVisible.value = false
  pqcBatchSignatureTaskIds.value = []
  pqcBatchSignatureValidating.value = false
  if (!preservePageSelection) {
    pqcBatchSelectedTaskIds.value = []
    pqcBatchSelectedProcessCount.value = 0
    pqcBatchSelectionMode.value = false
    pqcInspectionTableRef.value?.clearSelection()
    // Completed and uncertain writes belong to their original formal task, not the current UI.
    pqcSubmitResultUncertain.value = false
  }
}
watch(pqcSubmitContextKey, () => invalidatePqcSubmitContext(), { flush: 'sync' })
onBeforeUnmount(() => {
  window.clearInterval(pqcLockTimer)
  ++pqcLockReadVersion
  invalidatePqcSubmitContext()
  ++pqcPostSubmitSyncVersion
})
onDeactivated(() => {
  ++pqcLockReadVersion
  deactivatedPqcRouteFullPath = pqcRouteContextFullPath.value
  invalidatePqcSubmitContext(!pqcActionInProgress.value)
  ++pqcPostSubmitSyncVersion
})

const isSubmitBlocked = computed(() =>
  productionReceiptUncertain.value ||
  showingProductionReturn.value || returnReadPending.value || productionProcessLoading.value ||
  payloadLoading.value ||
  productionSubmitReadPending.value ||
  productionSubmitWritePending.value ||
  hasReturnNotification.value ||
  isInitialHandoffBlocked.value ||
  submitConfirmationOpen.value ||
  productionSubmitSuccessOpen.value ||
  templateModeMismatch.value ||
  templateBindingMissing.value ||
  !deviceState.selectedActiveOrder ||
  (isPqcMode.value && !hasPqcTaskSnapshot(deviceState.selectedProcess)) ||
  !deviceState.selectedProcess ||
  !deviceState.selectedEmployee
)

const isPqcSubmitBlocked = computed(() =>
  pqcSelectedTaskReadonly.value ||
  payloadLoading.value ||
  pqcPatrolRoundCreating.value ||
  pqcPatrolQuantitySavingKeys.size > 0 ||
  hasReturnNotification.value ||
  isInitialHandoffBlocked.value ||
  pqcSubmitResultUncertain.value ||
  deviceState.loadingEmployees ||
  deviceState.loadingTemplate ||
  !deviceState.selectedEmployee ||
  !activePqcTaskOption.value ||
  activePqcTaskOptionId.value !== activePqcTaskOption.value.pqcTaskId
)

const statusText = computed(() => {
  if (deviceState.lastError) {
    return deviceState.lastError
  }
  if (isPqcMode.value && !deviceState.selectedActiveOrder) {
    return deviceState.activeOrderOptions.length === 0
      ? FRONTLINE_PQC_NO_PENDING_ORDER_TEXT
      : '请选择待检工单'
  }
  if (!deviceState.selectedProcess) {
    return '请选择工序'
  }
  if (isPqcMode.value && pqcSelectedStageSubmitted.value) {
    return `${pqcReviewLabel.value}，可切换工序或卡片查看正式检验记录。`
  }
  if (isPqcMode.value && !hasPqcTaskSnapshot(deviceState.selectedProcess)) {
    return '当前工序缺少PQC任务或QA规程快照'
  }
  if (!deviceState.selectedEmployee) {
    return '请选择员工'
  }
  if (templateBindingMissing.value) {
    return '当前员工缺少一线填写模板'
  }
  if (templateModeMismatch.value) {
    return `当前员工绑定的是${formatTemplateName(employeeTemplateCode.value)}，请切换${formatTemplateName(expectedTemplateCode.value)}员工`
  }
  return '准备提交'
})

const pqcInspectionEmptyText = computed(() => {
  if (deviceState.loadingProcesses || deviceState.loadingTemplate) {
    return '正在加载正式检验项目'
  }
  if (deviceState.lastError) {
    return deviceState.lastError
  }
  if (!deviceState.selectedActiveOrder) {
    return '请先选择活跃订单'
  }
  if (!deviceState.selectedProcess) {
    return '请先选择PQC工序'
  }
  if (pqcSelectedStageSubmitted.value) {
    return `${pqcReviewLabel.value}，可切换工序或卡片查看正式检验记录。`
  }
  if (pqcTaskAvailabilityIssue.value?.message) {
    return pqcTaskAvailabilityIssue.value.message
  }
  if (!activePqcTaskOption.value) {
    return pqcTaskAvailabilityIssue.value?.message || '当前工序缺少PQC任务或QA规程快照'
  }
  return '当前工序缺少发布态QA检验项目'
})

const configuredDefectReasons = computed<ProductionDefectOption[]>(() =>
  (deviceState.runtimeConfig?.defectReasons || []).map((reason) => ({
    key: String(reason.reasonId),
    reasonId: reason.reasonId,
    reasonCode: reason.reasonCode,
    label: reason.reasonName
  }))
)

const inputLossRows = ref<InputLossDraft[]>([])
const inputLossReasonIds = ref([OTHER_INPUT_LOSS])
const inputLossEditor = ref<InstanceType<typeof InputLossEditor>>()
const showOutputLoss = ref(false)
const lossInputs = computed(() => deviceState.runtimeConfig?.inputMaterials ?? [])
const editingInputs = computed(() => lossInputs.value.length > 0 && !showOutputLoss.value)
const manualPickMaterials = computed(() => (deviceState.runtimeConfig?.inputMaterials || []).filter(m => m.sourceSnapshotHash && m.batchCodes.length))
const manualPickLots = ref<Record<string,string[]>>({})
watch(() => deviceState.runtimeConfig?.frontlineSessionSnapshotId, () => { manualPickLots.value = {} })
const confirmedPickLots = () => {
  for (const m of manualPickMaterials.value) {
    if (!manualPickLots.value[String(m.materialId)]?.length) throw new Error('请选择' + m.materialName + '的实际领料批号')
  }
  return manualPickLots.value
}

const configuredProductionMaterials = computed<ProductionMaterialOption[]>(() =>
  (deviceState.runtimeConfig?.materials || []).map((material) => ({
    ...material,
    key: String(material.materialId)
  }))
)

const productionMaterialFactors = computed(() => Object.fromEntries(
  configuredProductionMaterials.value.map(material => [material.key, material.quantityFactor])
))

const resolveProductionDeviceTabLabel = (
  device: Pick<FrontlineRuntimeDeviceVO, 'deviceCode'>
) => {
  const deviceCode = device.deviceCode?.trim()
  if (!deviceCode) {
    throw new Error('当前设备缺少正式设备编号，不能渲染填设备卡片')
  }
  return deviceCode
}

const resolveProductionDeviceSelectionConfig = (device: FrontlineRuntimeDeviceVO) => {
  const deviceGroupKey = device.deviceGroupKey.trim()
  if (!deviceGroupKey || !['SINGLE', 'MULTIPLE'].includes(device.selectionMode)) {
    throw new Error('设备选择配置不完整，请联系组长核对工序的设备配置。')
  }
  return { deviceGroupKey, selectionMode: device.selectionMode }
}

const configuredDeviceCards = computed<ProductionDeviceCard[]>(() =>
  (deviceState.runtimeConfig?.devices || [])
    .filter((device) => Number(device.deviceId || 0) > 0)
    .map((device) => ({
      ...resolveProductionDeviceSelectionConfig(device),
      key: String(device.deviceId),
      deviceId: device.deviceId,
      deviceCode: device.deviceCode,
      deviceName: device.deviceName,
      label: resolveProductionDeviceTabLabel(device),
      parameters: device.parameters || []
    }))
)

const isTextStandardParameter = (parameter: FrontlineRuntimeDeviceParameterVO) =>
  parameter.valueType === 'TEXT_STANDARD'

const isRoomTemperatureWashParameter = (parameter: FrontlineRuntimeDeviceParameterVO) =>
  isTextStandardParameter(parameter) &&
  parameter.parameterName?.trim() === '清洗温度' &&
  (parameter.defaultText?.trim() || parameter.standardText?.trim()) === '室温'

const isWashTemperatureNumber = (value: string) =>
  /^\d+(?:\.\d+)?$/.test(value) && Number.isFinite(Number(value))

const isSelectParameter = (parameter: FrontlineRuntimeDeviceParameterVO) =>
  parameter.valueType === 'SELECT'

const isProductionSelectParameterCustom = (
  deviceKey: string,
  parameter: FrontlineRuntimeDeviceParameterVO
) => {
  const value = getProductionDeviceParameter(deviceKey, parameter.parameterCode)
  if (value === FRONTLINE_OTHER_OPTION_VALUE) {
    return true
  }
  if (typeof value !== 'string' || !value.trim()) {
    return false
  }
  return !(parameter.optionValues || []).includes(value)
}

const isBooleanParameter = (parameter: FrontlineRuntimeDeviceParameterVO) =>
  parameter.valueType === 'BOOLEAN'

const isProductionDeviceMeteringValidityParameter = (
  parameter: FrontlineRuntimeDeviceParameterVO
) =>
  PRODUCTION_DEVICE_METERING_VALIDITY_PARAMETER_CODES.has(
    parameter.parameterCode.trim().toUpperCase()
  )

const isNumericProductionParameter = (parameter: FrontlineRuntimeDeviceParameterVO) =>
  !isTextStandardParameter(parameter) &&
  !isSelectParameter(parameter) &&
  !isBooleanParameter(parameter)

const resolveProductionBooleanParameterDefault = (
  parameter: FrontlineRuntimeDeviceParameterVO
) => {
  if (parameter.defaultValue === undefined || parameter.defaultValue === null) {
    throw new Error(`设备参数“${parameter.parameterCode}”未配置有效的是/否默认值（0 或 1），请联系配置人员。`)
  }
  const defaultValue = Number(parameter.defaultValue)
  if (defaultValue !== 0 && defaultValue !== 1) {
    throw new Error(`设备参数“${parameter.parameterCode}”未配置有效的是/否默认值（0 或 1），请联系配置人员。`)
  }
  return defaultValue === 1
}

const visibleDeviceCards = computed(() => configuredDeviceCards.value)

const getProductionDeviceMeteringValidityParameters = (device?: ProductionDeviceCard) =>
  (device?.parameters || []).filter(isProductionDeviceMeteringValidityParameter)

const syncProductionDeviceMeteringValidityParameterDraft = (
  deviceKey: string,
  checked: boolean
) => {
  const device = visibleDeviceCards.value.find((item) => item.key === deviceKey)
  if (!device) {
    return
  }
  if (!deviceParameterDraft[deviceKey]) {
    deviceParameterDraft[deviceKey] = {}
  }
  const params = deviceParameterDraft[deviceKey]
  for (const parameter of getProductionDeviceMeteringValidityParameters(device)) {
    params[parameter.parameterCode] = checked
  }
}

const syncProductionDeviceMeteringValidityDraft = (devices: ProductionDeviceCard[]) => {
  const visibleKeys = new Set(devices.map((device) => device.key))
  for (const deviceKey of Object.keys(deviceMeteringValidityDraft)) {
    if (!visibleKeys.has(deviceKey)) {
      delete deviceMeteringValidityDraft[deviceKey]
    }
  }
  for (const device of devices) {
    if (deviceMeteringValidityDraft[device.key] === undefined) {
      deviceMeteringValidityDraft[device.key] = true
    }
    syncProductionDeviceMeteringValidityParameterDraft(
      device.key,
      deviceMeteringValidityDraft[device.key] !== false
    )
  }
}

const syncProductionDeviceParameterDraft = (
  devices: ProductionDeviceCard[],
  target = deviceParameterDraft,
  restoringMemory = false
) => {
  const visibleKeys = new Set(devices.map((device) => device.key))
  for (const deviceKey of Object.keys(target)) {
    if (!visibleKeys.has(deviceKey)) {
      delete target[deviceKey]
    }
  }
  for (const device of devices) {
    if (!target[device.key]) {
      target[device.key] = {}
    }
    const params = target[device.key]
    for (const parameter of getProductionSubmittableParameters(device)) {
      if (!parameter.parameterCode) {
        continue
      }
      const current = params[parameter.parameterCode]
      if (isTextStandardParameter(parameter)) {
        const defaultText = parameter.defaultText?.trim() || parameter.standardText?.trim()
        if (isRoomTemperatureWashParameter(parameter)) {
          if (current === undefined || (restoringMemory && current === '室温')) {
            params[parameter.parameterCode] = '21'
          } else if (restoringMemory) {
            // 之前的报工记忆包含单位，输入框只显示数值。
            const remembered = String(current).replace(/°$/, '')
            if (!isWashTemperatureNumber(remembered)) {
              throw new Error(`设备 ${device.deviceCode} 记住的清洗温度不是有效数字`)
            }
            params[parameter.parameterCode] = remembered
          }
        } else if (current === undefined && defaultText) {
          params[parameter.parameterCode] = defaultText
        }
        continue
      }
      if (current !== undefined) {
        continue
      }
      if (isSelectParameter(parameter)) {
        const defaultText = parameter.defaultText?.trim()
        if (defaultText) {
          params[parameter.parameterCode] = defaultText
        }
        continue
      }
      if (isBooleanParameter(parameter)) {
        params[parameter.parameterCode] = resolveProductionBooleanParameterDefault(parameter)
        continue
      }
      if (parameter.defaultValue !== undefined && parameter.defaultValue !== null) {
        params[parameter.parameterCode] = normalizeProductionParameter(parameter, parameter.defaultValue)
      }
    }
  }
}

const ensureProductionDefaultDeviceSelection = (devices: ProductionDeviceCard[]) => {
  if (!devices.length) {
    return
  }
  const visibleKeys = new Set(devices.map((device) => device.key))
  selectedProductionDeviceKeys.value = selectedProductionDeviceKeys.value.filter((key) => visibleKeys.has(key))
  const firstVisibleDeviceKey = devices[0].key
  if (!selectedProductionDeviceKeys.value.length) {
    selectedProductionDeviceKeys.value = [firstVisibleDeviceKey]
  }
  if (!selectedProductionDeviceKeys.value.includes(selectedProductionDeviceKey.value || '')) {
    selectedProductionDeviceKey.value = selectedProductionDeviceKeys.value[0]
  }
}

const resetProductionDeviceParameterDraft = () => {
  for (const deviceKey of Object.keys(deviceParameterDraft)) {
    delete deviceParameterDraft[deviceKey]
  }
  syncProductionDeviceParameterDraft(visibleDeviceCards.value)
}

const resetProductionDeviceMeteringValidityDraft = () => {
  for (const deviceKey of Object.keys(deviceMeteringValidityDraft)) {
    delete deviceMeteringValidityDraft[deviceKey]
  }
  syncProductionDeviceMeteringValidityDraft(visibleDeviceCards.value)
}

const cloneProductionDeviceParameters = (
  source: Record<string, ProductionDeviceParameterDraft>
) => Object.fromEntries(
  Object.entries(source).map(([deviceKey, parameters]) => [deviceKey, { ...parameters }])
) as Record<string, ProductionDeviceParameterDraft>

function replaceReactiveRecord<T>(target: Record<string, T>, source: Record<string, T>) {
  for (const key of Object.keys(target)) {
    delete target[key]
  }
  Object.assign(target, source)
}

const buildProductionMaterialDeviceMemoryKey = (materialKey: string) => {
  const activeOrder = deviceState.selectedActiveOrder
  const process = deviceState.selectedProcess
  const routeVersionId = activeOrder?.routeVersionId
  if (!routeVersionId || !activeOrder.routeId || !isFrontlineProductionProcess(process)
      || !process.routeProcessId || !process.processId) {
    console.error(`设备参数记忆缺少路线版本或工序身份：materialId=${materialKey}`)
    throw new Error('设备参数记忆无法保存：当前订单未关联有效的路线版本或生产工序，请刷新后核对。')
  }
  const scope = [process.processId, materialKey].join(':')
  // 发布时会重建 routeProcessId。版本内保留原键，跨版本用路线和工序的唯一组合。
  return {
    version: buildProductionMaterialDeviceMemoryStorageKey(`${routeVersionId}:${process.routeProcessId}:${scope}`),
    selection: buildProductionMaterialDeviceMemoryStorageKey(`selection:${activeOrder.routeId}:${scope}`)
  }
}

const buildProductionMaterialDeviceMemoryStorageKey = (memoryKey: string) => {
  const loginUserId = String(userStore.getUser?.id ?? '')
  if (!/^[1-9]\d*$/.test(loginUserId)) {
    throw new Error('设备参数记忆缺少当前登录账号身份。')
  }
  const tenant = getTenantId()
  if (!tenant) throw new Error('设备参数记忆缺少当前租户。')
  return `${PRODUCTION_MATERIAL_DEVICE_MEMORY_STORAGE_PREFIX}:${tenant}:${getVisitTenantId() ?? tenant}:${loginUserId}:${memoryKey}`
}

const buildProductionProcessDeviceMemoryKey = () => {
  // 后端的 Long 产品ID超出 JS 安全整数范围时以字符串返回，记忆键必须保留原始精度。
  const productId = String(deviceState.selectedActiveOrder?.productId ?? '')
  if (!/^[1-9]\d*$/.test(productId)) {
    throw new Error('设备参数记忆缺少当前订单的产品身份。')
  }
  return buildProductionMaterialDeviceMemoryKey(`product:${productId}`)
}

const parseProductionMaterialDeviceMemory = (raw: string): ProductionMaterialDeviceDraftState => {
  const parsed = JSON.parse(raw) as Partial<ProductionMaterialDeviceDraftState> | null
  if (!parsed || typeof parsed !== 'object' || !Array.isArray(parsed.selectedDeviceKeys)
      || !parsed.deviceParameters || typeof parsed.deviceParameters !== 'object'
      || !parsed.deviceMeteringValidity || typeof parsed.deviceMeteringValidity !== 'object') {
    throw new Error('设备参数记忆格式无效，请联系管理员核对本机保存的设备参数。')
  }
  return {
    selectedDeviceKey: typeof parsed.selectedDeviceKey === 'string'
      ? parsed.selectedDeviceKey
      : undefined,
    selectedDeviceKeys: parsed.selectedDeviceKeys.map(String),
    deviceParameters: cloneProductionDeviceParameters(parsed.deviceParameters),
    deviceMeteringValidity: { ...parsed.deviceMeteringValidity }
  }
}

type ProductionDeviceMemoryKeys = ReturnType<typeof buildProductionMaterialDeviceMemoryKey>

const loadProductionMaterialDeviceMemory = (
  { version, selection }: ProductionDeviceMemoryKeys
): ProductionMaterialDeviceDraftState | undefined => {
  if (productionMaterialLastDeviceDrafts[version]) {
    return productionMaterialLastDeviceDrafts[version]
  }
  const raw = localStorage.getItem(version)
  if (raw !== null) {
    const memory = parseProductionMaterialDeviceMemory(raw)
    syncProductionDeviceParameterDraft(visibleDeviceCards.value, memory.deviceParameters, true)
    productionMaterialLastDeviceDrafts[version] = memory
    return memory
  }

  const shared = localStorage.getItem(selection)
  if (shared === null) {
    return undefined
  }
  const saved = JSON.parse(shared) as Partial<ProductionMaterialDeviceDraftState> | null
  if (!Array.isArray(saved?.selectedDeviceKeys) || !saved.selectedDeviceKeys.every(key => typeof key === 'string')
      || (saved.selectedDeviceKey !== undefined && typeof saved.selectedDeviceKey !== 'string')) {
    throw new Error('设备选择记忆格式无效，请联系管理员核对本机保存的设备选择。')
  }
  // 新版可能移除设备或将多选组改为单选组，单选时优先保留上次正在查看的设备。
  const devices = new Map(visibleDeviceCards.value.map(device => [device.key, device]))
  const selected = new Set(saved.selectedDeviceKeys)
  const active = saved.selectedDeviceKey && selected.has(saved.selectedDeviceKey)
    ? devices.get(saved.selectedDeviceKey)
    : undefined
  const singleGroups = new Set<string>()
  const selectedDeviceKeys = [...selected].filter(key => {
    const device = devices.get(key)
    if (!device) return false
    if (device.selectionMode !== 'SINGLE') return true
    if (active && active.deviceGroupKey === device.deviceGroupKey) return key === active.key
    if (singleGroups.has(device.deviceGroupKey)) return false
    singleGroups.add(device.deviceGroupKey)
    return true
  })
  const deviceParameters: Record<string, ProductionDeviceParameterDraft> = {}
  syncProductionDeviceParameterDraft(visibleDeviceCards.value, deviceParameters)
  return {
    selectedDeviceKey: active?.key,
    selectedDeviceKeys,
    deviceParameters,
    deviceMeteringValidity: {}
  }
}

const saveProductionMaterialDeviceMemory = (
  { version, selection }: ProductionDeviceMemoryKeys,
  memory: ProductionMaterialDeviceDraftState
) => {
  localStorage.setItem(version, JSON.stringify(memory))
  productionMaterialLastDeviceDrafts[version] = memory
  localStorage.setItem(selection, JSON.stringify({
    selectedDeviceKey: memory.selectedDeviceKey,
    selectedDeviceKeys: memory.selectedDeviceKeys
  }))
}

const createProductionMaterialDraftState = (materialKey: string): ProductionMaterialDraftState => {
  const memoryKey = buildProductionMaterialDeviceMemoryKey(materialKey)
  const lastDeviceDraft = loadProductionMaterialDeviceMemory(memoryKey)
  return {
    outputQuantity: undefined,
    defectQuantities: Object.fromEntries(
      configuredDefectReasons.value.map((defect) => [defect.key, 0])
    ),
    selectedDeviceKey: lastDeviceDraft?.selectedDeviceKey,
    selectedDeviceKeys: [...(lastDeviceDraft?.selectedDeviceKeys || [])],
    deviceParameters: lastDeviceDraft
      ? cloneProductionDeviceParameters(lastDeviceDraft.deviceParameters)
      : cloneProductionDeviceParameters(deviceParameterDraft),
    deviceMeteringValidity: lastDeviceDraft
      ? { ...lastDeviceDraft.deviceMeteringValidity }
      : { ...deviceMeteringValidityDraft }
  }
}

const persistActiveProductionMaterialDraft = () => {
  const materialKey = selectedProductionMaterialKey.value
  if (!materialKey || !productionMaterialDrafts[materialKey]) {
    return
  }
  Object.assign(productionMaterialDrafts[materialKey], {
    defectQuantities: { ...productionDefectDraft },
    selectedDeviceKey: selectedProductionDeviceKey.value,
    selectedDeviceKeys: [...selectedProductionDeviceKeys.value],
    deviceParameters: cloneProductionDeviceParameters(deviceParameterDraft),
    deviceMeteringValidity: { ...deviceMeteringValidityDraft }
  })
}

const restoreProductionMaterialDraft = (materialKey: string) => {
  const materialDraft = productionMaterialDrafts[materialKey]
  if (!materialDraft) {
    throw new Error('未找到当前物料的报工草稿，请重新选择物料并核对报工数量。')
  }
  replaceReactiveRecord(productionDefectDraft, { ...materialDraft.defectQuantities })
  for (const defect of configuredDefectReasons.value) {
    if (productionDefectDraft[defect.key] === undefined) {
      productionDefectDraft[defect.key] = 0
    }
  }
  restoreProductionDeviceDraft(materialDraft)
}

const restoreProductionDeviceDraft = (materialDraft: ProductionMaterialDeviceDraftState) => {
  replaceReactiveRecord(
    deviceParameterDraft,
    cloneProductionDeviceParameters(materialDraft.deviceParameters)
  )
  syncProductionDeviceParameterDraft(visibleDeviceCards.value)
  replaceReactiveRecord(deviceMeteringValidityDraft, { ...materialDraft.deviceMeteringValidity })
  syncProductionDeviceMeteringValidityDraft(visibleDeviceCards.value)
  selectedProductionDeviceKey.value = visibleDeviceCards.value.some(
    (device) => device.key === materialDraft.selectedDeviceKey
  )
    ? materialDraft.selectedDeviceKey
    : undefined
  selectedProductionDeviceKeys.value = (materialDraft.selectedDeviceKeys || []).filter((key) =>
    visibleDeviceCards.value.some((device) => device.key === key)
  )
  ensureProductionDefaultDeviceSelection(visibleDeviceCards.value)
}

const clearProductionMaterialDrafts = () => {
  productionMaterialScopeConfirmed.value = false
  for (const materialKey of Object.keys(productionMaterialDrafts)) {
    delete productionMaterialDrafts[materialKey]
  }
  selectedProductionMaterialKey.value = undefined
  selectedProductionDeviceKey.value = undefined
  selectedProductionDeviceKeys.value = []
  replaceReactiveRecord(productionDefectDraft, {})
  resetProductionDeviceParameterDraft()
  resetProductionDeviceMeteringValidityDraft()
}

const syncProductionMaterialDrafts = (materials: ProductionMaterialOption[]) => {
  if (!materials.length) {
    clearProductionMaterialDrafts()
    if (!isPqcMode.value && deviceState.runtimeConfig && isFrontlineProductionProcess(deviceState.selectedProcess)) {
      const memory = loadProductionMaterialDeviceMemory(buildProductionProcessDeviceMemoryKey())
      if (memory) {
        restoreProductionDeviceDraft(memory)
      }
    }
    ensureProductionDefaultDeviceSelection(visibleDeviceCards.value)
    return
  }
  const materialKeys = new Set(materials.map((material) => material.key))
  for (const materialKey of Object.keys(productionMaterialDrafts)) {
    if (!materialKeys.has(materialKey)) {
      delete productionMaterialDrafts[materialKey]
    }
  }
  for (const material of materials) {
    if (!productionMaterialDrafts[material.key]) {
      productionMaterialDrafts[material.key] = createProductionMaterialDraftState(material.key)
    }
  }
  const activeMaterialKey = selectedProductionMaterialKey.value
  productionMaterialScopeConfirmed.value = materials.length === 1 ||
    Boolean(activeMaterialKey && materialKeys.has(activeMaterialKey) && productionMaterialScopeConfirmed.value)
  selectedProductionMaterialKey.value = activeMaterialKey && materialKeys.has(activeMaterialKey)
    ? activeMaterialKey
    : materials[0].key
  restoreProductionMaterialDraft(selectedProductionMaterialKey.value)
}

const resetProductionMaterialDrafts = () => {
  inputLossEditor.value?.reset()
  inputLossRows.value = []
  inputLossReasonIds.value = [OTHER_INPUT_LOSS]
  showOutputLoss.value = false
  clearProductionMaterialDrafts()
  syncProductionMaterialDrafts(configuredProductionMaterials.value)
}

const switchProductionMaterial = (materialKey: string) => {
  if (!productionMaterialDrafts[materialKey]) {
    throw new Error('报工物料不属于当前工序，请重新选择工序和物料。')
  }
  productionMaterialScopeConfirmed.value = true
  if (materialKey === selectedProductionMaterialKey.value) {
    return
  }
  persistActiveProductionMaterialDraft()
  selectedProductionMaterialKey.value = materialKey
  restoreProductionMaterialDraft(materialKey)
}

const formatProductionMaterialName = (material: ProductionMaterialOption) => {
  const hasSameName = configuredProductionMaterials.value.some(candidate =>
    candidate.key !== material.key && candidate.materialName === material.materialName
  )
  if (!hasSameName) {
    return material.materialName
  }
  const materialCode = material.materialCode?.trim()
  if (!materialCode) {
    throw new Error('同名输出物料缺少正式物料编码，请刷新订单并核对物料主档')
  }
  return `${material.materialName} / ${materialCode}`
}

const activeProductionDevice = computed(() =>
  selectedProductionDeviceKeys.value.includes(selectedProductionDeviceKey.value || '')
    ? visibleDeviceCards.value.find((device) => device.key === selectedProductionDeviceKey.value)
    : undefined
)

const selectedProductionDeviceCards = computed(() =>
  visibleDeviceCards.value.filter((device) => selectedProductionDeviceKeys.value.includes(device.key))
)

const showProductionDeviceParameters = (deviceKey: string) => {
  if (payloadLoading.value || !selectedProductionDeviceKeys.value.includes(deviceKey)) {
    return
  }
  selectedProductionDeviceKey.value = deviceKey
}

const toggleProductionDeviceSelection = (device: ProductionDeviceCard) => {
  if (payloadLoading.value) {
    return
  }
  const selected = new Set(selectedProductionDeviceKeys.value)
  if (selected.has(device.key)) {
    selected.delete(device.key)
    delete deviceParameterDraft[device.key]
    delete deviceMeteringValidityDraft[device.key]
    selectedProductionDeviceKeys.value = [...selected]
    if (selectedProductionDeviceKey.value === device.key) {
      selectedProductionDeviceKey.value = selectedProductionDeviceKeys.value[0]
    }
    return
  }
  if (device.selectionMode === 'SINGLE') {
    for (const groupDevice of visibleDeviceCards.value) {
      if (groupDevice.deviceGroupKey === device.deviceGroupKey) {
        selected.delete(groupDevice.key)
      }
    }
  }
  selected.add(device.key)
  selectedProductionDeviceKeys.value = [...selected]
  selectedProductionDeviceKey.value = device.key
  syncProductionDeviceParameterDraft(visibleDeviceCards.value)
  syncProductionDeviceMeteringValidityDraft(visibleDeviceCards.value)
}

const isProductionSelfCheckNarrativeDevice = (device?: ProductionDeviceCard) =>
  Boolean(
    device?.deviceCode?.trim() === PRESSURE_PUMP_DETECTION_DEVICE_CODE &&
    selectedProcessLabel.value.includes(PRESSURE_PUMP_DETECTION_PROCESS_KEYWORD)
  )

const activeProductionSelfCheckNarrative = computed(() =>
  isProductionSelfCheckNarrativeDevice(activeProductionDevice.value)
    ? PRESSURE_PUMP_DETECTION_SELF_CHECK_NARRATIVE
    : undefined
)

const getProductionSubmittableParameters = (device?: ProductionDeviceCard) => {
  if (!device) {
    return []
  }
  if (isProductionSelfCheckNarrativeDevice(device)) {
    return []
  }
  return device.parameters
}

const getProductionDeviceDetailParameters = (device?: ProductionDeviceCard) =>
  getProductionSubmittableParameters(device).filter(
    (parameter) => !isProductionDeviceMeteringValidityParameter(parameter)
  )

const activeProductionClearanceConfirmation = computed(() =>
  activeProductionClearanceConfirmationKey.value
    ? FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS.find(
        (confirmation) => confirmation.key === activeProductionClearanceConfirmationKey.value
      )
    : undefined
)

const switchableProcessOptions = computed(() => {
  const seen = new Set<string>()
  return deviceState.processOptions.filter((process) => {
    const key = isFrontlinePqcProcess(process)
      ? `QA-${process.regulationVersionId}-${process.qaProcessId}`
      : `MES-${process.activeOrderId}-${process.routeId}-${process.routeProcessId}-${process.processId}`
    if (seen.has(key)) {
      return false
    }
    seen.add(key)
    return true
  })
})

const allSwitchablePqcProcessOptions = computed(() =>
  switchableProcessOptions.value.filter(isFrontlinePqcProcess)
)
const pqcProductionNotice = computed(() => {
  const notices = new Set(allSwitchablePqcProcessOptions.value
    .filter(p => p.activeOrderId === selectedActiveOrder.value?.activeOrderId)
    .flatMap(p => p.pqcTaskOptions.map(t => t.productionNotice)))
  return ['生产已撤回', '生产已更正', '生产已补报', '生产日期待核对'].find(text => notices.has(text))
})
const getPqcProcessForTaskOption = (taskOption?: PqcTaskOptionSnapshot) => {
  if (!taskOption) return undefined
  const selected = deviceState.selectedProcess
  if (isFrontlinePqcProcess(selected) && selected.regulationVersionId === taskOption.regulationVersionId &&
      selected.qaProcessId === taskOption.qaProcessId) {
    return selected
  }
  return allSwitchablePqcProcessOptions.value.find((process) =>
    process.regulationVersionId === taskOption.regulationVersionId &&
    process.qaProcessId === taskOption.qaProcessId
  )
}
const isPqcFinalProcess = (process: FrontlinePqcProcessVO) =>
  process.pqcTaskOptions.some(task => task.inspectionRuleKey === 'FINAL') ||
  (process.inspectionTypeRules.some(rule => rule.key === 'FINAL' && rule.required) &&
    process.inspectionItems.some(item => item.applicableInspectionTypes.includes('FINAL')))
const pqcFinalEligibleProcesses = computed(() => allSwitchablePqcProcessOptions.value.filter(isPqcFinalProcess))
const selectedPqcDailyProcesses = computed(() => allSwitchablePqcProcessOptions.value
  .filter(process => selectedPqcDailyProcessIds.value.has(process.qaProcessId))
  .map(process => ({
    ...process,
    pqcTaskOptions: process.pqcTaskOptions.filter(task =>
      task.inspectionRuleKey === 'FINAL' || task.businessDate === selectedPqcBusinessDate.value)
  })))

const selectedPqcRange = ref<string | typeof ALL_PQC_RANGES>(ALL_PQC_RANGES)
const pqcRangePreferenceError = ref('')
const pqcRangeNames = computed(() => [...new Set(allSwitchablePqcProcessOptions.value
  .map(process => process.batchRangeName).filter((name): name is string => Boolean(name)))])

const pqcRouteInspectionRows = computed<PqcRouteInspectionRow[]>(() =>
  allSwitchablePqcProcessOptions.value.flatMap((process) => {
    const tasks = getBrowsablePqcTaskOptions(process, !isPqcSpecificTaskEntry.value)
    const split = tasks.some(task => task.dailyProductionQuantity != null)
    const days: (string | undefined)[] = split
      ? [...new Set(tasks.filter(t => t.inspectionRuleKey !== 'FINAL').map(t => t.businessDate))].sort()
      : [undefined]
    if (split && tasks.some(t => t.inspectionRuleKey === 'FINAL')) days.push('FINAL')
    return days.flatMap(inspectionDay => {
      const dayTasks = tasks.filter(task => inspectionDay === undefined ||
        (task.inspectionRuleKey === 'FINAL' ? inspectionDay === 'FINAL' : task.businessDate === inspectionDay))
      const dailySource = dayTasks.find(task => task.inspectionRuleKey !== 'FINAL' && task.taskStatus === 'PENDING')
        ?? dayTasks.find(task => task.inspectionRuleKey !== 'FINAL')
      return process.inspectionItems.flatMap((sourceItem) =>
        PQC_INSPECTION_RULE_ORDER
          .filter((ruleKey) => sourceItem.applicableInspectionTypes.includes(PQC_INSPECTION_RULE_TYPES[ruleKey]) &&
            process.inspectionTypeRules.some(rule => rule.key === ruleKey) &&
            (ruleKey !== 'FINAL' || process.finalInspectionApplicable))
          .map((ruleKey) => {
            const taskOption = dayTasks
              .filter((task) => task.inspectionRuleKey === ruleKey &&
                (ruleKey !== 'PATROL' || selectedPqcPatrolRound.value === undefined ||
                  task.roundNo === selectedPqcPatrolRound.value) &&
                pqcTaskOptionIncludesItem(task, sourceItem.itemCode))
              .sort((left, right) => {
                if (left.pqcTaskId === activePqcTaskOptionId.value) return -1
                if (right.pqcTaskId === activePqcTaskOptionId.value) return 1
                return right.roundNo - left.roundNo || right.pqcTaskId - left.pqcTaskId
              })[0]
            const taskItem = taskOption?.inspectionItems.find((item) => item.itemCode === sourceItem.itemCode)
            return {
              inspectionDay,
              dailySource,
              outsideBatchRange: Boolean(pqcRangePreferenceError.value ||
                (process.batchRangeName && selectedPqcRange.value !== ALL_PQC_RANGES &&
                  process.batchRangeName !== selectedPqcRange.value)),
              rowKey: `${process.regulationVersionId}:${process.qaProcessId}:${sourceItem.itemCode}:${ruleKey}:${taskOption?.pqcTaskId}`,
              ruleKey,
              process,
              item: mapPqcInspectionItem(taskItem || sourceItem),
              taskOption,
              approval: getPqcRowApproval(taskOption),
              isApplicable: true
            }
          })
          .filter(row => row.taskOption !== undefined)
      )
    })
  })
)

interface PqcSignatureGroup {
  rowspan: number
  pendingTasks: Map<number, PqcRouteInspectionRow>
  invalidSignature?: boolean
  pendingTimeWarning?: boolean
  signers: Map<number, { name: string; at: Date; signedAt?: string | number; businessOccurredAt?: string | null; timeWarning: boolean }>
}

// 只按表格实际显示的任务分组。首行代表整道工序，即使首行本身已签名。
const pqcSignatureGroups = computed(() => {
  const rows = pqcRouteInspectionRows.value
  const groups = new Map<string, PqcSignatureGroup>()
  let group: PqcSignatureGroup | undefined
  let previous: PqcRouteInspectionRow | undefined
  for (const row of rows) {
    if (!group || previous?.inspectionDay !== row.inspectionDay || !isSameProcess(previous?.process, row.process)) {
      group = { rowspan: 0, pendingTasks: new Map(), signers: new Map() }
      groups.set(row.rowKey, group)
    }
    previous = row
    group.rowspan++
    const task = row.taskOption
    if (task?.taskStatus === 'PENDING' && !group.pendingTasks.has(task.pqcTaskId)) {
      group.pendingTasks.set(task.pqcTaskId, row)
      if (task.productionTimeWarning) group.pendingTimeWarning = true
    } else if (task?.taskStatus === 'SUBMITTED' || task?.taskStatus === 'CONFIRMED') {
      const { submittedById, submittedByName, submittedAt } = task
      const time = toDateTimeValue(submittedAt)
      if (submittedById == null || !submittedByName || !time) {
        group.invalidSignature = true
        continue
      }
      // 以提交顺序确定同一检验员的最后一次签名，补签时所选日期可以早于上一次。
      const previous = group.signers.get(submittedById)
      if (!previous || time > previous.at) {
        group.signers.set(submittedById, {
          name: submittedByName, at: time, signedAt: task.signedAt, businessOccurredAt: task.businessOccurredAt,
          timeWarning: Boolean(previous?.timeWarning || task.productionTimeWarning)
        })
      } else if (task.productionTimeWarning) {
        previous.timeWarning = true
      }
    }
  }
  return groups
})

interface PqcInspectionPair {
  first: PqcRouteInspectionRow
  patrol: PqcRouteInspectionRow
  method: boolean
  equipment: boolean
}

const canSharePqcEquipment = (first: PqcRouteInspectionRow, patrol: PqcRouteInspectionRow) => {
  const a = first.taskOption
  const b = patrol.taskOption
  if (!a || !b || !isEqual(first.item.equipmentOptions, patrol.item.equipmentOptions)) return false
  if (!hasPqcEquipmentOptions(first.item) || (isPqcInspectionRowSigned(first) && isPqcInspectionRowSigned(patrol))) {
    return getPqcSubmittedEquipmentNumber(first.item, a) === getPqcSubmittedEquipmentNumber(patrol.item, b)
  }
  // 退回更正和已签名的记录不能被另一行的编辑覆盖。
  if (a.taskStatus !== 'PENDING' || b.taskStatus !== 'PENDING' || a.returnedSubmission || b.returnedSubmission) return false
  const left = pqcItemSelections[getPqcItemSelectionKey(a, first.item.key)]
  const right = pqcItemSelections[getPqcItemSelectionKey(b, patrol.item.key)]
  return left?.selectedEquipmentId === right?.selectedEquipmentId &&
    left?.selectedEquipmentNumber === right?.selectedEquipmentNumber
}

// 只配对当前表格中同一正式项目的相邻首检、巡检；末检和同名的其他项目不参与。
const pqcInspectionPairs = computed(() => {
  const rows = pqcRouteInspectionRows.value
  const pairs = new Map<string, PqcInspectionPair>()
  for (let i = 1; i < rows.length; i++) {
    const first = rows[i - 1]
    const patrol = rows[i]
    if (first.inspectionDay !== patrol.inspectionDay || first.ruleKey !== 'FIRST' || patrol.ruleKey !== 'PATROL' ||
        first.item.key !== patrol.item.key || !isSameProcess(first.process, patrol.process)) continue
    const pair = {
      first, patrol,
      method: formatPqcMethodSummary(first.item) === formatPqcMethodSummary(patrol.item) &&
        first.item.standardText === patrol.item.standardText,
      equipment: canSharePqcEquipment(first, patrol)
    }
    pairs.set(first.rowKey, pair)
    pairs.set(patrol.rowKey, pair)
  }
  return pairs
})

const activePqcFactsPair = computed(() => {
  const facts = activePqcFacts.value
  const pair = facts && pqcInspectionPairs.value.get(facts.rowKey)
  return pair?.method ? pair : undefined
})

const pqcInspectionCellSpanMethod = ({ row, rowIndex, column }: {
  row: PqcRouteInspectionRow
  rowIndex: number
  column: { type: string; columnKey?: string }
}) => {
  if (column.type === 'selection' || column.columnKey === 'pqc-process' || column.columnKey === 'pqc-signature') {
    const group = pqcSignatureGroups.value.get(row.rowKey)
    return group ? { rowspan: group.rowspan, colspan: 1 } : { rowspan: 0, colspan: 0 }
  }
  if (column.columnKey === 'pqc-method' || column.columnKey === 'pqc-equipment') {
    const pair = pqcInspectionPairs.value.get(row.rowKey)
    if (column.columnKey === 'pqc-method' ? pair?.method : pair?.equipment) {
      return row.ruleKey === 'FIRST' ? { rowspan: 2, colspan: 1 } : { rowspan: 0, colspan: 0 }
    }
  }
  if (column.columnKey !== 'pqc-item') return { rowspan: 1, colspan: 1 }
  const rows = pqcRouteInspectionRows.value
  const sameItem = (candidate: PqcRouteInspectionRow) =>
    candidate.inspectionDay === row.inspectionDay && isSameProcess(candidate.process, row.process) &&
    candidate.item.label === row.item.label
  if (rowIndex > 0 && sameItem(rows[rowIndex - 1])) return { rowspan: 0, colspan: 0 }
  let rowspan = 1
  while (rowIndex + rowspan < rows.length && sameItem(rows[rowIndex + rowspan])) rowspan += 1
  return { rowspan, colspan: 1 }
}

const isPqcActiveInspectionRow = (row: PqcRouteInspectionRow) =>
  Boolean(row.taskOption && activePqcTaskOption.value?.pqcTaskId === row.taskOption.pqcTaskId)

const isPqcEquipmentSelectionReadonly = (row: PqcRouteInspectionRow) =>
  !row.taskOption || ['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(row.taskOption.taskStatus)

const isPqcInspectionRowEditable = (row: PqcRouteInspectionRow) =>
  Boolean(row.taskOption && row.item.type === 'choice' &&
    !['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(row.taskOption.taskStatus))

const isPqcInspectionRowSigned = (row: PqcRouteInspectionRow) =>
  Boolean(row.taskOption && ['SUBMITTED', 'CONFIRMED'].includes(row.taskOption.taskStatus))

const isPqcReceiptAwaitingDetail = (row: PqcRouteInspectionRow) =>
  Boolean(isPqcInspectionRowSigned(row) && row.taskOption?.submittedEventId && !row.taskOption.submittedInspection)

const selectPqcInspectionRowResult = async (row: PqcRouteInspectionRow, result: PqcChoiceResult) => {
  if (!isPqcInspectionRowEditable(row) || isPqcNavigationUnavailable.value || pqcSubmitResultUncertain.value) return
  await activatePqcInspectionRow(row)
  if (activePqcTaskOptionId.value !== row.taskOption?.pqcTaskId || pqcSelectedTaskReadonly.value) return
  applyPqcBulkChoice(row.item.key, result, row.taskOption)
}

const describePqcTaskIdentity = (task?: PqcTaskOptionSnapshot) => task ? ({
  pqcTaskId: task.pqcTaskId,
  regulationVersionId: task.regulationVersionId,
  qaProcessId: task.qaProcessId,
  qaItemCode: task.qaItemCode,
  inspectionType: task.inspectionType,
  inspectionRuleKey: task.inspectionRuleKey,
  businessDate: task.businessDate,
  shiftCode: task.shiftCode,
  roundNo: task.roundNo,
  taskStatus: task.taskStatus,
  itemCodes: task.inspectionItems.map(item => item.itemCode)
}) : undefined

const signPqcInspectionRow = async (head: PqcRouteInspectionRow) => {
  if (pqcBatchSelectionMode.value || pqcBatchSignatureValidating.value || payloadLoading.value ||
      hasReturnNotification.value || isInitialHandoffBlocked.value || isPqcNavigationUnavailable.value) return
  const group = pqcSignatureGroups.value.get(head.rowKey)
  const row = group?.pendingTasks.values().next().value
  if (!group || !row?.taskOption) return
  const taskIds = [...group.pendingTasks.keys()]
  console.info('[PQC签名诊断] 点击工序签名', {
    taskIds,
    rowKey: row.rowKey,
    rowItemCode: row.item.key,
    rowProcess: {
      activeOrderId: row.process.activeOrderId,
      routeId: row.process.routeId,
      regulationVersionId: row.process.regulationVersionId,
      qaProcessId: row.process.qaProcessId
    },
    rowTask: describePqcTaskIdentity(row.taskOption),
    selectedActiveOrderId: deviceState.selectedActiveOrder?.activeOrderId,
    selectedProcess: isFrontlinePqcProcess(deviceState.selectedProcess) ? {
      activeOrderId: deviceState.selectedProcess.activeOrderId,
      regulationVersionId: deviceState.selectedProcess.regulationVersionId,
      qaProcessId: deviceState.selectedProcess.qaProcessId
    } : undefined,
    activePqcTaskOptionId: activePqcTaskOptionId.value,
    actualEmployeeId: deviceState.selectedEmployee?.userId
  })
  await activatePqcInspectionRow(row)
  console.info('[PQC签名诊断] 行任务激活后状态', {
    rowTask: describePqcTaskIdentity(row.taskOption),
    selectedActiveOrderId: deviceState.selectedActiveOrder?.activeOrderId,
    selectedProcessIdentity: isFrontlinePqcProcess(deviceState.selectedProcess) ? {
      activeOrderId: deviceState.selectedProcess.activeOrderId,
      regulationVersionId: deviceState.selectedProcess.regulationVersionId,
      qaProcessId: deviceState.selectedProcess.qaProcessId
    } : undefined,
    activePqcTaskOptionId: activePqcTaskOptionId.value,
    actualEmployeeId: deviceState.selectedEmployee?.userId
  })
  if (activePqcTaskOptionId.value !== row.taskOption.pqcTaskId) return
  const currentGroup = pqcSignatureGroups.value.get(head.rowKey)
  if (!currentGroup || currentGroup.pendingTasks.size !== taskIds.length ||
      taskIds.some(id => !currentGroup.pendingTasks.has(id))) {
    showFrontlineError('工序检验任务已变化，请核对后重新签名。')
    return
  }
  if (taskIds.length > 1) {
    await handlePqcBatchSignatureAction(taskIds)
    return
  }
  pqcRowSignatureTaskId.value = row.taskOption.pqcTaskId
  await handleValidate(row.taskOption)
  if (!pqcSignatureDialogVisible.value) pqcRowSignatureTaskId.value = undefined
}

const hasPqcBatchSelectableRows = computed(() =>
  pqcRouteInspectionRows.value.some((row) => !row.outsideBatchRange && row.taskOption?.taskStatus === 'PENDING')
)

const hasPqcBatchPassChoices = computed(() =>
  pqcRouteInspectionRows.value.some((row) => !row.outsideBatchRange && row.isApplicable && row.item.type === 'choice' &&
    row.taskOption?.taskStatus === 'PENDING' && pqcBatchSelectedTaskIds.value.includes(row.taskOption.pqcTaskId))
)

const handlePqcBatchPass = () => {
  if (isPqcNavigationUnavailable.value || payloadLoading.value || pqcBatchSignatureValidating.value ||
      hasReturnNotification.value || isInitialHandoffBlocked.value) return

  const selectedIds = new Set(pqcBatchSelectedTaskIds.value)
  if (!selectedIds.size) {
    message.info('请先勾选需要批量合格的工序。')
    return
  }
  const pendingChoiceRows = pqcRouteInspectionRows.value.filter((row) =>
    !row.outsideBatchRange && row.isApplicable && row.item.type === 'choice' && row.taskOption?.taskStatus === 'PENDING' &&
    selectedIds.has(row.taskOption.pqcTaskId))
  if (!pendingChoiceRows.length) {
    message.info('当前没有可批量合格的选择类检验项目。')
    return
  }

  clearFrontlineError()
  let plannedUpdates: Array<{ taskOption: PqcTaskOptionSnapshot; stateKey: string; currentValues: string[]; values: string[] }>
  try {
    plannedUpdates = pendingChoiceRows.map((row) => {
      const taskOption = row.taskOption
      if (!taskOption) throw new Error(row.item.label + '缺少待填写的PQC任务。')
      const quantity = getPqcInspectionQuantityForItem(taskOption, row.item.key)
      const stateKey = getPqcPieceStateKeyForTask(row.item.key, taskOption)
      if (!stateKey) throw new Error(row.item.label + '缺少检验任务上下文，无法批量填写。')
      const currentValues = getPqcStoredPieceValues(row.item.key, taskOption)
      const values = fillMissingPqcChoiceValues(currentValues, quantity)
      return { taskOption, stateKey, currentValues, values }
    })
  } catch (error) {
    showFrontlineError(error)
    return
  }

  let updatedItemCount = 0
  for (const { taskOption, stateKey, currentValues, values } of plannedUpdates) {
    if (values.every((value, index) => value === currentValues[index])) continue
    pqcPieceValues[stateKey] = values
    delete pqcChoiceEditingStateKeys[stateKey]
    markPqcTaskTouched(taskOption)
    updatedItemCount += 1
  }
  if (updatedItemCount) {
    message.success('已将 ' + updatedItemCount + ' 个选择类检验项目的空白结果设为合格；数值类项目已跳过。')
  } else {
    message.info('没有需要批量填写的选择类检验结果；数值类项目已跳过。')
  }
}

const isPqcBatchRowSelectable = (row: PqcRouteInspectionRow) =>
  Boolean(!row.outsideBatchRange && pqcSignatureGroups.value.get(row.rowKey)?.pendingTasks.size &&
    !isPqcNavigationUnavailable.value && !pqcBatchSignatureValidating.value &&
    !pqcSubmitResultUncertain.value && !payloadLoading.value)

const handlePqcBatchSelectionChange = (rows: PqcRouteInspectionRow[]) => {
  if (pqcBatchSignatureValidating.value || payloadLoading.value) return
  const selectedKeys = new Set(rows.filter(isPqcBatchRowSelectable).map(row => row.rowKey))
  const selectedTaskIds = new Set<number>()
  for (const [key, group] of pqcSignatureGroups.value) {
    if (!selectedKeys.has(key)) continue
    for (const id of group.pendingTasks.keys()) selectedTaskIds.add(id)
  }
  pqcBatchSelectedTaskIds.value = [...selectedTaskIds]
  pqcBatchSelectedProcessCount.value = selectedKeys.size
}

const resetPqcBatchSignatureState = () => {
  pqcBatchSignatureTaskIds.value = []
  pqcBatchSelectedTaskIds.value = []
  pqcBatchSelectedProcessCount.value = 0
  pqcBatchSelectionMode.value = false
  void nextTick(() => pqcInspectionTableRef.value?.clearSelection())
}

const restorePqcRangePreference = () => {
  if (!isPqcMode.value) return
  const savedRange = readPreference('inspection.range')
  if (isPqcSpecificTaskEntry.value || !currentLoginUserId.value || !selectedActiveOrder.value || savedRange === undefined) {
    selectedPqcRange.value = ALL_PQC_RANGES
    pqcRangePreferenceError.value = ''
    return
  }
  // 订单先选中，工序与范围稍后才返回，加载中不能判断已记住的范围是否有效。
  if (activeOrderSelectionLoading.value || deviceState.loadingProcesses) return
  selectedPqcRange.value = savedRange === String(ALL_PQC_RANGES) ? ALL_PQC_RANGES : savedRange
  pqcRangePreferenceError.value = selectedPqcRange.value !== ALL_PQC_RANGES &&
    !pqcRangeNames.value.includes(savedRange)
    ? `已记住的检验范围“${savedRange}”在当前订单不可用，请重新选择检验范围。`
    : ''
}
const rememberPqcRangePreference = (range: string | typeof ALL_PQC_RANGES) => {
  if (range !== ALL_PQC_RANGES && !pqcRangeNames.value.includes(range)) return
  pqcRangePreferenceError.value = ''
  if (!isPqcMode.value || isPqcSpecificTaskEntry.value || !selectedActiveOrder.value ||
      activeOrderSelectionLoading.value || deviceState.loadingProcesses) return
  rememberPreference('inspection.range', String(range))
}
watch([
  currentLoginUserId, isPqcSpecificTaskEntry, preferencesEnabled,
  () => selectedActiveOrder.value?.activeOrderId,
  () => activeOrderSelectionLoading.value || deviceState.loadingProcesses,
  () => JSON.stringify(pqcRangeNames.value)
], restorePqcRangePreference, { flush: 'sync' })
watch([selectedPqcRange, pqcRangePreferenceError], () => resetPqcBatchSignatureState(), { flush: 'sync' })

const inspectionPosition = (row: PqcRouteInspectionRow) =>
  `${row.process.regulationVersionId}:${row.process.qaProcessId}`
const rememberInspectionPosition = (row: PqcRouteInspectionRow) => {
  if (!row.outsideBatchRange && !isPqcSpecificTaskEntry.value) {
    rememberPreference('inspection.position', inspectionPosition(row))
  }
}
watch([pqcInspectionTableRef, selectedPqcRange, () => selectedActiveOrder.value?.activeOrderId], ([table]) => {
  if (!table || isPqcSpecificTaskEntry.value) return
  const position = readPreference('inspection.position')
  const row = pqcRouteInspectionRows.value.find(item => !item.outsideBatchRange && inspectionPosition(item) === position)
  if (row) table.$el.querySelector(`[data-inspection-position="${inspectionPosition(row)}"]`)?.scrollIntoView({ block: 'nearest' })
}, { flush: 'post' })

const startPqcBatchSelection = () => {
  if (!hasPqcBatchSelectableRows.value || isPqcProcessNavigationBlocked.value) return
  pqcBatchSignatureTaskIds.value = []
  pqcBatchSelectionMode.value = true
  // 有范围选项时按当前选择勾选各工序代表行，保留已手工勾选的子集。
  if (pqcRangeNames.value.length && !pqcBatchSelectedTaskIds.value.length) {
    for (const row of pqcRouteInspectionRows.value.filter(isPqcBatchRowSelectable)) {
      pqcInspectionTableRef.value?.toggleRowSelection(row, true)
    }
  }
}

const cancelPqcBatchSelection = () => resetPqcBatchSignatureState()

const handlePqcBatchSignatureAction = async (taskIds: number[]) => {
  if (pqcBatchSignatureValidating.value || payloadLoading.value) return
  const selectedTaskIds = [...taskIds]
  if (!selectedTaskIds.length) {
    showFrontlineError('请先勾选需要批量签名的工序。')
    return
  }
  pqcBatchSignatureValidating.value = true
  clearFrontlineError()
  pqcMissingInspectionCell.value = undefined
  const isCurrent = pqcSubmitGuard.capture()
  try {
    const selectedTasks = selectedTaskIds.map((taskId) => {
      const visibleRow = pqcRouteInspectionRows.value.find((row) => row.taskOption?.pqcTaskId === taskId)
      if (!visibleRow?.taskOption) throw new Error('工序检验任务已变化，请核对后重新签名。')
      if (visibleRow.outsideBatchRange && pqcBatchSelectionMode.value) {
        throw new Error('所选任务超出当前检验范围，请重新勾选。')
      }
      const taskOption = allSwitchablePqcProcessOptions.value
        .flatMap((process) => process.pqcTaskOptions)
        .filter(hasPqcTaskOptionSnapshot)
        .find((option) => option.pqcTaskId === taskId)
      if (!taskOption || taskOption.taskStatus !== 'PENDING') {
        throw new Error('所选检验任务已提交或发生变化，请刷新后重新勾选。')
      }
      return taskOption
    })
    assertPqcFormalSubmissionReady(selectedTasks)
    for (const taskOption of selectedTasks) {
      const missingCell = findPqcMissingInspectionCell(taskOption)
      if (missingCell) {
        showFrontlineError(missingCell.field === 'quantity'
          ? missingCell.itemName + '检验数量未填写，请补充后再签名。'
          : missingCell.field === 'result'
            ? missingCell.itemName + '检验结果未填写或尚未确认，请完成后再签名。'
            : missingCell.itemName + '尚未选择检验设备，请选择设备、目测或其他后再签名。',
          missingCell.field === 'quantity' ? String(missingCell.taskId) + ':' + missingCell.itemKey : undefined)
        await focusPqcMissingInspectionCell(missingCell)
        return
      }
      assertPqcSignatureAndQuantityReady(false, taskOption)
      assertPqcCurrentProcessAllMethodSubmissionReady(taskOption)
      assertPqcCurrentProcessInspectionDisplayFieldsReady(taskOption)
    }
    if (!isCurrent()) return
    pqcBatchSignatureTaskIds.value = selectedTaskIds
    pqcRowSignatureTaskId.value = undefined
    pqcSignaturePassword.value = ''
    pqcSignatureDialogVisible.value = true
  } catch (error) {
    if (isCurrent()) showFrontlineError(error)
  } finally {
    pqcBatchSignatureValidating.value = false
  }
}

const getPqcInspectionRowStatus = (row: PqcRouteInspectionRow) => {
  if (!row.isApplicable) return '此类型不适用'
  if (!row.taskOption) return '待填写'
  if (row.taskOption.taskStatus === 'CONFIRMED') return '已确认'
  if (row.taskOption.taskStatus === 'SUBMITTED') return getPqcReviewLabel(row.taskOption)
  if (row.taskOption.taskStatus === 'CANCELLED') return '已撤销'
  return '待填写'
}

const getPqcValidationCellKey = (row: PqcRouteInspectionRow, field: 'quantity' | 'result' | 'equipment') =>
  row.taskOption ? String(row.taskOption.pqcTaskId) + ':' + row.item.key + ':' + field : ''

const isPqcValidationCellMissing = (row: PqcRouteInspectionRow, field: 'quantity' | 'result' | 'equipment') => {
  const target = pqcMissingInspectionCell.value
  return Boolean(target && row.taskOption?.pqcTaskId === target.taskId &&
    row.item.key === target.itemKey && target.field === field)
}

const getPqcInspectionRowQuantityKey = (row: PqcRouteInspectionRow) =>
  row.taskOption ? String(row.taskOption.pqcTaskId) + ':' + row.item.key : ''

const clearPqcQuantityError = (row: PqcRouteInspectionRow) => {
  const key = getPqcInspectionRowQuantityKey(row)
  pqcEmptyInspectionQuantities.delete(key)
  if (isPqcValidationCellMissing(row, 'quantity')) pqcMissingInspectionCell.value = undefined
  if (frontlineQuantityErrorKey === key) clearFrontlineError()
}

const getPqcInspectionRowQuantity = (row: PqcRouteInspectionRow) => {
  if (isPqcReceiptAwaitingDetail(row)) return '待同步'
  if (isPqcInspectionRowSigned(row)) {
    const samples = getPqcDisplayedPieceValues(row.item, row.taskOption)
    return samples.length ? samples.length : '未取得样本'
  }
  if (row.taskOption && pqcEmptyInspectionQuantities.has(getPqcInspectionRowQuantityKey(row))) return ''
  if (row.ruleKey === 'FIRST' && row.item.firstInspectionQuantity) return row.item.firstInspectionQuantity
  if (row.taskOption) return getPqcItemQuantity(row.item.key, row.taskOption)
  if (row.ruleKey === 'FINAL' && row.item.finalInspectionQuantity) return row.item.finalInspectionQuantity
  return row.item.plannedInspectionQuantity || ''
}

const updatePqcRouteRowScrapQuantity = (row: PqcRouteInspectionRow, event: Event) => {
  const option = row.taskOption
  if (option?.taskStatus !== 'PENDING' || isPqcProcessNavigationBlocked.value || pqcBatchSignatureValidating.value) return
  const input = event.target as HTMLInputElement
  const quantity = input.value === '' ? undefined : input.valueAsNumber
  getPqcTaskDraft(option).scrapQuantity = quantity
  if (option.pqcTaskId === activePqcTaskOptionId.value) pqcDraft.scrapQuantity = quantity
  markPqcTaskTouched(option)
}

const getPqcPatrolQuantitySavingKey = (row: PqcRouteInspectionRow) =>
  row.taskOption ? String(row.taskOption.pqcTaskId) + ':' + row.item.key : ''
const isPqcPatrolQuantitySaving = (row: PqcRouteInspectionRow) =>
  Boolean(row.ruleKey === 'PATROL' && pqcPatrolQuantitySavingKeys.has(getPqcPatrolQuantitySavingKey(row)))

const trackPqcPatrolQuantityInput = (row: PqcRouteInspectionRow, event: Event) => {
  if (row.ruleKey !== 'PATROL' || row.taskOption?.taskStatus !== 'PENDING' || isPqcPatrolQuantitySaving(row)) return
  pqcPatrolQuantityInputs.set(getPqcInspectionRowQuantityKey(row), (event.target as HTMLInputElement).value)
}

const finishPqcPatrolQuantityInput = (row: PqcRouteInspectionRow) => {
  if (!isPqcPatrolQuantitySaving(row)) pqcPatrolQuantityInputs.delete(getPqcInspectionRowQuantityKey(row))
}

const updatePqcRouteRowInspectionQuantity = async (row: PqcRouteInspectionRow, event: Event) => {
  const input = event.target as HTMLInputElement
  const option = row.taskOption
  if (row.ruleKey === 'FIRST' || !option) return
  if (row.ruleKey === 'PATROL') {
    try {
      await savePqcPatrolRowQuantity(row, input)
    } finally {
      finishPqcPatrolQuantityInput(row)
    }
    return
  }
  if (input.value.trim() === '') {
    if (!isPqcActiveInspectionRow(row)) {
      input.value = String(getPqcInspectionRowQuantity(row))
      showFrontlineError('请先选择并激活当前检验任务，再修改检验数量。')
      return
    }
    pqcEmptyInspectionQuantities.add(getPqcInspectionRowQuantityKey(row))
    markPqcTaskTouched(option)
    return
  }
  const quantity = input.valueAsNumber
  if (!Number.isSafeInteger(quantity) || quantity < getPqcPlannedQuantityForItem(option, row.item.key)) {
    input.value = String(getPqcInspectionRowQuantity(row))
    showFrontlineError('巡检或末检数量不能小于规程计算的抽样数量，且必须为正整数。')
    return
  }
  if (!isPqcActiveInspectionRow(row)) {
    input.value = String(getPqcInspectionRowQuantity(row))
    showFrontlineError('请先选择并激活当前检验任务，再修改检验数量。')
    return
  }
  setPqcQuantity('inspectionQuantity', quantity)
  const taskQuantity = getPqcInspectionQuantityForTask(option)
  if (!pqcSelectedTaskReadonly.value && getPqcInspectionQuantityForItem(option, row.item.key) === quantity &&
    taskQuantity >= normalizePqcQuantity(getPqcTaskDraft(option).scrapQuantity)) {
    clearPqcQuantityError(row)
  }
}

const savePqcPatrolRowQuantity = async (row: PqcRouteInspectionRow, input: HTMLInputElement) => {
  const option = row.taskOption
  if (!option || row.ruleKey !== 'PATROL' || option.taskStatus !== 'PENDING') return
  const quantity = input.valueAsNumber
  const key = getPqcPatrolQuantitySavingKey(row)
  const currentQuantity = getPqcInspectionQuantityForItem(option, row.item.key)
  const restoreInput = () => { input.value = String(getPqcInspectionRowQuantity(row)) }
  const minimum = getPqcPlannedQuantityForItem(option, row.item.key)
  if (!Number.isSafeInteger(quantity) || quantity < minimum) {
    pqcEmptyInspectionQuantities.add(key)
    input.value = ''
    showFrontlineError(`巡检数量未保存，请填写不小于 ${minimum} 的整数。`, key)
    return
  }
  if (quantity === currentQuantity) {
    clearPqcQuantityError(row)
    return
  }
  if (pqcPatrolQuantitySavingKeys.has(key)) {
    restoreInput()
    return
  }

  const taskDraft = getPqcTaskDraft(option)
  const nextItemQuantities = { ...taskDraft.itemQuantities, [row.item.key]: quantity }
  const nextTaskQuantity = Math.max(...option.inspectionItems.map(item =>
    nextItemQuantities[item.itemCode] ?? getPqcPlannedQuantityForItem(option, item.itemCode)))
  if (nextTaskQuantity < normalizePqcQuantity(taskDraft.scrapQuantity)) {
    restoreInput()
    showFrontlineError('损耗数量不能大于检验数量。')
    return
  }
  const existingValues = getPqcStoredPieceValues(row.item.key, option)
  if (quantity < currentQuantity && existingValues.slice(quantity).some(value =>
    value !== undefined && value !== null && String(value).trim() !== '') &&
    !window.confirm(`缩减为 ${quantity} 支将删除后续已填样本结果，是否继续？`)) {
    restoreInput()
    return
  }

  pqcPatrolQuantitySavingKeys.add(key)
  const source = option.returnedSubmission?.row
  let savedQuantities: Record<string, number>
  try {
    savedQuantities = await ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft({
      activeOrderId: row.process.activeOrderId,
      pqcTaskId: option.pqcTaskId,
      itemCode: row.item.key,
      quantity,
      ...(source && {
        returnSource: {
          eventId: source.eventId,
          rejectedReviewId: source.rejectedReviewId,
          expectedRevisionId: source.expectedRevisionId
        }
      })
    })
    // 普通草稿重置时会删除该项。退回更正必须显式覆盖原签名数量。
    const hasReceipt = Object.prototype.hasOwnProperty.call(savedQuantities, row.item.key)
    const resetOrdinaryDraft = !source && quantity === minimum && !hasReceipt
    if (!resetOrdinaryDraft && (!hasReceipt || savedQuantities[row.item.key] !== quantity)) {
      throw new Error('巡检数量与保存结果不一致，请刷新核对后重填。')
    }
  } catch (error) {
    pqcEmptyInspectionQuantities.add(key)
    restoreInput()
    showFrontlineError(error, key)
    pqcPatrolQuantitySavingKeys.delete(key)
    return
  }

  try {
    option.draftInspectionItemQuantities = savedQuantities
    const savedDraft = getPqcTaskDraft(option)
    savedDraft.itemQuantities = source ? createPqcTaskDraftState(option).itemQuantities : { ...savedQuantities }
    savedDraft.inspectionQuantity = Math.max(...option.inspectionItems.map(item =>
      getPqcInspectionQuantityForItem(option, item.itemCode)))
    resizePqcPieceValuesForCurrentTask(option)
    markPqcTaskTouched(option)
    if (activePqcTaskOption.value?.pqcTaskId === option.pqcTaskId) {
      pqcDraft.inspectionQuantity = savedDraft.inspectionQuantity
    }
    clearPqcQuantityError(row)
    input.value = String(quantity)
  } finally {
    pqcPatrolQuantitySavingKeys.delete(key)
  }
}

const getPqcInspectionRowResultSummary = (row: PqcRouteInspectionRow) => {
  if (!row.isApplicable) return '—'
  if (!row.taskOption) return '待填写'
  if (isPqcReceiptAwaitingDetail(row)) return '已签署，明细待同步'
  if (row.item.type === 'choice') {
    const uniformResult = getPqcUniformChoiceResult(row.item, row.taskOption)
    if (uniformResult) return uniformResult
    const hasRecordedResult = getPqcDisplayedPieceValues(row.item, row.taskOption)
      .some(value => String(value ?? '').trim())
    return hasRecordedResult ? getPqcItemResultSummary(row.item, row.taskOption) : ''
  }
  return getPqcItemResultSummary(row.item, row.taskOption)
}

const activePqcResultDetailSamples = computed(() => {
  const row = activePqcResultDetail.value
  if (!row?.taskOption) return []
  const values = ['SUBMITTED', 'CONFIRMED'].includes(row.taskOption.taskStatus)
    ? getPqcDisplayedPieceValues(row.item, row.taskOption)
    : pqcResultDetailValues.value
  const quantity = Number(getPqcInspectionRowQuantity(row)) || values.length
  return Array.from({ length: Math.max(quantity, values.length) }, (_, index) => ({
    sampleNo: index + 1,
    value: String(values[index] ?? '').trim()
  }))
})

const activePqcResultDetailEditable = computed(() => {
  const row = activePqcResultDetail.value
  return Boolean(row?.taskOption?.taskStatus === 'PENDING' && row.isApplicable &&
    activePqcTaskOptionId.value === row.taskOption.pqcTaskId &&
    !pqcSelectedTaskReadonly.value && !pqcSubmitResultUncertain.value && !isPqcNavigationUnavailable.value)
})

const openPqcInspectionRowResultDetail = async (row: PqcRouteInspectionRow) => {
  if (!row.taskOption || !row.isApplicable) return
  if (isPqcInspectionRowSigned(row)) {
    const samples = getPqcDisplayedPieceValues(row.item, row.taskOption)
    if (!samples.length) {
      showFrontlineError('尚未取得该检验项目的正式样本，请刷新后核对。')
      return
    }
    pqcResultDetailValues.value = samples.slice()
    activePqcResultDetail.value = row
    return
  }
  if (row.taskOption.taskStatus !== 'PENDING' || isPqcNavigationUnavailable.value) return
  await activatePqcInspectionRow(row)
  if (activePqcTaskOptionId.value !== row.taskOption.pqcTaskId || pqcSelectedTaskReadonly.value) return
  const numericDraftValues = row.item.type === 'number'
    ? getPqcNumericDraftValues(row.item.key, row.taskOption)
    : []
  const sourceValues = numericDraftValues.length ? numericDraftValues : getPqcDisplayedPieceValues(row.item, row.taskOption)
  const quantity = Number(getPqcInspectionRowQuantity(row)) || sourceValues.length
  const editableChoice = row.item.type === 'choice'
  pqcResultDetailValues.value = Array.from({ length: Math.max(quantity, sourceValues.length) }, (_, index) => {
    const value = String(sourceValues[index] ?? '').trim()
    return value || (editableChoice ? '合格' : '')
  })
  activePqcResultDetail.value = row
}

const updatePqcResultDetailSample = (sampleNo: number, event: Event) => {
  if (!activePqcResultDetailEditable.value) return
  const index = sampleNo - 1
  if (index < 0 || index >= pqcResultDetailValues.value.length) return
  const input = event.target as HTMLInputElement
  const values = pqcResultDetailValues.value.slice()
  values[index] = input.value.trim()
  pqcResultDetailValues.value = values
}

const updatePqcResultDetailChoice = (sampleNo: number, isPass: boolean) => {
  if (!activePqcResultDetailEditable.value || activePqcResultDetail.value?.item.type !== 'choice') return
  const index = sampleNo - 1
  if (index < 0 || index >= pqcResultDetailValues.value.length) return
  const values = pqcResultDetailValues.value.slice()
  values[index] = isPass ? '合格' : '不合格'
  pqcResultDetailValues.value = values
}

const setAllPqcResultDetailChoices = (result: PqcChoiceResult) => {
  if (!activePqcResultDetailEditable.value || activePqcResultDetail.value?.item.type !== 'choice') return
  pqcResultDetailValues.value = pqcResultDetailValues.value.map(() => result)
}

const savePqcInspectionRowResultDetail = () => {
  const row = activePqcResultDetail.value
  const taskOption = row?.taskOption
  if (!row || !taskOption || !activePqcResultDetailEditable.value) return
  const quantity = getPqcInspectionQuantityForItem(taskOption, row.item.key)
  const values = pqcResultDetailValues.value.slice(0, quantity)
  if (quantity <= 0 || values.length !== quantity) {
    showFrontlineError('检验结果数量与当前检验数量不一致，请刷新后重试。')
    return
  }
  if (row.item.type === 'choice' && values.some(value => !['合格', '不合格'].includes(value))) {
    showFrontlineError('请为每支样品选择“合格”或“不合格”后再保存。')
    return
  }
  if (row.item.type === 'number' && values.some(value => !isPqcNumericValue(value, row.item.standardPrecision))) {
    showFrontlineError('请为每支样品填写有效测量值后再保存。')
    return
  }
  try {
    saveInspectionDraft(taskOption, row.item.key, values)
  } catch (error) {
    showFrontlineError('本机草稿保存失败，请勿刷新：' + resolveErrorMessage(error))
    return
  }
  if (!updatePqcItemPieceValues(row.item.key, values, taskOption)) return
  const stateKey = getPqcPieceStateKeyForTask(row.item.key, taskOption)
  if (row.item.type === 'choice' && stateKey) {
    delete pqcChoiceEditingStateKeys[stateKey]
  }
  if (row.item.type === 'number') {
    if (stateKey) {
      pqcNumericEntryConfirmed[stateKey] = true
      delete pqcNumericDraftValues[stateKey]
    }
    if (pqcExpandedNumericItemKey.value === row.item.key) pqcExpandedNumericItemKey.value = undefined
  }
  closePqcInspectionRowResultDetail()
  message.success('已保存到本浏览器，尚未签署。')
}

const closePqcInspectionRowResultDetail = () => {
  activePqcResultDetail.value = undefined
  pqcResultDetailValues.value = []
}

const getPqcInspectionRowJudgement = (row: PqcRouteInspectionRow) => !row.isApplicable
  ? '不适用'
  : isPqcReceiptAwaitingDetail(row) ? '待同步'
  : row.taskOption ? getPqcItemJudgement(row.item, row.taskOption) : '待判定'

const applyPqcInspectionRowContext = (row: PqcRouteInspectionRow) => {
  selectedPqcInspectionRuleKey.value = row.ruleKey
  if (row.ruleKey === 'PATROL') selectedPqcPatrolRound.value = row.taskOption?.roundNo
  selectedPqcInspectionKey.value = row.item.key
}

const activatePqcInspectionRow = async (row: PqcRouteInspectionRow) => {
  const option = row.taskOption
  if (!option || option.taskStatus === 'CANCELLED' || isPqcNavigationUnavailable.value) return
  try {
    const process = allSwitchablePqcProcessOptions.value.find((candidate) =>
      candidate.regulationVersionId === row.process.regulationVersionId &&
      candidate.qaProcessId === row.process.qaProcessId
    )
    if (!process) throw new Error(`${row.process.qaProcessName}已不在当前订单工艺路线中，请刷新订单。`)
    if (option.inspectionRuleKey !== 'FINAL' && option.businessDate !== selectedPqcBusinessDate.value) {
      persistCurrentPqcTaskDraft()
      selectedPqcBusinessDate.value = option.businessDate
      setPqcDailyProcessSelectionFromTasks(option.businessDate)
    }
    if (!isSameProcess(deviceState.selectedProcess, process)) {
      await handleSelectProcess(process, false, row)
    } else {
      applyPqcInspectionRowContext(row)
    }
    const currentProcess = deviceState.selectedProcess
    if (!isFrontlinePqcProcess(currentProcess)) throw new Error('未能切换到所选检验工序。')
    if (!isSameProcess(currentProcess, process)) return
    const currentOption = getBrowsablePqcTaskOptions(currentProcess).find((task) => task.pqcTaskId === option.pqcTaskId)
    if (!currentOption) throw new Error('所选检验任务已更新，请刷新订单后重试。')
    if (currentOption.taskStatus !== 'PENDING') return
    if (activePqcTaskOptionId.value !== currentOption.pqcTaskId) {
      applyPqcTaskOptionToSelectedProcess(currentOption)
      await switchPqcCurrentLoginEmployeeForActiveTask()
    }
    selectedPqcInspectionKey.value = row.item.key
  } catch (error) {
    console.error('[PQC签名诊断] 行任务激活失败', {
      rowKey: row.rowKey,
      rowItemCode: row.item.key,
      rowProcess: {
        activeOrderId: row.process.activeOrderId,
        regulationVersionId: row.process.regulationVersionId,
        qaProcessId: row.process.qaProcessId
      },
      rowTask: describePqcTaskIdentity(option),
      selectedActiveOrderId: deviceState.selectedActiveOrder?.activeOrderId,
      activePqcTaskOptionId: activePqcTaskOptionId.value,
      message: resolveErrorMessage(error)
    })
    showFrontlineError(error)
  }
}

const filteredPqcProcessOptions = computed(() => {
  const ruleKey = selectedPqcInspectionRuleKey.value
  if (!ruleKey) {
    return allSwitchablePqcProcessOptions.value
  }
  const processes = ruleKey === 'FINAL' ? pqcFinalEligibleProcesses.value : selectedPqcDailyProcesses.value
  return processes.filter((process) =>
    hasBrowsablePqcTaskForRule(process, ruleKey)
  )
})

const normalizeActiveOrderKeyword = (value?: string) => (value || '').trim().toLocaleUpperCase()

const fillableActiveOrderOptions = computed(() =>
  deviceState.activeOrderOptions.filter((order) => !order.readBlocked)
)

const filteredActiveOrderOptions = computed(() => {
  const keyword = normalizeActiveOrderKeyword(activeOrderKeyword.value)
  if (!keyword) {
    return fillableActiveOrderOptions.value
  }
  return fillableActiveOrderOptions.value.filter((order) =>
    normalizeActiveOrderKeyword(order.workOrderCode).includes(keyword) ||
    normalizeActiveOrderKeyword(order.batchCode).includes(keyword)
  )
})

const productionOrderPoolNotice = computed(() => {
  if (fillableActiveOrderOptions.value.length) return ''
  if (!deviceState.activeOrderOptions.length) return '没有活跃订单'
  return deviceState.activeOrderOptions[0].readBlockReason || '当前活跃订单暂不可填写'
})
const showProductionOrderPoolNotice = computed(() =>
  !hasInitialHandoffQuery.value && !frontlineInitializing.value && !frontlineErrorMessage.value &&
  deviceState.productionActiveOrdersLoaded && !deviceState.selectedActiveOrder && Boolean(productionOrderPoolNotice.value)
)

const activeOrderPickerEmptyText = computed(() => {
  if (deviceState.loadingActiveOrders) {
    return isPqcMode.value ? '待检工单加载中' : '活跃订单加载中'
  }
  if (deviceState.lastError) {
    return deviceState.lastError
  }
  if (fillableActiveOrderOptions.value.length === 0) {
    return isPqcMode.value ? FRONTLINE_PQC_NO_PENDING_ORDER_TEXT : productionOrderPoolNotice.value
  }
  return isPqcMode.value ? '未找到匹配的待检工单' : '未找到匹配的活跃订单'
})

// Completion and loss may legitimately be zero, unlike an order's required quantity.
const formatProcessPickerQuantity = (quantity: number) => {
  if (!Number.isFinite(quantity) || quantity < 0) {
    throw new Error(`工序统计数量无效：${quantity}`)
  }
  return String(quantity)
}

const getProcessCompletedColor = (summary: FrontlinePickerOption['processSummary']) => {
  const completed = Number(summary?.completed)
  if (!Number.isFinite(completed)) return undefined
  if (completed === 0) return '#000000'
  const total = Number(summary?.total)
  if (!Number.isFinite(total)) return undefined
  if (completed > total) return '#dc2626'
  if (completed === total) return '#15805f'
  return '#ca8a04'
}

// Only formal submitted quantities count; opening a form or editing a draft is not completion.
const getProcessPickerSummary = (process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO) => {
  if (isFrontlinePqcProcess(process)) {
    const tasks = process.pqcTaskOptions.filter((task) =>
      (task.inspectionRuleKey === 'FINAL' || task.businessDate === selectedPqcBusinessDate.value) && task.taskStatus !== 'CANCELLED' &&
      (!selectedPqcInspectionRuleKey.value || task.inspectionRuleKey === selectedPqcInspectionRuleKey.value))
    const submitted = tasks.filter((task) => task.taskStatus === 'SUBMITTED' || task.taskStatus === 'CONFIRMED')
    const sum = (field: 'actualInspectionQuantity' | 'scrapQuantity') => {
      if (submitted.some((task) => !Number.isFinite(task.submittedInspection?.[field]))) return '数据缺失'
      return formatProcessPickerQuantity(submitted.reduce((total, task) => total + task.submittedInspection![field], 0))
    }
    return {
      completed: sum('actualInspectionQuantity'),
      loss: sum('scrapQuantity'),
      total: tasks.every((task) => Number.isFinite(task.plannedInspectionQuantity))
        ? formatProcessPickerQuantity(tasks.reduce((total, task) => total + task.plannedInspectionQuantity, 0)) : '数据缺失',
      progress: tasks.length ? formatOrderPickerProgress(null, null, submitted.length / tasks.length * 100) : '暂无检验任务'
    }
  }
  const quantity = selectedActiveOrder.value?.quantity
  return {
    completed: Number.isFinite(process.submittedQuantity) ? formatProcessPickerQuantity(process.submittedQuantity) : '数据缺失',
    loss: Number.isFinite(process.totalLossQuantity) ? formatProcessPickerQuantity(process.totalLossQuantity) : '数据缺失',
    total: quantity != null && Number.isFinite(quantity) ? formatProcessPickerQuantity(quantity) : '数据缺失',
    progress: Number.isFinite(process.submittedQuantity) && quantity != null && quantity > 0
      ? formatOrderPickerProgress(null, null, process.submittedQuantity / quantity * 100) : '数据缺失'
  }
}

const pickerOptions = computed<FrontlinePickerOption[]>(() => {
  if (activePicker.value === 'order') {
    return filteredActiveOrderOptions.value.map((order) => ({
      key: buildFrontlineActiveOrderPickerKey(order),
      label: formatActiveOrderLabel(order),
      active: isSameFrontlineActiveOrder(order, deviceState.selectedActiveOrder),
      activeOrder: order,
      onClick: () => handleSelectActiveOrder(order)
    }))
  }
  if (activePicker.value === 'process') {
    const processOptions = isPqcMode.value
      ? filteredPqcProcessOptions.value
      : switchableProcessOptions.value
    return processOptions.map((process) => ({
      key: isFrontlinePqcProcess(process)
        ? `QA-${process.regulationVersionId}-${process.qaProcessId}`
        : `MES-${process.activeOrderId}-${process.routeId}-${process.routeProcessId}-${process.processId}`,
      label: formatProcessLabel(process),
      processSummary: getProcessPickerSummary(process),
      active: isSameProcess(process, deviceState.selectedProcess),
      pqcFillStatus: isPqcMode.value && isFrontlinePqcProcess(process)
        ? getPqcProcessFillStatus(process, selectedPqcBusinessDate.value, pqcTouchedTaskIds)
        : undefined,
      productionQuantityStatus: !isPqcMode.value && isFrontlineProductionProcess(process) && selectedActiveOrder.value
        ? getProductionQuantityStatus(process.submittedQuantity, selectedActiveOrder.value.quantity)
        : undefined,
      onClick: () => handlePickerProcessClick(process)
    }))
  }
  if (activePicker.value === 'employee') {
    return deviceState.employeeOptions.map((employee) => ({
      key: `${employee.systemUserId ? "SYSTEM_USER" : "MES_EMPLOYEE_PROFILE"}:${employee.userId}`,
      label: formatEmployeeLabel(employee),
      active: employee.userId === deviceState.selectedEmployee?.userId &&
        Boolean(employee.systemUserId) === Boolean(deviceState.selectedEmployee?.systemUserId),
      onClick: () => handleSelectEmployee(employee)
    }))
  }
  return []
})

const pickerStatusText = computed(() => {
  const picker = activePicker.value
  if (picker !== 'process' && picker !== 'employee') {
    return ''
  }
  if (deviceState.lastError) {
    return deviceState.lastError
  }
  if (picker === 'process') {
    if (deviceState.loadingProcesses) {
      return '工序加载中'
    }
    return pickerOptions.value.length === 0 ? '暂无可用工序' : ''
  }
  if (!deviceState.selectedProcess) {
    return deviceState.loadingProcesses ? '工序加载中' : '请先选择工序'
  }
  if (deviceState.loadingEmployees) {
    return '员工加载中'
  }
  return pickerOptions.value.length === 0 ? '当前工序暂无可选员工' : ''
})

const frontlineContextKey = computed(() => ({
  key: resolveFrontlineContextKey(context),
  employeeId: context.actualEmployeeId
}))

watch(
  expectedTemplateCode,
  (templateCode) => {
    context.templateCode = templateCode
    Object.assign(draft.fieldValues, createFrontlineDefaultValues(templateCode))
    submittedProductionQuantity.value = undefined
    resetProductionMaterialDrafts()
    resetProductionDeviceMeteringValidityDraft()
    resetProductionClearanceConfirmations()
    payloadPreview.value = undefined
  },
  { flush: 'sync' }
)

watch(
  frontlineContextKey,
  (next, previous) => {
    const changed = resetFrontlineTemplateDraftForContext(previous.key, next.key, draft)
    if (changed) {
      Object.assign(draft.fieldValues, createFrontlineDefaultValues(context.templateCode))
      payloadPreview.value = undefined
      productionSubmitDraftKey.value = createProductionSubmitDraftKey()
      submittedProductionQuantity.value = undefined
      const switchingEmployee = !isPqcMode.value && previous.employeeId != null &&
        next.employeeId != null && previous.employeeId !== next.employeeId
      if (switchingEmployee) {
        // 同一工序换人只清个人产出，保留各物料的损耗、已选设备和现场读数。
        for (const material of Object.values(productionMaterialDrafts)) {
          material.outputQuantity = undefined
        }
        Object.assign(draft.fieldValues, buildProductionFieldValues())
      } else {
        resetProductionMaterialDrafts()
        resetProductionDeviceMeteringValidityDraft()
      }
      resetProductionClearanceConfirmations()
      pqcSubmitResultUncertain.value = false
    }
  },
  { flush: 'sync' }
)

watch(
  visibleDeviceCards,
  (devices) => {
    syncProductionDeviceParameterDraft(devices)
    syncProductionDeviceMeteringValidityDraft(devices)
    if (!devices.length) {
      selectedProductionDeviceKey.value = undefined
      selectedProductionDeviceKeys.value = []
      return
    }
    ensureProductionDefaultDeviceSelection(devices)
  },
  { immediate: true }
)

watch(
  configuredDefectReasons,
  (defects) => {
    const configuredKeys = new Set(defects.map((defect) => defect.key))
    for (const key of Object.keys(productionDefectDraft)) {
      if (!configuredKeys.has(key)) {
        delete productionDefectDraft[key]
      }
    }
    for (const defect of defects) {
      if (productionDefectDraft[defect.key] === undefined) {
        productionDefectDraft[defect.key] = 0
      }
    }
  },
  { immediate: true }
)

watch(
  configuredProductionMaterials,
  (materials) => syncProductionMaterialDrafts(materials),
  { immediate: true }
)

const productionMaterialQuantities = () =>
  configuredProductionMaterials.value.map(material => productionMaterialDrafts[material.key].outputQuantity)

watch([submittedProductionQuantity, productionMaterialQuantities, productionDefectDraft], () => {
  if (isProductionQuantityInputError.value) clearFrontlineError()
})

watch(
  [submittedProductionQuantity, productionMaterialQuantities,
    configuredDeviceCards, selectedProductionDeviceKeys,
    deviceParameterDraft, deviceMeteringValidityDraft, productionDefectDraft],
  () => {
    if (!isPqcMode.value) {
      Object.assign(draft.fieldValues, buildProductionFieldValues())
    }
  },
  { deep: true }
)

watch(
  [pqcDraft, pqcPieceValues],
  () => {
    if (isPqcMode.value) {
      Object.assign(draft.fieldValues, buildPqcFieldValues())
    }
  },
  { deep: true }
)

const normalizeProductionQuantity = (value: unknown) => {
  const parsed = Number(value)
  if (!Number.isFinite(parsed)) {
    return 0
  }
  return Math.max(0, Math.trunc(parsed))
}

const assertProductionWholeQuantity = (value: number | undefined, label: string, allowZero = false) => {
  if (value === undefined || !Number.isSafeInteger(value) || value < (allowZero ? 0 : 1)) {
    throw new ProductionQuantityInputError(`${label}必须为${allowZero ? '非负整数（允许填 0）' : '正整数'}，请修改输入；不会自动取整`)
  }
}

function normalizeProductionParameter(parameter: FrontlineRuntimeDeviceParameterVO, value: unknown) {
  if (value === undefined || value === null || String(value).trim() === '') {
    return undefined
  }
  if (isTextStandardParameter(parameter)) {
    return String(value).trim()
  }
  const parsed = Number(value)
  if (!Number.isFinite(parsed)) {
    return undefined
  }
  // 新规则不得把越界实测值截断或四舍五入为合格值。
  if (parameter.ranges) return parsed
  const normalized = parameter.valueType === 'INTEGER' ? Math.trunc(parsed) : parsed
  const decimalScale = toFiniteProductionParameterNumber(parameter.decimalScale)
  const scaled = parameter.valueType === 'DECIMAL' &&
    decimalScale !== undefined &&
    Number.isInteger(decimalScale)
    ? Number(normalized.toFixed(decimalScale))
    : normalized
  return scaled
}

const toFiniteProductionParameterNumber = (value: unknown) => {
  if (value === undefined || value === null || String(value).trim() === '') {
    return undefined
  }
  const parsed = Number(String(value).replace(/,/g, '').trim())
  return Number.isFinite(parsed) ? parsed : undefined
}

const formatProductionParameterLimitValue = (value: unknown) =>
  displayDecimal(String(value).replace(/,/g, '').trim())

const formatProductionParameterTargetRange = (parameter: FrontlineRuntimeDeviceParameterVO) => {
  if (!isNumericProductionParameter(parameter)) {
    return undefined
  }
  if (parameter.ranges) return `${formatParameterRanges(parameter)} ${parameter.unit || ''}`.trim()
  const lowerLimit = toFiniteProductionParameterNumber(parameter.lowerLimit)
  const upperLimit = toFiniteProductionParameterNumber(parameter.upperLimit)
  if (lowerLimit === undefined && upperLimit === undefined) {
    return undefined
  }
  const unit = parameter.unit ? ` ${parameter.unit}` : ''
  if (lowerLimit !== undefined && upperLimit !== undefined) {
    return `目标范围：${formatProductionParameterLimitValue(parameter.lowerLimit)} - ${formatProductionParameterLimitValue(parameter.upperLimit)}${unit}`
  }
  if (lowerLimit !== undefined) {
    return `目标范围：≥ ${formatProductionParameterLimitValue(parameter.lowerLimit)}${unit}`
  }
  if (upperLimit !== undefined) {
    return `目标范围：≤ ${formatProductionParameterLimitValue(parameter.upperLimit)}${unit}`
  }
  return undefined
}

const resolveProductionParameterStatus = (
  value: unknown,
  parameter: FrontlineRuntimeDeviceParameterVO
): ProFrontlineParameterStatus => {
  if (!isNumericProductionParameter(parameter)) {
    return 'NORMAL'
  }
  const numericValue = parameter.ranges ? normalizeProductionParameter(parameter, value) : toFiniteProductionParameterNumber(value)
  if (typeof numericValue !== 'number') {
    return 'NORMAL'
  }
  if (parameter.ranges) return inParameterRanges(parameter.ranges, numericValue) ? 'NORMAL' : 'OUT_OF_RANGE'
  const lowerLimit = toFiniteProductionParameterNumber(parameter.lowerLimit)
  const upperLimit = toFiniteProductionParameterNumber(parameter.upperLimit)
  if (lowerLimit !== undefined && numericValue < lowerLimit) {
    return 'BELOW_LOWER'
  }
  if (upperLimit !== undefined && numericValue > upperLimit) {
    return 'ABOVE_UPPER'
  }
  return 'NORMAL'
}

// 输入框可以留空，折算进度和提交明细都按 0 支处理。
const productionMaterialOutputQuantity = (draft: ProductionMaterialDraftState) => draft.outputQuantity ?? 0

const reportAnyOutput = computed(() => {
  const process = deviceState.selectedProcess
  return isFrontlineProductionProcess(process) && process.reportAnyOutput
})

// 重算规则时可能已有多行草稿，已填行要保持可编辑，便于清空多余数量。
const isOtherOutputSelected = (key: string) => reportAnyOutput.value &&
  productionMaterialOutputQuantity(productionMaterialDrafts[key]) === 0 &&
  configuredProductionMaterials.value.some(material => material.key !== key &&
    productionMaterialOutputQuantity(productionMaterialDrafts[material.key]) > 0)

const updateProductionOutputQuantity = (materialKey: string, event: Event) => {
  const input = event.target as HTMLInputElement
  // 浏览器也会把未输完的数字（如 1e）读成空串，不能当成未填。
  productionMaterialDrafts[materialKey].outputQuantity =
    input.value === '' && !input.validity.badInput ? undefined : input.valueAsNumber
}

const adjustProductionOutputQuantity = (materialKey: string, delta: number) => {
  const materialDraft = productionMaterialDrafts[materialKey]
  materialDraft.outputQuantity = Math.max(0, productionMaterialOutputQuantity(materialDraft) + delta)
}

const adjustSubmittedProductionQuantity = (delta: number) => {
  const current = submittedProductionQuantity.value
  if (current === undefined) {
    if (delta > 0) submittedProductionQuantity.value = 1
    return
  }
  if (!Number.isFinite(current)) return
  submittedProductionQuantity.value = Math.max(0, current + delta)
}

const getProductionDefectQuantity = (defectKey: ProductionDefectKey) =>
  productionDefectDraft[defectKey] || 0

const updateProductionDefectQuantity = (
  defectKey: ProductionDefectKey,
  event: Event
) => {
  const input = event.target as HTMLInputElement
  if (input.value !== '' && (!/^\d+$/.test(input.value) || !Number.isSafeInteger(Number(input.value)))) {
    showFrontlineError(new ProductionQuantityInputError('损耗数量须为大于或等于零的整数。'))
    input.value = String(getProductionDefectQuantity(defectKey))
    return
  }
  productionDefectDraft[defectKey] = normalizeProductionQuantity(input.value)
}

const adjustProductionDefectQuantity = (
  defectKey: ProductionDefectKey,
  delta: number
) => {
  productionDefectDraft[defectKey] = Math.max(
    0,
    getProductionDefectQuantity(defectKey) + delta
  )
}

const ensureProductionDeviceParameters = (deviceKey: string) => {
  if (!deviceParameterDraft[deviceKey]) {
    deviceParameterDraft[deviceKey] = {}
  }
  return deviceParameterDraft[deviceKey]
}

const getProductionDeviceParameter = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey
) => ensureProductionDeviceParameters(deviceKey)[parameterKey] ?? ''

const updateProductionDeviceParameter = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey,
  event: Event
) => {
  const input = event.target as HTMLInputElement
  const parameter = activeProductionDevice.value?.parameters.find((item) => item.parameterCode === parameterKey)
  if (parameter && isRoomTemperatureWashParameter(parameter)) {
    const params = ensureProductionDeviceParameters(deviceKey)
    // 允许清空重填和输入小数点，拒绝整次非法输入，避免粘贴时拼出错误温度。
    if (input.value !== '' && !/^\d+(?:\.\d*)?$/.test(input.value)) {
      input.value = String(params[parameterKey] ?? '')
      return
    }
    params[parameterKey] = input.value
    return
  }
  const value = input.value.trim()
  // 输入中的负号、小数点不能被即时转为数字，否则无法继续输入负数或小数。
  ensureProductionDeviceParameters(deviceKey)[parameterKey] = value === '' ? undefined
    : parameter?.ranges ? value : normalizeProductionParameter(parameter || { parameterCode: parameterKey, standardText: '' }, value)
}

const updateProductionDeviceSelectParameter = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey,
  value: string
) => {
  if (value === FRONTLINE_OTHER_OPTION_VALUE) {
    ensureProductionDeviceParameters(deviceKey)[parameterKey] = FRONTLINE_OTHER_OPTION_VALUE
    return
  }
  const normalized = value.trim()
  ensureProductionDeviceParameters(deviceKey)[parameterKey] = normalized || undefined
}

const getProductionDeviceCustomParameterValue = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey
) => {
  const value = getProductionDeviceParameter(deviceKey, parameterKey)
  return value === FRONTLINE_OTHER_OPTION_VALUE || typeof value !== 'string' ? '' : value
}

const updateProductionDeviceCustomParameter = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey,
  event: Event
) => {
  const value = (event.target as HTMLInputElement).value
  ensureProductionDeviceParameters(deviceKey)[parameterKey] = value || FRONTLINE_OTHER_OPTION_VALUE
}

const returnToProductionSelectOptions = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey
) => {
  ensureProductionDeviceParameters(deviceKey)[parameterKey] = undefined
}

const updateProductionDeviceBooleanParameter = (
  deviceKey: string,
  parameterKey: ProductionDeviceParameterKey,
  event: Event
) => {
  ensureProductionDeviceParameters(deviceKey)[parameterKey] =
    (event.target as HTMLInputElement).checked
}

const isProductionDeviceMeteringValid = (deviceKey: string) =>
  deviceMeteringValidityDraft[deviceKey] !== false

const updateProductionDeviceMeteringValidity = (
  deviceKey: string,
  event: Event
) => {
  const checked = (event.target as HTMLInputElement).checked
  deviceMeteringValidityDraft[deviceKey] = checked
  syncProductionDeviceMeteringValidityParameterDraft(deviceKey, checked)
}

const adjustProductionDeviceParameter = (
  deviceKey: string,
  parameter: FrontlineRuntimeDeviceParameterVO,
  delta: number
) => {
  const params = ensureProductionDeviceParameters(deviceKey)
  const parameterKey = parameter.parameterCode
  params[parameterKey] = normalizeProductionParameter(parameter, Number(params[parameterKey] || 0) + delta)
}

const openProductionClearanceConfirmationDetail = (
  key: ProductionClearanceConfirmationKey
) => {
  activeProductionClearanceConfirmationKey.value = key
}

const closeProductionClearanceConfirmationDetail = () => {
  activeProductionClearanceConfirmationKey.value = undefined
}

const resetProductionClearanceConfirmations = () => {
  for (const confirmation of FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS) {
    productionClearanceConfirmationDraft[confirmation.key] = true
  }
  activeProductionClearanceConfirmationKey.value = undefined
}

const buildProductionClearanceConfirmationPayload = () =>
  FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS.map((confirmation) => ({
    key: confirmation.key,
    label: confirmation.label,
    confirmed: productionClearanceConfirmationDraft[confirmation.key] === true,
    description: confirmation.description
  }))

const rememberProductionMaterialDeviceDrafts = (
  submittedMaterials: ProFrontlineFeedbackMaterialReqVO[]
) => {
  if (!configuredProductionMaterials.value.length) {
    const memoryKey = buildProductionProcessDeviceMemoryKey()
    const memory: ProductionMaterialDeviceDraftState = {
      selectedDeviceKey: selectedProductionDeviceKey.value,
      selectedDeviceKeys: [...selectedProductionDeviceKeys.value],
      deviceParameters: cloneProductionDeviceParameters(deviceParameterDraft),
      deviceMeteringValidity: { ...deviceMeteringValidityDraft }
    }
    saveProductionMaterialDeviceMemory(memoryKey, memory)
    return
  }
  persistActiveProductionMaterialDraft()
  const submittedMaterialKeys = new Set(
    submittedMaterials.map((material) => String(material.materialId))
  )
  for (const materialKey of submittedMaterialKeys) {
    const materialDraft = productionMaterialDrafts[materialKey]
    if (!materialDraft) {
      console.error(`已提交物料缺少设备参数草稿：materialId=${materialKey}`)
      throw new Error('设备参数记忆无法保存：已提交物料的设备参数草稿已不存在，请刷新后核对；仍有问题时请联系管理员。')
    }
    const memoryKey = buildProductionMaterialDeviceMemoryKey(materialKey)
    saveProductionMaterialDeviceMemory(memoryKey, {
      selectedDeviceKey: materialDraft.selectedDeviceKey,
      selectedDeviceKeys: [...materialDraft.selectedDeviceKeys],
      deviceParameters: cloneProductionDeviceParameters(materialDraft.deviceParameters),
      deviceMeteringValidity: { ...materialDraft.deviceMeteringValidity }
    })
  }
}

const resetProductionSubmissionDraft = () => {
  // 重建草稿会清空数量；仅同版本恢复上次提交的参数。
  resetProductionMaterialDrafts()
  submittedProductionQuantity.value = undefined
  for (const defect of configuredDefectReasons.value) {
    productionDefectDraft[defect.key] = 0
  }
  resetProductionClearanceConfirmations()
  Object.assign(draft.fieldValues, createFrontlineDefaultValues(context.templateCode))
  payloadPreview.value = undefined
  productionSubmitDraftKey.value = createProductionSubmitDraftKey()
}

const normalizePqcQuantity = (value?: number) => {
  if (!Number.isFinite(value)) {
    return 0
  }
  return Math.max(0, Math.trunc(Number(value)))
}

const getPqcTaskDraftKey = (taskOption: PqcTaskOptionSnapshot | undefined): PqcTaskDraftKey | undefined => {
  const process = getPqcProcessForTaskOption(taskOption)
  if (!isFrontlinePqcProcess(process) || !taskOption) {
    return undefined
  }
  return [
    process.activeOrderId,
    taskOption.pqcTaskId,
    taskOption.regulationVersionId,
    taskOption.qaProcessId,
    taskOption.inspectionType,
    taskOption.businessDate,
    taskOption.shiftCode,
    taskOption.roundNo,
    taskOption.quantitySourceEventId,
    taskOption.inspectionTotal
  ].join(':')
}

const createPqcTaskDraftState = (taskOption: PqcTaskOptionSnapshot): PqcTaskDraftState => {
  const original = taskOption.returnedSubmission?.pqc
  const patrol = taskOption.inspectionType === 'PATROL'
  const itemQuantities = original
    ? Object.fromEntries(original.items.map(item => [item.itemCode, item.sampleValues.length]))
    : {}
  if (patrol) Object.assign(itemQuantities, taskOption.draftInspectionItemQuantities)
  return {
    inspectionQuantity: patrol
      ? Math.max(taskOption.plannedInspectionQuantity, ...Object.values(itemQuantities))
      : original?.actualInspectionQuantity ?? taskOption.plannedInspectionQuantity,
    scrapQuantity: taskOption.returnedSubmission ? original?.scrapQuantity : 0,
    itemQuantities: original || patrol ? itemQuantities : undefined
  }
}

const getPqcTaskDraft = (taskOption: PqcTaskOptionSnapshot): PqcTaskDraftState => {
  const key = getPqcTaskDraftKey(taskOption)
  if (!key) {
    throw new Error('缺少PQC任务上下文，无法读取检验方法草稿。')
  }
  if (!pqcTaskDrafts[key]) {
    pqcTaskDrafts[key] = createPqcTaskDraftState(taskOption)
  }
  return pqcTaskDrafts[key]
}

const persistCurrentPqcTaskDraft = () => {
  const process = deviceState.selectedProcess
  const activeTaskId = activePqcTaskOptionId.value
  if (!isFrontlinePqcProcess(process) || activeTaskId === undefined) {
    return
  }
  const taskOption = getPqcTaskOptions(process)
    .find((option) => option.pqcTaskId === activeTaskId)
  const key = getPqcTaskDraftKey(taskOption)
  if (!taskOption || !key) {
    return
  }
  pqcTaskDrafts[key] = {
    itemQuantities: pqcTaskDrafts[key]?.itemQuantities,
    inspectionQuantity: pqcDraft.inspectionQuantity ?? taskOption.plannedInspectionQuantity,
    scrapQuantity: pqcDraft.scrapQuantity
  }
}

const clearPqcTaskDraftsByTaskIds = (pqcTaskIds: number[]) => {
  pqcTaskIds.forEach(id => {
    pqcTouchedTaskIds.delete(id)
    const prefix = String(id) + ':'
    for (const key of pqcEmptyInspectionQuantities) {
      if (key.startsWith(prefix)) pqcEmptyInspectionQuantities.delete(key)
    }
    for (const key of pqcPatrolQuantityInputs.keys()) {
      if (key.startsWith(prefix)) pqcPatrolQuantityInputs.delete(key)
    }
  })
  const submittedTaskIds = new Set(pqcTaskIds.map(String))
  for (const key of Object.keys(pqcTaskDrafts)) {
    if (submittedTaskIds.has(key.split(':')[1])) {
      delete pqcTaskDrafts[key]
    }
  }
}

const clearAllPqcTaskDrafts = () => {
  pqcTouchedTaskIds.clear()
  pqcEmptyInspectionQuantities.clear()
  pqcPatrolQuantityInputs.clear()
  for (const key of Object.keys(pqcTaskDrafts)) {
    delete pqcTaskDrafts[key]
  }
}

const getPqcInspectionQuantityForTask = (taskOption: PqcTaskOptionSnapshot) =>
  normalizePqcQuantity(getPqcTaskDraft(taskOption).inspectionQuantity ?? taskOption.plannedInspectionQuantity)

const getPqcPlannedQuantityForItem = (taskOption: PqcTaskOptionSnapshot, itemKey: PqcInspectionItemKey) => {
  const item = taskOption.inspectionItems.find(item => item.itemCode === itemKey)
  const quantity = item?.plannedInspectionQuantity
  if (!Number.isSafeInteger(quantity) || Number(quantity) <= 0) {
    const name = item?.itemName?.trim()
    throw new Error(`${name ? `检验项目“${name}”` : '当前检验项目'}缺少抽样数量，请联系组长核对检验规程。`)
  }
  return Number(quantity)
}

const getPqcInspectionQuantityForItem = (taskOption: PqcTaskOptionSnapshot, itemKey: PqcInspectionItemKey) =>
  getPqcTaskDraft(taskOption).itemQuantities?.[itemKey] ?? getPqcPlannedQuantityForItem(taskOption, itemKey)

const getPqcItemQuantity = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (!taskOption) return 0
  if (['SUBMITTED', 'CONFIRMED'].includes(taskOption.taskStatus)) {
    const submitted = taskOption.submittedInspection?.items.find((item) => item.itemCode === itemKey)
    if (submitted) return submitted.sampleValues.length
  }
  return getPqcInspectionQuantityForItem(taskOption, itemKey)
}

const pqcSelectedItemQuantity = computed(() => pqcSelectedTaskReadonly.value
  ? pqcSubmittedItem.value?.sampleValues.length ?? 0
  : activePqcTabKey.value ? getPqcItemQuantity(activePqcTabKey.value) : 0)
const pqcSelectedItemMinimum = computed(() => activePqcTaskOption.value && activePqcTabKey.value
  ? getPqcPlannedQuantityForItem(activePqcTaskOption.value, activePqcTabKey.value) : 0)

const isPqcNumericResultType = (resultType: FrontlinePqcResultType) => resultType === 'NUMERIC'

const resolvePqcNumericStep = (precision: number | undefined, resultType: FrontlinePqcResultType) => {
  if (!isPqcNumericResultType(resultType)) {
    return 0
  }
  if (precision && precision > 0) {
    return Number(`0.${'0'.repeat(Math.max(0, precision - 1))}1`)
  }
  return 1
}

const hasPqcTaskSnapshot = (
  process?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
) => Boolean(isFrontlinePqcProcess(process) && getSelectedPqcTaskOption(process))

const resolvePqcInspectionType = (inspectionType?: string): InspectionType => {
  if (inspectionType === 'FIRST' || inspectionType === 'PATROL' || inspectionType === 'FINAL') {
    return inspectionType
  }
  throw new Error(`PQC任务检验类型${inspectionType || '空'}无效。`)
}

const formatPqcTaskOptionLabel = (option: PqcTaskOptionSnapshot) =>
  option.inspectionType === 'PATROL'
    ? `巡检 · 第 ${option.roundNo} 轮`
    : PQC_INSPECTION_RULE_LABELS[option.inspectionRuleKey]

const hydrateReturnedPqcTask = (option: PqcTaskOptionSnapshot) => {
  getPqcTaskDraft(option)
  if (option.returnedSubmission?.pqc) {
    for (const item of option.returnedSubmission.pqc.items) {
      const key = getPqcPieceStateKeyForTask(item.itemCode, option)
      if (!key) throw new Error('退回检验记录缺少原填写上下文。')
      if (!pqcPieceValues[key]) {
        pqcPieceValues[key] = option.inspectionType === 'PATROL'
          ? Array.from({ length: getPqcInspectionQuantityForItem(option, item.itemCode) },
              (_, index) => item.sampleValues[index] ?? '')
          : item.sampleValues.slice()
      }
      const inspectionItem = option.inspectionItems.map(mapPqcInspectionItem)
        .find(candidate => candidate.key === item.itemCode)
      if (inspectionItem?.type === 'number') {
        const quantity = getPqcInspectionQuantityForItem(option, inspectionItem.key)
        const values = pqcPieceValues[key].map(value => String(value ?? '').trim())
        pqcNumericEntryConfirmed[key] = values.length === quantity &&
          values.every(value => value !== '' && isPqcNumericValue(value, inspectionItem.standardPrecision))
      }
    }
  }
}

const applyPqcTaskOptionToDraft = (option: PqcTaskOptionSnapshot) => {
  const storedDraft = getPqcTaskDraft(option)
  pqcExpandedNumericItemKey.value = undefined
  activePqcTaskOptionId.value = option.pqcTaskId
  selectedPqcInspectionRuleKey.value = option.inspectionRuleKey
  if (option.inspectionType !== 'FINAL') {
    selectedPqcBusinessDate.value = option.businessDate
    const selectedIds = new Set(allSwitchablePqcProcessOptions.value.filter(process =>
      process.pqcTaskOptions.some(task => task.businessDate === option.businessDate &&
        (task.inspectionRuleKey === 'FIRST' || task.inspectionRuleKey === 'PATROL')))
      .map(process => process.qaProcessId))
    selectedIds.add(option.qaProcessId)
    selectedPqcDailyProcessIds.value = selectedIds
  }
  pqcDraft.inspectionType = option.inspectionType
  if (option.inspectionType === 'PATROL') selectedPqcPatrolRound.value = option.roundNo
  pqcDraft.patrolRound = option.roundNo
  pqcDraft.inspectionQuantity = storedDraft.inspectionQuantity ?? option.plannedInspectionQuantity
  pqcDraft.scrapQuantity = storedDraft.scrapQuantity
  pqcSignatureDialogVisible.value = false
  pqcSignaturePassword.value = ''
  pqcSubmitResultUncertain.value = false
  const taskItemKeys = new Set(option.inspectionItems.map((item) => item.itemCode).filter(Boolean))
  if (!selectedPqcInspectionKey.value || !taskItemKeys.has(selectedPqcInspectionKey.value)) {
    const preferredItemKey = normalizePqcTaskOptionItemKey(option)
    selectedPqcInspectionKey.value =
      preferredItemKey && taskItemKeys.has(preferredItemKey)
        ? preferredItemKey
        : option.inspectionItems[0]?.itemCode
  }
  applyPqcItemEquipmentDefaults(option.inspectionItems.map(mapPqcInspectionItem), option)
  hydrateReturnedPqcTask(option)
}

const clearPqcTaskOptionDraft = (preserveDrafts = false) => {
  if (!preserveDrafts) clearAllPqcTaskDrafts()
  activePqcTaskOptionId.value = undefined
  pqcDraft.inspectionType = undefined
  pqcDraft.patrolRound = undefined
  pqcDraft.inspectionQuantity = undefined
  pqcDraft.scrapQuantity = undefined
  pqcSignatureDialogVisible.value = false
  pqcSignaturePassword.value = ''
  pqcSubmitResultUncertain.value = false
  if (!preserveDrafts) clearPqcPieceValues()
}

const clearPqcExecutionSelection = (preserveDrafts = false) => {
  resetPqcBatchSignatureState()
  deviceState.selectedEmployee = undefined
  deviceState.template = undefined
  context.actualEmployeeId = undefined
  employeeTemplateCode.value = undefined
  clearPqcTaskOptionDraft(preserveDrafts)
}

const applyPqcTaskOptionToSelectedProcess = (option: PqcTaskOptionSnapshot) => {
  const process = deviceState.selectedProcess
  if (!isFrontlinePqcProcess(process)) {
    showFrontlineError('请先选择PQC工序。')
    return
  }
  persistCurrentPqcTaskDraft()
  deviceState.selectedEmployee = undefined
  deviceState.template = undefined
  context.actualEmployeeId = undefined
  employeeTemplateCode.value = undefined
  applyPqcTaskOptionToDraft(option)
  payloadPreview.value = undefined
}

const clearPqcPieceValues = () => {
  restoredInspectionKeys.clear()
  storedInspectionDraftKeys.clear()
  for (const state of [pqcPieceValues, pqcNumericDraftValues, pqcNumericEntryConfirmed, pqcChoiceEditingStateKeys, pqcItemSelections]) {
    for (const key of Object.keys(state)) delete state[key]
  }
  pqcExpandedNumericItemKey.value = undefined
  closePqcFactsDialog()
  selectedPqcInspectionKey.value = undefined
}

const applyPqcItemEquipmentDefaults = (
  items: PqcInspectionItem[],
  taskOption: PqcTaskOptionSnapshot
) => {
  if (taskOption.returnedSubmission) return
  for (const item of items) {
    const selection = getPqcItemSelection(item.key, taskOption)
    if (selection.equipmentSelectionExplicit || selection.selectedEquipmentId || selection.selectedEquipmentNumber) {
      continue
    }
    const selectedOption = getUniquePqcEquipmentOptions(item)[0]
    if (!selectedOption) {
      continue
    }
    selection.selectedEquipmentId = selectedOption.equipmentId
    selection.selectedEquipmentNumber = selectedOption.equipmentNumber
  }
}

// 数量来源事件在相邻工序提交后会变更，不能用它区分草稿；退回重签必须区分修订轮次。
// 仅跟踪本次选单、当前操作人实际保存或恢复过的键，不扫描其他租户或账号的本机记录。
const storedInspectionDraftKeys = new Set<string>()
const inspectionDraftKey = (task: PqcTaskOptionSnapshot) => {
  const order = getPqcProcessForTaskOption(task)?.activeOrderId
  if (!order || !task.pqcTaskId) throw new Error('检验草稿缺少订单或任务编号。')
  return 'mes:pqc:unsigned:' + JSON.stringify([...recoveryOwner(), order, task.regulationVersionId,
    task.qaProcessId, task.pqcTaskId, task.inspectionType, task.businessDate, task.shiftCode, task.roundNo,
    ...(task.dailyProductionQuantity == null ? [] : [task.dailyProductionQuantity]),
    task.returnedSubmission?.row.rejectedReviewId, task.returnedSubmission?.row.expectedRevisionId])
}
const saveInspectionDraft = (task: PqcTaskOptionSnapshot, item: string, values: string[]) => {
  if (task.taskStatus !== 'PENDING') throw new Error('只允许保存未签署项目。')
  if (!item) throw new Error('检验草稿缺少项目编号。')
  const key = inspectionDraftKey(task)
  const loss = requirePqcScrapQuantity(getPqcTaskDraft(task).scrapQuantity, getPqcInspectionQuantityForTask(task))
  const selection = getPqcItemSelection(item, task)
  const result: ResultDraft = {
    values,
    selectedEquipmentId: selection.selectedEquipmentId,
    selectedEquipmentNumber: selection.selectedEquipmentNumber
  }
  writeResultDraft(localStorage, key, item, result, loss)
  storedInspectionDraftKeys.add(key)
  return key
}

const savePendingInspectionDrafts = (payloads: FrontlinePqcInspectionSubmitReqVO[], methodKeys: string[]) => {
  const tasks = new Map(allSwitchablePqcProcessOptions.value.flatMap(p => p.pqcTaskOptions)
    .filter(hasPqcTaskOptionSnapshot).map(t => [t.pqcTaskId, t] as const))
  return payloads.map((payload, index) => {
    if (pqcMethodReceipts.has(methodKeys[index])) return []
    const task = tasks.get(payload.pqcTaskId)
    if (!task || !payload.itemResults?.length) throw new Error('无法定位待签任务或检验项目，请核对后再签署。')
    return [...new Set(payload.itemResults.map(item => saveInspectionDraft(task, item.itemCode, item.sampleValues)))]
  })
}

const restoredInspectionKeys = new Set<string>()
// 切工序会暂时取消选人再选回同一人。只有实际换人或切换登录账号才清理内存草稿。
let inspectionEmployeeKey: string | undefined
const trackInspectionOwner = (employee: string | undefined, loginChanged: boolean) => {
  if (!isPqcMode.value || (!employee && !loginChanged)) return
  const changed = loginChanged || (inspectionEmployeeKey !== undefined && employee !== inspectionEmployeeKey)
  inspectionEmployeeKey = employee
  if (!changed) return
  clearPqcPieceValues()
  clearAllPqcTaskDrafts()
  pqcDraft.scrapQuantity = undefined
  closePqcInspectionRowResultDetail()
}
watch([() => {
  const employee = deviceState.selectedEmployee
  return employee && JSON.stringify([employee.userId, employee.systemUserId, employee.employeeProfileId])
}, () => userStore.getUser?.id], ([employee, login], [, previousLogin]) => {
  trackInspectionOwner(employee, login !== previousLogin)
}, { flush: 'sync' })
const restoreInspectionDraft = (task: PqcTaskOptionSnapshot, item: PqcInspectionItem) => {
  if (!deviceState.selectedEmployee || task.taskStatus !== 'PENDING') return
  const key = inspectionDraftKey(task)
  const itemKey = JSON.stringify([key, item.key])
  const stateKey = getPqcPieceStateKeyForTask(item.key, task)
  if (!stateKey || restoredInspectionKeys.has(itemKey)) return
  restoredInspectionKeys.add(itemKey)
  const result = readResultDraft(localStorage, key, item.key, getPqcInspectionQuantityForItem(task, item.key),
    value => item.type === 'choice' ? ['合格', '不合格'].includes(value) : isPqcNumericValue(value, item.standardPrecision))
  if (!result) return
  storedInspectionDraftKeys.add(key)
  if (!restoredInspectionKeys.has(key)) {
    requirePqcScrapQuantity(result.scrapQuantity, getPqcInspectionQuantityForTask(task))
    restoredInspectionKeys.add(key)
    getPqcTaskDraft(task).scrapQuantity = result.scrapQuantity
    if (task.pqcTaskId === activePqcTaskOptionId.value) pqcDraft.scrapQuantity = result.scrapQuantity
  }
  pqcPieceValues[stateKey] = result.values
  if (item.type === 'number') pqcNumericEntryConfirmed[stateKey] = true
  if (result.selectedEquipmentId || result.selectedEquipmentNumber) {
    Object.assign(getPqcItemSelection(item.key, task), {
      selectedEquipmentId: result.selectedEquipmentId, selectedEquipmentNumber: result.selectedEquipmentNumber,
      equipmentSelectionExplicit: true
    })
  }
  markPqcTaskTouched(task)
}

watch([pqcRouteInspectionRows, () => deviceState.selectedEmployee?.userId,
  () => deviceState.selectedEmployee?.systemUserId, () => deviceState.selectedEmployee?.employeeProfileId,
  () => userStore.getUser?.id], ([rows]) => {
  const initialized = new Set<string>()
  for (const row of rows) {
    const taskOption = row.taskOption
    if (!taskOption || taskOption.taskStatus !== 'PENDING') continue
    const key = `${taskOption.pqcTaskId}:${row.item.key}`
    if (initialized.has(key)) continue
    initialized.add(key)
    if (!taskOption.returnedSubmission) applyPqcItemEquipmentDefaults([row.item], taskOption)
    try { restoreInspectionDraft(taskOption, row.item) }
    catch (error) { showFrontlineError('未恢复本机草稿：' + resolveErrorMessage(error)) }
  }
}, { immediate: true, flush: 'post' })

const getPqcItemSelectionKey = (
  taskOption: PqcTaskOptionSnapshot,
  itemKey: PqcInspectionItemKey
) => taskOption.returnedSubmission
  ? `${taskOption.pqcTaskId}:return:${taskOption.returnedSubmission.row.rejectedReviewId}:${itemKey}`
  : `${taskOption.pqcTaskId}:${itemKey}`

const getPqcItemSelection = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (!taskOption) {
    throw new Error('无法读取设备选择，请重新选择检验任务。')
  }
  const selectionKey = getPqcItemSelectionKey(taskOption, itemKey)
  if (!pqcItemSelections[selectionKey]) {
    const original = taskOption.returnedSubmission?.pqc?.items.find(item => item.itemCode === itemKey)
    pqcItemSelections[selectionKey] = original ? {
      selectedEquipmentId: original.selectedEquipmentId,
      selectedEquipmentNumber: original.selectedEquipmentNumber
    } : {}
  }
  return pqcItemSelections[selectionKey]
}

const hasPqcEquipmentOptions = (item: PqcInspectionItem) => item.equipmentOptions.length > 0

const getUniquePqcEquipmentOptions = (item: PqcInspectionItem) => {
  const seen = new Set<number>()
  return item.equipmentOptions.filter((option) => {
    if (!option.equipmentId || seen.has(option.equipmentId)) {
      return false
    }
    seen.add(option.equipmentId)
    return true
  })
}

const formatPqcEquipmentLabel = (option: FrontlinePqcEquipmentOptionVO) =>
  [option.equipmentName, option.equipmentNumber].filter(Boolean).join(' / ')

const getPqcSubmittedEquipmentNumber = (item: PqcInspectionItem, task?: PqcTaskOptionSnapshot) =>
  task?.submittedInspection?.items.find((entry) => entry.itemCode === item.key)?.selectedEquipmentNumber?.trim()

const getPqcUnconfiguredEquipmentLabel = ({ item, taskOption }: PqcRouteInspectionRow) => {
  if (taskOption && ['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(taskOption.taskStatus)) {
    return getPqcSubmittedEquipmentNumber(item, taskOption) || '未记录'
  }
  if (taskOption?.returnedSubmission) {
    return taskOption.returnedSubmission.pqc.items.find(entry => entry.itemCode === item.key)
      ?.selectedEquipmentNumber?.trim() || '未记录'
  }
  return item.inspectionTool?.trim() || '未配置检验器具'
}

const getPqcSelectedEquipmentOption = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (taskOption && ['SUBMITTED', 'CONFIRMED'].includes(taskOption.taskStatus)) {
    const number = getPqcSubmittedEquipmentNumber(item, taskOption)
    return item.equipmentOptions.find((option) => option.equipmentNumber === number)
  }
  const selectedEquipmentId = getPqcItemSelection(item.key, taskOption).selectedEquipmentId
  if (!selectedEquipmentId) {
    return undefined
  }
  return item.equipmentOptions.find((option) => option.equipmentId === selectedEquipmentId)
}

const getPqcRowEquipmentLabel = ({ item, taskOption }: PqcRouteInspectionRow) => {
  if (!taskOption) return ''
  if (['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(taskOption.taskStatus)) {
    const submittedEquipmentNumber = getPqcSubmittedEquipmentNumber(item, taskOption)
    if (submittedEquipmentNumber === FRONTLINE_VISUAL_INSPECTION_LABEL) {
      return FRONTLINE_VISUAL_INSPECTION_LABEL
    }
    const submittedOption = item.equipmentOptions.find((option) =>
      option.equipmentNumber === submittedEquipmentNumber
    )
    return submittedOption
      ? formatPqcEquipmentLabel(submittedOption)
      : submittedEquipmentNumber || ''
  }
  const option = getPqcSelectedEquipmentOption(item, taskOption)
  if (option) return formatPqcEquipmentLabel(option)
  return getPqcCustomEquipmentText(item.key, taskOption).trim()
}

const getPqcSelectedEquipmentParameters = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => getPqcSelectedEquipmentOption(item, taskOption)?.parameters || []

const formatPqcParameterRange = (parameter: NonNullable<FrontlinePqcEquipmentOptionVO['parameters']>[number]) => {
  const unit = parameter.unit || ''
  if (parameter.lowerLimit !== undefined && parameter.upperLimit !== undefined) {
    return `范围 ${parameter.lowerLimit} - ${parameter.upperLimit}${unit}`
  }
  if (parameter.lowerLimit !== undefined) {
    return `下限 ${parameter.lowerLimit}${unit}`
  }
  if (parameter.upperLimit !== undefined) {
    return `上限 ${parameter.upperLimit}${unit}`
  }
  return parameter.standardText || ''
}

const formatPqcSelectedEquipmentParameters = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => getPqcSelectedEquipmentParameters(item, taskOption)
    .map((parameter) => {
      const name = parameter.parameterName || parameter.parameterCode
      const range = formatPqcParameterRange(parameter)
      return range ? `${name}：${range}` : name
    })
    .join('；')

const isPqcCustomEquipmentSelection = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const selection = getPqcItemSelection(itemKey, taskOption)
  return !selection.selectedEquipmentId && Boolean(selection.selectedEquipmentNumber) &&
    selection.selectedEquipmentNumber !== FRONTLINE_VISUAL_INSPECTION_LABEL
}

const getPqcCustomEquipmentText = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const value = getPqcItemSelection(itemKey, taskOption).selectedEquipmentNumber || ''
  return value === FRONTLINE_OTHER_OPTION_VALUE ? '' : value
}

const hasCompletedPqcEquipmentSelection = (item: PqcInspectionItem, taskOption: PqcTaskOptionSnapshot) => {
  const selection = getPqcItemSelection(item.key, taskOption)
  if (selection.selectedEquipmentId) {
    return Boolean(selection.selectedEquipmentNumber)
  }
  const customText = selection.selectedEquipmentNumber?.trim()
  return Boolean(customText && customText !== FRONTLINE_OTHER_OPTION_VALUE)
}

const isPqcEquipmentCellActive = (row: PqcRouteInspectionRow) => {
  const pair = pqcInspectionPairs.value.get(row.rowKey)
  return isPqcActiveInspectionRow(row) || (pair?.equipment && isPqcActiveInspectionRow(pair.patrol))
}

const editPqcEquipmentCell = (row: PqcRouteInspectionRow, action: 'select' | 'input' | 'reset', event: Event) => {
  // 修改前固定本次操作的两条任务，避免第一条草稿变化后重新分组而漏写第二条。
  const pair = pqcInspectionPairs.value.get(row.rowKey)
  for (const entry of pair?.equipment ? [pair.first, pair.patrol] : [row]) {
    if (action === 'select') updatePqcItemSelectedEquipment(
      entry.item.key, event, entry.taskOption, entry.process.internalReportingEnabled
    )
    else if (action === 'input') updatePqcCustomEquipmentText(entry.item.key, event, entry.taskOption)
    else returnToPqcEquipmentOptions(entry.item.key, entry.taskOption)
  }
}

const updatePqcItemSelectedEquipment = (
  itemKey: PqcInspectionItemKey,
  event: Event,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value,
  exactId = false
) => {
  if (!taskOption || ['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(taskOption.taskStatus) ||
      payloadLoading.value || pqcSubmitResultUncertain.value) return
  markPqcTaskTouched(taskOption)
  const value = (event.target as HTMLSelectElement).value
  const selection = getPqcItemSelection(itemKey, taskOption)
  selection.equipmentSelectionExplicit = true
  if (value === FRONTLINE_VISUAL_INSPECTION_VALUE) {
    selection.selectedEquipmentId = undefined
    selection.selectedEquipmentNumber = FRONTLINE_VISUAL_INSPECTION_LABEL
    return
  }
  if (value === FRONTLINE_OTHER_OPTION_VALUE) {
    selection.selectedEquipmentId = undefined
    selection.selectedEquipmentNumber = FRONTLINE_OTHER_OPTION_VALUE
    return
  }
  const item = taskOption?.inspectionItems.map(mapPqcInspectionItem).find((candidate) => candidate.key === itemKey)
  const selectedEquipmentId = !exactId && value ? Number(value) : undefined
  const selectedOption = item?.equipmentOptions.find((option) =>
    exactId ? String(option.equipmentId) === value : option.equipmentId === selectedEquipmentId
  )
  if ((exactId ? value : selectedEquipmentId) && !selectedOption) {
    throw new Error('所选检验设备不存在于当前检验规程中，请刷新后重新选择。')
  }
  selection.selectedEquipmentId = exactId ? selectedOption?.equipmentId : selectedEquipmentId
  selection.selectedEquipmentNumber = selectedOption?.equipmentNumber
}

const updatePqcCustomEquipmentText = (
  itemKey: PqcInspectionItemKey,
  event: Event,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (!taskOption || ['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(taskOption.taskStatus) ||
      payloadLoading.value || pqcSubmitResultUncertain.value) return
  markPqcTaskTouched(taskOption)
  const value = (event.target as HTMLInputElement).value
  const selection = getPqcItemSelection(itemKey, taskOption)
  selection.equipmentSelectionExplicit = true
  selection.selectedEquipmentId = undefined
  selection.selectedEquipmentNumber = value || FRONTLINE_OTHER_OPTION_VALUE
}

const returnToPqcEquipmentOptions = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (!taskOption || ['SUBMITTED', 'CONFIRMED', 'CANCELLED'].includes(taskOption.taskStatus) ||
      payloadLoading.value || pqcSubmitResultUncertain.value) return
  markPqcTaskTouched(taskOption)
  const selection = getPqcItemSelection(itemKey, taskOption)
  selection.equipmentSelectionExplicit = true
  selection.selectedEquipmentId = undefined
  selection.selectedEquipmentNumber = undefined
}

const requirePqcInspectionDisplayFields = (item: PqcInspectionItem) => {
  const missingFields: string[] = []
  if (!item.inspectionTool?.trim()) {
    missingFields.push('检验器具及设备')
  }
  if (!item.samplingPlanText?.trim()) {
    missingFields.push('抽样方案')
  }
  if (missingFields.length > 0) {
    throw new Error(
      `${item.label}缺少正式${missingFields.join('、')}，请先在QA规程中补齐并重新发布。`
    )
  }
}

const assertPqcInspectionDisplayFieldsReady = (taskOption: PqcTaskOptionSnapshot) => {
  for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
    requirePqcInspectionDisplayFields(item)
  }
}

const assertPqcCurrentProcessInspectionDisplayFieldsReady = (targetTask?: PqcTaskOptionSnapshot) => {
  const taskOptions = targetTask ? [targetTask] : getPqcCurrentSubmitTaskOptions()
  for (const taskOption of taskOptions) {
    assertPqcInspectionDisplayFieldsReady(taskOption)
  }
}

const openPqcInspectionRowFacts = (row: PqcRouteInspectionRow) => {
  // 查看已提交、已通过的检验项时，不切换正在填报的任务。
  const snapshot = row.taskOption?.inspectionItems.find(item => item.itemCode === row.item.key)
  if (!snapshot) {
    showFrontlineError(`PQC检验项目${row.item.key}不在当前QA规程快照中。`)
    return
  }
  const item = mapPqcInspectionItem(snapshot)
  try {
    requirePqcInspectionDisplayFields(item)
  } catch (error) {
    showFrontlineError(error)
    return
  }
  activePqcFacts.value = { item, regulationCode: row.process.regulationCode?.trim(), rowKey: row.rowKey }
}

const closePqcFactsDialog = () => {
  activePqcFacts.value = undefined
}

const applyPqcTaskSnapshotToDraft = (
  process: FrontlinePqcProcessVO | FrontlineDeviceRouteProcessVO
) => {
  if (!isFrontlinePqcProcess(process)) {
    clearPqcTaskOptionDraft()
    return
  }
  const selectedRuleKey = selectedPqcInspectionRuleKey.value
  const selectedItemKey = resolveSelectedPqcInspectionItemKey(process)
  const taskSnapshot = selectedRuleKey
    ? getPqcTaskOptionForRule(process, selectedRuleKey, selectedItemKey) ||
      getPqcTaskOptionForRule(process, selectedRuleKey)
    : getDefaultPqcTaskOption(process)
  if (!taskSnapshot) {
    clearPqcTaskOptionDraft(true)
    return
  }
  resolvePqcInspectionType(taskSnapshot.inspectionType)
  applyPqcTaskOptionToDraft(taskSnapshot)
}

const getPqcPieceStateKeyForTask = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined
) => {
  const process = getPqcProcessForTaskOption(taskOption)
  if (!isFrontlinePqcProcess(process) || !taskOption) {
    return undefined
  }
  return [
    process.activeOrderId,
    taskOption.pqcTaskId,
    taskOption.regulationVersionId,
    process.routeId,
    taskOption.qaProcessId,
    taskOption.inspectionType,
    taskOption.roundNo,
    ...(taskOption.dailyProductionQuantity == null ? [] : [taskOption.businessDate, taskOption.dailyProductionQuantity]),
    itemKey
  ].join(':')
}

const getPqcPieceStateKey = (itemKey: PqcInspectionItemKey) =>
  getPqcPieceStateKeyForTask(itemKey, activePqcTaskOption.value)

const ensurePqcPieceValuesForTask = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot
) => {
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  if (!stateKey) return []
  const item = taskOption.inspectionItems.map(mapPqcInspectionItem)
    .find(candidate => candidate.key === itemKey)
  if (!item) throw new Error('PQC检验项目' + itemKey + '不在当前QA规程快照中。')
  const quantity = getPqcInspectionQuantityForItem(taskOption, itemKey)
  const existingValues = pqcPieceValues[stateKey] || []
  if (existingValues.length === quantity) return existingValues
  if (item.type === 'number') pqcNumericEntryConfirmed[stateKey] = false
  const values = Array.from({ length: quantity }, (_, index) => String(existingValues[index] ?? ''))
  pqcPieceValues[stateKey] = values
  return values
}

const resizePqcPieceValuesForCurrentTask = (taskOption: PqcTaskOptionSnapshot) => {
  for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
    const quantity = getPqcInspectionQuantityForItem(taskOption, item.key)
    const stateKey = getPqcPieceStateKeyForTask(item.key, taskOption)
    if (!stateKey) continue
    const previousValues = pqcPieceValues[stateKey] || []
    const previousDraft = pqcNumericDraftValues[stateKey]
    if (item.type === 'number' && (previousValues.length !== quantity || (previousDraft && previousDraft.length !== quantity))) {
      pqcNumericEntryConfirmed[stateKey] = false
    }
    pqcPieceValues[stateKey] = Array.from({ length: quantity }, (_, index) => String(previousValues[index] ?? ''))
    if (previousDraft) pqcNumericDraftValues[stateKey] = Array.from({ length: quantity }, (_, index) => String(previousDraft[index] ?? ''))
  }
}

const getPqcStoredPieceValuesForTask = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot
) => ensurePqcPieceValuesForTask(itemKey, taskOption)

const getPqcStoredPieceValues = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (!taskOption) {
    return []
  }
  return getPqcStoredPieceValuesForTask(itemKey, taskOption)
}

const selectPqcInspectionTab = async (itemKey: PqcInspectionItemKey) => {
  if (isPqcMode.value && !confirmPqcPieceContextSwitch()) return
  selectedPqcInspectionKey.value = itemKey
  const process = deviceState.selectedProcess
  if (!isFrontlinePqcProcess(process)) {
    return
  }
  const ruleKey = selectedPqcInspectionRuleKey.value || activePqcTaskOption.value?.inspectionRuleKey
  const option = ruleKey
    ? getPqcTaskOptionForRule(process, ruleKey, itemKey)
    : preferPqcTaskOption(getPqcTaskOptionsForInspectionItem(process, itemKey), pqcDraft.inspectionType)
  if (!option) {
    showFrontlineError('当前检验方法暂无待执行PQC任务。')
    return
  }
  if (activePqcTaskOptionId.value !== option.pqcTaskId || !deviceState.selectedEmployee) {
    applyPqcTaskOptionToSelectedProcess(option)
    selectedPqcInspectionKey.value = itemKey
    await switchPqcCurrentLoginEmployeeForActiveTask()
  }
}

const formatPqcInspectionItemTabLabel = (item: PqcInspectionItem) => {
  const name = item.itemName || '未配置检验项目名称'
  const sameNameItems = pqcInspectionItems.value.filter((candidate) => candidate.itemName === item.itemName)
  if (sameNameItems.length < 2) return name
  return `${name}（${sameNameItems.findIndex((candidate) => candidate.key === item.key) + 1}） · ${item.standardText}`
}

const normalizePqcInspectionMethodLabel = (inspectionMethod: string) => {
  const trimmedMethod = inspectionMethod.trim()
  const methodDisplayLabels: Record<string, string> = {
    'Visual inspection': '目视检验',
    'visual inspection': '目视检验'
  }
  return methodDisplayLabels[trimmedMethod] || methodDisplayLabels[trimmedMethod.toLowerCase()] || trimmedMethod
}

const formatPqcMethodSummary = (item: PqcInspectionItem) =>
  normalizePqcInspectionMethodLabel(item.inspectionMethod) || '未配置检验方法'

const formatPqcInspectionTitle = (item: PqcInspectionItem) =>
  formatPqcMethodSummary(item)

function assertPqcItemEquipmentSelection(
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
): PqcResolvedEquipmentSelection {
  const selection = getPqcItemSelection(item.key, taskOption)
  if (!hasPqcEquipmentOptions(item)) {
    if (taskOption?.returnedSubmission) {
      const original = taskOption.returnedSubmission.pqc.items.find(entry => entry.itemCode === item.key)
      if (!original || selection.selectedEquipmentId ||
          selection.selectedEquipmentNumber !== original.selectedEquipmentNumber) {
        throw new Error(`${item.label}未配置检验设备，不能更改原提交的器具记录。`)
      }
      return { selection, selectedOption: undefined, customEquipmentText: original.selectedEquipmentNumber?.trim() }
    }
    if (selection.selectedEquipmentId || selection.selectedEquipmentNumber) {
      throw new Error(`${item.label}未配置检验设备，不能提交设备选择。`)
    }
    const inspectionTool = item.inspectionTool?.trim()
    return { selection, selectedOption: undefined, customEquipmentText: inspectionTool }
  }
  const customEquipmentText = selection.selectedEquipmentNumber?.trim()
  if (!selection.selectedEquipmentId) {
    if (!customEquipmentText || customEquipmentText === FRONTLINE_OTHER_OPTION_VALUE) {
      throw new Error(`${item.label}未选择检验设备，请选择设备、目测或其他。`)
    }
    return { selection, selectedOption: undefined, customEquipmentText }
  }
  if (!selection.selectedEquipmentNumber) {
    throw new Error(`${item.label}未选择设备编号。`)
  }
  const selectedOption = item.equipmentOptions.find((option) =>
    option.equipmentId === selection.selectedEquipmentId &&
    option.equipmentNumber === selection.selectedEquipmentNumber
  )
  if (!selectedOption) {
    throw new Error(`${item.label}设备编号不属于所选检验设备。`)
  }
  return { selection, selectedOption }
}

const requirePqcItemSelection = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => assertPqcItemEquipmentSelection(item, taskOption)

const getPqcExactPieceValuesForTask = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const item = taskOption?.inspectionItems.map(mapPqcInspectionItem)
    .find(candidate => candidate.key === itemKey)
  if (!item) throw new Error('PQC检验项目' + itemKey + '不在当前QA规程快照中。')
  if (!taskOption) throw new Error(item.label + '缺少PQC任务上下文，无法提交逐支检验。')
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  if (!stateKey) throw new Error(item.label + '缺少PQC任务上下文，无法提交逐支检验。')
  const quantity = getPqcInspectionQuantityForItem(taskOption, itemKey)
  const values = ensurePqcPieceValuesForTask(itemKey, taskOption)
  if (values.length !== quantity) throw new Error(item.label + '样本数量' + values.length + '与实际检验数量' + quantity + '不一致。')
  const normalizedValues = values.map(value => String(value ?? '').trim())
  if (item.type === 'number' && !pqcNumericEntryConfirmed[stateKey]) {
    throw new Error(item.label + '测量数据尚未确认，请填写' + quantity + '个测量值并点击确认。')
  }
  if (item.type === 'number' && pqcNumericDraftValues[stateKey]) {
    throw new Error(item.label + '有尚未确认的测量值修改，请先确认或取消。')
  }
  const missingIndex = normalizedValues.findIndex(value => !value)
  if (missingIndex >= 0) throw new Error(item.label + '第' + (missingIndex + 1) + '个检验结果尚未填写。')
  if (item.type === 'number') {
    const invalidIndex = normalizedValues.findIndex(value => !isPqcNumericValue(value, item.standardPrecision))
    if (invalidIndex >= 0) throw new Error(item.label + '第' + (invalidIndex + 1) + '个测量值不是有效数字。')
  }
  return normalizedValues
}

const getPqcExactPieceValuesForSubmit = (itemKey: PqcInspectionItemKey) => {
  return getPqcExactPieceValuesForTask(itemKey, activePqcTaskOption.value)
}

const assertPqcSubmissionSampleQuantities = () => {
  for (const itemKey of pqcInspectionItemKeys.value) {
    getPqcExactPieceValuesForSubmit(itemKey)
  }
}

const assertPqcSubmissionSampleQuantitiesForTask = (taskOption: PqcTaskOptionSnapshot) => {
  for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
    if (taskOption.inspectionRuleKey === 'PATROL' &&
        pqcPatrolQuantityInputs.has(String(taskOption.pqcTaskId) + ':' + item.key)) {
      throw new Error(`${item.itemName || item.key}巡检数量尚未保存，请保存后再签名。`)
    }
    if (taskOption.inspectionRuleKey === 'PATROL' &&
        pqcEmptyInspectionQuantities.has(String(taskOption.pqcTaskId) + ':' + item.key)) {
      throw new Error(`${item.itemName || item.key}巡检数量未填写，请补充后再签名。`)
    }
    getPqcExactPieceValuesForTask(item.key, taskOption)
  }
}

const getPqcCurrentSubmitTaskContexts = () => {
  const activeOption = activePqcTaskOption.value
  if (!activeOption) throw new Error('缺少PQC任务上下文，无法提交。')
  const processes = activeOption.inspectionRuleKey === 'FINAL'
    ? pqcFinalEligibleProcesses.value
    : selectedPqcDailyProcesses.value
  const contexts: { process: FrontlinePqcProcessVO; taskOption: PqcTaskOptionSnapshot }[] = []
  const submittedTaskIds = new Set<number>()
  for (const process of processes) {
    const matchesScope = (option: FrontlinePqcTaskOptionVO) =>
      option.inspectionRuleKey === activeOption.inspectionRuleKey &&
      option.inspectionType === activeOption.inspectionType &&
      option.businessDate === activeOption.businessDate &&
      option.shiftCode === activeOption.shiftCode &&
      option.roundNo === activeOption.roundNo
    const pendingOptions = getPqcTaskOptions(process).filter(matchesScope)
    const completedOptions = getBrowsablePqcTaskOptions(process)
      .filter((option) => option.taskStatus !== 'PENDING' && matchesScope(option))
    const requiredItems = process.inspectionItems.filter((item) =>
      item.applicableInspectionTypes.includes(activeOption.inspectionType)
    )
    for (const item of requiredItems) {
      const taskOption = pendingOptions.find((option) => pqcTaskOptionIncludesItem(option, item.itemCode))
      if (!taskOption) {
        if (completedOptions.some((option) => pqcTaskOptionIncludesItem(option, item.itemCode))) continue
        throw new Error(`${process.qaProcessName} · ${item.itemName}缺少${formatPqcTaskOptionLabel(activeOption)}检验任务。`)
      }
      if (!submittedTaskIds.has(taskOption.pqcTaskId)) {
        submittedTaskIds.add(taskOption.pqcTaskId)
        contexts.push({ process, taskOption })
      }
    }
  }
  if (!contexts.length) throw new Error(`${formatPqcTaskOptionLabel(activeOption)}没有待提交的工序检验项目。`)
  return contexts
}

const getPqcCurrentSubmitTaskOptions = () =>
  getPqcCurrentSubmitTaskContexts().map(({ taskOption }) => taskOption)

const pqcSignatureQuantityRows = computed(() => {
  const taskIds = new Set(pqcBatchSignatureTaskIds.value)
  if (pqcRowSignatureTaskId.value !== undefined) taskIds.add(pqcRowSignatureTaskId.value)
  const contexts = taskIds.size
    ? allSwitchablePqcProcessOptions.value.flatMap(process =>
        process.pqcTaskOptions.filter(hasPqcTaskOptionSnapshot)
          .filter(taskOption => taskIds.has(taskOption.pqcTaskId))
          .map(taskOption => ({ process, taskOption })))
    : getPqcCurrentSubmitTaskContexts()
  return contexts.flatMap(({ process, taskOption }) =>
    taskOption.inspectionItems.map(item => ({
      rowKey: String(taskOption.pqcTaskId) + ':' + item.itemCode,
      processName: process.qaProcessName,
      itemName: item.itemName || item.itemCode,
      taskLabel: formatPqcTaskOptionLabel(taskOption),
      taskQuantity: getPqcInspectionQuantityForTask(taskOption),
      quantity: getPqcInspectionQuantityForItem(taskOption, item.itemCode)
    })))
})

const buildPqcItemResultsPayload = (
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
): FrontlinePqcItemResultSubmitReqVO[] =>
  (taskOption?.inspectionItems || []).map(mapPqcInspectionItem).map((item) => {
    const { selection, selectedOption, customEquipmentText } = assertPqcItemEquipmentSelection(
      item,
      taskOption
    )
    const payload: FrontlinePqcItemResultSubmitReqVO = {
      itemCode: item.key,
      sampleValues: getPqcExactPieceValuesForTask(item.key, taskOption)
    }
    if (selectedOption) {
      payload.selectedEquipmentId = selection.selectedEquipmentId
      payload.selectedEquipmentNumber = selection.selectedEquipmentNumber
    } else if (customEquipmentText) {
      payload.selectedEquipmentNumber = customEquipmentText
    }
    return payload
  }).filter((item) =>
    item.sampleValues.length > 0 ||
    Boolean(item.selectedEquipmentId || item.selectedEquipmentNumber)
  )

const buildPqcItemDetailsPayload = (
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) =>
  (taskOption?.inspectionItems || []).map(mapPqcInspectionItem).map((item) => {
    const { selection, selectedOption, customEquipmentText } = requirePqcItemSelection(item, taskOption)
    return {
      itemCode: item.key,
      itemName: item.itemName,
      selectedEquipmentId: selectedOption ? selection.selectedEquipmentId : undefined,
      selectedEquipmentCode: selectedOption?.equipmentCode,
      selectedEquipmentName: selectedOption?.equipmentName,
      selectedEquipmentNumber: selectedOption ? selection.selectedEquipmentNumber : customEquipmentText,
      standardText: item.standardText,
      standardLowerLimit: item.standardLowerLimit,
      standardUpperLimit: item.standardUpperLimit,
      standardUnit: item.standardUnit,
      standardPrecision: item.standardPrecision,
      inspectionMethod: item.inspectionMethod,
      resultType: item.resultType,
      sampleValues: getPqcExactPieceValuesForTask(item.key, taskOption)
    }
  }).filter((item) =>
    item.sampleValues.length > 0 ||
    Boolean(item.selectedEquipmentId || item.selectedEquipmentNumber)
  )

const assertPqcCurrentProcessAllMethodSubmissionReady = (targetTask?: PqcTaskOptionSnapshot) => {
  const taskOptions = targetTask ? [targetTask] : getPqcCurrentSubmitTaskOptions()
  for (const taskOption of taskOptions) {
    assertPqcSubmissionSampleQuantitiesForTask(taskOption)
    for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
      assertPqcItemEquipmentSelection(item, taskOption)
    }
  }
}

const getPqcDisplayedPieceValues = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const submittedItem = taskOption?.submittedInspection?.items
    .find((candidate) => candidate.itemCode === item.key)
  if (taskOption && ['SUBMITTED', 'CONFIRMED'].includes(taskOption.taskStatus)) return submittedItem?.sampleValues || []
  return getPqcStoredPieceValues(item.key, taskOption)
}

const getPqcUniformChoiceResult = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
): PqcChoiceResult | undefined => {
  if (item.type !== 'choice') return undefined
  const quantity = getPqcItemQuantity(item.key, taskOption)
  const values = getPqcDisplayedPieceValues(item, taskOption).map(value => String(value ?? '').trim())
  if (quantity <= 0 || values.length !== quantity) return undefined
  const result = values[0]
  return (result === '合格' || result === '不合格') && values.every(value => value === result) ? result : undefined
}

const getPqcItemResultSummary = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const values = getPqcDisplayedPieceValues(item, taskOption).map(value => String(value ?? '').trim())
  const completedValues = values.filter(Boolean)
  const total = getPqcItemQuantity(item.key, taskOption)
  if (item.type === 'choice') {
    const uniformResult = getPqcUniformChoiceResult(item, taskOption)
    if (uniformResult) return uniformResult
    const passed = completedValues.filter(value => value === '合格').length
    const failed = completedValues.filter(value => value === '不合格').length
    return '合格 ' + passed + ' 支 · 不合格 ' + failed + ' 支 · 待判定 ' + Math.max(0, total - passed - failed) + ' 支'
  }
  return isPqcNumericEntryConfirmed(item.key, taskOption)
    ? total + '个数据'
    : '数据待确认 ' + completedValues.length + '/' + total
}

const getPqcItemJudgement = (
  item: PqcInspectionItem,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const quantity = getPqcItemQuantity(item.key, taskOption)
  const values = getPqcDisplayedPieceValues(item, taskOption).map(value => String(value ?? '').trim())
  if (item.type === 'choice' && values.includes('不合格')) return '不合格'
  if (values.length !== quantity || values.some(value => !value)) return '待判定'
  if (item.type === 'choice') return values.every(value => value === '合格') ? '合格' : '不合格'
  if (values.some(value => !isPqcNumericValue(value, item.standardPrecision))) return '待判定'
  if (item.standardLowerLimit == null || item.standardUpperLimit == null) return '待判定'
  const lowerLimit = Number(item.standardLowerLimit)
  const upperLimit = Number(item.standardUpperLimit)
  return values.some(value => Number(value) < lowerLimit || Number(value) > upperLimit)
    ? '不合格'
    : '合格'
}

const isPqcChoiceResultEditing = (row: PqcRouteInspectionRow) => {
  const stateKey = getPqcPieceStateKeyForTask(row.item.key, row.taskOption)
  return Boolean(stateKey && pqcChoiceEditingStateKeys[stateKey])
}

const beginPqcChoiceResultEdit = (row: PqcRouteInspectionRow) => {
  const stateKey = getPqcPieceStateKeyForTask(row.item.key, row.taskOption)
  if (stateKey && isPqcInspectionRowEditable(row) && !pqcSubmitResultUncertain.value) {
    pqcChoiceEditingStateKeys[stateKey] = true
  }
}

const cancelPqcChoiceResultEdit = (row: PqcRouteInspectionRow) => {
  const stateKey = getPqcPieceStateKeyForTask(row.item.key, row.taskOption)
  if (stateKey) delete pqcChoiceEditingStateKeys[stateKey]
}

const isPqcNumericEntryEditing = (row: PqcRouteInspectionRow) => {
  const stateKey = getPqcPieceStateKeyForTask(row.item.key, row.taskOption)
  return Boolean(stateKey && pqcExpandedNumericItemKey.value === row.item.key && pqcNumericDraftValues[stateKey])
}

const isPqcNumericEntryConfirmed = (itemKey: PqcInspectionItemKey, taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  if (!stateKey || !taskOption) return false
  const item = taskOption.inspectionItems.map(mapPqcInspectionItem).find(candidate => candidate.key === itemKey)
  if (!item || item.type !== 'number') return false
  const quantity = getPqcInspectionQuantityForItem(taskOption, itemKey)
  if (taskOption.taskStatus === 'SUBMITTED' || taskOption.taskStatus === 'CONFIRMED') {
    const submittedValues = getPqcDisplayedPieceValues(item, taskOption)
    return submittedValues.length === quantity && submittedValues.every(value => isPqcNumericValue(value, item.standardPrecision))
  }
  const values = getPqcStoredPieceValues(itemKey, taskOption)
  return Boolean(pqcNumericEntryConfirmed[stateKey]) && values.length === quantity &&
    values.every(value => isPqcNumericValue(value, item.standardPrecision))
}

const getPqcNumericDraftValues = (itemKey: PqcInspectionItemKey, taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  return stateKey ? (pqcNumericDraftValues[stateKey] || []) : []
}

const beginPqcNumericEntry = (itemKey: PqcInspectionItemKey, taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  if (pqcSelectedTaskReadonly.value || pqcSubmitResultUncertain.value) return
  try {
    assertPqcPieceContext(taskOption)
    const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
    if (!stateKey || !taskOption) throw new Error('无法填写测量值，请重新选择检验任务。')
    if (!pqcNumericDraftValues[stateKey]) pqcNumericDraftValues[stateKey] = getPqcStoredPieceValues(itemKey, taskOption).slice()
    pqcExpandedNumericItemKey.value = itemKey
  } catch (error) {
    showFrontlineError(error)
  }
}

const updatePqcNumericDraftValues = (itemKey: PqcInspectionItemKey, values: string[], taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  if (pqcSelectedTaskReadonly.value || pqcSubmitResultUncertain.value) return
  try {
    assertPqcPieceContext(taskOption)
    const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
    const quantity = taskOption ? getPqcInspectionQuantityForItem(taskOption, itemKey) : 0
    if (!stateKey || values.length !== quantity) throw new Error(itemKey + '测量值数量与检验数量不一致。')
    markPqcTaskTouched(taskOption)
    pqcNumericDraftValues[stateKey] = values.map(value => String(value ?? ''))
  } catch (error) {
    showFrontlineError(error)
  }
}

const canConfirmPqcNumericEntry = (itemKey: PqcInspectionItemKey, taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  const item = taskOption?.inspectionItems.map(mapPqcInspectionItem).find(candidate => candidate.key === itemKey)
  const values = stateKey ? pqcNumericDraftValues[stateKey] : undefined
  const quantity = taskOption ? getPqcInspectionQuantityForItem(taskOption, itemKey) : 0
  return Boolean(item && item.type === 'number' && values && quantity > 0 && values.length === quantity &&
    values.every(value => isPqcNumericValue(value, item.standardPrecision)))
}

const updatePqcItemPieceValues = (itemKey: PqcInspectionItemKey, values: string[], taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value): boolean => {
  if (pqcSelectedTaskReadonly.value || pqcSubmitResultUncertain.value) return false
  try {
    assertPqcPieceContext(taskOption)
    const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
    const quantity = taskOption ? getPqcInspectionQuantityForItem(taskOption, itemKey) : 0
    if (!stateKey || values.length !== quantity) throw new Error(itemKey + '测量值数量与检验数量不一致。')
    markPqcTaskTouched(taskOption)
    pqcPieceValues[stateKey] = values.map(value => String(value ?? ''))
    return true
  } catch (error) {
    showFrontlineError(error)
    return false
  }
}

const confirmPqcNumericEntry = (itemKey: PqcInspectionItemKey, taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  if (!stateKey || !taskOption) return
  if (!canConfirmPqcNumericEntry(itemKey, taskOption)) {
    showFrontlineError('请填写' + getPqcItemQuantity(itemKey, taskOption) + '个有效测量值后再确认。')
    return
  }
  const draftValues = pqcNumericDraftValues[stateKey].slice()
  if (!updatePqcItemPieceValues(itemKey, draftValues, taskOption)) return
  pqcNumericEntryConfirmed[stateKey] = true
  delete pqcNumericDraftValues[stateKey]
  if (pqcExpandedNumericItemKey.value === itemKey) pqcExpandedNumericItemKey.value = undefined
}

const cancelPqcNumericEntry = (itemKey: PqcInspectionItemKey, taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  if (stateKey) delete pqcNumericDraftValues[stateKey]
  if (pqcExpandedNumericItemKey.value === itemKey) pqcExpandedNumericItemKey.value = undefined
}

const getPqcCurrentChoiceValuesForTask = (
  itemKey: PqcInspectionItemKey,
  taskOption: PqcTaskOptionSnapshot
) => getPqcStoredPieceValuesForTask(itemKey, taskOption)
  .slice(0, getPqcInspectionQuantityForItem(taskOption, itemKey))

const isPqcBulkChoiceActive = (
  itemKey: PqcInspectionItemKey,
  result: PqcChoiceResult,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const values = getPqcStoredPieceValues(itemKey, taskOption)
  return values.length === getPqcItemQuantity(itemKey, taskOption) && values.length > 0 && values.every((value) => value === result)
}

const assertPqcPieceContext = (taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value) => {
  if (!taskOption) {
    throw new Error('请先选择工序，再填写逐支检验。')
  }
  if (!getPqcProcessForTaskOption(taskOption)) {
    throw new Error('当前工序缺少PQC任务或QA规程快照，无法填写逐支检验。')
  }
  if (getPqcInspectionQuantityForTask(taskOption) <= 0) {
    throw new Error('请先填写大于 0 的检验数量。')
  }
}

const hasPqcPieceDraftChanges = () => Object.keys(pqcNumericDraftValues).length > 0
const confirmPqcPieceContextSwitch = () => {
  return true
}
const hasPqcUnsubmittedChanges = () => isPqcMode.value &&
  (pqcTouchedTaskIds.size > 0 || hasPqcPieceDraftChanges())
const confirmPqcPageLeave = (to?: RouteLocationNormalizedLoaded, from?: RouteLocationNormalizedLoaded) => {
  if (to && from && to.path !== from.path) {
    const fromName = String(from.meta?.keepAliveName || from.name || '')
    const remainsCached = Boolean(fromName && tagsViewStore.getCachedViews.includes(fromName))
    if (remainsCached) return true
  }
  return !hasPqcUnsubmittedChanges() ||
    window.confirm('PQC有尚未正式提交的填写内容，离开页面将丢失这些内容。是否离开？')
}
onBeforeRouteLeave(confirmPqcPageLeave)
onBeforeRouteUpdate(confirmPqcPageLeave)
const handlePqcBeforeUnload = (event: BeforeUnloadEvent) => {
  if (!hasPqcUnsubmittedChanges()) return
  event.preventDefault()
  event.returnValue = ''
}

const applyPqcBulkChoice = (
  itemKey: PqcInspectionItemKey,
  result: PqcChoiceResult,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  if (!taskOption || ['SUBMITTED', 'CONFIRMED'].includes(taskOption.taskStatus)) return
  try {
    assertPqcPieceContext(taskOption)
  } catch (error) {
    showFrontlineError(error)
    return
  }
  markPqcTaskTouched(taskOption)
  const values = getPqcStoredPieceValues(itemKey, taskOption)
  for (let index = 0; index < getPqcItemQuantity(itemKey, taskOption); index += 1) values[index] = result
  const stateKey = getPqcPieceStateKeyForTask(itemKey, taskOption)
  if (stateKey) delete pqcChoiceEditingStateKeys[stateKey]
}

const selectPqcInspectionRule = async (ruleKey: FrontlinePqcInspectionRuleKey, patrolRound?: number) => {
  if (isPqcMode.value && !confirmPqcPieceContextSwitch()) return
  persistCurrentPqcTaskDraft()
  if (ruleKey === 'PATROL' && patrolRound !== undefined) selectedPqcPatrolRound.value = patrolRound
  selectedPqcInspectionRuleKey.value = ruleKey
  const currentProcess = isFrontlinePqcProcess(deviceState.selectedProcess)
    ? deviceState.selectedProcess
    : undefined
  const currentRuleOption = currentProcess
    ? getPqcTaskOptionForRule(currentProcess, ruleKey, activePqcTabKey.value) ||
      getPqcTaskOptionForRule(currentProcess, ruleKey)
    : undefined
  if (currentProcess && currentRuleOption) {
    if (activePqcTaskOptionId.value !== currentRuleOption.pqcTaskId || !deviceState.selectedEmployee) {
      applyPqcTaskOptionToSelectedProcess(currentRuleOption)
      await switchPqcCurrentLoginEmployeeForActiveTask()
    }
    return
  }
  const targetProcess = findFirstPqcProcessForInspectionRule(
    allSwitchablePqcProcessOptions.value,
    ruleKey
  )
  if (!targetProcess) {
    clearPqcTaskOptionDraft(true)
    showFrontlineError(`当前工单没有可执行的${PQC_INSPECTION_RULE_LABELS[ruleKey]}工序。`)
    return
  }
  await handleSelectProcess(targetProcess)
}

const setPqcDailyProcessSelectionFromTasks = (businessDate: string, processes = allSwitchablePqcProcessOptions.value) => {
  selectedPqcDailyProcessIds.value = new Set(processes.filter(process => process.pqcTaskOptions.some(task =>
    task.businessDate === businessDate && (task.inspectionRuleKey === 'FIRST' || task.inspectionRuleKey === 'PATROL')))
    .map(process => process.qaProcessId))
}

// 历史上按日追加的首检、巡检也使用第 1 组第 1 轮，且允许补录更早的业务日期。
// 用整单最先创建的任务确定初始批次，不按工序分别选，也不因任务已提交而切换批次。
const selectInitialPqcTaskScope = (processes: FrontlinePqcProcessVO[]) => {
  const candidates = processes.map(process => ({
    process,
    tasks: process.pqcTaskOptions.filter(task => task.inspectionGroupNo === 1 && task.roundNo === 1)
  }))
  const allTasks = candidates.flatMap(candidate => candidate.tasks)
  const tasks = allTasks.filter(task => task.dailyProductionQuantity == null)
  if (!allTasks.length) {
    throw new Error('当前订单没有初始检验任务，请联系组长核对。')
  }
  let date = (tasks[0] ?? allTasks[0]).businessDate
  if (tasks.some(task => task.businessDate !== date)) {
    const byCreation = tasks.map(task => {
      const createdAt = toDateTimeValue(task.createTime)?.getTime()
      if (createdAt === undefined) {
        throw new Error(`当前检验任务缺少有效的创建时间，无法区分初始任务。`)
      }
      return { createdAt, businessDate: task.businessDate }
    }).sort((a, b) => a.createdAt - b.createdAt)
    const first = byCreation[0]
    if (byCreation.some(task => task.createdAt === first.createdAt && task.businessDate !== first.businessDate)) {
      throw new Error('最先创建的检验任务对应多个业务日期，无法确定初始任务，请联系组长核对。')
    }
    date = first.businessDate
  }
  const initial = candidates.map(({ process, tasks }) => withPqcTaskOptions(process,
    tasks.filter(task => task.businessDate === date || task.dailyProductionQuantity != null)))
  const active = allTasks.find(task => task.pqcTaskId === activePqcTaskOptionId.value)
  selectedPqcBusinessDate.value = active?.dailyProductionQuantity != null ? active.businessDate : date
  selectedPqcPatrolRound.value = 1
  setPqcDailyProcessSelectionFromTasks(selectedPqcBusinessDate.value, initial)
  return initial
}

const dailyInspectionDialog = ref<InstanceType<typeof PqcDailyInspectionDialog>>()
const canEditInspectionDay = (row: PqcRouteInspectionRow) =>
  row.process.pqcTaskOptions.filter(task => task.inspectionRuleKey !== 'FINAL' &&
    task.businessDate === row.dailySource?.businessDate)
    .every(task => task.taskStatus === 'PENDING' && !task.returnedSubmission)

const saveDailyInspection = async (request: PqcDailyInspectionRequest) => {
  const id = request.activeOrderId
  const source = allSwitchablePqcProcessOptions.value.find(process =>
    process.pqcTaskOptions.some(task => task.pqcTaskId === request.sourceTaskId))
  if (!source || id !== deviceState.selectedActiveOrder?.activeOrderId || isPqcProcessNavigationBlocked.value) {
    throw new Error('当前检验任务已变化，请刷新后重试。')
  }
  persistCurrentPqcTaskDraft()
  const changed = !request.add || request.initialDate
    ? source.pqcTaskOptions.filter(t => t.businessDate === request.sourceDate &&
        t.inspectionRuleKey !== 'FINAL').map(t => t.pqcTaskId)
    : []
  pqcPatrolRoundCreating.value = true
  let saved = false
  try {
    await ProFeedbackApi.savePqcDailyInspection(request)
    saved = true
    if (deviceState.selectedActiveOrder?.activeOrderId !== id) return
    invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, id)
    resetPqcBatchSignatureState()
    clearPqcLocalTaskData(changed)
    if (activePqcTaskOptionId.value && changed.includes(activePqcTaskOptionId.value)) clearPqcTaskOptionDraft(true)
    const loaded = await ProFeedbackApi.getPqcProcesses(id, currentLoginUserId.value)
    if (deviceState.selectedActiveOrder?.activeOrderId !== id) return
    deviceState.processOptions = selectInitialPqcTaskScope(loaded)
    const target = pqcRouteInspectionRows.value.find(row => isSameProcess(row.process, source) &&
      row.inspectionDay === request.productionDate)
    if (!target) throw new Error('未读取到新日期的检验任务')
    await handleSelectProcess(target.process, false, target, true)
    await nextTick()
    pqcInspectionTableRef.value?.$el.querySelector(`[data-inspection-day="${inspectionPosition(target)}:${request.productionDate}"]`)
      ?.scrollIntoView({ block: 'center' })
    message.success('已保存生产日期和当日产量。')
  } catch (error) {
    if (!saved) throw new Error(resolveErrorMessage(error))
    showFrontlineError('生产日期已保存，请刷新页面核对检验记录。' + resolveErrorMessage(error))
  } finally {
    pqcPatrolRoundCreating.value = false
  }
}

const pqcRoundOperationTasks = computed(() => selectedPqcDailyProcesses.value.flatMap(process =>
  process.pqcTaskOptions.filter(task => task.inspectionType === 'PATROL' &&
    task.businessDate === selectedPqcBusinessDate.value).map(task => ({ task, process }))))
const pqcRoundCorrectionSources = computed(() => pqcRoundOperationTasks.value.filter(({ task }) =>
  task.roundNo === pqcRoundOperation.roundNo && ['SUBMITTED', 'CONFIRMED'].includes(task.taskStatus)))
const pqcRoundOperationSource = computed(() => pqcRoundOperationTasks.value.find(({ task }) =>
  task.pqcTaskId === pqcRoundOperation.sourceTaskId))
const pqcRoundTitle = computed(() => {
  const { mode, roundNo } = pqcRoundOperation
  if (mode === 'CANCEL') return `撤销第 ${roundNo} 轮`
  if (mode === 'RESTORE') return `恢复第 ${roundNo} 轮`
  return mode === 'DRAFT' ? '移动当前工序草稿' : '更正已提交轮次'
})
const pqcRoundContext = computed(() => [
  pqcRoundOperation.sourceTaskId,
  pqcRoundOperationSource.value?.task.submittedContentHash,
  pqcRoundOperation.targetTaskId
].join(':'))
const pqcRoundOperationTargets = computed(() => {
  const source = pqcRoundOperationSource.value
  if (!source) return []
  return pqcRoundOperationTasks.value.filter(({ task }) => task.taskStatus === 'PENDING' &&
    task.regulationVersionId === source.task.regulationVersionId && task.qaProcessId === source.task.qaProcessId &&
    task.inspectionGroupNo === source.task.inspectionGroupNo && task.roundNo !== source.task.roundNo)
})
const openPqcRoundOperation = (mode: 'DRAFT' | 'SUBMITTED' | 'CANCEL' | 'RESTORE', roundNo: number, sourceTaskId?: number) => {
  if (isPqcProcessNavigationBlocked.value) return
  persistCurrentPqcTaskDraft()
  Object.assign(pqcRoundOperation, { mode, roundNo, businessDate: selectedPqcBusinessDate.value,
    sourceTaskId, targetTaskId: undefined, error: '' })
  pqcRoundVisible.value = true
}
const openPqcCancelRound = (roundNo: number) => openPqcRoundOperation('CANCEL', roundNo)
const openPqcRestoreRound = (roundNo: number) => openPqcRoundOperation('RESTORE', roundNo)
const openPqcSubmittedRoundCorrection = async (roundNo: number) => {
  if (isPqcProcessNavigationBlocked.value || !deviceState.selectedActiveOrder) return
  persistCurrentPqcTaskDraft()
  pqcPatrolRoundCreating.value = true
  try {
    const orderId = deviceState.selectedActiveOrder.activeOrderId
    invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, orderId)
    deviceState.processOptions = await ProFeedbackApi.getPqcProcesses(orderId, currentLoginUserId.value)
    pqcPatrolRoundCreating.value = false
    openPqcRoundOperation('SUBMITTED', roundNo)
  } catch (error) { showFrontlineError(error) }
  finally { pqcPatrolRoundCreating.value = false }
}
const openPqcDraftRoundMove = () => {
  const task = activePqcTaskOption.value
  if (task?.inspectionType === 'PATROL') openPqcRoundOperation('DRAFT', task.roundNo, task.pqcTaskId)
}
const clearPqcLocalTaskData = (taskIds: number[]) => {
  const ids = new Set(taskIds.map(String))
  clearPqcTaskDraftsByTaskIds(taskIds)
  for (const state of [pqcPieceValues, pqcNumericDraftValues, pqcNumericEntryConfirmed, pqcChoiceEditingStateKeys]) {
    for (const key of Object.keys(state)) if (ids.has(key.split(':')[1])) delete state[key]
  }
  for (const key of Object.keys(pqcItemSelections)) {
    if (ids.has(key.split(':')[0])) delete pqcItemSelections[key]
  }
}

const refreshPqcRoundProcesses = async (preferredRound?: number, ruleKey: FrontlinePqcInspectionRuleKey = 'PATROL') => {
  const order = deviceState.selectedActiveOrder
  if (!order) throw new Error('请先选择订单')
  invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, order.activeOrderId)
  const processes = await ProFeedbackApi.getPqcProcesses(order.activeOrderId, currentLoginUserId.value)
  if (deviceState.selectedActiveOrder?.activeOrderId !== order.activeOrderId) return
  deviceState.processOptions = processes
  const current = deviceState.selectedProcess
  if (isFrontlinePqcProcess(current)) deviceState.selectedProcess = processes.find(process =>
    process.regulationVersionId === current.regulationVersionId && process.qaProcessId === current.qaProcessId)
  if (ruleKey === 'PATROL') selectedPqcPatrolRound.value = preferredRound
  const available = processes.some(process => getPqcTaskOptions(process).some(task =>
    task.inspectionRuleKey === ruleKey && (preferredRound === undefined || task.roundNo === preferredRound)))
  if (!available && ruleKey === 'FINAL') throw new Error('未读取到可填写的末检任务。')
  if (available) await selectPqcInspectionRule(ruleKey, preferredRound)
  else {
    const process = processes.find(process => getPqcTaskOptions(process).length)
    if (process) {
      const option = getPqcTaskOptions(process)[0]
      selectedPqcPatrolRound.value = option.inspectionType === 'PATROL' ? option.roundNo : undefined
      selectedPqcInspectionRuleKey.value = option.inspectionRuleKey
      await handleSelectProcess(process, false, undefined, true)
    } else {
      activePqcTaskOptionId.value = undefined
      deviceState.selectedProcess = undefined
      deviceState.selectedEmployee = undefined
    }
  }
}
const executePqcRoundOperation = async () => {
  if (pqcPatrolRoundCreating.value) return
  pqcRoundOperation.error = ''
  let committed = false
  try {
    const order = deviceState.selectedActiveOrder
    if (!order) throw new Error('请先选择订单')
    if (pqcRoundOperation.mode === 'CANCEL') {
      pqcPatrolRoundCreating.value = true
      await ProFeedbackApi.cancelFrontlinePqcPatrolRound({ activeOrderId: order.activeOrderId,
        businessDate: pqcRoundOperation.businessDate,
        roundNo: pqcRoundOperation.roundNo })
      committed = true
      await refreshPqcRoundProcesses()
    } else if (pqcRoundOperation.mode === 'RESTORE') {
      pqcPatrolRoundCreating.value = true
      await ProFeedbackApi.restoreFrontlinePqcPatrolRound({ activeOrderId: order.activeOrderId,
        businessDate: pqcRoundOperation.businessDate,
        roundNo: pqcRoundOperation.roundNo })
      committed = true
      await refreshPqcRoundProcesses(pqcRoundOperation.roundNo)
    } else {
      const source = pqcRoundOperationSource.value?.task
      const target = pqcRoundOperationTargets.value.find(({ task }) => task.pqcTaskId === pqcRoundOperation.targetTaskId)?.task
      if (!source || !target) throw new Error('请选择源工序及目标轮次')
      if (pqcTouchedTaskIds.has(target.pqcTaskId)) throw new Error('目标工序已有未提交填写内容，禁止覆盖，请先处理目标草稿')
      if (pqcRoundOperation.mode === 'DRAFT') {
        const current = activePqcTaskOption.value
        if (!current || current.pqcTaskId !== source.pqcTaskId || !hasPqcTaskOptionSnapshot(target)) throw new Error('当前草稿已变化，请重新打开')
        if (JSON.stringify(source.inspectionItems.map(item => [item.itemCode, item.plannedInspectionQuantity]).sort()) !==
            JSON.stringify(target.inspectionItems.map(item => [item.itemCode, item.plannedInspectionQuantity]).sort())) throw new Error('两轮工序的检验项目或抽样数量不一致，不能移动')
        const fromKey = getPqcTaskDraftKey(current)
        const toKey = getPqcTaskDraftKey(target)
        if (!fromKey || !toKey) throw new Error('缺少草稿上下文')
        const draft = pqcTaskDrafts[fromKey]
        const pieces = current.inspectionItems.map(item => {
          const stateKey = getPqcPieceStateKeyForTask(item.itemCode, current)!
          return { itemCode: item.itemCode,
            values: pqcPieceValues[stateKey]?.slice(),
            draftValues: pqcNumericDraftValues[stateKey]?.slice(),
            numericConfirmed: pqcNumericEntryConfirmed[stateKey],
            choiceEditing: pqcChoiceEditingStateKeys[stateKey],
            selection: pqcItemSelections[getPqcItemSelectionKey(current, item.itemCode)] }
        })
        clearPqcLocalTaskData([source.pqcTaskId, target.pqcTaskId])
        pqcTaskDrafts[toKey] = { ...draft }
        for (const piece of pieces) {
          const targetStateKey = getPqcPieceStateKeyForTask(piece.itemCode, target)!
          if (piece.values) pqcPieceValues[targetStateKey] = piece.values
          if (piece.draftValues) pqcNumericDraftValues[targetStateKey] = piece.draftValues
          if (piece.numericConfirmed) pqcNumericEntryConfirmed[targetStateKey] = true
          if (piece.choiceEditing) pqcChoiceEditingStateKeys[targetStateKey] = true
          if (piece.selection) pqcItemSelections[getPqcItemSelectionKey(target, piece.itemCode)] = { ...piece.selection }
        }
        pqcTouchedTaskIds.add(target.pqcTaskId)
        activePqcTaskOptionId.value = undefined
        await selectPqcInspectionRule('PATROL', target.roundNo)
      } else {
        if (!source.submittedEventId || !source.submittedContentHash) throw new Error('缺少原提交版本，请刷新订单')
        if (!pqcRoundCredential.value.trim()) throw new Error('请填写本人签名凭据')
        const signatureFields = pqcRoundFields.capture()
        pqcPatrolRoundCreating.value = true
        await ProFeedbackApi.correctFrontlinePqcPatrolRound({
          sourceTaskId: source.pqcTaskId,
          targetTaskId: target.pqcTaskId,
          expectedSubmittedEventId: source.submittedEventId,
          expectedContentHash: source.submittedContentHash,
          signaturePassword: pqcRoundCredential.value
        }, signatureFields)
        committed = true
        clearPqcLocalTaskData([source.pqcTaskId, target.pqcTaskId])
        await refreshPqcRoundProcesses(source.roundNo)
      }
    }
    pqcRoundVisible.value = false
    message.success('轮次调整已完成')
  } catch (error) {
    if (committed) {
      pqcRoundVisible.value = false
      showFrontlineError(`调整已保存，请刷新订单后继续：${resolveErrorMessage(error)}`)
    } else {
      pqcRoundOperation.error = resolveErrorMessage(error)
    }
  } finally { pqcPatrolRoundCreating.value = false }
}

const adjustPqcInspectionTotal = (delta: number) => {
  const option = activePqcTaskOption.value
  if (!option || option.inspectionTotal == null) return
  return changePqcInspectionTotal(option.inspectionTotal + delta)
}

const changePqcInspectionTotal = async (value: Event | number) => {
  const input = typeof value === 'number' ? undefined : value.target as HTMLInputElement
  const option = activePqcTaskOption.value
  if (!option || pqcSamplingPreviewPending.value || isPqcProcessNavigationBlocked.value || pqcSelectedTaskReadonly.value ) return
  const total = typeof value === 'number' ? value : input!.valueAsNumber
  if (input) input.value = String(option.inspectionTotal ?? '')
  if (!Number.isSafeInteger(total) || total < 1) {
    showFrontlineError('生产数量必须是正整数。')
    return
  }
  if (total === option.inspectionTotal || option.dailyProductionQuantity != null) return
  if (option.inspectionType === 'FIRST') {
    // 生产数量是草稿键的一部分；改总数时保留实际加检数量和已填的样本。
    const { itemQuantities } = getPqcTaskDraft(option)
    option.inspectionTotal = total
    getPqcTaskDraft(option).itemQuantities = itemQuantities
    persistCurrentPqcTaskDraft()
    if (input) input.value = String(total)
    markPqcTaskTouched()
    return
  }
  const isCurrent = pqcSubmitGuard.capture()
  pqcSamplingPreviewPending.value = true
  try {
    const evidence = await ProFeedbackApi.previewInspectionSampling(option.pqcTaskId, total)
    if (!isCurrent()) return
    if (option.inspectionItems.some(item => {
      const sampling = evidence[item.itemCode]
      if (!sampling && option.inspectionType !== 'PATROL' && item.inspectionLevel === null) {
        return !Number.isSafeInteger(item.plannedInspectionQuantity) || Number(item.plannedInspectionQuantity) <= 0
      }
      return !sampling || !Number.isSafeInteger(sampling.inspectionQuantity) || sampling.inspectionQuantity <= 0
    })) throw new Error('缺少检验项目的有效抽样依据')
    for (const item of option.inspectionItems) {
      item.samplingEvidence = evidence[item.itemCode]
      if (item.samplingEvidence) item.plannedInspectionQuantity = item.samplingEvidence.inspectionQuantity
    }
    option.plannedInspectionQuantity = Math.max(...option.inspectionItems.map(item => Number(item.plannedInspectionQuantity)))
    option.inspectionTotal = total
    const draft = getPqcTaskDraft(option)
    draft.itemQuantities = undefined
    pqcDraft.inspectionQuantity = option.plannedInspectionQuantity
    persistCurrentPqcTaskDraft()
    resizePqcPieceValuesForCurrentTask(option)
    if (input) input.value = String(total)
    markPqcTaskTouched()
  } catch (error) {
    showFrontlineError(resolveErrorMessage(error))
  } finally {
    pqcSamplingPreviewPending.value = false
  }
}

const setPqcQuantity = (field: PqcQuantityField, value: number | undefined) => {
  if (pqcSelectedTaskReadonly.value) return
  const quantity = normalizePqcQuantity(value)
  if (field === 'inspectionQuantity') {
    const option = activePqcTaskOption.value
    const itemKey = activePqcTabKey.value
    if (!option || !itemKey) {
      showFrontlineError('请先选择检验项目。')
      return
    }
    if (quantity < getPqcPlannedQuantityForItem(option, itemKey)) {
      showFrontlineError('检验数量不能小于规程要求的抽样数量。')
      return
    }
    const taskQuantity = Math.max(...option.inspectionItems.map(item =>
      item.itemCode === itemKey ? quantity : getPqcInspectionQuantityForItem(option, item.itemCode)))
    if (taskQuantity < normalizePqcQuantity(pqcDraft.scrapQuantity)) {
      showFrontlineError('损耗数量不能大于检验数量。')
      return
    }
    const values = getPqcStoredPieceValues(itemKey)
    if (quantity < getPqcInspectionQuantityForItem(option, itemKey) && values.slice(quantity).some(value => value !== undefined && value !== null && String(value).trim() !== '') && !window.confirm(`缩减为 ${quantity} 支将删除后续已填样本结果，是否继续？`)) return
    markPqcTaskTouched()
    const draft = getPqcTaskDraft(option)
    draft.itemQuantities = { ...draft.itemQuantities, [itemKey]: quantity }
    pqcDraft.inspectionQuantity = taskQuantity
    persistCurrentPqcTaskDraft()
    resizePqcPieceValuesForCurrentTask(option)
    return
  }
  if (quantity > pqcInspectionQuantity.value) {
    showFrontlineError('损耗数量不能大于检验数量。')
    return
  }
  markPqcTaskTouched()
  pqcDraft[field] = value === undefined ? undefined : quantity
  persistCurrentPqcTaskDraft()
}

const updatePqcQuantity = (field: PqcQuantityField, event: Event) => {
  const input = event.target as HTMLInputElement
  if (field === 'scrapQuantity' && input.value !== '' &&
    (!/^\d+$/.test(input.value) || !Number.isSafeInteger(Number(input.value)))) {
    showFrontlineError('损耗数量须为大于或等于零的整数。')
    input.value = pqcDraft[field] === undefined ? '' : String(pqcDraft[field])
    return
  }
  setPqcQuantity(field, input.value === '' ? undefined : Number(input.value))
  const quantity = field === 'inspectionQuantity' ? pqcSelectedItemQuantity.value : pqcDraft[field]
  input.value = quantity === undefined ? '' : String(quantity)
}

const adjustPqcQuantity = (field: PqcQuantityField, delta: number) => {
  const quantity = field === 'inspectionQuantity' ? pqcSelectedItemQuantity.value : pqcDraft[field]
  setPqcQuantity(field, Math.max(0, normalizePqcQuantity(quantity) + delta))
}

const withPqcTaskOptions = (
  process: FrontlinePqcProcessVO,
  pqcTaskOptions: FrontlinePqcTaskOptionVO[]
): FrontlinePqcProcessVO => {
  const statuses = new Set(pqcTaskOptions.map(task => task.taskStatus))
  const countStatus = (status: FrontlinePqcTaskStatus) =>
    pqcTaskOptions.filter((taskOption) => taskOption.taskStatus === status).length
  return {
    ...process,
    pqcTaskOptions,
    taskSummary: {
      ...process.taskSummary,
      state: statuses.size === 1 ? pqcTaskOptions[0].taskStatus : statuses.size ? 'MIXED' : 'NOT_CREATED',
      totalCount: pqcTaskOptions.length,
      pendingCount: countStatus('PENDING'),
      submittedCount: countStatus('SUBMITTED'),
      confirmedCount: countStatus('CONFIRMED'),
      cancelledCount: countStatus('CANCELLED')
    }
  }
}

const updatePqcSubmittedTasksInProcess = (
  process: FrontlinePqcProcessVO,
  submittedTaskIds: Set<number>,
  receipts: Map<number, Omit<PqcSubmissionReceipt, 'pqcTaskId'>> = new Map(),
  submittedByName?: string
): FrontlinePqcProcessVO => {
  const pqcTaskOptions = process.pqcTaskOptions.map((taskOption) => {
    if (!submittedTaskIds.has(taskOption.pqcTaskId)) return taskOption
    const receipt = receipts.get(taskOption.pqcTaskId)
    return {
      ...taskOption,
      returnedSubmission: undefined,
      taskStatus: 'SUBMITTED' as FrontlinePqcTaskStatus,
      currentReviewStatus: 'PENDING' as const,
      signedAt: undefined,
      businessOccurredAt: receipt?.businessOccurredAt,
      ...(receipt ? {
        submittedEventId: receipt.pqcEventId,
        submittedById: receipt.submittedById
      } : {}),
      ...(submittedByName ? { submittedByName } : {}),
      ...(receipt?.serverSubmitTime != null ? { submittedAt: receipt.serverSubmitTime } : {})
    }
  })
  return withPqcTaskOptions(process, pqcTaskOptions)
}

const syncPqcSubmittedTasksInProcessOptions = (
  process: FrontlinePqcProcessVO,
  submittedTaskIds: Set<number>,
  receipts: Map<number, Omit<PqcSubmissionReceipt, 'pqcTaskId'>>,
  submittedByName?: string
) => {
  deviceState.processOptions = deviceState.processOptions.map((candidate) =>
    isFrontlinePqcProcess(candidate) &&
    candidate.activeOrderId === process.activeOrderId &&
    candidate.pqcTaskOptions.some(task => submittedTaskIds.has(task.pqcTaskId))
      ? updatePqcSubmittedTasksInProcess(candidate, submittedTaskIds, receipts, submittedByName)
      : candidate
  )
}

const markPqcTasksSubmittedAndSelectNext = (
  submittedPqcTaskIds: number[],
  receipts: Map<number, Omit<PqcSubmissionReceipt, 'pqcTaskId'>>,
  submittedByName?: string
) => {
  const process = deviceState.selectedProcess
  if (!isFrontlinePqcProcess(process)) {
    return
  }
  const submittedTaskIds = new Set(submittedPqcTaskIds)
  const updatedProcess = updatePqcSubmittedTasksInProcess(process, submittedTaskIds, receipts, submittedByName)
  syncPqcSubmittedTasksInProcessOptions(process, submittedTaskIds, receipts, submittedByName)
  invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, process.activeOrderId)
  const nextOption = getDefaultPqcTaskOption(updatedProcess)
  deviceState.selectedProcess = updatedProcess
  if (nextOption) {
    applyPqcTaskOptionToDraft(nextOption)
  } else {
    clearPqcTaskOptionDraft(true)
  }
}

const markPqcTaskSubmittedAndSelectNext = (
  submittedPqcTaskId: number,
  receipts: Map<number, Omit<PqcSubmissionReceipt, 'pqcTaskId'>>,
  submittedByName?: string
) => {
  markPqcTasksSubmittedAndSelectNext([submittedPqcTaskId], receipts, submittedByName)
}

const resetPqcSubmissionDrafts = (
  submittedPqcTaskIds: number[] = [],
  submissionReceipts: PqcSubmissionReceipt[] = [],
  submittedByName?: string
) => {
  const receipts = new Map<number, Omit<PqcSubmissionReceipt, 'pqcTaskId'>>(
    submissionReceipts.map(({ pqcTaskId, ...receipt }) => [pqcTaskId, receipt] as const)
  )
  if (submittedPqcTaskIds.length > 0) {
    clearPqcLocalTaskData(submittedPqcTaskIds)
  } else {
    clearPqcLocalTaskData(selectedPqcDailyProcesses.value.flatMap(process =>
      process.pqcTaskOptions.map(task => task.pqcTaskId)))
  }
  pqcDraft.scrapQuantity = undefined
  payloadPreview.value = undefined
  pqcSignatureDialogVisible.value = false
  pqcSignaturePassword.value = ''
  if (submittedPqcTaskIds.length > 0) {
    if (submittedPqcTaskIds.length === 1) {
      markPqcTaskSubmittedAndSelectNext(submittedPqcTaskIds[0], receipts, submittedByName)
    } else {
      markPqcTasksSubmittedAndSelectNext(submittedPqcTaskIds, receipts, submittedByName)
    }
  }
}

const resetPqcSubmissionDraft = (submittedPqcTaskId?: number) => {
  if (submittedPqcTaskId !== undefined) {
    resetPqcSubmissionDrafts([submittedPqcTaskId])
    return
  }
  resetPqcSubmissionDrafts()
}

const handleResetPqc = () => {
  if (pqcSelectedTaskReadonly.value || pqcSubmitResultUncertain.value) {
    return
  }
  resetPqcSubmissionDraft()
}

const formatOrderPickerProgress = (_row: unknown, _column: unknown, value?: number | null) => {
  if (value == null) return '未返回进度'
  if (value >= 100) return '100%'
  const displayed = Math.min(value, 99.9)
  return `${displayed.toFixed(1).replace(/\.0$/, '')}%`
}

const openPicker = async (picker: PickerType) => {
  if (isPqcMode.value && (picker === 'employee' || isPqcProcessNavigationBlocked.value)) {
    return
  }
  activePicker.value = picker
  if (picker === 'order') {
    activeOrderKeyword.value = ''
    nextTick(() => activeOrderSearchInputRef.value?.focus())
    if (deviceState.loadingActiveOrders) return
    const epoch = initialHandoffEpoch
    const isCurrent = () => epoch === initialHandoffEpoch && route.path === frontlinePagePath
    try {
      const previous = deviceState.selectedActiveOrder
      const loadOrders = isPqcMode.value ? loadFrontlinePqcActiveOrders : loadFrontlineProductionActiveOrders
      const orders = await loadOrders(deviceState, isCurrent)
      if (isCurrent() && !isPqcMode.value && !hasInitialHandoffQuery.value && !hasReturnNotification.value &&
          previous && !deviceState.selectedActiveOrder && !orders.some(order => isSameFrontlineActiveOrder(order, previous))) {
        await selectNextProductionOrder(orders)
      }
    } catch (error) {
      if (isCurrent()) {
        if (activePicker.value === 'order') closePicker()
        showFrontlineError(error)
      }
    }
  }
}

const closePicker = () => {
  if (activePicker.value === 'order') {
    activeOrderKeyword.value = ''
  }
  activePicker.value = undefined
}

const parseCssPixelValue = (value: string) => {
  const parsed = Number.parseFloat(value)
  return Number.isFinite(parsed) ? parsed : 0
}

const resolveProductionViewportScale = () => {
  const panel = frontlinePanelRef.value
  if (!panel) {
    return 1
  }
  const rect = panel.getBoundingClientRect()
  const style = window.getComputedStyle(panel)
  const availableWidth = Math.max(
    0,
    rect.width - parseCssPixelValue(style.paddingLeft) - parseCssPixelValue(style.paddingRight)
  )
  const widthScale = availableWidth / PRODUCTION_CANVAS_WIDTH
  // 两种填写模式都扣除导航区域，保证底部操作完整留在当前视口。
  const availableHeight = isProductionFullscreen.value || isPqcFullscreen.value
    ? Math.max(
      0,
      rect.height - parseCssPixelValue(style.paddingTop) - parseCssPixelValue(style.paddingBottom)
    )
    : Math.max(0, window.innerHeight - Math.max(0, rect.top) - parseCssPixelValue(style.paddingBottom))
  const heightScale = availableHeight / PRODUCTION_CANVAS_HEIGHT
  const nextScale = Math.min(1, widthScale, heightScale)
  if (!Number.isFinite(nextScale) || nextScale <= 0) {
    productionCanvasHeight.value = PRODUCTION_CANVAS_HEIGHT
    return 1
  }
  // 隐藏顶部栏后扩展内部网格高度；仍等比缩放控件，避免窄屏平板留下整片底部空白。
  productionCanvasHeight.value = !appStore.headerVisible &&
    !isProductionFullscreen.value && !isPqcFullscreen.value
    ? Math.max(PRODUCTION_CANVAS_HEIGHT, availableHeight / nextScale)
    : PRODUCTION_CANVAS_HEIGHT
  return nextScale
}

const lockProductionViewportForKeyboard = () => {
  if (!(isProductionFullscreen.value || isPqcFullscreen.value) || navigator.maxTouchPoints === 0 ||
    productionKeyboardViewport.value) return
  const panel = frontlinePanelRef.value
  if (!panel) return
  // 进入全屏并完成缩放后就固定内部容器，避免首次聚焦时切换布局。
  productionKeyboardViewport.value = {
    panelHeight: panel.getBoundingClientRect().height,
    windowWidth: window.innerWidth
  }
}

const releaseProductionKeyboardViewport = () => {
  const locked = productionKeyboardViewport.value
  if (!locked) return
  const widthChanged = Math.abs(window.innerWidth - locked.windowWidth) > 1
  // Pad 收起键盘时，窗口、可视视口和全屏元素可能分帧恢复。
  // 保留本次全屏的内部画布，避免失焦时切换布局并在恢复途中重新缩放。
  // 只有旋转（宽度改变）或退出全屏才重新测量。
  if (!(isProductionFullscreen.value || isPqcFullscreen.value) || widthChanged) {
    productionKeyboardViewport.value = undefined
    return true
  }
  return false
}

const updateProductionViewportScale = () => {
  if (releaseProductionKeyboardViewport()) {
    // 等 Vue 移除固定高度，再测量新的容器尺寸。
    nextTick(scheduleProductionViewportScaleUpdate)
    return
  }
  if (productionKeyboardViewport.value) return
  productionViewportScale.value = resolveProductionViewportScale()
  lockProductionViewportForKeyboard()
}

const scheduleProductionViewportScaleUpdate = () => {
  if (productionViewportScaleFrame !== undefined) {
    window.cancelAnimationFrame(productionViewportScaleFrame)
  }
  productionViewportScaleFrame = window.requestAnimationFrame(() => {
    productionViewportScaleFrame = undefined
    updateProductionViewportScale()
  })
}

// 顶部栏切换只改变面板位置，不一定触发尺寸观察；布局更新后重新计算可用高度。
watch(() => appStore.headerVisible, scheduleProductionViewportScaleUpdate, { flush: 'post' })

const syncPqcFullscreenState = () => {
  isPqcFullscreen.value = isPqcMode.value && document.fullscreenElement === frontlinePanelRef.value
  isProductionFullscreen.value = !isPqcMode.value && document.fullscreenElement === frontlinePanelRef.value
  scheduleProductionViewportScaleUpdate()
}

const enterPqcFullscreen = async () => {
  const panel = frontlinePanelRef.value
  if (!panel) {
    throw new Error('PQC填写最大化区域尚未加载。')
  }
  if (typeof panel.requestFullscreen !== 'function') {
    throw new Error('当前浏览器不支持PQC填写最大化。')
  }
  await panel.requestFullscreen()
  syncPqcFullscreenState()
}

const exitPqcFullscreen = async () => {
  if (!document.fullscreenElement) {
    syncPqcFullscreenState()
    return
  }
  if (typeof document.exitFullscreen !== 'function') {
    throw new Error('当前浏览器不支持退出PQC填写最大化。')
  }
  await document.exitFullscreen()
  syncPqcFullscreenState()
}

const handlePqcFullscreenToggle = async () => {
  try {
    if (isPqcFullscreen.value) {
      await exitPqcFullscreen()
      return
    }
    await enterPqcFullscreen()
    await preloadFrontlinePqcSwitchingCache(deviceState)
  } catch (error) {
    showFrontlineError(error)
    return
  }
}

const enterProductionFullscreen = async () => {
  const panel = frontlinePanelRef.value
  if (!panel) {
    throw new Error('生产作业填写最大化区域尚未加载。')
  }
  if (typeof panel.requestFullscreen !== 'function') {
    throw new Error('当前浏览器不支持生产作业填写最大化。')
  }
  await panel.requestFullscreen()
  syncPqcFullscreenState()
}

const exitProductionFullscreen = async () => {
  if (!document.fullscreenElement) {
    syncPqcFullscreenState()
    return
  }
  if (typeof document.exitFullscreen !== 'function') {
    throw new Error('当前浏览器不支持退出生产作业填写最大化。')
  }
  await document.exitFullscreen()
  syncPqcFullscreenState()
}

const preloadProductionRuntimeCacheForFullscreen = async () => {
  if (isPqcMode.value) {
    return
  }
  await preloadFrontlineProductionRuntimeCache(
    deviceState,
    switchableProcessOptions.value.filter(isFrontlineProductionProcess)
  )
}

const handleProductionFullscreenToggle = async () => {
  try {
    if (isProductionFullscreen.value) {
      await exitProductionFullscreen()
      return
    }
    await enterProductionFullscreen()
    await preloadProductionRuntimeCacheForFullscreen()
  } catch (error) {
    showFrontlineError(error)
    return
  }
}

interface ProductionInitialProcessIdentity {
  routeId?: number
  routeProcessId?: number
  processId?: number
  actualEmployeeId?: number
}

// 只匹配当前订单可选工序的正式路线版本和工序编号，不能按工序名称猜测。
const productionProcessIdentity = (process: FrontlineDeviceRouteProcessVO) => {
  const order = deviceState.selectedActiveOrder
  if (!order?.routeVersionId || order.activeOrderId !== process.activeOrderId || order.routeId !== process.routeId) return undefined
  return `${order.routeVersionId}:${process.routeId}:${process.routeProcessId}:${process.processId}`
}
const rememberProductionProcess = (process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO) => {
  if (!isFrontlineProductionProcess(process) || !isSameProcess(process, deviceState.selectedProcess) ||
      hasInitialHandoffQuery.value || hasReturnNotification.value) return
  const identity = productionProcessIdentity(process)
  if (identity) rememberPreference('production.process', identity)
}
const findInitialProcess = (
  processes: Array<FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO> = switchableProcessOptions.value,
  requestedIdentity: ProductionInitialProcessIdentity = context
) => {
  if (isPqcMode.value) {
    const qaProcesses = processes.filter(isFrontlinePqcProcess)
    const ruleKey = selectedPqcInspectionRuleKey.value || findFirstPqcInspectionRuleKey(qaProcesses)
    return ruleKey
      ? findFirstPqcProcessForInspectionRule(qaProcesses, ruleKey)
      : undefined
  }
  const productionProcesses = processes.filter(isFrontlineProductionProcess)
  const requestedRouteId = requestedIdentity.routeId
  const requestedRouteProcessId = requestedIdentity.routeProcessId
  const requestedProcessId = requestedIdentity.processId
  if (!requestedRouteProcessId && !requestedProcessId && !hasInitialHandoffQuery.value && !hasReturnNotification.value) {
    const identity = readPreference('production.process')
    const match = identity && productionProcesses.find(process => productionProcessIdentity(process) === identity)
    if (match) return match
  }
  if (requestedRouteId || requestedRouteProcessId || requestedProcessId) {
    const matchedProcess = productionProcesses.find((process) =>
      (!requestedRouteId || process.routeId === requestedRouteId) &&
      (!requestedRouteProcessId || process.routeProcessId === requestedRouteProcessId) &&
      (!requestedProcessId || process.processId === requestedProcessId)
    )
    if (matchedProcess) {
      return matchedProcess
    }
  }
  return productionProcesses[0]
}

const isCurrentLoginEmployee = (employee?: FrontlineEmployeeCandidateVO) => {
  const loginUserId = currentLoginUserId.value
  return Boolean(
    employee &&
    loginUserId &&
    (
      employee.userId === loginUserId ||
      employee.systemUserId === loginUserId
    )
  )
}

const findCurrentLoginEmployee = () => {
  return deviceState.employeeOptions.find((employee) => isCurrentLoginEmployee(employee)) ||
    currentLoginEmployeeCandidate.value
}

const findInitialEmployee = (requireRequestedEmployee = false) => {
  if (isPqcMode.value) {
    return findCurrentLoginEmployee()
  }
  const requestedActualEmployeeId = context.actualEmployeeId
  if (requestedActualEmployeeId) {
    const matchedEmployee = deviceState.employeeOptions.find((employee) =>
      employee.userId === requestedActualEmployeeId ||
      employee.systemUserId === requestedActualEmployeeId ||
      employee.employeeProfileId === requestedActualEmployeeId
    )
    if (matchedEmployee) {
      return matchedEmployee
    }
    return requireRequestedEmployee ? undefined : deviceState.employeeOptions[0]
  }
  return deviceState.employeeOptions[0]
}

let pqcOrderSearchTimer: number | undefined
let pqcOrderSearchVersion = 0
const cancelPqcOrderSearch = () => {
  ++pqcOrderSearchVersion
  window.clearTimeout(pqcOrderSearchTimer)
  pqcOrderSearchTimer = undefined
}
const refreshPqcOrderPicker = async () => {
  cancelPqcOrderSearch()
  const version = pqcOrderSearchVersion
  const epoch = initialHandoffEpoch
  const isCurrent = () => version === pqcOrderSearchVersion && epoch === initialHandoffEpoch &&
    isPqcMode.value && activePicker.value === 'order' && route.path === frontlinePagePath
  if (!isCurrent()) return false
  try {
    const previousOrder = deviceState.selectedActiveOrder
    const activeOrders = await loadFrontlinePqcActiveOrders(deviceState, isCurrent)
    if (previousOrder && !deviceState.selectedActiveOrder && isCurrent()) {
      clearUnavailablePqcActiveOrder(previousOrder, activeOrders)
    }
    return isCurrent()
  } catch (error) {
    if (isCurrent()) showFrontlineError(error)
    return false
  }
}
watch([activeOrderKeyword, activePicker], ([keyword, picker]) => {
  cancelPqcOrderSearch()
  if (isPqcMode.value && picker === 'order' && keyword.trim()) {
    pqcOrderSearchTimer = window.setTimeout(() => void refreshPqcOrderPicker(), 350)
  }
}, { flush: 'sync' })
onDeactivated(cancelPqcOrderSearch)
onBeforeUnmount(cancelPqcOrderSearch)

const handleActiveOrderSearchEnter = async () => {
  const keyword = normalizeActiveOrderKeyword(activeOrderKeyword.value)
  if (!keyword) {
    return
  }
  if (isPqcMode.value && !(await refreshPqcOrderPicker())) return
  const exactMatch = filteredActiveOrderOptions.value.find(
    (order) => normalizeActiveOrderKeyword(order.workOrderCode) === keyword
  )
  const targetOrder = exactMatch || (
    filteredActiveOrderOptions.value.length === 1
      ? filteredActiveOrderOptions.value[0]
      : undefined
  )
  if (targetOrder) {
    await handleSelectActiveOrder(targetOrder)
  }
}

const handleSelectActiveOrder = async (
  activeOrder: FrontlineActiveOrderVO,
  requestedProcessIdentity?: ProductionInitialProcessIdentity,
  requireExactProcessIdentity = false
) => {
  if (isPqcMode.value && activeOrder.activeOrderId !== deviceState.selectedActiveOrder?.activeOrderId && !confirmPqcPageLeave()) return
  if (isPqcMode.value && (payloadLoading.value || pqcSubmitResultUncertain.value)) {
    showFrontlineError('当前PQC提交结果尚未确认，禁止切换订单。')
    return
  }
  if (hasReturnNotification.value) {
    showFrontlineError('退回通知仅允许更正原任务，禁止选择普通填写订单。')
    return
  }
  if (hasInitialHandoffQuery.value && (!initialHandoffTask.value || String(activeOrder.activeOrderId) !== String(initialHandoffTask.value.activeOrderId))) {
    showFrontlineError('交接只允许选择原活跃周期，禁止切换其他订单。')
    return
  }
  if (activeOrder.readBlocked) {
    message.error(activeOrder.readBlockReason || '订单数据异常，暂不可填写')
    return
  }

  const selectionRequestId = ++activeOrderSelectionRequestId
  activeOrderSelectionLoading.value = true
  try {
    if (!isPqcMode.value) {
      processSelectionRequestId += 1
      productionEmployeeSelectionRequestId += 1
      applyActiveOrderToContext(activeOrder)
      context.actualEmployeeId = requestedProcessIdentity?.actualEmployeeId
      employeeTemplateCode.value = undefined
      payloadPreview.value = undefined
      closePicker()
      let processes: FrontlineDeviceRouteProcessVO[]
      try {
        processes = await selectFrontlineProductionActiveOrder(deviceState, activeOrder)
      } catch (error) {
        if (
          selectionRequestId !== activeOrderSelectionRequestId ||
          error instanceof FrontlineProductionStaleActiveOrderSelectionError
        ) {
          return
        }
        showFrontlineError(error)
        return
      }
      if (selectionRequestId !== activeOrderSelectionRequestId) {
        return
      }
      try {
        rememberSelectedProductionActiveOrder(currentLoginUserId.value, activeOrder.activeOrderId)
      } catch (error) {
        showFrontlineError(error)
      }
      const initialProcess = requireExactProcessIdentity && requestedProcessIdentity
        ? processes.find((process) =>
            isFrontlineProductionProcess(process) &&
            process.routeId === requestedProcessIdentity.routeId &&
            process.routeProcessId === requestedProcessIdentity.routeProcessId &&
            process.processId === requestedProcessIdentity.processId
          )
        : findInitialProcess(processes, requestedProcessIdentity)
      if (!initialProcess || !isFrontlineProductionProcess(initialProcess)) {
        const error = new Error(
          '生产订单 ' + (activeOrder.workOrderCode || activeOrder.workOrderId) +
          ' 的正式工艺路线没有可用工序。'
        )
        showFrontlineError(error)
        return
      }
      try {
        await handleSelectProcess(initialProcess, requireExactProcessIdentity)
      } catch (error) {
        showFrontlineError(error)
      }
      return
    }

    clearFrontlineError()
    pqcSubmitResultUncertain.value = false
    pqcSignatureDialogVisible.value = false
    pqcSignaturePassword.value = ''
    selectedPqcInspectionRuleKey.value = undefined
    selectedPqcPatrolRound.value = undefined
    clearPqcExecutionSelection()
    const selectionUserId = currentLoginUserId.value
    applyActiveOrderToContext(activeOrder)
    closePicker()
    let processes: FrontlinePqcProcessVO[]
    try {
      invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, activeOrder.activeOrderId)
      processes = await selectFrontlinePqcActiveOrder(
        deviceState,
        activeOrder,
        selectionUserId
      )
    } catch (error) {
      if (selectionRequestId !== activeOrderSelectionRequestId ||
        error instanceof FrontlinePqcStaleActiveOrderSelectionError) {
        return
      }
      if (clearInactivePqcOrder(error, activeOrder.activeOrderId)) return
      showFrontlineError(error)
      return
    }
    if (selectionRequestId !== activeOrderSelectionRequestId) {
      return
    }
    if (!isPqcSpecificTaskEntry.value) {
      try {
        processes = selectInitialPqcTaskScope(processes)
      } catch (error) {
        deviceState.processOptions = []
        showFrontlineError(error)
        return
      }
    }
    deviceState.processOptions = processes
    employeeTemplateCode.value = undefined
    payloadPreview.value = undefined
    selectedPqcInspectionRuleKey.value = findFirstPqcInspectionRuleKey(processes)
    deviceState.selectedProcess = undefined
    const initialProcess = findInitialProcess(processes)
    if (initialProcess) await handleSelectProcess(initialProcess, false, undefined, true)
    try {
      rememberSelectedPqcActiveOrder(selectionUserId, activeOrder.activeOrderId)
    } catch (error) {
      showFrontlineError(error)
    }
  } finally {
    if (selectionRequestId === activeOrderSelectionRequestId) {
      activeOrderSelectionLoading.value = false
    }
  }
}

// 保留订单、日期和轮次。已签任务使用正式记录，其他任务保留本机草稿。
const applyPqcTaskLocks = (orderId: number, latest: Map<number, FrontlinePqcTaskOptionVO>) => {
  const locked = new Set<number>()
  const processes = new Set(deviceState.processOptions.filter(isFrontlinePqcProcess))
  if (isFrontlinePqcProcess(deviceState.selectedProcess)) processes.add(deviceState.selectedProcess)
  for (const process of processes) {
    if (process.activeOrderId !== orderId) continue
    let changed = false
    const tasks = process.pqcTaskOptions.map(task => {
      if (task.taskStatus !== 'PENDING') return task
      const fresh = latest.get(task.pqcTaskId)
      // 同单签名会推进数量来源。只在数量未变且尚未填写时更新，已填写的任务须由检验员重新核对。
      if (fresh?.taskStatus === 'PENDING' && !task.returnedSubmission && !fresh.returnedSubmission &&
          fresh.quantitySourceEventId != null && fresh.quantitySourceEventId !== task.quantitySourceEventId &&
          !pqcActionInProgress.value && !pqcSignatureDialogVisible.value && !pqcTouchedTaskIds.has(task.pqcTaskId) &&
          fresh.businessDate === task.businessDate && fresh.dailyProductionQuantity === task.dailyProductionQuantity &&
          fresh.productionEvidence === task.productionEvidence &&
          fresh.inspectionTotal === task.inspectionTotal && fresh.plannedInspectionQuantity === task.plannedInspectionQuantity) {
        task.quantitySourceEventId = fresh.quantitySourceEventId
      }
      if (!fresh || (fresh.taskStatus !== 'SUBMITTED' && fresh.taskStatus !== 'CONFIRMED')) return task
      changed = true
      locked.add(task.pqcTaskId)
      return fresh
    })
    if (changed) Object.assign(process, withPqcTaskOptions(process, tasks))
  }
  if (!locked.size) return locked
  const detailId = activePqcResultDetail.value?.taskOption?.pqcTaskId
  if (detailId && locked.has(detailId)) closePqcInspectionRowResultDetail()
  clearPqcLocalTaskData([...locked])
  if (pqcSignatureDialogVisible.value || pqcBatchSelectedTaskIds.value.some(id => locked.has(id))) {
    invalidatePqcSubmitContext()
  }
  pqcRowSignatureTaskId.value = undefined
  showFrontlineError('已有检验任务完成签名，已显示原检验结果和签名。请核对剩余待检项目。')
  return locked
}

const refreshPqcTaskLocks = async (stillCurrent: () => boolean) => {
  const orderId = deviceState.selectedActiveOrder?.activeOrderId
  const userId = currentLoginUserId.value
  if (!orderId || !userId) throw new Error('无法核对检验任务，请重新选择订单并确认检验员。')
  const version = ++pqcLockReadVersion
  const selection = activeOrderSelectionRequestId
  const sessionKey = approvalInvalidation.syncSession().key
  const current = () => version === pqcLockReadVersion && selection === activeOrderSelectionRequestId &&
    route.path === frontlinePagePath && approvalInvalidation.isCurrent(sessionKey) &&
    deviceState.selectedActiveOrder?.activeOrderId === orderId && currentLoginUserId.value === userId &&
    stillCurrent()
  let processes: FrontlinePqcProcessVO[]
  try {
    processes = await ProFeedbackApi.getPqcProcesses(orderId, userId)
  } catch (error) {
    if (!current()) return
    if (clearInactivePqcOrder(error, orderId)) return
    throw new Error('无法核对最新检验记录，请重试。' + resolveErrorMessage(error))
  }
  if (!current()) return
  const latest = new Map<number, FrontlinePqcTaskOptionVO>()
  for (const process of processes) {
    if (process.activeOrderId !== orderId) throw new Error('检验工序与当前订单不一致，请重新加载订单。')
    for (const task of process.pqcTaskOptions) {
      if (latest.has(task.pqcTaskId)) throw new Error('检验任务编号重复，请联系组长核对。')
      latest.set(task.pqcTaskId, task)
    }
  }
  const locked = applyPqcTaskLocks(orderId, latest)
  return { latest, locked, processes }
}

const checkPqcProcessSelection = async (process: FrontlinePqcProcessVO, selection: number) => {
  pqcCheckingProcess.value = selection
  try {
    const result = await refreshPqcTaskLocks(() => selection === processSelectionRequestId)
    if (!result) return
    const current = allSwitchablePqcProcessOptions.value.find(candidate =>
      candidate.activeOrderId === process.activeOrderId && isSameProcess(process, candidate))
    if (!current || current.pqcTaskOptions.some(task => task.taskStatus === 'PENDING' &&
        result.latest.get(task.pqcTaskId)?.taskStatus !== 'PENDING')) {
      throw new Error('工序检验任务已变化，请重新加载订单。')
    }
    return current
  } catch (error) {
    showFrontlineError(error)
  } finally {
    if (pqcCheckingProcess.value === selection) pqcCheckingProcess.value = undefined
  }
}

const handleSelectProcess = async (
  process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO,
  requireRequestedEmployee = false,
  targetPqcRow?: PqcRouteInspectionRow,
  tasksJustLoaded = false
) => {
  if (isPqcMode.value && !confirmPqcPieceContextSwitch()) return
  const shouldClosePickerImmediately = true
  const selectionRequestId = ++processSelectionRequestId
  if (isPqcMode.value && !isFrontlinePqcProcess(process)) {
    showFrontlineError('PQC只能选择QA规程工序。')
    return
  }
  if (isPqcMode.value && !tasksJustLoaded && isFrontlinePqcProcess(process)) {
    const checked = await checkPqcProcessSelection(process, selectionRequestId)
    if (!checked || selectionRequestId !== processSelectionRequestId) return
    process = checked
  }
  if (targetPqcRow?.taskOption && targetPqcRow.ruleKey !== 'FINAL' &&
    targetPqcRow.taskOption.businessDate !== selectedPqcBusinessDate.value) {
    persistCurrentPqcTaskDraft()
    selectedPqcBusinessDate.value = targetPqcRow.taskOption.businessDate
    setPqcDailyProcessSelectionFromTasks(targetPqcRow.taskOption.businessDate)
  }
  const selectedRuleKey = targetPqcRow?.ruleKey ?? selectedPqcInspectionRuleKey.value
  if (
    isPqcMode.value &&
    isFrontlinePqcProcess(process) &&
    selectedRuleKey &&
    !hasBrowsablePqcTaskForRule(process, selectedRuleKey)
  ) {
    showFrontlineError(`当前工序没有可执行的${PQC_INSPECTION_RULE_LABELS[selectedRuleKey]}任务。`)
    return
  }
  if (!isPqcMode.value && !isFrontlineProductionProcess(process)) {
    showFrontlineError('生产填写只能选择MES工艺路线工序。')
    return
  }
  const selectedProcess = process
  const selectedOrder = deviceState.selectedActiveOrder
  if (shouldClosePickerImmediately) {
    closePicker()
  }

  const isCurrentProcessSelection = () => selectionRequestId === processSelectionRequestId &&
    deviceState.selectedActiveOrder === selectedOrder && toRaw(deviceState.selectedProcess) === toRaw(selectedProcess)
  try {
    if (isFrontlinePqcProcess(selectedProcess)) {
      persistCurrentPqcTaskDraft()
      clearPqcExecutionSelection(true)
      await selectFrontlinePqcProcess(deviceState, selectedProcess)
    } else {
      await selectFrontlineProcess(deviceState, selectedProcess)
    }
  } catch (error) {
    if (selectionRequestId === processSelectionRequestId &&
      deviceState.selectedActiveOrder === selectedOrder) throw error
    return
  }
  if (!isCurrentProcessSelection()) return
  applyProcessToContext(selectedProcess)
  if (
    isFrontlineProductionProcess(selectedProcess) &&
    deviceState.selectedActiveOrder?.routeId !== undefined &&
    deviceState.selectedActiveOrder.routeId !== selectedProcess.routeId
  ) {
    deviceState.selectedActiveOrder = undefined
    context.workOrderId = undefined
  }
  if (isPqcMode.value) {
    if (isFrontlinePqcProcess(selectedProcess)) {
      if (targetPqcRow) applyPqcInspectionRowContext(targetPqcRow)
      for (const option of getBrowsablePqcTaskOptions(selectedProcess)) {
        if (option.returnedSubmission) hydrateReturnedPqcTask(option)
      }
    }
    applyPqcTaskSnapshotToDraft(selectedProcess)
  }
  employeeTemplateCode.value = undefined
  payloadPreview.value = undefined
  pqcSubmitResultUncertain.value = false
  const initialEmployee = findInitialEmployee(requireRequestedEmployee)
  if (initialEmployee) {
    await handleSelectEmployee(initialEmployee)
  } else if (requireRequestedEmployee) {
    showFrontlineError('原报工员工当前未出现在可选员工中，无法准确还原退回报工。')
  } else if (isPqcMode.value) {
    showFrontlineError('当前登录账号未返回PQC人员候选，无法进入PQC填写。')
    return
  }
}

const handlePickerProcessClick = async (
  process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
) => {
  try {
    await handleSelectProcess(process)
    rememberProductionProcess(process)
  } catch (error) {
    showFrontlineError(error)
  }
}

const handleNavigateProductionProcess = async (direction: -1 | 1) => {
  const targetProcess = direction < 0
    ? previousProductionProcess.value
    : nextProductionProcess.value
  if (!targetProcess || isProductionProcessNavigationBlocked.value) {
    return
  }
  try {
    await handleSelectProcess(targetProcess)
    rememberProductionProcess(targetProcess)
  } catch (error) {
    showFrontlineError(error)
  }
}

const handleNavigatePqcProcess = async (direction: -1 | 1) => {
  const targetProcess = direction < 0
    ? previousPqcProcess.value
    : nextPqcProcess.value
  if (!targetProcess || isPqcProcessNavigationBlocked.value) {
    return
  }
  await handleSelectProcess(targetProcess)
}

const handleSelectEmployee = async (employee: FrontlineEmployeeCandidateVO) => {
  if (isPqcMode.value && !confirmPqcPieceContextSwitch()) return
  if (isPqcMode.value && !isCurrentLoginEmployee(employee)) {
    showFrontlineError('过程检验员工必须使用当前登录账号。')
    return
  }
  if (isPqcMode.value && pqcSelectedTaskReadonly.value) {
    deviceState.selectedEmployee = employee
    return
  }
  const shouldClosePickerImmediately = !isPqcMode.value
  const selectionRequestId = shouldClosePickerImmediately
    ? ++productionEmployeeSelectionRequestId
    : 0
  if (shouldClosePickerImmediately) {
    closePicker()
  }
  const selectedOrder = deviceState.selectedActiveOrder
  const selectedProcess = deviceState.selectedProcess
  let employeeRequestToken = deviceState.employeeSwitchRequestToken
  const isCurrentEmployeeSelection = () => deviceState.selectedActiveOrder === selectedOrder &&
    deviceState.selectedProcess === selectedProcess && deviceState.employeeSwitchRequestToken === employeeRequestToken
  let result: FrontlineEmployeeSwitchResult
  try {
    const pendingSelection = isPqcMode.value
      ? switchFrontlinePqcActualEmployee(deviceState, activePqcTaskOption.value, employee.userId)
      : switchFrontlineActualEmployee(deviceState, employee.userId, employee.systemUserId ? 'SYSTEM_USER' : 'MES_EMPLOYEE_PROFILE')
    employeeRequestToken = deviceState.employeeSwitchRequestToken
    result = await pendingSelection
  } catch (error) {
    if (!isCurrentEmployeeSelection()) return
    if (!isPqcMode.value && showingProductionReturn.value) {
      message.error(resolveErrorMessage(error))
    } else {
      showFrontlineError(error)
    }
    return
  }
  if (!isCurrentEmployeeSelection()) return
  if (shouldClosePickerImmediately && selectionRequestId !== productionEmployeeSelectionRequestId) {
    return
  }
  if (isPqcMode.value && !deviceState.selectedEmployee && isCurrentLoginEmployee(employee)) {
    deviceState.selectedEmployee = employee
  }
  context.actualEmployeeId = result.actualEmployeeId
  const templateCode = resolveTemplateCode(result.template?.templateNo, result.template?.templateType)
  employeeTemplateCode.value = templateCode
  payloadPreview.value = undefined
  if (!shouldClosePickerImmediately) {
    closePicker()
  }
}

watch(currentLoginUserId, async () => {
  if (!isPqcMode.value || deviceState.selectedEmployee || !activePqcTaskOption.value) {
    return
  }
  if (!isFrontlinePqcProcess(deviceState.selectedProcess)) {
    return
  }
  const employee = findCurrentLoginEmployee()
  if (!employee) {
    return
  }
  await handleSelectEmployee(employee)
})

const assertProductionSubmissionReady = (): ProFrontlineFeedbackMaterialReqVO[] => {
  const materialDetails = buildProductionMaterialDetailsPayload()
  if (configuredProductionMaterials.value.length === 0) {
    if (submittedProductionQuantity.value === undefined || !Number.isFinite(submittedProductionQuantity.value) || submittedProductionQuantity.value <= 0) {
      throw new ProductionQuantityInputError('请填写本次报工生产数量，且必须大于 0')
    }
    assertProductionWholeQuantity(submittedProductionQuantity.value, '本次报工生产数量')
  } else {
    resolveProductionProgressQuantity(materialDetails)
    if (reportAnyOutput.value && materialDetails.filter(detail => detail.outputQuantity > 0).length !== 1) {
      throw new ProductionQuantityInputError('请填写一种物料的产出数量，其他物料留空或填 0')
    }
  }
  const meteringValidityByDevice = new Map<string, boolean>()
  for (const material of materialDetails) {
    for (const device of material.selectedDevices || []) {
      const validity = device.inMeteringValidityPeriod !== false
      const existing = meteringValidityByDevice.get(String(device.deviceId))
      if (existing !== undefined && existing !== validity) {
        throw new Error('同一设备在不同物料中的计量状态不一致，请核对各物料的设备计量状态。')
      }
      meteringValidityByDevice.set(String(device.deviceId), validity)
    }
  }
  const missingParameters = findMissingProductionDeviceParameters(materialDetails)
  if (missingParameters.length) {
    throw new Error(`请填写设备参数：${missingParameters.join('、')}`)
  }
  return materialDetails
}

const resolveProductionProgressQuantity = (
  materialDetails: { materialId: number | string; outputQuantity: number }[],
  materials: { materialId: number | string; materialName: string; quantityFactor?: number | null }[] = configuredProductionMaterials.value
) => {
  if (materials.length === 0) return submittedProductionQuantity.value!
  let maximum = 0
  for (const material of materials) {
    const detail = materialDetails.find(detail => detail.materialId === material.materialId)
    if (!detail) throw new Error(`缺少输出物料明细：${material.materialName}`)
    assertProductionWholeQuantity(detail.outputQuantity, `${material.materialName}完成数量`, true)
    const factor = material.quantityFactor
    if (factor === undefined || factor === null || !Number.isFinite(factor) || factor <= 0) {
      throw new Error(`${material.materialName}的输出物料系数必须大于 0，请检查工序配置`)
    }
    const [mantissa, exponentText] = String(factor).toLowerCase().split('e')
    const exponent = Number(exponentText ?? 0)
    const [whole, decimal = ''] = mantissa.split('.')
    let factorNumerator = BigInt(`${whole}${decimal}`)
    const factorScale = decimal.length - exponent
    if (factorScale < 0) {
      factorNumerator *= 10n ** BigInt(-factorScale)
    }
    const factorDenominator = factorScale > 0 ? 10n ** BigInt(factorScale) : 1n
    const materialProgress = BigInt(detail.outputQuantity) * factorDenominator / factorNumerator
    if (materialProgress > BigInt(Number.MAX_SAFE_INTEGER)) {
      throw new Error('计算后的工序数量超出可用范围')
    }
    maximum = Math.max(maximum, Number(materialProgress))
  }
  if (!Number.isSafeInteger(maximum)) throw new Error('计算后的工序数量超出可用范围')
  return maximum
}

// 退回只能按原明细折算，不能读普通填报草稿的手填数量。
const resolveReturnedMaterialProgress: ReturnedMaterialProgress = (details, factors, returnedLossOnly) => {
  if (!details.length || !factors || Object.keys(factors).length !== details.length ||
      new Set(details.map(item => String(item.materialId))).size !== details.length ||
      details.some(item => !Object.hasOwn(factors, item.materialId))) {
    return { error: '输出物料与原报工配置不一致，请重新打开该工序。' }
  }
  const materials = details.map(({ materialId }) => ({
    materialId, materialName: `物料 ${materialId}`, quantityFactor: factors[materialId]
  }))
  try {
    const quantity = resolveProductionProgressQuantity(details, materials)
    if (returnedLossOnly && details.every(item => item.outputQuantity === 0)) return { quantity: 0 }
    return quantity > 0 ? { quantity } : { error: '折算工序进度必须大于 0，请核对产出数量。' }
  } catch (error) {
    return { error: resolveErrorMessage(error) }
  }
}

const tryResolveProductionProgressQuantity = (
  materialDetails: Pick<ProFrontlineFeedbackMaterialReqVO, 'materialId' | 'materialName' | 'outputQuantity'>[]
) => {
  if (configuredProductionMaterials.value.length === 0) return submittedProductionQuantity.value
  for (const material of configuredProductionMaterials.value) {
    const detail = materialDetails.find(item => item.materialId === material.materialId)
    if (!detail || detail.outputQuantity === undefined || !Number.isSafeInteger(detail.outputQuantity) || detail.outputQuantity < 0) {
      return undefined
    }
    if (material.quantityFactor == null || !Number.isFinite(material.quantityFactor) || material.quantityFactor <= 0) {
      return undefined
    }
  }
  return resolveProductionProgressQuantity(materialDetails)
}

const showProductionConvertedQuantity = computed(() => {
  const materials = configuredProductionMaterials.value
  return materials.length > 1 || (materials.length === 1 && materials[0].quantityFactor !== 1)
})

const displayedProductionProgressQuantity = computed(() => {
  const details = configuredProductionMaterials.value.map(material => ({
    materialId: material.materialId,
    materialName: material.materialName,
    outputQuantity: productionMaterialOutputQuantity(productionMaterialDrafts[material.key])
  }))
  return tryResolveProductionProgressQuantity(details)
})

const resolveProductionLossQuantity = (materialDetails: ProFrontlineFeedbackMaterialReqVO[]) =>
  materialDetails.length > 0
    ? materialDetails.reduce((total, material) => total + material.lossQuantity, 0)
    : productionScrapQuantity.value

const buildProductionFormalSubmitConfirmation = (materialDetails: ProFrontlineFeedbackMaterialReqVO[]) => {
  // 签前展示和签后报工共用本次的数量快照，不再从当前物料页或草稿重读损耗。
  const quantities = {
    outputQuantity: resolveProductionProgressQuantity(materialDetails),
    lossQuantity: resolveProductionLossQuantity(materialDetails),
    lossDetails: buildProductionLossDetailsForSubmitScope(materialDetails)
  }
  const outputs = materialDetails.filter(material => material.outputQuantity > 0)
  const internal = internalReporting.value
  const outputText = outputs.length > 1
    ? outputs.map(material => internal
        ? `报工数量：${material.outputQuantity} 支 · ${material.materialName}`
        : `${material.materialName} ${material.outputQuantity}支`).join('\n')
    : internal
      ? `报工数量：${outputs.length === 1 ? outputs[0].outputQuantity : quantities.outputQuantity} 支`
      : `完成数量：${outputs.length === 1 ? outputs[0].outputQuantity : quantities.outputQuantity}支`
  const lossText = materialDetails.length
    ? materialDetails.filter(material => material.lossQuantity > 0)
        .map(material => internal
          ? `成品损耗：${material.lossQuantity} 支 · ${[material.materialName, material.materialCode].filter(Boolean).join(' / ')}`
          : `${[material.materialName, material.materialCode].filter(Boolean).join(' / ')} 损耗 ${material.lossQuantity}支`)
        .join('\n')
    : quantities.lossDetails.map(item =>
        [internal ? `成品损耗：${item.quantity} 支` : `成品损耗 ${item.quantity}支`, item.reasonName].filter(Boolean).join(' · ')
      ).join('\n')
  const inputLosses = captureInputLosses(inputLossRows.value)
  const inputReasons = inputLosses.length ? configuredDefectReasons.value.filter(reason =>
    inputLossReasonIds.value.includes(String(reason.reasonId))) : []
  if (inputLosses.length && (!inputReasons.length || inputReasons.length !== inputLossReasonIds.value.length)) {
    throw new Error('请重新选择本次配件损耗原因')
  }
  const inputText = inputLossRows.value.map(row => internal
    ? `配件损耗：${row.quantity} ${row.unitName} · ${row.materialName} / ${row.materialCode}`
    : `配件损耗 ${row.materialName} / ${row.materialCode} · ${row.quantity}${row.unitName}`
  ).join('\n')
  const reasonText = inputReasons.length
    ? (internal ? '配件损耗原因：' : '本次配件损耗原因：') + inputReasons.map(r => r.label).join('、') : ''
  const sequence = internal ? internalProcessSequence.value : undefined
  const names = internal ? internalProcessNames.value : undefined
  if (names && (!sequence || !names[sequence - 1])) {
    throw new Error(names.length ? '请选择内部工序' : '未配置内部计件工序')
  }
  const stepText = names && sequence ? `内部工序：${sequence}. ${names[sequence - 1]}` : ''
  const text = [stepText, outputText, lossText, inputText, reasonText].filter(Boolean).join('\n')
  return {
    text,
    internalProcessSequence: sequence,
    inputLosses,
    inputLossReasonIds: inputReasons.map(r => String(r.reasonId)),
    quantities,
    materialDetails,
    recordbookFields: { ...draft.fieldValues },
    defects: { ...productionDefectDraft }
  }
}

const clearProductionFormalSubmitConfirmation = () => {
  productionFormalSubmitConfirmationText.value = ''
  submitConfirmationOpen.value = false
  productionFormalSubmitConfirmationResolver = undefined
}

const resolveProductionFormalSubmitConfirmation = (confirmed: boolean) => {
  const resolver = productionFormalSubmitConfirmationResolver
  if (!resolver) {
    return
  }
  if (!confirmed) {
    productionSignaturePassword.value = ''
  }
  // The input is unmounted when the confirmation closes.
  const fields = confirmed ? productionFields.capture() : false
  clearProductionFormalSubmitConfirmation()
  resolver(fields)
}

const requestProductionFormalSubmitConfirmation = (confirmationText: string): Promise<SignatureFields | false> => {
  if (productionFormalSubmitConfirmationResolver) {
    throw new Error('生产提交确认窗口已打开，请先完成当前确认')
  }
  productionSignaturePassword.value = ''
  productionFormalSubmitConfirmationText.value = confirmationText
  submitConfirmationOpen.value = true
  return new Promise((resolve) => {
    productionFormalSubmitConfirmationResolver = resolve
  })
}

const cancelProductionFormalSubmitConfirmation = () => {
  resolveProductionFormalSubmitConfirmation(false)
}

const confirmProductionFormalSubmitConfirmation = () => {
  if (payloadLoading.value) {
    return
  }
  if (!productionSignaturePassword.value.trim()) {
    showFrontlineError('请输入所选员工的电子签名凭据。')
    return
  }
  try { confirmedPickLots() } catch (error) {
    showFrontlineError(error instanceof Error ? error.message : String(error))
    return
  }
  resolveProductionFormalSubmitConfirmation(true)
}

const openProductionSubmitSuccessDialog = () => {
  const materialDetails = buildProductionMaterialDetailsPayload()
  const materialSummary = materialDetails.map(item => `${item.materialName} ${displayDecimal(item.outputQuantity)}支`).join('、')
  productionSubmitSuccessText.value = `${selectedEmployeeLabel.value} · ${selectedProcessLabel.value} · 报工生产数量 ${displayDecimal(resolveProductionProgressQuantity(materialDetails))}支${materialSummary ? ` · 输出物料 ${materialSummary}` : ''}`
  productionSubmitSuccessOpen.value = true
}

const closeProductionSubmitSuccessDialog = () => {
  productionSubmitSuccessOpen.value = false
}

const selectNextProductionOrder = async (orders: FrontlineActiveOrderVO[]) => {
  quantityDraftId.value = undefined
  quantityDraftMessage.value = ''
  const next = orders.find(order => !order.readBlocked)
  if (next) {
    await handleSelectActiveOrder(next)
  } else {
    applyActiveOrderToContext(undefined)
    employeeTemplateCode.value = undefined
  }
}

// 工序缺失不等于订单已放行。只有实时订单池确认原周期已退出，才允许自动换单。
const refreshProductionOrderPool = async (
  isCurrent: () => boolean,
  missing?: { order: FrontlineActiveOrderVO; error: unknown }
) => {
  if (missing && (hasInitialHandoffQuery.value || hasReturnNotification.value || isPqcMode.value)) throw missing.error
  const orders = await ProFeedbackApi.getFrontlineProductionActiveOrders()
  if (!isCurrent() || activePicker.value === 'order') return
  if (missing) {
    if (orders.some(order => isSameFrontlineActiveOrder(order, missing.order))) throw missing.error
    const key = productionSubmitContextKey()
    const receipt = productionSubmitReceipts.get(key)
    if (receipt) {
      receipt.finish()
      productionSubmitReceipts.reconcile(key)
      productionSubmitReceiptRevision.value++
    }
    console.info('生产作业：原订单已退出活跃订单池，重新选单', { activeOrderId: missing.order.activeOrderId })
  }
  applyFrontlineProductionActiveOrders(deviceState, orders)
  deviceState.loadingProcesses = false
  await selectNextProductionOrder(orders)
}

const refreshProductionSelectedProcessSubmittedQuantity = async (
  isCurrent: () => boolean = () => true,
  mode: 'submit' | 'sync' = 'submit'
) => {
  if (!isCurrent()) return false
  const selectedActiveOrder = deviceState.selectedActiveOrder
  const selectedProcess = deviceState.selectedProcess
  if (!selectedActiveOrder || !isFrontlineProductionProcess(selectedProcess)) {
    throw new Error('当前工序身份丢失，无法刷新已提交数量。请刷新页面后核对。')
  }
  if (mode === 'submit') {
    deviceState.loadingProcesses = true
    deviceState.lastError = undefined
  }
  try {
    let processes: FrontlineDeviceRouteProcessVO[]
    try {
      processes = await ProFeedbackApi.getFrontlineProductionActiveOrderProcesses(
        selectedActiveOrder.activeOrderId,
        { isRequestContextCurrent: isCurrent }
      )
    } catch (error) {
      // PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS；网络、权限和快照异常仍按原错误处理。
      if (!isCurrent()) return false
      if ((error as { code?: number })?.code !== 1_040_760_306) throw error
      await refreshProductionOrderPool(isCurrent, { order: selectedActiveOrder, error })
      return false
    }
    if (!isCurrent()) return false
    if (processes.some((process) => process.activeOrderId !== selectedActiveOrder.activeOrderId)) {
      throw new Error('生产订单刷新返回了不属于当前活跃订单的工序。')
    }
    const index = processes.findIndex(process => isSameProcess(process, selectedProcess))
    if (index < 0) {
      await refreshProductionOrderPool(isCurrent, {
        order: selectedActiveOrder, error: new Error('刷新结果中找不到当前工序。')
      })
      return false
    }
    const refreshedProcess = processes[index]
    if (mode === 'sync') {
      // 原位更新数量，不重新选工序，避免触发整改监听或重建员工的填报草稿。
      selectedProcess.submittedQuantity = refreshedProcess.submittedQuantity
      selectedProcess.targetQuantity = refreshedProcess.targetQuantity
      selectedProcess.lastSubmittedQuantity = refreshedProcess.lastSubmittedQuantity
      selectedProcess.outputSubmittedQuantities = refreshedProcess.outputSubmittedQuantities
      selectedProcess.lastOutputQuantities = refreshedProcess.lastOutputQuantities
      selectedProcess.reportAnyOutput = refreshedProcess.reportAnyOutput
      selectedProcess.totalLossQuantity = refreshedProcess.totalLossQuantity
      processes[index] = selectedProcess
    } else {
      deviceState.selectedProcess = refreshedProcess
    }
    deviceState.productionProcessOptions = processes
    deviceState.processOptions = processes
    return true
  } catch (error) {
    if (!isCurrent()) return false
    if (mode === 'sync') throw error
    const messageText = `报工已成功，但当前工序已提交数量刷新失败：${resolveErrorMessage(error)}。请刷新页面或联系组长核对后再操作。`
    deviceState.lastError = messageText
    throw new Error(messageText)
  } finally {
    if (mode === 'submit' && isCurrent()) deviceState.loadingProcesses = false
  }
}

const retryProductionSubmitRead = async () => {
  if (payloadLoading.value || !productionSubmitReadPending.value) return
  const key = productionSubmitContextKey()
  const receipt = productionSubmitReceipts.get(key)!
  const isCurrent = productionSubmitGuard.capture()
  productionActionInProgress.value = true
  payloadLoading.value = true
  try {
    if (!(await refreshProductionSelectedProcessSubmittedQuantity(isCurrent)) || !isCurrent()) return
    receipt.finish()
    productionSubmitReceipts.reconcile(key)
    productionSubmitReceiptRevision.value++
  } catch (error) {
    if (isCurrent()) showFrontlineError(`生产提交已成功，结果读取失败：${resolveErrorMessage(error)}`)
  } finally { if (isCurrent()) { payloadLoading.value = false; productionActionInProgress.value = false } }
}

const requireProductionReceipt = (result: ProFrontlineFeedbackSubmitRespVO | null) => {
  if (result?.submissionStatus !== 'SUBMITTED' || !result.processPoolEventId) {
    throw Object.assign(new Error('尚未查到有效报工回执'), { code: 'INVALID_RECEIPT' })
  }
  return result
}

const checkProductionReceipt = async () => {
  if (payloadLoading.value) return
  const current = productionSubmitGuard.capture()
  const key = productionSubmitContextKey()
  productionActionInProgress.value = true
  payloadLoading.value = true
  let confirmed = false
  try {
    const slot = productionReceiptKey()
    const raw = localStorage.getItem(slot)
    if (!raw) throw new Error('本机核对记录不存在，请刷新并核对已提交明细。')
    const query = receiptQuery(JSON.parse(raw))
    const context = query.processPoolContext
    if (context.activeOrderId !== deviceState.selectedActiveOrder?.activeOrderId ||
        !isFrontlineProductionProcess(deviceState.selectedProcess) ||
        context.routeProcessId !== deviceState.selectedProcess.routeProcessId ||
        context.processId !== deviceState.selectedProcess.processId ||
        query.actualEmployeeId !== deviceState.selectedEmployee?.userId) {
      throw new Error('原报工与当前人员、订单或工序不一致。')
    }
    const event = approvalInvalidation.captureHandoffSourceSuccess('ACTIVE_ORDER', context.activeOrderId)
    const result = requireProductionReceipt(await ProFeedbackApi.getFrontlineSubmitReceipt(query, current))
    if (!current()) return
    confirmed = true
    finishProductionWrite(localStorage, slot, query.processPoolSubmissionIdempotencyKey)
    approvalInvalidation.publishEdhrSuccess(event)
    const finish = () => {
      resetProductionSubmissionDraft()
      quantityDraftId.value = undefined
      quantityDraftMessage.value = ''
      clearFrontlineError()
      showParameterAuditWarning(result)
    }
    productionSubmitReceipts.complete(key, { finish })
    productionSubmitReceiptRevision.value++
    if (result.quantityWarningMessage) showSubmittedWarning(result.quantityWarningMessage)
    openProductionSubmitSuccessDialog()
    if (!(await refreshProductionSelectedProcessSubmittedQuantity(current)) || !current()) return
    finish()
    productionSubmitReceipts.reconcile(key)
  } catch (error) {
    if (current()) showFrontlineError((confirmed ? '原报工已成功，回执同步异常：' :
      '原报工仍待核实，请稍后核对或联系组长，勿重复提交：') + resolveErrorMessage(error))
  } finally {
    productionSubmitReceiptRevision.value++
    if (current()) { productionActionInProgress.value = false; payloadLoading.value = false }
  }
}

const handleProductionFormalSubmit = async () => {
  if (hasReturnNotification.value) {
    showFrontlineError('退回通知仅允许更正原任务，禁止普通生产提交。')
    return
  }
  if (showingProductionReturn.value || returnReadPending.value || productionProcessLoading.value) return
  if (
    payloadLoading.value ||
    productionSubmitReadPending.value ||
    productionReceiptUncertain.value || productionSubmitReceipts.isWriting(productionSubmitContextKey()) ||
    submitConfirmationOpen.value ||
    productionSubmitSuccessOpen.value
  ) {
    return
  }
  productionActionInProgress.value = true
  let writeSucceeded = false
  let writeStarted = false
  const key = productionSubmitContextKey()
  const isCurrent = productionSubmitGuard.capture()
  try {
    const materialDetails = assertProductionSubmissionReady()
    Object.assign(draft.fieldValues, buildProductionFieldValues(materialDetails))
    assertFormalPayloadContext()
    const templatePayload = buildFrontlineTemplatePayload(context, draft.fieldValues)
    const pending = buildProductionFormalSubmitConfirmation(materialDetails)
    const signatureFields = await requestProductionFormalSubmitConfirmation(pending.text)
    if (!signatureFields || !isCurrent()) {
      return
    }
    assertFormalPayloadContext()
    const formalPayload = (() => {
      try {
        return buildFrontlineFormalSubmitPayload(templatePayload, pending)
      } finally {
        productionSignaturePassword.value = ''
      }
    })()
    formalPayload.quantityDraftId = quantityDraftId.value

    if (!productionSubmitReceipts.begin(key)) return
    writeStarted = true
    productionSubmitReceiptRevision.value++
    payloadLoading.value = true
    const approvalEvent = approvalInvalidation.captureHandoffSourceSuccess('ACTIVE_ORDER', formalPayload.processPoolContext.activeOrderId)
    const slot = productionReceiptKey()
    const query = receiptQuery(formalPayload)
    beginProductionWrite(localStorage, slot, query)
    let submitResult: ProFrontlineFeedbackSubmitRespVO
    try {
      const result = await ProFeedbackApi.frontlineSubmit(formalPayload, { signatureFields, isRequestContextCurrent: isCurrent, isSuccessReceiptContextCurrent: () => approvalInvalidation.isCurrent(approvalEvent.session.key) })
      if (result?.submissionStatus === 'QUANTITY_BLOCKED') throw new Error(result.quantityBlockMessage || '数量校验未通过，未形成报工。')
      submitResult = requireProductionReceipt(result)
    } catch (error) {
      if (!isUncertainWrite(error)) {
        finishProductionWrite(localStorage, slot, query.processPoolSubmissionIdempotencyKey)
        throw error
      }
      if (!isCurrent()) return
      try {
        submitResult = requireProductionReceipt(await ProFeedbackApi.getFrontlineSubmitReceipt(query, isCurrent))
      } catch (readError) {
        throw new Error(productionReceiptErrorMessage(error, readError))
      }
    }
    writeSucceeded = true
    finishProductionWrite(localStorage, slot, query.processPoolSubmissionIdempotencyKey)
    if (isCurrent() && submitResult.quantityWarningMessage) {
      showSubmittedWarning(submitResult.quantityWarningMessage)
    }
    // 只在正式提交成功后保存；刷新工序可能重建草稿，必须先记住本次设备与参数。
    if (isCurrent()) {
      try { rememberProductionMaterialDeviceDrafts(materialDetails) }
      catch (memoryError) { showSubmittedWarning(`报工已成功，但默认设备和参数记忆保存失败：${resolveErrorMessage(memoryError)}`) }
    }
    approvalInvalidation.publishEdhrSuccess(approvalEvent)
    const finish = () => {
      resetProductionSubmissionDraft()
      quantityDraftId.value = undefined
      quantityDraftMessage.value = ''
      showParameterAuditWarning(submitResult)
      clearFrontlineError()
    }
    productionSubmitReceipts.complete(key, { finish })
    productionSubmitReceiptRevision.value++
    if (!isCurrent()) return
    // 正式回执已确认写入；后续数量读取不能阻塞成功提示，也不能允许重复报工。
    openProductionSubmitSuccessDialog()
    if (!(await refreshProductionSelectedProcessSubmittedQuantity(isCurrent)) || !isCurrent()) return
    finish()
    productionSubmitReceipts.reconcile(key)
    productionSubmitReceiptRevision.value++
  } catch (error) {
    if (isCurrent()) showFrontlineError(writeSucceeded ? `生产提交已成功，但结果或列表刷新失败：${resolveErrorMessage(error)}` : error)
  } finally {
    if (writeStarted) productionSubmitReceipts.settle(key)
    productionSubmitReceiptRevision.value++
    if (isCurrent()) { payloadLoading.value = false; productionActionInProgress.value = false }
  }
}

const requirePqcScrapQuantity = (quantity: number | undefined, inspectionQuantity: number) => {
  if (quantity === undefined || !Number.isSafeInteger(quantity) || quantity < 0) {
    throw new Error('损耗数量须为大于或等于零的整数。')
  }
  if (quantity > inspectionQuantity) {
    throw new Error('损耗数量不能大于检验数量。')
  }
  return quantity
}

const assertPqcSignatureAndQuantityReady = (
  requirePassword = false,
  taskOption: PqcTaskOptionSnapshot | undefined = activePqcTaskOption.value
) => {
  const inspectionQuantity = taskOption ? getPqcInspectionQuantityForTask(taskOption) : pqcInspectionQuantity.value
  const scrapQuantity = taskOption ? getPqcTaskDraft(taskOption).scrapQuantity : pqcDraft.scrapQuantity
  if (inspectionQuantity <= 0) {
    throw new Error('PQC检验数量必须大于0。')
  }
  requirePqcScrapQuantity(scrapQuantity, inspectionQuantity)
  if (requirePassword && !pqcSignaturePassword.value.trim()) {
    throw new Error('请输入所选员工的电子签名凭据。')
  }
}

const switchPqcCurrentLoginEmployeeForActiveTask = async () => {
  if (!isPqcMode.value || !activePqcTaskOption.value) {
    return
  }
  if (!isFrontlinePqcProcess(deviceState.selectedProcess)) {
    showFrontlineError('请先选择PQC工序。')
    return
  }
  const employee = findCurrentLoginEmployee()
  if (!employee) {
    showFrontlineError('当前登录账号未返回PQC人员候选，无法进入PQC填写。')
    return
  }
  await handleSelectEmployee(employee)
}

const assertPqcFormalSubmissionReady = (batchTasks: PqcTaskOptionSnapshot[] = []) => {
  if (pqcSamplingPreviewPending.value) {
    throw new Error('检验抽样数量正在计算，请稍后再提交。')
  }
  if (pqcPatrolRoundCreating.value) {
    throw new Error('巡检正在创建，请稍后再提交。')
  }
  if (pqcPatrolQuantitySavingKeys.size > 0) {
    throw new Error('巡检数量正在保存，请稍后再提交。')
  }
  if (deviceState.loadingEmployees || deviceState.loadingTemplate) {
    throw new Error('PQC人员和任务正在切换，请稍后再提交。')
  }
  // 批量签名不切换焦点；上一段可能已经提交，必须按本次勾选的工序校验。
  if (batchTasks.length) {
    if (!deviceState.selectedEmployee || !deviceState.selectedActiveOrder) {
      throw new Error('请先完成PQC人员和任务切换。')
    }
    for (const process of new Set(batchTasks.map(getPqcProcessForTaskOption))) {
      if (!process || process.activeOrderId !== deviceState.selectedActiveOrder.activeOrderId) {
        throw new Error('工序检验任务已变化，请核对后重新签名。')
      }
      const issue = resolveFrontlinePqcTaskAvailabilityIssue(process)
      if (issue) throw new Error(issue.message)
    }
    return
  }
  if (pqcTaskAvailabilityIssue.value) {
    throw new Error(pqcTaskAvailabilityIssue.value.message)
  }
  if (!deviceState.selectedEmployee || !activePqcTaskOption.value ||
    activePqcTaskOptionId.value !== activePqcTaskOption.value.pqcTaskId) {
    throw new Error('请先完成PQC人员和任务切换。')
  }
}

const findPqcMissingInspectionCell = (targetTask?: PqcTaskOptionSnapshot) => {
  const taskOptions = targetTask ? [targetTask] : getPqcCurrentSubmitTaskOptions()
  for (const taskOption of taskOptions) {
    for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
      const quantityKey = String(taskOption.pqcTaskId) + ':' + item.key
      if (pqcEmptyInspectionQuantities.has(quantityKey)) {
        return { taskId: taskOption.pqcTaskId, itemKey: item.key, itemName: item.itemName || item.label || item.key, field: 'quantity' as const }
      }
      const quantity = getPqcInspectionQuantityForItem(taskOption, item.key)
      if (!Number.isSafeInteger(quantity) || quantity <= 0) {
        return { taskId: taskOption.pqcTaskId, itemKey: item.key, itemName: item.itemName || item.label || item.key, field: 'quantity' as const }
      }
      const values = getPqcDisplayedPieceValues(item, taskOption).map(value => String(value ?? '').trim())
      if (values.length !== quantity || values.some(value => !value) ||
        (item.type === 'number' && !isPqcNumericEntryConfirmed(item.key, taskOption))) {
        return { taskId: taskOption.pqcTaskId, itemKey: item.key, itemName: item.itemName || item.label || item.key, field: 'result' as const }
      }
      if (hasPqcEquipmentOptions(item) && !hasCompletedPqcEquipmentSelection(item, taskOption)) {
        return { taskId: taskOption.pqcTaskId, itemKey: item.key, itemName: item.itemName || item.label || item.key, field: 'equipment' as const }
      }
    }
  }
  return undefined
}

const focusPqcMissingInspectionCell = async (target: NonNullable<typeof pqcMissingInspectionCell.value>) => {
  if (target.field === 'equipment') {
    const row = pqcRouteInspectionRows.value.find(entry =>
      entry.taskOption?.pqcTaskId === target.taskId && entry.item.key === target.itemKey)
    const pair = row && pqcInspectionPairs.value.get(row.rowKey)
    if (pair?.equipment && pair.first.taskOption) target = { ...target, taskId: pair.first.taskOption.pqcTaskId }
  }
  pqcMissingInspectionCell.value = undefined
  await nextTick()
  pqcMissingInspectionCell.value = target
  await nextTick()
  const targetKey = String(target.taskId) + ':' + target.itemKey + ':' + target.field
  const element = Array.from(document.querySelectorAll<HTMLElement>('[data-pqc-validation-cell]'))
    .find(candidate => candidate.dataset.pqcValidationCell === targetKey)
  element?.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'nearest' })
}

const handleValidate = async (targetTask?: PqcTaskOptionSnapshot) => {
  if (payloadLoading.value) return
  if (hasReturnNotification.value) {
    showFrontlineError('退回通知仅允许更正原任务，禁止普通填写提交。')
    return
  }
  if (isInitialHandoffBlocked.value) {
    showFrontlineError('交接任务已失效或与当前活跃周期不一致，请从本人通知或待办重新进入。')
    return
  }
  clearFrontlineError()
  pqcMissingInspectionCell.value = undefined
  if (pqcSubmitResultUncertain.value) {
    showFrontlineError('检验提交结果待核实，请刷新页面或联系组长核对后再操作。')
    return
  }
  if (!isPqcMode.value) {
    if (templateBindingMissing.value) {
      const error = new Error('当前员工缺少一线填写模板，无法提交。')
      showFrontlineError(error)
      return
    }
    if (templateModeMismatch.value) {
      const error = new Error(statusText.value)
      showFrontlineError(error)
      return
    }
    try {
      await handleProductionFormalSubmit()
    } catch (error) {
      showFrontlineError(error)
    }
    return
  }
  try {
    assertPqcFormalSubmissionReady()
    if (targetTask && activePqcTaskOptionId.value !== targetTask.pqcTaskId) {
      throw new Error('当前检验任务已切换，请重新点击该行签名。')
    }
    const missingCell = findPqcMissingInspectionCell(targetTask)
    if (missingCell) {
      showFrontlineError(missingCell.field === 'quantity'
        ? missingCell.itemName + '检验数量未填写，请补充后再签名。'
        : missingCell.field === 'result'
          ? missingCell.itemName + '检验结果未填写或尚未确认，请完成后再签名。'
          : missingCell.itemName + '尚未选择检验设备，请选择设备、目测或其他后再签名。',
        missingCell.field === 'quantity' ? String(missingCell.taskId) + ':' + missingCell.itemKey : undefined)
      await focusPqcMissingInspectionCell(missingCell)
      return
    }
    assertPqcSignatureAndQuantityReady(false, targetTask)
    assertPqcCurrentProcessAllMethodSubmissionReady(targetTask)
    assertPqcCurrentProcessInspectionDisplayFieldsReady(targetTask)
  } catch (error) {
    showFrontlineError(error)
    return
  }
  Object.assign(draft.fieldValues, buildPqcFieldValues())
  payloadPreview.value = undefined
  pqcSignaturePassword.value = ''
  pqcSignatureDialogVisible.value = true
}

const closePqcSignatureDialog = () => {
  if (payloadLoading.value) {
    return
  }
  pqcSignatureDialogVisible.value = false
  pqcSignaturePassword.value = ''
  pqcRowSignatureTaskId.value = undefined
  resetPqcBatchSignatureState()
}

const recoverPqcSubmitReceiptAfterUncertainError = async (
  submitError: unknown,
  pqcTaskId: number,
  methodKey: string,
  isCurrent: () => boolean,
  rejectedReviewId?: number
) => {
  if (!isUncertainWrite(submitError)) {
    return false
  }
  // A persisted task receipt cannot prove the identity of this attempted payload.
  pqcUncertainMethods.add(methodKey)
  if (!isCurrent()) return true
  pqcSubmitResultUncertain.value = true
  pqcSignatureDialogVisible.value = false
  if (rejectedReviewId != null) {
    showFrontlineError(
      `检验重签结果不确定：${resolveErrorMessage(submitError)}。请联系组长核对本次退回的更正记录，核实前请勿重复签名。`
    )
    return true
  }
  try {
    const recoveredReceipt = await ProFeedbackApi.getFrontlinePqcSubmitReceipt({ pqcTaskId }, { isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return true
    const receiptStatus = recoveredReceipt
      ? '查到以前的检验记录，但无法确认本次是否提交成功'
      : '暂未查到任务回执，仍无法确认本次提交是否已完成'
    showFrontlineError(
      `检验提交结果待核实：${receiptStatus}；提交提示：${resolveErrorMessage(submitError)}。` +
      '请联系组长核对后再操作。'
    )
  } catch (confirmationError) {
    if (!isCurrent()) return true
    showFrontlineError(
      `检验提交结果待核实，状态确认失败：${resolveErrorMessage(confirmationError)}；` +
      `提交提示：${resolveErrorMessage(submitError)}。请刷新页面或联系组长核对后再操作。`
    )
  }
  return true
}

// 成功回执就是本次写入的正式依据；下一笔仅需新的数量来源编号，不必等明细查询。
const syncPqcSubmissionReceipts = (
  orderId: number,
  receipts: PqcSubmissionReceipt[]
) => {
  const latestEventId = receipts[receipts.length - 1].pqcEventId
  const events = new Map(receipts.map(receipt => [receipt.pqcTaskId, receipt.pqcEventId]))
  const update = (process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO) => {
    if (!isFrontlinePqcProcess(process) || process.activeOrderId !== orderId) return
    for (const task of process.pqcTaskOptions) {
      if (task.taskStatus === 'PENDING' && task.quantitySourceEventId !== latestEventId) {
        // 本页签名会更新整单的数量来源，未签名行的损耗和检验数量仍属于原任务。
        const oldKey = getPqcTaskDraftKey(task)
        task.quantitySourceEventId = latestEventId
        const newKey = getPqcTaskDraftKey(task)
        if (oldKey && newKey && pqcTaskDrafts[oldKey]) {
          pqcTaskDrafts[newKey] = pqcTaskDrafts[oldKey]
          delete pqcTaskDrafts[oldKey]
        }
      }
      const eventId = events.get(task.pqcTaskId)
      if (eventId !== undefined) {
        task.submittedEventId = eventId
        task.submittedInspection = undefined
        task.submittedContentHash = undefined
        if (task.reviewHistory?.some(review => review.eventId !== eventId)) task.reviewHistory = []
      }
    }
  }
  deviceState.processOptions.forEach(update)
  if (deviceState.selectedProcess) update(deviceState.selectedProcess)
}

const syncPqcSubmittedInspectionInBackground = async (
  orderId: number,
  receipts: PqcSubmissionReceipt[]
) => {
  const version = ++pqcPostSubmitSyncVersion
  const epoch = initialHandoffEpoch
  const sessionKey = approvalInvalidation.syncSession().key
  const isCurrent = () => version === pqcPostSubmitSyncVersion && epoch === initialHandoffEpoch &&
    approvalInvalidation.isCurrent(sessionKey) && route.path === frontlinePagePath &&
    deviceState.selectedActiveOrder?.activeOrderId === orderId
  pqcPostSubmitSyncError.value = ''
  try {
    const processes = await ProFeedbackApi.getPqcProcesses(orderId, currentLoginUserId.value)
    if (!isCurrent()) return
    const tasks = processes.flatMap(process => process.pqcTaskOptions)
    const confirmed = new Map<number, FrontlinePqcTaskOptionVO>()
    for (const receipt of receipts) {
      const task = tasks.find(task => task.pqcTaskId === receipt.pqcTaskId)
      if (!task || task.submittedEventId !== receipt.pqcEventId || !task.submittedInspection) {
        throw new Error(`检验记录与提交回执不一致，请联系组长核对`)
      }
      confirmed.set(task.pqcTaskId, task)
    }
    // 仅补充已提交版本的查看数据，不替换当前工序、数量来源或用户正在填写的草稿。
    const merge = (process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO) => {
      if (!isFrontlinePqcProcess(process) || process.activeOrderId !== orderId) return
      for (const task of process.pqcTaskOptions) {
        const source = confirmed.get(task.pqcTaskId)
        if (!source || task.submittedEventId !== source.submittedEventId ||
            !['SUBMITTED', 'CONFIRMED'].includes(task.taskStatus)) continue
        task.submittedById = source.submittedById
        task.submittedByName = source.submittedByName
        task.submittedAt = source.submittedAt
        task.businessOccurredAt = source.businessOccurredAt
        task.signedAt = source.signedAt
        task.productionTimeWarning = source.productionTimeWarning
        task.productionNotice = source.productionNotice
        task.dailyProductionQuantity = source.dailyProductionQuantity
        task.productionEvidence = source.productionEvidence
        task.reportedDailyQuantity = source.reportedDailyQuantity
        task.submittedInspection = source.submittedInspection
        task.submittedContentHash = source.submittedContentHash
        task.submittedDate = source.submittedDate
        // 批量提交的前几行可能在最后一行提交前就已被组长复核。
        if (task.currentReviewStatus === 'PENDING') {
          task.currentReviewStatus = source.currentReviewStatus
          task.reviewHistory = source.reviewHistory
        }
      }
    }
    deviceState.processOptions.forEach(merge)
    if (deviceState.selectedProcess) merge(deviceState.selectedProcess)
  } catch (error) {
    if (isCurrent() && clearInactivePqcOrder(error, orderId)) return
    console.error('PQC提交后的后台核验失败', { orderId, taskIds: receipts.map(receipt => receipt.pqcTaskId), message: resolveErrorMessage(error) })
    if (isCurrent()) pqcPostSubmitSyncError.value = `检验已提交，后台记录核验失败：${resolveErrorMessage(error)}。`
  }
}

const cleanupPqcReturnQueryAfterSubmit = async () => {
  const epoch = initialHandoffEpoch
  const sessionKey = approvalInvalidation.syncSession().key
  const isCurrent = () => epoch === initialHandoffEpoch && approvalInvalidation.isCurrent(sessionKey) &&
    route.path === frontlinePagePath
  if (route.query.returnTaskId !== undefined && route.query.handoffType === 'PQC_RETURN') {
    pqcSuccessfulReturnCleanup.value = true
    try {
      const navigationFailure = await router.replace({ path: route.path, query: {} })
      if (navigationFailure) throw navigationFailure
      await nextTick()
    } catch (error) {
      if (isCurrent()) showFrontlineError(`提交已成功，但退回任务页面清理失败：${resolveErrorMessage(error)}。`)
      return
    } finally {
      pqcSuccessfulReturnCleanup.value = false
    }
  }
}

const describePqcSubmissionIdentity = (payload: FrontlinePqcInspectionSubmitReqVO) => ({
  pqcTaskId: payload.pqcTaskId,
  activeOrderId: payload.activeOrderId,
  regulationVersionId: payload.regulationVersionId,
  workOrderId: payload.workOrderId,
  routeId: payload.routeId,
  qaProcessId: payload.qaProcessId,
  inspectionType: payload.inspectionType,
  businessDate: payload.businessDate,
  shiftCode: payload.shiftCode,
  roundNo: payload.roundNo,
  actualEmployeeId: payload.actualEmployeeId,
  itemResults: (payload.itemResults || []).map(item => ({
    itemCode: item.itemCode,
    sampleCount: item.sampleValues?.length
  }))
})

const verifyPendingPqcSubmission = async (
  payloads: FrontlinePqcInspectionSubmitReqVO[],
  isCurrent: () => boolean
) => {
  const result = await refreshPqcTaskLocks(isCurrent)
  if (!result || result.locked.size || !isCurrent()) return false
  const current = new Map(allSwitchablePqcProcessOptions.value.flatMap(process =>
    process.pqcTaskOptions.map(task => [task.pqcTaskId, task] as const)))
  for (const payload of payloads) {
    const task = result.latest.get(payload.pqcTaskId)
    const local = current.get(payload.pqcTaskId)
    if (!task || !local || task.taskStatus !== 'PENDING' || local.taskStatus !== 'PENDING' ||
        task.qaProcessId !== payload.qaProcessId || task.regulationVersionId !== payload.regulationVersionId ||
        task.businessDate !== payload.businessDate || task.roundNo !== payload.roundNo ||
        task.inspectionType !== payload.inspectionType || task.shiftCode !== payload.shiftCode ||
        task.returnedSubmission?.row.rejectedReviewId !== local.returnedSubmission?.row.rejectedReviewId ||
        task.returnedSubmission?.row.expectedRevisionId !== local.returnedSubmission?.row.expectedRevisionId) {
      throw new Error('待签检验任务或退回轮次已变化，请重新加载订单后核对。')
    }
    if (task.returnedSubmission) continue
    if (task.dailyProductionQuantity !== local.dailyProductionQuantity ||
        task.productionEvidence !== payload.productionEvidence ||
        task.reportedDailyQuantity !== payload.reportedDailyQuantity) {
      throw new Error('当日报工已变化，请刷新订单并核对产量。')
    }
    if (task.quantitySourceEventId !== payload.quantitySourceEventId) {
      throw new Error('订单已有新的检验提交，请重新加载订单并核对生产数量。')
    }
  }
  return true
}

const handleConfirmPqcSubmit = async () => {
  if (hasReturnNotification.value) {
    showFrontlineError('退回通知仅允许更正原任务，禁止普通PQC提交。')
    return
  }
  if (isInitialHandoffBlocked.value) {
    showFrontlineError('交接任务已失效或与当前活跃周期不一致，请从本人通知或待办重新进入。')
    return
  }
  if (payloadLoading.value || pqcSubmitResultUncertain.value) return
  clearFrontlineError()
  const isCurrent = pqcSubmitGuard.capture()
  const sessionKey = approvalInvalidation.syncSession().key
  const submittedProcess = deviceState.selectedProcess
  const submittedPqcProcess = submittedProcess && 'qaProcessId' in submittedProcess
    ? {
        activeOrderId: submittedProcess.activeOrderId,
        qaProcessId: submittedProcess.qaProcessId,
        regulationVersionId: submittedProcess.regulationVersionId
      }
    : undefined
  const signatureFields = pqcFields.capture()
  const batchTaskIds = [...pqcBatchSignatureTaskIds.value]
  let submitPayloads: FrontlinePqcInspectionSubmitReqVO[]
  try {
    const rowTaskId = pqcRowSignatureTaskId.value
    if (rowTaskId !== undefined && batchTaskIds.length) throw new Error('签名任务范围冲突，请重新选择后操作。')
    const rowTask = rowTaskId === undefined ? undefined : allSwitchablePqcProcessOptions.value
      .flatMap(process => process.pqcTaskOptions)
      .filter(hasPqcTaskOptionSnapshot)
      .find(option => option.pqcTaskId === rowTaskId)
    if (rowTaskId !== undefined && !rowTask) throw new Error('当前行检验任务已变化，请刷新后重试。')
    if (rowTask && activePqcTaskOptionId.value !== rowTask.pqcTaskId) throw new Error('当前检验任务已切换，请重新点击该行签名。')
    const batchTasks = batchTaskIds.map((taskId) => {
      if (!pqcRouteInspectionRows.value.some((row) => row.taskOption?.pqcTaskId === taskId &&
          !(row.outsideBatchRange && pqcBatchSelectionMode.value))) {
        throw new Error('工序检验任务已变化，请核对后重新签名。')
      }
      const taskOption = allSwitchablePqcProcessOptions.value
        .flatMap(process => process.pqcTaskOptions)
        .filter(hasPqcTaskOptionSnapshot)
        .find(option => option.pqcTaskId === taskId)
      if (!taskOption || taskOption.taskStatus !== 'PENDING') {
        throw new Error('所选检验任务已提交或发生变化，请刷新后重新勾选。')
      }
      return taskOption
    })
    assertPqcFormalSubmissionReady(batchTasks)
    const tasksToSubmit = batchTasks.length ? batchTasks : rowTask ? [rowTask] : []
    if (batchTaskIds.length && tasksToSubmit.length !== batchTaskIds.length) {
      throw new Error('所选检验任务不完整，请重新勾选后再批量签名。')
    }
    for (const taskOption of tasksToSubmit) {
      assertPqcSignatureAndQuantityReady(true, taskOption)
      assertPqcCurrentProcessAllMethodSubmissionReady(taskOption)
      assertPqcCurrentProcessInspectionDisplayFieldsReady(taskOption)
    }
    // 签名按工序合并，任务仍独立复核，不共用复核组号。
    submitPayloads = cloneDeep(tasksToSubmit.length
      ? tasksToSubmit.map(buildPqcInspectionSubmitPayloadForTask)
      : buildPqcInspectionSubmitPayloads())
    if (!submitPayloads.length) throw new Error('缺少可提交PQC检验方法。')
  } catch (error) {
    if (isCurrent()) showFrontlineError(error)
    return
  }
  const methodKeys = submitPayloads.map((payload) => pqcMethodKey(sessionKey, payload))
  if (!isCurrent() || methodKeys.some((key) => pqcMethodWrites.has(key))) return
  if (methodKeys.some((key) => pqcUncertainMethods.has(key))) {
    pqcSubmitResultUncertain.value = true
    showFrontlineError('检验提交结果待核实，请核对原任务回执后再操作，禁止重复提交。')
    return
  }
  // Capture every original-session event before any write; later methods cannot adopt a new session.
  const approvalEvents = submitPayloads.map((payload) =>
    approvalInvalidation.captureHandoffSourceSuccess('PQC_INSPECTION_TASK', payload.pqcTaskId))
  methodKeys.forEach((key) => pqcMethodWrites.add(key))
  pqcBatchSignedCount.value = 0
  pqcActionInProgress.value = true
  payloadLoading.value = true
  let verified = false
  try {
    verified = await verifyPendingPqcSubmission(submitPayloads, isCurrent)
    if (!verified || !isCurrent()) return
    const draftKeys = savePendingInspectionDrafts(submitPayloads, methodKeys)
    const submitReceipts: PqcSubmissionReceipt[] = []
    const submittedByName = deviceState.selectedEmployee?.nickname?.trim()
    // 退回更正有独立的修订凭据，不与新检验任务共享原始签名。
    const returnedByTask = new Map(allSwitchablePqcProcessOptions.value
      .flatMap(process => process.pqcTaskOptions)
      .filter(task => task.returnedSubmission)
      .map(task => [task.pqcTaskId, task.returnedSubmission] as const))
    const groups = new Map<string, number[]>()
    submitPayloads.forEach((payload, index) => {
      const key = returnedByTask.has(payload.pqcTaskId)
        ? 'return:' + payload.pqcTaskId
        : JSON.stringify([payload.activeOrderId, payload.regulationVersionId, payload.qaProcessId, payload.businessDate])
      const indices = groups.get(key) ?? []
      indices.push(index)
      groups.set(key, indices)
    })
    for (const indices of groups.values()) {
      if (!isCurrent()) return
      const index = indices[0]
      const payloads = indices.map(i => submitPayloads[i])
      const first = payloads[0]
      const cached = indices.map(i => pqcMethodReceipts.get(methodKeys[i]))
      if (cached.some(Boolean)) {
        if (!cached.every(Boolean)) throw new Error('本工序的提交回执不完整，请刷新后核对。')
        cached.forEach((receipt, i) => submitReceipts.push({ ...receipt!, pqcTaskId: payloads[i].pqcTaskId }))
        pqcBatchSignedCount.value = submitReceipts.length
        continue
      }
      const returned = returnedByTask.get(first.pqcTaskId)
      try {
        const previous = submitReceipts[submitReceipts.length - 1]
        if (previous) payloads.forEach(payload => { payload.quantitySourceEventId = previous.pqcEventId })
        const options = {
          signatureFields,
          isRequestContextCurrent: isCurrent,
          isSuccessReceiptContextCurrent: () => approvalInvalidation.isCurrent(approvalEvents[index].session.key)
        }
        let receipts: Omit<PqcSubmissionReceipt, 'pqcTaskId'>[]
        if (returned) {
          const corrected = await submitReturnedPqcInspection(returned, first, options)
          receipts = [{ pqcEventId: corrected.eventId }]
        } else if (payloads.length === 1) {
          receipts = [await ProFeedbackApi.submitFrontlinePqcInspection(first, options)]
        } else {
          const results = await ProFeedbackApi.submitFrontlinePqcProcess(payloads, options)
          if (!Array.isArray(results) || results.length !== payloads.length ||
              results.some((r, i) => r.pqcTaskId !== payloads[i].pqcTaskId || !r.pqcEventId ||
                !r.signatureId || r.signatureId !== results[0].signatureId ||
                r.serverSubmitTime == null || r.serverSubmitTime !== results[0].serverSubmitTime)) {
            throw Object.assign(new Error('工序签名回执与提交的检验任务不一致，请刷新后核对。'), { code: 'INVALID_RECEIPT' })
          }
          receipts = results
        }
        if (receipts.some(receipt => !receipt?.pqcEventId)) {
          throw Object.assign(new Error('未收到完整检验回执。'), { code: 'INVALID_RECEIPT' })
        }
        indices.forEach((i, offset) => {
          const receipt = {
            ...receipts[offset],
            submittedById: submitPayloads[i].actualEmployeeId,
            businessOccurredAt: signatureFields.signatureBusinessOccurredAt
          }
          pqcMethodReceipts.set(methodKeys[i], receipt)
          approvalInvalidation.publishEdhrSuccess(approvalEvents[i])
          submitReceipts.push({ ...receipt, pqcTaskId: submitPayloads[i].pqcTaskId })
          for (const key of draftKeys[i]) {
            try { localStorage.removeItem(key) }
            catch (cleanupError) { showSubmittedWarning('检验已提交，但本机草稿清理失败：' + resolveErrorMessage(cleanupError)) }
          }
        })
        if (!isCurrent()) return
        pqcBatchSignedCount.value = submitReceipts.length
      } catch (error) {
        console.error('[PQC签名诊断] 正式提交失败', {
          submissions: payloads.map(describePqcSubmissionIdentity),
          message: resolveErrorMessage(error)
        })
        const uncertain = await recoverPqcSubmitReceiptAfterUncertainError(
          error, first.pqcTaskId, methodKeys[index], isCurrent, returned?.row.rejectedReviewId
        )
        if (uncertain) {
          indices.forEach(i => pqcUncertainMethods.add(methodKeys[i]))
        }
        if (!isCurrent()) return
        // 核对完成后仍可能有人抢先签署。仅在服务器明确拒绝写入时重新读取，不能把对方的签名当成本次回执。
        const conflict = !uncertain && [1040506108, 1040506109, 1040506113].includes(Number((error as { code?: number })?.code))
        if (conflict && !submitReceipts.length) {
          pqcSignatureDialogVisible.value = false
          const refreshed = await refreshPqcTaskLocks(isCurrent)
          if (!refreshed || refreshed.locked.size || !isCurrent()) return
        }
        // 锁冲突已整体回滚，退出签名弹窗以显示退回任务上的提示，保留未提交的表单。
        if (returned && (error as { code?: number })?.code === 1040760423) {
          pqcSignatureDialogVisible.value = false
          pqcRowSignatureTaskId.value = undefined
          resetPqcBatchSignatureState()
        }
        if (submitReceipts.length) {
          const orderId = first.activeOrderId
          const detail = uncertain ? frontlineErrorMessage.value : resolveErrorMessage(error)
          const summary = batchInterruption(submitPayloads.length, submitReceipts.length, indices.length, uncertain)
          payloadLoading.value = false
          pqcActionInProgress.value = false
          resetPqcSubmissionDrafts(submitReceipts.map(r => r.pqcTaskId), submitReceipts, submittedByName)
          resetPqcBatchSignatureState()
          syncPqcSubmissionReceipts(orderId, submitReceipts)
          pqcSubmitResultUncertain.value = Boolean(uncertain)
          showFrontlineError(summary + ' ' + detail)
          void syncPqcSubmittedInspectionInBackground(orderId, submitReceipts)
          return
        }
        if (batchTaskIds.length || submitPayloads.length > 1) {
          const detail = uncertain ? frontlineErrorMessage.value : resolveErrorMessage(error)
          showFrontlineError(batchInterruption(submitPayloads.length, 0, indices.length, Boolean(uncertain)) + ' ' + detail)
          return
        }
        throw error
      }
    }
    if (!isCurrent()) return
    // 先结束已确认的写入，再启动独立后台核验，用户无需等待明细。
    payloadLoading.value = false
    pqcActionInProgress.value = false
    clearFrontlineError()
    resetPqcSubmissionDrafts(submitPayloads.map((payload) => payload.pqcTaskId), submitReceipts, submittedByName)
    const orderId = submitPayloads[0].activeOrderId
    pqcRowSignatureTaskId.value = undefined
    pqcSignatureDialogVisible.value = false
    resetPqcBatchSignatureState()
    syncPqcSubmissionReceipts(orderId, submitReceipts)
    if (submitPayloads.some(payload => payload.rawPayload?.inspectionResult === FRONTLINE_PQC_RESULTS.DETECTION_FAILED)) {
      showSubmittedWarning('检验已提交，包含不合格结果。如需处置，请联系组长发起不合格评审并上传资料，办理让步放行、作废或返工。')
    }
    void syncPqcSubmittedInspectionInBackground(orderId, submitReceipts)
    await cleanupPqcReturnQueryAfterSubmit()
    const nextProcess = nextPqcProcess.value
    const currentProcess = deviceState.selectedProcess
    const stillOnSubmittedProcess = !!submittedPqcProcess && !!currentProcess && 'qaProcessId' in currentProcess &&
      currentProcess.activeOrderId === submittedPqcProcess.activeOrderId &&
      currentProcess.qaProcessId === submittedPqcProcess.qaProcessId &&
      currentProcess.regulationVersionId === submittedPqcProcess.regulationVersionId
    if (nextProcess && stillOnSubmittedProcess) {
      try {
        await handleSelectProcess(nextProcess)
      } catch (error) {
        if (approvalInvalidation.isCurrent(sessionKey) && route.path === frontlinePagePath &&
          deviceState.selectedActiveOrder?.activeOrderId === orderId) {
          showFrontlineError(`检验已提交，切换下一工序失败：${resolveErrorMessage(error)}。`)
        }
      }
    }
  } catch (error) {
    if (isCurrent() && !pqcSubmitResultUncertain.value) {
      if (!verified) pqcSignatureDialogVisible.value = false
      showFrontlineError(error)
    }
  } finally {
    methodKeys.forEach((key) => pqcMethodWrites.delete(key))
    if (isCurrent()) {
      pqcSignaturePassword.value = ''
      payloadLoading.value = false
      pqcActionInProgress.value = false
    }
  }
}

const assertFormalPayloadContext = () => {
  if (hasReturnNotification.value) throw new Error('退回通知禁止普通填写提交，请通过本人原退回任务更正。')
  if (isInitialHandoffBlocked.value) throw new Error('交接入口未通过原任务、周期或检验任务核验，禁止提交。')
  const missingFields: string[] = []
  if (isPqcMode.value && !context.workOrderId) {
    missingFields.push('订单上下文')
  }
  if (!context.routeId) {
    missingFields.push('路线')
  }
  if (!isPqcMode.value && (!context.processId || !context.routeProcessId)) {
    missingFields.push('工序')
  }
  if (!context.actualEmployeeId) {
    missingFields.push('员工')
  }
  if (missingFields.length) {
    throw new Error(`缺少${missingFields.join('、')}，无法提交。`)
  }
}

interface FrontlineFormalSubmitContext {
  activeOrderId?: number
  workOrderId?: number
  workOrderCode?: string
  taskId?: number
  routeId?: number
  routeProcessId?: number
  processId?: number
  workstationId?: number
  deviceId?: number | string
  deviceAccountUserId?: number
  itemId?: number
  approveUserId?: number
  recordbookId?: number
  signatureEmployeeId?: number
  signaturePassword?: string
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  scheduledQuantity?: number
  expireDate?: string
  frontlineSessionSnapshotId?: string
  frontlineSessionSnapshotHash?: string
  activeOrderProcessSnapshotId?: number
  deviceSelectionSnapshotJson?: string
  deviceSelectionSnapshotSha256?: string
  productionConfigSnapshotJson?: string
  productionConfigSnapshotSha256?: string
}

const readFrontlineFormalSubmitContext = (): FrontlineFormalSubmitContext => {
  const selectedActiveOrder = deviceState.selectedActiveOrder
  const serverContext = deviceState.runtimeConfig?.productionSubmitContext
  return {
    activeOrderId: selectedActiveOrder?.activeOrderId,
    workOrderId: selectedActiveOrder?.workOrderId,
    workOrderCode: selectedActiveOrder?.workOrderCode,
    taskId: serverContext?.taskId,
    routeId: serverContext?.routeId,
    routeProcessId: serverContext?.routeProcessId,
    processId: serverContext?.processId,
    workstationId: serverContext?.workstationId,
    // Keep the server-issued Long identity intact; Number() rounds large device IDs.
    deviceId: activeProductionDevice.value?.deviceId,
    deviceAccountUserId: Number(userStore.getUser?.id || 0),
    itemId: serverContext?.itemId,
    approveUserId: serverContext?.approveUserId,
    recordbookId: serverContext?.recordbookId,
    signatureEmployeeId: context.actualEmployeeId,
    signaturePassword: productionSignaturePassword.value,
    scheduleOrderId: serverContext?.scheduleOrderId,
    scheduleOrderProcessId: serverContext?.scheduleOrderProcessId,
    scheduledQuantity: serverContext?.scheduledQuantity,
    expireDate: serverContext?.expireDate ? String(serverContext.expireDate) : undefined,
    frontlineSessionSnapshotId: deviceState.runtimeConfig?.frontlineSessionSnapshotId,
    frontlineSessionSnapshotHash: deviceState.runtimeConfig?.frontlineSessionSnapshotHash,
    activeOrderProcessSnapshotId: serverContext?.activeOrderProcessSnapshotId,
    deviceSelectionSnapshotJson: serverContext?.deviceSelectionSnapshotJson,
    deviceSelectionSnapshotSha256: serverContext?.deviceSelectionSnapshotSha256,
    productionConfigSnapshotJson: serverContext?.productionConfigSnapshotJson,
    productionConfigSnapshotSha256: serverContext?.productionConfigSnapshotSha256
  }
}

const assertProductionSubmitSnapshotContext = (formalContext: FrontlineFormalSubmitContext) => {
  const selectedProcess = deviceState.selectedProcess
  const selectedEmployee = deviceState.selectedEmployee
  const snapshotContext = deviceState.runtimeConfig?.productionSubmitContext
  if (!isFrontlineProductionProcess(selectedProcess)) {
    throw new Error('尚未获取到当前生产工序，无法提交。请重新选择活跃订单和工序。')
  }
  if (!snapshotContext) {
    throw new Error('当前工序的生产配置未加载完整，无法提交。请重新进入工序。')
  }
  if (
    formalContext.routeId !== selectedProcess.routeId ||
    formalContext.routeProcessId !== selectedProcess.routeProcessId ||
    formalContext.processId !== selectedProcess.processId
  ) {
    throw new Error('提交信息与当前所选工序不一致，请重新选择活跃订单或工序后提交。')
  }
  if (
    snapshotContext.routeId !== formalContext.routeId ||
    snapshotContext.routeProcessId !== formalContext.routeProcessId ||
    snapshotContext.processId !== formalContext.processId
  ) {
    throw new Error('工序配置与本次提交信息不一致，请刷新页面并核对后重新提交。')
  }
  if (!selectedEmployee || selectedEmployee.userId !== formalContext.signatureEmployeeId) {
    throw new Error('提交信息与当前所选员工不一致，请重新选择员工。')
  }
  if (!formalContext.frontlineSessionSnapshotId || !formalContext.frontlineSessionSnapshotHash) {
    throw new Error('本次生产填写所需的会话信息不完整，无法提交。请重新进入工序；仍有问题时，请联系管理员。')
  }
  if (
    snapshotContext.parameterSnapshotState === 'FROZEN' &&
    (!snapshotContext.deviceSelectionSnapshotJson || !snapshotContext.deviceSelectionSnapshotSha256)
  ) {
    throw new Error('本次填写缺少设备确认信息，请重新进入工序并确认设备。')
  }
  if (
    snapshotContext.parameterSnapshotState === 'FROZEN' &&
    (!formalContext.productionConfigSnapshotJson || !formalContext.productionConfigSnapshotSha256)
  ) {
    throw new Error('本次填写的生产配置不完整，请重置活跃订单后重新进入工序。')
  }
}

const assertFrontlineFormalSubmitContext = (formalContext: FrontlineFormalSubmitContext) => {
  const missingFields: string[] = []
  const requiredFields: Array<[keyof FrontlineFormalSubmitContext, string]> = [
    ['activeOrderId', '活跃订单编号'],
    ['workOrderId', '活跃订单'],
    ['routeId', '路线'],
    ['routeProcessId', '路线工序'],
    ['processId', '工序'],
    ['workstationId', '工作站'],
    ['deviceAccountUserId', '设备账号'],
    ['approveUserId', '班组长审批人'],
    ['activeOrderProcessSnapshotId', '活跃订单工序快照'],
    ['signaturePassword', '签名'],
    ['signatureEmployeeId', '签名员工']
  ]
  for (const [field, label] of requiredFields) {
    const value = formalContext[field]
    if (value === undefined || value === null || value === '' || Number(value) <= 0) {
      missingFields.push(label)
    }
  }
  if (
    formalContext.signatureEmployeeId &&
    context.actualEmployeeId &&
    formalContext.signatureEmployeeId !== context.actualEmployeeId
  ) {
    throw new Error('签名员工必须等于实际填写员工，无法提交。')
  }
  const activeOrder = selectedActiveOrder.value
  const selectedProcess = deviceState.selectedProcess
  if (
    !activeOrder ||
    !isFrontlineProductionProcess(selectedProcess) ||
    activeOrder.activeOrderId !== formalContext.activeOrderId ||
    activeOrder.routeId !== selectedProcess.routeId
  ) {
    throw new Error('订单与工序上下文不一致，请重新选择活跃订单或工序。')
  }
  if (missingFields.length) {
    throw new Error(`缺少${missingFields.join('、')}，无法提交。`)
  }
}

const buildFrontlineProductionSubmitIdempotencyKey = () => {
  const submitIdempotencyKey = `frontline-submit-${productionSubmitDraftKey.value}`
  if (submitIdempotencyKey.length > FRONTLINE_PRODUCTION_IDEMPOTENCY_KEY_MAX_LENGTH) {
    throw new Error('生产作业提交幂等键超过服务端长度限制，无法提交。')
  }
  return submitIdempotencyKey
}

const buildFrontlineFormalSubmitPayload = (
  templatePayload: FrontlineTemplatePayloadReqVO,
  pending: ReturnType<typeof buildProductionFormalSubmitConfirmation>
): ProFrontlineFeedbackSubmitReqVO => {
  const formalContext = readFrontlineFormalSubmitContext()
  assertProductionSubmitSnapshotContext(formalContext)
  assertFrontlineFormalSubmitContext(formalContext)
  const signaturePassword = productionSignaturePassword.value
  if (!signaturePassword?.trim()) {
    throw new Error('请输入所选员工的电子签名凭据。')
  }
  const { materialDetails, quantities } = pending
  const rawPayload = {
    ...templatePayload, lossDetails: quantities.lossDetails,
    inputLosses: pending.inputLosses, inputLossReasonIds: pending.inputLossReasonIds
  }
  const submittedSelectedDevices = buildProductionSelectedDevicesForSubmitScope(materialDetails)
  const submittedDeviceParameterReadings =
    buildProductionParameterReadingsForSubmitScope(materialDetails)
  const equipmentParameters = buildProductionEquipmentParameterRulesPayloadFromMaterialDetails(materialDetails)
  const submitIdempotencyKey = buildFrontlineProductionSubmitIdempotencyKey()
  const recordbookPayload = formalContext.recordbookId
    ? {
        recordbookId: formalContext.recordbookId,
        entryTitle:
          firstRouteQueryText(['recordbookEntryTitle']) ||
          `一线报工-${selectedProcessLabel.value}-${selectedEmployeeLabel.value}`,
        entryContent: {
          fieldValues: pending.recordbookFields,
          defects: pending.defects,
          materialDetails,
          clearanceConfirmations: buildProductionClearanceConfirmationPayload(),
          productionOrder: productionOrderLabel.value,
          process: selectedProcessLabel.value,
          employee: selectedEmployeeLabel.value
        },
        equipmentParameters,
        tagCodes: [],
        idempotencyKey: submitIdempotencyKey,
        remark: firstRouteQueryText(['recordbookRemark'])
      }
    : undefined
  const runtimeConfig = deviceState.runtimeConfig!
  return {
    ...(pending.internalProcessSequence == null ? {} : { internalProcessSequence: pending.internalProcessSequence }),
    materialDetails,
    feedbackPayload: {
      workstationId: formalContext.workstationId!,
      routeId: formalContext.routeId!,
      processId: formalContext.processId!,
      workOrderId: formalContext.workOrderId,
      taskId: formalContext.taskId,
      activeOrderProcessSnapshotId: formalContext.activeOrderProcessSnapshotId,
      scheduleOrderId: formalContext.scheduleOrderId,
      scheduleOrderProcessId: formalContext.scheduleOrderProcessId,
      itemId: formalContext.itemId,
      expireDate: formalContext.expireDate,
      scheduledQuantity: formalContext.scheduledQuantity,
      ...quantities,
      selectedDevices: submittedSelectedDevices,
      deviceParameterReadings: submittedDeviceParameterReadings,
      laborScrapQuantity: quantities.lossQuantity,
      materialScrapQuantity: 0,
      otherScrapQuantity: 0,
      approveUserId: formalContext.approveUserId!,
      remark: firstRouteQueryText(['feedbackRemark', 'remark'])
    },
    recordbookPayload,
    processPoolSubmissionIdempotencyKey: submitIdempotencyKey,
    processPoolContext: {
      activeOrderId: formalContext.activeOrderId!,
      workOrderId: formalContext.workOrderId,
      taskId: formalContext.taskId,
      routeId: formalContext.routeId!,
      routeProcessId: formalContext.routeProcessId!,
      processId: formalContext.processId!,
      workstationId: formalContext.workstationId!,
      deviceId: formalContext.deviceId,
      deviceAccountUserId: formalContext.deviceAccountUserId!,
      templateType: context.templateCode || expectedTemplateCode.value
    },
    actualEmployeeId: context.actualEmployeeId!,
    signatureEmployeeId: formalContext.signatureEmployeeId!,
    signatureIdentityDomain: deviceState.selectedEmployee?.systemUserId ? 'SYSTEM_USER' : 'MES_EMPLOYEE_PROFILE',
    signaturePassword,
    frontlineSessionSnapshotId: runtimeConfig.frontlineSessionSnapshotId,
    frontlineSessionSnapshotHash: runtimeConfig.frontlineSessionSnapshotHash,
    rawPayload: buildProductionStructuredRawPayload(
      rawPayload,
      formalContext,
      materialDetails
    ) as unknown as Record<string, unknown>
  }
}

const buildProductionLossDetailsFromDraft = (
  defectQuantities: Record<ProductionDefectKey, number>
): ProFrontlineLossDetailReqVO[] =>
  configuredDefectReasons.value
    .map((defect) => ({
      reasonId: defect.reasonId,
      reasonCode: defect.reasonCode,
      reasonName: defect.label,
      quantity: defectQuantities[defect.key] || 0
    }))
    .filter((defect) => defect.quantity > 0)

const buildProductionLossDetailsPayload = (): ProFrontlineLossDetailReqVO[] =>
  buildProductionLossDetailsFromDraft(productionDefectDraft)

const buildProductionSelectedDeviceFromDevice = (
  device: ProductionDeviceCard | undefined,
  meteringValidityDraft: ProductionDeviceMeteringValidityDraft
): ProFrontlineSelectedDeviceReqVO | undefined => {
  if (!device) {
    return undefined
  }
  return {
    deviceId: device.deviceId,
    deviceCode: device.deviceCode,
    deviceName: device.deviceName || device.label,
    inMeteringValidityPeriod: meteringValidityDraft[device.key] !== false
  }
}

const buildProductionSelectedDevicesFromKeys = (
  deviceKeys: string[],
  meteringValidityDraft: ProductionDeviceMeteringValidityDraft = deviceMeteringValidityDraft
) =>
  deviceKeys
    .map((key) => visibleDeviceCards.value.find((device) => device.key === key))
    .filter((device): device is ProductionDeviceCard => Boolean(device))
    .map((device) => buildProductionSelectedDeviceFromDevice(device, meteringValidityDraft))
    .filter((device): device is ProFrontlineSelectedDeviceReqVO => Boolean(device))

const buildProductionSelectedDevicesPayload = () =>
  buildProductionSelectedDevicesFromKeys(selectedProductionDeviceKeys.value)

const buildProductionSelectedDevicesFromMaterialDetails = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => Array.from(
  materialDetails
    .flatMap((material) => material.selectedDevices || [])
    .reduce((devices, device) => {
      devices.set(String(device.deviceId), device)
      return devices
    }, new Map<string, ProFrontlineSelectedDeviceReqVO>())
    .values()
)

const buildProductionParameterReadingsFromMaterialDetails = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => materialDetails.flatMap((material) => material.deviceParameterReadings || [])

const buildProductionSelectedDevicesForSubmitScope = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => materialDetails.length
  ? buildProductionSelectedDevicesFromMaterialDetails(materialDetails)
  : buildProductionSelectedDevicesPayload()

const buildProductionParameterReadingsForSubmitScope = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => materialDetails.length
  ? buildProductionParameterReadingsFromMaterialDetails(materialDetails)
  : buildProductionDeviceParameterReadingsPayload()

const buildProductionDeviceMeteringValidityFromSelectedDevices = (
  selectedDevices: ProFrontlineSelectedDeviceReqVO[]
) => Array.from(
  selectedDevices.reduce((devices, device) => {
    devices.set(String(device.deviceId), {
      deviceId: device.deviceId,
      deviceCode: device.deviceCode,
      deviceName: device.deviceName,
      inMeteringValidityPeriod: device.inMeteringValidityPeriod !== false
    })
    return devices
  }, new Map<string, ProFrontlineSelectedDeviceReqVO>()).values()
)

const buildProductionDeviceMeteringValidityForSubmitScope = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => buildProductionDeviceMeteringValidityFromSelectedDevices(
  buildProductionSelectedDevicesForSubmitScope(materialDetails)
)

const buildProductionLossDetailsForSubmitScope = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => materialDetails.length
  ? materialDetails.flatMap((material) => material.lossDetails || [])
  : buildProductionLossDetailsPayload()

const findProductionDeviceCardById = (deviceId?: number | string) =>
  deviceId === undefined || deviceId === null
    ? undefined
    : visibleDeviceCards.value.find((device) => String(device.deviceId) === String(deviceId))

const hasProductionRequiredParameterReading = (
  readings: ProFrontlineDeviceParameterReadingReqVO[],
  deviceId: number | string,
  parameter: FrontlineRuntimeDeviceParameterVO
) => {
  const reading = readings.find((item) =>
    String(item.deviceId) === String(deviceId) &&
    item.parameterCode === parameter.parameterCode
  )
  if (!reading) {
    return false
  }
  if (isBooleanParameter(parameter)) {
    return reading.value === 0 || reading.value === 1
  }
  if (isSelectParameter(parameter)) {
    return typeof reading.textValue === 'string' &&
      Boolean(reading.textValue.trim()) &&
      reading.textValue !== FRONTLINE_OTHER_OPTION_VALUE
  }
  return toFiniteProductionParameterNumber(reading.value) !== undefined
}

const formatProductionDeviceValidationLabel = (
  scope: ProductionDeviceParameterValidationScope,
  device: ProductionDeviceCard
) => [scope.materialName, device.label].filter(Boolean).join(' / ')

const findMissingProductionDeviceParameters = (
  materialDetails: ProductionDeviceParameterValidationScope[]
) => {
  const validationScopes = materialDetails.length
    ? materialDetails
    : [{
        materialName: selectedProcessLabel.value,
        selectedDevices: buildProductionSelectedDevicesPayload(),
        deviceParameterReadings: buildProductionDeviceParameterReadingsPayload()
      }]
  return validationScopes.flatMap((scope) =>
    (scope.selectedDevices || []).flatMap((selectedDevice) => {
      const device = findProductionDeviceCardById(selectedDevice.deviceId)
      if (!device) {
        return [`${scope.materialName || '未记录物料'}：设备未在当前工序快照中`]
      }
      const readings = scope.deviceParameterReadings || []
      for (const parameter of getProductionSubmittableParameters(device)) {
        if (!parameter.ranges && !parameter.validationMode) continue
        const reading = readings.find((item) => String(item.deviceId) === String(device.deviceId) &&
          item.parameterCode === parameter.parameterCode)
        if (reading?.value == null) continue // 缺失项由下方统一提示
        const error = parameterReadingError(parameter, Number(reading.value))
        if (error) throw new Error(`${formatProductionDeviceValidationLabel(scope, device)}：${parameter.parameterName || parameter.parameterCode}，${error}`)
      }
      return getProductionSubmittableParameters(device)
        .filter((parameter) => !isTextStandardParameter(parameter))
        .filter((parameter) =>
          !hasProductionRequiredParameterReading(readings, device.deviceId, parameter)
        )
        .map((parameter) =>
          `${formatProductionDeviceValidationLabel(scope, device)}：${parameter.parameterName || parameter.parameterCode}`
        )
    })
  )
}

const buildProductionDeviceParameterReadingsFromDraft = (
  device: ProductionDeviceCard | undefined,
  parameterDraft: Record<string, ProductionDeviceParameterDraft>
): ProFrontlineDeviceParameterReadingReqVO[] => {
    if (!device) {
      return []
    }
    const parameterValues = parameterDraft[device.key] || {}
    return getProductionSubmittableParameters(device)
      .map<ProFrontlineDeviceParameterReadingReqVO | undefined>((parameter) => {
        const value = parameterValues[parameter.parameterCode]
        if (isTextStandardParameter(parameter)) {
          let textValue = typeof value === 'string' ? value.trim() : ''
          if (isRoomTemperatureWashParameter(parameter)) {
            if (!isWashTemperatureNumber(textValue)) {
              throw new Error(`设备 ${device.deviceCode} 的清洗温度请填写有效数字`)
            }
            // 原工艺为文本标准，未单独配置单位时，报工记录仍需保留度数。
            if (!parameter.unit?.trim()) textValue += '°'
          }
          if (!textValue) {
            return undefined
          }
          return {
            deviceId: device.deviceId,
            deviceCode: device.deviceCode,
            deviceName: device.deviceName || device.label,
            parameterCode: parameter.parameterCode,
            parameterName: parameter.parameterName,
            unit: parameter.unit,
            textValue,
            parameterStatus: 'NORMAL'
          }
        }
        if (isSelectParameter(parameter)) {
          const textValue = typeof value === 'string' ? value.trim() : ''
          if (!textValue || textValue === FRONTLINE_OTHER_OPTION_VALUE) {
            return undefined
          }
          return {
            deviceId: device.deviceId,
            deviceCode: device.deviceCode,
            deviceName: device.deviceName || device.label,
            parameterCode: parameter.parameterCode,
            parameterName: parameter.parameterName,
            unit: parameter.unit,
            textValue,
            lowerLimit: parameter.lowerLimit ?? undefined,
            upperLimit: parameter.upperLimit ?? undefined,
            parameterStatus: 'NORMAL'
          }
        }
        if (isBooleanParameter(parameter)) {
          if (typeof value !== 'boolean') {
            throw new Error(`设备参数“${parameter.parameterCode}”的值无效，请检查是/否选项。`)
          }
          const booleanValue = value
          return {
            deviceId: device.deviceId,
            deviceCode: device.deviceCode,
            deviceName: device.deviceName || device.label,
            parameterCode: parameter.parameterCode,
            parameterName: parameter.parameterName,
            unit: parameter.unit,
            value: booleanValue ? 1 : 0,
            parameterStatus: 'NORMAL'
          }
        }
        const numericValue = parameter.ranges ? normalizeProductionParameter(parameter, value) : toFiniteProductionParameterNumber(value)
        if (typeof numericValue !== 'number') {
          return undefined
        }
        return {
          deviceId: device.deviceId,
          deviceCode: device.deviceCode,
          deviceName: device.deviceName || device.label,
          parameterCode: parameter.parameterCode,
          parameterName: parameter.parameterName,
          unit: parameter.unit,
          value: numericValue,
          lowerLimit: parameter.lowerLimit ?? undefined,
          upperLimit: parameter.upperLimit ?? undefined,
          parameterStatus: resolveProductionParameterStatus(value, parameter)
        }
      })
      .filter((item): item is ProFrontlineDeviceParameterReadingReqVO => item !== undefined)
  }

const buildProductionDeviceParameterReadingsPayload =
  (): ProFrontlineDeviceParameterReadingReqVO[] =>
    selectedProductionDeviceKeys.value.flatMap((key) =>
      buildProductionDeviceParameterReadingsFromDraft(
        visibleDeviceCards.value.find((device) => device.key === key),
        deviceParameterDraft
      )
    )

const buildProductionMaterialDetailsPayload = (): ProFrontlineFeedbackMaterialReqVO[] => {
  persistActiveProductionMaterialDraft()
  return configuredProductionMaterials.value.map((material) => {
    const materialDraft = productionMaterialDrafts[material.key]
    if (!materialDraft) {
      throw new Error(`报工物料草稿不存在：${material.materialName}`)
    }
    const lossDetails = buildProductionLossDetailsFromDraft(materialDraft.defectQuantities)
    const selectedDevices = buildProductionSelectedDevicesFromKeys(
      materialDraft.selectedDeviceKeys || [],
      materialDraft.deviceMeteringValidity
    )
    return {
      materialId: material.materialId,
      materialCode: material.materialCode,
      materialName: material.materialName,
      materialSpecification: material.materialSpecification,
      outputQuantity: productionMaterialOutputQuantity(materialDraft),
      lossQuantity: lossDetails.reduce((total, detail) => total + detail.quantity, 0),
      lossDetails,
      selectedDevices,
      deviceParameterReadings: (materialDraft.selectedDeviceKeys || []).flatMap((key) =>
        buildProductionDeviceParameterReadingsFromDraft(
          visibleDeviceCards.value.find((device) => device.key === key),
          materialDraft.deviceParameters
        )
      )
    }
  })
}

const buildProductionEquipmentParameterRulesPayloadFromDevices = (
  devices: ProductionDeviceCard[]
) =>
  Object.fromEntries(
    devices.map((device) => [
      device.label,
      getProductionSubmittableParameters(device).map((parameter) => ({
        parameterCode: parameter.parameterCode,
        parameterName: parameter.parameterName,
        unit: parameter.unit,
        lowerLimit: parameter.lowerLimit,
        upperLimit: parameter.upperLimit,
        validationMode: parameter.validationMode,
        ranges: parameter.ranges,
        valueType: parameter.valueType,
        standardText: parameter.standardText,
        optionValues: parameter.optionValues,
        defaultText: parameter.defaultText,
        decimalScale: parameter.decimalScale
      }))
    ])
  )

const buildProductionEquipmentParameterRulesPayloadFromMaterialDetails = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => {
  if (!materialDetails.length) {
    return buildProductionEquipmentParameterRulesPayload()
  }
  const submittedDeviceIds = new Set(
    materialDetails.flatMap((material) =>
      (material.selectedDevices || []).map((device) => device.deviceId)
    )
  )
  return buildProductionEquipmentParameterRulesPayloadFromDevices(
    visibleDeviceCards.value.filter((device) => submittedDeviceIds.has(device.deviceId))
  )
}

const buildProductionEquipmentParameterRulesPayload = () =>
  buildProductionEquipmentParameterRulesPayloadFromDevices(
    selectedProductionDeviceKeys.value
      .map((key) => visibleDeviceCards.value.find((item) => item.key === key))
      .filter((device): device is ProductionDeviceCard => Boolean(device))
  )

const buildProductionStructuredRawPayload = (
  rawPayload: FrontlineTemplatePayloadReqVO & { lossDetails: ProFrontlineLossDetailReqVO[] },
  formalContext: FrontlineFormalSubmitContext,
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
) => ({
  ...rawPayload,
  manualPickLots: confirmedPickLots(),
  activeOrderProcess: {
    activeOrderId: formalContext.activeOrderId,
    activeOrderProcessSnapshotId: formalContext.activeOrderProcessSnapshotId,
    workOrderId: formalContext.workOrderId,
    routeId: formalContext.routeId,
    routeProcessId: formalContext.routeProcessId,
    processId: formalContext.processId
  },
  productionSubmitContext: {
    activeOrderProcessSnapshotId: formalContext.activeOrderProcessSnapshotId,
    productionConfigSnapshotJson: formalContext.productionConfigSnapshotJson,
    productionConfigSnapshotSha256: formalContext.productionConfigSnapshotSha256
  },
  materialDetails,
  lossReasonDetails: rawPayload.lossDetails,
  selectedDevices: buildProductionSelectedDevicesForSubmitScope(materialDetails),
  deviceParameterReadings: buildProductionParameterReadingsForSubmitScope(materialDetails),
  deviceMeteringValidity: buildProductionDeviceMeteringValidityForSubmitScope(materialDetails),
  clearanceConfirmations: buildProductionClearanceConfirmationPayload(),
  equipmentParameterRules: buildProductionEquipmentParameterRulesPayloadFromMaterialDetails(materialDetails)
})

const buildProductionFieldValues = (
  materialDetails: ProFrontlineFeedbackMaterialReqVO[] = buildProductionMaterialDetailsPayload()
) => {
  const selectedDevices = buildProductionSelectedDevicesForSubmitScope(materialDetails)
  return {
    [FRONTLINE_FIELD_CODES.DEVICE]: selectedDevices.length
      ? selectedDevices.map((device) => device.deviceCode || device.deviceName).join('、')
      : '无设备',
    [FRONTLINE_FIELD_CODES.DEVICE_PARAMETERS]:
      buildProductionEquipmentParameterRulesPayloadFromMaterialDetails(materialDetails),
    [FRONTLINE_FIELD_CODES.OUTPUT_QUANTITY]: tryResolveProductionProgressQuantity(materialDetails),
    [FRONTLINE_FIELD_CODES.SCRAP_QUANTITY]: resolveProductionLossQuantity(materialDetails)
  }
}

const buildPqcFieldValues = () => ({
  [FRONTLINE_FIELD_CODES.PQC_RESULT]: resolvePqcResult()
})

const buildPqcPieceValuesPayloadForTask = (taskOption: PqcTaskOptionSnapshot) => {
  const values: Record<string, string[]> = {}
  for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
    values[item.key] = getPqcExactPieceValuesForTask(item.key, taskOption)
  }
  return values
}

const buildPqcPieceValuesPayload = () => {
  const taskOption = activePqcTaskOption.value
  if (!taskOption) {
    return {}
  }
  const values: Record<string, string[]> = {}
  for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
    values[item.key] = getPqcExactPieceValuesForSubmit(item.key)
  }
  return values
}

const buildPqcSelectedProcessSnapshot = (
  process: FrontlinePqcProcessVO,
  taskOption: PqcTaskOptionSnapshot
) => ({
  routeId: process.routeId,
  routeCode: process.routeCode,
  routeName: process.routeName,
  dccProjectCodeId: process.dccProjectCodeId,
  regulationId: process.regulationId,
  regulationCode: process.regulationCode,
  regulationName: process.regulationName,
  regulationSourceType: process.regulationSourceType,
  regulationVersionId: process.regulationVersionId,
  qaProcessId: process.qaProcessId,
  qaProcessCode: process.qaProcessCode,
  qaProcessName: process.qaProcessName,
  qaProcessSort: process.qaProcessSort,
  activeOrderId: process.activeOrderId,
  finalInspectionApplicable: process.finalInspectionApplicable,
  inspectionTypeRules: process.inspectionTypeRules
    .filter((rule) => rule.key === taskOption.inspectionRuleKey)
    .map((rule) => ({ ...rule })),
  inspectionItems: taskOption.inspectionItems.map((item) => ({ ...item })),
  taskSummary: { ...process.taskSummary },
  pqcTaskOptions: [{
    ...taskOption,
    inspectionTypeRule: { ...taskOption.inspectionTypeRule },
    inspectionItems: taskOption.inspectionItems.map((item) => ({ ...item }))
  }],
  productionSubmitCandidates: process.productionSubmitCandidates.map((candidate) => ({ ...candidate }))
})

const buildPqcInspectionSubmitPayloadForTask = (
  taskOption: PqcTaskOptionSnapshot
): FrontlinePqcInspectionSubmitReqVO => {
  assertPqcInspectionDisplayFieldsReady(taskOption)
  const activeOrder = deviceState.selectedActiveOrder
  const process = getPqcProcessForTaskOption(taskOption)
  const employee = deviceState.selectedEmployee
  if (!isFrontlinePqcProcess(process) || !employee) {
    throw new Error('缺少PQC任务上下文，无法提交。')
  }
  if (taskOption.dailyProductionQuantity != null && !taskOption.returnedSubmission &&
      (!taskOption.productionEvidence || taskOption.reportedDailyQuantity == null)) {
    throw new Error(process.productionProblem || '当天暂无已审核通过的生产报工，请核对生产日期。')
  }
  assertPqcSubmissionSampleQuantitiesForTask(taskOption)
  const actualInspectionQuantity = getPqcInspectionQuantityForTask(taskOption)
  const scrapQuantity = requirePqcScrapQuantity(getPqcTaskDraft(taskOption).scrapQuantity, actualInspectionQuantity)
  const inspectionResult = resolvePqcResultForTask(taskOption)
  const itemResults = buildPqcItemResultsPayload(taskOption)
  const pqcItemDetails = buildPqcItemDetailsPayload(taskOption)
  const taskFieldValues = {
    [FRONTLINE_FIELD_CODES.PQC_RESULT]: inspectionResult
  }
  return {
    activeOrderId: process.activeOrderId,
    pqcTaskId: taskOption.pqcTaskId,
    regulationVersionId: taskOption.regulationVersionId,
    qaProcessId: taskOption.qaProcessId,
    actualEmployeeId: employee.userId,
    workOrderId: activeOrder?.workOrderId,
    routeId: process.routeId,
    inspectionType: taskOption.inspectionType,
    businessDate: taskOption.businessDate,
    shiftCode: taskOption.shiftCode,
    roundNo: taskOption.roundNo,
    inspectionTotal: taskOption.inspectionTotal,
    reportedDailyQuantity: taskOption.reportedDailyQuantity,
    productionEvidence: taskOption.productionEvidence,
    quantitySourceEventId: taskOption.quantitySourceEventId,
    actualInspectionQuantity,
    scrapQuantity,
    signaturePassword: pqcSignaturePassword.value,
    itemResults,
    rawPayload: {
      pqcDraft: {
        inspectionType: taskOption.inspectionType,
        patrolRound: taskOption.roundNo,
        inspectionQuantity: actualInspectionQuantity,
        scrapQuantity
      },
      pqcPieceValues: buildPqcPieceValuesPayloadForTask(taskOption),
      pqcItemDetails,
      itemResults,
      fieldValues: taskFieldValues,
      inspectionResult,
      selectedActiveOrder: activeOrder ? { ...activeOrder } : undefined,
      selectedProcess: buildPqcSelectedProcessSnapshot(process, taskOption),
      selectedEmployee: employee ? { ...employee } : undefined
    },
    clientSubmitTime: formatLocalDateTime()
  }
}

function buildPqcInspectionSubmitPayloads(): FrontlinePqcInspectionSubmitReqVO[] {
  persistCurrentPqcTaskDraft()
  const taskContexts = getPqcCurrentSubmitTaskContexts()
  let payloads = taskContexts.map(({ taskOption }) =>
    buildPqcInspectionSubmitPayloadForTask(taskOption))
  if (
    taskContexts.length === 1 &&
    taskContexts[0].taskOption.pqcTaskId === activePqcTaskOption.value?.pqcTaskId
  ) {
    payloads[0] = buildPqcInspectionSubmitPayload()
  }
  const pqcSubmissionGroupId = `PQC-${createSecureUuid()}`
  payloads = payloads.map((payload) => ({
    ...payload,
    rawPayload: {
      ...(payload.rawPayload || {}),
      pqcSubmissionGroupId
    }
  }))
  return payloads
}

const buildPqcInspectionSubmitPayload = (): FrontlinePqcInspectionSubmitReqVO => {
  const taskOption = activePqcTaskOption.value
  if (!taskOption) {
    throw new Error('缺少PQC任务上下文，无法提交。')
  }
  const payload = buildPqcInspectionSubmitPayloadForTask(taskOption)
  return {
    ...payload,
    itemResults: buildPqcItemResultsPayload(),
    rawPayload: {
      ...(payload.rawPayload || {}),
      pqcDraft: {
        ...(payload.rawPayload?.pqcDraft as Record<string, unknown> | undefined)
      },
      pqcPieceValues: buildPqcPieceValuesPayload(),
      itemResults: buildPqcItemResultsPayload()
    }
  }
}

const formatLocalDateTime = (date = new Date()) => {
  const pad = (value: number) => String(value).padStart(2, '0')
  return [
    date.getFullYear(),
    pad(date.getMonth() + 1),
    pad(date.getDate())
  ].join('-') + `T${[
    pad(date.getHours()),
    pad(date.getMinutes()),
    pad(date.getSeconds())
  ].join(':')}`
}

const resolvePqcResultForTask = (taskOption: PqcTaskOptionSnapshot) => {
  for (const item of taskOption.inspectionItems.map(mapPqcInspectionItem)) {
    const itemKey = item.key
    const values = getPqcCurrentChoiceValuesForTask(itemKey, taskOption)
    if (values.some((value) => value === '不合格')) {
      return FRONTLINE_PQC_RESULTS.DETECTION_FAILED
    }
    if (item.type === 'number' && values.filter((value) => value.trim().length > 0).some((value) => {
      const measuredValue = Number(value)
      const lowerLimit = item.standardLowerLimit === undefined || item.standardLowerLimit === null
        ? undefined
        : Number(item.standardLowerLimit)
      const upperLimit = item.standardUpperLimit === undefined || item.standardUpperLimit === null
        ? undefined
        : Number(item.standardUpperLimit)
      return !Number.isFinite(measuredValue) ||
        (lowerLimit !== undefined && measuredValue < lowerLimit) ||
        (upperLimit !== undefined && measuredValue > upperLimit)
    })) {
      return FRONTLINE_PQC_RESULTS.DETECTION_FAILED
    }
  }
  return FRONTLINE_PQC_RESULTS.DETECTION_SUCCESS
}

const resolvePqcResult = () => {
  const taskOption = activePqcTaskOption.value
  return taskOption
    ? resolvePqcResultForTask(taskOption)
    : FRONTLINE_PQC_RESULTS.DETECTION_SUCCESS
}

const applyActiveOrderToContext = (activeOrder: FrontlineActiveOrderVO | undefined) => {
  context.workOrderId = activeOrder?.workOrderId
  context.routeId = activeOrder?.routeId
  context.routeProcessId = undefined
  context.processId = undefined
  context.actualEmployeeId = undefined
}

const applyProcessToContext = (
  process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
) => {
  context.routeId = process.routeId
  context.routeProcessId = isFrontlineProductionProcess(process) ? process.routeProcessId : undefined
  context.processId = isFrontlineProductionProcess(process) ? process.processId : undefined
}

const hydrateContextFromRoute = () => {
  context.workOrderId = undefined
  context.routeId = firstRouteQueryNumber(['routeId']) ?? context.routeId
  context.routeProcessId = firstRouteQueryNumber(['routeProcessId']) ?? context.routeProcessId
  context.processId = firstRouteQueryNumber(['processId']) ?? context.processId
  if (!isPqcMode.value) {
    context.actualEmployeeId = firstRouteQueryNumber(['actualEmployeeId']) ?? context.actualEmployeeId
  }
  submittedProductionQuantity.value = firstRouteQueryNumber(['outputQuantity', 'submitQuantity']) ?? submittedProductionQuantity.value
  const queryTemplateCode = resolveTemplateCode(firstRouteQueryText(['templateCode', 'templateNo']))
  employeeTemplateCode.value = queryTemplateCode
  context.templateCode = expectedTemplateCode.value
}

const firstRouteQueryText = (keys: string[]) => {
  for (const key of keys) {
    const value = route.query[key]
    const text = Array.isArray(value) ? value[0] : value
    if (text) {
      return String(text)
    }
  }
  return undefined
}

const firstRouteQueryNumber = (keys: string[]) => {
  const text = firstRouteQueryText(keys)
  if (!text) {
    return undefined
  }
  const value = Number(text)
  return Number.isFinite(value) && value > 0 ? value : undefined
}

const resolveTemplateCode = (
  templateNo?: string,
  templateType?: string
): FrontlineTemplateCode | undefined => {
  if (templateNo === FRONTLINE_TEMPLATE_CODES.PRODUCTION_SIMPLIFIED) {
    return FRONTLINE_TEMPLATE_CODES.PRODUCTION_SIMPLIFIED
  }
  if (templateNo === FRONTLINE_TEMPLATE_CODES.PQC_SIMPLIFIED) {
    return FRONTLINE_TEMPLATE_CODES.PQC_SIMPLIFIED
  }
  if (templateType === 'PRODUCTION') {
    return FRONTLINE_TEMPLATE_CODES.PRODUCTION_SIMPLIFIED
  }
  if (templateType === 'PQC') {
    return FRONTLINE_TEMPLATE_CODES.PQC_SIMPLIFIED
  }
  return undefined
}

const isSameProcess = (
  left?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO,
  right?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
) => {
  if (isFrontlinePqcProcess(left) && isFrontlinePqcProcess(right)) {
    return left.regulationVersionId === right.regulationVersionId &&
      left.qaProcessId === right.qaProcessId
  }
  if (isFrontlineProductionProcess(left) && isFrontlineProductionProcess(right)) {
    return left.activeOrderId === right.activeOrderId &&
      left.routeId === right.routeId &&
      left.routeProcessId === right.routeProcessId &&
      left.processId === right.processId
  }
  return false
}

const selectedProductionProcessIndex = computed(() => {
  if (isPqcMode.value || !deviceState.selectedProcess) {
    return -1
  }
  return switchableProcessOptions.value.findIndex((process) =>
    isFrontlineProductionProcess(process) && isSameProcess(process, deviceState.selectedProcess)
  )
})

const previousProductionProcess = computed(() => {
  const selectedIndex = selectedProductionProcessIndex.value
  return selectedIndex > 0
    ? switchableProcessOptions.value[selectedIndex - 1]
    : undefined
})

const nextProductionProcess = computed(() => {
  const selectedIndex = selectedProductionProcessIndex.value
  return selectedIndex >= 0 && selectedIndex < switchableProcessOptions.value.length - 1
    ? switchableProcessOptions.value[selectedIndex + 1]
    : undefined
})

watch(
  () => deviceState.runtimeConfig,
  (config) => {
    if (!config || isPqcMode.value || route.path !== frontlinePagePath || hasInitialHandoffQuery.value ||
        hasReturnNotification.value) return
    for (const process of [nextProductionProcess.value, previousProductionProcess.value]) {
      if (!isFrontlineProductionProcess(process)) continue
      void ensureFrontlineRuntimeConfig(deviceState, process).catch(error => {
        // 预读失败不能覆盖当前工序；实际选择失败由选择入口在表单内提示。
        console.error(`工序 ${process.routeProcessId} 预加载失败：${resolveErrorMessage(error)}`)
      })
    }
  },
  { flush: 'post' }
)

const isProductionProcessNavigationBlocked = computed(() =>
  isPqcMode.value || isProductionSelectionSwitchLocked.value || deviceState.loadingProcesses
)

const isProductionProcessPreviousDisabled = computed(() =>
  isProductionProcessNavigationBlocked.value || !previousProductionProcess.value
)

const isProductionProcessNextDisabled = computed(() =>
  isProductionProcessNavigationBlocked.value || !nextProductionProcess.value
)

const selectedPqcProcessIndex = computed(() => {
  if (!isPqcMode.value || !isFrontlinePqcProcess(deviceState.selectedProcess)) {
    return -1
  }
  return filteredPqcProcessOptions.value.findIndex((process) =>
    isSameProcess(process, deviceState.selectedProcess)
  )
})

const previousPqcProcess = computed(() => {
  const selectedIndex = selectedPqcProcessIndex.value
  return selectedIndex > 0
    ? filteredPqcProcessOptions.value[selectedIndex - 1]
    : undefined
})

const nextPqcProcess = computed(() => {
  const selectedIndex = selectedPqcProcessIndex.value
  return selectedIndex >= 0 && selectedIndex < filteredPqcProcessOptions.value.length - 1
    ? filteredPqcProcessOptions.value[selectedIndex + 1]
    : undefined
})

// Waiting locks the workspace without changing the appearance of unrelated controls.
// The signature dialog is outside this workspace and remains usable while it is open.
const isPqcInteractionPending = computed(() =>
  Boolean(pqcCheckingProcess.value) ||
  frontlineInitializing.value ||
  pqcSamplingPreviewPending.value ||
  pqcPatrolRoundCreating.value ||
  pqcPatrolQuantitySavingKeys.size > 0 ||
  payloadLoading.value ||
  activeOrderSelectionLoading.value ||
  deviceState.loadingActiveOrders ||
  deviceState.loadingProcesses ||
  deviceState.loadingEmployees ||
  deviceState.loadingTemplate
)

const isPqcWorkspaceLocked = computed(() =>
  isPqcInteractionPending.value || pqcSignatureDialogVisible.value
)

const isPqcNavigationUnavailable = computed(() =>
  !isPqcMode.value || pqcSubmitResultUncertain.value
)

const isPqcProcessNavigationBlocked = computed(() =>
  isPqcWorkspaceLocked.value || isPqcNavigationUnavailable.value
)

const isPqcProcessPreviousDisabled = computed(() =>
  isPqcNavigationUnavailable.value || !previousPqcProcess.value
)

const isPqcProcessNextDisabled = computed(() =>
  isPqcNavigationUnavailable.value || !nextPqcProcess.value
)

const formatActiveOrderLabel = (activeOrder?: FrontlineActiveOrderVO) => {
  if (!activeOrder) {
    return '未选择'
  }
  return activeOrder.workOrderCode || activeOrder.workOrderName || `订单 ${activeOrder.workOrderId}`
}

const formatProcessLabel = (
  process?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
) => {
  if (!process) {
    return '未选择'
  }
  if (isFrontlinePqcProcess(process)) {
    const sortText = process.qaProcessSort ? `${process.qaProcessSort}. ` : ''
    return `${sortText}${process.qaProcessName || process.qaProcessCode || process.qaProcessId}`
  }
  const sortText = process.sort ? `${process.sort}. ` : ''
  return `${sortText}${process.processName || process.processCode || process.processId}`
}

const formatEmployeeLabel = (employee?: FrontlineEmployeeCandidateVO) => {
  if (!employee) {
    return '未选择'
  }
  return employee.nickname || employee.username || String(employee.userId)
}

const formatPqcLoginEmployeeLabel = (employee?: FrontlineEmployeeCandidateVO) => {
  if (!employee) {
    return '未选择'
  }
  if (isCurrentLoginEmployee(employee)) {
    return userStore.getUser?.nickname?.trim() || '未设置姓名'
  }
  return employee.nickname?.trim() || '未设置姓名'
}

const formatTemplateName = (templateCode?: FrontlineTemplateCode) => {
  if (templateCode === FRONTLINE_TEMPLATE_CODES.PQC_SIMPLIFIED) {
    return 'PQC填写'
  }
  if (templateCode === FRONTLINE_TEMPLATE_CODES.PRODUCTION_SIMPLIFIED) {
    return '生产填写'
  }
  return '未知模板'
}

const initializeProductionSelection = async () => {
  const epoch = initialHandoffEpoch
  if (hasReturnNotification.value) return
  const activeOrders = await loadFrontlineProductionActiveOrders(deviceState, () => epoch === initialHandoffEpoch)
  if (epoch !== initialHandoffEpoch) return
  const lastSelectedActiveOrderId = readLastSelectedProductionActiveOrderId(currentLoginUserId.value)
  const initialActiveOrder = activeOrders.find((order) =>
    order.activeOrderId === lastSelectedActiveOrderId && !order.readBlocked
  ) || activeOrders.find((order) => !order.readBlocked)
  if (initialActiveOrder) {
    const requestedProcessIdentity = {
      routeId: initialActiveOrder.routeId,
      routeProcessId: context.routeProcessId,
      processId: context.processId
    }
    await handleSelectActiveOrder(initialActiveOrder, requestedProcessIdentity)
  }
}

// 两台设备都停在填写页时，切回前台的事件不会触发。后台核对只收紧权限，不自动开启退回修改。
// 按签署状态同步报工，不替换检验任务对象或清空草稿。
const syncPqcReportedProduction = (selected: FrontlinePqcProcessVO, refreshed: FrontlinePqcProcessVO) => {
  selected.productionDays = refreshed.productionDays
  selected.productionProblem = refreshed.productionProblem
  const latest = new Map(refreshed.pqcTaskOptions.map(option => [option.pqcTaskId, option]))
  for (const option of selected.pqcTaskOptions) {
    const current = latest.get(option.pqcTaskId)
    if (!current || current.businessDate !== option.businessDate ||
        current.dailyProductionQuantity !== option.dailyProductionQuantity ||
        current.submittedEventId !== option.submittedEventId) continue
    // 退回补正只恢复编辑权限，产量仍取原签署记录，只更新生产变动提示。
    if (option.taskStatus !== 'PENDING' || option.returnedSubmission) {
      option.productionNotice = current.productionNotice
      if (option.taskStatus === 'SUBMITTED' || option.taskStatus === 'CONFIRMED') {
        option.productionTimeWarning = current.productionTimeWarning
      }
    } else if (current.taskStatus === 'PENDING' && !current.returnedSubmission) {
      option.productionEvidence = current.productionEvidence
      option.reportedDailyQuantity = current.reportedDailyQuantity
      option.productionTimeWarning = current.productionTimeWarning
    }
  }
}

const pollPqcTaskLocks = async () => {
  const available = () => isPqcMode.value && route.path === frontlinePagePath &&
    document.visibilityState === 'visible' && deactivatedPqcRouteFullPath === undefined &&
    !!deviceState.selectedActiveOrder && !hasReturnNotification.value && !isInitialHandoffBlocked.value &&
    !pqcActiveOrderRefreshPromise && !isPqcInteractionPending.value && !pqcBatchSignatureValidating.value &&
    !pqcSubmitResultUncertain.value
  // 评审可能在所有检验均已签名后才触发返工，此时仍需核对当前周期。
  if (pqcLockPollRunning || !available() || !allSwitchablePqcProcessOptions.value.length) return
  pqcLockPollRunning = true
  try {
    const result = await refreshPqcTaskLocks(available)
    if (!result || !available() || pqcSignatureDialogVisible.value || pqcActionInProgress.value) return
    const targets = new Set(allSwitchablePqcProcessOptions.value)
    if (isFrontlinePqcProcess(deviceState.selectedProcess)) targets.add(deviceState.selectedProcess)
    for (const target of targets) {
      const current = result.processes.find(p => p.activeOrderId === target.activeOrderId && isSameProcess(p, target))
      if (current) syncPqcReportedProduction(target, current)
    }
  } catch (error) {
    showFrontlineError(error)
  } finally {
    pqcLockPollRunning = false
  }
}

// 轮询和签名前核验直接读取工序，可能先于订单列表发现旧周期已结束。
const clearInactivePqcOrder = (error: unknown, orderId: number) => {
  const previousOrder = deviceState.selectedActiveOrder
  if (Number((error as { code?: unknown })?.code) !== 1_040_760_114 ||
      previousOrder?.activeOrderId !== orderId) return false
  const remaining = deviceState.activeOrderOptions.filter(order => order.activeOrderId !== orderId)
  deviceState.activeOrderOptions = remaining
  invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, orderId)
  clearFrontlinePqcSelectionIfUnavailable(deviceState, remaining)
  clearUnavailablePqcActiveOrder(previousOrder, remaining, true)
  return true
}

const clearUnavailablePqcActiveOrder = (
  previousOrder: FrontlineActiveOrderVO,
  activeOrders: FrontlineActiveOrderVO[],
  inactiveConfirmed = false
) => {
  ++activeOrderSelectionRequestId
  ++processSelectionRequestId
  ++pqcPostSubmitSyncVersion
  ++pqcLockReadVersion
  activeOrderSelectionLoading.value = false
  const hasReworkCycle = activeOrders.some(order =>
    order.workOrderId === previousOrder.workOrderId &&
    order.reworkSourceActiveOrderId === previousOrder.activeOrderId
  )
  // 临时不可读不代表周期已结束，不能删除本机保存的草稿。
  let cleanupError = ''
  if (inactiveConfirmed || hasReworkCycle) {
    try {
      for (const key of storedInspectionDraftKeys) localStorage.removeItem(key)
    } catch (error) {
      cleanupError = '本机草稿清理失败：' + resolveErrorMessage(error)
    }
  }
  clearPqcExecutionSelection()
  selectedPqcInspectionRuleKey.value = undefined
  selectedPqcPatrolRound.value = undefined
  selectedPqcBusinessDate.value = ''
  selectedPqcDailyProcessIds.value = new Set()
  applyActiveOrderToContext(undefined)
  payloadPreview.value = undefined
  pqcPostSubmitSyncError.value = ''
  closePqcInspectionRowResultDetail()
  pqcRoundVisible.value = false
  pqcRoundCredential.value = ''
  pqcRoundOperation.sourceTaskId = undefined
  pqcRoundOperation.targetTaskId = undefined
  closePicker()
  deviceState.lastError = hasReworkCycle
    ? '当前订单已进入返工周期，原周期表单和未提交内容已清除。请重新选择订单，核对返工周期后填写。'
    : '当前订单已不可用，原周期表单和未提交内容已清除。请重新选择订单。'
  if (cleanupError) deviceState.lastError = '当前订单已不可用，请重新选择订单。' + cleanupError
  showFrontlineError(deviceState.lastError)
}

// 切回缓存页先核对活跃周期，再核对提交和复核结果。有效周期保留未签名行的草稿。
const refreshPqcReviewsOnReturn = async () => {
  const previousOrder = deviceState.selectedActiveOrder
  const orderId = previousOrder?.activeOrderId
  if (!isPqcMode.value || !previousOrder || !orderId || hasReturnNotification.value || payloadLoading.value) return
  const version = ++pqcPostSubmitSyncVersion
  const selection = activeOrderSelectionRequestId
  const sessionKey = approvalInvalidation.syncSession().key
  const isSelectionCurrent = () => version === pqcPostSubmitSyncVersion && route.path === frontlinePagePath &&
    approvalInvalidation.isCurrent(sessionKey) && selection === activeOrderSelectionRequestId
  const isCurrent = () => isSelectionCurrent() && deviceState.selectedActiveOrder?.activeOrderId === orderId
  try {
    const activeOrders = await loadFrontlinePqcActiveOrders(deviceState, isSelectionCurrent)
    if (!deviceState.selectedActiveOrder && isSelectionCurrent()) {
      clearUnavailablePqcActiveOrder(previousOrder, activeOrders)
      return
    }
    if (!isCurrent()) return
    if (!allSwitchablePqcProcessOptions.value.some(process =>
      process.pqcTaskOptions.some(task => task.taskStatus === 'SUBMITTED' || task.taskStatus === 'PENDING'))) return
    const processes = await ProFeedbackApi.getPqcProcesses(orderId, currentLoginUserId.value)
    if (!isCurrent() || payloadLoading.value || pqcActionInProgress.value) return
    const byId = new Map(processes.filter(process => process.activeOrderId === orderId)
      .flatMap(process => process.pqcTaskOptions).map(task => [task.pqcTaskId, task]))
    const returned = new Set<PqcTaskOptionSnapshot>()
    const refresh = (process: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO) => {
      if (!isFrontlinePqcProcess(process) || process.activeOrderId !== orderId) return process
      const tasks = process.pqcTaskOptions.map(task => {
        if (task.taskStatus !== 'SUBMITTED') return task
        const latest = byId.get(task.pqcTaskId)
        if (!latest || !task.submittedEventId || latest.submittedEventId !== task.submittedEventId) {
          throw new Error(`当前检验任务的提交记录已变化，请刷新订单。`)
        }
        if (latest.returnedSubmission && hasPqcTaskOptionSnapshot(latest)) returned.add(latest)
        return latest
      })
      return withPqcTaskOptions(process, tasks)
    }
    // 列表和当前工序在批量签名后是两份快照，全部核对成功再一起更新。
    const options = deviceState.processOptions.map(refresh)
    const selected = deviceState.selectedProcess && refresh(deviceState.selectedProcess)
    deviceState.processOptions = options
    deviceState.selectedProcess = selected
    applyPqcTaskLocks(orderId, byId)
    for (const task of returned) hydrateReturnedPqcTask(task)
    pqcPostSubmitSyncError.value = ''
  } catch (error) {
    if (isCurrent() && !clearInactivePqcOrder(error, orderId)) showFrontlineError(error)
  }
}

const refreshPqcActiveOrdersAndEnsureSelection = async () => {
  const epoch = initialHandoffEpoch
  const isCurrent = () => epoch === initialHandoffEpoch && route.path === frontlinePagePath
  if (!isCurrent()) return
  if (hasReturnNotification.value) return
  if (!isPqcMode.value) {
    return
  }
  if (pqcPatrolRoundCreating.value) return
  if (pqcActiveOrderRefreshPromise) {
    return pqcActiveOrderRefreshPromise
  }
  const refreshPromise = (async () => {
    if (hasInitialHandoffQuery.value) { await initializeInitialHandoffSelection(); return }
    if (route.query.returnTaskId !== undefined) { await initializePqcReturnedSelection(); return }
    const previousOrder = deviceState.selectedActiveOrder
    const selectionToken = deviceState.pqcActiveOrderSelectionRequestToken
    const allowInitialSelection = !pqcAutomaticOrderSelectionAttempted && !previousOrder
    pqcAutomaticOrderSelectionAttempted = true
    const activeOrders = await loadFrontlinePqcActiveOrders(deviceState, isCurrent)
    if (!isCurrent()) return
    if (previousOrder && !deviceState.selectedActiveOrder) {
      clearUnavailablePqcActiveOrder(previousOrder, activeOrders)
      return
    }
    if (selectionToken !== deviceState.pqcActiveOrderSelectionRequestToken ||
        deviceState.selectedActiveOrder?.activeOrderId !== previousOrder?.activeOrderId) return
    if (deviceState.selectedActiveOrder && !payloadLoading.value && !pqcActionInProgress.value) {
      const selected = deviceState.selectedProcess
      const activeOrder = deviceState.selectedActiveOrder
      const orderId = activeOrder.activeOrderId
      let loaded: FrontlinePqcProcessVO[]
      try {
        loaded = await ProFeedbackApi.getPqcProcesses(orderId, currentLoginUserId.value)
      } catch (error) {
        if (!isCurrent() || selectionToken !== deviceState.pqcActiveOrderSelectionRequestToken ||
            deviceState.selectedActiveOrder?.activeOrderId !== orderId) return
        if (clearInactivePqcOrder(error, orderId)) return
        throw error
      }
      if (!isCurrent() || selectionToken !== deviceState.pqcActiveOrderSelectionRequestToken ||
          deviceState.selectedActiveOrder?.activeOrderId !== orderId || deviceState.selectedProcess !== selected ||
          pqcPatrolRoundCreating.value || payloadLoading.value || pqcActionInProgress.value) return
      applyPqcTaskLocks(orderId, new Map(loaded.flatMap(process =>
        process.pqcTaskOptions.map(task => [task.pqcTaskId, task] as const))))
      const processes = selectInitialPqcTaskScope(loaded)
      deviceState.processOptions = processes
      if (isFrontlinePqcProcess(selected)) {
        const refreshed = processes.find(process => process.regulationVersionId === selected.regulationVersionId && process.qaProcessId === selected.qaProcessId)
        const task = activePqcTaskOption.value
        const updatedTask = refreshed?.pqcTaskOptions.find(row => row.pqcTaskId === task?.pqcTaskId)
        const sourceChanged = task?.taskStatus === 'PENDING' && updatedTask?.taskStatus === 'PENDING' &&
          task.quantitySourceEventId !== updatedTask.quantitySourceEventId
        if (sourceChanged && pqcTouchedTaskIds.has(task.pqcTaskId)) {
          showFrontlineError('订单已有新的检验提交。请重新加载页面后确认本次生产数量。')
          return
        }
        if (refreshed) {
          // 报工变化不改变按订单计算的抽样量。保留检验草稿，只刷新待签产量和已签提示。
          syncPqcReportedProduction(selected, refreshed)
          const latest = new Map(refreshed.pqcTaskOptions.map(option => [option.pqcTaskId, option]))
          const changed = selected.pqcTaskOptions.filter(option => {
            const current = latest.get(option.pqcTaskId)
            return !current || current.taskStatus !== option.taskStatus ||
              current.businessDate !== option.businessDate ||
              current.dailyProductionQuantity !== option.dailyProductionQuantity ||
              current.returnedSubmission?.row.rejectedReviewId !== option.returnedSubmission?.row.rejectedReviewId ||
              (sourceChanged && option.pqcTaskId === task?.pqcTaskId)
          })
          if (changed.length) {
            clearPqcLocalTaskData(changed.map(option => option.pqcTaskId))
            await handleSelectProcess(refreshed, false, undefined, true)
          } else if (refreshed.pqcTaskOptions.length !== selected.pqcTaskOptions.length) {
            deviceState.selectedProcess = refreshed
          }
        }
      }
    }
    if (allowInitialSelection && !deviceState.selectedActiveOrder) {
      const lastSelectedActiveOrderId = readLastSelectedPqcActiveOrderId(currentLoginUserId.value)
      const lastSelectedActiveOrder = activeOrders.find((order) =>
        order.activeOrderId === lastSelectedActiveOrderId && !order.readBlocked
      )
      if (lastSelectedActiveOrder) {
        await handleSelectActiveOrder(lastSelectedActiveOrder)
      }
    }
  })()
  pqcActiveOrderRefreshPromise = refreshPromise
  try {
    await refreshPromise
  } finally {
    if (pqcActiveOrderRefreshPromise === refreshPromise) pqcActiveOrderRefreshPromise = undefined
  }
}

const initializePqcReturnedSelection = async () => {
  clearFrontlineEntryState()
  const epoch = ++initialHandoffEpoch
  deviceState.selectedActiveOrder = undefined
  deviceState.selectedProcess = undefined
  clearPqcExecutionSelection()
  const activeOrders = await loadFrontlinePqcActiveOrders(deviceState, () => epoch === initialHandoffEpoch && route.path === frontlinePagePath)
  if (epoch !== initialHandoffEpoch) return
  const order = activeOrders.find(candidate => String(candidate.activeOrderId) === String(route.query.activeOrderId))
  if (!order || order.readBlocked) throw new Error('原退回检验订单不可填写，请重新打开订单。')
  const processes = await ProFeedbackApi.getPqcProcesses(order.activeOrderId, currentLoginUserId.value)
  if (epoch !== initialHandoffEpoch) return
  const findReturned = (options: FrontlinePqcProcessVO[]) => options.flatMap(process =>
    process.pqcTaskOptions.filter(option => option.returnedSubmission &&
      option.returnedSubmission.row.returnTaskId === route.query.returnTaskId &&
      String(option.returnedSubmission.row.eventId) === String(route.query.eventId) &&
      String(option.returnedSubmission.row.rejectedReviewId) === String(route.query.rejectedReviewId)
    ).map(option => ({ process, option })))
  const matches = findReturned(processes)
  if (matches.length !== 1) throw new Error('原检验已重新提交或退回轮次已变化，请从检验填报打开订单查看。')
  invalidateFrontlinePqcProcessCacheForActiveOrder(deviceState, order.activeOrderId)
  await handleSelectActiveOrder(order)
  if (epoch !== initialHandoffEpoch) return
  // 选单会重新读取任务，不能用选单前的退回快照重新开启已签名的表单。
  const current = findReturned(deviceState.processOptions.filter(isFrontlinePqcProcess))
  if (current.length !== 1 || current[0].option.pqcTaskId !== matches[0].option.pqcTaskId ||
      current[0].option.returnedSubmission?.row.expectedRevisionId !== matches[0].option.returnedSubmission?.row.expectedRevisionId) {
    throw new Error('原检验已重新提交或退回轮次已变化，请从检验填报打开订单查看。')
  }
  const { process, option } = current[0]
  if (option.inspectionType !== 'FINAL') {
    selectedPqcBusinessDate.value = option.businessDate
    setPqcDailyProcessSelectionFromTasks(option.businessDate, deviceState.processOptions.filter(isFrontlinePqcProcess))
  }
  selectedPqcInspectionRuleKey.value = option.inspectionRuleKey
  if (option.inspectionType === 'PATROL') selectedPqcPatrolRound.value = option.roundNo
  await handleSelectProcess(process, false, undefined, true)
  if (epoch !== initialHandoffEpoch) return
  applyPqcTaskOptionToDraft(option)
}

const clearFrontlineEntryState = () => {
  ++pqcPostSubmitSyncVersion
  pqcPostSubmitSyncError.value = ''
  selectedPqcBusinessDate.value = ''
  selectedPqcDailyProcessIds.value = new Set()
  clearFrontlineError()
  pqcActiveOrderRefreshPromise = undefined
  pqcAutomaticOrderSelectionAttempted = false
  deviceState.loadingActiveOrders = false
  deviceState.loadingProcesses = false
  deviceState.loadingEmployees = false
  deviceState.loadingTemplate = false
  ++initialHandoffEpoch
  ++activeOrderSelectionRequestId
  ++processSelectionRequestId
  ++productionEmployeeSelectionRequestId
  deviceState.productionActiveOrderSelectionRequestToken += 1
  deviceState.pqcActiveOrderSelectionRequestToken += 1
  deviceState.processSelectionRequestToken += 1
  deviceState.employeeSwitchRequestToken += 1
  deviceState.selectedActiveOrder = undefined
  deviceState.selectedProcess = undefined
  deviceState.selectedEmployee = undefined
  deviceState.processOptions = []
  deviceState.productionProcessOptions = []
  deviceState.activeOrderOptions = []
  deviceState.productionActiveOrdersLoaded = false
  deviceState.employeeOptions = []
  deviceState.runtimeConfig = undefined
  deviceState.template = undefined
  context.workOrderId = undefined
  context.routeId = undefined
  context.routeProcessId = undefined
  context.processId = undefined
  context.actualEmployeeId = undefined
  payloadPreview.value = undefined
  initialHandoffTask.value = undefined
  initialHandoffLoading.value = false
  initialHandoffInvalid.value = true
  clearPqcExecutionSelection()
  closePicker()
  cancelProductionFormalSubmitConfirmation()
  productionSignaturePassword.value = ''
  pqcSignaturePassword.value = ''
  pqcSignatureDialogVisible.value = false
  productionSubmitSuccessOpen.value = false
}

const initializeInitialHandoffSelection = async () => {
  clearFrontlineEntryState()
  deviceState.lastError = undefined
  resetProductionSubmissionDraft()
  const epoch = ++initialHandoffEpoch
  initialHandoffTask.value = undefined; initialHandoffPqcRound.value = undefined; initialHandoffLoading.value = true; initialHandoffInvalid.value = true
  deviceState.selectedActiveOrder = undefined; deviceState.selectedProcess = undefined; deviceState.selectedEmployee = undefined
  payloadPreview.value = undefined
  try {
    const id = route.query.handoffTaskId
    if (typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id)) throw new Error('交接任务身份无效。')
    const contextResult = await handoffNavigationContext(id)
    if (epoch !== initialHandoffEpoch) return
    const task = contextResult.task
    const target = resolveActiveOrderHandoffTarget({ actionUrl: task.actionUrl, handoffTaskId: task.id, handoffType: task.taskType, activeOrderId: task.activeOrderId })
    const expectedType = isPqcMode.value ? 'PQC_HANDOFF' : 'PRODUCTION_HANDOFF'
    if (!target || task.taskType !== expectedType || String(task.id) !== id || !contextResult.current
      || !contextResult.processable || task.status !== 'TODO' || route.query.handoffReadOnly !== undefined
      || Object.entries(target.query).some(([key,value]) => route.query[key] !== value)
      || Object.keys(route.query).some(key => !Object.hasOwn(target.query,key))
      || (isPqcMode.value ? task.sourceType !== 'PQC_INSPECTION_TASK' : task.sourceType !== 'ACTIVE_ORDER' || String(task.sourceId) !== String(task.activeOrderId)))
      throw new Error('交接入口已失效或与原任务、周期、来源和类型不一致，禁止打开其他工单。')
    const activeOrders = await (isPqcMode.value ? loadFrontlinePqcActiveOrders(deviceState, () => epoch === initialHandoffEpoch) : loadFrontlineProductionActiveOrders(deviceState, () => epoch === initialHandoffEpoch))
    if (epoch !== initialHandoffEpoch) return
    const matches = activeOrders.filter(order => String(order.activeOrderId) === String(task.activeOrderId) && String(order.workOrderId) === String(task.workOrderId))
    if (matches.length !== 1 || matches[0].readBlocked) throw new Error('原交接活跃周期不在本人正式可填写订单中。')
    initialHandoffTask.value = task
    const activeOrder = matches[0]
    applyActiveOrderToContext(activeOrder); employeeTemplateCode.value = undefined
    if (!isPqcMode.value) {
      const processes = await selectFrontlineProductionActiveOrder(deviceState,activeOrder)
      if (epoch !== initialHandoffEpoch) return
      // A production-ready handoff belongs to the whole cycle. Start at its formal route's first step.
      if (!processes.length || processes.some(process => String(process.activeOrderId) !== String(task.activeOrderId))) throw new Error('原交接周期缺少准确正式工序。')
      await handleSelectProcess(processes[0])
    } else {
      clearPqcExecutionSelection()
      const processes = await selectFrontlinePqcActiveOrder(deviceState,activeOrder,currentLoginUserId.value)
      if (epoch !== initialHandoffEpoch) return
      const exact = processes.flatMap(process => process.pqcTaskOptions.filter(option => hasPqcTaskOptionSnapshot(option) && String(option.pqcTaskId) === String(task.sourceId)).map(option => ({process,option})))
      if (exact.length !== 1 || String(exact[0].process.activeOrderId) !== String(task.activeOrderId)) throw new Error('原交接PQC任务不在该周期正式可执行工序中。')
      const {process,option} = exact[0]
      if (option.inspectionType !== 'FINAL') {
        selectedPqcBusinessDate.value = option.businessDate
        setPqcDailyProcessSelectionFromTasks(option.businessDate, processes)
      }
      initialHandoffPqcRound.value = { inspectionType: option.inspectionType, roundNo: option.roundNo }
      selectedPqcInspectionRuleKey.value = option.inspectionRuleKey
      await selectFrontlinePqcProcess(deviceState,process)
      if (epoch !== initialHandoffEpoch) return
      applyProcessToContext(process); applyPqcTaskOptionToDraft(option)
      const employee = findCurrentLoginEmployee()
      if (!employee) throw new Error('原交接PQC任务缺少本人正式填写人员。')
      await handleSelectEmployee(employee)
    }
    if (epoch !== initialHandoffEpoch) return
    const currentSelection = deviceState
    if (String(currentSelection.selectedActiveOrder?.activeOrderId) !== String(task.activeOrderId)
      || !currentSelection.selectedProcess || !currentSelection.selectedEmployee
      || (isPqcMode.value && String(activePqcTaskOptionId.value) !== String(task.sourceId))) throw new Error('原交接定位未完成，禁止提交。')
    initialHandoffInvalid.value = false
    return epoch
  } catch (error) {
    if (epoch === initialHandoffEpoch) {
      clearFrontlineEntryState()
      resetProductionSubmissionDraft()
      showFrontlineError(error)
    }
  } finally { if (epoch === initialHandoffEpoch) initialHandoffLoading.value = false }
}
// 重算会改变可填物料。命中同一生产订单时，返回缓存页须走完整初始化，不能只查退回记录。
const { emitter: outputRuleEvents } = useEmitt()
const invalidateRecalculatedOrder = (orderId: unknown) => {
  if (!isPqcMode.value && deviceState.selectedActiveOrder &&
    String(deviceState.selectedActiveOrder.activeOrderId) === orderId) {
    // 重算不改变工序 ID，旧物料和员工快照仍会命中同一个缓存键。
    // 先作废在途请求，防止预加载在切回前把旧配置写回来。
    ++deviceState.productionActiveOrderSelectionRequestToken
    ++deviceState.processSelectionRequestToken
    ++deviceState.employeeSwitchRequestToken
    deviceState.productionRuntimeCache = { runtimeConfigByProcessKey: {}, employeeSwitchByKey: {} }
    deactivatedPqcRouteFullPath = undefined
  }
}
outputRuleEvents.on(MES_OUTPUT_RULES_RECALCULATED, invalidateRecalculatedOrder)
onBeforeUnmount(() => outputRuleEvents.off(MES_OUTPUT_RULES_RECALCULATED, invalidateRecalculatedOrder))

watch(() => [route.path, JSON.stringify(route.query)], async () => {
  if (!initialHandoffPageMounted) return
  if (route.path !== frontlinePagePath) return
  if (deactivatedPqcRouteFullPath !== undefined) {
    const returnedToSamePage = deactivatedPqcRouteFullPath === route.fullPath
    deactivatedPqcRouteFullPath = undefined
    if (returnedToSamePage) {
      if (isPqcMode.value) await refreshPqcReviewsOnReturn()
      else if (!hasReturnNotification.value && !hasInitialHandoffQuery.value) {
        await loadLeaderReturns('refresh')
      }
      return
    }
  }
  // 已提交的退回入口仅清除旧查询参数，保留当前订单、日期及工序供自动前进。
  if (pqcSuccessfulReturnCleanup.value && Object.keys(route.query).length === 0) return
  if (hasReturnNotification.value) { clearFrontlineEntryState(); return }
  if (isPqcMode.value && route.query.returnTaskId !== undefined) {
    const pending = initializePqcReturnedSelection()
    const epoch = initialHandoffEpoch
    try { await pending } catch (error) {
      if (epoch === initialHandoffEpoch && route.path === frontlinePagePath) showFrontlineError(error)
    }
    return
  }
  if (hasInitialHandoffQuery.value) await initializeInitialHandoffSelection()
  else {
    clearFrontlineEntryState()
    deviceState.lastError = undefined
    resetProductionSubmissionDraft()
    initialHandoffInvalid.value = false
    hydrateContextFromRoute()
    const epoch = initialHandoffEpoch
    try {
      if (isPqcMode.value) await refreshPqcActiveOrdersAndEnsureSelection()
      else {
        await initializeProductionSelection()
      }
    } catch (error) { if (epoch === initialHandoffEpoch && route.path === frontlinePagePath) showFrontlineError(error) }
  }
})

const handlePqcForegroundRefresh = () => {
  if (!isPqcMode.value || (document.visibilityState && document.visibilityState !== 'visible')) {
    return
  }
  const pending = refreshPqcActiveOrdersAndEnsureSelection()
  const epoch = initialHandoffEpoch
  pending.catch(error => {
    if (epoch === initialHandoffEpoch && route.path === frontlinePagePath) showFrontlineError(error)
  })
}

onMounted(async () => {
  if (isPqcMode.value) pqcLockTimer = window.setInterval(pollPqcTaskLocks, 15000)
  if (hasReturnNotification.value) clearFrontlineEntryState()
  let epoch = initialHandoffEpoch
  const isCurrent = () => epoch === initialHandoffEpoch && route.path === frontlinePagePath
  document.addEventListener('fullscreenchange', syncPqcFullscreenState)
  document.addEventListener('visibilitychange', handlePqcForegroundRefresh)
  document.addEventListener('visibilitychange', refreshProductionReturnsOnFocus)
  window.addEventListener('resize', scheduleProductionViewportScaleUpdate)
  window.visualViewport?.addEventListener('resize', scheduleProductionViewportScaleUpdate)
  window.addEventListener('focus', handlePqcForegroundRefresh)
  window.addEventListener('focus', refreshProductionReturnsOnFocus)
  window.addEventListener('beforeunload', handlePqcBeforeUnload)
  try {
    if (typeof ResizeObserver !== 'function') {
      throw new Error('当前浏览器不支持一线填写页面缩放观察。')
    }
    productionViewportResizeObserver = new ResizeObserver(scheduleProductionViewportScaleUpdate)
    if (frontlinePanelRef.value) {
      productionViewportResizeObserver.observe(frontlinePanelRef.value)
    }
    syncPqcFullscreenState()
    initialHandoffPageMounted = true
    if (!hasInitialHandoffQuery.value && !hasReturnNotification.value) hydrateContextFromRoute()
    const catalogRequest = FrontlineTemplateApi.getCatalog()
    if (hasReturnNotification.value) {
      const loadedCatalog = await catalogRequest
      if (!isCurrent()) return
      catalog.value = loadedCatalog
      return
    }
    if (hasInitialHandoffQuery.value) {
      const loadedCatalog = await catalogRequest
      if (!isCurrent()) return
      catalog.value = loadedCatalog
      const pending = initializeInitialHandoffSelection()
      epoch = initialHandoffEpoch
      const initializedEpoch = await pending
      if (initializedEpoch !== initialHandoffEpoch || route.path !== frontlinePagePath) return
      Object.assign(draft.fieldValues,isPqcMode.value ? buildPqcFieldValues() : buildProductionFieldValues())
      return
    }
    if (isPqcMode.value) {
      const loadedCatalog = await catalogRequest
      if (!isCurrent()) return
      catalog.value = loadedCatalog
      const pending = refreshPqcActiveOrdersAndEnsureSelection()
      epoch = initialHandoffEpoch
      await pending
      if (!isCurrent()) return
      Object.assign(draft.fieldValues, buildPqcFieldValues())
      return
    }
    const [loadedCatalog] = await Promise.all([
      catalogRequest,
      initializeProductionSelection()
    ])
    if (!isCurrent()) return
    catalog.value = loadedCatalog
    Object.assign(draft.fieldValues, buildProductionFieldValues())
  } catch (error) {
    if (!isCurrent()) return
    // Catalog failures occur before the order query; keep them visible in the order picker.
    const loadErrorMessage = resolveErrorMessage(error, '页面加载失败')
    if (isPqcMode.value) deviceState.lastError = loadErrorMessage
    showFrontlineError(loadErrorMessage)
  } finally {
    frontlineInitializing.value = false
  }
})

onUnmounted(() => {
  releaseProductionSopPreview()
  clearFrontlineEntryState()
  initialHandoffPageMounted = false
  resolveProductionFormalSubmitConfirmation(false)
  closeProductionSubmitSuccessDialog()
  document.removeEventListener('fullscreenchange', syncPqcFullscreenState)
  document.removeEventListener('visibilitychange', handlePqcForegroundRefresh)
  document.removeEventListener('visibilitychange', refreshProductionReturnsOnFocus)
  window.removeEventListener('resize', scheduleProductionViewportScaleUpdate)
  window.visualViewport?.removeEventListener('resize', scheduleProductionViewportScaleUpdate)
  window.removeEventListener('focus', handlePqcForegroundRefresh)
  window.removeEventListener('focus', refreshProductionReturnsOnFocus)
  ++returnReadVersion
  window.removeEventListener('beforeunload', handlePqcBeforeUnload)
  if (productionViewportScaleFrame !== undefined) {
    window.cancelAnimationFrame(productionViewportScaleFrame)
    productionViewportScaleFrame = undefined
  }
  if (productionViewportResizeObserver) {
    productionViewportResizeObserver.disconnect()
    productionViewportResizeObserver = undefined
  }
})
</script>

<style scoped lang="scss">
@use "./frontlineFixedTemplate.scss";

.frontline-internal-process {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 18px;
  font-weight: 600;

  select {
    flex: 1;
    min-width: 0;
    min-height: 44px;
    padding: 0 10px;
    font: inherit;
    color: var(--frontline-ink);
    background: white;
    border: 1px solid #88aca9;
    border-radius: 8px;
  }
}

.frontline-production-material-scope {
  display: grid;
  flex: none;
  gap: 10px;
  margin-bottom: 16px;
  font-size: 18px;
}

.frontline-production-material-scope select {
  min-height: 44px;
  width: 100%;
  padding: 8px 12px;
  border: 1px solid #a9bcb1;
  border-radius: 8px;
  background: #fff;
  font: inherit;
}

.frontline-production-order-summary__code {
  white-space: normal;
  overflow-wrap: anywhere;
}

.frontline-operator-panel.is-pqc-mode {
  display: block;
  width: 100%;
  min-height: 0;
  padding: 0;
  overflow: visible;
  background: #f5f7fa;
  color: var(--el-text-color-primary);
}

.frontline-pqc-stage {
  width: 100%;
  height: auto;
  min-height: 0;
  max-width: none;
}

.frontline-pqc-stage .frontline-operator-screen.is-pqc {
  position: relative;
  inset: auto;
  display: block;
  width: 100%;
  height: auto;
  min-height: 0;
  max-width: none;
  margin: 0;
  padding: 0;
  overflow: visible;
  border-radius: 0;
  box-shadow: none;
  transform: none;
  background: transparent;
  grid-template-rows: none;
}

.frontline-pqc-page-toolbar {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  min-width: 0;
  margin-bottom: 16px;
  padding: 8px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
}

.frontline-pqc-context-form,
.frontline-pqc-batch-signature-actions {
  flex: 1 1 0;
  min-width: fit-content;
}

.frontline-pqc-context-form {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 20px;
}

.frontline-pqc-context-form .el-form-item {
  margin-right: 0;
}

.pqc-order-value {
  max-width: min(18vw, 260px);
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.frontline-pqc-page-toolbar .el-form-item,
.frontline-pqc-date-toolbar .el-form-item,
.frontline-pqc-quantity-toolbar .el-form-item {
  margin-bottom: 0;
}

.frontline-pqc-batch-signature-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;
  margin-left: auto;
}

.frontline-pqc-batch-signature-count {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.frontline-pqc-process-context {
  display: flex;
  align-items: center;
  gap: 6px;
}

.frontline-operator-screen.is-pqc .frontline-operator-main.is-pqc.frontline-pqc-admin-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  grid-template-rows: none;
  align-content: start;
  gap: 16px;
  min-height: 0;
}

.frontline-operator-screen.is-pqc .frontline-pqc-admin-layout .frontline-work-panel {
  display: flex;
  flex-direction: column;
  align-content: stretch;
  gap: 16px;
  min-height: 0;
  padding: 16px;
  overflow: visible;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
  box-shadow: none;
  color: var(--el-text-color-primary);
}

.frontline-pqc-admin-panel-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.frontline-pqc-admin-panel-heading h2 {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 600;
  line-height: 1.5;
}

.frontline-pqc-setup-collapse {
  width: 100%;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
}

.frontline-pqc-setup-collapse :deep(.el-collapse-item__header) {
  min-height: 44px;
  height: auto;
  padding: 0 14px;
  border: 0;
  color: var(--el-text-color-primary);
  font-size: 14px;
  line-height: 1.5;
}

.frontline-pqc-setup-collapse :deep(.el-collapse-item__wrap) {
  border: 0;
}

.frontline-pqc-setup-collapse :deep(.el-collapse-item__content) {
  display: grid;
  gap: 12px;
  padding: 0 12px 12px;
}

.frontline-pqc-setup-summary {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.frontline-pqc-setup-summary span {
  overflow: hidden;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.frontline-pqc-admin-panel-heading p {
  margin: 4px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.5;
}

.frontline-pqc-date-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
}

.frontline-pqc-date-toolbar input,
.frontline-pqc-quantity-toolbar input,
.frontline-pqc-table-input,
.frontline-pqc-table-select {
  box-sizing: border-box;
  min-height: 32px;
  padding: 4px 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  font: inherit;
}

.frontline-pqc-validation-cell--missing {
  border-radius: 4px;
  outline: 2px solid transparent;
  outline-offset: -2px;
  animation: frontline-pqc-validation-cell-blink 0.75s ease-in-out 3;
}

@keyframes frontline-pqc-validation-cell-blink {
  0%,
  100% {
    outline-color: transparent;
  }

  50% {
    outline-color: rgb(245 108 108 / 85%);
  }
}

@media (prefers-reduced-motion: reduce) {
  .frontline-pqc-validation-cell--missing {
    animation-duration: 0.01ms;
    animation-iteration-count: 1;
  }
}

.frontline-pqc-quantity-cell {
  display: flex;
  flex-direction: column;
  width: 100%;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.frontline-pqc-minimum {
  color: var(--el-text-color-regular);
  line-height: 1.4;
  white-space: normal;

  &.is-invalid {
    color: var(--el-color-danger);
    font-weight: 600;
  }
}

.frontline-pqc-signature-quantities {
  max-height: 24vh;
  overflow-y: auto;
  line-height: 1.6;
}

.frontline-pqc-quantity-input {
  width: min(100%, 66px);
  margin: 0 auto;
  text-align: center;
  appearance: textfield;

  &:invalid {
    border-color: var(--el-color-danger);
  }

  &::-webkit-inner-spin-button,
  &::-webkit-outer-spin-button {
    appearance: none;
    margin: 0;
  }
}

.frontline-pqc-toolbar-hint,
.frontline-pqc-selection-count {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.frontline-pqc-selection-count {
  margin: 0;
}

.frontline-pqc-quantity-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
}

.frontline-pqc-quantity-toolbar .el-form-item__content {
  display: flex;
  align-items: center;
  gap: 4px;
}

.frontline-pqc-quantity-toolbar input {
  width: 96px;
}

.frontline-pqc-method-cell,
.frontline-pqc-equipment-cell {
  display: grid;
  justify-items: start;
  gap: 6px;
}

.frontline-pqc-result-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
}

.frontline-pqc-method-cell[data-pqc-method-single-line] {
  display: block;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--el-color-primary);
  font: inherit;
  text-align: left;
  cursor: pointer;
  width: 100%;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.frontline-pqc-process-item-cell {
  display: grid;
  justify-items: start;
  gap: 4px;
}

.frontline-pqc-inspection-mode-cell {
  justify-items: center;
}

.frontline-pqc-method-cell span + span,
.frontline-pqc-result-cell small,
.frontline-pqc-equipment-cell small {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.frontline-pqc-row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.frontline-pqc-numeric-actions {
  margin-top: 8px;
}

.frontline-pqc-inline-numeric-entry {
  width: min(680px, 78vw);
  max-width: 100%;
  margin-top: 8px;
  padding: 10px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  background: var(--el-fill-color-lighter);
}

.frontline-pqc-inline-numeric-entry :deep(.numeric-entry) {
  max-height: 330px;
}

.frontline-pqc-submitted-values {
  max-width: 520px;
  max-height: 110px;
  overflow: auto;
  color: var(--el-text-color-regular);
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.frontline-pqc-result-detail-dialog {
  position: absolute;
  inset: 0;
  z-index: 80;
  display: grid;
  grid-template-rows: minmax(0, 1fr);
  place-items: center;
  padding: 24px;
  background: rgb(20 31 25 / 42%);
}

.frontline-pqc-result-detail__panel {
  display: flex;
  flex-direction: column;
  width: min(1120px, 100%);
  max-height: min(100%, calc(100vh - 88px));
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
  box-shadow: 0 12px 32px rgb(20 31 25 / 20%);
}

.frontline-pqc-result-detail__header {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  background: var(--el-fill-color-light);
}

.frontline-pqc-result-detail__eyebrow {
  color: var(--el-color-primary);
  font-size: 12px;
  line-height: 1.4;
}

.frontline-pqc-result-detail__header h3 {
  margin: 2px 0 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 600;
  line-height: 1.5;
}

.frontline-pqc-result-detail__context {
  margin: 2px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.frontline-pqc-result-detail__close {
  display: grid;
  flex: 0 0 auto;
  width: 32px;
  height: 32px;
  place-items: center;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
  color: var(--el-text-color-regular);
  font: inherit;
  font-size: 18px;
  cursor: pointer;
}

.frontline-pqc-result-detail__close:hover {
  border-color: var(--el-color-primary-light-5);
  color: var(--el-color-primary);
}

.frontline-pqc-result-detail__samples {
  min-height: 0;
  max-height: min(60vh, 560px);
  padding: 16px 20px;
  overflow: auto;
}

.frontline-pqc-result-detail__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 8px;
  width: 100%;
  font-size: 14px;
}

.frontline-pqc-result-detail__sample {
  display: flex;
  min-width: 0;
  min-height: 44px;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 7px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  background: var(--el-bg-color);
}

.frontline-pqc-result-detail__sample-label {
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}

.frontline-pqc-result-detail__sample strong {
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
  text-align: right;
}

.frontline-pqc-result-detail__input {
  width: min(110px, 55%);
  text-align: center;
}

.frontline-pqc-result-detail__empty {
  grid-column: 1 / -1;
  margin: 0;
  padding: 24px 12px;
  border: 1px solid var(--el-border-color-lighter);
  color: var(--el-text-color-secondary);
  text-align: center;
}
.frontline-pqc-result-detail__bulk-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-start;
  gap: 8px;
  padding: 0 20px 12px;
}

.frontline-pqc-result-detail__empty {
  display: block;
  padding: 24px 12px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.frontline-pqc-result-detail__footer {
  display: flex;
  flex-shrink: 0;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 20px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.frontline-pqc-result-detail__footer :deep(.el-button) {
  min-height: 32px;
  margin-left: 0;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 400;
}

@media (max-width: 768px) {
  .frontline-pqc-result-detail-dialog {
    padding: 12px;
  }

  .frontline-pqc-result-detail__panel {
    max-height: calc(100vh - 24px);
  }

  .frontline-pqc-result-detail__header {
    padding: 10px 12px;
  }

  .frontline-pqc-result-detail__samples {
    padding: 12px;
  }

  .frontline-pqc-result-detail__footer {
    padding: 10px 12px;
  }
}

.with-production-notice { height: auto; }
.pqc-production-notice {
  display: block;
  margin-top: 3px;
  font-size: 12px;
  font-weight: 400;
  line-height: 16px;
  color: var(--el-text-color-secondary);
  text-align: left;
}
.pqc-time-warning {
  color: var(--el-color-danger);
}

.frontline-pqc-table-subtext {
  display: block;
  margin-top: 3px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.frontline-pqc-rejection-reason {
  color: var(--el-color-danger);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.frontline-pqc-admin-layout :deep(.el-table) {
  width: 100%;
  font-size: 14px;
}

.frontline-pqc-admin-layout :deep(.el-table th.el-table__cell) {
  background: var(--el-fill-color-light);
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.frontline-pqc-admin-layout :deep(.pqc-inspection-selector__types) {
  grid-auto-columns: minmax(0, 1fr);
  gap: 8px;
}

.frontline-pqc-admin-layout :deep(.pqc-inspection-selector__type > button) {
  min-height: 40px;
  padding: 6px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 500;
}

.frontline-pqc-admin-layout :deep(.pqc-inspection-selector__type > button.active) {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary);
  color: #fff;
}

.frontline-pqc-admin-layout :deep(.pqc-inspection-selector__type.is-complete > button:not(.active)) {
  border-color: var(--el-color-success-light-5);
  color: var(--el-color-success);
}

@media (max-width: 768px) {
  .frontline-pqc-date-toolbar,
  .frontline-pqc-quantity-toolbar {
    align-items: flex-start;
  }

  .frontline-pqc-process-context {
    flex-wrap: wrap;
  }

  .frontline-operator-screen.is-pqc .frontline-pqc-admin-layout .frontline-work-panel {
    padding: 12px;
  }
}


</style>

<style scoped>
.pqc-pending-result-summary { align-self: start; margin: 12px 0 0; padding: 16px 20px; border: 1px solid #b8c9be; border-radius: 10px; color: #20352b; font-size: 28px; line-height: 1.6; }
.frontline-pqc-review-summary { display: flex; flex-direction: column; gap: 6px; padding: 12px; margin-bottom: 12px; border: 1px solid #b8c9be; border-radius: 10px; color: #20352b; font-size: 15px; line-height: 1.5; overflow-wrap: anywhere; }
.pqc-round-operation-dialog p { font-size: 16px; line-height: 1.6; }
.pqc-round-operation-dialog label { display: block; font-size: 17px; margin: 16px 0; }
.pqc-round-operation-dialog select { display: block; box-sizing: border-box; width: 100%; padding: 12px; margin-top: 8px; border: 1px solid #a9bcb1; border-radius: 8px; font: inherit; }
.pqc-round-operation-error { color: #b42318; }
.frontline-pqc-daily-record { display: grid; gap: 14px; padding: 16px; border: 1px solid #b8c9be; border-radius: 12px; background: #fff; }
.frontline-pqc-daily-record__current { margin: 0; color: #20352b; font-size: 15px; font-weight: 700; }
.frontline-pqc-daily-record__toolbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; font-size: 18px; font-weight: 700; }
.frontline-pqc-daily-record__toolbar label { display: flex; align-items: center; gap: 10px; }
.frontline-pqc-daily-record__toolbar input { min-height: 42px; padding: 6px 10px; border: 1px solid #a9bcb1; border-radius: 8px; font: inherit; }
.frontline-pqc-daily-record__toolbar span { color: #52665a; font-size: 15px; font-weight: 500; }
.frontline-pqc-daily-record__processes { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 8px; }
.frontline-pqc-daily-record__processes label { display: flex; align-items: center; gap: 8px; min-height: 44px; padding: 6px 10px; border: 1px solid #d7e0da; border-radius: 8px; background: #f8faf8; font-size: 15px; }
.frontline-pqc-daily-record__processes input { width: 18px; height: 18px; accent-color: #128260; }
.frontline-pqc-daily-record__processes small { margin-left: auto; color: #527062; font-size: 12px; white-space: nowrap; }
.frontline-pqc-daily-record__create { justify-self: start; min-height: 44px; padding: 8px 18px; border: 1px solid #128260; border-radius: 8px; background: #128260; color: #fff; font: inherit; font-weight: 700; cursor: pointer; }
.frontline-pqc-daily-record__create:disabled { opacity: .5; cursor: not-allowed; }
.frontline-pqc-daily-record__table { width: 100%; border-collapse: collapse; font-size: 15px; }
.frontline-pqc-daily-record__table th, .frontline-pqc-daily-record__table td { padding: 9px 12px; border: 1px solid #c8d4cc; text-align: left; }
.frontline-pqc-daily-record__table thead th { background: #edf3ef; }
.frontline-pqc-daily-record__table tbody th { background: #f8faf8; }
.frontline-pqc-daily-record__table tbody th button { padding: 0; border: 0; background: transparent; color: #20352b; font: inherit; font-weight: 700; text-align: left; cursor: pointer; }
.frontline-pqc-daily-record__table tbody th button:disabled { cursor: not-allowed; opacity: .6; }
@media (max-width: 640px) {
  .frontline-pqc-daily-record__table th, .frontline-pqc-daily-record__table td { padding: 7px 6px; font-size: 13px; }
}
</style>
