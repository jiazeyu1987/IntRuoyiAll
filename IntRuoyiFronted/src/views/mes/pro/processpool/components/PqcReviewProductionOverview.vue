<template>
  <section class="pqc-production-overview" data-pqc-review-production-overview>
    <p class="pqc-production-overview__note">
      工序进度按当前订单分配数量展示，原始报工数量保留在生产记录中。
      <Tooltip message="展开工序可查看每次生产提交及其设备参数。" />
    </p>
    <el-empty v-if="detail.processes.length === 0" description="订单没有正式工序数据，无法展示生产进度" />
    <el-table
      v-else
      :data="detail.processes"
      row-key="routeProcessId"
      border
      data-list-viewport="embedded"
      max-height="34vh"
    >
      <el-table-column type="expand">
        <template #default="{ row: process }">
          <div class="pqc-production-overview__process">
            <h4>关键生产参数</h4>
            <el-table :data="productionParameters(process)" border empty-text="本工序的生产提交未记录设备参数">
              <el-table-column label="生产提交" min-width="210">
                <template #default="{ row }">
                  <SignatureTimeLink v-if="row.submitterSignature?.signatureId != null && row.submitterSignature.signedAt != null" show-signer
                    :signature-id="row.submitterSignature.signatureId" :signer="row.submitterSignature.signerName"
                    :signed-at="row.submitterSignature.signedAt" :completed-at="row.submitterSignature.completedAt" />
                  <span v-else>—</span>
                </template>
              </el-table-column>
              <el-table-column label="物料" min-width="160">
                <template #default="{ row }">{{ row.materialCode ? `${row.materialCode} ${row.materialName || ''}` : '产品报工' }}</template>
              </el-table-column>
              <el-table-column label="设备" min-width="150">
                <template #default="{ row }">{{ row.deviceName || '未记录名称' }} {{ row.deviceCode }}</template>
              </el-table-column>
              <el-table-column label="参数" min-width="150">
                <template #default="{ row }">{{ row.parameterName || row.parameterCode }}</template>
              </el-table-column>
              <el-table-column label="实际值" min-width="120">
                <template #default="{ row }">{{ productionParameterValue(row) }} {{ row.unit }}</template>
              </el-table-column>
              <el-table-column label="下限" min-width="100">
                <template #default="{ row }">{{ recordedQuantity(row.lowerLimit) }}</template>
              </el-table-column>
              <el-table-column label="上限" min-width="100">
                <template #default="{ row }">{{ recordedQuantity(row.upperLimit) }}</template>
              </el-table-column>
              <el-table-column prop="parameterStatus" label="参数状态" min-width="120" />
            </el-table>
            <h4>生产记录</h4>
            <el-table :data="process.submissions" border empty-text="本工序尚无分配到该订单的生产提交记录">
              <el-table-column type="expand">
                <template #default="{ row: submission }">
                  <div class="pqc-production-overview__record">
                    <el-table :data="submission.materials" border empty-text="该记录没有按物料报工明细">
                      <el-table-column prop="materialCode" label="物料编码" min-width="140" />
                      <el-table-column prop="materialName" label="物料名称" min-width="160" />
                      <el-table-column label="原始产出数量" min-width="130">
                        <template #default="{ row }">{{ recordedQuantity(row.outputQuantity) }}</template>
                      </el-table-column>
                      <el-table-column label="原始损耗数量" min-width="130">
                        <template #default="{ row }">{{ recordedQuantity(row.lossQuantity) }}</template>
                      </el-table-column>
                    </el-table>
                    <div v-for="item in submission.clearanceConfirmations" :key="item.key" class="pqc-production-overview__clearance">
                      {{ item.label }} · {{ item.confirmed === true ? '已确认' : item.confirmed === false ? '未确认' : '未记录' }}
                      <span v-if="item.description"> · {{ item.description }}</span>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="生产提交" min-width="210">
                <template #default="{ row }">
                  <SignatureTimeLink v-if="row.submitterSignature?.signatureId != null && row.submitterSignature.signedAt != null" show-signer
                    :signature-id="row.submitterSignature.signatureId" :signer="row.submitterSignature.signerName"
                    :signed-at="row.submitterSignature.signedAt" :completed-at="row.submitterSignature.completedAt" />
                  <span v-else>—</span>
                </template>
              </el-table-column>
              <el-table-column label="当前订单分配数量" min-width="150">
                <template #default="{ row }">{{ recordedQuantity(row.submittedQuantity) }}</template>
              </el-table-column>
              <el-table-column label="原始报工产出" min-width="130">
                <template #default="{ row }">{{ recordedQuantity(row.originalOutputQuantity) }}</template>
              </el-table-column>
              <el-table-column label="原始报工损耗" min-width="130">
                <template #default="{ row }">{{ recordedQuantity(row.originalLossQuantity) }} {{ row.productLossQuantityUnit }}</template>
              </el-table-column>
              <el-table-column label="生产审查" min-width="210">
                <template #default="{ row }">
                  <SignatureTimeLink v-if="row.reviewerSignature?.signatureId != null && row.reviewerSignature.signedAt != null" show-signer
                    :signature-id="row.reviewerSignature.signatureId" :signer="row.reviewerSignature.signerName"
                    :signed-at="row.reviewerSignature.signedAt" :completed-at="row.reviewerSignature.completedAt" />
                  <span v-else>—</span>
                </template>
              </el-table-column>
              <el-table-column label="审查状态" min-width="120">
                <template #default="{ row }">{{ reviewStatusLabel(row.reviewStatus) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="processCode" label="工序编码" min-width="120" />
      <el-table-column prop="processName" label="工序名称" min-width="160" />
      <el-table-column label="关键工序" width="100">
        <template #default="{ row }">{{ row.keyFlag === true ? '是' : row.keyFlag === false ? '否' : '未记录' }}</template>
      </el-table-column>
      <el-table-column label="已分配 / 目标数量" min-width="170">
        <template #default="{ row }">{{ recordedQuantity(row.submittedQuantity) }} / {{ recordedQuantity(row.requiredQuantity) }}</template>
      </el-table-column>
      <el-table-column label="报工进度" min-width="165">
        <template #default="{ row }">
          <el-progress :percentage="productionProgress(row)" :status="row.quantityConflict ? 'exception' : undefined" />
        </template>
      </el-table-column>
      <el-table-column prop="submissionCount" label="生产提交次数" min-width="120" />
      <el-table-column label="数量核对" min-width="130">
        <template #default="{ row }">
          <el-tag v-if="row.quantityConflict" type="danger">数量冲突</el-tag>
          <span v-else>未标记冲突</span>
          <span v-if="row.quantityConflict">（超量 {{ recordedQuantity(row.overageQuantity) }}）</span>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import { Tooltip } from '@/components/Tooltip'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import type { TeamLeaderActiveOrderDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { displayDecimal } from '@/utils/decimalDisplay'
import { productionParameters, productionParameterValue, productionProgress } from './pqcReviewProductionOverview'

defineProps<{ detail: Pick<TeamLeaderActiveOrderDetailRespVO, 'processes'> }>()

const recordedQuantity = (value: number | string | null | undefined) =>
  value == null || value === '' ? '未记录' : displayDecimal(value)

const reviewStatusLabel = (status?: string) => {
  if (status === 'APPROVED') return '已通过'
  if (status === 'REJECTED') return '已驳回'
  if (status === 'PENDING') return '待审查'
  return status || '未记录'
}
</script>

<style scoped lang="scss">
.pqc-production-overview {
  min-width: 0;

  &__note {
    margin: 0 0 12px;
    color: var(--el-text-color-secondary);
    line-height: 1.6;
  }

  &__process,
  &__record {
    padding: 0 20px 16px;
  }

  &__clearance {
    margin-top: 8px;
    color: var(--el-text-color-regular);
  }
}
</style>
