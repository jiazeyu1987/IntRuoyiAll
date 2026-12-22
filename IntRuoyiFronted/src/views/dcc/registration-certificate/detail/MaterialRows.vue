<template>
  <template v-for="group in sections" :key="group.name">
    <div class="subgroup">{{ group.name }} <span>{{ group.rows.length }} 份</span></div>
    <div v-if="!compact" class="mrow mh">
      <span>材料分类</span><span>文件名称</span><span>{{ batch ? '本次处理' : '业务来源' }} / 来源日期</span>
      <span>{{ historical ? '当时' : '当前' }}状态</span><span>操作</span>
    </div>
    <div
v-for="row in group.rows" :key="row.id" :class="compact ? 'file' : 'mrow'"
      :data-testid="anchor(row)" :data-business-file-id="row.id">
      <template v-if="compact">
        <RegistrationFileIcon :file-name="row.originalName" />
        <div class="grow">
          <div class="filename"><button class="link" @click="emit('preview', row)">{{ row.originalName }}</button></div>
          <div class="muted small">
            {{ row.label }} · {{ operationLabel[row.source.operation] }} · {{ row.source.date }}
            <template v-if="row.source.facts.kpNumber"> · {{ row.source.facts.kpNumber }}</template>
            <template v-if="row.treatment !== '本次上传'"> · {{ row.treatment }}</template>
          </div>
        </div>
      </template>
      <template v-else>
        <strong>{{ row.label }}</strong>
        <div class="fn">
          <RegistrationFileIcon :file-name="row.originalName" />
          <button class="link" @click="emit('preview', row)">{{ row.originalName }}</button>
        </div>
      </template>
      <div v-if="!compact">{{ row.treatment }}<div class="small muted">{{ operationLabel[row.source.operation] }} · {{ row.source.date }}<template v-if="row.source.facts.kpNumber"> · {{ row.source.facts.kpNumber }}</template></div></div>
      <div v-if="!compact"><span class="mtag" :class="{ ok: row.applicable, bad: row.status === '已作废' }">{{ row.status }}</span></div>
      <div :class="compact ? 'fileops' : 'row'">
        <button class="link" type="button" :data-testid="anchor(row) + '-preview'" @click="emit('preview', row)">预览</button>
        <button
v-if="authorized.has(String(row.id))" class="link" type="button" :disabled="!!busy"
          :data-testid="anchor(row) + '-download'" @click="emit('download', row.id)">{{ busy === String(row.id) ? '下载中…' : '单独下载' }}</button>
        <small v-else class="muted">未获下载授权</small>
      </div>
    </div>
  </template>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import { operationLabel, type Material } from './materials'
import RegistrationFileIcon from './RegistrationFileIcon.vue'
const props = defineProps<{ rows: Material[]; compact?: boolean; historical?: boolean; batch?: boolean; busy: string; authorized: Set<string> }>()
const emit = defineEmits<{ preview: [Material]; download: [Id] }>()
const anchor = (row: Material) => row.source.operation === 'renewal' ? 'registration-certificate-renewal-attachment'
  : row.source.operation === 'change' ? 'registration-certificate-change-attachment' : 'registration-certificate-detail-attachment'
const sections = computed(() => {
  const groups = new Map<string, Material[]>()
  for (const row of props.rows) {
    const number = row.source.facts.kpNumber
    const title = row.section === '附件'
      ? number ? number + ' · 附件' : row.treatment === '沿用' ? '沿用附件（非本次上传）' : '附件'
      : row.source.facts.certificateType === 'DOMESTIC' ? '证件主件与批件' : '注册证主件'
    if (!groups.has(title)) groups.set(title, [])
    groups.get(title)!.push(row)
  }
  return Array.from(groups, ([name, rows]) => ({ name, rows }))
})
</script>
