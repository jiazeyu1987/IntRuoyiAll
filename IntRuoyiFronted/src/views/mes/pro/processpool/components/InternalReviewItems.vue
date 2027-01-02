<template>
  <section v-if="covered.length" class="internal-review" data-production-internal-review>
    <h4>本次一并复核的内部报工</h4>
    <div class="internal-review__list">
      <article v-for="row in covered" :key="row.id">
        <strong>{{ row.workOrderCode }} · {{ row.processName || row.processCode }} · 报工事件 {{ row.id }}</strong>
        <div v-for="item in row.internalReviewItems" :key="item.eventId" class="internal-review__item">
          <div>
            <b>{{ item.sequence }}. {{ item.name }}</b>
            <div>报工人 {{ item.signerName }}</div>
            <div>计件产量 {{ item.outputQuantity }}</div>
          </div>
          <div>
            <div>成品损耗 {{ item.lossQuantity }}</div>
            <div v-for="(loss, index) in item.lossDetails" :key="index">{{ loss.reasonName }} {{ loss.quantity }}</div>
            <div v-if="Number(item.lossQuantity) > 0 && !item.lossDetails?.length">成品损耗原因未记录</div>
            <div v-if="!item.inputLosses?.length">无配件损耗</div>
            <template v-else>
              <div v-for="loss in item.inputLosses" :key="loss.materialId">
                配件损耗 {{ loss.materialName }}（{{ loss.materialCode }}）{{ loss.quantity }} {{ loss.unitName }}
                <span v-if="loss.reasonName">{{ loss.reasonName }}</span>
              </div>
              <div v-if="item.inputLossReasons?.length">原因 {{ item.inputLossReasons.map(reason => reason.reasonName).join('、') }}</div>
            </template>
          </div>
          <div>
            <div>内部报工单 {{ item.feedbackId }}</div>
            <div>签名编号 {{ item.signatureId }}</div>
            <div>签署时间 {{ formatDateTimeValue(item.signedAt) }}</div>
          </div>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ProcessPoolTimelineEventVO } from '@/api/mes/pro/processpool'
import { formatDateTimeValue } from '@/utils/formatTime'

const props = defineProps<{ rows: ProcessPoolTimelineEventVO[] }>()
const covered = computed(() => props.rows.filter(row => row.internalReviewItems?.length))
</script>

<style scoped>
.internal-review { margin: 12px 0; }
.internal-review h4 { margin: 0 0 8px; }
.internal-review__list { max-height: 32vh; overflow: auto; border: 1px solid var(--el-border-color); }
.internal-review article > strong { display: block; padding: 8px 12px; background: var(--el-fill-color-light); }
.internal-review__item {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 8px;
  padding: 8px 12px;
  line-height: 1.6;
  overflow-wrap: anywhere;
  border-top: 1px solid var(--el-border-color-lighter);
}
</style>
