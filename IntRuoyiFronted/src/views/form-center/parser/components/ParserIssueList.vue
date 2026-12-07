<template>
  <section class="parser-issues" aria-label="待修正问题">
    <h3>待修正问题（{{ issues.length }}）</h3>
    <p v-if="!issues.length">检查通过，可以确认发布。</p>
    <div v-for="(issue, index) in issues" :key="issueKey ? issueKey(issue) : index" class="parser-issue">
      <span>{{ toChineseErrorMessage(issue.message) }}</span>
      <slot name="action" :issue="issue" :index="index">
        <el-button
          v-if="issue.locatable !== false"
          link
          type="primary"
          :disabled="disabled"
          @click="emit('locate', index)"
          >定位修改</el-button
        >
      </slot>
    </div>
  </section>
</template>
<script setup lang="ts" generic="T extends { message: string; locatable?: boolean }">
import { toChineseErrorMessage } from '@/utils/errorMessage'
defineProps<{ issues: T[]; disabled?: boolean; issueKey?: (issue: T) => string }>()
const emit = defineEmits<{ locate: [index: number] }>()
</script>
<style scoped>
.parser-issues {
  margin-top: 20px;
  padding: 16px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}
h3 {
  margin: 0 0 8px;
}
p {
  margin: 0;
  color: var(--el-text-color-secondary);
}
.parser-issue {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 6px 0;
  color: var(--el-color-warning-dark-2);
}
/* The production editor shares the viewport edge with the 40px Backtop, inset by 40px. */
.simple-parser .parser-issue {
  padding-inline-end: 80px;
  flex-wrap: wrap;
  overflow-wrap: anywhere;
}
</style>
