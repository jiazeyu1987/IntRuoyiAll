<template>
  <el-card v-if="products.length" shadow="never" class="mb-16px">
    <template #header>关联产品</template>
    <el-table :data="products">
      <el-table-column prop="productCode" label="DCC产品编码" />
      <el-table-column prop="productName" label="产品名称" />
    </el-table>
  </el-card>
</template>

<script setup lang="ts">
import type { DccRegistrationCertificateProjectProduct } from '@/api/dcc/registrationCertificate'

defineProps<{ products: DccRegistrationCertificateProjectProduct[] }>()
</script>
