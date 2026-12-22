<template>
  <section v-for="group in sections" :key="group.name" class="material-section">
    <h4 v-if="!compact">{{ group.name }}</h4>
    <div v-for="row in group.rows" :key="row.id" class="material-row" :class="{ compact }"
      :data-testid="anchor(row)" :data-business-file-id="row.id">
      <RegistrationFileIcon :file-name="row.originalName" />
      <div class="document">
        <strong>{{ row.label }}</strong>
        <button type="button" class="file-name" @click="emit('preview', row)">{{ row.originalName }}</button>
        <small>{{ operationLabel[row.source.operation] }} · {{ row.source.date }}
          <template v-if="row.source.facts.kpNumber"> · {{ row.source.facts.kpNumber }}</template>
        </small>
      </div>
      <div class="tags">
        <el-tag size="small" :type="row.treatment === '本次上传' ? 'primary' : 'info'">{{ row.treatment }}</el-tag>
        <el-tag v-if="row.status !== row.treatment" size="small" :type="row.applicable ? 'success' : 'info'">{{ row.status }}</el-tag>
      </div>
      <div class="actions">
        <el-button link type="primary" :data-testid="anchor(row) + '-preview'" @click="emit('preview', row)">预览</el-button>
        <el-button v-if="authorized.has(String(row.id))" link type="primary" :disabled="!!busy"
          :data-testid="anchor(row) + '-download'"
          :loading="busy === String(row.id)" @click="emit('download', row.id)">单独下载</el-button>
        <small v-else>未获下载授权</small>
      </div>
    </div>
  </section>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import { operationLabel, type Material } from './materials'
import RegistrationFileIcon from './RegistrationFileIcon.vue'
const props = defineProps<{
  rows: Material[]; compact?: boolean; busy: string; authorized: Set<string>
}>()
const emit = defineEmits<{ preview: [Material]; download: [Id] }>()
const anchor = (row: Material) => row.source.operation === 'renewal' ? 'registration-certificate-renewal-attachment'
  : row.source.operation === 'change' ? 'registration-certificate-change-attachment'
    : 'registration-certificate-detail-attachment'
const sections = computed(() => ['主件', '批件', '附件'].map(name =>
  ({ name, rows: props.rows.filter(row => row.section === name) })).filter(g => g.rows.length))
</script>
<style scoped>
h4 { margin: 14px 0 2px; color: var(--el-text-color-secondary); font-weight: 500; }
.material-row { display: flex; align-items: center; gap: 12px; padding: 12px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.material-row:last-child { border-bottom: 0; }
.document { min-width: 0; flex: 1; overflow-wrap: anywhere; line-height: 1.65; }
.file-name { display: block; padding: 0; border: none; color: var(--el-color-primary); background: transparent; cursor: pointer; text-align: left; overflow-wrap: anywhere; }
.file-name:hover { text-decoration: underline; }
small { color: var(--el-text-color-secondary); }
.actions, .tags { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.actions :deep(button) { margin-left: 0; }
.compact { flex-wrap: wrap; align-items: flex-start; gap: 6px 9px; }
.compact .document { flex-basis: calc(100% - 40px); }
.compact .tags { margin-left: 35px; }
.compact .actions { margin-left: auto; }
@media (max-width: 860px) {
  .material-row { flex-wrap: wrap; }
  .document { flex-basis: calc(100% - 42px); }
}
</style>
