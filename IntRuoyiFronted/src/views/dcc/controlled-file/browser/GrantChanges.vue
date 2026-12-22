<template>
  <div v-for="action in actions" :key="action.name">
    <template v-if="action.items.length">
      <details v-if="action.items.length > 4">
        <summary>{{ action.name }} {{ action.items.length }} 项，展开明细</summary>
        {{ labels(action.items) }}
      </details>
      <div v-else>{{ action.name }} {{ labels(action.items) }}</div>
    </template>
  </div>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import type { Change, Target } from './qms-grants'
const props = defineProps<{ change: Change }>()
const actions = computed(() => [
  { name: '新增', items: props.change.added },
  { name: '移除', items: props.change.removed }
])
const labels = (items: Target[]) => items.map(t => (t.type === 'USER' ? '个人 ' : '部门 ') + t.name).join('、')
</script>
