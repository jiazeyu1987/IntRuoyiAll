<template>
  <el-checkbox-group v-model="types" aria-label="注册证类型" class="registration-types">
    <el-checkbox label="DOMESTIC">国内</el-checkbox>
    <el-checkbox label="CE">CE</el-checkbox>
    <el-checkbox label="FDA">FDA</el-checkbox>
  </el-checkbox-group>
</template>
<script setup lang="ts">
const types = defineModel<string[]>({ required: true })
</script>
<style scoped>
.registration-types { display: flex; flex-wrap: wrap; gap: 12px; }
.registration-types :deep(.el-checkbox) { margin: 0; }
</style>
