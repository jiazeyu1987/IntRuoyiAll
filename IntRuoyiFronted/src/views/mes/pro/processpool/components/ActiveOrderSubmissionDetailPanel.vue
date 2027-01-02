<template>
  <div
    v-loading="loading"
    class="team-leader-workbench__active-order-detail"
    :class="{
      'is-embedded': embedded,
      'is-single-mode': displayMode !== 'full',
      'is-source-detail-record': recordScope === 'FORMAL_BATCH_SOURCE_DETAIL'
    }"
    :data-active-order-detail-record-scope="recordScope"
  >
    <el-alert
      v-if="error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
      data-team-leader-active-order-detail-error
    >
      <template #default>
        <el-button link type="primary" @click="$emit('retry')">重新加载</el-button>
      </template>
    </el-alert>
    <template v-else-if="detail">
      <el-tabs
        v-model="activeTab"
        @update:model-value="rememberDetailTab"
        data-team-leader-active-order-detail-main-tabs
        class="team-leader-workbench__active-order-detail-tabs"
      >
        <el-tab-pane
          v-if="showSummaryTab"
          label="总表"
          name="summary"
          data-active-order-summary-tab
        >
          <section class="team-leader-workbench__active-order-summary">
            <table
              class="team-leader-workbench__active-order-summary-table"
              data-active-order-summary-product-table
            >
              <tbody>
                <tr>
                  <th colspan="4" class="team-leader-workbench__active-order-summary-title">
                    产品信息
                  </th>
                </tr>
                <tr>
                  <th>产品名称</th>
                  <td>{{ activeOrderWorkOrderDisplay.productName }}</td>
                  <th>型号规格</th>
                  <td>{{ activeOrderWorkOrderDisplay.productSpecification }}</td>
                </tr>
                <tr>
                  <th>生产批号</th>
                  <td><ProductionBatchCodeLink :code="activeOrderWorkOrderDisplay.batchCode" /></td>
                  <th>生产数量（支）</th>
                  <td>{{ displayDecimal(activeOrderWorkOrderDisplay.quantity) }}</td>
                </tr>
                <tr>
                  <th>生产指令</th>
                  <td>{{ activeOrderWorkOrderDisplay.demandBillNo }}</td>
                  <th>生产订单号</th>
                  <td><WorkOrderCodeLink :code="activeOrderWorkOrderDisplay.workOrderCode" /></td>
                </tr>
                <tr>
                  <th>图号</th>
                  <td>{{ activeOrderWorkOrderDisplay.drawingNumber }}</td>
                  <th>生产周期</th>
                  <td>{{ summaryProductionCycleText }}</td>
                </tr>
              </tbody>
            </table>

            <table
              class="team-leader-workbench__active-order-summary-table"
              data-active-order-summary-material-batches-table
            >
              <tbody>
                <tr>
                  <th colspan="6" class="team-leader-workbench__active-order-summary-title">
                    生产零配件批号信息
                  </th>
                </tr>
                <tr v-if="detail.reviewPickTrace" data-ncr-pick-summary-note>
                  <td colspan="6">{{ businessDisplayText(detail.reviewPickTrace.note) }}</td>
                </tr>
                <tr>
                  <th>物料编码</th>
                  <th>物料名称</th>
                  <th>物料批号</th>
                  <th>物料编码</th>
                  <th>物料名称</th>
                  <th>物料批号</th>
                </tr>
                <tr
                  v-for="pair in summaryPickListMaterialPairs"
                  :key="pair.key"
                >
                  <td><MaterialCodeLink v-bind="inputMaterialCodeProps(pair.left)" :empty-text="blankSummaryField" /></td>
                  <td>{{ pair.left?.materialName || blankSummaryField }}</td>
                  <td>{{ formatSummaryMaterialBatchCodes(pair.left) }}</td>
                  <td><MaterialCodeLink v-bind="inputMaterialCodeProps(pair.right)" :empty-text="blankSummaryField" /></td>
                  <td>{{ pair.right?.materialName || blankSummaryField }}</td>
                  <td>{{ formatSummaryMaterialBatchCodes(pair.right) }}</td>
                </tr>
                <tr v-if="!summaryPickListMaterialPairs.length">
                  <td colspan="6">尚未关联正式领料明细</td>
                </tr>
              </tbody>
            </table>

            <section v-if="lotTraces.length" class="lot-lookup" data-replacement-lookup>
              <div class="lot-lookup__header">
                <strong>物料与批号对照{{ detail.completionPickSnapshotPresent ? '' : '（预览）' }}</strong>
                <el-input
                  v-model="lotQuery"
                  clearable
                  size="small"
                  aria-label="查询物料编码或批号"
                  placeholder="输入完整物料编码或批号，双向查询"
                />
              </div>
              <table class="team-leader-workbench__active-order-summary-table">
                <colgroup>
                  <col style="width: 12%" /><col style="width: 16%" /><col style="width: 13%" />
                  <col style="width: 17%" /><col style="width: 26%" /><col style="width: 16%" />
                </colgroup>
                <thead>
                  <tr>
                    <th>工序</th><th>实际物料编码</th><th>原批号</th>
                    <th>工艺物料编码</th><th>映射批号（仅对照）</th><th>来源单据</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(line, index) in matchingLots" :key="index">
                    <td>{{ line.process }}</td>
                    <td>{{ line.actualCode }}</td>
                    <td>{{ line.lot?.trim() || (line.itemId == null ? '—' : '缺少批号') }}</td>
                    <td>{{ line.inputCode }}</td>
                    <td>{{ line.mappedLot || '—' }}</td>
                    <td>{{ line.itemId == null ? '未匹配领料' : line.source + ' · ' + line.billNo }}</td>
                  </tr>
                  <tr v-if="!matchingLots.length"><td colspan="6">本工单没有匹配的物料编码或批号</td></tr>
                </tbody>
              </table>
            </section>

            <table
              class="team-leader-workbench__active-order-summary-table"
              data-active-order-summary-process-personnel-table
            >
              <tbody>
                <tr>
                  <th>工序名称</th>
                  <th>报工总数量（支）</th>
                  <th>操作人员</th>
                  <th>装配日期</th>
                  <th>工序名称</th>
                  <th>报工总数量（支）</th>
                  <th>操作人员</th>
                  <th>装配日期</th>
                </tr>
                <tr
                  v-for="pair in summaryProcessPersonnelPairs"
                  :key="pair.key"
                >
                  <td>{{ pair.left?.processName || blankSummaryField }}</td>
                  <td data-active-order-summary-process-reported-quantity>
                    {{ pair.left?.submittedQuantityText ?? blankSummaryField }}
                    <div v-for="line in pair.left?.reviewQuantityLines" :key="line">{{ line }}</div>
                  </td>
                  <td>
                    <button
                      type="button"
                      class="team-leader-workbench__signature-link"
                      data-active-order-summary-process-operator-signature
                      :disabled="!pair.left?.signature?.signatureId"
                      @click="openActiveOrderSignatureRecord(pair.left?.signature)"
                    >
                      {{ pair.left?.operatorText || blankSummaryField }}
                    </button>
                  </td>
                  <td>
                    <button
                      type="button"
                      class="team-leader-workbench__signature-link"
                      data-active-order-summary-process-assembly-date-signature
                      :disabled="!pair.left?.signature?.signatureId"
                      @click="openActiveOrderSignatureRecord(pair.left?.signature)"
                    >
                      {{ pair.left?.assemblyDateText || blankSummaryField }}
                    </button>
                  </td>
                  <td>{{ pair.right?.processName || blankSummaryField }}</td>
                  <td data-active-order-summary-process-reported-quantity>
                    {{ pair.right?.submittedQuantityText ?? blankSummaryField }}
                    <div v-for="line in pair.right?.reviewQuantityLines" :key="line">{{ line }}</div>
                  </td>
                  <td>
                    <button
                      type="button"
                      class="team-leader-workbench__signature-link"
                      data-active-order-summary-process-operator-signature
                      :disabled="!pair.right?.signature?.signatureId"
                      @click="openActiveOrderSignatureRecord(pair.right?.signature)"
                    >
                      {{ pair.right?.operatorText || blankSummaryField }}
                    </button>
                  </td>
                  <td>
                    <button
                      type="button"
                      class="team-leader-workbench__signature-link"
                      data-active-order-summary-process-assembly-date-signature
                      :disabled="!pair.right?.signature?.signatureId"
                      @click="openActiveOrderSignatureRecord(pair.right?.signature)"
                    >
                      {{ pair.right?.assemblyDateText || blankSummaryField }}
                    </button>
                  </td>
                </tr>
                <tr v-if="!summaryProcessPersonnelPairs.length">
                  <td colspan="8">{{ blankSummaryField }}</td>
                </tr>
              </tbody>
            </table>

            <table
              v-if="summaryPqcProductionRelease"
              class="team-leader-workbench__active-order-summary-table"
              data-active-order-summary-pqc-release-table
            >
              <tbody>
                <tr>
                  <th colspan="4" class="team-leader-workbench__active-order-summary-title">
                    PQC生产放行
                  </th>
                </tr>
                <tr>
                  <th>生产放行状态</th>
                  <td>{{ summaryPqcProductionRelease.statusLabel }}</td>
                  <th>生产放行电子签名</th>
                  <td>
                    <el-button
                      link
                      type="primary"
                      class="team-leader-workbench__signature-link"
                      data-active-order-summary-pqc-release-signature
                      :disabled="!summaryPqcProductionRelease.signature?.signatureId"
                      @click="openActiveOrderSignatureRecord(summaryPqcProductionRelease.signature)"
                    >
                      {{ formatActiveOrderSignatureCellText(summaryPqcProductionRelease.signature) }}
                    </el-button>
                  </td>
                </tr>
              </tbody>
            </table>

            <table
              v-if="summaryMarketRelease"
              class="team-leader-workbench__active-order-summary-table"
              data-active-order-summary-market-release-table
            >
              <tbody>
                <tr>
                  <th colspan="4" class="team-leader-workbench__active-order-summary-title">
                    上市放行
                  </th>
                </tr>
                <tr>
                  <th>上市放行状态</th>
                  <td>{{ summaryMarketRelease.statusLabel }}</td>
                  <th>上市放行电子签名</th>
                  <td>
                    <el-button
                      link
                      type="primary"
                      class="team-leader-workbench__signature-link"
                      data-active-order-summary-market-release-signature
                      :disabled="!summaryMarketRelease.signature?.signatureId"
                      @click="openActiveOrderSignatureRecord(summaryMarketRelease.signature)"
                    >
                      {{ formatMarketReleaseSignatureCellText(summaryMarketRelease) }}
                    </el-button>
                  </td>
                </tr>
              </tbody>
            </table>


          </section>
        </el-tab-pane>
        <el-tab-pane
          v-if="exceptionCount"
          :label="`异常（${exceptionCount}）`"
          name="orderExceptions"
          lazy
        >
          <el-alert v-if="orderExceptionsError" :title="orderExceptionsError" type="error" :closable="false" show-icon />
          <el-alert
            v-for="message in conditionalTabErrors"
            :key="message"
            :title="message"
            type="error"
            :closable="false"
            show-icon
          />
          <ReleaseOrderExceptions :order-exceptions="orderExceptions" />
        </el-tab-pane>
        <el-tab-pane
          v-if="showSummaryTab && (detail.formalLossSummary || pqcReleaseApplicationId != null || recordScope === 'FORMAL_BATCH_SOURCE_DETAIL')"
          label="损耗汇总"
          name="formalLossSummary"
          lazy
        >
          <ActiveOrderFormalLossSummary
            :summary="detail.formalLossSummary"
            :processes="detail.processes"
            :input-materials="detail.materialLossUnitSource?.units"
            :unit-source="detail.materialLossUnitSource"
          >
            <template #signature="{ signature }">
              <button type="button" class="team-leader-workbench__signature-link"
                :disabled="!signature.signatureId" @click="openActiveOrderSignatureRecord(signature)">
                {{ formatActiveOrderSignatureCellText(signature) }}
              </button>
            </template>
          </ActiveOrderFormalLossSummary>
          <InputLossDetails v-if="displayMode === 'full'" :order="detail" />
        </el-tab-pane>
        <el-tab-pane
          v-if="showProductionSubmissionTab"
          label="生产表单"
          name="productionSubmissions"
        >
          <el-tabs
            v-model="productionActiveTab"
            data-team-leader-active-order-detail-production-process-tabs
            class="team-leader-workbench__active-order-detail-inner-tabs"
          >
            <el-tab-pane
              v-for="(process, processIndex) in visibleProductionProcesses"
              :key="`${process.routeProcessId}-${process.processId}`"
              :name="activeOrderDetailProcessTabName(process, processIndex)"
            >
              <template #label>
                <span
                  data-team-leader-active-order-detail-production-process-tab
                  :title="process.processName"
                >
                  {{ processIndex + 1 }}. {{ process.processName }}
                </span>
              </template>
              <section class="team-leader-workbench__production-record-form">
                <div class="team-leader-workbench__production-record-form-title">
                  <h3 class="team-leader-workbench__production-record-process-title">
                    {{ process.processName }}
                  </h3>
                  <span
                    class="team-leader-workbench__production-record-key-flag"
                    :class="{
                      'is-key': process.keyFlag,
                      'is-non-key': !process.keyFlag
                    }"
                    data-active-order-production-record-key-flag
                  >
                    {{ process.keyFlag ? '关键工序' : '非关键工序' }}
                  </span>
                </div>
                <div class="team-leader-workbench__production-record-meta">
                  <div>
                    <span>工序名称</span>
                    <strong>{{ process.processName }}</strong>
                  </div>
                  <div>
                    <span>生产批号</span>
                    <strong><ProductionBatchCodeLink :code="detail.batchCode" /></strong>
                  </div>
                  <div>
                    <span>产品规格</span>
                    <strong>{{ activeOrderProductSpecificationText }}</strong>
                  </div>
                  <div>
                    <span>生产订单</span>
                    <strong><WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" /></strong>
                  </div>
                </div>
                <div
                  class="team-leader-workbench__production-record-input-materials"
                  data-active-order-production-record-input-materials
                >
                  <div class="team-leader-workbench__production-record-section-title">
                    本工序输入物料及批次
                  </div>
                  <el-empty
                    v-if="!process.inputMaterials?.length"
                    :image-size="48"
                    description="冻结路线未配置本工序输入物料，无法从本工序确认用料绑定"
                  />
                  <el-table
                    v-else
                    :data="process.inputMaterials"
                    size="small"
                    border
                    :fit="true"
                    table-layout="fixed"
                    row-key="materialCode"
                    class="team-leader-workbench__production-record-table"
                  >
                    <el-table-column label="输入物料编码" min-width="135">
                      <template #default="{ row }">
                        <MaterialCodeLink v-bind="inputMaterialCodeProps(row)" empty-text="未记录" />
                      </template>
                    </el-table-column>
                    <el-table-column label="输入物料名称" min-width="150">
                      <template #default="{ row }">
                        {{ row.materialName || '未记录' }}
                        <div v-for="requirement in row.registrationRequirements" :key="requirement">注册要求 · {{ requirement }}</div>
                      </template>
                    </el-table-column>
                    <el-table-column label="规格型号" min-width="135">
                      <template #default="{ row }">{{ row.materialSpecification || '未记录' }}</template>
                    </el-table-column>
                    <el-table-column label="批号" min-width="170">
                      <template #default="{ row }">
                        <span data-active-order-production-record-input-material-batch>
                          <template v-if="row.replacements?.length">
                            <span v-if="!detail.completionPickSnapshotPresent">预览 · 待完工回填</span>
                            <div v-for="part in row.replacements" :key="part.materialCode">
                              <strong>{{ part.materialCode }} {{ part.picks[0]?.materialName }}</strong>
                              <div v-for="line in part.picks" :key="line.documentId + '/' + line.lineKey">
                                原批号 {{ line.lotNumber || '缺少批号' }} · {{ line.quantity }} {{ line.unit }} · {{ line.billNo }}
                                <div v-if="line.mappedLotNumber" class="mapped-lot">映射批号 {{ line.mappedLotNumber }}</div>
                              </div>
                            </div>
                          </template>
                          <template v-else>{{ formatActiveOrderBatchCodes(row.batchCodes) }}</template>
                          <div v-for="line in row.mappedSupplements" :key="'supplement-' + line.itemId">
                            补料 {{ line.materialCode }} · {{ line.billNo }} · {{ supplementStatus(line.documentStatus) }} · 原批号 {{ line.lot || '缺少补料批号' }} · {{ line.quantity }}
                            <div v-if="line.mappedLotNumber" class="mapped-lot">映射批号 {{ line.mappedLotNumber }}</div>
                          </div>
                        </span>
                      </template>
                    </el-table-column>
                    <el-table-column label="领料单号" min-width="190">
                      <template #default="{ row }">
                        <span data-active-order-production-record-input-material-pick-list>
                          {{ formatProductionInputMaterialPickListEvidence(row) }}
                        </span>
                      </template>
                    </el-table-column>
                    <el-table-column label="订单实发数量" min-width="105">
                      <template #default="{ row }">{{ row.replacements?.length ? replacementQuantity(row) : formatTraceQuantity(row.actualQuantity) }}</template>
                    </el-table-column>
                    <el-table-column label="来源说明" min-width="220">
                      <template #default="{ row }">{{ formatInputMaterialSource(row).replace(/。+$/, '') }}。领料数量不代表本工序实际消耗。</template>
                    </el-table-column>
                  </el-table>
                </div>
                <table
                  v-if="buildProductionRecordRows(process).length"
                  class="team-leader-workbench__production-record-table team-leader-workbench__production-record-two-line-table"
                  data-active-order-production-record-two-line-table
                >
                  <thead>
                    <tr>
                      <th>提交时间</th>
                      <th>输出物料编码</th>
                      <th>输出物料名称</th>
                      <th>规格型号</th>
                      <th>提交生产数量</th>
                      <th>提交损耗数量</th>
                      <th>总数量</th>
                      <th>清场确认</th>
                      <th>物料确认</th>
                      <th>清洁确认</th>
                      <th>操作人签名</th>
                      <th>复核人签名</th>
                    </tr>
                  </thead>
                  <tbody>
                    <template
                      v-for="row in buildProductionRecordRows(process)"
                      :key="row.key"
                    >
                      <tr
                        v-for="(output, outputIndex) in row.outputRows"
                        :key="outputIndex"
                        data-active-order-production-record-main-row
                      >
                        <td v-if="outputIndex === 0" :rowspan="row.outputRows.length">
                          {{ formatDateTime(row.submittedAt) }}
                          <small class="block">{{ formatProductionRecordReviewStatus(row.reviewStatus) }}</small>
                        </td>
                        <td><MaterialCodeLink :code="output.material?.materialCode" empty-text="本次提交未记录输出物料" /></td>
                        <td>
                          {{ output.material?.materialName || '本次提交未记录输出物料' }}
                          <small v-if="output.material && output.outputQuantity === 0 && output.lossQuantity === 0" class="block">
                            本笔该物料无产出及损耗
                          </small>
                        </td>
                        <td>{{ output.material?.materialSpecification || '未记录' }}</td>
                        <td>{{ formatProductQuantity(output.outputQuantity) }}</td>
                        <td>{{ formatProductQuantity(output.lossQuantity) }}</td>
                        <td>{{ formatProductQuantity(output.totalQuantity) }}</td>
                        <template v-if="outputIndex === 0">
                          <td :rowspan="row.outputRows.length">{{ formatProductionRecordClearanceConfirmation(row.clearanceConfirmations, 'workplace') }}</td>
                          <td :rowspan="row.outputRows.length">{{ formatProductionRecordClearanceConfirmation(row.clearanceConfirmations, 'material') }}</td>
                          <td :rowspan="row.outputRows.length">{{ formatProductionRecordClearanceConfirmation(row.clearanceConfirmations, 'cleaning') }}</td>
                          <td :rowspan="row.outputRows.length">
                            <button
                              type="button"
                              class="team-leader-workbench__signature-link"
                              data-active-order-production-record-submitter-signature
                              :disabled="!row.submitterSignature?.signatureId"
                              @click="openActiveOrderSignatureRecord(row.submitterSignature)"
                            >
                              {{ formatActiveOrderSignatureCellText(row.submitterSignature) }}
                            </button>
                          </td>
                          <td :rowspan="row.outputRows.length">
                            <button
                              type="button"
                              class="team-leader-workbench__signature-link"
                              data-active-order-production-record-reviewer-signature
                              :disabled="!row.reviewerSignature?.signatureId"
                              @click="openActiveOrderSignatureRecord(row.reviewerSignature)"
                            >
                              {{ formatActiveOrderSignatureCellText(row.reviewerSignature) }}
                            </button>
                          </td>
                        </template>
                      </tr>
                      <tr data-active-order-production-record-device-row>
                        <td colspan="12">
                          <div
                            v-if="buildProductionRecordRowDeviceGroups(row).length"
                            class="team-leader-workbench__production-record-device-row-content"
                          >
                            <section
                              v-for="deviceGroup in buildProductionRecordRowDeviceGroups(row)"
                              :key="`${row.key}-${deviceGroup.key}`"
                              class="team-leader-workbench__production-record-device-card"
                            >
                              <div class="team-leader-workbench__production-record-device-card-title">
                                <span>设备名称：{{ deviceGroup.deviceNameText }}</span>
                                <span>设备编号：{{ deviceGroup.deviceCodeText }}</span>
                                <span
                                  :class="{ 'team-leader-workbench__production-record-warning': deviceGroup.meteringOutOfPeriod }"
                                >
                                  计量状态：{{ deviceGroup.meteringValidityText }}
                                </span>
                              </div>
                              <table
                                class="team-leader-workbench__production-record-parameter-mini-table"
                                data-active-order-production-record-parameter-horizontal-table
                              >
                                <thead>
                                  <tr>
                                    <th
                                      v-for="parameter in deviceGroup.parameters"
                                      :key="`${parameter.key}-name`"
                                      :colspan="2"
                                      :class="{ 'team-leader-workbench__production-record-warning': parameter.outOfRange }"
                                    >
                                      {{ parameter.parameterNameText }}
                                    </th>
                                  </tr>
                                  <tr>
                                    <template
                                      v-for="parameter in deviceGroup.parameters"
                                      :key="`${parameter.key}-headers`"
                                    >
                                      <th>参考值</th>
                                      <th>实际值</th>
                                    </template>
                                  </tr>
                                </thead>
                                <tbody>
                                  <tr>
                                    <template
                                      v-for="parameter in deviceGroup.parameters"
                                      :key="parameter.key"
                                    >
                                    <td data-active-order-production-record-parameter-reference>
                                      {{ parameter.parameterRangeText }}
                                    </td>
                                    <td
                                      :class="{ 'team-leader-workbench__production-record-warning': parameter.outOfRange }"
                                      data-active-order-production-record-parameter-actual
                                    >
                                      {{ parameter.parameterValueText }}
                                      <small v-if="parameter.source?.correctionHistory?.length">（已更正）</small>
                                      <small v-if="releasedBatchId && parameter.source?.correctionBlockedReason">{{ parameter.source.correctionBlockedReason }}</small>
                                      <ReleasedParameterEditor
                                        v-if="releasedBatchId && parameter.source && (parameter.source.correctionKey || parameter.source.correctionHistory?.length)"
                                        :key="releasedBatchId + parameter.key"
                                        :batch-id="releasedBatchId"
                                        :parameter="parameter.source"
                                        :read-only="readOnly"
                                        @saved="$emit('retry')"
                                      />
                                    </td>
                                    </template>
                                  </tr>
                                </tbody>
                              </table>
                            </section>
                          </div>
                          <span v-else>暂无设备信息</span>
                        </td>
                      </tr>
                    </template>
                  </tbody>
                </table>
                <el-empty v-else :image-size="56" description="暂无可生成的生产提交记录，报工和损耗数量待核实" />
                <div v-if="process.submissions?.length" class="team-leader-workbench__production-record-totals">
                  <strong>工序报工汇总（含未批准）</strong>
                  <span>生产数量：{{ formatProductQuantity(buildProductionRecordTotals(buildProductionRecordRows(process)).outputQuantity) }}</span>
                  <span>损耗数量：{{ formatProductQuantity(buildProductionRecordTotals(buildProductionRecordRows(process)).lossQuantity) }}</span>
                  <span>合计数量：{{ formatProductQuantity(buildProductionRecordTotals(buildProductionRecordRows(process)).totalQuantity) }}</span>
                </div>
              </section>
              <section
                v-if="process.internalSubmissions?.length"
                class="team-leader-workbench__production-record-form team-leader-workbench__internal-submissions"
              >
                <h3 class="team-leader-workbench__production-record-process-title">内部报工明细</h3>
                <el-table :data="process.internalSubmissions" row-key="eventId" border>
                  <el-table-column label="内部工序" min-width="180">
                    <template #default="{ row }">
                      {{ row.sequence }}. {{ row.name }}{{ row.lastStep ? '（末道）' : '' }}
                    </template>
                  </el-table-column>
                  <el-table-column label="报工人" prop="signerName" min-width="100" />
                  <el-table-column label="报工时间" min-width="170">
                    <template #default="{ row }">{{ formatDateTime(row.submittedAt) }}</template>
                  </el-table-column>
                  <el-table-column label="完成数量" width="110">
                    <template #default="{ row }">{{ displayDecimal(row.outputQuantity) }}</template>
                  </el-table-column>
                  <el-table-column label="成品损耗" width="100">
                    <template #default="{ row }">{{ displayDecimal(row.lossQuantity) }}</template>
                  </el-table-column>
                  <el-table-column label="配件损耗" min-width="180">
                    <template #default="{ row }">
                      <div v-for="loss in row.inputLosses" :key="loss.materialId">
                        {{ loss.materialName }} {{ displayDecimal(loss.quantity) }} {{ loss.unitName }}
                      </div>
                      <div v-for="reason in row.inputLossReasons" :key="reason.reasonId">{{ reason.reasonName }}</div>
                    </template>
                  </el-table-column>
                  <el-table-column label="报工单号（ID）" prop="feedbackId" min-width="185" />
                  <el-table-column label="电子签名编号" prop="signatureId" min-width="185" />
                  <el-table-column label="本人签署时间" min-width="170">
                    <template #default="{ row }">{{ row.signedAt == null ? '—' : formatDateTime(row.signedAt) }}</template>
                  </el-table-column>
                  <el-table-column label="配件损耗复核" min-width="175">
                    <template #default="{ row }">
                      <span v-if="!row.inputLosses?.length">—</span>
                      <span v-else-if="row.lastStep">按对外报工审批</span>
                      <template v-else-if="internalLossApproved(row)">
                        已复核
                        <div>审批编号 {{ row.reviewId }}</div>
                        <div>班长签名 {{ row.reviewSignatureId }}</div>
                      </template>
                      <span v-else>待复核</span>
                    </template>
                  </el-table-column>
                </el-table>
              </section>
            </el-tab-pane>
          </el-tabs>
        </el-tab-pane>
        <el-tab-pane
          v-if="showPqcSubmissionTab"
          label="过程检表单"
          name="pqcSubmissions"
        >
          <slot name="inspection-regulations"></slot>
          <el-tabs
            v-model="pqcInnerActiveTab"
            data-team-leader-active-order-detail-pqc-inner-tabs
            class="team-leader-workbench__active-order-detail-inner-tabs"
          >
            <el-tab-pane label="原始提交" name="originalSubmissions">
              <el-tabs
                v-if="pqcProcessGroups.length"
                v-model="pqcActiveTab"
                data-team-leader-active-order-detail-pqc-process-tabs
                class="team-leader-workbench__active-order-detail-inner-tabs"
              >
                <el-tab-pane
                  v-for="(pqcProcess, pqcProcessIndex) in pqcProcessGroups"
                  :key="pqcProcess.key"
                  :name="resolveActiveOrderPqcProcessTabName(pqcProcess, pqcProcessIndex)"
                >
                  <template #label>
                    <span
                      data-team-leader-active-order-detail-pqc-process-tab
                      :title="pqcProcess.qaProcessName"
                    >
                      {{ pqcProcessIndex + 1 }}. {{ pqcProcess.qaProcessName }}
                    </span>
                  </template>
                  <section class="team-leader-workbench__production-record-form">
                    <div class="team-leader-workbench__production-record-form-title">
                      <h3 class="team-leader-workbench__production-record-process-title">
                        {{ pqcProcess.qaProcessName }}
                      </h3>
                    </div>
                    <el-alert
                      v-if="hasUnclassifiedPqcSubmissions(pqcProcess.submissions)"
                      title="存在未明确首检、巡检时段或末检类型的记录，请核查检验分类。"
                      type="error" :closable="false" show-icon
                    />
                    <el-tabs
                      :key="`${pqcProcess.key}:${buildPqcInspectionTabs(pqcProcess.submissions).map(tab => tab.label).join('|')}`"
                      :model-value="resolvePqcInspectionActiveTab(pqcProcess)"
                      class="team-leader-workbench__active-order-detail-inner-tabs"
                      data-active-order-pqc-inspection-type-tabs
                    >
                      <el-tab-pane
                        v-for="inspectionTab in buildPqcInspectionTabs(pqcProcess.submissions)"
                        :key="inspectionTab.label"
                        :name="inspectionTab.label"
                        :label="inspectionTab.label"
                      >
                    <div
                      v-for="submission in inspectionTab.submissions"
                      :key="`pqc-original-${submission.pqcTaskId}-${submission.submittedEventId}`"
                      class="team-leader-workbench__pqc-original-submission-block"
                      data-active-order-pqc-original-submission-block
                    >
                      <div class="team-leader-workbench__production-record-meta">
                        <div>
                          <span>检验日期</span>
                          <strong>{{ submission.inspectionDate || '未记录' }}</strong>
                        </div>
                        <div>
                          <span>检验数量</span>
                          <strong>{{ formatPqcSubmissionQuantity(submission.actualInspectionQuantity) }}</strong><small v-if="submission.actualInspectionQuantity !== submission.submittedInspectionQuantity">原始：{{ formatPqcSubmissionQuantity(submission.submittedInspectionQuantity) }} · 已更正</small>
                        </div>
                        <div>
                          <span>损耗数量</span>
                          <strong>{{ formatPqcSubmissionQuantity(submission.scrapQuantity) }}</strong><small v-if="submission.scrapQuantity !== submission.submittedScrapQuantity">原始：{{ formatPqcSubmissionQuantity(submission.submittedScrapQuantity) }} · 已更正</small>
                        </div>
                        <div>
                          <span>提交签名</span>
                          <strong>
                            <template
                              v-for="signature in submission.submitterSignatures ?? []"
                              :key="signature.signatureId"
                            >
                              <button
                                type="button"
                                class="team-leader-workbench__signature-link"
                                data-active-order-pqc-original-submitter-signature
                                :disabled="!signature.signatureId"
                                @click="openActiveOrderSignatureRecord(signature)"
                              >
                                {{ formatActiveOrderSignatureCellText(signature) }}
                              </button>
                            </template>
                            <span v-if="!(submission.submitterSignatures ?? []).length">
                              {{ submission.submitterName || '未记录' }}
                            </span>
                          </strong>
                        </div>
                        <div>
                          <span>复核人签名 · {{ resolvePqcReviewStatusText(submission) }}</span>
                          <strong>
                            <template
                              v-for="signature in submission.reviewerSignatures ?? []"
                              :key="signature.signatureId"
                            >
                              <button
                                type="button"
                                class="team-leader-workbench__signature-link"
                                data-active-order-pqc-original-reviewer-signature
                                :disabled="!signature.signatureId"
                                @click="openActiveOrderSignatureRecord(signature)"
                              >
                                {{ formatActiveOrderSignatureCellText(signature) }}
                              </button>
                            </template>
                            <span v-if="!(submission.reviewerSignatures ?? []).length">
                              {{ submission.reviewerName || '未复核' }}
                            </span>
                          </strong>
                        </div>
                      </div>
                      <p
                        v-if="submission.actualInspectionQuantity !== submission.submittedInspectionQuantity"
                        class="team-leader-workbench__pqc-original-note"
                      >
                        原检验数量 {{ formatPqcSubmissionQuantity(submission.submittedInspectionQuantity) }}，已更正为
                        {{ formatPqcSubmissionQuantity(submission.actualInspectionQuantity) }}。下表保留原始签署内容。
                      </p>
                      <table
                        v-if="buildActiveOrderPqcSubmittedItemRows(submission).length"
                        class="team-leader-workbench__pqc-original-submission-table"
                        data-active-order-pqc-original-submission-table
                      >
                        <thead>
                          <tr>
                            <th>检验类型</th>
                            <th>检测数量（支）</th>
                            <th>检验项目</th>
                            <th>检验方法</th>
                            <th>接收标准</th>
                            <th v-if="!hidePqcOriginalResult">检测结果</th>
                            <th>检验设备</th>
                            <th>判定</th>
                          </tr>
                        </thead>
                        <tbody>
                          <tr
                            v-for="row in buildActiveOrderPqcSubmittedItemRows(submission)"
                            :key="row.key"
                          >
                            <td>{{ row.inspectionTypeText }}</td>
                            <td>{{ row.sampleCountText }}</td>
                            <td>{{ row.itemNameText }}</td>
                            <td>{{ row.inspectionMethodText }}</td>
                            <td>{{ row.standardText }}</td>
                            <td v-if="!hidePqcOriginalResult">
                              {{ row.resultSummaryText }}
                              <details v-if="pqcReleaseApplicationId != null">
                                <summary>原始样本记录</summary>
                                {{ row.rawEvidenceText }}
                              </details>
                            </td>
                            <td>{{ row.equipmentText }}</td>
                            <td :data-pqc-judgement="row.judgementText">{{ row.judgementText }}</td>
                          </tr>
                        </tbody>
                      </table>
                      <el-empty v-else :image-size="56" description="暂无PQC原始提交明细" />
                    </div>
                      </el-tab-pane>
                    </el-tabs>
                  </section>
                </el-tab-pane>
              </el-tabs>
              <el-empty v-else :image-size="56" description="暂无一线PQC提交，检验情况待核实" />
            </el-tab-pane>
            <el-tab-pane label="过程检验记录" name="processInspectionRecord">
          <section
            v-if="pqcProcessGroups.length"
            class="team-leader-workbench__pqc-inspection-record-form"
          >
            <div class="team-leader-workbench__production-record-form-title">
              <h3>过程检验记录</h3>
              <span>{{ detail.routeName }}</span>
            </div>
            <div class="team-leader-workbench__production-record-meta">
              <div>
                <span>生产订单</span>
                <strong><WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" /></strong>
              </div>
              <div>
                <span>生产批号</span>
                <strong><ProductionBatchCodeLink :code="detail.batchCode" /></strong>
              </div>
              <div>
                <span>产品规格</span>
                <strong>{{ activeOrderProductSpecificationText }}</strong>
              </div>
              <div>
                <span>累计提交检验数量（含待审）</span>
                <strong>{{ pqcInspectionRecordSummary.inspectionQuantityText }}</strong>
              </div>
              <div>
                <span>累计PQC提交（含待审）</span>
                <strong>{{ pqcInspectionRecordSummary.submissionCount }} 次（待审 {{ pqcInspectionRecordSummary.pendingCount }} 次）</strong>
                <small v-if="pqcInspectionRecordSummary.concessionCount">QA 已批准让步 {{ pqcInspectionRecordSummary.concessionCount }} 次</small>
              </div>
              <div>
                <span>{{ pqcReleaseApplicationId != null ? '检验项目' : '已批准检验项目' }}</span>
                <strong>{{ pqcInspectionRecordSummary.itemCount }} 项</strong>
              </div>
              <div>
                <span>{{ pqcReleaseApplicationId != null ? '最终检验结论' : '样本检验结论' }}</span>
                <strong :data-pqc-judgement="pqcInspectionRecordSummary.judgementText">{{ pqcInspectionRecordSummary.judgementText }}</strong>
              </div>
              <div>
                <span>批次数量</span>
                <strong>{{ pqcInspectionRecordSummary.batchQuantityText }}</strong>
              </div>
            </div>
            <table
              v-if="pqcInspectionRecordRows.length"
              class="team-leader-workbench__pqc-inspection-record-table"
              data-pqc-inspection-record-form-table
              aria-label="过程检验记录"
            >
              <colgroup>
                <col class="team-leader-workbench__pqc-inspection-record-col-sequence" />
                <col class="team-leader-workbench__pqc-inspection-record-col-date" />
                <col class="team-leader-workbench__pqc-inspection-record-col-project" />
                <col class="team-leader-workbench__pqc-inspection-record-col-item" />
                <col class="team-leader-workbench__pqc-inspection-record-col-method" />
                <col class="team-leader-workbench__pqc-inspection-record-col-standard" />
                <col class="team-leader-workbench__pqc-inspection-record-col-type" />
                <col class="team-leader-workbench__pqc-inspection-record-col-quantity" />
                <col class="team-leader-workbench__pqc-inspection-record-col-result" />
                <col class="team-leader-workbench__pqc-inspection-record-col-equipment" />
                <col class="team-leader-workbench__pqc-inspection-record-col-judgement" />
                <col class="team-leader-workbench__pqc-inspection-record-col-person" />
                <col class="team-leader-workbench__pqc-inspection-record-col-person" />
              </colgroup>
              <thead>
                <tr>
                  <th>序号</th>
                  <th>检验日期</th>
                  <th colspan="4">检验项目</th>
                  <th>检验类型</th>
                  <th>检测数量（支）</th>
                  <th>检测结果</th>
                  <th>检验设备</th>
                  <th>判定</th>
                  <th>检验员签名</th>
                  <th>复核人签名</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in pqcInspectionRecordRows" :key="row.key">
                  <td
                    v-if="row.isSequenceFirstRow"
                    :rowspan="row.sequenceRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-center-cell"
                  >
                    {{ row.sequenceText }}
                  </td>
                  <td
                    v-if="row.isInspectionDateFirstRow"
                    :rowspan="row.inspectionDateRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-center-cell"
                  >
                    {{ row.inspectionDateText }}
                  </td>
                  <td
                    v-if="row.isQaProcessFirstRow"
                    :rowspan="row.qaProcessRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-common-cell"
                    data-pqc-inspection-record-common-cell
                    data-pqc-inspection-record-common-process
                  >
                    {{ row.qaProcessName }}
                  </td>
                  <td
                    v-if="row.isItemFirstRow"
                    :rowspan="row.itemRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-common-cell"
                    data-pqc-inspection-record-common-cell
                    data-pqc-inspection-record-common-item
                  >
                    {{ row.itemNameText }}
                  </td>
                  <td
                    v-if="row.isMethodFirstRow"
                    :rowspan="row.methodRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-common-cell"
                    data-pqc-inspection-record-common-cell
                    data-pqc-inspection-record-common-method
                  >
                    {{ row.inspectionMethodText }}
                  </td>
                  <td
                    v-if="row.isStandardFirstRow"
                    :rowspan="row.standardRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-common-cell"
                    data-pqc-inspection-record-common-cell
                    data-pqc-inspection-record-common-standard
                  >
                    {{ row.standardText }}
                  </td>
                  <td class="team-leader-workbench__pqc-inspection-record-type-cell">
                    {{ row.inspectionTypeText }}
                  </td>
                  <td class="team-leader-workbench__pqc-inspection-record-center-cell">
                    {{ row.inspectionQuantityText }}
                  </td>
                  <td data-pqc-inspection-record-result-cell>
                    <template v-if="pqcReleaseApplicationId != null">
                      {{ row.resultText }}
                      <details><summary>原始样本记录</summary>{{ row.rawEvidenceText }}</details>
                    </template>
                    <details v-else><summary>{{ row.sampleSummaryText }}</summary>{{ row.resultText }}</details>
                  </td>
                  <td
                    v-if="row.isEquipmentFirstRow"
                    :rowspan="row.equipmentRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-center-cell"
                    data-pqc-inspection-record-equipment-cell
                  >
                    {{ row.equipmentText }}
                  </td>
                  <td
                    v-if="row.isJudgementFirstRow"
                    :rowspan="row.judgementRowSpan"
                    class="team-leader-workbench__pqc-inspection-record-judgement-cell"
                    :data-pqc-judgement="row.judgementText"
                  >
                    {{ row.judgementText }}
                  </td>
                  <td>
                    <div class="team-leader-workbench__signature-stack">
                      <button
                        v-for="signature in row.submitterSignatures"
                        :key="`pqc-submitter-${row.key}-${signature.signatureId}`"
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-pqc-inspection-record-inspector-signature
                        :disabled="!signature.signatureId"
                        @click="openActiveOrderSignatureRecord(signature)"
                      >
                        {{ formatActiveOrderSignatureCellText(signature) }}
                      </button>
                      <span v-if="!row.submitterSignatures.length">未签名</span>
                    </div>
                  </td>
                  <td>
                    <div class="team-leader-workbench__signature-stack">
                      <button
                        v-for="signature in row.reviewerSignatures"
                        :key="`pqc-reviewer-${row.key}-${signature.signatureId}`"
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-pqc-inspection-record-reviewer-signature
                        :disabled="!signature.signatureId"
                        @click="openActiveOrderSignatureRecord(signature)"
                      >
                        {{ formatActiveOrderSignatureCellText(signature) }}
                      </button>
                      <span v-if="!row.reviewerSignatures.length">未签名</span>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
            <el-empty v-else :image-size="56" description="暂无PQC检验记录" />
          </section>
          <el-empty v-else :image-size="56" description="暂无一线PQC提交，检验情况待核实" />
            </el-tab-pane>
          </el-tabs>
        </el-tab-pane>
        <el-tab-pane
          v-if="displayMode === 'full'"
          label="领料单"
          name="materials"
          data-team-leader-active-order-detail-material-tab
        >
          <slot name="pick-source"></slot>
          <section v-if="detail.reviewPickTrace" data-ncr-pick-trace>
            <p>{{ businessDisplayText(detail.reviewPickTrace.note) }}</p>
            <el-table v-if="detail.reviewPickTrace.lines.length" :data="detail.reviewPickTrace.lines" size="small" border>
              <el-table-column label="生产订单编号" min-width="140">
                <template #default>{{ detail.workOrderCode }}</template>
              </el-table-column>
              <el-table-column label="领料单号" prop="billNo" min-width="160" />
              <el-table-column label="物料编码" prop="materialCode" min-width="150" />
              <el-table-column label="物料名称" prop="materialName" min-width="120" />
              <el-table-column label="实发数量" min-width="100">
                <template #default="{ row }">{{ displayDecimal(row.actualQuantity ?? '未记录') }} {{ row.unit }}</template>
              </el-table-column>
              <el-table-column :label="detail.reviewPickTrace.source === 'ERP_CURRENT' ? '当前源单批号（参考）' : '冻结绑定批号'" min-width="180">
                <template #default="{ row }">{{ row.lotNumber ?? row.missingReason }}</template>
              </el-table-column>
            </el-table>
          </section>
          <div
            v-if="pickListDocuments.length"
            class="team-leader-workbench__pick-list-documents"
            data-active-order-pick-list-documents
          >
            <section
              v-for="document in pickListDocuments"
              :key="document.key"
              class="team-leader-workbench__pick-list-document order-document"
              data-active-order-pick-list-document
            >
              <h3>{{ document.documentStatus === 'MANUAL_CONFIRMED' ? '组长手工领料记录' : '生产领料单' }}</h3>
              <div class="team-leader-workbench__pick-list-head order-document__description">
                <div>
                  <span>生产领料单号：</span>
                  <template
                    v-for="link in renderActiveOrderDocumentLinks([document.billNo], [document.id], 'pick')"
                    :key="link.key"
                  >
                    <el-button v-if="document.documentStatus !== 'MANUAL_CONFIRMED' && canOpenActiveOrderDocument(link)" link type="primary" :disabled="handoffReadOnly" @click="openActiveOrderDocument(link)">
                      {{ link.no }}
                    </el-button>
                    <span v-else>{{ link.no }}</span>
                  </template>
                </div>
                <div>
                  <span>单据状态：</span>
                  <strong>{{ pickDocumentStatusLabel(document.documentStatus) }}</strong>
                </div>
                <div>
                  <span>单据日期：</span>
                  <strong>{{ formatDate(document.billDate) }}</strong>
                </div>
                <div>
                  <span>生产订单编号：</span>
                  <strong><template v-for="(code, index) in document.productionOrderNos" :key="code"><span v-if="index">、</span><WorkOrderCodeLink :code="code" /></template><span v-if="!document.productionOrderNos.length">-</span></strong>
                </div>
              </div>
            <el-table
              :data="document.rows"
              size="small"
              border
              :fit="true"
              table-layout="fixed"
              class="team-leader-workbench__active-order-submission-table"
            >
              <el-table-column label="物料编码" prop="materialCode" min-width="140">
                <template #default="{ row }">
                  <MaterialCodeLink :code="row.materialCode" />
                  <div v-if="targetLabel(row.materialCode)">对应 {{ targetLabel(row.materialCode) }}</div>
                </template>
              </el-table-column>
              <el-table-column label="物料名称" prop="materialName" />
              <el-table-column label="规格型号" min-width="150">
                <template #default="{ row: material }">
                  {{ material.materialSpecification || '-' }}
                </template>
              </el-table-column>
              <el-table-column label="批号" min-width="180">
                <template #default="{ row: material }">
                  {{ formatActiveOrderBatchCodes(material.batchCodes) }}
                  <div
                    v-for="label in sourceLotLabels(lotTraces, '领料', material.materialCode, material.sourcePickListItemIds)"
                    :key="label"
                    class="mapped-lot"
                  >{{ label }}</div>
                </template>
              </el-table-column>
              <el-table-column label="实发数量" min-width="120">
                <template #default="{ row: material }">
                  {{ formatTraceQuantity(material.actualQuantity) }}
                </template>
              </el-table-column>
              <el-table-column label="关联范围" min-width="160">
                <template #default="{ row: material }">
                  {{ material.sourceProcessNames.join('、') || '-' }}
                </template>
              </el-table-column>
            </el-table>
            </section>
          </div>
          <el-empty v-else-if="!$slots['pick-source'] && !detail.reviewPickTrace" :image-size="56" description="暂无领料单物料批号" />
        </el-tab-pane>
        <el-tab-pane
          v-if="displayMode === 'full' && replenishmentMaterials.length > 0"
          label="补料单"
          name="replenishmentMaterials"
          data-team-leader-active-order-detail-replenishment-tab
        >
          <div
            v-if="replenishmentMaterials.length"
            class="team-leader-workbench__active-order-detail-table-shell order-document"
          >
            <h3>生产补料单</h3>
            <div class="order-document__description">
              <div><span>生产订单编号：</span><strong><WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" /></strong></div>
              <div><span>物料条目：</span><strong>{{ replenishmentMaterials.length }}</strong></div>
            </div>
            <el-table
              :data="replenishmentMaterials"
              size="small"
              border
              :fit="true"
              table-layout="fixed"
              class="team-leader-workbench__active-order-submission-table"
            >
              <el-table-column label="补料单" min-width="180">
                <template #default="{ row: material }">
                  <template
                    v-for="link in renderActiveOrderDocumentLinks(material.sourceReplenishmentListNos, material.sourceReplenishmentListIds, 'replenishment')"
                    :key="link.key"
                  >
                    <el-button v-if="canOpenActiveOrderDocument(link)" link type="primary" :disabled="handoffReadOnly" @click="openActiveOrderDocument(link)">
                      {{ link.no }}
                    </el-button>
                    <span v-else>{{ link.no }}</span>
                  </template>
                  <span v-if="!renderActiveOrderDocumentLinks(material.sourceReplenishmentListNos, material.sourceReplenishmentListIds, 'replenishment').length">
                    -
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="物料编码" prop="materialCode" min-width="140">
                <template #default="{ row }">
                  <MaterialCodeLink :code="row.materialCode" />
                  <div v-if="targetLabel(row.materialCode, true)">对应 {{ targetLabel(row.materialCode, true) }}</div>
                    <div v-if="targetLabel(row.materialCode, true)">{{ supplementStatus(row.documentStatus) }}</div>
                </template>
              </el-table-column>
              <el-table-column label="物料名称" prop="materialName" />
              <el-table-column label="物料主数据" min-width="140">
                <template #default="{ row: material }">
                  <el-tag v-if="!material.materialId" type="warning">缺失或不完整</el-tag>
                  <span v-else>已同步</span>
                </template>
              </el-table-column>
              <el-table-column label="规格型号" min-width="150">
                <template #default="{ row: material }">
                  {{ material.materialSpecification || '-' }}
                </template>
              </el-table-column>
              <el-table-column label="批号" min-width="180">
                <template #default="{ row: material }">
                  {{ formatActiveOrderBatchCodes(material.batchCodes) }}
                  <div
                    v-for="label in sourceLotLabels(lotTraces, '补料', material.materialCode, material.sourceReplenishmentListItemIds)"
                    :key="label"
                    class="mapped-lot"
                  >{{ label }}</div>
                </template>
              </el-table-column>
              <el-table-column label="申请数量" min-width="120">
                <template #default="{ row: material }">
                  {{ formatTraceQuantity(material.requestedQuantity) }}
                </template>
              </el-table-column>
              <el-table-column label="实发数量" min-width="120">
                <template #default="{ row: material }">
                  {{ formatTraceQuantity(material.actualQuantity) }}
                </template>
              </el-table-column>
              <el-table-column label="对应工序" min-width="160">
                <template #default="{ row: material }">
                  {{ material.sourceProcessNames.join('、') || '-' }}
                </template>
              </el-table-column>
            </el-table>
          </div>
          <el-empty v-else :image-size="56" description="暂无补料单物料批号" />
        </el-tab-pane>
        <el-tab-pane v-if="displayMode === 'full'" label="物料平衡" name="materialBalance" lazy>
          <MaterialBalance v-if="detail" :order="detail" :use-order-pick="!!$slots['pick-source']" />
        </el-tab-pane>
        <el-tab-pane
          label="生产用料清单"
          name="productionMaterialLists"
          data-team-leader-active-order-detail-production-material-list-tab
          :data-active-order-production-material-list-state="
            productionMaterialListLoading ? 'loading' : productionMaterialListError ? 'error' : 'success'
          "
        >
          <slot name="material-registration"></slot>
          <el-alert
            v-if="productionMaterialListError"
            :title="productionMaterialListError"
            type="error"
            :closable="false"
            show-icon
            class="team-leader-workbench__production-material-list-error"
            data-active-order-production-material-list-error
          >
            <el-button link type="primary" @click="$emit('retry')">
              重新加载生产用料清单
            </el-button>
          </el-alert>
          <div
            v-else-if="productionMaterialListDocuments.length"
            v-loading="productionMaterialListLoading"
            class="team-leader-workbench__production-material-list-documents"
            data-active-order-production-material-list-documents
          >
            <section
              v-for="document in productionMaterialListDocuments"
              :key="document.key"
              class="team-leader-workbench__production-material-list-document order-document"
              data-active-order-production-material-list-document
            >
              <h3>生产用料清单 <el-tag v-if="document.rows[0]?.sourceFormId === 'MES_MANUAL'" type="success">手工登记</el-tag></h3>
              <div class="order-document__description">
                <div><span>单据编号：</span><strong>{{ document.sourceBillNo }}</strong></div>
                <div><span>物料条目：</span><strong>{{ document.rows.length }}</strong></div>
              </div>
              <table class="team-leader-workbench__production-material-list-table">
                <thead>
                  <tr>
                    <th>序号</th>
                    <th>物料编码</th>
                    <th>物料名称</th>
                    <th>规格型号</th>
                    <th>单位</th>
                    <th>图号</th>
                    <th>应发数量</th>
                    <th>实际用量</th>
                    <th>需求日期</th>
                    <th>仓库</th>
                    <th>发料方式</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(row, rowIndex) in document.rows" :key="row.id || row.sourceEntryId || rowIndex">
                    <td>{{ rowIndex + 1 }}</td>
                    <td>
                      {{ row.childMaterialCode || '' }}
                      <div v-if="targetLabel(row.childMaterialCode)">对应 {{ targetLabel(row.childMaterialCode) }}</div>
                    </td>
                    <td>{{ row.childMaterialName || '' }}</td>
                    <td>{{ row.childMaterialSpecification || '' }}</td>
                    <td>{{ row.childUnitName || '' }}</td>
                    <td>{{ resolveProductionMaterialListDrawingNo(row) }}</td>
                    <td>{{ formatTraceQuantity(row.requiredQuantity) }}</td>
                    <td>{{ resolveProductionMaterialListActualUsage(row) }}</td>
                    <td>{{ formatDate(row.demandTime) }}</td>
                    <td>{{ resolveProductionMaterialListWarehouse(row) }}</td>
                    <td>{{ String(row.issueMethod) === '1' ? '直接领料' : row.issueMethod || '' }}</td>
                  </tr>
                </tbody>
              </table>
            </section>
          </div>
          <el-empty
            v-else
            v-loading="productionMaterialListLoading"
            :image-size="56"
            description="暂无生产用料清单"
            data-active-order-production-material-list-empty
          />
        </el-tab-pane>
        <el-tab-pane
          v-if="displayMode === 'full'"
          label="生产订单"
          name="workOrder"
          data-team-leader-active-order-detail-work-order-tab
        >
          <section class="order-document">
            <h3>生产订单</h3>
          <div
            class="order-document__description"
            data-active-order-work-order-highlight
          >
            <div>
              <span>工单编号</span>
              <el-button
                v-if="checkPermi(['mes:pro-work-order:query'])"
                link
                type="primary"
                data-active-order-work-order-link
                :disabled="handoffReadOnly"
                @click="openWorkOrderList(activeOrderWorkOrderDisplay.workOrderCode)"
              >
                {{ activeOrderWorkOrderDisplay.workOrderCode }}
              </el-button>
                  <span v-else>{{ activeOrderWorkOrderDisplay.workOrderCode }}</span>
            </div>
            <div>
              <span>批次号</span>
              <strong >
                <ProductionBatchCodeLink :code="activeOrderWorkOrderDisplay.batchCode" />
              </strong>
            </div>
            <div>
              <span>数量</span>
              <strong >
                {{ displayDecimal(activeOrderWorkOrderDisplay.quantity) }}
              </strong>
            </div>
            <div>
              <span>规格型号</span>
              <strong>{{ activeOrderWorkOrderDisplay.productSpecification }}</strong>
            </div>
            <div>
              <span>产品代码</span>
              <strong><ProductCodeLink :code="activeOrderWorkOrderDisplay.productCode" /></strong>
            </div>
            <div>
              <span>产品名称</span>
              <strong>{{ activeOrderWorkOrderDisplay.productName }}</strong>
            </div>
            <div>
              <span>创建时间</span>
              <strong>{{ activeOrderWorkOrderDisplay.createTime }}</strong>
            </div>
          </div>
          <div
            class="team-leader-workbench__active-order-detail-table-shell order-document__list"
            data-active-order-work-order-standard-list
          >
            <el-table
              :data="[activeOrderWorkOrderDisplay]"
              size="small"
              border
              :fit="true"
              table-layout="fixed"
              class="team-leader-workbench__active-order-submission-table"
            >
              <el-table-column label="批次号">
                <template #default="{ row }">
                  <strong class="team-leader-workbench__work-order-list-emphasis">
                    <ProductionBatchCodeLink :code="row.batchCode" />
                  </strong>
                </template>
              </el-table-column>
              <el-table-column label="工单编号">
                <template #default="{ row }">
                  <el-button
                v-if="checkPermi(['mes:pro-work-order:query'])"
                    link
                    type="primary"
                    class="team-leader-workbench__work-order-list-link"
                    data-active-order-work-order-list-link
                    :disabled="handoffReadOnly"
                    @click="openWorkOrderList(row.workOrderCode)"
                  >
                    {{ row.workOrderCode }}
                  </el-button>
                  <span v-else>{{ row.workOrderCode }}</span>
                </template>
              </el-table-column>
              <el-table-column label="数量">
                <template #default="{ row }">
                  <strong class="team-leader-workbench__work-order-list-emphasis">
                    {{ displayDecimal(row.quantity) }}
                  </strong>
                </template>
              </el-table-column>
              <el-table-column label="规格型号">
                <template #default="{ row }">{{ row.productSpecification }}</template>
              </el-table-column>
              <el-table-column label="产品代码">
                <template #default="{ row }"><ProductCodeLink :code="row.productCode" /></template>
              </el-table-column>
              <el-table-column label="产品名称">
                <template #default="{ row }">{{ row.productName }}</template>
              </el-table-column>
              <el-table-column label="创建时间">
                <template #default="{ row }">{{ row.createTime }}</template>
              </el-table-column>
            </el-table>
          </div>
          </section>
        </el-tab-pane>
        <el-tab-pane
          v-for="category in dossierFileTabDefinitions"
          :key="category.key"
          :label="category.label"
          :name="buildDossierFileTabName(category.key)"
          data-active-order-dossier-file-tab
        >
          <section
            class="team-leader-workbench__dossier-file-panel"
            :data-active-order-dossier-file-category="category.key"
          >
            <div class="team-leader-workbench__dossier-file-toolbar">
              <el-upload
                v-for="duty in dossierFiles?.uploadTasks?.filter(task => task.categoryKey === category.key) || []"
                :key="duty.workTaskId"
                :disabled="activeOrderDossierMutationLocked"
                multiple
                :show-file-list="false"
                :http-request="(options) => uploadDossierFile(category.key, options, duty.workTaskId)"
                v-hasPermi="['mes:pro-edhr-batch-execution:upload']"
                data-active-order-release-report-upload
              >
                <el-button
                  type="primary" :disabled="activeOrderDossierMutationLocked"
                  :loading="Boolean(dossierFileUploadCounts[duty.workTaskId])">上传{{ duty.label }}</el-button>
              </el-upload>
              <el-upload
                v-if="!uploadOnly"
                :disabled="activeOrderDossierMutationLocked"
                multiple
                :show-file-list="false"
                :http-request="(options) => uploadDossierFile(category.key, options)"
                v-hasPermi="[
                  'mes:pro-process-pool-team-leader:maintain',
                  'mes:pro-production-release:pqc-approve',
                  'mes:pro-edhr-batch-execution:upload'
                ]"
                data-active-order-dossier-file-upload
              >
                <el-button
                  type="primary"
                  :disabled="activeOrderDossierMutationLocked"
                  :loading="Boolean(dossierFileUploadCounts[category.key])"
                  :title="activeOrderDossierMutationLockReason"
                >
                  上传文件
                </el-button>
              </el-upload>
            </div>
            <el-alert
              v-if="auditScopeTypeValue === 'BATCH' && detail?.activeOrderStatus?.status === 'NOT_APPLIED'"
              title="尚未申请放行，资料暂不可查询"
              type="info"
              :closable="false"
              show-icon
              data-active-order-dossier-application-pending
            />
            <el-alert
              v-for="(failure, key) in dossierUploadErrors"
              :key="key"
              :title="failure"
              type="error"
              show-icon
              @close="delete dossierUploadErrors[key]"
            />
            <el-alert
              v-if="dossierFileError"
              :title="dossierFileError"
              type="error"
              :closable="false"
              show-icon
            />
            <el-table
              v-if="auditScopeTypeValue !== 'BATCH' || detail?.activeOrderStatus?.status !== 'NOT_APPLIED'"
              v-loading="dossierFileLoading"
              :data="resolveDossierFileCategory(category.key).files"
              size="small"
              border
              :fit="true"
              table-layout="fixed"
              row-key="attachmentId"
              class="team-leader-workbench__active-order-submission-table"
            >
              <el-table-column label="文件名" min-width="220">
                <template #default="{ row }">
                  <el-button
                    link
                    type="primary"
                    data-active-order-dossier-file-preview
                    @click="previewDossierFile(row)"
                  >
                    {{ row.fileName || '-' }}
                  </el-button>
                </template>
              </el-table-column>
              <el-table-column label="大小" min-width="120">
                <template #default="{ row }">{{ formatDossierFileSize(row.fileSize) }}</template>
              </el-table-column>
              <el-table-column label="上传人" min-width="140">
                <template #default="{ row }">{{ row.operatorName || row.operatorId || '-' }}</template>
              </el-table-column>
              <el-table-column label="上传时间" min-width="180">
                <template #default="{ row }">{{ formatDateTime(row.operatedAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" min-width="120" fixed="right">
                <template #default="{ row }">
                  <el-button
                    link
                    type="danger"
                    v-hasPermi="[
                      'mes:pro-process-pool-team-leader:maintain',
                      'mes:pro-production-release:pqc-approve',
                      'mes:pro-edhr-batch-execution:upload'
                    ]"
                    v-if="!uploadOnly || dossierFiles?.uploadTasks?.some(task => task.categoryKey === category.key)"
                    data-active-order-dossier-file-delete
                    :disabled="activeOrderDossierMutationLocked"
                    :title="activeOrderDossierMutationLockReason"
                    @click="deleteDossierFile(category.key, row)"
                  >
                    删除
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-empty
              v-if="
                (auditScopeTypeValue !== 'BATCH' || detail?.activeOrderStatus?.status !== 'NOT_APPLIED') &&
                !dossierFileError && !dossierFileLoading && !resolveDossierFileCategory(category.key).files.length
              "
              :image-size="56"
              description="暂无文件"
            />
          </section>
        </el-tab-pane>
        <el-tab-pane v-if="showSummaryTab && hasDeviations" label="偏差" name="deviation" data-active-order-deviation-tab>
          <DeviationTracePane v-if="props.detail?.activeOrderId && activeTab === 'deviation'" :active-order-id="props.detail.activeOrderId" />
          <el-empty v-else-if="!props.detail?.activeOrderId" description="缺少活跃订单编号，无法查看偏差" />
        </el-tab-pane>
        <el-tab-pane v-if="$slots['review-summary']" label="评审摘要" name="reviewSummary" lazy>
          <slot name="review-summary"></slot>
        </el-tab-pane>
        <el-tab-pane v-if="$slots['void-source']" label="作废来源" name="voidSource" lazy>
          <slot name="void-source"></slot>
        </el-tab-pane>
        <el-tab-pane
          v-if="detail.reworkSource || detail.activeOrderStatus?.status === 'NONCONFORMANCE_REWORK'"
          label="返工"
          name="rework"
          data-active-order-rework-tab
        >
          <template v-if="detail.reworkSource">
            <el-alert type="info" :closable="false" show-icon
              :title="`当前为返工周期；原活跃订单 ${detail.reworkSource.sourceActiveOrderId}，不合格评审 ${detail.reworkSource.reviewCode}`" />
            <ActiveOrderReworkSourcePanel
              :active-order-id="detail.activeOrderId"
              :source="detail.reworkSource"
            />
          </template>
          <el-alert v-else type="warning" :closable="false"
            title="当前为已转返工的原周期记录，请在返工活跃订单中查看后续执行记录。" />
        </el-tab-pane>
        <el-tab-pane
          v-if="showSummaryTab && pqcLossReportRows.length > 0"
          label="PQC检验损耗记录"
          name="pqcLossReport"
          data-active-order-pqc-loss-report-tab
        >
          <section class="team-leader-workbench__pqc-loss-report">
            <table
              class="team-leader-workbench__active-order-summary-table team-leader-workbench__pqc-loss-report-table"
              data-active-order-pqc-loss-report-table
            >
              <tbody>
                <tr>
                  <th colspan="8" class="team-leader-workbench__active-order-summary-title">
                    PQC检验损耗记录
                  </th>
                </tr>
                <tr>
                  <th>产品名称</th>
                  <td>{{ activeOrderWorkOrderDisplay.productName }}</td>
                  <th>型号规格</th>
                  <td>{{ activeOrderWorkOrderDisplay.productSpecification }}</td>
                  <th>批号</th>
                  <td><ProductionBatchCodeLink :code="activeOrderWorkOrderDisplay.batchCode" /></td>
                  <th>生产数量（支）</th>
                  <td>{{ displayDecimal(activeOrderWorkOrderDisplay.quantity) }}</td>
                </tr>
                <tr>
                  <th colspan="8" class="team-leader-workbench__pqc-loss-description">
                    损耗描述（损耗不代表不合格）：
                  </th>
                </tr>
                <tr>
                  <th>损耗日期</th>
                  <th>工序名称</th>
                  <th>损耗数量（支）</th>
                  <th>损耗原因</th>
                  <th>处置方式</th>
                  <th>生产人员/日期</th>
                  <th>检验人员确认日期</th>
                  <th>批准人/日期</th>
                </tr>
                <tr
                  v-for="row in pqcLossReportRows"
                  :key="row.key"
                >
                  <td>{{ row.unqualifiedDateText }}</td>
                  <td>{{ row.processNameText }}</td>
                  <td>{{ row.unqualifiedQuantityText }}</td>
                  <td>{{ row.unqualifiedReasonText }}</td>
                  <td>{{ row.disposalMethodText }}</td>
                  <td>
                    <template
                      v-for="signature in row.productionOperatorSignatures"
                      :key="signature.signatureId"
                    >
                      <button
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-pqc-loss-production-signature
                        @click="openActiveOrderSignatureRecord(signature)"
                      >
                        {{ formatActiveOrderSignatureCellText(signature) }}
                      </button>
                    </template>
                    <span v-if="!row.productionOperatorSignatures.length">
                      {{ blankSummaryField }}
                    </span>
                  </td>
                  <td>
                    <template
                      v-for="signature in row.inspectorSignatures"
                      :key="signature.signatureId"
                    >
                      <button
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-pqc-loss-inspector-signature
                        @click="openActiveOrderSignatureRecord(signature)"
                      >
                        {{ formatActiveOrderSignatureCellText(signature) }}
                      </button>
                    </template>
                    <span v-if="!row.inspectorSignatures.length">
                      {{ blankSummaryField }}
                    </span>
                  </td>
                  <td>
                    <template
                      v-for="signature in row.approverSignatures"
                      :key="signature.signatureId"
                    >
                      <button
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-pqc-loss-approver-signature
                        @click="openActiveOrderSignatureRecord(signature)"
                      >
                        {{ formatActiveOrderSignatureCellText(signature) }}
                      </button>
                    </template>
                    <span v-if="!row.approverSignatures.length">
                      {{ row.reviewStatusText }}
                    </span>
                  </td>
                </tr>
                <tr v-if="!pqcLossReportRows.length">
                  <td colspan="8">暂无PQC检验损耗记录</td>
                </tr>
              </tbody>
            </table>
          </section>
        </el-tab-pane>
        <el-tab-pane
          v-if="hasReleasedCorrections"
          label="更正"
          name="releasedCorrections"
          lazy
          data-active-order-released-corrections-tab
        >
          <ReleasedCorrectionPanel
            v-if="releasedBatchId"
            :key="releasedBatchId"
            :batch-id="releasedBatchId"
            :active-order-id="detail.activeOrderId"
            :read-only="readOnly"
            @saved="$emit('retry')"
          />
        </el-tab-pane>
        <el-tab-pane v-if="hasCorrections" label="补正历史" name="correctionHistory" data-active-order-correction-history-tab>
          <ActiveOrderCorrectionHistoryPanel
            v-if="activeTab === 'correctionHistory'"
            :context="signatureEvidenceContext"
            @signature="signatureEvidenceViewer.open"
          />
        </el-tab-pane>
        <el-tab-pane
          v-if="showSummaryTab"
          label="操作记录"
          name="operationRecords"
          data-active-order-operation-records-tab
        >
            <table
              v-if="detail.operationFacts?.length"
              class="team-leader-workbench__active-order-summary-table"
              data-active-order-summary-operation-facts-table
            >
              <tbody>
                <tr>
                  <th colspan="4" class="team-leader-workbench__active-order-summary-title">
                    操作记录
                  </th>
                </tr>
                <tr>
                  <th>操作</th>
                  <th>操作人</th>
                  <th>结果</th>
                  <th>实际完成时间 / 发生时间</th>
                </tr>
                <template v-for="fact in detail.operationFacts" :key="`${fact.sourceType}:${fact.operationType}:${fact.id}`">
                  <tr
                    data-active-order-operation-fact
                    :data-active-order-operation-type="fact.operationType"
                  >
                    <td>{{ formatActiveOrderOperationType(fact) }}</td>
                    <td>
                      <button v-if="fact.signatureId" type="button" class="team-leader-workbench__signature-link"
                        @click="openActiveOrderSignatureRecord(toOperationFactSignature(fact))">{{ fact.actorName }}</button>
                      <template v-else>{{ fact.actorName }}</template>
                    </td>
                    <td>{{ isApprovedReleaseFact(fact) ? '批准放行' : formatActiveOrderOperationResultStatus(fact.resultStatus) }}</td>
                    <td>{{ fact.signatureId ? signatureRecordSignedAt(fact.completedAt, false) : formatDateTime(fact.occurredAt) }}</td>
                  </tr>
                  <tr v-if="productionTraceReason(fact)" data-active-order-production-trace-reason>
                    <td colspan="4" class="team-leader-workbench__operation-fact-evidence-value">
                      {{ productionTraceReason(fact) }}
                    </td>
                  </tr>
                  <tr v-if="fact.operationType === 'PQC_RESUBMIT'" data-active-order-pqc-resubmission-signature>
                    <td colspan="4">
                      重新提交签名
                      <button type="button" class="team-leader-workbench__signature-link"
                        :disabled="!fact.signatureId" @click="openActiveOrderSignatureRecord(toOperationFactSignature(fact))">
                        {{ formatOperationFactSignatureText(fact) }}
                      </button>
                    </td>
                  </tr>
                  <tr v-if="fact.handoverReason" data-market-release-handover-history>
                    <td colspan="4">原办理人：{{ fact.handoverFromName }}；接收人：{{ fact.handoverToName }}；原因：{{ fact.handoverReason }}</td>
                  </tr>
                  <tr v-if="isApprovedReleaseFact(fact)" data-active-order-release-trace>
                    <td colspan="4">
                      <ActiveOrderReleaseOpinion
                        v-if="activeTab === 'operationRecords'"
                        :context="signatureEvidenceContext"
                        :fact="fact"
                      />
                      <button type="button" class="team-leader-workbench__signature-link"
                        :disabled="!fact.signatureId" @click="openActiveOrderSignatureRecord(toOperationFactSignature(fact))">
                        {{ formatOperationFactSignatureText(fact) }}
                      </button>
                    </td>
                  </tr>
                  <tr v-else-if="hasNonconformanceEvidence(fact)" data-active-order-operation-ncr-trace>
                    <td colspan="4">
                      <div
                        class="team-leader-workbench__operation-fact-evidence"
                        data-active-order-operation-ncr-evidence
                      >
                        <div class="team-leader-workbench__operation-fact-evidence-grid">
                          <div class="team-leader-workbench__operation-fact-evidence-item">
                            <span class="team-leader-workbench__operation-fact-evidence-label">
                              不合格原因
                            </span>
                            <span class="team-leader-workbench__operation-fact-evidence-value">
                              {{ fact.nonconformanceReason || '--' }}
                            </span>
                          </div>
                          <div
                            v-if="fact.operationType !== 'NONCONFORMANCE_REVIEW_CREATE'"
                            class="team-leader-workbench__operation-fact-evidence-item"
                          >
                            <span class="team-leader-workbench__operation-fact-evidence-label">
                              评审意见
                            </span>
                            <span class="team-leader-workbench__operation-fact-evidence-value">
                              {{ fact.reviewOpinion || '--' }}
                            </span>
                          </div>
                          <div
                            v-if="fact.operationType !== 'NONCONFORMANCE_REVIEW_CREATE'"
                            class="team-leader-workbench__operation-fact-evidence-item"
                          >
                            <span class="team-leader-workbench__operation-fact-evidence-label">
                              处置结果
                            </span>
                            <span class="team-leader-workbench__operation-fact-evidence-value">
                              {{ resolveNonconformanceDispositionLabel(fact.disposition) }}
                            </span>
                          </div>
                          <div class="team-leader-workbench__operation-fact-evidence-item">
                            <span class="team-leader-workbench__operation-fact-evidence-label">
                              电子签名
                            </span>
                            <button
                              type="button"
                              class="team-leader-workbench__signature-link team-leader-workbench__operation-fact-evidence-value"
                              data-active-order-summary-operation-signature
                              :disabled="!fact.signatureId"
                              @click="openActiveOrderSignatureRecord(toOperationFactSignature(fact))"
                            >
                              {{ formatOperationFactSignatureText(fact) }}
                            </button>
                          </div>
                          <div
                            v-if="
                              fact.operationType !== 'NONCONFORMANCE_REVIEW_CREATE' &&
                              resolveNonconformanceReviewMaterials(fact).length
                            "
                            class="team-leader-workbench__operation-fact-evidence-item"
                          >
                            <span class="team-leader-workbench__operation-fact-evidence-label">
                              评审材料
                            </span>
                            <div
                              class="team-leader-workbench__operation-fact-evidence-value"
                            >
                              <div
                                v-for="(material, materialIndex) in resolveNonconformanceReviewMaterials(fact)"
                                :key="materialIndex"
                              >
                                <el-button
                                  link
                                  type="primary"
                                  class="team-leader-workbench__operation-fact-evidence-value"
                                  data-active-order-ncr-review-material-preview
                                  @click="previewNonconformanceReviewMaterial(material)"
                                >
                                  {{ material.fileName }}
                                </el-button>
                              </div>
                            </div>
                          </div>
                        </div>
                      </div>
                    </td>
                  </tr>
                </template>
              </tbody>
            </table>
          <el-empty v-else :image-size="56" description="暂无操作记录" />
        </el-tab-pane>
      </el-tabs>
      <el-dialog
        v-model="productionRecordFormVisible"
        width="1180px"
        class="team-leader-workbench__production-record-form-dialog"
        data-active-order-production-record-form-dialog
        :title="`${selectedProductionRecordProcess?.processName || ''}生产记录表单`"
      >
        <section
          v-if="selectedProductionRecordProcess"
          class="team-leader-workbench__production-record-form"
        >
          <div class="team-leader-workbench__production-record-form-title">
            <h3 class="team-leader-workbench__production-record-process-title">
              {{ selectedProductionRecordProcess.processName }}
            </h3>
            <span
              class="team-leader-workbench__production-record-key-flag"
              :class="{
                'is-key': selectedProductionRecordProcess.keyFlag,
                'is-non-key': !selectedProductionRecordProcess.keyFlag
              }"
              data-active-order-production-record-key-flag
            >
              {{ selectedProductionRecordProcess.keyFlag ? '关键工序' : '非关键工序' }}
            </span>
          </div>
          <div class="team-leader-workbench__production-record-meta">
            <div>
              <span>工序名称</span>
              <strong>{{ selectedProductionRecordProcess.processName }}</strong>
            </div>
            <div>
              <span>生产批号</span>
              <strong><ProductionBatchCodeLink :code="detail.batchCode" /></strong>
            </div>
            <div>
              <span>产品规格</span>
              <strong>{{ activeOrderProductSpecificationText }}</strong>
            </div>
            <div>
              <span>生产订单</span>
              <strong><WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" /></strong>
            </div>
          </div>
          <div
            v-if="selectedProductionInputMaterials.length"
            class="team-leader-workbench__production-record-input-materials"
            data-active-order-production-record-input-materials
          >
            <div class="team-leader-workbench__production-record-section-title">
              输入物料批次号
            </div>
            <el-table
              :data="selectedProductionInputMaterials"
              size="small"
              border
              :fit="true"
              table-layout="fixed"
              row-key="materialCode"
              class="team-leader-workbench__production-record-table"
            >
              <el-table-column label="输入物料编码" min-width="135">
                <template #default="{ row }">
                  <MaterialCodeLink v-bind="inputMaterialCodeProps(row)" empty-text="未记录" />
                </template>
              </el-table-column>
              <el-table-column label="输入物料名称" min-width="150">
                <template #default="{ row }">
                  {{ row.materialName || '未记录' }}
                  <div v-for="requirement in row.registrationRequirements" :key="requirement">注册要求 · {{ requirement }}</div>
                </template>
              </el-table-column>
              <el-table-column label="规格型号" min-width="135">
                <template #default="{ row }">{{ row.materialSpecification || '未记录' }}</template>
              </el-table-column>
              <el-table-column label="批号" min-width="170">
                <template #default="{ row }">
                  <span data-active-order-production-record-input-material-batch>
                    <template v-if="row.replacements?.length">
                      <span v-if="!detail.completionPickSnapshotPresent">预览 · 待完工回填</span>
                      <div v-for="part in row.replacements" :key="part.materialCode">
                        <strong>{{ part.materialCode }} {{ part.picks[0]?.materialName }}</strong>
                        <div v-for="line in part.picks" :key="line.documentId + '/' + line.lineKey">
                          原批号 {{ line.lotNumber || '缺少批号' }} · {{ line.quantity }} {{ line.unit }} · {{ line.billNo }}
                          <div v-if="line.mappedLotNumber" class="mapped-lot">映射批号 {{ line.mappedLotNumber }}</div>
                        </div>
                      </div>
                    </template>
                    <template v-else>{{ formatActiveOrderBatchCodes(row.batchCodes) }}</template>
                    <div v-for="line in row.mappedSupplements" :key="'supplement-' + line.itemId">
                      补料 {{ line.materialCode }} · {{ line.billNo }} · {{ supplementStatus(line.documentStatus) }} · 原批号 {{ line.lot || '缺少补料批号' }} · {{ line.quantity }}
                      <div v-if="line.mappedLotNumber" class="mapped-lot">映射批号 {{ line.mappedLotNumber }}</div>
                    </div>
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="领料单号" min-width="190">
                <template #default="{ row }">
                  <span data-active-order-production-record-input-material-pick-list>
                    {{ formatProductionInputMaterialPickListEvidence(row) }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="订单实发数量" min-width="105">
                <template #default="{ row }">{{ row.replacements?.length ? replacementQuantity(row) : formatTraceQuantity(row.actualQuantity) }}</template>
              </el-table-column>
              <el-table-column label="来源说明" min-width="220">
                <template #default="{ row }">{{ formatInputMaterialSource(row).replace(/。+$/, '') }}。领料数量不代表本工序实际消耗。</template>
              </el-table-column>
            </el-table>
          </div>
          <table
            v-if="selectedProductionRecordRows.length"
            class="team-leader-workbench__production-record-table team-leader-workbench__production-record-two-line-table"
            data-active-order-production-record-two-line-table
          >
            <thead>
              <tr>
                <th>提交时间</th>
                <th>输出物料编码</th>
                <th>输出物料名称</th>
                <th>规格型号</th>
                <th>提交生产数量</th>
                <th>提交损耗数量</th>
                <th>总数量</th>
                <th>清场确认</th>
                <th>物料确认</th>
                <th>清洁确认</th>
                <th>操作人签名</th>
                <th>复核人签名</th>
              </tr>
            </thead>
            <tbody>
              <template
                v-for="row in selectedProductionRecordRows"
                :key="row.key"
              >
                <tr
                  v-for="(output, outputIndex) in row.outputRows"
                  :key="outputIndex"
                  data-active-order-production-record-main-row
                >
                  <td v-if="outputIndex === 0" :rowspan="row.outputRows.length">
                    {{ formatDateTime(row.submittedAt) }}
                    <small class="block">{{ formatProductionRecordReviewStatus(row.reviewStatus) }}</small>
                  </td>
                  <td><MaterialCodeLink :code="output.material?.materialCode" empty-text="本次提交未记录输出物料" /></td>
                  <td>
                    {{ output.material?.materialName || '本次提交未记录输出物料' }}
                    <small v-if="output.material && output.outputQuantity === 0 && output.lossQuantity === 0" class="block">
                      本笔该物料无产出及损耗
                    </small>
                  </td>
                  <td>{{ output.material?.materialSpecification || '未记录' }}</td>
                  <td>{{ formatProductQuantity(output.outputQuantity) }}</td>
                  <td>{{ formatProductQuantity(output.lossQuantity) }}</td>
                  <td>{{ formatProductQuantity(output.totalQuantity) }}</td>
                  <template v-if="outputIndex === 0">
                    <td :rowspan="row.outputRows.length">{{ formatProductionRecordClearanceConfirmation(row.clearanceConfirmations, 'workplace') }}</td>
                    <td :rowspan="row.outputRows.length">{{ formatProductionRecordClearanceConfirmation(row.clearanceConfirmations, 'material') }}</td>
                    <td :rowspan="row.outputRows.length">{{ formatProductionRecordClearanceConfirmation(row.clearanceConfirmations, 'cleaning') }}</td>
                    <td :rowspan="row.outputRows.length">
                      <button
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-production-record-submitter-signature
                        :disabled="!row.submitterSignature?.signatureId"
                        @click="openActiveOrderSignatureRecord(row.submitterSignature)"
                      >
                        {{ formatActiveOrderSignatureCellText(row.submitterSignature) }}
                      </button>
                    </td>
                    <td :rowspan="row.outputRows.length">
                      <button
                        type="button"
                        class="team-leader-workbench__signature-link"
                        data-active-order-production-record-reviewer-signature
                        :disabled="!row.reviewerSignature?.signatureId"
                        @click="openActiveOrderSignatureRecord(row.reviewerSignature)"
                      >
                        {{ formatActiveOrderSignatureCellText(row.reviewerSignature) }}
                      </button>
                    </td>
                  </template>
                </tr>
                <tr data-active-order-production-record-device-row>
                  <td colspan="12">
                    <div
                      v-if="buildProductionRecordRowDeviceGroups(row).length"
                      class="team-leader-workbench__production-record-device-row-content"
                    >
                      <section
                        v-for="deviceGroup in buildProductionRecordRowDeviceGroups(row)"
                        :key="`${row.key}-${deviceGroup.key}`"
                        class="team-leader-workbench__production-record-device-card"
                      >
                        <div class="team-leader-workbench__production-record-device-card-title">
                          <span>设备名称：{{ deviceGroup.deviceNameText }}</span>
                          <span>设备编号：{{ deviceGroup.deviceCodeText }}</span>
                          <span
                            :class="{ 'team-leader-workbench__production-record-warning': deviceGroup.meteringOutOfPeriod }"
                          >
                            计量状态：{{ deviceGroup.meteringValidityText }}
                          </span>
                        </div>
                        <table
                          class="team-leader-workbench__production-record-parameter-mini-table"
                          data-active-order-production-record-parameter-horizontal-table
                        >
                          <thead>
                            <tr>
                              <th
                                v-for="parameter in deviceGroup.parameters"
                                :key="`${parameter.key}-name`"
                                :colspan="2"
                                :class="{ 'team-leader-workbench__production-record-warning': parameter.outOfRange }"
                              >
                                {{ parameter.parameterNameText }}
                              </th>
                            </tr>
                            <tr>
                              <template
                                v-for="parameter in deviceGroup.parameters"
                                :key="`${parameter.key}-headers`"
                              >
                                <th>参考值</th>
                                <th>实际值</th>
                              </template>
                            </tr>
                          </thead>
                          <tbody>
                            <tr>
                              <template
                                v-for="parameter in deviceGroup.parameters"
                                :key="parameter.key"
                              >
                              <td data-active-order-production-record-parameter-reference>
                                {{ parameter.parameterRangeText }}
                              </td>
                              <td
                                :class="{ 'team-leader-workbench__production-record-warning': parameter.outOfRange }"
                                data-active-order-production-record-parameter-actual
                              >
                                {{ parameter.parameterValueText }}
                                      <small v-if="parameter.source?.correctionHistory?.length">（已更正）</small>
                                      <small v-if="releasedBatchId && parameter.source?.correctionBlockedReason">{{ parameter.source.correctionBlockedReason }}</small>
                                      <ReleasedParameterEditor
                                        v-if="releasedBatchId && parameter.source && (parameter.source.correctionKey || parameter.source.correctionHistory?.length)"
                                        :key="releasedBatchId + parameter.key"
                                        :batch-id="releasedBatchId"
                                        :parameter="parameter.source"
                                        :read-only="readOnly"
                                        @saved="$emit('retry')"
                                      />
                              </td>
                              </template>
                            </tr>
                          </tbody>
                        </table>
                      </section>
                    </div>
                    <span v-else>暂无设备信息</span>
                  </td>
                </tr>
              </template>
            </tbody>
          </table>
          <el-empty v-else :image-size="56" description="暂无可生成的生产提交记录，报工和损耗数量待核实" />
          <div v-if="selectedProductionRecordRows.length" class="team-leader-workbench__production-record-totals">
            <strong>工序报工汇总（含未批准）</strong>
            <span>生产数量：{{ formatProductQuantity(productionRecordTotals.outputQuantity) }}</span>
            <span>损耗数量：{{ formatProductQuantity(productionRecordTotals.lossQuantity) }}</span>
            <span>合计数量：{{ formatProductQuantity(productionRecordTotals.totalQuantity) }}</span>
          </div>
        </section>
      </el-dialog>
      <el-dialog
        v-model="pqcInspectionRecordFormVisible"
        width="96vw"
        class="team-leader-workbench__pqc-inspection-record-form-dialog"
        data-active-order-pqc-inspection-record-form-dialog
        title="过程检验记录"
      >
        <section class="team-leader-workbench__pqc-inspection-record-form">
          <div class="team-leader-workbench__production-record-form-title">
            <h3>过程检验记录</h3>
            <span>{{ detail.routeName }}</span>
          </div>
          <div class="team-leader-workbench__production-record-meta">
            <div>
              <span>生产订单</span>
              <strong><WorkOrderCodeLink :code="detail.workOrderCode" :work-order-id="detail.workOrderId" /></strong>
            </div>
            <div>
              <span>生产批号</span>
              <strong><ProductionBatchCodeLink :code="detail.batchCode" /></strong>
            </div>
            <div>
              <span>产品规格</span>
              <strong>{{ activeOrderProductSpecificationText }}</strong>
            </div>
            <div>
              <span>累计提交检验数量（含待审）</span>
              <strong>{{ pqcInspectionRecordSummary.inspectionQuantityText }}</strong>
            </div>
            <div>
              <span>累计PQC提交（含待审）</span>
              <strong>{{ pqcInspectionRecordSummary.submissionCount }} 次</strong>
              <small v-if="pqcInspectionRecordSummary.concessionCount">QA 已批准让步 {{ pqcInspectionRecordSummary.concessionCount }} 次</small>
            </div>
            <div>
              <span>{{ pqcReleaseApplicationId != null ? '检验项目' : '已批准检验项目' }}</span>
              <strong>{{ pqcInspectionRecordSummary.itemCount }} 项</strong>
            </div>
            <div>
              <span>{{ pqcReleaseApplicationId != null ? '最终检验结论' : '样本检验结论' }}</span>
              <strong :data-pqc-judgement="pqcInspectionRecordSummary.judgementText">{{ pqcInspectionRecordSummary.judgementText }}</strong>
            </div>
            <div>
              <span>批次数量</span>
              <strong>{{ pqcInspectionRecordSummary.batchQuantityText }}</strong>
            </div>
          </div>
          <table
            v-if="pqcInspectionRecordRows.length"
            class="team-leader-workbench__pqc-inspection-record-table"
            data-pqc-inspection-record-form-table
            aria-label="过程检验记录"
          >
            <colgroup>
              <col class="team-leader-workbench__pqc-inspection-record-col-sequence" />
              <col class="team-leader-workbench__pqc-inspection-record-col-date" />
              <col class="team-leader-workbench__pqc-inspection-record-col-project" />
              <col class="team-leader-workbench__pqc-inspection-record-col-item" />
              <col class="team-leader-workbench__pqc-inspection-record-col-method" />
              <col class="team-leader-workbench__pqc-inspection-record-col-standard" />
              <col class="team-leader-workbench__pqc-inspection-record-col-type" />
              <col class="team-leader-workbench__pqc-inspection-record-col-quantity" />
              <col class="team-leader-workbench__pqc-inspection-record-col-result" />
              <col class="team-leader-workbench__pqc-inspection-record-col-equipment" />
              <col class="team-leader-workbench__pqc-inspection-record-col-judgement" />
              <col class="team-leader-workbench__pqc-inspection-record-col-person" />
              <col class="team-leader-workbench__pqc-inspection-record-col-person" />
            </colgroup>
            <thead>
              <tr>
                <th>序号</th>
                <th>检验日期</th>
                <th colspan="4">检验项目</th>
                <th>检验类型</th>
                <th>检测数量（支）</th>
                <th>检测结果</th>
                <th>检验设备</th>
                <th>判定</th>
                <th>检验员签名</th>
                <th>复核人签名</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in pqcInspectionRecordRows" :key="row.key">
                <td
                  v-if="row.isSequenceFirstRow"
                  :rowspan="row.sequenceRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-center-cell"
                >
                  {{ row.sequenceText }}
                </td>
                <td
                  v-if="row.isInspectionDateFirstRow"
                  :rowspan="row.inspectionDateRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-center-cell"
                >
                  {{ row.inspectionDateText }}
                </td>
                <td
                  v-if="row.isQaProcessFirstRow"
                  :rowspan="row.qaProcessRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-common-cell"
                  data-pqc-inspection-record-common-cell
                  data-pqc-inspection-record-common-process
                >
                  {{ row.qaProcessName }}
                </td>
                <td
                  v-if="row.isItemFirstRow"
                  :rowspan="row.itemRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-common-cell"
                  data-pqc-inspection-record-common-cell
                  data-pqc-inspection-record-common-item
                >
                  {{ row.itemNameText }}
                </td>
                <td
                  v-if="row.isMethodFirstRow"
                  :rowspan="row.methodRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-common-cell"
                  data-pqc-inspection-record-common-cell
                  data-pqc-inspection-record-common-method
                >
                  {{ row.inspectionMethodText }}
                </td>
                <td
                  v-if="row.isStandardFirstRow"
                  :rowspan="row.standardRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-common-cell"
                  data-pqc-inspection-record-common-cell
                  data-pqc-inspection-record-common-standard
                >
                  {{ row.standardText }}
                </td>
                <td class="team-leader-workbench__pqc-inspection-record-type-cell">
                  {{ row.inspectionTypeText }}
                </td>
                <td class="team-leader-workbench__pqc-inspection-record-center-cell">
                  {{ row.inspectionQuantityText }}
                </td>
                <td data-pqc-inspection-record-result-cell>
                  <template v-if="pqcReleaseApplicationId != null">
                    {{ row.resultText }}
                    <details><summary>原始样本记录</summary>{{ row.rawEvidenceText }}</details>
                  </template>
                  <details v-else><summary>{{ row.sampleSummaryText }}</summary>{{ row.resultText }}</details>
                </td>
                <td
                  v-if="row.isEquipmentFirstRow"
                  :rowspan="row.equipmentRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-center-cell"
                  data-pqc-inspection-record-equipment-cell
                >
                  {{ row.equipmentText }}
                </td>
                <td
                  v-if="row.isJudgementFirstRow"
                  :rowspan="row.judgementRowSpan"
                  class="team-leader-workbench__pqc-inspection-record-judgement-cell"
                  :data-pqc-judgement="row.judgementText"
                >
                  {{ row.judgementText }}
                </td>
                <td>
                  <div class="team-leader-workbench__signature-stack">
                    <button
                      v-for="signature in row.submitterSignatures"
                      :key="`pqc-submitter-${row.key}-${signature.signatureId}`"
                      type="button"
                      class="team-leader-workbench__signature-link"
                      data-active-order-pqc-inspection-record-inspector-signature
                      :disabled="!signature.signatureId"
                      @click="openActiveOrderSignatureRecord(signature)"
                    >
                      {{ formatActiveOrderSignatureCellText(signature) }}
                    </button>
                    <span v-if="!row.submitterSignatures.length">未签名</span>
                  </div>
                </td>
                <td>
                  <div class="team-leader-workbench__signature-stack">
                    <button
                      v-for="signature in row.reviewerSignatures"
                      :key="`pqc-reviewer-${row.key}-${signature.signatureId}`"
                      type="button"
                      class="team-leader-workbench__signature-link"
                      data-active-order-pqc-inspection-record-reviewer-signature
                      :disabled="!signature.signatureId"
                      @click="openActiveOrderSignatureRecord(signature)"
                    >
                      {{ formatActiveOrderSignatureCellText(signature) }}
                    </button>
                    <span v-if="!row.reviewerSignatures.length">未签名</span>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
          <el-empty v-else :image-size="56" description="暂无PQC检验记录" />
        </section>
      </el-dialog>
      <Dialog
        :title="selectedDossierPreviewTitle || '附件在线预览'"
        v-model="dossierPreviewDialogVisible"
        width="1120px"
        destroy-on-close
      >
        <ProtectedPdfViewer
          v-if="selectedDossierPreviewSource"
          :preview-source="selectedDossierPreviewSource"
          :title="selectedDossierPreviewTitle || '附件在线预览'"
        />
        <el-empty v-else description="暂无可预览附件" />
      </Dialog>
      <el-dialog
        title="电子签名详情"
        v-model="signatureEvidenceViewer.state.visible"
        width="min(760px, calc(100vw - 32px))"
        class="active-order-signature-dialog"
        destroy-on-close
        @close="signatureEvidenceViewer.close"
      >
        <template #header><h2 class="signature-detail__title">电子签名详情</h2><p class="signature-detail__subtitle">查看签署信息与签署说明</p></template>
        <el-alert v-if="signatureEvidenceViewer.state.error" :title="signatureEvidenceViewer.state.error" type="error" :closable="false" show-icon data-active-order-signature-error />
        <el-skeleton v-else-if="signatureEvidenceViewer.state.loading" :rows="8" animated />
        <div v-else-if="signatureEvidenceViewer.state.selected" class="signature-detail" data-active-order-signature-evidence>
          <div class="signature-detail__summary">
            <div class="signature-detail__person"><span class="signature-detail__avatar"><Icon icon="ep:user" :size="26" /></span><div><span>签署人</span><strong>{{ signatureEvidenceViewer.state.selected.signerName || '未记录' }}</strong></div></div>
            <div><span>业务动作</span><strong>{{ signatureActionLabel(signatureEvidenceViewer.state.selected.evidence) }}</strong></div>
            <div><span>签署时间</span><strong>{{ signatureEvidenceViewer.state.selected.evidence.signedAt == null ? '签署时间未记录' : signatureRecordSignedAt(signatureEvidenceViewer.state.selected.evidence.signedAt, false) }}</strong></div>
          </div>
          <el-alert
            v-if="!signatureEvidenceViewer.state.selected.evidence.actorDisplayName?.trim()"
            title="原签时姓名快照未记录"
            description="该签名证据缺少签署时姓名，无法据此核实当时姓名；不会用当前账号姓名补写。姓名证据缺失与本地摘要、时间值核验分别展示。"
            type="warning"
            :closable="false"
            show-icon
            data-active-order-signature-identity-missing
          />
          <section class="signature-detail__section">
            <h3>签署信息</h3>
            <dl class="signature-detail__fields">
              <div><dt>原签时姓名</dt><dd>{{ signatureEvidenceViewer.state.selected.evidence.actorDisplayName || '未记录' }}</dd></div>
              <div><dt>签名含义</dt><dd>{{ signatureEvidenceViewer.state.selected.evidence.meaningLabel || '未记录' }}</dd></div>
              <div><dt>签署账号编号</dt><dd>{{ signatureEvidenceViewer.state.selected.evidence.actorId }}</dd></div>
              <div>
                <dt>实际完成时间（北京时间）</dt>
                <dd>
                  {{ signatureRecordSignedAt(signatureEvidenceViewer.state.selected.evidence.businessOccurredAt ?? signatureEvidenceViewer.state.selected.evidence.signedAt, false) }}
                  <span v-if="signatureEvidenceViewer.state.selected.evidence.businessOccurredAt == null && signatureEvidenceViewer.state.selected.evidence.signedAt != null">（按电子签名时间）</span>
                </dd>
              </div>
              <div><dt>业务时区</dt><dd>{{ signatureEvidenceViewer.state.selected.evidence.timeZone || '未记录' }}</dd></div>
              <div><dt>认证方式</dt><dd>{{ signatureAuthenticationLabel(signatureEvidenceViewer.state.selected.evidence.authenticationMethod) }}</dd></div>
              <div><dt>签名编号</dt><dd>{{ signatureEvidenceViewer.state.selected.evidence.id }}</dd></div>
            </dl>
          </section>
          <section class="signature-detail__section">
            <h3>签署说明</h3>
            <dl class="signature-detail__fields signature-detail__fields--single"><div><dt>签署原因</dt><dd>{{ signatureEvidenceViewer.state.selected.evidence.reason || '未记录' }}</dd></div></dl>
          </section>
          <details class="signature-detail__verification">
            <summary><strong>核验详情</strong><span>完整性、时间及审计关联信息</span><Icon icon="ep:arrow-right" :size="16" /></summary>
            <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="原记录完整性状态">{{ verificationStatusLabel(signatureEvidenceViewer.state.selected.evidence.verificationStatus) }}</el-descriptions-item>
          <el-descriptions-item label="本次完整性核验">
            <el-tag :type="signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).type">
              {{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).label }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="本地摘要核验">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).digest }}</el-descriptions-item>
          <el-descriptions-item label="时间值核验">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).time }}</el-descriptions-item>
          <el-descriptions-item label="创建审计绑定">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).audit }}</el-descriptions-item>
          <el-descriptions-item label="核验范围">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).scope }}</el-descriptions-item>
          <el-descriptions-item label="时间来源">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).timeSource }}</el-descriptions-item>
          <el-descriptions-item label="时间信任">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).timeTrust }}</el-descriptions-item>
          <el-descriptions-item label="核验原因" :span="2">{{ signatureVerificationDisplay(signatureEvidenceViewer.state.selected.verification).reasons }}<details><summary>技术详情</summary>{{ signatureEvidenceViewer.state.selected.verification.reasonCodes.join('；') }}</details></el-descriptions-item>

            </el-descriptions>
          </details>
        </div>
        <template #footer><el-button class="signature-detail__close" type="primary" @click="signatureEvidenceViewer.close">关闭</el-button></template>
      </el-dialog>
    </template>
  </div>
</template>

<script setup lang="ts">
import { businessDisplayText } from '@/utils/errorMessage'
import { internalLossApproved } from './materialBalance'
import { displayDecimal } from '@/utils/decimalDisplay'
import {
  isReleaseInspectionIncomplete,
  mergeReleaseItemJudgements,
  releaseMeasurementText,
  releaseRawEvidenceText,
  summarizeReleaseJudgements
} from './pqcReleaseJudgement'
import { readPreference, rememberPreference } from '@/hooks/web/useOperationPreferences'
import { matchesPqcSourceEvent } from './pqcSourceEvent'
import { checkPermi } from '@/utils/permission'
import ProductionBatchCodeLink from '@/components/ProductionBatchCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import MaterialBalance from './MaterialBalance.vue'
import InputLossDetails from './InputLossDetails.vue'
import ActiveOrderReleaseOpinion from './ActiveOrderReleaseOpinion.vue'
import MaterialCodeLink from '@/components/MaterialCodeLink.vue'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type UploadRequestOptions } from 'element-plus'
import type {
  ActiveOrderDossierFileCategoryVO,
  ActiveOrderDossierFileItemVO,
  ActiveOrderDossierFilesRespVO,
  TeamLeaderActiveOrderDetailRespVO,
  TeamLeaderActiveOrderInputMaterialDetailRespVO,
  TeamLeaderActiveOrderPickListDocumentRespVO,
  ReviewPickTrace,
  TeamLeaderActiveOrderPqcSubmissionDetailRespVO,
  TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO,
  TeamLeaderActiveOrderProcessDetailRespVO,
  TeamLeaderActiveOrderOperationFactRespVO,
  TeamLeaderActiveOrderClearanceConfirmationRespVO,
  TeamLeaderActiveOrderSubmissionDetailRespVO,
  TeamLeaderActiveOrderSubmissionDeviceDetailRespVO,
  TeamLeaderActiveOrderSubmissionDeviceParameterRespVO,
  TeamLeaderActiveOrderSubmissionMaterialDetailRespVO,
  TeamLeaderActiveOrderSignatureDetailRespVO,
  TeamLeaderActiveOrderSupplementMaterialDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'
import {
  getEdhrBatchActiveOrderDossierFiles,
  type EdhrBatchActiveOrderDossierQuery
} from '@/api/mes/pro/edhr/batchExecution'
import {
  deleteActiveOrderDossierFile,
  getActiveOrderDossierFiles,
  getReviewDossierFiles,
  uploadActiveOrderDossierFile
} from '@/api/mes/pro/processpool/teamLeader'
import { useUserStore } from '@/store/modules/user'
import {
  type ActiveOrderAuditScope,
  type ActiveOrderAuditIdentity
} from '@/api/mes/pro/edhr/activeOrderAudit'
import type { ProWorkOrderVO } from '@/api/mes/pro/workorder'
import type { ErpProductionMaterialListVO } from '@/api/erp/production/material-list'
import {
  buildMesEdhrNonconformanceReviewMaterialPreviewSource,
  buildMesActiveOrderDossierFilePreviewSource,
  type OnlineFilePreviewSource
} from '@/api/common/filePreview'
import { formatDateTimeValue } from '@/utils/formatTime'
import {
  getActiveOrderSignatureEvidence,
  type ActiveOrderSignatureScope,
  type ActiveOrderSignatureIdentity
} from '@/api/mes/pro/edhr/activeOrderSignature'
import type { ActiveOrderSignatureEvidence } from '@/api/mes/pro/edhr/activeOrderSignature'
import { signatureVerificationDisplay } from './activeOrderSignatureVerificationDisplay'
import { formatSignatureLinkText, signatureRecordSignedAt } from '@/views/signature-governance/components/signatureRecordEvidence'
import { summaryReportReviewLines } from './activeOrderSummaryReportReview'
import {
  replacementLabels, replacementQuantity, mappedPickTotal, hasMappedMissingLot, supplementStatus,
  replacementTraces, lookupReplacement, sourceLotLabels
} from './replacementTrace'
import { formatInputMaterialSource, hasFormalInputMaterialEvidence, inputMaterialEvidenceKey } from './activeOrderMaterialTrace'
import { verificationStatusLabel, nonconformanceDispositionLabel, pickDocumentStatusLabel } from './activeOrderDisplayLabels'
import { createActiveOrderSignatureEvidenceViewer, type SignatureBusinessContext } from './activeOrderSignatureEvidenceViewer'
import { formatParameterRanges, inParameterRanges } from '../../shared/parameterRanges'
import ReleasedParameterEditor from './ReleasedParameterEditor.vue'
import ActiveOrderCorrectionHistoryPanel from './ActiveOrderCorrectionHistoryPanel.vue'
import ActiveOrderReworkSourcePanel from './ActiveOrderReworkSourcePanel.vue'
import { resolveUrlPathFileName } from '@/utils/fileName'
import { parseExactIntegerJson } from '@/utils/exactIntegerJson'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import ActiveOrderFormalLossSummary from './ActiveOrderFormalLossSummary.vue'
import ReleaseOrderExceptions from '../../production-release/components/ReleaseOrderExceptions.vue'
import type { ReleaseOrderException } from '@/api/mes/pro/productionRelease'
import DeviationTracePane from '@/views/mes/pro/edhr/components/DeviationTracePane.vue'
import { getDeviationPage } from '@/api/mes/pro/edhr/deviation'
import { getActiveOrderCorrections } from '@/api/mes/pro/edhr/activeOrderCorrection'
import ReleasedCorrectionPanel from './ReleasedCorrectionPanel.vue'
import { getReleasedCorrections, getReleasedAttachmentVersions } from '@/api/mes/pro/edhr/releasedCorrections'

const props = defineProps<{
  orderExceptions?: ReleaseOrderException[]
  orderExceptionsError?: string
  detail?: TeamLeaderActiveOrderDetailRespVO
  sourceWorkOrder?: ProWorkOrderVO
  productionMaterialLists?: ErpProductionMaterialListVO[]
  productionMaterialListLoading?: boolean
  productionMaterialListError?: string
  loading?: boolean
  error?: string
  embedded?: boolean
  releasedBatchId?: string
  readOnly?: boolean
  handoffReadOnly?: boolean
  hidePqcOriginalResult?: boolean
  displayMode?: 'full' | 'production' | 'pqc'
  recordScope?: 'DETAIL_RECORD' | 'FORMAL_BATCH_SOURCE_DETAIL'
  productionRouteProcessId?: number | string
  pqcReleaseApplicationId?: number | string
  dossierReviewId?: number | string
  auditScopeType?: ActiveOrderAuditScope
  auditScopeId?: ActiveOrderAuditIdentity
  signatureScopeType?: ActiveOrderSignatureScope
  signatureScopeId?: ActiveOrderSignatureIdentity
  focusPqcEventId?: number | string
  initialActiveTab?: string
}>()

defineEmits<{
  retry: []
}>()

const activeTab = ref('')
const userStore = useUserStore()
const uploadOnly = computed(() => userStore.roles.some(role => /^BATCH_ATTACHMENT_(INCOMING_INSPECTION_REPORT|STERILIZATION_REPORT|FINISHED_PRODUCT_INSPECTION_REPORT|FINISHED_PRODUCT_INSPECTION_RECORD)_UPLOAD_1$/.test(role)) &&
  !['*:*:*', 'mes:pro-process-pool-team-leader:maintain', 'mes:pro-production-release:pqc-approve', 'mes:pro-production-release:pqc-reject', 'mes:pro-edhr-release:approve', 'mes:pro-edhr-change:void']
    .some(permission => userStore.permissions.has(permission)))
const productionActiveTab = ref('')
const pqcInnerActiveTab = ref('originalSubmissions')
const pqcActiveTab = ref('')
const productionRecordFormVisible = ref(false)
const selectedProductionRecordProcess = ref<TeamLeaderActiveOrderProcessDetailRespVO>()
const pqcInspectionRecordFormVisible = ref(false)
const dossierFiles = ref<ActiveOrderDossierFilesRespVO>()
const dossierFileLoading = ref(false)
const dossierFileError = ref('')
const dossierFileUploadCounts = ref<Record<string, number>>({})
const dossierUploadErrors = ref<Record<string, string>>({})
const dossierUploadQueue = new Map<string, Promise<void>>()
const dossierPreviewDialogVisible = ref(false)
const selectedDossierPreviewSource = ref<OnlineFilePreviewSource | null>(null)
const selectedDossierPreviewTitle = ref('')
type DossierContextIdentity = {
  activeOrderId: number | string
  applicationId?: number | string
  scope?: 'BATCH' | 'NCR_REVIEW'
  reviewId?: number | string
  batchExecutionId?: number | string
}

type DossierContextToken = {
  key: string
  generation: number
  requestSequence: number
  contextChanged: boolean
}

const createDossierRequestContext = () => {
  let mounted = true
  let generation = 0
  let requestSequence = 0
  let currentKey = 'none'

  const resolveKey = (identity?: DossierContextIdentity) => JSON.stringify([
    identity?.activeOrderId == null ? null : String(identity.activeOrderId),
    identity?.applicationId == null ? null : String(identity.applicationId),
    identity?.scope ?? null,
    identity?.reviewId ?? null,
    identity?.batchExecutionId == null ? null : String(identity.batchExecutionId)
  ])

  const begin = (identity?: DossierContextIdentity): DossierContextToken => {
    const key = resolveKey(identity)
    const contextChanged = key !== currentKey
    if (contextChanged) {
      generation += 1
      currentKey = key
    }
    requestSequence += 1
    return { key, generation, requestSequence, contextChanged }
  }

  const capture = (identity: DossierContextIdentity): DossierContextToken | undefined => {
    const key = resolveKey(identity)
    return mounted && key === currentKey
      ? { key, generation, requestSequence, contextChanged: false }
      : undefined
  }

  const isCurrentContext = (token: DossierContextToken) =>
    mounted && token.generation === generation && token.key === currentKey

  const isCurrentRequest = (token: DossierContextToken) =>
    isCurrentContext(token) && token.requestSequence === requestSequence

  const invalidate = () => {
    mounted = false
    generation += 1
    requestSequence += 1
    currentKey = 'none'
  }

  return { begin, capture, isCurrentContext, isCurrentRequest, invalidate }
}

const dossierRequestContext = createDossierRequestContext()
const router = useRouter()

const displayMode = computed(() => props.displayMode || 'full')
const recordScope = computed(() => props.recordScope || 'DETAIL_RECORD')
const embedded = computed(() => Boolean(props.embedded))
const auditScopeTypeValue = computed<ActiveOrderAuditScope>(() => {
  if (props.auditScopeType) return props.auditScopeType
  if (props.pqcReleaseApplicationId !== undefined) return 'PQC'
  if (recordScope.value === 'FORMAL_BATCH_SOURCE_DETAIL') return 'BATCH'
  return 'TEAM'
})
const auditScopeIdValue = computed<ActiveOrderAuditIdentity | undefined>(() => {
  if (props.auditScopeId !== undefined) return props.auditScopeId
  if (auditScopeTypeValue.value === 'BATCH') return undefined
  if (auditScopeTypeValue.value === 'PQC') return props.pqcReleaseApplicationId
  return props.detail?.activeOrderId
})
const signatureEvidenceContext = computed<SignatureBusinessContext | undefined>(() => {
  if (!props.detail?.activeOrderId || props.loading || props.error) return undefined
  if (props.signatureScopeType) {
    if (props.signatureScopeId === undefined) return undefined
    return {
      scope: props.signatureScopeType,
      identity: props.signatureScopeId,
      activeOrderId: props.detail.activeOrderId
    }
  }
  const scope = auditScopeTypeValue.value
  // Embedded formal batch panels have the explicit active-order identity of their authorized detail.
  const identity = scope === 'BATCH'
    ? props.auditScopeId ?? { activeOrderId: props.detail.activeOrderId }
    : auditScopeIdValue.value
  if (identity === undefined) return undefined
  return { scope, identity, activeOrderId: props.detail.activeOrderId }
})
const signatureActionLabel = (evidence: ActiveOrderSignatureEvidence['evidence']) => {
  const code = evidence.actionCode
  if (code === 'APPROVE' && evidence.moduleCode === 'BPM' &&
      evidence.subjectType === 'BPM_APPROVAL_TASK' && /^EDHR_RELEASE:[1-9]\d*$/.test(evidence.subjectId)) {
    return '批准上市放行'
  }
  const labels: Record<string, string> = {
    PRODUCTION_SUBMIT: '生产提交', TEAM_LEADER_REVIEW: '组长复核',
    PQC_SUBMIT: 'PQC检验提交', PQC_RELEASE: '生产放行', MARKET_RELEASE: '上市放行',
    FIELD_CHANGE: '正式记录补正', PQC_PATROL_ROUND_CORRECTION: '巡检轮次补正',
    QA_DISPOSITION: '质量保证处置', NONCONFORMANCE_REVIEW_CREATE: '创建不合格评审'
  }
  if (!labels[code]) throw new Error(`签名业务动作缺少中文描述：${code}`)
  return labels[code]
}
const signatureAuthenticationLabel = (method?: string) => {
  const labels: Record<string, string> = {
    PIN: 'PIN 码确认', SESSION_PLUS_PIN: '登录账号 PIN 码确认',
    SESSION_PLUS_SELECTED_USER_PIN: '指定人员 PIN 码确认', SESSION_PLUS_EMPLOYEE_PROFILE_PIN: '员工档案 PIN 码确认',
    PASSWORD: '密码确认', SESSION_PLUS_PASSWORD: '登录账号密码确认',
    SESSION_PLUS_SELECTED_USER_PASSWORD: '指定人员密码确认',
    SESSION_PLUS_EMPLOYEE_PROFILE_PASSWORD: '员工档案密码确认'
  }
  if (!method) return '未记录'
  if (!labels[method]) throw new Error(`签名认证方式缺少中文描述：${method}`)
  return labels[method]
}

const signatureEvidenceViewer = createActiveOrderSignatureEvidenceViewer(
  () => signatureEvidenceContext.value, getActiveOrderSignatureEvidence,
  (result) => {
    signatureActionLabel(result.evidence)
    signatureAuthenticationLabel(result.evidence.authenticationMethod)
    verificationStatusLabel(result.evidence.verificationStatus)
    signatureVerificationDisplay(result.verification)
    if (result.evidence.signedAt != null) signatureRecordSignedAt(result.evidence.signedAt, false)
    if (result.evidence.businessOccurredAt != null) signatureRecordSignedAt(result.evidence.businessOccurredAt, false)
  }
)
watch(signatureEvidenceContext, () => signatureEvidenceViewer.close())
onBeforeUnmount(() => signatureEvidenceViewer.close())
const showProductionSubmissionTab = computed(
  () => displayMode.value === 'full' || displayMode.value === 'production'
)
const showPqcSubmissionTab = computed(
  () => displayMode.value === 'full' || displayMode.value === 'pqc'
)
const showSummaryTab = computed(() => !embedded.value)
const hasDeviations = ref(false)
const hasCorrections = ref(false)
const hasReleasedCorrections = ref(false)
const conditionalTabErrors = ref<string[]>([])
const exceptionCount = computed(() =>
  (props.orderExceptions?.length ?? 0) + conditionalTabErrors.value.length + (props.orderExceptionsError ? 1 : 0)
)
watch(exceptionCount, count => {
  if (!count && activeTab.value === 'orderExceptions') void resetTabs()
})
let conditionalTabGeneration = 0
const loadConditionalTabs = async () => {
  const generation = ++conditionalTabGeneration
  hasDeviations.value = false
  hasCorrections.value = false
  hasReleasedCorrections.value = false
  conditionalTabErrors.value = []
  const activeOrderId = props.detail?.activeOrderId
  const batchId = props.releasedBatchId
  if (!activeOrderId || props.loading || props.error) return
  await Promise.all([
    (async () => {
      if (!showSummaryTab.value) return
      try {
        const page = await getDeviationPage({ activeOrderId, pageNo: 1, pageSize: 1 })
        if (generation !== conditionalTabGeneration) return
        if (!page || !Array.isArray(page.list) || !Number.isFinite(Number(page.total))) {
          throw new Error('偏差查询响应格式错误')
        }
        hasDeviations.value = Number(page.total) > 0
      } catch (error) {
        if (generation !== conditionalTabGeneration) return
        conditionalTabErrors.value.push(`偏差查询失败：${error instanceof Error ? error.message : String(error)}`)
      }
    })(),
    (async () => {
      try {
        const timeline = await getActiveOrderCorrections('TEAM', activeOrderId)
        if (generation !== conditionalTabGeneration) return
        if (!timeline || String(timeline.activeOrderId) !== String(activeOrderId) || !Array.isArray(timeline.corrections)) {
          throw new Error('补正历史响应与当前生产周期不一致')
        }
        hasCorrections.value = timeline.corrections.length > 0
      } catch (error) {
        if (generation !== conditionalTabGeneration) return
        conditionalTabErrors.value.push(`补正历史查询失败：${error instanceof Error ? error.message : String(error)}`)
      }
    })(),
    (async () => {
      if (!batchId) return
      try {
        const [fields, versions] = await Promise.all([
          getReleasedCorrections(batchId),
          getReleasedAttachmentVersions(batchId)
        ])
        if (generation !== conditionalTabGeneration) return
        if (!Array.isArray(fields) || !Array.isArray(versions)) {
          throw new Error('更正记录响应格式错误')
        }
        hasReleasedCorrections.value = versions.length > 0 || fields.some(
          (field) => field.revision > 0 || field.history.length > 0
        )
        if (!hasReleasedCorrections.value && activeTab.value === 'releasedCorrections') {
          void resetTabs()
        }
      } catch (error) {
        if (generation !== conditionalTabGeneration) return
        conditionalTabErrors.value.push(`更正记录查询失败：${error instanceof Error ? error.message : String(error)}`)
      }
    })()
  ])
}
watch(
  () => [props.detail, props.loading, props.error, props.releasedBatchId, showSummaryTab.value],
  () => { void loadConditionalTabs() },
  { immediate: true }
)
onBeforeUnmount(() => { conditionalTabGeneration += 1 })
const activeOrderDossierMutationLockReason = computed(() => {
  if (props.handoffReadOnly || (props.readOnly && !dossierFiles.value?.uploadTasks?.length)) return '当前详情仅可查看，不能修改资料文件'
  const status = props.detail?.activeOrderStatus?.status
  if (auditScopeTypeValue.value === 'BATCH' && status === 'NOT_APPLIED')
    return '尚未申请放行，资料暂不可查询'
  if (status === 'RELEASED') return '已上市放行，资料文件仅可查看'
  if (status === 'VOIDED') return '已作废，资料文件仅可查看'
  return ''
})
const activeOrderDossierMutationLocked = computed(() =>
  Boolean(activeOrderDossierMutationLockReason.value)
)
const blankSummaryField = ''
const dossierFileTabDefinitions = [
  { key: 'INCOMING_INSPECTION_FILE', label: '来料检文件' },
  { key: 'STERILIZATION_FILE', label: '灭菌文件' },
  { key: 'FINISHED_PRODUCT_FILE', label: '成品检文件' },
  { key: 'OTHER_FILE', label: '其他文件' }
]

interface ActiveOrderMarketReleaseSummary {
  statusLabel: string
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
  actorName?: string
  occurredAt?: string | number
}

const detailPreferenceTabs = () => [
  ...(showSummaryTab.value ? ['summary'] : []),
  ...(showProductionSubmissionTab.value ? ['productionSubmissions'] : []),
  ...(showPqcSubmissionTab.value ? ['pqcSubmissions'] : []),
  ...(displayMode.value === 'full' ? ['materials', 'productionMaterialLists', 'materialBalance'] : [])
]
const rememberDetailTab = (name: string | number) => {
  if (detailPreferenceTabs().includes(String(name))) rememberPreference('leader.orderDetail', String(name))
}
const resolveInitialActiveTab = () => {
  if (props.focusPqcEventId !== undefined) return 'pqcSubmissions'
  const requestedTab = props.initialActiveTab?.trim()
  if (!requestedTab) {
    const saved = readPreference('leader.orderDetail')
    return saved && detailPreferenceTabs().includes(saved) ? saved : ''
  }
  if (['materials', 'productionMaterialLists', 'materialBalance'].includes(requestedTab) && displayMode.value === 'full') return requestedTab
  const allowedDossierTabNames = dossierFileTabDefinitions.map((category) =>
    buildDossierFileTabName(category.key)
  )
  return allowedDossierTabNames.includes(requestedTab) ? requestedTab : ''
}

const formatDateTime = (value?: string | number | Date) => formatDateTimeValue(value)

const activeOrderOperationTypeLabels: Record<string, string> = {
  RESET_FIXED_TEST_ORDER: '重置指定测试订单',
  COPY_LATEST_SIMULATION_ACTIVE_ORDER: '复制最新版本测试订单',
  ADD_ACTIVE_ORDER: '加入活跃订单',
  APPROVE: '审批中心批准放行',
  ARCHIVE: '生成电子批记录归档',
  CANDIDATE_SIGNATURE_COMPLETE: '完成候选签名任务',
  CLOSE_ACTIVE_ORDER_BY_RELEASE: '按上市放行关闭活跃订单',
  CLOSE: '关闭电子批记录批次',
  COMPLETE: '完成电子批记录特殊工序',
  COMPLETE_PRE_RELEASE_DOSSIER: '完成电子批记录预放行资料节点',
  COMPLETE_RELEASE_REPORT: '完成生产放行报告节点',
  DOSSIER_DELETE: '活跃订单资料删除',
  DOSSIER_UPLOAD: '活跃订单资料上传',
  DOWNLOAD: '下载电子批记录归档',
  EXPORT: '导出电子批记录审计',
  FIELD_CHANGE: '保存字段审计变更',
  FILL_TASK_REASSIGN: '重新派发电子批记录填写任务',
  GOLDEN_FINGER_SUBMIT: '批记录金手指提交执行',
  LOCAL_STATE_SAMPLE_CREATE: '创建电子批记录本地状态样本',
  NONCONFORMANCE_REVIEW_CREATE: '创建不合格评审',
  NONCONFORMANCE_REVIEW_DISPOSE: '不合格评审处置',
  OPEN: '打开电子批记录对象',
  PERMISSION_EVALUATE: '计算电子批记录对象级权限',
  PERMISSION_RULE_SAVE: '保存电子批记录对象级权限规则',
  PRECHECK: '执行电子批记录放行预检',
  QUALITY_REJECT: '质量终态拒收电子批记录批次',
  QUERY: '查询电子批记录审计信息',
  REJECT: '放行退回',
  REEXECUTE: '质量拒收后创建同批号新执行',
  REWORK_TASK_CREATED: '创建电子批记录返工任务',
  REBUILD_ACTIVE_ORDER: '重建活跃订单',
  REMOVE_ACTIVE_ORDER: '移除活跃订单',
  SKIP: '跳过电子批记录节点',
  SUBMIT: '放行负责人电子签名放行',
  SYNC: '同步电子批记录状态',
  VERIFIED_BACKFILL: '生产放行正式证据自动回填',
  VERIFY: '校验电子批记录审计链',
  VIEW: '查看电子批记录对象',
  WITHDRAW: '撤回放行审批',
  WORK_TASK_RULE_SAVE: '保存电子批记录工作任务规则',
  UPDATE_DOSSIER_REQUIREMENT_SETTING: '更新电子批记录放行资料限制设置',
  UPDATE_GLOBAL_SETTING: '更新电子批记录全局设置',
  MOVE_ACTIVE_ORDER: '调整活跃订单顺序',
  BATCH_EXECUTION_CREATED_FROM_RELEASE: '创建生产放行批次执行',
  BATCH_RECORD_RELEASE_APPROVED: '批记录上市放行',
  MANAGER_RELEASE_TASK_CREATED: '创建管理者代表放行任务',
  PQC_PRODUCTION_RELEASE_APPLIED: '推送生产放行',
  PQC_PRODUCTION_RELEASE_APPROVED: '生产放行通过',
  PQC_PRODUCTION_RELEASE_REJECTED: '生产放行退回',
  RELEASE_REPORT_NODE_COMPLETED: '生产放行报告节点完成',
  RELEASE_REPORT_UPLOAD_COMPLETED: '生产放行报告上传完成',
  UPLOAD_ACTIVE_ORDER_DOSSIER_FILE: '活跃订单资料上传',
  DELETE_ACTIVE_ORDER_DOSSIER_FILE: '活跃订单资料删除'
}

const activeOrderOperationNameLabels: Record<string, string> = {
  '查看 eDHR 批次详情': '查看电子批记录批次详情',
  '创建并打开 eDHR 批次': '创建并打开电子批记录批次',
  '打开 eDHR 工序任务': '打开电子批记录工序任务',
  '同步 eDHR 批次状态': '同步电子批记录批次状态',
  '关闭 eDHR 批次': '关闭电子批记录批次',
  '质量终态拒收 eDHR 批次': '质量终态拒收电子批记录批次',
  '跳过 eDHR 特殊工序': '跳过电子批记录特殊工序',
  '跳过 eDHR 可选路线表单': '跳过电子批记录可选路线表单',
  '完成 eDHR 特殊工序': '完成电子批记录特殊工序',
  '完成 eDHR 预放行资料节点': '完成电子批记录预放行资料节点',
  '生成 eDHR 批次最终归档': '生成电子批记录批次最终归档',
  '下载 eDHR 批次最终归档': '下载电子批记录批次最终归档',
  '执行 eDHR 放行预检': '执行电子批记录放行预检',
  '保存 eDHR 工作任务规则': '保存电子批记录工作任务规则',
  '重新派发 eDHR 填写任务': '重新派发电子批记录填写任务',
  '创建 eDHR 返工任务': '创建电子批记录返工任务',
  'P3推送PQC生产放行': '第三阶段推送生产放行',
  'PQC生产放行': '生产放行',
  'PQC生产放行退回': '生产放行退回',
  '生产放行批次执行创建': '创建生产放行批次执行',
  '管理者代表放行任务创建': '创建管理者代表放行任务'
}

const activeOrderOperationResultStatusLabels: Record<string, string> = {
  BLOCKED: '已阻断',
  CANCELED: '已取消',
  FAILED: '失败',
  PENDING: '处理中',
  REJECTED: '已拒绝',
  WITHDRAWN: '已撤回批准',
  SUCCESS: '成功'
}

const isReadableChineseOperationText = (value?: string) => {
  const normalized = String(value || '').trim()
  if (!normalized) return false
  if (normalized.includes('_')) return false
  return /[\u4e00-\u9fa5]/.test(normalized)
}

const formatActiveOrderOperationType = (fact: TeamLeaderActiveOrderOperationFactRespVO) => {
  const operationName = String(fact.operationName || '').trim()
  if (['PRODUCTION_SUBMIT', 'PRODUCTION_REVIEW', 'PRODUCTION_CORRECTION', 'PQC_SUBMIT', 'PQC_REVIEW'].includes(fact.operationType)
      && isReadableChineseOperationText(operationName)) return operationName
  if (activeOrderOperationNameLabels[operationName]) {
    return activeOrderOperationNameLabels[operationName]
  }
  const operationType = String(fact.operationType || '').trim()
  if (activeOrderOperationTypeLabels[operationType]) {
    return activeOrderOperationTypeLabels[operationType]
  }
  if (isReadableChineseOperationText(operationName)) {
    return operationName
  }
  throw new Error(
    `订单操作类型缺少中文名称：${operationType || operationName || '空值'}`
  )
}

const formatActiveOrderOperationResultStatus = (resultStatus?: string) => {
  const normalized = String(resultStatus || '').trim()
  if (activeOrderOperationResultStatusLabels[normalized]) {
    return activeOrderOperationResultStatusLabels[normalized]
  }
  return '未知结果'
}

const productionTraceReason = (fact: TeamLeaderActiveOrderOperationFactRespVO) => {
  if (!fact.reviewOpinion?.trim()) return ''
  if (fact.operationType === 'PRODUCTION_REVIEW' && fact.resultStatus === 'WITHDRAWN') {
    return `撤回原因：${fact.reviewOpinion}`
  }
  if (['PRODUCTION_REVIEW', 'PQC_REVIEW'].includes(fact.operationType) && fact.resultStatus === 'REJECTED') {
    return `驳回原因：${fact.reviewOpinion}`
  }
  if (fact.operationType === 'PRODUCTION_CORRECTION') return `补正原因：${fact.reviewOpinion}`
  if (fact.operationType === 'PQC_RESUBMIT') return `重提原因：${fact.reviewOpinion}`
  return ''
}

const hasNonconformanceEvidence = (fact: TeamLeaderActiveOrderOperationFactRespVO) => {
  if (fact.operationType === 'PQC_RESUBMIT') return false
  if (['PRODUCTION_REVIEW', 'PRODUCTION_CORRECTION', 'PQC_REVIEW'].includes(fact.operationType)) return false
  return Boolean(
    fact.nonconformanceReason ||
      fact.reviewMaterialsJson ||
      fact.reviewMaterialUrl ||
      fact.reviewMaterialFileId ||
      fact.reviewOpinion ||
      fact.disposition ||
      fact.qaSignature ||
      fact.signatureId
  )
}

const isApprovedReleaseFact = (fact: TeamLeaderActiveOrderOperationFactRespVO) =>
  fact.resultStatus === 'SUCCESS' &&
  ['PQC_PRODUCTION_RELEASE_APPROVED', 'BATCH_RECORD_RELEASE_APPROVED'].includes(fact.operationType)

const resolveNonconformanceDispositionLabel = nonconformanceDispositionLabel

const formatIntegerQuantity = (value: number | string | undefined) => {
  if (value === undefined || value === null || value === '') return '-'
  const parsed = Number(value)
  return Number.isFinite(parsed) ? String(Math.round(parsed)) : String(value)
}

const formatTraceQuantity = (value: number | string | undefined) => {
  return formatIntegerQuantity(value)
}

const formatProductQuantity = (value: number | string | undefined) => {
  const text = formatTraceQuantity(value)
  return text === '-' ? text : `${text} 支`
}

const formatActiveOrderBatchCodes = (batchCodes?: string[]) => {
  const normalized = (batchCodes ?? []).map((code) => String(code).trim()).filter(Boolean)
  return normalized.length ? normalized.join('、') : '-'
}

type ActiveOrderDocumentType = 'pick' | 'replenishment'

interface ActiveOrderDocumentLink {
  key: string
  id?: number | string
  no: string
  type: ActiveOrderDocumentType
}

const renderActiveOrderDocumentLinks = (
  sourceNos?: string[],
  sourceIds?: (number | string)[],
  type?: ActiveOrderDocumentType
): ActiveOrderDocumentLink[] => {
  return (sourceNos ?? [])
    .map((sourceNo, index) => ({
      key: `${type || 'document'}-${sourceIds?.[index] || index}-${sourceNo}`,
      id: sourceIds?.[index],
      no: String(sourceNo).trim(),
      type: type || 'pick'
    }))
    .filter((link) => link.no)
}

const canOpenActiveOrderDocument = (link: ActiveOrderDocumentLink) =>
  checkPermi([link.type === 'pick' ? 'erp:production-pick-list:query' : 'erp:production-replenishment-list:query'])

const openActiveOrderDocument = (link: ActiveOrderDocumentLink) => {
  if (!canOpenActiveOrderDocument(link)) return
  if (props.handoffReadOnly) { ElMessage.warning('当前为原轮次只读查看，请返回正常业务入口查看单据。'); return }
  if (link.type === 'pick') {
    router.push({
      path: '/mes/business-data/pick-list',
      query: {
        sourceBillNo: link.no
      }
    })
    return
  }
  router.push({
    path: '/mes/business-data/replenishment-list',
    query: {
      sourceBillNo: link.no
    }
  })
}

const openWorkOrderList = (workOrderCode: string) => {
  if (!checkPermi(['mes:pro-work-order:query'])) return
  if (props.handoffReadOnly) { ElMessage.warning('当前为原轮次只读查看，请返回正常业务入口查看生产订单。'); return }
  router.push({
    path: '/mes/pro/work-order',
    query: { code: workOrderCode }
  })
}

const activeOrderWorkOrderDisplay = computed(() => {
  const source = props.sourceWorkOrder
  const detail = props.detail
  if (source) {
    return {
      batchCode: source.batchCode || '-',
      workOrderCode: source.code || '-',
      quantity: formatTraceQuantity(source.quantity),
      demandBillNo: source.demandBillNo || '-',
      drawingNumber: source.drawingNumber || '-',
      productSpecification: source.productSpecification || '-',
      productCode: source.productCode || '-',
      productName: source.productName || '-',
      unitName: source.unitMeasureName || '',
      workshopName: source.workshopName || '',
      createTime: formatDateTime(source.createTime)
    }
  }
  return {
    batchCode: detail?.batchCode || '-',
    workOrderCode: detail?.workOrderCode || '-',
    quantity: formatTraceQuantity(detail?.workOrderQuantity),
    demandBillNo: detail?.demandBillNo || '-',
    drawingNumber: detail?.drawingNumber || '-',
    productSpecification: detail?.productSpecification || '-',
    productCode: detail?.productCode || '-',
    productName: detail?.productName || '-',
    unitName: '',
    workshopName: '',
    createTime: formatDateTime(detail?.erpCreateTime)
  }
})

const activeOrderProductSpecificationText = computed(() => {
  const specification = activeOrderWorkOrderDisplay.value.productSpecification
  return specification === '-' ? '未记录' : specification
})

interface ProductionMaterialListDocument {
  key: string
  sourceBillNo: string
  productionOrderNo: string
  productCode: string
  productName: string
  productSpecification: string
  unitName: string
  productionQuantity: string
  workshopName: string
  productionOrganization: string
  creatorName: string
  createDate: string
  auditorName: string
  auditDate: string
  rows: ErpProductionMaterialListVO[]
}

const readProductionMaterialListText = (
  row: ErpProductionMaterialListVO | undefined,
  keys: string[]
) => {
  if (!row) return ''
  const record = row as unknown as Record<string, unknown>
  for (const key of keys) {
    const value = record[key]
    if (value !== undefined && value !== null && String(value).trim()) {
      return String(value).trim()
    }
  }
  return ''
}

const normalizeProductionMaterialCode = (value: string | number | undefined | null) => {
  if (value === undefined || value === null) return ''
  return String(value).trim()
}

const parseProductionMaterialListQuantity = (value: number | string | undefined | null) => {
  if (value === undefined || value === null || value === '') return undefined
  const parsed = Number(String(value).replace(/,/g, '').trim())
  return Number.isFinite(parsed) ? parsed : undefined
}

const lotQuery = ref('')
watch(() => props.detail?.workOrderId, () => { lotQuery.value = '' })
const lotTraces = computed(() => replacementTraces(props.detail))
const matchingLots = computed(() => lookupReplacement(lotTraces.value, lotQuery.value))

const mappedTargets = computed(() => replacementLabels(props.detail))
const supplementTargets = computed(() => replacementLabels(props.detail, 'mappedSupplements'))
const targetLabel = (code?: string, supplement = false) =>
  Array.from((supplement ? supplementTargets : mappedTargets).value.get(code?.trim() ?? '') ?? []).join('、')

const inputMaterialSources = computed(() => [
  { scopeName: '订单级领料', materials: props.detail?.inputMaterialUsages ?? [] },
  ...(props.detail?.processes ?? []).map((process) => ({
    scopeName: process.processName,
    materials: (process.inputMaterials ?? []).filter(material => !material.replacements)
  }))
])

const inputMaterialCodeProps = (material?: TeamLeaderActiveOrderInputMaterialDetailRespVO) => ({
  code: material?.materialCode,
  class: { 'input-material-code--unmatched': !!material?.sourceMatchWarning },
  title: material?.sourceMatchWarning
})

const productionMaterialListActualUsageByCode = computed(() => {
  const usageByCode = new Map<string, number>()
  for (const source of inputMaterialSources.value) {
    for (const material of source.materials) {
      const materialCode = normalizeProductionMaterialCode(material.materialCode)
      const actualQuantity = parseProductionMaterialListQuantity(material.actualQuantity)
      if (!materialCode || actualQuantity === undefined) continue
      const existingQuantity = usageByCode.get(materialCode)
      if (existingQuantity === undefined || actualQuantity > existingQuantity) {
        usageByCode.set(materialCode, actualQuantity)
      }
    }
  }
  for (const stage of props.detail?.processes ?? []) {
    for (const input of stage.inputMaterials) {
      for (const replacement of input.replacements ?? []) {
        const total = mappedPickTotal(input, replacement.materialCode)
        const key = normalizeProductionMaterialCode(replacement.materialCode)
        if (total !== undefined) usageByCode.set(key, total)
        else usageByCode.delete(key)
      }
    }
  }
  return usageByCode
})

const formatDate = (value?: string | number | Date) => {
  const text = formatDateTime(value)
  if (!text || text === '-') return ''
  return text.split(' ')[0]
}

const resolveProductionMaterialListDrawingNo = (row: ErpProductionMaterialListVO) =>
  readProductionMaterialListText(row, ['drawingNumber', 'drawingNo', 'blueprintNo', 'figureNo'])

const resolveProductionMaterialListActualUsage = (row: ErpProductionMaterialListVO) => {
  const quantity = productionMaterialListActualUsageByCode.value.get(
    normalizeProductionMaterialCode(row.childMaterialCode)
  )
  return quantity === undefined ? '' : String(quantity)
}

const resolveProductionMaterialListWarehouse = (row: ErpProductionMaterialListVO) =>
  readProductionMaterialListText(row, ['warehouseName', 'stockName', 'warehouse'])

const productionMaterialListDocuments = computed<ProductionMaterialListDocument[]>(() => {
  const grouped = new Map<string, ErpProductionMaterialListVO[]>()
  for (const row of props.productionMaterialLists ?? []) {
    const sourceBillNo = String(row.sourceBillNo || '').trim()
    if (!sourceBillNo) continue
    if (!grouped.has(sourceBillNo)) {
      grouped.set(sourceBillNo, [])
    }
    grouped.get(sourceBillNo)?.push(row)
  }
  return Array.from(grouped.entries()).map(([sourceBillNo, rows]) => {
    const first = rows[0]
    return {
      key: sourceBillNo,
      sourceBillNo,
      productionOrderNo: first.productionOrderNo || activeOrderWorkOrderDisplay.value.workOrderCode || '',
      productCode: first.productCode || activeOrderWorkOrderDisplay.value.productCode || '',
      productName: activeOrderWorkOrderDisplay.value.productName === '-' ? '' : activeOrderWorkOrderDisplay.value.productName,
      productSpecification:
        activeOrderWorkOrderDisplay.value.productSpecification === '-'
          ? ''
          : activeOrderWorkOrderDisplay.value.productSpecification,
      unitName: activeOrderWorkOrderDisplay.value.unitName,
      productionQuantity:
        activeOrderWorkOrderDisplay.value.quantity === '-' ? '' : activeOrderWorkOrderDisplay.value.quantity,
      workshopName: activeOrderWorkOrderDisplay.value.workshopName,
      productionOrganization: readProductionMaterialListText(first, ['productionOrganization', 'organizationName']),
      creatorName: readProductionMaterialListText(first, ['creatorName', 'creator', 'createUserName']),
      createDate: formatDate(first.sourceCreateTime),
      auditorName: readProductionMaterialListText(first, ['auditorName', 'auditUserName', 'reviewerName']),
      auditDate: formatDate(readProductionMaterialListText(first, ['auditTime', 'auditDate', 'reviewTime'])),
      rows
    }
  })
})

const visibleProductionProcesses = computed(() => {
  const processes = props.detail?.processes ?? []
  if (displayMode.value !== 'production' || props.productionRouteProcessId == null) {
    return processes
  }
  const routeProcessId = String(props.productionRouteProcessId)
  return processes.filter((process) => String(process.routeProcessId) === routeProcessId)
})

interface ActiveOrderPqcItemAggregateRow {
  key: string
  itemIdentityKey: string
  itemNameText: string
  sampleSummaryText: string
  resultSummaryText: string
  judgementSummaryText: string
  equipmentSummaryText: string
}

interface ActiveOrderPqcSubmittedItemRow {
  key: string
  inspectionTypeText: string
  sampleCountText: string
  itemNameText: string
  inspectionMethodText: string
  standardText: string
  resultSummaryText: string
  equipmentText: string
  rawEvidenceText: string
  judgementText: string
}

interface ActiveOrderPqcInspectionRecordRow {
  key: string
  sequenceText: string
  sequenceRowSpan: number
  isSequenceFirstRow: boolean
  inspectionDateText: string
  inspectionDateRowSpan: number
  isInspectionDateFirstRow: boolean
  qaProcessRowSpan: number
  isQaProcessFirstRow: boolean
  itemRowSpan: number
  isItemFirstRow: boolean
  methodRowSpan: number
  isMethodFirstRow: boolean
  standardRowSpan: number
  isStandardFirstRow: boolean
  equipmentRowSpan: number
  isEquipmentFirstRow: boolean
  qaProcessName: string
  inspectionTypeText: string
  itemIdentityKey: string
  itemNameText: string
  inspectionMethodText: string
  standardText: string
  inspectionQuantityText: string
  resultText: string
  sampleSummaryText: string
  measuredValuesText: string
  rawEvidenceText: string
  judgementText: string
  equipmentText: string
  submitterName: string
  reviewerName: string
  submitterSignatures: TeamLeaderActiveOrderSignatureDetailRespVO[]
  reviewerSignatures: TeamLeaderActiveOrderSignatureDetailRespVO[]
}

interface ActiveOrderProductionSubmissionRow {
  key: string
  eventId: TeamLeaderActiveOrderSubmissionDetailRespVO['eventId']
  originalBusinessIdentityJson?: string
  materialId?: number
  materialCode?: string
  materialName?: string
  materialSpecification?: string
  submittedQuantity: number | string
  outputQuantity?: number | string
  lossQuantity?: number | string
  submitterName: string
  reviewerName?: string
  submittedAt: string | number
  submitterSignature?: TeamLeaderActiveOrderSignatureDetailRespVO
  reviewerSignature?: TeamLeaderActiveOrderSignatureDetailRespVO
  quantityConflict?: boolean
  devices: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO[]
}

interface ActiveOrderProductionRecordRow extends ActiveOrderProductionSubmissionRow {
  outputRows: Array<ReturnType<typeof sumProductionRecordQuantities> & {
    material?: TeamLeaderActiveOrderSubmissionMaterialDetailRespVO
  }>
  reviewStatus?: string
  currentOutputQuantity?: number | string | null
  currentLossQuantity?: number | string | null
  originalOutputQuantity?: number | string
  originalLossQuantity?: number | string
  materials: TeamLeaderActiveOrderSubmissionMaterialDetailRespVO[]
  deviceParameters: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO[]
  clearanceConfirmations: TeamLeaderActiveOrderClearanceConfirmationRespVO[]
  totalQuantity?: number | string
}

interface ActiveOrderProductionRecordParameterRow {
  source?: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO
  key: string
  parameterNameText: string
  parameterRangeText: string
  parameterValueText: string
  parameterStatus: string
  outOfRange: boolean
}

interface ActiveOrderProductionRecordDeviceGroup {
  key: string
  deviceNameText: string
  deviceCodeText: string
  meteringValidityText: string
  meteringOutOfPeriod: boolean
  parameters: ActiveOrderProductionRecordParameterRow[]
}

interface ActiveOrderProductionRecordMaterialDeviceGroup {
  key: string
  materialText: string
  devices: ActiveOrderProductionRecordDeviceGroup[]
}

const toActiveOrderProductionEventSubmissionRow = (
  submission: TeamLeaderActiveOrderSubmissionDetailRespVO
): ActiveOrderProductionSubmissionRow => ({
  key: `${submission.eventId}`,
  eventId: submission.eventId,
  originalBusinessIdentityJson: submission.originalBusinessIdentityJson,
  submittedQuantity: submission.submittedQuantity,
  submitterName: submission.submitterName,
  reviewerName: submission.reviewerName,
  submittedAt: submission.submittedAt,
  submitterSignature: submission.submitterSignature,
  reviewerSignature: submission.reviewerSignature,
  quantityConflict: submission.quantityConflict,
  devices: submission.devices
})

const formatActiveOrderSignatureCellText = (
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
) => {
  const simulated = signature?.role === 'SIMULATION_SESSION'
  if (!signature || (!signature.signatureId && !simulated)) return '未签名'
  const signerName = String(signature.signerName || '').trim() || '签名人未记录'
  const warning = signature.verification && signature.verification.verificationStatus !== 'VALID'
    ? ' · ' + signatureVerificationDisplay(signature.verification).label : ''
  if (!simulated) return formatSignatureLinkText(signature.signerName, signature.completedAt, signature.signedAt) + warning
  const completedAt = signature.completedAt == null
    ? '实际完成时间未记录'
    : signatureRecordSignedAt(signature.completedAt, false)
  return `模拟记录：${signerName}（${completedAt}）${warning}`
}

const openActiveOrderSignatureRecord = (
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
) => {
  if (!signature?.signatureId) return
  void signatureEvidenceViewer.open(signature.signatureId)
}

const toOperationFactSignature = (
  fact?: TeamLeaderActiveOrderOperationFactRespVO
): TeamLeaderActiveOrderSignatureDetailRespVO | undefined => {
  if (!fact?.signatureId) return undefined
  return {
    signatureId: fact.signatureId,
    signerName: fact.actorName,
    signedAt: fact.signedAt,
    completedAt: fact.completedAt,
    role: fact.operationType
  }
}

const formatOperationFactSignatureText = (
  fact?: TeamLeaderActiveOrderOperationFactRespVO
) => formatActiveOrderSignatureCellText(toOperationFactSignature(fact))

const formatMarketReleaseSignatureCellText = (
  summary?: ActiveOrderMarketReleaseSummary
) => formatActiveOrderSignatureCellText(summary?.signature)

const toNumberOrUndefined = (value?: number | string) => {
  if (value === undefined || value === null || value === '') return undefined
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : undefined
}

const sumProductionRecordQuantities = (output: number | string, loss: number | string, source: string) => {
  const outputQuantity = toNumberOrUndefined(output)
  const lossQuantity = toNumberOrUndefined(loss)
  if (outputQuantity === undefined || lossQuantity === undefined) {
    throw new Error(`${source} 缺少正式提交数量`)
  }
  return { outputQuantity, lossQuantity, totalQuantity: outputQuantity + lossQuantity }
}

const buildProductionRecordRows = (
  process?: TeamLeaderActiveOrderProcessDetailRespVO
): ActiveOrderProductionRecordRow[] => {
  if (!process) return []
  const rows: ActiveOrderProductionRecordRow[] = []
  for (const submission of process.submissions ?? []) {
    const submissionDeviceParameters = submission.deviceParameters ?? []
    const eventLabel = `生产事件 ${submission.eventId}`
    const eventQuantities = sumProductionRecordQuantities(
      submission.currentOutputQuantity ?? submission.originalOutputQuantity,
      submission.currentLossQuantity ?? submission.originalLossQuantity,
      eventLabel
    )
    // 工序按提交统计一次；各输出物料的实际产量可能不同，不能用工序数量代替。
    const materials = submission.materials ?? []
    const outputRows = materials.length
      ? materials.map((material) => ({
          material,
          ...sumProductionRecordQuantities(
            material.outputQuantity,
            material.lossQuantity,
            `${eventLabel} 输出物料 ${material.materialCode}`
          )
        }))
      : [eventQuantities]
    rows.push({
      ...toActiveOrderProductionEventSubmissionRow(submission),
      reviewStatus: submission.reviewStatus,
      currentOutputQuantity: submission.currentOutputQuantity,
      currentLossQuantity: submission.currentLossQuantity,
      originalOutputQuantity: submission.originalOutputQuantity,
      originalLossQuantity: submission.originalLossQuantity,
      materials,
      outputRows,
      ...eventQuantities,
      deviceParameters: submissionDeviceParameters,
      clearanceConfirmations: submission.clearanceConfirmations ?? []
    })
  }
  return rows
}

const selectedProductionRecordRows = computed(() =>
  buildProductionRecordRows(selectedProductionRecordProcess.value)
)

const selectedProductionInputMaterials = computed(
  () => selectedProductionRecordProcess.value?.inputMaterials ?? []
)

const formatProductionRecordReviewStatus = (status?: string) =>
  (({ APPROVED: '已批准', REJECTED: '已拒绝', PENDING: '待批准', PENDING_REVIEW: '待批准' } as Record<string, string>)[status || ''] || '批准状态未记录')

const buildProductionRecordTotals = (rows: ActiveOrderProductionRecordRow[]) => {
  const sum = (field: keyof Pick<ActiveOrderProductionRecordRow, 'outputQuantity' | 'lossQuantity' | 'totalQuantity'>) =>
    rows.reduce((total, row) => total + (toNumberOrUndefined(row[field]) ?? 0), 0)
  return {
    outputQuantity: sum('outputQuantity'),
    lossQuantity: sum('lossQuantity'),
    totalQuantity: sum('totalQuantity'),
    approvedOutputQuantity: rows.filter(row => row.reviewStatus === 'APPROVED').reduce((total, row) => total + Number(row.outputQuantity), 0),
    approvedLossQuantity: rows.filter(row => row.reviewStatus === 'APPROVED').reduce((total, row) => total + Number(row.lossQuantity), 0)
  }
}

const productionRecordTotals = computed(() => buildProductionRecordTotals(selectedProductionRecordRows.value))

const formatProductionRecordParameterValue = (
  parameter: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO
) => {
  const value = parameter.correctionHistory?.slice(-1)[0]?.afterValue ?? (parameter.textValue || parameter.value)
  if (value === undefined || value === null || value === '') return '未记录'
  return `${displayDecimal(value)}${parameter.unit || ''}`
}

const formatProductionRecordMaterialText = (row: ActiveOrderProductionRecordRow) => {
  const name = String(row.materialName || '').trim()
  const code = String(row.materialCode || '').trim()
  return [name, code].filter(Boolean).join(' / ') || '未记录'
}

const formatProductionRecordDeviceNameText = (
  device?: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO
) => String(device?.deviceName || '').trim() || '未记录'

const formatProductionRecordDeviceCodeText = (
  device?: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO
) => String(device?.deviceCode || (device?.deviceId ? `#${device.deviceId}` : '')).trim() || '未记录'

const formatProductionRecordDeviceMeteringValidityText = (value?: boolean) => {
  if (value === true) return '计量有效'
  if (value === false) return '计量超期'
  return '计量状态未记录'
}

const formatProductionRecordLimitText = (value?: number | string, unit = '') => {
  if (value === undefined || value === null || value === '') return ''
  return `${displayDecimal(value)}${unit}`
}

const formatProductionRecordParameterRange = (
  parameter?: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO
) => {
  const unit = parameter?.unit || ''
  if (parameter?.ranges) return `${formatParameterRanges(parameter)} ${unit}`.trim()
  const lower = formatProductionRecordLimitText(parameter?.lowerLimit, unit)
  const upper = formatProductionRecordLimitText(parameter?.upperLimit, unit)
  if (lower && upper) return `${lower} ~ ${upper}`
  if (lower) return `≥ ${lower}`
  if (upper) return `≤ ${upper}`
  return '无'
}

const isProductionRecordParameterOutOfRange = (
  parameter?: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO
) => {
  if (!parameter) return false
  const latest = parameter.correctionHistory?.slice(-1)[0]
  if (!latest && parameter.parameterStatus && parameter.parameterStatus !== 'NORMAL') return true
  const value = toNumberOrUndefined(latest?.afterValue ?? parameter.value)
  if (value === undefined) return false
  if (parameter.ranges) return !inParameterRanges(parameter.ranges, value)
  const lowerLimit = toNumberOrUndefined(parameter.lowerLimit)
  const upperLimit = toNumberOrUndefined(parameter.upperLimit)
  return (
    (lowerLimit !== undefined && value < lowerLimit) ||
    (upperLimit !== undefined && value > upperLimit)
  )
}

const resolveProductionRecordDeviceKey = (
  device?: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO,
  index = 0
) => String(device?.deviceId || device?.deviceCode || device?.deviceName || `device-${index}`)

const hasProductionRecordDeviceIdentity = (
  device?: Pick<TeamLeaderActiveOrderSubmissionDeviceDetailRespVO, 'deviceId' | 'deviceCode' | 'deviceName'>
) => Boolean(device?.deviceId || device?.deviceCode || device?.deviceName)

const isSameProductionRecordDevice = (
  parameter: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO,
  device: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO,
  deviceCount: number
) => {
  if (parameter.deviceId && device.deviceId) return parameter.deviceId === device.deviceId
  if (parameter.deviceCode && device.deviceCode) return parameter.deviceCode === device.deviceCode
  if (parameter.deviceName && device.deviceName) return parameter.deviceName === device.deviceName
  return deviceCount === 1 && !parameter.deviceId && !parameter.deviceCode && !parameter.deviceName
}

const toProductionRecordParameterRow = (
  parameter: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO | undefined,
  key: string
): ActiveOrderProductionRecordParameterRow => {
  const outOfRange = isProductionRecordParameterOutOfRange(parameter)
  const parameterStatus = parameter?.parameterStatus || (outOfRange ? 'ABNORMAL' : 'NORMAL')
  return {
    key,
    source: parameter,
    parameterNameText: parameter?.parameterName || parameter?.parameterCode || '暂无设备参数',
    parameterRangeText: parameter ? formatProductionRecordParameterRange(parameter) : '-',
    parameterValueText: parameter ? formatProductionRecordParameterValue(parameter) : '-',
    parameterStatus,
    outOfRange
  }
}

const toProductionRecordDeviceGroup = (
  device: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO | undefined,
  parameters: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO[],
  key: string
): ActiveOrderProductionRecordDeviceGroup => ({
  key,
  deviceNameText: formatProductionRecordDeviceNameText(device),
  deviceCodeText: formatProductionRecordDeviceCodeText(device),
  meteringValidityText: formatProductionRecordDeviceMeteringValidityText(
    device?.inMeteringValidityPeriod
  ),
  meteringOutOfPeriod: device?.inMeteringValidityPeriod === false,
  parameters: parameters.length
    ? parameters.map((parameter, parameterIndex) =>
        toProductionRecordParameterRow(parameter, `${key}-${parameter.parameterCode || parameterIndex}`)
      )
    : [toProductionRecordParameterRow(undefined, `${key}-empty-parameter`)]
})

const buildProductionRecordMaterialDeviceGroups = (
  rows: ActiveOrderProductionRecordRow[]
): ActiveOrderProductionRecordMaterialDeviceGroup[] => {
  const result: ActiveOrderProductionRecordMaterialDeviceGroup[] = []
  for (const recordRow of rows) {
    const deviceMap = new Map<string, TeamLeaderActiveOrderSubmissionDeviceDetailRespVO>()
    ;(recordRow.devices ?? []).forEach((device, index) => {
      deviceMap.set(resolveProductionRecordDeviceKey(device, index), device)
    })
    ;(recordRow.deviceParameters ?? []).forEach((parameter, index) => {
      const device = {
        deviceId: parameter.deviceId,
        deviceCode: parameter.deviceCode,
        deviceName: parameter.deviceName
      }
      const key = resolveProductionRecordDeviceKey(device, index)
      if (!deviceMap.has(key) && hasProductionRecordDeviceIdentity(parameter)) {
        deviceMap.set(key, device)
      }
    })
    const devices = Array.from(deviceMap.entries())
    if (!devices.length) {
      continue
    }
    result.push({
      key: `${recordRow.key}-device-group`,
      materialText: formatProductionRecordMaterialText(recordRow),
      devices: devices.map(([deviceKey, device]) => {
        const parameters = (recordRow.deviceParameters ?? []).filter((parameter) =>
          isSameProductionRecordDevice(parameter, device, devices.length)
        )
        return toProductionRecordDeviceGroup(device, parameters, `${recordRow.key}-${deviceKey}`)
      })
    })
  }
  return result
}

const buildProductionRecordEvidenceRows = (row: ActiveOrderProductionRecordRow) =>
  row.materials.map((material, index) => ({
    ...row, ...material, key: `${row.key}-material-${index}`,
    devices: material.devices?.length ? material.devices : row.devices,
    deviceParameters: material.deviceParameters?.length ? material.deviceParameters : row.deviceParameters,
    clearanceConfirmations: material.clearanceConfirmations?.length
      ? material.clearanceConfirmations
      : row.clearanceConfirmations
  }))

const buildProductionRecordRowDeviceGroups = (row: ActiveOrderProductionRecordRow) => {
  const materialGroups = buildProductionRecordMaterialDeviceGroups(buildProductionRecordEvidenceRows(row))
  const materialDeviceKeys = new Set(materialGroups.flatMap(group => group.devices.map(device => device.key.slice(group.key.replace(/-device-group$/, "").length + 1))))
  const eventGroups = buildProductionRecordMaterialDeviceGroups([row])
  return [
    ...materialGroups.flatMap(group => group.devices.map(device => ({
      ...device, deviceNameText: `${group.materialText} / ${device.deviceNameText}`
    }))),
    ...eventGroups.flatMap(group => group.devices).filter(device => !materialDeviceKeys.has(device.key.slice(row.key.length + 1)))
  ]
}

const formatProductionInputMaterialPickListEvidence = (
  material: TeamLeaderActiveOrderInputMaterialDetailRespVO
) => {
  const sourcePickListNos = (material.sourcePickListNos ?? [])
    .map((sourceNo) => String(sourceNo).trim())
    .filter(Boolean)
  return sourcePickListNos.length ? sourcePickListNos.join('、') : '-'
}

const formatProductionRecordClearanceConfirmation = (
  confirmations: TeamLeaderActiveOrderClearanceConfirmationRespVO[] | undefined,
  key: 'workplace' | 'material' | 'cleaning'
) => {
  const confirmation = (confirmations ?? []).find((item) => item.key === key)
  if (!confirmation) return '未记录'
  return confirmation.confirmed ? '是' : '否'
}

const normalizeActiveOrderPqcText = (value?: string | number | null) => {
  if (value === undefined || value === null) return ''
  return String(value).trim()
}

const formatActiveOrderPqcItemCountSummary = (values: Array<string | number | null | undefined>) => {
  const counts = new Map<string, number>()
  for (const value of values.map((item) => normalizeActiveOrderPqcText(item)).filter(Boolean)) {
    counts.set(value, (counts.get(value) ?? 0) + 1)
  }
  const parts = Array.from(counts.entries())
    .sort(([left], [right]) => left.localeCompare(right, 'zh-Hans-CN'))
    .map(([value, count]) => (count > 1 ? `${value} × ${count}` : value))
  return parts.length ? parts.join('；') : '-'
}

const formatActiveOrderPqcItemUniqueSummary = (values: Array<string | number | null | undefined>) => {
  const uniqueValues = Array.from(
    new Set(values.map((item) => normalizeActiveOrderPqcText(item)).filter(Boolean))
  ).sort(
    (left, right) => left.localeCompare(right, 'zh-Hans-CN')
  )
  return uniqueValues.length ? uniqueValues.join('；') : '-'
}

const formatActiveOrderPqcItemSampleSummary = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => {
  const failed = items.filter(item => normalizePqcInspectionJudgement(item) === '不通过')
  const passed = items.filter(item => normalizePqcInspectionJudgement(item) === '通过')
  const positions = failed.map(item => item.sampleNo == null ? '样本号未记录' : String(item.sampleNo)).join('、')
  const unknown = items.length - passed.length - failed.length
  return `OK ${passed.length} 支 · NG ${failed.length} 支${positions ? `（样本 ${positions}）` : ''}${unknown ? ` · 判定未记录 ${unknown} 支` : ''}`

}

const formatActiveOrderPqcItemResultSummary = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) =>
  formatActiveOrderPqcItemCountSummary(
    items.map((item) => normalizeActiveOrderPqcText(item.measuredValue || item.itemResult))
  )

const formatActiveOrderPqcItemJudgementSummary = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => formatActiveOrderPqcItemCountSummary(items.map((item) => normalizeActiveOrderPqcText(item.judgement)))

const formatActiveOrderPqcEquipmentSummary = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => {
  const equipments = Array.from(
    new Set(
      items
        .map((item) => {
          const equipmentName = normalizeActiveOrderPqcText(item.selectedEquipmentName)
          const equipmentNumber = normalizeActiveOrderPqcText(item.selectedEquipmentNumber)
          if (equipmentName && equipmentNumber) return `${equipmentName}(${equipmentNumber})`
          return equipmentName || equipmentNumber
        })
        .filter(Boolean)
    )
  )
  return equipments.length ? equipments.join('、') : '-'
}

const buildActiveOrderPqcItemRows = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
): ActiveOrderPqcItemAggregateRow[] => {
  const rowsByItem = new Map<
    string,
    {
      itemNameText: string
      itemIdentityKey: string
      items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
    }
  >()
  for (const item of items) {
    const itemCode = normalizeActiveOrderPqcText(item.itemCode)
    const itemName = normalizeActiveOrderPqcText(item.itemName)
    const key = resolveActiveOrderPqcItemIdentityKey(item)
    const itemNameText = itemName || itemCode || '-'
    const existed = rowsByItem.get(key)
    if (existed) {
      existed.items.push(item)
      continue
    }
    rowsByItem.set(key, { itemNameText, itemIdentityKey: key, items: [item] })
  }
  return Array.from(rowsByItem.entries()).map(([key, row]) => ({
    key,
    itemIdentityKey: row.itemIdentityKey,
    itemNameText: row.itemNameText,
    sampleSummaryText: formatActiveOrderPqcItemSampleSummary(row.items),
    resultSummaryText: formatActiveOrderPqcItemResultSummary(row.items),
    judgementSummaryText: formatActiveOrderPqcItemJudgementSummary(row.items),
    equipmentSummaryText: formatActiveOrderPqcEquipmentSummary(row.items)
  }))
}

const buildActiveOrderPqcProcessInspectionItemRows = (
  submission: TeamLeaderActiveOrderPqcSubmissionDetailRespVO
) => buildActiveOrderPqcItemRows(submission.processInspectionItems ?? [])

const formatPqcSubmissionQuantity = (value?: number | string) => {
  const text = normalizeActiveOrderPqcText(value)
  return text ? `${text} 支` : '未记录'
}


const buildActiveOrderPqcSubmittedItemRows = (
  submission: TeamLeaderActiveOrderPqcSubmissionDetailRespVO
): ActiveOrderPqcSubmittedItemRow[] => {
  const rowsByItem = new Map<string, TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]>()
  for (const item of submission.submittedItems ?? []) {
    const key = resolveActiveOrderPqcSubmittedItemIdentityKey(item)
    const items = rowsByItem.get(key)
    if (items) {
      items.push(item)
      continue
    }
    rowsByItem.set(key, [item])
  }
  return Array.from(rowsByItem.entries()).map(([key, items]) => ({
    key: [submission.pqcTaskId, submission.submittedEventId, key].join('::'),
    inspectionTypeText: resolvePqcInspectionTypeText(submission),
    sampleCountText: formatActiveOrderPqcSubmittedSampleCount(items),
    itemNameText: formatActiveOrderPqcItemUniqueSummary(
      items.map((item) => normalizeActiveOrderPqcText(item.itemName || item.itemCode))
    ),
    inspectionMethodText: formatActiveOrderPqcItemUniqueSummary(
      items.map((item) => normalizeActiveOrderPqcText(item.inspectionMethod))
    ),
    standardText: formatActiveOrderPqcItemUniqueSummary(
      items.map((item) => normalizeActiveOrderPqcText(item.standardText))
    ),
    resultSummaryText: formatPqcInspectionMeasuredValues(items),
    rawEvidenceText: releaseRawEvidenceText(items),
    equipmentText: formatPqcInspectionRecordEquipmentText(items),
    judgementText: props.pqcReleaseApplicationId != null
      ? summarizeReleaseJudgements(items, isReleaseInspectionIncomplete(submission))
      : summarizePqcInspectionJudgements(items)
  }))
}

const resolveActiveOrderPqcSubmittedItemIdentityKey = (
  item: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO
) => {
  const itemCode = normalizeActiveOrderPqcText(item.itemCode)
  if (itemCode) return `item-code:${itemCode}`
  throw new Error('PQC原始提交缺少正式检验项目身份，无法展示原始提交明细')
}

const formatActiveOrderPqcSubmittedSampleCount = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => {
  const sampleNos = Array.from(
    new Set(
      items
        .map((item) => Number(item.sampleNo))
        .filter((sampleNo) => Number.isFinite(sampleNo) && sampleNo > 0)
    )
  )
  return String(sampleNos.length || items.length)
}

const resolveActiveOrderPqcItemIdentityKey = (
  item: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO
) => {
  const itemCode = normalizeActiveOrderPqcText(item.itemCode)
  if (itemCode) return `item-code:${itemCode}`
  const aggregateDetailId = Number(item.aggregateDetailId)
  if (Number.isFinite(aggregateDetailId) && aggregateDetailId > 0) {
    return `aggregate-detail:${aggregateDetailId}`
  }
  throw new Error('PQC提交缺少正式检验项目身份，无法展示复合检验项目')
}

const normalizePqcInspectionJudgement = (
  item: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO
) => {
  return normalizePqcPassFailText(item.judgement || item.itemResult || item.measuredValue) || '未记录'
}

const normalizePqcPassFailText = (value?: string) => {
  const rawText = normalizeActiveOrderPqcText(value)
  if (!rawText) return ''
  const upperText = rawText.toUpperCase()
  const negativeKeywords = ['不合格', '不通过', '否', 'NG', 'FAIL', 'FAILED', 'FAILURE', 'FALSE', 'ERROR']
  if (negativeKeywords.some((keyword) => upperText.includes(keyword))) return '不通过'
  const positiveKeywords = ['合格', '通过', '是', 'OK', 'PASS', 'SUCCESS', 'TRUE']
  if (positiveKeywords.some((keyword) => upperText.includes(keyword))) return '通过'
  return rawText
}

const formatPqcInspectionMeasuredValues = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => {
  if (props.pqcReleaseApplicationId != null) return releaseMeasurementText(items)
  const values = items
    .map((item) => normalizePqcPassFailText(item.measuredValue || item.itemResult))
    .filter(Boolean)
  return values.length ? values.map(displayDecimal).join('，') : '-'
}

const formatPqcInspectionRecordEquipmentText = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => formatActiveOrderPqcEquipmentSummary(items)

const summarizePqcInspectionJudgements = (
  items: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
) => {
  if (props.pqcReleaseApplicationId != null) return summarizeReleaseJudgements(items)
  const judgements = Array.from(new Set(items.map(normalizePqcInspectionJudgement).filter(Boolean)))
  if (!judgements.length) return '未记录'
  if (judgements.includes('不通过')) return '不通过'
  if (judgements.length === 1 && judgements[0] === '通过') return '通过'
  return judgements.join('；')
}

type PqcInspectionRecordSpanNumberKey =
  | 'sequenceRowSpan'
  | 'inspectionDateRowSpan'
  | 'qaProcessRowSpan'
  | 'itemRowSpan'
  | 'methodRowSpan'
  | 'standardRowSpan'
  | 'equipmentRowSpan'

type PqcInspectionRecordSpanBooleanKey =
  | 'isSequenceFirstRow'
  | 'isInspectionDateFirstRow'
  | 'isQaProcessFirstRow'
  | 'isItemFirstRow'
  | 'isMethodFirstRow'
  | 'isStandardFirstRow'
  | 'isEquipmentFirstRow'

const formatPqcInspectionRecordResultText = (
  measuredValuesText: string,
  _sampleSummaryText: string
) => {
  return measuredValuesText && measuredValuesText !== '-' ? measuredValuesText : '-'
}

const applyPqcInspectionRecordRowSpan = (
  rows: ActiveOrderPqcInspectionRecordRow[],
  resolveKey: (row: ActiveOrderPqcInspectionRecordRow) => string,
  spanKey: PqcInspectionRecordSpanNumberKey,
  firstKey: PqcInspectionRecordSpanBooleanKey
) => {
  let index = 0
  while (index < rows.length) {
    const key = resolveKey(rows[index])
    let end = index + 1
    while (end < rows.length && resolveKey(rows[end]) === key) {
      end += 1
    }
    rows[index][firstKey] = true
    rows[index][spanKey] = end - index
    for (let cursor = index + 1; cursor < end; cursor += 1) {
      rows[cursor][firstKey] = false
      rows[cursor][spanKey] = 0
    }
    index = end
  }
}

const buildPqcInspectionRecordRows = (): ActiveOrderPqcInspectionRecordRow[] => {
  const rows: ActiveOrderPqcInspectionRecordRow[] = []
  for (const [pqcProcessIndex, pqcProcess] of pqcProcessGroups.value.entries()) {
    const groupedItemsByIdentity = new Map<string, ActiveOrderPqcItemAggregateRow>()
    for (const submission of pqcProcess.submissions) {
      for (const groupedItem of buildActiveOrderPqcProcessInspectionItemRows(submission)) {
        if (!groupedItemsByIdentity.has(groupedItem.itemIdentityKey)) {
          groupedItemsByIdentity.set(groupedItem.itemIdentityKey, groupedItem)
        }
      }
    }
    const groupedItems = Array.from(groupedItemsByIdentity.values())
    for (const groupedItem of groupedItems) {
      for (const submission of pqcProcess.submissions) {
        const sourceItems = (submission.processInspectionItems ?? []).filter((item) => {
          const key = resolveActiveOrderPqcItemIdentityKey(item)
          return key === groupedItem.key
        })
        if (!sourceItems.length) continue
        const inspectionMethodText = formatActiveOrderPqcItemUniqueSummary(
          sourceItems.map((item) => normalizeActiveOrderPqcText(item.inspectionMethod))
        )
        const standardText = formatActiveOrderPqcItemUniqueSummary(
          sourceItems.map((item) => normalizeActiveOrderPqcText(item.standardText))
        )
        const sampleSummaryText = formatActiveOrderPqcItemSampleSummary(sourceItems)
        const measuredValuesText = formatPqcInspectionMeasuredValues(sourceItems)
        const judgementText = props.pqcReleaseApplicationId != null
          ? summarizeReleaseJudgements(sourceItems, isReleaseInspectionIncomplete(submission))
          : summarizePqcInspectionJudgements(sourceItems)
        const equipmentText = formatPqcInspectionRecordEquipmentText(sourceItems)
        const inspectionDateText = normalizeActiveOrderPqcText(submission.inspectionDate) || '-'
        const submitterName = submission.submitterName || '-'
        const reviewerName = submission.reviewerName || '未审核'
        rows.push({
          key: `${pqcProcess.key}-${submission.pqcTaskId}-${submission.submittedEventId}-${groupedItem.key}`,
          sequenceText: String(pqcProcessIndex + 1),
          sequenceRowSpan: 1,
          isSequenceFirstRow: true,
          inspectionDateText,
          inspectionDateRowSpan: 1,
          isInspectionDateFirstRow: true,
          qaProcessRowSpan: 1,
          isQaProcessFirstRow: true,
          itemRowSpan: 1,
          isItemFirstRow: true,
          methodRowSpan: 1,
          isMethodFirstRow: true,
          standardRowSpan: 1,
          isStandardFirstRow: true,
          equipmentRowSpan: 1,
          isEquipmentFirstRow: true,
          qaProcessName: pqcProcess.qaProcessName,
          inspectionTypeText: resolvePqcInspectionTypeText(submission),
          itemIdentityKey: groupedItem.itemIdentityKey,
          itemNameText: groupedItem.itemNameText,
          inspectionMethodText,
          standardText,
          inspectionQuantityText: formatActiveOrderPqcSubmittedSampleCount(sourceItems),
          resultText: formatPqcInspectionRecordResultText(
            measuredValuesText,
            sampleSummaryText
          ),
          sampleSummaryText,
          measuredValuesText,
          rawEvidenceText: releaseRawEvidenceText(sourceItems),
          judgementText,
          equipmentText,
          submitterName,
          reviewerName,
          submitterSignatures: submission.submitterSignatures ?? [],
          reviewerSignatures: submission.reviewerSignatures ?? []
        })
      }
    }
  }
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) => row.sequenceText,
    'sequenceRowSpan',
    'isSequenceFirstRow'
  )
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) => `${row.sequenceText}::${row.inspectionDateText}`,
    'inspectionDateRowSpan',
    'isInspectionDateFirstRow'
  )
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) => `${row.sequenceText}::${row.inspectionDateText}::${row.qaProcessName}`,
    'qaProcessRowSpan',
    'isQaProcessFirstRow'
  )
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) =>
      `${row.sequenceText}::${row.inspectionDateText}::${row.qaProcessName}::${row.itemIdentityKey}`,
    'itemRowSpan',
    'isItemFirstRow'
  )
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) =>
      `${row.sequenceText}::${row.inspectionDateText}::${row.qaProcessName}::${row.itemIdentityKey}::${row.inspectionMethodText}`,
    'methodRowSpan',
    'isMethodFirstRow'
  )
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) =>
      `${row.sequenceText}::${row.inspectionDateText}::${row.qaProcessName}::${row.itemIdentityKey}::${row.inspectionMethodText}::${row.standardText}`,
    'standardRowSpan',
    'isStandardFirstRow'
  )
  applyPqcInspectionRecordRowSpan(
    rows,
    (row) =>
      `${row.sequenceText}::${row.inspectionDateText}::${row.qaProcessName}::${row.itemIdentityKey}::${row.inspectionMethodText}::${row.standardText}::${row.equipmentText}`,
    'equipmentRowSpan',
    'isEquipmentFirstRow'
  )
  return rows
}

const pqcInspectionRecordRows = computed(() => {
  const rows = buildPqcInspectionRecordRows()
  return props.pqcReleaseApplicationId != null
    ? mergeReleaseItemJudgements(rows)
    : rows.map(row => ({ ...row, isJudgementFirstRow: true, judgementRowSpan: 1 }))
})

const pqcInspectionRecordSummary = computed(() => {
  const submissions = pqcProcessGroups.value.flatMap((pqcProcess) => pqcProcess.submissions)
  const inspectionQuantities = submissions
    .map((submission) => Number(submission.actualInspectionQuantity))
    .filter((value) => Number.isFinite(value))
  const batchQuantity = formatTraceQuantity(props.detail?.workOrderQuantity)
  return {
    submissionCount: submissions.length,
    pendingCount: submissions.filter(submission => !submission.qaConcessionClosed && !submission.qaClosedDisposition &&
      (submission.reviewStatuses ?? []).includes('PENDING')).length,
    concessionCount: submissions.filter(submission => submission.qaConcessionClosed ||
      submission.qaClosedDisposition === 'concession_release').length,
    itemCount: pqcInspectionRecordRows.value.filter(row => row.isJudgementFirstRow).length,
    inspectionQuantityText: inspectionQuantities.length
      ? `${inspectionQuantities.reduce((total, value) => total + value, 0)} 支`
      : '-',
    batchQuantityText: batchQuantity === '-' ? '-' : `${batchQuantity} 支`,
    judgementText: props.pqcReleaseApplicationId != null
      ? summarizeReleaseJudgements(
        submissions.flatMap(submission => submission.processInspectionItems ?? []),
        submissions.some(submission => !submission.processInspectionItems?.length || isReleaseInspectionIncomplete(submission))
      )
      : summarizePqcInspectionJudgements(submissions.flatMap(submission => submission.processInspectionItems ?? []))
  }
})

const activeOrderDetailProcessTabName = (
  process: TeamLeaderActiveOrderProcessDetailRespVO,
  index: number
) => `process-${process.routeProcessId}-${process.processId}-${index}`

interface ActiveOrderDetailPqcProcessGroup {
  key: string
  qaProcessId: number
  qaProcessCode?: string
  qaProcessName: string
  qaProcessSort: number
  submissions: TeamLeaderActiveOrderPqcSubmissionDetailRespVO[]
}

const resolveActiveOrderPqcProcessTabName = (
  pqcProcess: ActiveOrderDetailPqcProcessGroup,
  index: number
) => `pqc-process-${pqcProcess.qaProcessId}-${index}`

const compareActiveOrderPqcProcessGroups = (
  left: ActiveOrderDetailPqcProcessGroup,
  right: ActiveOrderDetailPqcProcessGroup
) => left.qaProcessSort - right.qaProcessSort || left.qaProcessId - right.qaProcessId

const pqcProcessGroups = computed<ActiveOrderDetailPqcProcessGroup[]>(() => {
  const detailResult = props.detail
  if (!detailResult) return []
  const groupsByQaProcessId = new Map<number, ActiveOrderDetailPqcProcessGroup>()
  const submissions = detailResult.pqcSubmissions ?? []
  const focusedSubmissions = props.focusPqcEventId === undefined ? submissions
    : submissions.filter((submission) => matchesPqcSourceEvent(submission, props.focusPqcEventId!))
  for (const submission of focusedSubmissions) {
      const qaProcessId = Number(submission.qaProcessId)
      const qaProcessSort = Number(submission.qaProcessSort)
      const qaProcessName = normalizeActiveOrderPqcText(submission.qaProcessName)
      if (!Number.isFinite(qaProcessId) || qaProcessId <= 0 || !qaProcessName) {
        throw new Error('PQC提交缺少正式检验工序身份，无法按PQC工序展示')
      }
      if (!Number.isFinite(qaProcessSort) || qaProcessSort <= 0) {
        throw new Error('PQC提交缺少正式检验工序排序，无法按一线PQC顺序展示')
      }
      const existed = groupsByQaProcessId.get(qaProcessId)
      if (existed) {
        if (existed.qaProcessSort !== qaProcessSort) {
          throw new Error('PQC提交检验工序排序不一致，无法按一线PQC顺序展示')
        }
        existed.submissions.push(submission)
        continue
      }
      groupsByQaProcessId.set(qaProcessId, {
        key: `pqc-process-${qaProcessId}`,
        qaProcessId,
        qaProcessCode: submission.qaProcessCode,
        qaProcessName,
        qaProcessSort,
        submissions: [submission]
      })
  }
  return Array.from(groupsByQaProcessId.values()).sort(compareActiveOrderPqcProcessGroups)
})

type ActiveOrderDetailPickListMaterialRow = TeamLeaderActiveOrderInputMaterialDetailRespVO & {
  sourceProcessNames: string[]
}

interface ActiveOrderPickListDocument {
  key: string
  id: TeamLeaderActiveOrderPickListDocumentRespVO['id']
  billNo: string
  documentStatus: string
  billDate: string
  productionOrderNos: string[]
  rows: Array<
    Pick<ActiveOrderDetailPickListMaterialRow, 'materialCode' | 'materialName' | 'materialSpecification' | 'sourceProcessNames'> &
    Pick<TeamLeaderActiveOrderPickListDocumentRespVO, 'actualQuantity' | 'batchCodes' | 'sourcePickListItemIds'>
  >
}

interface ActiveOrderSummaryPair<T> {
  key: string
  left?: T
  right?: T
}

interface ActiveOrderSummaryProcessPersonnelRow {
  key: string
  processName: string
  submittedQuantityText: string
  reviewQuantityLines: string[]
  operatorText: string
  assemblyDateText: string
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
}

interface ActiveOrderPqcLossReportRow {
  key: string
  unqualifiedDateText: string
  processNameText: string
  unqualifiedQuantityText: string
  unqualifiedReasonText: string
  disposalMethodText: string
  productionOperatorDateText: string
  inspectorConfirmationDateText: string
  reviewStatusText: string
  productionOperatorSignatures: TeamLeaderActiveOrderSignatureDetailRespVO[]
  inspectorSignatures: TeamLeaderActiveOrderSignatureDetailRespVO[]
  approverSignatures: TeamLeaderActiveOrderSignatureDetailRespVO[]
}

const buildActiveOrderSummaryPairs = <T,>(
  items: T[],
  resolveKey: (item: T, index: number) => string
): ActiveOrderSummaryPair<T>[] => {
  const pairs: ActiveOrderSummaryPair<T>[] = []
  for (let index = 0; index < items.length; index += 2) {
    const left = items[index]
    const right = items[index + 1]
    pairs.push({
      key: [
        left ? resolveKey(left, index) : 'blank',
        right ? resolveKey(right, index + 1) : 'blank'
      ].join('__'),
      left,
      right
    })
  }
  return pairs
}

const pickListMaterials = computed<ActiveOrderDetailPickListMaterialRow[]>(() => {
  const rowsByKey = new Map<string, ActiveOrderDetailPickListMaterialRow>()
  const issuedCodes = new Set(inputMaterialSources.value.flatMap(source => source.materials)
    .filter(hasFormalInputMaterialEvidence).map(material => material.materialCode))
  for (const source of inputMaterialSources.value) {
    for (const material of source.materials) {
      if (!hasFormalInputMaterialEvidence(material)
        && (!props.detail?.reviewPickTrace || issuedCodes.has(material.materialCode))) continue
      const sourcePickListNos = (material.sourcePickListNos ?? [])
        .map((sourceNo) => String(sourceNo).trim())
        .filter(Boolean)
        .sort()
      const batchCodes = (material.batchCodes ?? [])
        .map((batchCode) => String(batchCode).trim())
        .filter(Boolean)
        .sort()
      const rowKey = inputMaterialEvidenceKey(material)
      const existed = rowsByKey.get(rowKey)
      if (existed) {
        if (!existed.sourceProcessNames.includes(source.scopeName)) {
          existed.sourceProcessNames.push(source.scopeName)
        }
        continue
      }
      rowsByKey.set(rowKey, {
        ...material,
        sourcePickListNos,
        batchCodes,
        sourceProcessNames: [source.scopeName]
      })
    }
  }
  return Array.from(rowsByKey.values())
})

const pickListDocuments = computed<ActiveOrderPickListDocument[]>(() => {
  const grouped = new Map<string, ActiveOrderPickListDocument>()
  for (const source of inputMaterialSources.value) {
    for (const material of source.materials) {
      for (const issue of material.sourcePickListDocuments ?? []) {
        if (issue.actualQuantity == null || !issue.sourcePickListItemIds?.length ||
            (!issue.batchCodes?.length && !hasMappedMissingLot(props.detail, material.materialCode, issue.id))) {
          throw new Error(`领料单 ${issue.billNo} 物料 ${material.materialCode} 缺少本单实发明细`)
        }
        const key = String(issue.id)
        let document = grouped.get(key)
        if (!document) {
          document = {
            key,
            id: issue.id,
            billNo: issue.billNo,
            documentStatus: issue.documentStatus,
            billDate: issue.billDate,
            productionOrderNos: issue.productionOrderNos,
            rows: []
          }
          grouped.set(key, document)
        }
        // 工序只关联本单的实发行，不能把工序跨单合计或订单级用量再次计入。
        const row = document.rows.find((row) => row.materialCode === material.materialCode)
        if (row) {
          if (!row.sourceProcessNames.includes(source.scopeName)) row.sourceProcessNames.push(source.scopeName)
          continue
        }
        document.rows.push({
          materialCode: material.materialCode,
          materialName: material.materialName,
          materialSpecification: material.materialSpecification,
          actualQuantity: issue.actualQuantity,
          batchCodes: issue.batchCodes,
          sourcePickListItemIds: issue.sourcePickListItemIds,
          sourceProcessNames: [source.scopeName]
        })
      }
    }
  }
  return Array.from(grouped.values())
})

// 仅用于评审展示，不能合入 inputMaterialSources 或生产用量。每条批号保留所属单号。
const reviewPickLinesByCode = computed(() => {
  const groups = new Map<string, ReviewPickTrace['lines']>()
  for (const line of props.detail?.reviewPickTrace?.lines ?? []) {
    if (!line.materialCode) continue
    const rows = groups.get(line.materialCode) ?? []
    rows.push(line)
    groups.set(line.materialCode, rows)
  }
  return groups
})

const formatSummaryMaterialBatchCodes = (material?: ActiveOrderDetailPickListMaterialRow) => {
  if (!material) return blankSummaryField
  const trace = props.detail?.reviewPickTrace
  if (!trace || material.batchCodes.length) return formatActiveOrderBatchCodes(material.batchCodes)
  if (trace.source === 'UNAVAILABLE') return '无冻结批号，原因见表头'
  if (trace.source === 'MANUAL') return '未匹配同编码手工登记行'
  const lines = reviewPickLinesByCode.value.get(material.materialCode.trim()) ?? []
  const labels = lines
    .filter(line => !material.sourcePickListIds?.length || material.sourcePickListIds.some(id => String(id) === line.pickListId))
    .filter(line => !material.sourcePickListNos.length || material.sourcePickListNos.includes(line.billNo))
    .map(line => `${line.billNo}：${line.lotNumber ?? line.missingReason}`)
    .join('；')
  if (trace.source === 'ERP_CURRENT') return labels ? `原领料单参考：${labels}` : '未匹配本工单已审核的同编码领料行'
  return labels || '未关联同编码冻结领料行'
}

const summaryPickListMaterialPairs = computed(() =>
  buildActiveOrderSummaryPairs(
    pickListMaterials.value,
    (material, index) =>
      [
        index,
        material.materialCode,
        material.materialName,
        formatActiveOrderBatchCodes(material.batchCodes)
      ].join('::')
  )
)

const formatSummaryDate = (value?: string | number | Date) => {
  const formatted = formatDateTime(value)
  if (!formatted || formatted === '-') return blankSummaryField
  return formatted.split(' ')[0] || blankSummaryField
}

const formatSummaryCycleDate = (value?: string | number | Date) => {
  return formatSummaryDate(value)
}

const summaryProductionCycleText = computed(() => {
  const days = (props.detail?.processes ?? [])
    .flatMap((process) => process.submissions ?? [])
    .map((submission) => submission.submitterSignature?.completedAt)
    .filter((value): value is string | number => value != null)
    .map((value) => signatureRecordSignedAt(value, false).slice(0, 10))
    .sort()
  if (!days.length) return blankSummaryField
  const last = days[days.length - 1]
  return days[0] === last ? last : days[0] + '~' + last
})

const resolveSummarySignatureTime = (
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
) => {
  if (!signature?.signatureId || signature.signedAt === undefined || signature.signedAt === null) {
    return Number.NEGATIVE_INFINITY
  }
  const parsed = new Date(signature.signedAt).getTime()
  return Number.isFinite(parsed) ? parsed : Number.NEGATIVE_INFINITY
}

const resolveLatestProductionSubmitterSignature = (
  submissions: TeamLeaderActiveOrderSubmissionDetailRespVO[] = []
) => {
  return submissions.reduce<TeamLeaderActiveOrderSignatureDetailRespVO | undefined>(
    (latestSignature, submission) => {
      const currentSignature = submission.submitterSignature
      if (!currentSignature?.signatureId) return latestSignature
      if (!latestSignature) return currentSignature
      return resolveSummarySignatureTime(currentSignature) >=
        resolveSummarySignatureTime(latestSignature)
        ? currentSignature
        : latestSignature
    },
    undefined
  )
}

const resolveLossProductionSignatures = (
  submission: TeamLeaderActiveOrderPqcSubmissionDetailRespVO
) =>
  (submission.productionSubmitterSignatures ?? []).filter(
    (signature) => Boolean(signature?.signatureId)
  )

const formatSummarySignatureOperator = (
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
) => {
  if (!signature?.signatureId) return blankSummaryField
  return String(signature.signerName || '').trim() || blankSummaryField
}

const formatSummarySignatureDate = (
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
) => {
  if (!signature?.signatureId) return blankSummaryField
  return signature.completedAt == null ? blankSummaryField : signatureRecordSignedAt(signature.completedAt, false).slice(0, 10)
}

const summaryProcessPersonnelRows = computed<ActiveOrderSummaryProcessPersonnelRow[]>(() => {
  return (props.detail?.processes ?? []).map((process, index) => {
    const latestSubmitterSignature = resolveLatestProductionSubmitterSignature(process.submissions)
    return {
      key: [
        process.routeProcessId,
        process.processId,
        process.processName,
        index
      ].join('::'),
      processName: process.processName || blankSummaryField,
      submittedQuantityText: process.submissions?.length
        ? formatTraceQuantity(process.submittedQuantity)
        : '缺少报工记录，待核实',
      reviewQuantityLines: summaryReportReviewLines(process),
      operatorText: formatSummarySignatureOperator(latestSubmitterSignature),
      assemblyDateText: formatSummarySignatureDate(latestSubmitterSignature),
      signature: latestSubmitterSignature
    }
  })
})

const summaryProcessPersonnelPairs = computed(() =>
  buildActiveOrderSummaryPairs(
    summaryProcessPersonnelRows.value,
    (process, index) => `${index}::${process.key}`
  )
)

const summaryPqcProductionRelease = computed(() => props.detail?.pqcProductionRelease)

const summaryMarketRelease = computed<ActiveOrderMarketReleaseSummary | undefined>(() => {
  const marketReleaseFact = (props.detail?.operationFacts ?? []).find(
    (fact) =>
      fact.operationType === 'BATCH_RECORD_RELEASE_APPROVED' &&
      (fact.operationName || fact.operationType) === '批记录上市放行' &&
      fact.resultStatus === 'SUCCESS'
  )
  if (!marketReleaseFact) return undefined
  return {
    statusLabel: '已上市放行',
    actorName: marketReleaseFact.actorName,
    occurredAt: marketReleaseFact.occurredAt,
    signature: marketReleaseFact.signatureId
      ? {
          signatureId: marketReleaseFact.signatureId,
          signerName: marketReleaseFact.actorName,
          signedAt: marketReleaseFact.signedAt,
          completedAt: marketReleaseFact.completedAt,
          role: 'BATCH_RECORD_RELEASE_APPROVED'
        }
      : undefined
  }
})

const resolveLatestSignature = (
  signatures: TeamLeaderActiveOrderSignatureDetailRespVO[] = []
) => {
  return signatures.reduce<TeamLeaderActiveOrderSignatureDetailRespVO | undefined>(
    (latestSignature, signature) => {
      if (!signature?.signatureId) return latestSignature
      if (!latestSignature) return signature
      return resolveSummarySignatureTime(signature) >= resolveSummarySignatureTime(latestSignature)
        ? signature
        : latestSignature
    },
    undefined
  )
}

const formatLossReportSignatureDateText = (
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
) => {
  if (!signature?.signatureId) return blankSummaryField
  const operator = formatSummarySignatureOperator(signature)
  const date = formatSummarySignatureDate(signature)
  return [operator, date].filter(Boolean).join(' / ')
}

const formatLossReportSignaturesDateText = (
  signatures: TeamLeaderActiveOrderSignatureDetailRespVO[] = []
) => {
  const texts = signatures.map(formatLossReportSignatureDateText).filter(Boolean)
  return texts.length ? texts.join('；') : blankSummaryField
}

const pqcLossReportRows = computed<ActiveOrderPqcLossReportRow[]>(() => {
  const rows: ActiveOrderPqcLossReportRow[] = []
  for (const submission of props.detail?.pqcSubmissions ?? []) {
      const scrapQuantity = Number(submission.scrapQuantity)
      if (!Number.isFinite(scrapQuantity) || scrapQuantity <= 0) {
        continue
      }
      const productionSignatures = resolveLossProductionSignatures(submission)
      const productionOperatorDateText = formatLossReportSignaturesDateText(productionSignatures)
      const latestPqcSubmitterSignature = resolveLatestSignature(submission.submitterSignatures)
      // 驳回也会生成复核签名，只有本行全部复核通过才能作为批准签名展示。
      const statuses = submission.reviewStatuses ?? []
      const approved = statuses.length > 0 && statuses.every(status => status === 'APPROVED')
      const approver = approved ? resolveLatestSignature(submission.reviewerSignatures) : undefined
      const inspectorSignatures = latestPqcSubmitterSignature ? [latestPqcSubmitterSignature] : []
      rows.push({
        key: [
          submission.qaProcessId,
          submission.pqcTaskId,
          submission.submittedEventId,
          rows.length
        ].join('::'),
        unqualifiedDateText: formatSummaryCycleDate(submission.businessDate) || blankSummaryField,
        processNameText: submission.qaProcessName || blankSummaryField,
        unqualifiedQuantityText: formatTraceQuantity(scrapQuantity),
        unqualifiedReasonText: '检测用',
        disposalMethodText: '☑ 报废　☐ 其他：',
        productionOperatorDateText,
        inspectorConfirmationDateText: formatLossReportSignatureDateText(latestPqcSubmitterSignature),
        reviewStatusText: approved && !approver ? '已批准（缺少签名）' : resolvePqcReviewStatusText(submission),
        productionOperatorSignatures: productionSignatures,
        inspectorSignatures,
        approverSignatures: approver ? [approver] : []
      })
  }
  return rows
})

type ActiveOrderDetailReplenishmentMaterialRow =
  TeamLeaderActiveOrderSupplementMaterialDetailRespVO & {
    sourceProcessNames: string[]
  }

const replenishmentMaterials = computed<ActiveOrderDetailReplenishmentMaterialRow[]>(() => {
  const detailResult = props.detail
  if (!detailResult?.processes?.length) return []
  const rowsByKey = new Map<string, ActiveOrderDetailReplenishmentMaterialRow>()
  for (const process of detailResult.processes) {
    for (const material of process.supplementMaterials ?? []) {
      const sourceReplenishmentListNos = (material.sourceReplenishmentListNos ?? [])
        .map((sourceNo) => String(sourceNo).trim())
        .filter(Boolean)
        .sort()
      const batchCodes = (material.batchCodes ?? [])
        .map((batchCode) => String(batchCode).trim())
        .filter(Boolean)
        .sort()
      const rowKey = [
        sourceReplenishmentListNos.join('|'),
        material.sourceReplenishmentListItemIds?.join('|'),
        material.materialCode,
        batchCodes.join('|'),
        material.actualQuantity ?? '',
        material.baseActualQuantity ?? ''
      ].join('::')
      const existed = rowsByKey.get(rowKey)
      if (existed) {
        if (!existed.sourceProcessNames.includes(process.processName)) {
          existed.sourceProcessNames.push(process.processName)
        }
        continue
      }
      rowsByKey.set(rowKey, {
        ...material,
        sourceReplenishmentListNos,
        batchCodes,
        sourceProcessNames: [process.processName]
      })
    }
  }
  return Array.from(rowsByKey.values())
})

const resolvePqcReviewStatusText = (submission: TeamLeaderActiveOrderPqcSubmissionDetailRespVO) => {
  const disposition = submission.qaClosedDisposition
  const concession = disposition === 'concession_release' || submission.qaConcessionClosed
  const labels: string[] = (submission.reviewStatuses ?? []).map(status => {
    if (status === 'APPROVED') return '已批准'
    if (status === 'REJECTED') return '已退回'
    if (status === 'PENDING') return disposition || concession ? '未复核' : '待复核'
    return '复核状态未记录'
  })
  if (!labels.length) labels.push('复核状态未记录')
  if (concession) labels.push('QA 已批准让步')
  if (disposition === 'rework') labels.push('QA 已判定返工（原周期结束）')
  if (disposition === 'void') labels.push('QA 已判定作废（本批已作废）')
  return [...new Set(labels)].join('、')
}

const resolvePqcInspectionTypeText = (submission: TeamLeaderActiveOrderPqcSubmissionDetailRespVO) => {
  const group = submission.inspectionGroupNo == null ? '组号未记录' : `第 ${submission.inspectionGroupNo} 组`
  const type = submission.inspectionType
  const label = type === 'FIRST' ? '首检' : type === 'FINAL' ? '末检' : ['PATROL', 'PROCESS'].includes(type || '') ? '巡检' : type || '检验'
  return `${label} · ${group}${submission.roundNo == null ? '' : ` · 第 ${submission.roundNo} 轮`}`
}

const buildPqcInspectionTabs = (submissions: TeamLeaderActiveOrderPqcSubmissionDetailRespVO[]) => {
  const labels = [...new Set(submissions.map(resolvePqcInspectionTypeText))]
  const rank = (label: string) => label.startsWith('首检') ? 0 : label.startsWith('巡检') ? 1 : label.startsWith('末检') ? 2 : 3
  return labels.sort((a, b) => rank(a) - rank(b) || a.localeCompare(b, 'zh-CN', { numeric: true }))
    .map(label => ({ label, submissions: submissions.filter(submission => resolvePqcInspectionTypeText(submission) === label) }))
}

const resolvePqcInspectionActiveTab = (process: ActiveOrderDetailPqcProcessGroup) =>
  buildPqcInspectionTabs(process.submissions)[0]?.label || ''

const hasUnclassifiedPqcSubmissions = (submissions: TeamLeaderActiveOrderPqcSubmissionDetailRespVO[]) =>
  submissions.some(submission => !['FIRST', 'PATROL', 'FINAL'].includes(submission.inspectionType || ''))

const buildDossierFileTabName = (categoryKey: string) => `dossierFile:${categoryKey}`

const emptyDossierCategory = (categoryKey: string): ActiveOrderDossierFileCategoryVO => {
  const definition = dossierFileTabDefinitions.find((item) => item.key === categoryKey)
  return {
    key: categoryKey,
    label: definition?.label || categoryKey,
    files: []
  }
}

const resolveDossierFileCategory = (categoryKey: string) => {
  return dossierFiles.value?.categories.find((category) => category.key === categoryKey)
    || emptyDossierCategory(categoryKey)
}

const formatDossierFileSize = (value?: number | string) => {
  const numeric = Number(value)
  if (!Number.isFinite(numeric) || numeric < 0) return '-'
  const units = ['B', 'KB', 'MB', 'GB']
  let size = numeric
  let unitIndex = 0
  while (size >= 1024 && unitIndex < units.length - 1) {
    size /= 1024
    unitIndex += 1
  }
  return `${Number(size.toFixed(size >= 10 || unitIndex === 0 ? 0 : 1))} ${units[unitIndex]}`
}

const resolveDossierReadContext = (): {
  identity: DossierContextIdentity
  batchQuery?: EdhrBatchActiveOrderDossierQuery
} | undefined => {
  const activeOrderId = props.detail?.activeOrderId
  const applicationId = props.pqcReleaseApplicationId
  if (!activeOrderId || props.loading || props.error) return undefined
  if (props.dossierReviewId) return { identity: { activeOrderId, scope: 'NCR_REVIEW', reviewId: props.dossierReviewId } }
  if (auditScopeTypeValue.value !== 'BATCH') {
    return { identity: { activeOrderId, applicationId } }
  }
  const scopeId = auditScopeIdValue.value
  if (!scopeId || typeof scopeId !== 'object' || Array.isArray(scopeId)) {
    throw new Error('批次资料查询缺少明确的批次或活跃订单身份。')
  }
  const hasBatchId = scopeId.batchExecutionId !== undefined
  const hasActiveOrderId = scopeId.activeOrderId !== undefined
  if (hasBatchId === hasActiveOrderId) {
    throw new Error('批次资料查询必须且只能提供一种正式身份。')
  }
  const queryId = hasBatchId ? scopeId.batchExecutionId : scopeId.activeOrderId
  if (!(typeof queryId === 'string'
    ? /^[1-9]\d*$/.test(queryId)
    : Number.isSafeInteger(queryId) && Number(queryId) > 0)) {
    throw new Error('批次资料查询身份无效。')
  }
  if (hasActiveOrderId && String(queryId) !== String(activeOrderId)) {
    throw new Error('批次资料查询与当前详情的活跃订单身份不一致。')
  }
  if (props.detail?.activeOrderStatus?.status === 'NOT_APPLIED') return undefined
  const batchQuery: EdhrBatchActiveOrderDossierQuery = hasBatchId
    ? { batchExecutionId: queryId as number | string }
    : { activeOrderId: queryId as number | string }
  return {
    identity: { activeOrderId, scope: 'BATCH', batchExecutionId: batchQuery.batchExecutionId },
    batchQuery
  }
}

const loadDossierFiles = async () => {
  let readContext: ReturnType<typeof resolveDossierReadContext> = undefined
  let contextError = ''
  try {
    readContext = resolveDossierReadContext()
  } catch (error) {
    contextError = error instanceof Error ? error.message : String(error)
  }
  if (!readContext) {
    dossierRequestContext.begin()
    dossierFiles.value = undefined
    dossierFileLoading.value = false
    dossierFileError.value = contextError
    dossierFileUploadCounts.value = {}
    dossierUploadErrors.value = {}
    dossierPreviewDialogVisible.value = false
    selectedDossierPreviewSource.value = null
    selectedDossierPreviewTitle.value = ''
    return
  }
  const requestToken = dossierRequestContext.begin(readContext.identity)
  if (requestToken.contextChanged) {
    dossierFiles.value = undefined
    dossierFileUploadCounts.value = {}
    dossierUploadErrors.value = {}
    dossierPreviewDialogVisible.value = false
    selectedDossierPreviewSource.value = null
    selectedDossierPreviewTitle.value = ''
  }
  dossierFileLoading.value = true
  dossierFileError.value = ''
  try {
    const response = props.dossierReviewId
      ? await getReviewDossierFiles(props.dossierReviewId)
      : readContext.batchQuery
      ? await getEdhrBatchActiveOrderDossierFiles(readContext.batchQuery)
      : await getActiveOrderDossierFiles({
          activeOrderId: readContext.identity.activeOrderId as number,
          applicationId: readContext.identity.applicationId
        })
    if (dossierRequestContext.isCurrentRequest(requestToken)) {
      dossierFiles.value = response
      if (uploadOnly.value && response.uploadTasks?.length && !response.uploadTasks.some(task =>
        buildDossierFileTabName(task.categoryKey) === activeTab.value)) {
        activeTab.value = buildDossierFileTabName(response.uploadTasks[0].categoryKey)
      }
    }
  } catch (error) {
    if (!dossierRequestContext.isCurrentRequest(requestToken)) return
    const message = error instanceof Error ? error.message : String(error || '资料文件加载失败')
    dossierFiles.value = undefined
    dossierFileError.value = message
  } finally {
    if (dossierRequestContext.isCurrentRequest(requestToken)) {
      dossierFileLoading.value = false
    }
  }
}

const uploadDossierFile = async (categoryKey: string, options: UploadRequestOptions, workTaskId?: string) => {
  if (activeOrderDossierMutationLocked.value) {
    dossierFileError.value = activeOrderDossierMutationLockReason.value
    throw new Error(dossierFileError.value)
  }
  const activeOrderId = props.detail?.activeOrderId
  if (!activeOrderId) {
    ElMessage.error('未关联活跃订单，不能上传资料文件。')
    throw new Error('未关联活跃订单')
  }
  let operationIdentity: DossierContextIdentity | undefined
  try {
    operationIdentity = resolveDossierReadContext()?.identity
  } catch (error) {
    const failure = error instanceof Error ? error : new Error(String(error))
    dossierFileError.value = failure.message
    throw failure
  }
  const operationToken = operationIdentity && dossierRequestContext.capture(operationIdentity)
  if (!operationToken) {
    throw new Error('资料上下文已切换，不能继续上传。')
  }
  const uploadingKey = workTaskId || categoryKey
  const applicationId = dossierFiles.value?.applicationId
  const file = options.file
  const errorKey = JSON.stringify([uploadingKey, file.name])
  const orderKey = String(activeOrderId)
  // 同单各类附件共享写入顺序。队列只传递完成信号，每份文件的结果由 el-upload 单独接收。
  const previous = dossierUploadQueue.get(orderKey)
  let release!: () => void
  const done = new Promise<void>(resolve => { release = resolve })
  dossierUploadQueue.set(orderKey, done)
  dossierFileUploadCounts.value[uploadingKey] = (dossierFileUploadCounts.value[uploadingKey] || 0) + 1
  try {
    if (previous) await previous
    const current = resolveDossierReadContext()?.identity
    if (!dossierRequestContext.isCurrentContext(operationToken) || !current ||
        !dossierRequestContext.capture(current) || dossierFiles.value?.applicationId !== applicationId) {
      throw new Error('订单或放行申请已切换，请重新核对附件。')
    }
    if (activeOrderDossierMutationLocked.value) throw new Error(activeOrderDossierMutationLockReason.value)
    await uploadActiveOrderDossierFile(
      { activeOrderId, applicationId, categoryKey, workTaskId, file },
      options.onProgress
    )
  } catch (error) {
    const failure = error instanceof Error ? error : new Error(String(error))
    if (dossierRequestContext.isCurrentContext(operationToken)) {
      dossierUploadErrors.value[errorKey] = `${file.name} 上传失败：${failure.message}`
    }
    throw failure
  } finally {
    release()
    if (dossierUploadQueue.get(orderKey) === done) dossierUploadQueue.delete(orderKey)
    if (dossierRequestContext.isCurrentContext(operationToken)) {
      dossierFileUploadCounts.value[uploadingKey] -= 1
    }
  }
  if (!dossierRequestContext.isCurrentContext(operationToken)) return
  delete dossierUploadErrors.value[errorKey]
  ElMessage.success('资料文件已上传')
  await loadDossierFiles()
}

const previewDossierFile = (file: ActiveOrderDossierFileItemVO) => {
  if (!file.fileId) {
    ElMessage.error('附件缺少文件编号，无法在线预览。')
    return
  }
  selectedDossierPreviewSource.value = props.dossierReviewId
    ? { type: 'MES_ACTIVE_ORDER_DOSSIER_FILE', fileId: file.fileId, reviewId: props.dossierReviewId }
    : buildMesActiveOrderDossierFilePreviewSource(file.fileId)
  selectedDossierPreviewTitle.value = file.fileName || '资料文件预览'
  dossierPreviewDialogVisible.value = true
}

type NonconformanceReviewMaterialDisplay = {
  fileId?: number
  fileName: string
}

const resolveNonconformanceReviewMaterials = (
  fact: TeamLeaderActiveOrderOperationFactRespVO
): NonconformanceReviewMaterialDisplay[] => {
  let materials: { fileId?: number; fileName?: string; url?: string }[]
  if (fact.reviewMaterialsJson) {
    const payload = parseExactIntegerJson(fact.reviewMaterialsJson)
    if (!Array.isArray(payload?.activeMaterials)) {
      throw new Error('评审材料清单格式无效，无法显示。')
    }
    materials = payload.activeMaterials
  } else if (fact.reviewMaterialUrl) {
    materials = [{ fileId: fact.reviewMaterialFileId, url: fact.reviewMaterialUrl }]
  } else if (fact.reviewMaterialFileId) {
    throw new Error('评审材料缺少名称和路径，无法显示。')
  } else {
    return []
  }
  return materials.map((material) => {
    const persistedName = material.fileName
    let fileName: string
    if (persistedName?.trim()) {
      fileName = persistedName
    } else {
      if (!material.url) throw new Error('评审材料缺少名称和路径，无法显示。')
      fileName = resolveUrlPathFileName(material.url)
    }
    return { fileId: material.fileId, fileName }
  })
}

const previewNonconformanceReviewMaterial = (material: NonconformanceReviewMaterialDisplay) => {
  if (!material.fileId) {
    ElMessage.error('评审材料缺少文件编号，无法在线查看。')
    return
  }
  selectedDossierPreviewSource.value = buildMesEdhrNonconformanceReviewMaterialPreviewSource(
    material.fileId
  )
  selectedDossierPreviewTitle.value = material.fileName
  dossierPreviewDialogVisible.value = true
}

const deleteDossierFile = async (categoryKey: string, file: ActiveOrderDossierFileItemVO) => {
  if (activeOrderDossierMutationLocked.value) {
    dossierFileError.value = activeOrderDossierMutationLockReason.value
    return
  }
  const activeOrderId = props.detail?.activeOrderId
  if (!activeOrderId || !file.attachmentId) {
    ElMessage.error('缺少资料文件来源，不能删除。')
    return
  }
  let operationIdentity: DossierContextIdentity | undefined
  try {
    operationIdentity = resolveDossierReadContext()?.identity
  } catch (error) {
    dossierFileError.value = error instanceof Error ? error.message : String(error)
    return
  }
  const operationToken = operationIdentity && dossierRequestContext.capture(operationIdentity)
  if (!operationToken) return
  await ElMessageBox.confirm(file.fileName ? `确认删除资料文件“${file.fileName}”？` : '确认删除所选资料文件？', '删除确认', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'warning'
  })
  if (!dossierRequestContext.isCurrentContext(operationToken)) return
  if (activeOrderDossierMutationLocked.value) {
    dossierFileError.value = activeOrderDossierMutationLockReason.value
    return
  }
  try {
    await deleteActiveOrderDossierFile({
      activeOrderId,
      applicationId: dossierFiles.value?.applicationId,
      categoryKey,
      attachmentId: file.attachmentId
    })
    if (!dossierRequestContext.isCurrentContext(operationToken)) return
    ElMessage.success('资料文件已删除')
    if (!dossierRequestContext.isCurrentContext(operationToken)) return
    await loadDossierFiles()
  } catch (error) {
    if (!dossierRequestContext.isCurrentContext(operationToken)) return
    dossierFileError.value = error instanceof Error ? error.message : String(error || '资料文件删除失败')
  }
}

const resetTabs = async () => {
  await nextTick()
  const firstProcess = visibleProductionProcesses.value[0]
  const requestedTab = resolveInitialActiveTab()
  activeTab.value = requestedTab || (showSummaryTab.value
    ? 'summary'
    : displayMode.value === 'pqc'
      ? 'pqcSubmissions'
      : 'productionSubmissions')
  pqcInnerActiveTab.value = props.pqcReleaseApplicationId != null
    ? 'processInspectionRecord'
    : 'originalSubmissions'
  productionActiveTab.value = firstProcess ? activeOrderDetailProcessTabName(firstProcess, 0) : ''
  const firstPqcProcess = pqcProcessGroups.value[0]
  pqcActiveTab.value = firstPqcProcess
    ? resolveActiveOrderPqcProcessTabName(firstPqcProcess, 0)
    : ''
}

watch(
  () => [props.detail, props.displayMode, props.productionRouteProcessId, props.initialActiveTab],
  () => {
    void resetTabs()
  },
  { immediate: true }
)

watch(
  () => [
    props.detail?.activeOrderId,
    props.detail?.activeOrderStatus?.status,
    props.pqcReleaseApplicationId,
    props.dossierReviewId,
    auditScopeTypeValue.value,
    auditScopeIdValue.value,
    props.loading,
    props.error
  ],
  () => {
    void loadDossierFiles()
  },
  { immediate: true, deep: true, flush: 'sync' }
)

onBeforeUnmount(() => {
  dossierRequestContext.invalidate()
  dossierUploadErrors.value = {}
  dossierFiles.value = undefined
  dossierFileLoading.value = false
  dossierFileError.value = ''
  dossierFileUploadCounts.value = {}
  dossierPreviewDialogVisible.value = false
  selectedDossierPreviewSource.value = null
  selectedDossierPreviewTitle.value = ''
})
</script>
<style scoped>
[data-pqc-judgement='通过'],
[data-pqc-judgement='合格'] {
  color: var(--el-color-success);
}

[data-pqc-judgement='待判定'] {
  color: var(--el-color-warning);
}

[data-pqc-judgement='不通过'],
[data-pqc-judgement='不合格'] {
  color: var(--el-color-danger);
}

a.input-material-code--unmatched,
span.input-material-code--unmatched {
  color: var(--el-color-danger);
}

.team-leader-workbench__active-order-detail {
  display: grid;
  gap: 16px;
  min-height: 180px;
  max-width: 100%;
  overflow-x: hidden;
  color: var(--el-text-color-primary);
  font-family: var(--app-font-family);
  font-size: 13px;
}

.team-leader-workbench__active-order-detail :deep(*) {
  font-family: inherit;
}

.team-leader-workbench__active-order-detail :deep(.el-table),
.team-leader-workbench__active-order-detail :deep(.el-table th),
.team-leader-workbench__active-order-detail :deep(.el-table td),
.team-leader-workbench__active-order-detail :deep(.el-tabs__item),
.team-leader-workbench__active-order-detail :deep(.el-descriptions__label),
.team-leader-workbench__active-order-detail :deep(.el-descriptions__content) {
  font-size: 13px;
}

/* 所有详情列表（含子组件、原生表格和 Element Plus 表格）统一单元格排版。 */
.team-leader-workbench__active-order-detail :deep(table th),
.team-leader-workbench__active-order-detail :deep(table td) {
  text-align: center !important;
  vertical-align: middle !important;
}

.team-leader-workbench__active-order-detail :deep(table),
.team-leader-workbench__active-order-detail :deep(table *) {
  font-family: var(--app-font-family) !important;
}

.team-leader-workbench__active-order-detail :deep(table th *),
.team-leader-workbench__active-order-detail :deep(table td *) {
  text-align: center !important;
}

.team-leader-workbench__active-order-detail :deep(table .team-leader-workbench__signature-stack) {
  align-items: center;
}

.team-leader-workbench__active-order-detail-tabs,
.team-leader-workbench__active-order-detail-inner-tabs {
  min-width: 0;
  max-width: 100%;
  overflow-x: hidden;
}

.team-leader-workbench__active-order-detail-tabs :deep(.el-tabs__header),
.team-leader-workbench__active-order-detail-inner-tabs :deep(.el-tabs__header) {
  max-width: 100%;
}

.team-leader-workbench__active-order-detail-tabs :deep(.el-tabs__nav-wrap),
.team-leader-workbench__active-order-detail-inner-tabs :deep(.el-tabs__nav-wrap) {
  max-width: 100%;
}

.team-leader-workbench__active-order-detail-tabs :deep(.el-tabs__nav-scroll),
.team-leader-workbench__active-order-detail-inner-tabs :deep(.el-tabs__nav-scroll) {
  max-width: 100%;
  overflow-x: auto;
}

.team-leader-workbench__active-order-detail-tabs :deep(.el-tabs__content),
.team-leader-workbench__active-order-detail-inner-tabs :deep(.el-tabs__content),
.team-leader-workbench__active-order-detail-tabs :deep(.el-tab-pane),
.team-leader-workbench__active-order-detail-inner-tabs :deep(.el-tab-pane) {
  min-width: 0;
  max-width: 100%;
  overflow-x: hidden;
}

.team-leader-workbench__active-order-summary {
  display: grid;
  gap: 14px;
  min-width: 0;
  max-width: 100%;
  overflow-x: hidden;
}

.lot-lookup {
  min-width: 0;
}

.lot-lookup__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.lot-lookup__header .el-input {
  width: min(100%, 300px);
}

.mapped-lot {
  overflow-wrap: anywhere;
  color: var(--el-text-color-regular);
}

.team-leader-workbench__active-order-summary-table {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  background: var(--el-bg-color);
  font-size: 13px;
}

.team-leader-workbench__active-order-summary-table th,
.team-leader-workbench__active-order-summary-table td {
  min-height: 36px;
  padding: 9px 10px;
  border: 1px solid var(--el-border-color);
  color: var(--el-text-color-primary);
  text-align: center;
  vertical-align: middle;
  word-break: break-word;
}

.team-leader-workbench__active-order-summary-table th {
  font-weight: 700;
  background: var(--el-fill-color-light);
}

.team-leader-workbench__active-order-summary-title {
  font-size: 16px;
  letter-spacing: 0.04em;
}

.team-leader-workbench__operation-fact-evidence {
  width: 100%;
  min-width: 0;
  padding: 2px 0;
  text-align: left;
}

.team-leader-workbench__operation-fact-evidence-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 18px;
  min-width: 0;
}

.team-leader-workbench__operation-fact-evidence-item {
  display: grid;
  grid-template-columns: max-content minmax(0, 1fr);
  gap: 6px 10px;
  align-items: start;
  min-width: 0;
  text-align: left;
}

.team-leader-workbench__operation-fact-evidence-label {
  color: var(--el-text-color-secondary);
  font-weight: 600;
  white-space: nowrap;
}

.team-leader-workbench__operation-fact-evidence-value {
  min-width: 0;
  color: var(--el-text-color-primary);
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.team-leader-workbench__signature-link.team-leader-workbench__operation-fact-evidence-value {
  justify-self: start;
}

.team-leader-workbench__active-order-process-metrics span {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__active-order-process-detail {
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  max-width: 100%;
}

.team-leader-workbench__active-order-process-detail.is-quantity-conflict {
  border-color: var(--el-color-danger-light-5);
  background: var(--el-color-danger-light-9);
}

.team-leader-workbench__quantity-conflict-text {
  color: var(--el-color-danger);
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

.team-leader-workbench__active-order-process-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
}

.team-leader-workbench__active-order-submission-table {
  width: 100%;
}

.team-leader-workbench__active-order-output-materials {
  display: grid;
  gap: 6px;
}

.team-leader-workbench__active-order-output-materials-title {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__active-order-output-material {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 10px;
  align-items: center;
  color: var(--el-text-color-regular);
  line-height: 1.45;
}

.team-leader-workbench__active-order-output-material-name {
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.team-leader-workbench__active-order-detail-table-shell {
  width: 100%;
  max-width: 100%;
  overflow-x: hidden;
}

.team-leader-workbench__active-order-detail-table-shell :deep(.el-table) {
  width: 100% !important;
}

.team-leader-workbench__active-order-detail-table-shell :deep(.el-table__inner-wrapper),
.team-leader-workbench__active-order-detail-table-shell :deep(.el-table__body-wrapper),
.team-leader-workbench__active-order-detail-table-shell :deep(.el-scrollbar__wrap) {
  max-width: 100%;
  overflow-x: hidden;
}

.team-leader-workbench__active-order-detail-table-shell :deep(.el-table__cell .cell) {
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

/* Shared paper layout for pick, replenishment, material and work-order documents. */
.order-document {
  display: grid;
  gap: 0;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  background: var(--el-bg-color);
}

.order-document h3 {
  margin: 0;
  padding: 10px 12px;
  border-bottom: 1px solid var(--el-border-color-light);
  background: var(--el-fill-color-lighter);
  text-align: center;
  font-size: 17px;
  font-weight: 700;
  line-height: 24px;
}

.order-document__description {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  border-bottom: 1px solid var(--el-border-color-light);
}

.order-document__description > div {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  min-height: 36px;
  padding: 6px 10px;
  border-bottom: 1px solid var(--el-border-color-light);
}

.order-document__description > div:nth-child(odd) {
  border-right: 1px solid var(--el-border-color-light);
}

.order-document__description > div:last-child,
.order-document__description > div:nth-last-child(2):nth-child(odd) {
  border-bottom: 0;
}

.order-document__description > div:last-child:nth-child(odd) {
  grid-column: 1 / -1;
  border-right: 0;
}

.order-document__description span {
  flex-shrink: 0;
  font-weight: 700;
}

.order-document__description strong,
.order-document__description :deep(.el-button) {
  min-width: 0;
  height: auto;
  white-space: normal;
  overflow-wrap: anywhere;
  font-weight: 400;
  line-height: 24px;
}

.order-document :deep(.el-table),
.team-leader-workbench__production-material-list-table {
  font-size: 12px;
  color: var(--el-text-color-regular);
  --el-table-header-bg-color: var(--el-fill-color-light);
  --el-table-header-text-color: var(--el-text-color-secondary);
  --el-table-border-color: var(--el-border-color-light);
}

.order-document :deep(.el-table .cell) {
  padding: 0 8px;
  white-space: normal;
  overflow-wrap: anywhere;
  line-height: 23px;
}

.order-document :deep(.el-table__cell) {
  padding: 4px 0;
}

.order-document :deep(.el-table__header th) {
  font-weight: 700;
}

.order-document :deep(.el-table .el-button),
.team-leader-workbench__work-order-list-emphasis {
  height: auto;
  white-space: normal;
  overflow-wrap: anywhere;
  font-size: inherit;
  font-weight: 400;
}

.team-leader-workbench__production-material-list-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
}

.team-leader-workbench__production-material-list-table th,
.team-leader-workbench__production-material-list-table td {
  padding: 4px 8px;
  border-right: 1px solid var(--el-border-color-light);
  border-bottom: 1px solid var(--el-border-color-light);
  text-align: left;
  vertical-align: middle;
  overflow-wrap: anywhere;
  line-height: 23px;
}

.team-leader-workbench__production-material-list-table th {
  background: var(--el-fill-color-light);
  color: var(--el-text-color-secondary);
  font-weight: 700;
}

.team-leader-workbench__production-material-list-table th:last-child,
.team-leader-workbench__production-material-list-table td:last-child {
  border-right: 0;
}

.team-leader-workbench__production-material-list-error {
  margin-bottom: 12px;
}

.team-leader-workbench__pick-list-documents,
.team-leader-workbench__production-material-list-documents {
  display: grid;
  gap: 18px;
  min-width: 0;
  max-width: 100%;
}

@media (max-width: 768px) {
  .order-document__description {
    grid-template-columns: minmax(0, 1fr);
  }

  .order-document__description > div:nth-child(odd) {
    border-right: 0;
  }

  .order-document__description > div:nth-last-child(2):nth-child(odd) {
    border-bottom: 1px solid var(--el-border-color-light);
  }
}

.team-leader-workbench__dossier-file-panel {
  display: grid;
  gap: 12px;
  max-width: 100%;
  overflow-x: hidden;
}

.team-leader-workbench__dossier-file-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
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

.team-leader-workbench__active-order-pqc-parties {
  display: grid;
  grid-template-columns: repeat(2, minmax(120px, 1fr));
  gap: 1px;
  margin: 0 14px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  background: var(--el-border-color-light);
}

.team-leader-workbench__active-order-pqc-parties > div {
  display: grid;
  gap: 4px;
  min-width: 0;
  padding: 8px 10px;
  background: var(--el-bg-color);
}

.team-leader-workbench__active-order-pqc-parties span {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__active-order-pqc-parties strong {
  min-width: 0;
  color: var(--el-text-color-primary);
  font-size: 13px;
  word-break: break-word;
}

:deep(.team-leader-workbench__active-order-submission-row--quantity-conflict > td) {
  background: var(--el-color-danger-light-9) !important;
  color: var(--el-color-danger);
}

.team-leader-workbench__active-order-submission-table .is-pending {
  color: var(--el-color-warning);
}

.team-leader-workbench__production-record-form-dialog :deep(.el-dialog__body),
.team-leader-workbench__pqc-inspection-record-form-dialog :deep(.el-dialog__body) {
  max-height: calc(100vh - 180px);
  overflow: auto;
}

.team-leader-workbench__production-record-form {
  display: grid;
  gap: 12px;
}

.team-leader-workbench__production-record-form-title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: center;
  gap: 8px;
  color: var(--el-text-color-primary);
}

.team-leader-workbench__production-record-form-title h3 {
  margin: 0;
  font-size: 20px;
}

.team-leader-workbench__production-record-form-title
  .team-leader-workbench__production-record-process-title {
  flex: 0 1 auto;
  min-width: 0;
  text-align: center;
  font-size: 24px;
  font-weight: 700;
}

.team-leader-workbench__production-record-form-title span {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.team-leader-workbench__production-record-key-flag {
  display: inline-flex;
  align-items: center;
  min-height: 24px;
  padding: 2px 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 999px;
  font-size: 13px;
  font-weight: 600;
}

.team-leader-workbench__production-record-key-flag.is-key {
  border-color: var(--el-color-warning-light-5);
  background: var(--el-color-warning-light-9);
  color: var(--el-color-warning-dark-2);
}

.team-leader-workbench__production-record-key-flag.is-non-key {
  border-color: var(--el-border-color-light);
  background: var(--el-fill-color-light);
  color: var(--el-text-color-regular);
}

.team-leader-workbench__signature-link {
  max-width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: #008f83;
  cursor: pointer;
  font: inherit;
  line-height: 1.5;
  text-align: left;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.team-leader-workbench__signature-link:disabled {
  color: var(--el-text-color-secondary);
  cursor: default;
  text-decoration: none;
}

.team-leader-workbench__signature-stack {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.team-leader-workbench__production-record-meta {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 1px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  background: var(--el-border-color-light);
}

.team-leader-workbench__production-record-meta > div {
  display: grid;
  gap: 4px;
  min-width: 0;
  padding: 8px 10px;
  background: var(--el-bg-color);
}

.team-leader-workbench__production-record-meta span {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__production-record-meta strong {
  min-width: 0;
  font-size: 13px;
  word-break: break-word;
}

.team-leader-workbench__production-record-table {
  width: 100%;
}

.team-leader-workbench__production-record-two-line-table {
  table-layout: fixed;
  border-collapse: collapse;
  border: 1px solid var(--el-border-color);
  color: var(--el-text-color-primary);
  font-size: 12px;
}

.team-leader-workbench__production-record-two-line-table > thead > tr > th:nth-child(2) {
  width: 10%;
}

.team-leader-workbench__production-record-two-line-table th,
.team-leader-workbench__production-record-two-line-table td {
  padding: 7px 8px;
  border: 1px solid var(--el-border-color);
  vertical-align: top;
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.team-leader-workbench__production-record-two-line-table th {
  background: var(--el-fill-color-light);
  color: var(--el-text-color-secondary);
  font-weight: 600;
  text-align: center;
}

.team-leader-workbench__production-record-two-line-table
  [data-active-order-production-record-main-row],
.team-leader-workbench__production-record-two-line-table
  [data-active-order-production-record-device-row] {
  page-break-inside: avoid;
  break-inside: avoid;
}

.team-leader-workbench__production-record-device-row-content {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 8px;
}

.team-leader-workbench__production-record-device-card {
  display: grid;
  gap: 6px;
  min-width: 0;
  padding: 8px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  background: var(--el-fill-color-extra-light);
  page-break-inside: avoid;
  break-inside: avoid;
}

.team-leader-workbench__production-record-device-card-title {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 14px;
  color: var(--el-text-color-regular);
  font-size: 12px;
}

.team-leader-workbench__production-record-parameter-mini-table {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  background: var(--el-bg-color);
}

.team-leader-workbench__production-record-parameter-mini-table th,
.team-leader-workbench__production-record-parameter-mini-table td {
  padding: 5px 6px;
  border: 1px solid var(--el-border-color-lighter);
}

@media print {
  .team-leader-workbench__internal-submissions {
    display: none;
  }

  .team-leader-workbench__production-record-two-line-table,
  .team-leader-workbench__production-record-parameter-mini-table {
    font-size: 10px;
  }

  .team-leader-workbench__production-record-two-line-table
    [data-active-order-production-record-main-row],
  .team-leader-workbench__production-record-two-line-table
    [data-active-order-production-record-device-row],
  .team-leader-workbench__production-record-device-card {
    page-break-inside: avoid;
    break-inside: avoid;
  }
}

.team-leader-workbench__production-record-device-table {
  width: 100%;
  max-width: 100%;
}

.team-leader-workbench__production-record-device-parameter-table {
  width: 100%;
  max-width: 100%;
}

.team-leader-workbench__production-record-table :deep(.el-table__cell .cell) {
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.team-leader-workbench__production-record-device-groups {
  display: grid;
  gap: 12px;
}

.team-leader-workbench__production-record-device-group {
  display: grid;
  gap: 8px;
  padding: 10px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  background: var(--el-fill-color-extra-light);
}

.team-leader-workbench__production-record-device-group-title {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: baseline;
}

.team-leader-workbench__production-record-device-group-title span,
.team-leader-workbench__production-record-parameter-title {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.team-leader-workbench__production-record-device-group-title strong {
  color: var(--el-text-color-primary);
  font-size: 14px;
}

.team-leader-workbench__production-record-parameter-group {
  display: grid;
  gap: 6px;
}

.team-leader-workbench__pqc-inspection-record-table {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  border: 1px solid var(--el-text-color-primary);
  color: var(--el-text-color-primary);
  font-size: 13px;
}

.team-leader-workbench__pqc-inspection-record-table th,
.team-leader-workbench__pqc-inspection-record-table td {
  min-height: 44px;
  padding: 8px;
  border: 1px solid var(--el-text-color-primary);
  vertical-align: middle;
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.team-leader-workbench__pqc-inspection-record-table th {
  text-align: center;
  font-weight: 600;
}

.team-leader-workbench__pqc-inspection-record-common-cell,
.team-leader-workbench__pqc-inspection-record-center-cell,
.team-leader-workbench__pqc-inspection-record-type-cell,
.team-leader-workbench__pqc-inspection-record-judgement-cell {
  text-align: center;
}

.team-leader-workbench__pqc-inspection-record-type-cell {
  font-weight: 600;
}

.team-leader-workbench__pqc-inspection-record-col-sequence {
  width: 54px;
}

.team-leader-workbench__pqc-inspection-record-col-date {
  width: 90px;
}

.team-leader-workbench__pqc-inspection-record-col-project {
  width: 86px;
}

.team-leader-workbench__pqc-inspection-record-col-item {
  width: 82px;
}

.team-leader-workbench__pqc-inspection-record-col-method {
  width: 120px;
}

.team-leader-workbench__pqc-inspection-record-col-standard {
  width: 180px;
}

.team-leader-workbench__pqc-inspection-record-col-type {
  width: 78px;
}

.team-leader-workbench__pqc-inspection-record-col-quantity {
  width: 80px;
}

.team-leader-workbench__pqc-inspection-record-col-result {
  width: 260px;
}

.team-leader-workbench__pqc-inspection-record-col-equipment {
  width: 110px;
}

.team-leader-workbench__pqc-inspection-record-col-judgement {
  width: 90px;
}

.team-leader-workbench__pqc-inspection-record-col-person {
  width: 120px;
}

.team-leader-workbench__production-record-section-title {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  align-items: baseline;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
}

.team-leader-workbench__pqc-original-submission-block {
  display: grid;
  gap: 10px;
  min-width: 0;
}

.team-leader-workbench__pqc-original-submission-block .team-leader-workbench__signature-link + .team-leader-workbench__signature-link,
.team-leader-workbench__pqc-loss-report-table .team-leader-workbench__signature-link + .team-leader-workbench__signature-link {
  margin-left: 12px;
}

.team-leader-workbench__pqc-original-submission-table {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  background: var(--el-bg-color);
  font-size: 13px;
}

.team-leader-workbench__pqc-original-submission-table th,
.team-leader-workbench__pqc-original-submission-table td {
  min-height: 40px;
  padding: 8px;
  border: 1px solid var(--el-border-color);
  text-align: center;
  vertical-align: middle;
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.team-leader-workbench__pqc-original-submission-table th {
  background: var(--el-fill-color-light);
  font-weight: 600;
}

.team-leader-workbench__production-record-warning {
  color: var(--el-color-danger);
  font-weight: 600;
}

.team-leader-workbench__production-record-totals {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 14px;
  color: var(--el-text-color-regular);
}

@media (max-width: 760px) {
  .team-leader-workbench__active-order-process-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .team-leader-workbench__active-order-process-metrics {
    width: 100%;
    flex-basis: auto;
  }

  .team-leader-workbench__production-record-meta {
    grid-template-columns: 1fr;
  }

  .team-leader-workbench__operation-fact-evidence-grid {
    grid-template-columns: 1fr;
  }
}
</style>

<style lang="scss">
.active-order-signature-dialog {
  padding: 20px;
  border-radius: 8px;
  color: var(--el-text-color-primary);
  .el-dialog__header { padding: 0 28px 16px 0; margin: 0; }
  .el-dialog__body { padding: 0; max-height: calc(100vh - 220px); overflow-y: auto; }
  .el-dialog__footer { margin-top: 12px; padding: 10px 0 0; border-top: 1px solid var(--el-border-color-lighter); }
  .signature-detail__title { margin: 0; font-size: 21px; font-weight: 600; line-height: 1.4; }
  .signature-detail__subtitle { margin: 5px 0 0; color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
  .signature-detail__summary { display: grid; grid-template-columns: 1.2fr 1fr 1.35fr; align-items: center; padding: 16px; background: #eaf7f7; border-radius: 5px; gap: 18px; }
  .signature-detail__summary > div { min-width: 0; }
  .signature-detail__summary > div + div { border-left: 1px solid #cde6e7; padding-left: 18px; }
  .signature-detail__summary span:not(.signature-detail__avatar) { display: block; color: #697b83; font-size: 12px; margin-bottom: 4px; }
  .signature-detail__summary strong { display: block; color: #17242b; font-size: 17px; font-weight: 600; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
  .signature-detail__person { display: flex; align-items: center; gap: 12px; }
  .signature-detail__avatar { display: flex; align-items: center; justify-content: center; width: 46px; height: 46px; flex-shrink: 0; background: #dbf1f2; border: 1px solid #c6eaec; border-radius: 50%; color: #009c9a; }
  .signature-detail__section { padding: 16px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
  .signature-detail__section h3 { margin: 0 0 12px; font-size: 15px; font-weight: 600; }
  .signature-detail__fields { display: grid; grid-template-columns: 1fr 1fr; gap: 10px 28px; margin: 0; font-size: 13px; }
  .signature-detail__fields > div { display: grid; grid-template-columns: 88px minmax(0, 1fr); gap: 8px; line-height: 1.6; }
  .signature-detail__fields dt { color: var(--el-text-color-secondary); }
  .signature-detail__fields dd { margin: 0; overflow-wrap: anywhere; white-space: pre-wrap; }
  .signature-detail__fields--single { grid-template-columns: 1fr; }
  .signature-detail__verification { border: 1px solid var(--el-border-color-lighter); border-radius: 5px; }
  .signature-detail__verification summary { display: flex; align-items: center; gap: 16px; cursor: pointer; padding: 12px 14px; font-size: 13px; list-style: none; }
  .signature-detail__verification summary::-webkit-details-marker { display: none; }
  .signature-detail__verification summary span { color: var(--el-text-color-secondary); font-size: 12px; }
  .signature-detail__verification summary > .el-icon { margin-left: auto; flex-shrink: 0; }
  .signature-detail__verification[open] summary > .el-icon { transform: rotate(90deg); }
  .signature-detail__verification .el-descriptions { padding: 0 12px 12px; overflow-wrap: anywhere; }
  .signature-detail__close { background: #009c9a; border-color: #009c9a; min-width: 80px; }
  .signature-detail__close:hover { background: #008784; border-color: #008784; }
  @media (max-width: 600px) {
    padding: 16px;
    .signature-detail__summary { grid-template-columns: 1fr; gap: 12px; }
    .signature-detail__summary > div + div { border-left: 0; border-top: 1px solid #cde6e7; padding: 10px 0 0; }
    .signature-detail__fields { grid-template-columns: 1fr; }
    .signature-detail__verification summary { flex-wrap: wrap; gap: 8px; }
  }
}
</style>
