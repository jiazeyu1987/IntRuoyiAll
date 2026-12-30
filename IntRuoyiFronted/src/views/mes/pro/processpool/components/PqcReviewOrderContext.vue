<template>
  <el-descriptions :column="3" border data-pqc-review-order-context>
    <el-descriptions-item label="订单生产数量" data-pqc-review-order-quantity>
      {{ displayOrderText(order.workOrderQuantity) }}
    </el-descriptions-item>
    <el-descriptions-item label="产品批号" data-pqc-review-order-batch>
      {{ displayOrderText(order.batchCode) }}
    </el-descriptions-item>
    <el-descriptions-item label="产品规格" data-pqc-review-order-specification>
      {{ displayOrderText(order.productSpecification) }}
    </el-descriptions-item>
  </el-descriptions>
</template>

<script setup lang="ts">
defineProps<{
  order: {
    workOrderQuantity?: number | string
    batchCode?: string
    productSpecification?: string
  }
}>()

const displayOrderText = (value: string | number | null | undefined) =>
  value == null || String(value).trim() === '' ? '未提供' : String(value).trim()
</script>
